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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.text.style.TextAlign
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
    var prayerEditorFor by rememberSaveable { mutableStateOf("") }
    val prayerListState = rememberLazyListState()
    val onNote: (String?) -> Unit = remember { { value: String? -> note = value } }
    LaunchedEffect(destination) {
        PerfWatchdog.setScreen(screenLabelFor(destination))
    }
    BackHandler {
        destination = when (destination) {
            "main" -> {
                onBack()
                "main"
            }
            "prayer_settings", "prayer_editor" -> "prayer"
            "hdmi", "island" -> "account"
            else -> "main"
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        when (destination) {
            "account" -> AccountSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
                onOpenHomeSetup = onOpenHomeSetup,
                onOpenHdmi = { destination = "hdmi" },
                onOpenIsland = { destination = "island" },
            )
            "hdmi" -> HdmiSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "account" },
                onPickApp = { input -> hdmiPickerFor = input },
            )
            "island" -> IslandSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "account" },
                onOpenIslandTest = onOpenIslandTest,
            )
            "prayer" -> PrayerSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
                onOpenPrayerSettings = { destination = "prayer_settings" },
                onOpenPrayer = { name ->
                    prayerEditorFor = name
                    destination = "prayer_editor"
                },
                listState = prayerListState,
            )
            "prayer_settings" -> PrayerSettingsScreen(onBack = { destination = "prayer" })
            "prayer_editor" -> PrayerEditorScreen(
                prayer = prayerEditorFor.ifBlank { PrayerSettings.PRAYERS.first() },
                onBack = { destination = "prayer" },
            )
            "matches" -> MatchesSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
            )
            "channels" -> ChannelsSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
                onOpenIptv = onOpenIptv,
            )
            "news" -> NewsLanguageSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
            )
            "appearance" -> AppearanceSubScreen(
                note = note,
                onNote = onNote,
                onBack = { destination = "main" },
            )
            "storage" -> StorageSubScreen(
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
                    onNote("HDMI $input بقى يفتح: $label")
                    hdmiPickerFor = null
                },
            )
        }
    }
}
private fun screenLabelFor(destination: String): String = when (destination) {
    "main" -> "الإعدادات"
    "account" -> "الإعدادات › الحساب واللانشر"
    "hdmi" -> "الإعدادات › HDMI"
    "island" -> "الإعدادات › الجزيرة الديناميكية"
    "prayer" -> "الإعدادات › الصلاة والأذان"
    "prayer_settings" -> "الإعدادات › إعدادات الصلوات"
    "prayer_editor" -> "الإعدادات › إعدادات صلاة"
    "matches" -> "الإعدادات › المباريات والتنبيهات"
    "channels" -> "الإعدادات › القنوات و IPTV"
    "news" -> "الإعدادات › الأخبار واللغة"
    "appearance" -> "الإعدادات › المظهر"
    "storage" -> "الإعدادات › التخزين"
    else -> "الإعدادات › عن التطبيق"
}
private data class MainSection(
    val id: String,
    val title: String,
    val hint: String,
    val icon: String,
)
private val MAIN_SECTIONS = listOf(
    MainSection("account", "الحساب واللانشر", "الاسم، لانشر Espi TV، HDMI 1 و2، والجزيرة", "👤"),
    MainSection("prayer", "الصلاة والأذان", "مواقيت بني مزار، الأذان، الإقامة، والتنبيهات", "🕌"),
    MainSection("matches", "المباريات والتنبيهات", "إشعارات المباريات، المفضلة، ملخص الصباح، وتحديث البيانات", "⚽"),
    MainSection("channels", "القنوات والـIPTV", "إدارة الـIPTV والقوايم وفهرس القنوات", "📺"),
    MainSection("news", "الأخبار واللغة", "إشعارات الأخبار ولغة التطبيق والأسماء", "📰"),
    MainSection("appearance", "المظهر", "الخط، الثيم، الساعة، الخلفية، وضبط الحواف", "🎨"),
    MainSection("storage", "التخزين", "الكاش، مجلد الوسائط، والنسخ الاحتياطي", "💾"),
    MainSection("about", "عن التطبيق", "الإصدار، التحديث الذاتي، وفحص النظام", "ℹ️"),
)
@Composable
private fun SettingsMain(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    var cacheSummary by remember { mutableStateOf("بيتحسب…") }
    LaunchedEffect(Unit) {
        cacheSummary = withContext(Dispatchers.IO) {
            formatBytes(DataCache.sizeBytes() + ImageDiskCache.sizeBytes())
        }
    }
    val values = mapOf(
        "account" to settings.userName,
        "prayer" to settings.city.name,
        "matches" to if (settings.matchAlertsEnabled) "التنبيهات شغالة" else "التنبيهات مقفولة",
        "channels" to "إدارة القنوات",
        "news" to "العربية",
        "appearance" to SaqoulaPalettes.byId(SaqoulaLook.themeId).label + " · " + prefs.fontLabel,
        "storage" to cacheSummary,
        "about" to "الإصدار " + Updater.versionName,
    )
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(MAIN_SECTIONS, key = { _, item -> "main_${item.id}" }) { index, section ->
                    SettingsRow(
                        title = section.title,
                        hint = section.hint,
                        value = values[section.id],
                        icon = section.icon,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = { onOpen(section.id) },
                    )
                }
            }
        }
    }
}
@Composable
private fun rememberInitialFocus(): FocusRequester {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { requester.requestFocus() }
    }
    return requester
}
@Composable
private fun SubHeader(title: String, note: String?, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsButton(label = "رجوع", onAction = onBack)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 2,
                )
            }
        }
    }
}
@Composable
private fun SettingsButton(
    label: String,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .background(
                color = if (focused) Gold.copy(alpha = 0.16f) else CardNavy,
                shape = shape,
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
@Composable
private fun IconBadge(icon: String, focused: Boolean) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .width(34.dp)
            .height(34.dp)
            .background(if (focused) Gold.copy(alpha = 0.24f) else CardNavyHigh, shape)
            .border(1.dp, if (focused) Gold else Line, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = icon, fontSize = 17.sp, maxLines = 1)
    }
}
@Composable
private fun SettingsRow(
    title: String,
    hint: String? = null,
    value: String? = null,
    icon: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val clickableModifier = if (onClick != null) {
        Modifier
            .onFocusChanged { focused = it.isFocused }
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) IconBadge(icon = icon, focused = focused)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (focused) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
            )
            if (!hint.isNullOrBlank()) {
                Text(
                    text = hint,
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 3,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                color = if (focused) Gold else SoftWhite.copy(alpha = 0.82f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                textAlign = TextAlign.End,
            )
        }
        trailing?.invoke()
        if (onClick != null && trailing == null) {
            Text(
                text = "‹",
                color = if (focused) Gold else Muted,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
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
    SettingsRow(
        title = title,
        hint = hint,
        onClick = onToggle,
        modifier = modifier,
        trailing = { SettingsSwitch(checked) },
    )
}
@Composable
private fun SettingsSwitch(checked: Boolean) {
    val shape = RoundedCornerShape(999.dp)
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
    hint: String? = null,
) {
    SettingsRow(
        title = label,
        hint = hint,
        value = if (selected) "✓" else null,
        onClick = onClick,
        modifier = modifier,
    )
}
@Composable
private fun GroupLabel(icon: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = icon, fontSize = 14.sp, maxLines = 1)
        Text(
            text = text,
            color = Gold,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .height(1.dp)
                .weight(1f)
                .background(Gold.copy(alpha = 0.28f)),
        )
    }
}
@Composable
private fun AccountSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenHomeSetup: () -> Unit,
    onOpenHdmi: () -> Unit,
    onOpenIsland: () -> Unit,
) {
    val context = LocalContext.current
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val settings = SaqoulaSettings.state
    var draftName by remember { mutableStateOf(settings.userName) }
    val hdmi1 = HdmiAppsStore.hdmi1
    val hdmi2 = HdmiAppsStore.hdmi2
    var hdmiSummary by remember { mutableStateOf("شاشة النظام") }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { HdmiAppsStore.load(context) }
            HomeLauncher.updateAccessibilityActive(HomeLauncher.accessibilityEnabled(context))
            runCatching { HomeLauncher.refresh(context) }
        }
    }
    LaunchedEffect(hdmi1, hdmi2) {
        hdmiSummary = withContext(Dispatchers.IO) {
            val names = listOf(hdmi1, hdmi2).map { pkg ->
                if (pkg.isBlank()) null else runCatching { HdmiAppsStore.labelOf(context, pkg) }.getOrNull() ?: "تطبيق"
            }
            if (names.all { it == null }) "شاشة النظام" else names.joinToString(" · ") { it ?: "النظام" }
        }
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الحساب واللانشر", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "account_group") { GroupLabel("👤", "الحساب") }
                item(key = "name_editor") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CardNavy, RoundedCornerShape(10.dp))
                            .border(1.dp, Line, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "الاسم في الهيدر",
                            color = SoftWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = "الاسم اللي يظهر في هيدر الشاشة الرئيسية · الحالي: ${settings.userName}",
                            color = Muted,
                            fontSize = 11.sp,
                            maxLines = 2,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(CardNavyHigh, RoundedCornerShape(8.dp))
                                    .border(1.dp, Line, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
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
                }
                item(key = "launcher_group") { GroupLabel("🏠", "اللانشر والشاشة الرئيسية") }
                item(key = "home_setup") {
                    SettingsRow(
                        title = "Espi TV شاشتك الرئيسية",
                        hint = "اللانشر الافتراضي، الرسم فوق التطبيقات، وإمكانية الدخول",
                        value = if (HomeLauncher.isDefaultHome) "لانشر افتراضي ✓" else "مش افتراضي",
                        icon = "🏠",
                        onClick = onOpenHomeSetup,
                    )
                }
                item(key = "hdmi_entry") {
                    SettingsRow(
                        title = "HDMI 1 و2",
                        hint = "اختار التطبيق اللي يفتح مع كل مدخل",
                        value = hdmiSummary,
                        icon = "🔌",
                        onClick = onOpenHdmi,
                    )
                }
                item(key = "island_entry") {
                    SettingsRow(
                        title = "الجزيرة الديناميكية",
                        hint = "الظهور فوق التطبيقات و HDMI 1 و2 وتجربة 45 ثانية",
                        value = when {
                            HomeLauncher.accessibilityActive -> "شغالة ✓"
                            HomeLauncher.overlayAllowed -> "شغالة ✓"
                            else -> "محتاجة صلاحية"
                        },
                        icon = "🏝️",
                        onClick = onOpenIsland,
                    )
                }
                item(key = "perm_group") { GroupLabel("🔐", "الصلاحيات") }
                item(key = "overlay_perm") {
                    SettingsRow(
                        title = "الرسم فوق التطبيقات",
                        hint = "مطلوبة عشان الجزيرة تظهر فوق كل التطبيقات",
                        value = if (HomeLauncher.overlayAllowed) "شغالة ✓" else "مش مفعّلة",
                        onClick = { HomeLauncher.requestOverlay(context) },
                    )
                }
                item(key = "access_perm") {
                    SettingsRow(
                        title = "إمكانية الدخول",
                        hint = "بتخلي Espi TV يشتغل كشاشة رئيسية فوق النظام",
                        value = if (HomeLauncher.accessibilityActive) "شغالة ✓" else "مش مفعّلة",
                        onClick = { HomeLauncher.requestAccessibility(context) },
                    )
                }
            }
        }
    }
}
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "hdmi_intro") {
                    SettingsRow(
                        title = "اختيار تطبيق كل مدخل",
                        hint = "لو مفيش اختيار أو التطبيق مش متاح، بيرجع لشاشة مدخلات التلفاز",
                    )
                }
                listOf("1" to chosen1, "2" to chosen2).forEachIndexed { index, pair ->
                    val input = pair.first
                    val chosen = pair.second
                    val label = labels[chosen] ?: chosen.ifBlank { "النظام" }
                    item(key = "hdmi_${input}_header") { GroupLabel("🔌", "HDMI $input") }
                    item(key = "hdmi_${input}_choose") {
                        SettingsRow(
                            title = "اختر التطبيق",
                            value = if (chosen.isBlank()) "النظام" else label,
                            hint = if (chosen.isBlank()) "إعدادات النظام الافتراضية (شاشة مدخلات التلفاز)"
                            else "يفتح تطبيق: $label",
                            modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                            onClick = { onPickApp(input) },
                        )
                    }
                    item(key = "hdmi_${input}_default") {
                        SettingsRow(
                            title = "إعدادات النظام الافتراضية",
                            hint = "يرجّع المدخل لشاشة مدخلات التلفاز",
                            value = if (chosen.isBlank()) "✓" else null,
                            onClick = {
                                HdmiAppsStore.clear(context, input)
                                onNote("HDMI $input رجع لإعدادات النظام الافتراضية")
                            },
                        )
                    }
                    item(key = "hdmi_${input}_try") {
                        SettingsRow(
                            title = "جرّب HDMI $input",
                            hint = "يفتح المدخل فورًا للتجربة",
                            onClick = {
                                onNote(
                                    if (chosen.isBlank()) "بنجرب شاشة مدخلات التلفاز لـHDMI $input"
                                    else "بنجرب فتح $label",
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
@Composable
private fun IslandSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenIslandTest: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val prefs = IslandSettings.state
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الجزيرة الديناميكية", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "island_duration_header") { GroupLabel("⏱️", "مدة الظهور") }
                item(key = "island_duration_hint") {
                    SettingsRow(
                        title = "مدة الجزيرة",
                        value = prefs.seconds.toString() + " ثواني",
                        hint = "نفس المدة للتنبيه العادي وهدف المباراة اللايف، من 3 لـ5 ثواني",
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
                item(key = "island_size_header") { GroupLabel("📏", "الحجم") }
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
                item(key = "island_bg_header") { GroupLabel("🌫️", "شفافية الخلفية") }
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
                    SettingsRow(
                        title = "شكل الجزيرة",
                        hint = "بيل بحواف دايرة كاملة، خلفية داكنة شفافة، حد ذهبي رفيع، صور اللاعبين دائرية، والدقيقة بالأحمر",
                    )
                }
                item(key = "island_status_header") { GroupLabel("🏝️", "التشغيل والصلاحيات") }
                item(key = "island_status") {
                    SettingsRow(
                        title = "الظهور فوق التطبيقات و HDMI 1 و2",
                        value = when {
                            HomeLauncher.accessibilityActive -> "شغالة ✓"
                            HomeLauncher.overlayAllowed -> "شغالة ✓"
                            else -> "محتاجة صلاحية"
                        },
                        hint = "أندرويد مش بيرسم فوق مدخل HDMI بهاردوير pass-through",
                    )
                }
                item(key = "island_test") {
                    SettingsRow(
                        title = "تجربة الجزيرة 45 ثانية",
                        hint = "هدف وهمي لمباراة مفضلة لمدة 45 ثانية",
                        onClick = {
                            IslandTestAlert.start()
                            scope.launch { runCatching { withContext(Dispatchers.IO) { IslandOverlay.sync(context) } } }
                            onNote("تجربة الجزيرة شغالة 45 ثانية · شوف أعلى الشاشة")
                        },
                    )
                }
                item(key = "island_screen") {
                    SettingsRow(
                        title = "شاشة تجربة الجزيرة",
                        hint = "تفاصيل وتشغيل التجربة",
                        onClick = onOpenIslandTest,
                    )
                }
                item(key = "island_overlay") {
                    SettingsRow(
                        title = "فعّل الرسم فوق التطبيقات",
                        hint = "صلاحية الرسم فوق التطبيقات للجزيرة",
                        onClick = { HomeLauncher.requestOverlay(context) },
                    )
                }
                item(key = "island_accessibility") {
                    SettingsRow(
                        title = "تفعيل إمكانية الدخول",
                        hint = "بتسمح للجزيرة تظهر فوق كل التطبيقات",
                        onClick = { HomeLauncher.requestAccessibility(context) },
                    )
                }
            }
        }
    }
}
@Composable
private fun PrayerSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenPrayerSettings: () -> Unit,
    onOpenPrayer: (String) -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = PrayerSettings.state
    var soundLabels by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val firstFocus = rememberInitialFocus()
    rememberTvListFocus(listState)
    LaunchedEffect(Unit) {
        val snapshot = PrayerSettings.state
        soundLabels = withContext(Dispatchers.IO) {
            val catalog = runCatching { PrayerSounds.catalog(context) }.getOrDefault(emptyList())
            PrayerSettings.PRAYERS.associateWith { name ->
                val id = snapshot.rule(name).soundId
                catalog.firstOrNull { it.id == id }?.label ?: defaultSoundLabel(id)
            }
        }
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الصلاة والأذان", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "prayer_open") {
                    SettingsRow(
                        title = "إعدادات الصلوات والأذان",
                        hint = "تنبيه قبل، أذان، إقامة، وصوت لكل صلاة",
                        icon = "🕌",
                        value = "5 صلوات",
                        modifier = if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        onClick = onOpenPrayerSettings,
                    )
                }
                item(key = "prayer_city") {
                    SettingsRow(
                        title = "مدينة المواقيت",
                        value = SaqoulaSettings.state.city.name,
                        hint = "مدينة واحدة ثابتة: بني مزار",
                    )
                }
                item(key = "prayer_reschedule") {
                    SettingsRow(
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
                item(key = "prayer_summary_header") { GroupLabel("📋", "ملخص الصلوات الخمس") }
                items(PrayerSettings.PRAYERS, key = { name -> "prayer_$name" }) { name ->
                    val rule = state.rule(name)
                    SettingsRow(
                        title = name,
                        value = if (rule.adhanOn) "أذان شغال" else "أذان مقفول",
                        hint = "تنبيه " + (if (rule.preMinutes > 0) "${rule.preMinutes} د" else "مقفول") +
                            " • إقامة " + (if (rule.iqamaOn) "${rule.iqamaMinutes} د" else "مقفولة") +
                            " • " + (soundLabels[name] ?: defaultSoundLabel(rule.soundId)),
                        onClick = { onOpenPrayer(name) },
                    )
                }
            }
        }
    }
}
@Composable
private fun MatchesSubScreen(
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
    val teams = FavoritesRepository.teams
    val teamOptions = remember(teams) {
        (listOf("ريال مدريد") + teams).distinctBy { FavoritesRepository.normalize(it) }.take(6)
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "المباريات والتنبيهات", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "alerts_header") { GroupLabel("🔔", "حالة الإشعارات") }
                item(key = "alerts_status") {
                    SettingsRow(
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
                        SettingsRow(
                            title = "افتح إعدادات الإشعارات",
                            hint = "عشان تسمح للتطبيق يبعت إشعارات",
                            onClick = { openNotificationSettings(context) },
                        )
                    }
                }
                if (loaded && !exactOk) {
                    item(key = "alerts_open_exact") {
                        SettingsRow(
                            title = "افتح إعدادات المنبّهات الدقيقة",
                            hint = "مطلوبة عشان التنبيهات تطلع في وقتها بالظبط",
                            onClick = { openExactAlarmSettings(context) },
                        )
                    }
                }
                item(key = "alerts_sound") {
                    ToggleRow(
                        title = "صوت التنبيه",
                        hint = "التنبيهات تطلع بصوت أو صامتة",
                        checked = prefs.alertSound,
                        onToggle = {
                            AppPrefs.setAlertSound(context, !prefs.alertSound)
                            onNote(if (!prefs.alertSound) "التنبيهات بصوت" else "التنبيهات صامتة")
                        },
                    )
                }
                item(key = "match_header") { GroupLabel("⚽", "تنبيهات المباريات") }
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
                        label = "تنبيه المباراة قبل $minutes دقيقة",
                        selected = prefs.matchLeadMinutes == minutes,
                        onClick = {
                            AppPrefs.setMatchLeadMinutes(context, minutes)
                            onNote("تنبيه المباراة قبل $minutes دقيقة")
                        },
                    )
                }
                item(key = "fav_team_header") { GroupLabel("⭐", "فريقك المفضل") }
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
                    SettingsRow(
                        title = "فرقك في المفضلة",
                        hint = if (teams.isEmpty()) "مفيش فرق لسه  · ضيف من صفحة المباراة" else teams.joinToString(" • "),
                    )
                }
                item(key = "fav_comps_header") { GroupLabel("🏆", "بطولاتك المفضلة") }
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
                item(key = "data_header") { GroupLabel("🔄", "تحديث البيانات") }
                items(AppPrefs.REFRESH_OPTIONS, key = { minutes -> "refresh_$minutes" }) { minutes ->
                    SelectRow(
                        label = "تحديث البيانات كل $minutes دقيقة",
                        selected = prefs.refreshMinutes == minutes,
                        onClick = {
                            AppPrefs.setRefreshMinutes(context, minutes)
                            onNote("التحديث كل $minutes دقيقة")
                        },
                    )
                }
                item(key = "live_toggle") {
                    ToggleRow(
                        title = "التحديث اللحظي وقت المباريات",
                        hint = "بيحدّث النتيجة والأحداث أسرع وقت الماتش",
                        checked = prefs.liveEnabled,
                        onToggle = {
                            AppPrefs.setLiveEnabled(context, !prefs.liveEnabled)
                            onNote(if (!prefs.liveEnabled) "التحديث اللحظي شغال" else "التحديث اللحظي اتقفل")
                        },
                    )
                }
                items(AppPrefs.LIVE_OPTIONS, key = { seconds -> "live_$seconds" }) { seconds ->
                    SelectRow(
                        label = "التحديث اللحظي كل $seconds ثانية",
                        selected = prefs.liveSeconds == seconds,
                        onClick = {
                            AppPrefs.setLiveSeconds(context, seconds)
                            onNote("التحديث اللحظي كل $seconds ثانية")
                        },
                    )
                }
                item(key = "prayer_alerts_header") { GroupLabel("🕌", "تنبيهات الأذان") }
                items(PrayerAlerts.PRAYERS, key = { name -> "palert_$name" }) { name ->
                    val enabled = settings.prayerEnabled(name)
                    ToggleRow(
                        title = name,
                        hint = if (enabled) "تنبيه $name شغال" else "تنبيه $name مقفول",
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
                item(key = "morning_header") { GroupLabel("🌅", "ملخص الصباح") }
                item(key = "morning_toggle") {
                    ToggleRow(
                        title = "ملخص الصباح",
                        hint = "ملخص قصير لمباريات اليوم",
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
                                if (enable) "ملخص الصباح شغال  · الساعة ${settings.morningBriefHour}:00"
                                else "ملخص الصباح اتقفل",
                            )
                        },
                    )
                }
                items(listOf(5, 6, 7, 8, 9, 10, 11), key = { hour -> "mhour_$hour" }) { hour ->
                    SelectRow(
                        label = "ميعاد ملخص الصباح $hour ص",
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
                    SettingsRow(
                        title = "اعرض ملخص الصباح دلوقتي",
                        hint = "بيطلع إشعار تجربة فورًا",
                        onClick = {
                            scope.launch {
                                val canPost = withContext(Dispatchers.IO) {
                                    MorningBrief.preview(context)
                                    SaqoulaNotifications.canPost(context)
                                }
                                onNote(
                                    if (canPost) "الإشعار طلع · شوفه في شريط الإشعارات"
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
@Composable
private fun ChannelsSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenIptv: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    var cacheSummary by remember { mutableStateOf("بيتحسب…") }
    LaunchedEffect(Unit) {
        cacheSummary = withContext(Dispatchers.IO) {
            formatBytes(DataCache.sizeBytes())
        }
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "القنوات والـIPTV", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "iptv_header") { GroupLabel("📺", "IPTV") }
                item(key = "iptv_open") {
                    SettingsRow(
                        title = "إدارة الـIPTV",
                        hint = "القوايم والحسابات واستيراد قوايم البث وكود المسح",
                        icon = "📺",
                        value = "فتح",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onOpenIptv,
                    )
                }
                item(key = "iptv_clear") {
                    SettingsRow(
                        title = "امسح فهرس القنوات",
                        hint = "هيتعاد بناؤه تلقائيًا من القوايم · حجم البيانات حاليًا $cacheSummary",
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) { DataCache.clear() }
                                cacheSummary = withContext(Dispatchers.IO) { formatBytes(DataCache.sizeBytes()) }
                                onNote("اتمسح فهرس القنوات وكاش البيانات (${formatBytes(freed)})")
                            }
                        },
                    )
                }
                item(key = "channels_info_header") { GroupLabel("📡", "قنوات المباريات") }
                item(key = "channels_match_row") {
                    SettingsRow(
                        title = "قنوات كل مباراة",
                        hint = "زر «قنوات» في صفحة المباراة بيعرض قنوات الماتش ده بس بالقمر والتردد",
                        value = "شغال",
                    )
                }
            }
        }
    }
}
@Composable
private fun NewsLanguageSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = AppPrefs.state
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "الأخبار واللغة", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "news_header") { GroupLabel("📰", "الأخبار") }
                item(key = "news_toggle") {
                    ToggleRow(
                        title = "إشعارات الأخبار",
                        hint = "تنبيهات بأهم أخبار الفرق والبطولات",
                        checked = prefs.newsAlerts,
                        onToggle = {
                            AppPrefs.setNewsAlerts(context, !prefs.newsAlerts)
                            onNote(if (!prefs.newsAlerts) "إشعارات الأخبار شغالة" else "إشعارات الأخبار اتقفلت")
                        },
                    )
                }
                item(key = "lang_header") { GroupLabel("🌐", "اللغة") }
                item(key = "lang_app") {
                    SettingsRow(
                        title = "لغة التطبيق",
                        hint = "كل القوائم والأزرار والشاشات بالعربي",
                        value = "العربية",
                        modifier = Modifier.focusRequester(firstFocus),
                    )
                }
                item(key = "lang_names") {
                    SettingsRow(
                        title = "أسماء الفرق واللاعبين",
                        hint = "الأسماء كلها معرّبة من ملف أسماء اللاعبين العربي",
                        value = "معرّبة",
                    )
                }
                item(key = "lang_news") {
                    SettingsRow(
                        title = "ترجمة المحتوى الأجنبي",
                        hint = "الأخبار والمحتوى الأجنبي بيتترجم للعربي تلقائيًا",
                        value = "عربية",
                    )
                }
                item(key = "lang_dir") {
                    SettingsRow(
                        title = "اتجاه الواجهة",
                        hint = "كل الشاشات بتمشي من اليمين لليسار",
                        value = "من اليمين لليسار",
                    )
                }
            }
        }
    }
}
@Composable
private fun AppearanceSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    var fontAvailable by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    LaunchedEffect(Unit) {
        fontAvailable = withContext(Dispatchers.IO) {
            SaqoulaFonts.options.associate { option ->
                option.id to runCatching { SaqoulaFonts.isAvailable(context, option.id) }.getOrDefault(true)
            }
        }
    }
    val allFonts = SaqoulaFonts.options
    val fontLabels = listOf("صغير", "عادي", "كبير")
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "المظهر", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "font_size_header") { GroupLabel("🔤", "حجم الخط") }
                itemsIndexed(fontLabels, key = { index, _ -> "font_size_$index" }) { level, label ->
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
                item(key = "clock_header") { GroupLabel("🕐", "الساعة والتاريخ") }
                item(key = "clock_12") {
                    SelectRow(
                        label = "ساعة 12",
                        selected = !prefs.clock24,
                        onClick = {
                            AppPrefs.setClock24(context, false)
                            onNote("الساعة بقت 12 ساعة")
                        },
                    )
                }
                item(key = "clock_24") {
                    SelectRow(
                        label = "ساعة 24",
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
                        hint = "إظهار أو إخفاء الثواني تحت الساعة",
                        checked = prefs.showSeconds,
                        onToggle = {
                            AppPrefs.setShowSeconds(context, !prefs.showSeconds)
                            onNote(if (!prefs.showSeconds) "الثواني بتظهر في الساعة" else "الثواني اتخفت")
                        },
                    )
                }
                item(key = "look_header") { GroupLabel("🖼️", "الخلفية والحركة") }
                item(key = "look_dim") {
                    ToggleRow(
                        title = "شفافية الخلفية",
                        hint = "خلفية أخف شوية بدل الكحلي الكامل",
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
                        hint = "حركات الانتقال والتأثيرات في كل الشاشات",
                        checked = settings.motionEnabled,
                        onToggle = {
                            SaqoulaSettings.setMotionEnabled(context, !settings.motionEnabled)
                            onNote(if (!settings.motionEnabled) "الحركة شغالة" else "الحركة اتقفلت")
                        },
                    )
                }
                item(key = "zoom_header") { GroupLabel("📐", "ضبط الحواف · ${ScreenZoom.percent}%") }
                item(key = "zoom_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                item(key = "theme_header") { GroupLabel("🎨", "الثيم") }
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
                item(key = "font_header") { GroupLabel("✍️", "الخط") }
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
            }
        }
    }
}
@Composable
private fun StorageSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    var cacheSummary by remember { mutableStateOf<String?>(null) }
    var cacheTotal by remember { mutableStateOf<String?>(null) }
    var cacheTick by remember { mutableIntStateOf(0) }
    var folderName by remember { mutableStateOf<String?>(null) }
    var mediaCount by remember { mutableStateOf<Int?>(null) }
    var backupPath by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cacheTick) {
        val loaded = withContext(Dispatchers.IO) {
            val data = DataCache.sizeBytes()
            val images = ImageDiskCache.sizeBytes()
            val detail = "بيانات " + formatBytes(data) + " • صور " + formatBytes(images) +
                " • الإجمالي " + formatBytes(data + images)
            detail to formatBytes(data + images)
        }
        cacheSummary = loaded.first
        cacheTotal = loaded.second
    }
    LaunchedEffect(Unit) {
        folderName = withContext(Dispatchers.IO) {
            runCatching { MediaLibrary.savedName(context) }.getOrNull()
        }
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
                onNote(if (result.first) "المجلد اتحفظ" else "المجلد اتحفظ بس النظام مدّاش إذن دائم")
            }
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
            SubHeader(title = "التخزين", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "cache_header") { GroupLabel("🧹", "الكاش") }
                item(key = "cache_summary") {
                    SettingsRow(
                        title = "حجم الكاش الحالي",
                        hint = cacheSummary ?: "بيتحسب…",
                        value = cacheTotal,
                        modifier = Modifier.focusRequester(firstFocus),
                    )
                }
                item(key = "cache_clear_data") {
                    SettingsRow(
                        title = "امسح بيانات الكاش",
                        hint = "بيانات الأخبار والمباريات المحفوظة  · بترجع تلقائيًا",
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
                    SettingsRow(
                        title = "امسح الصور المحفوظة",
                        hint = "شعارات الفرق واللاعبين المحفوظة على الجهاز",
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
                    SettingsRow(
                        title = "امسح كل الكاش",
                        hint = "بيانات وصور مع بعض  · هيرجعوا لوحدهم",
                        onClick = {
                            scope.launch {
                                val freed = withContext(Dispatchers.IO) {
                                    DataCache.clear() + ImageDiskCache.clear()
                                }
                                ImageCache.clear()
                                cacheTick += 1
                                onNote("اتمسح الكاش كله (" + formatBytes(freed) + ") · هيرجع لوحده")
                            }
                        },
                    )
                }
                item(key = "media_header") { GroupLabel("🎞️", "الوسائط") }
                item(key = "media_folder") {
                    SettingsRow(
                        title = "مجلد الوسائط",
                        value = folderName ?: "مفيش مجلد",
                        hint = mediaCount?.let { "الملفات المتاحة: $it" } ?: "اختار فلاشة أو مجلد من التخزين",
                        onClick = { picker.launch(null) },
                    )
                }
                item(key = "media_rescan") {
                    SettingsRow(
                        title = "إعادة فحص المجلد",
                        hint = "يعيد قراءة الملفات الموجودة في المجلد المختار",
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
                    SettingsRow(
                        title = "امسح المجلد",
                        hint = "يشيل اختيار المجلد المحفوظ",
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
                item(key = "backup_header") { GroupLabel("🗄️", "نسخة احتياطية للإعدادات") }
                item(key = "backup_export") {
                    SettingsRow(
                        title = "تصدير الإعدادات",
                        hint = "بيحفظ ملف نسخة احتياطية ويشاركه معاك",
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
                    SettingsRow(
                        title = "استيراد الإعدادات",
                        hint = "اختار ملف النسخة الاحتياطية عشان ترجّع إعداداتك",
                        onClick = {
                            onNote(null)
                            importer.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                    )
                }
                item(key = "backup_path") {
                    SettingsRow(
                        title = "مسار النسخة",
                        hint = backupPath ?: "الملف بيتحفظ في مساحة التطبيق.",
                    )
                }
            }
        }
    }
}
@Composable
private fun AboutSubScreen(
    note: String?,
    onNote: (String?) -> Unit,
    onBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = Updater.status
    val firstFocus = rememberInitialFocus()
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    var installNote by remember { mutableStateOf<String?>(null) }
    var canInstall by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(status) {
        if (status is UpdateStatus.Ready) {
            canInstall = withContext(Dispatchers.IO) { Updater.canInstall(context) }
        }
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            SubHeader(title = "عن التطبيق", note = note, onBack = onBack)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "about_group") { GroupLabel("ℹ️", "التطبيق") }
                item(key = "about_info") {
                    SettingsRow(
                        title = "Espi TV",
                        value = "الإصدار " + Updater.versionName,
                        hint = "تطبيق لمتابعة ريال مدريد ومباريات اليوم بالعربي",
                        icon = "ℹ️",
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = onOpenAbout,
                    )
                }
                item(key = "about_diag") {
                    SettingsRow(
                        title = "فحص النظام",
                        hint = "النت والشبكة والبيانات والتخزين والمشغل وسجل الفحص وأبطأ شاشات",
                        onClick = onOpenDiagnostics,
                    )
                }
                item(key = "update_header") { GroupLabel("⬇️", "التحديث الذاتي") }
                item(key = "update_version") {
                    val last = runCatching { Updater.lastCheckLabel() }.getOrDefault("")
                    SettingsRow(
                        title = "النسخة الحالية",
                        value = Updater.versionName,
                        hint = if (last.isNotBlank()) "آخر فحص $last" else "لسه مفيش فحص",
                    )
                }
                item(key = "update_status") {
                    val text = when (status) {
                        UpdateStatus.Idle -> "آخر نسخة · إنت على " + Updater.versionName
                        UpdateStatus.Checking -> "بيدوّر على تحديث…"
                        is UpdateStatus.Available -> "فيه تحديث " + status.info.versionName
                        is UpdateStatus.Downloading -> "بينزّل… " + status.percent + "%"
                        is UpdateStatus.Ready -> "تحديث جاهز · تثبيت"
                        is UpdateStatus.Failed -> status.message
                    }
                    SettingsRow(
                        title = "حالة التحديث",
                        value = text,
                    )
                }
                item(key = "update_check") {
                    SettingsRow(
                        title = "فحص التحديث",
                        hint = "بيدوّر على أحدث نسخة أونلاين",
                        onClick = {
                            installNote = null
                            scope.launch { Updater.check(context) }
                        },
                    )
                }
                if (status is UpdateStatus.Available) {
                    val info = status.info
                    item(key = "update_download") {
                        SettingsRow(
                            title = "تنزيل " + info.versionName,
                            hint = "بينزّل نسخة التحديث في الخلفية",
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
                            SettingsRow(
                                title = "اسمح بالتثبيت",
                                hint = "أندرويد محتاج إذن تثبيت التطبيقات من داخل التطبيق",
                                onClick = { Updater.openInstallPermission(context) },
                            )
                        }
                    }
                    item(key = "update_install") {
                        SettingsRow(
                            title = "تثبيت التحديث",
                            hint = "يفتح مثبّت أندرويد ويكمّل التثبيت",
                            onClick = {
                                installNote = Updater.install(context, file)
                                    ?: "فتحنا المثبّت  · كمّل من الشاشة اللي طلعت"
                            },
                        )
                    }
                }
                if (!installNote.isNullOrBlank()) {
                    item(key = "update_note") {
                        SettingsRow(title = "ملاحظة", hint = installNote)
                    }
                }
                item(key = "update_releases") {
                    SettingsRow(
                        title = "سجل التغييرات",
                        hint = "فتح صفحة الإصدارات في المتصفح",
                        onClick = {
                            openLink(context, RELEASES_URL)
                            onNote("فتحنا صفحة الإصدارات في المتصفح")
                        },
                    )
                }
            }
        }
    }
}
private const val MORNING_BRIEF_ID = 2_900
private const val RELEASES_URL = "https://github.com/Abu3obida10/Saqoula-TV/releases"
private fun defaultSoundLabel(id: String): String = when (id) {
    PrayerSounds.SILENT_ID -> "بدون صوت"
    PrayerSounds.DEFAULT_ID -> "نغمة النظام"
    else -> "نغمة أذان"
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
private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 كيلو بايت"
    bytes < 1024L * 1024L -> "${bytes / 1024L} كيلو بايت"
    else -> String.format(Locale.US, "%.1f ميجا", bytes / (1024.0 * 1024.0))
}
