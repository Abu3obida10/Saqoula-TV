#!/usr/bin/env python3
"""0.90.20: تطبيق إصلاحات التشكيلات والمنتهية والأهداف على ملفات التطبيق."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent
JAVA = ROOT / "app/src/main/java/com/saqoula/tv"


def patch(rel, pairs):
    path = ROOT / rel
    s = path.read_text(encoding="utf-8")
    for i, (old, new) in enumerate(pairs):
        if old not in s:
            raise SystemExit(f"MISSING in {rel} #{i}: {old[:80]!r}")
        s = s.replace(old, new, 1)
    path.write_text(s, encoding="utf-8")
    print("patched", rel, len(s))


# ---------------------------------------------------------------- GameDetails.kt
gd = str(JAVA / "data/GameDetails.kt")
patch(gd, [
(
'''/** لاعب واحد في التشكيل. */
data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
    val image: String? = null,
) {
    val displayName: String
        get() = cleanName(nameAr) ?: cleanName(name) ?: ""
}''',
'''/** لاعب واحد في التشكيل. */
data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
    val image: String? = null,
    /** دور اللاعب في الخطة من المصدر: «Left Back» · «Centre Back» · «Right Forward» … */
    val role: String? = null,
    /** خط اللاعب في الخطة (1 حارس، 2 دفاع، 3/4 وسط/هجوم …) لو المصدر بعته. */
    val line: Int? = null,
    /** الإحداثي الأفقي على الملعب 0..100 (يسار ← يمين) لو المصدر بعته. */
    val fieldX: Float? = null,
    /** العمق على الملعب 0..100 (0 مرمى الفريق ← 100 مرمى الخصم) لو المصدر بعته. */
    val fieldY: Float? = null,
) {
    val displayName: String
        get() = cleanName(nameAr) ?: cleanName(name) ?: ""
}'''
),
(
'''            players += LineupPlayer(
                name = cleanName(item.optString("name")),
                nameAr = cleanName(item.optString("name_ar")),
                number = readInt(item, "number"),
                position = cleanName(item.optString("position")),
                rating = readDouble(item, "rating"),
                image = cleanName(item.optString("image"))
                    ?: cleanName(item.optString("photo"))
                    ?: cleanName(item.optString("photo_url")),
            )''',
'''            val yard = item.optJSONObject("yard_formation")
            val fieldPosition = item.opt("field_position")
            var fieldX: Float? = null
            var fieldY: Float? = null
            val line = readInt(item, "line") ?: yard?.let { readInt(it, "line") }
            when (fieldPosition) {
                is JSONObject -> {
                    fieldX = optFloat(fieldPosition, "x")
                    fieldY = optFloat(fieldPosition, "y")
                }
                is Number -> fieldX = fieldPosition.toFloat()
                is String -> fieldPosition.trim().toFloatOrNull()?.let { fieldX = it }
            }
            if (fieldX == null) fieldX = yard?.let { optFloat(it, "field_position") }
            if (fieldX == null) fieldX = yard?.let { optFloat(it, "fieldSide") }
            if (fieldY == null) fieldY = yard?.let { optFloat(it, "fieldLine") }
            players += LineupPlayer(
                name = cleanName(item.optString("name")),
                nameAr = cleanName(item.optString("name_ar")),
                number = readInt(item, "number"),
                position = cleanName(item.optString("position")),
                rating = readDouble(item, "rating"),
                image = cleanName(item.optString("image"))
                    ?: cleanName(item.optString("photo"))
                    ?: cleanName(item.optString("photo_url")),
                role = cleanName(item.optString("role"))
                    ?: cleanName(item.optString("formation_role")),
                line = line,
                fieldX = fieldX,
                fieldY = fieldY,
            )'''
),
(
'''    private fun readDouble(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value
    }
}''',
'''    private fun readDouble(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value
    }

    private fun optFloat(item: JSONObject, key: String): Float? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else value.toFloat()
    }
}'''
),
])

# ---------------------------------------------------------------- ResultsDetails.kt
rd = str(JAVA / "data/ResultsDetails.kt")
patch(rd, [
(
'''data class ResultEvent(
    val minute: Int?,
    val addedTime: Int,
    val side: String,
    val type: String,
    val player: String?,
    val playerAr: String?,
    val related: List<String>,
) {''',
'''data class ResultEvent(
    val minute: Int?,
    val addedTime: Int,
    val side: String,
    val type: String,
    val player: String?,
    val playerAr: String?,
    val related: List<String>,
    val penalty: Boolean = false,
) {'''
),
(
'''    val isGoal: Boolean get() = type == "goal" || type == "own_goal"
    val isOwnGoal: Boolean get() = type == "own_goal"''',
'''    val isGoal: Boolean get() = type == "goal" || type == "penalty" || type == "own_goal"
    val isOwnGoal: Boolean get() = type == "own_goal"
    val isPenaltyGoal: Boolean get() = type == "penalty" || penalty'''
),
(
'''    val kindLabel: String
        get() = when {
            isOwnGoal -> "هدف عكسي"
            isGoal -> "هدف"''',
'''    val kindLabel: String
        get() = when {
            isOwnGoal -> "هدف عكسي"
            isGoal && isPenaltyGoal -> "هدف من ضربة جزاء"
            isGoal -> "هدف"'''
),
(
'''    val attendance: Int?,
    val events: List<ResultEvent>,
) {''',
'''    val attendance: Int?,
    val events: List<ResultEvent>,
    /** 0.90.20: إحصائيات المباراة المنتهية (استحواذ/تسديدات/…) من نفس الملف. */
    val stats: List<GameStatLine> = emptyList(),
) {'''
),
(
'''object ResultsDetailsRepository {

    fun parse(text: String): Map<String, ResultDetails> {''',
'''object ResultsDetailsRepository {

    private val statOrder: List<Pair<String, String>> = listOf(
        "possession" to "الاستحواذ",
        "shots" to "التسديدات",
        "shots_on_target" to "على المرمى",
        "corners" to "الركنيات",
        "fouls" to "الأخطاء",
        "offsides" to "التسلل",
        "yellow_cards" to "بطاقات صفراء",
        "red_cards" to "بطاقات حمراء",
        "expected_goals" to "الأهداف المتوقعة",
        "big_chances_created" to "الفرص الكبيرة",
        "passes_completed" to "التمريرات",
    )

    fun parse(text: String): Map<String, ResultDetails> {'''
),
(
'''                attendance = readInt(item, "attendance"),
                events = readEvents(item.optJSONArray("events")),
            )''',
'''                attendance = readInt(item, "attendance"),
                events = readEvents(item.optJSONArray("events")),
                stats = readStats(item.optJSONObject("statistics")),
            )'''
),
(
'''            events += ResultEvent(
                minute = readInt(item, "minute"),
                addedTime = readInt(item, "added_time") ?: 0,
                side = cleanName(item.optString("side")) ?: "home",
                type = type,
                player = cleanName(item.optString("player")),
                playerAr = cleanName(item.optString("player_ar")),
                related = related,
            )''',
'''            val detail = cleanName(item.optString("detail"))
            events += ResultEvent(
                minute = readInt(item, "minute"),
                addedTime = readInt(item, "added_time") ?: 0,
                side = cleanName(item.optString("side")) ?: "home",
                type = type,
                player = cleanName(item.optString("player")),
                playerAr = cleanName(item.optString("player_ar")),
                related = related,
                penalty = detail?.contains("penalty", ignoreCase = true) == true,
            )'''
),
(
'''    private fun readInt(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optInt(key, Int.MIN_VALUE)
        return if (value == Int.MIN_VALUE) null else value
    }
}''',
'''    private fun readStats(raw: JSONObject?): List<GameStatLine> {
        if (raw == null) return emptyList()
        val home = raw.optJSONObject("home") ?: return emptyList()
        val away = raw.optJSONObject("away") ?: return emptyList()
        val rows = mutableListOf<GameStatLine>()
        statOrder.forEach { (key, label) ->
            val homeValue = numberOf(home, key)
            val awayValue = numberOf(away, key)
            if (homeValue == null && awayValue == null) return@forEach
            rows += GameStatLine(label = label, home = homeValue, away = awayValue)
        }
        return rows
    }

    private fun numberOf(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optDouble(key, Double.NaN)
        return if (value.isNaN()) null else Math.round(value).toInt()
    }

    private fun readInt(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        val value = item.optInt(key, Int.MIN_VALUE)
        return if (value == Int.MIN_VALUE) null else value
    }
}'''
),
])

# ---------------------------------------------------------------- MatchEvents.kt
me = str(JAVA / "data/MatchEvents.kt")
patch(me, [
(
'''    val homeScore: Int?,
    val awayScore: Int?,
    val events: List<MatchEvent>,
) {''',
'''    val homeScore: Int?,
    val awayScore: Int?,
    val events: List<MatchEvent>,
    /** 0.90.20: التشكيلة الأساسية والبدلاء من نفس رد المصدر (Away/Home formation). */
    val lineup: GameLineup? = null,
) {'''
),
(
'''    private const val TYPE_SUBSTITUTION = 1000

    fun parse(text: String, requestedGameId: String? = null): MatchEventsFeed? {''',
'''    private const val TYPE_SUBSTITUTION = 1000

    private const val STATUS_STARTING = 1
    private const val STATUS_SUBSTITUTE = 2

    fun parse(text: String, requestedGameId: String? = null): MatchEventsFeed? {'''
),
(
'''        val names = memberNames(game.optJSONArray("members"))
        val events = mutableListOf<MatchEvent>()''',
'''        val memberTable = memberTable(game.optJSONArray("members"))
        val names = memberTable.mapValues { it.value.first }
        val events = mutableListOf<MatchEvent>()'''
),
(
'''            awayScore = scoreOf(away),
            events = events.sortedBy { it.order },
        )''',
'''            awayScore = scoreOf(away),
            events = events.sortedBy { it.order },
            lineup = readLineup(home, away, memberTable),
        )'''
),
(
'''    private fun memberNames(members: JSONArray?): Map<Long, String> {
        if (members == null) return emptyMap()
        val names = HashMap<Long, String>(members.length())
        for (index in 0 until members.length()) {
            val member = members.optJSONObject(index) ?: continue
            val id = member.optLong("id", -1L)
            if (id <= 0L) continue
            val name = member.optString("name").trim()
                .ifBlank { member.optString("shortName").trim() }
            if (name.isNotBlank()) names[id] = name
        }
        return names
    }''',
'''    /** id اللاعب → (الاسم، رقم القميص). */
    private fun memberTable(members: JSONArray?): Map<Long, Pair<String, Int?>> {
        if (members == null) return emptyMap()
        val table = HashMap<Long, Pair<String, Int?>>(members.length())
        for (index in 0 until members.length()) {
            val member = members.optJSONObject(index) ?: continue
            val id = member.optLong("id", -1L)
            if (id <= 0L) continue
            val name = member.optString("name").trim()
                .ifBlank { member.optString("shortName").trim() }
            val number = member.optInt("jerseyNumber", -1).takeIf { it > 0 }
            if (name.isNotBlank()) table[id] = name to number
        }
        return table
    }

    private fun readLineup(
        home: JSONObject,
        away: JSONObject,
        members: Map<Long, Pair<String, Int?>>,
    ): GameLineup? {
        val homeBlock = readSide(home.optJSONObject("lineups"), members)
        val awayBlock = readSide(away.optJSONObject("lineups"), members)
        val homeStarters = homeBlock?.first.orEmpty()
        val awayStarters = awayBlock?.first.orEmpty()
        if (homeStarters.isEmpty() && awayStarters.isEmpty()) return null
        val homeFormation = homeBlock?.third
        val awayFormation = awayBlock?.third
        return GameLineup(
            formation = homeFormation ?: awayFormation,
            home = homeStarters,
            away = awayStarters,
            homeBench = homeBlock?.second.orEmpty(),
            awayBench = awayBlock?.second.orEmpty(),
            homeFormation = homeFormation,
            awayFormation = awayFormation,
        )
    }

    /** (الأساسيين، البدلاء، الخطة) لفريق واحد من كتلة lineups. */
    private fun readSide(
        lineups: JSONObject?,
        members: Map<Long, Pair<String, Int?>>,
    ): Triple<List<LineupPlayer>, List<LineupPlayer>, String?>? {
        if (lineups == null) return null
        val formation = lineups.optString("formation").trim().ifBlank { null }
        val starters = mutableListOf<LineupPlayer>()
        val bench = mutableListOf<LineupPlayer>()
        val array = lineups.optJSONArray("members") ?: return Triple(emptyList(), emptyList(), formation)
        for (index in 0 until array.length()) {
            val member = array.optJSONObject(index) ?: continue
            val status = member.optInt("status", 0)
            if (status != STATUS_STARTING && status != STATUS_SUBSTITUTE) continue
            val id = member.optLong("id", -1L)
            val info = members[id]
            val rawName = info?.first
                ?: member.optString("name").trim().ifBlank { null }
                ?: continue
            val position = member.optJSONObject("position")?.optString("shortName")?.trim()
                ?.ifBlank { null }
            val role = member.optJSONObject("formation")?.optString("shortName")?.trim()
                ?.ifBlank { null }
            val yard = member.optJSONObject("yardFormation")
            val line = yard?.optInt("line", -1)?.takeIf { it > 0 }
            val fieldPosition = yard?.optInt("fieldPosition", -1)?.takeIf { it > 0 }
            val fieldSide = yard?.optInt("fieldSide", -1)?.takeIf { it >= 0 }?.toFloat()
            val fieldLine = yard?.optInt("fieldLine", -1)?.takeIf { it >= 0 }?.toFloat()
            val ranking = member.optDouble("ranking", -1.0).takeIf { it > 0.0 }
            val player = LineupPlayer(
                name = rawName,
                nameAr = if (hasArabicLetters(rawName)) rawName else null,
                number = info?.second,
                position = position,
                rating = ranking,
                image = null,
                role = role,
                line = line,
                fieldX = fieldSide ?: fieldPosition?.toFloat(),
                fieldY = fieldLine,
            )
            if (status == STATUS_STARTING) starters += player else bench += player
        }
        return Triple(starters, bench, formation)
    }'''
),
])

# ---------------------------------------------------------------- GoalClips.kt
gc = str(JAVA / "data/GoalClips.kt")
patch(gc, [
(
'''    val gameId: String? = null,
    val matchId: String? = null,
    /** طرفي المباراة زي ما القناة كتبتهم — أساس الربط الصح. */''',
'''    val gameId: String? = null,
    val matchId: String? = null,
    /** 0.90.20: match_key من ملف الأهداف (365-<gameId> أو tg-…). */
    val matchKey: String? = null,
    /** طرفي المباراة زي ما القناة كتبتهم — أساس الربط الصح. */'''
),
(
'''        val rawId = textOf(item, "id", "clip_id")
        val id = rawId ?: "clip-$index-" + normalizeArabic(playerAr ?: playerEn).replace(' ', '-')
        return GoalClip(
            id = id,
            gameId = textOf(item, "game_id", "gameId"),
            matchId = textOf(item, "match_id", "matchId"),''',
'''        val rawId = textOf(item, "id", "clip_id")
        val id = rawId ?: "clip-$index-" + normalizeArabic(playerAr ?: playerEn).replace(' ', '-')
        val matchId = textOf(item, "match_id", "matchId")
        val rawMatchKey = textOf(item, "match_key", "matchKey")
        val gameId = textOf(item, "game_id", "gameId")
            ?: rawMatchKey?.removePrefix("365-")?.takeIf { key -> key.isNotEmpty() && key.all { it.isDigit() } }
            ?: matchId?.takeIf { key -> key.isNotEmpty() && key.all { it.isDigit() } }
        return GoalClip(
            id = id,
            gameId = gameId,
            matchId = matchId,
            matchKey = rawMatchKey,'''
),
(
'''        val id = gameId?.trim().orEmpty()
        if (id.isNotEmpty()) {
            val byId = clips.filter { it.gameId == id || it.matchId == id }
            if (byId.isNotEmpty()) return sortAndDedupe(byId)
        }''',
'''        val id = gameId?.trim().orEmpty()
        if (id.isNotEmpty()) {
            val prefixed = "365-$id"
            val byId = clips.filter { clip ->
                clip.gameId == id || clip.matchId == id ||
                    clip.matchKey == id || clip.matchKey == prefixed ||
                    clip.matchId == prefixed
            }
            if (byId.isNotEmpty()) return sortAndDedupe(byId)
        }'''
),
(
'''        val byName = pool
            .map { clip -> clip to playerSimilarity(clip, playerName) }
            .filter { (_, score) -> score >= PLAYER_MATCH }
            .maxByOrNull { (_, score) -> score }
        if (byName != null) return byName.first
        return pool.singleOrNull()
    }''',
'''        val byName = pool
            .map { clip -> clip to playerSimilarity(clip, playerName) }
            .filter { (_, score) -> score >= PLAYER_MATCH }
            .maxByOrNull { (_, score) -> score }
        if (byName != null) return byName.first
        // 0.90.20: الأسماء في التايملاين إنجليزي والأهداف من تيليجرام عربي —
        // لو فيه هدف واحد بس في نفس الدقيقة لنفس الفريق نربطه حتى لو الاسمين بلغتين.
        val exactMinute = if (minute != null) pool.filter { it.minute == minute } else emptyList()
        if (exactMinute.size == 1) return exactMinute.first()
        if (pool.size == 1) return pool.first()
        val nearName = pool
            .map { clip -> clip to playerSimilarity(clip, playerName) }
            .filter { (_, score) -> score >= 0.55 }
            .maxByOrNull { (_, score) -> score }
        return nearName?.first
    }'''
),
])

# ---------------------------------------------------------------- PitchLineup.kt
pl = str(JAVA / "ui/PitchLineup.kt")
patch(pl, [
(
'''import com.saqoula.tv.data.LineupPlayer
import com.saqoula.tv.ui.theme.CardNavy''',
'''import com.saqoula.tv.data.LineupPlayer
import com.saqoula.tv.data.normalizeArabic
import com.saqoula.tv.ui.theme.CardNavy'''
),
(
'''private val PitchHeight = 356.dp
private val PlayerCircle = 40.dp

@Composable
fun LineupPitchCard(
    lineup: GameLineup,
    homeName: String,
    awayName: String,
    modifier: Modifier = Modifier,
) {''',
'''private val PitchHeight = 356.dp
private val PlayerCircle = 40.dp

/** علامات لاعب واحد: عدد أهدافه وعدد الأسيستات من أحداث المباراة. */
data class LineupMark(
    val goals: Int = 0,
    val assists: Int = 0,
)

@Composable
fun LineupPitchCard(
    lineup: GameLineup,
    homeName: String,
    awayName: String,
    homeMarks: Map<String, LineupMark> = emptyMap(),
    awayMarks: Map<String, LineupMark> = emptyMap(),
    modifier: Modifier = Modifier,
) {'''
),
(
'''            PitchTeamBlock(
                teamName = homeName,
                players = lineup.home,
                formation = lineup.homeFormation ?: lineup.formation,
                bench = lineup.homeBench,
                accent = Gold,
                attackUp = true,
            )''',
'''            PitchTeamBlock(
                teamName = homeName,
                players = lineup.home,
                formation = lineup.homeFormation ?: lineup.formation,
                bench = lineup.homeBench,
                marks = homeMarks,
                accent = Gold,
                attackUp = true,
            )'''
),
(
'''            PitchTeamBlock(
                teamName = awayName,
                players = lineup.away,
                formation = lineup.awayFormation ?: lineup.formation,
                bench = lineup.awayBench,
                accent = SoftWhite,
                attackUp = false,
            )''',
'''            PitchTeamBlock(
                teamName = awayName,
                players = lineup.away,
                formation = lineup.awayFormation ?: lineup.formation,
                bench = lineup.awayBench,
                marks = awayMarks,
                accent = SoftWhite,
                attackUp = false,
            )'''
),
(
'''@Composable
private fun PitchTeamBlock(
    teamName: String,
    players: List<LineupPlayer>,
    formation: String?,
    bench: List<LineupPlayer>,
    accent: Color,
    attackUp: Boolean,
) {
    val lines = formationLines(players, formation)
    val ordered = if (attackUp) lines.reversed() else lines''',
'''@Composable
private fun PitchTeamBlock(
    teamName: String,
    players: List<LineupPlayer>,
    formation: String?,
    bench: List<LineupPlayer>,
    marks: Map<String, LineupMark> = emptyMap(),
    accent: Color,
    attackUp: Boolean,
) {
    val plan = androidx.compose.runtime.remember(players, formation) {
        buildPitchPlan(players, formation)
    }
    val ordered = if (attackUp) plan.rows.reversed() else plan.rows'''
),
(
'''            val plan = formation?.trim().orEmpty()
            if (plan.isNotEmpty()) {
                Text(
                    text = plan,
                    color = SoftWhite.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }''',
'''            val planLabel = plan.label
            if (!planLabel.isNullOrBlank()) {
                Text(
                    text = "الخطة " + planLabel,
                    color = SoftWhite.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }'''
),
(
'''                    ) {
                        row.forEach { player -> PlayerOnPitch(player) }
                    }''',
'''                    ) {
                        row.forEach { player -> PlayerOnPitch(player, markFor(player, marks)) }
                    }'''
),
(
'''@Composable
private fun PlayerOnPitch(player: LineupPlayer) {
    val name = player.displayName.ifBlank { "لاعب" }
    val shown = shortPlayerName(name)
    val photo = player.image?.trim().orEmpty()
    val numberText = player.number?.toString().orEmpty()
    val nameSize = playerNameSize(shown)
    Column(
        modifier = Modifier.width(116.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.size(PlayerCircle)) {''',
'''@Composable
private fun PlayerOnPitch(player: LineupPlayer, mark: LineupMark?) {
    val name = player.displayName.ifBlank { "لاعب" }
    val shown = shortPlayerName(name)
    val photo = player.image?.trim().orEmpty()
    val numberText = player.number?.toString().orEmpty()
    val nameSize = playerNameSize(shown)
    val markLine = markText(mark)
    Column(
        modifier = Modifier.width(116.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.height(12.dp), contentAlignment = Alignment.Center) {
            if (markLine.isNotEmpty()) {
                Text(
                    text = markLine,
                    color = Gold,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Box(modifier = Modifier.size(PlayerCircle)) {'''
),
(
'''@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BenchStrip(players: List<LineupPlayer>) {''',
'''/** «⚽» أو «⚽×2» مع «👟» لصاحب الأسيست (جزمة كورة) — والاتنين لو الاتنين. */
private fun markText(mark: LineupMark?): String {
    if (mark == null) return ""
    val parts = mutableListOf<String>()
    if (mark.goals > 0) parts += if (mark.goals > 1) "⚽×${mark.goals}" else "⚽"
    if (mark.assists > 0) parts += if (mark.assists > 1) "👟×${mark.assists}" else "👟"
    return parts.joinToString(" ")
}

private fun markFor(player: LineupPlayer, marks: Map<String, LineupMark>): LineupMark? {
    if (marks.isEmpty()) return null
    val keys = listOfNotNull(player.displayName, player.name, player.nameAr)
        .map { normalizeArabic(it) }
        .filter { it.isNotEmpty() }
        .distinct()
    keys.forEach { key ->
        val hit = marks[key]
        if (hit != null && (hit.goals > 0 || hit.assists > 0)) return hit
    }
    keys.forEach { key ->
        if (key.length >= 4) {
            val hit = marks.entries.firstOrNull { (name, mark) ->
                (mark.goals > 0 || mark.assists > 0) && name.length >= 4 &&
                    (name == key || name.contains(key) || key.contains(name))
            }
            if (hit != null) return hit.value
        }
    }
    return null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BenchStrip(players: List<LineupPlayer>) {'''
),
(
'''/** صفوف الخطة من أول حارس المرمى لآخر خط هجوم. */
private fun formationLines(
    players: List<LineupPlayer>,
    formation: String?,
): List<List<LineupPlayer>> {
    val starters = players.take(11)
    if (starters.isEmpty()) return emptyList()
    val keeperIndex = starters.indexOfFirst { positionGroup(it.position) == 0 }
    val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
    val skipIndex = if (keeperIndex >= 0) keeperIndex else 0
    val rest = starters.filterIndexed { index, _ -> index != skipIndex }
    if (rest.isEmpty()) return listOf(listOf(keeper))

    val counts = formation
        ?.split('-', '–', '—', ' ')
        ?.mapNotNull { it.trim().toIntOrNull() }
        ?.filter { it > 0 }
        .orEmpty()
    if (counts.size in 1..4 && counts.sum() == rest.size) {
        val lines = mutableListOf<List<LineupPlayer>>()
        var start = 0
        counts.forEach { count ->
            lines += rest.subList(start, start + count)
            start += count
        }
        return listOf(listOf(keeper)) + lines
    }

    val defenders = rest.filter { positionGroup(it.position) == 1 }.toMutableList()
    val midfielders = rest.filter { positionGroup(it.position) == 2 }.toMutableList()
    val forwards = rest.filter { positionGroup(it.position) == 3 }.toMutableList()
    val unknown = rest.filter { positionGroup(it.position) !in 1..3 }
    if (defenders.isEmpty() && midfielders.isEmpty() && forwards.isEmpty()) {
        val lines = mutableListOf<List<LineupPlayer>>()
        var start = 0
        defaultCounts(rest.size).forEach { count ->
            lines += rest.subList(start, start + count)
            start += count
        }
        return listOf(listOf(keeper)) + lines
    }
    if (unknown.isNotEmpty()) {
        when {
            midfielders.isNotEmpty() -> midfielders.addAll(unknown)
            defenders.isNotEmpty() -> defenders.addAll(unknown)
            forwards.isNotEmpty() -> forwards.addAll(unknown)
            else -> forwards.addAll(unknown)
        }
    }
    val rows = listOf(defenders, midfielders, forwards)
        .filter { it.isNotEmpty() }
        .map { it.toList() }
    return listOf(listOf(keeper)) + rows
}

private fun defaultCounts(outfield: Int): List<Int> = when {
    outfield <= 0 -> emptyList()
    outfield == 1 -> listOf(1)
    outfield == 2 -> listOf(1, 1)
    outfield == 3 -> listOf(1, 1, 1)
    outfield == 4 -> listOf(2, 1, 1)
    outfield == 5 -> listOf(2, 2, 1)
    outfield == 6 -> listOf(2, 2, 2)
    outfield == 7 -> listOf(3, 2, 2)
    outfield == 8 -> listOf(3, 3, 2)
    outfield == 9 -> listOf(4, 3, 2)
    else -> listOf(4, 4, (outfield - 8).coerceAtLeast(1))
}''',
'''private data class PitchPlan(
    val label: String?,
    val rows: List<List<LineupPlayer>>,
)

/**
 * صفوف الخطة من أول حارس المرمى لآخر خط هجوم + اسم الخطة المعروض.
 * الترتيب بيعتمد على الخطة (4-3-3 …) ومركز كل لاعب ودوره/خطه من المصدر،
 * ولو الخطة ناقصة بتتستنتج من عدد المدافعين والوسط والمهاجمين (GK=1, DEF, MID, FWD).
 */
private fun buildPitchPlan(players: List<LineupPlayer>, formation: String?): PitchPlan {
    val starters = players.take(11)
    if (starters.isEmpty()) return PitchPlan(null, emptyList())
    val keeperIndex = starters.indexOfFirst { zoneOf(it) == 0 }
    val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
    val keeperPos = if (keeperIndex >= 0) keeperIndex else 0
    val outfield = starters.filterIndexed { index, _ -> index != keeperPos }
    if (outfield.isEmpty()) return PitchPlan("1", listOf(listOf(keeper)))

    val zones = outfield.map { zoneOf(it) }
    val defs = outfield.filterIndexed { index, _ -> zones[index] == 1 }.sortedBy { sideOf(it) }
    val fwds = outfield.filterIndexed { index, _ -> zones[index] == 3 }.sortedBy { sideOf(it) }
    val mids = outfield.filterIndexed { index, _ -> zones[index] != 1 && zones[index] != 3 }
        .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
    val allUnknown = defs.isEmpty() && fwds.isEmpty()

    val supplied = parseFormation(formation)?.takeIf { it.sum() == outfield.size }
    val counts = supplied ?: when {
        allUnknown -> defaultCounts(outfield.size)
        else -> {
            val inferred = listOfNotNull(
                defs.size.takeIf { it > 0 },
                mids.size.takeIf { it > 0 },
                fwds.size.takeIf { it > 0 },
            )
            if (inferred.isNotEmpty() && inferred.sum() == outfield.size) inferred
            else defaultCounts(outfield.size)
        }
    }
    val planLabel = counts.joinToString("-")

    if (counts.size <= 1) {
        val row = (defs + mids + fwds).sortedBy { sideOf(it) }
        return PitchPlan(planLabel, listOf(listOf(keeper), row))
    }

    val rows = MutableList(counts.size) { mutableListOf<LineupPlayer>() }
    val defsLeft = defs.toMutableList()
    val defNeed = counts.first()
    while (rows[0].size < defNeed && defsLeft.isNotEmpty()) rows[0] += defsLeft.removeAt(0)

    val last = counts.size - 1
    val fwdsLeft = fwds.toMutableList()
    val fwdNeed = counts.last()
    while (rows[last].size < fwdNeed && fwdsLeft.isNotEmpty()) rows[last] += fwdsLeft.removeAt(0)

    val middle = (mids + defsLeft + fwdsLeft)
        .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
    var cursor = 0
    for (rowIndex in 1 until last) {
        val need = counts[rowIndex]
        while (rows[rowIndex].size < need && cursor < middle.size) {
            rows[rowIndex] += middle[cursor]
            cursor++
        }
    }
    while (cursor < middle.size) {
        val player = middle[cursor]
        cursor++
        val target = when (zoneOf(player)) {
            1 -> 0
            3 -> last
            else -> 1.coerceAtMost(last - 1)
        }
        rows[target].add(player)
    }

    val orderedRows = rows
        .map { row -> row.sortedBy { sideOf(it) } }
        .filter { it.isNotEmpty() }
    return PitchPlan(planLabel, listOf(listOf(keeper)) + orderedRows)
}

private fun parseFormation(formation: String?): List<Int>? {
    val raw = formation?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val counts = raw.split('-', '–', '—', ' ', '/')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it > 0 && it <= 10 }
    return counts.takeIf { it.isNotEmpty() && it.size <= 4 }
}

private fun zoneOf(player: LineupPlayer): Int {
    val byPosition = positionGroup(player.position)
    if (byPosition in 0..3) return byPosition
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    if (role.isNotEmpty()) {
        return when {
            role.contains("goalkeep") || role.contains("keeper") || role.contains("حارس") -> 0
            role.contains("back") || role.contains("defend") || role.contains("دفاع") -> 1
            role.contains("midfield") || role.contains("middle") || role.contains("وسط") -> 2
            role.contains("forward") || role.contains("striker") || role.contains("winger") ||
                role.contains("attack") || role.contains("هجوم") || role.contains("مهاجم") -> 3
            else -> -1
        }
    }
    val line = player.line ?: return -1
    return when {
        line <= 1 -> 0
        line == 2 -> 1
        line == 3 || line == 4 -> 2
        else -> 3
    }
}

private fun midDepthRank(player: LineupPlayer): Int {
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    val fromRole = when {
        role.contains("defensive") || role.contains("holding") || role.contains("anchor") -> 0
        role.contains("attacking") || role.contains("offensive") -> 3
        role.contains("central") || role.contains("midfield") -> 1
        role.isEmpty() -> null
        else -> 2
    }
    val fromDepth = player.fieldY?.let { (it / 20f).toInt().coerceIn(0, 5) }
    val fromLine = player.line?.let { (it - 2).coerceIn(0, 4) }
    return fromDepth ?: fromRole ?: fromLine ?: 2
}

private fun sideOf(player: LineupPlayer): Float {
    player.fieldX?.let { value ->
        if (value in 0f..100f) return value
    }
    val role = player.role.orEmpty().lowercase(Locale.ROOT)
    return when {
        role.contains("left") || role.contains("أيسر") || role.contains("يسار") -> 20f
        role.contains("right") || role.contains("أيمن") || role.contains("يمين") -> 80f
        else -> 50f
    }
}

private fun defaultCounts(outfield: Int): List<Int> = when {
    outfield <= 0 -> emptyList()
    outfield == 1 -> listOf(1)
    outfield == 2 -> listOf(1, 1)
    outfield == 3 -> listOf(1, 1, 1)
    outfield == 4 -> listOf(3, 1)
    outfield == 5 -> listOf(3, 1, 1)
    outfield == 6 -> listOf(3, 2, 1)
    outfield == 7 -> listOf(4, 2, 1)
    outfield == 8 -> listOf(4, 3, 1)
    outfield == 9 -> listOf(4, 3, 2)
    else -> listOf(4, 4, (outfield - 8).coerceAtLeast(1))
}'''
),
])

# ---------------------------------------------------------------- FixtureDetailsScreen.kt
fd = str(JAVA / "ui/FixtureDetailsScreen.kt")
patch(fd, [
(
'import com.saqoula.tv.data.cleanName\n',
'import com.saqoula.tv.data.cleanName\nimport com.saqoula.tv.data.normalizeArabic\n',
),
(
'''    val goals = details?.goals.orEmpty()
    val cards = details?.cards.orEmpty()
    val lineup = details?.lineup
    val stats = details?.stats.orEmpty()
    val resultEvents = results?.matchEvents.orEmpty()
    val hasLastFive = homeProfile?.lastMatches.orEmpty().isNotEmpty() ||
        awayProfile?.lastMatches.orEmpty().isNotEmpty()

    var extras by remember(fixture.gameId) { mutableStateOf(MatchPageExtras()) }
    LaunchedEffect(fixture.gameId) { extras = MatchExtrasSource.load(fixture.gameId) }
''',
'''    val goals = details?.goals.orEmpty()
    val cards = details?.cards.orEmpty()
    val resultEvents = results?.matchEvents.orEmpty()
    val hasLastFive = homeProfile?.lastMatches.orEmpty().isNotEmpty() ||
        awayProfile?.lastMatches.orEmpty().isNotEmpty()

    // 0.90.20: بث 365scores بيتجاب مرة واحدة للصفحة: منه الأحداث الحية والتشكيلة
    // الكاملة (formation + role + line + field positions) لكل مباراة ليها gameId،
    // حتى لو game_details ما فيهاش تشكيلة (زي المباريات المنتهية).
    val gameId = fixture.gameId?.trim().takeUnless { it.isNullOrBlank() }
    val liveNow = fixtureIsLive(fixture)
    var feed by remember(gameId) { mutableStateOf<MatchEventsFeed?>(null) }
    var feedLoading by remember(gameId) { mutableStateOf(gameId != null) }
    var feedUnreachable by remember(gameId) { mutableStateOf(false) }
    LaunchedEffect(gameId, liveNow) {
        if (gameId == null) {
            feedLoading = false
            return@LaunchedEffect
        }
        while (true) {
            val loaded = RemoteData.matchEvents(gameId)
            if (loaded != null) {
                feed = loaded
                feedUnreachable = false
            } else if (feed == null) {
                feedUnreachable = true
            }
            feedLoading = false
            if (!liveNow) break
            if (loaded != null && !loaded.isLive) break
            delay(EVENT_REFRESH_MS)
        }
    }

    val lineup = details?.lineup?.takeIf { it.home.isNotEmpty() || it.away.isNotEmpty() }
        ?: feed?.lineup?.takeIf { it.home.isNotEmpty() || it.away.isNotEmpty() }
    val stats = details?.stats.orEmpty().ifEmpty { results?.stats.orEmpty() }
    val timeline = remember(goals, cards, resultEvents, feed, clips, homeName, awayName) {
        buildTimelineEvents(goals, cards, resultEvents, feed, homeName, awayName, clips)
    }
    val marks = remember(timeline) { buildLineupMarks(timeline) }

    var extras by remember(fixture.gameId) { mutableStateOf(MatchPageExtras()) }
    LaunchedEffect(fixture.gameId) { extras = MatchExtrasSource.load(fixture.gameId) }
    val extrasForUi = if (stats.isNotEmpty() && extras.stats.isNotEmpty()) {
        extras.copy(stats = emptyList())
    } else {
        extras
    }
'''
),
(
'''        if (lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())) {
            item(key = "lineupPitch") {
                LineupPitchCard(
                    lineup = lineup,
                    homeName = homeName,
                    awayName = awayName,
                )
            }
        }
''',
'''        if (lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())) {
            item(key = "lineupPitch") {
                LineupPitchCard(
                    lineup = lineup,
                    homeName = homeName,
                    awayName = awayName,
                    homeMarks = marks.first,
                    awayMarks = marks.second,
                )
            }
        } else if (lineup == null && feedLoading && gameId != null) {
            item(key = "lineupPitchLoading") {
                DetailSection(title = "التشكيل") {
                    Text(text = "بنجيب التشكيل…", color = Muted, fontSize = MetaSize)
                }
            }
        }
'''
),
(
'''        if (fixtureIsLive(fixture) || fixture.status == "finished") {
            item(key = "events") {
                MatchEventsCard(
                    fixture = fixture,
                    homeName = homeName,
                    awayName = awayName,
                    goals = goals,
                    cards = cards,
                    resultEvents = resultEvents,
                    clips = clips,
                    onPlayClip = onPlayClip,
                )
            }
        }
''',
'''        if (fixtureIsLive(fixture) || fixture.status == "finished") {
            item(key = "events") {
                MatchEventsCard(
                    fixture = fixture,
                    homeName = homeName,
                    awayName = awayName,
                    events = timeline,
                    feed = feed,
                    loading = feedLoading,
                    unreachable = feedUnreachable,
                    clips = clips,
                    onPlayClip = onPlayClip,
                )
            }
        }
'''
),
(
'        matchExtrasItems(extras = extras, homeName = homeName, awayName = awayName)\n',
'        matchExtrasItems(extras = extrasForUi, homeName = homeName, awayName = awayName)\n',
),
(
'''    fun teamOf(side: String): String = if (side == "away") awayName else homeName
    fun clipFor(team: String, minute: Int?, english: String?, arabic: String?): GoalClip? =
        GoalLink.clipFor(clips, team, minute, english)
            ?: arabic?.let { GoalLink.clipFor(clips, team, minute, it) }
''',
'''    fun teamOf(side: String): String = if (side == "away") awayName else homeName
    fun clipFor(team: String, minute: Int?, english: String?, arabic: String?): GoalClip? {
        val candidates = buildList {
            cleanName(english)?.let { add(it) }
            cleanName(arabic)?.let { add(it) }
            cleanName(english)?.let { name ->
                if (!hasArabicLetters(name)) PlayerNames.arabic(name)?.let { add(it) }
            }
            cleanName(arabic)?.let { name ->
                if (!hasArabicLetters(name)) PlayerNames.arabic(name)?.let { add(it) }
            }
        }.distinct()
        candidates.forEach { name ->
            GoalLink.clipFor(clips, team, minute, name)?.let { return it }
        }
        return GoalLink.clipFor(clips, team, minute, null)
    }
'''
),
(
'''            partner = event.partner,
            partnerAr = null,
            penalty = false,
            clip = if (kind == TimelineKind.GOAL || kind == TimelineKind.OWN_GOAL) {''',
'''            partner = event.partner,
            partnerAr = null,
            penalty = event.isPenaltyGoal,
            clip = if (kind == TimelineKind.GOAL || kind == TimelineKind.OWN_GOAL) {'''
),
])

s = pathlib.Path(fd).read_text(encoding="utf-8")

start = s.index('@Composable\nprivate fun MatchEventsCard(')
end = s.index('@Composable\nprivate fun TimelineEventRow(', start)
newcard = '''@Composable
private fun MatchEventsCard(
    fixture: Fixture,
    homeName: String,
    awayName: String,
    events: List<TimelineEvent>,
    feed: MatchEventsFeed?,
    loading: Boolean,
    unreachable: Boolean,
    clips: List<GoalClip> = emptyList(),
    onPlayClip: (GoalClip) -> Unit = {},
) {
    val context = LocalContext.current
    remember(context) {
        PlayerNames.ensureLoaded(context)
        true
    }
    val liveNow = fixtureIsLive(fixture)
    val finished = fixture.status == "finished"
    if (!liveNow && !finished) return
    val liveMinute = feed?.takeIf { it.isLive }?.minute
    val usedClipIds = remember(events) { events.mapNotNull { it.clip?.id }.toSet() }
    val extraClips = remember(clips, usedClipIds) { clips.filter { it.id !in usedClipIds } }

    DetailSection(title = "أحداث المباراة", focusable = events.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    liveMinute != null -> "مباشر • الدقيقة " + ltr(liveMinute.toString())
                    feed?.hasEnded == true -> "انتهت"
                    events.isNotEmpty() -> "أحداث المباراة"
                    loading -> "بنجيب الأحداث…"
                    else -> ""
                },
                color = if (liveMinute != null) Live else Muted,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (liveMinute != null) PulseDot(dotSize = 8.dp)
        }

        when {
            events.isNotEmpty() ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        events.forEach { event ->
                            TimelineEventRow(
                                event = event,
                                teamName = if (event.side == "away") awayName else homeName,
                                onPlayClip = onPlayClip,
                            )
                        }
                    }
                }

            loading -> Text(text = "بنجيب الأحداث…", color = Muted, fontSize = MetaSize)

            unreachable -> Text(
                text = "مش قادر أجيب أحداث المباراة دلوقتي",
                color = Muted,
                fontSize = MetaSize,
            )

            else -> Text(text = "مفيش أحداث لسه", color = SoftWhite, fontSize = MetaSize)
        }

        // 0.90.20: أي هدف فيديو للمباراة مش مربوط بحدث في التايملاين يظهر هنا
        // بزر ▶ برضه — عشان كل الأهداف اللي عندنا تتشغل.
        if (extraClips.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "فيديوهات الأهداف",
                color = Gold,
                fontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    extraClips.forEach { clip ->
                        GoalClipRow(clip = clip, onPlay = onPlayClip)
                    }
                }
            }
        }
    }
}

/** علامات ⚽ (هداف) و👟 (صاحب أسيست) لكل فريق من التايملاين الموحد. */
private fun buildLineupMarks(
    timeline: List<TimelineEvent>,
): Pair<Map<String, LineupMark>, Map<String, LineupMark>> {
    val home = LinkedHashMap<String, LineupMark>()
    val away = LinkedHashMap<String, LineupMark>()
    fun addNames(map: MutableMap<String, LineupMark>, names: List<String?>, goal: Boolean, assist: Boolean) {
        val keys = names.mapNotNull { cleanName(it) }
            .map { normalizeArabic(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        keys.forEach { key ->
            val current = map[key] ?: LineupMark()
            map[key] = current.copy(
                goals = current.goals + if (goal) 1 else 0,
                assists = current.assists + if (assist) 1 else 0,
            )
        }
    }
    timeline.forEach { event ->
        if (event.kind != TimelineKind.GOAL) return@forEach
        val map = if (event.side == "away") away else home
        val scorerNames = listOf(
            event.player,
            event.playerAr,
            timelineDisplayName(event.playerAr, event.player),
        )
        addNames(map, scorerNames, goal = true, assist = false)
        val partnerRaw = cleanTimelinePartner(event.partner)
        val assistNames = listOf(
            partnerRaw,
            event.partnerAr,
            timelineDisplayName(event.partnerAr, partnerRaw),
        )
        if (assistNames.any { !cleanName(it).isNullOrBlank() }) {
            addNames(map, assistNames, goal = false, assist = true)
        }
    }
    return home to away
}

'''
s = s[:start] + newcard + s[end:]

start = s.index('private fun mergeTimeline(raw: List<TimelineEvent>): List<TimelineEvent> {')
end = s.index('private fun timelineKindRank(', start)
newmerge = '''private fun mergeTimeline(raw: List<TimelineEvent>): List<TimelineEvent> {
    val merged = LinkedHashMap<String, TimelineEvent>()
    raw.forEach { event ->
        val key = timelineKey(event)
        val existingKey = if (merged.containsKey(key)) {
            key
        } else {
            merged.entries.firstOrNull { (_, other) ->
                val sameKind = (if (other.kind == TimelineKind.OWN_GOAL) "GOAL" else other.kind.name) ==
                    (if (event.kind == TimelineKind.OWN_GOAL) "GOAL" else event.kind.name)
                val sameMinute = (other.minute ?: -1) == (event.minute ?: -1)
                val sameSide = other.side.trim().lowercase(Locale.ROOT) ==
                    event.side.trim().lowercase(Locale.ROOT)
                if (!sameKind || !sameMinute || !sameSide) return@firstOrNull false
                val a = timelineNameKey(other.player ?: other.playerAr)
                val b = timelineNameKey(event.player ?: event.playerAr)
                a.isEmpty() || b.isEmpty() || a == b ||
                    (a.length >= 3 && b.length >= 3 && (a.contains(b) || b.contains(a)))
            }?.key
        }
        val targetKey = existingKey ?: key
        val kept = merged[targetKey]
        merged[targetKey] = if (kept == null) {
            event
        } else {
            TimelineEvent(
                minute = kept.minute ?: event.minute,
                addedTime = if (kept.addedTime > 0) kept.addedTime else event.addedTime,
                kind = if (kept.kind == TimelineKind.OWN_GOAL || event.kind == TimelineKind.OWN_GOAL) {
                    TimelineKind.OWN_GOAL
                } else {
                    kept.kind
                },
                side = kept.side,
                player = kept.player ?: event.player,
                playerAr = kept.playerAr ?: event.playerAr,
                partner = kept.partner ?: event.partner,
                partnerAr = kept.partnerAr ?: event.partnerAr,
                penalty = kept.penalty || event.penalty,
                clip = kept.clip ?: event.clip,
            )
        }
    }
    return merged.values.sortedWith(
        compareBy<TimelineEvent>(
            { it.minute ?: Int.MAX_VALUE },
            { it.addedTime },
            { timelineKindRank(it.kind) },
        ),
    )
}

'''
s = s[:start] + newmerge + s[end:]
pathlib.Path(fd).write_text(s, encoding="utf-8")
print("patched", fd, len(s))
