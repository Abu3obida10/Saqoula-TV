package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * صف تطبيقات الرئيسية 0.79.0 — تطبيقات الجهاز بس، والخانات على عرض الباند كله.
 *
 * الصف ده مكانه صف التطبيقات المثبتة على الشاشة/اللانشر فقط. القسم الديني مكانه
 * الدرج الجانبي، مش هنا. اللي مش متثبت من التطبيقات المعروفة بيظهر باهت ومعاه
 * «تثبيت» في آخر الصف، فما ياخدش خانة من المثبّت.
 */

/** تطبيق معروف بيظهر في صف الرئيسية حتى لو لسه مش متثبت على الجهاز. */
private data class KnownApp(val label: String, val glyph: String, val packageName: String)

// التطبيقات المعروفة بأسمائها العربية وبنفس الترتيب دايًا. المثبّت منها بياخد أول
// الصف، واللي مش متثبت في آخر الصف باهت ومعاه «تثبيت».
private val knownApps = listOf(
    KnownApp("يوتيوب", "▶", "com.google.android.youtube.tv"),
    KnownApp("نتفليكس", "🎬", "com.netflix.ninja"),
    KnownApp("شاهد", "🎥", "com.shahid.mbc.androidtv"),
    KnownApp("ستارزبلاي", "★", "com.starzplay.tv"),
    KnownApp("تود", "⚽", "com.tod.tv"),
    KnownApp("بي إن", "🏆", "com.beinsports.androidtv"),
    KnownApp("ثمانية", "🎙", "com.thmanyah.tv"),
    KnownApp("إس إس سي", "⚑", "com.ssc.tv"),
    KnownApp("برايم", "🎞", "com.amazon.amazonvideo.factory.tv"),
)

/** خانة في صف التطبيقات: تطبيق مثبّت على الجهاز، أو معروف لسه مش متثبت. */
private data class AppSlot(
    val label: String,
    val glyph: String,
    val packageName: String,
    val installed: DeviceApp?,
) {
    val key: String get() = "slot:$packageName"
}

/**
 * ترتيب الصف:
 * 1) المعروفين المثبتين على الجهاز، بترتيب knownApps.
 * 2) أي تطبيق تاني متثبت وليه مدخل TV — بيتقرا من PackageManager (LEANBACK_LAUNCHER).
 * 3) المعروفين اللي مش متثبتين: آخر الصف، باهتين ومعاهم «تثبيت».
 */
private fun appSlots(installed: List<DeviceApp>): List<AppSlot> {
    val byPackage = installed.associateBy { it.packageName }
    val ready = knownApps.mapNotNull { known ->
        byPackage[known.packageName]?.let { app ->
            AppSlot(known.label, known.glyph, known.packageName, app)
        }
    }
    val knownPackages = knownApps.map { it.packageName }.toSet()
    val others = installed
        .filter { it.packageName !in knownPackages }
        .map { app -> AppSlot(app.label.ifBlank { app.packageName }, "", app.packageName, app) }
    val missing = knownApps
        .filter { it.packageName !in byPackage }
        .map { known -> AppSlot(known.label, known.glyph, known.packageName, null) }
    return ready + others + missing
}

/**
 * صف التطبيقات: الخانات بتتقسم على عرض الباند كله بالتساوي — weight(1f) لكل خانة
 * ومن غير أي فواصل بينها — وكل خانة بارتفاع الباند كامل، فمفيش فراغ على اليمين ولا
 * تحت الصف.
 */
@Composable
internal fun HomeAppsRow(
    apps: List<DeviceApp>,
    context: Context,
) {
    val slots = remember(apps) { appSlots(apps) }
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slots.forEach { slot ->
            key(slot.key) {
                val app = slot.installed
                AppTile(
                    label = slot.label,
                    glyph = slot.glyph,
                    icon = app?.icon,
                    installed = app != null,
                    onOpen = {
                        if (app != null) {
                            AppsRepository.launch(context, app.packageName)
                        } else {
                            openStore(context, slot.packageName, slot.label)
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * بيفتح متجر بلاي على صفحة التطبيق نفسه (وبالاحتياطي على نتايج البحث باسمه)،
 * ولو المتجر مش متاح خالص رسالة عربية بدل الكراش.
 */
private fun openStore(context: Context, packageName: String, label: String) {
    val search = Uri.encode(label)
    val attempts = listOf(
        "market://details?id=$packageName",
        "https://play.google.com/store/apps/details?id=$packageName",
        "market://search?q=$search",
        "https://play.google.com/store/search?q=$search",
    )
    for (url in attempts) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return
        } catch (error: Exception) {
            // بنجرب اللي بعده
        }
    }
    Toast.makeText(context, "المتجر مش متاح", Toast.LENGTH_SHORT).show()
}

/**
 * خانة تطبيق: خلفية زي كروت الرئيسية بالظبط، وإطار 2dp جوّه الخانة بيتلوّن ذهبي
 * بالفوكس من غير أي تكبير للخانة ولا زقّ للصف. الأيقونة 34dp والاسم عربي 14sp في
 * سطر واحد (ellipsis لو طال). اللي مش متثبت: الأيقونة باهتة وتحته «تثبيت»، والضغط
 * بيفتح المتجر.
 */
@Composable
private fun AppTile(
    label: String,
    glyph: String,
    icon: ImageBitmap?,
    installed: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Box(
        modifier = modifier
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(2.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(HomeMetrics.APPS_ICON_DP.dp)
                            .alpha(if (installed) 1f else 0.45f),
                    )
                } else {
                    Text(
                        text = glyph.ifBlank { label.take(1) },
                        color = if (installed) Gold else Muted.copy(alpha = 0.6f),
                        fontSize = 24.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                color = if (focused) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (!installed) {
                Text(
                    text = "تثبيت",
                    color = Gold.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 1.dp),
                )
            }
        }
    }
}
