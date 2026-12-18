package com.saqoula.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.MushafSurah
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.Surah
import com.saqoula.tv.ui.theme.SaqoulaFonts

// ---------------------------------------------------------------------------
// ألوان ورق المصحف: نهاري ورقي فاتح، وليلي كحلي غامق مريح للعين.
// ---------------------------------------------------------------------------
private val PaperDay = Color(0xFFFDFBF5)
private val PaperDayCard = Color(0xFFFFFFFF)
private val InkDay = Color(0xFF171614)
private val MutedDay = Color(0xFF7C7466)
private val BorderDay = Color(0xFFE7DFD0)
private val GoldDay = Color(0xFF8A6D3B)

private val PaperNight = Color(0xFF0F1218)
private val PaperNightCard = Color(0xFF1A1F29)
private val InkNight = Color(0xFFF3EFE3)
private val MutedNight = Color(0xFF9AA3B2)
private val BorderNight = Color(0xFF2B3340)
private val GoldNight = Color(0xFFD9B46A)

internal const val MUSHAF_PREFS = "mushaf_reader"
internal const val KEY_LAST_SURAH = "last_surah"
internal const val KEY_LAST_AYAH = "last_ayah"

/** ارتفاع الهيدر المضغوط في شاشات القراءة (صف واحد بس). */
private const val READER_HEADER_DP = 38

/** خيارات الخطوط في شاشة المصحف (أميري قرآن · نجدول · نسخ · خط النظام). */
private data class MushafFontOption(val id: String, val label: String, val resName: String)

private val MushafFonts = listOf(
    MushafFontOption("amiri_quran", "أميري قرآن", "amiri_quran"),
    MushafFontOption("najdul", "نجدول", "najdul"),
    MushafFontOption("naskh", "نسخ", "naskh"),
    MushafFontOption("system", "خط النظام", ""),
)

internal fun arabicDigits(value: Int): String =
    value.toString().map { if (it in '0'..'9') ('٠' + (it - '0')) else it }.joinToString("")

private fun loadMushafFamily(context: Context, option: MushafFontOption): FontFamily? {
    if (option.resName.isEmpty()) return null
    val resId = SaqoulaFonts.resourceId(context, option.resName)
    if (resId == 0) return null
    return FontFamily(Font(resId, FontWeight.Normal))
}

// ---------------------------------------------------------------------------
// الصفحات: كل سورة تبدأ صفحة جديدة، والآيات بتتقسم على صفحات بالطول المناسب
// للشاشة (مفيش سكرول — تنقل صفحة صفحة بالريموت أو بالأزرار).
// ---------------------------------------------------------------------------

internal data class MushafPageInfo(
    val surahId: Int,
    val surahName: String,
    val fromAyah: Int,
    val toAyah: Int,
    val pageNo: Int,
)

internal fun buildMushafPages(
    surahs: List<MushafSurah>,
    charsPerLine: Int,
    linesPerPage: Int,
): List<MushafPageInfo> {
    val capacity = (charsPerLine * linesPerPage).coerceAtLeast(240)
    val pages = ArrayList<MushafPageInfo>()
    var pageNo = 0
    for (surah in surahs) {
        val ayahs = surah.ayahs
        if (ayahs.isEmpty()) continue
        val showBasmala = surah.id != 1 && surah.id != 9
        var start = 0
        while (start < ayahs.size) {
            var used = if (showBasmala && start == 0) charsPerLine + 4 else 0
            var end = start
            while (end < ayahs.size) {
                val cost = ayahs[end].length + 7
                if (end > start && used + cost > capacity) break
                used += cost
                end++
                if (used >= capacity) break
            }
            if (end <= start) end = (start + 1).coerceAtMost(ayahs.size)
            pageNo++
            pages.add(
                MushafPageInfo(
                    surahId = surah.id,
                    surahName = surah.name,
                    fromAyah = start + 1,
                    toAyah = end,
                    pageNo = pageNo,
                )
            )
            start = end
        }
    }
    return pages
}

// ---------------------------------------------------------------------------
// عناصر مشتركة بين فهرس المصحف واختيار السورة في شاشة القرّاء.
// ---------------------------------------------------------------------------

internal data class SurahItem(
    val id: Int,
    val name: String,
    val place: String,
    val ayahCount: Int,
)

internal fun Surah.toSurahItem(): SurahItem = SurahItem(id, name, place, ayahCount)

internal fun MushafSurah.toSurahItem(): SurahItem = SurahItem(id, name, place, ayahs.size)

private fun surahMatches(item: SurahItem, query: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return true
    if (item.name.contains(trimmed)) return true
    if (item.id.toString() == trimmed) return true
    if (arabicDigits(item.id) == trimmed) return true
    return item.name.contains(trimmed.replace("ال", ""))
}

/** خانة بحث بسيطة وقابلة للفوكس — بيفتح لوحة الكتابة بتاعة التلفزيون لما تتضغط. */
@Composable
internal fun SurahSearchField(
    query: String,
    onQuery: (String) -> Unit,
    card: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    modifier: Modifier = Modifier,
    placeholder: String = "ابحث باسم السورة أو رقمها",
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = modifier
            .height(34.dp)
            .background(card, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) gold else border, shape)
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isEmpty()) {
            Text(text = placeholder, color = muted, fontSize = 12.sp, maxLines = 1)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = ink, fontSize = 13.sp),
            cursorBrush = SolidColor(gold),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** فهرس السور بالشكل المألوف: رقم · اسم · مكية/مدنية · عدد الآيات، مع بحث. */
@Composable
internal fun SurahIndexContent(
    items: List<SurahItem>,
    currentId: Int?,
    currentLabel: String?,
    card: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    onPick: (SurahItem) -> Unit,
    modifier: Modifier = Modifier,
    gridBackground: Color = Color.Transparent,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(items, query) { items.filter { surahMatches(it, query) } }
    val current = items.firstOrNull { it.id == currentId }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SurahSearchField(
                query = query,
                onQuery = { query = it },
                card = card,
                ink = ink,
                muted = muted,
                border = border,
                gold = gold,
                modifier = Modifier.weight(1f),
            )
            if (current != null) {
                IndexSurahChip(
                    label = "السورة الحالية: ${current.name}" +
                        (currentLabel?.let { " · $it" } ?: ""),
                    card = card,
                    ink = gold,
                    border = gold,
                    onClick = { onPick(current) },
                )
            }
            Text(
                text = "${arabicDigits(filtered.size)} سورة",
                color = muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 250.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).background(gridBackground).clipToBounds(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            gridItems(items = filtered, key = { it.id }) { item ->
                IndexSurahCard(
                    item = item,
                    selected = item.id == currentId,
                    card = card,
                    ink = ink,
                    muted = muted,
                    border = border,
                    gold = gold,
                    onClick = { onPick(item) },
                )
            }
        }
    }
}

@Composable
private fun IndexSurahChip(
    label: String,
    card: Color,
    ink: Color,
    border: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = Modifier
            .height(32.dp)
            .background(if (focused) card else card.copy(alpha = 0.7f), shape)
            .border(if (focused) 2.dp else 1.dp, border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun IndexSurahCard(
    item: SurahItem,
    selected: Boolean,
    card: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(if (selected) gold.copy(alpha = 0.14f) else card, shape)
            .border(
                width = if (focused || selected) 2.dp else 1.dp,
                color = if (focused || selected) gold else border,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(34.dp)
                .background(gold.copy(alpha = 0.16f), RoundedCornerShape(17.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = arabicDigits(item.id),
                color = gold,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = if (selected) gold else ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    item.place.takeIf { it.isNotBlank() },
                    if (item.ayahCount > 0) "${arabicDigits(item.ayahCount)} آية" else null,
                ).joinToString(" • "),
                color = muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// شاشة المصحف
// ---------------------------------------------------------------------------

@Composable
fun MushafScreen(
    onBack: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }
    val surahs = remember { runCatching { QuranRepository.mushaf(context) }.getOrDefault(emptyList()) }

    var fontId by remember { mutableStateOf(prefs.getString("font", "amiri_quran") ?: "amiri_quran") }
    var night by remember { mutableStateOf(prefs.getBoolean("night", false)) }
    var fontSize by remember { mutableIntStateOf(prefs.getInt("font_size", 30).coerceIn(18, 60)) }

    val savedSurahId = remember(surahs) {
        val saved = prefs.getInt(KEY_LAST_SURAH, -1)
        surahs.firstOrNull { it.id == saved }?.id
    }
    val savedAyah = remember(surahs) { prefs.getInt(KEY_LAST_AYAH, 1).coerceAtLeast(1) }
    var readerSurahId by remember(surahs) { mutableStateOf(savedSurahId) }
    var readerAyah by remember(surahs) { mutableIntStateOf(savedAyah) }

    val paper = if (night) PaperNight else PaperDay
    val ink = if (night) InkNight else InkDay
    val muted = if (night) MutedNight else MutedDay
    val border = if (night) BorderNight else BorderDay
    val gold = if (night) GoldNight else GoldDay
    val card = if (night) PaperNightCard else PaperDayCard
    val family = remember(fontId, context) {
        runCatching {
            loadMushafFamily(context, MushafFonts.firstOrNull { it.id == fontId } ?: MushafFonts.firstOrNull() ?: error("no mushaf fonts"))
        }.getOrNull()
    }

    val openSurah: (Int, Int) -> Unit = { id, ayah ->
        readerSurahId = id
        readerAyah = ayah.coerceAtLeast(1)
        prefs.edit().putInt(KEY_LAST_SURAH, id).apply()
    }

    BackHandler {
        if (readerSurahId != null) readerSurahId = null else onBack()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(modifier = Modifier.fillMaxSize().background(paper)) {
            val openId = readerSurahId
            val current = surahs.firstOrNull { it.id == openId }
            if (surahs.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LightTopBar(
                        title = "المصحف",
                        subtitle = null,
                        ink = ink,
                        gold = gold,
                        border = border,
                        card = card,
                    ) {
                        LightChip(label = "رجوع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onBack)
                    }
                    TvEmptyState(
                        icon = "📖",
                        title = "نص المصحف مش مقروء",
                        hint = "ملف المصحف مش موجود في النسخة دي — جرّب تحميل النسخة من جديد.",
                        actionLabel = "رجوع",
                        onAction = onBack,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )
                }
            } else if (current == null) {
                SurahListScreen(
                    surahs = surahs,
                    lastSurahId = savedSurahId,
                    lastAyah = savedAyah,
                    paper = paper,
                    card = card,
                    ink = ink,
                    muted = muted,
                    border = border,
                    gold = gold,
                    night = night,
                    fontId = fontId,
                    onFont = { id ->
                        fontId = id
                        prefs.edit().putString("font", id).apply()
                    },
                    onNight = { value ->
                        night = value
                        prefs.edit().putBoolean("night", value).apply()
                    },
                    onOpenSurah = { id -> openSurah(id, 1) },
                    onResume = { id, ayah -> openSurah(id, ayah) },
                    onBack = onBack,
                    onOpenAudio = onOpenAudio,
                    onOpenRadios = onOpenRadios,
                )
            } else {
                key(current.id) {
                    MushafReaderScreen(
                        surahs = surahs,
                        surahId = current.id,
                        startAyah = readerAyah,
                        paper = paper,
                        ink = ink,
                        muted = muted,
                        border = border,
                        gold = gold,
                        card = card,
                        night = night,
                        fontId = fontId,
                        family = family,
                        fontSize = fontSize,
                        onFont = { id ->
                            fontId = id
                            prefs.edit().putString("font", id).apply()
                        },
                        onFontSize = { value ->
                            val clamped = value.coerceIn(18, 60)
                            fontSize = clamped
                            prefs.edit().putInt("font_size", clamped).apply()
                        },
                        onNight = {
                            night = !night
                            prefs.edit().putBoolean("night", night).apply()
                        },
                        onPageChanged = { sid, ayah ->
                            readerSurahId = sid
                            readerAyah = ayah
                            prefs.edit()
                                .putInt(KEY_LAST_SURAH, sid)
                                .putInt(KEY_LAST_AYAH, ayah)
                                .putInt("ayah_$sid", ayah)
                                .apply()
                        },
                        onOpenSurah = { id ->
                            val saved = prefs.getInt("ayah_$id", 1).coerceAtLeast(1)
                            openSurah(id, saved)
                        },
                        onBackToIndex = { readerSurahId = null },
                        onOpenAudio = onOpenAudio,
                    )
                }
            }
        }
    }
}

@Composable
private fun LightTopBar(
    title: String,
    subtitle: String?,
    ink: Color,
    gold: Color,
    border: Color,
    card: Color,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(READER_HEADER_DP.dp)
            .clipToBounds()
            .background(card)
            .border(1.dp, border)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = gold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        actions()
    }
}

@Composable
private fun SurahListScreen(
    surahs: List<MushafSurah>,
    lastSurahId: Int?,
    lastAyah: Int,
    paper: Color,
    card: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    night: Boolean,
    fontId: String,
    onFont: (String) -> Unit,
    onNight: (Boolean) -> Unit,
    onOpenSurah: (Int) -> Unit,
    onResume: (Int, Int) -> Unit,
    onBack: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    val lastSurah = surahs.firstOrNull { it.id == lastSurahId }
    Column(modifier = Modifier.fillMaxSize().background(paper)) {
        LightTopBar(
            title = "المصحف",
            subtitle = "${arabicDigits(surahs.size)} سورة · اختار سورة",
            ink = ink,
            gold = gold,
            border = border,
            card = card,
        ) {
            LightChip(label = "رجوع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onBack)
            LightChip(label = "استماع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenAudio)
            LightChip(label = "الإذاعات", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenRadios)
            LightChip(label = if (night) "نهاري" else "ليلي", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = { onNight(!night) })
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "الخط", color = muted, fontSize = 11.sp)
            MushafFonts.forEach { option ->
                LightChip(
                    label = option.label,
                    selected = fontId == option.id,
                    ink = ink,
                    gold = gold,
                    border = border,
                    card = card,
                    onAction = { onFont(option.id) },
                )
            }
        }

        SurahIndexContent(
            items = surahs.map { it.toSurahItem() },
            currentId = lastSurahId,
            currentLabel = lastSurah?.let { surah ->
                "آية ${arabicDigits(lastAyah.coerceIn(1, surah.ayahs.size.coerceAtLeast(1)))}"
            },
            card = card,
            ink = ink,
            muted = muted,
            border = border,
            gold = gold,
            onPick = { item ->
                if (item.id == lastSurahId && lastAyah > 1) {
                    onResume(item.id, lastAyah)
                } else {
                    onOpenSurah(item.id)
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}

@Composable
private fun MushafReaderScreen(
    surahs: List<MushafSurah>,
    surahId: Int,
    startAyah: Int,
    paper: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    card: Color,
    night: Boolean,
    fontId: String,
    family: FontFamily?,
    fontSize: Int,
    onFont: (String) -> Unit,
    onFontSize: (Int) -> Unit,
    onNight: () -> Unit,
    onPageChanged: (Int, Int) -> Unit,
    onOpenSurah: (Int) -> Unit,
    onBackToIndex: () -> Unit,
    onOpenAudio: () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val focusRequester = remember { FocusRequester() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val heightDp = maxHeight.value
        val widthDp = maxWidth.value
        val linesPerPage = ((heightDp - READER_HEADER_DP - 40f) / (fontSize * 1.75f)).toInt().coerceIn(6, 28)
        val charsPerLine = ((widthDp - 64f) / (fontSize * 0.52f)).toInt().coerceIn(24, 150)
        val pages = remember(surahs, charsPerLine, linesPerPage) {
            buildMushafPages(surahs, charsPerLine, linesPerPage)
        }
        val startIndex = remember(surahId, startAyah, pages) {
            val target = pages.indexOfFirst { it.surahId == surahId && startAyah in it.fromAyah..it.toAyah }
            if (target >= 0) target else pages.indexOfFirst { it.surahId == surahId }.coerceAtLeast(0)
        }
        var pageIndex by remember(startIndex, pages) { mutableIntStateOf(startIndex) }
        val page = pages.getOrNull(pageIndex)
        val surah = surahs.firstOrNull { it.id == page?.surahId }

        LaunchedEffect(pageIndex, pages) {
            val shown = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
            if (shown.surahId != surahId || shown.fromAyah != startAyah) {
                onPageChanged(shown.surahId, shown.fromAyah)
            }
        }

        LaunchedEffect(Unit) {
            runCatching { focusRequester.requestFocus() }
        }

        val turnPage: (Int) -> Unit = { delta ->
            if (pages.isNotEmpty()) {
                pageIndex = (pageIndex + delta).coerceIn(0, pages.lastIndex)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(paper)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft, Key.DirectionDown, Key.PageDown,
                        Key.MediaFastForward, Key.ChannelUp -> {
                            turnPage(1)
                            true
                        }
                        Key.DirectionRight, Key.DirectionUp, Key.PageUp,
                        Key.MediaRewind, Key.ChannelDown -> {
                            turnPage(-1)
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.Menu -> {
                            onBackToIndex()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            LightTopBar(
                title = if (surah != null) "سورة ${surah.name}" else "المصحف",
                subtitle = page?.let {
                    "صفحة ${arabicDigits(it.pageNo)} من ${arabicDigits(pages.size)}"
                },
                ink = ink,
                gold = gold,
                border = border,
                card = card,
            ) {
                LightChip(label = "السور", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onBackToIndex)
                LightChip(label = "السابقة", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = { turnPage(-1) })
                LightChip(label = "التالية", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = { turnPage(1) })
                LightChip(label = "أ-", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = { onFontSize(fontSize - 2) })
                LightChip(label = "أ+", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = { onFontSize(fontSize + 2) })
                LightChip(
                    label = MushafFonts.firstOrNull { it.id == fontId }?.label ?: "الخط",
                    selected = false,
                    ink = ink,
                    gold = gold,
                    border = border,
                    card = card,
                    onAction = {
                        val currentFont = MushafFonts.indexOfFirst { it.id == fontId }.coerceAtLeast(0)
                        onFont(MushafFonts[(currentFont + 1) % MushafFonts.size].id)
                    },
                )
                LightChip(label = if (night) "نهاري" else "ليلي", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onNight)
                LightChip(label = "استماع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenAudio)
            }

            if (page == null || surah == null) {
                TvEmptyState(
                    icon = "📖",
                    title = "السورة مش متاحة",
                    hint = "اختار سورة تانية من الفهرس.",
                    actionLabel = "السور",
                    onAction = onBackToIndex,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                val showBasmalaOnPage = surah.id != 1 && surah.id != 9 && page.fromAyah == 1
                val pageText = remember(page, surah) {
                    buildString {
                        for (index in (page.fromAyah - 1) until page.toAyah) {
                            val ayah = surah.ayahs.getOrNull(index) ?: continue
                            append(ayah)
                            append(" \uFD3F")
                            append(arabicDigits(index + 1))
                            append("\uFD3E ")
                        }
                    }
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    val innerW = maxWidth
                    val innerH = maxHeight
                    val shape = RoundedCornerShape(6.dp)
                    val innerShape = RoundedCornerShape(4.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(card, shape)
                            .border(2.dp, gold.copy(alpha = 0.65f), shape)
                            .padding(4.dp)
                            .border(1.dp, gold.copy(alpha = 0.35f), innerShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "سورة ${surah.name}",
                                color = gold,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                            Text(
                                text = listOfNotNull(
                                    surah.place.takeIf { it.isNotBlank() },
                                    "آيات ${arabicDigits(page.fromAyah)}-${arabicDigits(page.toAyah)}",
                                ).joinToString(" · "),
                                color = muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        if (showBasmalaOnPage) {
                            Text(
                                text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ",
                                color = ink,
                                fontFamily = family,
                                fontSize = (fontSize * 0.9f).sp,
                                lineHeight = (fontSize * 1.5f).sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            )
                        }
                        val basmalaHeight = if (showBasmalaOnPage) (fontSize * 1.5f).dp + 4.dp else 0.dp
                        val availableHeight = innerH - 78.dp - basmalaHeight
                        val textHeightPx = with(density) { availableHeight.coerceAtLeast(80.dp).roundToPx() }
                        val textWidthPx = with(density) { (innerW - 32.dp).coerceAtLeast(120.dp).roundToPx() }

                        val fittedSize = remember(page, surah.id, fontSize, textWidthPx, textHeightPx, family) {
                            var size = fontSize
                            var measured = measurer.measure(
                                text = AnnotatedString(pageText),
                                style = TextStyle(
                                    fontFamily = family,
                                    fontSize = size.sp,
                                    lineHeight = (size * 1.75f).sp,
                                ),
                                constraints = Constraints(maxWidth = textWidthPx),
                            )
                            while (measured.size.height > textHeightPx && size > 16) {
                                size -= 2
                                measured = measurer.measure(
                                    text = AnnotatedString(pageText),
                                    style = TextStyle(
                                        fontFamily = family,
                                        fontSize = size.sp,
                                        lineHeight = (size * 1.75f).sp,
                                    ),
                                    constraints = Constraints(maxWidth = textWidthPx),
                                )
                            }
                            size
                        }

                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                        ) {
                            Text(
                                text = pageText,
                                color = ink,
                                fontFamily = family,
                                fontSize = fittedSize.sp,
                                lineHeight = (fittedSize * 1.75f).sp,
                                textAlign = TextAlign.Justify,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().height(26.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "يمين/شمال لتقليب الصفحة · وسط للفهرس",
                                color = muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(22.dp)
                                    .background(gold.copy(alpha = 0.14f), RoundedCornerShape(11.dp))
                                    .border(1.dp, gold.copy(alpha = 0.55f), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = arabicDigits(page.pageNo),
                                    color = gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = "${arabicDigits(pages.size)} صفحة",
                                color = muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LightChip(
    label: String,
    selected: Boolean,
    ink: Color,
    gold: Color,
    border: Color,
    card: Color,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .height(26.dp)
            .background(
                color = when {
                    selected -> gold.copy(alpha = 0.22f)
                    focused -> gold.copy(alpha = 0.12f)
                    else -> card.copy(alpha = 0.75f)
                },
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (selected || focused) gold else border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) gold else ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
