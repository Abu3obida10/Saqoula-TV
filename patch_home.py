#!/usr/bin/env python3
import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
HOME = ROOT / "app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt"
GRADLE = ROOT / "app/build.gradle.kts"

text = HOME.read_text(encoding="utf-8")


def replace(old, new):
    global text
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"expected 1 occurrence, got {count}: {old[:90]!r}")
    text = text.replace(old, new, 1)


replace(
    "import com.saqoula.tv.data.SeedRepository\nimport com.saqoula.tv.data.Verse\n",
    "import com.saqoula.tv.data.SeedRepository\nimport com.saqoula.tv.data.TeamProfile\nimport com.saqoula.tv.data.Verse\n",
)

replace("    const val PRAYER_TIMES_DP = 58\n", "    const val PRAYER_TIMES_DP = 70\n")

replace(
    """    const val CARD_STATUS_ROW_DP = 22
    const val CARD_STATUS_TO_LOGOS_DP = 3
    const val CARD_LOGO_DP = 72
    const val CARD_LOGO_OFFSET_DP = 127
    const val CARD_LOGOS_TO_NAMES_DP = 3
    const val CARD_NAMES_ROW_DP = 30
    const val CARD_NAME_BOX_DP = 205
    const val CARD_NAMES_TO_SCORE_DP = 4
    const val CARD_SCORE_ROW_DP = 74
    const val CARD_SCORE_SP = 74.6f
    const val CARD_SCORE_TO_GOALS_DP = 4
    const val CARD_GOAL_ROW_DP = 36
    const val CARD_GOALS_GAP_DP = 2.5f
    const val CARD_GOAL_FACE_DP = 20
""",
    """    const val CARD_STATUS_ROW_DP = 26
    const val CARD_STATUS_TO_LOGOS_DP = 3
    const val CARD_LOGO_DP = 96
    const val CARD_LOGOS_TO_NAMES_DP = 3
    const val CARD_NAMES_ROW_DP = 34
    const val CARD_NAME_SP = 26f
    const val CARD_NAME_BOX_DP = 205
    const val CARD_STATUS_SP = 18f
    const val CARD_SCORE_ROW_DP = 38
    const val CARD_SCORE_SP = 26f
    const val CARD_SCORE_TO_GOALS_DP = 4
    const val CARD_GOAL_ROW_DP = 26
    const val CARD_GOALS_GAP_DP = 2.5f
    const val CARD_GOAL_FACE_DP = 20
    const val CARD_DETAIL_SP = 15f
    const val CARD_DETAILS_BAR_DP = 24
""",
)

replace(
    """internal object HomeBands {
    const val HEADER = 0.10f
    const val CARDS = 0.435f
    const val WEATHER_PRAYER = 0.16f
    const val APPS = 0.15f
    const val NEWS = 0.055f

    /**
     * 0.62.0: شريط الآية اتشال من الباندات، والفواصل لسه 0.10 من الشاشة موزّعة بنسبة
     * أطوالها الأصلية (11 : 1 : 41). المجموع: 0.10 + 0.45 + 0.16 + 0.15 + 0.04 + 0.10 = 1.00
     */
    private const val GAP_TOTAL = 0.10f
    const val GAP_CARDS_TO_WEATHER = GAP_TOTAL * 11f / 53f
    const val GAP_WEATHER_TO_APPS = GAP_TOTAL * 1f / 53f
    const val GAP_APPS_TO_NEWS = GAP_TOTAL * 41f / 53f
""",
    """internal object HomeBands {
    // 0.85.0: الفجوة اللي تحت صف التطبيقات اتشالت — صف التطبيقات لازق في شريط
    // الأخبار مباشرة، وفاضل فاصل رفيع واحد بس بين الكروت والطقس والصلاة.
    // المجموع: 0.10 + 0.49 + 0.015 + 0.175 + 0.165 + 0.055 = 1.00
    const val HEADER = 0.10f
    const val CARDS = 0.49f
    const val WEATHER_PRAYER = 0.175f
    const val APPS = 0.165f
    const val NEWS = 0.055f

    const val GAP_CARDS_TO_WEATHER = 0.015f
""",
)

replace(
    "    var scorerPhotos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }\n",
    "    var scorerPhotos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }\n"
    "    // 0.85.0: آخر 3 نتائج لكل نادي بيتعرضوا في كارت المباراة لو الملف متاح.\n"
    "    var teamForms by remember { mutableStateOf<Map<String, String>>(emptyMap()) }\n",
)

replace(
    "        if (photos.isNotEmpty()) scorerPhotos = photos\n    }\n",
    """        if (photos.isNotEmpty()) scorerPhotos = photos
    }

    // آخر 3 نتائج لكل نادي من team_<club>.json — لو متاحة بس.
    LaunchedEffect(latestMatches) {
        if (teamForms.isNotEmpty()) return@LaunchedEffect
        val forms = mutableMapOf<String, String>()
        val clubIds = latestMatches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        for (clubId in clubIds) {
            val profile = RemoteData.teamProfile(clubId) ?: continue
            homeFormLine(profile)?.let { forms[clubId] = it }
        }
        if (forms.isNotEmpty()) teamForms = forms
    }
""",
)

replace(
    """                                            data = withFixtureDetails(
                                                refCardForFollowed(match, scorerPhotos),
                                                match,
                                                fixtureDetails,
                                            ),
                                            modifier = Modifier""",
    """                                            data = withFixtureDetails(
                                                refCardForFollowed(match, scorerPhotos),
                                                match,
                                                fixtureDetails,
                                            ),
                                            formLine = teamForms[match.clubId],
                                            modifier = Modifier""",
)

replace(
    """                    BandGap(HomeBands.GAP_WEATHER_TO_APPS)

                    // 4) صف التطبيقات — 15%: تطبيقات الجهاز بس، والخانات على عرض الباند كله.""",
    """                    // 4) صف التطبيقات — 16.5%: تطبيقات الجهاز بس، والخانات على عرض الباند كله.""",
)

replace(
    """                    BandGap(HomeBands.GAP_APPS_TO_NEWS)
                    }""",
    """                    }""",
)

replace(
    """                OneLineText(text = dateLine, color = Muted, size = 12.sp)
                if (notice != null) {
                    OneLineText(text = notice.isolated(), color = Live, size = 11.sp)
                }""",
    """                OneLineText(text = dateLine, color = Muted, size = 13.sp)
                if (notice != null) {
                    OneLineText(text = notice.isolated(), color = Live, size = 12.sp)
                }""",
)

replace(
    """            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 10.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)""",
    """            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            size = 12.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)""",
)

# PrayerCard
replace(
    """            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OneLineText(
                text = "مواقيت الصلاة • ${prayer.city}",
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 14.sp,
                modifier = Modifier.weight(1f),
            )
            if (progress != null) {
                OneLineText(
                    text = "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}".isolated(),
                    color = Muted,
                    size = 13.sp,
                )
            }
        }""",
    """            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OneLineText(
                text = "مواقيت الصلاة • ${prayer.city}",
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 16.sp,
                modifier = Modifier.weight(1f),
            )
            if (progress != null) {
                OneLineText(
                    text = "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}".isolated(),
                    color = Muted,
                    size = 15.sp,
                )
            }
        }""",
)

replace(
    """                    OneLineText(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                        size = 14.sp,
                    )
                    OneLineText(
                        text = prayerTimeFormat.format(time).isolated(),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 22.sp,
                    )""",
    """                    OneLineText(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                        size = 16.sp,
                    )
                    OneLineText(
                        text = prayerTimeFormat.format(time).isolated(),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                        size = 26.sp,
                    )""",
)

replace(
    """                OneLineText(
                    text = "\\uFD3F " + verse.text + " \\uFD3E",
                    color = GoldSoft,
                    fontWeight = FontWeight.SemiBold,
                    size = 13.sp,
                )
                if (verse.surah.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    OneLineText(text = "سورة " + verse.surah, color = Muted, size = 10.sp)
                }""",
    """                OneLineText(
                    text = "\\uFD3F " + verse.text + " \\uFD3E",
                    color = GoldSoft,
                    fontWeight = FontWeight.SemiBold,
                    size = 15.sp,
                )
                if (verse.surah.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    OneLineText(text = "سورة " + verse.surah, color = Muted, size = 12.sp)
                }""",
)

# WeatherCard
replace(
    """            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(10.dp))
            Column {
                OneLineText(text = weather.now.condition, color = SoftWhite, size = 15.sp)
                OneLineText(
                    text = (weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city).isolated(),
                    color = Muted,
                    size = 13.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OneLineText(text = day.day, color = Muted, size = 14.sp)
                    OneLineText(text = "${day.high}°".isolated(), color = SoftWhite, size = 16.sp)
                }
            }
        }
    }""",
    """            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(14.dp))
            Column {
                OneLineText(text = weather.now.condition, color = SoftWhite, size = 18.sp)
                OneLineText(
                    text = (weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city).isolated(),
                    color = Muted,
                    size = 15.sp,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OneLineText(text = day.day, color = Muted, size = 15.sp)
                    OneLineText(text = "${day.high}°".isolated(), color = SoftWhite, size = 20.sp)
                }
            }
        }
    }""",
)

# HomeMatchCard + MatchDetailLine
old_card_start = text.index("@Composable\nprivate fun HomeMatchCard(")
old_card_end = text.index("/**\n * 0.62.0: بيكمّل بيانات الكارت")
old_card = text[old_card_start:old_card_end]
if "MatchDetailLine" not in old_card:
    raise SystemExit("HomeMatchCard block not as expected")

new_card = '''@Composable
private fun HomeMatchCard(
    data: RefCardData,
    formLine: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    val hasScore = !data.score.isNullOrBlank()
    Column(
        modifier = modifier
            .clipToBounds()
            .background(CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Card)
            .pressBounce()
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(
                start = HomeLayout.CARD_PAD_H_DP.dp,
                end = HomeLayout.CARD_PAD_H_DP.dp,
                top = HomeLayout.CARD_PAD_TOP_DP.dp,
                bottom = 8.dp,
            ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 1) اسم البطولة وحالة المباراة/العدّاد 18sp.
        Column(modifier = Modifier.fillMaxWidth()) {
            OneLineText(
                text = data.competition.orEmpty(),
                color = Muted.copy(alpha = 0.9f),
                size = HomeLayout.CARD_COMP_DP.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(HomeLayout.CARD_COMP_TO_STATUS_DP.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_STATUS_ROW_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                OneLineText(
                    text = data.stateLabel.orEmpty(),
                    color = data.stateColor,
                    fontWeight = FontWeight.Bold,
                    size = HomeLayout.CARD_STATUS_SP.sp,
                )
                // العدّاد/الدقيقة بس مع سطر النتيجة؛ لو المباراة لسه ما بدأتش
                // الوقت بيتعرض في سطر النتيجة الكبير تحت من غير تكرار.
                if (hasScore) {
                    OneLineText(
                        text = data.clockLine.orEmpty(),
                        color = data.stateColor.copy(alpha = 0.85f),
                        size = HomeLayout.CARD_STATUS_SP.sp,
                    )
                }
            }
        }

        // 2) الشعارين 96dp والأسماء 26sp والنتيجة/الوقت 26sp — الباند المتوسط
        //    بياخد الوزن عشان مايسيبش فراغ متكدّس في النص.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_LOGO_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    TeamCrest(
                        url = data.homeLogo,
                        size = HomeLayout.CARD_LOGO_DP.dp,
                        letter = data.homeName.take(1),
                    )
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    TeamCrest(
                        url = data.awayLogo,
                        size = HomeLayout.CARD_LOGO_DP.dp,
                        letter = data.awayName.take(1),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HomeLayout.CARD_NAMES_ROW_DP.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneLineText(
                    text = data.homeName,
                    color = SoftWhite,
                    fontWeight = FontWeight.Bold,
                    size = HomeLayout.CARD_NAME_SP.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                OneLineText(
                    text = data.awayName,
                    color = SoftWhite,
                    fontWeight = FontWeight.Bold,
                    size = HomeLayout.CARD_NAME_SP.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }

            HomeScoreLine(score = data.score, timeFallback = data.clockLine)
        }

        // 3) أهداف + القناة والمعلق + الحكم والاستاد (15sp) + آخر النتائج لو متاحة.
        val topLine = listOfNotNull(
            data.channel?.takeIf { it.isNotBlank() }?.let { "📺 " + it },
            data.commentator?.takeIf { it.isNotBlank() }?.let { "🎙 " + it },
        )
        val bottomLine = listOfNotNull(
            data.referee?.takeIf { it.isNotBlank() }?.let { "⚖ " + it },
            data.stadium?.takeIf { it.isNotBlank() }?.let { "🏟 " + it },
        )
        val form = formLine?.trim().orEmpty()
        val hasInfo = data.homeGoals.isNotEmpty()
            || data.awayGoals.isNotEmpty()
            || topLine.isNotEmpty()
            || bottomLine.isNotEmpty()
            || form.isNotEmpty()
        if (hasInfo) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(HomeLayout.CARD_GOALS_GAP_DP.dp),
            ) {
                if (data.homeGoals.isNotEmpty()) HomeGoalRow(goals = data.homeGoals, onStart = true)
                if (data.awayGoals.isNotEmpty()) HomeGoalRow(goals = data.awayGoals, onStart = false)
                if (topLine.isNotEmpty()) MatchDetailLine(parts = topLine)
                if (bottomLine.isNotEmpty()) MatchDetailLine(parts = bottomLine)
                if (form.isNotEmpty()) MatchDetailLine(parts = listOf(form), color = GoldSoft)
            }
        }

        // 4) شريط رفيع في الآخر «اضغط للتفاصيل».
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeLayout.CARD_DETAILS_BAR_DP.dp)
                .background(Gold.copy(alpha = 0.14f), RoundedCornerShape(SaqoulaRadius.S)),
            contentAlignment = Alignment.Center,
        ) {
            OneLineText(
                text = "اضغط للتفاصيل",
                color = Gold.copy(alpha = 0.9f),
                fontWeight = FontWeight.SemiBold,
                size = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** سطر تفاصيل جوه كارت المباراة (15sp) — النص كله في سطر واحد. */
@Composable
private fun MatchDetailLine(parts: List<String>, color: Color = Muted) {
    OneLineText(
        text = parts.joinToString("  ·  ").isolated(),
        color = color,
        size = HomeLayout.CARD_DETAIL_SP.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** آخر 3 نتائج لنادي من team_<club>.json بصيغة «فوز 2-1 · خسارة 0-2» — null لو مش متاحة. */
private fun homeFormLine(profile: TeamProfile): String? {
    val team = profile.clubName.trim()
    if (team.isEmpty()) return null
    val results = profile.lastMatches
        .filter { it.homeScore != null && it.awayScore != null }
        .takeLast(3)
        .mapNotNull { match ->
            val host = match.home.trim()
            val guest = match.away.trim()
            val homeSide = host.equals(team, ignoreCase = true)
                || match.homeNameAr?.trim()?.equals(team, ignoreCase = true) == true
            val awaySide = guest.equals(team, ignoreCase = true)
                || match.awayNameAr?.trim()?.equals(team, ignoreCase = true) == true
            val forGoals = when {
                homeSide -> match.homeScore
                awaySide -> match.awayScore
                else -> null
            } ?: return@mapNotNull null
            val against = (if (homeSide) match.awayScore else match.homeScore)
                ?: return@mapNotNull null
            val label = when {
                forGoals > against -> "فوز"
                forGoals < against -> "خسارة"
                else -> "تعادل"
            }
            "$label $forGoals-$against"
        }
    if (results.isEmpty()) return null
    return "آخر ${results.size} نتائج: " + results.joinToString(" · ")
}

'''
text = text[:old_card_start] + new_card + text[old_card_end:]

replace(
    '''/** «2 - 1» بخط 74.6sp؛ ولو المباراة لسه ما بدأتش بشرطة خفيفة في النص. */
@Composable
private fun HomeScoreLine(score: String?) {
    val parts = score?.split("-")?.map { it.trim() } ?: emptyList()
    val home = parts.getOrNull(0)?.takeUnless { it.isBlank() }
    val away = parts.getOrNull(1)?.takeUnless { it.isBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_SCORE_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (home == null || away == null) {
            Text(
                text = "-",
                color = Muted,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            HomeScoreDigit(refLtr(home))
            Text(
                text = "-",
                color = Muted,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            HomeScoreDigit(refLtr(away))
        }
    }
}''',
    '''/** «2 - 1» أو الوقت/العدّاد بخط 26sp؛ ولو مش موجودين بشرطة خفيفة في النص. */
@Composable
private fun HomeScoreLine(score: String?, timeFallback: String?) {
    val parts = score?.split("-")?.map { it.trim() } ?: emptyList()
    val home = parts.getOrNull(0)?.takeUnless { it.isBlank() }
    val away = parts.getOrNull(1)?.takeUnless { it.isBlank() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_SCORE_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (home != null && away != null) {
            HomeScoreDigit(refLtr(home))
            Text(
                text = "-",
                color = Muted,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            HomeScoreDigit(refLtr(away))
        } else {
            val fallback = timeFallback?.trim().orEmpty()
            Text(
                text = if (fallback.isNotEmpty()) fallback.isolated() else "-",
                color = if (fallback.isNotEmpty()) SoftWhite else Muted,
                fontSize = HomeLayout.CARD_SCORE_SP.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}''',
)

for leftover in ("CARD_LOGO_OFFSET_DP", "CARD_NAMES_TO_SCORE_DP", "GAP_WEATHER_TO_APPS", "GAP_APPS_TO_NEWS"):
    if leftover in text:
        raise SystemExit(f"leftover reference: {leftover}")

HOME.write_text(text, encoding="utf-8")

gradle = GRADLE.read_text(encoding="utf-8")
code_match = re.search(r"versionCode = (\d+)", gradle)
name_match = re.search(r'versionName = "([^"]+)"', gradle)
if not code_match or not name_match:
    raise SystemExit("version fields not found")
old_code = int(code_match.group(1))
old_name = name_match.group(1)
parts = old_name.split(".")
if len(parts) >= 2 and parts[0].isdigit() and parts[1].isdigit():
    new_name = f"{parts[0]}.{int(parts[1]) + 1}.0"
else:
    new_name = old_name + ".1"
new_code = old_code + 1
gradle = re.sub(r"versionCode = \d+", f"versionCode = {new_code}", gradle, count=1)
gradle = re.sub(r'versionName = "[^"]+"', f'versionName = "{new_name}"', gradle, count=1)
GRADLE.write_text(gradle, encoding="utf-8")
print(f"patched HomeScreen.kt; version {old_name} ({old_code}) -> {new_name} ({new_code})")
