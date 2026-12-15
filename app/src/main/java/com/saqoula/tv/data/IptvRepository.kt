package com.saqoula.tv.data

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** قناة واحدة زي ما بتتعرض في القايمة. */
data class IptvChannel(
    val name: String,
    val group: String,
    val logo: String?,
    val url: String,
)

/** جروب في الفهرس وعدد القنوات اللي جواه. */
data class IptvGroup(val id: Int, val name: String, val count: Int)

/** ملخص الفهرس اللي على القرص. */
data class IptvSummary(
    val sourceUrl: String,
    val total: Int,
    val groups: List<IptvGroup>,
    val capped: Boolean,
    val builtAtMs: Long,
    val indexBytes: Long,
)

sealed class IptvBuildResult {
    data class Ok(val summary: IptvSummary) : IptvBuildResult()
    data class Error(val message: String) : IptvBuildResult()
}

/** صفحة من الفهرس: [hasMore] يعني فيه قنوات بعد كده. */
data class IptvPage(
    val channels: List<IptvChannel>,
    val hasMore: Boolean,
    val searchCapped: Boolean = false,
)

const val IPTV_GENERAL_GROUP = "قنوات عامة"

/**
 * 0.36.0 — فهرس IPTV على القرص بدل تحميل كل القنوات في الذاكرة.
 *
 * ليه: 800 ألف قناة مستحيل تتحمل في رام 1 جيجا / heap 192 ميجا. فالقايمة بتتقرا
 * **سطر بسطر** من الشبكة (BufferedReader/LineStream) وأثناء القراءة بنكتب تلات
 * ملفات على القرص في filesDir/iptv-index:
 *
 *  channels.dat  — كل قناة في سطر: الاسم \t الجروب \t اللوجو \t الرابط (UTF-8)
 *  channels.off  — إزاحة كل قناة جوه channels.dat (Long، 8 بايت لكل قناة)
 *  channels.gid  — رقم جروب كل قناة (Short، 2 بايت) — الفلترة بالجروب بتقرا الملف ده بس
 *  meta.json     — الرابط الأصلي، العدد، الجروبات وعدد قنوات كل جروب، وحالة السقف
 *
 * الصفحة بتتقري بـRandomAccessFile من الإزاحة، فالصفحة الواحدة (200 قناة) بتقرا
 * 200 إزاحة + 200 سطر بس من غير ما تلمس باقي القايمة. البحث بالاسم بيلف على
 * الملف بالتدريج (وبيبطل بعد أول 20 ألف نتيجة) وكل العمليات على Dispatchers.IO.
 * كل ملفات الفهرس بتتكتب على .tmp وبتتنقل في الآخر، وmeta.json بيتكتب آخر حاجة
 * عشان أي قراءة نص الطريق ترجع «مفيش قايمة» بدل فهرس مقطوع.
 */
object IptvRepository {

    const val MAX_CHANNELS = 800_000
    const val PAGE_SIZE = 200
    const val MAX_SEARCH_HITS = 20_000
    const val ALL_GROUPS = -1

    private const val MAX_GROUPS = 4000
    private const val PREFS = "saqoula_iptv"
    private const val DIR = "iptv-index"
    private const val DATA = "channels.dat"
    private const val OFFSETS = "channels.off"
    private const val GROUP_IDS = "channels.gid"
    private const val META = "meta.json"
    private const val PROGRESS_STEP_MS = 150L

    fun isSupportedUrl(raw: String): Boolean {
        val value = raw.trim().lowercase(Locale.ROOT)
        return value.startsWith("http://") || value.startsWith("https://")
    }

    /** ملخص الفهرس المحفوظ، أو null لو مفيش فهرس كامل على الجهاز. */
    fun summary(context: Context): IptvSummary? = runCatching {
        val dir = indexDir(context)
        val meta = File(dir, META)
        if (!meta.isFile) return null
        if (!File(dir, DATA).isFile) return null
        if (!File(dir, OFFSETS).isFile) return null
        if (!File(dir, GROUP_IDS).isFile) return null
        val json = JSONObject(meta.readText())
        val array = json.optJSONArray("groups") ?: JSONArray()
        val groups = ArrayList<IptvGroup>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            groups.add(
                IptvGroup(
                    id = index,
                    name = item.optString("n").ifBlank { IPTV_GENERAL_GROUP },
                    count = item.optInt("c"),
                ),
            )
        }
        IptvSummary(
            sourceUrl = json.optString("source_url"),
            total = json.optInt("total"),
            groups = groups,
            capped = json.optBoolean("capped"),
            builtAtMs = json.optLong("built_at_ms"),
            indexBytes = File(dir, DATA).length() + File(dir, OFFSETS).length() + File(dir, GROUP_IDS).length(),
        )
    }.getOrNull()

    fun savedUrl(context: Context): String? = summary(context)?.sourceUrl?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        runCatching {
            indexDir(context).listFiles()?.forEach { file -> file.delete() }
        }
        // نسخة 0.14–0.35 كانت بتحفظ القنوات في SharedPreferences — بنفضّيها كمان.
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    /**
     * تحميل القايمة من الشبكة وقراءتها سطر بسطر مع كتابة الفهرس على القرص.
     * [onProgress] بيتبعت من خيط IO: النسبة (أو -1 لو السيرفر مش باعت حجم) وعدد القنوات اللي اتقرأت.
     */
    suspend fun build(
        context: Context,
        rawUrl: String,
        onProgress: (percent: Int, channels: Int) -> Unit,
    ): IptvBuildResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!isSupportedUrl(url)) {
            return@withContext IptvBuildResult.Error("الرابط لازم يبدأ بـ http:// أو https://")
        }
        val dir = indexDir(context)
        val dataTmp = File(dir, "$DATA.tmp")
        val offsetsTmp = File(dir, "$OFFSETS.tmp")
        val groupsTmp = File(dir, "$GROUP_IDS.tmp")
        var connection: HttpURLConnection? = null
        var stream: InputStream? = null
        try {
            val opened = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV/0.36")
            }
            connection = opened
            val status = opened.responseCode
            if (status !in 200..299) {
                return@withContext IptvBuildResult.Error("السيرفر رد بخطأ ($status) — اتأكد من الرابط")
            }
            val totalBytes = opened.contentLengthLong
            val input = BufferedInputStream(opened.inputStream, 1 shl 16)
            stream = input
            val lines = LineStream(input)

            val dataOut = BufferedOutputStream(FileOutputStream(dataTmp), 1 shl 16)
            val offsetsOut = DataOutputStream(BufferedOutputStream(FileOutputStream(offsetsTmp), 1 shl 16))
            val groupsOut = DataOutputStream(BufferedOutputStream(FileOutputStream(groupsTmp), 1 shl 16))
            val groupIds = LinkedHashMap<String, Int>()
            val groupCounts = ArrayList<Int>()

            fun groupIdOf(name: String): Int {
                val existing = groupIds[name]
                if (existing != null) return existing
                val fallback = groupIds[IPTV_GENERAL_GROUP]
                if (fallback != null && groupIds.size >= MAX_GROUPS) return fallback
                val next = groupIds.size
                groupIds[name] = next
                groupCounts.add(0)
                return next
            }

            var recordCount = 0
            var dataOffset = 0L
            var capped = false
            var pendingName: String? = null
            var pendingLogo: String? = null
            var pendingGroup: String? = null
            var lastReport = 0L

            try {
                while (true) {
                    val rawLine = lines.nextLine() ?: break
                    val line = rawLine.trim()
                    if (line.isEmpty()) continue
                    if (line.startsWith("#EXTINF", ignoreCase = true)) {
                        pendingName = extinfName(line)
                        pendingGroup = attribute(line, "group-title")
                        pendingLogo = attribute(line, "tvg-logo")
                        continue
                    }
                    if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                        pendingGroup = line.substringAfter(':').trim().ifBlank { null }
                        continue
                    }
                    if (line.startsWith("#")) continue

                    val name = pendingName
                        ?: line.substringAfterLast('/').substringBefore('?').ifBlank { null }
                    if (name == null) {
                        pendingName = null
                        pendingLogo = null
                        pendingGroup = null
                        continue
                    }
                    val groupName = cleanup(pendingGroup).ifBlank { IPTV_GENERAL_GROUP }
                    val gid = groupIdOf(groupName)
                    groupCounts[gid] = groupCounts[gid] + 1

                    val record = buildString {
                        append(cleanup(name))
                        append('\t')
                        append(cleanup(groupName))
                        append('\t')
                        append(cleanup(pendingLogo))
                        append('\t')
                        append(cleanup(line))
                        append('\n')
                    }
                    val bytes = record.toByteArray(Charsets.UTF_8)
                    offsetsOut.writeLong(dataOffset)
                    groupsOut.writeShort(gid)
                    dataOut.write(bytes)
                    dataOffset += bytes.length
                    recordCount++

                    pendingName = null
                    pendingLogo = null
                    pendingGroup = null

                    if (recordCount >= MAX_CHANNELS) {
                        capped = true
                        break
                    }
                    if (recordCount % 500 == 0) {
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= PROGRESS_STEP_MS) {
                            lastReport = now
                            val percent = if (totalBytes > 0L) {
                                ((lines.bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 99)
                            } else {
                                -1
                            }
                            onProgress(percent, recordCount)
                        }
                    }
                }
                onProgress(if (totalBytes > 0L) 100 else -1, recordCount)
            } finally {
                runCatching { dataOut.flush() }
                runCatching { dataOut.close() }
                runCatching { offsetsOut.flush() }
                runCatching { offsetsOut.close() }
                runCatching { groupsOut.flush() }
                runCatching { groupsOut.close() }
            }

            if (recordCount == 0) {
                dataTmp.delete()
                offsetsTmp.delete()
                groupsTmp.delete()
                return@withContext IptvBuildResult.Error("الملف ده مش قايمة M3U، أو مفيش قنوات فيه")
            }

            val metaFile = File(dir, META)
            val groupsArray = JSONArray()
            groupIds.forEach { (name, id) ->
                groupsArray.put(JSONObject().put("n", name).put("c", groupCounts.getOrElse(id) { 0 }))
            }
            val meta = JSONObject()
                .put("source_url", url)
                .put("total", recordCount)
                .put("capped", capped)
                .put("built_at_ms", System.currentTimeMillis())
                .put("groups", groupsArray)

            val dataFile = File(dir, DATA)
            val offsetsFile = File(dir, OFFSETS)
            val groupsFile = File(dir, GROUP_IDS)
            metaFile.delete()
            dataFile.delete()
            offsetsFile.delete()
            groupsFile.delete()
            val moved = dataTmp.renameTo(dataFile) &&
                offsetsTmp.renameTo(offsetsFile) &&
                groupsTmp.renameTo(groupsFile)
            if (!moved) {
                return@withContext IptvBuildResult.Error("مش قادر أكتب الفهرس على الجهاز (مساحة؟)")
            }
            metaFile.writeText(meta.toString())
            val result = summary(context)
                ?: return@withContext IptvBuildResult.Error("الفهرس اتكتب بس مش قادر أقراه تاني")
            IptvBuildResult.Ok(result)
        } catch (error: Exception) {
            dataTmp.delete()
            offsetsTmp.delete()
            groupsTmp.delete()
            IptvBuildResult.Error("مش قادر أحمّل القايمة. اتأكد من الرابط والإنترنت وجرّب تاني")
        } finally {
            runCatching { stream?.close() }
            runCatching { connection?.disconnect() }
        }
    }

    /**
     * صفحة من الفهرس: [groupId] أو [ALL_GROUPS]، و[query] فاضي = بدون بحث.
     * [start] ترتيب أول قناة في الصفحة (مش رقم سطر الملف).
     */
    suspend fun page(
        context: Context,
        groupId: Int,
        query: String,
        start: Int,
        size: Int = PAGE_SIZE,
    ): IptvPage = withContext(Dispatchers.IO) {
        if (start < 0 || size <= 0) return@withContext IptvPage(emptyList(), false)
        val dir = indexDir(context)
        if (!File(dir, DATA).isFile || !File(dir, OFFSETS).isFile || !File(dir, GROUP_IDS).isFile) {
            return@withContext IptvPage(emptyList(), false)
        }
        runCatching {
            val wanted = query.trim()
            if (wanted.isEmpty()) {
                pageOfGroup(dir, groupId, start, size)
            } else {
                search(dir, groupId, wanted, start, size)
            }
        }.getOrElse { IptvPage(emptyList(), false) }
    }

    private fun pageOfGroup(dir: File, groupId: Int, start: Int, size: Int): IptvPage {
        val gids = DataInputStream(BufferedInputStream(FileInputStream(File(dir, GROUP_IDS)), 1 shl 16))
        val offsets = DataInputStream(BufferedInputStream(FileInputStream(File(dir, OFFSETS)), 1 shl 16))
        val data = RandomAccessFile(File(dir, DATA), "r")
        try {
            val picked = ArrayList<Long>(size)
            var matched = 0
            var hasMore = false
            while (true) {
                val gid = try {
                    gids.readUnsignedShort()
                } catch (error: EOFException) {
                    break
                }
                val offset = try {
                    offsets.readLong()
                } catch (error: EOFException) {
                    break
                }
                if (groupId != ALL_GROUPS && gid != groupId) continue
                if (matched >= start) {
                    if (picked.size >= size) {
                        hasMore = true
                        break
                    }
                    picked.add(offset)
                }
                matched++
            }
            val channels = ArrayList<IptvChannel>(picked.size)
            picked.forEach { offset ->
                readRecord(data, offset)?.let { channels.add(it) }
            }
            return IptvPage(channels, hasMore)
        } finally {
            runCatching { gids.close() }
            runCatching { offsets.close() }
            runCatching { data.close() }
        }
    }

    private fun search(dir: File, groupId: Int, query: String, start: Int, size: Int): IptvPage {
        val gids = DataInputStream(BufferedInputStream(FileInputStream(File(dir, GROUP_IDS)), 1 shl 16))
        val lines = LineStream(BufferedInputStream(FileInputStream(File(dir, DATA)), 1 shl 16))
        val needle = query.lowercase(Locale.ROOT)
        try {
            val result = ArrayList<IptvChannel>(size)
            var matched = 0
            var hasMore = false
            var capped = false
            while (true) {
                val gid = try {
                    gids.readUnsignedShort()
                } catch (error: EOFException) {
                    break
                }
                val line = lines.nextLine() ?: break
                if (groupId != ALL_GROUPS && gid != groupId) continue
                val name = line.substringBefore('\t')
                if (!name.lowercase(Locale.ROOT).contains(needle)) continue
                if (matched >= start) {
                    if (result.size >= size) {
                        hasMore = true
                        break
                    }
                    decodeRecord(line)?.let { result.add(it) }
                }
                matched++
                if (matched >= start + MAX_SEARCH_HITS) {
                    capped = true
                    break
                }
            }
            return IptvPage(result, hasMore, capped)
        } finally {
            runCatching { gids.close() }
            runCatching { lines.close() }
        }
    }

    private fun readRecord(file: RandomAccessFile, offset: Long): IptvChannel? = try {
        file.seek(offset)
        val out = ByteArrayOutputStream(256)
        val buffer = ByteArray(8 * 1024)
        var done = false
        while (!done) {
            val read = file.read(buffer, 0, buffer.size)
            if (read <= 0) break
            var end = -1
            for (index in 0 until read) {
                if (buffer[index] == '\n'.code.toByte()) {
                    end = index
                    break
                }
            }
            if (end >= 0) {
                out.write(buffer, 0, end)
                done = true
            } else {
                out.write(buffer, 0, read)
                if (out.size() > 64 * 1024) break
            }
        }
        decodeRecord(String(out.toByteArray(), Charsets.UTF_8))
    } catch (error: Exception) {
        null
    }

    private fun decodeRecord(line: String): IptvChannel? {
        val parts = line.split('\t')
        if (parts.size < 4) return null
        val name = parts[0].trim()
        val url = parts[3].trim()
        if (name.isEmpty() || url.isEmpty()) return null
        return IptvChannel(
            name = name,
            group = parts[1].trim().ifBlank { IPTV_GENERAL_GROUP },
            logo = parts[2].trim().ifBlank { null },
            url = url,
        )
    }

    /** اسم القناة في #EXTINF: آخر حاجة بعد آخر علامة تنصيص وبعدها فاصلة. */
    private fun extinfName(line: String): String? {
        val quote = line.lastIndexOf('"')
        val name = if (quote >= 0) {
            line.substring(quote + 1).removePrefix(",").trim()
        } else {
            line.substringAfter(',', "").trim()
        }
        return name.ifBlank { null }
    }

    private fun attribute(line: String, key: String): String? {
        val marker = "$key=\""
        val start = line.indexOf(marker, ignoreCase = true)
        if (start < 0) return null
        val from = start + marker.length
        val end = line.indexOf('"', from)
        if (end <= from) return null
        return line.substring(from, end).trim().ifBlank { null }
    }

    private fun cleanup(value: String?): String =
        value.orEmpty().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    private fun indexDir(context: Context): File =
        File(context.filesDir, DIR).apply { if (!isDirectory) mkdirs() }
}

/** قارئ سطور UTF-8 فوق InputStream بيعرف يعدّ البايتات اللي اتقرأت (للنسبة). */
private class LineStream(private val input: InputStream) {
    private val buffer = ByteArray(1 shl 16)
    private var position = 0
    private var limit = 0
    private val line = ByteArrayOutputStream(512)

    var bytesRead = 0L
        private set

    fun nextLine(): String? {
        line.reset()
        while (true) {
            if (position >= limit) {
                limit = input.read(buffer)
                position = 0
                if (limit <= 0) {
                    return if (line.size() > 0) String(line.toByteArray(), Charsets.UTF_8) else null
                }
                bytesRead += limit
            }
            val byte = buffer[position].toInt() and 0xFF
            position++
            if (byte == '\n'.code) return String(line.toByteArray(), Charsets.UTF_8)
            if (byte != '\r'.code) line.write(byte)
        }
    }

    fun close() {
        runCatching { input.close() }
    }
}
