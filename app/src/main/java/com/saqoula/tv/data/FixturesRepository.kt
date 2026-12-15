package com.saqoula.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * مباراة واحدة من docs/data/fixtures.json: كل مباريات اليوم + الـ7 أيام الجاية
 * من الدوريات المصرية والإسبانية والإنجليزية والأوروبية والكونفدرالية.
 */
data class Fixture(
    val gameId: String?,
    val competition: String?,
    val competitionAr: String?,
    val home: String,
    val away: String,
    val homeAr: String?,
    val awayAr: String?,
    val kickoff: String?,
    val status: String,
    val homeScore: Int?,
    val awayScore: Int?,
    val channel: String?,
)

/** قراءة fixtures.json اللي بيجمعه scripts/collect_fixtures.py. */
object FixturesRepository {

    private fun readInt(item: JSONObject, key: String): Int? =
        if (item.has(key) && !item.isNull(key)) item.optInt(key) else null

    /** الملف بييجي {matches: [...]} أو مصفوفة مباشرة؛ أي شكل تاني بيرجع فاضي بدل كراش. */
    fun parse(text: String): List<Fixture> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: return emptyList()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return emptyList()
            root.optJSONArray("matches") ?: return emptyList()
        }

        val fixtures = mutableListOf<Fixture>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val home = item.optString("home").trim()
            val away = item.optString("away").trim()
            if (home.isBlank() && away.isBlank()) continue
            fixtures += Fixture(
                gameId = item.optString("game_id").trim().ifBlank { null },
                competition = item.optString("competition").trim().ifBlank { null },
                competitionAr = item.optString("competition_ar").trim().ifBlank { null },
                home = home,
                away = away,
                homeAr = item.optString("home_ar").trim().ifBlank { null },
                awayAr = item.optString("away_ar").trim().ifBlank { null },
                kickoff = item.optString("kickoff").trim().ifBlank { null },
                status = item.optString("status", "scheduled"),
                homeScore = readInt(item, "home_score"),
                awayScore = readInt(item, "away_score"),
                channel = item.optString("channel").trim().ifBlank { null },
            )
        }
        return fixtures
    }
}

/** وقت انطلاق المباراة كامل، أو null لو النص مش بصيغة صالحة. */
fun Fixture.kickoffAt(): OffsetDateTime? =
    kickoff?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }

/**
 * يوم المباراة بتوقيت القاهرة (0.40.0) — بيتستخدم في تبويبات اليوم/الأمس/بكرة
 * وفي تجميع «الكل» بعنوان اليوم.
 *
 * التوقيت صريح ومش توقيت الجهاز: التلفزيون ممكن يبقى ماشي على UTC، وساعتها مباراة
 * الساعة 12:30 بالليل بتقع في اليوم اللي قبله. أي حداد بيستدعي dayIn من غير توقيت
 * بياخد القاهرة، واللي عايز غيرها يبعتها بنفسه.
 */
fun Fixture.dayIn(zone: ZoneId = ZoneId.of("Africa/Cairo")): LocalDate? =
    kickoffAt()?.atZoneSameInstant(zone)?.toLocalDate()
