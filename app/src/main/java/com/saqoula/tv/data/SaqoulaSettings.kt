package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** الاسم الافتراضي في الهيدر قبل ما صاحب الجهاز يغيّره من الإعدادات. */
const val DEFAULT_USER_NAME = "Madrid"

/** مدينة بإحداثياتها — بتتستخدم في طلب مواقيت الصلاة وفي اسم المدينة اللي بيظهر. */
data class PrayerCity(
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * إعدادات التطبيق: بتتحفظ في SharedPreferences، وبتتطبق على الشاشات على طول
 * من غير إعادة تشغيل (الحالة دي mutableStateOf والواجهة بتقرأ منها).
 *
 * 0.16.0: مفاتيح التنبيهات — مفتاح عام لتنبيهات المباريات، ومفتاح لكل صلاة،
 * ومفتاح صوت إشعار الأذان.
 * 0.21.0: welcomeSeen — شاشة الترحيب بتظهر مرة واحدة بس، و«إعادة الترحيب»
 * في الإعدادات بترجّعها.
 * 0.26.0: morningBriefEnabled / morningBriefHour — ملخص الصباح.
 */
data class AppSettings(
    val userName: String = DEFAULT_USER_NAME,
    val cityIndex: Int = PrayerCities.DEFAULT_INDEX,
    val motionEnabled: Boolean = true,
    val largeFont: Boolean = false,
    val matchAlertsEnabled: Boolean = true,
    val prayerFajr: Boolean = true,
    val prayerDhuhr: Boolean = true,
    val prayerAsr: Boolean = true,
    val prayerMaghrib: Boolean = true,
    val prayerIsha: Boolean = true,
    val prayerSound: Boolean = true,
    val welcomeSeen: Boolean = false,
    // 0.26.0: ملخص الصباح — إشعار يومي اختياري بالساعة اللي يختارها المستخدم.
    val morningBriefEnabled: Boolean = false,
    val morningBriefHour: Int = 8,
) {

    val city: PrayerCity
        get() = PrayerCities.list.getOrElse(cityIndex) { PrayerCities.list[PrayerCities.DEFAULT_INDEX] }

    /** عادي = 1، كبير = 1.15. بيتطبّق على النصوص بس (fontScale) والمسافات تفضل زي ما هي. */
    val fontScale: Float get() = if (largeFont) 1.15f else 1f

    /** مفتاح تنبيه صلاة باسمها العربي (نفس مفاتيح PrayerTimes). */
    fun prayerEnabled(name: String): Boolean = when (name) {
        "الفجر" -> prayerFajr
        "الظهر" -> prayerDhuhr
        "العصر" -> prayerAsr
        "المغرب" -> prayerMaghrib
        "العشاء" -> prayerIsha
        else -> false
    }
}

/** محافظات مصر بخطوط الطول والعرض. أول واحدة هي مكان الجهاز (سقولة، بني مزار). */
object PrayerCities {

    const val DEFAULT_INDEX = 0

    val list: List<PrayerCity> = listOf(
        PrayerCity("بني مزار، المنيا", 28.4993, 30.7996),
        PrayerCity("المنيا", 28.1099, 30.7503),
        PrayerCity("القاهرة", 30.0444, 31.2357),
        PrayerCity("الجيزة", 30.0131, 31.2089),
        PrayerCity("الإسكندرية", 31.2001, 29.9187),
        PrayerCity("بنها، القليوبية", 30.4667, 31.1833),
        PrayerCity("الزقازيق، الشرقية", 30.5877, 31.5020),
        PrayerCity("المنصورة، الدقهلية", 31.0409, 31.3785),
        PrayerCity("طنطا، الغربية", 30.7865, 31.0004),
        PrayerCity("شبين الكوم، المنوفية", 30.5566, 31.0106),
        PrayerCity("دمنهور، البحيرة", 31.0341, 30.4682),
        PrayerCity("كفر الشيخ", 31.1107, 30.9388),
        PrayerCity("دمياط", 31.4165, 31.8133),
        PrayerCity("بورسعيد", 31.2653, 32.3019),
        PrayerCity("الإسماعيلية", 30.5965, 32.2715),
        PrayerCity("السويس", 29.9668, 32.5498),
        PrayerCity("العريش، شمال سيناء", 31.1316, 33.7984),
        PrayerCity("الطور، جنوب سيناء", 28.2410, 33.6222),
        PrayerCity("الفيوم", 29.3084, 30.8428),
        PrayerCity("بني سويف", 29.0661, 31.0994),
        PrayerCity("أسيوط", 27.1809, 31.1837),
        PrayerCity("سوهاج", 26.5591, 31.6957),
        PrayerCity("قنا", 26.1551, 32.7160),
        PrayerCity("الأقصر", 25.6872, 32.6396),
        PrayerCity("أسوان", 24.0889, 32.8998),
        PrayerCity("الغردقة، البحر الأحمر", 27.2579, 33.8116),
        PrayerCity("الخارجة، الوادي الجديد", 25.4514, 30.5464),
        PrayerCity("مرسى مطروح", 31.3543, 27.2373),
    )
}

/** قراءة وكتابة الإعدادات المحلية. */
object SaqoulaSettings {

    private const val PREFS = "saqoula_settings"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_CITY = "city_index"
    private const val KEY_MOTION = "motion_enabled"
    private const val KEY_LARGE_FONT = "large_font"
    private const val KEY_MATCH_ALERTS = "match_alerts_enabled"
    private const val KEY_PRAYER_FAJR = "prayer_fajr"
    private const val KEY_PRAYER_DHUHR = "prayer_dhuhr"
    private const val KEY_PRAYER_ASR = "prayer_asr"
    private const val KEY_PRAYER_MAGHRIB = "prayer_maghrib"
    private const val KEY_PRAYER_ISHA = "prayer_isha"
    private const val KEY_PRAYER_SOUND = "prayer_sound"
    private const val KEY_WELCOME_SEEN = "welcome_seen"
    private const val KEY_MORNING_ENABLED = "morning_brief_enabled"
    private const val KEY_MORNING_HOUR = "morning_brief_hour"

    var state by mutableStateOf(AppSettings())
        private set

    fun load(context: Context) {
        val prefs = prefs(context)
        val defaults = AppSettings()
        state = AppSettings(
            userName = prefs.getString(KEY_USER_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
                ?: defaults.userName,
            cityIndex = prefs.getInt(KEY_CITY, defaults.cityIndex).coerceIn(0, PrayerCities.list.lastIndex),
            motionEnabled = prefs.getBoolean(KEY_MOTION, true),
            largeFont = prefs.getBoolean(KEY_LARGE_FONT, false),
            matchAlertsEnabled = prefs.getBoolean(KEY_MATCH_ALERTS, true),
            prayerFajr = prefs.getBoolean(KEY_PRAYER_FAJR, true),
            prayerDhuhr = prefs.getBoolean(KEY_PRAYER_DHUHR, true),
            prayerAsr = prefs.getBoolean(KEY_PRAYER_ASR, true),
            prayerMaghrib = prefs.getBoolean(KEY_PRAYER_MAGHRIB, true),
            prayerIsha = prefs.getBoolean(KEY_PRAYER_ISHA, true),
            prayerSound = prefs.getBoolean(KEY_PRAYER_SOUND, true),
            welcomeSeen = prefs.getBoolean(KEY_WELCOME_SEEN, false),
            morningBriefEnabled = prefs.getBoolean(KEY_MORNING_ENABLED, false),
            morningBriefHour = prefs.getInt(KEY_MORNING_HOUR, 8).coerceIn(0, 23),
        )
    }

    fun setUserName(context: Context, value: String) {
        val name = value.trim().ifBlank { DEFAULT_USER_NAME }.take(24)
        state = state.copy(userName = name)
        prefs(context).edit().putString(KEY_USER_NAME, name).apply()
    }

    /** شاشة الترحيب بتظهر أول مرة بس؛ «إعادة الترحيب» بتصفّر المفتاح ده. */
    fun setWelcomeSeen(context: Context, seen: Boolean) {
        state = state.copy(welcomeSeen = seen)
        prefs(context).edit().putBoolean(KEY_WELCOME_SEEN, seen).apply()
    }

    fun setCity(context: Context, index: Int) {
        val safe = index.coerceIn(0, PrayerCities.list.lastIndex)
        state = state.copy(cityIndex = safe)
        prefs(context).edit().putInt(KEY_CITY, safe).apply()
    }

    fun setMotionEnabled(context: Context, enabled: Boolean) {
        state = state.copy(motionEnabled = enabled)
        prefs(context).edit().putBoolean(KEY_MOTION, enabled).apply()
    }

    fun setLargeFont(context: Context, enabled: Boolean) {
        state = state.copy(largeFont = enabled)
        prefs(context).edit().putBoolean(KEY_LARGE_FONT, enabled).apply()
    }

    /** مفتاح «تنبيهات المباريات» اللي بيوقف/يشغّل الكل. الإلغاء نفسه في SettingsScreen. */
    fun setMatchAlertsEnabled(context: Context, enabled: Boolean) {
        state = state.copy(matchAlertsEnabled = enabled)
        prefs(context).edit().putBoolean(KEY_MATCH_ALERTS, enabled).apply()
    }

    /** مفتاح صلاة واحدة بالاسم العربي. */
    fun setPrayerEnabled(context: Context, name: String, enabled: Boolean) {
        val key = when (name) {
            "الفجر" -> KEY_PRAYER_FAJR
            "الظهر" -> KEY_PRAYER_DHUHR
            "العصر" -> KEY_PRAYER_ASR
            "المغرب" -> KEY_PRAYER_MAGHRIB
            "العشاء" -> KEY_PRAYER_ISHA
            else -> return
        }
        state = when (name) {
            "الفجر" -> state.copy(prayerFajr = enabled)
            "الظهر" -> state.copy(prayerDhuhr = enabled)
            "العصر" -> state.copy(prayerAsr = enabled)
            "المغرب" -> state.copy(prayerMaghrib = enabled)
            "العشاء" -> state.copy(prayerIsha = enabled)
            else -> state
        }
        prefs(context).edit().putBoolean(key, enabled).apply()
    }

    /** صوت إشعار الأذان: نغمة الإشعار الافتراضية للنظام بس (مفيش ملفات صوت في التطبيق). */
    fun setPrayerSound(context: Context, enabled: Boolean) {
        state = state.copy(prayerSound = enabled)
        prefs(context).edit().putBoolean(KEY_PRAYER_SOUND, enabled).apply()
    }

    /** مفتاح «ملخص الصباح» — الجدولة نفسها في MorningBrief.schedule. */
    fun setMorningBriefEnabled(context: Context, enabled: Boolean) {
        state = state.copy(morningBriefEnabled = enabled)
        prefs(context).edit().putBoolean(KEY_MORNING_ENABLED, enabled).apply()
    }

    /** ساعة الإشعار (0..23) — بتتحفظ وبتتعاد الجدولة عليها. */
    fun setMorningBriefHour(context: Context, hour: Int) {
        val safe = hour.coerceIn(0, 23)
        state = state.copy(morningBriefHour = safe)
        prefs(context).edit().putInt(KEY_MORNING_HOUR, safe).apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
