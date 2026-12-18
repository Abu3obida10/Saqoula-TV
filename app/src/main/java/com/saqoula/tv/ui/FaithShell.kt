package com.saqoula.tv.ui

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.zIndex

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.67.0 — إعادة بناء هيكل شاشات الدين (الإذاعات / الابتهالات / القرّاء / الوعظ)
 * على ملاحظات صاحب المشروع على الشاشة نفسها:
 *
 *   • الشاشة من الحافة للحافة: الجذر fillMaxSize وبلا حشو رأسي خالص،
 *     والهامش الأفقي 8dp بس ([FAITH_SIDE_PAD_DP]).
 *   • التبويبات سطر واحد بس: التنقل بين شاشات الدين والفلاتر بقوا شريط واحد
 *     ([FaithTabStrip]) بيمشي أفقيًا لو المساحة ما كفتش — مفيش سطرين تبويبات.
 *   • مفيش فراغ بين الهيدر/التبويبات وأول صف: الشريط ملزوق في القايمة.
 *   • القايمة weight(1f) بتاخد باقي الشاشة كلها.
 *   • الخطوط والصفوف أكبر للقراءة من بعيد: صف 44dp، اسم 15sp، تلميح 12sp،
 *     أيقونة 30dp، عدّاد/حالة 12sp.
 */
const val FAITH_HEADER_DP = 38
const val FAITH_CHIP_DP = 26
const val FAITH_ROW_DP = 44
const val FAITH_SIDE_PAD_DP = 8
const val FAITH_STATUS_DP = 20
private const val FAITH_BADGE_DP = 30
private const val FAITH_GLYPH_DP = 30

@Composable
fun FaithBackButton(
    onBack: () -> Unit,
    label: String = "→",
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(30.dp)
            .background(if (focused) Gold.copy(alpha = 0.24f) else Color(0x26000000), CircleShape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * هيدر 44dp. الترتيب في RTL: العنوان يمين (أول عنصر)، وبعده فراغ، وبعدين
 * أزرار الشمال (بحث ثم رجوع).
 */
@Composable
fun FaithHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
) {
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
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AutoSizeText(
                text = title,
                color = Gold,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                AutoSizeText(
                    text = subtitle,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra?.let { it() }
        FaithBackButton(onBack = onBack)
    }
}

/** زرار 30dp صغير في الهيدر (زي البحث في شاشة القرّاء). */
@Composable
fun FaithHeaderButton(
    label: String,
    selected: Boolean = false,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(30.dp)
            .background(
                when {
                    selected -> Gold.copy(alpha = 0.24f)
                    focused -> Gold.copy(alpha = 0.16f)
                    else -> Color(0x26000000)
                },
                CircleShape,
            )
            .border(if (focused || selected) 2.dp else 1.dp, if (focused || selected) Gold else Line, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused || selected) Gold else SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** عنصر في شريط التبويبات: إما مسار تنقل بين شاشات الدين أو فلتر جوه الشاشة. */
private class FaithTab(
    val label: String,
    val route: String? = null,
    val filterIndex: Int = -1,
)

/**
 * 0.67.0 — شريط التبويبات الموحّد: سطر واحد 30dp فيه تنقل شاشات الدين وبعده
 * فلاتر الشاشة، وبيمشي أفقيًا بـD-pad لو المحتوى أعرض من الشاشة.
 * ده اللي شال سطر التبويبات التاني اللي كان بياخد مساحة من القايمة.
 */
@Composable
fun FaithTabStrip(
    current: String? = null,
    onOpen: ((String) -> Unit)? = null,
    filters: List<String> = emptyList(),
    selected: Int = 0,
    onSelect: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tabs = remember(current, filters) {
        val list = ArrayList<FaithTab>(FAITH_NAV.size + filters.size)
        if (onOpen != null) {
            FAITH_NAV.forEach { (route, label) -> list.add(FaithTab(label = label, route = route)) }
        }
        filters.forEachIndexed { index, label -> list.add(FaithTab(label = label, filterIndex = index)) }
        list
    }
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(FAITH_CHIP_DP.dp)
            .clipToBounds()
            .zIndex(1f)
            .background(DeepNavy),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(tabs) { tab ->
            val route = tab.route
            FaithChip(
                label = tab.label,
                selected = if (route != null) route == current else tab.filterIndex == selected,
                onAction = {
                    if (route != null) {
                        if (route != current) onOpen?.invoke(route)
                    } else {
                        onSelect(tab.filterIndex)
                    }
                },
            )
        }
    }
}

/** شريط فلاتر بس (لسه موجود لشاشات بتستعمله من غير تنقل). */
@Composable
fun FaithChips(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .height(FAITH_CHIP_DP.dp)
            .clipToBounds()
            .zIndex(1f)
            .background(DeepNavy),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items.size) { index ->
            FaithChip(
                label = items[index],
                selected = index == selected,
                onAction = { onSelect(index) },
            )
        }
    }
}

@Composable
fun FaithChip(
    label: String,
    selected: Boolean,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier = Modifier
            .height(FAITH_CHIP_DP.dp)
            .background(
                when {
                    selected -> Gold.copy(alpha = 0.20f)
                    focused -> Gold.copy(alpha = 0.12f)
                    else -> CardNavy
                },
                shape,
            )
            .border(if (selected || focused) 2.dp else 1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        AutoSizeText(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * صف المحتوى 44dp: الشعار/الحرف يمين 30dp، الاسم 15sp، التلميح 12sp،
 * وزر التشغيل على الشمال — وفوكس بإطار ذهبي وخلفية أفتح بس (من غير تكبير).
 */
@Composable
fun FaithRow(
    index: Int,
    badge: String,
    title: String,
    hint: String?,
    trailing: String?,
    playing: Boolean,
    onPlay: () -> Unit,
    onOpen: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_ROW_DP.dp)
            .entranceStagger(index.coerceAtMost(6))
            .background(
                when {
                    focused -> CardNavyHigh
                    playing -> Gold.copy(alpha = 0.12f)
                    else -> CardNavy
                },
                shape,
            )
            .border(if (focused || playing) 2.dp else 1.dp, if (focused || playing) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { if (onOpen != null) onOpen() else onPlay() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RemoteImage(url = null, size = FAITH_BADGE_DP.dp, letter = badge)
        if (title.isNotBlank()) {
            AutoSizeText(
                text = title,
                color = if (playing) Gold else SoftWhite,
                fontSize = 16.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (!hint.isNullOrBlank()) {
            AutoSizeText(
                text = hint,
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(150.dp),
                textAlign = TextAlign.End,
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                color = Muted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        FaithPlayGlyph(playing = playing)
    }
}

@Composable
private fun FaithPlayGlyph(playing: Boolean) {
    Box(
        modifier = Modifier
            .size(FAITH_GLYPH_DP.dp)
            .background(if (playing) Gold else Gold.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, Gold.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (playing) "❚❚" else "▶",
            color = if (playing) Color(0xFF0B1220) else Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** سطر الحالة تحت: 12sp بعدد العناصر. */
@Composable
fun FaithStatus(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_STATUS_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        AutoSizeText(
            text = text,
            color = Muted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** كارت «شغال دلوقتي» — بيظهر في الأربع شاشات لما فيه صوت شغال. */
@Composable
fun FaithNowPlaying(modifier: Modifier = Modifier) {
    val playback = SaqoulaAudio.state ?: return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(Gold.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
            .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (playback.playing) PulseDot(dotSize = 8.dp) else Box(Modifier.size(8.dp))
        Text(
            text = "شغال دلوقتي",
            color = Gold,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        AutoSizeText(
            text = buildString {
                append(playback.title)
                val sub = playback.subtitle.orEmpty()
                if (sub.isNotBlank()) append(" — ").append(sub)
            },
            color = SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val hint = when {
            playback.error != null -> playback.error
            playback.loading -> "بيحمّل…"
            playback.playing -> "شغال"
            else -> "متوقف مؤقتًا"
        }
        Text(
            text = hint,
            color = if (playback.error != null) Live else Muted,
            fontSize = 12.sp,
            maxLines = 1,
        )
        FaithChip(
            label = if (playback.playing) "إيقاف مؤقت" else "تشغيل",
            selected = false,
            onAction = {
                SaqoulaAudio.toggle(playback.key, playback.title, playback.subtitle, playback.url)
            },
        )
        FaithChip(
            label = "فتح المشغل",
            selected = false,
            onAction = { AudioPlayback.requestOpenPlayer() },
        )
        FaithChip(
            label = "إنهاء",
            selected = false,
            onAction = { SaqoulaAudio.stop() },
        )
    }
}

/** «42:09» أو «1:12:40» من عدد الثواني. */
fun faithClock(totalSeconds: Int?): String? {
    val total = totalSeconds ?: return null
    if (total <= 0) return null
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", minutes, seconds)
    }
}

/**
 * تصليح النصوص المزدوجة الترميز اللي جاية من ملفات البيانات (زي أسماء القرّاء في
 * reciters.json: النص متخزّن UTF-8 مقروء كـLatin-1 فبيظهر «Ø¥Ø¨Ø±…»).
 * بيشتغل بس على النص اللي فيه حروف لاتينية ممتدة، وسايب العربي السليم زي ما هو.
 */
fun repairArabicText(raw: String): String {
    if (raw.isEmpty()) return raw
    val suspicious = raw.any { it.code in 0x80..0xFF }
    if (!suspicious) return raw
    return runCatching {
        val fixed = String(raw.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
        if (fixed.contains('\uFFFD')) raw else fixed
    }.getOrDefault(raw)
}

/**
 * شريط التنقل بين شاشات الدين الخمس: إذاعات ← ابتهالات ← قرّاء ← إنشاء وابتهالات ← قرآن.
 * سطر واحد بيمشي أفقيًا — الشاشات بتستعمل FaithTabStrip عشان تدمجه مع فلاتر الشاشة،
 * وده لسه موجود لأي شاشة عايزة التنقل لوحده.
 */
internal val FAITH_NAV = listOf(
    "radio" to "الإذاعات",
    "ebtihalat" to "الابتهالات",
    "reciters" to "القرّاء",
    "waaz" to "الإنشاء والابتهالات",
    "quran" to "القرآن",
)

@Composable
fun FaithNavBar(
    current: String,
    onOpen: (String) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_CHIP_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(FAITH_NAV) { entry ->
            FaithChip(
                label = entry.second,
                selected = entry.first == current,
                onAction = { if (entry.first != current) onOpen(entry.first) },
            )
        }
    }
}
