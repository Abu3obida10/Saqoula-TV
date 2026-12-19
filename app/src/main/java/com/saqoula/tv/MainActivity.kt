@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.saqoula.tv

import android.animation.ValueAnimator
import android.app.Activity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.view.WindowManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.MorningBrief
import com.saqoula.tv.alerts.PrayerAdhan
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AppPrefs
import com.saqoula.tv.data.AudioPlayback
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.DataCache
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.HdmiAppsStore
import com.saqoula.tv.data.HomeAppsStore
import com.saqoula.tv.data.IslandSettings
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.PrayerSettings
import com.saqoula.tv.data.RefreshBus
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.ScreenZoom
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.XtreamSeed
import com.saqoula.tv.diagnostics.ErrorLog
import com.saqoula.tv.diagnostics.PerfWatchdog
import com.saqoula.tv.image.ImageDiskCache
import com.saqoula.tv.island.IslandOverlay
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.AboutScreen
import com.saqoula.tv.ui.AudioPlayerScreen
import com.saqoula.tv.ui.AllAppsScreen
import com.saqoula.tv.ui.ArticleScreen
import com.saqoula.tv.ui.ChannelsScreen
import com.saqoula.tv.ui.AthkarScreen
import com.saqoula.tv.ui.DiagnosticsScreen
import com.saqoula.tv.ui.FavoritesScreen
import com.saqoula.tv.ui.FixtureDetailsScreen
import com.saqoula.tv.ui.GoalsAssistsScreen
import com.saqoula.tv.ui.HomeLauncher
import com.saqoula.tv.ui.HomeScreen
import com.saqoula.tv.ui.HomeSetupScreen
import com.saqoula.tv.ui.MatchChannelsScreen
import com.saqoula.tv.ui.SaqoulaIsland
import com.saqoula.tv.ui.IbtihalatScreen
import com.saqoula.tv.ui.IptvScreen
import com.saqoula.tv.ui.IslandTestScreen
import com.saqoula.tv.ui.LocalReducedMotion
import com.saqoula.tv.ui.MatchDetailsScreen
import com.saqoula.tv.ui.MatchesScreen
import com.saqoula.tv.ui.MediaScreen
import com.saqoula.tv.ui.NewsScreen
import com.saqoula.tv.ui.NotificationPermissionGate
import com.saqoula.tv.ui.PlayerNames
import com.saqoula.tv.ui.PlatformsScreen
import com.saqoula.tv.ui.PrayerEditorScreen
import com.saqoula.tv.ui.PrayerSettingsScreen
import com.saqoula.tv.ui.PlayerLaunch
import com.saqoula.tv.ui.TvPlayerScreen
import com.saqoula.tv.ui.QuranScreen
import com.saqoula.tv.ui.RadioScreen
import com.saqoula.tv.ui.RecitersScreen
import com.saqoula.tv.ui.SettingsScreen
import com.saqoula.tv.ui.tvRootNavigation
import com.saqoula.tv.ui.StandingsScreen
import com.saqoula.tv.ui.TeamScreen
import com.saqoula.tv.ui.TopScorersScreen
import com.saqoula.tv.ui.WaazScreen
import com.saqoula.tv.ui.WeatherDetailScreen
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaEase
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.SaqoulaFonts
import com.saqoula.tv.ui.theme.SaqoulaLook
import com.saqoula.tv.ui.theme.SaqoulaMotion
import com.saqoula.tv.ui.theme.SaqoulaTheme
import com.saqoula.tv.update.UpdateStatus
import com.saqoula.tv.update.Updater
import java.time.OffsetDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * الشاشة الحالية. الحالة محفوظة بـrememberSaveable عشان لو النظام قتل التطبيق
 * يرجع لنفس المكان، ومعاها مفتاح المباراة عشان صفحة التفاصيل تلاقي بياناتها تاني،
 * ومعاها رابط الخبر في 0.19.0 عشان لو رجعنا للخبر بعد قتل التطبيق يفتح زي ما هو،
 * وصفحة الفريق في 0.20.0 بتحفظ اسم الفريق عشان ترجع زي ما هي،
 * و0.22.0 زوّدت شاشة «عن التطبيق»،
 * و0.26.0 زوّدت شاشتي «الهدافين» و«الطقس»،
 * و0.27.0 شالت شاشة الترحيب خالص — التطبيق بيفتح على الرئيسية على طول،
 * و0.29.0 زوّدت صفحة تفاصيل لمباريات «كل المباريات» (FixtureDetails)،
 * و0.33.0 زوّدت شاشة «المنصات»،
 * و0.60.0 زوّدت شاشة «فحص النظام»،
 * و0.64.0 زوّدت «القرّاء» و«الإنشاء والابتهالات» كشاشتين مستقلتين من الدرج.
 * 0.65.0: الإعدادات بقت تسعة أقسام + جدولة الأذان (PrayerAdhan) + حجم خط بثلاث درجات.
 */
sealed class Screen {
    data object Home : Screen()
    data object Matches : Screen()
    data class MatchDetails(val matchKey: String) : Screen()
    /** مباراة من «كل المباريات» (fixtures.json) — مالهاش ملف team_*.json. */
    data class FixtureDetails(val fixtureKey: String) : Screen()
    data object Standings : Screen()
    data object TopScorers : Screen()
    /** 0.32.0: الأهداف والاسيست وضربات الجزاء والتقييم والكروت لكل بطولة. */
    data object GoalsAssists : Screen()
    data object Weather : Screen()
    data class TeamDetails(val name: String, val nameAr: String) : Screen()
    data object Favorites : Screen()
    data object News : Screen()
    data class Article(val title: String, val link: String) : Screen()
    data object Media : Screen()
    /** 0.92.2: «أفلام ومسلسلات» — كتالوج المحتوى من Mood TV Firestore. */
    data object MediaContent : Screen()
    data object Quran : Screen()
    data object Radio : Screen()
    data object Athkar : Screen()
    /** 0.60.0: شاشة «الابتهالات» المستقلة (assets/ibtihalat.json). */
    data object Ibtihalat : Screen()
    /** 0.64.0: «القرّاء» — قايمة القرّاء والسورة، على نفس مشغّل الصوت المشترك. */
    data object Reciters : Screen()
    /** 0.64.0: «الإنشاء والابتهالات» — مدخل الدرج «الإنشاء والابتهالات» بقى بيفتح شاشة (كان بيرجع على الرئيسية). */
    data object Waaz : Screen()
    data object AllApps : Screen()
    data object Iptv : Screen()
    data object Settings : Screen()

    /** 0.90.x: إعدادات صلاة معيّنة من كارت المواقيت (أو null للإعدادات العامة). */
    data class PrayerSettings(val prayer: String? = null) : Screen()

    /** 0.84.0: «Espi TV شاشتك الرئيسية» — اللانشر وفوق التطبيقات وخدمة الدخول. */
    data object HomeSetup : Screen()

    /** 0.84.0: «قنوات المباراة» — قنوات الماتش ده بس بالقمر والتردد. */
    data class MatchChannels(val fixtureKey: String) : Screen()

    /** 0.60.0: شاشة «فحص النظام» — كل تشييكات التطبيق وسجل الأخطاء. */
    data object Diagnostics : Screen()
    data object About : Screen()
    /** 0.33.0: منصات البث الرياضي وروابطها الرسمية (assets/platforms.json). */
    data object Platforms : Screen()

    /** 0.73.0: «القنوات» — كل قنوات الأقمار بتردداتها + «شاهد الآن». */
    data class Channels(val matchChannel: String) : Screen()

    /** 0.81.0: المشغل — شاشة كاملة مستقلة (route) بدل Dialog، والطلب في PlayerLaunch. */
    data object Player : Screen()

    /** 0.88.0: المشغل الصوتي الموحّد (قرآن / ابتهالات / إذاعات). */
    data object AudioPlayer : Screen()

    /** 0.90.x: شاشة تجربة الجزيرة الديناميكية (هدف وهمي 45 ثانية). */
    data object IslandTest : Screen()
}

/** مفتاح مباراة جاي من ضغطة على إشعار — بيتفتح عليه أول ما المباراة تبقى معانا. */
object PendingNavigation {
    var matchKey by mutableStateOf<String?>(null)
}

internal fun matchKeyOf(match: ClubMatch): String = MatchAlerts.matchKey(match)

/** 0.58.0: الضغطة التانية على الرئيسية خلال المدة دي بتقفل التطبيق. */
private const val EXIT_BACK_WINDOW_MS = 2_000L

/** 0.58.0: رسالة الرجوع على الرئيسية — مفيش خروج فجائي. */
private const val EXIT_BACK_HINT = "اضغط رجوع تاني للخروج"

/**
 * 0.55.0: مطابقة كارت الرئيسية بمباراة من «كل المباريات»: نفس وقت الانطلاق
 * واسمي الفريقين (عربي أو إنجليزي، واحد يكفي لكل جهة). مقارنة الوقت بالـinstant
 * عشان لو الصيغة اختلفت بين matches.json وfixtures.json ما تفرقش.
 */
private fun matchingFixture(fixtures: List<Fixture>, match: ClubMatch): Fixture? {
    val kickoff = match.kickoff?.trim().orEmpty()
    if (kickoff.isEmpty() || fixtures.isEmpty()) return null
    val instant = runCatching { OffsetDateTime.parse(kickoff).toInstant() }.getOrNull()
    return fixtures.firstOrNull { fixture ->
        val fixtureKickoff = fixture.kickoff?.trim().orEmpty()
        val sameTime = if (instant != null) {
            runCatching { OffsetDateTime.parse(fixtureKickoff).toInstant() }.getOrNull() == instant
        } else {
            fixtureKickoff == kickoff
        }
        sameTime &&
            sameTeamName(fixture.home, fixture.homeAr, match.home, match.homeNameAr) &&
            sameTeamName(fixture.away, fixture.awayAr, match.away, match.awayNameAr)
    }
}

private fun fixtureInstantMillis(kickoff: String?): Long? {
    val raw = kickoff?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
}

/**
 * 0.91.x: دمج matches مع fixtures بفهرس وقت واحد (كل تاريخ بيتفك مرة واحدة)
 * وبدل ما كل مباراة تلف على كل الـfixtures.
 */
private fun mergeDisplayMatches(matches: List<ClubMatch>, fixtures: List<Fixture>): List<ClubMatch> {
    if (matches.isEmpty() || fixtures.isEmpty()) return matches
    val byInstant = HashMap<Long, MutableList<Fixture>>()
    fixtures.forEach { fixture ->
        val instant = fixtureInstantMillis(fixture.kickoff) ?: return@forEach
        byInstant.getOrPut(instant) { ArrayList(4) }.add(fixture)
    }
    return matches.map { match ->
        val instant = fixtureInstantMillis(match.kickoff)
        val candidates = if (instant != null) byInstant[instant].orEmpty() else fixtures
        val twin = candidates.firstOrNull { fixture ->
            sameTeamName(fixture.home, fixture.homeAr, match.home, match.homeNameAr) &&
                sameTeamName(fixture.away, fixture.awayAr, match.away, match.awayNameAr)
        } ?: return@map match
        val fixtureFinished = twin.status.equals("finished", ignoreCase = true)
        val fixtureLive = twin.status == "live" || twin.status == "halftime"
        val status = when {
            fixtureFinished -> "finished"
            fixtureLive -> twin.status
            match.status == "finished" -> "finished"
            else -> match.status
        }
        val useScore = fixtureFinished || fixtureLive
        match.copy(
            status = status,
            homeScore = if (useScore && twin.homeScore != null) twin.homeScore else match.homeScore,
            awayScore = if (useScore && twin.awayScore != null) twin.awayScore else match.awayScore,
        )
    }
}

private fun sameTeamName(
    firstEnglish: String?,
    firstArabic: String?,
    secondEnglish: String?,
    secondArabic: String?,
): Boolean = teamNameMatches(firstEnglish, secondEnglish) ||
    teamNameMatches(firstEnglish, secondArabic) ||
    teamNameMatches(firstArabic, secondEnglish) ||
    teamNameMatches(firstArabic, secondArabic)

private fun teamNameMatches(first: String?, second: String?): Boolean {
    val left = first?.trim()?.lowercase().orEmpty()
    val right = second?.trim()?.lowercase().orEmpty()
    if (left.isEmpty() || right.isEmpty()) return false
    return left == right || left.contains(right) || right.contains(left)
}

/** 0.90.44: اسم الشاشة بالعربي لمراقب الأداء/التجميد. */
internal fun screenLabel(screen: Screen): String = when (screen) {
    is Screen.Home -> "الرئيسية"
    is Screen.Matches -> "المباريات"
    is Screen.MatchDetails -> "تفاصيل مباراة"
    is Screen.FixtureDetails -> "تفاصيل مباراة"
    is Screen.Standings -> "الترتيب"
    is Screen.TopScorers -> "الهدافين"
    is Screen.GoalsAssists -> "الأهداف والاسيست"
    is Screen.Weather -> "الطقس"
    is Screen.TeamDetails -> "الفريق"
    is Screen.Favorites -> "المفضلة"
    is Screen.News -> "الأخبار"
    is Screen.Article -> "خبر"
    is Screen.Media -> "الوسائط"
    is Screen.MediaContent -> "أفلام ومسلسلات"
    is Screen.Quran -> "القرآن"
    is Screen.Radio -> "الإذاعات"
    is Screen.Athkar -> "الأذكار"
    is Screen.Ibtihalat -> "الابتهالات"
    is Screen.Reciters -> "القرّاء"
    is Screen.Waaz -> "الإنشاء والابتهالات"
    is Screen.AllApps -> "التطبيقات"
    is Screen.Iptv -> "IPTV"
    is Screen.Settings -> "الإعدادات"
    is Screen.PrayerSettings -> if (screen.prayer != null) "إعدادات صلاة ${screen.prayer}" else "إعدادات الصلوات"
    is Screen.HomeSetup -> "الشاشة الرئيسية"
    is Screen.MatchChannels -> "قنوات المباراة"
    is Screen.Diagnostics -> "فحص النظام"
    is Screen.About -> "عن التطبيق"
    is Screen.Platforms -> "المنصات"
    is Screen.Channels -> "القنوات"
    is Screen.Player -> "المشغل"
    is Screen.AudioPlayer -> "المشغل الصوتي"
    is Screen.IslandTest -> "تجربة الجزيرة"
}

private fun screenFields(screen: Screen): List<String> = when (screen) {
    is Screen.Home -> listOf("home")
    is Screen.Matches -> listOf("matches")
    is Screen.MatchDetails -> listOf("details", screen.matchKey)
    is Screen.FixtureDetails -> listOf("fixture", screen.fixtureKey)
    is Screen.Standings -> listOf("standings")
    is Screen.TopScorers -> listOf("scorers")
    is Screen.GoalsAssists -> listOf("goals")
    is Screen.Weather -> listOf("weather")
    is Screen.TeamDetails -> listOf("team", screen.name, screen.nameAr)
    is Screen.Favorites -> listOf("favorites")
    is Screen.News -> listOf("news")
    is Screen.Article -> listOf("article", screen.title, screen.link)
    is Screen.Media -> listOf("media")
    is Screen.MediaContent -> listOf("media_content")
    is Screen.Quran -> listOf("quran")
    is Screen.Radio -> listOf("radio")
    is Screen.Athkar -> listOf("athkar")
    is Screen.Ibtihalat -> listOf("ibtihalat")
    is Screen.Reciters -> listOf("reciters")
    is Screen.Waaz -> listOf("waaz")
    is Screen.AllApps -> listOf("apps")
    is Screen.Iptv -> listOf("iptv")
    is Screen.Settings -> listOf("settings")
    is Screen.PrayerSettings -> listOf("prayer", screen.prayer.orEmpty())
    is Screen.HomeSetup -> listOf("homesetup")
    is Screen.MatchChannels -> listOf("matchchannels", screen.fixtureKey)
    is Screen.Diagnostics -> listOf("diagnostics")
    is Screen.About -> listOf("about")
    is Screen.Platforms -> listOf("platforms")
    is Screen.Channels -> listOf("channels", screen.matchChannel)
    is Screen.Player -> listOf("player")
    is Screen.AudioPlayer -> listOf("audioplayer")
    is Screen.IslandTest -> listOf("islandtest")
}

private const val SCREEN_FIELD_SEP = "\u001F"

private fun escapeScreenField(value: String): String =
    value.replace("%", "%25").replace(SCREEN_FIELD_SEP, "%1F")

private fun unescapeScreenField(value: String): String =
    value.replace("%1F", SCREEN_FIELD_SEP).replace("%25", "%")

private fun encodeScreen(screen: Screen): String =
    screenFields(screen).joinToString(SCREEN_FIELD_SEP) { escapeScreenField(it) }

private fun decodeScreen(raw: String): Screen? {
    val saved = raw.split(SCREEN_FIELD_SEP).map { unescapeScreenField(it) }
    return when (saved.firstOrNull()) {
        "home" -> Screen.Home
        "matches" -> Screen.Matches
        "details" -> Screen.MatchDetails(saved.getOrElse(1) { "" })
        "fixture" -> Screen.FixtureDetails(saved.getOrElse(1) { "" })
        "standings" -> Screen.Standings
        "scorers" -> Screen.TopScorers
        "goals" -> Screen.GoalsAssists
        "weather" -> Screen.Weather
        "team" -> Screen.TeamDetails(
            name = saved.getOrElse(1) { "" },
            nameAr = saved.getOrElse(2) { "" },
        )
        "favorites" -> Screen.Favorites
        "news" -> Screen.News
        "article" -> Screen.Article(
            title = saved.getOrElse(1) { "الخبر" },
            link = saved.getOrElse(2) { "" },
        )
        "media" -> Screen.Media
            "media_content" -> Screen.MediaContent
        "quran" -> Screen.Quran
        "radio" -> Screen.Radio
        "athkar" -> Screen.Athkar
        "ibtihalat" -> Screen.Ibtihalat
        "reciters" -> Screen.Reciters
        "waaz" -> Screen.Waaz
        "apps" -> Screen.AllApps
        "iptv" -> Screen.Iptv
        "settings" -> Screen.Settings
        "prayer" -> Screen.PrayerSettings(saved.getOrElse(1) { "" }.ifBlank { null })
        "homesetup" -> Screen.HomeSetup
        "matchchannels" -> Screen.MatchChannels(saved.getOrElse(1) { "" })
        "diagnostics" -> Screen.Diagnostics
        "about" -> Screen.About
        "platforms" -> Screen.Platforms
        "channels" -> Screen.Channels(saved.getOrElse(1) { "" })
        "player" -> Screen.Player
        "audioplayer" -> Screen.AudioPlayer
        "islandtest" -> Screen.IslandTest
        else -> null
    }
}

/** 0.90.16: شريط الرجوع بيتحفظ كامل — كل شاشة في سطر لوحدها عشان يرجع بنفس الترتيب. */
private val screenStackSaver = listSaver<List<Screen>, String>(
    save = { stack -> stack.map { encodeScreen(it) } },
    restore = { saved ->
        saved.mapNotNull { decodeScreen(it) }
            .ifEmpty { listOf(Screen.Home) }
            .let { if (it.first() is Screen.Home) it else listOf(Screen.Home) + it }
    },
)

/** 0.90.16: مدخل في شريط الرجوع — مكان الشاشة + الشاشة نفسها. */
private data class NavEntry(val index: Int, val screen: Screen)

/** 0.89.1: مفتاح ثابت لكل شاشة عشان SaveableStateProvider يحفظ السكرول والفلتر ويرجعهم. */
private fun screenStateKey(screen: Screen): String = when (screen) {
    is Screen.Home -> "home"
    is Screen.Matches -> "matches"
    is Screen.MatchDetails -> "match:${screen.matchKey}"
    is Screen.FixtureDetails -> "fixture:${screen.fixtureKey}"
    is Screen.Standings -> "standings"
    is Screen.TopScorers -> "scorers"
    is Screen.GoalsAssists -> "goals"
    is Screen.Weather -> "weather"
    is Screen.TeamDetails -> "team:${screen.name}"
    is Screen.Favorites -> "favorites"
    is Screen.News -> "news"
    is Screen.Article -> "article:${screen.link}"
    is Screen.Media -> "media"
    is Screen.MediaContent -> "media_content"
    is Screen.Quran -> "quran"
    is Screen.Radio -> "radio"
    is Screen.Athkar -> "athkar"
    is Screen.Ibtihalat -> "ibtihalat"
    is Screen.Reciters -> "reciters"
    is Screen.Waaz -> "waaz"
    is Screen.AllApps -> "apps"
    is Screen.Iptv -> "iptv"
    is Screen.Settings -> "settings"
    is Screen.PrayerSettings -> "prayer:${screen.prayer.orEmpty()}"
    is Screen.HomeSetup -> "homesetup"
    is Screen.MatchChannels -> "matchchannels:${screen.fixtureKey}"
    is Screen.Diagnostics -> "diagnostics"
    is Screen.About -> "about"
    is Screen.Platforms -> "platforms"
    is Screen.Channels -> "channels:${screen.matchChannel}"
    is Screen.Player -> "player"
    is Screen.AudioPlayer -> "audioplayer"
    is Screen.IslandTest -> "islandtest"
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 0.37.0: شاشة كاملة حقيقية — أشرطة النظام مخفية والخلفية ممتدة تحت الحافة.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        )
        runCatching {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // الإعدادات والمفضلة والثيم والخط بتتقرأ قبل أول رسم عشان كل حاجة تبقى جاهزة.
        SaqoulaSettings.load(this)
        IslandSettings.load(this)
        ScreenZoom.load(this)
        SaqoulaLook.load(this)
        FavoritesRepository.load(this)
        // 0.90.x: تطبيقات الرئيسية اللي المستخدم ضافها بنفسه (SharedPreferences).
        HomeAppsStore.load(this)
        HdmiAppsStore.load(this)
        // 0.65.0: تفضيلات الشاشة والبيانات (حجم الخط، الساعة، التحديث، الإشعارات).
        AppPrefs.load(this)
        // 0.65.0: إعدادات الصلوات من SharedPreferences (saqoula_prayer_settings).
        PrayerSettings.load(this)
        // 0.25.0: كاش البيانات والصور على القرص — بيفتح من غير نت بعد أول تشغيل.
        DataCache.attach(this)
        ImageDiskCache.attach(this)
        // 0.60.0: سجل الأخطاء — أي كراش أو فشل شبكة/JSON بيتكتب في filesDir/logs/errors.log.
        ErrorLog.install(this)
        // 0.90.44: مراقب التجميد — بيقيس الفريمات ويكتب logs/freezes.log + سطر في السجل.
        PerfWatchdog.attach(this)
        // 0.64.0: المشغّل الصوتي المشترك — context مرة واحدة، ومشغّل واحد للتطبيق كله.
        AudioPlayback.attach(this)
        // قنوات الإشعارات بتتعمل بدري، ولو فتحنا التطبيق من ضغطة على إشعار بنحفظ المباراة.
        SaqoulaNotifications.ensureChannels(this)
        // 0.91.x: PITA TV — مصدر IPTV جاهز (docs/data/pita_tv.m3u) بيتسجل ويفهرس أول تشغيل.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { com.saqoula.tv.data.PitaTvSeed.runIfNeeded(applicationContext) }
        }
        // 0.92.1: ONE+ — مصدر IPTV (docs/data/one_plus.m3u) بيتسجل ويفهرس أول تشغيل.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { com.saqoula.tv.data.OnePlusSeed.runIfNeeded(applicationContext) }
        }
        // 0.65.0: جدولة تنبيه قبل الصلاة والأذان والإقامة من الإعدادات المحفوظة.
        PrayerAdhan.start(this)
        // 0.68.0: زرع حسابات Xtream المبدئية على أول تشغيل بس — في الخلفية، مش بيوقف الفتح.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { XtreamSeed.runIfNeeded(applicationContext) }
        }
        // 0.90.30: أسماء اللاعبين (3.6 ميجا) بتتحمّل في الخلفية من أول فتحة للتطبيق.
        runCatching { PlayerNames.preload(applicationContext) }
        attachComposeFocus()
        readNotificationIntent(intent)
        // 0.84.0: فحص اللانشر الافتراضي وصلاحية «فوق التطبيقات».
        HomeLauncher.refresh(this)
        IslandOverlay.sync(this)
        setContent {
            val density = LocalDensity.current
            // بنقرا الحقول اللي بتأثر على الجذر بس — أي تغيير في الإعدادات
            // ما يعيدش تركيب التطبيق كله (كان بيعيد رسم الشجرة كلها على جهاز 1GB).
            val motionState = remember { derivedStateOf { SaqoulaSettings.state.motionEnabled } }
            val fontScaleState = remember { derivedStateOf { AppPrefs.state.fontScale } }
            val motionEnabled = motionState.value
            val fontScale = fontScaleState.value
            val fontId = SaqoulaLook.fontId
            val fontFamily = SaqoulaFonts.rememberFamily(fontId)
            val systemReduced = remember { !ValueAnimator.areAnimatorsEnabled() }

            // 0.17.0: فحص هادي للتحديث مرة كل 24 ساعة عند فتح التطبيق (من غير أي إزعاج).
            LaunchedEffect(Unit) { Updater.autoCheck(this@MainActivity) }

            SaqoulaTheme(fontFamily = fontFamily) {
                CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalReducedMotion provides (!motionEnabled || systemReduced),
                    LocalDensity provides Density(
                        density = density.density,
                        // 0.65.0: ثلاث درجات لحجم الخط (صغير/عادي/كبير) من الإعدادات.
                        fontScale = density.fontScale * fontScale,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val zoom = ScreenZoom.percent / 100f
                                scaleX = zoom
                                scaleY = zoom
                            },
                    ) {
                        SaqoulaApp()
                        // شاشة صغيرة مرة واحدة بس تشرح ليه محتاجين إذن الإشعارات (أندرويد 13+).
                        NotificationPermissionGate()
                    }
                }
            }
        }
    }

    /**
     * 0.58.0: زرار الرجوع على ريموت التلفزيون.
     * على أجهزة Android TV ومع الشاشة الكاملة (immersive) حدث KEYCODE_BACK
     * كان بيتبلع أو بيقفل التطبيق على طول. هنا بنمسك الحدث بنفسنا (down وup)
     * قبل أي حاجة تانية وبنوديه لـOnBackPressedDispatcher، فالشاشة اللي فوق
     * (BackHandler) بترد عليه زي ما هو مكتوب لها بالظبط.
     */
    private var composeRoot: View? = null

    /** 0.90.24: بعض أجهزة التلفزيون بتشتغل في touch mode فالفوكس على Compose كان بيضيع. */
    private fun attachComposeFocus() {
        window.decorView.post {
            val compose = findComposeView(window.decorView) ?: return@post
            composeRoot = compose
            runCatching {
                compose.isFocusable = true
                compose.isFocusableInTouchMode = true
                compose.requestFocus()
            }
        }
    }

    private fun findComposeView(view: View): View? {
        if (view.javaClass.name.contains("AndroidComposeView")) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findComposeView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun isRemoteNavKey(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_PAGE_UP,
        KeyEvent.KEYCODE_PAGE_DOWN -> true
        else -> false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                onBackPressedDispatcher.onBackPressed()
            }
            return true
        }
        // 0.90.24: أسهم الريموت تتوصّل مباشرة لـCompose حتى لو الفوكس على الـDecorView.
        if (isRemoteNavKey(event.keyCode)) {
            val compose = composeRoot ?: findComposeView(window.decorView)?.also { composeRoot = it }
            if (compose != null) {
                if (!compose.isFocused) runCatching { compose.requestFocus() }
                runCatching { compose.dispatchKeyEvent(event) }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readNotificationIntent(intent)
    }

    /** لو التطبيق اتفتح من إشعار مباراة، بنسجّل مفتاحها وبنتنقل لصفحة التفاصيل. */
    private fun readNotificationIntent(intent: Intent?) {
        val key = intent?.getStringExtra(SaqoulaNotifications.EXTRA_MATCH_KEY)
        if (!key.isNullOrBlank()) PendingNavigation.matchKey = key
    }

    /** 0.90.29: التطبيق في المقدمة — التيك اللحظي شغال؛ بره المقدمة بيقف خالص. */
    override fun onStart() {
        super.onStart()
        LiveTicks.setForeground(true)
        PerfWatchdog.start()
    }

    override fun onStop() {
        super.onStop()
        LiveTicks.setForeground(false)
        PerfWatchdog.stop()
    }

    /** 0.84.0: كل رجوع للتطبيق بيعيد فحص اللانشر والصلاحية. */
    override fun onResume() {
        super.onResume()
        HomeLauncher.refresh(this)
        IslandOverlay.sync(this)
        // 0.90.9: الرجوع للتطبيق بيعيد تحديث حالة المباريات والنتائج على طول.
        RefreshBus.request()
    }

    // 0.88.0: التشغيل الصوتي بيكمل في الخلفية عن طريق AudioPlaybackService (MediaSession).
}

@Composable
private fun SaqoulaApp() {
    val context = LocalContext.current
    // 0.90.16: شريط رجوع حقيقي — كل شاشة بتتزق فوق اللي قبلها والرجوع بينزل خطوة واحدة بس.
    var screenStack by rememberSaveable(stateSaver = screenStackSaver) {
        mutableStateOf(listOf<Screen>(Screen.Home))
    }
    val screen = screenStack.lastOrNull() ?: Screen.Home
    // 0.90.44: مراقب التجميد عارف الشاشة الحالية.
    LaunchedEffect(screen) { PerfWatchdog.setScreen(screenLabel(screen)) }
    val pushScreen: (Screen) -> Unit = { next ->
        if (screenStack.lastOrNull() != next) screenStack = screenStack + next
    }
    val popScreen: () -> Unit = {
        if (screenStack.size > 1) screenStack = screenStack.dropLast(1)
    }
    var matches by remember { mutableStateOf(SeedRepository.matches(context)) }
    // 0.90.9: نبضة كل دقيقة عشان الحالة والنتيجة تتحدث على الكارت.
    var minuteTick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            minuteTick += 1
        }
    }
    // 0.55.0: قايمة «كل المباريات» — كارت الرئيسية بيفتح منها الصفحة الكاملة لو لقى مباراة مطابقة.
    var fixtures by remember { mutableStateOf<List<Fixture>>(emptyList()) }
    val reducedMotion = LocalReducedMotion.current
    // 0.89.1: حفظ حالة كل شاشة (السكرول/الفلتر/التبويب) عشان الرجوع يرجع لنفس المكان.
    val screenStateHolder = rememberSaveableStateHolder()

    // 0.90.16: صفحة الفريق بتتزق فوق الشاشة الحالية وترجع لها بالـpop.
    val openTeam: (String, String?) -> Unit = { name, arabic ->
        pushScreen(Screen.TeamDetails(name, arabic.orEmpty()))
    }

    // نسخة واحدة من قايمة المباريات بتتقرا من الشبكة مرة واحدة وبتتشارك بين الشاشات.
    // 0.25.0: المفتاح فيه RefreshBus.tick عشان زرار «تحديث» يجبر تنزيل جديد للمباريات.
    LaunchedEffect(RefreshBus.tick, minuteTick) {
        val fresh = RemoteData.matches()
        if (!fresh.isNullOrEmpty()) {
            matches = fresh
            // تنضيف تنبيهات المباريات: اللي فات أو اتلغى بيتشال، واللي جاي بيتجدول تاني.
            MatchAlerts.reconcile(context, fresh)
        } else {
            MatchAlerts.reconcile(context, null)
        }
    }

    // 0.55.0: نفس قايمة fixtures.json اللي صفحة FixtureDetails بتقرا منها.
    LaunchedEffect(RefreshBus.tick, minuteTick) {
        val freshFixtures = RemoteData.fixtures()
        if (!freshFixtures.isNullOrEmpty()) fixtures = freshFixtures
    }

    // 0.91.x: الدمج بقى على Dispatchers.Default بفهرس للتاريخ — قبل كده كان
    // بيلف على كل الـfixtures ويفك تاريخ كل واحدة على الخيط الرئيسي كل دقيقة
    // (ومع كل تحديث بيانات) → تجميد متكرر حتى وإنت واقف في الإعدادات.
    var displayMatches by remember { mutableStateOf(matches) }
    LaunchedEffect(matches, fixtures) {
        displayMatches = withContext(Dispatchers.Default) {
            mergeDisplayMatches(matches, fixtures)
        }
    }

    // دليل الأندية (الشعارات والأسماء العربية) بيتحمّل مرة واحدة، والشاشات بتقرأ منه على طول.
    LaunchedEffect(Unit) {
        val clubs = RemoteData.clubs()
        if (!clubs.isNullOrEmpty()) ClubDirectory.load(clubs)
    }

    // 0.25.0: بعد أول تشغيل بنزّل كل ملفات البيانات الأساسية مرة واحدة في الخلفية
    // (بحد أقصى 3 طلبات في نفس الوقت) عشان التطبيق يبقى كامل من غير نت بعد كده.
    LaunchedEffect(RefreshBus.tick) {
        RemoteData.prefetch()
    }

    // 0.26.0: ملخص الصباح — بيجدول نفسه (أو بيتلغى) مع كل تغيير للمفتاح أو الساعة.
    LaunchedEffect(
        SaqoulaSettings.state.morningBriefEnabled,
        SaqoulaSettings.state.morningBriefHour,
    ) {
        MorningBrief.schedule(context)
    }

    // تنبيهات الأذان: بنجيب مواقيت النهارده وبكرة وبعده (المدينة من الإعدادات) ونجدولهم.
    // بتتنادى كمان لما المدينة تتغير. منبّه منتصف الليل بيكمّل الجدولة من المخزون.
    LaunchedEffect(SaqoulaSettings.state.cityIndex) {
        PrayerAlerts.syncFromNetwork(context, SaqoulaSettings.state.city)
        PrayerAdhan.schedule(context)
    }

    // 0.65.0: أي تغيير في إعدادات الصلوات بيعيد جدولة التنبيهات على طول.
    LaunchedEffect(PrayerSettings.state) {
        PrayerAdhan.schedule(context)
    }

    // 0.65.0: دورة تحديث البيانات (15/30/60 دقيقة) والتحديث اللحظي (كل 20/30/60 ثانية).
    // 0.90.29: بتقف وهي في الخلفية (توفير بطارية ونت على 1GB).
    val appForeground by LiveTicks.foreground.collectAsState()
    LaunchedEffect(
        AppPrefs.state.refreshMinutes,
        AppPrefs.state.liveEnabled,
        AppPrefs.state.liveSeconds,
        appForeground,
    ) {
        if (!appForeground) return@LaunchedEffect
        val live = AppPrefs.state.liveEnabled
        val seconds = AppPrefs.state.liveSeconds
        val minutes = AppPrefs.state.refreshMinutes
        while (true) {
            delay(if (live) seconds * 1_000L else minutes * 60_000L)
            RefreshBus.request()
        }
    }

    // ضغطة على إشعار مباراة: بنفتح صفحة التفاصيل أول ما المباراة تبقى في القايمة.
    val pendingMatch = PendingNavigation.matchKey
    LaunchedEffect(pendingMatch, matches) {
        if (pendingMatch == null) return@LaunchedEffect
        if (matches.any { matchKeyOf(it) == pendingMatch }) {
            pushScreen(Screen.MatchDetails(pendingMatch))
            PendingNavigation.matchKey = null
        } else if (MatchAlerts.isFixtureKey(pendingMatch)) {
            // 0.29.0: ضغطة على إشعار مباراة من «كل المباريات» بتفتح صفحتها هي.
            pushScreen(Screen.FixtureDetails(pendingMatch))
            PendingNavigation.matchKey = null
        }
    }

    // 0.55.0: كارت المباراة من الرئيسية بيفتح الصفحة الغنية لو فيه مباراة مطابقة في «كل المباريات».
    val openMatch: (ClubMatch) -> Unit = { match ->
        val twin = matchingFixture(fixtures, match)
        pushScreen(
            if (twin != null) {
                Screen.FixtureDetails(MatchAlerts.fixtureKey(twin))
            } else {
                Screen.MatchDetails(matchKeyOf(match))
            },
        )
    }

    // مسارات القائمة الجانبية: مفتاح واحد لكل شاشة.
    // 0.81.0: المشغل شاشة route مستقلة. 0.90.16: أي «شاهد» من أي شاشة بيزق المشغل
    // فوق الشاشة الحالية في شريط الرجوع؛ الرجوع بينزل خطوة واحدة لنفس الشاشة.
    val audioOpenRequest = AudioPlayback.openRequest
    LaunchedEffect(audioOpenRequest) {
        if (audioOpenRequest > 0 && screen != Screen.AudioPlayer) {
            pushScreen(Screen.AudioPlayer)
        }
    }
    val playerRequest = PlayerLaunch.request
    LaunchedEffect(playerRequest) {
        if (playerRequest != null) {
            PlayerLaunch.active = playerRequest
            PlayerLaunch.request = null
            pushScreen(Screen.Player)
        }
    }

    val openRoute: (String) -> Unit = { route ->
        val trimmed = route.trim()
        val target: Screen? = when {
            trimmed.startsWith("fixture/") -> {
                val key = trimmed.removePrefix("fixture/").trim()
                if (key.isBlank()) null else Screen.FixtureDetails(key)
            }
            trimmed.startsWith("match/") -> {
                val key = trimmed.removePrefix("match/").trim()
                if (key.isBlank()) null else Screen.MatchDetails(key)
            }
            else -> when (trimmed) {
            "apps" -> Screen.AllApps
            "favorites" -> Screen.Favorites
            "matches" -> Screen.Matches
            "standings" -> Screen.Standings
            "scorers" -> Screen.TopScorers
            "goals" -> Screen.GoalsAssists
            "news" -> Screen.News
            "media" -> Screen.Media
            "media_content" -> Screen.MediaContent
            "iptv" -> Screen.Iptv
            "platforms" -> Screen.Platforms
            "channels" -> Screen.Channels("")
            "quran" -> Screen.Quran
            "radio" -> Screen.Radio
            "athkar" -> Screen.Athkar
            "weather" -> Screen.Weather
            "ibtihalat" -> Screen.Ibtihalat
            "ebtihalat" -> Screen.Ibtihalat
            // 0.64.0: مسارات شاشات الصوت التانية — كانت بترجع null فالضغطة مالهاش أثر.
            "reciters" -> Screen.Reciters
            "waaz" -> Screen.Waaz
            // 0.90.3: «المشغل الصوتي» اتشال من الدرج — بيفتح من جوه شاشات الدين بس
            // (AudioPlayback.requestOpenPlayer)، فمفيش مسار مباشر ليه من openRoute.
            "settings" -> Screen.Settings
            "prayer" -> Screen.PrayerSettings()
            "diagnostics" -> Screen.Diagnostics
            "about" -> Screen.About
            else -> null
            }
        }
        if (target != null) {
            // 0.90.16: أي مسار بيتزق فوق الحالي، والرجوع بيرجع للشاشة اللي فتحته.
            pushScreen(target)
        }
    }

    // انتقال ناعم بين الشاشات: fade + slide 220ms (صفر لما الحركة متقفلة من الإعدادات أو النظام).
    // 0.58.0: زرار الرجوع — مسار واحد بيغطي كل الشاشات بنفس هدف onBack بتاع كل
    // واحدة منها (والشاشات اللي عندها BackHandler خاص بيها بتاخد الأولوية وبتشتغل
    // زي ما هي). على الرئيسية مفيش خروج فجائي: رسالة «اضغط رجوع تاني للخروج»،
    // والخروج بضغطة تانية خلال ثانيتين.
    val backStamp = remember { longArrayOf(0L) }
    // 0.90.16: رجوع واحد = خطوة واحدة بس في شريط الرجوع. مفيش قفز للرئيسية.
    val goBack: () -> Unit = {
        if (screenStack.size > 1) {
            backStamp[0] = 0L
            val leaving = screenStack.lastOrNull()
            if (leaving is Screen.Player) PlayerLaunch.active = null
            screenStack = screenStack.dropLast(1)
        } else {
            val now = System.currentTimeMillis()
            if (now - backStamp[0] in 1..EXIT_BACK_WINDOW_MS) {
                backStamp[0] = 0L
                // 0.84.0: لو التطبيق هو لانشر التلفزيون، الرجوع على الرئيسية مبيخرجوش منه.
                if (HomeLauncher.isDefaultHome) {
                    Toast.makeText(context, "Espi TV شاشتك الرئيسية — مفيش خروج بالرجوع", Toast.LENGTH_SHORT).show()
                } else {
                    (context as? Activity)?.finish()
                }
            } else {
                backStamp[0] = now
                Toast.makeText(context, EXIT_BACK_HINT, Toast.LENGTH_SHORT).show()
            }
        }
    }
    // 0.90.16: قفل المشغل بيرجع للشاشة اللي فتحته بالظبط (pop واحد).
    val closePlayer: () -> Unit = {
        PlayerLaunch.active = null
        if (screenStack.lastOrNull() is Screen.Player) {
            screenStack = screenStack.dropLast(1)
        }
    }
    BackHandler { goBack() }

    val navEntry = NavEntry(
        index = screenStack.lastIndex,
        screen = screenStack.lastOrNull() ?: Screen.Home,
    )
    // 0.90.24: أول فوكس في كل شاشة + أسهم فوق/تحت تحرّك الفوكس أو تسكرول القايمة.
    val focusManager = LocalFocusManager.current
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(navEntry) {
        delay(90L)
        runCatching { rootFocus.requestFocus() }
        delay(40L)
        // شاشة الإعدادات بتطلب الفوكس لبندها الأول بنفسها — ما ننافسهاش
        // عشان الفوكس ما يقفز لصف تاني أثناء فتح الإعدادات.
        if (navEntry.screen is Screen.Settings) return@LaunchedEffect
        val movedNext = runCatching { focusManager.moveFocus(FocusDirection.Next) }.getOrDefault(false)
        if (!movedNext) {
            val movedDown = runCatching { focusManager.moveFocus(FocusDirection.Down) }.getOrDefault(false)
            if (!movedDown) runCatching { focusManager.moveFocus(FocusDirection.Enter) }
        }
    }
    Box(modifier = Modifier.fillMaxSize().tvRootNavigation(focusManager, rootFocus)) {
    AnimatedContent(
        targetState = navEntry,
        transitionSpec = {
            val duration = if (reducedMotion) 0 else SaqoulaMotion.l
            val enter = fadeIn(
                animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
            ) + slideInHorizontally(
                animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
                initialOffsetX = { width -> width / 12 },
            )
            val exit = fadeOut(
                animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
            ) + slideOutHorizontally(
                animationSpec = tween(durationMillis = duration, easing = SaqoulaEase.standard),
                targetOffsetX = { width -> -width / 12 },
            )
            enter togetherWith exit
        },
        label = "screenTransition",
    ) { entry ->
        val current = entry.screen
        // 0.90.16: حالة كل شاشة محفوظة بمكانها في الشريط — الرجوع يرجّع نفس السكرول
        // والفلتر والتبويب بالظبط (نفس SaveableStateProvider لكل شاشة).
        screenStateHolder.SaveableStateProvider("${entry.index}:${screenStateKey(current)}") {
        when (current) {
            is Screen.Home -> HomeScreen(
                matches = displayMatches,
                onOpenRoute = openRoute,
                onOpenMatch = openMatch,
                onOpenNews = { pushScreen(Screen.News) },
                onOpenWeather = { pushScreen(Screen.Weather) },
                onOpenPrayerSettings = { prayer -> pushScreen(Screen.PrayerSettings(prayer)) },
            )

            is Screen.Matches -> MatchesScreen(
                matches = displayMatches,
                onOpenMatch = { match ->
                    pushScreen(Screen.MatchDetails(matchKeyOf(match)))
                },
                onOpenFixture = { fixture ->
                    pushScreen(Screen.FixtureDetails(MatchAlerts.fixtureKey(fixture)))
                },
                onBack = goBack,
                onOpenStandings = {
                    pushScreen(Screen.Standings)
                },
                onOpenGoals = {
                    pushScreen(Screen.GoalsAssists)
                },
            )

            is Screen.MatchDetails -> {
                val match = displayMatches.firstOrNull { matchKeyOf(it) == current.matchKey }
                if (match == null) {
                    LaunchedEffect(current.matchKey) {
                        val top = screenStack.lastOrNull()
                        if (top is Screen.MatchDetails && top.matchKey == current.matchKey) popScreen()
                    }
                } else {
                    MatchDetailsScreen(
                        match = match,
                        matches = matches,
                        onBack = goBack,
                        onOpenTeam = openTeam,
                    )
                }
            }

            is Screen.FixtureDetails -> FixtureDetailsScreen(
                fixtureKey = current.fixtureKey,
                onBack = goBack,
                onOpenChannels = { _ -> pushScreen(Screen.MatchChannels(current.fixtureKey)) },
            )

            is Screen.Standings -> StandingsScreen(
                onOpenTeam = openTeam,
                onBack = goBack,
            )

            is Screen.TopScorers -> TopScorersScreen(
                onBack = goBack,
            )

            is Screen.GoalsAssists -> GoalsAssistsScreen(
                onBack = goBack,
            )

            is Screen.Weather -> WeatherDetailScreen(
                onBack = goBack,
            )

            is Screen.TeamDetails -> TeamScreen(
                teamName = current.name,
                teamNameAr = current.nameAr.ifBlank { null },
                onBack = goBack,
            )

            is Screen.Favorites -> FavoritesScreen(
                matches = displayMatches,
                onOpenMatch = { match ->
                    pushScreen(Screen.MatchDetails(matchKeyOf(match)))
                },
                onBack = goBack,
            )

            is Screen.News -> NewsScreen(
                onBack = goBack,
                onOpenArticle = { item ->
                    val link = item.link
                    if (link != null) pushScreen(Screen.Article(item.title, link))
                },
            )

            is Screen.Article -> ArticleScreen(
                title = current.title,
                link = current.link,
                onBack = goBack,
            )

            is Screen.Media -> MediaScreen(
                onBack = goBack,
                onOpenMediaContent = { pushScreen(Screen.MediaContent) },
            )

            is Screen.MediaContent -> com.saqoula.tv.ui.MediaContentScreen(
                onBack = goBack,
            )

            is Screen.Quran -> QuranScreen(
                onBack = goBack,
                onOpenRadios = { pushScreen(Screen.Radio) },
            )

            is Screen.Radio -> RadioScreen(
                onBack = goBack,
                onOpenQuran = { pushScreen(Screen.Quran) },
            )

            is Screen.Athkar -> AthkarScreen(
                onBack = goBack,
            )

            is Screen.Ibtihalat -> IbtihalatScreen(
                onBack = goBack,
            )

            // 0.64.0: شاشات الصوت المستقلة بتفتح على المشغّل المشترك نفسه،
            // وشريط التنقل بينهم بيعدي على نفس المسارات.
            is Screen.Reciters -> RecitersScreen(
                onBack = goBack,
                onOpenRoute = openRoute,
            )

            is Screen.Waaz -> WaazScreen(
                onBack = goBack,
                onOpenRoute = openRoute,
            )

            is Screen.AllApps -> AllAppsScreen(
                onBack = goBack,
            )

            is Screen.Iptv -> IptvScreen(
                onBack = goBack,
            )

            is Screen.About -> AboutScreen(
                onBack = goBack,
            )

            is Screen.Platforms -> PlatformsScreen(
                onBack = goBack,
            )

            is Screen.Channels -> ChannelsScreen(
                initialFilter = current.matchChannel,
                onBack = goBack,
            )

            is Screen.AudioPlayer -> AudioPlayerScreen(
                onBack = goBack,
                onOpenRoute = openRoute,
            )

            // 0.81.0: المشغل شاشة كاملة من الحافة للحافة — مفيش Dialog ولا حواف.
            // 0.90.16: لو اتقفل أو مفيش قناة شغالة، بنرجع بالـpop للشاشة اللي فتحته.
            is Screen.Player -> {
                val playing = PlayerLaunch.active
                if (playing == null) {
                    LaunchedEffect(Unit) {
                        if (screenStack.lastOrNull() is Screen.Player) popScreen()
                    }
                } else {
                    TvPlayerScreen(
                        title = playing.title,
                        subtitle = playing.subtitle,
                        url = playing.url,
                        isLive = playing.isLive,
                        closeLabel = playing.closeLabel,
                        subtitleUrl = playing.subtitleUrl,
                        sources = playing.sources,
                        onOpenIptv = null,
                        onClose = closePlayer,
                    )
                }
            }

            is Screen.Settings -> SettingsScreen(
                onBack = goBack,
                onOpenDiagnostics = { pushScreen(Screen.Diagnostics) },
                onOpenIptv = { pushScreen(Screen.Iptv) },
                onOpenAbout = { pushScreen(Screen.About) },
                onOpenHomeSetup = { pushScreen(Screen.HomeSetup) },
                onOpenIslandTest = { pushScreen(Screen.IslandTest) },
            )

            is Screen.PrayerSettings -> {
                val target = current.prayer
                if (target.isNullOrBlank()) {
                    PrayerSettingsScreen(onBack = goBack)
                } else {
                    PrayerEditorScreen(prayer = target, onBack = goBack)
                }
            }

            is Screen.HomeSetup -> HomeSetupScreen(
                onBack = goBack,
            )

            is Screen.IslandTest -> IslandTestScreen(
                onBack = goBack,
            )

            is Screen.MatchChannels -> MatchChannelsScreen(
                fixtureKey = current.fixtureKey,
                onBack = goBack,
            )

            is Screen.Diagnostics -> DiagnosticsScreen(
                onBack = goBack,
            )
        }
        }
    }
        val readingScreen = screen is Screen.Quran || screen is Screen.Reciters ||
            screen is Screen.Radio || screen is Screen.Ibtihalat || screen is Screen.Waaz ||
            screen is Screen.Athkar
        // 0.90.x: لما العزل ماسك العرض فوق كل التطبيقات، بنشيل الجزيرة الجوهرية عشان ما تتكررش.
        if (!IslandOverlay.attached && screen !is Screen.Player &&
            screen !is Screen.AudioPlayer && !readingScreen
        ) {
            SaqoulaIsland(onOpenRoute = openRoute, modifier = Modifier.zIndex(50f))
        }
        // 0.90.15: أول ما الـAPK ينزل في الخلفية بنطلب من المستخدم التثبيت.
        UpdateInstallPrompt()
    }
}


/** 0.90.15: نافذة «تحديث جاهز — تثبيت» أول ما النسخة الجديدة تنزل في الخلفية. */
@Composable
private fun UpdateInstallPrompt() {
    val context = LocalContext.current
    val status = Updater.status
    var dismissed by remember { mutableStateOf<String?>(null) }
    var canInstall by remember { mutableStateOf(Updater.canInstall(context)) }
    var note by remember { mutableStateOf<String?>(null) }
    val ready = status as? UpdateStatus.Ready
    val version = ready?.file?.name
        ?.removePrefix("saqoula-")
        ?.removeSuffix(".apk")
        .orEmpty()

    LaunchedEffect(status) {
        while (status is UpdateStatus.Ready) {
            canInstall = withContext(Dispatchers.IO) { Updater.canInstall(context) }
            delay(1_500L)
        }
    }

    if (ready == null || dismissed == version) return
    Dialog(onDismissRequest = { dismissed = version }) {
        Column(
            modifier = Modifier
                .background(CardNavy, RoundedCornerShape(16.dp))
                .border(1.dp, Gold, RoundedCornerShape(16.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "تحديث جاهز — تثبيت",
                color = Gold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "النسخة $version نزلت في الخلفية وجاهزة للتثبيت",
                color = SoftWhite,
                fontSize = 14.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PromptButton(
                    label = if (canInstall) "تثبيت" else "اسمح بالتثبيت",
                    primary = true,
                ) {
                    if (Updater.canInstall(context)) {
                        val error = Updater.install(context, ready.file)
                        if (error == null) dismissed = version else note = error
                    } else {
                        Updater.openInstallPermission(context)
                    }
                }
                PromptButton(label = "لاحقًا", primary = false) { dismissed = version }
            }
            note?.let { message ->
                Text(text = message, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun PromptButton(label: String, primary: Boolean, onAction: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .background(if (primary) Gold else CardNavyHigh, RoundedCornerShape(10.dp))
            .border(2.dp, if (focused) SoftWhite else Gold, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = if (primary) Color(0xFF0E1626) else SoftWhite,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
