package com.saqoula.tv.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.60.0 — الهيكل الموحّد لشاشات الدين (الإذاعات / الابتهالات / القرّاء / الوعظ)
 * بمقاسات الرندرات المعتمدة:
 *   هيدر 46dp (عنوان 14sp ذهبي يمين + رجوع 28dp شمال + بحث اختياري)
 *   شريط فلاتر 30dp بخط 11sp ثابت برّه السكرول
 *   صف 34dp: شعار/حرف 22dp + اسم 12sp + تلميح 10sp + زر تشغيل صغير
 *   سطر حالة 11sp تحت بعدد العناصر
 *   الفوكس: إطار ذهبي 2dp وخلفية أفتح، من غير تكبير
 */
const val FAITH_HEADER_DP = 46
const val FAITH_CHIP_DP = 30
const val FAITH_ROW_DP = 34
private const val FAITH_BADGE_DP = 22

@Composable
fun FaithBackButton(
    onBack: () -> Unit,
    label: String = "→",
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(28.dp)
            .background(if (focused) Gold.copy(alpha = 0.24f) else Color(0x26000000), CircleShape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * هيدر 46dp. الترتيب في RTL: العنوان يمين (أول عنصر)، وبعده فراغ، وبعدين
 * أزرار الشمال (بحث ثم رجوع) — زي الرندرات بالحرف.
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
            .height(FAITH_HEADER_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                color = Gold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = Muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra?.let { it() }
        FaithBackButton(onBack = onBack)
    }
}

/** زرار 28dp صغير في الهيدر (زي البحث في شاشة القرّاء). */
@Composable
fun FaithHeaderButton(
    label: String,
    selected: Boolean = false,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(28.dp)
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
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
fun FaithChips(
    items: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(FAITH_CHIP_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            FaithChip(
                label = label,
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
        Text(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * صف المحتوى 34dp: الشعار/الحرف يمين، الاسم 12sp، التلميح 10sp، المدة،
 * وزر التشغيل على الشمال — وفوكس بإطار ذهبي 2dp وخلفية أفتح بس (من غير تكبير).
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
    val shape = RoundedCornerShape(6.dp)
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
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RemoteImage(url = null, size = FAITH_BADGE_DP.dp, letter = badge)
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = if (playing) Gold else SoftWhite,
                fontSize = 12.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                color = Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(170.dp),
                textAlign = TextAlign.End,
            )
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                color = Muted,
                fontSize = 10.sp,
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
            .size(22.dp)
            .background(if (playing) Gold else Gold.copy(alpha = 0.16f), CircleShape)
            .border(1.dp, Gold.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (playing) "❚❚" else "▶",
            color = if (playing) Color(0xFF0B1220) else Gold,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** سطر الحالة تحت: 11sp بعدد العناصر. */
@Composable
fun FaithStatus(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text(
            text = text,
            color = Muted,
            fontSize = 11.sp,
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
            .height(30.dp)
            .background(Gold.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
            .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (playback.playing) PulseDot(dotSize = 6.dp) else Box(Modifier.size(6.dp))
        Text(
            text = "شغال دلوقتي",
            color = Gold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = buildString {
                append(playback.title)
                val sub = playback.subtitle.orEmpty()
                if (sub.isNotBlank()) append(" — ").append(sub)
            },
            color = SoftWhite,
            fontSize = 10.sp,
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
            fontSize = 10.sp,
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
 * 0.60.0 — شريط التنقل بين شاشات الدين الخمس، لأن الدرج الجانبي في HomeScreen مش
 * من حق الران ده (وكيل تاني شغال عليه): إذاعات ← ابتهالات ← قرّاء ← وعظ ← قرآن.
 */
private val FAITH_NAV = listOf(
    "radio" to "الإذاعات",
    "ebtihalat" to "الابتهالات",
    "reciters" to "القرّاء",
    "waaz" to "الوعظ",
    "quran" to "القرآن",
)

@Composable
fun FaithNavBar(
    current: String,
    onOpen: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(FAITH_CHIP_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FAITH_NAV.forEach { (route, label) ->
            FaithChip(
                label = label,
                selected = route == current,
                onAction = { if (route != current) onOpen(route) },
            )
        }
    }
}
