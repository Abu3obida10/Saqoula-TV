package com.saqoula.tv

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.alerts.PrayerAlerts
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.ClubDirectory
import com.saqoula.tv.data.ClubMatch
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.AllAppsScreen
import com.saqoula.tv.ui.AthkarScreen
import com.saqoula.tv.ui.FavoritesScreen
import com.saqoula.tv.ui.HomeScreen
import com.saqoula.tv.ui.IptvScreen
import com.saqoula.tv.ui.LocalReducedMotion
import com.saqoula.tv.ui.MatchDetailsScreen
import com.saqoula.tv.ui.MatchesScreen
import com.saqoula.tv.ui.NotificationPermissionGate
import com.saqoula.tv.ui.QuranScreen
import com.saqoula.tv.ui.RadioScreen
import com.saqoula.tv.ui.SettingsScreen
import com.saqoula.tv.ui.theme.SaqoulaEase
import com.saqoula.tv.ui.theme.SaqoulaFonts
import com.saqoula.tv.ui.theme.SaqoulaLook
import com.saqoula.tv.ui.theme.SaqoulaMotion
import com.saqoula.tv.ui.theme.SaqoulaTheme
import com.saqoula.tv.update.Updater

/**
 * الشاشة الحالية. الحالة محفوظة بـrememberSaveable عشان لو النظام قتل التطبيق
 * يرجع لنفس المكان، ومعاها مفتاح المباراة عشان صفحة التفاصيل تلاقي بياناتها تاني.
 */
sealed class Screen {
    data object Home : Screen()
    data object Mat具体hes : Screen()
    data class MatchDetails(val matchKey: String) : Screen()
    data object Favorites : Screen()
    data object Quran : Screen()
    data object Radio : Screen()
    data object Athkar : Screen()
    data object AllApps : Screen()
    data object Iptv : Screen()
    data object Settings : Screen()
}
