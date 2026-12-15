package com.saqoula.tv.alerts

import android.content.Context
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.net.PrayerScheduleApi
import com.saqoula.tv.net.RemoteData
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** صلاة واحدة مجدولة: الاسم واليوم والوقت بالميلي ثانية. */
data class PrayerSlot(
    val name: String,
    val day: String,
    val atMillis: Long,
) {
    val requestCode: Int get() = "prayer|$day|$name".hashCode()

    val notificationId: Int
        get() = SaqoulaNotifications.prayerNotificationId(PrayerAlerts.PRAYERS.indexOf(name).coerceAtLeast(0))
}

/**
 * تنبيهات الأذان.
 *
 * الجدولة:
 * - بنجيب مواقيت النهارده وبكرة وبعده من aladhan (نفس مصدر شاشة الرئيسية) عند كل تشغيل
 *   وكل مرة المدينة تتغير، وبنحفظهم في SharedPreferences (saqoula_alerts / prayer_slots).
 * - كل صلاة مفتوحة بتتجدول بـAlarmManager exact، والصلاة اللي مفتاحها مقفول بيتلغي منبّهها.
 * - منبّه «منتصف الليل» (00:10) بيعيد الجدولة من المخزون: بيشيل اللي فات وبيجدول اللي جاي.
 * - بعد ريستارت الجهاز BootReceiver بيعيد الجدولة من المخزون برضه.
 * - الإشعار بيظهر من BroadcastReceiver (مش من الـActivity) فبيوصل والتطبيق مقفول.
 */
object PrayerAlerts {

    const val ACTION_PRAYER_ALERT = "com.saqoula.tv.action.PRAYER_ALERT"
    const val ACTION_PRAYER_TICK = "com.saqoula.tv.action.PRAYER_TICK"
    const val EXTRA_PRAYER_NAME = "prayer_name"
    const val EXTRA_PRAYER_DAY = "prayer_day"

    private const val KEY_SLOTS = "prayer_slots"
    private const val KEY_LAST_SYNC = "prayer_synced_at"

    private const val TICK_REQUEST = 9_100
    private const val GRACE_MS = 5_000L

    /** الصلوات الخمس — «الشروق» مش صلاة ومش بننبّه عليه. */
    val PRAYERS = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

    private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))
    private val stampFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale("ar", "EG"))

    fun notificationId(name: String): Int =
        SaqoulaNotifications.prayerNotificationId(PRAYERS.indexOf(name).coerceAtLeast(0))

    fun slots(context: Context): List<PrayerSlot> {
        val raw = AlertStore.prefs(context).getString(KEY_SLOTS, null) ?: return emptyList()
        val result = mutableListOf<PrayerSlot>()
        try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val name = item.optString("name")
                if (name.isBlank()) continue
                result += PrayerSlot(
                    name = name,
                    day = item.optString("day"),
                    atMillis = item.optLong("at"),
                )
            }
        } catch (error: Exception) {
            return emptyList()
        }
        return result
    }

    private fun save(context: Context, slots: List<PrayerSlot>) {
        val array = JSONArray()
        slots.forEach { slot ->
            val item = JSONObject()
            item.put("name", slot.name)
            item.put("day", slot.day)
            item.put("at", slot.atMillis)
            array.put(item)
        }
        AlertStore.prefs(context).edit()
            .putString(KEY_SLOTS, array.toString())
            .putString(KEY_LAST_SYNC, stampFormat.format(java.time.LocalDateTime.now()))
            .apply()
    }

    fun lastSync(context: Context): String =
        AlertStore.prefs(context).getString(KEY_LAST_SYNC, "").orEmpty()

    private fun pendingIntent(context: Context, slot: PrayerSlot) = Alarms.broadcast(
        context = context,
        requestCode = slot.requestCode,
        action = ACTION_PRAYER_ALERT,
        target = PrayerAlertReceiver::class.java,
        extras = mapOf(
            EXTRA_PRAYER_NAME to slot.name,
            EXTRA_PRAYER_DAY to slot.day,
        ),
    )

    /**
     * بيجيب مواقيت النهارده وبكرة وبعده من الشبكة ويجدولهم.
     * لو الشبكة فشلت بيرجع للجدولة من المخزون القديم.
     */
    suspend fun syncFromNetwork(context: Context, city: PrayerCity) {
        val todayDate = LocalDate.now()
        val days = mutableListOf<Pair<LocalDate, PrayerTimes>>()
        RemoteData.prayerAt(city)?.let { days += todayDate to it }
        PrayerScheduleApi.times(city, todayDate.plusDays(1))
            ?.let { days += todayDate.plusDays(1) to it }
        PrayerScheduleApi.times(city, todayDate.plusDays(2))
            ?.let { days += todayDate.plusDays(2) to it }
        sync(context, days)
    }

    /** بيحفظ المواقيت ويجدول كل صلاة مفتوحة. */
    fun sync(context: Context, days: List<Pair<LocalDate, PrayerTimes>>) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val fresh = mutableListOf<PrayerSlot>()

        for (pair in days) {
            val date = pair.first
            val times = pair.second
            for (name in PRAYERS) {
                val time = times.times[name] ?: continue
                val at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                if (at > now + GRACE_MS) {
                    fresh += PrayerSlot(name = name, day = date.toString(), atMillis = at)
                }
            }
        }

        if (fresh.isEmpty()) {
            reschedule(context)
            return
        }

        // بنشيل منبّهات الجدول القديم الأول عشان مفيش تكرار.
        slots(context).forEach { old -> Alarms.cancel(context, pendingIntent(context, old)) }
        save(context, fresh)

        fresh.forEach { slot ->
            val pending = pendingIntent(context, slot)
            if (SaqoulaSettings.state.prayerEnabled(slot.name)) {
                Alarms.set(context, slot.atMillis, pending)
            } else {
                Alarms.cancel(context, pending)
            }
        }
        scheduleTick(context)
    }

    /** إعادة الجدولة من المخزون: بيشيل اللي فات وبيجدول اللي جاي. */
    fun reschedule(context: Context) {
        val now = System.currentTimeMillis()
        val current = slots(context)
        if (current.isNotEmpty()) {
            val keep = mutableListOf<PrayerSlot>()
            current.forEach { slot ->
                val pending = pendingIntent(context, slot)
                when {
                    slot.atMillis <= now + 1_000L -> Alarms.cancel(context, pending)
                    SaqoulaSettings.state.prayerEnabled(slot.name) -> {
                        Alarms.set(context, slot.atMillis, pending)
                        keep += slot
                    }
                    else -> {
                        Alarms.cancel(context, pending)
                        keep += slot
                    }
                }
            }
            if (keep.size != current.size) save(context, keep)
        }
        scheduleTick(context)
    }

    /** منبّه منتصف الليل: بيعيد الجدولة من المخزون ويكرر نفسه بكرة. */
    fun onTick(context: Context) {
        reschedule(context)
    }

    /**
     * لحظة دخول وقت الصلاة: بيطلع الإشعار (لو الصلاة مفتوحة) وبعدين بيعيد الجدولة
     * عشان الصلاة الجاية تتظبط والباقي يتنضف.
     */
    fun onAlarm(context: Context, name: String?, day: String?) {
        SaqoulaNotifications.ensureChannels(context)
        if (!name.isNullOrBlank() && SaqoulaSettings.state.prayerEnabled(name)) {
            val slot = slots(context).firstOrNull { it.name == name && (day.isNullOrBlank() || it.day == day) }
            val timeText = slot?.let {
                runCatching {
                    clockFormat.format(
                        Instant.ofEpochMilli(it.atMillis).atZone(ZoneId.systemDefault()).toLocalTime(),
                    )
                }.getOrNull()
            }
            val text = buildString {
                append("حان الآن وقت صلاة $name")
                if (!timeText.isNullOrBlank()) append(" • $timeText")
                append(" • ").append(SaqoulaSettings.state.city.name)
            }
            val shown = SaqoulaNotifications.show(
                context = context,
                id = notificationId(name),
                channel = SaqoulaNotifications.CHANNEL_PRAYER,
                title = "أذان $name",
                text = text,
                silent = !SaqoulaSettings.state.prayerSound,
            )
            if (!shown) AlertStore.recordState(context, AlertStore.STATE_BLOCKED)
        }
        reschedule(context)
    }

    private fun scheduleTick(context: Context) {
        Alarms.set(
            context,
            nextTickMillis(),
            Alarms.broadcast(context, TICK_REQUEST, ACTION_PRAYER_TICK, PrayerAlertReceiver::class.java),
        )
    }

    private fun nextTickMillis(): Long {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val todayTick = LocalDate.now().atTime(0, 10).atZone(zone).toInstant().toEpochMilli()
        val day = if (todayTick > now) LocalDate.now() else LocalDate.now().plusDays(1)
        return day.atTime(0, 10).atZone(zone).toInstant().toEpochMilli()
    }
}
