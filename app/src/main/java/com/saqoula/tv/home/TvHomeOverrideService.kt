package com.saqoula.tv.home

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 0.84.0: خدمة دخول بسيطة بيطلبها شاشة «Espi TV شاشتك الرئيسية» —
 * وجودها بيسمح للمستخدم يفعّلها من «إمكانية الدخول» وتظهر الخطوة ✓.
 */
class TvHomeOverrideService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
