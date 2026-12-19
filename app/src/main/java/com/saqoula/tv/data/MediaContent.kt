package com.saqoula.tv.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import java.io.StringReader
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

    private val netLock = Any()
    private var etag: String? = null

    @Volatile
    private var cached: MediaCatalog? = null

    @Volatile
    private var cachedAt: Long = 0L

    @Volatile
    private var lastError: String? = null

    fun lastError(): String? = lastError

    /** 0.92.3: the refresh button clears the tag so the newest catalog is fetched. */
    fun resetRemote() {
        synchronized(netLock) { etag = null }
        cachedAt = 0L
    }

    private class Download(val notModified: Boolean, val body: String?)

    /** Loads the catalog: network first (when forced or memory expired), then the disk cache. */
    suspend fun load(context: Context, force: Boolean): MediaCatalog? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        DataCache.attach(app)
        val now = System.currentTimeMillis()
        val memory = cached
        if (!force && memory != null && now - cachedAt < 60_000L) return@withContext memory

        val reply = runCatching { download() }.getOrNull()
        if (reply != null && reply.notModified) {
            if (memory != null) {
                cachedAt = now
                lastError = null
                return@withContext memory
            }
        }
        val networkText = if (reply != null && !reply.notModified) reply.body else null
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
        } else if (reply == null) {
            lastError = "الشبكة مش متاحة"
        } else if (!reply.notModified) {
            lastError = "مش قادر أقرا الفهرس"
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

    private fun download(): Download {
        val connection = URL(REMOTE_URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Encoding", "gzip")
            connection.setRequestProperty("User-Agent", "SaqoulaTV/Android")
            val tag = synchronized(netLock) { etag }
            if (!tag.isNullOrBlank()) connection.setRequestProperty("If-None-Match", tag)
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return Download(true, null)
            if (code !in 200..299) throw IllegalStateException("HTTP " + code)
            val encoding = connection.getHeaderField("Content-Encoding").orEmpty()
            val stream = connection.inputStream
            val text = if (encoding.contains("gzip", ignoreCase = true)) {
                java.util.zip.GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
            val newTag = connection.getHeaderField("ETag")
            synchronized(netLock) {
                if (!newTag.isNullOrBlank()) etag = newTag
            }
            return Download(false, text)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    /**
     * 0.92.3: the catalog is 12.8MB with 37k episodes. It is streamed with JsonReader instead of
     * building a full JSONObject tree on a 1GB device, and episodes of unknown series are skipped.
     */
    private fun parse(text: String): MediaCatalog {
        val categories = ArrayList<MediaCategory>()
        val items = ArrayList<MediaItem>()
        val seriesIds = HashSet<String>()
        val episodes = LinkedHashMap<String, MutableList<MediaEpisode>>()
        var updated = ""
        val reader = JsonReader(StringReader(text))
        try {
            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "updated" -> updated = reader.text()
                    "categories" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val cat = readCategory(reader)
                            if (cat.type == "movies" || cat.type == "series" || cat.type == "animation") {
                                categories.add(cat)
                            }
                        }
                        reader.endArray()
                    }
                    "items" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val item = readItem(reader)
                            items.add(item)
                            if (item.id.isNotBlank()) seriesIds.add(item.id)
                        }
                        reader.endArray()
                    }
                    "episodes" -> {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val episode = readEpisode(reader) ?: continue
                            if (seriesIds.isNotEmpty() && episode.seriesId !in seriesIds) continue
                            episodes.getOrPut(episode.seriesId) { ArrayList() }.add(episode)
                        }
                        reader.endArray()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        } finally {
            runCatching { reader.close() }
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

    private fun readCategory(reader: JsonReader): MediaCategory {
        var id = ""
        var name = ""
        var type = ""
        var image = ""
        var order = 0
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.text()
                "name" -> name = reader.text()
                "type" -> type = reader.text()
                "image" -> image = reader.text()
                "order" -> order = reader.intValue()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return MediaCategory(id = id, name = name, type = type, image = image, order = order)
    }

    private fun readItem(reader: JsonReader): MediaItem {
        var id = ""
        var kind = "series"
        var name = ""
        var year = ""
        var poster = ""
        var backdrop = ""
        var overview = ""
        var genre = ""
        var rating = 0.0
        var categoryId = ""
        var language = ""
        var seasons = 0
        var episodeCount = 0
        var streams: List<MediaStream> = emptyList()
        var cast = ""
        var director = ""
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.text()
                "kind" -> kind = reader.text().ifBlank { "series" }
                "name" -> name = reader.text()
                "year" -> year = reader.text()
                "poster" -> poster = reader.text()
                "backdrop" -> backdrop = reader.text()
                "overview" -> overview = reader.text()
                "genre" -> genre = reader.text()
                "rating" -> rating = reader.dbl().takeIf { !it.isNaN() } ?: 0.0
                "category" -> categoryId = reader.text()
                "language" -> language = reader.text()
                "seasons" -> seasons = reader.intValue()
                "episodeCount" -> episodeCount = reader.intValue()
                "streams" -> streams = if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                    readStreams(reader)
                } else {
                    reader.skipValue()
                    emptyList()
                }
                "cast" -> cast = reader.text()
                "director" -> director = reader.text()
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return MediaItem(
            id = id,
            kind = kind,
            name = name,
            year = year,
            poster = poster,
            backdrop = backdrop,
            overview = overview,
            genre = genre,
            rating = rating,
            categoryId = categoryId,
            language = language,
            seasons = seasons,
            episodeCount = episodeCount,
            streams = streams,
            cast = cast,
            director = director,
        )
    }

    private fun readEpisode(reader: JsonReader): MediaEpisode? {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return null
        }
        reader.beginArray()
        val seriesId = if (reader.hasNext()) reader.text() else ""
        val name = if (reader.hasNext()) reader.text() else ""
        val season = if (reader.hasNext()) reader.intValue() else 0
        val episode = if (reader.hasNext()) reader.intValue() else 0
        val image = if (reader.hasNext()) reader.text() else ""
        val streams = if (reader.hasNext() && reader.peek() == JsonToken.BEGIN_ARRAY) {
            readStreams(reader)
        } else {
            if (reader.hasNext()) reader.skipValue()
            emptyList()
        }
        while (reader.hasNext()) reader.skipValue()
        reader.endArray()
        if (seriesId.isBlank() || streams.isEmpty()) return null
        return MediaEpisode(
            seriesId = seriesId,
            name = name,
            season = season,
            episode = episode,
            image = image,
            streams = streams,
        )
    }

    private fun readStreams(reader: JsonReader): List<MediaStream> {
        val out = ArrayList<MediaStream>(4)
        reader.beginArray()
        while (reader.hasNext()) {
            if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                reader.skipValue()
                continue
            }
            reader.beginArray()
            val quality = if (reader.hasNext()) reader.text() else ""
            val url = if (reader.hasNext()) reader.text() else ""
            while (reader.hasNext()) reader.skipValue()
            reader.endArray()
            if (url.startsWith("http")) out.add(MediaStream(quality.ifBlank { "تلقائي" }, url))
        }
        reader.endArray()
        return out
    }

    private fun JsonReader.text(): String = when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            ""
        }
        JsonToken.BEGIN_OBJECT, JsonToken.BEGIN_ARRAY -> {
            skipValue()
            ""
        }
        else -> nextString()
    }

    private fun JsonReader.intValue(): Int = when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            0
        }
        JsonToken.BEGIN_OBJECT, JsonToken.BEGIN_ARRAY -> {
            skipValue()
            0
        }
        else -> nextString().trim().toDoubleOrNull()?.toInt() ?: 0
    }

    private fun JsonReader.dbl(): Double = when (peek()) {
        JsonToken.NULL -> {
            nextNull()
            0.0
        }
        JsonToken.BEGIN_OBJECT, JsonToken.BEGIN_ARRAY -> {
            skipValue()
            0.0
        }
        else -> nextString().trim().toDoubleOrNull() ?: 0.0
    }
}
