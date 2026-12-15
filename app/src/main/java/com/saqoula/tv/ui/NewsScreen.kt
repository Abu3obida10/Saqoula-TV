package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.NewsFeed
import com.saqoula.tv.data.NewsItem
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «الأخبار» — كل أخبار news.json: العنوان، المصدر، الوقت النسبي («من ساعتين»)،
 * وصورة صغيرة 24dp لو الخبر فيه صورة (0.35.0: كانت 96dp والصف سطرين).
 *
 * من 0.19.0 الضغطة على الخبر مش بتطلع بره التطبيق: بتفتح ArticleScreen جوه التطبيق
 * (WebView بدون جافاسكريبت)، و«فتح في المتصفح» بقى اختيار جوه شاشة الخبر نفسها.
 *
 * LazyColumn رأسي زي شاشة المباريات: أخف على جهاز 1 جيجا من صف طويل، والريموت
 * بيتحرك فوق وتحت. الصور بتتحمّل على IO واحد واحدة (RemoteImage) — مفيش أي تحميل
 * متزامن على الـmain thread، ولو مفيش صورة أو التحميل فشل بتظهر دايرة بالحرف.
 */
@Composable
fun NewsScreen(onBack: () -> Unit, onOpenArticle: (NewsItem) -> Unit) {
    BackHandler { onBack() }

    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        items = RemoteData.newsItems().orEmpty()
        loaded = true
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "الأخبار",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            "آخر الأخبار الرياضية"
                        } else {
                            "${items.size} خبر • الأحدث فوق"
                        },
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                    )
                }
                Text(
                    text = "اختر خبر يفتح جوه التطبيق، أو ارجع للرئيسية بالريموت",
                    color = Muted,
                    fontSize = SaqoulaType.caption,
                )
            }

            Spacer(Modifier.height(SaqoulaSpace.S12))

            when {
                items.isNotEmpty() -> LazyColumn(
                    modifier = Modifier.clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    itemsIndexed(items = items) { index, item ->
                        NewsRow(
                            item = item,
                            index = index,
                            onOpen = { onOpenArticle(item) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                loaded -> Text(
                    text = "مفيش أخبار متاحة دلوقتي — جرّب تاني بعد شوية",
                    color = SoftWhite,
                    fontSize = SaqoulaType.body,
                )

                else -> Text(
                    text = "بنجهّز الأخبار…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )
            }
        }
    }
}

/** 0.35.0: صف الأخبار 36dp وصورته 24dp (كان ~120dp وصورة 96dp). */
private val NewsRowHeight = 36.dp
private val NewsThumb = 24.dp

@Composable
private fun NewsRow(item: NewsItem, index: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val relative = NewsFeed.relativeTime(item.publishedAt)
    // خبر من غير لينك مش بيكد التركيز على الفاضي: العنصر بيتعرض بس مش قابل للضغط.
    val canOpen = item.link != null

    // 0.35.0: الصف بقى سطر واحد بارتفاع 36dp (كان 96dp صورة + سطرين نص ≈ 120dp):
    // الصورة 24dp، العنوان سطر واحد 16sp، والمصدر والوقت على نفس السطر في الآخر.
    Row(
        modifier = modifier
            .height(NewsRowHeight)
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = canOpen) { onOpen() }
            .padding(horizontal = SaqoulaSpace.S12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        item.image?.let { url ->
            RemoteImage(url = url, size = NewsThumb, letter = item.title)
        }
        Text(
            text = item.title,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = item.source ?: "مصدر غير معروف",
            color = Gold,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
        )
        if (relative != null) {
            Text(
                text = "• $relative",
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 1,
            )
        }
        if (focused && canOpen) {
            Text(
                text = "اقرأ ‹",
                color = Gold,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
