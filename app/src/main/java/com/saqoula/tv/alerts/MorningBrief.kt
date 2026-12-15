package com.saqoula.tv.alerts

import android.content.Context
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * «ملخص الصباح» (0.26.0) — إشعار يومي اختياري في الإعدادات.
 *
 * - بيطلع الساعة اللي المستخدم بيختارها (8 الصبح في الأصل) من AlarmManager،
 *   فبيوصل والتطبيق مقفول.
 * - نصه: أقرب مباراة (النهاردة، ولو مفيش فالجاية) + أول 3 مواقيت صلاة جاية.
 * - كل بياناته من المخزون المحلي: نسخة matches.json في الكاش (DataCache) أو الملف
 *   اللي في assets، ومواقيت الصلاة المجدولة في PrayerAlerts (أو ملف المواقيت
 *   المضمّن). يعني بيشتغل من غير نت خالص.
 * - بعد ما بيطلع بيعيد جدولة نفسه لبكرة، وعند ريستارت الجهاز BootReceiver
 *   بيجدوله تاني، ولو المفتاح اتقفل بيتلغى.
 */
object MorningBrief {

    const val ACTION_MORNING_BRIEF = "com.saqoula.tv.action.MORNING_BRIEF"

    private const val REQUEST_CODE = 9_300
    private const val NOTIFICATION_ID = 2_900
    private const val PRAYERS_IN_BRIEF = 3

    private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))
    private val dayFormat = DateTimeFormatter.ofPattern("EEEE", Locale("ar", "EG"))

    private fun pendingIntent(context: Context) = Alarms.broadcast(
        context = context,
        requestCode = REQUEST_CODE,
        action = ACTION_MORNING_BRIEF,
        target = MorningBriefReceiver::class.java,
    )

    /** بيجدول الإشعار الجاي، أو بيلغيه لو المفتاح مقفول. آمن يتنادى كل مرة. */
    fun schedule(context: Context) {
        val pending = pendingIntent(context)
        if (!SaqoulaSettings.state.morningBriefEnabled) {
            Alarms.cancel(context, pending)
            return
        }
        Alarms.set(context, nextFireMillis(SaqoulaSettings.state.morningBriefHour), pending)
    }

    /** أقرب ميعاد للساعة المختارة: النهاردة لو لسه مجاش، وإلا بكرة. */
    fun nextFireMillis(hour: Int): Long {
        val safeHour = hour.coerceIn(0, 23)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now(zone)
        val today = now.toLocalDate().atTime(safeHour, 0).atZone(zone).toInstant().toEpochMilli()
        val target = if (today > System.currentTimeMillis() + 1_000L) {
            today
        } else {
            now.toLocalDate().plusDays(1).atTime(safeHour, 0).atZone(zone).toInstant().toEpochMilli()
        }
        return target
    }

    /** بينشر الإشعار دلوقتي (المنبّه أو زرار «اعرضه دلوقتي») وبعدها بيجدول الجاي. */
    fun show(context: Context) {
        val body = buildText(context)
        val shown = SaqoulaNotifications.show(
            context = context,
            id = NOTIFICATION_ID,
            channel = SaqoulaNotifications.CHANNEL_MORNING,
            title = "ملخص الصباح",
            text = body,
        )
        if (!shown) AlertStore.recordState(context, AlertStore.STATE_BLOCKED)
        schedule(context)
    }

    /** معاينة من الإعدادات: نفس الإشعار بالظبط من غير ما يغيّر جدولة بكرة. */
    fun preview(context: Context) {
        SaqoulaNotifications.show(
            context = context,
            id = NOTIFICATION_ID,
            channel = SaqoulaNotifications.CHANNEL_MORNING,
            title = "ملخص الصباح",
            text = buildText(context),
        )
    }

    /** نص الإشعار: أقرب مباراة + أول 3 مواقيت صلاة. */
    fun buildText(context: Context): String {
        val parts = mutableListOf<String>()
        matchLine(context)?.let { parts += it }
        prayerLine(context)?.let { parts += it }
        if (parts.isEmpty()) {
            parts += "مفيش بيانات محفوظة لسه — افتح التطبيق مرة والنت شغال وهتلاقي الملخص جاهز"
        }
        return parts.joinToString(" • ")
    }

    /** أقرب مباراة: مباريات النهاردة الأول، ولو مفيش، الجاية. */
    private fun matchLine(context: Context): String? {
        val matches = cachedMatches(context)
        if (matches.isEmpty()) return null
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val upcoming = matches
            .mapNotNull { match ->
                val kickoff = match.kickoff ?: return@mapNotNull null
                val at = runCatching {
                    OffsetDateTime.parse(kickoff).toInstant().toEpochMilli()
                }.getOrNull() ?: runCatching {
                    LocalDateTime.parse(kickoff).atZone(zone).toInstant().toEpochMilli()
                }.getOrNull()
                if (at == null) return@mapNotNull null
                match to at
            }
            .filter { it.second > now }
            .sortedBy { it.second }
        val nearest = upcoming.firstOrNull() ?: return "مفيش مباراة جاية لفرقك"
        val match = nearest.first
        val at = Instant.ofEpochMilli(nearest.second).atZone(zone)
        val time = clockFormat.format(at.toLocalTime())
        val today = at.toLocalDate() == LocalDate.now()
        val day = when {
            today -> "النهاردة"
            at.toLocalDate() == LocalDate.now().plusDays(1) -> "بكرة"
            else -> dayFormat.format(at.toLocalDate())
        }
        val home = match.homeNameAr ?: match.home
        val away = match.awayNameAr ?: match.away
        val score = if (match.status == "live" || match.status == "finished") {
            match.homeScore?.let { h -> match.awayScore?.let { a -> " ($h-$a)" } }.orEmpty()
        } else {
            ""
        }
        return "أقرب مباراة: $home × $away$score — $day $time"
    }

    /** أول 3 مواقيت صلاة جاية من الجدول المحفوظ، وإلا من ملف المواقيت المضمّن. */
    private fun prayerLine(context: Context): String? {
        val now = System.currentTimeMillis()
        val upcoming = PrayerAlerts.slots(context)
            .filter { it.atMillis > now }
            .sortedBy { it.atMillis }
            .take(PRAYERS_IN_BRIEF)
            .map { slot ->
                val time = runCatching {
                    clockFormat.format(
                        Instant.ofEpochMilli(slot.atMillis).atZone(ZoneId.systemDefault()).toLocalTime(),
                    )
                }.getOrDefault("")
                if (time.isBlank()) slot.name else "${slot.name} $time"
            }
        if (upcoming.isNotEmpty()) return "الأذان: " + upcoming.joinToString(" • ")

        val bundled = runCatching { SeedRepository.prayerTimes(context) }.getOrNull() ?: return null
        val next = bundled.times.entries
            .sortedBy { it.value }
            .filter { it.value > LocalTime.now() }
            .take(PRAYERS_IN_BRIEF)
            .map { "${it.key} ${clockFormat.format(it.value)}" }
        if (next.isEmpty()) return null
        return "الأذان: " + next.joinToString(" • ")
    }

    /** آخر matches.json محفوظ في الكاش، ولو مفيش فالمضمّن في التطبيق. */
    private fun cachedMatches(context: Context): List<ClubMatch> {
        val text = runCatching { DataCache.read("matches.json") }.getOrNull()
        if (!text.isNullOrBlank()) {
            val parsed = runCatching { SeedRepository.matchesFrom(text) }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return runCatching { SeedRepository.matches(context) }.getOrDefault(emptyList())
    }

    /** وقت صلاة النهاردة من الملف المضمّن — بنستخدمه في المعاينة على شاشة الإعدادات. */
    fun bundledPrayerTimes(context: Context): PrayerTimes? =
        runCatching { SeedRepository.prayerTimes(context) }.getOrNull()
}
