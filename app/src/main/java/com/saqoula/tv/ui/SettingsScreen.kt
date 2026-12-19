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
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.Alarms
import com.saqoula.tv.alerts.AlertStore
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.MorningBrief
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.data.AppPrefs
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.HdmiAppsStore
import com.saqoula.tv.data.IslandSettings
import com.saqoula.tv.data.IslandTestAlert
import com.saqoula.tv.data.MediaLibrary
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScreenZoom
import com.saqoula.tv.data.SettingsBackup
import com.saqoula.tv.diagnostics.PerfWatchdog
import com.saqoula.tv.image.ImageCache
import com.saqoula.tv.image.ImageDiskCache
import com.saqoula.tv.island.IslandOverlay
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaFonts
import com.saqoula.tv.ui.theme.SaqoulaLook
import com.saqoula.tv.ui.theme.SaqoulaPalettes
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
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
 * 0.90.44 — إعادة بناء «الإعدادات» من الصفر بشكل خفيف جدًا.
 *
 * سبب الإعادة: الشاشة القديمة كانت بتبني 10 أقسام + FlowRow + AutoSizeText
 * (قياس نص ديناميكي لكل عنوان) وتقرا SharedPreferences/الملفات في الـcomposition،
 * فمجرد الدخول كان بيجمّد التطبيق على جهاز 1GB.
 *
 * القواعد الجديدة (كلها إلزامية هنا):
 *  - مفيش AutoSizeText ولا FlowRow خالص — Text ثابت + LazyColumn بسيط.
 *  - أول شاشة فيها 5 صفوف بس: الصلاة · الشاشة الرئيسية · التنبيهات · التحديث · عن التطبيق.
 *  - أي قسم تقيل (تفاصيل الصلاة، المظهر والمفضلة والوسائط والجزيرة، التنبيهات،
 *    البيانات والنسخ الاحتياطي) بقى شاشة فرعية تفتح بالضغط.
 *  - مفيش أي شغل IO في الـcomposition — كله LaunchedEffect(Unit) على Dispatchers.IO
 *    وبيتخزن في State مرة واحدة.
 *  - مفيش ticker/loop ولا LaunchedEffect بمفتاح بيتغير كل recomposition.
 *  - أول عنصر بياخد الفوكس فورًا بـFocusRequester مرة واحدة، والفوكس واضح (إطار ذهبي).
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
    var destination by rememberSaveable { mutableStateOf("main") }
    var note by remember { mutableStateOf<String?>(null) }
    var hdmiPickerFor by remember { mutableStateOf<String?>(null) }
    val onNote: (String?) -> Unit = remember { { value: String? -> note = value } }

    LaunchedEffect(destination) {
        val label = when (destination) {
            "main" -> "الإعدادات"
            "prayer" -> "الإعدادات › الصلاة"
            "prayer_settings" -> "الإعدادات › إعدادات الصلوات"
            "home" -> "الإعدادات › الشاشة الرئيسية"
            "hdmi" -> "الإعدادات › HDMI"
            "island" -> "الإعدادات › الجزيرة الديناميكية"
            "alerts" -> "الإعدادات › التنبيهات"
            "update" -> "الإعدادات › التحديث"
            else -> "الإعدادات › عن التطبيق"
        }
        PerfWatchdog.setScreen(label)
    }

    BackHandler {
        when (destination) {
            "main" -> onBack()
            "prayer_settings" -> destination = "prayer"
            "island" -> destination = "home"
            "hdmi" -> destination = "home"
            else -> destination = "main"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    when (destination) {
        "prayer" -> PrayerSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "main" },
            onOpenPrayerSettings = { destination = "prayer_settings" },
        )
        "prayer_settings" -> PrayerSettingsScreen(onBack = { destination = "prayer" })
        "home" -> HomeSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "main" },
            onOpenIptv = onOpenIptv,
            onOpenHomeSetup = onOpenHomeSetup,
            onOpenIslandSettings = { destination = "island" },
            onOpenHdmi = { destination = "hdmi" },
        )
        "island" -> IslandSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "home" },
            onOpenIslandTest = onOpenIslandTest,
        )
        "hdmi" -> HdmiSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "home" },
            onPickApp = { input -> hdmiPickerFor = input },
        )
        "alerts" -> AlertsSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "main" },
        )
        "update" -> UpdateSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "main" },
        )
        "about" -> AboutSubScreen(
            note = note,
            onNote = onNote,
            onBack = { destination = "main" },
            onOpenDiagnostics = onOpenDiagnostics,
            onOpenAbout = onOpenAbout,
            onOpenHomeSetup = onOpenHomeSetup,
            onOpenIslandTest = onOpenIslandTest,
        )
        else -> SettingsMain(
            onBack = onBack,
            onOpen = { key ->
                note = null
                destination = key
            },
        )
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

// ----------------------------------------------------------------------
// الشاشة الرئيسية: 5 أقسام بس
// ----------------------------------------------------------------------

private data class MainSection(val id: String, val title: String, val hint: String)

private val MAIN_SECTIONS = listOf(
    MainSection("prayer", "الصلاة", "إعدادات الصلوات والأذان ومواقيت بني مزار"),
    MainSection("home", "الشاشة الرئيسية", "المظهر، المفضلة، IPTV، الوسائط، والجزيرة"),
    MainSection("alerts", "التنبيهات", "الإشعارات، المباريات، الأخبار، وملخص الصباح"),
    MainSection("update", "التحديث", "النسخة، التحديث الذاتي، البيانات والنسخ الاحتياطي"),
    MainSection("about", "عن التطبيق", "فحص النظام، الشاشة الرئيسية، ومعلومات التطبيق"),
)

@Composable
private fun SettingsMain(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
            SubHeader(title = "الإعدادات", note = null, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                itemsIndexed(MAIN_SECTIONS, key = { _, item -> item.id }) { index, section ->
                    SectionNavRow(
                        title = section.title,
                        hint = section.hint,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = { onOpen(section.id) },
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// عناصر بسيطة مشتركة (Text ثابت، بدون AutoSizeText/FlowRow)
// ----------------------------------------------------------------------

@Composable
private fun rememberInitialFocus(): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { requester.requestFocus() }
        delay(160)
        runCatching { requester.requestFocus() }
    }
    return requester
}

@Composable
private fun SubHeader(title: String, note: String?, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        SettingsButton(label = "رجوع", onAction = onBack)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettingsButton(
    label: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = modifier
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.22f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(
                width = if (focused || selected) 2.dp else 1.dp,
                color = when {
                    focused -> SoftWhite
                    selected -> Gold
                    else -> Line
                },
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onAction() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionNavRow(
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (focused) CardNavyHigh else CardNavy,
                shape = shape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (focused) Gold else SoftWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = hint,
                color = Muted,
                fontSize = 11.sp,
                maxLines = 2,
            )
        }
        Text(
            text = "‹",
            color = if (focused) Gold else Muted,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun SimpleRow(
    title: String,
    value: String? = null,
    hint: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val clickableModifier = if (onClick != null) {
        Modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (focused) CardNavyHigh else CardNavy,
                shape = shape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Gold else Line,
                shape = shape,
            )
            .then(clickableModifier)
            .padding(horizontal = SaqoulaSpace.S12, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (focused) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 2,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                color = if (focused) Gold else Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun ToggleRow(
    title: String,
    hint: String? = null,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SimpleRow(
        title = title,
        hint = hint,
        onClick = onToggle,
        modifier = modifier,
        trailing = { SimpleSwitch(checked) },
    )
}

@Composable
private fun SimpleSwitch(checked: Boolean) {
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .width(44.dp)
            .height(24.dp)
            .background(if (checked) Gold else Line, shape)
            .border(1.dp, if (checked) Gold else Muted, shape)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(18.dp)
                .background(if (checked) Color(0xFF0E1626) else SoftWhite, shape),
        )
    }
}

@Composable
private fun SelectRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SimpleRow(
        title = label,
        value = if (selected) "✓" else null,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text = text,
        color = Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
    )
}

// ----------------------------------------------------------------------
// 1) الصلاة — القسم الوحيد للمدينة: بني مزار
// ----------------------------------------------------------------------

@Composable
private fun PrayerSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenPrayerSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = PrayerSettings.state
    var soundLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    LaunchedEffect(Unit) {
        val snapshot = PrayerSettings.state
        soundLabels = withContext(Dispatchers.IO) {
            PrayerSettings.PRAYERS.associateWith { name ->
                PrayerSounds.labelOf(context, snapshot.rule(name).soundId)
            }
        }
    }

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الصلاة", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "prayer_open") {
                    SectionNavRow(
                        title = "إعدادات الصلوات والأذان",
                        hint = "تنبيه قبل، أذان، إقامة، وصوت لكل صلاة",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onOpenPrayerSettings,
                    )
                }
                item(key = "prayer_city") {
                    SimpleRow(
                        title = "مدينة المواقيت",
                        value = SaqoulaSettings.state.city.name,
                        hint = "مدينة واحدة ثابتة — بني مزار",
                    )
                }
                item(key = "prayer_reschedule") {
                    SimpleRow(
                        title = "إعادة جدولة منبهات الصلوات",
                        hint = "يعيد جدولة التنبيه والأذان والإقامة على الجهاز",
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { PrayerAdhan.start(context) }
                                onNote("كل منبهات الصلوات اتعادت جدولتها")
                            }
                        },
                    )
                }
                item(key = "prayer_summary_header") { GroupLabel("ملخص الصلوات الخمس") }
                items(PrayerSettings.PRAYERS, key = { name -> "prayer_$name" }) { name ->
                    val rule = state.rule(name)
                    SimpleRow(
                        title = name,
                        value = (if (rule.adhanOn) "أذان شغال" else "أذان مقفول"),
                        hint = "تنبيه " + (if (rule.preMinutes > 0) "${rule.preMinutes} د" else "مقفول") +
                            " • إقامة " + (if (rule.iqamaOn) "${rule.iqamaMinutes} د" else "مقفولة") +
                            " • " + (soundLabels[name] ?: "…"),
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 2) الشاشة الرئيسية — المظهر، المفضلة، IPTV، الوسائط، الجزيرة
// ----------------------------------------------------------------------

@Composable
private fun HomeSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenIptv: () -> Unit,
    onOpenHomeSetup: () -> Unit,
    onOpenIslandSettings: () -> Unit,
    onOpenHdmi: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    var fontAvailable by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var folderName by remember { mutableStateOf<String?>(null) }
    var mediaCount by remember { mutableStateOf<Int?>(null) }
    var draftName by remember { mutableStateOf(settings.userName) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            val fonts = SaqoulaFonts.options.associate { it.id to SaqoulaFonts.isAvailable(context, it.id) }
            val folder = MediaLibrary.savedName(context)
            HomeLauncher.updateAccessibilityActive(HomeLauncher.accessibilityEnabled(context))
            runCatching { HomeLauncher.refresh(context) }
            fonts to folder
        }
        fontAvailable = loaded.first
        folderName = loaded.second
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    val persisted = MediaLibrary.remember(context, uri)
                    val name = MediaLibrary.savedName(context)
                    val count = MediaLibrary.scan(context, uri).size
                    Triple(persisted, name, count)
                }
                folderName = result.second
                mediaCount = result.third
                onNote(if (result.first) "المجلد اتحفظ" else "المجلد اتحفظ — بس النظام مدّاش إذن دائم")
            }
        }
    }

    val allFonts = SaqoulaFonts.options
    val teams = FavoritesRepository.teams
    val teamOptions = (listOf("ريال مدريد") + teams).distinctBy { FavoritesRepository.normalize(it) }.take(6)

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الشاشة الرئيسية", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "display_font_header") { GroupLabel("حجم الخط") }
                item(key = "display_font") {
                    Column(verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4)) {
                        listOf("صغير", "عادي", "كبير").forEachIndexed { level, label ->
                            SelectRow(
                                label = label,
                                selected = prefs.fontLevel == level,
                                modifier = if (level == 0) Modifier.focusRequester(firstFocus) else Modifier,
                                onClick = {
                                    AppPrefs.setFontLevel(context, level)
                                    onNote("حجم الخط بقى $label")
                                },
                            )
                        }
                    }
                }

                item(key = "clock_header") { GroupLabel("الساعة والتاريخ") }
                item(key = "clock_12") {
                    SelectRow(
                        label = "12 ساعة",
                        selected = !prefs.clock24,
                        onClick = {
                            AppPrefs.setClock24(context, false)
                            onNote("الساعة بقت 12 ساعة")
                        },
                    )
                }
                item(key = "clock_24") {
                    SelectRow(
                        label = "24 ساعة",
                        selected = prefs.clock24,
                        onClick = {
                            AppPrefs.setClock24(context, true)
                            onNote("الساعة بقت 24 ساعة")
                        },
                    )
                }
                item(key = "clock_seconds") {
                    ToggleRow(
                        title = "الثواني في الساعة",
                        checked = prefs.showSeconds,
                        onToggle = {
                            AppPrefs.setShowSeconds(context, !prefs.showSeconds)
                            onNote(if (!prefs.showSeconds) "الثواني بتظهر في الساعة" else "الثواني اتخفت")
                        },
                    )
                }

                item(key = "look_header") { GroupLabel("الخلفية والحركة") }
                item(key = "look_dim") {
                    ToggleRow(
                        title = "شفافية الخلفية",
                        checked = prefs.dimBackground,
                        onToggle = {
                            AppPrefs.setDimBackground(context, !prefs.dimBackground)
                            onNote(if (!prefs.dimBackground) "الخلفية بقت شفافة شوية" else "الشفافية اتقفلت")
                        },
                    )
                }
                item(key = "look_motion") {
                    ToggleRow(
                        title = "الحركة والأنيميشن",
                        checked = settings.motionEnabled,
                        onToggle = {
                            SaqoulaSettings.setMotionEnabled(context, !settings.motionEnabled)
                            onNote(if (!settings.motionEnabled) "الحركة شغالة" else "الحركة اتقفلت")
                        },
                    )
                }

                item(key = "zoom_header") { GroupLabel("ضبط الحواف — ${ScreenZoom.percent}%") }
                item(key = "zoom_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        SettingsButton(
                            label = "تصغير",
                            modifier = Modifier.weight(1f),
                            onAction = { ScreenZoom.step(context, -ScreenZoom.STEP) },
                        )
                        Text(
                            text = "${ScreenZoom.percent}%",
                            color = Gold,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        SettingsButton(
                            label = "تكبير",
                            modifier = Modifier.weight(1f),
                            onAction = { ScreenZoom.step(context, ScreenZoom.STEP) },
                        )
                    }
                }
                item(key = "zoom_reset") {
                    SettingsButton(
                        label = "رجّع 100%",
                        modifier = Modifier.fillMaxWidth(),
                        onAction = { ScreenZoom.set(context, 100) },
                    )
                }

                item(key = "theme_header") { GroupLabel("الثيم") }
                items(SaqoulaPalettes.all, key = { palette -> "theme_${palette.id}" }) { palette ->
                    SelectRow(
                        label = palette.label,
                        selected = SaqoulaLook.themeId == palette.id,
                        onClick = {
                            SaqoulaLook.setTheme(context, palette.id)
                            onNote("الثيم بقى " + palette.label)
                        },
                    )
                }

                item(key = "font_header") { GroupLabel("الخط") }
                items(allFonts, key = { option -> "font_${option.id}" }) { option ->
                    val available = fontAvailable[option.id] ?: true
                    SelectRow(
                        label = if (available) option.label else option.label + " (مش متاح)",
                        selected = SaqoulaLook.fontId == option.id,
                        onClick = {
                            if (available) {
                                SaqoulaLook.setFont(context, option.id)
                                onNote("الخط بقى " + option.label)
                            } else {
                                onNote("خط " + option.label + " مش موجود في النسخة دي")
                            }
                        },
                    )
                }

                item(key = "name_header") { GroupLabel("الاسم في الهيدر") }
                item(key = "name_row") {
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
                                .padding(horizontal = SaqoulaSpace.S12, vertical = 7.dp),
                        ) {
                            if (draftName.isBlank()) {
                                Text(text = "اكتب الاسم اللي يظهر", color = Muted, fontSize = 13.sp, maxLines = 1)
                            }
                            BasicTextField(
                                value = draftName,
                                onValueChange = { draftName = it },
                                singleLine = true,
                                textStyle = TextStyle(color = SoftWhite, fontSize = 13.sp),
                                cursorBrush = SolidColor(Gold),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        SettingsButton(
                            label = "حفظ",
                            onAction = {
                                SaqoulaSettings.setUserName(context, draftName)
                                draftName = SaqoulaSettings.state.userName
                                onNote("الاسم اتحفظ: " + SaqoulaSettings.state.userName)
                            },
                        )
                    }
                }

                item(key = "fav_team_header") { GroupLabel("فريقك المفضل") }
                items(teamOptions, key = { team -> "team_$team" }) { team ->
                    SelectRow(
                        label = team,
                        selected = FavoritesRepository.sameTeam(prefs.favoriteTeam, team),
                        onClick = {
                            AppPrefs.setFavoriteTeam(context, team)
                            onNote("فريقك المفضل بقى $team")
                        },
                    )
                }
                item(key = "fav_team_list") {
                    SimpleRow(
                        title = "فرقك في المفضلة",
                        hint = if (teams.isEmpty()) "مفيش فرق لسه — ضيف من صفحة المباراة" else teams.joinToString(" • "),
                    )
                }

                item(key = "fav_comps_header") { GroupLabel("بطولاتك المفضلة") }
                items(AppPrefs.COMPETITIONS, key = { name -> "comp_$name" }) { name ->
                    SelectRow(
                        label = name,
                        selected = prefs.favoriteCompetitions.any { it == name },
                        onClick = {
                            AppPrefs.toggleCompetition(context, name)
                            onNote("بطولاتك المفضلة اتحدثت")
                        },
                    )
                }

                item(key = "iptv_header") { GroupLabel("IPTV") }
                item(key = "iptv_open") {
                    SectionNavRow(
                        title = "إدارة IPTV",
                        hint = "القوايم والحسابات واستيراد M3U",
                        onClick = onOpenIptv,
                    )
                }
                item(key = "iptv_clear") {
                    SimpleRow(
                        title = "امسح فهرس القنوات",
                        hint = "هيتعاد بناؤه تلقائيًا من القوايم",
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                                onNote("اتمسح فهرس القنوات وكاش البيانات (" + formatBytes(freed) + ")")
                            }
                        },
                    )
                }

                item(key = "media_header") { GroupLabel("الوسائط") }
                item(key = "media_folder") {
                    SimpleRow(
                        title = "مجلد الوسائط",
                        value = if (folderName == null) "مفيش مجلد" else folderName,
                        hint = mediaCount?.let { "الملفات المتاحة: $it" } ?: "اختار فلاشة أو مجلد من التخزين",
                        onClick = { picker.launch(null) },
                    )
                }
                item(key = "media_rescan") {
                    SimpleRow(
                        title = "إعادة فحص المجلد",
                        onClick = {
                            scope.launch {
                                val scanned = withContext(Dispatchers.IO) {
                                    val folder = MediaLibrary.savedFolder(context)
                                    if (folder == null) null else MediaLibrary.scan(context, folder).size
                                }
                                if (scanned == null) {
                                    onNote("اختار مجلد الأول")
                                } else {
                                    mediaCount = scanned
                                    onNote("اتفحص المجلد: $scanned ملف")
                                }
                            }
                        },
                    )
                }
                item(key = "media_clear") {
                    SimpleRow(
                        title = "امسح المجلد",
                        onClick = {
                            scope.launch {
                                withContext(Dispatchers.IO) { MediaLibrary.forget(context) }
                                folderName = null
                                mediaCount = null
                                onNote("المجلد اتشال")
                            }
                        },
                    )
                }

                item(key = "island_header") { GroupLabel("الجزيرة الديناميكية") }
                item(key = "island_settings") {
                    SectionNavRow(
                        title = "إعدادات الجزيرة الديناميكية",
                        hint = "مدة الظهور " + IslandSettings.state.seconds + " ثواني · الحجم · شكل البيل",
                        onClick = onOpenIslandSettings,
                    )
                }
                item(key = "island_status") {
                    val accessibility = HomeLauncher.accessibilityActive
                    val overlayAllowed = HomeLauncher.overlayAllowed
                    SimpleRow(
                        title = "الظهور فوق التطبيقات و HDMI 1 و 2",
                        value = when {
                            accessibility -> "شغالة ✓"
                            overlayAllowed -> "شغالة ✓"
                            else -> "محتاجة صلاحية"
                        },
                    )
                }

                item(key = "hdmi_entry") {
                    SectionNavRow(
                        title = "HDMI 1 و2",
                        hint = "اختار التطبيق اللي يفتح مع كل مدخل والتجربة",
                        onClick = onOpenHdmi,
                    )
                }

                item(key = "home_setup") {
                    SectionNavRow(
                        title = "إعدادات الشاشة الرئيسية",
                        hint = "Espi TV لانشر التلفزيون والرجوع للنظام",
                        onClick = onOpenHomeSetup,
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 2أ) الجزيرة الديناميكية — المدة (3–5 ثواني) والحجم وشفافية الخلفية
// ----------------------------------------------------------------------

@Composable
private fun IslandSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenIslandTest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = IslandSettings.state
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الجزيرة الديناميكية", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "island_duration_header") { GroupLabel("مدة الظهور") }
                item(key = "island_duration_hint") {
                    SimpleRow(
                        title = "مدة الجزيرة",
                        value = prefs.seconds.toString() + " ثواني",
                        hint = "نفس المدة للتنبيه العادي وهدف المباراة اللايف — من 3 لـ5 ثواني",
                    )
                }
                items(IslandSettings.SECONDS_OPTIONS, key = { seconds -> "island_sec_" + seconds }) { seconds ->
                    SelectRow(
                        label = seconds.toString() + " ثواني",
                        selected = prefs.seconds == seconds,
                        modifier = if (seconds == IslandSettings.SECONDS_OPTIONS.first()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        onClick = {
                            IslandSettings.setSeconds(context, seconds)
                            onNote("مدة الجزيرة بقت " + seconds + " ثواني")
                        },
                    )
                }

                item(key = "island_size_header") { GroupLabel("الحجم") }
                items(IslandSettings.SIZE_OPTIONS, key = { option -> "island_size_" + option.first }) { option ->
                    SelectRow(
                        label = option.second,
                        selected = prefs.size == option.first,
                        onClick = {
                            IslandSettings.setSize(context, option.first)
                            onNote("حجم الجزيرة بقى " + option.second)
                        },
                    )
                }

                item(key = "island_bg_header") { GroupLabel("شفافية الخلفية") }
                items(IslandSettings.BACKGROUND_OPTIONS, key = { option -> "island_bg_" + option.first }) { option ->
                    SelectRow(
                        label = option.second,
                        selected = prefs.background == option.first,
                        onClick = {
                            IslandSettings.setBackground(context, option.first)
                            onNote("خلفية الجزيرة بقت " + option.second)
                        },
                    )
                }

                item(key = "island_look_hint") {
                    SimpleRow(
                        title = "شكل الجزيرة",
                        hint = "بيل بحواف دايرة كاملة، خلفية داكنة شفافة، حد ذهبي رفيع، صور اللاعبين دائرية، والدقيقة بالأحمر",
                    )
                }

                item(key = "island_test_header") { GroupLabel("تجربة") }
                item(key = "island_test") {
                    SimpleRow(
                        title = "تجربة الجزيرة 45 ثانية",
                        hint = "هدف وهمي لمباراة مفضلة لمدة 45 ثانية",
                        onClick = {
                            IslandTestAlert.start()
                            scope.launch { runCatching { IslandOverlay.sync(context) } }
                            onNote("تجربة الجزيرة شغالة 45 ثانية — شوف أعلى الشاشة")
                        },
                    )
                }
                item(key = "island_screen") {
                    SectionNavRow(
                        title = "شاشة تجربة الجزيرة",
                        hint = "تفاصيل وتشغيل التجربة",
                        onClick = onOpenIslandTest,
                    )
                }
                item(key = "island_overlay") {
                    SimpleRow(
                        title = "فعّل الرسم فوق التطبيقات",
                        onClick = { HomeLauncher.requestOverlay(context) },
                    )
                }
                item(key = "island_accessibility") {
                    SimpleRow(
                        title = "تفعيل إمكانية الدخول",
                        onClick = { HomeLauncher.requestAccessibility(context) },
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 2ب) HDMI 1 و2 — صفوف بسيطة بدون AutoSizeText/FlowRow
// ----------------------------------------------------------------------

@Composable
private fun HdmiSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onPickApp: (String) -> Unit,
) {
    val context = LocalContext.current
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val chosen1 = HdmiAppsStore.hdmi1
    val chosen2 = HdmiAppsStore.hdmi2
    var labels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { HdmiAppsStore.load(context) } }
    }
    LaunchedEffect(chosen1, chosen2) {
        labels = withContext(Dispatchers.IO) {
            val map = LinkedHashMap<String, String>()
            if (chosen1.isNotBlank()) runCatching { HdmiAppsStore.labelOf(context, chosen1) }.getOrNull()?.let { map[chosen1] = it }
            if (chosen2.isNotBlank()) runCatching { HdmiAppsStore.labelOf(context, chosen2) }.getOrNull()?.let { map[chosen2] = it }
            map
        }
    }

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "HDMI 1 و2", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "hdmi_intro") {
                    SimpleRow(
                        title = "اختيار تطبيق كل مدخل",
                        hint = "لو مفيش اختيار أو التطبيق مش متاح، بيرجع لشاشة مدخلات التلفاز",
                    )
                }
                listOf("1" to chosen1, "2" to chosen2).forEachIndexed { index, pair ->
                    val input = pair.first
                    val chosen = pair.second
                    val label = labels[chosen]
                    item(key = "hdmi_${input}_header") { GroupLabel("HDMI $input") }
                    item(key = "hdmi_${input}_choose") {
                        SimpleRow(
                            title = "اختر التطبيق",
                            value = if (chosen.isBlank()) "النظام" else (label ?: chosen),
                            hint = if (chosen.isBlank()) "إعدادات النظام الافتراضية (شاشة مدخلات التلفاز)"
                            else "يفتح تطبيق: " + (label ?: chosen),
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                            onClick = { onPickApp(input) },
                        )
                    }
                    item(key = "hdmi_${input}_default") {
                        SimpleRow(
                            title = "إعدادات النظام الافتراضية",
                            value = if (chosen.isBlank()) "✓" else null,
                            onClick = {
                                HdmiAppsStore.clear(context, input)
                                onNote("HDMI $input رجع لإعدادات النظام الافتراضية")
                            },
                        )
                    }
                    item(key = "hdmi_${input}_try") {
                        SimpleRow(
                            title = "جرّب HDMI $input",
                            onClick = {
                                onNote(
                                    if (chosen.isBlank()) "بنجرب شاشة مدخلات التلفاز لـHDMI $input"
                                    else "بنجرب فتح " + (label ?: chosen),
                                )
                                openHdmiInput(context, input)
                            },
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 3) التنبيهات
// ----------------------------------------------------------------------

@Composable
private fun AlertsSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    var granted by remember { mutableStateOf(false) }
    var scheduled by remember { mutableStateOf(0) }
    var exactOk by remember { mutableStateOf(true) }
    var loaded by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshKey) {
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

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "التنبيهات", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "alerts_header") { GroupLabel("حالة الإشعارات") }
                item(key = "alerts_status") {
                    SimpleRow(
                        title = "الإشعارات",
                        value = when {
                            !loaded -> "بنتحقق…"
                            granted -> "شغالة ✓"
                            else -> "مقفولة"
                        },
                        hint = if (granted) "هنبلغك بالمباريات وبوقت الأذان" else "افتح الإشعارات من إعدادات النظام",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = { refreshKey += 1 },
                    )
                }
                if (loaded && !granted) {
                    item(key = "alerts_open_notifications") {
                        SimpleRow(
                            title = "افتح إعدادات الإشعارات",
                            onClick = { openNotificationSettings(context) },
                        )
                    }
                }
                if (loaded && !exactOk) {
                    item(key = "alerts_open_exact") {
                        SimpleRow(
                            title = "افتح إعدادات المنبّهات الدقيقة",
                            onClick = { openExactAlarmSettings(context) },
                        )
                    }
                }
                item(key = "alerts_sound") {
                    ToggleRow(
                        title = "صوت التنبيه",
                        checked = prefs.alertSound,
                        onToggle = {
                            AppPrefs.setAlertSound(context, !prefs.alertSound)
                            onNote(if (!prefs.alertSound) "التنبيهات بصوت" else "التنبيهات صامتة")
                        },
                    )
                }

                item(key = "match_header") { GroupLabel("تنبيهات المباريات") }
                item(key = "match_toggle") {
                    ToggleRow(
                        title = "تنبيهات المباريات",
                        hint = if (!settings.matchAlertsEnabled) "مفيش تنبيهات مباريات هتطلع" else "$scheduled تنبيه مجدول",
                        checked = settings.matchAlertsEnabled,
                        onToggle = {
                            val enable = !settings.matchAlertsEnabled
                            SaqoulaSettings.setMatchAlertsEnabled(context, enable)
                            scope.launch {
                                scheduled = withContext(Dispatchers.IO) {
                                    if (!enable) MatchAlerts.clearAll(context)
                                    MatchAlerts.count(context)
                                }
                            }
                            onNote(if (enable) "تنبيهات المباريات شغالة" else "تنبيهات المباريات اتقفلت وكل المجدول اتلغى")
                        },
                    )
                }
                items(AppPrefs.LEAD_OPTIONS, key = { minutes -> "lead_$minutes" }) { minutes ->
                    SelectRow(
                        label = "قبل $minutes دقيقة",
                        selected = prefs.matchLeadMinutes == minutes,
                        onClick = {
                            AppPrefs.setMatchLeadMinutes(context, minutes)
                            onNote("تنبيه المباراة قبل $minutes دقيقة")
                        },
                    )
                }

                item(key = "news_header") { GroupLabel("إشعارات الأخبار") }
                item(key = "news_toggle") {
                    ToggleRow(
                        title = "إشعارات الأخبار",
                        checked = prefs.newsAlerts,
                        onToggle = {
                            AppPrefs.setNewsAlerts(context, !prefs.newsAlerts)
                            onNote(if (!prefs.newsAlerts) "إشعارات الأخبار شغالة" else "إشعارات الأخبار اتقفلت")
                        },
                    )
                }

                item(key = "prayer_alerts_header") { GroupLabel("تنبيهات الأذان") }
                items(PrayerAlerts.PRAYERS, key = { name -> "palert_$name" }) { name ->
                    val enabled = settings.prayerEnabled(name)
                    ToggleRow(
                        title = name,
                        checked = enabled,
                        onToggle = {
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

                item(key = "morning_header") { GroupLabel("ملخص الصباح") }
                item(key = "morning_toggle") {
                    ToggleRow(
                        title = "ملخص الصباح",
                        checked = settings.morningBriefEnabled,
                        onToggle = {
                            val enable = !settings.morningBriefEnabled
                            SaqoulaSettings.setMorningBriefEnabled(context, enable)
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    MorningBrief.schedule(context)
                                    if (!enable) SaqoulaNotifications.cancel(context, MORNING_BRIEF_ID)
                                }
                            }
                            onNote(
                                if (enable) "ملخص الصباح شغال — الساعة ${settings.morningBriefHour}:00"
                                else "ملخص الصباح اتقفل",
                            )
                        },
                    )
                }
                items(listOf(5, 6, 7, 8, 9, 10, 11), key = { hour -> "mhour_$hour" }) { hour ->
                    SelectRow(
                        label = "$hour ص",
                        selected = settings.morningBriefHour == hour,
                        onClick = {
                            SaqoulaSettings.setMorningBriefHour(context, hour)
                            scope.launch {
                                withContext(Dispatchers.IO) { MorningBrief.schedule(context) }
                            }
                            onNote("ميعاد ملخص الصباح بقى $hour:00")
                        },
                    )
                }
                item(key = "morning_preview") {
                    SimpleRow(
                        title = "اعرض ملخص الصباح دلوقتي",
                        onClick = {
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
        }
    }
}

// ----------------------------------------------------------------------
// 4) التحديث — النسخة + البيانات + النسخ الاحتياطي
// ----------------------------------------------------------------------

@Composable
private fun UpdateSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = AppPrefs.state
    val status = Updater.status
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    var installNote by remember { mutableStateOf<String?>(null) }
    var canInstall by remember { mutableStateOf<Boolean?>(null) }
    var cacheSummary by remember { mutableStateOf<String?>(null) }
    var cacheTick by remember { mutableIntStateOf(0) }
    var backupPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cacheTick) {
        cacheSummary = withContext(Dispatchers.IO) {
            val data = DataCache.sizeBytes()
            val images = ImageDiskCache.sizeBytes()
            "بيانات " + formatBytes(data) + " • صور " + formatBytes(images) +
                " • الإجمالي " + formatBytes(data + images)
        }
    }

    LaunchedEffect(status) {
        if (status is UpdateStatus.Ready) {
            canInstall = withContext(Dispatchers.IO) { Updater.canInstall(context) }
        }
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val message = withContext(Dispatchers.IO) { SettingsBackup.import(context, uri).message }
                onNote(message)
            }
        }
    }

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "التحديث", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "update_header") { GroupLabel("التحديث الذاتي") }
                item(key = "update_version") {
                    SimpleRow(
                        title = "النسخة الحالية",
                        value = Updater.versionName,
                        hint = Updater.lastCheckLabel().takeIf { it.isNotBlank() }?.let { "آخر فحص $it" },
                        modifier = Modifier.focusRequester(firstFocus),
                    )
                }
                item(key = "update_status") {
                    val text = when (status) {
                        UpdateStatus.Idle -> "آخر نسخة — إنت على " + Updater.versionName
                        UpdateStatus.Checking -> "بيدوّر على تحديث…"
                        is UpdateStatus.Available -> "فيه تحديث " + status.info.versionName
                        is UpdateStatus.Downloading -> "بينزّل… " + status.percent + "%"
                        is UpdateStatus.Ready -> "تحديث جاهز — تثبيت"
                        is UpdateStatus.Failed -> status.message
                    }
                    SimpleRow(
                        title = "الحالة",
                        hint = text,
                    )
                }
                item(key = "update_check") {
                    SimpleRow(
                        title = "فحص التحديث",
                        onClick = {
                            installNote = null
                            scope.launch { Updater.check(context) }
                        },
                    )
                }
                if (status is UpdateStatus.Available) {
                    val info = status.info
                    item(key = "update_download") {
                        SimpleRow(
                            title = "تنزيل " + info.versionName,
                            onClick = {
                                installNote = null
                                scope.launch { Updater.download(context, info) }
                            },
                        )
                    }
                }
                if (status is UpdateStatus.Ready) {
                    val file = status.file
                    if (canInstall == false) {
                        item(key = "update_permission") {
                            SimpleRow(
                                title = "اسمح بالتثبيت",
                                onClick = { Updater.openInstallPermission(context) },
                            )
                        }
                    }
                    item(key = "update_install") {
                        SimpleRow(
                            title = "تثبيت التحديث",
                            onClick = {
                                installNote = Updater.install(context, file)
                                    ?: "فتحنا المثبّت — كمّل من الشاشة اللي طلعت"
                            },
                        )
                    }
                }
                if (!installNote.isNullOrBlank()) {
                    item(key = "update_note") {
                        SimpleRow(title = "ملاحظة", hint = installNote)
                    }
                }
                item(key = "update_releases") {
                    SimpleRow(
                        title = "سجل التغييرات",
                        hint = "فتح صفحة الإصدارات في المتصفح",
                        onClick = {
                            openLink(context, RELEASES_URL)
                            onNote("فتحنا صفحة الإصدارات في المتصفح")
                        },
                    )
                }

                item(key = "data_header") { GroupLabel("فترة تحديث البيانات") }
                items(AppPrefs.REFRESH_OPTIONS, key = { minutes -> "refresh_$minutes" }) { minutes ->
                    SelectRow(
                        label = "$minutes دقيقة",
                        selected = prefs.refreshMinutes == minutes,
                        onClick = {
                            AppPrefs.setRefreshMinutes(context, minutes)
                            onNote("التحديث كل $minutes دقيقة")
                        },
                    )
                }

                item(key = "live_header") { GroupLabel("التحديث اللحظي") }
                item(key = "live_toggle") {
                    ToggleRow(
                        title = "التحديث اللحظي وقت المباريات",
                        checked = prefs.liveEnabled,
                        onToggle = {
                            AppPrefs.setLiveEnabled(context, !prefs.liveEnabled)
                            onNote(if (!prefs.liveEnabled) "التحديث اللحظي شغال" else "التحديث اللحظي اتقفل")
                        },
                    )
                }
                items(AppPrefs.LIVE_OPTIONS, key = { seconds -> "live_$seconds" }) { seconds ->
                    SelectRow(
                        label = "كل $seconds ثانية",
                        selected = prefs.liveSeconds == seconds,
                        onClick = {
                            AppPrefs.setLiveSeconds(context, seconds)
                            onNote("التحديث اللحظي كل $seconds ثانية")
                        },
                    )
                }

                item(key = "cache_header") { GroupLabel("مسح الكاش") }
                item(key = "cache_summary") {
                    SimpleRow(
                        title = "حجم الكاش الحالي",
                        hint = cacheSummary ?: "بيتحسب…",
                    )
                }
                item(key = "cache_clear_data") {
                    SimpleRow(
                        title = "امسح البيانات",
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                                cacheTick += 1
                                onNote("اتمسحت بيانات الكاش (" + formatBytes(freed) + ")")
                            }
                        },
                    )
                }
                item(key = "cache_clear_images") {
                    SimpleRow(
                        title = "امسح الصور",
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { ImageDiskCache.clear() }
                                ImageCache.clear()
                                cacheTick += 1
                                onNote("اتمسحت الصور المحفوظة (" + formatBytes(freed) + ")")
                            }
                        },
                    )
                }
                item(key = "cache_clear_all") {
                    SimpleRow(
                        title = "امسح كل الكاش",
                        onClick = {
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

                item(key = "backup_header") { GroupLabel("نسخة احتياطية للإعدادات") }
                item(key = "backup_export") {
                    SimpleRow(
                        title = "تصدير الإعدادات",
                        onClick = {
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) { SettingsBackup.export(context) }
                                backupPath = outcome.path
                                onNote(outcome.message)
                                if (outcome.ok) SettingsBackup.share(context, File(outcome.path))
                            }
                        },
                    )
                }
                item(key = "backup_import") {
                    SimpleRow(
                        title = "استيراد الإعدادات",
                        onClick = {
                            onNote(null)
                            importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                    )
                }
                item(key = "backup_path") {
                    SimpleRow(
                        title = "مسار النسخة",
                        hint = backupPath ?: "الملف بيتحفظ في مجلد exports جوه مساحة التطبيق.",
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// 5) عن التطبيق — معلومات + فحص النظام + الشاشة الرئيسية
// ----------------------------------------------------------------------

@Composable
private fun AboutSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenHomeSetup: () -> Unit,
    onOpenIslandTest: () -> Unit,
) {
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "عن التطبيق", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
            ) {
                item(key = "about_info") {
                    SimpleRow(
                        title = "Espi TV",
                        value = "النسخة " + Updater.versionName,
                        hint = "تطبيق لمتابعة ريال مدريد ومباريات اليوم بالعربي",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onOpenAbout,
                    )
                }
                item(key = "about_diag") {
                    SectionNavRow(
                        title = "فحص النظام",
                        hint = "النت والشبكة والبيانات والتخزين والمشغل وسجل الفحص وأبطء شاشات",
                        onClick = onOpenDiagnostics,
                    )
                }
                item(key = "about_home") {
                    SectionNavRow(
                        title = "Espi TV شاشتك الرئيسية",
                        hint = "اللانشر الافتراضي والرسم فوق التطبيقات",
                        onClick = onOpenHomeSetup,
                    )
                }
                item(key = "about_island") {
                    SectionNavRow(
                        title = "شاشة تجربة الجزيرة",
                        hint = "هدف وهمي 45 ثانية",
                        onClick = onOpenIslandTest,
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------
// أدوات مساعدة (نفس القديمة بدون أي لمس للواجهة)
// ----------------------------------------------------------------------

private const val MORNING_BRIEF_ID = 2_900
private const val RELEASES_URL = "https://github.com/Abu3obida10/Saqoula-TV/releases"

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
