package com.saqoula.tv.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/**
 * التطبيقات المثبتة اللي ليها مدخل على شاشة TV. الصور بتتحول لصور كامبوز عند الطلب
 * وبحجم صغير عشان الذاكرة (الجهاز 1 جيجا).
 */
data class DeviceApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
)

object AppsRepository {

    private const val ICON_SIZE_PX = 96

    fun launchableApps(context: Context): List<DeviceApp> {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val resolved = try {
            manager.queryIntentActivities(intent, 0)
        } catch (error: Exception) {
            emptyList()
        }
        return resolved
            .filter { it.activityInfo.packageName != context.packageName }
            .map { info ->
                DeviceApp(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(manager).toString(),
                    icon = loadIcon(manager, info.activityInfo.packageName),
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label }
    }

    fun launch(context: Context, packageName: String) {
        val intent = context.packageManager.getLeanbackLaunchIntentForPackage(packageName)
            ?: context.packageManager.getLaunchIntentForPackage(packageName)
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
