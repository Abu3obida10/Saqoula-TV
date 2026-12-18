package com.saqoula.tv.ui

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.content.Context
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.Text
import com.saqoula.tv.data.ChannelHit
import com.saqoula.tv.data.ChannelIptvBridge
import com.saqoula.tv.data.ChannelMatch
import com.saqoula.tv.data.ChannelsCatalog
import com.saqoula.tv.data.IptvChannel
import com.saqoula.tv.data.IptvRow
import com.saqoula.tv.data.IptvSources
import com.saqoula.tv.data.PlayerSource
import com.saqoula.tv.data.SatelliteChannel
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged

/**
 * 0.73.0 — شاشة «القنوات» الكاملة.
 *
 * كل قنوات الأقمار اللي عندنا (917 قناة من docs/data) في شاشة واحدة: شعار واسم
 * وشارة القمر و«جسمة» التردد/القطبية/الترميز على سطر واحد، وزر **شاهد الآن** في
 * آخر الصف على الشمال بيدوّر على القناة في كل مصادر المستخدم مع بعض (كل حسابات
 * Xtream + كل قوايم M3U) عن طريق [ChannelIptvBridge]:
 *  - نسخة واحدة ← بتفتح على طول في المشغّل الداخلي.
 *  - أكتر من نسخة ← قايمة مرتبة 4K ← SD ومعاها المصدر.
 *  - مفيش ← «مش موجودة في قوايمك — أقرب نتائج» مع أقرب اللي في القوايم.
 *
 * البحث ذكي: بيطابق بالعربي أو الإنجليزي بعد التطبيع (شاهد/Shahid، بي إن/beIN،
 * أون/ON، ثمانية/Thmanyah، إس إس سي/SSC، إم بي سي/MBC، دي إم سي/DMC)، وبيتجاهل
 * اللاحقات (HD/FHD/4K/HEVC/+1)، والترتيب: تام ← جزئي ← أقرب. الفلترة على القمر
 * شريط واحد أفقي، والبحث فيه debounce 250ms عشان ما يعلقش على الجهاز.
 */

private val ChannelsHeaderHeight = 44.dp
private val ChannelsRowHeight = 56.dp
private val ChannelsLogoSize = 30.dp
private val ChannelsBarHeight = 30.dp

/** اللي بيحصل بعد ضغط «شاهد الآن». */
private sealed class WatchPanel {
    data class Picker(
        val label: String,
        val hits: List<ChannelHit>,
        val missing: Boolean,
    ) : WatchPanel()

    data class Playing(
        val hit: ChannelHit,
        val siblings: List<ChannelHit>,
    ) : WatchPanel()
}

@Composable
fun ChannelsScreen(
    initialFilter: String = "",
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var all by remember { mutableStateOf<List<SatelliteChannel>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var emptyCatalog by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf(initialFilter) }
    var query by remember { mutableStateOf(initialFilter) }
    var satellite by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var panel by remember { mutableStateOf<WatchPanel?>(null) }

    LaunchedEffect(attempt) {
        loading = true
        val loaded = runCatching {
            ChannelsCatalog.load(context, force = attempt > 0)
        }.getOrDefault(emptyList())
        all = loaded
        emptyCatalog = loaded.isEmpty()
        loading = false
    }

    // البحث مايعلقش: 250ms بعد آخر حرف.
    LaunchedEffect(raw) {
        if (raw == query) return@LaunchedEffect
        delay(250)
        query = raw
    }

    val filters = remember(all) { ChannelsCatalog.satellites(all) }
    val visible = remember(all, query, satellite) {
        ChannelsCatalog.visible(all, query, satellite)
    }

    val onWatch: (SatelliteChannel) -> Unit = { channel ->
        if (busyId == null) {
            busyId = channel.id
            scope.launch {
                val result = runCatching {
                    ChannelIptvBridge.lookup(context, channel.name, channel.nameEn)
                }.getOrDefault(ChannelMatch.NoSources)
                busyId = null
                panel = when (result) {
                    is ChannelMatch.Found -> when (result.hits.size) {
                        0 -> WatchPanel.Picker(channel.name, emptyList(), true)
                        1 -> WatchPanel.Playing(result.hits.first(), result.hits)
                        else -> WatchPanel.Picker(channel.name, result.hits, false)
                    }

                    is ChannelMatch.Missing ->
                        WatchPanel.Picker(channel.name, result.suggestions, true)

                    ChannelMatch.NoSources ->
                        WatchPanel.Picker(channel.name, emptyList(), true)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DeepNavy)) {
        val listState = rememberLazyListState()
        rememberTvListFocus(listState)
        val headerHidden = rememberHeaderHidden(listState)
        var headerPx by remember { mutableIntStateOf(0) }
        val headerDp = with(LocalDensity.current) { headerPx.toDp() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            when {
                loading -> Text(
                    text = "بنجيب القنوات…",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = headerDp),
                )

                emptyCatalog -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "قايمة القنوات مش واصلة — اتأكد من النت وجرب تاني",
                        color = Muted,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    ChannelsBackChip(label = "جرب تاني", onAction = { attempt += 1 })
                }

                visible.isEmpty() -> Text(
                    text = "مفيش قناة بالاسم ده — جرب اسم تاني",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = headerDp),
                )

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    contentPadding = PaddingValues(top = headerDp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(visible, key = { it.id }) { channel ->
                        ChannelCard(
                            channel = channel,
                            busy = busyId == channel.id,
                            onWatch = { onWatch(channel) },
                        )
                    }
                }
            }

        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 6.dp)
                .zIndex(1f)
                .onSizeChanged { headerPx = it.height }
                .collapseOnScroll(headerHidden)
                .background(DeepNavy),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ChannelsHeaderHeight)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ChannelsBackChip(label = "رجوع", onAction = onBack)
                Text(
                    text = "القنوات",
                    color = Gold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = headerCount(all, visible, filters.size),
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ChannelSearchField(value = raw, onValue = { raw = it })
            }

            if (filters.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ChannelsBarHeight)
                        .zIndex(1f)
                        .clipToBounds()
                        .background(DeepNavy),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "all") {
                        ChannelFilterChip(
                            label = "كل الأقمار",
                            selected = satellite == null,
                            onClick = { satellite = null },
                        )
                    }
                    items(filters, key = { it.satellite }) { filter ->
                        ChannelFilterChip(
                            label = filter.satellite + " " + countLabel(filter.count),
                            selected = satellite == filter.satellite,
                            onClick = {
                                satellite = if (satellite == filter.satellite) {
                                    null
                                } else {
                                    filter.satellite
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    when (val current = panel) {
        null -> Unit

        is WatchPanel.Playing -> ChannelsOverlay(onClose = { panel = null }) {
            val hit = current.hit
            TvPlayerScreen(
                title = channelArabicLabel(hit.name) ?: hit.name,
                subtitle = hitSubtitle(hit),
                url = IptvSources.playUrl(context, rowOf(hit)),
                isLive = true,
                onClose = { panel = null },
                sources = sourcesOf(context, hit, current.siblings),
                onOpenIptv = { panel = null },
            )
        }

        is WatchPanel.Picker -> ChannelsPicker(
            state = current,
            onPick = { hit -> panel = WatchPanel.Playing(hit, current.hits) },
            onClose = { panel = null },
        )
    }
}

private fun headerCount(
    all: List<SatelliteChannel>,
    visible: List<SatelliteChannel>,
    satellites: Int,
): String {
    if (all.isEmpty()) return ""
    val shown = ltr(String.format(Locale.US, "%,d", visible.size))
    val total = ltr(String.format(Locale.US, "%,d", all.size))
    val head = if (visible.size == all.size) total + " قناة" else shown + " من " + total + " قناة"
    return head + " • " + ltr(satellites.toString()) + " قمر"
}

private fun countLabel(count: Int): String = ltr("(" + count + ")")

// ------------------------------------------------------------------
// الصفوف والعناصر
// ------------------------------------------------------------------

@Composable
private fun ChannelCard(
    channel: SatelliteChannel,
    busy: Boolean,
    onWatch: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ChannelsRowHeight)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChannelMonogram(name = channel.name, focused = focused)
        Text(
            text = refLtr(channel.name),
            color = SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val satellite = channel.satellite
        if (!satellite.isNullOrBlank()) {
            ChannelInfoChip(label = satellite, strong = false)
        }
        val line = frequencyLine(channel)
        if (line != null) {
            ChannelInfoChip(label = line, strong = true)
        }
        WatchNowButton(
            busy = busy,
            onWatch = onWatch,
            onFocusChange = { focused = it },
        )
    }
}

private fun frequencyLine(channel: SatelliteChannel): String? {
    val parts = listOfNotNull(
        channel.frequency,
        channel.standard,
    ).filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    return parts.joinToString(" · ")
}

/** بديل شعار القناة: دايرة بحرف القناة الأول (مفيش لوجوهات في بيانات الأقمار). */
@Composable
private fun ChannelMonogram(name: String, focused: Boolean) {
    Box(
        modifier = Modifier
            .size(ChannelsLogoSize)
            .background(Gold.copy(alpha = if (focused) 0.30f else 0.16f), CircleShape)
            .border(1.dp, Gold.copy(alpha = if (focused) 0.9f else 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().take(1),
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** «جسمة» صغيرة: القمر أو التردد/القطبية/الترميز — على نفس سطر الاسم. */
@Composable
private fun ChannelInfoChip(label: String, strong: Boolean) {
    Box(
        modifier = Modifier
            .height(18.dp)
            .background(
                if (strong) Gold.copy(alpha = 0.14f) else Color(0xFF101A2B),
                RoundedCornerShape(4.dp),
            )
            .border(
                1.dp,
                if (strong) Gold.copy(alpha = 0.55f) else Line,
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = refLtr(label),
            color = if (strong) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun WatchNowButton(
    busy: Boolean,
    onWatch: () -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier
            .height(ChannelsBarHeight)
            .background(
                if (focused) Gold.copy(alpha = 0.24f) else CardNavyHigh,
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, Gold, shape)
            .onFocusChanged {
                focused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .focusable()
            .clickable { onWatch() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (busy) "بندور…" else "شاهد الآن",
            color = Gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ChannelFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(24.dp)
            .background(
                when {
                    selected -> Gold.copy(alpha = 0.22f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape,
            )
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = refLtr(label),
            color = if (selected) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ChannelsBackChip(label: String, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(24.dp)
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onAction() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------------
// خانة البحث
// ------------------------------------------------------------------

@Composable
private fun ChannelSearchField(value: String, onValue: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .widthIn(min = 260.dp, max = 520.dp)
            .height(ChannelsBarHeight)
            .background(if (focused) CardNavyHigh else Color(0xFF101A2B), shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "بحث",
            color = Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(
                color = SoftWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            cursorBrush = SolidColor(Gold),
            modifier = Modifier
                .weight(1f)
                .focusRequester(requester)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = "اسم القناة… عربي أو إنجليزي",
                            color = Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) {
            Text(
                text = "امسح",
                color = if (focused) Gold else Muted,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.clickable { onValue("") }.padding(2.dp),
            )
        }
    }
}

// ------------------------------------------------------------------
// حوارات «شاهد الآن»
// ------------------------------------------------------------------

@Composable
private fun ChannelsPicker(
    state: WatchPanel.Picker,
    onPick: (ChannelHit) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .background(CardNavy, RoundedCornerShape(8.dp))
                    .border(1.dp, Line, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = refLtr(channelArabicLabel(state.label) ?: state.label),
                    color = Gold,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (state.missing) {
                        "مش موجودة في قوايمك — أقرب نتائج"
                    } else {
                        state.hits.size.toString() + " نسخة — الأعلى جودة الأول"
                    },
                    color = if (state.missing) Muted else SoftWhite,
                    fontSize = 11.sp,
                    maxLines = 2,
                )
                if (state.hits.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(state.hits) { hit ->
                            ChannelHitRow(hit = hit, onPick = { onPick(hit) })
                        }
                    }
                } else {
                    Text(
                        text = "ضيف حساب Xtream أو قايمة M3U من شاشة IPTV الأول",
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 2,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DialogSmallButton(label = "قفل", onAction = onClose)
                }
            }
        }
    }
}

@Composable
private fun ChannelHitRow(hit: ChannelHit, onPick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onPick() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(14.dp)
                .background(Gold.copy(alpha = 0.18f), RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center,
        ) {
            val qualityLabel = hit.quality.label
            if (qualityLabel.isNotBlank()) {
                Text(
                    text = qualityLabel,
                    color = Gold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Text(
            text = refLtr(channelArabicLabel(hit.name) ?: hit.name),
            color = SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "#" + hit.sourceSlot + " " + hit.sourceName,
            color = Muted,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}

@Composable
private fun DialogSmallButton(label: String, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(22.dp)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, Gold, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onAction() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** حوار المشغل بيغطي الشاشة كلها — من غير حواف ولا أي جزء من الشاشة اللي ورا. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun ChannelsOverlay(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            runCatching {
                val window = (view.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    window.setLayout(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                    )
                    window.addFlags(
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    )
                    window.decorView.setPadding(0, 0, 0, 0)
                }
            }
            onDispose { }
        }
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF06090F))) {
            content()
        }
    }
}

private fun rowOf(hit: ChannelHit): IptvRow = IptvRow(
    channel = IptvChannel(
        name = hit.name,
        group = hit.group,
        logo = null,
        url = hit.url,
    ),
    sourceId = hit.sourceId,
    slot = hit.sourceSlot,
)

private fun hitSubtitle(hit: ChannelHit): String {
    val quality = hit.quality.label
    val head = if (quality.isBlank()) "" else quality + " • "
    return head + "المصدر #" + hit.sourceSlot + " " + hit.sourceName
}

private fun sourcesOf(
    context: Context,
    hit: ChannelHit,
    siblings: List<ChannelHit>,
): List<PlayerSource> {
    val list = ArrayList<PlayerSource>()
    val all = if (siblings.isEmpty()) listOf(hit) else siblings
    all.forEach { item ->
        val url = runCatching { IptvSources.playUrl(context, rowOf(item)) }.getOrNull()
        if (!url.isNullOrBlank() && list.none { it.url == url }) {
            val quality = item.quality.label
            val head = if (quality.isBlank()) "" else quality + " - "
            list.add(PlayerSource(head + "#" + item.sourceSlot + " " + item.sourceName, url))
        }
    }
    return list
}
