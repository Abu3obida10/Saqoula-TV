package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.BroadcastPlatform
import com.saqoula.tv.data.PlatformCatalog
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «المنصات» (0.33.0): منصات البث الرياضي اللي بتنقل المباريات، مع روابطها الرسمية.
 *
 * البيانات كلها من assets/platforms.json — مفيش ولا رقم مكتوب في الكود ولا في الشاشة:
 * الاسم العربي، سطر وصف، «بتنقل: …» (الدوريات اللي بتغطيها)، ملاحظة قصيرة، والرابط
 * الرسمي. الكارت نفسه هو اللي بياخد الفوكس ويفتح الموقع (ACTION_VIEW) — كل عنصر
 * فوكس في الشاشة بيعمل حاجة، ومفيش أي كارت بيتحرك من غير ضغطة.
 *
 * الارتفاع على 720dp: ثابت 97 (هوامش 24 + هيدر 64 + فاصل 12) وسطر تنبيه تحت
 * القايمة، والباقي ≈590dp لـLazyColumn — يعني ~3.5 كارت باينين والسكرول بالريموت
 * يوصل لآخر منصة. لو مفيش ملف أو الملف باظ بتظهر رسالة مكان القايمة.
 *
 * لو الجهاز مفيهوش متصفح، الشاشة ما بتـcrashـش: بتقول «مفيش متصفح على الجهاز —
 * الرابط: …» والرابط نفسه مكتوب عشان المستخدم يقراه.
 */
@Composable
fun PlatformsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val platforms = remember { PlatformCatalog.load(context) }
    var notice by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
CollapsibleBand(listState = listState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                BackChip(onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "المنصات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "منصات البث الرياضي وروابطها الرسمية — كل منصة كارت تفتحه بالريموت",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            }

            if (platforms.isEmpty()) {
                Text(
                    text = "ملف المنصات مش موجود أو مش مقروء — مفيش بيانات تتعرض",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentPadding = PaddingValues(top = 0.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    items(items = platforms, key = { platform -> platform.id }) { platform ->
                        PlatformCard(
                            platform = platform,
                            onOpen = { url ->
                                notice = openPlatformLink(context, url)
                            },
                        )
                    }
                }
            }

            val message = notice
            if (message != null) {
                Text(
                    text = message,
                    color = if (message.startsWith("مفيش متصفح")) Muted else SoftWhite,
                    fontSize = SaqoulaType.caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** كارت منصة واحدة: كله عنصر فوكس واحد، وضغطة الوسط بتفتح الموقع الرسمي. */
@Composable
private fun PlatformCard(
    platform: BroadcastPlatform,
    onOpen: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen(platform.url) }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = platform.nameAr,
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val english = platform.nameEn
            if (english != null && english != platform.nameAr) {
                Text(
                    text = english,
                    color = Muted.copy(alpha = 0.85f),
                    fontSize = SaqoulaType.caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (platform.tagline.isNotBlank()) {
            Text(
                text = platform.tagline,
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (platform.covers.isNotEmpty()) {
            Text(
                text = "بتنقل: " + platform.covers.joinToString(" • "),
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            val chipShape = RoundedCornerShape(SaqoulaRadius.S)
            Row(
                modifier = Modifier
                    .background(Gold.copy(alpha = if (focused) 0.24f else 0.12f), chipShape)
                    .border(1.dp, Gold, chipShape)
                    .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "افتح الموقع ↗",
                    color = Gold,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = platform.url,
                color = Muted.copy(alpha = 0.8f),
                fontSize = SaqoulaType.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        val note = platform.note
        if (note != null) {
            Text(
                text = note,
                color = Muted,
                fontSize = SaqoulaType.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** زر «رجوع» مثل باقي الشاشات. */
@Composable
private fun BackChip(onBack: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onBack() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "رجوع",
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * فتح الرابط الرسمي بـACTION_VIEW. لو الجهاز مفيهوش متصفح بيرجع نص يكتب في
 * الشاشة بدل ما يتقفل التطبيق: «مفيش متصفح على الجهاز — الرابط: …».
 * null يعني الرابط اتفتح عادي.
 */
private fun openPlatformLink(context: Context, url: String): String? {
    if (url.isBlank()) return "مفيش رابط للمنصة دي"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return try {
        context.startActivity(intent)
        null
    } catch (error: ActivityNotFoundException) {
        "مفيش متصفح على الجهاز — الرابط: $url"
    } catch (error: Exception) {
        "مفيش متصفح على الجهاز — الرابط: $url"
    }
}
