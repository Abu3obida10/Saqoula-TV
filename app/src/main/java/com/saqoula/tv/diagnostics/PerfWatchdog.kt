package com.saqoula.tv.diagnostics
import android.content.Context
import android.view.Choreographer
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
object PerfWatchdog {
    const val STALL_MS = 700L
    const val SLOW_MS = 250L
    private const val DIR = "logs"
    private const val NAME = "freezes.log"
    private const val ROTATED = "freezes.old.log"
    private const val MAX_BYTES = 200L * 1024L
    private const val TAIL_BYTES = 256L * 1024L
    data class SlowScreen(
        val screen: String,
        val count: Int,
        val maxMs: Long,
        val totalMs: Long,
        val lastAt: Long,
        val slowCount: Int = 0,
    )
    private class Acc(var count: Int = 0, var maxMs: Long = 0L, var totalMs: Long = 0L, var lastAt: Long = 0L)
    private val lock = Any()
    private val ioLock = Any()
    private val stats = LinkedHashMap<String, Acc>()
    private val slowStats = LinkedHashMap<String, Acc>()
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "perf-watchdog-io").apply { isDaemon = true }
    }
    @Volatile private var file: File? = null
    @Volatile private var foreground = false
    @Volatile private var lastFrameNanos = 0L
    @Volatile private var currentScreen: String = "الرئيسية"
    @Volatile private var statsLoaded = false
    private var callback: Choreographer.FrameCallback? = null
    fun attach(context: Context) {
        val dir = File(context.filesDir, DIR)
        runCatching { if (!dir.isDirectory) dir.mkdirs() }
        file = File(dir, NAME)
    }
    fun setScreen(label: String) {
        currentScreen = label.ifBlank { "غير معروفة" }
    }
    fun start() {
        foreground = true
        lastFrameNanos = 0L
        val choreographer = Choreographer.getInstance()
        val existing = callback
        if (existing != null) {
            runCatching { choreographer.removeFrameCallback(existing) }
        }
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val previous = lastFrameNanos
                lastFrameNanos = frameTimeNanos
                if (foreground && previous > 0L) {
                    val gapMs = (frameTimeNanos - previous) / 1_000_000L
                    if (gapMs >= STALL_MS) record(gapMs)
                    else if (gapMs >= SLOW_MS) recordSlow(gapMs)
                }
                if (foreground) {
                    runCatching { Choreographer.getInstance().postFrameCallback(this) }
                }
            }
        }
        callback = cb
        runCatching { choreographer.postFrameCallback(cb) }
    }
    fun stop() {
        foreground = false
        lastFrameNanos = 0L
        callback?.let { cb -> runCatching { Choreographer.getInstance().removeFrameCallback(cb) } }
        callback = null
    }
    fun snapshot(limit: Int = 5): List<SlowScreen> {
        ensureLoaded()
        synchronized(lock) {
            return stats.entries
                .map { (screen, acc) ->
                    SlowScreen(
                        screen = screen,
                        count = acc.count,
                        maxMs = acc.maxMs,
                        totalMs = acc.totalMs,
                        lastAt = acc.lastAt,
                        slowCount = slowStats[screen]?.count ?: 0,
                    )
                }
                .sortedWith(compareByDescending<SlowScreen> { it.maxMs }.thenByDescending { it.count })
                .take(limit)
        }
    }
    fun clear() {
        synchronized(lock) {
            stats.clear()
            slowStats.clear()
            statsLoaded = true
        }
        val target = file ?: return
        runCatching {
            writer.execute {
                synchronized(ioLock) {
                    runCatching { target.writeText("") }
                    target.parentFile?.let { dir -> runCatching { File(dir, ROTATED).delete() } }
                }
            }
        }
    }
    fun formatMs(ms: Long): String =
        if (ms >= 1000L) String.format(Locale.US, "%.1f ث", ms / 1000.0)
        else "$ms مللي"
    private fun record(durationMs: Long) {
        val screen = currentScreen
        val now = System.currentTimeMillis()
        // 0.92.3: only grab the frame array on the main thread; formatting and file IO go to the writer thread.
        val frames = runCatching { Thread.currentThread().stackTrace }.getOrNull()
        synchronized(lock) {
            val acc = stats.getOrPut(screen) { Acc() }
            acc.count += 1
            acc.maxMs = maxOf(acc.maxMs, durationMs)
            acc.totalMs += durationMs
            acc.lastAt = now
            statsLoaded = true
        }
        val target = file
        runCatching {
            writer.execute {
                val stack = runCatching { formatStack(frames) }.getOrDefault("")
                val stamp = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(now))
                val line = stamp + " FREEZE | screen=" + screen.replace('|', '/').replace('\n', ' ') +
                    " | dur=" + durationMs + "ms" +
                    if (stack.isNotBlank()) " | stack=" + stack else ""
                if (target != null) {
                    synchronized(ioLock) {
                        runCatching {
                            target.parentFile?.let { dir -> if (!dir.isDirectory) dir.mkdirs() }
                            target.appendText(line + "\n")
                            if (target.length() > MAX_BYTES) rotate(target)
                        }
                    }
                }
                runCatching {
                    val short = stack.take(240)
                    ErrorLog.log(
                        tag = "FREEZE",
                        message = screen + " • " + formatMs(durationMs) +
                            if (short.isBlank()) "" else " • " + short,
                    )
                }
            }
        }
    }

    private fun recordSlow(durationMs: Long) {
        val screen = currentScreen
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val acc = slowStats.getOrPut(screen) { Acc() }
            acc.count += 1
            acc.maxMs = maxOf(acc.maxMs, durationMs)
            acc.totalMs += durationMs
            acc.lastAt = now
        }
    }

    private fun formatStack(frames: Array<StackTraceElement>?): String {
        if (frames == null) return ""
        val picked = ArrayList<String>(8)
        for (frame in frames) {
            val name = frame.className
            if (name.startsWith("com.saqoula.tv.diagnostics.PerfWatchdog") ||
                name.startsWith("android.view.Choreographer") ||
                name.startsWith("android.os.MessageQueue") ||
                name.startsWith("android.os.Looper") ||
                name.startsWith("android.app.ActivityThread")
            ) continue
            picked += name.substringAfterLast('.') + "." + frame.methodName + ":" + frame.lineNumber
            if (picked.size >= 8) break
        }
        return picked.joinToString(" ← ").take(400)
    }

    private fun rotate(target: File) {
        val dir = target.parentFile ?: return
        val old = File(dir, ROTATED)
        runCatching { old.delete() }
        val moved = runCatching { target.renameTo(old) }.getOrDefault(false)
        if (!moved || target.length() > MAX_BYTES) runCatching { target.writeText("") }
    }
    private fun ensureLoaded() {
        if (statsLoaded) return
        synchronized(lock) {
            if (statsLoaded) return
            statsLoaded = true
            val target = file ?: return
            if (!target.isFile || target.length() == 0L) return
            val text = runCatching {
                synchronized(ioLock) { readTail(target) }
            }.getOrDefault("")
            if (text.isBlank()) return
            text.split('\n').forEach { raw ->
                val line = raw.trim()
                if (!line.contains("FREEZE |")) return@forEach
                val parts = line.split(" | ")
                val screen = parts.firstOrNull { it.startsWith("screen=") }
                    ?.removePrefix("screen=")?.trim().orEmpty().ifBlank { "غير معروفة" }
                val dur = parts.firstOrNull { it.startsWith("dur=") }
                    ?.removePrefix("dur=")?.removeSuffix("ms")?.toLongOrNull() ?: return@forEach
                val acc = stats.getOrPut(screen) { Acc() }
                acc.count += 1
                acc.maxMs = maxOf(acc.maxMs, dur)
                acc.totalMs += dur
                acc.lastAt = 0L
            }
        }
    }
    private fun readTail(target: File): String {
        val length = target.length()
        val start = (length - TAIL_BYTES).coerceAtLeast(0L)
        val size = (length - start).toInt()
        if (size <= 0) return ""
        RandomAccessFile(target, "r").use { raf ->
            raf.seek(start)
            val bytes = ByteArray(size)
            raf.readFully(bytes)
            return String(bytes, Charsets.UTF_8)
        }
    }
}
