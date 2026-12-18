@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.data.HdmiAppsStore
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
import kotlinx.coroutines.delay

/**
 * 0.90.x: قسم «HDMI 1 و2» في الإعدادات — لكل مدخل زر «اختر التطبيق» بيفتح قايمة
 * كل التطبيقات المثبتة (أيقونة + اسم + بحث)، وخيار «إعدادات النظام الافتراضية».
 * الاختيار بيتخزن في HdmiAppsStore (SharedPreferences) وزر HDMI في الرئيسية بيفتحه.
 */
@Composable
internal fun HdmiSection(
    onNote: (String?) -> Unit,
    onPickApp: (String) -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { HdmiAppsStore.load(context) }
    AutoSizeText(
        text = "اختار لكل مدخل التطبيق اللي يفتح لما تضغط زر HDMI 1 أو HDMI 2 في الرئيسية. لو مفيش اختيار أو التطبيق مش متاح، بيرجع لشاشة مدخلات التلفاز.",
        color = Muted,
        fontSize = 10.sp,
        modifier = Modifier.fillMaxWidth(),
    )
    HdmiInputCard(input = "1", chosen = HdmiAppsStore.hdmi1, onNote = onNote, onPickApp = onPickApp)
    HdmiInputCard(input = "2", chosen = HdmiAppsStore.hdmi2, onNote = onNote, onPickApp = onPickApp)
}

@Composable
private fun HdmiInputCard(
    input: String,
    chosen: String,
    onNote: (String?) -> Unit,
    onPickApp: (String) -> Unit,
) {
    val context = LocalContext.current
    val label = remember(chosen) {
        if (chosen.isBlank()) null else HdmiAppsStore.labelOf(context, chosen)
    }
    HdmiCard(title = "HDMI $input") {
        AutoSizeText(
            text = if (chosen.isBlank()) {
                "إعدادات النظام الافتراضية (شاشة مدخلات التلفاز)"
            } else {
                "يفتح تطبيق: " + (label ?: chosen)
            },
            color = if (chosen.isBlank()) Muted else Gold,
            fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            HdmiChip(label = "اختر التطبيق", onAction = { onPickApp(input) })
            HdmiChip(
                label = "إعدادات النظام الافتراضية",
                selected = chosen.isBlank(),
                onAction = {
                    HdmiAppsStore.clear(context, input)
                    onNote("HDMI $input رجع لإعدادات النظام الافتراضية")
                },
            )
            HdmiChip(
                label = "جرّب HDMI $input",
                onAction = {
                    onNote(
                        if (chosen.isBlank()) "بنجرب شاشة مدخلات التلفاز لـHDMI $input"
                        else "بنجرب فتح " + (label ?: chosen)
                    )
                    openHdmiInput(context, input)
                },
            )
        }
    }
}

@Composable
private fun HdmiCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun HdmiChip(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.30f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(
                width = if (selected || focused) 2.dp else 1.dp,
                color = when {
                    focused && !selected -> SoftWhite
                    selected || focused -> Gold
                    else -> Line
                },
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AutoSizeText(
            text = if (selected) "✓ $label" else label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * شاشة اختيار تطبيق HDMI: كل التطبيقات المثبتة (أيقونة + اسم) مع بحث،
 * وخيار «إعدادات النظام الافتراضية» فوق. الفوكس والريموت شغالين على القايمة كلها.
 */
@Composable
internal fun HdmiAppPickerOverlay(
    input: String,
    onClose: () -> Unit,
    onPicked: (String) -> Unit,
) {
    val context = LocalContext.current
    BackHandler { onClose() }

    val installed = remember { AppsRepository.launchableApps(context) }
    val current = HdmiAppsStore.packageFor(input)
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
    val defaultFocus = remember { FocusRequester() }
    LaunchedEffect(filtered.firstOrNull()?.packageName) {
        if (filtered.isNotEmpty()) {
            delay(120)
            runCatching { firstFocus.requestFocus() }
        }
    }
    LaunchedEffect(Unit) {
        delay(80)
        if (installed.isEmpty()) runCatching { defaultFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF20A1220))
            .clickable { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .fillMaxHeight(0.98f)
                .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M))
                .clickable { }
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AutoSizeText(
                    text = "اختار تطبيق HDMI $input",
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
                HdmiChip(label = "تم", onAction = onClose)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HdmiChip(
                    label = "إعدادات النظام الافتراضية",
                    selected = current.isBlank(),
                    modifier = Modifier.focusRequester(defaultFocus),
                    onAction = {
                        HdmiAppsStore.clear(context, input)
                        onPicked("إعدادات النظام الافتراضية")
                    },
                )
                AutoSizeText(
                    text = "أو اختار تطبيق من اللي على الجهاز (${installed.size} تطبيق) — الضغط عليه يربطه بـHDMI $input على طول",
                    color = Muted,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f),
                    expand = true,
                )
            }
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
                        HdmiAppTile(
                            app = app,
                            selected = app.packageName == current,
                            modifier = if (app.packageName == filtered.first().packageName) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            },
                            onClick = {
                                HdmiAppsStore.set(context, input, app.packageName)
                                onPicked(app.label)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** خانة تطبيق في شاشة اختيار HDMI: أيقونة + اسم، وعلامة «✓ مختار» للتطبيق المربوط. */
@Composable
private fun HdmiAppTile(
    app: DeviceApp,
    selected: Boolean,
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
            .border(if (focused || selected) 2.dp else 1.dp, if (focused || selected) Gold else Line, shape)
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
            color = if (selected) Gold else SoftWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            expand = true,
        )
        if (selected) {
            Text(
                text = "✓ مختار",
                color = Gold,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
