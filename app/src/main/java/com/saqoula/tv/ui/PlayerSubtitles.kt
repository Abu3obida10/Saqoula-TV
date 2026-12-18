package com.saqoula.tv.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration

/**
 * 0.58.3 — الترجمة الخارجية في المشغل من وركر صاحب المشروع:
 * بحث بيرجع أول 10 نتايج، واختيار بينزّل ملف SRT في الكاش وبيتربط بالميديا.
 * أي فشل (شبكة / ok=false / رد مش SRT) بيظهر «الترجمة مش متاحة دلوقتي».
 */

/** الرسالة الثابتة اللي طلبها صاحب المشروع بالحرف. */
const val SUBTITLE_UNAVAILABLE = "الترجمة مش متاحة دلوقتي"

private const val SUBS_BASE = "https://madrid-control.mostafahassan1582000.workers.dev"
private const val SUBS_TIMEOUT_MS = 8_000
private const val SUBS_MAX_RESULTS = 10

/** نتيجة بحث واحدة في وركر الترجمات. */
data class SubtitleHit(
    val fileId: String,
    val language: String?,
    val release: String?,
    val downloads: Int?,
    val movie: String?,
    val year: String?,
) {
    /** «عربي • 2019 • 12k» — سطر واحد للعرض. */
    fun label(): String {
        val parts = ArrayList<String>(3)
        language?.let { parts.add(it) }
        year?.let { parts.add(it) }
        downloads?.let { count ->
            parts.add(if (count >= 1000) (count / 1000).toString() + "k" else count.toString())
        }
        if (parts.isEmpty()) return fileId
        return parts.joinToString(" • ")
    }

    fun detail(): String? = release?.trim()?.takeUnless { it.isBlank() }
}

/** قراءة الوركر: البحث والتنزيل، كله على IO ومحصّن ضد أي استثناء. */
object SubtitleStore {

    suspend fun search(title: String): List<SubtitleHit> = withContext(Dispatchers.IO) {
        val clean = title.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val query = runCatching { URLEncoder.encode(clean, "UTF-8") }.getOrDefault("")
        if (query.isEmpty()) return@withContext emptyList()
        val body = getText(SUBS_BASE + "/subs/search?q=" + query)
            ?: return@withContext emptyList()
        val root = runCatching { JSONObject(body.trim()) }.getOrNull()
            ?: return@withContext emptyList()
        if (!root.optBoolean("ok", false)) return@withContext emptyList()
        val array = root.optJSONArray("items") ?: return@withContext emptyList()
        val hits = ArrayList<SubtitleHit>(array.length())
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index) ?: continue
            val id = row.optString("file_id").trim()
            if (id.isEmpty()) continue
            hits.add(
                SubtitleHit(
                    fileId = id,
                    language = textOrNull(row, "language"),
                    release = textOrNull(row, "release"),
                    downloads = row.optInt("downloads", -1).takeIf { it >= 0 },
                    movie = textOrNull(row, "movie"),
                    year = textOrNull(row, "year"),
                ),
            )
            if (hits.size >= SUBS_MAX_RESULTS) break
        }
        hits
    }

    /** بينزّل SRT ويحفظه في الكاش؛ أي رد مش SRT بيرجع null. */
    suspend fun download(context: Context, fileId: String): File? =
        withContext(Dispatchers.IO) {
            val body = getText(SUBS_BASE + "/subs/download?file_id=" + fileId)
                ?: return@withContext null
            val text = body.trim()
            if (!text.contains("-->") || !text.startsWith("1")) return@withContext null
            runCatching {
                val dir = File(context.cacheDir, "subs")
                dir.mkdirs()
                val safe = fileId.replace(Regex("[^A-Za-z0-9_.-]"), "_")
                val target = File(dir, "sub_" + safe + ".srt")
                target.writeText(text)
                target
            }.getOrNull()
        }

    private fun getText(link: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = SUBS_TIMEOUT_MS
                readTimeout = SUBS_TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV/0.58")
            }
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun textOrNull(item: JSONObject, key: String): String? {
        if (!item.has(key) || item.isNull(key)) return null
        val text = item.optString(key).trim()
        if (text.isEmpty() || text == "null") return null
        return text
    }
}

/** صف واحد في overlay الترجمة. */
private data class SubtitleRow(val title: String, val detail: String?)

/** عدد الصفوف: مسارات القناة (لو موجودة) + النتايج + إغلاق. */
fun subtitleRowCount(hits: List<SubtitleHit>, hasEmbedded: Boolean): Int =
    (if (hasEmbedded) 1 else 0) + hits.size + 1

/** overlay الترجمة — بيتحرك بالريموت من بره (selected) عشان مايتعارضش مع فوكس المشغل. */
@Composable
fun SubtitleOverlay(
    modifier: Modifier = Modifier,
    hits: List<SubtitleHit>,
    loading: Boolean,
    message: String?,
    embeddedLabel: String?,
    selected: Int,
) {
    val rows = ArrayList<SubtitleRow>(hits.size + 2)
    if (embeddedLabel != null) rows.add(SubtitleRow("ترجمة القناة", embeddedLabel))
    hits.forEach { hit -> rows.add(SubtitleRow(hit.label(), hit.detail())) }
    rows.add(SubtitleRow("إغلاق", null))

    // 0.90.44: اللوحة جوه حدود الشاشة دايمًا — ارتفاع أقصى من مقاس الشاشة الفعلي
    // والقايمة بتسكرول مع الاختيار عشان آخر صف يوصل له وما يطلعش برة.
    val maxHeight = (LocalConfiguration.current.screenHeightDp - 24).coerceAtLeast(180).dp
    val listState = rememberLazyListState()
    LaunchedEffect(selected, rows.size) {
        if (rows.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(selected.coerceIn(0, rows.lastIndex)) }
        }
    }

    Column(
        modifier = modifier
            .heightIn(max = maxHeight)
            .clipToBounds()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "الترجمة",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        when {
            loading -> Text(
                text = "بندوّر على ترجمة…",
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
            )

            message != null -> Text(
                text = message,
                color = SoftWhite,
                fontSize = 12.sp,
                maxLines = 2,
            )

            hits.isEmpty() -> Text(
                text = SUBTITLE_UNAVAILABLE,
                color = SoftWhite,
                fontSize = 12.sp,
                maxLines = 2,
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).clipToBounds(),
            contentPadding = PaddingValues(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(rows.size) { index ->
                val row = rows[index]
                val active = index == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (active) Gold.copy(alpha = 0.20f) else Color.Transparent,
                            RoundedCornerShape(SaqoulaRadius.Xs),
                        )
                        .border(
                            if (active) 1.dp else 0.dp,
                            if (active) Gold else Color.Transparent,
                            RoundedCornerShape(SaqoulaRadius.Xs),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AutoSizeText(
                        text = row.title,
                        color = if (active) Gold else SoftWhite,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f, fill = false),
                        expand = true
                    )
                    val detail = row.detail
                    if (detail != null) {
                        AutoSizeText(
                            text = detail,
                            color = Muted,
                            fontSize = 10.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                            expand = true
                        )
                    }
                }
            }
        }
        Text(
            text = "فوق/تحت للاختيار • OK للتأكيد • رجوع للإغلاق",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}
