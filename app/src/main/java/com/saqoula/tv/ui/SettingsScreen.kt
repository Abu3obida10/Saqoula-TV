@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.saqoula.tv.data.IslandTestAlert
import com.saqoula.tv.island.IslandOverlay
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
    onOpenIslandTest: () -> Unit = {},
) {
    var showPrayer by rememberSaveable { mutableStateOf(false) }
    var sectionId by rememberSaveable { mutableStateOf(SECTIONS.first().id) }
    var sectionHistory by remember { mutableStateOf(listOf<String>()) }
    var hdmiPickerFor by remember { mutableStateOf<String?>(null) }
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
    var note by remember { mutableStateOf<String?>(null) }
    val onNote: (String?) -> Unit = remember { { value: String? -> note = value } }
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
                SettingsChip(label = "رجوع", onAction = goBackInSettings)
                Column {
                    Text(
                        text = "الإعدادات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    SettingsSubtitle(note)
                }
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(0.62f).fillMaxHeight().clipToBounds(),
                    contentPadding = PaddingValues(top = 42.dp, bottom = 12.dp),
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
                    contentPadding = PaddingValues(top = 42.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    if (!accessibility && sectionId != "system") {
                        item {
                            SettingsCard(title = "إمكانية الدخول") {
                                AutoSizeText(
                                    text = HOME_ACCESSIBILITY_EXPLANATION + ". فعّلها من القايمة واختار Espi TV.",
                                    color = Muted,
                                    fontSize = 10.sp
                                )
                                AccessibilityShortcut(enabled = accessibility)
                            }
                        }
                    }
                    item(key = sectionId) {
                        when (sectionId) {
                            "prayer" -> PrayerSection(
                                onOpen = { showPrayer = true },
                                onNote = onNote,
                            )

                            "display" -> DisplaySection(onNote = onNote)
                            "data" -> DataSection(onNote = onNote)
                            "favorites" -> FavoritesSection(onNote = onNote)
                            "alerts" -> AlertsSection(onNote = onNote)
                            "island" -> IslandSection(onOpenTest = onOpenIslandTest, onNote = onNote)
                            "hdmi" -> HdmiSection(onNote = onNote, onPickApp = { hdmiPickerFor = it })
                            "iptv" -> IptvSection(onOpen = onOpenIptv, onNote = onNote)
                            "media" -> MediaSection(onNote = onNote)
                            "update" -> UpdateSection(onNote = onNote)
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

            hdmiPickerFor?.let { input ->
                HdmiAppPickerOverlay(
                    input = input,
                    onClose = { hdmiPickerFor = null },
                    onPicked = { label ->
                        onNote("HDMI $input بقى يفتح: " + label)
                        hdmiPickerFor = null
                    },
                )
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
    SettingsSection("island", "الجزيرة الديناميكية", "فوق كل التطبيقات فوق HDMI 1 و 2 + تجربة 45 ثانية"),
    SettingsSection("hdmi", "HDMI 1 و2", "اختار التطبيق اللي يفتح مع كل مدخل + إعدادات النظام"),
    SettingsSection("system", "فحص النظام وعن التطبيق", "تشخيص كامل ومعلومات التطبيق"),
)

@Composable
private fun SettingsSubtitle(note: String?) {
    AutoSizeText(
        text = note ?: "كل الإعدادات بتتحفظ على الجهاز وبتتطبق على طول — " + SaqoulaSettings.state.city.name,
        color = Muted,
        fontSize = 10.sp
    )
}

@Composable
private fun SectionRow(section: SettingsSection, selected: Boolean, onSelect: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.22f)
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
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) scope.launch { runCatching { bringIntoView.bringIntoView() } }
            }
            .clickable { onSelect() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = 6.dp),
    ) {
        AutoSizeText(
            text = if (selected) "✓ " + section.title else section.title,
            color = if (selected) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold
        )
        AutoSizeText(
            text = section.hint,
            color = Muted,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SettingsChip(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = modifier
            .bringIntoViewRequester(bringIntoView)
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
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) scope.launch { runCatching { bringIntoView.bringIntoView() } }
            }
            .clickable { onAction() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        AutoSizeText(
            text = if (selected) "✓ " + label else label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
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
    var soundLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(state) {
        val snapshot = state
        soundLabels = withContext(Dispatchers.IO) {
            PrayerSettings.PRAYERS.associateWith { name ->
                PrayerSounds.labelOf(context, snapshot.rule(name).soundId)
            }
        }
    }
    SettingsCard(title = "إعدادات الصلوات والأذان") {
        AutoSizeText(
            text = "لكل صلاة لوحدها: تنبيه قبل، وقت الصلاة، الإقامة بعدّاد، وصوت الأذان — والكل بجدولة دقيقة على الجهاز.",
            color = Muted,
            fontSize = 10.sp
        )
        PrayerSettings.PRAYERS.forEach { name ->
            val rule = state.rule(name)
            AutoSizeText(
                text = name + " • تنبيه " +
                    (if (rule.preMinutes > 0) "${rule.preMinutes} د" else "مقفول") +
                    " • أذان " + (if (rule.adhanOn) "شغال" else "مقفول") +
                    " • إقامة " +
                    (if (rule.iqamaOn) "${rule.iqamaMinutes} د" else "مقفولة") +
                    " • " + (soundLabels[name] ?: "…"),
                color = if (rule.adhanOn) SoftWhite else Muted,
                fontSize = 10.sp
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(label = "افتح إعدادات الصلوات", onAction = onOpen)
            SettingsChip(
                label = if (state.rules.values.any { it.repeatFajr }) "تكرار الفجر شغال" else "تكرار الفجر مقفول",
                selected = state.rules["الفجر"]?.repeatFajr == true,
                onAction = {
                    PrayerSettings.applyToAll(context) { it }
                    onNote("ظبط تكرار الفجر من شاشة إعدادات الصلوات")
                },
            )
            SettingsChip(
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            PrayerCities.list.forEachIndexed { index, city ->
                CityChip(city = city, selected = index == settings.cityIndex) {
                    SaqoulaSettings.setCity(context, index)
                    onNote("مواقيت الصلاة بقت " + city.name)
                }
            }
        }
    }
}

@Composable
private fun CityChip(city: PrayerCity, selected: Boolean, onSelect: () -> Unit) {
    SettingsChip(label = city.name, selected = selected, onAction = onSelect)
}

// ----------------------------------------------------------------------
// 2) الشاشة والمظهر
// ----------------------------------------------------------------------

@Composable
private fun DisplaySection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    var fontAvailable by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(Unit) {
        fontAvailable = withContext(Dispatchers.IO) {
            SaqoulaFonts.options.associate { it.id to SaqoulaFonts.isAvailable(context, it.id) }
        }
    }

    SettingsCard(title = "حجم الخط") {
        AutoSizeText(
            text = "بيطبق على الرئيسية وصفحات التفاصيل وكل الشاشات على طول.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            listOf("صغير", "عادي", "كبير").forEachIndexed { level, label ->
                SettingsChip(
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "12 ساعة",
                selected = !prefs.clock24,
                onAction = {
                    AppPrefs.setClock24(context, false)
                    onNote("الساعة بقت 12 ساعة")
                },
            )
            SettingsChip(
                label = "24 ساعة",
                selected = prefs.clock24,
                onAction = {
                    AppPrefs.setClock24(context, true)
                    onNote("الساعة بقت 24 ساعة")
                },
            )
            SettingsChip(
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = if (prefs.dimBackground) "شفافية الخلفية: شغالة" else "شفافية الخلفية: مقفولة",
                selected = prefs.dimBackground,
                onAction = {
                    AppPrefs.setDimBackground(context, !prefs.dimBackground)
                    onNote(if (!prefs.dimBackground) "الخلفية بقت شفافة شوية" else "الشفافية اتقفلت")
                },
            )
            SettingsChip(
                label = "الحركة: شغالة",
                selected = settings.motionEnabled,
                onAction = {
                    SaqoulaSettings.setMotionEnabled(context, true)
                    onNote("الحركة شغالة")
                },
            )
            SettingsChip(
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
        AutoSizeText(
            text = "لو فيه شريط أسود حوالين الشاشة كبّر النسبة لحد ما الصورة تملأ التلفزيون. الحالية " +
                ScreenZoom.percent + "%.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(label = "تصغير", onAction = { ScreenZoom.step(context, -ScreenZoom.STEP) })
            listOf(95, 97, 100, 103, 105).forEach { value ->
                SettingsChip(
                    label = value.toString() + "%",
                    selected = ScreenZoom.percent == value,
                    onAction = { ScreenZoom.set(context, value) },
                )
            }
            SettingsChip(label = "تكبير", onAction = { ScreenZoom.step(context, ScreenZoom.STEP) })
        }
        SettingsChip(label = "رجّع 100%", onAction = { ScreenZoom.set(context, 100) })
    }

    SettingsCard(title = "الثيم") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SaqoulaPalettes.all.forEach { palette ->
                SettingsChip(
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SaqoulaFonts.options.forEach { option ->
                val available = fontAvailable[option.id] ?: true
                SettingsChip(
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
            SettingsChip(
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
        AutoSizeText(
            text = "كل قد إيه التطبيق بيجيب نسخة جديدة من المباريات والأخبار والترتيب.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            AppPrefs.REFRESH_OPTIONS.forEach { minutes ->
                SettingsChip(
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
        AutoSizeText(
            text = "وقت المباريات بيسأل المصدر كل شوية عن النتيجة والدقيقة.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "مفتوح",
                selected = prefs.liveEnabled,
                onAction = {
                    AppPrefs.setLiveEnabled(context, true)
                    onNote("التحديث اللحظي شغال")
                },
            )
            SettingsChip(
                label = "مقفول",
                selected = !prefs.liveEnabled,
                onAction = {
                    AppPrefs.setLiveEnabled(context, false)
                    onNote("التحديث اللحظي اتقفل")
                },
            )
            AppPrefs.LIVE_OPTIONS.forEach { seconds ->
                SettingsChip(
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
        AutoSizeText(
            text = cacheSummary ?: "بيتحسب…",
            color = Gold,
            fontSize = SaqoulaType.caption
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "امسح البيانات",
                onAction = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                        cacheTick += 1
                        onNote("اتمسحت بيانات الكاش (" + formatBytes(freed) + ")")
                    }
                },
            )
            SettingsChip(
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
            SettingsChip(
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
            scope.launch {
                val message = withContext(Dispatchers.IO) { SettingsBackup.import(context, uri).message }
                onNote(message)
            }
        }
    }
    SettingsCard(title = "نسخة احتياطية للإعدادات") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "تصدير الإعدادات",
                onAction = {
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) { SettingsBackup.export(context) }
                        backupPath = outcome.path
                        onNote(outcome.message)
                        if (outcome.ok) SettingsBackup.share(context, File(outcome.path))
                    }
                },
            )
            SettingsChip(
                label = "استيراد",
                onAction = {
                    onNote(null)
                    importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
            )
        }
        AutoSizeText(
            text = backupPath?.let { "المسار: $it" } ?: "الملف بيتحفظ في مجلد exports جوه مساحة التطبيق.",
            color = if (backupPath == null) Muted else Gold,
            fontSize = 10.sp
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
        AutoSizeText(
            text = "بيأثر على ترتيب الماتشات ومحتوى الرئيسية. بتضيف فرق من صفحة المباراة، وهنا بتختار فريقك.",
            color = Muted,
            fontSize = 10.sp
        )
        val options = (listOf("ريال مدريد") + teams).distinctBy { FavoritesRepository.normalize(it) }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            options.take(6).forEach { team ->
                SettingsChip(
                    label = team,
                    selected = FavoritesRepository.sameTeam(prefs.favoriteTeam, team),
                    onAction = {
                        AppPrefs.setFavoriteTeam(context, team)
                        onNote("فريقك المفضل بقى $team")
                    },
                )
            }
        }
        AutoSizeText(
            text = "فرقك في المفضلة: " + if (teams.isEmpty()) "مفيش فرق لسه" else teams.joinToString(" • "),
            color = Muted,
            fontSize = 10.sp
        )
    }

    SettingsCard(title = "بطولاتك المفضلة") {
        AutoSizeText(
            text = "اختار البطولات اللي تهمك، والباقي بيتخفي من الترتيب والهدافين.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            AppPrefs.COMPETITIONS.forEach { name ->
                SettingsChip(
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

// ----------------------------------------------------------------------
// 5) الإشعارات والتنبيهات
// ----------------------------------------------------------------------

@Composable
private fun AlertsSection(onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(false) }
    var scheduled by remember { mutableStateOf(0) }
    var exactOk by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }

    // 0.90.37: مفيش حلقة تيك — بنقرا الحالة مرة عند الفتح وكل رجوع للتطبيق (onResume).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick) {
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
        granted = fresh.first
        scheduled = fresh.second
        exactOk = fresh.third
        loaded = true
    }

    SettingsCard(title = "حالة الإشعارات") {
        Text(
            text = when {
                !loaded -> "بنتحقق من حالة الإشعارات…"
                granted -> "الإشعارات شغالة — هنبلغك بالمباريات وبوقت الأذان"
                else -> "الإشعارات مقفولة من النظام"
            },
            color = if (granted) Success else Live,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            if (loaded && !granted) {
                SettingsChip(label = "افتح إعدادات الإشعارات", onAction = { openNotificationSettings(context) })
            }
            if (loaded && !exactOk) {
                SettingsChip(label = "افتح إعدادات المنبّهات", onAction = { openExactAlarmSettings(context) })
            }
            SettingsChip(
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "تشغيل",
                selected = settings.matchAlertsEnabled,
                onAction = {
                    SaqoulaSettings.setMatchAlertsEnabled(context, true)
                    scope.launch {
                        scheduled = withContext(Dispatchers.IO) { MatchAlerts.count(context) }
                    }
                    onNote("تنبيهات المباريات شغالة")
                },
            )
            SettingsChip(
                label = "إيقاف",
                selected = !settings.matchAlertsEnabled,
                onAction = {
                    SaqoulaSettings.setMatchAlertsEnabled(context, false)
                    scope.launch {
                        scheduled = withContext(Dispatchers.IO) {
                            MatchAlerts.clearAll(context)
                            MatchAlerts.count(context)
                        }
                    }
                    onNote("تنبيهات المباريات اتقفلت وكل المجدول اتلغى")
                },
            )
            AppPrefs.LEAD_OPTIONS.forEach { minutes ->
                SettingsChip(
                    label = "قبل $minutes د",
                    selected = prefs.matchLeadMinutes == minutes,
                    onAction = {
                        AppPrefs.setMatchLeadMinutes(context, minutes)
                        onNote("تنبيه المباراة قبل $minutes دقيقة")
                    },
                )
            }
        }
        AutoSizeText(
            text = if (!settings.matchAlertsEnabled) {
                "المفتاح مقفول — مفيش تنبيهات مباريات هتطلع."
            } else {
                "$scheduled تنبيه مجدول. بتظبطها من «🔔 ذكّرني قبل المباراة» في صفحة المباراة."
            },
            color = Muted,
            fontSize = 10.sp
        )
    }

    SettingsCard(title = "إشعارات الأخبار") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "مفتوحة",
                selected = prefs.newsAlerts,
                onAction = {
                    AppPrefs.setNewsAlerts(context, true)
                    onNote("إشعارات الأخبار شغالة")
                },
            )
            SettingsChip(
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
        AutoSizeText(
            text = "المفاتيح التفصيلية لكل صلاة في قسم «الصلوات والأذان».",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            PrayerAlerts.PRAYERS.forEach { name ->
                val enabled = settings.prayerEnabled(name)
                SettingsChip(
                    label = name,
                    selected = enabled,
                    onAction = {
                        SaqoulaSettings.setPrayerEnabled(context, name, !enabled)
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                PrayerAlerts.reschedule(context)
                                PrayerAdhan.schedule(context)
                                if (!enabled) SaqoulaNotifications.cancel(context, PrayerAlerts.notificationId(name))
                            }
                        }
                        onNote(if (enabled) "تنبيه $name اتقفل" else "تنبيه $name شغال")
                    },
                )
            }
        }
    }

    SettingsCard(title = "ملخص الصباح") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "تشغيل",
                selected = settings.morningBriefEnabled,
                onAction = {
                    SaqoulaSettings.setMorningBriefEnabled(context, true)
                    scope.launch {
                        withContext(Dispatchers.IO) { MorningBrief.schedule(context) }
                    }
                    onNote("ملخص الصباح شغال — الساعة ${settings.morningBriefHour}:00")
                },
            )
            SettingsChip(
                label = "إيقاف",
                selected = !settings.morningBriefEnabled,
                onAction = {
                    SaqoulaSettings.setMorningBriefEnabled(context, false)
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            MorningBrief.schedule(context)
                            SaqoulaNotifications.cancel(context, MORNING_BRIEF_ID)
                        }
                    }
                    onNote("ملخص الصباح اتقفل")
                },
            )
            listOf(5, 6, 7, 8, 9, 10, 11).forEach { hour ->
                SettingsChip(
                    label = "$hour ص",
                    selected = settings.morningBriefHour == hour,
                    onAction = {
                        SaqoulaSettings.setMorningBriefHour(context, hour)
                        scope.launch {
                            withContext(Dispatchers.IO) { MorningBrief.schedule(context) }
                        }
                        onNote("ميعاد ملخص الصباح بقى $hour:00")
                    },
                )
            }
        }
        SettingsChip(
            label = "اعرضه دلوقتي",
            onAction = {
                scope.launch {
                    val canPost = withContext(Dispatchers.IO) {
                        MorningBrief.preview(context)
                        SaqoulaNotifications.canPost(context)
                    }
                    onNote(
                        if (canPost) "الإشعار طلع — شوفه في شريط الإشعارات"
                        else "الإشعارات مقفولة من النظام، افتحها من فوق",
                    )
                }
            },
        )
    }
}

// ----------------------------------------------------------------------
// 6) IPTV
// ----------------------------------------------------------------------

@Composable
private fun IptvSection(onOpen: () -> Unit, onNote: (String?) -> Unit) {
    val scope = rememberCoroutineScope()
    SettingsCard(title = "القوايم والحسابات") {
        AutoSizeText(
            text = "شاشة IPTV فيها إضافة الحسابات (Xtream) واستيراد القوايم من ملف، وقنوات كل الحسابات مجمّعة في الجسر.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(label = "افتح إدارة IPTV", onAction = onOpen)
            SettingsChip(
                label = "استيراد من ملف",
                onAction = {
                    onOpen()
                    onNote("من شاشة IPTV: «استيراد قايمة» بيقرا ملف M3U")
                },
            )
        }
    }

    SettingsCard(title = "فهرس القنوات") {
        AutoSizeText(
            text = "الفهرس بيتبني من القوايم وبيتخزن على الجهاز. مسحه بيخلي التطبيق يبنيه تاني من أول وجديد.",
            color = Muted,
            fontSize = 10.sp
        )
        SettingsChip(
            label = "امسح فهرس القنوات",
            onAction = {
                scope.launch {
                    val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                    onNote("اتمسح فهرس القنوات وكاش البيانات (" + formatBytes(freed) + ") — هيتعاد بناه لوحده")
                }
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
    var folderName by remember { mutableStateOf<String?>(null) }
    var count by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        folderName = withContext(Dispatchers.IO) { MediaLibrary.savedName(context) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                val persisted = withContext(Dispatchers.IO) { MediaLibrary.remember(context, uri) }
                folderName = withContext(Dispatchers.IO) { MediaLibrary.savedName(context) }
                onNote(if (persisted) "المجلد اتحفظ" else "المجلد اتحفظ — بس النظام مدّاش إذن دائم")
                count = withContext(Dispatchers.IO) { MediaLibrary.scan(context, uri).size }
            }
        }
    }

    SettingsCard(title = "مجلد الوسائط") {
        AutoSizeText(
            text = folderName?.let { "المجلد الحالي: $it" } ?: "مفيش مجلد مختار — اختار فلاشة أو مجلد من التخزين.",
            color = if (folderName == null) Muted else Gold,
            fontSize = SaqoulaType.caption
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(label = "اختار مجلد", onAction = { picker.launch(null) })
            SettingsChip(
                label = "إعادة الفحص",
                onAction = {
                    scope.launch {
                        val scanned = withContext(Dispatchers.IO) {
                            val folder = MediaLibrary.savedFolder(context)
                            if (folder == null) null else MediaLibrary.scan(context, folder).size
                        }
                        if (scanned == null) {
                            onNote("اختار مجلد الأول")
                        } else {
                            count = scanned
                            onNote("اتفحص المجلد: $scanned ملف")
                        }
                    }
                },
            )
            SettingsChip(
                label = "امسح المجلد",
                onAction = {
                    scope.launch {
                        withContext(Dispatchers.IO) { MediaLibrary.forget(context) }
                        folderName = null
                        count = null
                        onNote("المجلد اتشال")
                    }
                },
            )
        }
        AutoSizeText(
            text = count?.let { "الملفات المتاحة: $it" } ?: "اختار «إعادة الفحص» لمعرفة عدد الملفات.",
            color = Muted,
            fontSize = 10.sp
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
    var canInstall by remember { mutableStateOf<Boolean?>(null) }
    val lastCheck = Updater.lastCheckLabel()

    LaunchedEffect(status) {
        if (status is UpdateStatus.Ready) {
            canInstall = withContext(Dispatchers.IO) { Updater.canInstall(context) }
        }
    }

    SettingsCard(title = "التحديث الذاتي") {
        AutoSizeText(
            text = "النسخة الحالية " + Updater.versionName +
                if (lastCheck.isBlank()) "" else " • آخر فحص $lastCheck",
            color = Gold,
            fontSize = SaqoulaType.caption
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
            is UpdateStatus.Failed -> AutoSizeText(
                text = status.message,
                color = Live,
                fontSize = SaqoulaType.body
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = "فحص التحديث",
                onAction = {
                    installNote = null
                    scope.launch { Updater.check(context) }
                },
            )
            if (status is UpdateStatus.Available) {
                val info = status.info
                SettingsChip(
                    label = "تنزيل",
                    onAction = {
                        installNote = null
                        scope.launch { Updater.download(context, info) }
                    },
                )
            }
            if (status is UpdateStatus.Ready) {
                val file = status.file
                if (canInstall == false) {
                    SettingsChip(label = "اسمح بالتثبيت", onAction = { Updater.openInstallPermission(context) })
                }
                SettingsChip(
                    label = "تثبيت",
                    onAction = {
                        installNote = Updater.install(context, file) ?: "فتحنا المثبّت — كمّل من الشاشة اللي طلعت"
                    },
                )
            }
            SettingsChip(
                label = "سجل التغييرات",
                onAction = {
                    openLink(context, RELEASES_URL)
                    onNote("فتحنا صفحة الإصدارات في المتصفح")
                },
            )
        }
        installNote?.let { message ->
            AutoSizeText(text = message, color = Muted, fontSize = 10.sp)
        }
    }
}


@Composable
private fun IslandSection(onOpenTest: () -> Unit, onNote: (String?) -> Unit) {
    val context = LocalContext.current
    val accessibility = rememberAccessibilityActive()
    val overlayAllowed = HomeLauncher.overlayAllowed
    val attached = IslandOverlay.attached
    var testing by remember { mutableStateOf(IslandTestAlert.active()) }
    var remaining by remember { mutableStateOf(IslandTestAlert.remainingMs()) }
    LaunchedEffect(Unit) { HomeLauncher.refresh(context) }
    LaunchedEffect(testing) {
        while (testing) {
            remaining = IslandTestAlert.remainingMs()
            if (remaining <= 0L) testing = false else delay(500L)
        }
    }
    SettingsCard(title = "الجزيرة فوق كل التطبيقات") {
        AutoSizeText(
            text = "بتظهر أعلى الشاشة فوق HDMI 1 و HDMI 2 وفي كل التطبيقات — نفس مكان وارتفاع الجزيرة في الرئيسية ومن غير تكرار.",
            color = Muted,
            fontSize = 10.sp
        )
        Text(
            text = when {
                accessibility -> "✓ شغالة عن طريق إمكانية الدخول (بدون إذن إضافي)"
                overlayAllowed -> "✓ شغالة بصلاحية الرسم فوق التطبيقات"
                else -> "مش شغالة — محتاجة صلاحية الرسم فوق التطبيقات أو إمكانية الدخول"
            },
            color = if (accessibility || overlayAllowed) Success else Live,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            if (!accessibility && !overlayAllowed) {
                SettingsChip(
                    label = "فعّل الرسم فوق التطبيقات",
                    onAction = { HomeLauncher.requestOverlay(context) },
                )
            }
            if (!accessibility) {
                SettingsChip(
                    label = "تفعيل إمكانية الدخول",
                    onAction = { HomeLauncher.requestAccessibility(context) },
                )
            }
            SettingsChip(
                label = if (attached) "العزل شغال دلوقتي" else "تحديث حالة العزل",
                selected = attached,
                onAction = { IslandOverlay.sync(context) },
            )
        }
    }
    SettingsCard(title = "تجربة الجزيرة") {
        AutoSizeText(
            text = "زرار تجربة بيطلّع هدف وهمي لمباراة مفضلة 45 ثانية: صورة اللاعب والاسيست والدقيقة الحمراء — وبعدها ترجع الحالة الطبيعية لوحدها.",
            color = Muted,
            fontSize = 10.sp
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            SettingsChip(
                label = if (testing) "التجربة شغالة — باقي ${remaining / 1000L} ث" else "تجربة الجزيرة",
                selected = testing,
                onAction = {
                    IslandTestAlert.start()
                    testing = true
                    remaining = IslandTestAlert.remainingMs()
                    IslandOverlay.sync(context)
                    onNote("تجربة الجزيرة شغالة 45 ثانية — شوف أعلى الشاشة")
                },
            )
            SettingsChip(label = "شاشة تجربة الجزيرة", onAction = onOpenTest)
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
        AutoSizeText(
            text = "خلّي Espi TV لانشر التلفزيون: الشاشة الرئيسية، الرسم فوق التطبيقات، وخدمة الدخول.",
            color = Muted,
            fontSize = 10.sp
        )
        AccessibilityShortcut(enabled = accessibility)
        SettingsChip(label = "فعّل الشاشة الرئيسية", onAction = onOpenHomeSetup)
    }

    HomeAliasCard()

    SettingsCard(title = "فحص النظام") {
        AutoSizeText(
            text = "بيفحص النت وروابط البيانات والتخزين والمشغل وقوائم IPTV والتنبيهات والتحديث، وبعدها بيعرض سجل الأخطاء.",
            color = Muted,
            fontSize = 10.sp
        )
        SettingsChip(label = "افتح فحص النظام", onAction = onOpenDiagnostics)
    }

    SettingsCard(title = "عن التطبيق") {
        Text(
            text = "Espi TV • النسخة " + Updater.versionName,
            color = Gold,
            fontSize = SaqoulaType.caption,
        )
        AutoSizeText(
            text = "تطبيق لمتابعة ريال مدريد ومباريات اليوم على تلفزيون أندرويد، بالعربي بالكامل.",
            color = Muted,
            fontSize = 10.sp
        )
        SettingsChip(label = "افتح صفحة عن التطبيق", onAction = onOpenAbout)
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
        AutoSizeText(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold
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
