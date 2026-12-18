package com.saqoula.tv.island

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.saqoula.tv.R
import com.saqoula.tv.data.IslandAlert
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.ui.ltrNumbersIn
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.Executors

/** بيل الجزيرة كنافذة عزل: نفس المقاسات والألوان بتاعة الجزيرة الأصلية. */
class IslandPillView(context: Context) : View(context) {

    private var alert: IslandAlert? = null
    private val density = resources.displayMetrics.density.coerceAtLeast(1f)
    private val scaledDensity = resources.displayMetrics.scaledDensity.coerceAtLeast(1f)
    private val navy = Color.parseColor("#0E1626")
    private val gold = Color.parseColor("#D9A441")
    private val ink = Color.parseColor("#F5F1E6")

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        typeface = loadTypeface(R.font.plex_bold)
        textAlign = Paint.Align.RIGHT
    }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold)
        textAlign = Paint.Align.LEFT
        textSize = 14f * scaledDensity
    }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold)
        textAlign = Paint.Align.CENTER
        textSize = 13f * scaledDensity
    }
    private val avatarLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold)
        textAlign = Paint.Align.CENTER
        textSize = 12f * scaledDensity
    }
    private val avatarBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B2638") }
    private val avatarBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val localBitmaps = HashMap<String, Bitmap?>()

    private fun loadTypeface(resId: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT_BOLD

    fun setAlert(value: IslandAlert?) {
        alert = value
        if (value == null) {
            invalidate()
            return
        }
        listOfNotNull(value.playerPhoto, value.partnerPhoto, value.homeLogo, value.awayLogo)
            .distinct()
            .forEach { url ->
                val cached = IslandBitmaps.get(url)
                if (cached != null) {
                    localBitmaps[url] = cached
                } else {
                    IslandBitmaps.load(url) { bmp ->
                        localBitmaps[url] = bmp
                        postInvalidate()
                    }
                }
            }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val a = alert ?: return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        rect.set(0f, 0f, w, h)
        val radius = h / 2f
        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val pad = 12f * density
        var left = pad
        var right = w - pad

        val score = a.score?.trim().orEmpty()
        if (score.isNotEmpty()) {
            val baseline = h / 2f - (scorePaint.descent() + scorePaint.ascent()) / 2f
            canvas.drawText(score, left, baseline, scorePaint)
            left += scorePaint.measureText(score) + 8f * density
        }

        val avatar = 20f * density
        val gap = 3f * density
        val people = a.kind == IslandKind.GOAL || a.kind == IslandKind.SUBSTITUTION
        if (people && (a.player != null || a.partner != null)) {
            var x = right - avatar
            drawAvatar(canvas, x, (h - avatar) / 2f, avatar, a.playerPhoto, a.player)
            if (a.partner != null) {
                x = right - avatar * 2f - gap
                drawAvatar(canvas, x, (h - avatar) / 2f, avatar, a.partnerPhoto, a.partner)
                right -= (avatar * 2f + gap)
            } else {
                right -= avatar
            }
            right -= 8f * density
        } else if (a.homeLogo != null || a.awayLogo != null) {
            var x = right - avatar
            drawAvatar(canvas, x, (h - avatar) / 2f, avatar, a.homeLogo, a.title.take(1))
            if (a.awayLogo != null) {
                x = right - avatar * 2f - gap
                drawAvatar(canvas, x, (h - avatar) / 2f, avatar, a.awayLogo, a.title.take(1))
                right -= (avatar * 2f + gap)
            } else {
                right -= avatar
            }
            right -= 8f * density
        } else {
            val box = 18f * density
            val cx = right - box / 2f
            markPaint.textAlign = Paint.Align.CENTER
            val baseline = h / 2f - (markPaint.descent() + markPaint.ascent()) / 2f
            canvas.drawText(markOf(a), cx, baseline, markPaint)
            right -= box + 8f * density
        }

        val line = ltrNumbersIn(listOfNotNull(a.title, a.detail).joinToString(" · ").trim())
        val available = (right - left).coerceAtLeast(1f)
        var sizeSp = 15f
        while (sizeSp > 9f) {
            textPaint.textSize = sizeSp * scaledDensity
            if (textPaint.measureText(line) <= available) break
            sizeSp -= 0.5f
        }
        textPaint.textSize = sizeSp.coerceAtLeast(9f) * scaledDensity
        val baseline = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.save()
        canvas.clipRect(left, 0f, right, h)
        canvas.drawText(line, right, baseline, textPaint)
        canvas.restore()
    }

    private fun drawAvatar(canvas: Canvas, x: Float, y: Float, size: Float, url: String?, letter: String?) {
        val cx = x + size / 2f
        val cy = y + size / 2f
        val bmp = url?.let { localBitmaps[it] ?: IslandBitmaps.get(it) }
        if (bmp != null) {
            clip.reset()
            clip.addCircle(cx, cy, size / 2f, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            rect.set(x, y, x + size, y + size)
            canvas.drawBitmap(bmp, null, rect, bitmapPaint)
            canvas.restore()
            return
        }
        canvas.drawCircle(cx, cy, size / 2f, avatarBgPaint)
        canvas.drawCircle(cx, cy, size / 2f, avatarBorderPaint)
        val ch = letter?.trim()?.take(1)?.uppercase()?.ifBlank { "?" } ?: "?"
        val baseline = cy - (avatarLetterPaint.descent() + avatarLetterPaint.ascent()) / 2f
        canvas.drawText(ch, cx, baseline, avatarLetterPaint)
    }

    private fun markOf(a: IslandAlert): String = a.icon ?: when (a.kind) {
        IslandKind.GOAL -> "⚽"
        IslandKind.SUBSTITUTION -> "🔁"
        IslandKind.LIVE -> "🔴"
        IslandKind.HALF_TIME -> "⏸"
        IslandKind.FULL_TIME -> "🏁"
        IslandKind.KICKOFF -> "▶"
        IslandKind.PRE_MATCH -> "⏰"
        IslandKind.LINEUP -> "📋"
        IslandKind.FAVORITE_MATCH -> "⭐"
        IslandKind.PRAYER -> "🕌"
        IslandKind.WEATHER -> "🌤"
    }
}

/** تحميل صور اللاعبين والشعارات للنافذة (LruCache صغير + خيطين). */
private object IslandBitmaps {
    private const val SIZE_PX = 96
    private val cache = LruCache<String, Bitmap>(24)
    private val failed: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val inFlight: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val executor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "island-photo").apply { isDaemon = true }
    }

    fun get(url: String): Bitmap? = cache.get(url)

    fun load(url: String, onDone: (Bitmap?) -> Unit) {
        if (url.isBlank()) return
        cache.get(url)?.let { onDone(it); return }
        if (url in failed) return
        if (!inFlight.add(url)) return
        executor.execute {
            val bitmap = runCatching {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 6_000
                conn.readTimeout = 6_000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "SaqoulaTV")
                try {
                    val raw = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (raw == null) null else Bitmap.createScaledBitmap(raw, SIZE_PX, SIZE_PX, true)
                } finally {
                    runCatching { conn.disconnect() }
                }
            }.getOrNull()
            inFlight.remove(url)
            if (bitmap != null) cache.put(url, bitmap) else failed.add(url)
            android.os.Handler(android.os.Looper.getMainLooper()).post { onDone(bitmap) }
        }
    }
}
