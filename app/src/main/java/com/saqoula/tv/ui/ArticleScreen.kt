package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.GoalClip
import com.saqoula.tv.data.GoalClipsRepository
import com.saqoula.tv.data.GoalLink
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.data.asClip
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * اللينك ممكن ييجي من غير بروتوكول. الدالة دي بتحط https:// لوحده لو ناقص،
 * ومابتحطش أي حاجة لو اللينك أصلًا http أو https.
 */
internal fun httpUrl(link: String): String {
    val text = link.trim()
    return if (text.startsWith("http://") || text.startsWith("https://")) text else "https://" + text
}

/** لو مفيش متصفح على التلفزيون مفيش كراش — الضغطة بتتجاهل. */
internal fun openInBrowser(context: Context, link: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(httpUrl(link)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (error: Exception) {
        Unit
    }
}

/** خبر واحد جوه التطبيق: عنوان + مصدر + وقت + صورة + فقرات كاملة. */
internal data class ArticlePage(
    val paragraphs: List<String>,
    val image: String?,
)

private enum class ArticleState { LOADING, READY, FAILED }

/**
 * 0.75.0 — الخبر كامل جوه التطبيق (من غير ما يفتح صفحة).
 *
 * 1) لو الخبر في news.json وفيه `body` كامل: بيتعرض زي ما هو.
 * 2) لو اللينك بس: التطبيق بيجيب الصفحة بنفسه (HttpURLConnection) ويستخرج
 *    الفقرات (نفس فكرة Readability) ويعرضها — من غير فتح متصفح.
 * 3) النص 16sp بعرض الشاشة وسكرول رأسي عادي، مفيش سكرول أفقي.
 * 4) أي خبر فيه هدف: زرار «شاهد الآن» ويفتح المشغّل الداخلي على طول.
 * 5) «اقرأ في المتصفح» اختياري وفي آخر الصفحة خالص.
 */
@Composable
fun ArticleScreen(title: String, link: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val safeLink = remember(link) { httpUrl(link) }

    var item by remember(safeLink) { mutableStateOf<NewsItem?>(null) }
    var page by remember(safeLink) { mutableStateOf<ArticlePage?>(null) }
    var clips by remember(safeLink) { mutableStateOf<List<GoalClip>>(emptyList()) }
    var state by remember(safeLink) { mutableStateOf(ArticleState.LOADING) }
    var attempt by remember(safeLink) { mutableStateOf(0) }
    var playing by remember { mutableStateOf<GoalClip?>(null) }

    BackHandler {
        if (playing != null) playing = null else onBack()
    }

    LaunchedEffect(safeLink, attempt) {
        state = ArticleState.LOADING
        val news = runCatching { RemoteData.newsItems() }.getOrNull().orEmpty()
        val found = news.firstOrNull { normalLink(it.link) == normalLink(link) }
            ?: news.firstOrNull { it.title.trim() == title.trim() }
        item = found

        val allClips = runCatching { GoalClipsRepository.all() }.getOrDefault(emptyList())
        clips = allClips

        val inline = found?.body
            ?.let { ArticleText.paragraphsOf(it) }
            .orEmpty()
        if (inline.size >= 2) {
            page = ArticlePage(paragraphs = inline, image = found?.images?.firstOrNull())
            state = ArticleState.READY
            return@LaunchedEffect
        }

        val fetched = ArticleText.fetch(safeLink)
        if (fetched != null && fetched.paragraphs.isNotEmpty()) {
            page = fetched
            state = ArticleState.READY
        } else {
            state = ArticleState.FAILED
        }
    }

    val goalClip = remember(item, clips) {
        val opened = item
        opened?.goal?.asClip(opened.title, opened.link)
            ?: GoalLink.clipForLink(clips, opened?.link)
    }
    val playingClip = playing
    val heroImage = page?.image ?: item?.images?.firstOrNull()

    Box(modifier = Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        rememberTvListFocus(listState)
    GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
CollapsibleBand(listState = listState) {
                                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(1f)
                        .clipToBounds()
                        .background(DeepNavy)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ChipButton(label = "رجوع", onAction = onBack)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item?.title ?: title,
                            color = Gold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = articleMetaLine(item),
                            color = Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (goalClip != null && goalClip.playable) {
                        WatchNowButton(onClick = { playing = goalClip })
                    }
                }
                }

                when {
                    state == ArticleState.LOADING -> Text(
                        text = "بنجيب الخبر كامل…",
                        color = Muted,
                        fontSize = 14.sp,
                    )

                    state == ArticleState.FAILED -> Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        ErrorPanel(
                            title = "الخبر مش راضي يفتح",
                            message = "الموقع مش راضي يدّينا نص الخبر دلوقتي. جرّب تاني، أو افتحه في متصفح الجهاز من آخر الصفحة.",
                            onRetry = { attempt += 1 },
                            onDismiss = onBack,
                        )
                    }

                    else -> {
                        val current = page
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                            contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                        ) {
                            item(key = "headline") {
                                Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                                    Text(
                                        text = item?.title ?: title,
                                        color = SoftWhite,
                                        fontSize = 22.sp,
                                        lineHeight = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = articleMetaLine(item),
                                        color = Muted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            if (heroImage != null) {
                                item(key = "image") {
                                    ArticleHero(
                                        url = heroImage,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(200.dp),
                                    )
                                }
                            }
                            itemsIndexed(
                                items = current?.paragraphs.orEmpty(),
                                key = { index, _ -> "p$index" },
                            ) { _, paragraph ->
                                Text(
                                    text = paragraph,
                                    color = SoftWhite,
                                    fontSize = 16.sp,
                                    lineHeight = 27.sp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (goalClip != null) {
                                item(key = "goal") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = SaqoulaSpace.S4),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        if (goalClip.playable) {
                                            WatchNowButton(onClick = { playing = goalClip })
                                            Text(
                                                text = goalClip.titleLine(),
                                                color = Muted,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        } else {
                                            Text(
                                                text = "مفيش فيديو للهدف ده لسه — هيظهر أول ما ينزل",
                                                color = Muted,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            }
                            // «اقرأ في المتصفح» اختياري وفي الآخر خالص.
                            item(key = "browser") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                                ) {
                                    ChipButton(
                                        label = "اقرأ في المتصفح",
                                        onAction = { openInBrowser(context, safeLink) },
                                    )
                                }
                                Spacer(Modifier.height(SaqoulaSpace.S8))
                            }
                        }
                    }
                }
            }
        }

        if (playingClip != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF05080F)),
            ) {
                GoalClipPlayerScreen(
                    clips = listOfNotNull(goalClip) + clips,
                    startClipId = playingClip.id,
                    onBack = { playing = null },
                )
            }
        }
    }
}

@Composable
private fun ArticleHero(url: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { ArticleText.loadImage(url) }
        }
    }
    val image = bitmap
    Box(
        modifier = modifier
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M)),
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun articleMetaLine(item: NewsItem?): String {
    val parts = mutableListOf<String>()
    item?.source?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
    NewsFeed.relativeTime(item?.publishedAt)?.let { parts += it }
    if (parts.isEmpty()) parts += "قراءة جوه التطبيق"
    return parts.joinToString(" • ")
}

private fun normalLink(link: String?): String =
    link?.trim()
        ?.substringBefore('#')
        ?.substringBefore('?')
        ?.trimEnd('/')
        ?.lowercase()
        .orEmpty()

/**
 * استخراج نص الخبر من صفحة HTML من غير أي مكتبة: بنشيل السكربتات والستايل،
 * بنفضّل <article>، وبنجيب الفقرات <p> الطويلة، ولو مفيش بنقسّم النص لجمل.
 */
internal object ArticleText {

    private const val TIMEOUT_MS = 12_000
    private const val MAX_CHARS = 900_000
    private const val MIN_PARAGRAPH = 40
    private const val MAX_PARAGRAPHS = 80
    private const val MAX_IMAGE_PX = 900

    private val comment = Regex("<!--[\\s\\S]*?-->")
    private val dropTags = listOf(
        "script", "style", "noscript", "svg", "iframe", "form", "nav", "footer", "aside",
    )
    private val paragraphTag = Regex("<p[\\s>][\\s\\S]*?</p>", RegexOption.IGNORE_CASE)
    private val anyTag = Regex("<[^>]+>")
    private val spaces = Regex("\\s+")
    private val articleBlock = Regex("<article[\\s\\S]*?</article>", RegexOption.IGNORE_CASE)
    private val ogImageFirst = Regex(
        "<meta[^>]+(?:property|name)=[\"']og:image[\"'][^>]+content=[\"']([^\"']+)[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val ogImageSecond = Regex(
        "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']og:image[\"']",
        RegexOption.IGNORE_CASE,
    )
    private val sentenceSplit = Regex("(?<=[.!?؟])\\s+")

    /** فقرات من نص جاهز (body اللي جاي مع الخبر). */
    fun paragraphsOf(text: String): List<String> = text
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .split('\n')
        .map { it.trim() }
        .filter { it.length >= 2 }

    suspend fun fetch(link: String): ArticlePage? = withContext(Dispatchers.IO) {
        val html = download(link) ?: return@withContext null
        val page = fromHtml(html)
        if (page.paragraphs.isEmpty()) null else page
    }

    fun fromHtml(html: String): ArticlePage {
        var text = comment.replace(html.take(MAX_CHARS), " ")
        dropTags.forEach { tag ->
            text = Regex("<$tag[\\s\\S]*?</$tag>", RegexOption.IGNORE_CASE).replace(text, " ")
        }
        val image = (ogImageFirst.find(text) ?: ogImageSecond.find(text))
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.takeIf { it.startsWith("http") }

        val scope = articleBlock.find(text)?.value ?: text
        val paragraphs = LinkedHashSet<String>()
        paragraphTag.findAll(scope).forEach { match ->
            val clean = cleanHtml(match.value)
            if (clean.length >= MIN_PARAGRAPH) paragraphs += clean
        }
        val list = if (paragraphs.size >= 2) paragraphs.toList() else fallbackParagraphs(scope)
        return ArticlePage(paragraphs = list.take(MAX_PARAGRAPHS), image = image)
    }

    suspend fun loadImage(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!clean.startsWith("http")) return@withContext null
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(clean).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val bytes = connection.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > MAX_IMAGE_PX) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: return@withContext null
            bitmap.asImageBitmap()
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun download(link: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11) SaqoulaTV")
                setRequestProperty("Accept-Language", "ar,en;q=0.8")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { reader -> reader.readText() }
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun cleanHtml(chunk: String): String {
        val text = anyTag.replace(chunk, " ")
        return decodeEntities(text).replace(spaces, " ").trim()
    }

    private fun fallbackParagraphs(scope: String): List<String> {
        val plain = cleanHtml(scope)
        if (plain.length < 80) return emptyList()
        val result = mutableListOf<String>()
        val builder = StringBuilder()
        sentenceSplit.split(plain).forEach { sentence ->
            builder.append(sentence).append(' ')
            if (builder.length >= 220) {
                result += builder.toString().trim()
                builder.clear()
            }
        }
        if (builder.isNotBlank()) result += builder.toString().trim()
        return result.filter { it.length >= 60 }
    }

    private fun decodeEntities(text: String): String {
        var out = text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&hellip;", "…")
            .replace("&mdash;", " - ")
            .replace("&ndash;", "–")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull(16)?.let { code -> codePoint(code) } ?: match.value
        }
        out = Regex("&#([0-9]+);").replace(out) { match ->
            match.groupValues[1].toIntOrNull()?.let { code -> codePoint(code) } ?: match.value
        }
        return out
    }

    private fun codePoint(code: Int): String? =
        if (code in 1..0x10FFFF) runCatching { String(Character.toChars(code)) }.getOrNull() else null
}
