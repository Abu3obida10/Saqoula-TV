package com.saqoula.tv.data

import android.content.Context
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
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
 *   GET ...&action=get_live_streams&category_id=<id>     → قنوات الجروب
 *   الرابط النهائي: {host}/live/{user}/{pass}/{stream_id}.m3u8 (أو .ts حسب output)
 *
 * ليه جروب جروب مش نداء واحد: بعض الحسابات فيها عشرات الآلاف من القنوات، ورد واحد
 * بحجم 20 ميجا على جهاز برام 1 جيجا وheap 192 ميجا معناه خطر OutOfMemory. السحب
 * جروب جروب بيخلي الذاكرة ثابتة صغيرة، وبيعطينا عدّاد حقيقي للتقدم.
 *
 * مهلة 15 ثانية لكل نداء (اتصال وقراءة)، ومحاولة تانية لو الشبكة فصلت. كلمة السر
 * مش بتتكتب في الفهرس — الرابط بيتحفظ وفيه PWD_PLACEHOLDER وبتتبدل وقت التشغيل
 * من SecretVault، وما بتظهرش في أي رسالة خطأ.
 */
object XtreamSource {

    const val TIMEOUT_MS = 15_000

    private const val MAX_BODY_BYTES = 24 * 1024 * 1024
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

        val categories = readArray(get("$base&action=get_live_categories"))
        val groupNames = LinkedHashMap<String, String>()
        for (index in 0 until categories.length()) {
            val item = categories.optJSONObject(index) ?: continue
            val id = item.optString("category_id").trim()
            if (id.isEmpty()) continue
            groupNames[id] = item.optString("category_name").trim().ifBlank { IPTV_GENERAL_GROUP }
        }

        val consume: (JSONArray) -> Unit = { streams ->
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val type = item.optString("stream_type").ifBlank { "live" }
                if (!type.equals("live", true)) continue
                val streamId = item.optString("stream_id").trim().ifBlank {
                    item.optString("num").trim()
                }
                if (streamId.isEmpty()) continue
                val name = item.optString("name").trim().ifBlank { "قناة $streamId" }
                val group = groupNames[item.optString("category_id").trim()]
                    ?: IPTV_GENERAL_GROUP
                val logo = item.optString("stream_icon").trim().ifBlank { null }
                writer.add(name, group, logo, liveUrl(host, user, streamId, ext))
            }
        }

        try {
            if (groupNames.isEmpty()) {
                consume(readArray(get("$base&action=get_live_streams")))
                onProgress(95, writer.total)
            } else {
                var done = 0
                for (categoryId in groupNames.keys) {
                    val body = get(
                        "$base&action=get_live_streams&category_id=${pathEncode(categoryId)}",
                    )
                    if (body.code in 200..299) consume(readArray(body))
                    done += 1
                    onProgress((done * 95 / groupNames.size).coerceIn(0, 99), writer.total)
                }
            }
            // بعض السيرفرات بتتجاهل category_id — لو طلع صفر بنجرب من غير فلتر.
            if (writer.total == 0) {
                consume(readArray(get("$base&action=get_live_streams")))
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
}
