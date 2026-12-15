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
import com.saqoula.tv.data.IptvIndex
import com.saqoula.tv.data.IptvPage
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
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 0.45.0 — إصلاح شاشة IPTV من سكرين شوت التلفزيون (15 ديسمبر 15:17).
 *
 * 1) **شريط الفلاتر اتشال خالص**: الكل/رياضة/أخبار/… كان مكرر مع عمود الجروبات اللي
 *    على اليمين وبياخد 32dp من الشاشة. الشريط العلوي بقى سطرين بس: «القنوات» + العدد،
 *    وتحته «اقرأ 1,101 قناة في 61 جروب» — وبعد كده العمودين على طول من غير أي شريط.
 * 2) **سبب «بيدوّر…» اللي مش بيخلص اتصلح**: القراءة القديمة كانت بتعمل loading = true
 *    وبعدين تقرا، وأي خروج من الـeffect (خطأ أو إلغاء أو صفحة رجعت فاضية) كان بيرجع
 *    من غير ما loading يتقفل، وIptvRepository.page() كانت بتبلع كل الأخطاء وترجع صفحة
 *    فاضية مش بتفرّق بين «الفهرس مش موجود» و«القراءة فشلت» — فالعرض كان بنفس الشكل.
 *    بقى: كل قراءة جواها withTimeoutOrNull(5 ثواني) + finally بيقفل loading دايمًا،
 *    وفيه حالة نص واضحة لكل احتمال: «مفيش قائمة» / رسالة الخطأ / «تعذر قراءة الفهرس».
 * 3) **المقاسات**: القنوات 70% والجروبات 30%، كل عمود fillMaxHeight من تحت الشريط
 *    لحد سطر الحالة بالظبط (مفيش مستطيل فاضي كبير)، صف قناة 30dp (شعار 20dp + اسم
 *    12sp سطر واحد + زرار تشغيل 24dp)، ورد صف 28dp، وسطر حالة 11sp تحت خالص.
 * 4) **الفوكس**: أول صف قناة بياخد الفوكس لوحده بعد كل تحميل أول صفحة، والزرار
 *    «تشغيل» جوه الصف مش عنصر فوكس منفصل (الدرس: ممنوع فوكس جوه فوكس).
 * 5) السكرول في عمود القنوات بس، والجروبات ليها سكرولها هي.
 *
 * البحث لسه موجود بس زرار صغير في الشريط العلوي (مش شريط فلاتر)، عشان ما يتلغيش
 * بالشيل شريط الفلاتر. كل حاجة لسه بتتقرا من الفهرس على القرص (IptvRepository).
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
    var searchOpen by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var searchCapped by remember { mutableStateOf(false) }
    var loadingFirst by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf<String?>(null) }
    var indexMissing by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var reloadToken by remember { mutableStateOf(0) }
    var firstPageTick by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<IptvChannel?>(null) }

    val listState = rememberLazyListState()
    val firstChannelFocus = remember { FocusRequester() }

    BackHandler(enabled = playing == null) { onBack() }

    // القايمة القديمة (0.14–0.35) في SharedPreferences بتتحول لفهرس على القرص.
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

    val chosenGroup = groupId

    // أول صفحة (200 قناة) أول ما الشاشة تفتح وبعد كل تحميل أو تغيير جروب أو بحث.
    // مفيش مسار بيرجع من غير ما loadingFirst يتقفل — finally مضمون.
    LaunchedEffect(chosenGroup, query, summary?.builtAtMs, reloadToken) {
        val info = summary
        if (info == null) {
            items = emptyList()
            hasMore = false
            searchCapped = false
            readError = null
            indexMissing = false
            loadingFirst = false
            return@LaunchedEffect
        }
        generation += 1
        val mine = generation
        loadingFirst = true
        loadingMore = false
        readError = null
        indexMissing = false
        items = emptyList()
        hasMore = false
        searchCapped = false
        try {
            if (query.isNotBlank()) delay(350)
            val wantedIds: Set<Int>? =
                if (chosenGroup == IptvRepository.ALL_GROUPS) null else setOf(chosenGroup)
            val load = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
                if (!IptvIndex.present(context)) {
                    PageLoad(page = null, present = false)
                } else {
                    PageLoad(
                        page = IptvRepository.page(context, wantedIds, query, 0, IptvRepository.PAGE_SIZE),
                        present = true,
                    )
                }
            }
            if (mine != generation) return@LaunchedEffect
            val page = load?.page
            val expected = if (chosenGroup == IptvRepository.ALL_GROUPS) {
                info.total
            } else {
                info.groups.firstOrNull { group -> group.id == chosenGroup }?.count ?: 0
            }
            when {
                load == null -> readError = TIMEOUT_MESSAGE
                !load.present -> indexMissing = true
                page == null -> readError = READ_FAILED_MESSAGE
                // الفهرس موجود ومفيهوش قناة واحدة والجروب المفروض فيه قنوات = قراءة فشلت.
                page.channels.isEmpty() && query.isBlank() && expected > 0 -> {
                    readError = READ_FAILED_MESSAGE
                }

                else -> {
                    items = page.channels
                    hasMore = page.hasMore
                    searchCapped = page.searchCapped
                    firstPageTick += 1
                }
            }
        } catch (error: Exception) {
            if (mine == generation) readError = READ_FAILED_MESSAGE
        } finally {
            if (mine == generation) loadingFirst = false
        }
    }

    // صفحة كمان لما آخر عنصر ظاهر يقرب من آخر المحمّل — بنفس المهلة وبنفس ضمان الإغلاق.
    LaunchedEffect(listState, items.size, hasMore, generation) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (last < 0) return@collect
                if (!hasMore || loadingFirst || loadingMore) return@collect
                if (last < items.size - PAGE_LOOKAHEAD) return@collect
                val mine = generation
                val from = items.size
                val wantedIds: Set<Int>? =
                    if (chosenGroup == IptvRepository.ALL_GROUPS) null else setOf(chosenGroup)
                val wantedQuery = query
                loadingMore = true
                try {
                    val page = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
                        IptvRepository.page(context, wantedIds, wantedQuery, from, IptvRepository.PAGE_SIZE)
                    }
                    if (mine == generation && page != null) {
                        items = items + page.channels
                        hasMore = page.hasMore
                        searchCapped = page.searchCapped
                    }
                } catch (error: Exception) {
                    if (mine == generation) readError = READ_FAILED_MESSAGE
                } finally {
                    if (mine == generation) loadingMore = false
                }
            }
    }

    // أول صف قناة بياخد الفوكس لوحده بعد كل تحميل أول صفحة (الريموت يبقى جاهز).
    LaunchedEffect(firstPageTick) {
        if (firstPageTick <= 0) return@LaunchedEffect
        delay(80)
        runCatching { firstChannelFocus.requestFocus() }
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
                    searchOpen = searchOpen,
                    query = query,
                    onQuery = { query = it },
                    onToggleSearch = {
                        searchOpen = !searchOpen
                        if (!searchOpen) query = ""
                    },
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
                        readError = null
                        indexMissing = false
                        groupId = IptvRepository.ALL_GROUPS
                        query = ""
                        searchOpen = false
                        note = "القائمة والفهرس اتحذفوا من الجهاز"
                    },
                )

                if (busy) {
                    Spacer(Modifier.height(4.dp))
                    BuildProgress(percent = percent, scanned = scanned)
                }

                val hint = note
                if (hint != null && !busy) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = hint,
                        color = Gold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(4.dp))

                // العمودين بياخدوا كل المساحة الباقية: من تحت الشريط لحد سطر الحالة.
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
                            groupId = chosenGroup,
                            items = items,
                            loadingFirst = loadingFirst,
                            loadingMore = loadingMore,
                            readError = readError,
                            indexMissing = indexMissing,
                            searchCapped = searchCapped,
                            query = query,
                            listState = listState,
                            firstChannelFocus = firstChannelFocus,
                            onGroup = { id ->
                                groupId = id
                                query = ""
                                searchOpen = false
                            },
                            onPlay = { playing = it },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                StatusLine(
                    summary = summary,
                    busy = busy,
                    percent = percent,
                    loadingFirst = loadingFirst,
                    loadingMore = loadingMore,
                    loaded = items.size,
                )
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
private const val PAGE_TIMEOUT_MS = 5_000L
private const val TIMEOUT_MESSAGE = "تعذر قراءة الفهرس — حاول تحديث القائمة"
private const val READ_FAILED_MESSAGE = "تعذر قراءة الفهرس — حاول تحديث القائمة"

/** نتيجة قراءة أول صفحة: [present] = الفهرس موجود على القرص، [page] = القنوات (أو null). */
private data class PageLoad(val page: IptvPage?, val present: Boolean)

private val BAR_HEIGHT = 28.dp
private val GROUP_ROW_HEIGHT = 28.dp
private val CHANNEL_ROW_HEIGHT = 30.dp
private val PLAY_BUTTON_HEIGHT = 24.dp
private val LOGO_SIZE = 20.dp
private val SMALL_RADIUS = RoundedCornerShape(6.dp)
private val PANEL_SHAPE = RoundedCornerShape(SaqoulaRadius.M)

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
// الشريط العلوي: «القنوات» + العدد، وتحته على طول «اقرأ N قناة في M جروب».
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(
    summary: IptvSummary?,
    busy: Boolean,
    searchOpen: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (summary == null) "القنوات" else "القنوات • ${countText(summary.total)}",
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
                    "اقرأ ${countText(summary.total)} قناة في ${countText(summary.groups.size)} جروب"
                },
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (summary != null && !busy) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (searchOpen) {
                    SearchFieldBar(query = query, onQuery = onQuery)
                }
                BarButton(
                    label = if (searchOpen) "قفل البحث" else "بحث",
                    onAction = onToggleSearch,
                )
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

/** حقل البحث بنفس ارتفاع الشريط (28dp) وخط 11sp — في الشريط العلوي، مش شريط فلاتر. */
@Composable
private fun SearchFieldBar(query: String, onQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        modifier = Modifier
            .width(180.dp)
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
// العمودين: جروبات 30% (يمين) وقنوات 70% (شمال)، وكل واحد fillMaxHeight
// من تحت الشريط لحد سطر الحالة — مفيش فراغ فوق ولا تحت.
// ---------------------------------------------------------------------------

@Composable
private fun BrowserView(
    summary: IptvSummary,
    groupId: Int,
    items: List<IptvChannel>,
    loadingFirst: Boolean,
    loadingMore: Boolean,
    readError: String?,
    indexMissing: Boolean,
    searchCapped: Boolean,
    query: String,
    listState: LazyListState,
    firstChannelFocus: FocusRequester,
    onGroup: (Int) -> Unit,
    onPlay: (IptvChannel) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // عمود الجروبات: من أول الشاشة لآخرها، مفيش حاجة فوقه.
        Column(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxHeight()
                .background(CardNavy, PANEL_SHAPE)
                .border(1.dp, Line, PANEL_SHAPE)
                .padding(3.dp),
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

        // عمود القنوات: 70% وطول الشاشة، والقايمة موجودة دايمًا (حتى وهي فاضية)
        // عشان الحالة تبان في نص العمود وما يفضلش مستطيل فاضي كبير.
        Column(
            modifier = Modifier
                .weight(0.7f)
                .fillMaxHeight()
                .background(CardNavy, PANEL_SHAPE)
                .border(1.dp, Line, PANEL_SHAPE)
                .padding(3.dp),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            ) {
                if (items.isEmpty()) {
                    item(key = "state") {
                        Box(
                            modifier = Modifier.fillParentMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    loadingFirst -> "بندوّر في الفهرس…"
                                    indexMissing -> "مفيش قائمة"
                                    readError != null -> readError
                                    query.isNotBlank() -> "مفيش قناة بالاسم ده"
                                    else -> "مفيش قنوات في الجروب ده"
                                },
                                color = when {
                                    readError != null -> Gold
                                    loadingFirst -> Muted
                                    else -> Muted
                                },
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    itemsIndexed(items = items) { index, channel ->
                        ChannelRow(
                            channel = channel,
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstChannelFocus)
                            } else {
                                Modifier
                            },
                            onPlay = { onPlay(channel) },
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Line.copy(alpha = 0.55f)),
                        )
                    }
                }
                if (searchCapped) {
                    item(key = "capped") {
                        Text(
                            text = "ظهر أول 20 ألف نتيجة — اكتب كلمة أدق",
                            color = Gold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
                if (loadingMore) {
                    item(key = "more") {
                        Text(
                            text = "بنحمّل صفحة كمان…",
                            color = Muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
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
private fun ChannelRow(
    channel: IptvChannel,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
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

/**
 * سطر الحالة الثابت تحت: «آخر تحديث: … • 1,101 قناة» ولما فيه قراءة جارية
 * «بيتم تحميل القنوات… 40%» — النسبة حقيقية (المحمّل من إجمالي الفهرس).
 */
@Composable
private fun StatusLine(
    summary: IptvSummary?,
    busy: Boolean,
    percent: Int,
    loadingFirst: Boolean,
    loadingMore: Boolean,
    loaded: Int,
) {
    val info = summary
    val loading = busy || loadingFirst || loadingMore
    val text = when {
        busy -> "بيتم تحميل القنوات… ${if (percent >= 0) "$percent%" else "—"}"
        loading -> {
            val done = if (info != null && info.total > 0) {
                (loaded * 100 / info.total).coerceIn(0, 100)
            } else {
                0
            }
            "بيتم تحميل القنوات… $done%"
        }

        else -> "آخر تحديث: ${clockText(info?.builtAtMs ?: 0L)} • ${countText(info?.total ?: 0)} قناة"
    }
    Text(
        text = text,
        color = Muted,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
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
