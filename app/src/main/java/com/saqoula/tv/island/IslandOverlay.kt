package com.saqoula.tv.island

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.saqoula.tv.data.FavoritesRepository
import com.saqoula.tv.data.IslandAlert
import com.saqoula.tv.data.IslandEngine
import com.saqoula.tv.data.IslandFixture
import com.saqoula.tv.data.IslandFixtures
import com.saqoula.tv.data.IslandKind
import com.saqoula.tv.data.IslandPresenter
import com.saqoula.tv.data.IslandSettings
import com.saqoula.tv.data.LiveTicks
import com.saqoula.tv.data.MatchEventsFeed
import com.saqoula.tv.data.PrayerTimes
import com.saqoula.tv.data.SaqoulaSettings
import com.saqoula.tv.data.SeedRepository
import com.saqoula.tv.data.Weather
import com.saqoula.tv.data.WeatherRepository
import com.saqoula.tv.ui.HomeLauncher
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.PlayerNames
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 0.90.x: الجزيرة الديناميكية كطبقة على مستوى النظام (نافذة عزل فوق كل التطبيقات
 * وفوق HDMI 1 و 2). مصدر واحد للعرض:
 *  - لو خدمة «إمكانية الدخول» شغالة → TYPE_ACCESSIBILITY_OVERLAY (بدون أي إذن إضافي).
 *  - وإلا بصلاحية «الرسم فوق التطبيقات» → TYPE_APPLICATION_OVERLAY من خدمة أمامية.
 * ولما العزل يبقى شغال، العرض الجوهري في MainActivity بيتشال عشان ما يتكررش.
 */
object IslandOverlay {

    const val TAG_ACCESSIBILITY = "a11y"
    const val TAG_SERVICE = "overlay_service"

    private const val ISLAND_MAX_WIDTH_DP = 560f
    private const val ISLAND_WIDTH_FRACTION = 0.34f
    private const val ISLAND_TOP_GAP_DP = 6f
    private const val FIXTURES_REFRESH_MS = 5 * 60_000L
    private const val PRAYER_REFRESH_MS = 30 * 60_000L
    private const val EVENTS_REFRESH_MS = 2_000L
    private const val TICK_VISIBLE_MS = 1_000L
    private const val TICK_LIVE_MS = 1_000L
    private const val TICK_IDLE_MS = 20_000L

    /** true = العزل ماسك عرض الجزيرة دلوقتي (فالعرض الجوهري يتشال). */
    var attached by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ownerTag: String? = null
    private var ownerContext: Context? = null
    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var windowType: Int = 0
    private var job: Job? = null
    private var presenter = IslandPresenter()
    private var pillView: IslandPillView? = null
    private var windowAdded = false
    private var currentHeightDp = 0
    private var dwellMs = IslandSettings.DEFAULT_SECONDS * 1_000L

    fun canShow(context: Context): Boolean {
        val app = context.applicationContext
        return HomeLauncher.accessibilityEnabled(app) ||
            runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
    }

    /** من MainActivity/Settings: بتشغّل النافذة المناسبة للحالة الحالية. */
    fun sync(context: Context) {
        val app = context.applicationContext
        val accessibility = runCatching { HomeLauncher.accessibilityEnabled(app) }.getOrDefault(false)
        val overlay = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        if (accessibility) {
            runCatching { app.stopService(Intent(app, IslandOverlayService::class.java)) }
            return
        }
        if (overlay) {
            runCatching {
                ContextCompat.startForegroundService(app, Intent(app, IslandOverlayService::class.java))
            }
        } else {
            runCatching { app.stopService(Intent(app, IslandOverlayService::class.java)) }
            shutdown(TAG_SERVICE)
        }
    }

    /** خدمة «إمكانية الدخول» بتبني النافذة من غير إذن الرسم فوق التطبيقات. */
    fun attachAsAccessibility(service: AccessibilityService) {
        runCatching { service.stopService(Intent(service, IslandOverlayService::class.java)) }
        attach(service, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, TAG_ACCESSIBILITY)
    }

    fun attach(context: Context, type: Int, tag: String): Boolean {
        if (ownerTag == tag && attached && ownerContext === context) return true
        if (ownerTag != null) shutdown(ownerTag!!)
        val app = context.applicationContext
        if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
            val allowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
            if (!allowed) return false
        }
        val wm = runCatching { context.getSystemService(WindowManager::class.java) }.getOrNull()
            ?: return false
        ownerTag = tag
        ownerContext = context
        appContext = app
        windowManager = wm
        windowType = type
        presenter = IslandPresenter()
        windowAdded = false
        pillView = null
        currentHeightDp = 0
        attached = true
        runCatching {
            SaqoulaSettings.load(app)
            IslandSettings.load(app)
        }
        dwellMs = IslandSettings.dwellMillis()
        runCatching {
            FavoritesRepository.load(app)
            PlayerNames.ensureLoaded(app)
            LiveTicks.start(app)
            LiveTicks.acquire()
            LiveTicks.setOverlayDemand(true)
        }
        startTicker()
        return true
    }

    fun detach(tag: String) {
        if (ownerTag == null || ownerTag != tag) return
        shutdown(tag)
    }

    private fun shutdown(tag: String) {
        if (ownerTag != null && ownerTag != tag) return
        job?.cancel()
        job = null
        removeWindow()
        runCatching {
            LiveTicks.setOverlayDemand(false)
            LiveTicks.release()
        }
        ownerTag = null
        ownerContext = null
        windowManager = null
        appContext = null
        presenter = IslandPresenter()
        if (attached) attached = false
    }

    private fun dwellMillis(): Long = IslandSettings.dwellMillis()

    private fun startTicker() {
        job?.cancel()
        job = scope.launch {
            val app = appContext ?: return@launch
            val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
            var fixtures: List<IslandFixture> = emptyList()
            var lastFixtures = 0L
            var lastPrayer = 0L
            var prayer: PrayerTimes? = runCatching { SeedRepository.prayerTimes(app) }.getOrNull()
            val weather: Weather? = runCatching { WeatherRepository.load(app) }.getOrNull()
            val weatherUntil = System.currentTimeMillis() + IslandEngine.WEATHER_WINDOW_MS
            var events: MatchEventsFeed? = null
            var lastEvents = 0L
            while (isActive && attached) {
                val screenOn = runCatching { power?.isInteractive ?: true }.getOrDefault(true)
                if (!screenOn) {
                    delay(1_000L)
                    continue
                }
                val nowMs = System.currentTimeMillis()
                if (fixtures.isEmpty() || nowMs - lastFixtures >= FIXTURES_REFRESH_MS) {
                    lastFixtures = nowMs
                    fixtures = runCatching { IslandFixtures.load(app) }.getOrDefault(fixtures)
                }
                if (nowMs - lastPrayer >= PRAYER_REFRESH_MS) {
                    lastPrayer = nowMs
                    val fresh = runCatching { RemoteData.prayerAt(SaqoulaSettings.state.city) }.getOrNull()
                    if (fresh != null) prayer = fresh
                }
                val ticks = LiveTicks.ticks.value.values.toList()
                val liveGameId = runCatching { IslandEngine.favoriteLiveGameId(fixtures, ticks) }.getOrNull()
                if (liveGameId != null) {
                    if (nowMs - lastEvents >= EVENTS_REFRESH_MS) {
                        lastEvents = nowMs
                        events = runCatching { RemoteData.matchEvents(liveGameId) }.getOrNull()
                    }
                } else {
                    events = null
                }
                val alerts = runCatching {
                    IslandEngine.alerts(
                        context = app,
                        now = LocalDateTime.now(),
                        fixtures = fixtures,
                        ticks = ticks,
                        prayer = prayer,
                        weather = weather,
                        events = events,
                        weatherUntil = weatherUntil,
                    )
                }.getOrDefault(emptyList())
                dwellMs = IslandSettings.dwellMillis()
                presenter.update(alerts, nowMs, dwellMs)
                render(presenter.visible, presenter.current)
                val delayMs = when {
                    presenter.visible -> TICK_VISIBLE_MS
                    liveGameId != null -> TICK_LIVE_MS
                    else -> TICK_IDLE_MS
                }
                delay(delayMs)
            }
        }
    }

    private fun render(show: Boolean, alert: IslandAlert?) {
        val wm = windowManager ?: return
        val owner = ownerContext ?: return
        if (show && alert != null) {
            // 0.90.53: الارتفاع بيتبع إعداد حجم الجزيرة (عادي 48/58dp · كبير ×1.18).
            val heightDp = kotlin.math.round(IslandSettings.heightDp(isLiveAlert(alert))).toInt()
            val view = pillView ?: IslandPillView(owner).also { pillView = it }
            view.setAlert(alert)
            if (windowAdded) {
                if (currentHeightDp != heightDp) {
                    currentHeightDp = heightDp
                    runCatching { wm.updateViewLayout(view, layoutParams(owner, heightDp)) }
                }
            } else {
                val params = layoutParams(owner, heightDp)
                val added = runCatching { wm.addView(view, params) }.isSuccess
                if (added) {
                    windowAdded = true
                    currentHeightDp = heightDp
                } else {
                    pillView = null
                    ownerTag?.let { shutdown(it) }
                }
            }
        } else if (windowAdded) {
            removeWindow()
        }
    }

    private fun removeWindow() {
        val wm = windowManager
        val view = pillView
        if (wm != null && view != null) {
            runCatching { wm.removeView(view) }
        }
        windowAdded = false
        pillView = null
        currentHeightDp = 0
    }

    private fun layoutParams(owner: Context, heightDp: Int): WindowManager.LayoutParams {
        val dm = owner.resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val screenDp = dm.widthPixels / density
        val widthDp = minOf(ISLAND_MAX_WIDTH_DP, screenDp * ISLAND_WIDTH_FRACTION)
        val params = WindowManager.LayoutParams(
            (widthDp * density).toInt().coerceAtLeast(1),
            (heightDp * density).toInt().coerceAtLeast(1),
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT,
        )
        params.gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
        params.y = (ISLAND_TOP_GAP_DP * density).toInt()
        params.title = "EspiIsland"
        runCatching {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        return params
    }

    private fun isLiveAlert(alert: IslandAlert): Boolean =
        alert.kind == IslandKind.GOAL || alert.kind == IslandKind.SUBSTITUTION
}
