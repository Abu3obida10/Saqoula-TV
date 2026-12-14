package com.saqoula.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

// ألوان الهوية — كحلي وذهبي، والبنفسجي مستبعد بقرار صاحب المشروع (14 ديسمبر 2026)
val Gold = Color(0xFFD4AF37)
val GoldSoft = Color(0xFFE8CD7A)
val DeepNavy = Color(0xFF0B1220)
val CardNavy = Color(0xFF14233D)
val CardNavyHigh = Color(0xFF1B2C4F)
val SoftWhite = Color(0xFFF5F1E6)
val Muted = Color(0xFF9FB0C9)
val AlertRed = Color(0xFFB3261E)
val Line = Color(0xFF2A3B57)
val RoyalTeal = Color(0xFF1B8A8F)

private val SaqoulaColors = darkColorScheme(
    primary = Gold,
    onPrimary = DeepNavy,
    secondary = RoyalTeal,
    onSecondary = SoftWhite,
    background = DeepNavy,
    onBackground = SoftWhite,
    surface = CardNavy,
    onSurface = SoftWhite,
)

/**
 * سلّم الخط العربي: أصغر حجم 16sp للتعليقات، والأساسي 20sp.
 * الأرقام من docs/DESIGN.md ومحتاجة مراجعة على التلفزيون نفسه من مسافة 3 متر.
 */
object SaqoulaType {
    val caption: TextUnit = 16.sp
    val body: TextUnit = 20.sp
    val bodyLarge: TextUnit = 22.sp
    val title: TextUnit = 28.sp
    val headline: TextUnit = 40.sp
    val score: TextUnit = 44.sp
}

/** مدد الحركة بالمللي ثانية — بسيطة عن قصد للأداء على جهاز 1 جيجا. */
object SaqoulaMotion {
    const val quick = 90
    const val standard = 140
    const val entrance = 180
    const val emphasis = 220
    const val focusScale = 1.045f
}

/** قواعد التركيز على الكروت. */
object SaqoulaFocus {
    const val borderWidth = 4f
    const val gap = 2f
}

/** سقف الذهبي في الشاشة الواحدة. */
const val GOLD_BUDGET = 0.15f

@Composable
fun SaqoulaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SaqoulaColors,
        typography = Typography(),
        content = content,
    )
}
