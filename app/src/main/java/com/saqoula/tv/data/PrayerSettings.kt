package com.saqoula.tv.data

import android.content.Context
import android.content.SharedPreferences
import android.media.RingtoneManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * 0.65.0: إعدادات كل صلاة لوحدها — تنبيه قبل، أذان، إقامة، وصوت.
 *
 * كل حاجة بتتحفظ كـJSON واحد في SharedPreferences باسم «saqoula_prayer_settings»،
 * والحالة mutableStateOf عشان الشاشة والجدولة يقرؤوا نفس القيمة على طول.
 */
data class PrayerRule(
    val name: String,
    val preMinutes: Int = 10,
    val adhanOn: Boolean = true,
    val iqamaOn: Boolean = false,
    val iqamaMinutes: Int = 10,
    val soundId: String = PrayerSounds.DEFAULT_ID,
    val repeatFajr: Boolean = false,
    /** نوع صوت وقت الصلاة: أذان (ملف في التطبيق) / تنبيه صوتي (نغمة من الجهاز) / اهتزاز. */
    val soundMode: String = PrayerSounds.MODE_ADHAN,
    /** رابط النغمة المختارة من الجهاز لما soundMode = تنبيه صوتي. */
    val deviceSoundUri: String = "",
    /** نوع صوت الإقامة. */
    val iqamaSoundMode: String = PrayerSounds.MODE_ADHAN,
    /** صوت الإقامة من أصوات التطبيق. */
    val iqamaSoundId: String = PrayerSounds.DEFAULT_ID,
    /** نغمة الإقامة من الجهاز. */
    val iqamaDeviceSoundUri: String = "",
)

/** إعدادات الصلوات كلها: خمس قواعد + إعداد التكرار للفجر. */
data class PrayerSettingsState(
    val rules: Map<String, PrayerRule> = PrayerSettings.defaultRules(),
    val fajrRepeatMinutes: Int = 5,
) {
    fun rule(name: String): PrayerRule = rules[name] ?: PrayerRule(name)
}

object PrayerSettings {

    const val PREFS = "saqoula_prayer_settings"
    private const val KEY_JSON = "settings_json"

    /** الصلوات الخمس — نفس أسماء PrayerAlerts عشان الجدولة تلاقي الوقت بالمفتاح. */
    val PRAYERS = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

    /** اختيارات «تنبيه قبل» بالدقايق — 0 يعني مقفول. */
    val PRE_OPTIONS = listOf(0, 5, 10, 15, 20, 30)

    /** اختيارات مدة الإقامة بعد الأذان بالدقايق. */
    val IQAMA_OPTIONS = listOf(0, 5, 10, 15, 20, 25)

    /** اختيارات تكرار تنبيه الفجر. */
    val REPEAT_OPTIONS = listOf(5, 10, 15)

    fun defaultRules(): Map<String, PrayerRule> =
        PRAYERS.associateWith { name ->
            PrayerRule(
                name = name,
                preMinutes = 10,
                adhanOn = true,
                iqamaOn = false,
                iqamaMinutes = 10,
                soundId = PrayerSounds.DEFAULT_ID,
                repeatFajr = false,
                soundMode = PrayerSounds.MODE_ADHAN,
                deviceSoundUri = "",
                iqamaSoundMode = PrayerSounds.MODE_ADHAN,
                iqamaSoundId = PrayerSounds.DEFAULT_ID,
                iqamaDeviceSoundUri = "",
            )
        }

    var state by mutableStateOf(PrayerSettingsState())
        private set

    fun load(context: Context) {
        val raw = prefs(context).getString(KEY_JSON, null)
        if (raw.isNullOrBlank()) {
            state = PrayerSettingsState()
            return
        }
        state = runCatching { parse(raw) }.getOrElse { PrayerSettingsState() }
    }

    private fun parse(raw: String): PrayerSettingsState {
        val root = JSONObject(raw)
        val defaults = defaultRules()
        val rulesObject = root.optJSONObject("rules")
        val rules = LinkedHashMap<String, PrayerRule>()
        PRAYERS.forEach { name ->
            val base = defaults[name] ?: PrayerRule(name)
            val item = rulesObject?.optJSONObject(name)
            rules[name] = if (item == null) {
                base
            } else {
                base.copy(
                    preMinutes = snapPre(item.optInt("pre", base.preMinutes)),
                    adhanOn = item.optBoolean("adhan", base.adhanOn),
                    iqamaOn = item.optBoolean("iqama", base.iqamaOn),
                    iqamaMinutes = snapIqama(item.optInt("iqama_min", base.iqamaMinutes)),
                    soundId = item.optString("sound", base.soundId).ifBlank { base.soundId },
                    repeatFajr = item.optBoolean("repeat_fajr", base.repeatFajr),
                    soundMode = normalizeMode(item.optString("sound_mode", base.soundMode)),
                    deviceSoundUri = item.optString("device_uri", base.deviceSoundUri),
                    iqamaSoundMode = normalizeMode(
                        item.optString("iqama_mode", item.optString("sound_mode", base.iqamaSoundMode)),
                    ),
                    iqamaSoundId = item.optString("iqama_sound", item.optString("sound", base.iqamaSoundId))
                        .ifBlank { base.iqamaSoundId },
                    iqamaDeviceSoundUri = item.optString(
                        "iqama_device_uri",
                        item.optString("device_uri", base.iqamaDeviceSoundUri),
                    ),
                )
            }
        }
        return PrayerSettingsState(
            rules = rules,
            fajrRepeatMinutes = root.optInt("repeat_every", 5).coerceIn(5, 15),
        )
    }

    private fun encode(value: PrayerSettingsState): String {
        val rulesObject = JSONObject()
        PRAYERS.forEach { name ->
            val rule = value.rule(name)
            rulesObject.put(
                name,
                JSONObject()
                    .put("pre", rule.preMinutes)
                    .put("adhan", rule.adhanOn)
                    .put("iqama", rule.iqamaOn)
                    .put("iqama_min", rule.iqamaMinutes)
                    .put("sound", rule.soundId)
                    .put("repeat_fajr", rule.repeatFajr)
                    .put("sound_mode", normalizeMode(rule.soundMode))
                    .put("device_uri", rule.deviceSoundUri)
                    .put("iqama_mode", normalizeMode(rule.iqamaSoundMode))
                    .put("iqama_sound", rule.iqamaSoundId)
                    .put("iqama_device_uri", rule.iqamaDeviceSoundUri),
            )
        }
        return JSONObject()
            .put("rules", rulesObject)
            .put("repeat_every", value.fajrRepeatMinutes)
            .toString()
    }

    private fun write(context: Context, value: PrayerSettingsState) {
        state = value
        prefs(context).edit().putString(KEY_JSON, encode(value)).apply()
    }

    /** تعديل قاعدة صلاة واحدة وحفظها على طول. */
    fun update(context: Context, rule: PrayerRule) {
        val rules = LinkedHashMap(state.rules)
        rules[rule.name] = rule.copy(
            preMinutes = snapPre(rule.preMinutes),
            iqamaMinutes = snapIqama(rule.iqamaMinutes),
            soundMode = normalizeMode(rule.soundMode),
            iqamaSoundMode = normalizeMode(rule.iqamaSoundMode),
        )
        write(context, state.copy(rules = rules))
    }

    /** مفتاح «كل الصلوات»: نفس التعديل على الخمسة بضغطة. */
    fun applyToAll(context: Context, mutate: (PrayerRule) -> PrayerRule) {
        val rules = LinkedHashMap<String, PrayerRule>()
        PRAYERS.forEach { name -> rules[name] = mutate(state.rule(name)) }
        write(context, state.copy(rules = rules))
    }

    fun setFajrRepeatMinutes(context: Context, minutes: Int) {
        write(context, state.copy(fajrRepeatMinutes = minutes.coerceIn(5, 15)))
    }

    fun snapPre(minutes: Int): Int = PRE_OPTIONS.minByOrNull { kotlin.math.abs(it - minutes) } ?: 10

    fun snapIqama(minutes: Int): Int = IQAMA_OPTIONS.minByOrNull { kotlin.math.abs(it - minutes) } ?: 10

    fun normalizeMode(mode: String): String = when (mode.trim()) {
        PrayerSounds.MODE_DEVICE -> PrayerSounds.MODE_DEVICE
        PrayerSounds.MODE_VIBRATE -> PrayerSounds.MODE_VIBRATE
        else -> PrayerSounds.MODE_ADHAN
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** صوت أذان متاح: ملف في res/raw (اللي بينزل مع البناء) أو النغمة الافتراضية. */
data class AdhanSound(
    val id: String,
    val label: String,
    val rawName: String? = null,
    val source: String = "",
    val origin: String = "",
)

/** نغمة من جهاز المستخدم (Ringtone / Notification / Alarm). */
data class DeviceSound(
    val uri: String,
    val label: String,
)

/**
 * قايمة الأصوات.
 *
 * الملفات بتتحمّل وقت البناء في res/raw (downloadAdan في build.gradle.kts)،
 * وبتتسجل في assets/adan/index.json، والتطبيق بيقرا الفهرس ده ويضيف أي ملف
 * تاني مكتوب في assets/adan/ بشكل يدوي. لو الفهرس مش موجود، القايمة بترجع
 * النغمة الافتراضية و«بدون صوت» بس — مفيش كراش.
 */
object PrayerSounds {

    /** نغمة إشعار النظام. */
    const val DEFAULT_ID = "default"

    /** إشعار صامت خالص. */
    const val SILENT_ID = "silent"

    /** أنواع الصوت لكل صلاة. */
    const val MODE_ADHAN = "adhan"
    const val MODE_DEVICE = "device"
    const val MODE_VIBRATE = "vibrate"

    val MODES = listOf(
        MODE_ADHAN to "أذان",
        MODE_DEVICE to "تنبيه صوتي",
        MODE_VIBRATE to "اهتزاز",
    )

    fun modeLabel(mode: String): String = when (mode) {
        MODE_DEVICE -> "تنبيه صوتي"
        MODE_VIBRATE -> "اهتزاز"
        else -> "أذان"
    }

    private const val INDEX_ASSET = "adan/index.json"

    /** القايمة الكاملة: افتراضي + صامت + ملفات الأذان. */
    fun catalog(context: Context): List<AdhanSound> {
        val list = mutableListOf(
            AdhanSound(DEFAULT_ID, "نغمة النظام"),
            AdhanSound(SILENT_ID, "بدون صوت"),
        )
        val named = linkedMapOf<String, AdhanSound>()
        readIndex(context).forEach { sound ->
            if (sound.id == DEFAULT_ID || sound.id == SILENT_ID) return@forEach
            named[sound.id] = sound
        }
        // أي ملف mp3/ogg/opus/ogg حطه صاحب الجهاز في assets/adan/ بيتضاف تلقائيًا.
        runCatching {
            context.assets.list("adan")?.forEach { file ->
                val lower = file.lowercase()
                if (!lower.endsWith(".mp3") && !lower.endsWith(".ogg") && !lower.endsWith(".m4a")) {
                    return@forEach
                }
                val id = file.substringBeforeLast('.')
                if (named.containsKey(id)) return@forEach
                val rawName = if (rawId(context, id) != 0) id else null
                named[id] = AdhanSound(id, id, rawName)
            }
        }
        list += named.values
        return list
    }

    fun find(context: Context, id: String): AdhanSound? =
        catalog(context).firstOrNull { it.id == id }

    /** اسم الملف اللي بيتعرض على الزرار (من غير امتداد). */
    fun labelOf(context: Context, id: String): String =
        find(context, id)?.label ?: "نغمة النظام"

    /** id المورد في res/raw، أو 0 لو مش موجود. */
    fun rawId(context: Context, name: String?): Int {
        if (name.isNullOrBlank()) return 0
        return runCatching {
            context.resources.getIdentifier(name, "raw", context.packageName)
        }.getOrDefault(0)
    }

    private fun readIndex(context: Context): List<AdhanSound> {
        val text = runCatching {
            context.assets.open(INDEX_ASSET).bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("id").trim()
                if (id.isBlank()) return@mapNotNull null
                AdhanSound(
                    id = id,
                    label = item.optString("label").trim().ifBlank { id },
                    rawName = item.optString("raw").trim().ifBlank { null },
                    source = item.optString("source").trim(),
                    origin = item.optString("origin").trim(),
                )
            }
        }.getOrDefault(emptyList())
    }
}

/** أصوات الجهاز (نغمات الإشعار والرنين والمنبه) مع أسماء تظهر في قايمة الاختيار. */
object PrayerDeviceSounds {

    private const val MAX = 40

    fun catalog(context: Context): List<DeviceSound> {
        val result = mutableListOf<DeviceSound>()
        val defaultUri = runCatching {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString().orEmpty()
        }.getOrDefault("")
        result += DeviceSound(defaultUri, "نغمة الإشعار الافتراضية")
        runCatching {
            val manager = RingtoneManager(context)
            manager.setType(
                RingtoneManager.TYPE_NOTIFICATION or
                    RingtoneManager.TYPE_RINGTONE or
                    RingtoneManager.TYPE_ALARM,
            )
            val cursor = manager.cursor
            val count = cursor.count
            val seen = mutableSetOf(defaultUri)
            for (index in 0 until count) {
                if (result.size >= MAX) break
                if (!cursor.moveToPosition(index)) continue
                val title = runCatching {
                    cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX)
                }.getOrNull().orEmpty().trim()
                val uri = runCatching { manager.getRingtoneUri(index)?.toString() }.getOrNull().orEmpty()
                if (uri.isBlank() || !seen.add(uri)) continue
                result += DeviceSound(uri, title.ifBlank { "نغمة الجهاز ${result.size}" })
            }
        }
        return result
    }

    fun labelOf(context: Context, uri: String): String {
        if (uri.isBlank()) return "نغمة الإشعار الافتراضية"
        return catalog(context).firstOrNull { it.uri == uri }?.label ?: "نغمة من الجهاز"
    }
}
