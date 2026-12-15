package com.saqoula.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saqoula.tv.ui.theme.SaqoulaSpace

/**
 * 0.28.0 — قاعدة حماية أبعاد شاشة التلفزيون.
 *
 * السبب: شاشة الترحيب في 0.26.0 كانت أطول من الشاشة (720dp على تلفزيون 1080p
 * بـdensity 1.5) فزرار «ابدأ» وقع تحت الحافة والمستخدم اتزنق. القاعدة دي بتخلي
 * أي شاشة جديدة تحسب ارتفاعها الثابت من رقم واحد ثابت ([TV_SAFE_HEIGHT_DP]) بدل
 * أرقام متفرقة في كل ملف.
 *
 * الطريقة: ارتفاع سطر نص = حجم الخط × 1.4 (خط Cairo)، والمسافات من SaqoulaSpace،
 * والزراير من ارتفاع ChipButton (16sp + 8dp فوق وتحت = 40dp).
 *
 * الارتفاع الثابت المحسوب لكل شاشة على 720dp (التفاصيل في docs/SAFE-HEIGHT.md):
 *
 * | الشاشة              | ثابت | للمحتوى | سكرول |
 * |---------------------|------|---------|-------|
 * | Home                | 414  | 306     | رفوف LazyRow، كروت الفرق weight |
 * | SideMenu (الدرج)    | 819  | —       | كان بيعدّي الشاشة → بقى LazyColumn |
 * | Matches             | 141  | 579     | LazyColumn |
 * | MatchDetails        | 325  | 395     | أعمدة بمحتوى محدود (5+6 صفوف) |
 * | MatchDetails (fixtures) | 248 | 352  | TvSafeScroll — 0.29.0 |
 * | Standings           | 177  | 543     | LazyColumn |
 * | TopScorers          | 141  | 579     | LazyColumn |
 * | TeamDetails         | 197  | 523     | LazyColumn |
 * | Favorites           | 97   | 623     | LazyColumn ×2 |
 * | News                | 97   | 623     | LazyColumn |
 * | Article             | 120  | 600     | WebView |
 * | Weather             | 97   | 623     | كروت weight |
 * | Media / IPTV        | 127  | 593     | LazyColumn |
 * | Quran / Radio       | 97   | 623     | LazyColumn ×2 |
 * | Athkar              | 97   | 623     | LazyColumn |
 * | AllApps             | 97   | 623     | LazyVerticalGrid |
 * | Settings            | 97   | 623     | LazyColumn ×2 |
 * | About               | 97   | 623     | TvSafeScroll (0.28.0) |
 * | إذن الإشعارات (كارت) | 217  | —       | كارت 660dp عريض، مش أطول من الشاشة |
 *
 * القواعد اللي الشاشات بتمشي عليها:
 * 1. أي شاشة ثابتها > [TV_SAFE_HEIGHT_DP] لازم يبقى محتواها جوه [TvSafeScroll]
 *    أو LazyColumn، وأول عنصر وآخر عنصر لازم يوصلهم الفوكس بالريموت.
 * 2. الزرار الأساسي (حفظ / تأكيد / رجوع) في صف ثابت بره منطقة القص، وارتفاعه
 *    ≤ [PRIMARY_BUTTON_MAX_DP] (كل الزراير الحالية 40dp).
 * 3. أي بلوك بارتفاع ثابت جوه شاشة بتتحسب من [contentHeightDp] مش من رقم في الفراغ.
 */
object TvSafe {

    /** أقصى ارتفاع شاشة بنحسب عليه: 1080p على density 1.5 = 720dp (وفيه 20dp أمان). */
    const val TV_SAFE_HEIGHT_DP = 700

    /** أقصى ارتفاع مسموح لزرار أساسي. */
    const val PRIMARY_BUTTON_MAX_DP = 56

    /** هوامش الشاشة: 12dp فوق + 12dp تحت. */
    const val SCREEN_PADDING_DP = 24

    /** شريط عنوان الشاشة: عنوان 28sp (39dp) + سطر توضيحي 16sp (22dp) ≈ 64dp. */
    const val SCREEN_HEADER_DP = 64

    /** الفاصل بين الهيدر والمحتوى. */
    const val CONTENT_GAP_DP = 12

    /** أقصى ارتفاع متاح للمحتوى في أي شاشة عادية = 700 − 24 − 64 − 12 = 600dp. */
    val contentMaxHeight get() = contentHeightDp().dp

    /**
     * المساحة المتاحة للمحتوى بعد هوامش الشاشة وشريط عنوان بارتفاع [headerDp].
     * أي حساب ارتفاع مركزي في التطبيق بياخد الرقم ده بدل ما يخمّن.
     */
    fun contentHeightDp(headerDp: Int = SCREEN_HEADER_DP): Int =
        TV_SAFE_HEIGHT_DP - SCREEN_PADDING_DP - headerDp - CONTENT_GAP_DP

    /** هل بلوك ارتفاعه الثابت [fixedDp] مع محتوى [contentDp] بيعدّي المساحة الآمنة؟ */
    fun overflows(fixedDp: Int, contentDp: Int, headerDp: Int = SCREEN_HEADER_DP): Boolean =
        fixedDp + contentDp > contentHeightDp(headerDp)
}

/**
 * عمود بسكرول رأسي جاهز: بديل Column في أي كارت أو عمود محتواه ممكن يزيد
 * (سجل نسخ، مصادر، قوائم مفاتيح). الفوكس بالريموت بيسكرول العنصر المتركّز عليه
 * جوه المدى، فآخر عنصر بيوصل.
 */
@Composable
fun TvSafeScroll(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SaqoulaSpace.S8),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
