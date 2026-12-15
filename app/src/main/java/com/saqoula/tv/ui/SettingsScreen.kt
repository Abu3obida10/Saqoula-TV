package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.AlertStore
import com.saqoula.tv.alerts.Alarms
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.PrayerCities
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.delay

/**
 * شاشة «الإعدادات»: الاسم في الهيدر، مدينة مواقيت الصلاة، الحركة، حجم الخط،
 * وحالة الإشعارات ومفاتيح التنبيهات (مباريات + أذان) من 0.16.0.
 * كل إعداد بيتحفظ في SharedPreferences وبيتطبق على طول من غير إعادة تشغيل.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    var draftName by remember { mutableStateOf(settings.userName) }
    var note by remember { mutableStateOf<String?>(null) }

    // حالة الإشعارات وعدد التنبيهات بتتحدث كل شويبة عشان تفضل مطابقة للنظام.
    var granted by remember { mutableStateOf(SaqoulaNotifications.canPost(context)) }
    var scheduled by remember { mutableStateOf(MatchAlerts.count(context)) }
    var exactOk by remember { mutableStateOf(Alarms.exactAllowed(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            granted = SaqoulaNotifications.canPost(context)
            scheduled = MatchAlerts.count(context)
            exactOk = Alarms.exactAllowed(context)
            // بنسجل الحالة في الإعدادات بس لما تتغير، من غير كتابة كل 3 ثواني.
            if (AlertStore.savedState(context) != AlertStore.currentState(context)) {
                AlertStore.recordCurrentState(context)
            }
            delay(3_000)
        }
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column {
                    Text(
                        text = "الإعدادات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = note ?: "كل الإعدادات بتتحفظ على الجهاز وبتتطبق على طول",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1.15f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    item {
                        SettingsCard(title = "الاسم في الهيدر") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                                        .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.S))
                                        .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S12),
                                ) {
                                    if (draftName.isBlank()) {
                                        Text(
                                            text = "اكتب الاسم اللي يظهر",
                                            color = Muted,
                                            fontSize = SaqoulaType.body,
                                        )
                                    }
                                    BasicTextField(
                                        value = draftName,
                                        onValueChange = { draftName = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = SoftWhite, fontSize = SaqoulaType.body),
                                        cursorBrush = SolidColor(Gold),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                ChipButton(
                                    label = "حفظ",
                                    onAction = {
                                        SaqoulaSettings.setUserName(context, draftName)
                                        draftName = SaqoulaSettings.state.userName
                                        note = "الاسم اتحفظ: ${SaqoulaSettings.state.userName}"
                                    },
                                )
                            }
                        }
                    }

                    item {
                        SettingsCard(title = "حجم الخط") {
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                ChipButton(
                                    label = "عادي",
                                    selected = !settings.largeFont,
                                    onAction = { SaqoulaSettings.setLargeFont(context, false) },
                                )
                                ChipButton(
                                    label = "كبير",
                                    selected = settings.largeFont,
                                    onAction = { SaqoulaSettings.setLargeFont(context, true) },
                                )
                            }
                        }
                    }

                    item {
                        SettingsCard(title = "الحركة") {
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                ChipButton(
                                    label = "تشغيل",
                                    selected = settings.motionEnabled,
                                    onAction = { SaqoulaSettings.setMotionEnabled(context, true) },
                                )
                                ChipButton(
                                    label = "إيقاف",
                                    selected = !settings.motionEnabled,
                                    onAction = { SaqoulaSettings.setMotionEnabled(context, false) },
                                )
                            }
                        }
                    }

                    item {
                        SettingsCard(title = "الإشعارات") {
                            Text(
                                text = if (granted) {
                                    "الإشعارات شغالة — هنبلّغك بالمباريات وبوقت الأذان"
                                } else {
                                    "الإشعارات مقفولة من النظام"
                                },
                                color = if (granted) Success else Live,
                                fontSize = SaqoulaType.body,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "الحالة المسجلة: ${AlertStore.savedState(context).ifBlank { "—" }}" +
                                    if (AlertStore.lastChecked(context).isBlank()) {
                                        ""
                                    } else {
                                        " • آخر فحص ${AlertStore.lastChecked(context)}"
                                    },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!granted) {
                                Text(
                                    text = "اضغط الزرار اللي تحت وفعّل «السماح بالإشعارات» للتطبيق. " +
                                        "مفيش حاجة هتتعطل، بس التنبيهات مش هتوصلك لحد ما تفتحها.",
                                    color = Muted,
                                    fontSize = SaqoulaType.caption,
                                )
                                ChipButton(
                                    label = "افتح إعدادات الإشعارات",
                                    onAction = { openNotificationSettings(context) },
                                )
                            }
                            if (!exactOk) {
                                Text(
                                    text = "النظام مش سامح بالمنبّهات الدقيقة، فالتنبيه ممكن يتأخر دقايق.",
                                    color = Muted,
                                    fontSize = SaqoulaType.caption,
                                )
                                ChipButton(
                                    label = "افتح إعدادات المنبّهات",
                                    onAction = { openExactAlarmSettings(context) },
                                )
                            }
                        }
                    }

                    item {
                        SettingsCard(title = "تنبيهات المباريات") {
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                ChipButton(
                                    label = "تشغيل",
                                    selected = settings.matchAlertsEnabled,
                                    onAction = {
                                        SaqoulaSettings.setMatchAlertsEnabled(context, true)
                                        scheduled = MatchAlerts.count(context)
                                        note = "تنبيهات المباريات شغالة"
                                    },
                                )
                                ChipButton(
                                    label = "إيقاف",
                                    selected = !settings.matchAlertsEnabled,
                                    onAction = {
                                        SaqoulaSettings.setMatchAlertsEnabled(context, false)
                                        MatchAlerts.clearAll(context)
                                        scheduled = MatchAlerts.count(context)
                                        note = "تنبيهات المباريات اتقفلت وكل المجدول اتلغى"
                                    },
                                )
                            }
                            Text(
                                text = if (!settings.matchAlertsEnabled) {
                                    "المفتاح مقفول — مفيش تنبيهات مباريات هتطلع."
                                } else {
                                    "$scheduled تنبيه مجدول. بتظبطها من «🔔 ذكّرني قبل المباراة» في صفحة المباراة."
                                },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                        }
                    }

                    item {
                        SettingsCard(title = "تنبيهات الأذان") {
                            Text(
                                text = "بتتنبّه عند دخول وقت الصلاة حسب ${settings.city.name}",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                PrayerAlerts.PRAYERS.forEach { name ->
                                    val enabled = settings.prayerEnabled(name)
                                    ChipButton(
                                        label = name,
                                        selected = enabled,
                                        onAction = {
                                            SaqoulaSettings.setPrayerEnabled(context, name, !enabled)
                                            PrayerAlerts.reschedule(context)
                                            if (!enabled) {
                                                SaqoulaNotifications.cancel(
                                                    context,
                                                    PrayerAlerts.notificationId(name),
                                                )
                                            }
                                            note = if (enabled) "تنبيه $name اتقفل" else "تنبيه $name شغال"
                                        },
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                            ) {
                                Text(
                                    text = "صوت الإشعار",
                                    color = SoftWhite,
                                    fontSize = SaqoulaType.caption,
                                )
                                ChipButton(
                                    label = "صوت",
                                    selected = settings.prayerSound,
                                    onAction = {
                                        SaqoulaSettings.setPrayerSound(context, true)
                                        note = "إشعار الأذان بصوت"
                                    },
                                )
                                ChipButton(
                                    label = "صامت",
                                    selected = !settings.prayerSound,
                                    onAction = {
                                        SaqoulaSettings.setPrayerSound(context, false)
                                        note = "إشعار الأذان بقى صامت"
                                    },
                                )
                            }
                            Text(
                                text = if (PrayerAlerts.lastSync(context).isBlank()) {
                                    "لسه مجدولناش مواقيت — بتنظبط أول ما التطبيق يفتح والنت يبقى شغال."
                                } else {
                                    "آخر جدولة: ${PrayerAlerts.lastSync(context)} • بتتجدّد عند كل تشغيل ومنتصف الليل"
                                },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                        }
                    }
                }

                SettingsCard(
                    title = "مدينة مواقيت الصلاة",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    Text(
                        text = "المدينة الحالية: ${settings.city.name}",
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        itemsIndexed(items = PrayerCities.list) { index, city ->
                            CityRow(
                                city = city,
                                selected = index == settings.cityIndex,
                                onSelect = {
                                    SaqoulaSettings.setCity(context, index)
                                    note = "مواقيت الصلاة بقت على ${city.name}"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** بديل لواجهة الإشعارات: بتفتح إعدادات إشعارات التطبيق نفسها في النظام. */
private fun openNotificationSettings(context: Context) {
    val primary = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(primary) }.isFailure) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}

/** إعدادات «المنبّهات والتذكيرات» في أندرويد 12+ (لو النظام مانع الـexact). */
private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun SettingsCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(SaqoulaSpace.S12),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun CityRow(city: PrayerCity, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.16f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (selected || focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = city.name,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Text(text = "مختارة", color = Gold, fontSize = SaqoulaType.caption)
        }
    }
}
