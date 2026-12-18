package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * أحداث مباراة واحدة من نفس مصدر 365scores اللي بتقرأ منه سكربتات التجميع
 * (`webws.365scores.com/web/game/?appTypeId=5&langId=1&timezoneName=Africa/Cairo&userCountryId=1&gameId=`).
 *
 * الشكل ده مش تخمين: اتقري فعلًا من رد الـAPI على مباراة منتهية 3-0 في الدوري
 * المصري (gameId 4804766، 15 ديسمبر 2026) وعلى مباراة تانية (4800930) حقل بحقل:
 *
 * ```
 * game.homeCompetitor = { id, name, score }
 * game.awayCompetitor = { id, name, score }
 * game.statusGroup  = 2 (لسه) | 3 (شغالة) | 4 (خلصت/ملغية)
 * game.statusText   = "Scheduled" | "1st Half" | "Halftime" | "2nd Half" | "Ended"
 * game.gameTime     = الدقيقة الحالية، أو -1 لو لسه ما بدأتش
 * game.members[]    = { id, athleteId, name, shortName, jerseyNumber } ← أسماء وصور اللاعبين
 * game.events[]     = {
 *     order, competitorId, gameTime, addedTime, gameTimeDisplay, num,
 *     playerId, extraPlayers: [ ids ], isMajor, stageId, statusId,
 *     eventType: { id, name, subTypeId, subTypeName }
 * }
 * ```
 *
 * eventType.id: **1** هدف، **2** كارت أصفر، **3** كارت أحمر، **6** ضربة جزاء ضائعة،
 * **1000** تبديل. وهدف من ضربة جزاء بييجي id=1 مع subTypeName="Penalty".
 *
 * معنى الحقول اللي مش واضحة من الاسم (اتأكدت منها من بيانات نفس المباراتين):
 *  - في الهدف: extraPlayers[0] = اللاعب اللي عمل الأسيست (ومفيش أسيست في ضربة الجزاء).
 *  - في التبديل: playerId = اللاعب اللي **دخل**، وextraPlayers[0] = اللي **خرج**
 *    (الاحتياطي في lineups عنده substitution.playerId = اللاعب اللي حل مكانه،
 *    ونفس الزوج بييجي في الحدث بالعكس).
 *  - addedTime = الوقت بدل الضايع (4 معناها 45+4).
 *  - 0.90.24: صورة اللاعب بتتبني من `athleteId` بتاع العضو في `game.members`
 *    من CDN المصدر (`https://imagecache.365scores.com/image/upload/v8/Athletes/<athleteId>`)
 *    — اتأكدنا من الرابط على لاعب حقيقي (Ahmed Samy / 51608) ورجع 200 صورة فعلية.
 *
 * أي حقل مش موجود بيتسجل null، وأي حدث المصدر ما قالهوش ما بيتعملش. مفيش بيانات وهمية.
 */
enum class MatchEventKind { GOAL, YELLOW_CARD, RED_CARD, SUBSTITUTION, PENALTY_MISS, OTHER }

/** اتجاه الحدث: على صاحب الأرض ولا الضيف. */
enum class MatchEventSide { HOME, AWAY }

/** حدث واحد على التايملاين. */
data class MatchEvent(
    val order: Int,
    val minute: Int,
    val addedTime: Int,
    val kind: MatchEventKind,
    val penalty: Boolean,
    val side: MatchEventSide,
    val player: String?,
    val partner: String?,
    val apiName: String?,
    /** 0.90.24: صورة اللاعب (الهداف/الداخل) وصورة صاحب الاسيست/الخارج من CDN المصدر. */
    val playerPhoto: String? = null,
    val partnerPhoto: String? = null,
) {
    /** «67'» أو «45+4'» لو فيه وقت بدل ضايع. */
    val minuteLabel: String
        get() = if (addedTime > 0) "$minute+$addedTime'" else "$minute'"
}

/** كل أحداث مباراة + حالتها وقت القراءة. */
data class MatchEventsFeed(
    val gameId: String,
    val statusGroup: Int,
    val statusText: String,
    val minute: Int?,
    val homeScore: Int?,
    val awayScore: Int?,
    val events: List<MatchEvent>,
    /** 0.90.20: التشكيلة الأساسية والبدلاء من نفس رد المصدر (Away/Home formation). */
    val lineup: GameLineup? = null,
) {
    /** المباراة شغالة دلوقتي (1st Half / 2nd Half / Halftime). */
    val isLive: Boolean get() = statusGroup == 3

    /** المباراة خلصت أو اتلغت — التحديث التلقائي بيقف. */
    val hasEnded: Boolean get() = statusGroup == 4
}

/** قراءة رد الـgame endpoint بحذر: أي شكل غلط بيرجع null من غير كراش. */
object MatchEventsRepository {

    private const val TYPE_GOAL = 1
    private const val TYPE_YELLOW = 2
    private const val TYPE_RED = 3
    private const val TYPE_PENALTY_MISS = 6
    private const val TYPE_SUBSTITUTION = 1000

    private const val STATUS_STARTING = 1
    private const val STATUS_SUBSTITUTE = 2

    private const val ATHLETE_IMAGE_ROOT =
        "https://imagecache.365scores.com/image/upload/v8/Athletes/"

    private data class MemberInfo(
        val name: String,
        val number: Int?,
        val athleteId: Long?,
    )

    private fun MemberInfo?.photo(): String? {
        val id = this?.athleteId ?: return null
        if (id <= 0L) return null
        return ATHLETE_IMAGE_ROOT + id
    }

    fun parse(text: String, requestedGameId: String? = null): MatchEventsFeed? {
        val body = text.trim()
        if (body.isEmpty()) return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val game = root.optJSONObject("game") ?: return null
        val home = game.optJSONObject("homeCompetitor") ?: return null
        val away = game.optJSONObject("awayCompetitor") ?: return null
        val homeId = home.optLong("id", -1L)
        val awayId = away.optLong("id", -1L)
        if (homeId <= 0L || awayId <= 0L) return null

        val memberTable = memberTable(game.optJSONArray("members"))
        val events = mutableListOf<MatchEvent>()
        val raw = game.optJSONArray("events")
        if (raw != null) {
            for (index in 0 until raw.length()) {
                val item = raw.optJSONObject(index) ?: continue
                val event = readEvent(item, homeId, awayId, memberTable) ?: continue
                events += event
            }
        }

        return MatchEventsFeed(
            gameId = game.optString("id").trim().ifBlank { requestedGameId.orEmpty() },
            statusGroup = game.optInt("statusGroup", 0),
            statusText = game.optString("statusText").trim(),
            minute = minuteOf(game),
            homeScore = scoreOf(home),
            awayScore = scoreOf(away),
            events = events.sortedBy { it.order },
            lineup = readLineup(home, away, memberTable),
        )
    }

    private fun minuteOf(game: JSONObject): Int? {
        val minute = game.optDouble("gameTime", -1.0)
        return if (minute >= 0.0) minute.toInt() else null
    }

    private fun scoreOf(competitor: JSONObject): Int? {
        val score = competitor.optDouble("score", -1.0)
        return if (score >= 0.0) score.toInt() else null
    }

    /** id اللاعب في المباراة → (الاسم، رقم القميص، athleteId بتاع الصورة). */
    private fun memberTable(members: JSONArray?): Map<Long, MemberInfo> {
        if (members == null) return emptyMap()
        val table = HashMap<Long, MemberInfo>(members.length())
        for (index in 0 until members.length()) {
            val member = members.optJSONObject(index) ?: continue
            val id = member.optLong("id", -1L)
            if (id <= 0L) continue
            val name = member.optString("name").trim()
                .ifBlank { member.optString("shortName").trim() }
            val number = member.optInt("jerseyNumber", -1).takeIf { it > 0 }
            val athleteId = member.optLong("athleteId", -1L).takeIf { it > 0L }
            if (name.isNotBlank()) table[id] = MemberInfo(name, number, athleteId)
        }
        return table
    }

    private fun readLineup(
        home: JSONObject,
        away: JSONObject,
        members: Map<Long, MemberInfo>,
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
        members: Map<Long, MemberInfo>,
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
            val rawName = info?.name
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
                number = info?.number,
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
    }

    private fun readEvent(
        item: JSONObject,
        homeId: Long,
        awayId: Long,
        members: Map<Long, MemberInfo>,
    ): MatchEvent? {
        val type = item.optJSONObject("eventType")
        val typeId = type?.optInt("id", -1) ?: -1
        val typeName = type?.optString("name").orEmpty().trim()
        val subType = type?.optString("subTypeName").orEmpty().trim()
        val kind = when (typeId) {
            TYPE_GOAL -> MatchEventKind.GOAL
            TYPE_YELLOW -> MatchEventKind.YELLOW_CARD
            TYPE_RED -> MatchEventKind.RED_CARD
            TYPE_PENALTY_MISS -> MatchEventKind.PENALTY_MISS
            TYPE_SUBSTITUTION -> MatchEventKind.SUBSTITUTION
            else -> MatchEventKind.OTHER
        }

        val competitorId = item.optLong("competitorId", -1L)
        val side = when (competitorId) {
            homeId -> MatchEventSide.HOME
            awayId -> MatchEventSide.AWAY
            else -> return null
        }

        val minute = item.optDouble("gameTime", -1.0)
        if (minute < 0.0) return null

        val playerId = item.optLong("playerId", -1L)
        val partnerId = item.optJSONArray("extraPlayers")?.optLong(0, -1L) ?: -1L
        val playerInfo = if (playerId > 0L) members[playerId] else null
        val partnerInfo = if (partnerId > 0L) members[partnerId] else null

        return MatchEvent(
            order = item.optInt("order", 0),
            minute = minute.toInt(),
            addedTime = item.optInt("addedTime", 0).coerceAtLeast(0),
            kind = kind,
            penalty = subType.equals("Penalty", ignoreCase = true),
            side = side,
            player = playerInfo?.name,
            partner = partnerInfo?.name,
            apiName = typeName.ifBlank { null },
            playerPhoto = playerInfo.photo(),
            partnerPhoto = partnerInfo.photo(),
        )
    }
}
