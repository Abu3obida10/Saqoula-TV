package com.saqoula.tv.ui

import android.content.ClipboardManager
import android.content.Context
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.IptvChannel
import com.saqoula.tv.data.IptvRepository
import com.saqoula.tv.data.IptvResult
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.launch

/** جروب من القنوات زي ما هو في القايمة. */
private data class GroupEntry(val name: String, val channels: List<IptvChannel>)

/** ماسك مشغل الفيديو عشان يتقفل عند الخروج من الشاشة أو لما التطبيق يروح للخلفية. */
private class PlayerHolder {
    var view: VideoView? = null
}

/**
 * شاشة IPTV: مفيش أي قايمة في الريبو. المستخدم بيلزق رابط M3U، التطبيق بيحمّله
 * في الخلفية (Dispatchers.IO)، بيفك القنوات وبيحفظها محليًا في SharedPreferences،
 * وبيعرضها مجمّعة بالجروب في عمودين. الضغط على قناة بيشغّلها بـVideoView (من غير
 * أي مكتبة جديدة) على الشاشة كلها، والرجوع بيرجع للقايمة.
 */
@Composable
fun IptvScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var channels by remember { mutableStateOf(IptvRepository.channels(context)) }
    var sourceUrl by remember { mutableStateOf(IptvRepository.savedUrl(context).orEmpty()) }
    var truncated by remember { mutableStateOf(IptvRepository.savedTruncated(context)) }
    var editing by remember { mutableStateOf(channels.isEmpty()) }
    var input by remember { mutableStateOf(sourceUrl) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var groupIndex by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<IptvChannel?>(null) }

    BackHandler(enabled = playing == null) { onBack() }
    BackHandler(enabled = playing != null) { playing = null }

    DisposableEffect(Unit) {
        onDispose { SaqoulaAudio.stop() }
    }

    LaunchedEffect(channels) { groupIndex = 0 }

    val groups = remember(channels) {
        channels.groupBy { it.group }.map { entry -> GroupEntry(entry.key, entry.value) }
    }
    val current = groups.getOrNull(groupIndex)?.channels.orEmpty()

    val submit: (String) -> Unit = { raw ->
        val target = raw.trim()
        when {
            busy -> Unit
            !IptvRepository.isSupportedUrl(target) -> note = "الرابط لازم يبدأ بـ http:// أو https://"
            else -> {
                busy = true
                note = null
                scope.launch {
                    when (val result = IptvRepository.load(context, target)) {
                        is IptvResult.Ok -> {
                            channels = result.playlist.channels
                            sourceUrl = result.playlist.sourceUrl
                            truncated = result.playlist.truncated
                            input = result.playlist.sourceUrl
                            editing = false
                            note = if (result.playlist.truncated) {
                                "القايمة أطول من 2000 قناة، اتحمّل أول 2000 قناة"
                            } else {
                                "اتحمّلت ${result.playlist.channels.size} قناة"
                            }
                        }
                        is IptvResult.Error -> note = result.message
                    }
                    busy = false
                }
            }
        }
    }

    val paste: () -> Unit = {
        val text = clipboardText(context)
        if (text.isNullOrBlank()) {
            note = "مفيش رابط في الحافظة"
        } else {
            input = text.trim()
            editing = true
            note = "الرابط اتلزق، اضغط تحميل القائمة"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                    ) {
                        ChipButton(label = "رجوع", onAction = onBack)
                        Column {
                            Text(
                                text = "IPTV",
                                color = Gold,
                                fontSize = SaqoulaType.title,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (sourceUrl.isBlank()) {
                                    "مفيش قائمة مضافة"
                                } else {
                                    "${channels.size} قناة • ${sourceUrl.substringAfter("://").substringBefore("/")}"
                                },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                        if (channels.isNotEmpty()) {
                            ChipButton(label = "تحديث", onAction = { submit(sourceUrl) })
                            ChipButton(
                                label = "إضافة قائمة",
                                onAction = {
                                    editing = true
                                    note = null
                                },
                            )
                            ChipButton(
                                label = "حذف القائمة",
                                onAction = {
                                    IptvRepository.clear(context)
                                    channels = emptyList()
                                    sourceUrl = ""
                                    truncated = false
                                    input = ""
                                    editing = true
                                    groupIndex = 0
                                    note = "القائمة اتحذفت من الجهاز"
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(SaqoulaSpace.S12))

                val hint = note
                if (hint != null) {
                    Text(
                        text = hint,
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(SaqoulaSpace.S8))
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    when {
                        editing -> EditorCard(
                            input = input,
                            busy = busy,
                            canCancel = channels.isNotEmpty(),
                            onInput = { input = it },
                            onPaste = paste,
                            onCancel = {
                                editing = false
                                note = null
                            },
                            onSubmit = { submit(input) },
                        )

                        channels.isEmpty() -> EmptyCard(onAdd = { editing = true }, onPaste = paste)

                        else -> ChannelsView(
                            groups = groups,
                            groupIndex = groupIndex,
                            onGroup = { groupIndex = it },
                            channels = current,
                            truncated = truncated,
                            onPlay = { playing = it },
                        )
                    }
                }
            }
        }

        val channel = playing
        if (channel != null) {
            PlayerOverlay(channel = channel, onClose = { playing = null })
        }
    }
}

@Composable
private fun EmptyCard(onAdd: () -> Unit, onPaste: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "مفيش قائمة مضافة",
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = "حتاج رابط قائمة M3U عشان القنوات تظهر هنا",
            color = Muted,
            fontSize = SaqoulaType.body,
        )
        Spacer(Modifier.height(SaqoulaSpace.S24))
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
            ChipButton(label = "إضافة قائمة", onAction = onAdd)
            ChipButton(label = "لصق رابط", onAction = onPaste)
        }
    }
}

@Composable
private fun EditorCard(
    input: String,
    busy: Boolean,
    canCancel: Boolean,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S24),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "رابط قائمة M3U",
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S12),
        ) {
            if (input.isBlank()) {
                Text(
                    text = "الصق الرابط هنا (http أو https)",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = TextStyle(color = SoftWhite, fontSize = SaqoulaType.body),
                cursorBrush = SolidColor(Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = if (busy) "بنحمّل القايمة… استنى شوية" else "مثال: http://example.com/playlist.m3u",
            color = Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(SaqoulaSpace.S24))
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
            ChipButton(label = if (busy) "بنحمّل…" else "تحميل القائمة", onAction = onSubmit)
            ChipButton(label = "لصق رابط", onAction = onPaste)
            if (canCancel) {
                ChipButton(label = "إلغاء", onAction = onCancel)
            }
        }
    }
}

@Composable
private fun ChannelsView(
    groups: List<GroupEntry>,
    groupIndex: Int,
    onGroup: (Int) -> Unit,
    channels: List<IptvChannel>,
    truncated: Boolean,
    onPlay: (IptvChannel) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Column(
            modifier = Modifier
                .width(320.dp)
                .fillMaxHeight()
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                .padding(SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            Text(
                text = "الجروبات",
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                itemsIndexed(items = groups) { index, group ->
                    GroupRow(
                        index = index,
                        name = group.name,
                        count = group.channels.size,
                        selected = index == groupIndex,
                        onSelect = { onGroup(index) },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                .padding(SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = groups.getOrNull(groupIndex)?.name ?: "القنوات",
                    color = Gold,
                    fontSize = SaqoulaType.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${channels.size} قناة",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }
            if (truncated) {
                Text(
                    text = "القايمة أطول من 2000 قناة، بنعرض أول 2000 بس",
                    color = Gold,
                    fontSize = SaqoulaType.caption,
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                itemsIndexed(items = channels) { index, channel ->
                    ChannelRow(index = index, channel = channel, onPlay = { onPlay(channel) })
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    index: Int,
    name: String,
    count: Int,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.16f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = name,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            color = Muted,
            fontSize = SaqoulaType.caption,
        )
    }
}

@Composable
private fun ChannelRow(index: Int, channel: IptvChannel, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = SaqoulaSpace.S8, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        RemoteImage(url = channel.logo, size = 32.dp, letter = channel.name)
        Text(
            text = channel.name,
            color = SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "تشغيل",
            color = if (focused) Gold else Muted,
            fontSize = SaqoulaType.caption,
        )
    }
}

@Composable
private fun PlayerOverlay(channel: IptvChannel, onClose: () -> Unit) {
    var failure by remember(channel.url) { mutableStateOf<String?>(null) }
    var ready by remember(channel.url) { mutableStateOf(false) }
    val holder = remember { PlayerHolder() }
    val closeFocus = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(channel.url) {
        SaqoulaAudio.stop()
        runCatching { closeFocus.requestFocus() }
    }

    // مفيش صوت في الخلفية: لو المستخدم داس HOME الفيديو بيقف، والخروج من الشاشة بيقفله.
    DisposableEffect(lifecycleOwner, channel.url) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val view = holder.view
                if (view != null) runCatching { view.pause() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val view = holder.view
            holder.view = null
            if (view != null) runCatching { view.stopPlayback() }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        key(channel.url) {
            AndroidView(
                factory = { context ->
                    VideoView(context).apply {
                        setOnPreparedListener { prepared ->
                            ready = true
                            prepared.start()
                        }
                        setOnErrorListener { _, _, _ ->
                            failure = "القناة دي مش شغالة دلوقتي، جرّب قناة تانية"
                            true
                        }
                        runCatching {
                            setVideoPath(channel.url)
                            start()
                        }
                        holder.view = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xCC000000))
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = SoftWhite,
                    fontSize = SaqoulaType.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = channel.group,
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            ChipButton(
                label = "إغلاق",
                modifier = Modifier.focusRequester(closeFocus),
                onAction = onClose,
            )
        }

        val problem = failure
        if (problem != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(SaqoulaSpace.S48),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = problem,
                    color = AlertRedSoft,
                    fontSize = SaqoulaType.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        } else if (!ready) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "بنشغّل القناة…",
                    color = SoftWhite,
                    fontSize = SaqoulaType.bodyLarge,
                )
            }
        }
    }
}

private fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
