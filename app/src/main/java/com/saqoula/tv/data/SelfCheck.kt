package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.88.0 — الفحص الذاتي للداتا: كل ملفات البيانات المنشورة بتتفحص بالكامل
 * (ملف فاضي/مش موجود، عدد الصفوف، تغطية الحقول، مقارنة fixtures بـ match_center،
 * والقيم المش منطقية) وكل مباراة فيها نقص بتطلع في جدول لوحدها.
 *
 * مفيش مكتبات جديدة: org.json + HttpURLConnection + DataCache.
 */
object SelfCheck {

    private const val BASE_URL =
        "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"

    private const val TIMEOUT_MS = 12_000

    data class FieldCoverage(val label: String, val present: Int, val total: Int) {
        val percent: Int get() = if (total <= 0) 0 else (present * 100 / total)
    }

    data class MatchGap(
        val key: String,
        val name: String,
        val competition: String?,
        val date: String?,
        val missing: List<String>,
        val issues: List<String>,
        val source: String,
    ) {
        val problemText: String get() = (missing + issues).joinToString(" • ")
    }

    data class FileReport(
        val id: String,
        val title: String,
        val file: String,
        val ok: Boolean,
        val missing: Boolean,
        val empty: Boolean,
        val rows: Int,
        val bytes: Long,
        val ms: Long,
        val extra: String,
        val coverage: List<FieldCoverage>,
        val issues: List<String>,
        val error: String?,
    ) {
        val passed: Boolean get() = ok && issues.isEmpty()
        val rowsText: String get() = "$rows صف" + if (extra.isBlank()) "" else " • $extra"
    }

    data class Report(
        val generatedAt: Long,
        val files: List<FileReport>,
        val matches: List<MatchGap>,
        val totalMatchesChecked: Int,
        val matchesWithGaps: Int,
        val crossIssues: List<String>,
        val fixturesCount: Int,
        val centerCount: Int,
        val missingInCenter: Int,
        val extraInCenter: Int,
        val totalIssues: Int,
    ) {
        val filesOk: Int get() = files.count { it.passed }
        val filesBad: Int get() = files.size - filesOk
    }

    private data class Spec(val id: String, val title: String, val file: String, val kind: String)

    private val specs = listOf(
        Spec("fixtures", "كل المباريات (fixtures)", "fixtures.json", "fixtures"),
        Spec("fixtures_upcoming", "المباريات الجاية (fixtures_upcoming)", "fixtures_upcoming.json", "fixtures"),
        Spec("results", "النتائج (results)", "results.json", "fixtures"),
        Spec("match_center", "مركز المباريات (match_center)", "match_center.json", "center"),
        Spec("live_ticks", "التحديث الحي (live_ticks)", "live_ticks.json", "ticks"),
        Spec("channels", "القنوات (channels)", "channels.json", "channels"),
        Spec("standings_index", "فهرس الترتيب (standings_index)", "standings_index.json", "index"),
        Spec("scorers_index", "فهرس الهدافين (scorers_index)", "scorers_index.json", "index"),
        Spec("news", "الأخبار (news)", "news.json", "news"),
        Spec("news_telegram", "أخبار تيليجرام (news_telegram)", "news_telegram.json", "news"),
        Spec("goal_clips", "كليبات الأهداف (goal_clips)", "goal_clips.json", "clips"),
        Spec("teams_rich", "بيانات الفرق (teams_rich)", "teams_rich.json", "teams"),
        Spec("squads", "قوايم اللاعبين (squads)", "squads.json", "squads"),
    )

    private data class Loaded(
        val body: String?,
        val cached: Boolean,
        val ms: Long,
        val error: String?,
    )

    private class Counter(val label: String) {
        var total = 0
        var present = 0
        fun add(ok: Boolean) {
            total += 1
            if (ok) present += 1
        }
        fun result(): FieldCoverage? = if (total == 0) null else FieldCoverage(label, present, total)
    }

    /** الفحص الكامل — كل الملفات بالتوازي (3 في نفس الوقت) والمقارنة في الآخر. */
    suspend fun run(fresh: Boolean = true): Report = coroutineScope {
        val gate = Semaphore(3)
        val loaded = specs.map { spec ->
            async { gate.withPermit { load(spec.file, fresh) } }
        }.awaitAll()

        val files = mutableListOf<FileReport>()
        val gaps = LinkedHashMap<String, MatchGap>()
        val crossIssues = mutableListOf<String>()
        val fixtureKeys = LinkedHashMap<String, String>()
        val centerKeys = LinkedHashSet<String>()
        var totalChecked = 0
        var fixturesCount = 0
        var centerCount = 0
        var missingInCenter = 0
        var extraInCenter = 0

        specs.forEachIndexed { index, spec ->
            val load = loaded[index]
            val body = load.body
            if (body == null) {
                val issue = if (load.error != null) "فشل التحميل: ${load.error}" else "الملف مش موجود"
                files += FileReport(
                    id = spec.id,
                    title = spec.title,
                    file = spec.file,
                    ok = false,
                    missing = true,
                    empty = false,
                    rows = 0,
                    bytes = 0,
                    ms = load.ms,
                    extra = "",
                    coverage = emptyList(),
                    issues = listOf(issue),
                    error = issue,
                )
                if (spec.kind == "center" || spec.kind == "fixtures") {
                    crossIssues += "${spec.file}: $issue"
                }
                return@forEachIndexed
            }

            val analysis = analyze(spec, body, load.cached)
            files += analysis.report
            totalChecked += analysis.checkedMatches
            when (spec.kind) {
                "fixtures" -> {
                    analysis.matchKeys.forEach { (key, name) ->
                        if (!fixtureKeys.containsKey(key)) fixtureKeys[key] = name
                    }
                    if (spec.id == "fixtures") fixturesCount = analysis.rows
                }
                "center" -> {
                    centerCount = analysis.rows
                    centerKeys.addAll(analysis.matchKeys.keys)
                }
            }
            analysis.gaps.forEach { gap ->
                val old = gaps[gap.key]
                if (old == null) gaps[gap.key] = gap else gaps[gap.key] = mergeGap(old, gap)
            }
        }

        // مقارنة fixtures × match_center
        if (fixtureKeys.isNotEmpty() && centerKeys.isNotEmpty()) {
            val missing = fixtureKeys.keys.filter { it !in centerKeys }
            val extra = centerKeys.filter { it !in fixtureKeys.keys }
            missingInCenter = missing.size
            extraInCenter = extra.size
            if (missing.isNotEmpty()) {
                val sample = missing.take(8).joinToString("، ") { key -> fixtureKeys[key] ?: key }
                crossIssues += "في fixtures ومش في match_center: ${missing.size} — $sample"
            }
            if (extra.isNotEmpty()) {
                crossIssues += "في match_center ومش في fixtures: ${extra.size} — " +
                    extra.take(8).joinToString("، ")
            }
            if (missing.isEmpty() && extra.isEmpty()) {
                crossIssues += "fixtures و match_center متطابقين (${fixtureKeys.size} مباراة)"
            }
        } else if (centerKeys.isEmpty()) {
            crossIssues += "مقدرناش نقارن fixtures بـ match_center — match_center فاضي أو مش موجود"
        } else if (fixtureKeys.isEmpty()) {
            crossIssues += "مقدرناش نقارن fixtures بـ match_center — fixtures فاضي أو مش موجود"
        }

        val gapList = gaps.values.sortedWith(
            compareBy<MatchGap> { it.date ?: "9999" }.thenBy { it.name },
        )
        val totalIssues = files.sumOf { it.issues.size } +
            gapList.sumOf { it.missing.size + it.issues.size } +
            crossIssues.count { !it.contains("متطابقين") }

        Report(
            generatedAt = System.currentTimeMillis(),
            files = files,
            matches = gapList,
            totalMatchesChecked = totalChecked,
            matchesWithGaps = gapList.size,
            crossIssues = crossIssues,
            fixturesCount = fixturesCount,
            centerCount = centerCount,
            missingInCenter = missingInCenter,
            extraInCenter = extraInCenter,
            totalIssues = totalIssues,
        )
    }

    private fun mergeGap(a: MatchGap, b: MatchGap): MatchGap = a.copy(
        competition = a.competition ?: b.competition,
        date = a.date ?: b.date,
        missing = (a.missing + b.missing).distinct(),
        issues = (a.issues + b.issues).distinct(),
        source = if (a.source == b.source) a.source else a.source + "+" + b.source,
    )

    // ------------------------------------------------------------ التحليل

    private class Analysis(
        val report: FileReport,
        val gaps: List<MatchGap>,
        val matchKeys: LinkedHashMap<String, String>,
        val checkedMatches: Int,
        val rows: Int,
    )

    private fun analyze(spec: Spec, body: String, cached: Boolean): Analysis {
        val issues = mutableListOf<String>()
        val bytes = body.toByteArray(Charsets.UTF_8).size.toLong()
        if (cached) issues += "النسخة دي من الكاش — الشبكة فشلت"
        if (body.isBlank()) {
            return Analysis(
                report = FileReport(
                    spec.id, spec.title, spec.file, ok = false, missing = false, empty = true,
                    rows = 0, bytes = bytes, ms = 0, extra = "", coverage = emptyList(),
                    issues = issues + "الملف فاضي", error = "فاضي",
                ),
                gaps = emptyList(),
                matchKeys = LinkedHashMap(),
                checkedMatches = 0,
                rows = 0,
            )
        }
        val root: Any? = try {
            val trimmed = body.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed)
        } catch (error: Exception) {
            null
        }
        if (root == null) {
            return Analysis(
                report = FileReport(
                    spec.id, spec.title, spec.file, ok = false, missing = false, empty = false,
                    rows = 0, bytes = bytes, ms = 0, extra = "", coverage = emptyList(),
                    issues = issues + "مش JSON سليم", error = "JSON غير صالح",
                ),
                gaps = emptyList(),
                matchKeys = LinkedHashMap(),
                checkedMatches = 0,
                rows = 0,
            )
        }
        return when (spec.kind) {
            "fixtures" -> analyzeMatches(spec, root, bytes, issues)
            "center" -> analyzeCenter(spec, root, bytes, issues)
            "ticks" -> analyzeTicks(spec, root, bytes, issues)
            "channels" -> analyzeChannels(spec, root, bytes, issues)
            "index" -> analyzeIndex(spec, root, bytes, issues)
            "news" -> analyzeNews(spec, root, bytes, issues)
            "clips" -> analyzeClips(spec, root, bytes, issues)
            "teams" -> analyzeTeams(spec, root, bytes, issues)
            "squads" -> analyzeSquads(spec, root, bytes, issues)
            else -> emptyAnalysis(spec, bytes, issues, root)
        }
    }

    private fun emptyAnalysis(
        spec: Spec,
        bytes: Long,
        issues: MutableList<String>,
        root: Any?,
    ): Analysis {
        val rows = when (root) {
            is JSONArray -> root.length()
            is JSONObject -> root.length()
            else -> 0
        }
        if (rows == 0) issues += "0 صف"
        return Analysis(
            FileReport(
                spec.id, spec.title, spec.file, ok = rows > 0, missing = false, empty = rows == 0,
                rows = rows, bytes = bytes, ms = 0, extra = "", coverage = emptyList(),
                issues = issues, error = if (rows == 0) "فاضي" else null,
            ),
            emptyList(), LinkedHashMap(), 0, rows,
        )
    }

    private fun rowsOf(root: Any?, vararg keys: String): MutableList<JSONObject> {
        val out = mutableListOf<JSONObject>()
        fun addArray(array: JSONArray?) {
            if (array == null) return
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                out += item
            }
        }
        if (root is JSONArray) {
            addArray(root)
            return out
        }
        if (root is JSONObject) {
            keys.forEach { key -> addArray(root.optJSONArray(key)) }
            if (out.isEmpty()) {
                val obj = keys.firstNotNullOfOrNull { key -> root.optJSONObject(key) }
                if (obj != null) {
                    val names = obj.keys()
                    while (names.hasNext()) {
                        val name = names.next()
                        val item = obj.optJSONObject(name)
                        if (item != null) out += item
                    }
                }
            }
        }
        return out
    }

    private fun analyzeMatches(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = rowsOf(root, "matches", "results", "items")
        val gaps = mutableListOf<MatchGap>()
        val keys = LinkedHashMap<String, String>()
        val covChannel = Counter("قناة")
        val covCommentator = Counter("معلق")
        val covReferee = Counter("حكم")
        val covVenue = Counter("ملعب")
        val covScore = Counter("نتيجة")
        val covDate = Counter("تاريخ")
        var sameTeams = 0
        var negative = 0
        var emptyDate = 0

        rows.forEach { item ->
            val home = text(item, "home_ar", "home", "home_name")
            val away = text(item, "away_ar", "away", "away_name")
            if (home == null && away == null) return@forEach
            val homeName = home ?: "؟"
            val awayName = away ?: "؟"
            val name = "$homeName × $awayName"
            val competition = text(item, "competition_ar", "competition", "league_ar", "league")
            val kickoff = text(item, "kickoff", "date", "utc", "start_time", "startTime")
            val status = text(item, "status", "state")?.lowercase(Locale.ROOT).orEmpty()
            val homeScore = intOrNull(item, "home_score", "score_home", "homeScore")
            val awayScore = intOrNull(item, "away_score", "score_away", "awayScore")
            val hasScore = homeScore != null && awayScore != null
            val finished = hasScore || status in setOf("finished", "ft", "ended", "final", "full_time", "fulltime") ||
                status.startsWith("fin") || item.optInt("statusGroup", 0) == 4 || item.optInt("status_group", 0) == 4

            val hasChannel = hasChannel(item)
            val hasCommentator = hasCommentator(item)
            val hasReferee = text(item, "referee_ar", "referee", "ref") != null
            val hasVenue = text(item, "venue_ar", "venue", "stadium_ar", "stadium", "arena") != null

            covChannel.add(hasChannel)
            covCommentator.add(hasCommentator)
            covReferee.add(hasReferee)
            covVenue.add(hasVenue)
            covDate.add(kickoff != null)
            if (finished) covScore.add(hasScore)

            val missing = mutableListOf<String>()
            if (!hasChannel) missing += "قناة"
            if (!hasCommentator) missing += "معلق"
            if (!hasReferee) missing += "حكم"
            if (!hasVenue) missing += "ملعب"
            if (finished && !hasScore) missing += "نتيجة"

            val logical = mutableListOf<String>()
            if (kickoff == null) {
                emptyDate += 1
                missing += "تاريخ"
                logical += "تاريخ فاضي"
            }
            val same = sameTeam(home, away) || sameTeam(
                text(item, "home_ar"), text(item, "away_ar"),
            ) || sameTeam(text(item, "home"), text(item, "away"))
            if (same) {
                sameTeams += 1
                logical += "نفس الفريق مرتين"
            }
            if ((homeScore ?: 0) < 0 || (awayScore ?: 0) < 0) {
                negative += 1
                logical += "نتيجة سالبة"
            }
            val ref = text(item, "referee_ar", "referee", "ref")
            if (ref != null && ref.toIntOrNull() != null) {
                logical += "اسم الحكم رقم"
            }

            val key = keyOf(item, homeName, awayName, kickoff)
            if (!keys.containsKey(key)) keys[key] = name
            if (missing.isNotEmpty() || logical.isNotEmpty()) {
                gaps += MatchGap(
                    key = key,
                    name = name,
                    competition = competition,
                    date = kickoff,
                    missing = missing.distinct(),
                    issues = logical.distinct(),
                    source = spec.file,
                )
            }
        }

        val rowsCount = rows.size
        if (rowsCount == 0) {
            issues += "مفيش مباريات (0 صف)"
        }
        matchCoverage(channel = covChannel, commentator = covCommentator, referee = covReferee, venue = covVenue)
            .forEach { cov ->
                if (cov.total > 0 && cov.percent < 50) {
                    issues += "تغطية ${cov.label} ${cov.percent}% بس (${cov.present}/${cov.total})"
                }
            }
        covScore.result()?.let { if (it.total > 0 && it.percent < 50) issues += "تغطية النتيجة ${it.percent}% بس" }
        if (sameTeams > 0) issues += "$sameTeams مباراة بنفس الفريق"
        if (negative > 0) issues += "$negative مباراة بنتيجة سالبة"
        if (emptyDate > 0) issues += "$emptyDate مباراة من غير تاريخ"

        val coverage = listOfNotNull(
            covChannel.result(), covCommentator.result(), covReferee.result(),
            covVenue.result(), covScore.result(), covDate.result(),
        )
        val report = FileReport(
            id = spec.id,
            title = spec.title,
            file = spec.file,
            ok = rowsCount > 0,
            missing = false,
            empty = rowsCount == 0,
            rows = rowsCount,
            bytes = bytes,
            ms = 0,
            extra = "",
            coverage = coverage,
            issues = issues,
            error = if (rowsCount == 0) "فاضي" else null,
        )
        return Analysis(report, gaps, keys, rowsCount, rowsCount)
    }

    private fun matchCoverage(
        channel: Counter,
        commentator: Counter,
        referee: Counter,
        venue: Counter,
    ): List<FieldCoverage> = listOfNotNull(
        channel.result(), commentator.result(), referee.result(), venue.result(),
    )

    private fun analyzeCenter(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = mutableListOf<JSONObject>()
        if (root is JSONArray) {
            for (i in 0 until root.length()) root.optJSONObject(i)?.let { rows += it }
        } else if (root is JSONObject) {
            val arr = root.optJSONArray("matches") ?: root.optJSONArray("games") ?: root.optJSONArray("items")
            if (arr != null) {
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { rows += it }
            } else {
                val map = root.optJSONObject("matches") ?: root
                val names = map.keys()
                while (names.hasNext()) {
                    val key = names.next()
                    if (key in setOf("updated_at", "generated_at", "count", "source", "meta")) continue
                    val item = map.optJSONObject(key)
                    if (item != null) rows += item
                }
            }
        }
        val keys = LinkedHashMap<String, String>()
        val covChannel = Counter("قناة")
        val covCommentator = Counter("معلق")
        val covReferee = Counter("حكم")
        val covVenue = Counter("ملعب")
        val covScore = Counter("نتيجة")
        val gaps = mutableListOf<MatchGap>()
        rows.forEach { item ->
            val home = text(item, "home_ar", "home", "home_name")
            val away = text(item, "away_ar", "away", "away_name")
            val name = "${home ?: "؟"} × ${away ?: "؟"}"
            val kickoff = text(item, "kickoff", "date", "utc", "start_time")
            val key = keyOf(item, home ?: "", away ?: "", kickoff)
            keys[key] = name
            val hasScore = intOrNull(item, "home_score", "score_home") != null &&
                intOrNull(item, "away_score", "score_away") != null
            covChannel.add(hasChannel(item))
            covCommentator.add(hasCommentator(item))
            covReferee.add(text(item, "referee_ar", "referee", "ref") != null)
            covVenue.add(text(item, "venue_ar", "venue", "stadium_ar", "stadium") != null)
            covScore.add(hasScore)
            val missing = mutableListOf<String>()
            if (!hasChannel(item)) missing += "قناة"
            if (!hasCommentator(item)) missing += "معلق"
            if (text(item, "referee_ar", "referee", "ref") == null) missing += "حكم"
            if (text(item, "venue_ar", "venue", "stadium_ar", "stadium") == null) missing += "ملعب"
            if (kickoff == null) missing += "تاريخ"
            if ((home != null && away != null && sameTeam(home, away)) ||
                intOrNull(item, "home_score", "score_home")?.let { it < 0 } == true ||
                intOrNull(item, "away_score", "score_away")?.let { it < 0 } == true
            ) {
                missing += "قيم مش منطقية"
            }
            if (missing.isNotEmpty()) {
                gaps += MatchGap(
                    key = key, name = name, competition = text(item, "competition_ar", "competition"),
                    date = kickoff, missing = missing, issues = emptyList(), source = spec.file,
                )
            }
        }
        if (rows.isEmpty()) issues += "مفيش مباريات في match_center (0 صف)"
        val coverage = listOfNotNull(
            covChannel.result(), covCommentator.result(), covReferee.result(),
            covVenue.result(), covScore.result(),
        )
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = rows.isNotEmpty(), missing = false,
            empty = rows.isEmpty(), rows = rows.size, bytes = bytes, ms = 0, extra = "",
            coverage = coverage, issues = issues, error = if (rows.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, gaps, keys, rows.size, rows.size)
    }

    private fun analyzeTicks(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        var rows = 0
        var countField: Int? = null
        var updated: String? = null
        if (root is JSONObject) {
            countField = intOrNull(root, "count")
            updated = text(root, "updated_at")
            val matches = root.optJSONObject("matches")
            val ticks = root.optJSONArray("ticks")
            rows = when {
                matches != null -> matches.length()
                ticks != null -> ticks.length()
                else -> 0
            }
        } else if (root is JSONArray) {
            rows = root.length()
        }
        if (countField != null && countField != rows) {
            issues += "count مكتوب $countField بس الموجود $rows"
        }
        if (rows == 0) issues += "مفيش تيكات دلوقتي (0 صف)" else if (updated == null) issues += "مفيش updated_at"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = true, missing = false, empty = false,
            rows = rows, bytes = bytes, ms = 0,
            extra = if (updated != null) "آخر تحديث $updated" else "",
            coverage = emptyList(),
            issues = if (countField != null && countField != rows) issues else issues.filter { it.contains("updated_at") },
            error = null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, rows)
    }

    private fun analyzeChannels(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = rowsOf(root, "channels", "items")
        val covName = Counter("اسم")
        val covFreq = Counter("قمر/تردد")
        var badFreq = 0
        rows.forEach { item ->
            val name = text(item, "name_ar", "name_en", "name")
            covName.add(name != null)
            val satellites = item.optJSONArray("satellites")
            val appOnly = item.optBoolean("app_only", false) || item.optBoolean("appOnly", false)
            var hasFreq = item.has("frequency") && !item.isNull("frequency")
            var invalid = false
            if (satellites != null) {
                for (i in 0 until satellites.length()) {
                    val s = satellites.optJSONObject(i) ?: continue
                    if (s.has("frequency") && !s.isNull("frequency")) {
                        hasFreq = true
                        val freq = doubleOrNull(s, "frequency")
                        if (freq != null && (freq < 3000.0 || freq > 13000.0)) invalid = true
                    }
                }
            }
            if (invalid) badFreq += 1
            covFreq.add(appOnly || hasFreq)
        }
        if (rows.isEmpty()) issues += "مفيش قنوات (0 صف)"
        if (badFreq > 0) issues += "$badFreq قناة بتردد مش منطقي"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = rows.isNotEmpty(), missing = false,
            empty = rows.isEmpty(), rows = rows.size, bytes = bytes, ms = 0, extra = "",
            coverage = listOfNotNull(covName.result(), covFreq.result()),
            issues = issues, error = if (rows.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, rows.size)
    }

    private fun analyzeIndex(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = rowsOf(root, "competitions", "items", "leagues")
        val covName = Counter("اسم")
        val covUpdated = Counter("آخر تحديث")
        rows.forEach { item ->
            covName.add(text(item, "name_ar", "competition", "name") != null)
            covUpdated.add(text(item, "updated_at") != null)
        }
        if (rows.isEmpty()) issues += "الفهرس فاضي (0 بطولة)"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = rows.isNotEmpty(), missing = false,
            empty = rows.isEmpty(), rows = rows.size, bytes = bytes, ms = 0, extra = "",
            coverage = listOfNotNull(covName.result(), covUpdated.result()),
            issues = issues, error = if (rows.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, rows.size)
    }

    private fun analyzeNews(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = rowsOf(root, "items", "news")
        val covTitle = Counter("عنوان")
        val covLink = Counter("رابط")
        val covSource = Counter("مصدر")
        val covTime = Counter("وقت")
        var emptyTitle = 0
        rows.forEach { item ->
            val title = text(item, "title", "headline")
            covTitle.add(title != null)
            if (title == null) emptyTitle += 1
            covLink.add(text(item, "url", "link") != null)
            covSource.add(text(item, "source", "channel") != null)
            covTime.add(text(item, "published_at", "date", "time") != null)
        }
        if (rows.isEmpty()) issues += "مفيش أخبار (0 صف)"
        if (emptyTitle > 0) issues += "$emptyTitle خبر من غير عنوان"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = rows.isNotEmpty(), missing = false,
            empty = rows.isEmpty(), rows = rows.size, bytes = bytes, ms = 0, extra = "",
            coverage = listOfNotNull(
                covTitle.result(), covLink.result(), covSource.result(), covTime.result(),
            ),
            issues = issues, error = if (rows.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, rows.size)
    }

    private fun analyzeClips(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val rows = rowsOf(root, "items", "clips", "goals")
        val covPlayer = Counter("لاعب")
        val covMinute = Counter("دقيقة")
        val covTeam = Counter("فريق")
        var badMinute = 0
        rows.forEach { item ->
            covPlayer.add(text(item, "player_ar", "player", "player_name") != null)
            val minute = intOrNull(item, "minute")
            covMinute.add(minute != null)
            if (minute != null && (minute < 0 || minute > 130)) badMinute += 1
            covTeam.add(text(item, "team", "home_ar", "team_ar") != null)
        }
        if (rows.isEmpty()) issues += "مفيش كليبات (0 صف)"
        if (badMinute > 0) issues += "$badMinute هدف بدقيقة مش منطقية"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = rows.isNotEmpty(), missing = false,
            empty = rows.isEmpty(), rows = rows.size, bytes = bytes, ms = 0, extra = "",
            coverage = listOfNotNull(covPlayer.result(), covMinute.result(), covTeam.result()),
            issues = issues, error = if (rows.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, rows.size)
    }

    private fun analyzeTeams(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val teams = mutableListOf<JSONObject>()
        if (root is JSONObject) {
            val names = root.keys()
            while (names.hasNext()) {
                val name = names.next()
                val item = root.optJSONObject(name)
                if (item != null) teams += item
            }
        }
        val covName = Counter("اسم عربي")
        val covTable = Counter("جدول")
        val covForm = Counter("فورمة")
        teams.forEach { item ->
            covName.add(text(item, "name_ar", "name") != null)
            covTable.add(item.optJSONObject("table") != null || item.optJSONObject("standing") != null)
            covForm.add(text(item, "form") != null || item.optJSONObject("recent_10") != null)
        }
        if (teams.isEmpty()) issues += "مفيش فرق (0 فريق)"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = teams.isNotEmpty(), missing = false,
            empty = teams.isEmpty(), rows = teams.size, bytes = bytes, ms = 0,
            extra = "${teams.size} فريق",
            coverage = listOfNotNull(covName.result(), covTable.result(), covForm.result()),
            issues = issues, error = if (teams.isEmpty()) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, teams.size)
    }

    private fun analyzeSquads(spec: Spec, root: Any?, bytes: Long, issues: MutableList<String>): Analysis {
        val covName = Counter("اسم لاعب")
        val covPosition = Counter("مركز")
        val covNumber = Counter("رقم")
        val covImage = Counter("صورة")
        var players = 0
        var teams = 0
        if (root is JSONObject) {
            val teamNames = root.keys()
            while (teamNames.hasNext()) {
                val team = teamNames.next()
                val array = root.optJSONArray(team) ?: continue
                teams += 1
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    players += 1
                    covName.add(text(item, "name_ar", "name") != null)
                    covPosition.add(text(item, "position", "position_ar") != null)
                    covNumber.add(intOrNull(item, "number", "shirt_number") != null)
                    covImage.add(text(item, "image", "photo") != null)
                }
            }
        }
        if (players == 0) issues += "مفيش لاعبين (0 صف)"
        val report = FileReport(
            spec.id, spec.title, spec.file, ok = players > 0, missing = false,
            empty = players == 0, rows = players, bytes = bytes, ms = 0,
            extra = "$teams فريق",
            coverage = listOfNotNull(
                covName.result(), covPosition.result(), covNumber.result(), covImage.result(),
            ),
            issues = issues, error = if (players == 0) "فاضي" else null,
        )
        return Analysis(report, emptyList(), LinkedHashMap(), 0, players)
    }

    // -------------------------------------------------------------- الحقول

    private fun hasChannel(item: JSONObject): Boolean {
        if (text(item, "channel", "channel_ar", "channel_en", "platform", "platform_ar") != null) return true
        val channels = item.optJSONArray("channels") ?: item.optJSONArray("tv") ?: return false
        return channels.length() > 0
    }

    private fun hasCommentator(item: JSONObject): Boolean {
        if (text(item, "commentator", "commentator_ar", "comment") != null) return true
        val list = item.optJSONArray("commentators")
        if (list != null && list.length() > 0) return true
        val channels = item.optJSONArray("channels")
        if (channels != null) {
            for (i in 0 until channels.length()) {
                val c = channels.optJSONObject(i) ?: continue
                if (text(c, "commentator", "commentator_ar") != null) return true
            }
        }
        return false
    }

    private fun sameTeam(a: String?, b: String?): Boolean {
        val left = normalize(a)
        val right = normalize(b)
        return left.isNotEmpty() && left == right
    }

    private fun normalize(raw: String?): String {
        if (raw == null) return ""
        return raw.trim().lowercase(Locale.ROOT)
            .replace("ال", "")
            .filter { it.isLetterOrDigit() }
    }

    private fun keyOf(item: JSONObject, home: String, away: String, kickoff: String?): String {
        val id = text(item, "game_id", "gameId", "id", "match_id", "matchId")
        if (id != null && id.isNotEmpty()) return "id:$id"
        return "m:${normalize(home)}|${normalize(away)}|${kickoff.orEmpty().take(10)}"
    }

    private fun text(item: JSONObject, vararg keys: String): String? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            val value = item.opt(key)
            if (value == null || value == JSONObject.NULL) continue
            val raw = value.toString().trim()
            if (raw.isEmpty() || raw == "null" || raw == "—" || raw == "-") continue
            return raw
        }
        return null
    }

    private fun intOrNull(item: JSONObject, vararg keys: String): Int? {
        for (key in keys) {
            if (!item.has(key) || item.isNull(key)) continue
            when (val value = item.opt(key)) {
                is Number -> return value.toInt()
                is String -> value.trim().toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun doubleOrNull(item: JSONObject, key: String): Double? {
        if (!item.has(key) || item.isNull(key)) return null
        return when (val value = item.opt(key)) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
            else -> null
        }
    }

    // -------------------------------------------------------------- التحميل

    private suspend fun load(file: String, fresh: Boolean): Loaded {
        val start = System.currentTimeMillis()
        val cached = withContext(Dispatchers.IO) {
            runCatching { DataCache.read(file) }.getOrNull()
        }
        if (!fresh && !cached.isNullOrBlank()) {
            return Loaded(cached, cached = true, ms = 0, error = null)
        }
        val fetched = withContext(Dispatchers.IO) { download(BASE_URL + file) }
        if (fetched != null) {
            withContext(Dispatchers.IO) { runCatching { DataCache.write(file, fetched) } }
            return Loaded(fetched, cached = false, ms = System.currentTimeMillis() - start, error = null)
        }
        if (!cached.isNullOrBlank()) {
            return Loaded(cached, cached = true, ms = System.currentTimeMillis() - start, error = null)
        }
        return Loaded(null, cached = false, ms = System.currentTimeMillis() - start, error = "مفيش اتصال")
    }

    private suspend fun download(link: String): String? = NetGate.limit {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(link).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV-SelfCheck")
            }
            if (connection.responseCode !in 200..299) {
                null
            } else {
                connection.inputStream.bufferedReader().use { it.readText() }
            }
        } catch (error: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    // -------------------------------------------------------------- التقارير

    fun reportJson(report: Report): String {
        val root = JSONObject()
        root.put("app", "Espi TV")
        root.put("generated_at", stamp(report.generatedAt))
        root.put("generated_at_ms", report.generatedAt)
        root.put("files_ok", report.filesOk)
        root.put("files_bad", report.filesBad)
        root.put("total_issues", report.totalIssues)
        root.put("total_matches_checked", report.totalMatchesChecked)
        root.put("matches_with_gaps", report.matchesWithGaps)
        root.put("fixtures_count", report.fixturesCount)
        root.put("match_center_count", report.centerCount)
        root.put("missing_in_center", report.missingInCenter)
        root.put("extra_in_center", report.extraInCenter)

        val filesArray = JSONArray()
        report.files.forEach { file ->
            val obj = JSONObject()
            obj.put("id", file.id)
            obj.put("title", file.title)
            obj.put("file", file.file)
            obj.put("ok", file.ok)
            obj.put("passed", file.passed)
            obj.put("missing", file.missing)
            obj.put("empty", file.empty)
            obj.put("rows", file.rows)
            obj.put("bytes", file.bytes)
            obj.put("extra", file.extra)
            obj.put("error", file.error ?: JSONObject.NULL)
            val cov = JSONArray()
            file.coverage.forEach { c ->
                cov.put(
                    JSONObject()
                        .put("label", c.label)
                        .put("present", c.present)
                        .put("total", c.total)
                        .put("percent", c.percent),
                )
            }
            obj.put("coverage", cov)
            val issues = JSONArray()
            file.issues.forEach { issues.put(it) }
            obj.put("issues", issues)
            filesArray.put(obj)
        }
        root.put("files", filesArray)

        val matchArray = JSONArray()
        report.matches.forEach { gap ->
            val missing = JSONArray()
            gap.missing.forEach { missing.put(it) }
            val issues = JSONArray()
            gap.issues.forEach { issues.put(it) }
            matchArray.put(
                JSONObject()
                    .put("key", gap.key)
                    .put("name", gap.name)
                    .put("competition", gap.competition ?: JSONObject.NULL)
                    .put("date", gap.date ?: JSONObject.NULL)
                    .put("source", gap.source)
                    .put("missing", missing)
                    .put("issues", issues),
            )
        }
        root.put("matches", matchArray)

        val cross = JSONArray()
        report.crossIssues.forEach { cross.put(it) }
        root.put("cross_issues", cross)
        return root.toString(2)
    }

    fun reportCsv(report: Report): String {
        val out = StringBuilder()
        fun line(vararg cells: String) {
            out.append(cells.joinToString(separator = ",") { cell ->
                val clean = cell.replace("\"", "\"\"")
                if (clean.contains(',') || clean.contains('\n') || clean.contains('"')) {
                    "\"$clean\""
                } else {
                    clean
                }
            })
            out.append('\n')
        }
        line("النوع", "الملف", "الحالة", "عدد الصفوف", "الحقل", "التغطية", "المشكلة")
        report.files.forEach { file ->
            val status = if (file.passed) "ناجح" else "فيه مشكلة"
            if (file.coverage.isEmpty()) {
                line("ملف", file.file, status, file.rows.toString(), "", "", file.issues.joinToString(" | "))
            } else {
                file.coverage.forEachIndexed { index, cov ->
                    line(
                        "ملف",
                        file.file,
                        status,
                        file.rows.toString(),
                        cov.label,
                        "${cov.percent}% (${cov.present}/${cov.total})",
                        if (index == 0) file.issues.joinToString(" | ") else "",
                    )
                }
            }
        }
        report.crossIssues.forEach { issue ->
            line("مقارنة", "fixtures × match_center", "", "", "", "", issue)
        }
        line("مباراة", "المباراة", "البطولة", "التاريخ", "الحقول الناقصة", "مشاكل", "المصدر")
        report.matches.forEach { gap ->
            line(
                "مباراة",
                gap.name,
                gap.competition.orEmpty(),
                gap.date.orEmpty(),
                gap.missing.joinToString(" | "),
                gap.issues.joinToString(" | "),
                gap.source,
            )
        }
        return out.toString()
    }

    fun saveReport(context: android.content.Context, name: String, text: String): String? = runCatching {
        val dir = java.io.File(context.filesDir, "reports")
        if (!dir.isDirectory) dir.mkdirs()
        val target = java.io.File(dir, name)
        target.writeText(text)
        target.absolutePath
    }.getOrNull()

    fun stamp(millis: Long): String = runCatching {
        SimpleDateFormat("d MMM yyyy HH:mm", Locale.US).format(Date(millis))
    }.getOrDefault("مش متاح")

    fun fileStamp(millis: Long): String = runCatching {
        SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(millis))
    }.getOrDefault("selfcheck")
}
