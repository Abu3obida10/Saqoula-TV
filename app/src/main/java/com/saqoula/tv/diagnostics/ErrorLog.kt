package com.saqoula.tv.diagnostics

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 0.60.0 — سجل أخطاء التطبيق على القرص.
 *
 * كل حاجة بتتكتب في `filesDir/logs/errors.log`:
 *  - أي كراش أو استثناء مش متوقع (UncaughtExceptionHandler)،
 *  - أي فشل شبكة أو JSON بيتسجل من محرّك «فحص النظام» (NET / JSON).
 *
 * الملف بحد 200 كيلوبايت: لما يعدّي، بيتنقل لـ`errors.old.log` (نسخة واحدة بس)
 * واللي بعدها بيبدأ ملف جديد — فالسجل عمره ما بيكبر بلا حد على جهاز برام 1 جيجا.
 *
 * الشاشة بتعرض آخر 20 سطر، وزرار «امسح السجل» بيفضي الملف.
 * كل الدوال آمنة على الخيوط وبتشتغل على IO.
 */
object ErrorLog {

    private const val DIR = "logs"
    private const val NAME = "errors.log"
    private const val ROTATED = "errors.old.log"

    /** الحد الأقصى لحجم الملف الواحد (200 كيلوبايت). */
    private const val MAX_BYTES = 200L * 1024L

    /** بنقرا آخر 64 كيلوبايت بس عشان نطلع آخر 20 سطر من غير ما نحمّل الملف كله. */
    private const val TAIL_BYTES = 64L * 1024L

    private const val PREFS = "saqoula_diagnostics"
    private const val KEY_LAST_CRASH = "last_crash"

    private val lock = Any()

    @Volatile
    private var file: File? = null

    /** وقت آخر كراش (ملي ثانية) — صفر لو مفيش. */
    @Volatile
    var lastCrashAt: Long = 0L
        private set

    /**
     * بيتنادى مرة واحدة من MainActivity.onCreate: بيفتح المجلد، بيقرا وقت آخر كراش،
     * وبيسجّل الـUncaughtExceptionHandler الجديد (والقديم بيتنادى بعده عشان
     * سلوك النظام الافتراضي ما يتغيّرش).
     */
    fun install(context: Context) {
        val dir = File(context.filesDir, DIR)
        runCatching { if (!dir.isDirectory) dir.mkdirs() }
        file = File(dir, NAME)

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        lastCrashAt = prefs.getLong(KEY_LAST_CRASH, 0L)

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val now = System.currentTimeMillis()
            write(
                tag = "CRASH",
                message = "في الخيط ${thread.name}: ${error.javaClass.name}: ${error.message}",
                error = error,
            )
            runCatching {
                prefs.edit().putLong(KEY_LAST_CRASH, now).apply()
                lastCrashAt = now
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** سطر عام في السجل. */
    fun log(tag: String, message: String, error: Throwable? = null) = write(tag, message, error)

    /** فشل شبكة: الرابط اللي فشل + سبب الفشل. */
    fun network(target: String, message: String, error: Throwable? = null) =
        write("NET", "$message — $target", error)

    /** فشل JSON: الملف اللي رجع مش سليم. */
    fun json(target: String, message: String) = write("JSON", "$message — $target", null)

    /** آخر [maxLines] سطر من السجل (الأحدث آخر حاجة في القايمة). */
    fun tail(maxLines: Int = 20): List<String> {
        val target = file ?: return emptyList()
        if (!target.isFile || target.length() == 0L) return emptyList()
        val text = synchronized(lock) {
            runCatching { readTail(target) }.getOrDefault("")
        }
        return text.split('\n')
            .map { it.trimEnd('\r') }
            .filter { it.isNotBlank() }
            .takeLast(maxLines)
    }

    /** حجم ملف السجل الحالي بالبايت. */
    fun sizeBytes(): Long = file?.let { if (it.isFile) it.length() else 0L } ?: 0L

    /** بيفضي السجل وبيصفّر علامة الكراش. */
    fun clear() {
        synchronized(lock) {
            file?.let { target ->
                runCatching { target.writeText("") }
                target.parentFile?.let { dir -> runCatching { File(dir, ROTATED).delete() } }
            }
        }
        lastCrashAt = 0L
    }

    // ------------------------------------------------------------------ داخلي

    private fun write(tag: String, message: String, error: Throwable?) {
        val target = file ?: return
        val line = buildString {
            append(SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date()))
            append(' ').append(tag).append(": ")
            append(message.replace('\n', ' ').trim())
            if (error != null) append(" | ").append(error.javaClass.simpleName)
            append('\n')
        }
        synchronized(lock) {
            runCatching {
                target.parentFile?.let { dir -> if (!dir.isDirectory) dir.mkdirs() }
                target.appendText(line)
                if (target.length() > MAX_BYTES) rotate(target)
            }
        }
    }

    /** بيلف الملف: القديم بيتنقل لـerrors.old.log (بيمسح اللي قبله) والجديد بيبدأ فاضي. */
    private fun rotate(target: File) {
        val dir = target.parentFile ?: return
        val old = File(dir, ROTATED)
        runCatching { old.delete() }
        val moved = runCatching { target.renameTo(old) }.getOrDefault(false)
        if (!moved || target.length() > MAX_BYTES) runCatching { target.writeText("") }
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
