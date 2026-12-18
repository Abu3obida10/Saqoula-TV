package com.saqoula.tv.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * نتيجة اختبار حساب Xtream قبل الحفظ: بيانات الحساب لو شغال، أو سبب الفشل الحقيقي.
 * مفيش أي باسورد في أي رسالة، ومفيش أي كتابة على القرص — الاختبار قراءة بس.
 */
sealed class XtreamTest {

    data class Ok(
        val host: String,
        val user: String,
        val status: String,
        val expiresAtMs: Long,
        val liveChannels: Int,
        val categories: Int,
    ) : XtreamTest()

    data class Error(val message: String) : XtreamTest()
}

/**
 * عميل اختبار صغير لحساب Xtream: نداء واحد لـplayer_api.php (الدخول) + نداء القنوات
 * المباشرة لعدّها. مستقل عن XtreamSource عشان يقدر يشتغل قبل ما الحساب يتحفظ خالص —
 * لو الحساب غلط أو موقوف أو منتهي مفيش حاجة بتتكتب في سجل المصادر ولا في القرص.
 */
object XtreamProbe {

    private const val TIMEOUT_MS = 12_000
    private const val MAX_PROBE_BYTES = 6 * 1024 * 1024
    private const val USER_AGENT = "SaqoulaTV/0.65"

    const val SERVER_MESSAGE = "السيرفر مش رد — اتأكد من العنوان والإنترنت وجرّب تاني"
    const val LOGIN_MESSAGE = "بيانات الدخول غلط — اتأكد من اسم المستخدم وكلمة السر"
    const val SUSPENDED_MESSAGE = "الحساب موقوف — كلم مزوّد الخدمة"
    const val EXPIRED_MESSAGE = "انتهى الاشتراك — لازم تجدده الأول"
    const val BAD_DATA_MESSAGE = "السيرفر رد بحاجة مش مفهوم — جرّب تاني"
    const val EMPTY_MESSAGE = "الحساب مفيش فيه قنوات مباشرة"

    /** سطر جاهز للشاشة: «الحساب شغال · صلاحية لحد 2027-04-01 · 1,240 قناة · 36 جروب». */
    fun summary(ok: XtreamTest.Ok): String {
        val expiry = if (ok.expiresAtMs > 0L) {
            "صلاحية لحد ${dateOf(ok.expiresAtMs)}"
        } else {
            "صلاحية مش مذكورة"
        }
        val channelText = if (ok.liveChannels > 0) {
            "${count(ok.liveChannels)} قناة"
        } else {
            "عدد القنوات مش معروف"
        }
        val groupText = if (ok.categories > 0) " · ${count(ok.categories)} جروب" else ""
        return "الحساب شغال · $expiry · $channelText$groupText"
    }

    fun dateOf(millis: Long): String = runCatching {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    }.getOrDefault("مش متاح")

    private fun count(value: Int): String = String.format(Locale.US, "%,d", value)

    /**
     * اختبار الحساب: دخول + عدّ القنوات. بيرجع [XtreamTest.Ok] أو [XtreamTest.Error]
     * برسالة عربية واضحة (نفس رسايل XtreamSource عشان التجربة تبقى متسقة).
     */
    suspend fun test(rawHost: String, user: String, password: String): XtreamTest =
        withContext(Dispatchers.IO) {
            val host = XtreamSource.normalizeHost(rawHost)
            if (host.isBlank()) return@withContext XtreamTest.Error("اكتب عنوان السيرفر")
            if (user.isBlank() || password.isBlank()) {
                return@withContext XtreamTest.Error("اسم المستخدم وكلمة السر مطلوبين")
            }
            val encodedUser = pathEncode(user)
            val encodedPass = pathEncode(password)
            val base = "$host/player_api.php?username=$encodedUser&password=$encodedPass"
            val login = get(base)
            when {
                login.first == 0 -> return@withContext XtreamTest.Error(SERVER_MESSAGE)
                login.first == 401 || login.first == 403 -> {
                    return@withContext XtreamTest.Error(LOGIN_MESSAGE)
                }

                login.first !in 200..299 -> {
                    return@withContext XtreamTest.Error("السيرفر رد بخطأ (${login.first})")
                }
            }
            val root = runCatching { JSONObject(login.second ?: "") }.getOrNull()
                ?: return@withContext XtreamTest.Error(BAD_DATA_MESSAGE)
            val info = root.optJSONObject("user_info")
                ?: return@withContext XtreamTest.Error(LOGIN_MESSAGE)
            val auth = info.optInt("auth", 0)
            val status = info.optString("status").ifBlank { if (auth == 1) "Active" else "" }
            val expiresAtMs = epochMs(info.opt("exp_date"))
            if (auth != 1) return@withContext XtreamTest.Error(LOGIN_MESSAGE)
            if (status.equals("Disabled", true) || status.equals("Banned", true)) {
                return@withContext XtreamTest.Error(SUSPENDED_MESSAGE)
            }
            if (expiresAtMs in 1L until System.currentTimeMillis()) {
                return@withContext XtreamTest.Error(EXPIRED_MESSAGE)
            }

            var live = 0
            val categories = readArray(get("$base&action=get_live_categories")).length()
            val streams = get("$base&action=get_live_streams")
            if (streams.first in 200..299) {
                val array = readArray(streams)
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val type = item.optString("stream_type").ifBlank { "live" }
                    if (type.equals("live", true)) live += 1
                }
            }
            if (live <= 0 && categories <= 0) {
                return@withContext XtreamTest.Error(EMPTY_MESSAGE)
            }
            XtreamTest.Ok(
                host = host,
                user = user.trim(),
                status = status,
                expiresAtMs = expiresAtMs,
                liveChannels = live,
                categories = categories,
            )
        }

    private data class Http(val code: Int, val body: String?)

    private fun get(url: String): Pair<Int, String?> {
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
                if (code in 200..299) return last.code to last.body
                if (code !in 500..599) return last.code to last.body
            } catch (error: Exception) {
                last = Http(0, null)
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        return last.code to last.body
    }

    private fun readBody(input: InputStream): String? {
        val out = ByteArrayOutputStream(1 shl 16)
        val buffer = ByteArray(1 shl 16)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_PROBE_BYTES) return null
            out.write(buffer, 0, read)
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun readArray(http: Pair<Int, String?>): JSONArray {
        if (http.first !in 200..299) return JSONArray()
        val body = http.second ?: return JSONArray()
        return runCatching { JSONArray(body) }.getOrElse {
            runCatching { JSONObject(body).optJSONArray("data") ?: JSONArray() }
                .getOrDefault(JSONArray())
        }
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

    private fun pathEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)
}
