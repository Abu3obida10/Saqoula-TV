package com.saqoula.tv.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text

/**
 * 0.90.x: سطر واحد بلا قص ولا «...» — الخط بيصغر لوحده لحد ما النص كله يوسع في السطر.
 * 0.90.37: القياس بقى مرة واحدة لكل (نص + عرض + ستايل) مع كاش مشترك بين كل الشاشات،
 * والبحث عن المقاس binary search (٥–٦ قياسات بحد أقصى بدل ما ينزل 0.5sp في حلقة طويلة).
 * قبل كده كانت شاشة الإعدادات بتقيس عشرات النصوص في أول فتح وكل واحد فيه TextMeasurer
 * وكاش لوحده، فكانت بتجمّد الجهاز (1 جيجا رام) ثواني.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    softWrap: Boolean = true,
    minFontSize: TextUnit = 4.sp,
    expand: Boolean = false,
) {
    val base = LocalTextStyle.current
    val startSize = when {
        fontSize.value.isFinite() && fontSize.value > 0f -> fontSize.value
        base.fontSize.value.isFinite() && base.fontSize.value > 0f -> base.fontSize.value
        else -> 14f
    }
    val floorSize = (if (minFontSize.value.isFinite() && minFontSize.value > 0f) minFontSize.value else 4f)
        .coerceAtMost(startSize)
        .coerceAtLeast(3f)
    val merged: TextStyle = base.copy(
        color = if (color != Color.Unspecified) color else base.color,
        fontSize = startSize.sp,
        fontStyle = fontStyle ?: base.fontStyle,
        fontWeight = fontWeight ?: base.fontWeight,
        fontFamily = fontFamily ?: base.fontFamily,
        letterSpacing = if (letterSpacing.value.isFinite()) letterSpacing else base.letterSpacing,
        textDecoration = textDecoration ?: base.textDecoration,
        textAlign = textAlign ?: base.textAlign,
        lineHeight = if (lineHeight.value.isFinite()) lineHeight else base.lineHeight,
    )
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val direction = LocalLayoutDirection.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val key = AutoSizeKey(
            text = text,
            maxWidthPx = maxWidthPx,
            style = merged,
            startSize = startSize,
            floorSize = floorSize,
            direction = direction,
            density = density.density,
            fontScale = density.fontScale,
        )
        val fitted = remember(key) {
            AutoSizeCache.get(key) ?: measureFittedSize(measurer, key).also { AutoSizeCache.put(key, it) }
        }
        val scaledLineHeight = if (lineHeight.value.isFinite() && lineHeight.value > 0f && startSize > 0f) {
            (lineHeight.value * fitted / startSize).sp
        } else {
            merged.lineHeight
        }
        Text(
            text = text,
            modifier = if (expand) Modifier.fillMaxWidth() else Modifier,
            color = merged.color,
            fontSize = fitted.sp,
            fontStyle = merged.fontStyle,
            fontWeight = merged.fontWeight,
            fontFamily = merged.fontFamily,
            letterSpacing = merged.letterSpacing,
            textDecoration = merged.textDecoration,
            textAlign = merged.textAlign,
            lineHeight = scaledLineHeight,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private data class AutoSizeKey(
    val text: String,
    val maxWidthPx: Int,
    val style: TextStyle,
    val startSize: Float,
    val floorSize: Float,
    val direction: LayoutDirection,
    val density: Float,
    val fontScale: Float,
)

/** كاش مشترك لكل الشاشات: نفس النص بنفس العرض ما يتقاسش تاني. */
private object AutoSizeCache {
    private const val LIMIT = 600
    private val entries = LinkedHashMap<AutoSizeKey, Float>(128, 0.75f, true)

    @Synchronized
    fun get(key: AutoSizeKey): Float? = entries[key]

    @Synchronized
    fun put(key: AutoSizeKey, value: Float) {
        entries[key] = value
        if (entries.size > LIMIT) {
            val iterator = entries.keys.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
    }
}

private fun measureFittedSize(measurer: TextMeasurer, key: AutoSizeKey): Float {
    if (key.maxWidthPx <= 0 || key.maxWidthPx == Int.MAX_VALUE || key.text.isEmpty()) return key.startSize
    fun fits(size: Float): Boolean = measurer.measure(
        text = key.text,
        style = key.style.copy(fontSize = size.sp),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        layoutDirection = key.direction,
    ).size.width <= key.maxWidthPx
    if (fits(key.startSize)) return key.startSize
    if (!fits(key.floorSize)) return key.floorSize
    var low = key.floorSize
    var high = key.startSize
    repeat(7) {
        val mid = (low + high) / 2f
        if (fits(mid)) low = mid else high = mid
    }
    return low
}
