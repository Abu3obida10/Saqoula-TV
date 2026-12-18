package com.saqoula.tv.ui

import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.AlertStore
import com.saqoula.tv.alerts.Alarms
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.MorningBrief
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.AppPrefs
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.MediaLibrary
import com.saqoula.tv.data.PrayerCities
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScreenZoom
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
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * 0.65.0 — «الإعدادات» بقت شاشة كاملة بتسعة أقسام (قايمة جنب + محتوى)،
 * وكل قسم فيه إعداداته اللي بتتحفظ على الجهاز وبتتطبق على طول:
 *
 *  1) الصلوات والأذان — شاشة إعدادات الصلوات الكاملة + مدينة المواقيت.
 *  2) الشاشة والمظهر — حجم الخط، الثيم، الخط، الساعة 12/24، الثواني، شفافية الخلفية، الحركة، الاسم.
 *  3) البيانات والتحديث — فترة التحديث، التحديث اللحظي، مسح الكاش، نسخة الإعدادات.
 *  4) المفضلة — فريقك المفضل وبطولاتك.
 *  5) الإشعارات والتنبيهات — حالة الإشعارات، المباريات، الأخبار، الصوت، ملخص الصباح.
 *  6) IPTV — فتح الشاشة وإدارة القوايم والكاش.
 *  7) الوسائط — مجلد الفلاشة وإعادة الفحص.
 *  8) التحديث الذاتي — النسخة الحالية وفحص التحديث وسجل التغييرات.
 *  9) فحص النظام وعن التطبيق.
 *
 * الهيدر 46dp والصفوف 36dp، وتحته كل قسم سطر وصف 10sp زي ما صاحب المشروع طلب.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit = {},
    onOpenIptv: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenHomeSetup: () -> Unit = {},
) {
    var showPrayer by rememberSaveable { mutableStateOf(false) }
    var sectionId by rememberSaveable { mutableStateOf(SECTIONS.first().id) }
    var sectionHistory by remember { mutableStateOf(listOf<String>()) }
    val goBackInSettings: () -> Unit = {
        when {
            showPrayer -> showPrayer = false
            sectionHistory.isNotEmpty() -> {
                sectionId = sectionHistory.last()
                sectionHistory = sectionHistory.dropLast(1)
            }
            else -> onBack()
        }
    }
    BackHandler { goBackInSettings() }

    if (showPrayer) {
        PrayerSettingsScreen(onBack = { showPrayer = false })
        return
    }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    var note by remember { mutableStateOf<String?>(null) }
    val accessibility = rememberAccessibilityActive()

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val headerHidden = rememberHeaderHidden(listState)
    GradientBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .align(Alignment.TopStart)
                    .zIndex(1f)
                    .collapseOnScroll(headerHidden)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = goBackInSettings)
                Column {
                    Text(
                        text = "الإعدادات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = note ?: "كل الإعدادات بتتحفظ على الجهاز وبتتطبق على طول — " + settings.city.name,
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(0.62f).fillMaxHeight().clipToBounds(),
                    contentPadding = PaddingValues(top = 42.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                ) {
                    items(SECTIONS) { section ->
                        SectionRow(
                            section = section,
                            selected = section.id == sectionId,
                            onSelect = {
                                if (section.id != sectionId) {
                                    sectionHistory = (sectionHistory + sectionId).takeLast(12)
                                    sectionId = section.id
                                }
                                note = null
                            },
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1.45f).fillMaxHeight().clipToBounds(),
                    contentPadding = PaddingValues(top = 42.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    if (!accessibility && sectionId != "system") {
                        item {
                            SettingsCard(title = "إمكانية الدخول") {
                                Text(
                                    text = "الشاشة الرئيسية مش هتبقى ثابتة غير لما خدمة «إمكانية الدخول» تتفعّل. اضغط الزر وهتفتح شاشة النظام — فعّل Espi TV من القايمة.",
                                    color = Muted,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AccessibilityShortcut(enabled = accessibility)
                            }
                        }
                    }
                    item {
                        when (sectionId) {
                            "prayer" -> PrayerSection(
                                onOpen = { showPrayer = true },
                                onNote = { note = it },
                            )

                            "display" -> DisplaySection(onNote = { note = it })
                            "data" -> DataSection(onNote = { note = it })
                            "favorites" -> FavoritesSection(onNote = { note = it })
                            "alerts" -> AlertsSection(onNote = { note = it })
                            "iptv" -> IptvSection(onOpen = onOpenIptv, onNote = { note = it })
                            "media" -> MediaSection(onNote = { note = it })
                            "update" -> UpdateSection(onNote = { note = it })
                            else -> SystemSection(
                                onOpenDiagnostics = onOpenDiagnostics,
                                onOpenAbout = onOpenAbout,
                                onOpenHomeSetup = onOpenHomeSetup,
                                accessibility = accessibility,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class SettingsSection(val id: String, val title: String, val hint: String)

private val SECTIONS = listOf(
    SettingsSection("prayer", "الصلوات والأذان", "تنبيه قبل، أذان، إقامة، وصوت لكل صلاة"),
    SettingsSection("display", "الشاشة والمظهر", "حجم الخط، الساعة، الشفافية، الحركة، الثيم"),
    SettingsSection("data", "البيانات والتحديث", "فترة التحديث، اللايف، ومسح الكاش"),
    SettingsSection("favorites", "المفضلة", "فريقك المفضل والبطولات اللي تهمك"),
    SettingsSection("alerts", "الإشعارات والتنبيهات", "المباريات، الأخبار، وصوت التنبيه"),
    SettingsSection("iptv", "IPTV", "القوايم والحسابات وفهرس القنوات"),
    SettingsSection("media", "الوسائط", "مجلد الفلاشة وإعادة الفحص"),
    SettingsSection("update", "التحديث الذاتي", "النسخة الحالية وسجل التغييرات"),
    SettingsSection("system", "فحص النظام وعن التطبيق", "تشخيص كامل ومعلومات التطبيق"),
)

@Composable
private fun SectionRow(section: SettingsSection, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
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
            .padding(horizontal = SaqoulaSpace.S12, vertical = 6.dp),
    ) {
        Text(
            text = section.title,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = section.hint,
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ----------------------------------------------------------------------
// 1) الصلوات والأذان
// ----------------------------------------------------------------------

@Composable
private fun PrayerSection(onOpen: () -> Unit, onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val state = PrayerSettings.state
    SettingsCard(title = "إعدادات الصلوات والأذان") {
        Text(
            text = "لكل صلاة لوحدها: تنبيه قبل، وقت الصلاة، الإقامة بعدّاد، وصوت الأذان — والكل بجدولة دقيقة على الجهاز.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        PrayerSettings.PRAYERS.forEach { name ->
            val rule = state.rule(name)
            Text(
                text = name + " • تنبيه " +
                    (if (rule.preMinutes > 0) "${rule.preMinutes} د" else "مقفول") +
                    " • أذان " + (if (rule.adhanOn) "شغال" else "مقفول") +
                    " • إقامة " +
                    (if (rule.iqamaOn) "${rule.iqamaMinutes} د" else "مقفولة") +
                    " • " + PrayerSounds.labelOf(context, rule.soundId),
                color = if (rule.adhanOn) SoftWhite else Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(label = "افتح إعدادات الصلوات", onAction = onOpen)
            ChipButton(
                label = if (state.rules.values.any { it.repeatFajr }) "تكرار الفجر شغال" else "تكرار الفجر مقفول",
                selected = state.rules["الفجر"]?.repeatFajr == true,
                onAction = {
                    PrayerSettings.applyToAll(context) { it }
                    onNote("ظبط تكرار الفجر من شاشة إعدادات الصلوات")
                },
            )
            ChipButton(
                label = "أعد جدولة التنبيهات",
                onAction = {
                    PrayerAdhan.start(context)
                    onNote("كل منبهات الصلوات اتعادت جدولتها")
                },
            )
        }
    }

    SettingsCard(title = "مدينة مواقيت الصلاة") {
        val settings = SaqoulaSettings.state
        Text(
            text = "المدينة الحالية: " + settings.city.name,
            color = Gold,
            fontSize = SaqoulaType.caption,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            PrayerCities.list.take(7).forEachIndexed { index, city ->
                CityChip(city = city, selected = index == settings.cityIndex) {
                    SaqoulaSettings.setCity(context, index)
                    onNote("مواقيت الصلاة بقت على " + city.name)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            PrayerCities.list.drop(7).take(7).forEachIndexed { offset, city ->
                val index = offset + 7
                CityChip(city = city, selected = index == settings.cityIndex) {
                    SaqoulaSettings.setCity(context, index)
                    onNote("مواقيت الصلاة بقت على " + city.name)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            PrayerCities.list.drop(14).forEachIndexed { offset, city ->
                val index = offset + 14
                CityChip(city = city, selected = index == settings.cityIndex) {
                    SaqoulaSettings.setCity(context, index)
                    onNote("مواقيت الصلاة بقت على " + city.name)
                }
            }
        }
    }
}

@Composable
private fun CityChip(city: PrayerCity, selected: Boolean, onSelect: () -> Unit) {
    ChipButton(label = city.name, selected = selected, onAction = onSelect)
}

// ----------------------------------------------------------------------
// 2) الشاشة والمظهر
// ----------------------------------------------------------------------

@Composable
private fun DisplaySection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state

    SettingsCard(title = "حجم الخط") {
        Text(
            text = "بيطبق على الرئيسية وصفحات التفاصيل وكل الشاشات على طول.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            listOf("صغير", "عادي", "كبير").forEachIndexed { level, label ->
                ChipButton(
                    label = label,
                    selected = prefs.fontLevel == level,
                    onAction = {
                        AppPrefs.setFontLevel(context, level)
                        onNote("حجم الخط بقى " + label)
                    },
                )
            }
        }
    }

    SettingsCard(title = "الساعة والتاريخ") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "12 ساعة",
                selected = !prefs.clock24,
                onAction = {
                    AppPrefs.setClock24(context, false)
                    onNote("الساعة بقت 12 ساعة")
                },
            )
            ChipButton(
                label = "24 ساعة",
                selected = prefs.clock24,
                onAction = {
                    AppPrefs.setClock24(context, true)
                    onNote("الساعة بقت 24 ساعة")
                },
            )
            ChipButton(
                label = if (prefs.showSeconds) "الثواني: ظاهرة" else "الثواني: مخفية",
                selected = prefs.showSeconds,
                onAction = {
                    AppPrefs.setShowSeconds(context, !prefs.showSeconds)
                    onNote(if (!prefs.showSeconds) "الثواني بتظهر في الساعة" else "الثواني اتخفت")
                },
            )
        }
    }

    SettingsCard(title = "الخلفية والحركة") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = if (prefs.dimBackground) "شفافية الخلفية: شغالة" else "شفافية الخلفية: مقفولة",
                selected = prefs.dimBackground,
                onAction = {
                    AppPrefs.setDimBackground(context, !prefs.dimBackground)
                    onNote(if (!prefs.dimBackground) "الخلفية بقت شفافة شوية" else "الشفافية اتقفلت")
                },
            )
            ChipButton(
                label = "الحركة: شغالة",
                selected = settings.motionEnabled,
                onAction = {
                    SaqoulaSettings.setMotionEnabled(context, true)
                    onNote("الحركة شغالة")
                },
            )
            ChipButton(
                label = "الحركة: مقفولة",
                selected = !settings.motionEnabled,
                onAction = {
                    SaqoulaSettings.setMotionEnabled(context, false)
                    onNote("الحركة اتقفلت")
                },
            )
        }
    }

    SettingsCard(title = "ضبط الحواف") {
        Text(
            text = "لو فيه شريط أسود حوالين الشاشة كبّر النسبة لحد ما الصورة تملأ التلفزيون. الحالية " +
                ScreenZoom.percent + "%.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(label = "تصغير", onAction = { ScreenZoom.step(context, -ScreenZoom.STEP) })
            listOf(95, 97, 100, 103, 105).forEach { value ->
                ChipButton(
                    label = value.toString() + "%",
                    selected = ScreenZoom.percent == value,
                    onAction = { ScreenZoom.set(context, value) },
                )
            }
            ChipButton(label = "تكبير", onAction = { ScreenZoom.step(context, ScreenZoom.STEP) })
        }
        ChipButton(label = "رجّع 100%", onAction = { ScreenZoom.set(context, 100) })
    }

    SettingsCard(title = "الثيم") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            SaqoulaPalettes.all.forEach { palette ->
                ChipButton(
                    label = palette.label,
                    selected = SaqoulaLook.themeId == palette.id,
                    onAction = {
                        SaqoulaLook.setTheme(context, palette.id)
                        onNote("الثيم بقى " + palette.label)
                    },
                )
            }
        }
    }

    SettingsCard(title = "الخط") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            SaqoulaFonts.options.forEach { option ->
                val available = SaqoulaFonts.isAvailable(context, option.id)
                ChipButton(
                    label = if (available) option.label else option.label + " (مش متاح)",
                    selected = SaqoulaLook.fontId == option.id,
                    onAction = {
                        if (available) {
                            SaqoulaLook.setFont(context, option.id)
                            onNote("الخط بقى " + option.label)
                        } else {
                            onNote("خط " + option.label + " مش موجود في النسخة دي")
                        }
                    },
                )
            }
        }
    }

    var draftName by remember { mutableStateOf(settings.userName) }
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
                    .padding(horizontal = SaqoulaSpace.S12, vertical = 6.dp),
            ) {
                if (draftName.isBlank()) {
                    Text(text = "اكتب الاسم اللي يظهر", color = Muted, fontSize = SaqoulaType.body)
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
                    onNote("الاسم اتحفظ: " + SaqoulaSettings.state.userName)
                },
            )
        }
    }
}

// ----------------------------------------------------------------------
// 3) البيانات والتحديث
// ----------------------------------------------------------------------

@Composable
private fun DataSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val prefs = AppPrefs.state
    val scope = rememberCoroutineScope()
    var cacheSummary by remember { mutableStateOf<String?>(null) }
    var cacheTick by remember { mutableStateOf(0) }

    LaunchedEffect(cacheTick) {
        cacheSummary = withContext(Dispatchers.IO) {
            val data = DataCache.sizeBytes()
            val images = ImageDiskCache.sizeBytes()
            "بيانات " + formatBytes(data) + " • صور " + formatBytes(images) +
                " • الإجمالي " + formatBytes(data + images)
        }
    }

    SettingsCard(title = "فترة تحديث البيانات") {
        Text(
            text = "كل قد إيه التطبيق بيجيب نسخة جديدة من المباريات والأخبار والترتيب.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            AppPrefs.REFRESH_OPTIONS.forEach { minutes ->
                ChipButton(
                    label = "$minutes دقيقة",
                    selected = prefs.refreshMinutes == minutes,
                    onAction = {
                        AppPrefs.setRefreshMinutes(context, minutes)
                        onNote("التحديث كل $minutes دقيقة")
                    },
                )
            }
        }
    }

    SettingsCard(title = "التحديث اللحظي") {
        Text(
            text = "وقت المباريات بيسأل المصدر كل شوية عن النتيجة والدقيقة.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "مفتوح",
                selected = prefs.liveEnabled,
                onAction = {
                    AppPrefs.setLiveEnabled(context, true)
                    onNote("التحديث اللحظي شغال")
                },
            )
            ChipButton(
                label = "مقفول",
                selected = !prefs.liveEnabled,
                onAction = {
                    AppPrefs.setLiveEnabled(context, false)
                    onNote("التحديث اللحظي اتقفل")
                },
            )
            AppPrefs.LIVE_OPTIONS.forEach { seconds ->
                ChipButton(
                    label = "كل $seconds ث",
                    selected = prefs.liveSeconds == seconds,
                    onAction = {
                        AppPrefs.setLiveSeconds(context, seconds)
                        onNote("التحديث اللحظي كل $seconds ثانية")
                    },
                )
            }
        }
    }

    SettingsCard(title = "مسح الكاش") {
        Text(
            text = cacheSummary ?: "بيتحسب…",
            color = Gold,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "امسح البيانات",
                onAction = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                        cacheTick += 1
                        onNote("اتمسحت بيانات الكاش (" + formatBytes(freed) + ")")
                    }
                },
            )
            ChipButton(
                label = "امسح الصور",
                onAction = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { ImageDiskCache.clear() }
                        ImageCache.clear()
                        cacheTick += 1
                        onNote("اتمسحت الصور المحفوظة (" + formatBytes(freed) + ")")
                    }
                },
            )
            ChipButton(
                label = "امسح كل حاجة",
                onAction = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            DataCache.clear() + ImageDiskCache.clear()
                        }
                        ImageCache.clear()
                        cacheTick += 1
                        onNote("اتمسح الكاش كله (" + formatBytes(freed) + ") — هيرجع لوحده")
                    }
                },
            )
        }
    }

    var backupPath by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onNote(SettingsBackup.import(context, uri).message)
        }
    }
    SettingsCard(title = "نسخة احتياطية للإعدادات") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "تصدير الإعدادات",
                onAction = {
                    val outcome = SettingsBackup.export(context)
                    backupPath = outcome.path
                    onNote(outcome.message)
                    if (outcome.ok) SettingsBackup.share(context, File(outcome.path))
                },
            )
            ChipButton(
                label = "استيراد",
                onAction = {
                    onNote(null)
                    importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
            )
        }
        Text(
            text = backupPath?.let { "المسار: $it" } ?: "الملف بيتحفظ في مجلد exports جوه مساحة التطبيق.",
            color = if (backupPath == null) Muted else Gold,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ----------------------------------------------------------------------
// 4) المفضلة
// ----------------------------------------------------------------------

@Composable
private fun FavoritesSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val prefs = AppPrefs.state
    val teams = FavoritesRepository.teams

    SettingsCard(title = "فريقك المفضل") {
        Text(
            text = "بيأثر على ترتيب الماتشات ومحتوى الرئيسية. بتضيف فرق من صفحة المباراة، وهنا بتختار فريقك.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val options = (listOf("ريال مدريد") + teams).distinctBy { FavoritesRepository.normalize(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            options.take(6).forEach { team ->
                ChipButton(
                    label = team,
                    selected = FavoritesRepository.sameTeam(prefs.favoriteTeam, team),
                    onAction = {
                        AppPrefs.setFavoriteTeam(context, team)
                        onNote("فريقك المفضل بقى $team")
                    },
                )
            }
        }
        Text(
            text = "فرقك في المفضلة: " + if (teams.isEmpty()) "مفيش فرق لسه" else teams.joinToString(" • "),
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    SettingsCard(title = "بطولاتك المفضلة") {
        Text(
            text = "اختار البطولات اللي تهمك، والباقي بيتخفي من الترتيب والهدافين.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AppPrefs.COMPETITIONS.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                row.forEach { name ->
                    ChipButton(
                        label = name,
                        selected = prefs.favoriteCompetitions.any { it == name },
                        onAction = {
                            AppPrefs.toggleCompetition(context, name)
                            onNote("بطولاتك المفضلة اتحدثت")
                        },
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 5) الإشعارات والتنبيهات
// ----------------------------------------------------------------------

@Composable
private fun AlertsSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    var granted by remember { mutableStateOf(false) }
    var scheduled by remember { mutableStateOf(0) }
    var exactOk by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        while (true) {
            // 0.90.30: قراءة حالة النظام والـSharedPreferences في الخلفية مش على خيط الواجهة.
            val fresh = withContext(Dispatchers.IO) {
                val post = SaqoulaNotifications.canPost(context)
                val count = MatchAlerts.count(context)
                val exact = Alarms.exactAllowed(context)
                val saved = AlertStore.savedState(context)
                if (saved != AlertStore.currentState(context)) {
                    AlertStore.recordCurrentState(context)
                }
                Triple(post, count, exact)
            }
            if (granted != fresh.first) granted = fresh.first
            if (scheduled != fresh.second) scheduled = fresh.second
            if (exactOk != fresh.third) exactOk = fresh.third
            delay(3_000)
        }
    }

    SettingsCard(title = "حالة الإشعارات") {
        Text(
            text = if (granted) "الإشعارات شغالة — هنبلغك بالمباريات وبوقت الأذان" else "الإشعارات مقفولة من النظام",
            color = if (granted) Success else Live,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            if (!granted) {
                ChipButton(label = "افتح إعدادات الإشعارات", onAction = { openNotificationSettings(context) })
            }
            if (!exactOk) {
                ChipButton(label = "افتح إعدادات المنبّهات", onAction = { openExactAlarmSettings(context) })
            }
            ChipButton(
                label = if (prefs.alertSound) "الصوت: شغال" else "الصوت: صامت",
                selected = prefs.alertSound,
                onAction = {
                    AppPrefs.setAlertSound(context, !prefs.alertSound)
                    onNote(if (!prefs.alertSound) "التنبيهات بصوت" else "التنبيهات صامتة")
                },
            )
        }
    }

    SettingsCard(title = "تنبيهات المباريات") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "تشغيل",
                selected = settings.matchAlertsEnabled,
                onAction = {
                    SaqoulaSettings.setMatchAlertsEnabled(context, true)
                    scheduled = MatchAlerts.count(context)
                    onNote("تنبيهات المباريات شغالة")
                },
            )
            ChipButton(
                label = "إيقاف",
                selected = !settings.matchAlertsEnabled,
                onAction = {
                    SaqoulaSettings.setMatchAlertsEnabled(context, false)
                    MatchAlerts.clearAll(context)
                    scheduled = MatchAlerts.count(context)
                    onNote("تنبيهات المباريات اتقفلت وكل المجدول اتلغى")
                },
            )
            AppPrefs.LEAD_OPTIONS.forEach { minutes ->
                ChipButton(
                    label = "قبل $minutes د",
                    selected = prefs.matchLeadMinutes == minutes,
                    onAction = {
                        AppPrefs.setMatchLeadMinutes(context, minutes)
                        onNote("تنبيه المباراة قبل $minutes دقيقة")
                    },
                )
            }
        }
        Text(
            text = if (!settings.matchAlertsEnabled) {
                "المفتاح مقفول — مفيش تنبيهات مباريات هتطلع."
            } else {
                "$scheduled تنبيه مجدول. بتظبطها من «🔔 ذكّرني قبل المباراة» في صفحة المباراة."
            },
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    SettingsCard(title = "إشعارات الأخبار") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "مفتوحة",
                selected = prefs.newsAlerts,
                onAction = {
                    AppPrefs.setNewsAlerts(context, true)
                    onNote("إشعارات الأخبار شغالة")
                },
            )
            ChipButton(
                label = "مقفولة",
                selected = !prefs.newsAlerts,
                onAction = {
                    AppPrefs.setNewsAlerts(context, false)
                    onNote("إشعارات الأخبار اتقفلت")
                },
            )
        }
    }

    SettingsCard(title = "تنبيهات الأذان") {
        Text(
            text = "المفاتيح التفصيلية لكل صلاة في قسم «الصلوات والأذان».",
            color = Muted,
            fontSize = 10.sp,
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
                        PrayerAdhan.schedule(context)
                        if (!enabled) SaqoulaNotifications.cancel(context, PrayerAlerts.notificationId(name))
                        onNote(if (enabled) "تنبيه $name اتقفل" else "تنبيه $name شغال")
                    },
                )
            }
        }
    }

    SettingsCard(title = "ملخص الصباح") {
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "تشغيل",
                selected = settings.morningBriefEnabled,
                onAction = {
                    SaqoulaSettings.setMorningBriefEnabled(context, true)
                    MorningBrief.schedule(context)
                    onNote("ملخص الصباح شغال — الساعة ${settings.morningBriefHour}:00")
                },
            )
            ChipButton(
                label = "إيقاف",
                selected = !settings.morningBriefEnabled,
                onAction = {
                    SaqoulaSettings.setMorningBriefEnabled(context, false)
                    MorningBrief.schedule(context)
                    SaqoulaNotifications.cancel(context, MORNING_BRIEF_ID)
                    onNote("ملخص الصباح اتقفل")
                },
            )
            listOf(5, 6, 7, 8, 9, 10, 11).forEach { hour ->
                ChipButton(
                    label = "$hour ص",
                    selected = settings.morningBriefHour == hour,
                    onAction = {
                        SaqoulaSettings.setMorningBriefHour(context, hour)
                        MorningBrief.schedule(context)
                        onNote("ميعاد ملخص الصباح بقى $hour:00")
                    },
                )
            }
        }
        ChipButton(
            label = "اعرضه دلوقتي",
            onAction = {
                MorningBrief.preview(context)
                onNote(
                    if (SaqoulaNotifications.canPost(context)) "الإشعار طلع — شوفه في شريط الإشعارات"
                    else "الإشعارات مقفولة من النظام، افتحها من فوق",
                )
            },
        )
    }
}

// ----------------------------------------------------------------------
// 6) IPTV
// ----------------------------------------------------------------------

@Composable
private fun IptvSection(onOpen: () -> Unit, onNote: (String?) -> Unit) {
    SettingsCard(title = "القوايم والحسابات") {
        Text(
            text = "شاشة IPTV فيها إضافة الحسابات (Xtream) واستيراد القوايم من ملف، وقنوات كل الحسابات مجمّعة في الجسر.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(label = "افتح إدارة IPTV", onAction = onOpen)
            ChipButton(
                label = "استيراد من ملف",
                onAction = {
                    onOpen()
                    onNote("من شاشة IPTV: «استيراد قايمة» بيقرا ملف M3U")
                },
            )
        }
    }

    SettingsCard(title = "فهرس القنوات") {
        Text(
            text = "الفهرس بيتبني من القوايم وبيتخزن على الجهاز. مسحه بيخلي التطبيق يبنيه تاني من أول وجديد.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        ChipButton(
            label = "امسح فهرس القنوات",
            onAction = {
                val freed = DataCache.clear()
                onNote("اتمسح فهرس القنوات وكاش البيانات (" + formatBytes(freed) + ") — هيتعاد بناه لوحده")
            },
        )
    }
}

// ----------------------------------------------------------------------
// 7) الوسائط
// ----------------------------------------------------------------------

@Composable
private fun MediaSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var folderName by remember { mutableStateOf(MediaLibrary.savedName(context)) }
    var count by remember { mutableStateOf<Int?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val persisted = MediaLibrary.remember(context, uri)
            folderName = MediaLibrary.savedName(context)
            onNote(if (persisted) "المجلد اتحفظ" else "المجلد اتحفظ — بس النظام مدّاش إذن دائم")
            scope.launch {
                count = withContext(Dispatchers.IO) { MediaLibrary.scan(context, uri).size }
            }
        }
    }

    SettingsCard(title = "مجلد الوسائط") {
        Text(
            text = folderName?.let { "المجلد الحالي: $it" } ?: "مفيش مجلد مختار — اختار فلاشة أو مجلد من التخزين.",
            color = if (folderName == null) Muted else Gold,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(label = "اختار مجلد", onAction = { picker.launch(null) })
            ChipButton(
                label = "إعادة الفحص",
                onAction = {
                    val folder = MediaLibrary.savedFolder(context)
                    if (folder == null) {
                        onNote("اختار مجلد الأول")
                    } else {
                        scope.launch {
                            count = withContext(Dispatchers.IO) { MediaLibrary.scan(context, folder).size }
                            onNote("اتفحص المجلد: " + (count ?: 0) + " ملف")
                        }
                    }
                },
            )
            ChipButton(
                label = "امسح المجلد",
                onAction = {
                    MediaLibrary.forget(context)
                    folderName = null
                    count = null
                    onNote("المجلد اتشال")
                },
            )
        }
        Text(
            text = count?.let { "الملفات المتاحة: $it" } ?: "اختار «إعادة الفحص» لمعرفة عدد الملفات.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ----------------------------------------------------------------------
// 8) التحديث الذاتي
// ----------------------------------------------------------------------

@Composable
private fun UpdateSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = Updater.status
    var installNote by remember { mutableStateOf<String?>(null) }
    val lastCheck = Updater.lastCheckLabel()

    SettingsCard(title = "التحديث الذاتي") {
        Text(
            text = "النسخة الحالية " + Updater.versionName +
                if (lastCheck.isBlank()) "" else " • آخر فحص $lastCheck",
            color = Gold,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when (status) {
            UpdateStatus.Idle -> Text(text = "آخر نسخة — إنت على " + Updater.versionName, color = Muted, fontSize = SaqoulaType.body)
            UpdateStatus.Checking -> Text(text = "بيدوّر على تحديث…", color = Muted, fontSize = SaqoulaType.body)
            is UpdateStatus.Available -> Text(
                text = "فيه تحديث " + status.info.versionName,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )
            is UpdateStatus.Downloading -> Text(
                text = "بينزّل… " + status.percent + "%",
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )
            is UpdateStatus.Ready -> Text(
                text = "تحديث جاهز — تثبيت",
                color = Success,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )
            is UpdateStatus.Failed -> Text(
                text = status.message,
                color = Live,
                fontSize = SaqoulaType.body,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
            ChipButton(
                label = "فحص التحديث",
                onAction = {
                    installNote = null
                    scope.launch { Updater.check(context) }
                },
            )
            if (status is UpdateStatus.Available) {
                val info = status.info
                ChipButton(
                    label = "تنزيل",
                    onAction = {
                        installNote = null
                        scope.launch { Updater.download(context, info) }
                    },
                )
            }
            if (status is UpdateStatus.Ready) {
                val file = status.file
                if (!Updater.canInstall(context)) {
                    ChipButton(label = "اسمح بالتثبيت", onAction = { Updater.openInstallPermission(context) })
                }
                ChipButton(
                    label = "تثبيت",
                    onAction = {
                        installNote = Updater.install(context, file) ?: "فتحنا المثبّت — كمّل من الشاشة اللي طلعت"
                    },
                )
            }
            ChipButton(
                label = "سجل التغييرات",
                onAction = {
                    openLink(context, RELEASES_URL)
                    onNote("فتحنا صفحة الإصدارات في المتصفح")
                },
            )
        }
        installNote?.let { message ->
            Text(text = message, color = Muted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ----------------------------------------------------------------------
// 9) فحص النظام وعن التطبيق
// ----------------------------------------------------------------------

@Composable
private fun SystemSection(
    onOpenDiagnostics: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHomeSetup: () -> Unit = {},
    accessibility: Boolean = false,
) {
    SettingsCard(title = "Espi TV شاشتك الرئيسية") {
        Text(
            text = "خلّي Espi TV لانشر التلفزيون: الشاشة الرئيسية، الرسم فوق التطبيقات، وخدمة الدخول.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        AccessibilityShortcut(enabled = accessibility)
        ChipButton(label = "فعّل الشاشة الرئيسية", onAction = onOpenHomeSetup)
    }

    SettingsCard(title = "فحص النظام") {
        Text(
            text = "بيفحص النت وروابط البيانات والتخزين والمشغل وقوائم IPTV والتنبيهات والتحديث، وبعدها بيعرض سجل الأخطاء.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        ChipButton(label = "افتح فحص النظام", onAction = onOpenDiagnostics)
    }

    SettingsCard(title = "عن التطبيق") {
        Text(
            text = "Espi TV • النسخة " + Updater.versionName,
            color = Gold,
            fontSize = SaqoulaType.caption,
        )
        Text(
            text = "تطبيق لمتابعة ريال مدريد ومباريات اليوم على تلفزيون أندرويد، بالعربي بالكامل.",
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        ChipButton(label = "افتح صفحة عن التطبيق", onAction = onOpenAbout)
    }
}

private const val MORNING_BRIEF_ID = 2_900

private const val RELEASES_URL = "https://github.com/Abu3obida10/Saqoula-TV/releases"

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
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        content()
    }
}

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

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openLink(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** حجم مقروء بالعربي: كيلو بايت أو ميجا. */
private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 كيلو بايت"
    bytes < 1024L * 1024L -> "${bytes / 1024L} كيلو بايت"
    else -> String.format(Locale.US, "%.1f ميجا", bytes / (1024.0 * 1024.0))
}
