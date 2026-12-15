package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.saqoula.tv.alerts.MorningBrief
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.PrayerCities
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SettingsBackup
import com.saqoula.tv.image.ImageCache
import com.saqoula.tv.image.ImageDiskCache
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaFonts
import com.saqoula.tv.ui.theme.SaqoulaLook
import com.saqoula.tv.ui.theme.SaqoulaPalettes
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import com.saqoula.tv.update.UpdateStatus
import com.saqoula.tv.update.Updater
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * شاشة «الإعدادات»: الاسم في الهيدر، مدينة مواقيت الصلاة، الحركة، حجم الخط،
 * حالة الإشعارات ومفاتيح التنبيهات (مباريات + أذان) من 0.16.0،
 * ومن 0.17.0: التحديث الذاتي من GitHub، واختيار الثيم والخط،
 * ومن 0.21.0: «إعادة الترحيب»، ومن 0.23.0: تصدير واستيراد الإعدادات،
 * ومن 0.25.0: حجم البيانات المؤقتة على الجهاز وزرار مسحها،
 * ومن 0.26.0: «ملخص الصباح» — مفتاح وميعاد الإشعار ومعاينة.
 * كل إعداد بيتحفظ على الجهاز وبيتطبق على طول من غير إعادة تشغيل.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit, onReplayWelcome: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    var draftName by remember { mutableStateOf(settings.userName) }
    var note by remember { mutableStateOf<String?>(null) }
    var backupPath by remember { mutableStateOf<String?>(null) }

    // 0.25.0: حجم البيانات المؤقتة (بيانات + صور) — بيتحسب على IO وبيتحدث بعد المسح.
    var cacheSummary by remember { mutableStateOf<String?>(null) }
    var cacheTick by remember { mutableStateOf(0) }
    LaunchedEffect(cacheTick) {
        cacheSummary = withContext(Dispatchers.IO) {
            val total = DataCache.sizeBytes() + ImageDiskCache.sizeBytes()
            val files = DataCache.fileCount()
            val images = ImageDiskCache.fileCount()
            "المساحة المستخدمة: ${formatBytes(total)} • $files ملف بيانات و$images صورة"
        }
    }

    // 0.23.0: استيراد الإعدادات من ملف اختاره المستخدم (ACTION_OPEN_DOCUMENT).
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            note = SettingsBackup.import(context, uri).message
        }
    }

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
                    // 0.25.0: البيانات المؤقتة — حجمها على الجهاز وزرار مسحها.
                    item {
                        SettingsCard(title = "البيانات المؤقتة") {
                            val scope = rememberCoroutineScope()
                            Text(
                                text = "التطبيق بيحفظ آخر نسخة من الأخبار والمباريات وجداول الترتيب " +
                                    "وصور الشعارات على الجهاز، عشان يفتح ويعرض كل حاجة من غير نت.",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = cacheSummary ?: "المساحة المستخدمة: بيتحسب…",
                                color = Gold,
                                fontSize = SaqoulaType.caption,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ChipButton(
                                label = "مسح البيانات المؤقتة",
                                onAction = {
                                    scope.launch {
                                        val freed = withContext(Dispatchers.IO) {
                                            DataCache.clear() + ImageDiskCache.clear()
                                        }
                                        ImageCache.clear()
                                        cacheTick += 1
                                        note = "اتمسحت البيانات المؤقتة (${formatBytes(freed)}) — " +
                                            "هترجع تتحمل لوحدها مع أول اتصال بالنت"
                                    }
                                },
                            )
                        }
                    }

                    // 0.23.0: نسخة احتياطية للإعدادات — ملف JSON واحد للتصدير والمشاركة والاستيراد.
                    item {
                        SettingsCard(title = "نسخة احتياطية للإعدادات") {
                            Text(
                                text = "بنكتب ملف JSON فيه الاسم والمدينة والثيم والخط ومفاتيح التنبيهات والمفضلة، وتقدر ترجّعه على أي جهاز من الملف نفسه.",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                ChipButton(
                                    label = "تصدير الإعدادات",
                                    onAction = {
                                        val outcome = SettingsBackup.export(context)
                                        backupPath = outcome.path
                                        note = outcome.message
                                        if (outcome.ok) {
                                            SettingsBackup.share(context, File(outcome.path))
                                        }
                                    },
                                )
                                ChipButton(
                                    label = "استيراد",
                                    onAction = {
                                        note = null
                                        importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                )
                            }
                            val path = backupPath
                            Text(
                                text = if (path == null) {
                                    "الملف بيتحفظ في مجلد exports جوه مساحة التطبيق على التخزين الخارجي."
                                } else {
                                    "المسار: $path"
                                },
                                color = if (path == null) Muted else Gold,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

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

                    // 0.21.0: إعادة الترحيب — نفس الشاشة اللي بتظهر أول مرة، بتتنادى من هنا.
                    item {
                        SettingsCard(title = "شاشة الترحيب") {
                            Text(
                                text = "شاشة البداية بتظهر أول مرة بس. لو عايز تشوفها تاني (وتغيّر الاسم منها) اضغط هنا.",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ChipButton(
                                label = "إعادة الترحيب",
                                onAction = onReplayWelcome,
                            )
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

                    // 0.17.0: الثيم — بيغيّر الخلفية والأكسنت بس، وبيتطبق على طول.
                    item {
                        SettingsCard(title = "الثيم") {
                            Text(
                                text = "بيغيّر الخلفية والأكسنت بس، وبيتطبق على كل الشاشات على طول",
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                SaqoulaPalettes.all.forEach { palette ->
                                    ChipButton(
                                        label = palette.label,
                                        selected = SaqoulaLook.themeId == palette.id,
                                        onAction = {
                                            SaqoulaLook.setTheme(context, palette.id)
                                            note = "الثيم بقى ${palette.label}"
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 0.17.0: الخط — الملفات بتبقى جوّه التطبيق، والخيار اللي ملفه مش موجود يبقى معطّل.
                    item {
                        SettingsCard(title = "الخط") {
                            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                                SaqoulaFonts.options.forEach { option ->
                                    val available = SaqoulaFonts.isAvailable(context, option.id)
                                    ChipButton(
                                        label = if (available) option.label else "${option.label} (مش متاح)",
                                        selected = SaqoulaLook.fontId == option.id,
                                        onAction = {
                                            if (available) {
                                                SaqoulaLook.setFont(context, option.id)
                                                note = "الخط بقى ${option.label}"
                                            } else {
                                                note = "خط ${option.label} مش موجود في النسخة دي"
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
