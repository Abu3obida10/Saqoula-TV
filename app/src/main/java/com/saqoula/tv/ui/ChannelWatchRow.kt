package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import android.content.Context
import android.view.WindowManager
import androidx.tv.material3.Text
import com.saqoula.tv.data.ChannelHit
import com.saqoula.tv.data.PlayerSource
import com.saqoula.tv.data.ChannelIptvBridge
import com.saqoula.tv.data.ChannelMatch
import com.saqoula.tv.data.IptvChannel
import com.saqoula.tv.data.IptvRow
import com.saqoula.tv.data.IptvSources
import com.saqoula.tv.data.cleanName
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.launch

/**
 * 0.61.0 — قناة المباراة بقت قابلة للضغط.
 *
 * كل صف هنا فيه عنصر فوكس مستقل لزر «شاهد» (زي باقي أزرار الشاشة — ممنوع فوكس جوه
 * فوكس): القناة نفسها عنصر، و«شاهد» عنصر تاني جنبها، والريموت بينقل بينهم بالعرض.
 *
 * الضغط على «شاهد» بيدوّر في فهرس IPTV (ChannelIptvBridge) على القناة:
 *  - نسخة واحدة ← بتفتح على طول في المشغّل.
 *  - أكتر من نسخة ← قائمة صغيرة (الجودة + الاسم + المصدر) مرتبة من الأعلى جودة للأقل.
 *  - مفيش ← «القناة مش موجودة في قوايمك — تقدر تضيف قائمة IPTV من الإعدادات» مع أقرب
 *    النتائج (لو فيه) وزر «افتح IPTV».
 *
 * والضغط على اسم القناة بيفتح شاشة IPTV على نفس الاسم (بحث جاهز).
 */

/** بيانات الحوار المفتوح دلوقتي على قناة واحدة. */
private sealed class WatchState {
    data class Picker(val label: String, val hits: List<ChannelHit>) : WatchState()
    data class Missing(val label: String, val hits: List<ChannelHit>) : WatchState()
    data class Playing(
        val hit: ChannelHit,
        val siblings: List<ChannelHit> = emptyList(),
    ) : WatchState()
    data class Browsing(val query: String) : WatchState()
}

private val WatchChipHeight = 20.dp
private val WatchRowHeight = 26.dp

/**
 * صف قناة في صفحة المباراة: اسم القناة (فوكس) + القمر/التردد + زر «شاهد» (فوكس).
 */
@Composable
internal fun ChannelWatchRow(
    name: String?,
    nameEn: String?,
    satellite: String?,
    modifier: Modifier = Modifier,
) {
    val label = channelArabicLabel(name) ?: cleanName(nameEn) ?: return
    WatchScaffold(name = name, nameEn = nameEn, label = label) { busy, onWatch, onBrowse ->
        Row(
            modifier = modifier.fillMaxWidth().height(WatchRowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChannelNameChip(label = label, onOpen = onBrowse)
            if (!satellite.isNullOrBlank()) {
                Text(
                    text = satellite,
                    color = Muted,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            WatchChip(busy = busy, onWatch = onWatch, compact = false)
        }
    }
}

/**
 * نسخة كارت المباراة: سطر واحد صغير — القمر/التردد 9sp + اسم القناة + «شاهد».
 * زر «شاهد» هو عنصر الفوكس هنا (الكارت نفسه بيفتح التفاصيل).
 */
@Composable
internal fun ChannelCardWatch(
    name: String?,
    nameEn: String?,
    satellite: String?,
    modifier: Modifier = Modifier,
) {
    val label = channelArabicLabel(name) ?: cleanName(nameEn) ?: return
    WatchScaffold(name = name, nameEn = nameEn, label = label) { busy, onWatch, _ ->
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!satellite.isNullOrBlank()) {
                Text(
                    text = satellite,
                    color = Muted.copy(alpha = 0.9f),
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
            }
            Text(
                text = refLtr(label),
                color = Color(0xFFD9A54A),
                fontSize = 10.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 110.dp),
            )
            WatchChip(busy = busy, onWatch = onWatch, compact = true)
        }
    }
}

// ------------------------------------------------------------------
// الهيكل: الحالة + الحوارات
// ------------------------------------------------------------------

@Composable
private fun WatchScaffold(
    name: String?,
    nameEn: String?,
    label: String,
    content: @Composable (busy: Boolean, onWatch: () -> Unit, onBrowse: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember(label) { mutableStateOf<WatchState?>(null) }
    var busy by remember(label) { mutableStateOf(false) }

    // فهرس القوايم بيتبني مرة واحدة عند فتح الشاشة، مش مع كل ضغطة.
    LaunchedEffect(name, nameEn) { ChannelIptvBridge.prepare(context) }

    val browse: () -> Unit = { state = WatchState.Browsing(label) }

    val watch: () -> Unit = {
        if (!busy) {
            busy = true
            scope.launch {
                val found = runCatching {
                    ChannelIptvBridge.lookup(context, name, nameEn)
                }.getOrDefault(ChannelMatch.NoSources)
                busy = false
                state = when (found) {
                    is ChannelMatch.Found ->
                        if (found.hits.size == 1) {
                            WatchState.Playing(found.hits.first(), found.hits)
                        } else {
                            WatchState.Picker(label, found.hits)
                        }

                    is ChannelMatch.Missing -> WatchState.Missing(label, found.suggestions)
                    ChannelMatch.NoSources -> WatchState.Missing(label, emptyList())
                }
            }
        }
    }

    content(busy, watch, browse)

    when (val current = state) {
        null -> Unit

        // 0.81.0: المشغل بقى شاشة route كاملة في MainActivity — مفيش Dialog ولا overlay
        // حوالين البث، فمافيش حواف ولا تعديل نافذة بيقطع الصورة.
        is WatchState.Playing -> {
            val hit = current.hit
            LaunchedEffect(hit) {
                PlayerLaunch.open(playerRequestOf(context, hit, current.siblings))
            }
        }

        is WatchState.Picker -> PickerDialog(
            state = current,
            onPick = { hit -> state = WatchState.Playing(hit, current.hits) },
            onClose = { state = null },
        )

        is WatchState.Missing -> MissingDialog(
            state = current,
            onPick = { hit -> state = WatchState.Playing(hit, emptyList()) },
            onOpenIptv = { state = WatchState.Browsing(current.label) },
            onClose = { state = null },
        )

        is WatchState.Browsing -> FullScreenOverlay(onClose = { state = null }) {
            IptvScreen(onBack = { state = null }, initialQuery = current.query)
        }
    }
}

/** 0.81.0: طلب فتح المشغل كشاشة كاملة — الرابط وكل المصادر بتتحسب مرة واحدة هنا. */
private fun playerRequestOf(
    context: Context,
    hit: ChannelHit,
    siblings: List<ChannelHit>,
): PlayerRequest = PlayerRequest(
    title = channelArabicLabel(hit.name) ?: hit.name,
    url = IptvSources.playUrl(context, rowOf(hit)),
    subtitle = hitSubtitle(hit),
    isLive = true,
    sources = sourcesOf(context, hit, siblings),
)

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
    val head = if (quality.isBlank()) "" else "$quality • "
    return head + "المصدر " + hit.sourceNumberLabel() + " " + hit.sourceName
}

private fun ChannelHit.sourceNumberLabel(): String = "#" + sourceSlot

// ------------------------------------------------------------------
// عناصر صغيرة
// ------------------------------------------------------------------

/** اسم القناة — عنصر فوكس مستقل، والضغط بيفتح IPTV على نفس الاسم. */
@Composable
private fun ChannelNameChip(label: String, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .height(WatchChipHeight)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = refLtr(label),
            color = if (focused) Gold else SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 130.dp),
        )
    }
}

/** زر «شاهد» — عنصر فوكس مستقل جنب اسم القناة. */
@Composable
private fun WatchChip(
    busy: Boolean,
    onWatch: () -> Unit,
    compact: Boolean,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(if (compact) 16.dp else WatchChipHeight)
            .background(
                if (focused) Gold.copy(alpha = 0.18f) else CardNavy,
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onWatch() }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (busy) "…" else "شاهد",
            color = if (focused) Gold else Muted,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 0.63.0: حوار المشغل بيغطي الشاشة كلها — من غير حواف ولا أي جزء من الشاشة اللي ورا:
 * usePlatformDefaultWidth = false + decorFitsSystemWindows = false، والنافذة MATCH_PARENT
 * بـFLAG_LAYOUT_NO_LIMITS. بيتطبق مرة واحدة عند الفتح بس.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun FullScreenOverlay(onClose: () -> Unit, content: @Composable () -> Unit) {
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

/** قائمة صغيرة: كل نسخ القناة مرتبة من الأعلى جودة للأقل. */
@Composable
private fun PickerDialog(
    state: WatchState.Picker,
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
                    .widthIn(max = 460.dp)
                    .background(CardNavy, RoundedCornerShape(8.dp))
                    .border(1.dp, Line, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = refLtr(state.label) + " — " + state.hits.size + " نسخة",
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(state.hits) { hit ->
                        HitRow(hit = hit, onPick = { onPick(hit) })
                    }
                }
                Text(
                    text = "رجوع يقفل",
                    color = Muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

/** صف نسخة واحدة: علامة الجودة + الاسم + المصدر. */
@Composable
private fun HitRow(hit: ChannelHit, onPick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .border(if (focused) 2.dp else 0.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPick() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        QualityBadge(hit = hit, focused = focused)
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
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 120.dp),
        )
    }
}

@Composable
private fun QualityBadge(hit: ChannelHit, focused: Boolean) {
    val label = hit.quality.label
    Box(
        modifier = Modifier
            .width(30.dp)
            .height(14.dp)
            .background(
                if (label.isBlank()) Color.Transparent else Gold.copy(alpha = if (focused) 0.3f else 0.18f),
                RoundedCornerShape(3.dp),
            )
            .border(
                1.dp,
                if (label.isBlank()) Color.Transparent else Gold.copy(alpha = 0.6f),
                RoundedCornerShape(3.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (label.isBlank()) Muted else Gold,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** مفيش نسخة مطابقة: الرسالة + أقرب النتائج + «افتح IPTV». */
@Composable
private fun MissingDialog(
    state: WatchState.Missing,
    onPick: (ChannelHit) -> Unit,
    onOpenIptv: () -> Unit,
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
                    .widthIn(max = 460.dp)
                    .background(CardNavy, RoundedCornerShape(8.dp))
                    .border(1.dp, Line, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "القناة مش موجودة في قوايمك",
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = "تقدر تضيف قائمة IPTV من الإعدادات",
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                )
                if (state.hits.isNotEmpty()) {
                    Text(
                        text = "مفيش نسخة مطابقة — أقرب نتائج:",
                        color = SoftWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 160.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(state.hits) { hit ->
                            HitRow(hit = hit, onPick = { onPick(hit) })
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DialogButton(label = "افتح IPTV", strong = true, onAction = onOpenIptv)
                    DialogButton(label = "قفل", strong = false, onAction = onClose)
                }
            }
        }
    }
}

@Composable
private fun DialogButton(label: String, strong: Boolean, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(22.dp)
            .background(
                if (focused) CardNavyHigh else if (strong) CardNavyHigh else CardNavy,
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused || strong) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused || strong) Gold else SoftWhite,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}


/** 0.90.30: زر «شاهد» كبير لكارت قنوات المباراة — نفس مسار البحث والتشغيل بتاع ChannelWatchRow. */
@Composable
internal fun ChannelWatchBigButton(
    name: String?,
    nameEn: String?,
    modifier: Modifier = Modifier,
) {
    val label = channelArabicLabel(name) ?: cleanName(nameEn) ?: return
    WatchScaffold(name = name, nameEn = nameEn, label = label) { busy, onWatch, _ ->
        var focused by remember { mutableStateOf(false) }
        val shape = RoundedCornerShape(10.dp)
        Box(
            modifier = modifier
                .height(48.dp)
                .background(if (focused) Gold else Gold.copy(alpha = 0.20f), shape)
                .border(if (focused) 2.dp else 1.dp, Gold, shape)
                .onFocusChanged { focused = it.isFocused }
                .clickable { onWatch() },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (busy) "بندوّر على القناة…" else "شاهد",
                color = if (focused) CardNavy else Gold,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
