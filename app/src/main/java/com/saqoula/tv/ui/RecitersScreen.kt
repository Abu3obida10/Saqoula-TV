package com.saqoula.tv.ui

import androidx.compose.ui.draw.clipToBounds

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.Surah
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.60.0 — شاشة «القرّاء»: 246 قارئ + اختيار السورة.
 *
 * 0.67.0 — على قاعدة الشاشات الجديدة:
 *   • الجذر fillMaxSize بلا حشو رأسي والهامش الأفقي 8dp بس.
 *   • التنقل والروايات في سطر تبويبات واحد ([FaithTabStrip]) — مفيش سطرين.
 *   • أول صف تحت التبويبات على طول (مفيش Spacer زايد) والقايمة weight(1f).
 *   • صفوف 44dp وخط 15sp، ولوحة السورة صفوفها 34dp بخط 13sp.
 */
@Composable
fun RecitersScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }
    val suwar = remember { QuranRepository.suwar(context) }
    var reciters by remember { mutableStateOf<List<Reciter>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(0) }
    // نفتح على آخر سورة اتسمعت/اتقريت (محفوظة) بدل الفاتحة، ولو مفيش حاجة
    // محفوظة نبدأ بالبقرة.
    var surahId by remember {
        mutableStateOf(
            prefs.getInt(KEY_LAST_SURAH, -1)
                .takeIf { id -> id > 0 && suwar.any { it.id == id } }
                ?: suwar.firstOrNull { it.id == 2 }?.id
                ?: suwar.firstOrNull()?.id
                ?: 2
        )
    }
    var pickerOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    val pickerFocus = remember { FocusRequester() }

    BackHandler {
        if (pickerOpen) pickerOpen = false else onBack()
    }

    LaunchedEffect(attempt) {
        loading = true
        val fresh = RemoteData.reciters()
        if (!fresh.isNullOrEmpty()) reciters = fresh
        loading = false
    }

    val riwayat = remember(reciters) {
        reciters.asSequence()
            .flatMap { it.moshafs.asSequence() }
            .map { it.name.substringBefore(" - ").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(5)
            .toList()
    }
    val filters = remember(riwayat) { listOf("الكل") + riwayat }
    val shown: List<Reciter> = remember(reciters, filter, query) {
        val riwaya = riwayat.getOrNull(filter - 1)
        val trimmed = query.trim()
        reciters
            .filter { reciter ->
                riwaya == null || reciter.moshafs.any { it.name.substringBefore(" - ").trim() == riwaya }
            }
            .filter { reciter -> trimmed.isEmpty() || repairArabicText(reciter.name).contains(trimmed) }
    }
    val surahName = suwar.firstOrNull { it.id == surahId }?.name ?: "البقرة"

    // 0.64.0: قايمة القرّاء اللي على الشاشة هي قايمة المشغّل المشترك، وكل قارئ
    // بيقرأ السورة المختارة — الضغطة على أي صف بتشغّل على طول.
    val queue = remember(shown, surahId) {
        shown.map { reciter ->
            val moshaf = reciter.moshafs.firstOrNull()
            val url = moshaf?.let { QuranRepository.surahUrl(it, surahId) }.orEmpty()
            AudioTrack(
                key = url,
                title = "سورة $surahName — " + repairArabicText(reciter.name),
                subtitle = moshaf?.name,
                url = url,
                kind = AudioKind.QURAN,
            )
        }
    }

    LaunchedEffect(searchOpen) {
        if (searchOpen) runCatching { searchFocus.requestFocus() }
    }
    LaunchedEffect(pickerOpen) {
        if (pickerOpen) runCatching { pickerFocus.requestFocus() }
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            FaithHeader(
                title = "القرّاء",
                subtitle = if (loading) "بنحضّر القايمة…" else "${reciters.size} قارئ • ${suwar.size} سورة",
                onBack = onBack,
                extra = {
                    FaithHeaderButton(
                        label = "بحث",
                        selected = searchOpen,
                        onAction = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        },
                    )
                    FaithChip(
                        label = "السورة: $surahName",
                        selected = pickerOpen,
                        onAction = { pickerOpen = true },
                    )
                },
            )

            // 0.67.0: تنقل شاشات الدين + روايات القرّاء في سطر واحد.
            FaithTabStrip(
                current = "reciters",
                onOpen = onOpenRoute,
                filters = filters,
                selected = filter.coerceIn(0, (filters.size - 1).coerceAtLeast(0)),
                onSelect = { filter = it },
            )

            if (searchOpen) {
                SearchField(query = query, focusRequester = searchFocus, onQuery = { query = it })
                Spacer(Modifier.height(SaqoulaSpace.S4))
            }

            when {
                loading && shown.isEmpty() -> TvLoadingState(
                    label = "بنجيب قايمة القرّاء…",
                    rows = 8,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )

                shown.isEmpty() -> TvErrorState(
                    title = "قايمة القرّاء مش واصلة",
                    message = FriendlyError.noConnection(),
                    tech = "reciters.json • محاولة $attempt",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                ) {
                    itemsIndexed(items = shown) { index, reciter ->
                        val moshaf = reciter.moshafs.firstOrNull()
                        val url = moshaf?.let { QuranRepository.surahUrl(it, surahId) }
                        val name = repairArabicText(reciter.name)
                        val playing = url != null && AudioPlayback.isPlaying(url)
                        FaithRow(
                            index = index,
                            badge = name.take(1),
                            title = name,
                            hint = moshaf?.name?.substringBefore(" - ")?.trim(),
                            trailing = if (playing) "شغال دلوقتي" else null,
                            playing = playing,
                            onPlay = {
                                if (url != null) {
                                    prefs.edit().putInt(KEY_LAST_SURAH, surahId).apply()
                                    AudioPlayback.playList(queue, index)
                                    AudioPlayback.requestOpenPlayer()
                                }
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            AudioBar()
            FaithStatus(text = "${shown.size} قارئ • السورة: $surahName • ${suwar.size} سورة")
        }
    }

    if (pickerOpen) {
        SurahPicker(
            suwar = suwar,
            current = surahId,
            focusRequester = pickerFocus,
            onPick = {
                surahId = it.id
                prefs.edit().putInt(KEY_LAST_SURAH, it.id).apply()
                pickerOpen = false
            },
            onClose = { pickerOpen = false },
        )
    }
}

/** خانة البحث: أساسية ومش بتعتمد على أي مكتبة زيادة. */
@Composable
private fun SearchField(
    query: String,
    focusRequester: FocusRequester,
    onQuery: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier = Modifier
            .width(340.dp)
            .height(38.dp)
            .background(CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isEmpty()) {
            Text(text = "اكتب اسم القارئ", color = Muted, fontSize = 13.sp)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = SoftWhite, fontSize = 13.sp),
            cursorBrush = SolidColor(Gold),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
    }
}

/** قايمة الـ114 سورة في لوحة وسط الشاشة. */
@Composable
private fun SurahPicker(
    suwar: List<Surah>,
    current: Int,
    focusRequester: FocusRequester,
    onPick: (Surah) -> Unit,
    onClose: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(560.dp)
                .height(640.dp)
                .background(CardNavy, RoundedCornerShape(10.dp))
                .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "اختار السورة · ${suwar.size} سورة",
                    color = Gold,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                FaithChip(label = "قفل", selected = false, onAction = onClose)
            }
            val currentIndex = suwar.indexOfFirst { it.id == current }.coerceAtLeast(0)
            val pickerState = rememberLazyListState(
                initialFirstVisibleItemIndex = (currentIndex - 2).coerceAtLeast(0),
            )
            LazyColumn(
                state = pickerState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(items = suwar) { index, surah ->
                    var focused by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(6.dp)
                    val selected = surah.id == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .then(if (index == currentIndex) Modifier.focusRequester(focusRequester) else Modifier)
                            .background(
                                when {
                                    focused -> CardNavyHigh
                                    selected -> Gold.copy(alpha = 0.14f)
                                    else -> CardNavy
                                },
                                shape,
                            )
                            .border(
                                if (focused) 2.dp else 1.dp,
                                if (focused || selected) Gold else Line,
                                shape,
                            )
                            .onFocusChanged { focused = it.isFocused }
                            .clickable { onPick(surah) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = surah.id.toString(),
                            color = if (selected) Gold else Muted,
                            fontSize = 12.sp,
                        )
                        Text(
                            text = surah.name,
                            color = if (selected) Gold else SoftWhite,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
