package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.data.AdhanSound
import com.saqoula.tv.data.PrayerRule
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.PrayerSounds
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success

/**
 * 0.65.0 — «إعدادات الصلوات»: لكل صلاة لوحدها تنبيه قبل، وقت الصلاة، الإقامة،
 * والصوت، ومعاها مفتاح «كل الصلوات» اللي بيطبق نفس الاختيار على الخمسة بضغطة.
 *
 * كل صف عنصر فوكس واحد بالريموت (ضغطة بتلف على الاختيارات)، والهيدر 46dp
 * والصفوف 36dp زي باقي الشاشات.
 */
@Composable
fun PrayerSettingsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val state = PrayerSettings.state
    val sounds: List<AdhanSound> = remember { PrayerSounds.catalog(context) }
    var note by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
CollapsibleBand(listState = listState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column {
                    Text(
                        text = "إعدادات الصلوات",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = note ?: "لكل صلاة لوحدها: تنبيه قبل، الأذان، الإقامة، والصوت",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            }

            // مفتاح عام: نفس الاختيار على الخمس صلوات
            Row(
                modifier = Modifier.fillMaxWidth().height(36.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Text(
                    text = "كل الصلوات",
                    color = SoftWhite,
                    fontSize = SaqoulaType.caption,
                    fontWeight = FontWeight.Bold,
                )
                ChipButton(
                    label = "تنبيه قبل " + preLabel(state.rule("الفجر").preMinutes) + " للكل",
                    onAction = {
                        val next = nextPre(state.rule("الفجر").preMinutes)
                        PrayerSettings.applyToAll(context) { rule -> rule.copy(preMinutes = next) }
                        PrayerAdhan.schedule(context)
                        note = "تنبيه قبل الصلاة بقى $next دقيقة للخمس صلوات"
                    },
                )
                ChipButton(
                    label = "الإقامة " + iqamaLabel(state.rule("الفجر")) + " للكل",
                    onAction = {
                        val rule = state.rule("الفجر")
                        val next = if (!rule.iqamaOn) {
                            rule.copy(iqamaOn = true, iqamaMinutes = 10)
                        } else {
                            val minutes = nextIqama(rule.iqamaMinutes)
                            if (minutes == 0) rule.copy(iqamaOn = false) else rule.copy(iqamaMinutes = minutes)
                        }
                        PrayerSettings.applyToAll(context) { current ->
                            current.copy(iqamaOn = next.iqamaOn, iqamaMinutes = next.iqamaMinutes)
                        }
                        PrayerAdhan.schedule(context)
                        note = "الإقامة اظبطت للخمس صلوات"
                    },
                )
                ChipButton(
                    label = "صوت: " + PrayerSounds.labelOf(context, state.rule("الفجر").soundId),
                    onAction = {
                        val next = nextSound(sounds, state.rule("الفجر").soundId)
                        PrayerSettings.applyToAll(context) { rule -> rule.copy(soundId = next.id, adhanOn = true) }
                        PrayerAdhan.schedule(context)
                        note = "أذان كل الصلوات بقى " + next.label
                    },
                )
                ChipButton(
                    label = "تكرار الفجر كل " + state.fajrRepeatMinutes + " د",
                    onAction = {
                        val options = PrayerSettings.REPEAT_OPTIONS
                        val index = options.indexOf(state.fajrRepeatMinutes)
                        val next = options[(index + 1) % options.size]
                        PrayerSettings.setFajrRepeatMinutes(context, next)
                        PrayerAdhan.schedule(context)
                        note = "تكرار تنبيه الفجر بقى كل $next دقايق"
                    },
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                items(PrayerSettings.PRAYERS) { name ->
                    PrayerCard(
                        rule = state.rule(name),
                        sounds = sounds,
                        onChange = { updated ->
                            PrayerSettings.update(context, updated)
                            PrayerAdhan.schedule(context)
                            note = "إعداد $name اتحفظ"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerCard(
    rule: PrayerRule,
    sounds: List<AdhanSound>,
    onChange: (PrayerRule) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = rule.name,
                color = Gold,
                fontSize = SaqoulaType.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = buildString {
                    append(if (rule.adhanOn) "الأذان شغال" else "الأذان مقفول")
                    append(" • ")
                    append(if (rule.iqamaOn) "الإقامة بعد ${rule.iqamaMinutes} د" else "مفيش إقامة")
                    if (rule.name == "الفجر" && rule.repeatFajr) append(" • تكرار شغال")
                },
                color = if (rule.adhanOn) Success else Muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            // 1) تنبيه قبل
            ChipButton(
                label = "تنبيه قبل: " + preLabel(rule.preMinutes),
                selected = rule.preMinutes > 0,
                onAction = { onChange(rule.copy(preMinutes = nextPre(rule.preMinutes))) },
            )

            // 2) وقت الصلاة (الأذان)
            ChipButton(
                label = if (rule.adhanOn) "وقت الصلاة: شغال" else "وقت الصلاة: مقفول",
                selected = rule.adhanOn,
                onAction = { onChange(rule.copy(adhanOn = !rule.adhanOn)) },
            )

            // 3) الإقامة
            ChipButton(
                label = "الإقامة: " + iqamaLabel(rule),
                selected = rule.iqamaOn,
                onAction = {
                    val next = if (!rule.iqamaOn) {
                        rule.copy(iqamaOn = true, iqamaMinutes = if (rule.iqamaMinutes == 0) 10 else rule.iqamaMinutes)
                    } else {
                        val minutes = nextIqama(rule.iqamaMinutes)
                        if (minutes == 0) rule.copy(iqamaOn = false) else rule.copy(iqamaMinutes = minutes)
                    }
                    onChange(next)
                },
            )

            // 4) الصوت
            ChipButton(
                label = "الصوت: " + PrayerSounds.labelOf(context, rule.soundId),
                selected = rule.soundId != PrayerSounds.SILENT_ID,
                onAction = {
                    val next = nextSound(sounds, rule.soundId)
                    onChange(rule.copy(soundId = next.id))
                },
            )

            // الفجر بس: تكرار التنبيه
            if (rule.name == "الفجر") {
                ChipButton(
                    label = if (rule.repeatFajr) "تكرار الفجر: شغال" else "تكرار الفجر: مقفول",
                    selected = rule.repeatFajr,
                    onAction = { onChange(rule.copy(repeatFajr = !rule.repeatFajr)) },
                )
            }
        }
    }
}

private fun preLabel(minutes: Int): String = if (minutes <= 0) "مقفول" else "$minutes د"

private fun iqamaLabel(rule: PrayerRule): String = when {
    !rule.iqamaOn -> "مقفولة"
    rule.iqamaMinutes <= 0 -> "مقفولة"
    else -> "${rule.iqamaMinutes} د"
}

private fun nextPre(current: Int): Int {
    val options = PrayerSettings.PRE_OPTIONS
    val index = options.indexOf(current).let { if (it < 0) 2 else it }
    return options[(index + 1) % options.size]
}

private fun nextIqama(current: Int): Int {
    val options = PrayerSettings.IQAMA_OPTIONS
    val index = options.indexOf(current).let { if (it < 0) 0 else it }
    return options[(index + 1) % options.size]
}

private fun nextSound(sounds: List<AdhanSound>, current: String): AdhanSound {
    if (sounds.isEmpty()) return AdhanSound(PrayerSounds.DEFAULT_ID, "نغمة النظام")
    val index = sounds.indexOfFirst { it.id == current }
    return sounds[(if (index < 0) 0 else index + 1) % sounds.size]
}
