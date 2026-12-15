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
 * 0.34.0 — الأرقام بقت من الشاشة الحقيقية اللي صاحب المشروع قاسها، مش تقدير:
 *
 *   بيكسل الجهاز        : 1920 × 1080 (وضع أفقي)
 *   density             : 1.17
 *   fontScale           : 1
 *   ارتفاع/عرض الشاشة   : 1641dp × 923dp   (1920/1.17 و 1080/1.17)
 *   overscan (الحافة المقطوعة): 54dp من كل ناحية
 *   المساحة الآمنة      : 1533dp عرض × 815dp ارتفاع
 *   معامل تحجيم الجهاز  : ≈16% (عمود 400dp بيظهر 464dp على الشاشة)
 *
 * معنى ده للحساب: أي شاشة بتتحسب على [TV_SAFE_HEIGHT_DP] ناقص هامش الأمان من فوق
 * ومن تحت ([SCREEN_PADDING_DP] = 108dp)، والمحتوى كله بيتحط جوه [SAFE_INSET_DP]
 * (54dp) من كل حافة — فمافيش حاجة بتدخل الحافة المقطوعة على التلفزيون.
 *
 * لاحظ إن الجهاز بيكبّر 16% تقريبًا، فالمقاسات بالـdp بتظهر أكبر شوية من المتوقع —
 * وده سبب إننا نزّلنا سلم الخطوط والهوامش في 0.34.0 بدل ما نكبّرها.
 *
 * الارتفاع المتاح للمحتوى في شاشة عادية:
 *   923 − 108 (overscan) − 47 (هيدر) − 12 (فاصل) = 756dp
 *
 * القواعد اللي الشاشات بتمشي عليها:
 * 1. أي شاشة محتواها أطول من المتاح لازم يبقى محتواها جوه [TvSafeScroll] أو LazyColumn.
 * 2. الزرار الأساسي (حفظ / تأكيد / رجوع) في صف ثابت بره منطقة القص، وارتفاعه
 *    ≤ [PRIMARY_BUTTON_MAX_DP].
 * 3. أي بلوك بارتفاع ثابت جوه شاشة بتتحسب من [contentHeightDp] مش من رقم في الفراغ.
 */
/**
 * 0.53.0 — ارتفاع شريط العنوان الثابت في كل الشاشات: 46dp بالظبط (القاعدة 44–48dp).
 * الهيدر بيتحط بره أي LazyColumn/verticalScroll وبخلفية معتمة، فمفيش محتوى بيعدي من
 * تحته ولا بيبان من خلاله.
 */
const val HEADER_HEIGHT_DP = 46

object TvSafe {

    /** ارتفاع الشاشة الحقيقي بالـdp (1080px على density 1.17). */
    const val TV_SAFE_HEIGHT_DP = 923

    /** عرض الشاشة الحقيقي بالـdp (1920px على density 1.17). */
    const val TV_SAFE_WIDTH_DP = 1641

    /** هامش الأمان من كل ناحية (overscan التلفزيون). */
    const val SAFE_INSET_DP = 12

    /** الارتفاع الآمن بعد overscan من فوق ومن تحت (815dp). */
    const val SAFE_CONTENT_HEIGHT_DP = TV_SAFE_HEIGHT_DP - 2 * SAFE_INSET_DP

    /** العرض الآمن بعد overscan من اليمين والشمال (1533dp). */
    const val SAFE_CONTENT_WIDTH_DP = TV_SAFE_WIDTH_DP - 2 * SAFE_INSET_DP

    /** أقصى ارتفاع مسموح لزرار أساسي. */
    const val PRIMARY_BUTTON_MAX_DP = 56

    /** حافتين مقطوعتين: 54 فوق + 54 تحت. */
    const val SCREEN_PADDING_DP = 2 * SAFE_INSET_DP

    /** شريط عنوان الشاشة: 46dp + خط فاصل 1dp = 47dp (0.53.0، القاعدة 44–48). */
    const val SCREEN_HEADER_DP = 47

    /** الفاصل بين الهيدر والمحتوى. */
    const val CONTENT_GAP_DP = 12

    /** أقصى ارتفاع متاح للمحتوى في أي شاشة عادية = 923 − 108 − 47 − 12 = 756dp. */
    val contentMaxHeight get() = contentHeightDp().dp

    /**
     * المساحة المتاحة للمحتوى بعد هامش الأمان وشريط عنوان بارتفاع [headerDp].
     */
    fun contentHeightDp(headerDp: Int = SCREEN_HEADER_DP): Int =
        TV_SAFE_HEIGHT_DP - SCREEN_PADDING_DP - headerDp - CONTENT_GAP_DP

    /** هل بلوك ارتفاعه الثابت [fixedDp] مع محتوى [contentDp] بيعدّي المساحة الآمنة؟ */
    fun overflows(fixedDp: Int, contentDp: Int, headerDp: Int = SCREEN_HEADER_DP): Boolean =
        fixedDp + contentDp > contentHeightDp(headerDp)
}

/**
 * عمود بسكرول رأسي جاهز: بديل Column في أي كارت أو عمود محتواه ممكن يزيد.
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
