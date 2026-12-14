package com.saqoula.tv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.saqoula.tv.ui.theme.BackdropBottom
import com.saqoula.tv.ui.theme.BackdropGlowAlpha
import com.saqoula.tv.ui.theme.BackdropMid
import com.saqoula.tv.ui.theme.BackdropTop
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.SaqoulaEase
import com.saqoula.tv.ui.theme.SaqoulaFocus
import com.saqoula.tv.ui.theme.SaqoulaMotion
import com.saqoula.tv.ui.theme.SaqoulaRadius
import kotlin.math.min
import kotlinx.coroutines.delay

/**
 * الحركة — سقولة TV
 *
 * كل اللي هنا على graphicsLayer / drawBehind بس: مفيش Layout بيعيد القياس في كل إطار،
 * ومفيش Blur (ممنوع على Mali-G31)، ومفيش صور أو JSON جوه أي أنيميشن.
 * الأرقام كلها من SaqoulaMotion في Theme.kt (90 / 140 / 180 / 220 / 260ms).
 *
 * الاستخدام سطر واحد:
 *   Modifier.focusLift(focused).pressBounce().entranceStagger(index)
 */

/**
 * يخلي الحركة فورية لما الجهاز يطلب تقليل الحركة (Animator scale = 0 أو إعداد التطبيق).
 * الافتراضي false، فأي شاشة عادية بتاخد الحركة كاملة.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

// ---------------------------------------------------------------------------
// 1) فوكس الكارت
// ---------------------------------------------------------------------------

/**
 * فوكس الكارت: تكبير 1.0 ← 1.04 + إطار ذهبي 4dp على بعد 2dp من حدود العنصر + هالة ذهبية خارجة.
 * المدة 180ms بمنحنى standard، والرجوع برضه 180ms (أهدى من الخطف).
 */
@Composable
fun Modifier.focusLift(
    focused: Boolean,
    cornerRadius: Dp = SaqoulaRadius.Card,
    durationMillis: Int = SaqoulaMotion.focus,
): Modifier {
    val reduced = LocalReducedMotion.current
    val duration = if (reduced) 0 else durationMillis
    val scale by animateFloatAsState(
        targetValue = if (focused && !reduced) SaqoulaMotion.focusScale else 1f,
        animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
        label = "focusLiftScale",
    )
    val ring by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
        label = "focusLiftRing",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawBehind { drawFocusRing(cornerRadius = cornerRadius, progress = ring) }
}

/**
 * الإطار والهالة: حلقات مرسومة بـ drawRoundRect، بدون ظل ولا Blur.
 * الحلقة الأساسية 4dp ذهبي على بُعد 2dp من حدود العنصر، والتلات اللي وراها هالة بشفافية بتنزل.
 */
private fun DrawScope.drawFocusRing(cornerRadius: Dp, progress: Float) {
    if (progress <= 0.01f) return
    val gap = SaqoulaFocus.ringGap.toPx()
    val ring = SaqoulaFocus.ringWidth.toPx()
    val baseRadius = cornerRadius.toPx()

    val haloSteps = floatArrayOf(0.8f, 2.0f, 3.4f)
    haloSteps.forEachIndexed { index, step ->
        val out = gap + ring / 2f + step * ring
        val alpha = (SaqoulaFocus.haloAlpha / (index + 1).toFloat()) * progress
        drawRing(
            out = out,
            width = ring * 0.9f,
            baseRadius = baseRadius,
            color = Gold.copy(alpha = alpha.coerceIn(0f, 1f)),
        )
    }

    drawRing(
        out = gap + ring / 2f,
        width = ring,
        baseRadius = baseRadius,
        color = Gold.copy(alpha = progress.coerceIn(0f, 1f)),
    )
}

/**
 * حلقة واحدة مرسومة بـ drawRoundRect: نفس الصندوق بس مكبّر بـ out من كل ناحية.
 * drawRoundRect بيقص نصف القطر على نص أقصر ضلع، فنفس الدالة بترسم كارت بـ 20dp
 * أو دايرة كاملة لما cornerRadius = SaqoulaRadius.Pill.
 */
private fun DrawScope.drawRing(
    out: Float,
    width: Float,
    baseRadius: Float,
    color: Color,
) {
    if (color.alpha <= 0.01f) return
    val w = size.width + out * 2f
    val h = size.height + out * 2f
    val radius = (baseRadius + out).coerceAtMost(min(w, h) / 2f)
    drawRoundRect(
        color = color,
        topLeft = Offset(-out, -out),
        size = Size(w, h),
        cornerRadius = CornerRadius(radius, radius),
        style = Stroke(width = width),
    )
}

// ---------------------------------------------------------------------------
// 2) ضغطة الريموت
// ---------------------------------------------------------------------------

/**
 * انكماش بسيط 1.0 ← 0.97 لمدة 90ms.
 * بيسمع لاتنين: الـ D-pad (OK / Enter) على طول، وأي InteractionSource بتديها له
 * (ودّي نفس المصدر للـ clickable عشان اللمس يشتغل كمان).
 */
@Composable
fun Modifier.pressBounce(
    interactionSource: InteractionSource? = null,
    pressScale: Float = SaqoulaMotion.pressScale,
    durationMillis: Int = SaqoulaMotion.press,
): Modifier {
    val local = remember { MutableInteractionSource() }
    val source = interactionSource ?: local
    val pressedByPointer by source.collectIsPressedAsState()
    var pressedByKey by remember { mutableStateOf(false) }
    val pressed = pressedByPointer || pressedByKey
    val reduced = LocalReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) pressScale else 1f,
        animationSpec = tween(
            durationMillis = if (reduced) 0 else durationMillis,
            easing = SaqoulaEase.standard,
        ),
        label = "pressBounceScale",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .onKeyEvent { event ->
            val confirm = event.key == Key.DirectionCenter || event.key == Key.Enter
            if (!confirm) {
                false
            } else {
                when (event.type) {
                    KeyEventType.KeyDown -> pressedByKey = true
                    KeyEventType.KeyUp -> pressedByKey = false
                    else -> Unit
                }
                // false عشان الـ clickable اللي جنبه ياخد الضغطة زي ما هي
                false
            }
        }
}

// ---------------------------------------------------------------------------
// 3) دخول العناصر
// ---------------------------------------------------------------------------

/**
 * دخول العنصر: من تحت 16dp + شفافية 0 ← 1 في 260ms بمنحنى decelerate،
 * وكل عنصر بيستنى index × 60ms. بيشتغل مرة واحدة بس عند فتح الشاشة.
 */
@Composable
fun Modifier.entranceStagger(
    index: Int,
    riseFrom: Dp = SaqoulaMotion.entranceRise,
    durationMillis: Int = SaqoulaMotion.entranceStagger,
    staggerMillis: Int = SaqoulaMotion.stagger,
    enabled: Boolean = true,
): Modifier {
    val reduced = LocalReducedMotion.current
    val animate = enabled && !reduced
    val progress = remember(index) { Animatable(if (animate) 0f else 1f) }

    LaunchedEffect(index, animate) {
        if (!animate) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        val wait = (staggerMillis.toLong() * index.coerceAtLeast(0))
        if (wait > 0L) delay(wait)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMillis, easing = SaqoulaEase.decelerate),
        )
    }

    return this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * riseFrom.toPx()
    }
}

// ---------------------------------------------------------------------------
// 4) تحميل
// ---------------------------------------------------------------------------

/**
 * شيمر للعناصر اللي لسه بتحمّل. مقاسه مقاس العنصر اللي بيتحط فيه بس —
 * ممنوع على مساحة كبيرة (إعادة رسم كامل الشاشة كل إطار = تقطيع على 1 جيجا).
 * الشفافية بتتحرك بـ drawBehind، فمفيش Recomposition كل إطار.
 */
@Composable
fun ShimmerEffect(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(SaqoulaRadius.S),
    baseColor: Color = CardNavyHigh,
    highlightColor: Color = Gold.copy(alpha = 0.16f),
    durationMillis: Int = SaqoulaMotion.shimmer,
) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (reduced) 0 else durationMillis,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerSweep",
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(baseColor)
            .drawBehind {
                if (reduced) return@drawBehind
                val sweep = size.width * 0.8f
                val head = -sweep + progress.value * (size.width + sweep * 2f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                        start = Offset(head - sweep / 2f, 0f),
                        end = Offset(head + sweep / 2f, size.height),
                    ),
                )
            },
    )
}

// ---------------------------------------------------------------------------
// 5) الخلفية
// ---------------------------------------------------------------------------

/**
 * خلفية الشاشة: تدرج نيفي غامق (أعلى #060A14 ← أسفل #0B1220) + لمعة ذهبية خفيفة
 * في كورنر البداية (يمين في RTL). بدون صور، رسمة واحدة ثابتة.
 */
@Composable
fun GradientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(BackdropTop, BackdropMid, BackdropBottom),
                        startY = 0f,
                        endY = size.height,
                    ),
                )
                val radius = size.maxDimension * 0.62f
                val center = Offset(
                    x = if (layoutDirection == LayoutDirection.Rtl) size.width else 0f,
                    y = 0f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Gold.copy(alpha = BackdropGlowAlpha), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            },
        content = content,
    )
}

// ---------------------------------------------------------------------------
// 6) نقطة المباشر
// ---------------------------------------------------------------------------

/**
 * نقطة نبض للمحتوى المباشر: نقطة ثابتة + موجة بتطلع وتختفي كل 1400ms.
 * الحجم 10dp افتراضيًا (المسموح من 8 لـ 12 على شاشة 1080p).
 */
@Composable
fun PulseDot(
    color: Color = Live,
    modifier: Modifier = Modifier,
    dotSize: Dp = 10.dp,
) {
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "pulseDot")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SaqoulaMotion.pulse, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseDotProgress",
    )

    val box = dotSize * 2.4f
    Canvas(modifier = modifier.size(box)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val core = dotSize.toPx() / 2f
        if (!reduced) {
            // 0 ← 1 ← 0 عشان تبان نبضة واحدة مش موجة مستمرة
            val wave = if (pulse < 0.5f) pulse * 2f else (1f - pulse) * 2f
            drawCircle(
                color = color.copy(alpha = 0.30f * (1f - wave)),
                radius = core + (box.toPx() / 2f - core) * wave,
                center = center,
            )
        }
        drawCircle(color = color, radius = core, center = center)
    }
}
