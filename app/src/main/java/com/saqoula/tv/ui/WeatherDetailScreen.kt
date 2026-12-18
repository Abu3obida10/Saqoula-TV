package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherDay
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «الطقس» بالتفاصيل (0.26.0): بتتفتح من كارت الطقس في الرئيسية.
 *
 * - الحرارة الحالية و«بيحس زي»، الرطوبة، الريح بسرعتها واتجاهها بالعربي،
 *   والشروق والغروب — كلها بالسيلسيوس.
 * - توقعات 5 أيام على شكل أعمدة بسيطة: ارتفاع العمود على قدر حرارة اليوم العظمى،
 *   وتحته العظمى والصغرى وحالة اليوم.
 * - الحرارة بتتكتب دايمًا بالسيلسيوس (مفيش فهرنهايت في التطبيق).
 * - البيانات من الكاش (DataCache) لما النت يقطع، وآخر نسخة مضمّنة في التطبيق
 *   كخط أخير — فمفيش كراش ولا شاشة فاضية من غير نت.
 */

@Composable
fun WeatherDetailScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val city = SaqoulaSettings.state.city

    var weather by remember { mutableStateOf(WeatherRepository.load(context)) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(city.name, attempt) {
        loading = true
        RemoteData.weather(city)?.let { fresh -> weather = fresh }
        loading = false
    }

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                WeatherChip(label = "رجوع", bold = true, onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الطقس",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                    )
                    AutoSizeText(
                        text = "${weather.city.ifBlank { city.name }} • الحرارة بالسيلسيوس" +
                            if (loading) " • بيحدّث…" else "",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                WeatherChip(label = "تحديث", bold = true, onAction = { attempt += 1 })
            }

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                CurrentWeatherCard(weather = weather, modifier = Modifier.weight(1f))
                ForecastCard(weather = weather, modifier = Modifier.weight(1.3f))
            }
        }
    }
}

/** كارت النهاردة: الحرارة الكبيرة + التفاصيل الصغيرة. */
@Composable
private fun CurrentWeatherCard(weather: Weather, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S16),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = "دلوقتي",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${weather.now.tempC}°",
                color = Gold,
                fontSize = SaqoulaType.headline,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(SaqoulaSpace.S12))
            AutoSizeText(
                text = weather.now.condition,
                color = SoftWhite,
                fontSize = SaqoulaType.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            DetailTile(
                label = "بيحس زي",
                value = weather.now.feelsLikeC?.let { "$it°" },
                modifier = Modifier.weight(1f),
            )
            DetailTile(
                label = "الرطوبة",
                value = weather.now.humidity?.let { "$it%" },
                modifier = Modifier.weight(1f),
            )
        }
        DetailTile(
            label = "الريح",
            value = windText(weather),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            DetailTile(
                label = "الشروق",
                value = weather.sunrise,
                modifier = Modifier.weight(1f),
            )
            DetailTile(
                label = "الغروب",
                value = weather.sunset,
                modifier = Modifier.weight(1f),
            )
        }
        AutoSizeText(
            text = if (weather.updated.isNullOrBlank()) {
                "آخر نسخة محفوظة على الجهاز"
            } else {
                "آخر تحديث ${weather.updated}"
            },
            color = Muted,
            fontSize = SaqoulaType.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** «12 كم/س شمال شرق» — الاتجاه عربي، والسرعة بالساعة. */
private fun windText(weather: Weather): String? {
    val speed = weather.now.windKmh
    val dir = weather.now.windDir
    if (speed == null && dir == null) return null
    val parts = listOfNotNull(
        speed?.let { "$it كم/س" },
        dir,
    )
    return parts.joinToString(" ")
}

@Composable
private fun DetailTile(label: String, value: String?, modifier: Modifier = Modifier) {
    // الحقل الناقص سطره يختفي — مش «—» على الشاشة.
    val shown: String = value?.takeIf { it.isNotBlank() } ?: return
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = modifier
            .background(CardNavyHigh, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, color = Muted, fontSize = SaqoulaType.caption, maxLines = 1)
        AutoSizeText(
            text = shown,
            color = SoftWhite,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** توقعات 5 أيام كأعمدة بسيطة. */
@Composable
private fun ForecastCard(weather: Weather, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    val days = weather.forecast.take(5)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S16),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Text(
            text = "توقعات 5 أيام",
            color = Muted,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
        )
        if (days.isEmpty()) {
            Text(
                text = "مفيش توقعات محفوظة لسه — دوس «تحديث» فوق لما النت يرجع، وهنعرض 5 أيام.",
                color = SoftWhite,
                fontSize = SaqoulaType.body,
            )
            return@Column
        }

        val minLow = days.minOf { it.low }
        val maxHigh = days.maxOf { it.high }
        val range = (maxHigh - minLow).coerceAtLeast(1)

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            days.forEach { day ->
                ForecastColumn(
                    day = day,
                    minLow = minLow,
                    range = range,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ForecastColumn(
    day: WeatherDay,
    minLow: Int,
    range: Int,
    modifier: Modifier = Modifier,
) {
    // ارتفاع العمود بين 24 و116dp على قدر العظمى بالنسبة لأبرد صغرى في الأسبوع.
    val barHeight = (24 + ((day.high - minLow).toFloat() / range) * 92f).dp
    val shape = RoundedCornerShape(SaqoulaRadius.S)

    Column(
        modifier = modifier.fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = day.day,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(barHeight)
                    .background(Gold.copy(alpha = 0.35f), shape)
                    .border(1.dp, Gold, shape),
            )
        }
        Text(
            text = "${day.high}°",
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
        )
        Text(text = "${day.low}°", color = Muted, fontSize = SaqoulaType.caption)
        AutoSizeText(
            text = day.condition.orEmpty(),
            color = Muted,
            fontSize = SaqoulaType.caption,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** زرار الشاشة (رجوع / تحديث) بنفس شكل باقي الشاشات. */
@Composable
private fun WeatherChip(label: String, bold: Boolean = false, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Box(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = SoftWhite,
            fontSize = SaqoulaType.caption,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
