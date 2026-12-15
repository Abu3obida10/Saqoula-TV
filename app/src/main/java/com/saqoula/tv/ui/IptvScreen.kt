package com.saqoula.tv.ui

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.IptvBuildResult
import com.saqoula.tv.data.IptvChannel
import com.saqoula.tv.data.IptvGroup
import com.saqoula.tv.data.IptvRepository
import com.saqoula.tv.data.IptvSummary
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private const val PAGE_LOOKAHEAD = 12

/** ترجمة أسماء الجروبات الشائعة؛ أي جروب مش في القايمة بيتعرض زي ما هو. */
private val groupNames: Map<String, String> = mapOf(
    "general" to "عام",
    "sports" to "رياضة",
    "news" to "أخبار",
    "movies" to "أفلام",
    "kids" to "أطفال",
    "music" to "موسيقى",
    "documentary" to "وثائقي",
    "education" to "تعليم",
    "business" to "أعمال",
    "religious" to "ديني",
    "entertainment" to "ترفيه",
)

private fun groupLabel(raw: String): String {
    val cleaned = raw.trim().substringBefore(";").trim()
    if (cleaned.isEmpty()) return "عام"
    return groupNames[cleaned.lowercase(Locale.ROOT)] ?: cleaned
}

private fun bytesText(bytes: Long): String {
    val mega = bytes / (1024.0 * 1024.0)
    return when {
        mega >= 10.0 -> String.format(Locale.US, "%.0f ميجا", mega)
        mega >= 1.0 -> String.format(Locale.US, "%.1f ميجا", mega)
        else -> String.format(Locale.US, "%.0f كيلو", bytes / 1024.0)
    }
}

/**
 * 0.36.0 — شاشة IPTV على فهرس القرص.
 *
 * قبل كده كانت بتحمّل كل القايمة نص واحد في الذاكرة وتقف عند 2000 قناة. دلوقتي:
 * القايمة بتتقرا سطر سطر على IO والفهرس بيتكتب على القرص (IptvRepository)، والشاشة
 * بتعرض 200 قناة في الصفحة (LazyColumn + paging) وبتقرا الصفحة الجديدة لما الفوكس
 * يقرب من آخر المحمّل، والبحث بالاسم بيلف على الفهرس من غير ما يحمّل حاجة.
 * السقف بقى 800,000 قناة، وفيه شريط تقدم بيقول «بيتم قراءة القائمة… 40%».
 */
@Composable
fun IptvScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var summary by remember { mutableStateOf(IptvRepository.summary(context)) }
    var editing by remember { mutableStateOf(summary == null) }
    var input by remember { mutableStateOf(summary?.sourceUrl.orEmpty()) }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf(-1) }
    var scanned by remember { mutableStateOf(0) }
    var groupId by remember { mutableStateOf(IptvRepository.ALL_GROUPS) }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var searchCapped by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<IptvChannel?>(null) }

    val listState = rememberLazyListState()

    BackHandler(enabled = playing == null) { onBack() }

    val submit: (String) -> Unit = { raw ->
        val target = raw.trim()
        when {
            busy -> Unit
            !IptvRepository.isSupportedUrl(target) -> {
                note = "الرابط لازم يبدأ بـ http:// أو https://"
            }

            else -> {
                busy = true
                note = null
                percent = 0
                scanned = 0
                scope.launch {
                    val result = IptvRepository.build(context, target) { value, count ->
                        percent = value
                        scanned = count
                    }
                    busy = false
                    percent = -1
                    when (result) {
                        is IptvBuildResult.Ok -> {
                            summary = result.summary
                            input = result.summary.sourceUrl
                            editing = false
                            groupId = IptvRepository.ALL_GROUPS
                            query = ""
                            note = if (result.summary.capped) {
                                "القايمة أطول من 800 ألف قناة — اتحمّل أول 800 ألف"
                            } else {
                                "اتقرأت ${result.summary.total} قناة في ${result.summary.groups.size} جروب"
                            }
                        }

                        is IptvBuildResult.Error -> note = result.message
                    }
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

    // أول صفحة (أو صفحة جديدة بعد تغيير الجروب أو البحث). البحث فيه تأخير 350ms
    // عشان كل حرف ما يشغّلش لفّة كاملة على الفهرس.
    LaunchedEffect(groupId, query, summary?.builtAtMs) {
        val info = summary
        if (info == null) {
            items = emptyList()
            hasMore = false
            return@LaunchedEffect
        }
        if (query.isNotBlank()) delay(350)
        generation += 1
        val mine = generation
        loading = true
        items = emptyList()
        hasMore = false
        searchCapped = false
        runCatching { listState.scrollToItem(0) }
        val page = IptvRepository.page(context, groupId, query, 0, IptvRepository.PAGE_SIZE)
        if (mine != generation) return@LaunchedEffect
        items = page.channels
        hasMore = page.hasMore
        searchCapped = page.searchCapped
        loading = false
    }

    // صفحة كمان لما آخر عنصر ظاهر يقرب من آخر المحمّل.
    LaunchedEffect(listState, items.size, hasMore, generation) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (last < 0) return@collect
                if (!hasMore || loading) return@collect
                if (last < items.size - PAGE_LOOKAHEAD) return@collect
                val mine = generation
                val from = items.size
                loading = true
                val page = IptvRepository.page(context, groupId, query, from, IptvRepository.PAGE_SIZE)
                if (mine == generation) {
                    items = items + page.channels
                    hasMore = page.hasMore
                }
                loading = false
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(TvSafe.SAFE_INSET_DP.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChipButton(label = "رجوع", onAction = onBack)
                        Column {
                            Text(
                                text = "IPTV",
                                color = Gold,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            val info = summary
                            Text(
                                text = if (info == null) {
                                    "مفيش قائمة مضافة"
                                } else {
                                    "${info.total} قناة • ${info.groups.size} جروب • فهرس ${bytesText(info.indexBytes)}"
                                },
                                color = Muted,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val info = summary
                        if (info != null && !busy) {
                            ChipButton(label = "تحديث", onAction = { submit(info.sourceUrl) })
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
                                    summary = null
                                    input = ""
                                    items = emptyList()
                                    hasMore = false
                                    generation += 1
                                    editing = true
                                    groupId = IptvRepository.ALL_GROUPS
                                    query = ""
                                    note = "القائمة والفهرس اتحذفوا من الجهاز"
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (busy) {
                    BuildProgress(percent = percent, scanned = scanned)
                    Spacer(Modifier.height(8.dp))
                }

                val hint = note
                if (hint != null && !busy) {
                    Text(
                        text = hint,
                        color = Gold,
                        fontSize = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val info = summary
                    when {
                        editing -> EditorCard(
                            input = input,
                            busy = busy,
                            canCancel = info != null && !busy,
                            onInput = { input = it },
                            onPaste = paste,
                            onCancel = {
                                editing = false
                                note = null
                            },
                            onSubmit = { submit(input) },
                        )

                        info == null -> EmptyCard(onAdd = { editing = true }, onPaste = paste)

                        else -> BrowserView(
                            summary = info,
                            groupId = groupId,
                            onGroup = { groupId = it },
                            query = query,
                            onQuery = { query = it },
                            items = items,
                            hasMore = hasMore,
                            loading = loading,
                            searchCapped = searchCapped,
                            listState = listState,
                            onPlay = { playing = it },
                        )
                    }
                }
            }
        }

        val channel = playing
        if (channel != null) {
            TvPlayerScreen(
                title = channel.name,
                subtitle = groupLabel(channel.group),
                url = channel.url,
                isLive = true,
                onClose = { playing = null },
            )
        }
    }
}

/** شريط تقدم القراءة: «بيتم قراءة القائمة… 40% • 320,000 قناة». */
@Composable
private fun BuildProgress(percent: Int, scanned: Int) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = buildString {
                append("بيتم قراءة القائمة… ")
                append(if (percent >= 0) "$percent%" else "—")
                append(" • ")
                append(String.format(Locale.US, "%,d", scanned))
                append(" قناة")
            },
            color = Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(Line, RoundedCornerShape(3.dp)),
        ) {
            val fraction = if (percent > 0) (percent.toFloat() / 100f).coerceIn(0.02f, 1f) else 0.02f
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Gold, RoundedCornerShape(3.dp)),
            )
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
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "مفيش قائمة مضافة",
            color = Gold,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "حتاج رابط قائمة M3U عشان القنوات تظهر هنا",
            color = Muted,
            fontSize = 18.sp,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
    // 0.37.0: «تحميل القائمة» تحت الحقل على طول، والفوكس بيبدأ عليه بالريموت.
    val loadFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!busy) runCatching { loadFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "رابط قائمة M3U",
            color = Gold,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            if (input.isBlank()) {
                Text(text = "الصق الرابط هنا (http أو https)", color = Muted, fontSize = 18.sp)
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = TextStyle(color = SoftWhite, fontSize = 18.sp),
                cursorBrush = SolidColor(Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChipButton(
                label = if (busy) "بنقرا…" else "تحميل القائمة",
                modifier = Modifier.focusRequester(loadFocus),
                onAction = onSubmit,
            )
            if (!busy) {
                ChipButton(label = "لصق من الحافظة", onAction = onPaste)
                ChipButton(label = "مسح", onAction = { onInput("") })
                if (canCancel) ChipButton(label = "إلغاء", onAction = onCancel)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (busy) "استنى لحد ما القراءة تخلص" else "بعد التحميل القنوات بتظهر على اليمين",
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun BrowserView(
    summary: IptvSummary,
    groupId: Int,
    onGroup: (Int) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    items: List<IptvChannel>,
    hasMore: Boolean,
    loading: Boolean,
    searchCapped: Boolean,
    listState: LazyListState,
    onPlay: (IptvChannel) -> Unit,
) {
    val groups: List<IptvGroup> = summary.groups
    val currentGroup = if (groupId == IptvRepository.ALL_GROUPS) {
        null
    } else {
        groups.firstOrNull { it.id == groupId }
    }
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "الجروبات",
                color = Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    GroupRow(
                        index = 0,
                        name = "كل القنوات",
                        count = summary.total,
                        selected = groupId == IptvRepository.ALL_GROUPS,
                        onSelect = { onGroup(IptvRepository.ALL_GROUPS) },
                    )
                }
                itemsIndexed(items = groups, key = { _, group -> group.id }) { index, group ->
                    GroupRow(
                        index = index + 1,
                        name = groupLabel(group.name),
                        count = group.count,
                        selected = group.id == groupId,
                        onSelect = { onGroup(group.id) },
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(0.7f)
                .fillMaxHeight()
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = when {
                        query.isNotBlank() -> "نتائج البحث"
                        currentGroup != null -> groupLabel(currentGroup.name)
                        else -> "كل القنوات"
                    },
                    color = Gold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = buildString {
                        append(String.format(Locale.US, "%,d", items.size))
                        if (hasMore) append("+")
                        append(" قناة")
                    },
                    color = Muted,
                    fontSize = 16.sp,
                )
            }

            SearchField(query = query, onQuery = onQuery)

            if (summary.capped) {
                Text(
                    text = "القايمة أطول من 800 ألف قناة — بنعرض أول 800 ألف",
                    color = Muted,
                    fontSize = 16.sp,
                )
            }
            if (searchCapped) {
                Text(
                    text = "ظهر أول 20 ألف نتيجة — اكتب كلمة أدق",
                    color = Gold,
                    fontSize = 16.sp,
                )
            }

            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = when {
                            loading -> "بندوّر…"
                            query.isNotBlank() -> "مفيش قناة بالاسم ده في الجروب ده"
                            else -> "الجروب ده فاضي"
                        },
                        color = Muted,
                        fontSize = 18.sp,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(items = items) { index, channel ->
                        ChannelRow(index = index, channel = channel, onPlay = { onPlay(channel) })
                    }
                }
            }

            if (loading && items.isNotEmpty()) {
                Text(text = "بنحمّل صفحة كمان…", color = Muted, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavyHigh, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (query.isBlank()) {
            Text(text = "ابحث باسم القناة (OK للكتابة)", color = Muted, fontSize = 16.sp)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = SoftWhite, fontSize = 18.sp),
            cursorBrush = SolidColor(Gold),
            modifier = Modifier.fillMaxWidth(),
        )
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
            .height(40.dp)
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
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = name,
            color = if (selected) Gold else SoftWhite,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(text = count.toString(), color = Muted, fontSize = 16.sp)
    }
}

@Composable
private fun ChannelRow(index: Int, channel: IptvChannel, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RemoteImage(url = channel.logo, size = 40.dp, letter = channel.name)
        Text(
            text = channel.name,
            color = SoftWhite,
            fontSize = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "تشغيل",
            color = if (focused) Gold else Muted,
            fontSize = 16.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
