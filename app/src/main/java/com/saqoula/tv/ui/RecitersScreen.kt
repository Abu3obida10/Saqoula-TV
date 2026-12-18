package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.Context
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.90.0 — شاشة «القرّاء»:
 *   • الهيدر المضغوط ثابت فوق (صف واحد) والتبويبات تحته مباشرة، والقايمة weight(1f)
 *     مقصوصة تحتهما — مفيش تراكب ولا قطع.
 *   • اختيار السورة بفهرس مألوف (رقم · اسم · مكية/مدنية · عدد الآيات + بحث).
 *   • أي قراءة للبيانات ملفوفة بحماية عشان الشاشة ما تقعش لو الملف ناقص.
 */
@Composable
fun RecitersScreen(
    onBack: () -> Unit,
    onOpenRoute: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }
    val suwar: List<Surah> = remember {
        runCatching { QuranRepository.suwar(context) }.getOrDefault(emptyList())
    }
    var reciters by remember { mutableStateOf<List<Reciter>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }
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
    var query by remember { mutableStateOf("") }

    BackHandler {
        if (pickerOpen) pickerOpen = false else onBack()
    }

    LaunchedEffect(attempt) {
        loading = true
        val fresh = runCatching { RemoteData.reciters() }.getOrNull()
        if (!fresh.isNullOrEmpty()) reciters = fresh
        loading = false
    }

    val shown: List<Reciter> = remember(reciters, query) {
        reciters.filter { reciter -> faithNameMatches(repairArabicText(reciter.name), query) }
    }
    val surahName = suwar.firstOrNull { it.id == surahId }?.name ?: "البقرة"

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

    Box(modifier = Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        rememberTvListFocus(listState)
    GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
            ) {
                CollapsibleBand(listState = listState) {
                FaithHeader(
                    title = "القرّاء",
                    subtitle = if (loading) "بنحضّر القايمة…" else "${reciters.size} قارئ • ${suwar.size} سورة",
                    onBack = onBack,
                    extra = {
                        FaithChip(
                            label = "السورة: $surahName",
                            selected = pickerOpen,
                            onAction = { pickerOpen = true },
                        )
                    },
                )
                }

                FaithSearchField(
                    query = query,
                    placeholder = "ابحث باسم القارئ (عربي أو إنجليزي)",
                    onQuery = { query = it },
                )

                Spacer(Modifier.height(4.dp))

                when {
                    loading && reciters.isEmpty() -> TvLoadingState(
                        label = "بنجيب قايمة القرّاء…",
                        rows = 8,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )

                    reciters.isEmpty() -> TvErrorState(
                        title = "قايمة القرّاء مش واصلة",
                        message = FriendlyError.noConnection(),
                        tech = "reciters.json • محاولة $attempt",
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onRetry = { attempt += 1 },
                    )

                    shown.isEmpty() -> TvEmptyState(
                        icon = "🔍",
                        title = "مفيش قارئ بالاسم ده",
                        hint = "جرّب اسم تاني، أو امسح البحث ترجع القايمة كلها.",
                        actionLabel = "امسح البحث",
                        onAction = { query = "" },
                        tech = "بحث: $query",
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 2.dp),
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
                                        runCatching {
                                            prefs.edit().putInt(KEY_LAST_SURAH, surahId).apply()
                                            AudioPlayback.playList(queue, index)
                                            AudioPlayback.requestOpenPlayer()
                                        }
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
            SurahPickerOverlay(
                items = suwar.map { it.toSurahItem() },
                currentId = surahId,
                onPick = { item ->
                    surahId = item.id
                    runCatching { prefs.edit().putInt(KEY_LAST_SURAH, item.id).apply() }
                    pickerOpen = false
                },
                onClose = { pickerOpen = false },
            )
        }
    }
}

/** لوحة اختيار السورة: فهرس عربي مألوف مع بحث. */
@Composable
private fun SurahPickerOverlay(
    items: List<SurahItem>,
    currentId: Int?,
    onPick: (SurahItem) -> Unit,
    onClose: () -> Unit,
) {
    // 0.90.44: اللوحة على مقاس الشاشة الفعلي — ما تطلعش برة ولا تتقص في أي جهاز.
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val panelWidth = (screenWidth - 24).coerceIn(260, 780).dp
    val panelHeight = (screenHeight - 24).coerceIn(200, 600).dp
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(panelWidth)
                .height(panelHeight)
                .background(CardNavy, RoundedCornerShape(10.dp))
                .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .clickable { }
                .padding(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(34.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "اختار السورة · ${arabicDigits(items.size)} سورة",
                    color = Gold,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                FaithChip(label = "قفل", selected = false, onAction = onClose)
            }
            Spacer(Modifier.height(4.dp))
            SurahIndexContent(
                items = items,
                currentId = currentId,
                currentLabel = null,
                card = CardNavyHigh,
                ink = SoftWhite,
                muted = Muted,
                border = Line,
                gold = Gold,
                onPick = onPick,
                modifier = Modifier.fillMaxWidth().weight(1f),
                gridBackground = CardNavy,
            )
        }
    }
}
