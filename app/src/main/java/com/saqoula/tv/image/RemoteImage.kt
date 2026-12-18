package com.saqoula.tv.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.net.NetGate
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.SaqoulaType
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.LinkedHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * تحميل الصور — سقولة TV
 *
 * مفيش مكتبات جديدة: HttpURLConnection + BitmapFactory بس. كل تحميل بيحصل على
 * Dispatchers.IO، والـ main thread عمره ما بيستنى شبكة. لو التحميل فشل بترجع
 * الدايرة الذهبية بالحرف زي الأول، فالشاشة عمرها ما بتفضل فاضية.
 *
 * 0.21.0: الرابط اللي فشل بيتسجل في مجموعة failedLinks، فمش بيتعاود عليه طلب شبكة
 * كل recomposition.
 *
 * 0.25.0: كاش على القرص (ImageDiskCache) — كل صورة ناجحة بتتحفظ في
 * filesDir/image-cache، والقراءة بقت منه قبل الشبكة، وبحد أقصى 8 ميجا (الأقدم
 * بيتشال الأول). وكمان كل تحميل بيعدّي على NetGate (3 طلبات في نفس الوقت).
 */

private const val TIMEOUT_MS = 6_000
private const val MAX_CACHE = 24
private const val MAX_PX = 256

/** أقصى مقاس مسموح لأي صورة في الواجهة. */
private val MaxImageSize: Dp = 128.dp

/** كاش صغير في الذاكرة: 24 صورة بس، والأقدم بيتشال أول ما نعدّي الحد. */
object ImageCache {

    private val entries = object : LinkedHashMap<String, ImageBitmap>(MAX_CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>): Boolean =
            size > MAX_CACHE
    }

    /** روابط فشلت مرة — مش بنعاود نطلبها تاني في نفس تشغيل التطبيق (0.21.0). */
    private val failed = HashSet<String>()

    fun get(url: String): ImageBitmap? = synchronized(entries) { entries[url] }

    fun put(url: String, image: ImageBitmap) {
        synchronized(entries) {
            entries[url] = image
            failed.remove(url)
        }
    }

    fun markFailed(url: String) {
        synchronized(entries) { failed.add(url) }
    }

    fun hasFailed(url: String): Boolean = synchronized(entries) { failed.contains(url) }

    fun count(): Int = synchronized(entries) { entries.size }

    fun failedCount(): Int = synchronized(entries) { failed.size }

    /** بيمسح الذاكرة والروابط الفاشلة — بيتنادى مع «مسح البيانات المؤقتة» في الإعدادات. */
    fun clear() {
        synchronized(entries) {
            entries.clear()
            failed.clear()
        }
    }
}

/**
 * كاش الصور على القرص (0.25.0).
 *
 * - كل صورة ناجحة بتتحفظ كـPNG بالمقاس اللي انعرض (حد 256 بكسل) — صغيرة جدًا.
 * - القراءة من القرص قبل الشبكة، فالشعارات وصور الهدافين بتظهر من غير نت.
 * - الحد الأقصى 8 ميجا، ولو عدّينا بنمسح الأقدم (lastModified) لحد ما نرجع تحت الحد.
 */
object ImageDiskCache {

    private const val FOLDER = "image-cache"
    private const val MAX_BYTES = 8L * 1024 * 1024

    @Volatile
    private var appContext: Context? = null

    fun attach(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    private fun folder(): File? {
        val context = appContext ?: return null
        val dir = File(context.filesDir, FOLDER)
        if (dir.isDirectory) return dir
        return if (dir.mkdirs()) dir else null
    }

    private fun nameFor(link: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(link.toByteArray())
        val builder = StringBuilder(digest.size * 2)
        digest.forEach { byte -> builder.append(String.format("%02x", byte.toInt() and 0xff)) }
        return builder.append(".png").toString()
    }

    fun read(link: String): Bitmap? {
        val dir = folder() ?: return null
        val target = File(dir, nameFor(link))
        if (!target.isFile || target.length() == 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                target.delete()
                null
            } else {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeFile(target.absolutePath, options)
            }
        } catch (error: Exception) {
            null
        }
    }

    fun write(link: String, bitmap: Bitmap) {
        val dir = folder() ?: return
        val target = File(dir, nameFor(link))
        try {
            FileOutputStream(target).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            trim()
        } catch (error: Exception) {
            if (target.exists()) target.delete()
        }
    }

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

    /** بيمسح كل الصور المحفوظة وبيرجع المساحة اللي اتفرغت بالبايت. */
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
        return freed
    }

    /** بيمنع الكاش يكبر: بيمسح الأقدم لحد ما الحجم يرجع تحت 8 ميجا. */
    private fun trim() {
        val dir = folder() ?: return
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = 0L
        files.forEach { file -> total += file.length() }
        if (total <= MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total > MAX_BYTES) {
                val size = file.length()
                if (file.delete()) total -= size
            }
        }
    }
}

/**
 * صورة دائرية من لينك: شعار نادي أو صورة لاعب.
 *
 * - بتقرأ من كاش الذاكرة فورًا، وبعده من كاش القرص.
 * - ولو مفيش، بتحمّل من الشبكة في LaunchedEffect على IO (بحد 6 ثواني) وتحفظها على القرص.
 * - بتقصّر الصورة لـ256 بكسل قبل ما تتحول ImageBitmap (الجهاز 1 جيجا).
 * - لو مفيش لينك أو التحميل فشل: دايرة ذهبية بالحرف.
 *
 * 0.90.20: الشعار بكامل صورته (ContentScale.Fit) مع هامش داخلي خفيف وقص-rounded
 * ناعم بدل Crop/الدايرة اللي كانوا بيقصّوا أطراف الشعارات.
 */
@Composable
fun RemoteImage(
    url: String?,
    size: Dp,
    letter: String,
    modifier: Modifier = Modifier,
) {
    val target = if (size > MaxImageSize) MaxImageSize else size
    val link = url.orEmpty()
    var image by remember(link) { mutableStateOf(ImageCache.get(link)) }

    LaunchedEffect(link) {
        if (link.isBlank()) return@LaunchedEffect
        if (image != null) return@LaunchedEffect
        if (ImageCache.hasFailed(link)) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) { load(link) }
        if (loaded != null) {
            ImageCache.put(link, loaded)
            image = loaded
        } else {
            ImageCache.markFailed(link)
        }
    }

    Box(modifier = modifier.size(target), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(RoundedCornerShape(percent = 16)),
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(Gold.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = letter.trim().take(1).ifBlank { "•" },
                    color = Gold,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** القرص الأول، وبعده الشبكة — والاتنين بحد أقصى 3 طلبات في نفس الوقت. */
private suspend fun load(link: String): ImageBitmap? {
    val saved = ImageDiskCache.read(link)
    if (saved != null) return saved.asImageBitmap()
    return NetGate.limit {
        val bytes = downloadBytes(link) ?: return@limit null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: return@limit null
        ImageDiskCache.write(link, bitmap)
        bitmap.asImageBitmap()
    }
}

private fun downloadBytes(link: String): ByteArray? {
    var connection: HttpURLConnection? = null
    return try {
        connection = (URL(link).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SaqoulaTV")
        }
        if (connection.responseCode !in 200..299) {
            null
        } else {
            connection.inputStream.use { it.readBytes() }
        }
    } catch (error: Exception) {
        null
    } finally {
        connection?.disconnect()
    }
}

private fun sampleSize(width: Int, height: Int): Int {
    if (width <= 0 || height <= 0) return 1
    val longest = if (width > height) width else height
    var sample = 1
    while (longest / sample > MAX_PX) sample *= 2
    return sample
}
