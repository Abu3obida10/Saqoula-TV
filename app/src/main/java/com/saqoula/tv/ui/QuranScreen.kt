package com.saqoula.tv.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.Moshaf
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.Surah
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.90.0 — شاشة «القرآن الكريم»:
 *   • تفتح على «المصحف» (صفحات مصحف — صفحة صفحة بالتنقل، مش سكرول).
 *   • تبويب «التلاوة» لقايمة القرّاء والاستماع، وتبويب «الإذاعات».
 *   • الهيدر المضغوط (38dp) ثابت فوق والمحتوى يبدأ تحته مباشرة بلا تراكب.
 *   • كل قراءات البيانات محمية عشان مفيش كراش لو ملف ناقص.
 */
@Composable
fun QuranScreen(
    onBack: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    var mode by remember { mutableStateOf("mushaf") }
    BackHandler(enabled = mode == "listen") { mode = "mushaf" }

    if (mode == "mushaf") {
        MushafScreen(
            onBack = onBack,
            onOpenAudio = { mode = "listen" },
            onOpenRadios = onOpenRadios,
        )
        return
    }

    val context = LocalContext.current
    val prefs = remember {
        runCatching { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }.getOrNull()
    }
    var reciters by remember {
        mutableStateOf(
            runCatching { QuranRepository.recitersFromAsset(context) }.getOrDefault(emptyList())
        )
    }
    val suwar: List<Surah> = remember {
        runCatching { QuranRepository.suwar(context) }.getOrDefault(emptyList())
    }
    var lastPickedSurah by remember { mutableStateOf(prefs?.getInt(KEY_LAST_SURAH, -1) ?: -1) }
    var loading by remember { mutableStateOf(reciters.isEmpty()) }
    var reciterIndex by remember { mutableStateOf(0) }
    var moshafIndex by remember { mutableStateOf(0) }
    var surahQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (reciters.isNotEmpty() && reciters.first().name.isNotEmpty()) {
            loading = false
            return@LaunchedEffect
        }
        val fresh = runCatching { RemoteData.reciters() }.getOrNull()
        if (!fresh.isNullOrEmpty()) reciters = fresh
        loading = false
    }

    val reciter: Reciter? = reciters.getOrNull(reciterIndex) ?: reciters.firstOrNull()
    val moshaf: Moshaf? = reciter?.moshafs?.getOrNull(moshafIndex) ?: reciter?.firstMoshaf
    val surahs = remember(moshaf, suwar) {
        val names = suwar.associateBy { it.id }
        val listed = moshaf?.surahs.orEmpty().distinct().sorted()
        val ids = if (listed.isEmpty()) suwar.map { it.id } else listed
        ids.mapNotNull { id ->
            val s = names[id] ?: return@mapNotNull null
            Surah(id, s.name, s.place, s.ayahCount)
        }
    }
    val shownSurahs = remember(surahs, surahQuery) {
        val trimmed = surahQuery.trim()
        if (trimmed.isEmpty()) {
            surahs
        } else {
            surahs.filter { surah ->
                surah.name.contains(trimmed) || surah.id.toString() == trimmed ||
                    arabicDigits(surah.id) == trimmed
            }
        }
    }
    val surahListState = rememberLazyListState()
    rememberTvListFocus(surahListState)
    LaunchedEffect(surahs, surahQuery) {
        if (surahQuery.isBlank()) {
            val savedIndex = surahs.indexOfFirst { it.id == lastPickedSurah }
            if (savedIndex > 0) surahListState.scrollToItem(savedIndex - 1)
        }
    }
    val queue = remember(surahs, moshaf, reciter) {
        val target = moshaf
        val reciterName = reciter?.name
        if (target == null) {
            emptyList()
        } else {
            surahs.map { surah ->
                val url = QuranRepository.surahUrl(target, surah.id)
                AudioTrack(
                    key = url,
                    title = "سورة ${surah.name}",
                    subtitle = reciterName,
                    url = url,
                    kind = AudioKind.QURAN,
                )
            }
        }
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
            CollapsibleBand(listState = surahListState) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_HEADER_DP.dp)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FaithBackButton(onBack = onBack)
                Text(
                    text = "القرآن الكريم",
                    color = Gold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = "${reciters.size} قارئ • ${suwar.size} سورة",
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ChipButton(label = "المصحف", selected = false, onAction = { mode = "mushaf" })
                ChipButton(label = "التلاوة", selected = true, onAction = { surahQuery = "" })
                ChipButton(label = "الإذاعات", selected = false, onAction = onOpenRadios)
            }
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                RecitersColumn(
                    reciters = reciters,
                    loading = loading,
                    selected = reciterIndex,
                    onSelect = { index ->
                        reciterIndex = index
                        moshafIndex = 0
                    },
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                        .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
                        .padding(SaqoulaSpace.S8),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        Text(
                            text = repairArabicText(reciter?.name ?: "اختار قارئ من القايمة"),
                            color = Gold,
                            fontSize = SaqoulaType.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        SurahSearchField(
                            query = surahQuery,
                            onQuery = { surahQuery = it },
                            card = CardNavyHigh,
                            ink = SoftWhite,
                            muted = Muted,
                            border = Line,
                            gold = Gold,
                            modifier = Modifier.width(300.dp),
                        )
                        Text(
                            text = "${arabicDigits(shownSurahs.size)} سورة",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                            maxLines = 1,
                        )
                    }

                    val moshafs = reciter?.moshafs.orEmpty()
                    if (moshafs.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                            itemsIndexed(items = moshafs) { index, item ->
                                ChipButton(
                                    label = item.name.ifBlank { "رواية ${index + 1}" },
                                    selected = (moshaf?.server == item.server),
                                    onAction = { moshafIndex = index },
                                )
                            }
                        }
                    }

                    when {
                        loading -> Text(
                            text = "بنجيب قايمة القرّاء…",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )

                        reciter == null -> Text(
                            text = "قايمة القرّاء محتاجة إنترنت أول مرة، جرّب تاني بعد شوية",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )

                        shownSurahs.isEmpty() -> Text(
                            text = if (surahQuery.isBlank()) "القارئ ده لسه مفيش له سور متاحة" else "مفيش سورة بالاسم أو الرقم ده",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )

                        else -> LazyColumn(
                            state = surahListState,
                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                            contentPadding = PaddingValues(bottom = 4.dp),
                        ) {
                            itemsIndexed(items = shownSurahs) { index, surah ->
                                val queueIndex = surahs.indexOfFirst { it.id == surah.id }
                                val track = queue.getOrNull(queueIndex)
                                if (track != null) {
                                    SurahRow(
                                        index = index,
                                        surah = surah,
                                        playing = AudioPlayback.isPlaying(track.url),
                                        marked = surah.id == lastPickedSurah,
                                        onPlay = {
                                            runCatching {
                                                lastPickedSurah = surah.id
                                                prefs?.edit()?.putInt(KEY_LAST_SURAH, surah.id)?.apply()
                                                AudioPlayback.playList(queue, queueIndex)
                                                AudioPlayback.requestOpenPlayer()
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
            AudioBar()
        }
    }
}

@Composable
private fun RecitersColumn(
    reciters: List<Reciter>,
    loading: Boolean,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = "القرّاء",
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        if (loading && reciters.isEmpty()) {
            Text(
                text = "بنحضّر القايمة…",
                color = Muted,
                fontSize = SaqoulaType.body,
            )
            return@Column
        }
        if (reciters.isEmpty()) {
            Text(
                text = "مفيش قرّاء متاحين دلوقتي — جرّب «رجوع» وبعدين افتح تاني",
                color = Muted,
                fontSize = SaqoulaType.body,
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            itemsIndexed(items = reciters) { index, reciter ->
                ReciterRow(
                    index = index,
                    reciter = reciter,
                    selected = index == selected,
                    onSelect = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun ReciterRow(
    index: Int,
    reciter: Reciter,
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
        RemoteImage(url = null, size = 32.dp, letter = repairArabicText(reciter.name))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = repairArabicText(reciter.name),
                color = if (selected) Gold else SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${reciter.moshafs.size} رواية",
                color = Muted,
                fontSize = SaqoulaType.caption,
            )
        }
    }
}

@Composable
private fun SurahRow(
    index: Int,
    surah: Surah,
    playing: Boolean,
    marked: Boolean,
    onPlay: () -> Unit,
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
                    playing -> Gold.copy(alpha = 0.14f)
                    focused -> CardNavyHigh
                    marked -> Gold.copy(alpha = 0.08f)
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (playing || focused || marked) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(Gold.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = arabicDigits(surah.id),
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = surah.name,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (surah.place.isNotEmpty() || surah.ayahCount > 0) {
                Text(
                    text = listOfNotNull(
                        surah.place.takeIf { it.isNotBlank() },
                        if (surah.ayahCount > 0) "${arabicDigits(surah.ayahCount)} آية" else null,
                    ).joinToString(" • "),
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                )
            }
        }
        if (playing) {
            PulseDot(dotSize = 8.dp)
            Text(
                text = "بيشتغل",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
        } else if (marked) {
            Text(
                text = "آخر قراءة",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
