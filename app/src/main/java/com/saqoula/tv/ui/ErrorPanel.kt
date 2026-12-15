package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.AlertRedSoft
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * لوحة الخطأ الموحّدة — 0.21.0
 *
 * كل رسالة خطأ في التطبيق بقت جملة عربية واحدة واضحة (عنوان) + سطر بيقول
 * المستخدم يعمل إيه، وأول زرار دايمًا «حاول تاني». مفيش أي نص تقني هنا:
 * الكود الداخلي (استثناء/رقم HTTP/اسم ملف) مابيوصلش للشاشة.
 *
 * الاستعمال: حطها جوه Box بـbackground()) داكن لما تحتاج تغطي محتوى،
 * أو لوحدها في نص الشاشة الفاضية.
 */
@Composable
fun ErrorPanel(
    title: String,
    message: String,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "رجوع",
    extraAction: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(0.78f)
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, AlertRedSoft.copy(alpha = 0.55f), RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(AlertRedSoft.copy(alpha = 0.14f), RoundedCornerShape(SaqoulaRadius.S))
                .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                color = AlertRedSoft,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = message,
            color = SoftWhite,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            if (onRetry != null) {
                ChipButton(label = "حاول تاني", selected = true, onAction = onRetry)
            }
            extraAction?.invoke()
            if (onDismiss != null) {
                ChipButton(label = dismissLabel, onAction = onDismiss)
            }
        }
        Text(
            text = "لو المشكلة كملت، اقفل التطبيق وافتحه تاني — بياناتك وإعداداتك محفوظة",
            color = Muted,
            fontSize = SaqoulaType.caption,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * تحويل أي خطأ داخلي لجملة عربية مفهومة. بيتنادى من الشاشات اللي بتتكلم مع
 * النت أو الملفات، عشان المستخدم مايشوفش نص تقني أبدًا.
 */
object FriendlyError {

    fun noConnection(): String = "مفيش اتصال بالنت دلوقتي. اتأكد إن التلفزيون على الشبكة وجرّب تاني."

    fun slowNetwork(): String = "النت بيتأخر في الرد. جرّب تاني بعد شوية."

    fun serverProblem(): String = "السيرفر بيرجع مشكلة دلوقتي، وده مش من عندك. جرّب تاني بعد شوية."

    fun notFound(): String = "الحاجة اللي بتدوّر عليها مش موجودة أو اتشالت من المصدر."

    fun badData(): String = "البيانات اللي وصلت مش مكتملة، فمش هنعرضها غلط. جرّب تاني."

    fun playback(): String = "الملف ده مش راضي يتشغل على الجهاز. جرّب ملف تاني أو صيغة تانية."

    fun unknown(): String = "حصلت مشكلة مش متوقعة. جرّب تاني."

    /** رقم HTTP → جملة عربية (بدون ما الرقم يبان للمستخدم). */
    fun forHttp(code: Int): String = when {
        code == 404 -> notFound()
        code == 401 || code == 403 -> "المصدر رافض الوصول دلوقتي. جرّب تاني بعد شوية."
        code == 429 -> "المصدر طلب نستنى شوية قبل ما نطلب تاني. جرّب بعد دقيقة."
        code in 500..599 -> serverProblem()
        else -> unknown()
    }
}

/**
 * النسخة اللي الشاشات بتستعملها من 0.22.0: لوحة الخطأ في وسط المساحة الفاضية،
 * بنفس الشكل في كل شاشة، وزرار «حاول تاني» بياخد onRetry اللي بيعيد التحميل بجد.
 */
@Composable
fun ErrorPanelState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "رجوع",
) {
    Box(
        modifier = modifier.fillMaxSize().padding(SaqoulaSpace.S16),
        contentAlignment = Alignment.Center,
    ) {
        ErrorPanel(
            title = title,
            message = message,
            onRetry = onRetry,
            onDismiss = onDismiss,
            dismissLabel = dismissLabel,
        )
    }
}
