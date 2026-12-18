package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.text.Collator
import java.util.Locale

/**
 * تطبيق متثبت فعلًا على الجهاز. الصور بتتحول لصور كامبوز عند الطلب
 * وبحجم صغير عشان الذاكرة (الجهاز 1 جيجا).
 */
data class DeviceApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

object AppsRepository {

    private const val ICON_SIZE_PX = 96

    /**
     * كل التطبيقات المتثبتة على الجهاز اللي ليها مدخل — سواء مدخل TV
     * (CATEGORY_LEANBACK_LAUNCHER) أو مدخل لانشر عادي (CATEGORY_LAUNCHER) — من
     * PackageManager نفسه، من غير تطبيقنا (com.saqoula.tv)، ومن غير أي قايمة ثابتة.
     * الترتيب أبجدي عربي بالاسم بس — مفيش أي تطبيق «معروف» أو «مقترح» بياخد أول الصف.
     */
    fun launchableApps(context: Context): List<DeviceApp> {
        val manager = context.packageManager
        val own = setOf(context.packageName, "com.saqoula.tv")
        val found = LinkedHashMap<String, DeviceApp>()
        val categories = listOf(
            Intent.CATEGORY_LEANBACK_LAUNCHER,
            Intent.CATEGORY_LAUNCHER,
        )
        for (category in categories) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
            val resolved = try {
                manager.queryIntentActivities(intent, 0)
            } catch (error: Exception) {
                emptyList()
            }
            resolved.forEach { info ->
                val pkg = info.activityInfo?.packageName ?: return@forEach
                if (pkg in own || found.containsKey(pkg)) return@forEach
                val label = try {
                    info.loadLabel(manager).toString().trim()
                } catch (error: Exception) {
                    ""
                }
                found[pkg] = DeviceApp(
                    packageName = pkg,
                    label = label.ifBlank { pkg },
                    icon = loadIcon(manager, pkg),
                )
            }
        }
        val collator = try {
            Collator.getInstance(Locale("ar", "EG"))
        } catch (error: Exception) {
            Collator.getInstance()
        }
        return found.values.sortedWith { a, b ->
            val byLabel = collator.compare(a.label, b.label)
            if (byLabel != 0) byLabel else a.packageName.compareTo(b.packageName)
        }
    }

    /**
     * يفتح التطبيق بـ getLaunchIntentForPackage الأول، وبالاحتياطي مدخل
     * الـleanback لو التطبيق TV ما عندوش launch intent عادي.
     */
    fun launch(context: Context, packageName: String) {
        val manager = context.packageManager
        val intent = manager.getLaunchIntentForPackage(packageName)
            ?: manager.getLeanbackLaunchIntentForPackage(packageName)
            ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (error: Exception) {
            // التطبيق مش موجود أو مش قابل للتشغيل: منعملش حاجة بدل ما التطبيق يكرش
        }
    }

    private fun loadIcon(manager: PackageManager, packageName: String): ImageBitmap? = try {
        val drawable = manager.getApplicationIcon(packageName)
        drawable.toImageBitmap(ICON_SIZE_PX)
    } catch (error: Exception) {
        null
    }
}

private fun Drawable.toImageBitmap(size: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    setBounds(0, 0, size, size)
    draw(canvas)
    return bitmap.asImageBitmap()
}
