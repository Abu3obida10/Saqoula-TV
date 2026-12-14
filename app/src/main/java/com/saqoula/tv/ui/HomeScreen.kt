package com.saqoula.tv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.TeamForm
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.AlertRed
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private val arabicLocale = Locale("ar", "EG")
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

private data class MenuItem(val title: String, val ready: Boolean)

private val menuItems = listOf(
    MenuItem("كل التطبيقات", ready = true),
    MenuItem("المفضلة", ready = false),
    MenuItem("كل المباريات", ready = false),
    MenuItem("IPTV", ready = false),
    MenuItem("القرآن والإذاعات", ready = false),
    MenuItem("الأذكار", ready = false),
    MenuItem("الإعدادات", ready = false),
)

@Composable
fun HomeScreen() {
    val context = LocalContext.current

    var matches by remember { mutableStateOf(SeedRepository.matches(context)) }
    var prayer by remember { mutableStateOf(SeedRepository.prayerTimes(context)) }
    var news by remember { mutableStateOf(SeedRepository.news(context)) }
    var weather by remember { mutableStateOf(WeatherRepository.load(context)) }
    var forms by remember { mutableStateOf<Map<String, TeamForm>>(emptyMap()) }
    val apps = remember { AppsRepository.launchableApps(context) }

    var online by remember { mutableStateOf(isOnline(context)) }
    var lastUpdated by remember { mutableStateOf(LocalTime.now()) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val freshMatches = RemoteData.matches()
            val freshPrayer = RemoteData.prayer()
            val freshWeather = RemoteData.weather()
            val freshNews = RemoteData.news()

            if (freshMatches != null && freshMatches.isNotEmpty()) matches = freshMatches
            if (freshPrayer != null) prayer = freshPrayer
            if (freshWeather != null) weather = freshWeather
            if (freshNews != null && freshNews.isNotEmpty()) news = freshNews

            val loadedForms = mutableMapOf<String, TeamForm>()
            val clubIds = (freshMatches ?: matches).map { it.clubId }.filter { it.isNotBlank() }
            for (clubId in clubIds) {
                val form = RemoteData.team(clubId)
                if (form != null) loadedForms[clubId] = form
            }
            if (loadedForms.isNotEmpty()) forms = loadedForms

            val anyFresh = freshMatches != null || freshPrayer != null || freshWeather != null || freshNews != null
            online = isOnline(context) && anyFresh
            if (anyFresh) lastUpdated = LocalTime.now()
            delay(REFRESH_INTERVAL_MS)
        }
    }

    val now = LocalDateTime.now()
    val next = nextPrayer(prayer.times, now.toLocalTime())

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 14.dp),
        ) {
            HeaderBar(
                nextPrayerName = next?.first,
                minutesLeft = next?.second,
                onMenu = { menuOpen = true },
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth().height(268.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                matches.forEach { match ->
                    MatchCard(
                        match = match,
                        form = forms[match.clubId],
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth().height(112.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PrayerCard(prayer = prayer, nextName = next?.first, modifier = Modifier.weight(1.4f))
                WeatherCard(weather = weather, modifier = Modifier.weight(1f))
            }

            Spacer(Modifier.height(10.dp))

            Box(modifier = Modifier.fillMaxWidth().height(84.dp)) {
                AppsRow(apps = apps, context = context)
            }

            Spacer(Modifier.height(8.dp))

            NewsTicker(news)

            if (!online) {
                Spacer(Modifier.height(6.dp))
                OfflineBar(lastUpdated)
            }
        }

        if (menuOpen) {
            SideMenu(onClose = { menuOpen = false })
        }
    }
}

@Composable
private fun HeaderBar(nextPrayerName: String?, minutesLeft: Long?, onMenu: () -> Unit) {
    val today = LocalDate.now()
    val hijri = HijrahDate.from(today)
    val hijriText = DateTimeFormatter.ofPattern("d MMMM yyyy", arabicLocale).format(hijri)
    val gregorian = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale).format(today)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MenuButton(onMenu)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(text = "Madrid", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(text = "$gregorian  •  $hijriText هـ", color = Muted, fontSize = 15.sp)
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            if (nextPrayerName != null && minutesLeft != null) {
                Text(text = "الصلاة القادمة: $nextPrayerName", color = SoftWhite, fontSize = 20.sp)
                Text(text = "باقي $minutesLeft دقيقة", color = Gold, fontSize = 18.sp)
            } else {
                Text(text = "الصلاة القادمة: —", color = Muted, fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun MenuButton(onMenu: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(46.dp)
            .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, RoundedCornerShape(10.dp))
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "≡", color = SoftWhite, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SideMenu(onClose: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xB3000000))
                .clickable { onClose() },
        )
        Column(
            modifier = Modifier
                .width(360.dp)
                .fillMaxHeight()
                .background(CardNavy)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = "الأقسام", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            menuItems.forEachIndexed { index, item ->
                MenuRow(
                    item = item,
                    onClose = onClose,
                    modifier = if (index == 0) Modifier.focusRequester(focusRequester) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun MenuRow(item: MenuItem, onClose: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val base = modifier
        .fillMaxWidth()
        .background(if (focused) Gold.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(10.dp))
        .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Color(0x22FFFFFF), RoundedCornerShape(10.dp))
        .padding(horizontal = 16.dp, vertical = 12.dp)

    val interactive = if (item.ready) {
        base.onFocusChanged { focused = it.isFocused }.clickable { onClose() }
    } else {
        base
    }

    Row(
        modifier = interactive,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.title,
            color = if (item.ready) SoftWhite else Muted.copy(alpha = 0.6f),
            fontSize = 20.sp,
        )
        if (!item.ready) {
            Text(text = "قريبًا", color = Muted.copy(alpha = 0.6f), fontSize = 14.sp)
        }
    }
}

@Composable
private fun MatchCard(match: ClubMatch, form: TeamForm?, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .background(CardNavy, RoundedCornerShape(20.dp))
            .border(
                width = if (focused) 4.dp else 1.dp,
                color = if (focused) Gold else Color(0x33FFFFFF),
                shape = RoundedCornerShape(20.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = match.clubName, color = Gold, fontSize = 19.sp, fontWeight = FontWeight.Bold)

        if (form?.position != null) {
            Text(
                text = "المركز ${form.position} • ${form.points ?: 0} نقطة" +
                    (form.competition?.let { " • $it" } ?: ""),
                color = Muted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamBlock(name = match.home, scorers = match.scorersHome, modifier = Modifier.weight(1f))
            Text(text = scoreText(match), color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            TeamBlock(name = match.away, scorers = match.scorersAway, modifier = Modifier.weight(1f))
        }

        Text(text = statusLine(match), color = SoftWhite, fontSize = 17.sp)

        val channel = match.channels.firstOrNull()
        Text(
            text = if (channel?.name == null) "القناة: لم يُعلن بعد" else "القناة: ${channel.name}",
            color = Muted,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (channel?.commentator == null) "المعلق: لم يُعلن بعد" else "المعلق: ${channel.commentator}",
            color = Muted,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        val results = form?.results.orEmpty()
        if (results.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "آخر 5", color = Muted, fontSize = 13.sp)
                results.forEach { result ->
                    val color = when (result) {
                        "ف" -> Gold
                        "خ" -> AlertRed
                        else -> Muted
                    }
                    Box(
                        modifier = Modifier.size(20.dp).background(color.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = result, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamBlock(name: String, scorers: List<String>, modifier: Modifier = Modifier) {
    val shown = scorers.take(4)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = if (name.isBlank()) "—" else name,
            color = SoftWhite,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (shown.isEmpty()) {
            Text(text = "الهدافين: —", color = Muted, fontSize = 12.sp)
        } else {
            shown.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { scorer ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(16.dp).background(Gold.copy(alpha = 0.25f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(text = scorer.take(1), color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(text = scorer, color = SoftWhite, fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerCard(prayer: PrayerTimes, nextName: String?, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(16.dp))
            .border(if (focused) 3.dp else 1.dp, if (focused) Gold else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = "مواقيت الصلاة • ${prayer.city}", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            prayer.times.forEach { (name, time) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontSize = 13.sp,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        text = DateTimeFormatter.ofPattern("h:mm", arabicLocale).format(time),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherCard(weather: Weather, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(CardNavy, RoundedCornerShape(16.dp))
            .border(if (focused) 3.dp else 1.dp, if (focused) Gold else Color(0x33FFFFFF), RoundedCornerShape(16.dp))
            .onFocusChanged { focused = it.isFocused }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "${weather.now.tempC}°", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(text = weather.now.condition, color = SoftWhite, fontSize = 15.sp)
                Text(text = weather.city, color = Muted, fontSize = 12.sp, maxLines = 1)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            weather.forecast.take(5).forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = day.day, color = Muted, fontSize = 11.sp, maxLines = 1)
                    Text(text = "${day.high}°", color = SoftWhite, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun AppsRow(apps: List<DeviceApp>, context: Context) {
    if (apps.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(apps) { app ->
            var focused by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .width(92.dp)
                    .fillMaxHeight()
                    .background(CardNavy, RoundedCornerShape(14.dp))
                    .border(if (focused) 3.dp else 1.dp, if (focused) Gold else Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { AppsRepository.launch(context, app.packageName) }
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(bitmap = icon, contentDescription = app.label, modifier = Modifier.size(40.dp))
                } else {
                    Box(modifier = Modifier.size(40.dp).background(Gold.copy(alpha = 0.2f), CircleShape))
                }
                Text(
                    text = app.label,
                    color = SoftWhite,
                    fontSize = 11.sp,
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NewsTicker(news: List<String>) {
    if (news.isEmpty()) return
    val line = news.joinToString("     •     ")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(CardNavy, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp),
    ) {
        val density = LocalDensity.current
        val containerWidth = constraints.maxWidth.toFloat()
        val textWidth = with(density) { (line.length * 8).dp.toPx() }
        val duration = ((textWidth + containerWidth) / 40f).toInt().coerceIn(15000, 90000)

        val transition = rememberInfiniteTransition(label = "news")
        val shift by transition.animateFloat(
            initialValue = containerWidth * 0.95f,
            targetValue = -textWidth,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "newsShift",
        )

        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "عاجل", color = AlertRed, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = line,
                    color = SoftWhite,
                    fontSize = 15.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.offset { IntOffset(shift.roundToInt(), 0) },
                )
            }
        }
    }
}

@Composable
private fun OfflineBar(lastUpdated: LocalTime) {
    val formatted = DateTimeFormatter.ofPattern("h:mm a", arabicLocale).format(lastUpdated)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AlertRed.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(text = "لا يوجد إنترنت • آخر تحديث $formatted", color = SoftWhite, fontSize = 14.sp)
    }
}

private fun scoreText(match: ClubMatch): String {
    val home = match.homeScore
    val away = match.awayScore
    return if (home != null && away != null) "$home - $away" else "×"
}

private fun statusLine(match: ClubMatch): String = when (match.status) {
    "live" -> if (match.minute != null) "الدقيقة ${match.minute}" else "مباشر"
    "halftime" -> "نهاية الشوط الأول"
    "finished" -> "انتهت المباراة"
    "delayed" -> "متأجل"
    "unknown" -> "لسه"
    else -> countdownText(match) ?: kickoffText(match)
}

private fun countdownText(match: ClubMatch): String? {
    val kickoff = match.kickoff ?: return null
    return try {
        val minutes = ChronoUnit.MINUTES.between(OffsetDateTime.now(), OffsetDateTime.parse(kickoff))
        when {
            minutes <= 0 -> null
            minutes < 60 -> "بعد $minutes دقيقة"
            else -> "بعد ${minutes / 60} ساعة و${minutes % 60} دقيقة"
        }
    } catch (error: Exception) {
        null
    }
}

private fun kickoffText(match: ClubMatch): String {
    val kickoff = match.kickoff ?: return "لسه"
    return try {
        val time = OffsetDateTime.parse(kickoff).toLocalTime()
        "البداية ${DateTimeFormatter.ofPattern("h:mm a", arabicLocale).format(time)}"
    } catch (error: Exception) {
        "لسه"
    }
}

private fun nextPrayer(times: Map<String, LocalTime>, now: LocalTime): Pair<String, Long>? {
    if (times.isEmpty()) return null
    val sorted = times.entries.sortedBy { it.value }
    val next = sorted.firstOrNull { it.value.isAfter(now) } ?: sorted.first()
    val minutes = ChronoUnit.MINUTES.between(now, next.value)
    return next.key to if (minutes < 0) minutes + 24 * 60 else minutes
}

private fun isOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
