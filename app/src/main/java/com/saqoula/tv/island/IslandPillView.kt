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
import com.saqoula.tv.data.IslandCore
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.data.IslandSettings
import com.saqoula.tv.ui.ltrNumbersIn
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import java.util.concurrent.Executors

/**
 * 0.90.53: بيل الجزيرة كنافذة عزل — نفس شكل ومقاسات الجزيرة الجوهرية بالظبط:
 * حواف دايرة كاملة، خلفية داكنة شفافة، حد ذهبي رفيع، صور اللاعبين دائرية بإطار،
 * النتيجة في كبسولة ذهبية، والدقيقة بالأحمر، وAutoSize من غير أي قص أو تداخل.
 */
class IslandPillView(context: Context) : View(context) {

    private var alert: IslandAlert? = null
    private val density = resources.displayMetrics.density.coerceAtLeast(1f)
    private val scaledDensity = resources.displayMetrics.scaledDensity.coerceAtLeast(1f)
    private val navy = Color.parseColor("#0E1626")
    private val gold = Color.parseColor("#D9A441")
    private val ink = Color.parseColor("#F5F1E6")
    private val liveRed = Color.parseColor("#FF5C5C")
    private val avatarBg = Color.parseColor("#1B2638")

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = navy }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val scoreBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gold }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        typeface = loadTypeface(R.font.plex_bold, Typeface.DEFAULT_BOLD)
        textAlign = Paint.Align.RIGHT
    }
    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        typeface = loadTypeface(R.font.plex_regular, Typeface.DEFAULT)
        textAlign = Paint.Align.RIGHT
    }
    private val minutePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = liveRed
        typeface = loadTypeface(R.font.plex_bold, Typeface.DEFAULT_BOLD)
        textAlign = Paint.Align.RIGHT
    }
    private val scorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold, Typeface.DEFAULT_BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold, Typeface.DEFAULT_BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val avatarLetterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gold
        typeface = loadTypeface(R.font.plex_bold, Typeface.DEFAULT_BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val avatarBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = avatarBg }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val localBitmaps = HashMap<String, Bitmap?>()

    private fun loadTypeface(resId: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback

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
        val prefs = IslandSettings.state
        val scale = prefs.scale
        val radius = h / 2f
        rect.set(0f, 0f, w, h)

        // خلفية داكنة شفافة + حد ذهبي رفيع (نفس الجزيرة الجوهرية)
        bgPaint.color = navy
        bgPaint.alpha = (prefs.backgroundAlpha.coerceIn(0f, 1f) * 255f).toInt()
        canvas.drawRoundRect(rect, radius, radius, bgPaint)
        borderPaint.strokeWidth = 1f * density
        borderPaint.alpha = 140
        canvas.drawRoundRect(rect, radius, radius, borderPaint)

        val pad = 10f * scale * density
        var left = pad
        var right = w - pad

        // النتيجة في كبسولة ذهبية على الشمال
        val score = a.score?.trim().orEmpty()
        if (score.isNotEmpty()) {
            val textSize = 13f * scale * scaledDensity
            scorePaint.textSize = textSize
            val textWidth = scorePaint.measureText(score)
            val padH = 7f * scale * density
            val pillW = textWidth + padH * 2f
            val pillH = minOf(h - 10f * scale * density, textSize + 7f * density)
            val pillTop = (h - pillH) / 2f
            rect.set(left, pillTop, left + pillW, pillTop + pillH)
            scoreBgPaint.color = gold
            scoreBgPaint.alpha = 42
            canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, scoreBgPaint)
            borderPaint.strokeWidth = 1f * density
            borderPaint.alpha = 140
            canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, borderPaint)
            val baseline = h / 2f - (scorePaint.descent() + scorePaint.ascent()) / 2f
            canvas.drawText(score, left + pillW / 2f, baseline, scorePaint)
            left += pillW + 8f * scale * density
        }

        // الصور الدائرية على اليمين (نفس ترتيب الجزيرة الجوهرية في RTL)
        val people = a.kind == IslandKind.GOAL || a.kind == IslandKind.SUBSTITUTION
        val avatarSize = 22f * scale * density
        val logoSize = 20f * scale * density
        val gap = 2f * density
        if (people && (a.player != null || a.partner != null)) {
            var x = right - avatarSize
            drawAvatar(canvas, x, (h - avatarSize) / 2f, avatarSize, a.playerPhoto, a.player)
            if (a.partner != null) {
                x = right - avatarSize * 2f - gap
                drawAvatar(canvas, x, (h - avatarSize) / 2f, avatarSize, a.partnerPhoto, a.partner)
                right -= (avatarSize * 2f + gap)
            } else {
                right -= avatarSize
            }
            right -= 8f * scale * density
        } else if (a.homeLogo != null || a.awayLogo != null) {
            var x = right - logoSize
            drawAvatar(canvas, x, (h - logoSize) / 2f, logoSize, a.homeLogo, a.title.take(1))
            if (a.awayLogo != null) {
                x = right - logoSize * 2f - gap
                drawAvatar(canvas, x, (h - logoSize) / 2f, logoSize, a.awayLogo, a.title.take(1))
                right -= (logoSize * 2f + gap)
            } else {
                right -= logoSize
            }
            right -= 8f * scale * density
        } else {
            val box = 18f * scale * density
            val cx = right - box / 2f
            markPaint.textSize = 13f * scale * scaledDensity
            val baseline = h / 2f - (markPaint.descent() + markPaint.ascent()) / 2f
            canvas.drawText(markOf(a), cx, baseline, markPaint)
            right -= box + 8f * scale * density
        }

        val available = (right - left).coerceAtLeast(1f)
        val liveDetail = a.detail?.trim().orEmpty()

        // حدث لايف (هدف/تبديل): سطرين — الهداف + الدقيقة الحمرا فوق، الفريق + الاسيست تحت.
        if (people && liveDetail.isNotEmpty()) {
            val (head, minute) = IslandCore.splitTitleMinute(a.title)
            val headText = ltrNumbersIn(head)
            val minuteText = minute?.let { ltrNumbersIn(it) }
            val detailText = ltrNumbersIn(liveDetail)
            val gapPx = 6f * scale * density
            val minSp = 9.5f * scale
            var sizeSp = 15f * scale
            minutePaint.textSize = 12.5f * scale * scaledDensity
            val minuteW = minuteText?.let { minutePaint.measureText(it) } ?: 0f
            while (sizeSp > minSp) {
                textPaint.textSize = sizeSp * scaledDensity
                val headW = textPaint.measureText(headText)
                val need = headW + if (minuteText != null) gapPx + minuteW else 0f
                if (need <= available) break
                sizeSp -= 0.5f
            }
            textPaint.textSize = sizeSp.coerceAtLeast(minSp) * scaledDensity
            val headW = textPaint.measureText(headText)
            val line1Center = h * 0.34f
            val line1Baseline = line1Center - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.save()
            canvas.clipRect(left, 0f, right, h)
            canvas.drawText(headText, right, line1Baseline, textPaint)
            if (minuteText != null && headW + gapPx + minuteW <= available + 1f) {
                val minuteBaseline = line1Center - (minutePaint.descent() + minutePaint.ascent()) / 2f
                canvas.drawText(minuteText, right - headW - gapPx, minuteBaseline, minutePaint)
            }
            var detailSp = 11.5f * scale
            val detailMin = 8.5f * scale
            while (detailSp > detailMin) {
                detailPaint.textSize = detailSp * scaledDensity
                if (detailPaint.measureText(detailText) <= available) break
                detailSp -= 0.5f
            }
            detailPaint.textSize = detailSp.coerceAtLeast(detailMin) * scaledDensity
            detailPaint.color = ink
            detailPaint.alpha = 200
            val line2Center = h * 0.68f
            val line2Baseline = line2Center - (detailPaint.descent() + detailPaint.ascent()) / 2f
            canvas.drawText(detailText, right, line2Baseline, detailPaint)
            canvas.restore()
            return
        }

        // باقي التنبيهات: سطر واحد AutoSize
        val line = ltrNumbersIn(listOfNotNull(a.title, a.detail).joinToString(" · ").trim())
        val minSp = 9f * scale
        var sizeSp = 15f * scale
        while (sizeSp > minSp) {
            textPaint.textSize = sizeSp * scaledDensity
            if (textPaint.measureText(line) <= available) break
            sizeSp -= 0.5f
        }
        textPaint.textSize = sizeSp.coerceAtLeast(minSp) * scaledDensity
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
        } else {
            avatarBgPaint.color = avatarBg
            canvas.drawCircle(cx, cy, size / 2f, avatarBgPaint)
            val ch = letter?.trim()?.take(1)?.uppercase()?.ifBlank { "?" } ?: "?"
            avatarLetterPaint.textSize = size * 0.46f
            val baseline = cy - (avatarLetterPaint.descent() + avatarLetterPaint.ascent()) / 2f
            canvas.drawText(ch, cx, baseline, avatarLetterPaint)
        }
        // إطار ذهبي رفيع حوالين الدايرة
        borderPaint.strokeWidth = 1f * density
        borderPaint.alpha = 150
        canvas.drawCircle(cx, cy, size / 2f, borderPaint)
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
