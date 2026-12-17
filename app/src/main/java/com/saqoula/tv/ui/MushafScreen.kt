package com.saqoula.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.MushafSurah
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.ui.theme.SaqoulaFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ---------------------------------------------------------------------------
// ألوان ورق المصحف: نهاري ورقي فاتح جدًا، وليلي كحلي غامق مريح للعين.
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

/** خيارات الخطوط في شاشة المصحف (أميري قرآن · نجدول · نسخ · خط النظام). */
private data class MushafFontOption(val id: String, val label: String, val resName: String)

private val MushafFonts = listOf(
    MushafFontOption("amiri_quran", "أميري قرآن", "amiri_quran"),
    MushafFontOption("najdul", "نجدول", "najdul"),
    MushafFontOption("naskh", "نسخ", "naskh"),
    MushafFontOption("system", "خط النظام", ""),
)

private fun arabicDigits(value: Int): String =
    value.toString().map { if (it in '0'..'9') ('٠' + (it - '0')) else it }.joinToString("")

private fun loadMushafFamily(context: Context, option: MushafFontOption): FontFamily? {
    if (option.resName.isEmpty()) return null
    val resId = SaqoulaFonts.resourceId(context, option.resName)
    if (resId == 0) return null
    return FontFamily(Font(resId, FontWeight.Normal))
}

/**
 * شاشة «المصحف»: قايمة السور (8 أعمدة كروت بيضا + شريط الخط والوضع) وقراءة
 * السورة كاملة ملء الشاشة على ورق فاتح بخط قرآني وأرقام آيات مرسومة.
 * كل الاختيارات (الخط/الوضع/المقاس/آخر سورة وموضع القراءة) محفوظة.
 */
@Composable
fun MushafScreen(
    onBack: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }
    val surahs = remember { QuranRepository.mushaf(context) }

    var fontId by remember { mutableStateOf(prefs.getString("font", "amiri_quran") ?: "amiri_quran") }
    var night by remember { mutableStateOf(prefs.getBoolean("night", false)) }
    var fontSize by remember { mutableIntStateOf(prefs.getInt("font_size", 30)) }
    // نفتح على آخر سورة اتقريت (محفوظة) بدل الفاتحة، ولو مفيش حاجة محفوظة
    // بنفتح فهرس الـ114 سورة.
    val savedSurahId = remember {
        prefs.getInt(KEY_LAST_SURAH, -1).takeIf { id -> surahs.any { it.id == id } }
    }
    val savedAyah = remember { prefs.getInt(KEY_LAST_AYAH, 1).coerceAtLeast(1) }
    var openSurahId by remember { mutableStateOf<Int?>(savedSurahId) }
    var lastReadSurah by remember { mutableStateOf<Int?>(savedSurahId) }
    var lastReadAyah by remember { mutableIntStateOf(if (savedSurahId != null) savedAyah else 1) }

    val paper = if (night) PaperNight else PaperDay
    val ink = if (night) InkNight else InkDay
    val muted = if (night) MutedNight else MutedDay
    val border = if (night) BorderNight else BorderDay
    val gold = if (night) GoldNight else GoldDay
    val card = if (night) PaperNightCard else PaperDayCard
    val family = remember(fontId, context) {
        loadMushafFamily(context, MushafFonts.firstOrNull { it.id == fontId } ?: MushafFonts.first())
    }

    BackHandler {
        if (openSurahId != null) openSurahId = null else onBack()
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(modifier = Modifier.fillMaxSize().background(paper)) {
            val current = surahs.firstOrNull { it.id == openSurahId }
            if (current == null) {
                SurahListScreen(
                    surahs = surahs,
                    lastSurahId = lastReadSurah,
                    lastAyah = lastReadAyah,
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
                    onOpenSurah = { id ->
                        openSurahId = id
                        lastReadSurah = id
                        lastReadAyah = prefs.getInt("ayah_$id", 1).coerceAtLeast(1)
                        prefs.edit().putInt(KEY_LAST_SURAH, id).apply()
                    },
                    onBack = onBack,
                    onOpenAudio = onOpenAudio,
                    onOpenRadios = onOpenRadios,
                )
            } else {
                key(current.id) {
                MushafReaderScreen(
                    surah = current,
                    surahs = surahs,
                    paper = paper,
                    ink = ink,
                    muted = muted,
                    border = border,
                    gold = gold,
                    card = card,
                    night = night,
                    family = family,
                    fontSize = fontSize,
                    prefs = prefs,
                    onFontSize = { value ->
                        val clamped = value.coerceIn(18, 60)
                        fontSize = clamped
                        prefs.edit().putInt("font_size", clamped).apply()
                    },
                    onNight = {
                        night = !night
                        prefs.edit().putBoolean("night", night).apply()
                    },
                    onSwitchSurah = { id ->
                        openSurahId = id
                        lastReadSurah = id
                        lastReadAyah = prefs.getInt("ayah_$id", 1).coerceAtLeast(1)
                        prefs.edit().putInt(KEY_LAST_SURAH, id).apply()
                    },
                    onBackToList = {
                        openSurahId = null
                        val saved = prefs.getInt(KEY_LAST_SURAH, -1)
                        lastReadSurah = saved.takeIf { id -> surahs.any { it.id == id } }
                        lastReadAyah = prefs.getInt(KEY_LAST_AYAH, 1).coerceAtLeast(1)
                    },
                )
                }
            }
        }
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
    onBack: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    val lastSurah = surahs.firstOrNull { it.id == lastSurahId }
    val lastIndex = surahs.indexOfFirst { it.id == lastSurahId }
    val targetIndex = if (lastIndex >= 0) lastIndex else 0
    val targetId = surahs.getOrNull(targetIndex)?.id
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = ((targetIndex / 8) * 8).coerceAtLeast(0),
    )
    val targetFocus = remember { FocusRequester() }
    LaunchedEffect(targetId) {
        delay(140)
        runCatching { targetFocus.requestFocus() }
    }
    Column(modifier = Modifier.fillMaxSize().background(paper)) {
        // الشريط العلوي
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LightChip(label = "رجوع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onBack)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "المصحف",
                    color = ink,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = if (lastSurah != null) {
                        "${arabicDigits(surahs.size)} سورة · آخر قراءة: ${lastSurah.name} · آية ${arabicDigits(lastAyah.coerceIn(1, lastSurah.ayahs.size.coerceAtLeast(1)))}"
                    } else {
                        "${arabicDigits(surahs.size)} سورة · اختار سورة عشان تبدأ القراءة"
                    },
                    color = muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            if (lastSurah != null) {
                LightChip(
                    label = "متابعة ${lastSurah.name} · آية ${arabicDigits(lastAyah.coerceIn(1, lastSurah.ayahs.size.coerceAtLeast(1)))}",
                    selected = true,
                    ink = ink,
                    gold = gold,
                    border = border,
                    card = card,
                    onAction = { onOpenSurah(lastSurah.id) },
                )
            }
            LightChip(label = "استماع", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenAudio)
            LightChip(label = "الإذاعات", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenRadios)
        }

        // شبكة السور: 8 أعمدة كروت بيضا
        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            state = gridState,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            gridItems(items = surahs, key = { it.id }) { surah ->
                SurahCard(
                    surah = surah,
                    isLast = surah.id == lastSurahId,
                    lastAyah = lastAyah,
                    modifier = if (surah.id == targetId) Modifier.focusRequester(targetFocus) else Modifier,
                    card = card,
                    ink = ink,
                    muted = muted,
                    border = border,
                    gold = gold,
                    onClick = { onOpenSurah(surah.id) },
                )
            }
        }

        // الشريط السفلي: الخط + الوضع
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (night) Color(0xFF151A22) else Color(0xFFF5EFE2))
                .border(1.dp, border)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "الخط", color = muted, fontSize = 12.sp)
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
            Spacer(Modifier.weight(1f))
            Text(text = "الوضع", color = muted, fontSize = 12.sp)
            LightChip(label = "نهاري", selected = !night, ink = ink, gold = gold, border = border, card = card, onAction = { onNight(false) })
            LightChip(label = "ليلي", selected = night, ink = ink, gold = gold, border = border, card = card, onAction = { onNight(true) })
        }
    }
}

@Composable
private fun SurahCard(
    surah: MushafSurah,
    isLast: Boolean,
    lastAyah: Int,
    modifier: Modifier = Modifier,
    card: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(150.dp)
            .background(card, shape)
            .then(if (isLast) Modifier.background(gold.copy(alpha = 0.12f), shape) else Modifier)
            .border(
                width = if (focused || isLast) 2.dp else 1.dp,
                color = if (focused || isLast) gold else border,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusLift(focused, cornerRadius = 10.dp)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = arabicDigits(surah.id), color = gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (surah.place.isNotEmpty()) {
                Text(text = surah.place, color = muted, fontSize = 11.sp, maxLines = 1)
            }
        }
        Text(
            text = surah.name,
            color = ink,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (isLast) {
                "آخر قراءة · آية ${arabicDigits(lastAyah.coerceIn(1, surah.ayahs.size.coerceAtLeast(1)))}"
            } else {
                "${arabicDigits(surah.ayahs.size)} آية"
            },
            color = if (isLast) gold else muted,
            fontSize = 12.sp,
            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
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
            .focusLift(focused, cornerRadius = 999.dp)
            .clickable { onAction() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) gold else ink,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MushafReaderScreen(
    surah: MushafSurah,
    surahs: List<MushafSurah>,
    paper: Color,
    ink: Color,
    muted: Color,
    border: Color,
    gold: Color,
    card: Color,
    night: Boolean,
    family: FontFamily?,
    fontSize: Int,
    prefs: android.content.SharedPreferences,
    onFontSize: (Int) -> Unit,
    onNight: () -> Unit,
    onSwitchSurah: (Int) -> Unit,
    onBackToList: () -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val showBasmala = surah.id != 1 && surah.id != 9
    val headerCount = if (showBasmala) 1 else 0

    val savedAyah = remember(surah.id) {
        val own = prefs.getInt("ayah_${surah.id}", 0)
        when {
            own in 1..surah.ayahs.size -> own
            prefs.getInt(KEY_LAST_SURAH, -1) == surah.id ->
                prefs.getInt(KEY_LAST_AYAH, 1).coerceIn(1, surah.ayahs.size)
            else -> 1
        }
    }
    val savedOffset = remember(surah.id) {
        val hasSaved = prefs.getInt("ayah_${surah.id}", 0) in 1..surah.ayahs.size ||
            prefs.getInt(KEY_LAST_SURAH, -1) == surah.id
        if (hasSaved) prefs.getInt("offset_${surah.id}", 0).coerceIn(0, 6000) else 0
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (savedAyah - 1).coerceIn(0, surah.ayahs.size - 1) + headerCount,
        initialFirstVisibleItemScrollOffset = savedOffset,
    )

    var showChrome by remember { mutableStateOf(true) }
    var chipFocus by remember { mutableIntStateOf(0) }
    var currentAyah by remember { mutableIntStateOf(savedAyah) }
    var interaction by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }

    val index = surahs.indexOfFirst { it.id == surah.id }.coerceAtLeast(0)
    val previous = surahs.getOrNull((index - 1 + surahs.size) % surahs.size)
    val next = surahs.getOrNull((index + 1) % surahs.size)

    val chipLabels = listOf("السور", "السابقة", "التالية", "أ-", "أ+", if (night) "نهاري" else "ليلي")

    val activateChip: (Int) -> Unit = { which ->
        when (which) {
            0 -> onBackToList()
            1 -> previous?.let { onSwitchSurah(it.id) }
            2 -> next?.let { onSwitchSurah(it.id) }
            3 -> onFontSize(fontSize - 2)
            4 -> onFontSize(fontSize + 2)
            5 -> onNight()
        }
    }

    LaunchedEffect(surah.id) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(surah.id, showChrome, chipFocus, interaction) {
        if (!showChrome) return@LaunchedEffect
        delay(if (chipFocus < 0) 3500 else 6000)
        showChrome = false
        chipFocus = -1
    }
    LaunchedEffect(surah.id, listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (first, offset) ->
                val ayahNo = (first - headerCount).coerceIn(0, surah.ayahs.size - 1) + 1
                currentAyah = ayahNo
                prefs.edit()
                    .putInt(KEY_LAST_SURAH, surah.id)
                    .putInt(KEY_LAST_AYAH, ayahNo)
                    .putInt("ayah_${surah.id}", ayahNo)
                    .putInt("offset_${surah.id}", offset)
                    .apply()
            }
    }

    val pageDelta = with(density) { 160.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(paper)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> {
                        interaction += 1
                        scope.launch { listState.scrollBy(pageDelta) }
                        true
                    }
                    Key.DirectionUp -> {
                        interaction += 1
                        scope.launch { listState.scrollBy(-pageDelta) }
                        true
                    }
                    Key.DirectionLeft -> {
                        interaction += 1
                        if (showChrome && chipFocus >= 0) {
                            chipFocus = (chipFocus - 1 + chipLabels.size) % chipLabels.size
                        } else {
                            previous?.let { onSwitchSurah(it.id) }
                        }
                        true
                    }
                    Key.DirectionRight -> {
                        interaction += 1
                        if (showChrome && chipFocus >= 0) {
                            chipFocus = (chipFocus + 1) % chipLabels.size
                        } else {
                            next?.let { onSwitchSurah(it.id) }
                        }
                        true
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        interaction += 1
                        when {
                            !showChrome -> {
                                showChrome = true
                                chipFocus = 0
                            }
                            chipFocus < 0 -> {
                                showChrome = true
                                chipFocus = 0
                            }
                            else -> activateChip(chipFocus)
                        }
                        true
                    }
                    Key.Menu -> {
                        interaction += 1
                        showChrome = !showChrome
                        chipFocus = if (showChrome) 0 else -1
                        true
                    }
                    Key.MediaFastForward, Key.ChannelUp -> {
                        interaction += 1
                        onFontSize(fontSize + 2)
                        showChrome = true
                        true
                    }
                    Key.MediaRewind, Key.ChannelDown -> {
                        interaction += 1
                        onFontSize(fontSize - 2)
                        showChrome = true
                        true
                    }
                    else -> false
                }
            },
    ) {
        // نص السورة: من الحرف للحرف، من غير أي حواف سودا
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showBasmala) {
                item(key = "basmala_${surah.id}") {
                    Text(
                        text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ",
                        color = ink,
                        fontFamily = family,
                        fontSize = (fontSize + 2).sp,
                        lineHeight = ((fontSize + 2) * 1.7f).sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    )
                }
            }
            itemsIndexed(
                items = surah.ayahs,
                key = { ayahIndex, _ -> "ayah_${surah.id}_$ayahIndex" },
            ) { ayahIndex, ayah ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = if (fontSize < 26) 2.dp else 1.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = ayah,
                        color = ink,
                        fontFamily = family,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.9f).sp,
                        textAlign = TextAlign.Justify,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    AyahMarker(
                        number = ayahIndex + 1,
                        color = ink,
                        fontSize = fontSize,
                    )
                }
            }
            item(key = "tail_${surah.id}") {
                Spacer(Modifier.height(90.dp))
            }
        }

        // شريط المعلومات والأزرار: وسط يظهره ويختار «السور»، ووسط برضه يفتح الفهرس
        if (showChrome) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(if (night) Color(0xE6151A22) else Color(0xEEF7F1E4))
                    .border(1.dp, border)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chipLabels.forEachIndexed { chipIndex, label ->
                    LightChip(
                        label = label,
                        selected = chipFocus == chipIndex,
                        ink = ink,
                        gold = gold,
                        border = border,
                        card = card,
                        onAction = {
                            interaction += 1
                            chipFocus = chipIndex
                            activateChip(chipIndex)
                        },
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سورة ${surah.name}",
                        color = ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = "آية ${arabicDigits(currentAyah)} من ${arabicDigits(surah.ayahs.size)} · ${arabicDigits(index + 1)} من ${arabicDigits(surahs.size)} · وسط للأزرار · فوق/تحت للتمرير",
                        color = muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** رقم الآية داخل زخرفة نجمية/شمسية مرسومة بـCanvas. */
@Composable
private fun AyahMarker(
    number: Int,
    color: Color,
    fontSize: Int,
) {
    val sizeDp = (fontSize * 0.95f).coerceIn(22f, 46f)
    Box(
        modifier = Modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = this.size.minDimension * 0.48f
            val inner = this.size.minDimension * 0.36f
            val star = Path()
            for (i in 0 until 16) {
                val r = if (i % 2 == 0) outer else inner
                val angle = (i * 22.5 - 90.0) * PI / 180.0
                val x = c.x + (r * cos(angle)).toFloat()
                val y = c.y + (r * sin(angle)).toFloat()
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            drawPath(star, color = color, style = Stroke(width = this.size.minDimension * 0.055f))
            drawCircle(color = color, radius = this.size.minDimension * 0.30f, center = c, style = Stroke(width = this.size.minDimension * 0.045f))
        }
        Text(
            text = arabicDigits(number),
            color = color,
            fontSize = (fontSize * 0.42f).sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
