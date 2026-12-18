package com.saqoula.tv.home

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.saqoula.tv.MainActivity
import com.saqoula.tv.island.IslandOverlay

/**
 * 0.90.38: خدمة إمكانية الدخول اللي بتخلي زر الهوم في الريموت يرجّع لـEspi TV.
 * - بتفلتر ضغطة زرار الهوم نفسها (canRequestFilterKeyEvents + flagRequestFilterKeyEvents)
 *   وتستهلكها وتفتح MainActivity لو شاشة Espi TV الرئيسية مفعّلة والتطبيق مش في المقدمة.
 * - وبتراقب النافذة الأمامية: لو لانشر التلفاز أو أي HOME تاني طلع في المقدمة وقت ما
 *   شاشتنا الرئيسية مفعّلة، بترجّع Espi TV (مرة كل 4 ثواني بالكتير عشان مفيش loop).
 */
class TvHomeOverrideService : AccessibilityService() {

    private var lastReturnAt = 0L
    private var otherHomes: Set<String> = emptySet()
    private var homesScannedAt = 0L

    @Volatile
    private var lastForegroundPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        applyServiceInfo()
        scanHomes(force = true)
        // 0.90.x: الجزيرة فوق كل التطبيقات عن طريق إمكانية الدخول (بدون إذن إضافي).
        IslandOverlay.attachAsAccessibility(this)
    }

    /** 0.90.38: نأكد إعدادات الخدمة من الكود كمان (الحدثين + فلتر المفاتيح). */
    private fun applyServiceInfo() {
        val info = serviceInfo ?: return
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.notificationTimeout = 100
        info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = info
    }

    override fun onUnbind(intent: Intent?): Boolean {
        IslandOverlay.detach(IslandOverlay.TAG_ACCESSIBILITY)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        IslandOverlay.detach(IslandOverlay.TAG_ACCESSIBILITY)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    /** 0.90.38: زرار الهوم من الريموت يفتح Espi TV بدل لانشر التلفاز. */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return super.onKeyEvent(event)
        if (!enforceHome()) return super.onKeyEvent(event)
        // إحنا أصلاً في Espi TV — نسيب النظام يتصرف عادي، مفيش loop.
        if (isEspiInForeground()) return super.onKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) bringEspiToFront()
        // نستهلك الضغطة (down و up) عشان لانشر التلفاز ما يفتحش أصلاً.
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val current = event ?: return
        val pkg = current.packageName?.toString() ?: return
        if (current.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            lastForegroundPackage = pkg
        }
        if (current.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // لو Espi TV نفسه اللي في المقدمة مفيش حاجة نعملها.
        if (pkg.equals(packageName, ignoreCase = true)) return
        if (!enforceHome()) return
        if (!isOtherHomePackage(pkg)) return

        val now = SystemClock.elapsedRealtime()
        if (lastReturnAt != 0L && now - lastReturnAt < RETURN_THROTTLE_MS) return

        if (bringEspiToFront()) lastReturnAt = now
    }

    /**
     * شاشة Espi TV الرئيسية مفعّلة (زرار الإيقاف في الإعدادات مش موقّفها).
     * 0.90.38: بنعتمد على الـHOME alias المفعّل مش على isDefaultHome — على أندرويد 11
     * وعلب التلفزيون resolveActivity/package visibility ممكن يقولا إن الافتراضي هو
     * اللانشر الأصلي حتى لما Espi TV يكون مفعّل، وده كان بيخلي الخدمة ساكتة ومش بترجّع حاجة.
     */
    private fun enforceHome(): Boolean = HomeAliasManager.isEnabled(this)

    private fun isEspiInForeground(): Boolean {
        val active = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (!active.isNullOrBlank()) return active.equals(packageName, ignoreCase = true)
        return lastForegroundPackage?.equals(packageName, ignoreCase = true) == true
    }

    /** لانشر التلفاز أو أي HOME تاني غير Espi TV. */
    private fun isOtherHomePackage(pkg: String): Boolean {
        if (pkg.equals(packageName, ignoreCase = true)) return false
        if (pkg in otherHomes) return true
        return pkg in KNOWN_LAUNCHERS
    }

    private fun bringEspiToFront(): Boolean {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        }
        return runCatching { startActivity(intent) }.isSuccess
    }

    private fun scanHomes(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - homesScannedAt < HOME_SCAN_MS) return
        homesScannedAt = now
        otherHomes = HomeAliasManager.otherHomePackages(this)
    }

    private companion object {
        const val RETURN_THROTTLE_MS = 4_000L
        const val HOME_SCAN_MS = 30_000L
        val KNOWN_LAUNCHERS = setOf(
            "com.google.android.tvlauncher",
            "com.google.android.leanbacklauncher",
            "com.android.tv.launcher",
            "com.android.launcher",
            "com.android.launcher3",
            "com.amazon.tv.launcher",
        )
    }
}
