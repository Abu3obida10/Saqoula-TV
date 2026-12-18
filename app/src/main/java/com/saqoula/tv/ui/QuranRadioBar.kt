package com.saqoula.tv.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AudioKind
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.AudioTrack
import com.saqoula.tv.data.RadioStation
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import org.json.JSONArray

/** إذاعة مباشرة من إذاعات القرآن الكريم (اسم + رابط بث). */
data class LiveRadioStation(
    val name: String,
    val url: String,
    val fallbacks: List<String> = emptyList(),
)

/**
 * مخزن اختيار «الإذاعة» في الرئيسية:
 * - قايمة الإذاعات المباشرة من assets/quran_live_radios.json (اللي اتفحصت وشغالة).
 * - آخر اختيار محفوظ في SharedPreferences خاصة بالشريط.
 */
internal object QuranRadioStore {
    private const val PREFS = "saqoula_quran_radio"
    private const val KEY_NAME = "station_name"
    private const val KEY_URL = "station_url"
    private const val ASSET = "quran_live_radios.json"

    const val DEFAULT_NAME = "إذاعة القرآن الكريم من القاهرة"
    const val DEFAULT_URL = "https://stream.radiojar.com/8s5u5tpdtwzuv"
    private val DEFAULT_FALLBACKS = listOf(
        "https://n12.radiojar.com/8s5u5tpdtwzuv",
        "https://n10.radiojar.com/8s5u5tpdtwzuv",
        "https://n02.radiojar.com/8s5u5tpdtwzuv",
        "https://n01.radiojar.com/8s5u5tpdtwzuv",
    )

    fun liveStations(context: Context): List<LiveRadioStation> {
        val parsed = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            val out = ArrayList<LiveRadioStation>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val url = item.optString("url").trim()
                val fallbackArray = item.optJSONArray("fallbacks")
                val fallbacks = ArrayList<String>()
                if (fallbackArray != null) {
                    for (j in 0 until fallbackArray.length()) {
                        val f = fallbackArray.optString(j).trim()
                        if (f.startsWith("http") && f != url) fallbacks += f
                    }
                }
                if (name.isNotEmpty() && url.startsWith("http")) {
                    out += LiveRadioStation(name, url, fallbacks)
                }
            }
            out
        }.getOrDefault(emptyList())
        return parsed.ifEmpty { listOf(LiveRadioStation(DEFAULT_NAME, DEFAULT_URL, DEFAULT_FALLBACKS)) }
    }

    fun selected(context: Context, stations: List<LiveRadioStation>): LiveRadioStation {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = prefs.getString(KEY_URL, "").orEmpty()
        val name = prefs.getString(KEY_NAME, "").orEmpty()
        if (url.isNotBlank()) {
            val live = stations.firstOrNull { it.url == url }
            if (live != null) return live
            // 0.90.52: المحطة المحفوظة برابط قديم/ميت تتحدّث للرابط الجديد بنفس الاسم.
            val byName = name.takeIf { it.isNotBlank() }?.let { n ->
                stations.firstOrNull { it.name == n }
            }
            if (byName != null) return byName
            if (name.isNotBlank()) return LiveRadioStation(name, url)
        }
        return stations.firstOrNull() ?: LiveRadioStation(DEFAULT_NAME, DEFAULT_URL, DEFAULT_FALLBACKS)
    }

    fun save(context: Context, station: LiveRadioStation) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, station.name)
            .putString(KEY_URL, station.url)
            .apply()
    }
}

/**
 * 0.90.45: حالة مشتركة بين شريط «الإذاعة» وحوار اختيار الإذاعة.
 * الحوار بقى Overlay على مستوى الشاشة كلها مش جوّه الشريط (كان محبوس في 360×44dp
 * فكان بيطلع لوحة سودا مشوهة فوق المحتوى).
 */
internal object RadioHub {
    val chooserOpen = mutableStateOf(false)
    val selected = mutableStateOf<LiveRadioStation?>(null)
    val feed = mutableStateOf<List<RadioStation>>(emptyList())
}

/** يشغّل محطة مباشرة فورًا (ويحفظها للاختيار الجاي)، ويجهّز قايمة التشغيل. */
internal fun playLiveStation(
    context: Context,
    stations: List<LiveRadioStation>,
    station: LiveRadioStation,
) {
    QuranRadioStore.save(context, station)
    RadioHub.selected.value = station
    val tracks = ArrayList<AudioTrack>()
    tracks += AudioTrack(
        key = station.url,
        title = station.name,
        subtitle = "إذاعة • بث مباشر",
        url = station.url,
        fallbacks = station.fallbacks,
        kind = AudioKind.RADIO,
    )
    stations.forEach { s ->
        if (tracks.none { it.key == s.url }) {
            tracks += AudioTrack(
                key = s.url,
                title = s.name,
                subtitle = "إذاعة • بث مباشر",
                url = s.url,
                fallbacks = s.fallbacks,
                kind = AudioKind.RADIO,
            )
        }
    }
    RadioHub.feed.value.forEach { r ->
        if (tracks.none { it.key == r.url }) {
            tracks += AudioTrack(
                key = r.url,
                title = r.name,
                subtitle = if (r.name.contains("إذاعة")) "إذاعة • بث مباشر" else "قارئ • بث مباشر",
                url = r.url,
                kind = AudioKind.RADIO,
            )
        }
    }
    val start = tracks.indexOfFirst { it.key == station.url }.coerceAtLeast(0)
    val active = AudioPlayback.state
    if (active != null && active.track.key == station.url) {
        if (!active.playing) AudioPlayback.togglePlay()
    } else {
        AudioPlayback.playList(tracks, start)
    }
}

/**
 * شريط «الإذاعة» في أعلى الرئيسية (فوق صف تطبيقات الجهاز):
 * - ضغطة واحدة على الاسم تشغّل إذاعة القرآن الكريم (وتوقف/تكمّل لو هي شغالة).
 * - زر الثلاث نقط (⋮) يفتح حوار اختيار الإذاعة.
 */
@Composable
fun HomeRadioBar(
    modifier: Modifier = Modifier,
    onOpenRadios: () -> Unit = {},
) {
    val context = LocalContext.current
    val stations = remember { QuranRadioStore.liveStations(context) }
    var selected by remember {
        mutableStateOf(
            RadioHub.selected.value
                ?: QuranRadioStore.selected(context, stations).also { RadioHub.selected.value = it }
        )
    }
    val hubSelected = RadioHub.selected.value
    LaunchedEffect(hubSelected) {
        if (hubSelected != null && hubSelected != selected) selected = hubSelected
    }
    val playback = AudioPlayback.state
    val currentThis = playback != null && playback.track.key == selected.url
    val playingThis = currentThis && playback?.playing == true
    val loadingThis = currentThis && playback?.loading == true
    val errorThis = currentThis && playback?.error != null

    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.45f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "الإذاعة",
            color = Gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        RadioFocusBox(
            modifier = Modifier.weight(1f).height(30.dp),
            onClick = {
                when {
                    errorThis -> AudioPlayback.retry()
                    currentThis -> AudioPlayback.togglePlay()
                    else -> playLiveStation(context, stations, selected)
                }
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = when {
                        errorThis -> "↻"
                        loadingThis -> "…"
                        playingThis -> "❚❚"
                        else -> "▶"
                    },
                    color = if (playingThis) Gold else SoftWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                AutoSizeText(
                    text = selected.name,
                    color = SoftWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    expand = true
                )
                Text(
                    text = when {
                        errorThis -> "مش شغال، اضغط للمحاولة"
                        loadingThis -> "بيحمّل…"
                        playingThis -> "شغال دلوقتي"
                        else -> "اضغط للتشغيل"
                    },
                    color = if (playingThis) Gold else Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
        RadioFocusBox(
            modifier = Modifier.width(34.dp).height(30.dp),
            onClick = { RadioHub.chooserOpen.value = true },
            centered = true,
        ) {
            Text(
                text = "⋮",
                color = SoftWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** صندوق فوكس صغير: خلفية أفتح وإطار ذهبي عند الفوكس. */
@Composable
private fun RadioFocusBox(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    centered: Boolean = false,
    content: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.22f) else CardNavyHigh, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        content()
    }
}

/**
 * 0.90.45 — حوار «اختر الإذاعة»:
 * - Overlay على مستوى الشاشة كلها (يتحط في جذر الرئيسية مش جوّه الشريط): خلفية داكنة
 *   شفافة، ولوحة واحدة واضحة في نص الشاشة بعرض 440dp وارتفاع ثابت (مفيش قفز ولا وميض).
 * - قايمة بسيطة: أيقونة + اسم المحطة + ✓ للشغالة دلوقتي، كل محطة في سطر 50dp.
 * - أول عنصر بياخد الفوكس فورًا بإطار ذهبي، والريموت فوق/تحت/OK والرجوع شغالين،
 *   والضغط على أي محطة يشغّلها فورًا ويقفل اللوحة.
 * - مفيش AutoSizeText جوه LazyColumn (كان BoxWithConstraints/SubcomposeLayout جوه قايمة)
 *   — نصوص عادية بسطر واحد.
 */
@Composable
internal fun RadioChooserOverlay(
    onClose: () -> Unit,
    onOpenAll: () -> Unit,
) {
    val context = LocalContext.current
    BackHandler { onClose() }
    DisposableEffect(Unit) {
        TvModal.enter()
        onDispose { TvModal.exit() }
    }
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val stations = remember { QuranRadioStore.liveStations(context) }
    val storedSelected = remember {
        RadioHub.selected.value
            ?: QuranRadioStore.selected(context, stations).also { RadioHub.selected.value = it }
    }
    val selected = RadioHub.selected.value ?: storedSelected
    val feed by RadioHub.feed

    LaunchedEffect(Unit) {
        if (RadioHub.feed.value.isEmpty()) {
            val fresh = runCatching { RemoteData.radios() }.getOrNull()
            if (!fresh.isNullOrEmpty()) RadioHub.feed.value = fresh
        }
    }

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(90)
        runCatching { firstFocus.requestFocus() }
    }

    val panelShape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .focusProperties { canFocus = false }
            .pointerInput(Unit) { detectTapGestures { onClose() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
                .height(480.dp)
                .clip(panelShape)
                .background(DeepNavy.copy(alpha = 0.97f), panelShape)
                .border(1.dp, Gold.copy(alpha = 0.65f), panelShape)
                .focusProperties { canFocus = false }
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("📻", fontSize = 18.sp, maxLines = 1, softWrap = false)
                    Text(
                        text = "اختر الإذاعة",
                        color = Gold,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                RadioFocusBox(
                    modifier = Modifier.width(38.dp).height(32.dp),
                    onClick = onClose,
                    centered = true,
                ) {
                    Text("✕", color = SoftWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(stations, key = { _, s -> s.url }) { index, station ->
                    RadioChoiceRow(
                        title = station.name,
                        active = station.url == selected.url,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = {
                            playLiveStation(context, stations, station)
                            onClose()
                        },
                    )
                }
                if (feed.isNotEmpty()) {
                    item(key = "feed-label") {
                        Text(
                            text = "إذاعات وقرّاء",
                            color = Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        )
                    }
                    items(feed, key = { "feed-${it.url}" }) { radio ->
                        RadioChoiceRow(
                            title = radio.name,
                            active = radio.url == selected.url,
                            onClick = {
                                playLiveStation(
                                    context,
                                    stations,
                                    LiveRadioStation(radio.name, radio.url),
                                )
                                onClose()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioFocusBox(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    onClick = onOpenAll,
                    centered = true,
                ) {
                    Text("كل الإذاعات", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                RadioFocusBox(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    onClick = onClose,
                    centered = true,
                ) {
                    Text("إغلاق", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun RadioChoiceRow(
    title: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .focusLift(focused, cornerRadius = 8.dp)
            .clip(shape)
            .background(
                when {
                    focused -> Gold.copy(alpha = 0.24f)
                    active -> CardNavyHigh
                    else -> CardNavy
                },
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused || active) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(CardNavyHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text("📻", fontSize = 14.sp, maxLines = 1, softWrap = false)
        }
        AutoSizeText(
            text = title,
            color = if (focused || active) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            softWrap = false,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Text(
                text = "✓",
                color = Gold,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
