package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line

/**
 * 0.91.0 — لغة التصميم الجديدة للرئيسية والدرج (زجاج خفيف بدون blur).
 *
 * كل حاجة هنا رسم بـ drawBehind + Brush: مفيش صور ومفيش Blur (خفيف على 1GB رام
 * و Mali-G31)، ومفيش Layout بيعيد القياس في كل إطار.
 */
internal object HomeGlass {

    /** لون النص الغامق فوق الخلفية الذهبية وقت الفوكس (تباين عالي من بعيد). */
    val inkDark = Color(0xFF0B1322)

    val panelTop: Color get() = CardNavyHigh.copy(alpha = 0.94f)
    val panelBottom: Color get() = CardNavy.copy(alpha = 0.90f)
    val edge: Color get() = Line.copy(alpha = 0.90f)
}

/**
 * خلفية «زجاج» خفيفة لأي كارت/لوحة: تدرّج رأسي (كحلي فاتح ← كحلي غامق) + إطار
 * رقيق + خط ذهبي رفيع عند أعلى العنصر.
 *
 * الفوكس: تدرّج أقوى + إطار ذهبي 2dp + الخط الذهبي يلمع — واضح من بعيد على التلفزيون.
 * strong = true بيخلي اللوحة معتمة أكتر (للهيدر ولوحة الدرج).
 *
 * ملاحظة أداء: مفيش clip هنا، عشان حلقة الفوكس (focusLift) اللي برّه الحدود تفضل ظاهرة.
 */
@Composable
internal fun Modifier.glassPanel(
    shape: RoundedCornerShape,
    focused: Boolean = false,
    strong: Boolean = false,
    showAccent: Boolean = true,
): Modifier {
    val top = if (focused || strong) CardNavyHigh.copy(alpha = 0.98f) else HomeGlass.panelTop
    val bottom = if (focused || strong) CardNavy.copy(alpha = 0.96f) else HomeGlass.panelBottom
    val edge = if (focused) Gold else HomeGlass.edge
    val edgeWidth = if (focused) 2.dp else 1.dp
    val accentAlpha = if (focused) 0.95f else 0.55f
    return this
        .background(brush = Brush.verticalGradient(listOf(top, bottom)), shape = shape)
        .border(width = edgeWidth, color = edge, shape = shape)
        .drawBehind {
            if (!showAccent) return@drawBehind
            val w = size.width
            val lineW = w * 0.36f
            val x = (w - lineW) / 2f
            val y = 2.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Gold.copy(alpha = accentAlpha),
                        Color.Transparent,
                    ),
                    startX = x,
                    endX = x + lineW,
                ),
                start = Offset(x, y),
                end = Offset(x + lineW, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
}
