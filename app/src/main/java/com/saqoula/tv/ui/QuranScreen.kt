package com.saqoula.tv.ui

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.Moshaf
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.data.Reciter
import com.saqoula.tv.data.Surah
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «القرآن الكريم»: قايمة القرّاء على اليمين، وسور القارئ المختار على الشمال.
 *
 * 0.67.0 — من الحافة للحافة: هامش 8dp أفقي وبلا حشو رأسي، الهيدر 44dp والتبويبات
 * في سطره، والعمودين weight(1f) بيملوا باقي الشاشة، والصفوف 44dp بخط 15sp.
 */
@Composable
fun QuranScreen(
    onBack: () -> Unit,
    onOpenRadios: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var reciters by remember { mutableStateOf(QuranRepository.recitersFromAsset(context)) }
    val suwar = remember { QuranRepository.suwar(context) }
    var loading by remember { mutableStateOf(reciters.isEmpty()) }
    var attempt by remember { mutableStateOf(0) }
    var reciterIndex by remember { mutableStateOf(0) }
    var moshafIndex by remember { mutableStateOf(0) }

    // القايمة الجديدة من طبقة البيانات بتحل مكان النسخة المضمّنة لو الإنترنت شغال.
    LaunchedEffect(attempt) {
        if (reciters.isNotEmpty() && attempt == 0) return@LaunchedEffect
        val fresh = RemoteData.reciters()
        if (!fresh.isNullOrEmpty()) reciters = fresh
        loading = false
    }

    val reciter: Reciter? = reciters.getOrNull(reciterIndex) ?: reciters.firstOrNull()
    val moshaf: Moshaf? = reciter?.moshafs?.getOrNull(moshafIndex) ?: reciter?.firstMoshaf
    val surahs = remember(moshaf, suwar) {
        val names = suwar.associateBy { it.id }
        moshaf?.surahs.orEmpty().distinct().sorted().mapNotNull { id ->
            val name = names[id]?.name ?: return@mapNotNull null
            Surah(id, name)
        }
    }
    // 0.88.0: قايمة سور القارئ كلها في المشغّل الموحّد (قائمة تشغيل جاهزة).
    val queue = remember(moshaf, surahs, reciter) {
        val target = moshaf
        val reciterName = reciter?.name.orEmpty()
        if (target == null) {
            emptyList()
        } else {
            surahs.map { item ->
                val url = QuranRepository.surahUrl(target, item.id)
                AudioTrack(
                    key = url,
                    title = "سورة ${item.name}",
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_HEADER_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "القرآن الكريم",
                        color = Gold,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = "${reciters.size} قارئ • ${suwar.size} سورة",
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // التبويبات في نفس سطر الهيدر — مفيش سطر زيادة.
                FaithChip(label = "القرآن", selected = true, onAction = {})
                FaithChip(label = "الإذاعات", selected = false, onAction = onOpenRadios)
                FaithBackButton(onBack = onBack)
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                        .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                        .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                        .padding(SaqoulaSpace.S8),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = reciter?.name ?: "اختار قارئ من القايمة",
                            color = Gold,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${surahs.size} سورة متاحة",
                            color = Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }

                    val moshafs = reciter?.moshafs.orEmpty()
                    if (moshafs.size > 1) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(FAITH_CHIP_DP.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            itemsIndexed(items = moshafs) { index, item ->
                                FaithChip(
                                    label = item.name.ifBlank { "رواية ${index + 1}" },
                                    selected = moshaf?.server == item.server,
                                    onAction = { moshafIndex = index },
                                )
                            }
                        }
                    }

                    when {
                        loading -> TvLoadingState(
                            label = "بنجيب قايمة القرّاء…",
                            rows = 6,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )

                        reciter == null -> TvEmptyState(
                            icon = "📖",
                            title = "مفيش قرّاء متاحين لسه",
                            hint = "قايمة القرّاء محتاجة إنترنت أول مرة — حاول تاني بعد شوية.",
                            actionLabel = "حاول تاني",
                            onAction = { attempt += 1 },
                            tech = "reciters.json • 0 قارئ",
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )

                        surahs.isEmpty() -> TvEmptyState(
                            icon = "📖",
                            title = "مفيش سور لسه للقارئ ده",
                            hint = "ملف الرواية ممكن يكون ناقص — جرّب رواية تانية من فوق.",
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                        ) {
                            itemsIndexed(items = surahs) { index, surah ->
                                val target = moshaf
                                if (target != null) {
                                    val url = QuranRepository.surahUrl(target, surah.id)
                                    SurahRow(
                                        index = index,
                                        surah = surah,
                                        playing = AudioPlayback.isPlaying(url),
                                        onPlay = {
                                            AudioPlayback.playList(queue, index)
                                            AudioPlayback.requestOpenPlayer()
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
            .width(360.dp)
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
            .padding(SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "القرّاء",
            color = Gold,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
        if (loading && reciters.isEmpty()) {
            Text(
                text = "بنحضّر القايمة…",
                color = Muted,
                fontSize = 13.sp,
            )
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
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
            .height(FAITH_ROW_DP.dp)
            .entranceStagger(index.coerceAtMost(6))
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.16f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(if (selected || focused) 2.dp else 1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RemoteImage(url = null, size = 30.dp, letter = reciter.name)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = reciter.name,
                color = if (selected) Gold else SoftWhite,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${reciter.moshafs.size} رواية",
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SurahRow(
    index: Int,
    surah: Surah,
    playing: Boolean,
    onPlay: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_ROW_DP.dp)
            .entranceStagger(index.coerceAtMost(6))
            .background(
                color = when {
                    playing -> Gold.copy(alpha = 0.14f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(if (playing || focused) 2.dp else 1.dp, if (playing || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(Gold.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = surah.id.toString(),
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = "سورة ${surah.name}",
            color = SoftWhite,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (playing) {
            PulseDot(dotSize = 8.dp)
            Text(
                text = "بيشتغل",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
