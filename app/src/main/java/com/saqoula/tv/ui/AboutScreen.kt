package com.saqoula.tv.ui

import androidx.compose.ui.draw.clipToBounds

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.zIndex

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.BuildConfig
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «عن التطبيق» — 0.22.0
 *
 * الاسم والنسخة الحالية (من BuildConfig يعني نفس اللي في build.gradle.kts)،
 * وسجل مختصر لآخر 5 نسخ، ومصادر البيانات المعلنة، وترخيص الخطوط، ولينك الريبو.
 *
 * لينك الريبو بيتنسخ للـclipboard بدل ما نفتح متصفح خارجي، لأن قواعد المشروع
 * بتمنع فتح متصفح أو مشغل خارجي من التطبيق (بند 7 في README).
 *
 * 0.30.0: سطر سجل النسخة الجديدة + دقة ارتفاع المحتوى، والكارت لسه جوه TvSafeScroll
 * عشان السجل يكبر مع كل نسخة من غير ما الزرار يتقص.
 *
 * 0.28.0: الارتفاع الثابت للشاشة 97dp (هوامش 24 + هيدر 61 + فاصل 12) والباقي
 * 623dp للمحتوى. الكارتين بقى محتواهم جوه TvSafeScroll عشان سجل النسخ والمصادر
 * بيكبروا مع كل نسخة، وعلى الخط الكبير كانوا بيعدّوا المساحة والزرار بيتقص.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var note by remember { mutableStateOf<String?>(null) }
    val repo = "https://github.com/Abu3obida10/Saqoula-TV"

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "عن التطبيق",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Espi TV • النسخة ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                }
                val line = note
                if (line != null) {
                    Text(
                        text = line,
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                // 0.28.0: سقف الارتفاع جاي من قاعدة الأبعاد المركزية مش من رقم في الفراغ.
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .heightIn(max = TvSafe.contentMaxHeight),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                AboutCard(
                    title = "الجديد في النسخة",
                    modifier = Modifier.weight(1.15f).fillMaxHeight(),
                ) {
                    changelog.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            Text(
                                text = row.first,
                                color = Gold,
                                fontSize = SaqoulaType.caption,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(84.dp),
                            )
                            Text(
                                text = row.second,
                                color = SoftWhite,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                AboutCard(
                    title = "مصادر البيانات",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    sources.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            Text(
                                text = row.first,
                                color = Gold,
                                fontSize = SaqoulaType.caption,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = row.second,
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                        }
                    }
                    Text(
                        text = "الخطوط: Cairo و IBM Plex Sans Arabic و Amiri — كلها SIL Open Font License (OFL)",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                    Spacer(Modifier.height(SaqoulaSpace.S4))
                    Text(
                        text = repo,
                        color = SoftWhite,
                        fontSize = SaqoulaType.caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(SaqoulaSpace.S4))
                    Text(
                        text = "إمكانية الدخول",
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                        fontWeight = FontWeight.Bold,
                    )
                    AccessibilityShortcut()
                    ChipButton(
                        label = "انسخ لينك الريبو",
                        onAction = {
                            note = if (copyLink(context, repo)) {
                                "لينك الريبو اتنسخ"
                            } else {
                                "النسخ مش راضي يشتغل على الجهاز"
                            }
                        },
                    )
                }
            }
        }
    }
}

/** سجل مختصر: رقم النسخة + أهم حاجة فيها. آخر 5 نسخ بس. */
private val changelog: List<Pair<String, String>> = listOf(
    "0.90.27" to "إصلاح بناء 0.90.24 + اختصار «تفعيل الشاشة الرئيسية / إمكانية الدخول» في الرئيسية والإعدادات وصفحة الشاشة الرئيسية",
    "0.90.3" to "الدرج بقى 13 مدخل: اتشال «الإنشاء والابتهالات» و«المشغل الصوتي»، والمشغل الصوتي بيفتح من جوه شاشات الدين، وهيدر القنوات والهدافين 44dp",
    "0.84.1" to "إزالة كل «لم يُعلن» و«—» من شاشات المباريات، وقنوات المباراة بقت زرار واحد في صفحة المباراة",
    "0.84.0" to "اسم التطبيق Espi TV باللوجو الجديد + اللانشر الأساسي وشاشة التفعيل + شاشة قنوات المباراة",
    "0.82.0" to "مراجعة شاملة: حالة فاضية وحالة تحميل وحالة خطأ في كل الشاشات، وهيدر 46dp ثابت، وهامش 8dp بس على كل حاجة",
    "0.60.0" to "شاشة «الابتهالات» المستقلة من صف التطبيقات، وتنظيف الكود الميت والفروع القديمة",
    "0.58.0" to "زرار الرجوع شغال في كل الشاشات: المشغّل بيخفي الشرائط الأول وبعدين يقفل ويرجع للقنوات، والدرج الجانبي بيتقفل بالرجوع، والرئيسية مابتخرجش فجأة — بضغطة تانية خلال ثانيتين",
    "0.57.0" to "تحديث لحظي للمباريات: النتيجة والدقيقة:الثانية وحالة الشوط بتتحدث كل 20 ثانية وقت وجود مباراة، وكل 10 دقايق بس لما مفيش مباراة، وآخر تيك بيتحفظ على الجهاز لو النت قطع",
    "0.56.0" to "كروت كل المباريات 150dp والجرس جوه الكارت، والمحتوى بيتقص تحت الهيدر، وكل الأوقات بتوقيت القاهرة، وأسماء اللاعبين بالعربي وعمود رقم اللاعب في الهدافين، وأسيست كل هدف في التفاصيل",
    "0.55.0" to "هيدر ثابت 46dp في كل الشاشات، وكارت المباراة من الرئيسية بيفتح صفحة المباراة الكاملة بالأهداف والتشكيل والإحصائيات، وسرعة شريط العاجل اتظبطت",
    "0.30.0" to "ملخص مباشر للمباراة: الأحداث (أهداف وكروت وتبديلات) بتتحدث لوحدها كل 30 ثانية، وضغط جدول الترتيب وإصلاح إشارة الفارق",
    "0.29.0" to "القناة الناقلة وزرار «🔔 ذكّرني» في كل مباراة من «كل المباريات»، وصفحة تفاصيل لأي مباراة",
)

/** مصادر البيانات المعلنة. */
private val sources: List<Pair<String, String>> = listOf(
    "أرشيف الإنترنت" to "الابتهالات",
    "365scores" to "المباريات والترتيب والهدافين، والتحديث اللحظي كل 20 ثانية",
    "يلا كورة" to "أخبار الكورة",
    "mp3quran" to "القرّاء والسور والإذاعات القرآنية",
    "Aladhan" to "مواقيت الصلاة",
    "Open-Meteo" to "الطقس",
    "حصن المسلم" to "الأذكار",
)

@Composable
private fun AboutCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S16),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        // 0.28.0: المحتوى بيسكرول جوه الكارت بدل ما يتقص عند الحافة السفلية.
        // آخر عنصر (زرار «انسخ لينك الريبو») بيوصله الفوكس بالريموت.
        TvSafeScroll(modifier = Modifier.fillMaxWidth().weight(1f)) {
            content()
        }
    }
}

private fun copyLink(context: Context, link: String): Boolean = try {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (manager == null) {
        false
    } else {
        manager.setPrimaryClip(ClipData.newPlainText("Espi TV", link))
        true
    }
} catch (error: Exception) {
    false
}
