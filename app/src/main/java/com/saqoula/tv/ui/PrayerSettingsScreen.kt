package com.saqoula.tv.ui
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.data.AdhanSound
import com.saqoula.tv.data.PrayerRule
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
@Composable
fun PrayerSettingsScreen(onBack: () -> Unit) {
    androidx.activity.compose.BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = PrayerSettings.state
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val firstFocus = remember { FocusRequester() }
    var note by remember { mutableStateOf<String?>(null) }
    var sounds by remember { mutableStateOf<List<AdhanSound>>(emptyList()) }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { firstFocus.requestFocus() }
    }
    LaunchedEffect(Unit) {
        sounds = withContext(Dispatchers.IO) {
            runCatching { PrayerSounds.catalog(context) }.getOrDefault(emptyList())
        }
    }
    fun reschedule() {
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { PrayerAdhan.schedule(context) } }
        }
    }
    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PrayerSmallButton(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إعدادات الصلوات",
                        color = Gold,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                    )
                    Text(
                        text = note ?: "لكل صلاة لوحدها: تنبيه قبل، الأذان، الإقامة، والصوت",
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 2,
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "prayer_all_header") { PrayerGroup("⚡", "كل الصلوات") }
                item(key = "prayer_all_pre") {
                    val current = state.rule("الفجر").preMinutes
                    PrayerRow(
                        title = "تنبيه قبل الصلاة للكل",
                        hint = "نفس المدة للصلوات الخمس",
                        value = preLabel(current),
                        modifier = Modifier.focusRequester(firstFocus),
                        onClick = {
                            val next = nextPre(current)
                            PrayerSettings.applyToAll(context) { rule -> rule.copy(preMinutes = next) }
                            reschedule()
                            note = "تنبيه قبل الصلاة بقى ${preLabel(next)} للخمس صلوات"
                        },
                    )
                }
                item(key = "prayer_all_iqama") {
                    val rule = state.rule("الفجر")
                    PrayerRow(
                        title = "الإقامة للكل",
                        hint = "نفس مدة الإقامة للصلوات الخمس",
                        value = iqamaLabel(rule),
                        onClick = {
                            val next = nextIqamaRule(rule)
                            PrayerSettings.applyToAll(context) { current ->
                                current.copy(iqamaOn = next.iqamaOn, iqamaMinutes = next.iqamaMinutes)
                            }
                            reschedule()
                            note = "الإقامة اظبطت للخمس صلوات"
                        },
                    )
                }
                item(key = "prayer_all_sound") {
                    val current = state.rule("الفجر").soundId
                    PrayerRow(
                        title = "صوت الأذان للكل",
                        hint = "نفس الصوت لكل الصلوات",
                        value = soundLabel(sounds, current),
                        onClick = {
                            val next = nextSound(sounds, current)
                            PrayerSettings.applyToAll(context) { rule -> rule.copy(soundId = next.id, adhanOn = true) }
                            reschedule()
                            note = "أذان كل الصلوات بقى " + next.label
                        },
                    )
                }
                item(key = "prayer_all_repeat") {
                    val current = state.fajrRepeatMinutes
                    PrayerRow(
                        title = "تكرار تنبيه الفجر",
                        hint = "بيفضل ينبه كل كام دقيقة بعد الأذان",
                        value = "كل $current د",
                        onClick = {
                            val options = PrayerSettings.REPEAT_OPTIONS
                            val index = options.indexOf(current)
                            val next = options[(if (index < 0) 0 else index + 1) % options.size]
                            PrayerSettings.setFajrRepeatMinutes(context, next)
                            reschedule()
                            note = "تكرار تنبيه الفجر بقى كل $next دقايق"
                        },
                    )
                }
                PrayerSettings.PRAYERS.forEach { name ->
                    val rule = state.rule(name)
                    item(key = "prayer_${name}_header") { PrayerGroup("🕌", name) }
                    item(key = "prayer_${name}_pre") {
                        PrayerRow(
                            title = "تنبيه قبل $name",
                            hint = "تنبيه على الجهاز قبل وقت الصلاة",
                            value = preLabel(rule.preMinutes),
                            onClick = {
                                val next = nextPre(rule.preMinutes)
                                PrayerSettings.update(context, rule.copy(preMinutes = next))
                                reschedule()
                                note = "تنبيه قبل $name بقى ${preLabel(next)}"
                            },
                        )
                    }
                    item(key = "prayer_${name}_adhan") {
                        PrayerRow(
                            title = "وقت صلاة $name (الأذان)",
                            hint = "تنبيه وقت دخول الصلاة",
                            value = if (rule.adhanOn) "شغال" else "مقفول",
                            valueColor = if (rule.adhanOn) Success else null,
                            onClick = {
                                val next = !rule.adhanOn
                                PrayerSettings.update(context, rule.copy(adhanOn = next))
                                reschedule()
                                note = if (next) "أذان $name شغال" else "أذان $name اتقفل"
                            },
                        )
                    }
                    item(key = "prayer_${name}_iqama") {
                        PrayerRow(
                            title = "إقامة $name",
                            hint = "تنبيه بعد الأذان بمدة الإقامة",
                            value = iqamaLabel(rule),
                            onClick = {
                                val next = nextIqamaRule(rule)
                                PrayerSettings.update(context, next.copy(name = name))
                                reschedule()
                                note = "إقامة $name بقت ${iqamaLabel(next)}"
                            },
                        )
                    }
                    item(key = "prayer_${name}_sound") {
                        PrayerRow(
                            title = "صوت أذان $name",
                            hint = "الصوت اللي يشتغل مع الأذان",
                            value = soundLabel(sounds, rule.soundId),
                            onClick = {
                                val next = nextSound(sounds, rule.soundId)
                                PrayerSettings.update(context, rule.copy(soundId = next.id))
                                reschedule()
                                note = "صوت أذان $name بقى " + next.label
                            },
                        )
                    }
                    if (name == "الفجر") {
                        item(key = "prayer_${name}_repeat") {
                            PrayerRow(
                                title = "تكرار تنبيه الفجر",
                                hint = "تنبيه إضافي بعد أذان الفجر",
                                value = if (rule.repeatFajr) "شغال" else "مقفول",
                                valueColor = if (rule.repeatFajr) Success else null,
                                onClick = {
                                    val next = !rule.repeatFajr
                                    PrayerSettings.update(context, rule.copy(repeatFajr = next))
                                    reschedule()
                                    note = if (next) "تكرار تنبيه الفجر شغال" else "تكرار تنبيه الفجر اتقفل"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun PrayerSmallButton(label: String, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .background(if (focused) Gold.copy(alpha = 0.16f) else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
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
private fun PrayerGroup(icon: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = icon, fontSize = 14.sp, maxLines = 1)
        Text(text = text, color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Box(
            modifier = Modifier
                .height(1.dp)
                .weight(1f)
                .background(Gold.copy(alpha = 0.28f)),
        )
    }
}
@Composable
private fun PrayerRow(
    title: String,
    hint: String?,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                    maxLines = 2,
                )
            }
        }
        Text(
            text = value,
            color = if (focused) Gold else (valueColor ?: SoftWhite.copy(alpha = 0.82f)),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            textAlign = TextAlign.End,
        )
    }
}
private fun preLabel(minutes: Int): String = if (minutes <= 0) "مقفول" else "$minutes دقيقة"
private fun iqamaLabel(rule: PrayerRule): String = when {
    !rule.iqamaOn -> "مقفولة"
    rule.iqamaMinutes <= 0 -> "مقفولة"
    else -> "${rule.iqamaMinutes} دقيقة"
}
private fun nextPre(current: Int): Int {
    val options = PrayerSettings.PRE_OPTIONS
    val index = options.indexOf(current).let { if (it < 0) 2 else it }
    return options[(index + 1) % options.size]
}
private fun nextIqamaRule(rule: PrayerRule): PrayerRule {
    if (!rule.iqamaOn) {
        return rule.copy(iqamaOn = true, iqamaMinutes = if (rule.iqamaMinutes <= 0) 10 else rule.iqamaMinutes)
    }
    val options = PrayerSettings.IQAMA_OPTIONS
    val index = options.indexOf(rule.iqamaMinutes).let { if (it < 0) 0 else it }
    val next = options[(index + 1) % options.size]
    return if (next == 0) rule.copy(iqamaOn = false) else rule.copy(iqamaOn = true, iqamaMinutes = next)
}
private fun soundLabel(sounds: List<AdhanSound>, id: String): String = when {
    sounds.isNotEmpty() -> sounds.firstOrNull { it.id == id }?.label ?: "نغمة النظام"
    id == PrayerSounds.SILENT_ID -> "بدون صوت"
    id == PrayerSounds.DEFAULT_ID -> "نغمة النظام"
    else -> "نغمة أذان"
}
private fun nextSound(sounds: List<AdhanSound>, current: String): AdhanSound {
    if (sounds.isEmpty()) return AdhanSound(PrayerSounds.DEFAULT_ID, "نغمة النظام")
    val index = sounds.indexOfFirst { it.id == current }
    return sounds[(if (index < 0) 0 else index + 1) % sounds.size]
}
