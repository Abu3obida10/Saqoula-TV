package com.saqoula.tv.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text

/**
 * 0.90.x: سطر واحد بلا قص ولا «...» — الخط بيصغر لوحده لحد ما النص كله يوسع في السطر.
 * نفس فكرة AutoFitIslandLine في DynamicIsland لكن بيدعم كل مقاسات الخطوط والتحاذي.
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
    val measurer = rememberTextMeasurer()
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fitted = remember(text, maxWidthPx, merged, startSize, floorSize, direction) {
            if (maxWidthPx <= 0 || maxWidthPx == Int.MAX_VALUE || text.isEmpty()) {
                startSize
            } else {
                fun widthAt(size: Float): Int = measurer.measure(
                    text = text,
                    style = merged.copy(fontSize = size.sp),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    layoutDirection = direction,
                ).size.width
                if (widthAt(startSize) <= maxWidthPx) {
                    startSize
                } else {
                    var size = startSize
                    while (size > floorSize) {
                        val next = (size - 0.5f).coerceAtLeast(floorSize)
                        if (widthAt(next) <= maxWidthPx) {
                            size = next
                            break
                        }
                        size = next
                    }
                    size
                }
            }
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
