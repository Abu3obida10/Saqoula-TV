package com.saqoula.tv.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.92.2 — «أفلام ومسلسلات»: كتالوج المحتوى اللي بيتغذى من Mood TV Firestore.
 *
 * الفهرس بيتولّد في docs/data/media_content.json (سكربت scripts/sync_media_content.py
 * كل ساعة + قبله build)، والتطبيق بيجيبه من GitHub على فتح الشاشة، بيحفظه في كاش
 * القرص (DataCache) ويرجع له لو النت قطع، وبيعيد التحميل مع زرار التحديث وRefreshBus.
 */
data class MediaCategory(
    val id: String,
    val name: String,
    val type: String,
    val image: String,
    val order: Int,
)

data class MediaStream(val quality: String, val url: String)

data class MediaItem(
    val id: String,
    val kind: String,
    val name: String,
    val year: String,
    val poster: String,
    val backdrop: String,
    val overview: String,
    val genre: String,
    val rating: Double,
    val categoryId: String,
    val language: String,
    val seasons: Int,
    val episodeCount: Int,
    val streams: List<MediaStream>,
    val cast: String,
    val director: String,
)

data class MediaEpisode(
    val seriesId: String,
    val name: String,
    val season: Int,
    val episode: Int,
    val image: String,
    val streams: List<MediaStream>,
)

data class MediaCatalog(
    val updated: String,
    val categories: List<MediaCategory>,
    val items: List<MediaItem>,
    val episodesBySeries: Map<String, List<MediaEpisode>>,
) {
    val movies: Int get() = items.count { it.kind == "movie" }
    val series: Int get() = items.count { it.kind == "series" }
    val anime: Int get() = items.count { it.kind == "anime" }
    val episodeCount: Int get() = episodesBySeries.values.sumOf { it.size }
}

object MediaContentRepository {

    private const val CACHE_FILE = "media_content.json"

    const val REMOTE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/media_content.json"

    @Volatile
    private var cached: MediaCatalog? = null

    @Volatile
    private var cachedAt: Long = 0L

    @Volatile
    private var lastError: String? = null

    fun lastError(): String? = lastError

    /** بيحمّل الفهرس: الشبكة الأول (لو force أو انتهت صلاحية الذاكرة)، وبعدين الكاش. */
    suspend fun load(context: Context, force: Boolean): MediaCatalog? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        DataCache.attach(app)
        val now = System.currentTimeMillis()
        val memory = cached
        if (!force && memory != null && now - cachedAt < 60_000L) return@withContext memory

        val networkText = runCatching { download() }.getOrNull()
        if (!networkText.isNullOrBlank()) {
            val parsed = runCatching { parse(networkText) }.getOrNull()
            if (parsed != null) {
                DataCache.write(CACHE_FILE, networkText)
                cached = parsed
                cachedAt = now
                lastError = null
                return@withContext parsed
            }
            lastError = "مش قادر أقرا الفهرس"
        } else {
            lastError = "الشبكة مش متاحة"
        }

        if (memory != null) return@withContext memory
        val diskText = DataCache.read(CACHE_FILE)
        if (!diskText.isNullOrBlank()) {
            val parsed = runCatching { parse(diskText) }.getOrNull()
            if (parsed != null) {
                cached = parsed
                cachedAt = 0L
                return@withContext parsed
            }
        }
        null
    }

    private fun download(): String {
        val connection = URL(REMOTE_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "SaqoulaTV/Android")
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun parse(text: String): MediaCatalog {
        val root = JSONObject(text)
        val updated = root.optString("updated")

        val categories = ArrayList<MediaCategory>()
        val cats = root.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until cats.length()) {
            val obj = cats.optJSONObject(i) ?: continue
            val type = obj.optString("type")
            if (type != "movies" && type != "series" && type != "animation") continue
            categories.add(
                MediaCategory(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    type = type,
                    image = obj.optString("image"),
                    order = obj.optInt("order"),
                ),
            )
        }

        val items = ArrayList<MediaItem>()
        val arr = root.optJSONArray("items") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            items.add(
                MediaItem(
                    id = obj.optString("id"),
                    kind = obj.optString("kind", "series"),
                    name = obj.optString("name"),
                    year = obj.optString("year"),
                    poster = obj.optString("poster"),
                    backdrop = obj.optString("backdrop"),
                    overview = obj.optString("overview"),
                    genre = obj.optString("genre"),
                    rating = obj.optDouble("rating", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                    categoryId = obj.optString("category"),
                    language = obj.optString("language"),
                    seasons = obj.optInt("seasons"),
                    episodeCount = obj.optInt("episodeCount"),
                    streams = readStreams(obj.optJSONArray("streams")),
                    cast = obj.optString("cast"),
                    director = obj.optString("director"),
                ),
            )
        }

        val episodes = LinkedHashMap<String, MutableList<MediaEpisode>>()
        val eps = root.optJSONArray("episodes") ?: JSONArray()
        for (i in 0 until eps.length()) {
            val row = eps.optJSONArray(i) ?: continue
            if (row.length() < 6) continue
            val seriesId = row.optString(0)
            val qualitiesArray = row.optJSONArray(5) ?: continue
            val streams = ArrayList<MediaStream>()
            for (j in 0 until qualitiesArray.length()) {
                val pair = qualitiesArray.optJSONArray(j) ?: continue
                val quality = pair.optString(0)
                val url = pair.optString(1)
                if (url.startsWith("http")) streams.add(MediaStream(quality.ifBlank { "تلقائي" }, url))
            }
            if (streams.isEmpty() || seriesId.isBlank()) continue
            val episode = MediaEpisode(
                seriesId = seriesId,
                name = row.optString(1),
                season = row.optInt(2),
                episode = row.optInt(3),
                image = row.optString(4),
                streams = streams,
            )
            episodes.getOrPut(seriesId) { ArrayList() }.add(episode)
        }
        episodes.values.forEach { list ->
            list.sortWith(compareBy<MediaEpisode> { it.season }.thenBy { it.episode }.thenBy { it.name })
        }

        return MediaCatalog(
            updated = updated,
            categories = categories.sortedWith(compareBy<MediaCategory> { it.order }.thenBy { it.name }),
            items = items,
            episodesBySeries = episodes,
        )
    }

    private fun readStreams(arr: JSONArray?): List<MediaStream> {
        if (arr == null) return emptyList()
        val out = ArrayList<MediaStream>()
        for (i in 0 until arr.length()) {
            val pair = arr.optJSONArray(i) ?: continue
            val quality = pair.optString(0)
            val url = pair.optString(1)
            if (url.startsWith("http")) out.add(MediaStream(quality.ifBlank { "تلقائي" }, url))
        }
        return out
    }
}
