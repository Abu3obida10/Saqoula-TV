package com.saqoula.tv.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
 * صف تطبيقات الرئيسية 0.87.0 — تطبيقات الجهاز المثبتة فعلًا بس.
 *
 * مفيش قايمة مبدئية ثابتة (برايم/شاهد/نتفليكس…): الصف بيتقرا من PackageManager
 * (LEANBACK_LAUNCHER + LAUNCHER)، والمتثبت المعروف/الأكثر استخدامًا بياخد أول
 * الصف وباقي تطبيقات الجهاز بعده. لو مفيش تطبيقات مثبتة بتظهر «مفيش تطبيقات
 * مثبتة». اللي بيتشال/يتثبت بيحدّث الصف على طول (ON_RESUME + بثّ الباكدجات).
 */
@Composable
internal fun HomeAppsRow(
    apps: List<DeviceApp>,
    context: Context,
) {
    var installed by remember { mutableStateOf(apps) }

    LaunchedEffect(apps) {
        installed = apps
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                installed = AppsRepository.launchableApps(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                installed = AppsRepository.launchableApps(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (error: Exception) {
            context.registerReceiver(receiver, filter)
        }
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (error: Exception) {
                // مش مسجل
            }
        }
    }

    // AppPrefs مافيهاش قايمة تطبيقات مبدئية، فلو الجهاز رجّع صفر بنعرض رسالة بس.
    if (installed.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "مفيش تطبيقات مثبتة",
                color = Muted,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val count = installed.size
        val gap = 12.dp
        val preferredWidth = 104.dp
        val totalNeeded = preferredWidth * count.toFloat() + gap * (count - 1).toFloat()
        val tileWidth = if (totalNeeded <= maxWidth) {
            ((maxWidth - gap * (count - 1).toFloat()) / count.toFloat()).coerceAtLeast(56.dp)
        } else {
            preferredWidth
        }
        LazyRow(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(items = installed, key = { app -> app.packageName }) { app ->
                AppTile(
                    label = app.label,
                    icon = app.icon,
                    onOpen = { AppsRepository.launch(context, app.packageName) },
                    modifier = Modifier.width(tileWidth).fillParentMaxHeight(),
                )
            }
        }
    }
}

/**
 * خانة تطبيق مثبّت: خلفية زي كروت الرئيسية، وإطار 2dp جوّه الخانة بيتلوّن ذهبي
 * بالفوكس من غير أي تكبير للخانة. الأيقونة 34dp والاسم عربي 14sp في سطر واحد.
 */
@Composable
private fun AppTile(
    label: String,
    icon: ImageBitmap?,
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
                        modifier = Modifier.size(HomeMetrics.APPS_ICON_DP.dp),
                    )
                } else {
                    Text(
                        text = label.take(1),
                        color = Gold,
                        fontSize = 24.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            AutoSizeText(
                text = label,
                color = if (focused) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
