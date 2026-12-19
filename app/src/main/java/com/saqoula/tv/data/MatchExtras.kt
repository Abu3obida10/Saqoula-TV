package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * بيانات صفحة المباراة الجديدة (0.58.0) — كلها من ملفات docs/data اللي بيسحبها
 * scripts/collect_worker.py من وركر صاحب المشروع:
 *
 * - `h2h.json`: المواجهات المباشرة لكل مباراة (آخر 5 لقاءات + العدد الكلي + التقسيم).
 * - `match_stats.json`: إحصائيات الفريقين (استحواذ/تسديدات/ركنيات/بطاقات/أهداف متوقعة).
 * - `game_details.json`: صفحة المباراة، وفيها `form` (آخر 5 لكل فريق) و`coaches`.
 * - `waaz.json`: منشدين وتواشيحهم لشاشة «الإنشاء والابتهالات».
 *
 * كل الدوال آمنة: أي ملف ناقص أو تالف بيرجع فاضي، والقسم بيختفي من الشاشة،
 * ومفيش أي قيمة مخترعة في أي مكان.
 */

/** لقاء واحد في سجل المواجهات. */
data class H2HMeeting(
    val utc: String?,
    val competitionAr: String?,
    val homeAr: String?,
    val awayAr: String?,
    val scoreHome: Int?,
    val scoreAway: Int?,
) {
    /** «02/03/2026» — ولو التاريخ مش مفهوم بنعرض أول 10 حروف زي ما هي. */
    val dateLabel: String
        get() {
            val raw = utc?.trim().orEmpty()
            if (raw.isEmpty()) return ""
            val day = runCatching { java.time.OffsetDateTime.parse(raw).toLocalDate() }
                .getOrNull()
                ?: runCatching { java.time.LocalDate.parse(raw.take(10)) }.getOrNull()
                ?: return raw.take(10)
            return String.format(
                java.util.Locale.US,
                "%02d/%02d/%04d",
                day.dayOfMonth,
                day.monthValue,
                day.year,
            )
        }

    /** «3 - 0» أو null لو النتيجة ناقصة. */
    val scoreLabel: String?
        get() {
            val home = scoreHome ?: return null
            val away = scoreAway ?: return null
            return "$home - $away"
        }
}

/** سجل مواجهات مباراة واحدة (split بيتحسب من ناحية فريق صاحب الأرض في اللقاء الحالي). */
data class H2HBlock(
    val total: Int?,
    val homeWins: Int?,
    val draws: Int?,
    val awayWins: Int?,
    val meetings: List<H2HMeeting>,
)

/** سطر إحصائية: قيمتين للفريقين + هل بيتعرض بنسبة مئوية. */
data class StatPair(
    val label: String,
    val home: Double?,
    val away: Double?,
    val percent: Boolean = false,
)

/** نتيجة واحدة في آخر 5 لفريق: W/D/L + الخصم + النتيجة. */
data class TeamResult(
    val result: String?,
    val opponent: String?,
    val score: String?,
    val date: String?,
) {
    val goalsFor: Int?
        get() = score?.split('-')?.firstOrNull()?.trim()?.toIntOrNull()
    val goalsAgainst: Int?
        get() = score?.split('-')?.getOrNull(1)?.trim()?.toIntOrNull()
}

/** حالة فريق واحدة في قسم «حالة الفريقين». */
data class TeamStatus(
    val results: List<TeamResult>,
    val coach: String?,
    val stadium: String?,
) {
    val goalsFor: Int get() = results.sumOf { it.goalsFor ?: 0 }
    val goalsAgainst: Int get() = results.sumOf { it.goalsAgainst ?: 0 }
    val hasResults: Boolean get() = results.isNotEmpty()
    val hasAnything: Boolean get() = results.isNotEmpty() || coach != null || stadium != null
}

/** منشد وتواشيحه لشاشة «الإنشاء والابتهالات». */
data class WaazScholar(
    val id: String?,
    val name: String,
    val lectures: List<WaazLecture>,
)

/** توشيح واحد. */
data class WaazLecture(
    val id: String?,
    val title: String,
    val url: String,
    val durationSeconds: Int?,
) {
    /** «42:09» أو «1:12:40». */
    val durationLabel: String?
        get() {
            val total = durationSeconds ?: return null
            if (total <= 0) return null
            val hours = total / 3600
            val minutes = (total % 3600) / 60
            val seconds = total % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%d:%02d".format(minutes, seconds)
            }
        }
}

/** كل اللي قسم إضافات صفحة المباراة محتاجه لمباراة واحدة. */
data class MatchPageExtras(
    val h2h: H2HBlock? = null,
    val stats: List<StatPair> = emptyList(),
    val homeStatus: TeamStatus? = null,
    val awayStatus: TeamStatus? = null,
) {
    val isEmpty: Boolean
        get() = h2h == null && stats.isEmpty() && homeStatus == null && awayStatus == null
}

object MatchExtrasRepository {

    /** ترتيب الإحصائيات زي ما بتتعرض، ومين بيتعرض بنسبة مئوية. */
    private val statOrder: List<Triple<String, String, Boolean>> = listOf(
        Triple("possession", "الاستحواذ", true),
        Triple("shots", "التسديدات", false),
        Triple("shots_on_target", "على المرمى", false),
        Triple("shots_off_target", "خارج المرمى", false),
        Triple("corners", "الركنيات", false),
        Triple("fouls", "الأخطاء", false),
        Triple("offsides", "التسلل", false),
        Triple("yellow_cards", "البطاقات الصفراء", false),
        Triple("red_cards", "البطاقات الحمراء", false),
        Triple("expected_goals", "الأهداف المتوقعة", false),
        Triple("big_chances_created", "الفرص الكبيرة", false),
        Triple("passes_completed", "التمريرات المكتملة", false),
        Triple("passes_accuracy", "دقة التمرير", true),
        Triple("saves", "التصديات", false),
    )

    // ----------------------------------------------------------------
    // المواجهات المباشرة — h2h.json
    // ----------------------------------------------------------------

    /** {count, matches: {"<gameId>": {total, split, matches:[...]}}}. */
    fun h2hFrom(text: String): Map<String, H2HBlock> {
        if (text.isBlank()) return emptyMap()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyMap()
        val matches = root.optJSONObject("matches") ?: return emptyMap()
        val table = LinkedHashMap<String, H2HBlock>(matches.length())
        matches.keys().forEach { key ->
            val entry = matches.optJSONObject(key) ?: return@forEach
            val block = h2hBlock(entry)
            if (block != null && block.meetings.isNotEmpty()) table[key] = block
        }
        return table
    }

    private fun h2hBlock(entry: JSONObject): H2HBlock? {
        val split = entry.optJSONObject("split")
        val rows = ArrayList<H2HMeeting>()
        val array = entry.optJSONArray("matches")
        if (array != null) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val meeting = H2HMeeting(
                    utc = textOrNull(row, "utc"),
                    competitionAr = textOrNull(row, "competition_ar"),
                    homeAr = textOrNull(row, "home_ar"),
                    awayAr = textOrNull(row, "away_ar"),
                    scoreHome = intOrNull(row, "score_home"),
                    scoreAway = intOrNull(row, "score_away"),
                )
                if (meeting.homeAr == null && meeting.awayAr == null) continue
                rows += meeting
            }
        }
        val block = H2HBlock(
            total = intOrNull(entry, "total"),
            homeWins = split?.let { intOrNull(it, "home_wins") },
            draws = split?.let { intOrNull(it, "draws") },
            awayWins = split?.let { intOrNull(it, "away_wins") },
            meetings = rows.take(5),
        )
        if (block.meetings.isEmpty() && block.total == null && block.homeWins == null &&
            block.draws == null && block.awayWins == null
        ) {
            return null
        }
        return block
    }

    // ----------------------------------------------------------------
    // إحصائيات المباراة — match_stats.json
    // ----------------------------------------------------------------

    /** {"<gameId>": {"ok": true, "statistics": {"home": {...}, "away": {...}}}}. */
    fun statsFrom(text: String): Map<String, List<StatPair>> {
        if (text.isBlank()) return emptyMap()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyMap()
        val table = LinkedHashMap<String, List<StatPair>>(root.length())
        root.keys().forEach { key ->
            val entry = root.optJSONObject(key) ?: return@forEach
            val stats = entry.optJSONObject("statistics") ?: return@forEach
            val home = stats.optJSONObject("home")
            val away = stats.optJSONObject("away")
            if (home == null && away == null) return@forEach
            val rows = ArrayList<StatPair>(statOrder.size)
            statOrder.forEach { (field, label, percent) ->
                val homeValue = home?.let { doubleOrNull(it, field) }
                val awayValue = away?.let { doubleOrNull(it, field) }
                if (homeValue == null || awayValue == null) return@forEach
                rows += StatPair(label = label, home = homeValue, away = awayValue, percent = percent)
            }
            if (rows.isNotEmpty()) table[key] = rows
        }
        return table
    }

    // ----------------------------------------------------------------
    // حالة الفريقين — game_details.json (form/coaches) + team_blocks.json
    // ----------------------------------------------------------------

    /**
     * آخر 5 نتايج لكل فريق + المدرب كما بيسطرها الوركر في بطاقة المباراة:
     * `form.home.last5[] = {date, result, score, opponent_ar, venue, competition_ar}`
     * و`coaches.home = {name, name_ar}`.
     */
    fun detailsCardFrom(text: String, gameId: String): Pair<TeamStatus?, TeamStatus?>? {
        if (text.isBlank() || gameId.isBlank()) return null
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return null
        val games = root.optJSONObject("games") ?: return null
        val card = games.optJSONObject(gameId) ?: return null
        val form = card.optJSONObject("form")
        val coaches = card.optJSONObject("coaches")
        val venue = card.optJSONObject("venue")
        val stadium = venue?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
        val home = sideStatus(form?.optJSONObject("home"), coaches?.optJSONObject("home"), stadium)
        val away = sideStatus(form?.optJSONObject("away"), coaches?.optJSONObject("away"), stadium)
        if (home == null && away == null) return null
        return home to away
    }

    private fun sideStatus(form: JSONObject?, coach: JSONObject?, stadium: String?): TeamStatus? {
        val results = ArrayList<TeamResult>()
        val array = form?.optJSONArray("last5")
        if (array != null) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                results += TeamResult(
                    result = normaliseResult(textOrNull(row, "result")),
                    opponent = textOrNull(row, "opponent_ar") ?: textOrNull(row, "opponent"),
                    score = textOrNull(row, "score")?.replace(":", "-")?.trim(),
                    date = textOrNull(row, "date"),
                )
            }
        }
        val coachName = coach?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
        val status = TeamStatus(
            results = results.take(5),
            coach = coachName,
            stadium = stadium,
        )
        return if (status.hasAnything) status else null
    }

    /**
     * team_blocks.json: {"teams": {"<teamId>": {name_latin, block: {...}}}}.
     * صندوق الوركر الداخلي مش موثّق، فبندوّر على أول مفتاح معروف للنتايج
     * والمدرب والملعب، ولو مفيش حاجة مفهومة بنرجع null بدل أي قيمة مخترعة.
     */
    fun teamBlocksFrom(text: String): Map<String, TeamStatus> {
        if (text.isBlank()) return emptyMap()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyMap()
        val teams = root.optJSONObject("teams") ?: return emptyMap()
        val table = LinkedHashMap<String, TeamStatus>(teams.length())
        teams.keys().forEach { key ->
            val entry = teams.optJSONObject(key) ?: return@forEach
            val block = entry.optJSONObject("block") ?: entry
            val status = blockStatus(block)
            if (status != null && status.hasAnything) table[key] = status
        }
        return table
    }

    private fun blockStatus(block: JSONObject): TeamStatus? {
        val results = ArrayList<TeamResult>()
        listOf("last5", "results", "last_matches", "matches", "recent").forEach { name ->
            if (results.isNotEmpty()) return@forEach
            val array = block.optJSONArray(name) ?: return@forEach
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val result = textOrNull(row, "result")
                    ?: textOrNull(row, "outcome")
                    ?: textOrNull(row, "result_code")
                val score = textOrNull(row, "score") ?: textOrNull(row, "score_str")
                if (result == null && score == null) continue
                results += TeamResult(
                    result = normaliseResult(result),
                    opponent = textOrNull(row, "opponent_ar") ?: textOrNull(row, "opponent"),
                    score = score?.replace(":", "-")?.trim(),
                    date = textOrNull(row, "date") ?: textOrNull(row, "utc"),
                )
            }
        }
        val coach = textOrNull(block, "coach") ?: textOrNull(block, "manager")
            ?: block.optJSONObject("coach")?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
            ?: block.optJSONObject("manager")?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
        val stadium = textOrNull(block, "stadium") ?: textOrNull(block, "venue")
            ?: block.optJSONObject("venue")?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
            ?: block.optJSONObject("stadium")?.let { textOrNull(it, "name_ar") ?: textOrNull(it, "name") }
        if (results.isEmpty() && coach == null && stadium == null) return null
        return TeamStatus(results = results.take(5), coach = coach, stadium = stadium)
    }

    private fun normaliseResult(raw: String?): String? {
        val text = raw?.trim()?.uppercase() ?: return null
        return when {
            text.startsWith("W") -> "W"
            text.startsWith("D") -> "D"
            text.startsWith("L") -> "L"
            text == "فوز" || text == "ف" -> "W"
            text == "تعادل" || text == "ت" -> "D"
            text == "خسارة" || text == "خ" -> "L"
            else -> null
        }
    }

    // ----------------------------------------------------------------
    // الإنشاء والابتهالات — waaz.json
    // ----------------------------------------------------------------

    /** {count, scholars: [{id, name, archive, count, lectures:[{id, title, url, duration_s}]}]}. */
    fun waazFrom(text: String): List<WaazScholar> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("scholars") ?: return emptyList()
        val scholars = ArrayList<WaazScholar>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val name = item.optString("name").trim()
            if (name.isEmpty()) continue
            val lectures = ArrayList<WaazLecture>()
            val list = item.optJSONArray("lectures")
            if (list != null) {
                for (lectureIndex in 0 until list.length()) {
                    val row = list.optJSONObject(lectureIndex) ?: continue
                    val title = row.optString("title").trim()
                    val url = row.optString("url").trim()
                    if (title.isEmpty() || !url.startsWith("http")) continue
                    lectures += WaazLecture(
                        id = textOrNull(row, "id"),
                        title = title,
                        url = url,
                        durationSeconds = intOrNull(row, "duration_s"),
                    )
                }
            }
            if (lectures.isEmpty()) continue
            scholars += WaazScholar(id = textOrNull(item, "id"), name = name, lectures = lectures)
        }
        return scholars
    }

    // ----------------------------------------------------------------
    // أدوات قراءة آمنة
    // ----------------------------------------------------------------

    private fun intOrNull(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        return when (val value = item.opt(key)) {
            is Int -> value
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        }
    }

    private fun doubleOrNull(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        return when (val value = item.opt(key)) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
            else -> null
        }
    }

    private fun textOrNull(item: JSONObject, key: String): String? {
        if (!item.has(key) || item.isNull(key)) return null
        val text = item.optString(key).trim()
        if (text.isEmpty() || text == "null" || text == "0" || text == "—") return null
        return text
    }
}

/**
 * تحميل إضافات صفحة المباراة: المواجهات والإحصائيات من ملفاتهما (شبكة ← كاش ← لا شيء)،
 * وحالة الفريقين من `game_details.json` المحفوظ أصلًا في الكاش (مفيش تحميل زيادة).
 */
object MatchExtrasSource {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val GAME_DETAILS = "game_details.json"
    private const val H2H_FILE = "h2h.json"
    private const val STATS_FILE = "match_stats.json"
    private const val TIMEOUT_MS = 8_000

    suspend fun load(gameId: String?): MatchPageExtras {
        val key = gameId?.trim().orEmpty()
        if (key.isEmpty()) return MatchPageExtras()

        val h2h = runCatching {
            fetch(H2H_FILE)?.let { MatchExtrasRepository.h2hFrom(it)[key] }
        }.getOrNull()

        val stats = runCatching {
            fetch(STATS_FILE)?.let { MatchExtrasRepository.statsFrom(it)[key] }.orEmpty()
        }.getOrNull().orEmpty()

        val sides = runCatching {
            val cached = withContext(Dispatchers.IO) { DataCache.read(GAME_DETAILS) }
            cached?.let { MatchExtrasRepository.detailsCardFrom(it, key) }
        }.getOrNull()

        return MatchPageExtras(
            h2h = h2h,
            stats = stats,
            homeStatus = sides?.first,
            awayStatus = sides?.second,
        )
    }

    /** شبكة ← كاش على القرص ← null. بنكتب في الكاش بس لما التحليل ينجح في الشاشة. */
    private suspend fun fetch(file: String): String? {
        val body = readText(BASE_URL + file)
        if (body != null) {
            withContext(Dispatchers.IO) { DataCache.write(file, body) }
            return body
        }
        return withContext(Dispatchers.IO) { DataCache.read(file) }
    }

    private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
        NetGate.limit {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(link).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "SaqoulaTV")
                }
                if (connection.responseCode !in 200..299) {
                    null
                } else {
                    connection.inputStream.bufferedReader().use { it.readText() }
                }
            } catch (error: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
    }
}
