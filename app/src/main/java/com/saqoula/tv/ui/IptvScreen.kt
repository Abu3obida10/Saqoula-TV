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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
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
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 0.43.0 — شاشة IPTV بمقاسات الرندر design/iptv-v1.png بالظبط.
 *
 * كل عنصر هنا صغير بالقصد (صاحب المشروع: «مش أفتح البرنامج ألاقيه كبير وعبيط»):
 *   شريط علوي     : «القنوات» 14sp ذهبي + سطر «N قناة • قائمة محفوظة» 11sp،
 *                   وزرارين 28dp بخط 11sp (تحديث / حذف القائمة)
 *   شريط الفلاتر  : LazyRow ارتفاع 28dp بخط 11sp — الكل + 8 تصنيفات + الجروبات الموجودة
 *   عمود الجروبات : 30% — صف 28dp، خط 12sp، العدد على الشمال، والنشط خط ذهبي على الحافة
 *   عمود القنوات  : 70% — صف 30dp: شعار 20dp + اسم 12sp سطر واحد + «تشغيل» 24dp
 *   سطر الحالة    : «آخر تحديث: 2:31 م» 11sp تحت خالص
 *
 * الفوكس: إطار ذهبي 2dp وخلفية أفتح، ومن غير أي تكبير (focusLift بيكبّر 4% فمش مستخدم هنا).
 *
 * التحميل زي 0.36: الفهرس على القرص والقراءة سطر سطر (IptvRepository) والصفحة 200 قناة
 * بتتقري من الإزاحات. الجديد: بعد أي تحميل ناجح الشاشة بتعيد القراءة على طول
 * (reloadToken) من غير إعادة تشغيل، ولو الفهرس الجديد مش موجود بتقرا القايمة القديمة
 * المحفوظة في تخزين 0.14–0.35 وتعمل منها فهرس.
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
    var category by remember { mutableStateOf<String?>(null) }
    var groupId by remember { mutableStateOf(IptvRepository.ALL_GROUPS) }
    var query by remember { mutableStateOf("") }
    var searchOpen by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var searchCapped by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var reloadToken by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<IptvChannel?>(null) }

    val listState = rememberLazyListState()

    BackHandler(enabled = playing == null) { onBack() }

    // القايمة القديمة (0.14–0.35) كانت في SharedPreferences «saqoula_iptv» بمفاتيح
    // playlist_url / playlist_channels، والفهرس الجديد على القرص — لو مفيش فهرس
    // بنقرا القديمة ونبني منها فهرس عشان القنوات تظهر من غير إعادة تحميل.
    LaunchedEffect(Unit) {
        if (summary != null) return@LaunchedEffect
        val restored = withContext(Dispatchers.IO) { IptvRepository.restoreLegacy(context) }
        if (restored != null) {
            summary = restored
            input = restored.sourceUrl
            editing = false
            note = "لقيت قايمة محفوظة من نسخة قديمة (${restored.total} قناة) وقريتها"
            reloadToken += 1
        }
    }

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
                            category = null
                            groupId = IptvRepository.ALL_GROUPS
                            query = ""
                            searchOpen = false
                            note = if (result.summary.capped) {
                                "القايمة أطول من 800 ألف قناة — اتحمّل أول 800 ألف"
                            } else {
                                "اتقرأت ${result.summary.total} قناة في ${result.summary.groups.size} جروب"
                            }
                            // الشاشة تعرض القنوات فورًا: قراءة جديدة من غير إعادة تشغيل.
                            reloadToken += 1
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

    val groups: List<IptvGroup> = summary?.groups ?: emptyList()
    val categoryIds: Map<String, Set<Int>> = remember(groups) {
        val map = LinkedHashMap<String, Set<Int>>()
        iptvCategories.forEach { entry ->
            map[entry.key] = groups
                .filter { group -> matchesCategory(group.name, entry.words) }
                .map { group -> group.id }
                .toSet()
        }
        map
    }
    val chosenGroup = groupId
    val chosenCategory = category
    val activeIds: Set<Int>? = when {
        chosenGroup != IptvRepository.ALL_GROUPS -> setOf(chosenGroup)
        chosenCategory == null -> null
        else -> categoryIds[chosenCategory].orEmpty()
    }

    // أول صفحة (أو صفحة جديدة بعد تغيير الفلتر أو البحث). البحث فيه تأخير 350ms
    // عشان كل حرف ما يشغّلش لفّة كاملة على الفهرس.
    LaunchedEffect(activeIds, query, summary?.builtAtMs, reloadToken) {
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
        val page = IptvRepository.page(context, activeIds, query, 0, IptvRepository.PAGE_SIZE)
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
                val moreIds = activeIds
                val moreQuery = query
                loading = true
                val page = IptvRepository.page(context, moreIds, moreQuery, from, IptvRepository.PAGE_SIZE)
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
                TopBar(
                    summary = summary,
                    busy = busy,
                    onRefresh = {
                        val info = summary
                        if (info != null) submit(info.sourceUrl)
                    },
                    onDelete = {
                        IptvRepository.clear(context)
                        summary = null
                        input = ""
                        items = emptyList()
                        hasMore = false
                        generation += 1
                        reloadToken += 1
                        editing = true
                        category = null
                        groupId = IptvRepository.ALL_GROUPS
                        query = ""
                        searchOpen = false
                        note = "القائمة والفهرس اتحذفوا من الجهاز"
                    },
                )

                Spacer(Modifier.height(4.dp))

                val info = summary
                if (info != null && !busy) {
                    FilterRow(
                        groups = info.groups,
                        category = category,
                        groupId = groupId,
                        searchOpen = searchOpen,
                        query = query,
                        onAll = {
                            category = null
                            groupId = IptvRepository.ALL_GROUPS
                        },
                        onCategory = { key ->
                            category = key
                            groupId = IptvRepository.ALL_GROUPS
                        },
                        onGroup = { id ->
                            groupId = id
                            category = null
                        },
                        onToggleSearch = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        },
                        onQuery = { query = it },
                    )
                    Spacer(Modifier.height(4.dp))
                }

                if (busy) {
                    BuildProgress(percent = percent, scanned = scanned)
                    Spacer(Modifier.height(4.dp))
                }

                val hint = note
                if (hint != null && !busy) {
                    Text(
                        text = hint,
                        color = Gold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                }

                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val current = summary
                    if (current == null) {
                        AddListCard(
                            input = input,
                            busy = busy,
                            canCancel = false,
                            onInput = { input = it },
                            onPaste = paste,
                            onCancel = { },
                            onSubmit = { submit(input) },
                        )
                    } else if (editing) {
                        AddListCard(
                            input = input,
                            busy = busy,
                            canCancel = !busy,
                            onInput = { input = it },
                            onPaste = paste,
                            onCancel = {
                                editing = false
                                note = null
                            },
                            onSubmit = { submit(input) },
                        )
                    } else {
                        BrowserView(
                            summary = current,
                            groupId = groupId,
                            items = items,
                            hasMore = hasMore,
                            loading = loading,
                            searchCapped = searchCapped,
                            query = query,
                            listState = listState,
                            onGroup = { id ->
                                groupId = id
                                category = null
                            },
                            onPlay = { playing = it },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                StatusLine(summary = summary, loading = loading)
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

// ---------------------------------------------------------------------------
// المقاسات: كل الأرقام من الرندر (design/iptv-v1.png) — مفيش عنصر أكبر من كده.
// ---------------------------------------------------------------------------

private const val PAGE_LOOKAHEAD = 12

private val BAR_HEIGHT = 28.dp
private val GROUP_ROW_HEIGHT = 28.dp
private val CHANNEL_ROW_HEIGHT = 30.dp
private val PLAY_BUTTON_HEIGHT = 24.dp
private val LOGO_SIZE = 20.dp
private val SMALL_RADIUS = RoundedCornerShape(6.dp)
private val PANEL_SHAPE = RoundedCornerShape(SaqoulaRadius.M)

/** تصنيفات شريط الفلاتر: الكلمة بتتقارن مع اسم الجروب اللي في القايمة. */
private data class IptvCategory(val key: String, val label: String, val words: List<String>)

private val iptvCategories: List<IptvCategory> = listOf(
    IptvCategory("sports", "رياضة", listOf("رياض", "sport", "bein", "كورة", "foot")),
    IptvCategory("news", "أخبار", listOf("أخبار", "اخبار", "news", "خبر")),
    IptvCategory(
        "movies",
        "أفلام",
        listOf("أفلام", "افلام", "فيلم", "movie", "film", "cinema", "سينما", "vod"),
    ),
    IptvCategory("kids", "أطفال", listOf("أطفال", "اطفال", "طفل", "kid", "cartoon", "كرتون")),
    IptvCategory("music", "موسيقى", listOf("موسيق", "music", "أغاني", "اغاني", "طرب")),
    IptvCategory(
        "religious",
        "ديني",
        listOf("دين", "اسلام", "إسلام", "islam", "relig", "قرآن", "قران", "quran", "دعاء"),
    ),
    IptvCategory(
        "documentary",
        "وثائقي",
        listOf("وثائق", "documentar", "ناشيونال", "national", "discovery", "تاريخ"),
    ),
)

/** أسماء الجروبات الشائعة بالعربي؛ أي جروب مش في القايمة بيتعرض زي ما هو. */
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

private fun matchesCategory(name: String, words: List<String>): Boolean {
    val lowered = name.lowercase(Locale.ROOT)
    return words.any { word -> lowered.contains(word) }
}

/** «2:31 م» — نفس شكل الرندر. */
private fun clockText(millis: Long): String {
    if (millis <= 0L) return "—"
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    val hour24 = calendar.get(Calendar.HOUR_OF_DAY)
    val hour = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    val suffix = if (hour24 < 12) "ص" else "م"
    return String.format(Locale.US, "%d:%02d %s", hour, calendar.get(Calendar.MINUTE), suffix)
}

private fun countText(count: Int): String = String.format(Locale.US, "%,d", count)

// ---------------------------------------------------------------------------
// الشريط العلوي
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(
    summary: IptvSummary?,
    busy: Boolean,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "القنوات",
                color = Gold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (summary == null) {
                    "مفيش قائمة محفوظة"
                } else {
                    "${countText(summary.total)} قناة • قائمة محفوظة"
                },
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (summary != null && !busy) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BarButton(label = "تحديث", onAction = onRefresh)
                BarButton(label = "حذف القائمة", onAction = onDelete)
            }
        }
    }
}

/** زرار صغير: ارتفاع 28dp وخط 11sp (نفس مقاس أزرار الرندر). */
@Composable
private fun BarButton(
    label: String,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(BAR_HEIGHT)
            .background(if (focused) CardNavyHigh else CardNavy, SMALL_RADIUS)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, SMALL_RADIUS)
            .onFocusChanged { focused = it.isFocused }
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

// ---------------------------------------------------------------------------
// شريط الفلاتر (28dp / 11sp)
// ---------------------------------------------------------------------------

@Composable
private fun FilterRow(
    groups: List<IptvGroup>,
    category: String?,
    groupId: Int,
    searchOpen: Boolean,
    query: String,
    onAll: () -> Unit,
    onCategory: (String) -> Unit,
    onGroup: (Int) -> Unit,
    onToggleSearch: () -> Unit,
    onQuery: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "chip:all") {
            FilterChip(
                label = "الكل",
                selected = category == null && groupId == IptvRepository.ALL_GROUPS,
                onAction = onAll,
            )
        }
        items(items = iptvCategories, key = { entry -> "cat:${entry.key}" }) { entry ->
            FilterChip(
                label = entry.label,
                selected = category == entry.key && groupId == IptvRepository.ALL_GROUPS,
                onAction = { onCategory(entry.key) },
            )
        }
        items(items = groups, key = { group -> "grp:${group.id}" }) { group ->
            FilterChip(
                label = groupLabel(group.name),
                selected = groupId == group.id,
                onAction = { onGroup(group.id) },
            )
        }
        item(key = "chip:search") {
            if (searchOpen) {
                SearchFieldBar(query = query, onQuery = onQuery)
            } else {
                FilterChip(label = "بحث", selected = false, onAction = onToggleSearch)
            }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .height(BAR_HEIGHT)
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.16f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = SMALL_RADIUS,
            )
            .border(
                if (focused || selected) 2.dp else 1.dp,
                if (focused || selected) Gold else Line,
                SMALL_RADIUS,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused || selected) Gold else SoftWhite,
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

/** حقل البحث بنفس ارتفاع الشريط (28dp) وخط 11sp — عشان الشكل ما يتغيّرش. */
@Composable
private fun SearchFieldBar(query: String, onQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        modifier = Modifier
            .width(220.dp)
            .height(BAR_HEIGHT)
            .background(CardNavyHigh, SMALL_RADIUS)
            .border(2.dp, Gold, SMALL_RADIUS)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isBlank()) {
            Text(text = "اسم القناة…", color = Muted, fontSize = 11.sp, maxLines = 1)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = SoftWhite, fontSize = 11.sp),
            cursorBrush = SolidColor(Gold),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

// ---------------------------------------------------------------------------
// العمودين: جروبات 30% وقنوات 70%
// ---------------------------------------------------------------------------

@Composable
private fun BrowserView(
    summary: IptvSummary,
    groupId: Int,
    items: List<IptvChannel>,
    hasMore: Boolean,
    loading: Boolean,
    searchCapped: Boolean,
    query: String,
    listState: LazyListState,
    onGroup: (Int) -> Unit,
    onPlay: (IptvChannel) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
                .background(CardNavy, PANEL_SHAPE)
                .border(1.dp, Line, PANEL_SHAPE)
                .padding(4.dp),
        ) {
            LazyColumn(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                item(key = "group:all") {
                    GroupRow(
                        name = "الكل",
                        count = summary.total,
                        selected = groupId == IptvRepository.ALL_GROUPS,
                        onSelect = { onGroup(IptvRepository.ALL_GROUPS) },
                    )
                }
                items(items = summary.groups, key = { group -> "g:${group.id}" }) { group ->
                    GroupRow(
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
                .background(CardNavy, PANEL_SHAPE)
                .border(1.dp, Line, PANEL_SHAPE)
                .padding(4.dp),
        ) {
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            loading -> "بندوّر…"
                            query.isNotBlank() -> "مفيش قناة بالاسم ده"
                            else -> "مفيش قنوات في التصنيف ده"
                        },
                        color = Muted,
                        fontSize = 11.sp,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    itemsIndexed(items = items) { _, channel ->
                        ChannelRow(channel = channel, onPlay = { onPlay(channel) })
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Line.copy(alpha = 0.55f)),
                        )
                    }
                }
            }

            if (loading && items.isNotEmpty()) {
                Text(text = "بنحمّل صفحة كمان…", color = Muted, fontSize = 11.sp, maxLines = 1)
            }
            if (searchCapped) {
                Text(
                    text = "ظهر أول 20 ألف نتيجة — اكتب كلمة أدق",
                    color = Gold,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            if (hasMore && !loading && items.isNotEmpty()) {
                Text(text = "فيه قنوات أكتر تحت", color = Muted, fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}

/** صف جروب: 28dp، خط 12sp، العدد على الشمال، والنشط خط ذهبي على الحافة. */
@Composable
private fun GroupRow(
    name: String,
    count: Int,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(GROUP_ROW_HEIGHT)
            .padding(vertical = 1.dp)
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.12f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = SMALL_RADIUS,
            )
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Gold else Color.Transparent,
                SMALL_RADIUS,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // الحافة اليمين في RTL هي أول عنصر في الصف: خط ذهبي للنشط.
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (selected) Gold else Color.Transparent),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = name,
            color = if (selected) Gold else SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(text = countText(count), color = Muted, fontSize = 11.sp, maxLines = 1)
    }
}

/** صف قناة: 30dp — شعار 20dp + اسم 12sp سطر واحد + «تشغيل» 24dp على الشمال. */
@Composable
private fun ChannelRow(channel: IptvChannel, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CHANNEL_ROW_HEIGHT)
            .background(if (focused) CardNavyHigh else Color.Transparent, SMALL_RADIUS)
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Gold else Color.Transparent,
                SMALL_RADIUS,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RemoteImage(url = channel.logo, size = LOGO_SIZE, letter = channel.name)
        Text(
            text = channel.name,
            color = SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .height(PLAY_BUTTON_HEIGHT)
                .background(if (focused) Gold.copy(alpha = 0.16f) else CardNavy, SMALL_RADIUS)
                .border(1.dp, if (focused) Gold else Line, SMALL_RADIUS)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "تشغيل",
                color = if (focused) Gold else Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// سطر الحالة تحت، وشاشة الإضافة، وشريط التقدم
// ---------------------------------------------------------------------------

@Composable
private fun StatusLine(summary: IptvSummary?, loading: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = if (loading) {
                "بيقرا الفهرس…"
            } else {
                "آخر تحديث: ${clockText(summary?.builtAtMs ?: 0L)}"
            },
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val info = summary
        if (info != null) {
            Text(
                text = "${countText(info.total)} قناة • ${info.groups.size} جروب",
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** شاشة الإضافة: حقل الرابط + «تحميل القائمة» ظاهر، كله بالمقاسات الصغيرة. */
@Composable
private fun AddListCard(
    input: String,
    busy: Boolean,
    canCancel: Boolean,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    val loadFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (!busy) runCatching { loadFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, PANEL_SHAPE)
            .border(1.dp, Line, PANEL_SHAPE)
            .padding(10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "مفيش قائمة مضافة",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "الصق رابط M3U واضغط تحميل القائمة",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BAR_HEIGHT)
                .background(CardNavyHigh, SMALL_RADIUS)
                .border(1.dp, Line, SMALL_RADIUS)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (input.isBlank()) {
                Text(text = "http:// أو https://", color = Muted, fontSize = 11.sp, maxLines = 1)
            }
            BasicTextField(
                value = input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = TextStyle(color = SoftWhite, fontSize = 11.sp),
                cursorBrush = SolidColor(Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BarButton(
                label = if (busy) "بنقرا…" else "تحميل القائمة",
                modifier = Modifier.focusRequester(loadFocus),
                onAction = onSubmit,
            )
            if (!busy) {
                BarButton(label = "لصق من الحافظة", onAction = onPaste)
                BarButton(label = "مسح", onAction = { onInput("") })
                if (canCancel) BarButton(label = "إلغاء", onAction = onCancel)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (busy) {
                "استنى لحد ما القراءة تخلص"
            } else {
                "بعد التحميل القنوات بتظهر على الشمال على طول"
            },
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** شريط تقدم القراءة: سطر 11sp + شريط رفيع 4dp. */
@Composable
private fun BuildProgress(percent: Int, scanned: Int) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = buildString {
                append("بيتم قراءة القائمة… ")
                append(if (percent >= 0) "$percent%" else "—")
                append(" • ")
                append(countText(scanned))
                append(" قناة")
            },
            color = Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Line, RoundedCornerShape(2.dp)),
        ) {
            val fraction = if (percent > 0) (percent.toFloat() / 100f).coerceIn(0.02f, 1f) else 0.02f
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(Gold, RoundedCornerShape(2.dp)),
            )
        }
    }
}

private fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context).toString()
}
