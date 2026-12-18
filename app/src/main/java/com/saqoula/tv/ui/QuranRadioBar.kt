package com.saqoula.tv.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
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
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import org.json.JSONArray

/** إذاعة مباشرة من إذاعات القرآن الكريم (اسم + رابط بث). */
data class LiveRadioStation(val name: String, val url: String)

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

    fun liveStations(context: Context): List<LiveRadioStation> {
        val parsed = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            val array = JSONArray(text)
            val out = ArrayList<LiveRadioStation>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val url = item.optString("url").trim()
                if (name.isNotEmpty() && url.startsWith("http")) out += LiveRadioStation(name, url)
            }
            out
        }.getOrDefault(emptyList())
        return parsed.ifEmpty { listOf(LiveRadioStation(DEFAULT_NAME, DEFAULT_URL)) }
    }

    fun selected(context: Context, stations: List<LiveRadioStation>): LiveRadioStation {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = prefs.getString(KEY_URL, "").orEmpty()
        val name = prefs.getString(KEY_NAME, "").orEmpty()
        if (url.isNotBlank()) {
            val live = stations.firstOrNull { it.url == url }
            if (live != null) return live
            if (name.isNotBlank()) return LiveRadioStation(name, url)
        }
        return stations.firstOrNull() ?: LiveRadioStation(DEFAULT_NAME, DEFAULT_URL)
    }

    fun save(context: Context, station: LiveRadioStation) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, station.name)
            .putString(KEY_URL, station.url)
            .apply()
    }
}

/**
 * شريط «الإذاعة» في أعلى الرئيسية (فوق صف تطبيقات الجهاز):
 * - ضغطة واحدة على الاسم تشغّل إذاعة القرآن الكريم (وتوقف/تكمّل لو هي شغالة).
 * - زر الثلاث نقط (⋮) يفتح اختيار الإذاعة من الإذاعات المتاحة.
 */
@Composable
fun HomeRadioBar(
    modifier: Modifier = Modifier,
    onOpenRadios: () -> Unit = {},
) {
    val context = LocalContext.current
    val stations = remember { QuranRadioStore.liveStations(context) }
    var selected by remember { mutableStateOf(QuranRadioStore.selected(context, stations)) }
    var feed by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var showChooser by remember { mutableStateOf(false) }
    val playback = AudioPlayback.state
    val currentThis = playback != null && playback.track.key == selected.url
    val playingThis = currentThis && playback?.playing == true
    val loadingThis = currentThis && playback?.loading == true

    val buildQueue: (LiveRadioStation) -> List<AudioTrack> = { station ->
        val tracks = ArrayList<AudioTrack>()
        tracks += AudioTrack(
            key = station.url,
            title = station.name,
            subtitle = "إذاعة • بث مباشر",
            url = station.url,
            kind = AudioKind.RADIO,
        )
        stations.forEach { s ->
            if (tracks.none { it.key == s.url }) {
                tracks += AudioTrack(
                    key = s.url,
                    title = s.name,
                    subtitle = "إذاعة • بث مباشر",
                    url = s.url,
                    kind = AudioKind.RADIO,
                )
            }
        }
        feed.forEach { r ->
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
        tracks
    }

    val playStation: (LiveRadioStation) -> Unit = { station ->
        QuranRadioStore.save(context, station)
        selected = station
        val queue = buildQueue(station)
        val start = queue.indexOfFirst { it.key == station.url }.coerceAtLeast(0)
        val active = AudioPlayback.state
        if (active != null && active.track.key == station.url) {
            if (!active.playing) AudioPlayback.togglePlay()
        } else {
            AudioPlayback.playList(queue, start)
        }
    }

    LaunchedEffect(showChooser) {
        if (showChooser && feed.isEmpty()) {
            val fresh = runCatching { RemoteData.radios() }.getOrNull()
            if (!fresh.isNullOrEmpty()) feed = fresh
        }
    }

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
                if (currentThis) {
                    AudioPlayback.togglePlay()
                } else {
                    playStation(selected)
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
                        loadingThis -> "…"
                        playingThis -> "❚❚"
                        else -> "▶"
                    },
                    color = if (playingThis) Gold else SoftWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = selected.name,
                    color = SoftWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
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
            onClick = { showChooser = true },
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

    if (showChooser) {
        RadioChooser(
            live = stations,
            feed = feed,
            selected = selected,
            onPick = { station ->
                playStation(station)
                showChooser = false
            },
            onOpenAll = {
                showChooser = false
                onOpenRadios()
            },
            onClose = { showChooser = false },
        )
    }
}

/** صندوق فوكس صغير للشريط والاختيار: خلفية أفتح وإطار ذهبي عند الفوكس. */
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

/** اختيار الإذاعة: الإذاعات المباشرة الأول، وبعدها إذاعات وقرّاء من قايمة التطبيق. */
@Composable
private fun RadioChooser(
    live: List<LiveRadioStation>,
    feed: List<RadioStation>,
    selected: LiveRadioStation,
    onPick: (LiveRadioStation) -> Unit,
    onOpenAll: () -> Unit,
    onClose: () -> Unit,
) {
    BackHandler { onClose() }
    val cardShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(620.dp)
                .height(640.dp)
                .clip(cardShape)
                .background(CardNavy, cardShape)
                .border(1.dp, Gold, cardShape)
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "اختر الإذاعة",
                    color = Gold,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                RadioFocusBox(
                    modifier = Modifier.width(44.dp).height(34.dp),
                    onClick = onClose,
                    centered = true,
                ) {
                    Text("✕", color = SoftWhite, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("إذاعات مباشرة", color = Muted, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(live) { station ->
                    RadioChoiceRow(
                        title = station.name,
                        hint = "بث مباشر",
                        active = station.url == selected.url,
                        onClick = { onPick(station) },
                    )
                }
                if (feed.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text("إذاعات وقرّاء", color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                    items(feed) { radio ->
                        RadioChoiceRow(
                            title = radio.name,
                            hint = if (radio.name.contains("إذاعة")) "إذاعة" else "قارئ",
                            active = radio.url == selected.url,
                            onClick = { onPick(LiveRadioStation(radio.name, radio.url)) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RadioFocusBox(
                    modifier = Modifier.weight(1f).height(38.dp),
                    onClick = onOpenAll,
                    centered = true,
                ) {
                    Text("كل الإذاعات", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                RadioFocusBox(
                    modifier = Modifier.weight(1f).height(38.dp),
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
    hint: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(
                when {
                    focused -> Gold.copy(alpha = 0.24f)
                    active -> CardNavyHigh
                    else -> Color(0x22000000)
                },
                shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused || active) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = if (focused || active) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Text("شغال", color = Gold, fontSize = 11.sp, maxLines = 1)
        }
        Text(hint, color = Muted, fontSize = 11.sp, maxLines = 1)
    }
}
