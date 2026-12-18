package com.saqoula.tv.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.82.0 — عناصر الحالات الموحّدة لكل الشاشات اللي مش من حق وكيل تاني يلمسها:
 * الأخبار، المقال، الوسائط، كل التطبيقات، عن التطبيق، الطقس، القرآن، القرّاء،
 * الإذاعات، الابتهالات، الأذكار، المفضلة، الإعدادات، فحص النظام.
 *
 * القاعدة اللي الملف ده بيفرضها على كل شاشة:
 *   1. الهيدر 46dp ثابت فوق بخلفية صلبة، والمحتوى مقصوص تحته (clipToBounds).
 *   2. مفيش شاشة فاضية أبدًا: أيقونة كبيرة + «مفيش … لسه» + سبب + زرار شغال.
 *   3. وقت التحميل: هيكل رمادي بينبض + «بنجيب…» مش شاشة بيضا.
 *   4. وقت الخطأ: نص عربي مفهوم + «حاول تاني» + سطر تقني صغير تحت (كود/ملف).
 *   5. الهامش الأفقي 8dp بس، وصفر هامش فوق وتحت.
 */
const val SCREEN_HEADER_DP = 46
const val SCREEN_SIDE_PAD_DP = 8

/** خلفية الهيدر الصلبة: كحلي غامق شبه معتم فوق التدرج. */
private const val HEADER_SOLID = 0xF20B1220

/** هيدر 46dp ثابت: عنوان ذهبي 18sp + سطر فرعي 12sp + زرار رجوع + أي أزرار زيادة. */
@Composable
fun TvSolidHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    extra: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SCREEN_HEADER_DP.dp)
            .clipToBounds()
            .background(androidx.compose.ui.graphics.Color(HEADER_SOLID))
            .padding(horizontal = SCREEN_SIDE_PAD_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            AutoSizeText(
                text = title,
                color = Gold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                AutoSizeText(
                    text = subtitle,
                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra?.invoke()
        if (onBack != null) {
            TvStateButton(label = "رجوع", onAction = onBack)
        }
    }
}

/** زرار 40dp بياخد الفوكس بوضوح — كل زرار في الحالات بيبقى شغال فعلًا. */
@Composable
fun TvStateButton(
    label: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = modifier
            .height(40.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavyHigh, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/**
 * الحالة الفاضية: أيقونة كبيرة في دايرة + «مفيش … لسه» + سبب + زرار + سطر تقني.
 * كلها بتتوسط المساحة اللي فاضلة، فمفيش شاشة بيضا ولا فراغ من غير معنى.
 */
@Composable
fun TvEmptyState(
    icon: String,
    title: String,
    hint: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    tech: String? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .background(Gold.copy(alpha = 0.12f), RoundedCornerShape(SaqoulaRadius.M))
                    .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M)),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = icon, fontSize = 34.sp, maxLines = 1)
            }
            AutoSizeText(
                text = title,
                color = SoftWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!hint.isNullOrBlank()) {
                AutoSizeText(
                    text = hint,
                    color = Muted,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionLabel != null && onAction != null) {
                TvStateButton(label = actionLabel, onAction = onAction)
            }
            if (!tech.isNullOrBlank()) {
                AutoSizeText(
                    text = tech,
                    color = Muted.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** حالة الخطأ: نفس الشكل بنص أحمر و«حاول تاني» وسطر تقني صغير تحت. */
@Composable
fun TvErrorState(
    title: String,
    message: String,
    tech: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    TvEmptyState(
        icon = "⚠️",
        title = title,
        hint = message,
        actionLabel = if (onRetry != null) "حاول تاني" else null,
        onAction = onRetry,
        tech = tech,
        modifier = modifier,
    )
}

/** حالة التحميل: هيكل صفوف رمادي بينبض (shimmer) + «بنجيب…» — مفيش شاشة فاضية. */
@Composable
fun TvLoadingState(
    label: String,
    modifier: Modifier = Modifier,
    rows: Int = 6,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeleton-alpha",
    )
    Column(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AutoSizeText(
            text = label,
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        repeat(rows) { index ->
            val fade = (1f - index * 0.08f).coerceAtLeast(0.45f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Muted.copy(alpha = pulse * fade),
                        RoundedCornerShape(SaqoulaRadius.S),
                    )
                    .border(1.dp, Line.copy(alpha = 0.6f), RoundedCornerShape(SaqoulaRadius.S)),
            )
        }
    }
}
