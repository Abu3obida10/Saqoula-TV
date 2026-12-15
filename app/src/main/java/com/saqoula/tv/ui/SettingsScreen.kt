package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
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
import com.saqoula.tv.data.PrayerCities
import com.saqoula.tv.data.PrayerCity
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «الإعدادات»: الاسم في الهيدر، مدينة مواقيت الصلاة، الحركة، وحجم الخط.
 * كل إعداد بيتحفظ في SharedPreferences وبيتطبق على طول من غير إعادة تشغيل.
 */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    var draftName by remember { mutableStateOf(settings.userName) }
    var note by remember { mutableStateOf<String?>(null) }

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

            Spacer(Modifier.height(SaqoulaSpace.S12))

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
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
