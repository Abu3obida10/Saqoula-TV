package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * هدف مرتبط بخبر — لما الخبر نفسه يكون عن هدف (news.json → goal).
 * لو فيه media_url الخبر بياخد زرار «شاهد الآن» على طول.
 */
data class NewsGoal(
    val playerAr: String? = null,
    val playerEn: String? = null,
    val minute: Int? = null,
    val team: String? = null,
    val teamEn: String? = null,
    val matchId: String? = null,
    val gameId: String? = null,
    val mediaUrl: String? = null,
    val postUrl: String? = null,
    val thumb: String? = null,
)

/** خبر واحد من docs/data/news.json — صفحة الخبر بتعرضه كامل (0.75.0). */
data class NewsItem(
    val title: String,
    val source: String?,
    val link: String?,
    val publishedAt: String?,
    val image: String?,
    /** نص الخبر الكامل لو الجمع حفظه (وإلا التطبيق بيجيبه وقت العرض). */
    val body: String? = null,
    val images: List<String> = emptyList(),
    val goal: NewsGoal? = null,
    val videoUrl: String? = null,
    val summaryUrl: String? = null,
    val videoId: String? = null,
)

/**
 * قراءة news.json بتاع scripts/collect_news.py: الجذر فيه items، وكل خبر فيه
 * title وsource وlink وpublished_at (وصورة اختيارية لو المصدر بعتها).
 *
 * 0.75.0: بقى بياخد كمان body/content (نص الخبر الكامل) وimages وgoal
 * لو وكيل البيانات كتبهم، عشان الخبر يتقرا جوه التطبيق من غير متصفح.
 */
object NewsFeed {

    private val locale = Locale("ar", "EG")
    private val dayFormat = DateTimeFormatter.ofPattern("d MMM", locale)

    fun parse(text: String): List<NewsItem> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val items: JSONArray = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("items") ?: return emptyList()
        }

        val now = Instant.now()
        val parsed = mutableListOf<Pair<NewsItem, Instant?>>()
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val title = arabicTitle(item) ?: continue
            val link = (item.optString("link").ifBlank { item.optString("url") }).trim().ifBlank { null }
            val imageUrls = imagesFrom(item)
            val image = imageUrls.firstOrNull()
            val videoUrl = textOf(item, "video_url", "video", "media_url")
            val summaryUrl = textOf(item, "summary_url", "summary_video_url")
            val videoId = textOf(item, "video_id")
            val goal = goalFrom(item.optJSONObject("goal"))
            val hasVideo = videoUrl != null || summaryUrl != null || videoId != null || goal?.mediaUrl != null
            if (link == null || image == null) continue
            if (!hasVideo && (title.contains("فيديو") || title.contains("بالفيديو"))) continue
            val publishedRaw = item.optString("published_at").trim().ifBlank { null }
            val moment = publishedRaw?.let { raw ->
                runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull()
                    ?: runCatching { Instant.parse(raw) }.getOrNull()
            }
            // آخر 48 ساعة بس؛ لو التاريخ مش مقروء بنسيبه (المصدر كتبه بدون وقت).
            if (moment != null && Duration.between(moment, now).toMinutes() > 48L * 60L) continue
            parsed += NewsItem(
                title = title,
                source = item.optString("source").trim().ifBlank { null },
                link = link,
                publishedAt = publishedRaw,
                image = image,
                body = textOf(item, "body_ar", "body", "content", "full_text", "article_text", "text")
                    ?: textOf(item, "summary_ar", "summary"),
                images = imageUrls,
                goal = goal,
                videoUrl = videoUrl,
                summaryUrl = summaryUrl,
                videoId = videoId,
            ) to moment
        }
        return parsed
            .sortedByDescending { (_, moment) -> moment?.toEpochMilli() ?: Long.MIN_VALUE }
            .map { (item, _) -> item }
    }

    /** العنوان العربي: title_ar الأول، وبعدين title لو عربي. مفيش إنجليزي في الشاشة. */
    private fun arabicTitle(item: JSONObject): String? {
        val preferred = textOf(item, "title_ar", "title") ?: return null
        return preferred.takeIf { hasArabic(it) }
    }

    private fun hasArabic(text: String): Boolean =
        text.any { character -> character in '\u0600'..'\u06FF' }

    private fun imagesFrom(item: JSONObject): List<String> {
        val images = mutableListOf<String>()
        item.optString("image").trim().takeIf { it.isNotEmpty() }?.let { images += it }
        runCatching { item.optJSONArray("images") }.getOrNull()?.let { array ->
            for (index in 0 until array.length()) {
                val value = array.optString(index).trim()
                if (value.isNotEmpty() && !images.contains(value)) images += value
            }
        }
        return images
    }

    private fun goalFrom(goal: JSONObject?): NewsGoal? {
        if (goal == null) return null
        val media = textOf(goal, "media_url", "video_url", "video", "file")
        val playerAr = textOf(goal, "player_ar", "scorer_ar", "player")
        val playerEn = textOf(goal, "player_en", "scorer_en")
        if (media == null && playerAr == null && playerEn == null) return null
        val minute = textOf(goal, "minute", "min")?.let { raw ->
            raw.toIntOrNull() ?: Regex("[0-9]{1,3}").find(raw)?.value?.toIntOrNull()
        }
        return NewsGoal(
            playerAr = playerAr,
            playerEn = playerEn,
            minute = minute,
            team = textOf(goal, "team", "team_ar"),
            teamEn = textOf(goal, "team_en"),
            matchId = textOf(goal, "match_id"),
            gameId = textOf(goal, "game_id"),
            mediaUrl = media,
            postUrl = textOf(goal, "post_url", "link", "url"),
            thumb = textOf(goal, "thumb", "thumbnail", "image"),
        )
    }

    private fun textOf(item: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (item.has(key) && !item.isNull(key)) {
                val value = item.optString(key).trim()
                if (value.isNotEmpty() && value != "null") return value
            }
        }
        return null
    }

    /** 0.89.x: أخبار كل فريق من news_by_team.json → teams.<اسم الفريق>[] */
    fun parseByTeam(text: String): Map<String, List<NewsItem>> {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
        val teams = root.optJSONObject("teams") ?: return emptyMap()
        val out = LinkedHashMap<String, List<NewsItem>>()
        val keys = teams.keys()
        while (keys.hasNext()) {
            val team = keys.next()
            val items = teams.optJSONArray(team) ?: continue
            val list = mutableListOf<NewsItem>()
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val title = arabicTitle(item) ?: continue
                val link = item.optString("link").trim().ifBlank { null }
                val imageUrls = imagesFrom(item)
                val image = imageUrls.firstOrNull()
                if (link == null || image == null) continue
                val videoUrl = textOf(item, "video_url", "video", "media_url")
                val summaryUrl = textOf(item, "summary_url", "summary_video_url")
                val videoId = textOf(item, "video_id")
                if (videoUrl == null && summaryUrl == null && videoId == null &&
                    (title.contains("فيديو") || title.contains("بالفيديو"))) continue
                list += NewsItem(
                    title = title,
                    source = item.optString("source").trim().ifBlank { null },
                    link = link,
                    publishedAt = item.optString("published_at").trim().ifBlank { null },
                    image = image,
                    body = textOf(item, "summary", "body", "content"),
                    images = imageUrls,
                    videoUrl = videoUrl,
                    summaryUrl = summaryUrl,
                    videoId = videoId,
                )
            }
            if (list.isNotEmpty()) {
                out[team] = list.sortedByDescending { it.publishedAt.orEmpty() }
            }
        }
        return out
    }

    /** الوقت النسبي بالمصري: «دلوقتي»، «من ساعتين»، «من 3 أيام». */
    fun relativeTime(publishedAt: String?, now: Instant = Instant.now()): String? {
        val raw = publishedAt ?: return null
        val moment = runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrNull() ?: return null
        val minutes = Duration.between(moment, now).toMinutes()
        return when {
            minutes < 1L -> "دلوقتي"
            minutes < 60L -> if (minutes == 1L) "من دقيقة" else "من $minutes دقيقة"
            else -> {
                val hours = minutes / 60L
                when {
                    hours < 24L -> when (hours) {
                        1L -> "من ساعة"
                        2L -> "من ساعتين"
                        else -> "من $hours ساعات"
                    }

                    else -> {
                        val days = hours / 24L
                        when {
                            days < 30L -> when (days) {
                                1L -> "من يوم"
                                2L -> "من يومين"
                                else -> "من $days أيام"
                            }

                            else -> runCatching {
                                dayFormat.format(moment.atZone(ZoneId.systemDefault()))
                            }.getOrNull()
                        }
                    }
                }
            }
        }
    }
}
