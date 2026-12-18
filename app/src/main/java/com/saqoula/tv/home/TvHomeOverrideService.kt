package com.saqoula.tv.home

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.saqoula.tv.MainActivity

/**
 * 0.84.0: خدمة دخول بسيطة بيطلبها شاشة «Espi TV شاشتك الرئيسية» —
 * وجودها بيسمح للمستخدم يفعّلها من «إمكانية الدخول» وتظهر الخطوة ✓.
 *
 * 0.90.33: بقت شغّالة فعلًا — بتراقب النافذة الأمامية (typeWindowStateChanged)،
 * ولو التلفاز رجّع المستخدم لواجهته الأصلية (لانشر تاني) والشاشة الرئيسية بتاعتنا
 * مفعّلة وهي الافتراضية، بترجّعه لـEspi TV — مرة واحدة كل 10 ثواني بالكتير عشان ما تبقاش مزعجة.
 */
class TvHomeOverrideService : AccessibilityService() {

    private var lastReturnAt = 0L
    private var otherHomes: Set<String> = emptySet()
    private var homesScannedAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        scanHomes(force = true)
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val current = event ?: return
        if (current.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = current.packageName?.toString() ?: return
        // لو Espi TV نفسه اللي في المقدمة مفيش حاجة نعملها.
        if (pkg.equals(packageName, ignoreCase = true)) return
        // لو المستخدم وقّف الشاشة الرئيسية بتاعتنا (أو مش هي الافتراضية) نسيب جهازه في حاله.
        if (!HomeAliasManager.isEnabled(this)) return
        if (!HomeAliasManager.isDefaultHome(this)) return
        scanHomes(force = false)
        if (pkg !in otherHomes) return

        val now = SystemClock.elapsedRealtime()
        if (lastReturnAt != 0L && now - lastReturnAt < RETURN_THROTTLE_MS) return

        val brought = runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
                    )
                },
            )
        }.isSuccess
        if (!brought) {
            runCatching { performGlobalAction(GLOBAL_ACTION_HOME) }
        }
        lastReturnAt = now
    }

    private fun scanHomes(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - homesScannedAt < HOME_SCAN_MS) return
        homesScannedAt = now
        otherHomes = HomeAliasManager.otherHomePackages(this)
    }

    private companion object {
        const val RETURN_THROTTLE_MS = 10_000L
        const val HOME_SCAN_MS = 30_000L
    }
}
