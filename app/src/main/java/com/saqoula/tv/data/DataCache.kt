package com.saqoula.tv.data

import android.content.Context
import java.io.File

/**
 * كاش البيانات على القرص (0.25.0).
 *
 * كل ملف JSON بيتقرأ من الشبكة بيتحفظ نسخة في filesDir/data-cache بنفس اسمه، ووقت
 * آخر تحديث بيبقى وقت تعديل الملف. القراءة بقت بالترتيب ده: الشبكة الأول، ولو فشلت
 * آخر نسخة محفوظة، ولو مفيش خالص بيرجع null والشاشة بتستعمل اللي في assets.
 * كده التطبيق بيفتح ويعرض بيانات كاملة بعد أول تشغيل حتى لو النت قطع.
 *
 * الحجم صغير بطبيعته (ملفات JSON نصية)، والمساحة الكلية بتتحسب وتتعرض في الإعدادات.
 * استثناء: رد أحداث المباراة من 365scores كبير (~125 كيلو للمباراة)، فبيتنضف
 * بـ[prune] وبنسيب آخر 6 مباريات بس (0.30.0).
 */
object DataCache {

    private const val FOLDER = "data-cache"
    private const val JSON_SUFFIX = ".json"

    @Volatile
    private var appContext: Context? = null

    /** آخر محاولة قراءة من الشبكة فشلت (اللي بيتعرض جاي من الكاش). */
    @Volatile
    private var failed: Boolean = false

    fun attach(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    private fun folder(): File? {
        val context = appContext ?: return null
        val dir = File(context.filesDir, FOLDER)
        if (dir.isDirectory) return dir
        return if (dir.mkdirs()) dir else null
    }

    fun read(file: String): String? {
        val dir = folder() ?: return null
        val target = File(dir, file)
        return try {
            if (target.isFile && target.length() > 0L) target.readText() else null
        } catch (error: Exception) {
            null
        }
    }

    fun write(file: String, text: String) {
        val dir = folder() ?: return
        val target = File(dir, file)
        try {
            target.writeText(text)
            failed = false
        } catch (error: Exception) {
            Unit
        }
    }

    /** وقت آخر تحديث ناجح (أحدث ملف في الكاش) — بيتعرض في شريط حالة الرئيسية. */
    fun latestUpdateAt(): Long {
        val dir = folder() ?: return 0L
        val files = dir.listFiles() ?: return 0L
        var latest = 0L
        files.forEach { file ->
            if (file.isFile && file.name.endsWith(JSON_SUFFIX) && file.lastModified() > latest) {
                latest = file.lastModified()
            }
        }
        return latest
    }

    fun hasData(): Boolean {
        val dir = folder() ?: return false
        val files = dir.listFiles() ?: return false
        return files.any { it.isFile && it.name.endsWith(JSON_SUFFIX) && it.length() > 0L }
    }

    fun markFailed() {
        failed = true
    }

    fun lastAttemptFailed(): Boolean = failed

    fun sizeBytes(): Long {
        val dir = folder() ?: return 0L
        val files = dir.listFiles() ?: return 0L
        var total = 0L
        files.forEach { file -> if (file.isFile) total += file.length() }
        return total
    }

    fun fileCount(): Int {
        val dir = folder() ?: return 0
        val files = dir.listFiles() ?: return 0
        return files.count { it.isFile }
    }

    /**
     * 0.30.0 — بينضف ملفات نوع واحد وبيسيب أحدث [keep] ملف بس.
     *
     * السبب: رد أحداث المباراة من 365scores ~125 كيلو للمباراة، ولو خزنا كل مباراة
     * تفتحها على جهاز 8 جيجا الكاش بيكبر بلا داعي. أحدث 6 مباريات كفاية للرجوع
     * لمباراة جارية أو خلصت قريب من غير نت.
     */
    fun prune(prefix: String, keep: Int) {
        val dir = folder() ?: return
        val files = dir.listFiles() ?: return
        val matching = files
            .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(JSON_SUFFIX) }
            .sortedByDescending { it.lastModified() }
        matching.drop(keep).forEach { file -> runCatching { file.delete() } }
    }

    /** بيمسح الكاش كله وبيرجع المساحة اللي اتفرغت بالبايت. */
    fun clear(): Long {
        val dir = folder() ?: return 0L
        val files = dir.listFiles() ?: return 0L
        var freed = 0L
        files.forEach { file ->
            if (file.isFile) {
                val size = file.length()
                if (file.delete()) freed += size
            }
        }
        failed = false
        return freed
    }
}
