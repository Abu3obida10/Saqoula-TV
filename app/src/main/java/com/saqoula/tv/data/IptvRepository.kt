package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** قناة واحدة من قايمة M3U. */
data class IptvChannel(
    val name: String,
    val group: String,
    val logo: String?,
    val url: String,
)

/** القايمة اللي اتحمّلت ومحفوظة على الجهاز. */
data class IptvPlaylist(
    val sourceUrl: String,
    val channels: List<IptvChannel>,
    val truncated: Boolean,
)

sealed class IptvResult {
    data class Ok(val playlist: IptvPlaylist) : IptvResult()
    data class Error(val message: String) : IptvResult()
}

const val IPTV_GENERAL_GROUP = "قنوات عامة"

/**
 * IPTV بدون أي بيانات في الريبو: الرابط بس هو اللي بيتحفظ (SharedPreferences)،
 * والقنوات المفكوكة كمان بتتخزن محليًا عشان تشتغل بدون نت بعد أول تحميل.
 * أقصى عدد قنوات بيتعرض 2000 والباقي بيتقص ويتبلّغ المستخدم.
 */
object IptvRepository {

    const val MAX_CHANNELS = 2000

    private const val PREFS = "saqoula_iptv"
    private const val KEY_URL = "playlist_url"
    private const val KEY_CHANNELS = "playlist_channels"
    private const val KEY_TRUNCATED = "playlist_truncated"
    private const val TIMEOUT_MS = 15_000

    private var cache: List<IptvChannel>? = null

    fun isSupportedUrl(raw: String): Boolean {
        val value = raw.trim().lowercase()
        return value.startsWith("http://") || value.startsWith("https://")
    }

    fun savedUrl(context: Context): String? =
        prefs(context).getString(KEY_URL, null)?.takeIf { it.isNotBlank() }

    fun savedTruncated(context: Context): Boolean = prefs(context).getBoolean(KEY_TRUNCATED, false)

    /** القنوات المحفوظة على الجهاز (بتتقرأ من الذاكرة بعد أول مرة). */
    fun channels(context: Context): List<IptvChannel> {
        cache?.let { return it }
        val raw = prefs(context).getString(KEY_CHANNELS, null)
        val list: List<IptvChannel> = if (raw.isNullOrBlank()) emptyList() else parseStored(raw)
        cache = list
        return list
    }

    /** تحميل القايمة من الشبكة على IO، وفكها، وحفظها محليًا. */
    suspend fun load(context: Context, rawUrl: String): IptvResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!isSupportedUrl(url)) {
            return@withContext IptvResult.Error("الرابط لازم يبدأ بـ http:// أو https://")
        }
        val body = download(url)
            ?: return@withContext IptvResult.Error(
                "مش قادر أحمّل القايمة. اتأكد من الرابط والإنترنت وجرّب تاني",
            )
        val parsed = parse(body)
        if (parsed.isEmpty()) {
            return@withContext IptvResult.Error("الملف ده مش قايمة M3U، أو مفيش قنوات فيه")
        }
        val truncated = parsed.size > MAX_CHANNELS
        val limited = parsed.take(MAX_CHANNELS)
        store(context, url, limited, truncated)
        IptvResult.Ok(IptvPlaylist(sourceUrl = url, channels = limited, truncated = truncated))
    }

    fun clear(context: Context) {
        cache = emptyList()
        prefs(context).edit()
            .remove(KEY_URL)
            .remove(KEY_CHANNELS)
            .remove(KEY_TRUNCATED)
            .apply()
    }

    /**
     * فك M3U: سطر #EXTINF فيه الاسم بعد آخر فاصلة و group-title و tvg-logo،
     * والسطر اللي بعده (اللي مش بيبدأ بـ #) هو رابط القناة.
     */
    fun parse(body: String): List<IptvChannel> {
        val result = ArrayList<IptvChannel>()
        var name: String? = null
        var group: String? = null
        var logo: String? = null
        for (rawLine in body.lineSequence()) {
            if (result.size > MAX_CHANNELS) break
            val line = rawLine.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    name = line.substringAfter(',', "").trim().ifBlank { null }
                    group = attribute(line, "group-title")
                    logo = attribute(line, "tvg-logo")
                }
                line.startsWith("#") -> Unit
                else -> {
                    val label = name
                        ?: line.substringAfterLast('/').substringBefore('?').ifBlank { null }
                    if (label != null) {
                        result.add(
                            IptvChannel(
                                name = label,
                                group = group ?: IPTV_GENERAL_GROUP,
                                logo = logo,
                                url = line,
                            ),
                        )
                    }
                    name = null
                    group = null
                    logo = null
                }
            }
        }
        return result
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

    private fun download(url: String): String? {
        var connection: HttpURLConnection? = null
        var stream: BufferedInputStream? = null
        return try {
            val opened = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            connection = opened
            if (opened.responseCode !in 200..299) {
                null
            } else {
                val input = BufferedInputStream(opened.inputStream)
                stream = input
                input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        } catch (error: Exception) {
            null
        } finally {
            runCatching { stream?.close() }
            runCatching { connection?.disconnect() }
        }
    }

    private fun store(context: Context, url: String, channels: List<IptvChannel>, truncated: Boolean) {
        val array = JSONArray()
        channels.forEach { channel ->
            array.put(
                JSONObject()
                    .put("n", channel.name)
                    .put("g", channel.group)
                    .put("l", channel.logo.orEmpty())
                    .put("u", channel.url),
            )
        }
        prefs(context).edit()
            .putString(KEY_URL, url)
            .putString(KEY_CHANNELS, array.toString())
            .putBoolean(KEY_TRUNCATED, truncated)
            .apply()
        cache = channels
    }

    private fun parseStored(raw: String): List<IptvChannel> = try {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val name = item.optString("n")
            val link = item.optString("u")
            if (name.isBlank() || link.isBlank()) {
                null
            } else {
                IptvChannel(
                    name = name,
                    group = item.optString("g").ifBlank { IPTV_GENERAL_GROUP },
                    logo = item.optString("l").ifBlank { null },
                    url = link,
                )
            }
        }
    } catch (error: Exception) {
        emptyList()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
