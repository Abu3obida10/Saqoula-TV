package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.saqoula.tv.BuildConfig
import com.saqoula.tv.ui.theme.SaqoulaLook
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * نسخة احتياطية للإعدادات — 0.22.0
 *
 * «تصدير الإعدادات» بيكتب ملف JSON واحد فيه كل حاجة بتخص المستخدم: الاسم،
 * المدينة، الثيم، الخط، مفاتيح التنبيهات (المباريات + كل صلاة + الصوت)،
 * الحركة وحجم الخط، والفرق اللي في المفضلة.
 *
 * المكان: getExternalFilesDir/exports/saqoula-settings.json، يعني على التلفزيون
 * /storage/emulated/0/Android/data/com.saqoula.tv/files/exports/saqoula-settings.json
 * والملف بيتشارك بـFileProvider (المسار exports/ مضاف في res/xml/file_paths.xml).
 *
 * «استيراد» بيقرأ نفس الشكل من أي ملف اختاره المستخدم (ACTION_OPEN_DOCUMENT)
 * وبيطبّق القيم على طول من غير إعادة تشغيل. أي ملف ناقص أو مكسور بيرجّع رسالة
 * عربية واضحة؛ التحقق بيحصل الأول وبعد كده بس بنكتب القيم.
 */
object SettingsBackup {

    const val FILE_NAME = "saqoula-settings.json"

    private const val FORMAT = 1
    private const val KEY_FORMAT = "format"
    private const val KEY_APP = "app"
    private const val KEY_VERSION = "versionName"
    private const val KEY_USER = "userName"
    private const val KEY_CITY = "cityIndex"
    private const val KEY_CITY_NAME = "cityName"
    private const val KEY_THEME = "themeId"
    private const val KEY_FONT = "fontId"
    private const val KEY_MOTION = "motionEnabled"
    private const val KEY_LARGE_FONT = "largeFont"
    private const val KEY_MATCH_ALERTS = "matchAlertsEnabled"
    private const val KEY_PRAYER_SOUND = "prayerSound"
    private const val KEY_PRAYERS = "prayers"
    private const val KEY_FAVORITES = "favorites"

    /** مفاتيح الصلوات في الملف — نفس الاسم العربي اللي الإعدادات بتستعمله. */
    private val PRAYER_KEYS = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

    /** نتيجة التصدير أو الاستيراد: نجحت ولا لأ، مسار الملف، وجملة عربية للمستخدم. */
    data class Outcome(val ok: Boolean, val path: String, val message: String)

    /** مجلد التصدير جوه مساحة التطبيق على التخزين الخارجي. */
    fun exportDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "exports")

    /** بيكتب ملف الإعدادات ويرجّع مساره الكامل — من غير أي واجهة. */
    fun export(context: Context): Outcome {
        val dir = exportDir(context)
        val file = File(dir, FILE_NAME)
        return try {
            dir.mkdirs()
            file.writeText(buildJson(context).toString(2), Charsets.UTF_8)
            Outcome(true, file.absolutePath, "الإعدادات اتصدّرت: $FILE_NAME")
        } catch (error: Exception) {
            Outcome(false, file.absolutePath, "الملف مش راضي يتكتب على الجهاز. جرّب تاني.")
        }
    }

    /** بيفتح ورقة المشاركة بملف الإعدادات (FileProvider، قراءة بس). */
    fun share(context: Context, file: File): Boolean = try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "مشاركة ملف الإعدادات").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    } catch (error: Exception) {
        false
    }

    /** بيقرأ ملف JSON اختاره المستخدم وبيطبّق اللي فيه. */
    fun import(context: Context, uri: Uri): Outcome {
        val raw = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            }
        } catch (error: Exception) {
            null
        } ?: return Outcome(false, "", "مش قادرين نقرأ الملف ده. جرّب ملف تاني.")

        val json = try {
            JSONObject(raw)
        } catch (error: Exception) {
            return Outcome(false, "", "الملف ده مش ملف إعدادات ساقولة. جرّب ملف تاني.")
        }

        if (json.optInt(KEY_FORMAT, 0) <= 0) {
            return Outcome(false, "", "الملف ده مش ملف إعدادات ساقولة. جرّب ملف تاني.")
        }

        val defaults = AppSettings()

        val name = json.optString(KEY_USER, "").trim()
        if (name.isNotEmpty()) SaqoulaSettings.setUserName(context, name)

        val city = json.optInt(KEY_CITY, defaults.cityIndex)
        SaqoulaSettings.setCity(context, city.coerceIn(0, PrayerCities.list.lastIndex))

        val theme = json.optString(KEY_THEME, "").trim()
        if (theme.isNotEmpty()) SaqoulaLook.setTheme(context, theme)

        val font = json.optString(KEY_FONT, "").trim()
        if (font.isNotEmpty()) SaqoulaLook.setFont(context, font)

        SaqoulaSettings.setMotionEnabled(context, json.optBoolean(KEY_MOTION, defaults.motionEnabled))
        SaqoulaSettings.setLargeFont(context, json.optBoolean(KEY_LARGE_FONT, defaults.largeFont))
        SaqoulaSettings.setMatchAlertsEnabled(
            context,
            json.optBoolean(KEY_MATCH_ALERTS, defaults.matchAlertsEnabled),
        )
        SaqoulaSettings.setPrayerSound(context, json.optBoolean(KEY_PRAYER_SOUND, defaults.prayerSound))

        val prayers = json.optJSONObject(KEY_PRAYERS)
        if (prayers != null) {
            PRAYER_KEYS.forEach { key ->
                SaqoulaSettings.setPrayerEnabled(context, key, prayers.optBoolean(key, defaults.prayerEnabled(key)))
            }
        }

        val favorites = json.optJSONArray(KEY_FAVORITES)
        if (favorites != null) {
            val wanted = (0 until favorites.length())
                .mapNotNull { index -> favorites.optString(index).trim().ifBlank { null } }
                .take(FavoritesRepository.MAX_TEAMS)
            FavoritesRepository.teams.toList().forEach { team -> FavoritesRepository.remove(context, team) }
            wanted.forEach { team -> FavoritesRepository.add(context, team) }
        }

        return Outcome(true, "", "الإعدادات اترجعت من الملف")
    }

    /** الإعدادات الحالية كـJSON — بنفس الشكل اللي import بيقراه. */
    private fun buildJson(context: Context): JSONObject {
        val settings = SaqoulaSettings.state
        val json = JSONObject()
        json.put(KEY_FORMAT, FORMAT)
        json.put(KEY_APP, "Saqoula TV")
        json.put(KEY_VERSION, BuildConfig.VERSION_NAME)
        json.put(KEY_USER, settings.userName)
        json.put(KEY_CITY, settings.cityIndex)
        json.put(KEY_CITY_NAME, settings.city.name)
        json.put(KEY_THEME, SaqoulaLook.themeId)
        json.put(KEY_FONT, SaqoulaLook.fontId)
        json.put(KEY_MOTION, settings.motionEnabled)
        json.put(KEY_LARGE_FONT, settings.largeFont)
        json.put(KEY_MATCH_ALERTS, settings.matchAlertsEnabled)
        json.put(KEY_PRAYER_SOUND, settings.prayerSound)
        val prayers = JSONObject()
        PRAYER_KEYS.forEach { key -> prayers.put(key, settings.prayerEnabled(key)) }
        json.put(KEY_PRAYERS, prayers)
        val favorites = JSONArray()
        FavoritesRepository.teams.forEach { team -> favorites.put(team) }
        json.put(KEY_FAVORITES, favorites)
        return json
    }
}
