package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** خبر واحد من docs/data/news.json — شاشة «الأخبار» بتعرضه كامل. */
data class NewsItem(
    val title: String,
    val source: String?,
    val link: String?,
    val publishedAt: String?,
    val image: String?,
)

/**
 * قراءة news.json بتاع scripts/collect_news.py: الجذر فيه items، وكل خبر فيه
 * title وsource وlink وpublished_at (وصورة اختيارية لو المصدر بعتها).
 * الشريط على الرئيسية كان بياخد العنوان لوحده؛ الشاشة الكاملة محتاجة المصدر
 * والوقت النسبي واللينك.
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

        val parsed = mutableListOf<NewsItem>()
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val title = item.optString("title").trim()
            if (title.isBlank()) continue
            parsed += NewsItem(
                title = title,
                source = item.optString("source").trim().ifBlank { null },
                link = item.optString("link").trim().ifBlank { null },
                publishedAt = item.optString("published_at").trim().ifBlank { null },
                image = item.optString("image").trim().ifBlank { null },
            )
        }
        return parsed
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
