package com.saqoula.tv.data

import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.76.0 — أهداف المباريات كفيديو.
 *
 * الملف اللي بيغذّي الشاشة هو `docs/data/goal_clips.json` (بيتجمّع من قنوات
 * تيليجرام)، وكل هدف فيه:
 * id, match_id, game_id, team, team_en, home_ar, away_ar, opponent, player_ar,
 * player_en, minute, post_url, media_url, thumb, published_at, date, channel.
 *
 * - التطبيق بيقرا الملف من نفس مصدر باقي البيانات (raw على main)، وبيحفظه في
 *   DataCache فيشتغل من غير نت بعد أول تحميل.
 * - لو الملف مش موجود خالص (لسه بيتجمع) التطبيق بيكمل عادي: قايمة فاضية،
 *   والشاشات بتقول «مفيش فيديو للهدف ده لسه» بدل أي زرار ميت.
 * - مفيش أي مكتبة جديدة: HttpURLConnection + org.json بس.
 */
data class GoalClip(
    val id: String,
    val gameId: String? = null,
    val matchId: String? = null,
    /** 0.90.20: match_key من ملف الأهداف (365-<gameId> أو tg-…). */
    val matchKey: String? = null,
    /** طرفي المباراة زي ما القناة كتبتهم — أساس الربط الصح. */
    val homeAr: String? = null,
    val awayAr: String? = null,
    /** الفريق اللي سجل (أو صاحب الهدف). */
    val team: String? = null,
    val teamEn: String? = null,
    val playerAr: String? = null,
    val playerEn: String? = null,
    val minute: Int? = null,
    val postUrl: String? = null,
    val mediaUrl: String? = null,
    val thumb: String? = null,
    val publishedAt: String? = null,
    /** يوم المباراة لو القناة كتبته (date / match_date / kickoff). */
    val matchDate: String? = null,
    val channel: String? = null,
    /** 0.90.17: كل مصادر التشغيل بالترتيب: media_url ← sources[] ← alternatives[] ← telegram_link. */
    val sourceUrls: List<String> = emptyList(),
) {

    /** أول لينك صالح للتشغيل. */
    val videoUrl: String? get() = playbackUrls.firstOrNull()

    /** كل اللينكات اللي المشغّل يجرّبها بالترتيب لحد ما واحد يشتغل. */
    val playbackUrls: List<String>
        get() = (listOfNotNull(mediaUrl?.trim()?.takeIf { it.isNotEmpty() }) + sourceUrls)
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()

    val playable: Boolean get() = playbackUrls.isNotEmpty()

    /**
     * مفتاح منع التكرار اللي طلبه صاحب المشروع: الفريق + الدقيقة + اللاعب.
     * مش «أول هدف في الدقيقة» — لو دقيقتين بنفس الفريق وفيهم لاعبين مختلفين
     * الاتنين بيفضلوا.
     */
    val dedupeKey: String
        get() = listOf(
            normalizeArabic(team ?: teamEn),
            minute?.toString().orEmpty(),
            normalizeArabic(playerAr ?: playerEn),
        ).joinToString("|")

    /** السطر اللي في شريط المشغّل: «هدف: اللاعب (د 12) — الفريق». */
    fun titleLine(): String {
        val player = playerAr?.trim()?.takeIf { it.isNotEmpty() }
            ?: playerEn?.trim()?.takeIf { it.isNotEmpty() }
            ?: "هدف"
        val minutePart = minute?.let { " (د $it)" }.orEmpty()
        val teamPart = (team ?: teamEn)?.trim().orEmpty()
        return if (teamPart.isEmpty()) {
            "هدف: $player$minutePart"
        } else {
            "هدف: $player$minutePart — $teamPart"
        }
    }
}

/** قراءة goal_clips.json بأي شكل من الأشكال اللي ممكن تيجي بيها. */
object GoalClipsFeed {

    fun parse(text: String): List<GoalClip> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("items")
                ?: root.optJSONArray("clips")
                ?: root.optJSONArray("goals")
                ?: return emptyList()
        }
        val clips = mutableListOf<GoalClip>()
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            clipFrom(entry, index)?.let { clips += it }
        }
        return clips
    }

    private fun clipFrom(item: JSONObject, index: Int): GoalClip? {
        val media = textOf(item, "media_url", "media_cdn", "video_url", "video", "file", "mp4")
        val post = textOf(item, "post_url", "link", "url", "permalink")
        val telegram = textOf(item, "telegram_link")
        val playerAr = textOf(item, "player_ar", "scorer_ar", "player", "title")
        val playerEn = textOf(item, "player_en", "scorer_en", "player_name_en")
        val allSources = (urlsFrom(item.optJSONArray("sources")) +
            urlsFrom(item.optJSONArray("alternatives")) +
            listOfNotNull(telegram, post)).distinct()
        if (media == null && allSources.isEmpty()) return null
        if (playerAr == null && playerEn == null) return null
        val rawId = textOf(item, "id", "clip_id")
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
            matchKey = rawMatchKey,
            homeAr = textOf(item, "home_ar", "home", "team_home_ar"),
            awayAr = textOf(item, "away_ar", "away", "team_away_ar"),
            team = textOf(item, "team", "team_ar", "teamAr", "team_name_ar"),
            teamEn = textOf(item, "team_en", "teamEn", "team_name_en"),
            playerAr = playerAr,
            playerEn = playerEn,
            minute = intOf(item, "minute", "min", "minute_label"),
            postUrl = post,
            mediaUrl = media,
            thumb = textOf(item, "thumb", "thumbnail", "image", "player_image"),
            publishedAt = textOf(item, "published_at", "publishedAt", "created_at"),
            matchDate = textOf(item, "date", "match_date", "matchDate", "kickoff", "kickoff_at"),
            channel = textOf(item, "channel", "channel_name", "source"),
            sourceUrls = allSources,
        )
    }

    /** يستخرج اللينكات من مصفوفة فيها نصوص أو كائنات {url/…}. */
    private fun urlsFrom(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until array.length()) {
            when (val value = array.opt(i)) {
                is String -> value.trim().takeIf { it.startsWith("http") }?.let { out += it }
                is JSONObject -> {
                    val url = textOf(value, "url", "media_url", "url_media", "file", "src", "link")
                    if (url != null && url.startsWith("http")) out += url
                }
            }
        }
        return out
    }

    private fun textOf(item: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (item.has(key) && !item.isNull(key)) {
                val value = item.optString(key).trim()
                if (value.isNotEmpty() && value != "null") return value
            }
        }
        return null
    }

    private fun intOf(item: JSONObject, vararg keys: String): Int? {
        keys.forEach { key ->
            if (item.has(key) && !item.isNull(key)) {
                val raw = item.optString(key).trim()
                if (raw.isNotEmpty()) {
                    raw.toIntOrNull()?.let { return it }
                    Regex("[0-9]{1,3}").find(raw)?.value?.toIntOrNull()?.let { return it }
                }
            }
        }
        return null
    }
}

/**
 * تحميل goal_clips.json: الذاكرة ← الشبكة ← آخر نسخة على القرص ← قايمة فاضية.
 * القايمة الفاضية بتتكاش برضه (دقيقة) عشان الشاشات ما تعملش طلب شبكة مع كل تنقل.
 */
object GoalClipsRepository {

    private const val FILE = "goal_clips.json"
    private const val BASE_URL = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val TIMEOUT_MS = 8_000
    private const val RECENT_TTL_MS = 60_000L

    @Volatile
    private var cached: List<GoalClip> = emptyList()

    @Volatile
    private var cachedAt: Long = 0L

    @Volatile
    private var loadedOnce: Boolean = false

    /** القايمة اللي في الذاكرة من غير أي شبكة. */
    fun peek(): List<GoalClip> = cached

    suspend fun all(force: Boolean = false): List<GoalClip> {
        val now = System.currentTimeMillis()
        if (!force && loadedOnce && now - cachedAt < RECENT_TTL_MS) return cached

        val fresh = download()
        if (fresh != null) {
            cached = fresh
            cachedAt = now
            loadedOnce = true
            return fresh
        }

        val saved = withContext(Dispatchers.IO) { runCatching { DataCache.read(FILE) }.getOrNull() }
        if (!saved.isNullOrBlank()) {
            val parsed = runCatching { GoalClipsFeed.parse(saved) }.getOrNull()
            if (parsed != null) {
                cached = parsed
                cachedAt = now
                loadedOnce = true
                return parsed
            }
        }

        cached = emptyList()
        cachedAt = now
        loadedOnce = true
        return emptyList()
    }

    /** بيرجع null لما الملف مش موجود أو الشبكة فشلت — والكاش هو اللي بيكمل. */
    private suspend fun download(): List<GoalClip>? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(BASE_URL + FILE).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "SaqoulaTV")
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val clips = runCatching { GoalClipsFeed.parse(body) }.getOrNull()
            if (clips != null) {
                runCatching { DataCache.write(FILE, body) }
            }
            clips
        } catch (error: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * ربط الهدفة بالمباراة الصح والفريق الصح واللاعب الصح.
 *
 * الترتيب:
 * 1) game_id لو موجود (أقوى دليل).
 * 2) وإلا: طرفي المباراة (أو الفريق لو الطرفين مش مكتوبين) مطبّعين + نفس اليوم ± يوم،
 *    وبعدين الدقيقة في الهدف الواحد.
 * 3) اللاعب: تشابه عربي ≥ 0.85، وإلا الاسم الإنجليزي.
 * 4) منع التكرار بمفتاح (الفريق + الدقيقة + اللاعب).
 *
 * 0.76.0: لو القناة كتبت طرفي المباراة (home_ar / away_ar) الاتنين لازم يطابقوا
 * — عشان هدف في مباراة مش موجوده في fixtures.json ما يتربطش بمباراة تانية
 * لنفس الفريق في نفس اليوم.
 */
object GoalLink {

    private val EGYPT: ZoneId = ZoneId.of("Africa/Cairo")

    const val PLAYER_MATCH = 0.85

    /** كل أهداف مباراة واحدة. */
    fun forFixture(
        clips: List<GoalClip>,
        gameId: String?,
        teamNames: List<String>,
        kickoff: String?,
    ): List<GoalClip> {
        if (clips.isEmpty()) return emptyList()
        val id = gameId?.trim().orEmpty()
        if (id.isNotEmpty()) {
            val prefixed = "365-$id"
            val byId = clips.filter { clip ->
                clip.gameId == id || clip.matchId == id ||
                    clip.matchKey == id || clip.matchKey == prefixed ||
                    clip.matchId == prefixed
            }
            if (byId.isNotEmpty()) return sortAndDedupe(byId)
        }
        val matchDay = dayOf(kickoff) ?: return emptyList()
        val names = teamNames.filter { it.isNotBlank() }
        if (names.isEmpty()) return emptyList()
        val byTeamAndDay = clips.filter { clip ->
            val clipDay = clipDayOf(clip)
            val sameDay = clipDay != null &&
                abs(ChronoUnit.DAYS.between(clipDay, matchDay)) <= 1L
            sameDay && fixtureFits(clip, names)
        }
        return sortAndDedupe(byTeamAndDay)
    }

    /** كليب بمباراة (زي الخبر): نفس الشكل لكن من غير يوم. */
    fun fixtureClips(clips: List<GoalClip>, teamNames: List<String>): List<GoalClip> {
        val names = teamNames.filter { it.isNotBlank() }
        if (clips.isEmpty() || names.isEmpty()) return emptyList()
        return sortAndDedupe(clips.filter { clip -> fixtureFits(clip, names) })
    }

    /**
     * الهدف بيخص المباراة لو طرفي المباراة اللي في الكليب الاتنين موجودين في
     * أسماء المباراة. ولو الكليب فيه فريق واحد بس، بنقبل الفريق ده لوحده.
     */
    private fun fixtureFits(clip: GoalClip, names: List<String>): Boolean {
        val sides = listOfNotNull(clip.homeAr, clip.awayAr).filter { it.isNotBlank() }
        if (sides.size >= 2) {
            return sides.all { side -> names.any { name -> sameTeam(side, name) } }
        }
        val singles = listOfNotNull(clip.team, clip.teamEn, clip.homeAr, clip.awayAr)
        return singles.any { candidate -> names.any { name -> sameTeam(candidate, name) } }
    }

    /** الهدف الواحد جوه مباراة: الفريق + الدقيقة (± 1) + اللاعب بالتشابه. */
    fun clipFor(
        clips: List<GoalClip>,
        teamName: String?,
        minute: Int?,
        playerName: String?,
    ): GoalClip? {
        if (clips.isEmpty()) return null
        val sameMinute = clips.filter { clip ->
            minute == null || clip.minute == null || abs(clip.minute - minute) <= 1
        }
        if (sameMinute.isEmpty()) return null
        val sameTeamClips = sameMinute.filter { clip ->
            sameTeam(clip.team ?: clip.teamEn, teamName)
        }
        val pool = if (sameTeamClips.isNotEmpty()) sameTeamClips else sameMinute
        val byName = pool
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
    }

    /** خبر فيه نفس لينك بوست الهدف. */
    fun clipForLink(clips: List<GoalClip>, link: String?): GoalClip? {
        val target = normalizeLink(link) ?: return null
        val exact = clips.firstOrNull { normalizeLink(it.postUrl) == target }
        if (exact != null) return exact
        return clips.firstOrNull { clip ->
            val post = normalizeLink(clip.postUrl) ?: return@firstOrNull false
            post.length > 12 && target.length > 12 && (post.contains(target) || target.contains(post))
        }
    }

    /** نفس مفتاح (الفريق + الدقيقة + اللاعب) = هدف واحد مهما اتكرر في كذا قناة. */
    fun dedupe(clips: List<GoalClip>): List<GoalClip> {
        val seen = LinkedHashMap<String, GoalClip>()
        clips.forEach { clip ->
            val key = clip.dedupeKey
            val kept = seen[key]
            seen[key] = when {
                kept == null -> clip
                kept.playable && !clip.playable -> kept
                !kept.playable && clip.playable -> clip
                else -> kept
            }
        }
        return seen.values.toList()
    }

    fun sortAndDedupe(clips: List<GoalClip>): List<GoalClip> =
        dedupe(clips).sortedBy { it.minute ?: Int.MAX_VALUE }

    /** نسبة تشابه الاسم العربي (أو الإنجليزي لو العربي مش متاح). */
    fun playerSimilarity(clip: GoalClip, playerName: String?): Double {
        val arabic = nameSimilarity(clip.playerAr, playerName)
        if (arabic >= PLAYER_MATCH) return arabic
        val english = nameSimilarity(clip.playerEn, playerName)
        return max(arabic, english)
    }

    fun sameTeam(first: String?, second: String?): Boolean {
        val a = normalizeArabic(first)
        val b = normalizeArabic(second)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val shorter = if (a.length <= b.length) a else b
        val longer = if (a.length <= b.length) b else a
        return shorter.length >= 4 && longer.contains(shorter)
    }

    fun dayOf(raw: String?): LocalDate? {
        val text = raw?.trim().orEmpty()
        if (text.length < 8) return null
        runCatching { OffsetDateTime.parse(text) }
            .getOrNull()
            ?.atZoneSameInstant(EGYPT)
            ?.toLocalDate()
            ?.let { return it }
        runCatching { java.time.Instant.parse(text) }
            .getOrNull()
            ?.atZone(EGYPT)
            ?.toLocalDate()
            ?.let { return it }
        runCatching { LocalDate.parse(text.take(10)) }.getOrNull()?.let { return it }
        return null
    }

    fun clipDayOf(clip: GoalClip): LocalDate? =
        dayOf(clip.matchDate) ?: dayOf(clip.publishedAt)

    private fun normalizeLink(link: String?): String? {
        val text = link?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return text.substringBefore('#').substringBefore('?').trimEnd('/').lowercase()
    }
}

/** هدف جاي مع خبر (news.json) — فيديو مباشر والزرار بيشغّله على طول. */
fun NewsGoal.asClip(title: String, link: String?): GoalClip? {
    val media = mediaUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return GoalClip(
        id = "news-" + abs((link ?: title).hashCode()),
        gameId = gameId,
        matchId = matchId,
        team = team,
        teamEn = teamEn,
        playerAr = playerAr,
        playerEn = playerEn,
        minute = minute,
        postUrl = link ?: postUrl,
        mediaUrl = media,
        thumb = thumb,
        publishedAt = null,
        matchDate = null,
        channel = null,
    )
}

/**
 * تطبيع الاسم العربي للمقارنة: شيل التشكيل والتطويل، ووحّد الألف والهمزة
 * والتاء المربوطة والياء، وشيل «ال» من أول الكلمات الطويلة.
 */
fun normalizeArabic(raw: String?): String {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return ""
    val builder = StringBuilder(text.length)
    text.forEach { char ->
        when (char) {
            in '\u064B'..'\u0652', '\u0670', '\u0640' -> Unit
            'أ', 'إ', 'آ', 'ٱ', 'ا' -> builder.append('ا')
            'ة' -> builder.append('ه')
            'ى', 'ي', 'ئ' -> builder.append('ي')
            'ؤ', 'و' -> builder.append('و')
            'گ' -> builder.append('ك')
            'ژ' -> builder.append('ز')
            'چ' -> builder.append('ج')
            'پ' -> builder.append('ب')
            else -> {
                if (char.isLetterOrDigit()) {
                    builder.append(char.lowercaseChar())
                } else if (char == ' ' || char == '-' || char == '_') {
                    builder.append(' ')
                }
            }
        }
    }
    val words = builder.toString()
        .replace(Regex("\\s+"), " ")
        .trim()
        .split(' ')
        .map { word ->
            if (word.length > 3 && word.startsWith("ال")) word.substring(2) else word
        }
    return words.joinToString(" ").trim()
}

/** تشابه الاسمين 0..1 (مسافة ليفنشتاين على النص المطبّع). */
fun nameSimilarity(first: String?, second: String?): Double {
    val a = normalizeArabic(first)
    val b = normalizeArabic(second)
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    val longest = max(a.length, b.length)
    if (longest == 0) return 0.0
    val distance = levenshtein(a, b)
    return (1.0 - distance.toDouble() / longest.toDouble()).coerceIn(0.0, 1.0)
}

private fun levenshtein(first: String, second: String): Int {
    if (first == second) return 0
    if (first.isEmpty()) return second.length
    if (second.isEmpty()) return first.length
    var previous = IntArray(second.length + 1) { it }
    var current = IntArray(second.length + 1)
    for (i in 1..first.length) {
        current[0] = i
        for (j in 1..second.length) {
            val cost = if (first[i - 1] == second[j - 1]) 0 else 1
            current[j] = minOf(
                current[j - 1] + 1,
                previous[j] + 1,
                previous[j - 1] + cost,
            )
        }
        val swap = previous
        previous = current
        current = swap
    }
    return previous[second.length]
}
