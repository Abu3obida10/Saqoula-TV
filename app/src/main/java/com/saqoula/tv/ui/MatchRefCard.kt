package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.GameDetails
import com.saqoula.tv.data.MatchGoal
import com.saqoula.tv.data.ResultDetails
import com.saqoula.tv.data.fetchedAtMillis
import com.saqoula.tv.data.cleanName
import com.saqoula.tv.data.findTick
import com.saqoula.tv.data.overlay
import com.saqoula.tv.data.parseGameTimeSeconds
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * 0.48.0 — كارت المباراة بشكل المرجع اللي صاحب المشروع بعته، وبنسخة واحدة
 * مشتركة بين الرئيسية و«كل المباريات» وصفحة التفاصيل:
 *
 *  1) فوق يمين: اسم الدوري 12sp خافت — فوق شمال: «النهاية» / «مباشر» 10sp.
 *  2) الشعارين 36dp تحتهم اسم الفريق 16sp عريض، والنتيجة في النص 28sp أبيض
 *     من غير أي زخرفة ولا مربع.
 *  3) أهداف كل فريق في سطر لوحده: صورة اللاعب 16dp + الاسم 11sp + «(59)»،
 *     وأكتر من هدف بفاصلة في نفس السطر. أهداف صاحب الأرض على اليمين والضيف شمال.
 *  4) الاستاد 11sp في النص، وبعده الحكم 11sp لو موجود.
 *  5) آخر سطر: القناة 12sp ذهبي على الشمال، والمعلّق 12sp أخضر فاتح على اليمين
 *     بأيقونة صغيرة.
 *
 * أي حقل ناقص بيتشال سطره بالكامل — مفيش «لم يُعلن» ولا «مفيش أهداف» ولا «—».
 * الخلفية #0E1626، وحدود 1dp رمادية، وحشو 10dp، والارتفاع بيطلع من المحتوى
 * (حوالي 200–210dp لو الحقول كاملة) وبيقصر لوحده لو الحقول ناقصة.
 */
// 0.61.2: الأهداف اتنين في السطر بدل ما السطر كله يتكوّم، فالارتفاع الأقصى
// اتوسّع شوية عشان آخر سطر (القناة والمعلق) ما يتقصّش لما فريق يكون له أكتر من هدفين.
internal val RefCardHeight = 180.dp

private val RefBackground = Color(0xFF0E1626)
private val RefBackgroundFocused = Color(0xFF1D2C49)
private val RefBorder = Color(0xFF39415A)
private val RefChannelColor = Color(0xFFD9A54A)
private val RefCommentatorColor = Color(0xFF8FE3A8)
private val RefCorner = 8.dp
private val RefLogoSize = 28.dp
private val RefNameSize = 14.sp
private val RefScoreSize = 22.sp
private val RefDetailSize = 10.sp
private val RefGoalSize = 10.sp
private val RefGoalLatinSize = 9.sp
private val RefGoalPhotoSize = 14.dp
private val RefGoalRowHeight = 16.dp

private val refClockFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", matchLocale).withLocale(matchLocale)

/** هدف جاهز للعرض في سطر الأهداف. */
internal data class RefGoalChip(
    val name: String,
    val minute: Int?,
    val image: String?,
)

/** كل اللي الكارت بيرسمه — محسوب قبل الرسم عشان الكارت يفضل بسيط. */
internal data class RefCardData(
    val competition: String?,
    val stateLabel: String?,
    val stateColor: Color,
    val homeName: String,
    val awayName: String,
    val homeLogo: String?,
    val awayLogo: String?,
    val score: String?,
    val clockLine: String?,
    val homeGoals: List<RefGoalChip>,
    val awayGoals: List<RefGoalChip>,
    val stadium: String?,
    val referee: String?,
    val channel: String?,
    val commentator: String?,
    /** 0.61.0: الاسم الإنجليزي للقناة (للمطابقة في قوايم IPTV) وقمرها/ترددها. */
    val channelEn: String? = null,
    val satellite: String? = null,
    /** 0.90.9: التاريخ العادي في أعلى الكارت «الجمعة 6:30 م» — أصفر دايمًا. */
    val topDate: String? = null,
    /** 0.90.9: عدّاد تنازلي لما يفضل ساعتين أو أقل (بيقل كل ثانية). */
    val topCountdown: String? = null,
    /** 0.90.9: تايمر أحمر للدقيقة الحية وقت المباراة «23'». */
    val topLiveTimer: String? = null,
    /** 0.92.3: kickoff millis - the countdown runs in a tiny composable of its own. */
    val kickoffMs: Long? = null,
    /** 0.92.3: the match is live now (red timer). */
    val liveNow: Boolean = false,
    /** 0.92.3: the countdown is running (kickoff within two hours). */
    val countdownActive: Boolean = false,
)

// ------------------------------------------------------------------
// الكارت نفسه
// ------------------------------------------------------------------

@Composable
internal fun RefMatchCard(
    data: RefCardData,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(RefCorner)
    Column(
        modifier = modifier
            .heightIn(max = RefCardHeight)
            // 0.90.43: مفيش clip قبل focusLift عشان الإطار الذهبي الخارجي يبان كامل،
            // والفوكس بخلفية أفتح + إطار ذهبي 3dp + هالة وتكبير.
            .focusLift(focused, cornerRadius = RefCorner)
            .pressBounce()
            .background(if (focused) RefBackgroundFocused else RefBackground, shape)
            .border(if (focused) 3.dp else 1.dp, if (focused) Gold else RefBorder, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // 1) الدوري في اليمين، وفي النص التاريخ الأصفر (أو العدّاد/التايمر الأحمر)،
        //    وبعده الحالة. 24dp فاضية في الآخر مكان جرس التنبيه اللي بيترسم جوه الكارت.
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RefLine(
                text = data.competition,
                color = Muted.copy(alpha = 0.9f),
                size = RefDetailSize,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            RefLine(
                text = data.topDate,
                color = Gold,
                size = RefDetailSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
            )
            RefTopState(data)
        }

        // 2) الشعارات والأسماء والنتيجة.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RefTeamBlock(
                name = data.homeName,
                logo = data.homeLogo,
                modifier = Modifier.weight(1f),
            )
            RefLine(
                text = data.score?.let { refLtr(it) },
                color = SoftWhite,
                size = RefScoreSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 56.dp),
            )
            RefTeamBlock(
                name = data.awayName,
                logo = data.awayLogo,
                modifier = Modifier.weight(1f),
            )
        }

        // 3) أهداف كل فريق في سطور: الأرض يمين والضيف شمال، وهدفين في السطر.
        if (data.homeGoals.isNotEmpty()) {
            RefGoalLine(goals = data.homeGoals, onStart = true)
        }
        if (data.awayGoals.isNotEmpty()) {
            RefGoalLine(goals = data.awayGoals, onStart = false)
        }

        // 4) سطر تفصيلي واحد: الحكم والاستاد.
        val detailLine = listOfNotNull(
            data.referee?.let { "⚖ " + refLtr(it) },
            data.stadium?.let { "🏟 " + refLtr(it) },
        ).joinToString("  ·  ")
        RefLine(
            text = detailLine,
            color = Muted.copy(alpha = 0.85f),
            size = RefDetailSize,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        // 5) آخر سطر: المعلق يمين والقناة شمال.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RefLine(
                text = data.commentator?.let { "🎙 " + refLtr(it) },
                color = RefCommentatorColor,
                size = RefDetailSize,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            // 0.90.43: القناة + كلمة «شاهد» رسمة بس جوه الكارت (مش clickable) —
            // أي عنصر focusable جوه الكارت بيرمي فوكس الكارت نفسه ويمنع الريموت
            // إنه ينزل على المباريات؛ زر «شاهد» الحقيقي في صفحة المباراة.
            CardChannelBadge(
                name = data.channel,
                nameEn = data.channelEn,
            )
        }
    }
}

/** 0.90.43: شارة القناة داخل الكارت — رسمة غير قابلة للفوكس عشان الكارت يفضل عنصر فوكس واحد. */
/** 0.92.3: the top-line state ticks once a second in its own restartable scope. */
@Composable
private fun RefTopState(data: RefCardData) {
    val active = data.countdownActive || data.liveNow
    val nowMs = rememberRefNow(active, data.kickoffMs, data.liveNow, data.topLiveTimer, data.stateLabel)
    val liveTimer = data.topLiveTimer?.takeIf { it.isNotBlank() }
    val countdown = if (data.countdownActive) {
        refTopCountdown(data.kickoffMs, nowMs)?.takeIf { it.isNotBlank() }
    } else {
        data.topCountdown?.takeIf { it.isNotBlank() }
    }
    val topExtra = liveTimer ?: countdown
    if (topExtra != null) {
        RefLine(
            text = topExtra,
            color = if (liveTimer != null) Live else Gold,
            size = RefDetailSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
        )
    } else {
        RefLine(
            text = data.stateLabel,
            color = data.stateColor,
            size = RefDetailSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End,
        )
    }
}

/** 0.92.3: home card top line - the countdown ticks here alone instead of the whole Home screen. */
@Composable
internal fun CardTopCenterLineLive(
    data: RefCardData,
    dateSize: TextUnit,
    extraSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val active = data.countdownActive || data.liveNow
    val nowMs = rememberRefNow(active, data.kickoffMs, data.liveNow, data.topLiveTimer, data.stateLabel)
    val countdown = if (data.countdownActive) {
        refTopCountdown(data.kickoffMs, nowMs)?.takeIf { it.isNotBlank() }
    } else {
        data.topCountdown?.takeIf { it.isNotBlank() }
    }
    CardTopCenterLine(
        date = data.topDate,
        countdown = countdown,
        liveTimer = data.topLiveTimer,
        dateSize = dateSize,
        extraSize = extraSize,
        modifier = modifier,
    )
}

@Composable
private fun CardChannelBadge(name: String?, nameEn: String?) {
    val label = channelArabicLabel(name) ?: cleanName(nameEn) ?: return
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .background(Gold.copy(alpha = 0.16f), shape)
            .border(1.dp, Gold.copy(alpha = 0.65f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AutoSizeText(
            text = refLtr(label),
            color = Color(0xFFD9A54A),
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            softWrap = false,
            modifier = Modifier.widthIn(max = 120.dp)
        )
        Text(
            text = "شاهد",
            color = Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** شعار 28dp والاسم 14sp تحته. */
@Composable
private fun RefTeamBlock(name: String, logo: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RemoteImage(url = logo, size = RefLogoSize, letter = name.take(1))
        RefLine(
            text = refLtr(name),
            color = SoftWhite,
            size = RefNameSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** الاسم عربي؟ لو لأ بيتكتب 9sp مع isolate LTR. */
private fun refArabicName(raw: String): Boolean =
    raw.any { character -> character in '؀'..'ۿ' }

/**
 * 0.90.30: سطر واحد أفقي للهدافين — 3 لاعيبة في السطر بفواصل «·» والدقيقة قبل
 * الاسم («(29) Name»)، والخط بيصغر لوحده لو طويل، وأكتر من 3 بيظهر «+N».
 */
@Composable
private fun RefGoalLine(goals: List<RefGoalChip>, onStart: Boolean) {
    if (goals.isEmpty()) return
    val shown = goals.take(3)
    val extra = goals.size - shown.size
    val line = buildString {
        shown.forEachIndexed { index, chip ->
            if (index > 0) append("  ·  ")
            append(refGoalLabel(chip))
        }
        if (extra > 0) {
            append("  \u2066+").append(extra).append("\u2069")
        }
    }
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(RefGoalRowHeight),
        contentAlignment = if (onStart) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        val maxWidthPx = constraints.maxWidth
        val measurer = rememberTextMeasurer()
        val fitted = remember(line, maxWidthPx) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE) {
                RefGoalSize
            } else {
                var size = RefGoalSize.value
                while (size > 7f) {
                    val width = measurer.measure(
                        text = line,
                        style = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Normal),
                        maxLines = 1,
                        softWrap = false,
                    ).size.width
                    if (width <= maxWidthPx) break
                    size -= 0.5f
                }
                size.coerceAtLeast(7f).sp
            }
        }
        AutoSizeText(
            text = line,
            color = SoftWhite,
            fontSize = fitted,
            lineHeight = (fitted.value + 3).sp,
            softWrap = false
        )
    }
}

private fun refGoalLabel(chip: RefGoalChip): String {
    val name = refLtr(chip.name)
    val minute = chip.minute
    return if (minute != null) "\u2066(" + minute + ")\u2069 " + name else name
}

/** سطر واحد دائمًا؛ الحقل الفاضي مش بيتحسب. */
@Composable
private fun RefLine(
    text: String?,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign? = null,
) {
    val shown = text?.trim().orEmpty()
    if (shown.isBlank()) return
    Text(
        text = shown,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 3).sp,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier,
    )
}

// ------------------------------------------------------------------
// أدوات نصية
// ------------------------------------------------------------------

private val refDigitRun = Regex("[0-9]+")
private val refLatin = Regex("[A-Za-z]")

/**
 * الأسماء والكلام الأجنبي بيتكتب زي ما هو: بنلفّه بـLRI/PDI عشان مايتقلبش جنب العربي.
 * والأرقام كمان معزولة لوحدها، ولو مفيش لاتيني بنسيب النص زي ما هو.
 */
internal fun refLtr(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    if (refLatin.containsMatchIn(text)) return "\u2066" + text + "\u2069"
    return refDigitRun.replace(text) { "\u2066" + it.value + "\u2069" }
}

/**
 * عدّاد عربي سليم: «بعد 45 دقيقة» / «بعد يوم و3 ساعات» / «بعد 5 أيام» —
 * من غير «و0 ساعة» ولا أي رقم غريب.
 */
internal fun refCountdown(leftMs: Long): String? {
    val totalMinutes = (leftMs / 60_000L)
    if (totalMinutes <= 0L) return null
    val days = (totalMinutes / 1440L).toInt()
    val hours = ((totalMinutes % 1440L) / 60L).toInt()
    val minutes = (totalMinutes % 60L).toInt()

    val parts = ArrayList<String>(2)
    if (days > 0) parts += refUnit(days, "يوم", "يومين", "أيام", "يوم")
    if (hours > 0 && parts.size < 2) parts += refUnit(hours, "ساعة", "ساعتين", "ساعات", "ساعة")
    if (parts.isEmpty() || (minutes > 0 && parts.size < 2 && days == 0)) {
        if (minutes > 0) parts += refUnit(minutes, "دقيقة", "دقيقتين", "دقايق", "دقيقة")
    }
    if (parts.isEmpty()) parts += "أقل من دقيقة"
    return "بعد " + parts.joinToString(" و")
}

private fun refUnit(
    value: Int,
    one: String,
    two: String,
    few: String,
    many: String,
): String = when {
    value == 1 -> one
    value == 2 -> two
    value in 3..10 -> value.toString() + " " + few
    else -> value.toString() + " " + many
}

/** الدقيقة الحية من الوقت الجاري في المصدر («67:23» ← 67). */
private fun refLiveMinute(raw: String?): Int? =
    parseGameTimeSeconds(raw)?.let { it / 60 }

/** تايمر ثانية واحدة، بيشتغل بس للمباريات الجارية أو اللي بتبدأ قريب. */
@Composable
private fun rememberRefNow(active: Boolean, vararg keys: Any?): Long {
    var nowMs by remember(*keys) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active, *keys) {
        if (!active) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    return nowMs
}

private fun refKickoffMillis(raw: String?): Long? = raw?.let {
    runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
}

/** مفتاح ربط اسم الهداف بين matches.json وجدول الهدافين (بينشال الدقيقة). */
private fun refScorerKey(raw: String): String {
    var name = raw.trim().substringBefore("'")
    name = name.substringBefore("’").trimEnd()
    name = name.dropLastWhile { character -> character.isDigit() || character.code == 39 || character == '’' }
    return name.trim().lowercase(Locale.ROOT)
}

private fun refScore(home: Int?, away: Int?): String? =
    if (home != null && away != null) "$home - $away" else null

private val refCairo: ZoneId = ZoneId.of("Africa/Cairo")

/** وقت الانطلاق لو المباراة بعيدة عن العدّاد («9:00 م»). */
private fun refKickoffClock(raw: String?): String? {
    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return null
    return refClockFormat.format(kickoff.atZoneSameInstant(refCairo))
}

/** 0.90.9: التاريخ العادي «الجمعة 6:30 م» بتوقيت القاهرة — أصفر أعلى الكارت دايمًا. */
internal fun refTopDate(kickoffMs: Long?): String? {
    if (kickoffMs == null) return null
    val at = runCatching { java.time.Instant.ofEpochMilli(kickoffMs).atZone(refCairo) }.getOrNull()
        ?: return null
    val day = when (at.dayOfWeek.value) {
        1 -> "الاثنين"; 2 -> "الثلاثاء"; 3 -> "الأربعاء"; 4 -> "الخميس"
        5 -> "الجمعة"; 6 -> "السبت"; else -> "الأحد"
    }
    val hour24 = at.hour
    val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
    val time = String.format(Locale.US, "%d:%02d", hour12, at.minute) +
        " " + (if (hour24 < 12) "ص" else "م")
    return day + " " + ltr(time)
}

/** 0.90.9: عدّاد تنازلي لما يفضل ساعتين أو أقل — «بعد 01:59:32» ويقل كل ثانية. */
internal fun refTopCountdown(kickoffMs: Long?, nowMs: Long): String? {
    if (kickoffMs == null) return null
    val left = kickoffMs - nowMs
    if (left <= 0L || left > 2 * 60 * 60_000L) return null
    return "بعد " + ltr(countdownHms(left))
}

/** 0.90.9: تايمر أحمر للماتش الجاري — «23'» أو «90+7'» من ساعة التيك. */
internal fun refLiveTimerText(clock: String?): String? {
    val raw = clock?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return when {
        raw.contains(":") -> raw.substringBefore(":") + "'"
        raw.endsWith("'") -> raw
        else -> raw + "'"
    }
}

/** 0.90.9: سطر أعلى الكارت في النص — التاريخ أصفر، وبعده عدّاد أصفر أو تايمر أحمر. */
@Composable
internal fun CardTopCenterLine(
    date: String?,
    countdown: String?,
    liveTimer: String?,
    dateSize: TextUnit,
    extraSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val shownDate = date?.trim().orEmpty()
    val extra = liveTimer?.trim()?.takeIf { it.isNotEmpty() }
        ?: countdown?.trim()?.takeIf { it.isNotEmpty() }
    if (shownDate.isEmpty() && extra == null) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (shownDate.isNotEmpty()) {
            Text(
                text = shownDate,
                color = Gold,
                fontSize = dateSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (extra != null) {
            if (shownDate.isNotEmpty()) {
                Text(
                    text = "  ·  ",
                    color = Gold,
                    fontSize = dateSize,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = extra,
                color = if (!liveTimer.isNullOrBlank()) Live else Gold,
                fontSize = extraSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** العدّاد النسبي للمباريات القريبة بس (≤ ساعتين)؛ بعد كده «الأحد 6:30 م». */
private const val refRelativeCountdownMs = 2L * 60L * 60L * 1000L

/** صيغة الموعد الجديدة: «الجمعة 6:45 م» بتوقيت القاهرة وبأرقام لاتينية. */
private fun refWeekdayClock(raw: String?): String? {
    val kickoff = raw?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() } ?: return null
    val z = kickoff.atZoneSameInstant(refCairo)
    val weekday = when (z.dayOfWeek.value) {
        1 -> "الاثنين"
        2 -> "الثلاثاء"
        3 -> "الأربعاء"
        4 -> "الخميس"
        5 -> "الجمعة"
        6 -> "السبت"
        else -> "الأحد"
    }
    return "$weekday ${cairoClockText(kickoff)}"
}

// ------------------------------------------------------------------
// بناء بيانات الكارت من مصادر البيانات
// ------------------------------------------------------------------

/** كارت مباراة من fixtures.json + game_details.json (شاشة كل المباريات والتفاصيل). */
@Composable
internal fun refCardForFixture(
    fixture: Fixture,
    details: GameDetails?,
    resultDetails: ResultDetails? = null,
): RefCardData {
    val live = fixture.status == "live"
    val halftime = fixture.status == "halftime"
    val finished = fixture.status == "finished"
    val kickoffMs = refKickoffMillis(fixture.kickoff)
    // 0.90.9: العدّاد التنازلي يشتغل بس في آخر ساعتين قبل الانطلاق.
    val soon = !live && !halftime && !finished &&
        kickoffMs != null && kickoffMs > System.currentTimeMillis() &&
        kickoffMs - System.currentTimeMillis() <= 2 * 60 * 60_000L

    // 0.57.0: التيك اللحظي لمباراة من fixtures.json (بالـgame_id).
    val ticks = rememberLiveTicks()
    val tick = findTick(
        ticks,
        fixture.gameId,
        fixture.kickoff,
        listOf(fixture.homeAr, fixture.home),
        listOf(fixture.awayAr, fixture.away),
    )
    val nowMs = System.currentTimeMillis()
    val baseFinished = fixture.status.equals("finished", ignoreCase = true)
    val rawOverlay = tick?.overlay(fixture.homeScore, fixture.awayScore, nowMs)
    // 0.90.9: مباراة خلصت ما يرجّعهاش تيك جاري لـ«بين الشوطين» — النهاية من المصدر الأحدث.
    val overlay = if (baseFinished && rawOverlay?.live == true) null else rawOverlay

    var stateLabel: String
    var stateColor: Color
    var clockLine: String? = null
    var liveTimerText: String? = null
    when {
        halftime -> {
            stateLabel = "بين الشوطين"
            stateColor = Live
            liveTimerText = "45'"
        }

        live -> {
            stateLabel = "مباشر"
            stateColor = Live
            val minute = refLiveMinute(fixture.gameTime)
            val base = minute
            if (base != null) {
                val stamp = fetchedAtMillis(fixture.fetchedAt) ?: nowMs
                val extra = ((nowMs - stamp) / 60_000L).coerceAtLeast(0L).toInt()
                val shown = (base + extra).coerceAtMost(130)
                clockLine = "الدقيقة " + shown
                liveTimerText = shown.toString() + "'"
            }
        }

        finished -> {
            stateLabel = "انتهت"
            stateColor = Muted
        }

        else -> {
            stateLabel = "قادم"
            stateColor = Gold
            clockLine = refTopDate(kickoffMs)
        }
    }

    // 0.57.0: التيك اللحظي (من 365scores كل 20 ثانية) بيغطي الحالة والدقيقة:الثانية
    // وقت ما يكون موجود؛ ولو مش موجود (نت قطع أو مفيش مباراة في النافذة) الشاشة
    // بتكمل بالبيانات الأساسية زي ما هي من غير أي رسالة خطأ.
    overlay?.let { live ->
        stateLabel = live.stateLabel
        stateColor = if (live.live) Live else Muted
        clockLine = live.clock
        liveTimerText = if (live.live) refLiveTimerText(live.clock) else null
    }

    val liveNow = overlay?.live == true || (overlay == null && (live || halftime))
    val finishedNow = (overlay != null && !overlay.live) || (overlay == null && finished)

    val homeName = matchTeamName(fixture.home, fixture.homeAr)
    val awayName = matchTeamName(fixture.away, fixture.awayAr)

    return RefCardData(
        competition = fixture.competitionAr?.trim()?.takeUnless { it.isBlank() }
            ?: fixture.competition?.trim()?.takeUnless { it.isBlank() },
        stateLabel = stateLabel,
        stateColor = stateColor,
        homeName = homeName,
        awayName = awayName,
        homeLogo = ClubDirectory.logoFor(fixture.homeAr, fixture.home),
        awayLogo = ClubDirectory.logoFor(fixture.awayAr, fixture.away),
        score = overlay?.let { refScore(it.homeScore, it.awayScore) }
            ?: refScore(fixture.homeScore, fixture.awayScore),
        clockLine = clockLine,
        homeGoals = refGoalsFromFixture(fixture, details, resultDetails, home = true),
        awayGoals = refGoalsFromFixture(fixture, details, resultDetails, home = false),
        stadium = details?.venueLabel?.trim()?.takeUnless { it.isBlank() }
            ?: fixture.venue?.trim()?.takeUnless { it.isBlank() },
        referee = details?.refereeLabel?.trim()?.takeUnless { it.isBlank() },
        channel = fixture.channel?.trim()?.takeUnless { it.isBlank() },
        commentator = fixture.commentator?.trim()?.takeUnless { it.isBlank() },
        channelEn = fixture.channelEn?.trim()?.takeUnless { it.isBlank() },
        satellite = satellitesCompact(fixture.satellites),
        topDate = refTopDate(kickoffMs),
        topCountdown = if (!liveNow && !finishedNow) refTopCountdown(kickoffMs, nowMs) else null,
        topLiveTimer = if (liveNow) liveTimerText else null,
        kickoffMs = kickoffMs,
        liveNow = liveNow,
        countdownActive = !liveNow && !finishedNow && soon,
    )
}

/** كارت مباراة من matches.json (كروت المتابعة في الرئيسية). */
@Composable
internal fun refCardForFollowed(match: ClubMatch, photos: Map<String, String>): RefCardData {
    val live = isLiveMatch(match)
    val finished = match.status == "finished"
    val kickoffMs = refKickoffMillis(match.kickoff)
    val soon = !live && !finished && kickoffMs != null && kickoffMs > System.currentTimeMillis() &&
        kickoffMs - System.currentTimeMillis() <= 2 * 60 * 60_000L

    // 0.57.0: نفس التيك لمباراة من matches.json (مفيش game_id، فالمطابقة بالوقت
    // واسمي الفريقين مع بعض عشان ما نعرضش نتيجة مباراة تانية).
    val ticks = rememberLiveTicks()
    val tick = findTick(
        ticks,
        null,
        match.kickoff,
        listOf(match.homeNameAr, match.home),
        listOf(match.awayNameAr, match.away),
    )
    val nowMs = System.currentTimeMillis()
    val rawOverlay = tick?.overlay(match.homeScore, match.awayScore, nowMs)
    // 0.90.9: مباراة خلصت ما يرجّعهاش تيك جاري لـ«بين الشوطين» — النهاية من المصدر الأحدث.
    val overlay = if (finished && rawOverlay?.live == true) null else rawOverlay

    var stateLabel: String
    var stateColor: Color
    var clockLine: String? = null
    var liveTimerText: String? = null
    when {
        match.status == "halftime" -> {
            stateLabel = "بين الشوطين"
            stateColor = Live
            liveTimerText = "45'"
        }

        live -> {
            stateLabel = "مباشر"
            stateColor = Live
            clockLine = match.minute?.let { "الدقيقة " + it }
            liveTimerText = match.minute?.let { it.toString() + "'" }
        }

        finished -> {
            stateLabel = "انتهت"
            stateColor = Muted
        }

        else -> {
            stateLabel = "قادم"
            stateColor = Gold
            clockLine = refTopDate(kickoffMs)
        }
    }

    // 0.57.0: التيك اللحظي بيغطي الحالة والدقيقة:الثانية وقت المباراة؛ ولو مش موجود
    // (نت قطع أو مفيش مباراة في النافذة) الشاشة بتكمل بالبيانات الأساسية.
    overlay?.let { live ->
        stateLabel = live.stateLabel
        stateColor = if (live.live) Live else Muted
        clockLine = live.clock
        liveTimerText = if (live.live) refLiveTimerText(live.clock) else null
    }

    val liveNow = overlay?.live == true || (overlay == null && (live || match.status == "halftime"))
    val finishedNow = (overlay != null && !overlay.live) || (overlay == null && finished)

    val channel = match.channels.firstOrNull()

    return RefCardData(
        competition = match.competition?.trim()?.takeUnless { it.isBlank() }
            ?: match.clubName.trim().takeUnless { it.isBlank() },
        stateLabel = stateLabel,
        stateColor = stateColor,
        homeName = matchTeamName(match.home, match.homeNameAr),
        awayName = matchTeamName(match.away, match.awayNameAr),
        homeLogo = ClubDirectory.logoFor(match.homeNameAr, match.home),
        awayLogo = ClubDirectory.logoFor(match.awayNameAr, match.away),
        score = overlay?.let { refScore(it.homeScore, it.awayScore) }
            ?: refScore(match.homeScore, match.awayScore),
        clockLine = clockLine,
        homeGoals = refGoalsFromFollowed(match, photos, home = true),
        awayGoals = refGoalsFromFollowed(match, photos, home = false),
        stadium = match.venue?.trim()?.takeUnless { it.isBlank() },
        referee = match.referee?.trim()?.takeUnless { it.isBlank() },
        channel = channel?.name?.trim()?.takeUnless { it.isBlank() },
        commentator = channel?.commentator?.trim()?.takeUnless { it.isBlank() },
        topDate = refTopDate(kickoffMs),
        topCountdown = if (!liveNow && !finishedNow) refTopCountdown(kickoffMs, nowMs) else null,
        topLiveTimer = if (liveNow) liveTimerText else null,
        kickoffMs = kickoffMs,
        liveNow = liveNow,
        countdownActive = !liveNow && !finishedNow && soon,
    )
}

/** أهداف فريق من ملف المباريات: أهداف game_details الأول (فيها صور اللاعبين). */
private fun refGoalsFromFixture(
    fixture: Fixture,
    details: GameDetails?,
    resultDetails: ResultDetails? = null,
    home: Boolean,
): List<RefGoalChip> {
    val side = if (home) "home" else "away"
    val fromDetails = details?.goals
        .orEmpty()
        .filter { it.side.trim().lowercase(Locale.ROOT) == side }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { RefGoalChip(it.displayName, it.minute, it.playerImage) }
        .filter { it.name.isNotBlank() && it.name != "—" }
    if (fromDetails.isNotEmpty()) return fromDetails

    val fromFixture = fixture.goals
        .filter { it.home == home }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { RefGoalChip(it.player, it.minute, it.image) }
        .filter { it.name.isNotBlank() }
    if (fromFixture.isNotEmpty()) return fromFixture

    // 0.90.30: لو الاتنين فاضيين — أهداف المباراة المنتهية من results_details.
    val fromResults = resultDetails?.events
        .orEmpty()
        .filter { it.isGoal && it.side.trim().lowercase(Locale.ROOT) == side }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
        .map { RefGoalChip(it.displayName, it.minute, null) }
        .filter { it.name.isNotBlank() && it.name != "—" }
    if (fromResults.isNotEmpty()) return fromResults

    val names = if (home) fixture.scorersHome else fixture.scorersAway
    return names.map { it.trim() }
        .filter { it.isNotBlank() }
        .map { RefGoalChip(it, null, null) }
}

/** أهداف فريق من matches.json، وصور اللاعيبة من جدول الهدافين لو مش موجودة. */
private fun refGoalsFromFollowed(
    match: ClubMatch,
    photos: Map<String, String>,
    home: Boolean,
): List<RefGoalChip> {
    val fromGoals: List<MatchGoal> = match.goals
        .filter { it.home == home }
        .sortedBy { it.minute ?: Int.MAX_VALUE }
    if (fromGoals.isNotEmpty()) {
        return fromGoals.map {
            RefGoalChip(it.player, it.minute, it.image ?: photos[refScorerKey(it.player)])
        }
    }
    val names = if (home) match.scorersHome else match.scorersAway
    return names.map { it.trim() }
        .filter { it.isNotBlank() }
        .map { RefGoalChip(it, null, photos[refScorerKey(it)]) }
}
