package com.saqoula.tv.home

import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 0.90.33: التحكم في الـHOME alias بتاع التطبيق.
 * الشاشة الرئيسية بقت activity-alias (com.saqoula.tv.home.HomeAlias) منفصلة عن الـLAUNCHER،
 * فالمستخدم يقدر يوقفها ويرجع لانشر التلفاز الأصلي من غير ما التطبيق نفسه يختفي.
 */
object HomeAliasManager {

    const val ALIAS_NAME = "com.saqoula.tv.home.HomeAlias"

    fun component(context: Context): ComponentName =
        ComponentName(context.packageName, ALIAS_NAME)

    /** true = الـHOME alias مفعّل (أو حالته الافتراضية من المانيفست). */
    fun isEnabled(context: Context): Boolean = runCatching {
        val manager = context.packageManager
        when (manager.getComponentEnabledSetting(component(context))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            else -> manager.getActivityInfo(component(context), 0).enabled
        }
    }.getOrDefault(true)

    /** بيعطل/بيفعّل الـHOME alias من غير ما يقتل التطبيق. */
    fun setEnabled(context: Context, enabled: Boolean): Boolean = runCatching {
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(
            component(context),
            state,
            PackageManager.DONT_KILL_APP,
        )
        true
    }.getOrDefault(false)

    /** true = Espi TV هو اللانشر الافتراضي دلوقتي. */
    fun isDefaultHome(context: Context): Boolean = runCatching {
        // 0.90.38: RoleManager (ROLE_HOME) أدق على أندرويد 10+ لو متاح.
        val roleHeld = runCatching {
            val manager = context.getSystemService(RoleManager::class.java)
            manager != null &&
                manager.isRoleAvailable(RoleManager.ROLE_HOME) &&
                manager.isRoleHeld(RoleManager.ROLE_HOME)
        }.getOrDefault(false)
        if (roleHeld) return@runCatching true
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager
            .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.equals(context.packageName, ignoreCase = true) == true
    }.getOrDefault(false)

    /** أسماء الباكدجات التانية اللي عندها شاشة رئيسية (HOME) على الجهاز. */
    fun otherHomePackages(context: Context): Set<String> = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager
            // 0.90.38: من غير MATCH_DEFAULT_ONLY عشان كل اللانشرات تظهر مش الافتراضي بس.
            .queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .filter { !it.equals(context.packageName, ignoreCase = true) }
            .toSet()
    }.getOrDefault(emptySet())

    /** true = مفيش أي لانشر تاني على الجهاز غير Espi TV. */
    fun isOnlyHome(context: Context): Boolean = otherHomePackages(context).isEmpty()

    /** يفتح شاشة اختيار الشاشة الرئيسية في النظام (HOME_SETTINGS وبعدها البدائل). */
    fun openSystemHomeSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_HOME_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (intent in candidates) {
            val opened = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (opened) return true
        }
        return false
    }
}
