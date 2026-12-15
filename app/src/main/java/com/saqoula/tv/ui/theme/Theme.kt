package com.saqoula.tv.ui.theme

import android.content.Context
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

// 0.17.0: تلات ثيمات (ذهبي ملكي / أخضر داكن / رمادي فحمي) وتلات خطوط.
// الثيم بيغيّر الخلفية والأكسنت بس، وكل الشاشات بتقرأ نفس أسماء الألوان القديمة
// (Gold, CardNavy, Line, ...) فالتغيير بيتطبق عليها كلها من غير ما نلمس أي شاشة.

/**
 * لوحة ألوان كاملة: خلفية + كروت + خطوط + أكسنت.
 * ألوان الحالة (أحمر/أخضر/أصفر) مش جزء من اللوحة — ثابتة في كل الثيمات.
 */
data class SaqoulaPalette(
    val id: String,
    val label: String,
    val navyTop: Color,
    val deepNavy: Color,
    val navyMid: Color,
    val cardNavy: Color,
    val cardNavyHigh: Color,
    val navyDeepLine: Color,
    val line: Color,
    val lineStrong: Color,
    val accentDeep: Color,
    val accent: Color,
    val accentSoft: Color,
    val muted: Color,
    val glowAlpha: Float,
)

object SaqoulaPalettes {

    /** الافتراضي: كحلي + ذهبي (هوية سقولة من الأول). */
    val ROYAL_GOLD = SaqoulaPalette(
        id = "gold",
        label = "ذهبي ملكي",
        navyTop = Color(0xFF060A14),
        deepNavy = Color(0xFF0B1220),
        navyMid = Color(0xFF101A2C),
        cardNavy = Color(0xFF14233D),
        cardNavyHigh = Color(0xFF1B2C4F),
        navyDeepLine = Color(0xFF22385C),
        line = Color(0xFF2A3B57),
        lineStrong = Color(0xFF4A6EA8),
        accentDeep = Color(0xFF8A6B1F),
        accent = Color(0xFFD4AF37),
        accentSoft = Color(0xFFE8CD7A),
        muted = Color(0xFF9FB0C9),
        glowAlpha = 0.12f,
    )

    /** أخضر داكن: خلفية خضراء غامقة وأكسنت أخضر فاتح. */
    val DARK_GREEN = SaqoulaPalette(
        id = "green",
        label = "أخضر داكن",
        navyTop = Color(0xFF04120C),
        deepNavy = Color(0xFF071A12),
        navyMid = Color(0xFF0A2218),
        cardNavy = Color(0xFF0D2C1E),
        cardNavyHigh = Color(0xFF123A28),
        navyDeepLine = Color(0xFF175036),
        line = Color(0xFF1E5E40),
        lineStrong = Color(0xFF3E9B6C),
        accentDeep = Color(0xFF17633F),
        accent = Color(0xFF38D18A),
        accentSoft = Color(0xFFA8EDC8),
        muted = Color(0xFF9EC4AE),
        glowAlpha = 0.12f,
    )

    /** رمادي فحمي: خلفية فحم وأكسنت فضي فاتح. */
    val CHARCOAL = SaqoulaPalette(
        id = "charcoal",
        label = "رمادي فحمي",
        navyTop = Color(0xFF0B0B0C),
        deepNavy = Color(0xFF121214),
        navyMid = Color(0xFF17171A),
        cardNavy = Color(0xFF1E1E22),
        cardNavyHigh = Color(0xFF292930),
        navyDeepLine = Color(0xFF33333B),
        line = Color(0xFF3C3C45),
        lineStrong = Color(0xFF6E6E7A),
        accentDeep = Color(0xFF4E4E58),
        accent = Color(0xFFD8D8DE),
        accentSoft = Color(0xFFF1F1F4),
        muted = Color(0xFFA7A7B2),
        glowAlpha = 0.10f,
    )

    val all: List<SaqoulaPalette> = listOf(ROYAL_GOLD, DARK_GREEN, CHARCOAL)

    fun byId(id: String?): SaqoulaPalette = all.firstOrNull { it.id == id } ?: ROYAL_GOLD
}

/**
 * اختيار الشكل (الثيم والخط) محفوظ في SharedPreferences وبيرسم على طول.
 * ملاحظة: ده ملف مستقل عن SaqoulaSettings عشان الثيم يتقرأ في كل مكان في التطبيق.
 */
object SaqoulaLook {

    private const val PREFS = "saqoula_look"
    private const val KEY_THEME = "theme_id"
    private const val KEY_FONT = "font_id"
    private const val KEY_FONT_RESET_037 = "font_reset_037"
    private const val KEY_FONT_RESET_059 = "font_reset_059"

    var themeId by mutableStateOf(SaqoulaPalettes.ROYAL_GOLD.id)
        private set

    var fontId by mutableStateOf(SaqoulaFonts.DEFAULT_ID)
        private set

    fun load(context: Context) {
        val prefs = prefs(context)
        themeId = SaqoulaPalettes.byId(prefs.getString(KEY_THEME, null)).id
        // 0.37.0: Cairo افتراضي لكل النصوص — مرة واحدة بنصفّر أي Amiri قديم.
        if (!prefs.getBoolean(KEY_FONT_RESET_037, false)) {
            prefs.edit()
                .putString(KEY_FONT, SaqoulaFonts.DEFAULT_ID)
                .putBoolean(KEY_FONT_RESET_037, true)
                .apply()
        }
        // 0.59.1: كل النصوص بقت IBM Plex Sans Arabic، وأي جهاز كان محفوظ عليه
        // Cairo بيتحول له مرة واحدة (ملف Cairo المتغيّر كان بيكسر حرف الواو).
        if (!prefs.getBoolean(KEY_FONT_RESET_059, false)) {
            prefs.edit()
                .putString(KEY_FONT, SaqoulaFonts.DEFAULT_ID)
                .putBoolean(KEY_FONT_RESET_059, true)
                .apply()
        }
        fontId = SaqoulaFonts.byId(prefs.getString(KEY_FONT, null)).id
    }

    fun setTheme(context: Context, id: String) {
        val palette = SaqoulaPalettes.byId(id)
        themeId = palette.id
        prefs(context).edit().putString(KEY_THEME, palette.id).apply()
    }

    fun setFont(context: Context, id: String) {
        val option = SaqoulaFonts.byId(id)
        fontId = option.id
        prefs(context).edit().putString(KEY_FONT, option.id).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

// ---------------------------------------------------------------------------
// الخطوط: ملفات TTF بتتحمّل مرة واحدة وقت البناء في app/src/main/res/font
// (شوف app/build.gradle.kts و docs/FONTS.md). مفيش أي تحميل من النت على الجهاز.
// ---------------------------------------------------------------------------

data class SaqoulaFontOption(
    val id: String,
    val label: String,
    val regular: String,
    val bold: String,
)

object SaqoulaFonts {

    // 0.59.1: الافتراضي بقى IBM Plex Sans Arabic (نسخة static).
    // Cairo اتشال من الاختيارات لأن الملف المتغيّر بتاعه كان بيطلّع حرف الواو «g».
    const val DEFAULT_ID = "plex"

    val options: List<SaqoulaFontOption> = listOf(
        SaqoulaFontOption("plex", "IBM Plex Sans Arabic", "plex_regular", "plex_bold"),
        SaqoulaFontOption("amiri", "Amiri", "amiri_regular", "amiri_bold"),
    )

    fun byId(id: String?): SaqoulaFontOption =
        options.firstOrNull { it.id == id } ?: options.first()

    /**
     * بيرجع رقم المورد من غير ما نكتب R.font.* — كده لو الخط مش موجود
     * (البناء ما قدرش يحمّله) التطبيق يبني عادي والخيار يبقى معطّل بدل كراش.
     */
    fun resourceId(context: Context, name: String): Int =
        runCatching { context.resources.getIdentifier(name, "font", context.packageName) }
            .getOrDefault(0)

    fun isAvailable(context: Context, id: String): Boolean =
        resourceId(context, byId(id).regular) != 0

    /** الخط الجاهز، أو null يعني نرجع لخط النظام. */
    fun family(context: Context, id: String): FontFamily? {
        val option = byId(id)
        val regular = resourceId(context, option.regular)
        if (regular == 0) return null
        val bold = resourceId(context, option.bold)
        val fonts = ArrayList<Font>(2)
        fonts.add(Font(regular, FontWeight.Normal))
        if (bold != 0 && bold != regular) fonts.add(Font(bold, FontWeight.Bold))
        return FontFamily(*fonts.toTypedArray())
    }

    @Composable
    fun rememberFamily(id: String): FontFamily? {
        val context = LocalContext.current
        return remember(id) { family(context, id) }
    }
}

// ---------------------------------------------------------------------------
// الألوان — نفس أسماء 0.16 بالظبط، بس بتقرأ اللوحة المختارة
// ---------------------------------------------------------------------------

private val activePalette: SaqoulaPalette
    get() = SaqoulaPalettes.byId(SaqoulaLook.themeId)

// كحلي / خلفية
val NavyTop: Color get() = activePalette.navyTop
val DeepNavy: Color get() = activePalette.deepNavy
val NavyMid: Color get() = activePalette.navyMid
val CardNavy: Color get() = activePalette.cardNavy
val CardNavyHigh: Color get() = activePalette.cardNavyHigh
val NavyDeepLine: Color get() = activePalette.navyDeepLine
val Line: Color get() = activePalette.line
val LineStrong: Color get() = activePalette.lineStrong

// الأكسنت (كان ذهبي)
val GoldDeep: Color get() = activePalette.accentDeep
val Gold: Color get() = activePalette.accent
val GoldSoft: Color get() = activePalette.accentSoft

// محايد
val SoftWhite: Color get() = Color(0xFFF5F1E6)
val Muted: Color get() = activePalette.muted
val Slate: Color get() = Color(0xFF6B7C96)

// دلالي — ثابت في كل الثيمات
val Live = Color(0xFFFF5C5C)
val AlertRed = Color(0xFFB3261E)
val AlertRedDeep = Color(0xFF3A1414)
val AlertRedSoft = Color(0xFFFF8A7A)
val Success = Color(0xFF3BD08A)
val Warning = Color(0xFFF2B23C)
val RoyalTeal = Color(0xFF1B8A8F)
val TealDeep = Color(0xFF0E3A44)

// خلفية الشاشة: تدرج من فوق لتحت + لمعة أكسنت خفيفة في الكورنر
val BackdropTop: Color get() = activePalette.navyTop
val BackdropMid: Color get() = activePalette.navyMid
val BackdropBottom: Color get() = activePalette.deepNavy
const val BackdropGlowAlpha = 0.12f

private fun saqoulaColorScheme(p: SaqoulaPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.deepNavy,
    primaryContainer = p.accentDeep,
    onPrimaryContainer = p.accentSoft,
    secondary = RoyalTeal,
    onSecondary = p.deepNavy,
    secondaryContainer = TealDeep,
    onSecondaryContainer = SoftWhite,
    tertiary = p.accentSoft,
    onTertiary = p.deepNavy,
    background = p.deepNavy,
    onBackground = SoftWhite,
    surface = p.cardNavy,
    onSurface = SoftWhite,
    surfaceVariant = p.cardNavyHigh,
    onSurfaceVariant = p.muted,
    error = Live,
    onError = p.deepNavy,
    errorContainer = AlertRedDeep,
    onErrorContainer = AlertRedSoft,
    scrim = Color(0xB3000000),
)

/**
 * 0.38.0 — المقياس المركزي الواحد لكل الشاشات (صاحب المشروع طلب تصغير شامل).
 *
 * أي عنصر في أي شاشة بياخد مقاسه من هنا بدل أرقام مبعثرة:
 *   عنوان الشاشة 20sp، عنوان فرعي 14sp، نص عادي 13sp، تفاصيل 12sp،
 *   صف جدول/قائمة 32dp، تبويب 36dp بخط 14sp، أيقونة 28dp، شعار فريق 24dp.
 *
 * وسمّي كمان المقاسات القديمة (SaqoulaType) على المقياس ده، عشان أي كود قديم
 * بيكتب SaqoulaType.body أو .caption يصغر تلقائي من غير ما نلمس الشاشة.
 */
object SaqoulaScale {

    /** عنوان الشاشة. */
    val TITLE: TextUnit = 20.sp

    /** عنوان فرعي / عنوان قسم أو بلوك. */
    val SUBTITLE: TextUnit = 14.sp

    /** النص العادي / أسماء الفرق واللاعبين. */
    val BODY: TextUnit = 13.sp

    /** تفاصيل صغيرة: قناة، استاد، حكم، ملاحظة. */
    val DETAIL: TextUnit = 12.sp

    /** أصغر مقاس مسموح (تلميح أو عدّاد صغير). */
    val MICRO: TextUnit = 11.sp

    /** رقم كبير (نتيجة/حرارة/ساعة). */
    val NUMBER: TextUnit = 24.sp

    /** صف جدول أو قائمة. */
    const val ROW_DP = 32

    /** تبويب (Chip) — 36dp بخط 14sp. */
    const val TAB_DP = 36

    /** أيقونة زرار أو أيقونة قائمة. */
    const val ICON_DP = 28

    /** شعار فريق/نادي. */
    const val LOGO_DP = 24

    /** الارتفاع الآمن اللي محتوى أي شاشة لازم يسع فيه (923 − 2×12). */
    const val CONTENT_HEIGHT_DP = 899
}

/**
 * سلم الخط العربي — كل مدخلاته من [SaqoulaScale] عشان مايبقاش فيه رقمين متعارضين.
 * الأسماء القديمة (caption / body / bodyLarge / title / headline / score) لسه موجودة
 * لأن كل الشاشات بتستخدمها.
 */
object SaqoulaType {
    val caption: TextUnit = SaqoulaScale.DETAIL
    val body: TextUnit = SaqoulaScale.BODY
    val bodyLarge: TextUnit = SaqoulaScale.SUBTITLE
    val title: TextUnit = SaqoulaScale.TITLE
    val headline: TextUnit = SaqoulaScale.NUMBER
    val score: TextUnit = 28.sp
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
    val ringColor: Color get() = Gold
    val haloColor: Color get() = Gold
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

/** سقف الأكسنت في المساحة الخلفية (باقي الشاشة خلفية). */
const val GOLD_BUDGET = 0.15f

/**
 * الثيم: بياخد لون الاكسنت/الخلفية من اللوحة المختارة، وبيورّث الخط لكل النصوص
 * عن طريق LocalTextStyle — كل Text في التطبيق بيرثه من غير أي تعديل في الشاشات.
 *
 * 0.38.0: النص الافتراضي بقى 13sp (SaqoulaScale.BODY) بدل 20sp القديمة، وكده
 * أي Text في أي شاشة مالوش مقاس صريح بيصغر تلقائي مع التصغير الشامل.
 */
@Composable
fun SaqoulaTheme(
    fontFamily: FontFamily? = null,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = saqoulaColorScheme(activePalette),
        typography = Typography(),
    ) {
        val base = LocalTextStyle.current
        CompositionLocalProvider(
            LocalTextStyle provides base.copy(
                fontFamily = fontFamily ?: base.fontFamily,
                fontSize = SaqoulaScale.BODY,
            ),
            content = content,
        )
    }
}
