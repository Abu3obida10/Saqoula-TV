package com.saqoula.tv.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.SaqoulaType
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.LinkedHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * تحميل الصور — سقولة TV
 *
 * مفيش مكتبات جديدة: HttpURLConnection + BitmapFactory بس. كل تحميل بيحصل على
 * Dispatchers.IO، والـ main thread عمره ما بيستنى شبكة. لو التحميل فشل بترجع
 * الدايرة الذهبية بالحرف زي الأول، فالشاشة عمرها ما بتفضل فاضية.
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

    fun get(url: String): ImageBitmap? = synchronized(entries) { entries[url] }

    fun put(url: String, image: ImageBitmap) {
        synchronized(entries) { entries[url] = image }
    }

    fun count(): Int = synchronized(entries) { entries.size }
}

/**
 * صورة دائرية من لينك: شعار نادي أو صورة لاعب.
 *
 * - بتقرأ من الكاش فورًا لو موجودة.
 * - بتعمل التحميل في LaunchedEffect على IO، بحد 6 ثواني.
 * - بتقصّر الصورة لـ 256 بكسل قبل ما تتحول ImageBitmap (الجهاز 1 جيجا).
 * - لو مفيش لينك أو التحميل فشل: دايرة ذهبية بالحرف.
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
        val loaded = withContext(Dispatchers.IO) { download(link) }
        if (loaded != null) {
            ImageCache.put(link, loaded)
            image = loaded
        }
    }

    Box(modifier = modifier.size(target), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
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

private fun download(link: String): ImageBitmap? {
    var connection: HttpURLConnection? = null
    var opened: BufferedInputStream? = null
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
            val stream = BufferedInputStream(connection.inputStream)
            opened = stream
            stream.mark(64 * 1024)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(stream, null, bounds)
            stream.reset()
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
        }
    } catch (error: Exception) {
        null
    } finally {
        try {
            opened?.close()
        } catch (ignored: Exception) {
            Unit
        }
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
