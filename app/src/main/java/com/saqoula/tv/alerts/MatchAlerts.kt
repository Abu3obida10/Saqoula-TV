package com.saqoula.tv.alerts

import android.content.Context
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.SaqoulaSettings
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** تنبيه مباراة واحد: بيتحفظ في SharedPreferences ويتجدول في AlarmManager. */
data class MatchAlert(
    val id: String,
    val matchKey: String,
    val title: String,
    val text: String,
    val triggerAtMillis: Long,
    val minutesBefore: Int,
) {
    /** مفتاح الطلب في AlarmManager — ثابت لأنه من id التنبيه. */
    val requestCode: Int get() = id.hashCode()

    val notificationId: Int get() = SaqoulaNotifications.matchNotificationId(requestCode)
}

/**
 * تنبيهات المباريات: تنبيه واحد على الأكثر لكل مباراة، بيتحفظ في SharedPreferences
 * (saqoula_alerts / match_alerts) وبيتجدول بـAlarmManager exact.
 *
 * التنضيف:
 * - أي تنبيه وقته عدّى بيتشال مع أول تشغيل (مش بيتجدول تاني).
 * - أي مباراة اختفت من matches.json أو حالتها بقت ملغية/متأجلة بيتشال تنبيهها.
 * - المستخدم لما يضغط نفس الزرار ويختار «إلغاء التنبيه» بيتشال ويتلغي منبّهه.
 * - بعد ريستارت الجهاز BootReceiver بيقرا المخزون ويجدول تاني اللي لسه جاي.
 *
 * 0.29.0: نفس المنبّه بقى بيخدم مباريات «كل المباريات» (fixtures.json) كمان —
 * مفتاحها بيبدأ بـ[FIXTURE_PREFIX] عشان reconcile يعرف إنها مش من matches.json
 * فمايمسحهاش لمجرد إنها مش في قايمة الأندية المتابعة.
 */
object MatchAlerts {

    const val ACTION_MATCH_ALERT = "com.saqoula.tv.action.MATCH_ALERT"
    const val EXTRA_ALERT_ID = "match_alert_id"

    /** بادئة مفتاح أي مباراة جاية من fixtures.json. */
    const val FIXTURE_PREFIX = "fixture|"

    private const val KEY_LIST = "match_alerts"

    /** أقل مدة لازم تكون فاضلة قبل المباراة عشان نلحق نجدول. */
    private const val MIN_LEAD_MS = 60_000L

    private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))

    private val cancelledStatuses = setOf("cancelled", "canceled", "postponed", "abandoned", "suspend")

    /** نفس المفتاح اللي شاشة التفاصيل بتستخدمه للتنقل وللربط بالمباراة. */
    fun matchKey(match: ClubMatch): String =
        "${match.clubId}|${match.kickoff.orEmpty()}|${match.home}|${match.away}"

    /** هل المفتاح ده بتاع مباراة من «كل المباريات» (مش من الأندية المتابعة)؟ */
    fun isFixtureKey(key: String): Boolean = key.startsWith(FIXTURE_PREFIX)

    /**
     * مفتاح مباراة من docs/data/fixtures.json: game_id (أو الوقت لو النتيجة مش
     * موجودة) + وقت الانطلاق + الفريقين، وبيبدأ بـ[FIXTURE_PREFIX].
     */
    fun fixtureKey(fixture: Fixture): String {
        val id = fixture.gameId?.trim().takeUnless { it.isNullOrBlank() }
            ?: fixture.kickoff.orEmpty()
        return "$FIXTURE_PREFIX$id|${fixture.kickoff.orEmpty()}|${fixture.home}|${fixture.away}"
    }

    fun all(context: Context): List<MatchAlert> {
        val raw = AlertStore.prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        val result = mutableListOf<MatchAlert>()
        try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                result += MatchAlert(
                    id = id,
                    matchKey = item.optString("match_key"),
                    title = item.optString("title"),
                    text = item.optString("text"),
                    triggerAtMillis = item.optLong("trigger_at"),
                    minutesBefore = item.optInt("minutes"),
                )
            }
        } catch (error: Exception) {
            return emptyList()
        }
        return result
    }

    fun find(context: Context, match: ClubMatch): MatchAlert? = findByKey(context, matchKey(match))

    /** التنبيه بتاع مفتاح معيّن — شغال مع مباريات matches.json وfixtures.json. */
    fun findByKey(context: Context, key: String): MatchAlert? =
        all(context).firstOrNull { it.matchKey == key }

    fun findById(context: Context, id: String): MatchAlert? = all(context).firstOrNull { it.id == id }

    /** عدد التنبيهات اللي لسه جاية (بيظهر في الإعدادات). */
    fun count(context: Context): Int {
        val now = System.currentTimeMillis()
        return all(context).count { it.triggerAtMillis > now }
    }

    private fun save(context: Context, alerts: List<MatchAlert>) {
        val array = JSONArray()
        alerts.forEach { alert ->
            val item = JSONObject()
            item.put("id", alert.id)
            item.put("match_key", alert.matchKey)
            item.put("title", alert.title)
            item.put("text", alert.text)
            item.put("trigger_at", alert.triggerAtMillis)
            item.put("minutes", alert.minutesBefore)
            array.put(item)
        }
        AlertStore.prefs(context).edit().putString(KEY_LIST, array.toString()).apply()
    }

    private fun pendingIntent(context: Context, alert: MatchAlert) = Alarms.broadcast(
        context = context,
        requestCode = alert.requestCode,
        action = ACTION_MATCH_ALERT,
        target = MatchAlertReceiver::class.java,
        extras = mapOf(EXTRA_ALERT_ID to alert.id),
    )

    /**
     * بيظبط تنبيه قبل مباراة من matches.json. بيرجع رسالة سبب لو مش اتظبط، أو null لو تمام.
     */
    fun schedule(
        context: Context,
        match: ClubMatch,
        homeName: String,
        awayName: String,
        minutesBefore: Int,
    ): String? {
        val channel = match.channels
            .mapNotNull { it.name?.trim()?.ifBlank { null } }
            .distinct()
            .joinToString(" • ")
        return scheduleTarget(
            context = context,
            key = matchKey(match),
            kickoffRaw = match.kickoff,
            homeName = homeName,
            awayName = awayName,
            channelLabel = channel.ifBlank { null },
            minutesBefore = minutesBefore,
        )
    }

    /**
     * 0.29.0: بيظبط تنبيه بالمفتاح والوقت والقناة على طول — عشان تشتغل مع مباريات
     * fixtures.json اللي مش عندها ClubMatch ولا channels.
     */
    fun scheduleTarget(
        context: Context,
        key: String,
        kickoffRaw: String?,
        homeName: String,
        awayName: String,
        channelLabel: String?,
        minutesBefore: Int,
    ): String? {
        val rawKickoff = kickoffRaw
            ?: return "مفيش وقت محدد للمباراة، مش هقدر أظبط تنبيه"
        val kickoff = runCatching { OffsetDateTime.parse(rawKickoff).toInstant().toEpochMilli() }
            .getOrNull()
            ?: return "وقت المباراة مش واضح في البيانات، مش هقدر أظبط تنبيه"

        val triggerAt = kickoff - minutesBefore * 60_000L
        if (triggerAt <= System.currentTimeMillis() + MIN_LEAD_MS) {
            return "المباراة قربت، مش هينفع ننبّهك قبلها بـ$minutesBefore دقيقة"
        }

        cancelForKey(context, key)

        val channel = channelLabel?.trim().takeUnless { it.isNullOrBlank() }
        val time = runCatching {
            clockFormat.format(OffsetDateTime.parse(rawKickoff).toLocalTime())
        }.getOrDefault("")

        val text = buildString {
            append("بتبدأ بعد $minutesBefore دقيقة")
            if (time.isNotBlank()) append(" • $time")
            if (channel != null) {
                append(" • القناة: ")
                append(channel)
            }
        }

        val alert = MatchAlert(
            id = "$key|$minutesBefore",
            matchKey = key,
            title = "$homeName × $awayName",
            text = text,
            triggerAtMillis = triggerAt,
            minutesBefore = minutesBefore,
        )
        save(context, all(context) + alert)
        if (!Alarms.set(context, alert.triggerAtMillis, pendingIntent(context, alert))) {
            return "مقدرتش أجدول التنبيه، جرّب تفتح التطبيق تاني"
        }
        return null
    }

    /** إلغاء التنبيه بتاع مباراة معينة من matches.json. */
    fun cancelForMatch(context: Context, match: ClubMatch) = cancelForKey(context, matchKey(match))

    /** إلغاء التنبيه بأي مفتاح (مباراة متابعة أو مباراة من «كل المباريات»). */
    fun cancelForKey(context: Context, key: String) {
        val alerts = all(context)
        val gone = alerts.filter { it.matchKey == key }
        if (gone.isEmpty()) return
        gone.forEach { alert -> Alarms.cancel(context, pendingIntent(context, alert)) }
        save(context, alerts.filterNot { it.matchKey == key })
    }

    fun removeById(context: Context, id: String) {
        val alerts = all(context)
        val alert = alerts.firstOrNull { it.id == id } ?: return
        Alarms.cancel(context, pendingIntent(context, alert))
        save(context, alerts.filterNot { it.id == id })
    }

    /** إيقاف مفتاح «تنبيهات المباريات» بيلغي كل حاجة مجدولة. */
    fun clearAll(context: Context) {
        val alerts = all(context)
        alerts.forEach { alert -> Alarms.cancel(context, pendingIntent(context, alert)) }
        save(context, emptyList())
    }

    /**
     * تنضيف و إعادة جدولة عند كل تشغيل أو ريستارت.
     * matches: قايمة المباريات الطازة، أو null لو مش معانا بيانات لسه.
     * بيرجع عدد التنبيهات اللي اتشالت.
     *
     * 0.29.0: تنبيهات مباريات fixtures.json مالهاش قايمة مرجعية هنا، فمش بتتشال
     * بسبب «اختفت من matches.json» — بتتشال لما وقتها يعدّي أو المستخدم يلغيها.
     */
    fun reconcile(context: Context, matches: List<ClubMatch>?): Int {
        if (!SaqoulaSettings.state.matchAlertsEnabled) {
            val had = all(context).size
            if (had > 0) clearAll(context)
            return had
        }
        val alerts = all(context)
        if (alerts.isEmpty()) return 0

        val now = System.currentTimeMillis()
        val liveKeys = matches?.map { matchKey(it) }?.toSet()
        val keep = mutableListOf<MatchAlert>()
        var dropped = 0

        alerts.forEach { alert ->
            val expired = alert.triggerAtMillis <= now
            val fixtureAlert = isFixtureKey(alert.matchKey)
            val match = if (fixtureAlert) null else matches?.firstOrNull { matchKey(it) == alert.matchKey }
            val gone = !fixtureAlert && liveKeys != null && match == null
            val cancelled = match != null && match.status.lowercase(Locale.ROOT) in cancelledStatuses
            if (expired || gone || cancelled) {
                Alarms.cancel(context, pendingIntent(context, alert))
                dropped++
            } else {
                Alarms.set(context, alert.triggerAtMillis, pendingIntent(context, alert))
                keep += alert
            }
        }
        if (dropped > 0) save(context, keep)
        return dropped
    }
}
