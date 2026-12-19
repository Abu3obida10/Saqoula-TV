package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.data.AdhanSound
import com.saqoula.tv.data.DeviceSound
import com.saqoula.tv.data.PrayerDeviceSounds
import com.saqoula.tv.data.PrayerRule
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 0.90.x — شاشة إعدادات صلاة واحدة (تُفتح بالضغط على الصلاة في كارت المواقيت
 * أو من الإعدادات › الصلاة): تنبيه قبل · وقت الصلاة · الإقامة · نوع الصوت ·
 * اختيار من أصوات التطبيق أو أصوات الجهاز · زر «جرّب الصوت».
 */
@Composable
fun PrayerEditorScreen(prayer: String, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val rule = PrayerSettings.state.rule(prayer)
    var note by remember { mutableStateOf<String?>(null) }
    var sounds by remember { mutableStateOf<List<AdhanSound>>(emptyList()) }
    var devices by remember { mutableStateOf<List<DeviceSound>>(emptyList()) }
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            PrayerSounds.catalog(context) to PrayerDeviceSounds.catalog(context)
        }
        sounds = loaded.first
        devices = loaded.second
    }
    DisposableEffect(Unit) {
        onDispose { PrayerAdhan.stopPreview() }
    }

    val update: (PrayerRule) -> Unit = { r ->
        PrayerSettings.update(context, r)
        PrayerAdhan.schedule(context)
        note = "اتحفظ إعداد $prayer"
    }

    GradientBackdrop {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                EditorChip(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "إعدادات صلاة $prayer",
                        color = Gold,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = note ?: "تنبيه قبل الصلاة · وقت الصلاة · الإقامة · الصوت",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "pre_card") {
                    EditorSection(title = "تنبيه قبل الصلاة") {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            listOf(0, 5, 10, 15, 30).forEach { minutes ->
                                EditorChip(
                                    label = if (minutes == 0) "مقفول" else "$minutes د",
                                    selected = rule.preMinutes == minutes,
                                    onAction = { update(rule.copy(preMinutes = minutes)) },
                                )
                            }
                        }
                    }
                }

                item(key = "time_card") {
                    EditorSection(title = "تنبيه وقت الصلاة") {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            EditorChip(
                                label = if (rule.adhanOn) "التنبيه شغال" else "التنبيه مقفول",
                                selected = rule.adhanOn,
                                onAction = { update(rule.copy(adhanOn = !rule.adhanOn)) },
                            )
                            SoundModeRow(
                                current = rule.soundMode,
                                onPick = { mode -> update(rule.copy(soundMode = mode)) },
                            )
                            EditorChip(
                                label = "جرّب الصوت",
                                onAction = {
                                    PrayerAdhan.preview(context, rule.soundMode, rule.soundId, rule.deviceSoundUri)
                                    note = "بيتشغل الصوت المختار"
                                },
                            )
                        }
                    }
                }

                if (rule.soundMode == PrayerSounds.MODE_ADHAN) {
                    items(sounds.filter { it.id != PrayerSounds.SILENT_ID }, key = { "adhan_s_${it.id}" }) { sound ->
                        SoundPickRow(
                            label = sound.label,
                            hint = sound.origin.ifBlank { sound.source.ifBlank { "صوت داخل التطبيق" } },
                            selected = rule.soundId == sound.id,
                            onClick = { update(rule.copy(soundId = sound.id)) },
                        )
                    }
                } else if (rule.soundMode == PrayerSounds.MODE_DEVICE) {
                    items(devices, key = { "adhan_d_${it.uri.ifBlank { it.label }}" }) { sound ->
                        SoundPickRow(
                            label = sound.label,
                            hint = "نغمة من جهازك",
                            selected = rule.deviceSoundUri == sound.uri,
                            onClick = { update(rule.copy(deviceSoundUri = sound.uri)) },
                        )
                    }
                } else {
                    item(key = "time_vibrate_hint") { EditorHint("تنبيه وقت الصلاة هيبقى اهتزاز من غير صوت") }
                }

                item(key = "iqama_card") {
                    EditorSection(title = "تنبيه الإقامة") {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            EditorChip(
                                label = if (rule.iqamaOn) "الإقامة شغالة" else "الإقامة مقفولة",
                                selected = rule.iqamaOn,
                                onAction = {
                                    val next = !rule.iqamaOn
                                    update(
                                        rule.copy(
                                            iqamaOn = next,
                                            iqamaMinutes = if (next && rule.iqamaMinutes <= 0) 10 else rule.iqamaMinutes,
                                        ),
                                    )
                                },
                            )
                            listOf(5, 10, 15, 20, 25).forEach { minutes ->
                                EditorChip(
                                    label = "$minutes د",
                                    selected = rule.iqamaOn && rule.iqamaMinutes == minutes,
                                    onAction = { update(rule.copy(iqamaOn = true, iqamaMinutes = minutes)) },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().height(34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                        ) {
                            SoundModeRow(
                                current = rule.iqamaSoundMode,
                                onPick = { mode -> update(rule.copy(iqamaSoundMode = mode)) },
                            )
                            EditorChip(
                                label = "جرّب صوت الإقامة",
                                onAction = {
                                    PrayerAdhan.preview(
                                        context,
                                        rule.iqamaSoundMode,
                                        rule.iqamaSoundId,
                                        rule.iqamaDeviceSoundUri,
                                    )
                                    note = "بيتشغل صوت الإقامة"
                                },
                            )
                        }
                    }
                }

                if (rule.iqamaSoundMode == PrayerSounds.MODE_ADHAN) {
                    items(sounds.filter { it.id != PrayerSounds.SILENT_ID }, key = { "iqama_s_${it.id}" }) { sound ->
                        SoundPickRow(
                            label = "إقامة: " + sound.label,
                            hint = sound.origin.ifBlank { sound.source.ifBlank { "صوت داخل التطبيق" } },
                            selected = rule.iqamaSoundId == sound.id,
                            onClick = { update(rule.copy(iqamaSoundId = sound.id)) },
                        )
                    }
                } else if (rule.iqamaSoundMode == PrayerSounds.MODE_DEVICE) {
                    items(devices, key = { "iqama_d_${it.uri.ifBlank { it.label }}" }) { sound ->
                        SoundPickRow(
                            label = "إقامة: " + sound.label,
                            hint = "نغمة من جهازك",
                            selected = rule.iqamaDeviceSoundUri == sound.uri,
                            onClick = { update(rule.copy(iqamaDeviceSoundUri = sound.uri)) },
                        )
                    }
                } else {
                    item(key = "iqama_vibrate_hint") { EditorHint("تنبيه الإقامة هيبقى اهتزاز من غير صوت") }
                }

            }
        }
    }
}

@Composable
private fun EditorSection(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = title, color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        content()
    }
}

@Composable
private fun SoundModeRow(current: String, onPick: (String) -> Unit) {
    PrayerSounds.MODES.forEach { (mode, label) ->
        EditorChip(
            label = label,
            selected = current == mode,
            onAction = { onPick(mode) },
        )
    }
}

@Composable
private fun SoundPickRow(
    label: String,
    hint: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.18f)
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
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (selected || focused) Gold else SoftWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (hint.isNotBlank()) {
                Text(
                    text = hint,
                    color = Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (selected) {
            Text(text = "✓", color = Success, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun EditorHint(text: String) {
    Text(
        text = text,
        color = Muted,
        fontSize = 12.sp,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

@Composable
private fun EditorChip(label: String, selected: Boolean = false, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Text(
        text = label,
        color = if (selected || focused) Gold else SoftWhite,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .background(if (selected) Gold.copy(alpha = 0.20f) else CardNavyHigh, shape)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> SoftWhite
                    selected -> Gold
                    else -> Line
                },
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
