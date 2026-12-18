package com.saqoula.tv.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.saqoula.tv.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** نسخة جديدة موجودة على GitHub. */
data class UpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val pageUrl: String,
    val sizeBytes: Long,
)

/** حالة قسم «التحديثات» في الإعدادات. */
sealed class UpdateStatus {
    object Idle : UpdateStatus()
    object Checking : UpdateStatus()
    data class Available(val info: UpdateInfo) : UpdateStatus()
    data class Downloading(val percent: Int) : UpdateStatus()
    data class Ready(val file: File) : UpdateStatus()
    data class Failed(val message: String) : UpdateStatus()
}

/**
 * التحديث الذاتي من غير سيرفر: بنسأل GitHub عن آخر release فيه app-release.apk،
 * بنقارن رقم النسخة، وبننزّل الـAPK في مجلد التطبيق ونفتح مثبّت أندرويد بـFileProvider.
 * كل الأخطاء (مفيش نت، GitHub بيرجع خطأ، التنزيل وقف) بترجع رسالة عربية ومفيش كراش.
 */
object Updater {

    private const val API_URL =
        "https://api.github.com/repos/Abu3obida10/Saqoula-TV/releases?per_page=20"
    private const val PREFS = "saqoula_updates"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_VERSION = "last_version"
    private const val MIN_APK_BYTES = 100_000L

    val versionName: String get() = BuildConfig.VERSION_NAME

    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set

    /** وقت آخر فحص (ملي ثانية) — الواجهة بتعرضه كسطر صغير. */
    var lastCheckAt by mutableStateOf(0L)
        private set

    fun lastCheckLabel(): String {
        val millis = lastCheckAt
        if (millis <= 0L) return ""
        return runCatching {
            SimpleDateFormat("d MMM - HH:mm", Locale.getDefault()).format(Date(millis))
        }.getOrDefault("")
    }

    /**
     * 0.90.15: فحص تلقائي عند كل فتح للتطبيق (من غير ما المستخدم يدوس حاجة).
     * لو فيه نسخة أحدث: بينزّل الـAPK في الخلفية، وأول ما يخلص الحالة تبقى Ready
     * والواجهة بتطلب التثبيت («تحديث جاهز — تثبيت»).
     */
    suspend fun autoCheck(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        lastCheckAt = prefs.getLong(KEY_LAST_CHECK, 0L)
        val result = check(context)
        if (result is UpdateStatus.Available) {
            val existing = existingApk(context, result.info.versionName)
            if (existing != null) {
                status = UpdateStatus.Ready(existing)
            } else {
                download(context, result.info)
            }
        }
    }

    /** لو الـAPK بتاع النسخة دي نزل قبل كده، منعيد تنزيلهوش. */
    private fun existingApk(context: Context, versionName: String): File? {
        val base = context.getExternalFilesDir(null) ?: return null
        val file = File(File(base, "updates"), "saqoula-$versionName.apk")
        return if (file.isFile && file.length() >= MIN_APK_BYTES) file else null
    }

    /** فحص يدوي/تلقائي. بيرجع نفس الحالة اللي بقت مخزّنة. */
    suspend fun check(context: Context): UpdateStatus {
        status = UpdateStatus.Checking
        val result = withContext(Dispatchers.IO) { runCatching { fetchLatest() } }
        val now = System.currentTimeMillis()
        lastCheckAt = now
        val value = result.fold(
            onSuccess = { info ->
                if (info == null) UpdateStatus.Idle else UpdateStatus.Available(info)
            },
            onFailure = { error -> UpdateStatus.Failed(checkErrorMessage(error)) },
        )
        status = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, now)
            .putString(KEY_LAST_VERSION, (value as? UpdateStatus.Available)?.info?.versionName.orEmpty())
            .apply()
        return value
    }

    /** بينزّل الـAPK لـgetExternalFilesDir/updates مع شريط تقدم. */
    suspend fun download(context: Context, info: UpdateInfo): UpdateStatus {
        status = UpdateStatus.Downloading(0)
        val result = withContext(Dispatchers.IO) { runCatching { downloadFile(context, info) } }
        val value = result.fold(
            onSuccess = { file -> UpdateStatus.Ready(file) },
            onFailure = { error -> UpdateStatus.Failed(downloadErrorMessage(error)) },
        )
        status = value
        return value
    }

    /** لو النظام لسه مش سامح للتطبيق يثبّت من مصدر غير معروف. */
    fun canInstall(context: Context): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    fun openInstallPermission(context: Context) {
        val direct = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(direct) }.isFailure) {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    /** بيفتح مثبّت أندرويد على الملف اللي نزّلناه. بيرجع رسالة خطأ أو null لو تمام. */
    fun install(context: Context, file: File): String? = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        null
    }.getOrElse { error -> "معرفتش أفتح المثبّت: ${error.javaClass.simpleName}" }

    // -----------------------------------------------------------------------
    // الشبكة
    // -----------------------------------------------------------------------

    private fun fetchLatest(): UpdateInfo? {
        val body = httpGet(API_URL)
        val releases = JSONArray(body)
        var best: UpdateInfo? = null
        var bestVersion: List<Int>? = null
        for (index in 0 until releases.length()) {
            val release = releases.optJSONObject(index) ?: continue
            if (release.optBoolean("draft", false)) continue
            val tag = release.optString("tag_name")
            val name = release.optString("name")
            val version = parseVersion(tag) ?: parseVersion(name) ?: continue
            if (compareVersions(version, currentVersion()) <= 0) continue
            val assets = release.optJSONArray("assets") ?: continue
            var apkUrl: String? = null
            var apkSize = 0L
            for (assetIndex in 0 until assets.length()) {
                val asset = assets.optJSONObject(assetIndex) ?: continue
                val assetName = asset.optString("name")
                if (!assetName.endsWith(".apk", ignoreCase = true)) continue
                val url = asset.optString("browser_download_url")
                if (url.isBlank()) continue
                apkUrl = url
                apkSize = asset.optLong("size", 0L)
                break
            }
            val url = apkUrl ?: continue
            val candidate = UpdateInfo(
                versionName = version.joinToString("."),
                downloadUrl = url,
                pageUrl = release.optString("html_url"),
                sizeBytes = apkSize,
            )
            val previous = bestVersion
            if (previous == null || compareVersions(version, previous) > 0) {
                best = candidate
                bestVersion = version
            }
        }
        return best
    }

    private fun downloadFile(context: Context, info: UpdateInfo): File {
        if (info.downloadUrl.isBlank()) throw IOException("مفيش رابط تنزيل")
        val base = context.getExternalFilesDir(null)
            ?: throw IOException("مفيش مساحة تخزين للتطبيق")
        val dir = File(base, "updates")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("معرفتش أجهّز مجلد التنزيل")
        dir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".apk", ignoreCase = true)) old.delete()
        }
        val target = File(dir, "saqoula-${info.versionName}.apk")
        val connection = URL(info.downloadUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "SaqoulaTV/${BuildConfig.VERSION_NAME}")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = connection.contentLengthLong
            var read = 0L
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count <= 0) break
                        output.write(buffer, 0, count)
                        read += count
                        if (total > 0L) {
                            val percent = ((read * 100L) / total).toInt().coerceIn(0, 100)
                            status = UpdateStatus.Downloading(percent)
                        }
                    }
                }
            }
            if (target.length() < MIN_APK_BYTES) {
                target.delete()
                throw IOException("الملف نزل ناقص")
            }
            return target
        } finally {
            connection.disconnect()
        }
    }

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "SaqoulaTV/${BuildConfig.VERSION_NAME}")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    // -----------------------------------------------------------------------
    // النسخ والأخطاء
    // -----------------------------------------------------------------------

    private val versionRegex = Regex("(\\d+)\\.(\\d+)\\.(\\d+)")

    private fun parseVersion(text: String): List<Int>? {
        val match = versionRegex.find(text) ?: return null
        val groups = match.groupValues
        return listOf(
            groups[1].toIntOrNull() ?: 0,
            groups[2].toIntOrNull() ?: 0,
            groups[3].toIntOrNull() ?: 0,
        )
    }

    private var cachedCurrent: List<Int>? = null

    private fun currentVersion(): List<Int> {
        cachedCurrent?.let { return it }
        val parsed = parseVersion(BuildConfig.VERSION_NAME) ?: listOf(0, 0, 0)
        cachedCurrent = parsed
        return parsed
    }

    private fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (index in 0 until 3) {
            val left = a.getOrElse(index) { 0 }
            val right = b.getOrElse(index) { 0 }
            if (left != right) return if (left > right) 1 else -1
        }
        return 0
    }

    private fun checkErrorMessage(error: Throwable): String = when (error) {
        is UnknownHostException -> "مفيش نت — التطبيق مش قادر يوصل لجيتهاب"
        is SocketTimeoutException -> "جيتهاب اتأخر في الرد — جرّب تاني بعد شوية"
        is IOException -> {
            val raw = error.message.orEmpty()
            if (raw.startsWith("HTTP")) "جيتهاب رد بخطأ (${raw})"
            else "الفحص وقف: ${raw.ifBlank { "خطأ شبكة" }}"
        }
        else -> "حصل خطأ غير متوقع: ${error.javaClass.simpleName}"
    }

    private fun downloadErrorMessage(error: Throwable): String = when (error) {
        is UnknownHostException -> "مفيش نت — التنزيل مش هيبدأ"
        is SocketTimeoutException -> "التنزيل وقف: الشبكة بطيئة"
        is IOException -> {
            val raw = error.message.orEmpty()
            if (raw.startsWith("HTTP")) "جيتهاب رفض التنزيل (${raw})"
            else "التنزيل وقف: ${raw.ifBlank { "خطأ شبكة" }}"
        }
        else -> "التنزيل وقف: ${error.javaClass.simpleName}"
    }
}
