package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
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
 * فهرس IPTV على القرص بدل تحميل كل القنوات في الذاكرة.
 *
 * القايمة بتتقرا **سطر بسطر** من الشبكة وأثناء القراءة بنكتب ملفات الفهرس:
 *
 *  channels.dat  — كل قناة في سطر: الاسم \t الجروب \t اللوجو \t الرابط (UTF-8)
 *  channels.off  — إزاحة كل قناة جوه channels.dat (Long، 8 بايت لكل قناة)
 *  channels.gid  — رقم جروب كل قناة (Short، 2 بايت) — الفلترة بالجروب بتقرا الملف ده بس
 *  meta.json     — الرابط الأصلي، العدد، الجروبات وعدد قنوات كل جروب، وحالة السقف
 *
 * من 0.50.0 كل مصدر (قائمة أو حساب Xtream) ليه مجلد فهرسه الخاص
 * filesDir/iptv-index/<id>/ — IptvSources هي اللي بتدير السجل والمجلدات — فالصفحات
 * بتتقري بمصدر محدد، والحذف والتحديث ما بيلمسش باقي القوايم.
 *
 * الصفحة بتتقري بـRandomAccessFile من الإزاحة، فالصفحة الواحدة (200 قناة) بتقرا
 * 200 إزاحة + 200 سطر بس. كل العمليات على Dispatchers.IO.
 */
object IptvRepository {

    const val MAX_CHANNELS = 1_500_000
    const val PAGE_SIZE = 200
    const val MAX_SEARCH_HITS = 20_000
    const val ALL_GROUPS = -1

    /** معرّف المصدر القديم (القائمة الواحدة اللي كانت على الجهاز). */
    const val LEGACY_SOURCE = "legacy"

    private const val MAX_GROUPS = 60_000
    private const val PREFS = "saqoula_iptv"
    private const val DATA = "channels.dat"
    private const val OFFSETS = "channels.off"
    private const val GROUP_IDS = "channels.gid"
    private const val META = "meta.json"
    private const val PROGRESS_STEP_MS = 150L

    // مفاتيح النسخة القديمة (0.14–0.35) — بتتقري في migrateLegacy() بس.
    private const val LEGACY_URL = "playlist_url"
    private const val LEGACY_CHANNELS = "playlist_channels"
    private const val LEGACY_TRUNCATED = "playlist_truncated"

    /** آخر ملخص ناجح لكل مصدر في نفس تشغيل التطبيق. */
    private val memo = HashMap<String, IptvSummary>()

    fun isSupportedUrl(raw: String): Boolean {
        val value = raw.trim().lowercase(Locale.ROOT)
        return value.startsWith("http://") || value.startsWith("https://")
    }

    /** ملخص فهرس مصدر واحد، أو null لو مفيش فهرس على الجهاز. */
    fun summary(context: Context, sourceId: String): IptvSummary? {
        val disk = readSummary(context, sourceId)
        if (disk != null) {
            synchronized(memo) { memo[sourceId] = disk }
            return disk
        }
        val cached = synchronized(memo) { memo[sourceId] } ?: return null
        val data = File(IptvSources.dir(context, sourceId), DATA)
        return if (data.isFile && data.length() > 0L) cached else null
    }

    /** المصدر الوحيد القديم. */
    fun summary(context: Context): IptvSummary? = summary(context, LEGACY_SOURCE)

    fun savedUrl(context: Context, sourceId: String): String? =
        summary(context, sourceId)?.sourceUrl?.takeIf { it.isNotBlank() }

    fun savedUrl(context: Context): String? = savedUrl(context, LEGACY_SOURCE)

    /**
     * القايمة القديمة من SharedPreferences «saqoula_iptv» بتتحول لفهرس على القرص
     * أول مرة (المصدر [sourceId]). بترجع الملخص اللي على القرص لو موجود.
     */
    fun restoreLegacy(context: Context, sourceId: String): IptvSummary? {
        summary(context, sourceId)?.let { return it }
        return runCatching { migrateLegacy(context, sourceId) }.getOrNull()
    }

    fun restoreLegacy(context: Context): IptvSummary? = restoreLegacy(context, LEGACY_SOURCE)

    /** حذف فهرس مصدر واحد بس — باقي القوايم زي ما هي. */
    fun clearSource(context: Context, sourceId: String) {
        synchronized(memo) { memo.remove(sourceId) }
        runCatching {
            IptvSources.dir(context, sourceId).listFiles()?.forEach { file -> file.delete() }
        }
    }

    /** النسخة القديمة: حذف القائمة الوحيدة اللي كانت على الجهاز. */
    fun clear(context: Context) {
        clearSource(context, LEGACY_SOURCE)
        runCatching { prefs(context).edit().clear().apply() }
    }

    /**
     * تحميل قايمة M3U وقراءتها سطر بسطر مع كتابة فهرس المصدر [sourceId].
     * [onProgress] بيتبعت من خيط IO: النسبة (أو -1 لو السيرفر مش باعت حجم) وعدد القنوات.
     */
    suspend fun build(
        context: Context,
        rawUrl: String,
        sourceId: String = LEGACY_SOURCE,
        onProgress: (percent: Int, channels: Int) -> Unit,
    ): IptvBuildResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!isSupportedUrl(url)) {
            return@withContext IptvBuildResult.Error("الرابط لازم يبدأ بـ http:// أو https://")
        }
        val dir = IptvSources.dir(context, sourceId)
        val dataTmp = File(dir, "$DATA.tmp")
        val offsetsTmp = File(dir, "$OFFSETS.tmp")
        val groupsTmp = File(dir, "$GROUP_IDS.tmp")
        val metaTmp = File(dir, "$META.tmp")
        var connection: HttpURLConnection? = null
        var stream: InputStream? = null
        try {
            val opened = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV/0.50")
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
            val offsetsOut =
                DataOutputStream(BufferedOutputStream(FileOutputStream(offsetsTmp), 1 shl 16))
            val groupsOut =
                DataOutputStream(BufferedOutputStream(FileOutputStream(groupsTmp), 1 shl 16))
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
                    dataOffset += bytes.size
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

            val metaFile = File(dir, META)
            val dataFile = File(dir, DATA)
            val offsetsFile = File(dir, OFFSETS)
            val groupsFile = File(dir, GROUP_IDS)
            // القديم بيتشال الأول عشان renameTo يقدر يستبدله.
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
            metaTmp.delete()
            metaTmp.writeText(meta.toString())
            if (!metaTmp.renameTo(metaFile)) {
                metaTmp.delete()
                return@withContext IptvBuildResult.Error("مش قادر أكتب الفهرس على الجهاز (مساحة؟)")
            }
            val result = readSummary(context, sourceId)
                ?: return@withContext IptvBuildResult.Error("الفهرس اتكتب بس مش قادر أقراه تاني")
            synchronized(memo) { memo[sourceId] = result }
            IptvBuildResult.Ok(result)
        } catch (error: Exception) {
            dataTmp.delete()
            offsetsTmp.delete()
            groupsTmp.delete()
            metaTmp.delete()
            IptvBuildResult.Error("مش قادر أحمّل القايمة. اتأكد من الرابط والإنترنت وجرّب تاني")
        } finally {
            runCatching { stream?.close() }
            runCatching { connection?.disconnect() }
        }
    }

    /** صفحة جروب واحد (أو [ALL_GROUPS]) من مصدر واحد. */
    suspend fun page(
        context: Context,
        sourceId: String,
        groupId: Int,
        query: String,
        start: Int,
        size: Int = PAGE_SIZE,
    ): IptvPage = page(
        context = context,
        sourceId = sourceId,
        groupIds = if (groupId == ALL_GROUPS) null else setOf(groupId),
        query = query,
        start = start,
        size = size,
    )

    /**
     * صفحة من فهرس مصدر واحد: [groupIds] فاضي (null) = كل القنوات، أو مجموعة جروبات.
     * [query] فاضي = بدون بحث. [start] ترتيب أول قناة في الصفحة.
     */
    suspend fun page(
        context: Context,
        sourceId: String,
        groupIds: Set<Int>?,
        query: String,
        start: Int,
        size: Int = PAGE_SIZE,
    ): IptvPage = withContext(Dispatchers.IO) {
        if (start < 0 || size <= 0) return@withContext IptvPage(emptyList(), false)
        if (groupIds != null && groupIds.isEmpty()) return@withContext IptvPage(emptyList(), false)
        val dir = IptvSources.dir(context, sourceId)
        if (!File(dir, DATA).isFile || !File(dir, OFFSETS).isFile || !File(dir, GROUP_IDS).isFile) {
            return@withContext IptvPage(emptyList(), false)
        }
        runCatching {
            val wanted = query.trim()
            if (wanted.isEmpty()) {
                pageOfGroups(dir, groupIds, start, size)
            } else {
                search(dir, groupIds, wanted, start, size)
            }
        }.getOrElse { IptvPage(emptyList(), false) }
    }

    /** النسخة القديمة — بتقرا المصدر الوحيد اللي كان على الجهاز. */
    suspend fun page(
        context: Context,
        groupId: Int,
        query: String,
        start: Int,
        size: Int = PAGE_SIZE,
    ): IptvPage = page(context, LEGACY_SOURCE, groupId, query, start, size)

    suspend fun page(
        context: Context,
        groupIds: Set<Int>?,
        query: String,
        start: Int,
        size: Int = PAGE_SIZE,
    ): IptvPage = page(context, LEGACY_SOURCE, groupIds, query, start, size)

    private fun pageOfGroups(dir: File, ids: Set<Int>?, start: Int, size: Int): IptvPage {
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
                if (ids != null && !ids.contains(gid)) continue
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

    private fun search(dir: File, ids: Set<Int>?, query: String, start: Int, size: Int): IptvPage {
        val gids = DataInputStream(BufferedInputStream(FileInputStream(File(dir, GROUP_IDS)), 1 shl 16))
        val lines = LineStream(BufferedInputStream(FileInputStream(File(dir, DATA)), 1 shl 16))
        val wanted = query.trim()
        val needle = wanted.lowercase(Locale.ROOT)
        val queryTokens = IptvSearch.tokens(wanted)
        try {
            val result = ArrayList<IptvChannel>(minOf(size, 4096))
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
                if (ids != null && !ids.contains(gid)) continue
                val name = line.substringBefore('\t')
                if (!IptvSearch.matches(name, wanted, queryTokens)) continue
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

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** قراءة ملخص فهرس مصدر من القرص — من غير الذاكرة (memo). */
    private fun readSummary(context: Context, sourceId: String): IptvSummary? = runCatching {
        val dir = IptvSources.dir(context, sourceId)
        val meta = File(dir, META)
        if (!meta.isFile || meta.length() == 0L) return null
        val data = File(dir, DATA)
        val offsets = File(dir, OFFSETS)
        val gids = File(dir, GROUP_IDS)
        if (!data.isFile || !offsets.isFile || !gids.isFile) return null
        val json = JSONObject(meta.readText())
        // Shown count = records actually in the index (offsets file: 8 bytes each).
        val indexedTotal = (offsets.length() / 8L).toInt()
        val total = if (indexedTotal > 0) indexedTotal else json.optInt("total")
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
        if (total <= 0 && groups.isEmpty()) return null
        IptvSummary(
            sourceUrl = json.optString("source_url"),
            total = total,
            groups = groups,
            capped = json.optBoolean("capped"),
            builtAtMs = json.optLong("built_at_ms"),
            indexBytes = data.length() + offsets.length() + gids.length(),
        )
    }.getOrNull()

    /**
     * النسخة القديمة كانت بتحفظ القنوات كـJSON في SharedPreferences «saqoula_iptv»
     * (سقف 2000 قناة). هنا بنقراها ونبني منها نفس فهرس القرص، فالقايمة اللي اتقرأت
     * قبل الترقية بتظهر على طول من غير ما المستخدم يعيد التحميل.
     */
    private fun migrateLegacy(context: Context, sourceId: String): IptvSummary? {
        val store = prefs(context)
        val raw = store.getString(LEGACY_CHANNELS, null)
        if (raw.isNullOrBlank()) return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        if (array.length() == 0) return null

        val dir = IptvSources.dir(context, sourceId)
        val dataTmp = File(dir, "$DATA.mig")
        val offsetsTmp = File(dir, "$OFFSETS.mig")
        val groupsTmp = File(dir, "$GROUP_IDS.mig")
        val metaTmp = File(dir, "$META.tmp")

        val groupIds = LinkedHashMap<String, Int>()
        val groupCounts = ArrayList<Int>()
        var recordCount = 0
        var dataOffset = 0L

        try {
            val dataOut = BufferedOutputStream(FileOutputStream(dataTmp), 1 shl 16)
            val offsetsOut =
                DataOutputStream(BufferedOutputStream(FileOutputStream(offsetsTmp), 1 shl 16))
            val groupsOut =
                DataOutputStream(BufferedOutputStream(FileOutputStream(groupsTmp), 1 shl 16))
            try {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val name = cleanup(item.optString("n"))
                    val url = cleanup(item.optString("u"))
                    if (name.isEmpty() || url.isEmpty()) continue
                    val groupName = cleanup(item.optString("g")).ifBlank { IPTV_GENERAL_GROUP }
                    var gid = groupIds[groupName]
                    if (gid == null) {
                        gid = groupIds.size
                        groupIds[groupName] = gid
                        groupCounts.add(0)
                    }
                    groupCounts[gid] = groupCounts[gid] + 1

                    val record = buildString {
                        append(name)
                        append('\t')
                        append(groupName)
                        append('\t')
                        append(cleanup(item.optString("l")))
                        append('\t')
                        append(url)
                        append('\n')
                    }
                    val bytes = record.toByteArray(Charsets.UTF_8)
                    offsetsOut.writeLong(dataOffset)
                    groupsOut.writeShort(gid)
                    dataOut.write(bytes)
                    dataOffset += bytes.size
                    recordCount++
                }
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
                return null
            }

            val groupsArray = JSONArray()
            groupIds.forEach { (name, id) ->
                groupsArray.put(JSONObject().put("n", name).put("c", groupCounts.getOrElse(id) { 0 }))
            }
            val meta = JSONObject()
                .put("source_url", store.getString(LEGACY_URL, "").orEmpty())
                .put("total", recordCount)
                .put("capped", store.getBoolean(LEGACY_TRUNCATED, false))
                .put("built_at_ms", legacyTimeMs(context))
                .put("groups", groupsArray)

            val metaFile = File(dir, META)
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
                dataTmp.delete()
                offsetsTmp.delete()
                groupsTmp.delete()
                return null
            }
            metaTmp.delete()
            metaTmp.writeText(meta.toString())
            if (!metaTmp.renameTo(metaFile)) {
                metaTmp.delete()
                return null
            }
            val result = readSummary(context, sourceId) ?: return null
            synchronized(memo) { memo[sourceId] = result }
            return result
        } catch (error: Exception) {
            dataTmp.delete()
            offsetsTmp.delete()
            groupsTmp.delete()
            metaTmp.delete()
            return null
        }
    }

    /** وقت آخر تعديل على تخزين النسخة القديمة — أقرب حاجة لـ«آخر تحديث:». */
    private fun legacyTimeMs(context: Context): Long {
        runCatching {
            val file = File(context.applicationInfo.dataDir, "shared_prefs/$PREFS.xml")
            if (file.isFile && file.lastModified() > 0L) return file.lastModified()
        }
        return System.currentTimeMillis()
    }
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
