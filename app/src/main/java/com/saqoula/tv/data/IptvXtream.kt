package com.saqoula.tv.data

import android.content.Context
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * كاتب فهرس IPTV بنفس صيغة IptvRepository بالحرف:
 *   channels.dat  — سطر لكل قناة: الاسم \t الجروب \t اللوجو \t الرابط
 *   channels.off  — إزاحة كل قناة (Long، 8 بايت)
 *   channels.gid  — رقم جروب كل قناة (Short، 2 بايت)
 *   meta.json     — الرابط، العدد، وقت البناء، الجروبات وعدد قنوات كل جروب
 *
 * ليه ملف منفصل: حساب Xtream بييجي من الـAPI على دفعات (جروب جروب) مش سطر بسطر
 * زي ملف M3U، فمحتاج كاتب بيضيف قناة قناة ويكمّل براحته. صيغة الملفات واحدة،
 * فالقارئ واحد للاتنين.
 *
 * كل حاجة بتتكتب على .tmp وبتتنقل في finish() — فلو التحميل قطع في النص، الفهرس
 * القديم بيفضل زي ما هو وما بيتكسرش.
 */
internal class IptvIndexWriter(private val dir: File) {

    private val dataTmp = File(dir, "$DATA.tmp")
    private val offsetsTmp = File(dir, "$OFFSETS.tmp")
    private val groupsTmp = File(dir, "$GROUP_IDS.tmp")
    private val dataOut = BufferedOutputStream(FileOutputStream(dataTmp), 1 shl 16)
    private val offsetsOut =
        DataOutputStream(BufferedOutputStream(FileOutputStream(offsetsTmp), 1 shl 16))
    private val groupsOut =
        DataOutputStream(BufferedOutputStream(FileOutputStream(groupsTmp), 1 shl 16))
    private val groupIds = LinkedHashMap<String, Int>()
    private val groupCounts = ArrayList<Int>()
    private var dataOffset = 0L
    private var closed = false

    var total = 0
        private set

    val groupCount: Int get() = groupIds.size

    fun add(name: String, group: String, logo: String?, url: String) {
        if (closed) return
        val gid = groupIdOf(group)
        groupCounts[gid] = groupCounts[gid] + 1
        val record = buildString {
            append(cleanup(name))
            append('\t')
            append(cleanup(group))
            append('\t')
            append(cleanup(logo))
            append('\t')
            append(cleanup(url))
            append('\n')
        }
        val bytes = record.toByteArray(Charsets.UTF_8)
        offsetsOut.writeLong(dataOffset)
        groupsOut.writeShort(gid)
        dataOut.write(bytes)
        dataOffset += bytes.size
        total++
    }

    /** بينقل الملفات مكانها ويكتب meta.json. بيرجع false لو القائمة فاضية أو النقل فشل. */
    fun finish(sourceUrl: String, capped: Boolean, extra: JSONObject? = null): Boolean {
        closeStreams()
        if (total <= 0) return false
        return runCatching {
            val groupsArray = JSONArray()
            groupIds.forEach { (name, id) ->
                groupsArray.put(JSONObject().put("n", name).put("c", groupCounts.getOrElse(id) { 0 }))
            }
            val meta = JSONObject()
                .put("source_url", sourceUrl)
                .put("total", total)
                .put("capped", capped)
                .put("built_at_ms", System.currentTimeMillis())
                .put("groups", groupsArray)
            if (extra != null) {
                for (key in extra.keys()) {
                    runCatching { meta.put(key, extra.get(key)) }
                }
            }
            val dataFile = File(dir, DATA)
            val offsetsFile = File(dir, OFFSETS)
            val groupsFile = File(dir, GROUP_IDS)
            val metaFile = File(dir, META)
            metaFile.delete()
            dataFile.delete()
            offsetsFile.delete()
            groupsFile.delete()
            val moved = dataTmp.renameTo(dataFile) &&
                offsetsTmp.renameTo(offsetsFile) &&
                groupsTmp.renameTo(groupsFile)
            if (!moved) return@runCatching false
            val metaTmp = File(dir, "$META.tmp")
            metaTmp.delete()
            metaTmp.writeText(meta.toString())
            if (!metaTmp.renameTo(metaFile)) {
                metaTmp.delete()
                return@runCatching false
            }
            true
        }.getOrDefault(false)
    }

    fun abort() {
        closeStreams()
        dataTmp.delete()
        offsetsTmp.delete()
        groupsTmp.delete()
    }

    private fun closeStreams() {
        if (closed) return
        closed = true
        runCatching { dataOut.flush() }
        runCatching { dataOut.close() }
        runCatching { offsetsOut.flush() }
        runCatching { offsetsOut.close() }
        runCatching { groupsOut.flush() }
        runCatching { groupsOut.close() }
    }

    private fun groupIdOf(name: String): Int {
        val clean = cleanup(name).ifBlank { IPTV_GENERAL_GROUP }
        groupIds[clean]?.let { return it }
        val fallback = groupIds[IPTV_GENERAL_GROUP]
        if (fallback != null && groupIds.size >= 4000) return fallback
        val next = groupIds.size
        groupIds[clean] = next
        groupCounts.add(0)
        return next
    }

    private fun cleanup(value: String?): String =
        value.orEmpty().replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    private companion object {
        const val DATA = "channels.dat"
        const val OFFSETS = "channels.off"
        const val GROUP_IDS = "channels.gid"
        const val META = "meta.json"
    }
}

/**
 * عميل Xtream Codes بالـAPI الرسمي:
 *   GET {host}/player_api.php?username=&password=       → user_info + server_info
 *   GET ...&action=get_live_categories                   → الجروبات
 *   GET ...&action=get_live_streams                      → كل القنوات
 *   GET ...&action=get_live_streams&category_id=<id>     → قنوات الجروب (احتياطي)
 *   الرابط النهائي: {host}/live/{user}/{pass}/{stream_id}.m3u8 (أو .ts حسب output)
 *
 * 0.90.30: النداء بقى get_live_streams مرة واحدة (من غير category_id) وبنقرا الرد
 * كـstream عنصر عنصر بدل ما نحمّل الرد كله في الذاكرة. كده:
 *  - كل القنوات بتيجي حتى اللي جروبها مش موجود في get_live_categories،
 *  - ومفيش سقف 24 ميجا بيرمي جروب كامل (كان أصل «عدد القنوات أقل من تطبيق التليفون»)،
 *  - والذاكرة ثابتة صغيرة على جهاز 1 جيجا رام.
 * لو النداء الكامل فشل أو رجع فاضي، بنرجع لطريقة جروب-جروب زي الأول.
 *
 * مهلة 15 ثانية لكل نداء (اتصال وقراءة)، ومحاولة تانية لو الشبكة فصلت. كلمة السر
 * مش بتتكتب في الفهرس — الرابط بيتحفظ وفيه PWD_PLACEHOLDER وبتتبدل وقت التشغيل
 * من SecretVault، وما بتظهرش في أي رسالة خطأ.
 */
object XtreamSource {

    const val TIMEOUT_MS = 15_000

    private const val MAX_BODY_BYTES = 32 * 1024 * 1024
    private const val MAX_ITEM_CHARS = 2 * 1024 * 1024
    private const val USER_AGENT = "SaqoulaTV/0.50"

    private const val SERVER_MESSAGE = "السيرفر مش رد — اتأكد من العنوان والإنترنت وجرّب تاني"
    private const val LOGIN_MESSAGE = "بيانات الدخول غلط — اتأكد من اسم المستخدم وكلمة السر"
    private const val SUSPENDED_MESSAGE = "الحساب موقوف — كلم مزوّد الخدمة"
    private const val EXPIRED_MESSAGE = "انتهى الاشتراك — لازم تجدده الأول"
    private const val BAD_DATA_MESSAGE = "السيرفر رد بحاجة مش مفهوم — جرّب تاني"
    private const val EMPTY_MESSAGE = "الحساب مفيش فيه قنوات مباشرة"
    private const val WRITE_FAILED = "مش قادر أكتب الفهرس على الجهاز (مساحة؟)"

    sealed class Result {
        data class Ok(
            val total: Int,
            val groups: Int,
            val expiresAtMs: Long,
            val status: String,
        ) : Result()

        data class Error(val message: String) : Result()
    }

    private data class Http(val code: Int, val body: String?)

    fun normalizeHost(raw: String): String {
        var host = raw.trim()
        if (host.isEmpty()) return host
        if (!host.startsWith("http://", true) && !host.startsWith("https://", true)) {
            host = "http://$host"
        }
        while (host.endsWith("/")) host = host.dropLast(1)
        return host
    }

    suspend fun index(
        context: Context,
        sourceId: String,
        rawHost: String,
        user: String,
        password: String,
        onProgress: (percent: Int, channels: Int) -> Unit,
    ): Result = withContext(Dispatchers.IO) {
        val host = normalizeHost(rawHost)
        if (host.isBlank()) return@withContext Result.Error("اكتب عنوان السيرفر")
        if (user.isBlank() || password.isBlank()) {
            return@withContext Result.Error("اسم المستخدم وكلمة السر مطلوبين")
        }
        val encodedUser = pathEncode(user)
        val encodedPass = pathEncode(password)
        val base = "$host/player_api.php?username=$encodedUser&password=$encodedPass"
        val login = get(base)
        when {
            login.code == 0 -> return@withContext Result.Error(SERVER_MESSAGE)
            login.code == 401 || login.code == 403 -> return@withContext Result.Error(LOGIN_MESSAGE)
            login.code !in 200..299 -> {
                return@withContext Result.Error("السيرفر رد بخطأ (${login.code})")
            }
        }
        val root = runCatching { JSONObject(login.body ?: "") }.getOrNull()
            ?: return@withContext Result.Error(BAD_DATA_MESSAGE)
        val info = root.optJSONObject("user_info")
            ?: return@withContext Result.Error(LOGIN_MESSAGE)
        val auth = info.optInt("auth", 0)
        val status = info.optString("status").ifBlank { if (auth == 1) "Active" else "" }
        val expiresAtMs = epochMs(info.opt("exp_date"))
        val ext = extFor(info.opt("allowed_output_formats"))
        if (auth != 1) return@withContext Result.Error(LOGIN_MESSAGE)
        if (status.equals("Disabled", true) || status.equals("Banned", true)) {
            return@withContext Result.Error(SUSPENDED_MESSAGE)
        }
        if (expiresAtMs in 1L until System.currentTimeMillis()) {
            return@withContext Result.Error(EXPIRED_MESSAGE)
        }

        val dir = IptvSources.dir(context, sourceId)
        val writer = runCatching { IptvIndexWriter(dir) }.getOrNull()
            ?: return@withContext Result.Error(WRITE_FAILED)

        val groupNames = LinkedHashMap<String, String>()
        streamArray("$base&action=get_live_categories") { item ->
            val id = item.optString("category_id").trim()
            if (id.isNotEmpty()) {
                groupNames[id] = item.optString("category_name").trim().ifBlank { IPTV_GENERAL_GROUP }
            }
        }

        val seen = HashSet<String>()
        var lastPercent = -1
        val report: (Int) -> Unit = { value ->
            val clamped = value.coerceIn(0, 99)
            if (clamped != lastPercent) {
                lastPercent = clamped
                runCatching { onProgress(clamped, writer.total) }
            }
        }

        val addStream: (JSONObject, String) -> Unit = { item, defaultGroup ->
            val type = item.optString("stream_type").trim().lowercase(Locale.ROOT)
            if (type == "radio") return@addStream
            val streamId = item.optString("stream_id").trim().ifBlank {
                item.optString("num").trim()
            }
            if (streamId.isEmpty() || !seen.add(streamId)) return@addStream
            val name = item.optString("name").trim().ifBlank { "قناة $streamId" }
            val group = groupNames[item.optString("category_id").trim()] ?: defaultGroup
            val logo = item.optString("stream_icon").trim().ifBlank { null }
            writer.add(name, group, logo, liveUrl(host, user, streamId, ext))
        }

        try {
            val liveHttp = streamArray(
                url = "$base&action=get_live_streams",
                onProgress = { percent -> report(percent * 80 / 100) },
            ) { item -> addStream(item, IPTV_GENERAL_GROUP) }

            // احتياطي: لو النداء الكامل فشل أو رجع فاضي، نجرب جروب جروب زي الأول.
            if (liveHttp.code !in 200..299 || writer.total == 0) {
                if (groupNames.isNotEmpty()) {
                    var done = 0
                    for ((categoryId, categoryName) in groupNames) {
                        val body = get(
                            "$base&action=get_live_streams&category_id=${pathEncode(categoryId)}",
                        )
                        if (body.code in 200..299) {
                            val streams = readArray(body)
                            for (index in 0 until streams.length()) {
                                streams.optJSONObject(index)?.let { item ->
                                    addStream(item, categoryName)
                                }
                            }
                        }
                        done += 1
                        report(80 + (done * 19 / groupNames.size))
                    }
                }
                if (writer.total == 0) {
                    val retry = get("$base&action=get_live_streams")
                    if (retry.code in 200..299) {
                        val streams = readArray(retry)
                        for (index in 0 until streams.length()) {
                            streams.optJSONObject(index)?.let { item ->
                                addStream(item, IPTV_GENERAL_GROUP)
                            }
                        }
                    }
                }
            }
            if (writer.total == 0) {
                writer.abort()
                return@withContext Result.Error(EMPTY_MESSAGE)
            }
            val extra = JSONObject()
                .put("kind", "xtream")
                .put("exp_date_ms", expiresAtMs)
                .put("status", status)
            val metaUrl = "xtream://" + host.removePrefix("http://").removePrefix("https://")
            if (!writer.finish(metaUrl, false, extra)) {
                writer.abort()
                return@withContext Result.Error(WRITE_FAILED)
            }
            onProgress(100, writer.total)
            Result.Ok(writer.total, writer.groupCount, expiresAtMs, status)
        } catch (cancel: CancellationException) {
            writer.abort()
            throw cancel
        } catch (error: Exception) {
            writer.abort()
            Result.Error(BAD_DATA_MESSAGE)
        }
    }

    private fun liveUrl(host: String, user: String, streamId: String, ext: String): String =
        "$host/live/${pathEncode(user)}/${IptvSources.PWD_PLACEHOLDER}/$streamId.$ext"

    private fun readArray(http: Http): JSONArray {
        if (http.code !in 200..299) return JSONArray()
        val body = http.body ?: return JSONArray()
        return runCatching { JSONArray(body) }.getOrElse {
            runCatching { JSONObject(body).optJSONArray("data") ?: JSONArray() }
                .getOrDefault(JSONArray())
        }
    }

    /**
     * قراءة رد الـAPI اللي هو array من objects عنصر عنصر من الـstream (من غير ما
     * الرد كله يتخزن في الذاكرة). لو الرد متغلّف في object زي {"data": [...]} بنقراه
     * كله بسقف 32 ميجا وناخد data. بيرجع Http بكود 0 لو القراءة نفسها فشلت.
     */
    internal fun parseJsonArray(
        reader: Reader,
        totalBytes: Long = -1L,
        bytesRead: () -> Long = { -1L },
        onProgress: (Int) -> Unit = {},
        onItem: (JSONObject) -> Unit,
    ): Boolean {
        val buffered = if (reader is BufferedReader) reader else BufferedReader(reader, 1 shl 16)
        var first = buffered.read()
        while (first >= 0 && first.toChar().isWhitespace()) first = buffered.read()
        if (first < 0) return false
        if (first.toChar() == '{') {
            val builder = StringBuilder()
            builder.append('{')
            val chunk = CharArray(1 shl 15)
            var total = 1
            while (true) {
                val read = buffered.read(chunk)
                if (read <= 0) break
                total += read
                if (total > MAX_BODY_BYTES) return false
                builder.append(chunk, 0, read)
            }
            val root = runCatching { JSONObject(builder.toString()) }.getOrNull() ?: return false
            val array = root.optJSONArray("data") ?: return false
            for (index in 0 until array.length()) {
                array.optJSONObject(index)?.let(onItem)
            }
            return true
        }
        if (first.toChar() != '[') return false
        val objectText = StringBuilder(512)
        var depth = 0
        var inString = false
        var escape = false
        val chunk = CharArray(1 shl 14)
        var processed = 0L
        var nextReport = 64 * 1024L
        while (true) {
            val read = buffered.read(chunk)
            if (read <= 0) break
            processed += read
            for (index in 0 until read) {
                val c = chunk[index]
                if (depth == 0) {
                    if (c == '{') {
                        depth = 1
                        inString = false
                        escape = false
                        objectText.setLength(0)
                        objectText.append(c)
                    }
                    continue
                }
                objectText.append(c)
                if (inString) {
                    when {
                        escape -> escape = false
                        c == '\\' -> escape = true
                        c == '"' -> inString = false
                    }
                    continue
                }
                when (c) {
                    '"' -> inString = true
                    '{', '[' -> depth++
                    '}', ']' -> {
                        depth--
                        if (depth == 0) {
                            val text = objectText.toString()
                            objectText.setLength(0)
                            if (c == '}') {
                                val obj = runCatching { JSONObject(text) }.getOrNull()
                                if (obj != null) onItem(obj)
                            }
                        }
                    }
                }
                if (objectText.length > MAX_ITEM_CHARS) {
                    objectText.setLength(0)
                    depth = 0
                    inString = false
                    escape = false
                }
            }
            if (processed >= nextReport) {
                nextReport = processed + 64 * 1024L
                if (totalBytes > 0L) {
                    val count = bytesRead()
                    val bytes = if (count > 0L) count else processed
                    onProgress(((bytes * 100L) / totalBytes).toInt().coerceIn(0, 99))
                }
            }
        }
        return true
    }

    private fun streamArray(
        url: String,
        onProgress: (Int) -> Unit = {},
        onItem: (JSONObject) -> Unit,
    ): Http {
        var last = Http(0, null)
        repeat(2) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    last = Http(code, null)
                    if (code !in 500..599) return last
                    return@repeat
                }
                val totalBytes = connection.contentLengthLong
                val counter = CountingInputStream(connection.inputStream)
                val ok = runCatching {
                    counter.use { stream ->
                        parseJsonArray(
                            reader = InputStreamReader(stream, Charsets.UTF_8),
                            totalBytes = totalBytes,
                            bytesRead = { counter.count },
                            onProgress = onProgress,
                            onItem = onItem,
                        )
                    }
                }.getOrDefault(false)
                if (!ok) {
                    last = Http(0, null)
                    return@repeat
                }
                return Http(code, null)
            } catch (error: Exception) {
                last = Http(0, null)
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        return last
    }

    private fun get(url: String): Http {
        var last = Http(0, null)
        repeat(2) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.use { readBody(it) }
                last = Http(code, body)
                if (code in 200..299) return last
                if (code !in 500..599) return last
            } catch (error: Exception) {
                last = Http(0, null)
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        return last
    }

    private fun readBody(input: InputStream): String? {
        val out = ByteArrayOutputStream(1 shl 16)
        val buffer = ByteArray(1 shl 16)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_BODY_BYTES) return null
            out.write(buffer, 0, read)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun epochMs(value: Any?): Long {
        val seconds = when (value) {
            null -> return 0L
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull() ?: return 0L
            else -> return 0L
        }
        return if (seconds <= 0L) 0L else seconds * 1000L
    }

    private fun extFor(formats: Any?): String {
        val values = when (formats) {
            is JSONArray -> (0 until formats.length()).mapNotNull { formats.optString(it) }
            is String -> listOf(formats)
            else -> emptyList()
        }.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        return when {
            values.contains("m3u8") -> "m3u8"
            values.contains("ts") -> "ts"
            values.isNotEmpty() -> values.first()
            else -> "m3u8"
        }
    }

    private fun pathEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)

    private class CountingInputStream(private val source: InputStream) : InputStream() {
        var count: Long = 0L
            private set

        override fun read(): Int {
            val value = source.read()
            if (value >= 0) count += 1
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val read = source.read(buffer, offset, length)
            if (read > 0) count += read
            return read
        }

        override fun close() {
            source.close()
        }
    }
}
