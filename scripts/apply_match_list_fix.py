#!/usr/bin/env python3
"""apply_match_list_fix.py — تعديلات شاشة «كل المباريات» (0.90.35):
1) كارت المباراة في القايمة: اسم القناة + «شاهد» بس — القمر/التردد في شاشة قنوات المباراة.
2) الهدافين: 3 لاعيبة في سطر واحد بفواصل «·» والدقيقة قبل الاسم، AutoSize، و«+N» لو أكتر من 3.
3) أهداف المباراة المنتهية: fallback لـresults_details لو game_details وفيكستشر فاضيين.
4) رفع رقم النسخة فوق آخر رقم على main.
"""
from __future__ import annotations
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]


def replace_once(relpath: str, old: str, new: str) -> None:
    path = ROOT / relpath
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"ANCHOR FAIL ({count} matches) in {relpath}: {old[:80]!r}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"patched {relpath}")


REF = "app/src/main/java/com/saqoula/tv/ui/MatchRefCard.kt"

replace_once(
    REF,
    "import androidx.compose.foundation.layout.Arrangement\n"
    "import androidx.compose.foundation.layout.Column\n",
    "import androidx.compose.foundation.layout.Arrangement\n"
    "import androidx.compose.foundation.layout.BoxWithConstraints\n"
    "import androidx.compose.foundation.layout.Column\n",
)

replace_once(
    REF,
    "import androidx.compose.ui.text.font.FontWeight\n"
    "import androidx.compose.ui.text.style.TextAlign\n",
    "import androidx.compose.ui.text.TextStyle\n"
    "import androidx.compose.ui.text.font.FontWeight\n"
    "import androidx.compose.ui.text.rememberTextMeasurer\n"
    "import androidx.compose.ui.text.style.TextAlign\n"
    "import androidx.compose.ui.text.style.TextOverflow\n",
)

replace_once(
    REF,
    "import com.saqoula.tv.data.MatchGoal\n",
    "import com.saqoula.tv.data.MatchGoal\n"
    "import com.saqoula.tv.data.ResultDetails\n",
)

replace_once(
    REF,
    "            // 0.61.0: القناة + قمرها/ترددها + زر «شاهد» (عنصر فوكس مستقل).\n"
    "            ChannelCardWatch(\n"
    "                name = data.channel,\n"
    "                nameEn = data.channelEn,\n"
    "                satellite = data.satellite,\n"
    "            )\n",
    "            // 0.90.30: اسم القناة + زر «شاهد» بس — القمر/التردد في شاشة قنوات المباراة.\n"
    "            ChannelCardWatch(\n"
    "                name = data.channel,\n"
    "                nameEn = data.channelEn,\n"
    "                satellite = null,\n"
    "            )\n",
)

old_goal_line = '''/**
 * سطور أهداف فريق: صورة 14dp + الاسم + الدقيقة.
 * 0.61.2: هدفين في السطر بالظبط (مش السطر كله مكوّم) — والباقي سطر جديد.
 */
@Composable
private fun RefGoalLine(goals: List<RefGoalChip>, onStart: Boolean) {
    goals.chunked(2).forEach { line ->
        Row(
            modifier = Modifier.fillMaxWidth().height(RefGoalRowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
        ) {
            line.forEachIndexed { index, chip ->
                if (index > 0) {
                    Text(
                        text = "،",
                        color = Muted,
                        fontSize = RefGoalSize,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                RemoteImage(url = chip.image, size = RefGoalPhotoSize, letter = chip.name.take(1))
                val arabic = refArabicName(chip.name)
                Text(
                    text = " " + refGoalLabel(chip) + " ",
                    color = SoftWhite,
                    fontSize = if (arabic) RefGoalSize else RefGoalLatinSize,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

private fun refGoalLabel(chip: RefGoalChip): String =
    if (chip.minute != null) {
        refLtr(chip.name) + " (" + chip.minute + ")"
    } else {
        refLtr(chip.name)
    }
'''

new_goal_line = '''/**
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
            append("  \\u2066+").append(extra).append("\\u2069")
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
        Text(
            text = line,
            color = SoftWhite,
            fontSize = fitted,
            lineHeight = (fitted.value + 3).sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun refGoalLabel(chip: RefGoalChip): String {
    val name = refLtr(chip.name)
    val minute = chip.minute
    return if (minute != null) "\\u2066(" + minute + ")\\u2069 " + name else name
}
'''

replace_once(REF, old_goal_line, new_goal_line)

replace_once(
    REF,
    "@Composable\n"
    "internal fun refCardForFixture(fixture: Fixture, details: GameDetails?): RefCardData {\n",
    "@Composable\n"
    "internal fun refCardForFixture(\n"
    "    fixture: Fixture,\n"
    "    details: GameDetails?,\n"
    "    resultDetails: ResultDetails? = null,\n"
    "): RefCardData {\n",
)

replace_once(
    REF,
    "        homeGoals = refGoalsFromFixture(fixture, details, home = true),\n"
    "        awayGoals = refGoalsFromFixture(fixture, details, home = false),\n",
    "        homeGoals = refGoalsFromFixture(fixture, details, resultDetails, home = true),\n"
    "        awayGoals = refGoalsFromFixture(fixture, details, resultDetails, home = false),\n",
)

old_goals_fn = '''private fun refGoalsFromFixture(
    fixture: Fixture,
    details: GameDetails?,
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

    val names = if (home) fixture.scorersHome else fixture.scorersAway
    return names.map { it.trim() }
        .filter { it.isNotBlank() }
        .map { RefGoalChip(it, null, null) }
}
'''

new_goals_fn = '''private fun refGoalsFromFixture(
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
'''

replace_once(REF, old_goals_fn, new_goals_fn)

CHW = "app/src/main/java/com/saqoula/tv/ui/ChannelWatchRow.kt"

replace_once(
    CHW,
    "/**\n"
    " * نسخة كارت المباراة: سطر واحد صغير — القمر/التردد 9sp + اسم القناة + «شاهد».\n"
    " * زر «شاهد» هو عنصر الفوكس هنا (الكارت نفسه بيفتح التفاصيل).\n"
    " */\n",
    "/**\n"
    " * نسخة كارت المباراة: اسم القناة + «شاهد» بس — القمر/التردد في شاشة قنوات المباراة (0.90.30).\n"
    " * زر «شاهد» هو عنصر الفوكس هنا (الكارت نفسه بيفتح التفاصيل).\n"
    " */\n",
)

replace_once(
    CHW,
    "        ) {\n"
    "            if (!satellite.isNullOrBlank()) {\n"
    "                Text(\n"
    "                    text = satellite,\n"
    "                    color = Muted.copy(alpha = 0.9f),\n"
    "                    fontSize = 9.sp,\n"
    "                    lineHeight = 10.sp,\n"
    "                    maxLines = 1,\n"
    "                    softWrap = false,\n"
    "                    overflow = TextOverflow.Ellipsis,\n"
    "                    modifier = Modifier.widthIn(max = 150.dp),\n"
    "                )\n"
    "            }\n"
    "            Text(\n"
    "                text = refLtr(label),\n"
    "                color = Color(0xFFD9A54A),\n",
    "        ) {\n"
    "            Text(\n"
    "                text = refLtr(label),\n"
    "                color = Color(0xFFD9A54A),\n",
)

RD = "app/src/main/java/com/saqoula/tv/data/ResultsDetails.kt"

old_load = '''    suspend fun load(gameId: String, force: Boolean = false): ResultDetails? {
        val id = gameId.trim()
        if (id.isEmpty()) return null
        val now = System.currentTimeMillis()
        val current = held
        if (!force && current != null && now - heldAt < TTL_MS) return current[id]

        val body = readText(LINK)
        if (body != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(body) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                keep(parsed, now)
                return parsed[id]
            }
        }

        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) }
        if (saved != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(saved) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                keep(parsed, now)
                return parsed[id]
            }
        }
        return current?.get(id)
    }
'''

new_load = '''    suspend fun load(gameId: String, force: Boolean = false): ResultDetails? {
        val id = gameId.trim()
        if (id.isEmpty()) return null
        return loadAll(force)?.get(id)
    }

    /** 0.90.30: كل تفاصيل النتائج مرة واحدة — شاشة «كل المباريات» بتستخدمها كاحتياطي للأهداف. */
    suspend fun loadAll(force: Boolean = false): Map<String, ResultDetails>? {
        val now = System.currentTimeMillis()
        val current = held
        if (!force && current != null && now - heldAt < TTL_MS) return current

        val body = readText(LINK)
        if (body != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(body) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                keep(parsed, now)
                return parsed
            }
        }

        val saved = withContext(Dispatchers.IO) { DataCache.read(FILE) }
        if (saved != null) {
            val parsed = runCatching { ResultsDetailsRepository.parse(saved) }.getOrNull()
            if (!parsed.isNullOrEmpty()) {
                keep(parsed, now)
                return parsed
            }
        }
        return current
    }
'''

replace_once(RD, old_load, new_load)

MS = "app/src/main/java/com/saqoula/tv/ui/MatchesScreen.kt"

replace_once(
    MS,
    "import com.saqoula.tv.data.GameDetails\n"
    "import com.saqoula.tv.data.GameDetailsSource\n",
    "import com.saqoula.tv.data.GameDetails\n"
    "import com.saqoula.tv.data.GameDetailsSource\n"
    "import com.saqoula.tv.data.ResultDetails\n"
    "import com.saqoula.tv.data.ResultsDetailsSource\n",
)

replace_once(
    MS,
    "    var details by remember { mutableStateOf<Map<String, GameDetails>>(emptyMap()) }\n",
    "    var details by remember { mutableStateOf<Map<String, GameDetails>>(emptyMap()) }\n"
    "    var resultDetails by remember { mutableStateOf<Map<String, ResultDetails>>(emptyMap()) }\n",
)

replace_once(
    MS,
    "    LaunchedEffect(Unit) {\n"
    "        val loaded = GameDetailsSource.load()\n"
    "        if (!loaded.isNullOrEmpty()) details = loaded\n"
    "    }\n",
    "    LaunchedEffect(attempt) {\n"
    "        val loaded = GameDetailsSource.load()\n"
    "        if (!loaded.isNullOrEmpty()) details = loaded\n"
    "        val loadedResults = ResultsDetailsSource.loadAll()\n"
    "        if (!loadedResults.isNullOrEmpty()) resultDetails = loadedResults\n"
    "    }\n",
)

replace_once(
    MS,
    "                                        details = fixture.gameId?.let { details[it] },\n"
    "                                        meta = \"\",\n",
    "                                        details = fixture.gameId?.let { details[it] },\n"
    "                                        resultDetails = fixture.gameId?.let { resultDetails[it] },\n"
    "                                        meta = \"\",\n",
)

replace_once(
    MS,
    "private fun FixtureRow(\n"
    "    fixture: Fixture,\n"
    "    zone: ZoneId,\n"
    "    today: LocalDate,\n"
    "    details: GameDetails?,\n"
    "    meta: String,\n",
    "private fun FixtureRow(\n"
    "    fixture: Fixture,\n"
    "    zone: ZoneId,\n"
    "    today: LocalDate,\n"
    "    details: GameDetails?,\n"
    "    resultDetails: ResultDetails? = null,\n"
    "    meta: String,\n",
)

replace_once(
    MS,
    "                data = withArabicGoals(\n"
    "                    refCardForFixture(fixture, details).let { card ->\n",
    "                data = withArabicGoals(\n"
    "                    refCardForFixture(fixture, details, resultDetails).let { card ->\n",
)

gradle = ROOT / "app/build.gradle.kts"
text = gradle.read_text(encoding="utf-8")
m = re.search(r"versionCode\s*=\s*(\d+)", text)
if not m:
    raise SystemExit("versionCode not found")
old_code = int(m.group(1))
new_code = old_code + 1
text = text[: m.start(1)] + str(new_code) + text[m.end(1):]
nv = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', text)
if not nv:
    raise SystemExit("versionName not found")
old_name = f"{nv.group(1)}.{nv.group(2)}.{nv.group(3)}"
new_name = f"{nv.group(1)}.{nv.group(2)}.{int(nv.group(3)) + 1}"
text = text[: nv.start(0)] + f'versionName = "{new_name}"' + text[nv.end(0):]
gradle.write_text(text, encoding="utf-8")
print(f"version {old_name} ({old_code}) -> {new_name} ({new_code})")
print("ALL PATCHES APPLIED")
