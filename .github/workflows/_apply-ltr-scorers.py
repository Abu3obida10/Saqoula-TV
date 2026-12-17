#!/usr/bin/env python3
# 0.87.0 patch: LTR في باقي الشاشات + كارت هدافي الفريقين + تصحيح مواعيد مانشستر يونايتد
import json, re, pathlib, sys, datetime
from collections import Counter

ROOT = pathlib.Path('.').resolve()

base = ROOT / 'app/src/main/java/com/saqoula/tv/ui'

def patch(name, pairs):
    p = base / name
    text = p.read_text(encoding='utf-8')
    for old, new in pairs:
        count = text.count(old)
        if count != 1:
            print(f'!! {name}: expected 1 occurrence, got {count}: {old[:80]!r}')
            sys.exit(1)
        text = text.replace(old, new)
    p.write_text(text, encoding='utf-8')
    print('ok', name, len(text))

# ---------------- LtrText.kt: add ltrNumbersIn ----------------
patch('LtrText.kt', [
(
'''/** «الأربعاء 16 ديسمبر • 8:00 م» بتوقيت القاهرة. */''',
'''private val numericToken = Regex("\\\\d+(?:[.,:]\\\\d+)*(?:\\\\s*[-–×/]\\\\s*\\\\d+(?:[.,:]\\\\d+)*)?%?")

/**
 * يعزل كل جزء رقمي/وقت/نتيجة/نسبة/تردد جوه نص عربي من غير ما يقلب ترتيب الكلام:
 * «هدف! ⚽ هالاند (د 34) — 2 - 1» → الرقم والنتيجة معزولين LTR والعربي زي ما هو.
 */
internal fun ltrNumbersIn(raw: String): String {
    if (raw.isEmpty()) return raw
    return numericToken.replace(raw) { ltr(it.value) }
}

/** «الأربعاء 16 ديسمبر • 8:00 م» بتوقيت القاهرة. */'''
),
])

# ---------------- TvPlayerScreen.kt ----------------
patch('TvPlayerScreen.kt', [
('note = if (delta > 0L) "+$step ثانية" else "-$step ثانية"',
 'note = if (delta > 0L) ltr("+$step") + " ثانية" else ltr("-$step") + " ثانية"'),
('note = "نسبة العرض: ${PLAYER_ASPECTS[aspectIndex]}"',
 'note = "نسبة العرض: " + ltr(PLAYER_ASPECTS[aspectIndex])'),
('note = "المؤقت: $minutes دقيقة"',
 'note = "المؤقت: " + ltr(minutes.toString()) + " دقيقة"'),
('note = "التقديم بقى ±$seconds ثانية"',
 'note = "التقديم بقى " + ltr("±$seconds") + " ثانية"'),
('if (video.width > 0 && video.height > 0) "${video.width}×${video.height}" else null',
 'if (video.width > 0 && video.height > 0) ltr("${video.width}×${video.height}") else null'),
('parts.add("من البدء " + playerClock(System.currentTimeMillis() - openedAt))',
 'parts.add("من البدء " + ltr(playerClock(System.currentTimeMillis() - openedAt)))'),
('parts.add("المحاولة " + (sourceIndex + 1) + " من " + maxTries)',
 'parts.add("المحاولة " + ltr((sourceIndex + 1).toString()) + " من " + ltr(maxTries.toString()))'),
('parts.add("التقديم ±$seekStepSeconds ثانية")',
 'parts.add("التقديم " + ltr("±$seekStepSeconds") + " ثانية")'),
('if (sleepEndsAt > 0L) parts.add("المؤقت ${playerClock(sleepRemainingMs)}")',
 'if (sleepEndsAt > 0L) parts.add("المؤقت " + ltr(playerClock(sleepRemainingMs)))'),
('errorText = "القناة دي مش شغالة في قوايمك (جربت " + tried.size + " مصدر)"',
 'errorText = "القناة دي مش شغالة في قوايمك (جربت " + ltr(tried.size.toString()) + " مصدر)"'),
('text = "${playerClock(positionMs)} / ${playerClock(durationMs)}",',
 'text = ltr("${playerClock(positionMs)} / ${playerClock(durationMs)}"),'),
('text = "⏱ " + playerClock(sleepRemainingMs),',
 'text = "⏱ " + ltr(playerClock(sleepRemainingMs)),'),
('label = "−${seekStepSeconds}ث",',
 'label = ltr("−${seekStepSeconds}ث"),'),
('label = "+${seekStepSeconds}ث",',
 'label = ltr("+${seekStepSeconds}ث"),'),
('label = if (sleepEndsAt > 0L) "المؤقت " + playerClock(sleepRemainingMs) else "المؤقت",',
 'label = if (sleepEndsAt > 0L) "المؤقت " + ltr(playerClock(sleepRemainingMs)) else "المؤقت",'),
('label = "نسبة العرض: ${PLAYER_ASPECTS[aspectIndex]}",',
 'label = "نسبة العرض: " + ltr(PLAYER_ASPECTS[aspectIndex]),'),
('options = PLAYER_SLEEP_MINUTES.map { "$it دقيقة" } + "إيقاف المؤقت",',
 'options = PLAYER_SLEEP_MINUTES.map { ltr(it.toString()) + " دقيقة" } + "إيقاف المؤقت",'),
('options = PLAYER_SEEK_STEPS.map { "±$it ثانية" },',
 'options = PLAYER_SEEK_STEPS.map { ltr("±$it") + " ثانية" },'),
('title = "تكمل من " + playerClock(resumeAskMs) + "؟",',
 'title = "تكمل من " + ltr(playerClock(resumeAskMs)) + "؟",'),
('note = if (index == 0) "بنكمّل من " + playerClock(target) else "من الأول"',
 'note = if (index == 0) "بنكمّل من " + ltr(playerClock(target)) else "من الأول"'),
('embeddedLabel = if (textOptions.isEmpty()) null else "مسارات القناة • " + textOptions.size,',
 'embeddedLabel = if (textOptions.isEmpty()) null else "مسارات القناة • " + ltr(textOptions.size.toString()),'),
])

# ---------------- GoalClipPlayer.kt ----------------
patch('GoalClipPlayer.kt', [
('text = current.titleLine(),',
 'text = ltrNumbersIn(current.titleLine()),'),
('text = clip.minute?.let { "د $it" } ?: "",',
 'text = clip.minute?.let { ltr("د $it") } ?: "",'),
('text = clip.titleLine().removePrefix("هدف: "),',
 'text = ltrNumbersIn(clip.titleLine().removePrefix("هدف: ")),'),
])

# ---------------- StandingsScreen.kt ----------------
patch('StandingsScreen.kt', [
('table != null && table.season != null -> "${table.title} • موسم ${table.season}"',
 'table != null && table.season != null -> "${table.title} • موسم ${ltr(table.season.toString())}"'),
('restCount != null -> "$REST_LABEL • $restCount بطولة"',
 'restCount != null -> "$REST_LABEL • ${ltr(restCount.toString())} بطولة"'),
('text = "${table.rows.size} فريق",',
 'text = "${ltr(table.rows.size.toString())} فريق",'),
('''    Text(
        text = text.orEmpty(),
        color = color,
        fontSize = NumberSize,''',
 '''    Text(
        text = text?.let { ltr(it) }.orEmpty(),
        color = color,
        fontSize = NumberSize,'''),
('''    value == null -> null
    value > 0 -> "\\u2066+$value\\u2069"
    value < 0 -> "\\u2066$value\\u2069"
    else -> "0"''',
 '''    value == null -> null
    value > 0 -> ltr("+$value")
    value < 0 -> ltr("$value")
    else -> ltr("0")'''),
])

# ---------------- TopScorersScreen.kt ----------------
patch('TopScorersScreen.kt', [
('"${competition.nameAr} • $players لاعب"',
 '"${competition.nameAr} • ${ltr(players.toString())} لاعب"'),
('''        Text(
            text = "${index + 1}",
            color = if (leader) Gold else SoftWhite,''',
 '''        Text(
            text = ltr("${index + 1}"),
            color = if (leader) Gold else SoftWhite,'''),
('return "\\u2066$raw\\u2069" to 10.sp',
 'return ltr(raw) to 10.sp'),
('''    Text(
        text = text.orEmpty(),
        color = color,
        fontSize = ColumnSize,''',
 '''    Text(
        text = text?.let { ltr(it) }.orEmpty(),
        color = color,
        fontSize = ColumnSize,'''),
('text = "${player.goals ?: 0} هدف • ${player.penaltyGoals ?: 0} من ضربات الجزاء",',
 'text = "${ltr((player.goals ?: 0).toString())} هدف • ${ltr((player.penaltyGoals ?: 0).toString())} من ضربات الجزاء",'),
])

# ---------------- GoalsAssistsScreen.kt ----------------
patch('GoalsAssistsScreen.kt', [
('Rating -> row.rating?.let { String.format(Locale.ROOT, "%.1f", it) }',
 'Rating -> row.rating?.let { String.format(Locale.US, "%.1f", it) }'),
('''        Text(
            text = "${index + 1}",
            color = if (leader) Gold else SoftWhite,
            fontSize = 11.sp,''',
 '''        Text(
            text = ltr("${index + 1}"),
            color = if (leader) Gold else SoftWhite,
            fontSize = 11.sp,'''),
('text = column.cell(row).orEmpty(),',
 'text = column.cell(row)?.let { ltr(it) }.orEmpty(),'),
])

# ---------------- DynamicIsland.kt ----------------
patch('DynamicIsland.kt', [
('val line = listOfNotNull(alert.title, alert.detail).joinToString(" · ")',
 'val line = ltrNumbersIn(listOfNotNull(alert.title, alert.detail).joinToString(" · "))'),
('''                Text(
                    text = score,
                    color = Gold,''',
 '''                Text(
                    text = ltr(score),
                    color = Gold,'''),
])

# ---------------- MatchChannelsScreen.kt ----------------
patch('MatchChannelsScreen.kt', [
('"$matchTitle • ${channels.size} قناة"',
 '"$matchTitle • ${ltr(channels.size.toString())} قناة"'),
])

# ---------------- ChannelsScreen.kt ----------------
patch('ChannelsScreen.kt', [
('''    val shown = String.format(Locale.US, "%,d", visible.size)
    val total = String.format(Locale.US, "%,d", all.size)
    val head = if (visible.size == all.size) total + " قناة" else shown + " من " + total + " قناة"
    return head + " • " + satellites + " قمر"''',
 '''    val shown = ltr(String.format(Locale.US, "%,d", visible.size))
    val total = ltr(String.format(Locale.US, "%,d", all.size))
    val head = if (visible.size == all.size) total + " قناة" else shown + " من " + total + " قناة"
    return head + " • " + ltr(satellites.toString()) + " قمر"'''),
('private fun countLabel(count: Int): String = "(" + count + ")"',
 'private fun countLabel(count: Int): String = ltr("(" + count + ")")'),
])
print('ALL OK')

p = ROOT / 'app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt'
text = p.read_text(encoding='utf-8')
pairs = [
('import com.saqoula.tv.data.PlatformCatalog',
 'import com.saqoula.tv.data.PlayerStatRow\nimport com.saqoula.tv.data.PlatformCatalog'),
('import com.saqoula.tv.data.SaqoulaSettings',
 'import com.saqoula.tv.data.SaqoulaSettings\nimport com.saqoula.tv.data.ScorerCompetition\nimport com.saqoula.tv.data.ScorerStats'),
('''    var extras by remember(fixture.gameId) { mutableStateOf(MatchPageExtras()) }
    LaunchedEffect(fixture.gameId) { extras = MatchExtrasSource.load(fixture.gameId) }
''',
 '''    var extras by remember(fixture.gameId) { mutableStateOf(MatchPageExtras()) }
    LaunchedEffect(fixture.gameId) { extras = MatchExtrasSource.load(fixture.gameId) }

    // 0.87.0: أول 3 هدافين لكل فريق من ملف هدافين البطولة (scorers_index → scorers_<id>.json).
    // لو البطولة مالّهاش ملف، الكارت بيختفي خالص.
    var teamScorers by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    LaunchedEffect(fixture.gameId, homeName, awayName) {
        teamScorers = emptyMap()
        val competitions = runCatching { ScorerStats.competitions(context) }.getOrNull().orEmpty()
        val competition = scorersCompetitionFor(fixture, competitions) ?: return@LaunchedEffect
        val table = runCatching { ScorerStats.load(context, competition) }.getOrNull()
            ?: return@LaunchedEffect
        val homeRows = topScorersFor(
            table.rows,
            listOfNotNull(cleanName(fixture.homeAr), cleanName(fixture.home), cleanName(homeName)),
        )
        val awayRows = topScorersFor(
            table.rows,
            listOfNotNull(cleanName(fixture.awayAr), cleanName(fixture.away), cleanName(awayName)),
        )
        if (homeRows.isNotEmpty() || awayRows.isNotEmpty()) {
            teamScorers = mapOf("home" to homeRows, "away" to awayRows)
        }
    }
'''),
('''        item(key = "reminder") { FixtureReminderCard(fixture, homeName, awayName) }
''',
 '''        item(key = "reminder") { FixtureReminderCard(fixture, homeName, awayName) }

        if (teamScorers.isNotEmpty()) {
            item(key = "teamScorers") {
                TeamScorersCard(
                    homeName = homeName,
                    awayName = awayName,
                    homeRows = teamScorers["home"].orEmpty(),
                    awayRows = teamScorers["away"].orEmpty(),
                )
            }
        }
'''),
('''private fun fixtureCompetitionOf(fixture: Fixture): String =
    cleanName(fixture.competitionAr) ?: cleanName(fixture.competition) ?: "بطولة"''',
 '''private fun fixtureCompetitionOf(fixture: Fixture): String =
    cleanName(fixture.competitionAr) ?: cleanName(fixture.competition) ?: "بطولة"

// ------------------------------------------------------------------
// كارت هدافي الفريقين
// ------------------------------------------------------------------

@Composable
private fun TeamScorersCard(
    homeName: String,
    awayName: String,
    homeRows: List<PlayerStatRow>,
    awayRows: List<PlayerStatRow>,
) {
    DetailSection(title = "هدافين الفريقين") {
        if (homeRows.isNotEmpty() && awayRows.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                TeamScorersColumn(
                    teamName = homeName,
                    rows = homeRows,
                    modifier = Modifier.weight(1f),
                )
                TeamScorersColumn(
                    teamName = awayName,
                    rows = awayRows,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            TeamScorersColumn(
                teamName = if (homeRows.isNotEmpty()) homeName else awayName,
                rows = if (homeRows.isNotEmpty()) homeRows else awayRows,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun TeamScorersColumn(
    teamName: String,
    rows: List<PlayerStatRow>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = teamName,
            color = Muted,
            fontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                RemoteImage(
                    url = row.image,
                    size = 24.dp,
                    letter = row.name.take(1),
                )
                Text(
                    text = row.name,
                    color = SoftWhite,
                    fontSize = MetaSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                row.goals?.let { goals ->
                    Text(
                        text = ltr("$goals") + " هدف",
                        color = Gold,
                        fontSize = MetaSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** بطولة الهدافين المطابقة: العربي (competitionAr) الأول، وبعده الإنجليزي. */
private fun scorersCompetitionFor(
    fixture: Fixture,
    competitions: List<ScorerCompetition>,
): ScorerCompetition? {
    if (competitions.isEmpty()) return null
    val arabic = cleanName(fixture.competitionAr)?.substringBefore(" - ")?.trim()
    if (!arabic.isNullOrBlank()) {
        competitions.firstOrNull { it.nameAr.trim() == arabic }?.let { return it }
    }
    val english = cleanName(fixture.competition)?.substringBefore(" - ")?.trim()
    if (!english.isNullOrBlank()) {
        competitions.firstOrNull { it.name.trim().equals(english, ignoreCase = true) }?.let { return it }
    }
    return null
}

/** أول 3 هدافين لفريق واحد (بعدد الأهداف) من صفوف جدول الهدافين. */
private fun topScorersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys }
        .sortedByDescending { it.goals ?: 0 }
        .take(3)
}

private fun teamKey(raw: String?): String {
    val text = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (text.isEmpty()) return ""
    return text
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .replace(Regex("\\\\s+"), " ")
}'''),
]
for old, new in pairs:
    c = text.count(old)
    if c != 1:
        print('!! expected 1 got', c, old[:70]); sys.exit(1)
    text = text.replace(old, new)
p.write_text(text, encoding='utf-8')
print('ok FixtureDetailsScreen.kt', len(text))


# ---------------- scripts/collect_matches.py: chunk 2 instead of 5 ----------------
cm = ROOT / 'scripts/collect_matches.py'
t = cm.read_text(encoding='utf-8')
old = 'def scores_around(today: dt.date, days_ahead: int = 14, chunk: int = 5) -> list[dict]:'
new = 'def scores_around(today: dt.date, days_ahead: int = 14, chunk: int = 2) -> list[dict]:'
assert t.count(old) == 1, 'scores_around signature not found'
t = t.replace(old, new)
old2 = '    """المصدر بيرجّع نافذة أيام محدودة، فبنجمعها على دفعات وبنشيل المكرر."""'
new2 = '    """المصدر بيرجّع نافذة أيام محدودة (حوالي 3 أيام)، فبنجمعها على دفعات 2 أيام وبنشيل المكرر.\n    دفعة 5 أيام كانت بترجّع أول 3 أيام بس، فمباريات اليوم الرابع والخامس (مثل أرسنال × مانشستر يونايتد 20 ديسمبر) كانت بتضيع."""'
if t.count(old2) == 1:
    t = t.replace(old2, new2)
cm.write_text(t, encoding='utf-8')
print('ok collect_matches.py')

# ---------------- data: fixtures.json + fixtures_upcoming.json + matches.json ----------------
FX_ADDS = [
    {
        "game_id": 4741950,
        "competition": "Premier League",
        "competition_ar": "الدوري الإنجليزي",
        "country_ar": "إنجلترا",
        "home": "Arsenal",
        "away": "Manchester United",
        "home_ar": "أرسنال",
        "away_ar": "مانشستر يونايتد",
        "kickoff": "2026-12-20T18:30:00+02:00",
        "status": "scheduled",
        "home_score": None,
        "away_score": None,
        "channel": None,
        "venue": "Emirates Stadium",
        "venue_ar": "ملعب الإمارات",
        "referee": "Jarred Gillett",
        "referee_ar": None,
        "lineups_available": True,
        "goals": [],
    },
    {
        "game_id": 4750748,
        "competition": "LaLiga",
        "competition_ar": "الدوري الإسباني",
        "country_ar": "إسبانيا",
        "home": "Deportivo A Coruña",
        "away": "Real Madrid",
        "home_ar": "ديبورتيفو لاكورونيا",
        "away_ar": "ريال مدريد",
        "kickoff": "2026-12-20T22:00:00+02:00",
        "status": "scheduled",
        "home_score": None,
        "away_score": None,
        "channel": None,
        "venue": "Estadio Abanca-Riazor",
        "venue_ar": "ملعب ريازور",
        "referee": None,
        "referee_ar": None,
        "lineups_available": True,
        "goals": [],
    },
    {
        "game_id": 4886720,
        "competition": "CAF Confederation Cup",
        "competition_ar": "كأس الكونفدرالية الأفريقية",
        "country_ar": "أفريقيا",
        "home": "Al Ahly SC",
        "away": "Raja Casablanca",
        "home_ar": "الأهلي",
        "away_ar": "الرجاء البيضاوي",
        "kickoff": "2026-12-20T18:00:00+02:00",
        "status": "scheduled",
        "home_score": None,
        "away_score": None,
        "channel": None,
        "venue": "Cairo International Stadium",
        "venue_ar": "استاد القاهرة الدولي",
        "referee": None,
        "referee_ar": None,
        "lineups_available": None,
        "goals": [],
    },
]
LOGO_ADD = {
    4741950: ("https://imagecache.365scores.com/image/upload/v8/Competitors/104",
              "https://imagecache.365scores.com/image/upload/v8/Competitors/105"),
    4750748: (None,
              "https://imagecache.365scores.com/image/upload/v8/Competitors/131"),
    4886720: ("https://imagecache.365scores.com/image/upload/v8/Competitors/8200", None),
}

def write_json(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding='utf-8')

fx_path = ROOT / 'docs/data/fixtures.json'
fx = json.loads(fx_path.read_text(encoding='utf-8'))
matches = fx.get('matches') or []
have = {m.get('game_id') for m in matches if isinstance(m, dict)}
for entry in FX_ADDS:
    if entry['game_id'] not in have:
        matches.append(dict(entry))
matches.sort(key=lambda m: (m.get('kickoff') or '', m.get('game_id') or 0))
fx['matches'] = matches
fx['count'] = len(matches)

up_path = ROOT / 'docs/data/fixtures_upcoming.json'
up = json.loads(up_path.read_text(encoding='utf-8'))
upm = up.get('matches') or []
have_up = {m.get('game_id') for m in upm if isinstance(m, dict)}
now = datetime.datetime.fromisoformat(up.get('updated_at') or fx.get('updated_at'))
if now.tzinfo is None:
    now = now.replace(tzinfo=datetime.timezone(datetime.timedelta(hours=2)))
for entry in FX_ADDS:
    if entry['game_id'] in have_up:
        continue
    kickoff = datetime.datetime.fromisoformat(entry['kickoff'])
    hlogo, alogo = LOGO_ADD.get(entry['game_id'], (None, None))
    upm.append({
        "game_id": entry['game_id'],
        "competition": entry['competition'],
        "competition_ar": entry['competition_ar'],
        "country_ar": entry['country_ar'],
        "home": entry['home'],
        "away": entry['away'],
        "home_ar": entry['home_ar'],
        "away_ar": entry['away_ar'],
        "home_logo": hlogo,
        "away_logo": alogo,
        "kickoff": entry['kickoff'],
        "status": "scheduled",
        "countdown_seconds": max(0, int((kickoff - now).total_seconds())),
        "channel": None,
        "channel_ar": None,
        "channel_en": None,
        "platform": None,
        "platform_ar": None,
        "commentator": None,
        "commentator_ar": None,
        "satellites": [],
        "channels": [],
        "venue": entry['venue'],
        "venue_ar": entry['venue_ar'],
        "referee": entry['referee'],
        "referee_ar": None,
        "lineups_available": entry['lineups_available'],
        "expected_lineups": None,
        "source": "365scores.com",
    })
upm.sort(key=lambda m: (m.get('kickoff') or '', m.get('game_id') or 0))
up['matches'] = upm
up['count'] = len(upm)
cnt = Counter((m.get('competition_ar') or m.get('competition') or 'غير معروف') for m in upm)
up['by_competition'] = [
    {"competition_ar": name, "count": count}
    for name, count in sorted(cnt.items(), key=lambda item: -item[1])
]
up['competitions'] = [item["competition_ar"] for item in up['by_competition']]
fx['upcoming_7d_count'] = len(upm)
fx['upcoming_7d_from'] = up.get('window_from')
fx['upcoming_7d_to'] = up.get('window_to')
write_json(fx_path, fx)
write_json(up_path, up)
print('ok fixtures.json / fixtures_upcoming.json', len(matches), len(upm))

# matches.json: المقبل التالي لمانشستر يونايتد هو أرسنال (20 ديسمبر 18:30 القاهرة) مش نوتنجهام فورست
mp = ROOT / 'docs/data/matches.json'
mj = json.loads(mp.read_text(encoding='utf-8'))
changed = False
for item in mj:
    if isinstance(item, dict) and item.get('club_id') == 'united':
        item.update({
            "home": "Arsenal",
            "away": "Manchester United",
            "kickoff": "2026-12-20T18:30:00+02:00",
            "status": "scheduled",
            "home_name_ar": "أرسنال",
            "away_name_ar": "مانشستر يونايتد",
            "venue": "Emirates Stadium",
            "venue_ar": "ملعب الإمارات",
            "referee": "Jarred Gillett",
            "lineups_available": True,
        })
        changed = True
if changed:
    write_json(mp, mj)
    print('ok matches.json united -> Arsenal 20 Dec 18:30')

# ---------------- app/build.gradle.kts: version bump above main ----------------
bp = ROOT / 'app/build.gradle.kts'
bt = bp.read_text(encoding='utf-8')
mcode = re.search(r'versionCode = (\d+)', bt)
mname = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', bt)
assert mcode and mname, 'version fields not found'
code = int(mcode.group(1)) + 1
cur = (int(mname.group(1)), int(mname.group(2)), int(mname.group(3)))
target = (0, 87, 0)
if cur >= target:
    target = (cur[0], cur[1], cur[2] + 1)
new_name = '%d.%d.%d' % target
bt = re.sub(r'versionCode = \d+', 'versionCode = %d' % code, bt, count=1)
bt = re.sub(r'versionName = "[^"]+"', 'versionName = "%s"' % new_name, bt, count=1)
bp.write_text(bt, encoding='utf-8')
print('ok build.gradle.kts', new_name, code)

# remove temporary workflow files (will be committed as deletions)
for rel in ('.github/workflows/_apply-ltr-scorers.py', '.github/workflows/_apply-ltr-scorers.yml'):
    p = ROOT / rel
    if p.exists():
        p.unlink()
print('DONE')
