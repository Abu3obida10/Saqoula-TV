package com.saqoula.tv.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

// ألوان الهوية — كحلي وذهبي، والبنفسجي مستبعد بقرار صاحب المشروع (14 ديسمبر 2026)

// كحلي
val NavyTop = Color(0xFF060A14)
val DeepNavy = Color(0xFF0B1220)
val NavyMid = Color(0xFF101A2C)
val CardNavy = Color(0xFF14233D)
val CardNavyHigh = Color(0xFF1B2C4F)
val NavyDeepLine = Color(0xFF22385C)
val Line = Color(0xFF2A3B57)
val LineStrong = Color(0xFF4A6EA8)

// ذهبي
val GoldDeep = Color(0xFF8A6B1F)
val Gold = Color(0xFFD4AF37)
val GoldSoft = Color(0xFFE8CD7A)

// محايد
val SoftWhite = Color(0xFFF5F1E6)
val Muted = Color(0xFF9FB0C9)
val Slate = Color(0xFF6B7C96)

// دلالي
val Live = Color(0xFFFF5C5C)
val AlertRed = Color(0xFFB3261E)
val AlertRedDeep = Color(0xFF3A1414)
val AlertRedSoft = Color(0xFFFF8A7A)
val Success = Color(0xFF3BD08A)
val Warning = Color(0xFFF2B23C)
val RoyalTeal = Color(0xFF1B8A8F)
val TealDeep = Color(0xFF0E3A44)

// خلفية الشاشة: تدرج نيفي غامق (مكان الأسود الصريح) + لمعة ذهبية خفيفة في الكورنر
val BackdropTop = NavyTop
val BackdropMid = NavyMid
val BackdropBottom = DeepNavy
const val BackdropGlowAlpha = 0.12f

private val SaqoulaColors = darkColorScheme(
    primary = Gold,
    onPrimary = DeepNavy,
    primaryContainer = GoldDeep,
    onPrimaryContainer = GoldSoft,
    secondary = RoyalTeal,
    onSecondary = DeepNavy,
    secondaryContainer = TealDeep,
    onSecondaryContainer = SoftWhite,
    tertiary = GoldSoft,
    onTertiary = DeepNavy,
    background = DeepNavy,
    onBackground = SoftWhite,
    surface = CardNavy,
    onSurface = SoftWhite,
    surfaceVariant = CardNavyHigh,
    onSurfaceVariant = Muted,
    outline = Line,
    outlineVariant = LineStrong,
    error = Live,
    onError = DeepNavy,
    errorContainer = AlertRedDeep,
    onErrorContainer = AlertRedSoft,
    scrim = Color(0xB3000000),
)

/**
 * سلم الخط العربي: أصغر حاجة 16sp للتعليقات، والأساسي 20sp.
 */
object SaqoulaType {
    val caption: TextUnit = 16.sp
    val body: TextUnit = 20.sp
    val bodyLarge: TextUnit = 22.sp
    val title: TextUnit = 28.sp
    val headline: TextUnit = 40.sp
    val score: TextUnit = 44.sp
}

/**
 * مدد الحركة: 90 / 140 / 180 / 220 / 260ms.
 * الأسماء القديمة (quick / standard / entrance / emphasis) سايبينها زي ما هي
 * عشان أي كود قديم يفضل يبني، وهي مجرد أسماء تانية لنفس الأرقام.
 */
object SaqoulaMotion {
    const val instant = 0

    /** لون، شفافية صغيرة، ضغطة زرار */
    const val xs = 90

    /** فوكس، إطار، Scale الكارت */
    const val s = 140

    /** إطار الفوكس، ظهور طبقة، Scrim */
    const val m = 180

    /** دخول شاشة، لوحة القائمة الجانبية */
    const val l = 220

    /** أقصى مدة مسموحة: دخول العناصر و Shimmer */
    const val xl = 260

    // أسماء الأقدم — نفس الأرقام
    const val quick = xs
    const val standard = s
    const val entrance = m
    const val emphasis = l

    /** فوكس الكارت (focusLift) */
    const val focus = m

    /** ضغطة الريموت (pressBounce) */
    const val press = xs

    /** دخول عنصر واحد (entranceStagger) */
    const val entranceStagger = xl

    /** فاصل التتابع بين عنصر واللي بعده */
    const val stagger = 60

    /** دورة الشيمر */
    const val shimmer = 1100

    /** نبضة نقطة المباشر */
    const val pulse = 1400

    const val focusScale = 1.04f
    const val pressScale = 0.97f

    /** مسافة دخول العنصر من تحت */
    val entranceRise = 16.dp
}

/** منحنيات الحركة — مقابلة لجدول ease في docs/DESIGN.md */
object SaqoulaEase {
    val standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val decelerate: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val accelerate: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val linear: Easing = LinearEasing

    /** بديل اختياري للفوكس لو الأرقام على الجهاز طلعت ناعمة */
    val focusSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
}

/** فوكس الكارت. */
object SaqoulaFocus {
    const val borderWidth = 4f
    const val gap = 2f

    val ringWidth = 4.dp
    val ringGap = 2.dp
    val ringColor = Gold
    val haloColor = Gold
    const val haloAlpha = 0.22f
    const val minTargetDp = 72
}

/** شبكة المسافات: 8dp أساس، والمسموح 4 / 8 / 12 / 16 / 24 / 32 / 48 / 64. */
object SaqoulaSpace {
    val Grid = 8.dp
    val S4 = 4.dp
    val S8 = 8.dp
    val S12 = 12.dp
    val S16 = 16.dp
    val S24 = 24.dp
    val S32 = 32.dp
    val S48 = 48.dp
    val S64 = 64.dp
}

/** أنصاف الأقطار المسموحة. */
object SaqoulaRadius {
    val Xs = 8.dp
    val S = 12.dp
    val M = 16.dp
    val Card = 20.dp
    val L = 28.dp
    val Pill = 999.dp
}

/** سقف الذهبي في المساحة الخلفية (باقي الشاشة كحلي). */
const val GOLD_BUDGET = 0.15f

@Composable
fun SaqoulaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SaqoulaColors,
        typography = Typography(),
        content = content,
    )
}
