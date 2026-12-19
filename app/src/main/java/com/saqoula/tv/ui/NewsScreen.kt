package com.saqoula.tv.ui

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.GoalClip
import com.saqoula.tv.data.GoalClipsRepository
import com.saqoula.tv.data.GoalLink
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.data.asClip
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * شاشة «الأخبار» — كل أخبار news.json في قايمة واحدة.
 *
 * 0.67.0 — من الحافة للحافة: هامش 8dp أفقي وبلا حشو رأسي، الهيدر 44dp،
 * أول صف ملزوق تحت الهيدر، والقايمة weight(1f) بصفوف 44dp وخط 15sp
 * وصورة 34dp — تتشاف من بعيد على 55 بوصة.
 *
 * 0.75.0 — كل خبر فيه هدف بقى قدامه زرار «شاهد الآن»: ضغطة واحدة بتشغّل
 * الفيديو في مشغّل الأهداف الداخلي، من غير ما يفتح الخبر ولا متصفح.
 */
@Composable
fun NewsScreen(onBack: () -> Unit, onOpenArticle: (NewsItem) -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var clips by remember { mutableStateOf<List<GoalClip>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<GoalClip?>(null) }

    BackHandler {
        if (playing != null) playing = null else onBack()
    }

    LaunchedEffect(attempt) {
        loaded = false
        items = RemoteData.newsItems().orEmpty()
        clips = runCatching { GoalClipsRepository.all() }.getOrDefault(emptyList())
        loaded = true
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)
    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(FAITH_HEADER_DP.dp)
                        .align(Alignment.TopStart)
                        .zIndex(1f)
                        .collapseOnScroll(headerHidden)
                        .clipToBounds()
                        .background(DeepNavy),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الأخبار",
                            color = Gold,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        AutoSizeText(
                            text = if (items.isEmpty()) {
                                "آخر الأخبار الرياضية"
                            } else {
                                "${items.size} خبر • الأحدث فوق"
                            },
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                    FaithBackButton(onBack = onBack)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize(),
                ) {
                when {
                    items.isNotEmpty() -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(top = FAITH_HEADER_DP.dp, bottom = 2.dp),
                    ) {
                        itemsIndexed(items = items) { index, item ->
                            NewsRow(
                                item = item,
                                index = index,
                                clip = clipForNewsItem(item, clips),
                                onWatch = { clip -> playing = clip },
                                onWatchExternal = { url -> openVideoLink(context, url) },
                                onOpen = { onOpenArticle(item) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    loaded -> TvEmptyState(
                        icon = "🗞",
                        title = "مفيش أخبار واصلة لسه",
                        hint = "الأخبار بتتبنى كل نص ساعة من كووورة والجزيرة — لو النت فاصل هتظهر آخر نسخة محفوظة",
                        actionLabel = "حدّث البيانات",
                        onAction = { attempt += 1 },
                        tech = "news.json • ${items.size} خبر",
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(top = FAITH_HEADER_DP.dp),
                    )

                    else -> TvLoadingState(
                        label = "بنجيب الأخبار…",
                        rows = 7,
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(top = FAITH_HEADER_DP.dp),
                    )
                }

                FaithStatus(
                    text = if (items.isEmpty()) "بنحدّث…" else "${items.size} خبر • الأحدث فوق",
                )
                }
            }
        }

        val playingClip = playing
        if (playingClip != null) {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF05080F))) {
                GoalClipPlayerScreen(
                    clips = clips,
                    startClipId = playingClip.id,
                    onBack = { playing = null },
                )
            }
        }
    }
}

/** خبر فيه هدف: يا إما الهدف جاي معاه في news.json، يا إما بوست الهدف نفسه. */
private fun clipForNewsItem(item: NewsItem, clips: List<GoalClip>): GoalClip? {
    item.goal?.asClip(item.title, item.link)?.let { return it }
    item.directVideoUrl()?.let { url ->
        return GoalClip(
            id = "news-" + kotlin.math.abs((item.link ?: item.title).hashCode()),
            playerAr = item.title,
            postUrl = item.link,
            mediaUrl = url,
            thumb = item.image,
            channel = item.source,
        )
    }
    return GoalLink.clipForLink(clips, item.link)
}

private fun NewsItem.directVideoUrl(): String? =
    listOfNotNull(videoUrl, summaryUrl).firstOrNull { url ->
        val c = url.trim().lowercase(Locale.ROOT)
        c.startsWith("http") && (c.contains(".mp4") || c.contains(".m3u8") || c.contains(".webm") || c.contains(".mkv") || c.contains(".mov"))
    }

private fun NewsItem.externalVideoUrl(): String? {
    val id = videoId?.trim().orEmpty()
    if (id.isNotEmpty()) return "https://www.youtube.com/watch?v=" + id
    val urls = listOfNotNull(videoUrl, summaryUrl).map { it.trim() }.filter { it.isNotEmpty() }
    return urls.firstOrNull { u -> val c = u.lowercase(Locale.ROOT); c.startsWith("http") && (c.contains("youtube.com") || c.contains("youtu.be")) }
        ?: urls.firstOrNull { u -> u.lowercase(Locale.ROOT).startsWith("http") && directVideoUrl() == null }
}

private fun openVideoLink(context: Context, url: String) {
    val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(httpUrl(url))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
    if (!opened) openInBrowser(context, url)
}

private val NewsRowHeight = 44.dp
private val NewsThumb = 34.dp

@Composable
private fun NewsRow(
    item: NewsItem,
    index: Int,
    clip: GoalClip?,
    onWatch: (GoalClip) -> Unit,
    onWatchExternal: (String) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val relative = NewsFeed.relativeTime(item.publishedAt)
    // خبر من غير لينك مش بيكد التركيز على الفاضي: العنصر بيتعرض بس مش قابل للضغط.
    val canOpen = item.link != null
    val hasVideo = clip != null && clip.playable
    val playedClip = clip
    val externalVideo = remember(item) { item.externalVideoUrl() }

    Row(
        modifier = modifier
            .height(NewsRowHeight)
            .entranceStagger(index)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = canOpen) { onOpen() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item.image?.let { url ->
            RemoteImage(url = url, size = NewsThumb, letter = item.title)
        }
        AutoSizeText(
            text = item.title,
            color = SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            expand = true
        )
        if (hasVideo && playedClip != null) {
            WatchNowButton(compact = true, onClick = { onWatch(playedClip) })
        } else if (externalVideo != null) {
            WatchNowButton(compact = true, onClick = { onWatchExternal(externalVideo) })
        }
        item.source?.takeIf { it.isNotBlank() }?.let { source ->
            Text(
                text = source,
                color = Gold,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        if (relative != null) {
            Text(
                text = "• $relative",
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        if (focused && canOpen) {
            Text(
                text = "اقرأ ‹",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
