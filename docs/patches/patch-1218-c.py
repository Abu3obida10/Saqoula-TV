import os, re, json

root = 'app/src/main/java/com/saqoula/tv'
log = []

MATCH_CENTER_KT = r'''package com.saqoula.tv.data

import com.saqoula.tv.net.NetGate
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** هدف واحد من مركز المباراة (match_center.json). */
data class MatchCenterGoal(
    val player: String,
    val minute: Int?,
    val photo: String?,
    val type: String?,
)

/** مباراة واحدة من مركز المباراة: كل الحقول العامة اللي الوركر بيجمعها. */
data class MatchCenterEntry(
    val matchKey: String,
    val legacyKeys: List<String>,
    val homeAr: String?,
    val awayAr: String?,
    val kickoffUtc: String?,
    val status: String?,
    val minute: Int?,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val competitionAr: String?,
    val channelAr: String?,
    val channelAlt: String?,
    val channelOthers: List<String>,
    val commentatorAr: String?,
    val stadiumAr: String?,
    val refereeAr: String?,
    val roundAr: String?,
    val channelApp: Boolean,
    val goalsHome: List<MatchCenterGoal>,
    val goalsAway: List<MatchCenterGoal>,
) {
    val allKeys: List<String> get() = listOf(matchKey) + legacyKeys

    val channelNames: List<String>
        get() = (listOfNotNull(channelAr, channelAlt) + channelOthers)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
}

/** قراءة match_center.json — 880 مباراة بكل تفاصيلها (قناة/معلق/ملعب/حكم/أهداف). */
object MatchCenterRepository {

    fun parse(text: String): List<MatchCenterEntry> {
        if (text.isBlank()) return emptyList()
        val root = runCatching { JSONObject(text.trim()) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("matches") ?: return emptyList()
        val entries = ArrayList<MatchCenterEntry>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            entryFrom(item)?.let { entries += it }
        }
        return entries
    }

    private fun entryFrom(item: JSONObject): MatchCenterEntry? {
        val key = textOrNull(item, "match_key") ?: return null
        val legacy = arrayOfStrings(item.optJSONArray("legacy_keys"))
        val scorers = item.optJSONObject("scorers")
        val channelApp = when (val raw = item.opt("channel_app")) {
            null -> false
            is Boolean -> raw
            is JSONObject -> true
            is String -> raw.trim().isNotEmpty() && raw.trim() != "null"
            else -> false
        }
        return MatchCenterEntry(
            matchKey = key,
            legacyKeys = legacy,
            homeAr = textOrNull(item, "home_ar"),
            awayAr = textOrNull(item, "away_ar"),
            kickoffUtc = textOrNull(item, "kickoff_utc"),
            status = textOrNull(item, "status"),
            minute = intOrNull(item, "minute"),
            scoreHome = intOrNull(item, "score_home") ?: item.optJSONObject("score")?.let { intOrNull(it, "home") },
            scoreAway = intOrNull(item, "score_away") ?: item.optJSONObject("score")?.let { intOrNull(it, "away") },
            competitionAr = textOrNull(item, "competition_ar"),
            channelAr = textOrNull(item, "channel_ar"),
            channelAlt = textOrNull(item, "channel_alt"),
            channelOthers = namesFrom(item.opt("channel_others")),
            commentatorAr = textOrNull(item, "commentator_ar"),
            stadiumAr = textOrNull(item, "stadium_ar"),
            refereeAr = textOrNull(item, "referee_ar"),
            roundAr = textOrNull(item, "round_ar"),
            channelApp = channelApp,
            goalsHome = goalsFrom(scorers?.optJSONArray("home")),
            goalsAway = goalsFrom(scorers?.optJSONArray("away")),
        )
    }

    private fun goalsFrom(array: JSONArray?): List<MatchCenterGoal> {
        if (array == null) return emptyList()
        val result = ArrayList<MatchCenterGoal>()
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index) ?: continue
            val player = textOrNull(row, "player_ar", "player", "name") ?: continue
            val type = textOrNull(row, "type")
            if (type != null && type !in setOf("goal", "penalty", "own_goal", "penalty_goal")) {
                continue
            }
            result += MatchCenterGoal(
                player = player,
                minute = intOrNull(row, "minute"),
                photo = textOrNull(row, "photo", "image"),
                type = type,
            )
        }
        return result
    }

    private fun arrayOfStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val values = ArrayList<String>()
        for (index in 0 until array.length()) {
            val raw = array.optString(index).trim()
            if (raw.isNotEmpty()) values += raw
        }
        return values
    }

    private fun namesFrom(raw: Any?): List<String> = when (raw) {
        null, JSONObject.NULL -> emptyList()
        is JSONArray -> {
            val names = ArrayList<String>()
            for (index in 0 until raw.length()) {
                val value = raw.opt(index)
                when (value) {
                    is String -> value.trim().takeIf { it.isNotEmpty() }?.let { names += it }
                    is JSONObject -> textOrNull(value, "name_ar", "name", "channel")?.let { names += it }
                }
            }
            names
        }
        is String -> raw.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    private fun intOrNull(item: JSONObject, key: String): Int? {
        if (!item.has(key) || item.isNull(key)) return null
        return when (val value = item.opt(key)) {
            is Int -> value
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull()
            else -> null
        }
    }

    private fun textOrNull(item: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            if (item.has(key) && !item.isNull(key)) {
                val value = item.optString(key).trim()
                if (value.isNotEmpty() && value != "null" && value != "—") return value
            }
        }
        return null
    }
}

/** فهرس بحث سريع: وقت الانطلاق ثم الفريقين ثم رقم المباراة. */
class MatchCenterIndex(private val entries: List<MatchCenterEntry>) {

    private val byMinute = HashMap<Long, MutableList<MatchCenterEntry>>()
    private val byTeams = HashMap<String, MutableList<MatchCenterEntry>>()
    private val byToken = HashMap<String, MutableList<MatchCenterEntry>>()

    init {
        entries.forEach { entry ->
            parseMillis(entry.kickoffUtc)?.let { millis ->
                val minute = millis / 60_000L
                listFor(byMinute, minute).add(entry)
                listFor(byMinute, minute - 1).add(entry)
                listFor(byMinute, minute + 1).add(entry)
            }
            val home = normalise(entry.homeAr)
            val away = normalise(entry.awayAr)
            if (home.isNotEmpty() && away.isNotEmpty()) {
                listFor(byTeams, "$home|$away").add(entry)
            }
            entry.allKeys.forEach { key ->
                key.split('|').forEach { raw ->
                    val token = raw.trim()
                    if (token.isEmpty()) return@forEach
                    if (Regex("\\d{4}-\\d{2}-\\d{2}").matches(token)) return@forEach
                    if (Regex("\\d{1,2}:\\d{2}").matches(token)) return@forEach
                    listFor(byToken, token).add(entry)
                }
            }
        }
    }

    fun find(fixture: Fixture): MatchCenterEntry? {
        val kickoffMillis = parseMillis(fixture.kickoff)
        val home = normalise(fixture.homeAr ?: fixture.home)
        val away = normalise(fixture.awayAr ?: fixture.away)

        val gameId = fixture.gameId?.trim().orEmpty()
        if (gameId.isNotEmpty()) {
            val candidates = byToken[gameId].orEmpty()
            pick(candidates, kickoffMillis, home, away)?.let { return it }
        }

        if (kickoffMillis != null) {
            val minute = kickoffMillis / 60_000L
            val candidates = byMinute[minute].orEmpty()
            pick(candidates, kickoffMillis, home, away)?.let { return it }
        }

        if (home.isNotEmpty() && away.isNotEmpty()) {
            val candidates = byTeams["$home|$away"].orEmpty()
            pick(candidates, kickoffMillis, home, away)?.let { return it }
        }

        if (gameId.isNotEmpty()) {
            byToken[gameId]?.firstOrNull()?.let { return it }
        }
        return null
    }

    private fun pick(
        candidates: List<MatchCenterEntry>,
        kickoffMillis: Long?,
        home: String,
        away: String,
    ): MatchCenterEntry? {
        if (candidates.isEmpty()) return null
        val sameTeams = candidates.filter { entry ->
            val eh = normalise(entry.homeAr)
            val ea = normalise(entry.awayAr)
            eh.isNotEmpty() && ea.isNotEmpty() && eh == home && ea == away
        }
        val pool = if (sameTeams.isNotEmpty()) sameTeams else candidates
        if (kickoffMillis == null) return pool.firstOrNull()
        return pool.minByOrNull { entry ->
            val millis = parseMillis(entry.kickoffUtc) ?: Long.MAX_VALUE
            kotlin.math.abs(millis - kickoffMillis)
        }
    }

    private fun listFor(map: HashMap<Long, MutableList<MatchCenterEntry>>, key: Long): MutableList<MatchCenterEntry> =
        map.getOrPut(key) { ArrayList() }

    private fun listFor(map: HashMap<String, MutableList<MatchCenterEntry>>, key: String): MutableList<MatchCenterEntry> =
        map.getOrPut(key) { ArrayList() }

    private fun normalise(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""
        val folded = buildString {
            text.forEach { ch ->
                when (ch) {
                    'أ', 'إ', 'آ', 'ا' -> append('ا')
                    'ى' -> append('ي')
                    'ة' -> append('ه')
                    else -> if (ch.isLetterOrDigit()) append(ch.lowercaseChar()) else append(' ')
                }
            }
        }
        val words = folded.split(' ').filter { it.isNotEmpty() }
        val joined = words.joinToString("")
        return if (joined.startsWith("ال") && joined.length > 3) joined.substring(2) else joined
    }

    private fun parseMillis(raw: String?): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        return runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
    }
}

/** تحميل match_center.json مرة كل 10 دقايق وربطه بالمباراة بالوقت والفريقين. */
object MatchCenterSource {

    private const val FILE = "match_center.json"
    private const val BASE_URL = "https://raw.githubusercontent.com/Abu3obida10/Saqoula-TV/main/docs/data/"
    private const val TTL_MS = 10 * 60 * 1000L
    private const val TIMEOUT_MS = 8_000

    @Volatile private var index: MatchCenterIndex? = null
    @Volatile private var loadedAt = 0L

    suspend fun lookup(fixture: Fixture): MatchCenterEntry? {
        val current = index
        if (current != null && System.currentTimeMillis() - loadedAt < TTL_MS) {
            return current.find(fixture)
        }
        val body = fetchText() ?: withContext(Dispatchers.IO) { DataCache.read(FILE) }
        if (!body.isNullOrBlank()) {
            val parsed = runCatching { MatchCenterRepository.parse(body) }.getOrNull()
            if (parsed != null && parsed.isNotEmpty()) {
                val built = MatchCenterIndex(parsed)
                index = built
                loadedAt = System.currentTimeMillis()
                if (fetchTextOk) {
                    withContext(Dispatchers.IO) { DataCache.write(FILE, body) }
                }
                return built.find(fixture)
            }
        }
        return index?.find(fixture)
    }

    @Volatile private var fetchTextOk = false

    private suspend fun fetchText(): String? = withContext(Dispatchers.IO) {
        fetchTextOk = false
        NetGate.limit {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(BASE_URL + FILE).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "SaqoulaTV")
                }
                if (connection.responseCode in 200..299) {
                    fetchTextOk = true
                    connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } catch (error: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }
    }
}

/** دمج مركز المباراة مع مباراة fixtures.json: الناقص بس هو اللي بيتكمّل. */
fun Fixture.withMatchCenter(entry: MatchCenterEntry): Fixture {
    val centeredChannels = entry.channelNames.map { name ->
        MatchChannel(
            name = name,
            nameAr = name,
            kind = if (entry.channelApp) "app" else null,
            commentator = entry.commentatorAr,
        )
    }
    val centeredGoals = (entry.goalsHome.map { it to true } + entry.goalsAway.map { it to false })
        .sortedBy { (goal, _) -> goal.minute ?: Int.MAX_VALUE }
        .map { (goal, isHome) ->
            MatchGoal(player = goal.player, minute = goal.minute, home = isHome, image = goal.photo)
        }
    return copy(
        homeScore = homeScore ?: entry.scoreHome,
        awayScore = awayScore ?: entry.scoreAway,
        competitionAr = competitionAr ?: entry.competitionAr,
        channel = channel ?: entry.channelAr ?: entry.channelAlt,
        commentator = commentator ?: entry.commentatorAr,
        venue = venue ?: entry.stadiumAr,
        channels = if (channels.isNotEmpty()) channels else centeredChannels,
        goals = if (goals.isNotEmpty()) goals else centeredGoals,
        gameTime = gameTime ?: entry.minute?.toString(),
        scorersHome = if (scorersHome.isNotEmpty()) scorersHome else entry.goalsHome.map { it.player },
        scorersAway = if (scorersAway.isNotEmpty()) scorersAway else entry.goalsAway.map { it.player },
    )
}
'''

open(os.path.join(root, 'data', 'MatchCenter.kt'), 'w', encoding='utf-8').write(MATCH_CENTER_KT)
log.append('WROTE data/MatchCenter.kt')

# Enrich fixtures in FixtureDetailsScreen and MatchChannelsScreen
for name in ['FixtureDetailsScreen.kt', 'MatchChannelsScreen.kt']:
    path = os.path.join(root, 'ui', name)
    s = open(path, encoding='utf-8').read()
    if 'fixture = found' in s:
        s = s.replace('''        fixture = found''', '''        val centerFound = runCatching { com.saqoula.tv.data.MatchCenterSource.lookup(found) }.getOrNull()
        fixture = if (found != null && centerFound != null) found.withMatchCenter(centerFound) else found''')
        open(path, 'w', encoding='utf-8').write(s)
        log.append('OK %s: fixture = found enriched' % name)
    else:
        lines = []
        for i, ln in enumerate(s.splitlines(), 1):
            if re.search(r'\bfixture\s*=', ln) or 'RemoteData.fixtures' in ln:
                lines.append('%d: %s' % (i, ln.strip()[:140]))
        log.append('SKIP %s: fixture = found not found; lines: %s' % (name, ' | '.join(lines[:8])))

# MatchAlerts: remove لم يُعلن placeholder from notification text
p = os.path.join(root, 'alerts', 'MatchAlerts.kt')
s = open(p, encoding='utf-8').read()
old = '''            append(" • القناة: ")
            append(channel ?: "لم يُعلن")'''
if old in s:
    s = s.replace(old, '''            if (channel != null) append(" • القناة: $channel")''')
    open(p, 'w', encoding='utf-8').write(s)
    log.append('OK MatchAlerts.kt: no placeholder channel')
else:
    log.append('SKIP MatchAlerts.kt: channel pattern not found')

# coverage report
rep = ['# match center coverage']
try:
    fx = json.load(open('docs/data/fixtures.json', encoding='utf-8'))
    items = []
    if isinstance(fx, dict):
        items = (fx.get('matches') or []) + (fx.get('results') or [])
    elif isinstance(fx, list):
        items = fx
    mc = json.load(open('docs/data/match_center.json', encoding='utf-8')).get('matches') or []
    rep.append('fixtures=%d match_center=%d' % (len(items), len(mc)))
    if items:
        rep.append('fixture sample: %s' % json.dumps({k: items[0].get(k) for k in ['game_id','kickoff','home','away','home_ar','away_ar','channel','commentator','venue']}, ensure_ascii=False))
        rep.append('fixture all keys: %s' % list(items[0].keys()))
    # simple matching stats by exact kickoff instant + normalized teams
    from datetime import datetime, timezone
    def ms(v):
        if not v: return None
        try:
            return int(datetime.fromisoformat(v.replace('Z','+00:00')).timestamp())
        except Exception:
            return None
    idx_minute = {}
    for e in mc:
        t = ms(e.get('kickoff_utc'))
        if t is not None:
            idx_minute.setdefault(t//60, []).append(e)
    matched = 0
    empty_ch = 0
    filled_ch = 0
    for f in items:
        t = ms(f.get('kickoff'))
        hit = None
        if t is not None:
            cands = idx_minute.get(t//60, [])
            if cands:
                hit = cands[0]
        if hit is not None:
            matched += 1
        if not f.get('channel') and not f.get('channels'):
            empty_ch += 1
            if hit is not None and (hit.get('channel_ar') or hit.get('channel_alt') or hit.get('channel_others')):
                filled_ch += 1
    rep.append('kickoff-minute matched=%d/%d  empty_channels=%d fillable_by_center=%d' % (matched, len(items), empty_ch, filled_ch))
    upcoming = [e for e in mc if (e.get('kickoff_utc') or '') >= '2026-12-17']
    rep.append('match_center upcoming (>=2026-12-17)=%d' % len(upcoming))
    for e in upcoming[:2]:
        rep.append('upcoming sample: %s' % json.dumps({k: e.get(k) for k in ['match_key','kickoff_utc','home_ar','away_ar','channel_ar','channel_alt','channel_others','commentator_ar','stadium_ar','referee_ar','round_ar','channel_state','channel_app']}, ensure_ascii=False)[:700])
except Exception as e:
    rep.append('err %s' % e)
open('docs/reports/match-center-coverage.md', 'w', encoding='utf-8').write('\n'.join(rep) + '\n')

# version bump
g = open('app/build.gradle.kts', encoding='utf-8').read()
m = re.search(r'versionCode\s*=\s*(\d+)', g)
code = int(m.group(1)) + 1 if m else 128
m2 = re.search(r'versionName\s*=\s*"([^"]+)"', g)
name = m2.group(1) if m2 else '0.90.3'
parts = name.split('.')
try:
    parts[-1] = str(int(parts[-1]) + 1)
except Exception:
    parts = [name, '1']
newname = '.'.join(parts)
g = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = %d' % code, g, count=1)
g = re.sub(r'versionName\s*=\s*"[^"]*"', 'versionName = "%s"' % newname, g, count=1)
open('app/build.gradle.kts', 'w', encoding='utf-8').write(g)
log.append('VERSION %s (%d)' % (newname, code))

os.makedirs('docs/reports', exist_ok=True)
open('docs/reports/patch-1218-c.md', 'w', encoding='utf-8').write(
    '# Patch 1218 C — %s (%d)\n\n' % (newname, code) + '\n'.join('- ' + x for x in log) + '\n')
print('\n'.join(log))
