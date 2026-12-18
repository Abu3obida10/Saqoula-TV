package com.saqoula.tv.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.data.HomeAppsStore
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay

/**
 * صف تطبيقات الرئيسية — التطبيقات اللي المستخدم ضافها بنفسه بس.
 *
 * مفيش أي تطبيق افتراضي ولا «مقترح» ولا كل تطبيقات الجهاز بتيجي لوحدها.
 * أول تشغيل (الصف فاضي) بيظهر زر واضح «+ إضافة تطبيق» بيفتح شاشة فيها كل
 * تطبيقات الجهاز المثبتة (أيقونة + اسم + بحث). وزر «تعديل» بيحوّل الخانات
 * لوضع الحذف: الضغط على أي تطبيق يشيله من الرئيسية. كل ده بيتخزن في
 * HomeAppsStore (SharedPreferences) وبيفضل بعد إعادة الفتح والتحديث.
 */
@Composable
internal fun HomeAppsRow(
    context: Context,
    pickerOpen: Boolean = false,
    onOpenPicker: () -> Unit,
) {
    var installed by remember { mutableStateOf(AppsRepository.launchableApps(context)) }
    var editMode by remember { mutableStateOf(false) }
    val addFocus = remember { FocusRequester() }
    var wasPickerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(pickerOpen) {
        if (pickerOpen) {
            wasPickerOpen = true
        } else if (wasPickerOpen) {
            wasPickerOpen = false
            delay(80)
            runCatching { addFocus.requestFocus() }
        }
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

    val saved = HomeAppsStore.packages
    val shown = remember(saved, installed) {
        val byPackage = installed.associateBy { it.packageName }
        saved.mapNotNull { byPackage[it] }
    }

    LaunchedEffect(shown.isEmpty()) {
        if (shown.isEmpty()) editMode = false
    }

    // أول تشغيل: الصف فاضي — مفيش أي تطبيق مفروض، وزر الإضافة واضح في النص.
    if (shown.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "مفيش تطبيقات في الرئيسية",
                    color = Muted,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
                AddAppButton(
                    onClick = onOpenPicker,
                    modifier = Modifier.focusRequester(addFocus),
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val count = shown.size + 2
        val gap = 10.dp
        val preferredWidth = 104.dp
        val totalNeeded = preferredWidth * count.toFloat() + gap * (count - 1).toFloat()
        val tileWidth = if (totalNeeded <= maxWidth) {
            ((maxWidth - gap * (count - 1).toFloat()) / count.toFloat()).coerceAtLeast(72.dp)
        } else {
            preferredWidth
        }
        LazyRow(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(items = shown, key = { app -> app.packageName }) { app ->
                AppTile(
                    label = app.label,
                    icon = app.icon,
                    deleteMode = editMode,
                    onOpen = {
                        if (editMode) {
                            HomeAppsStore.remove(context, app.packageName)
                            Toast.makeText(context, "اتشال من الرئيسية: " + app.label, Toast.LENGTH_SHORT).show()
                        } else {
                            AppsRepository.launch(context, app.packageName)
                        }
                    },
                    modifier = Modifier.width(tileWidth).fillParentMaxHeight(),
                )
            }
            item(key = "add-app-tile") {
                ActionTile(
                    symbol = "+",
                    label = "إضافة تطبيق",
                    highlighted = false,
                    modifier = Modifier
                        .width(tileWidth)
                        .fillParentMaxHeight()
                        .focusRequester(addFocus),
                    onClick = onOpenPicker,
                )
            }
            item(key = "edit-apps-tile") {
                ActionTile(
                    symbol = if (editMode) "✓" else "✎",
                    label = if (editMode) "تم" else "تعديل",
                    highlighted = editMode,
                    modifier = Modifier.width(tileWidth).fillParentMaxHeight(),
                    onClick = { editMode = !editMode },
                )
            }
        }
    }
}

/** زر «+ إضافة تطبيق» الذهبي لأول تشغيل (صف فاضي). */
@Composable
private fun AddAppButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = modifier
            .background(if (focused) SoftWhite else Gold, shape)
            .border(2.dp, if (focused) Gold else SoftWhite, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+ إضافة تطبيق",
            color = Color(0xFF0E1626),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * خانة تطبيق مثبّت: خلفية زي كروت الرئيسية، وإطار 2dp جوّه الخانة بيتلوّن ذهبي
 * بالفوكس. في وضع التعديل الإطار أحمر وفيه علامة ✕ والضغط بيشيل التطبيق.
 */
@Composable
private fun AppTile(
    label: String,
    icon: ImageBitmap?,
    deleteMode: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val accent = if (deleteMode) Live else Gold
    Box(
        modifier = modifier
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(2.dp, if (focused) accent else if (deleteMode) Live.copy(alpha = 0.7f) else Line, shape)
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
                        color = accent,
                        fontSize = 24.sp,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (deleteMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                            .background(Live, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "✕",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            AutoSizeText(
                text = label,
                color = if (focused) accent else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                expand = true,
            )
        }
    }
}

/** خانة إجراء في نفس صف التطبيقات: «إضافة تطبيق» أو «تعديل / تم». */
@Composable
private fun ActionTile(
    symbol: String,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val border = when {
        focused -> Gold
        highlighted -> Gold
        else -> Gold.copy(alpha = 0.45f)
    }
    Box(
        modifier = modifier
            .background(if (focused || highlighted) CardNavyHigh else CardNavy, shape)
            .border(2.dp, border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize(),
        ) {
            Text(
                text = symbol,
                color = Gold,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(4.dp))
            AutoSizeText(
                text = label,
                color = if (focused || highlighted) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
                expand = true,
            )
        }
    }
}

/**
 * شاشة «إضافة تطبيق»: كل تطبيقات الجهاز المثبتة (أيقونة + اسم) بترتيب أبجدي
 * عربي، مع بحث. الضغط على أي تطبيق يضيفه للرئيسية على طول، والضغط عليه تاني
 * يشيله — والحالة بتتخزن في HomeAppsStore.
 */
@Composable
internal fun HomeAppsPickerOverlay(onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onClose() }

    val installed = remember { AppsRepository.launchableApps(context) }
    val saved = HomeAppsStore.packages
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, installed) {
        val words = query.trim()
        if (words.isBlank()) {
            installed
        } else {
            installed.filter { app ->
                app.label.contains(words, ignoreCase = true) ||
                    app.packageName.contains(words, ignoreCase = true)
            }
        }
    }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(filtered.firstOrNull()?.packageName) {
        if (filtered.isNotEmpty()) {
            delay(120)
            runCatching { firstFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF20A1220))
            .clickable { onClose() }
            .focusProperties { canFocus = false },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.94f)
                .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M))
                .clickable { }
                .focusProperties { canFocus = false }
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AutoSizeText(
                    text = "إضافة تطبيق",
                    color = Gold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    expand = true,
                )
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                        .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    if (query.isBlank()) {
                        Text(
                            text = "ابحث باسم التطبيق…",
                            color = Muted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(color = SoftWhite, fontSize = 13.sp),
                        cursorBrush = SolidColor(Gold),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ChipButton(label = "تم", onAction = onClose)
            }
            Spacer(Modifier.height(6.dp))
            AutoSizeText(
                text = "دوس على أي تطبيق يضاف للرئيسية • دوس عليه تاني يشيله • ${installed.size} تطبيق على الجهاز",
                color = Muted,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                expand = true,
            )
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (installed.isEmpty()) "مفيش تطبيقات مثبتة" else "مفيش نتايج للبحث",
                        color = Muted,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    gridItems(items = filtered, key = { app -> app.packageName }) { app ->
                        PickerTile(
                            app = app,
                            added = saved.contains(app.packageName),
                            modifier = if (app.packageName == filtered.first().packageName) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            },
                            onClick = {
                                if (saved.contains(app.packageName)) {
                                    HomeAppsStore.remove(context, app.packageName)
                                } else {
                                    HomeAppsStore.add(context, app.packageName)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** خانة تطبيق في شاشة الإضافة: أيقونة + اسم، وعلامة «✓ مضاف» لو هو في الرئيسية. */
@Composable
private fun PickerTile(
    app: DeviceApp,
    added: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(104.dp)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused || added) 2.dp else 1.dp, if (focused || added) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            if (app.icon != null) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(38.dp),
                )
            } else {
                Text(
                    text = app.label.take(1),
                    color = Gold,
                    fontSize = 22.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        AutoSizeText(
            text = app.label,
            color = if (added) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            expand = true,
        )
        if (added) {
            Text(
                text = "✓ مضاف",
                color = Gold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
