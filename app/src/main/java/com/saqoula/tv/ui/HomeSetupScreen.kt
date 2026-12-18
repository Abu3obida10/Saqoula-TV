package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.home.HomeAliasManager
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 0.84.0: حالة «Espi TV لانشر التلفزيون» — بتتفحص على طول وبتتقرا من الإعدادات
 * كـCompose state عشان أي شاشة تتحدث لحظيًا لما الحالة تتغير.
 */
object HomeLauncher {

    /** true = Espi TV هو اللانشر الافتراضي دلوقتي. */
    var isDefaultHome by mutableStateOf(false)
        private set

    /** true = صلاحية «الرسم فوق التطبيقات» مفعّلة. */
    var overlayAllowed by mutableStateOf(false)
        private set

    /** 0.90.27: true = خدمة «إمكانية الدخول» (TvHomeOverrideService) مفعّلة. */
    var accessibilityActive by mutableStateOf(false)
        private set

    /** 0.90.33: true = الـHOME alias بتاعنا مفعّل (ممكن يوقف من الإعدادات). */
    var homeAliasEnabled by mutableStateOf(true)
        private set

    fun refresh(context: Context) {
        val app = context.applicationContext
        isDefaultHome = runCatching {
            defaultHomePackage(app)?.equals(app.packageName, ignoreCase = true) == true
        }.getOrDefault(false)
        overlayAllowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
        accessibilityActive = accessibilityEnabled(app)
        homeAliasEnabled = HomeAliasManager.isEnabled(app)
    }

    /** 0.90.33: وقف الشاشة الرئيسية بتاعتنا بأمان (الـHOME alias بس، التطبيق نفسه يفضل). */
    fun disableHomeAlias(context: Context): Boolean {
        val ok = HomeAliasManager.setEnabled(context.applicationContext, false)
        refresh(context)
        return ok
    }

    /** 0.90.33: رجّع شاشة Espi TV الرئيسية تاني. */
    fun enableHomeAlias(context: Context): Boolean {
        val ok = HomeAliasManager.setEnabled(context.applicationContext, true)
        refresh(context)
        return ok
    }

    /** 0.90.33: true = مفيش لانشر تاني على الجهاز غير Espi TV. */
    fun isOnlyHome(context: Context): Boolean =
        HomeAliasManager.isOnlyHome(context.applicationContext)

    fun updateAccessibilityActive(value: Boolean) {
        if (accessibilityActive != value) accessibilityActive = value
    }

    /** مين اللانشر الافتراضي دلوقتي — بنقارن اسم الباكدج باسمنا. */
    fun defaultHomePackage(context: Context): String? = runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager
            .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
    }.getOrNull()

    /** هل خدمة الدخول بتاعتنا مفعّلة. */
    fun accessibilityEnabled(context: Context): Boolean = runCatching {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        enabled.split(':').any { it.startsWith(context.packageName, ignoreCase = true) }
    }.getOrDefault(false)

    /**
     * الطريقة الأولى: RoleManager.ROLE_HOME، وبعدها شاشة «التطبيقات الافتراضية»،
     * وبعدها «إعدادات الشاشة الرئيسية»، وبعدها إعدادات النظام — أي واحدة تفتح بنكمل.
     */
    fun requestHomeRole(context: Context, launch: (Intent) -> Boolean): Boolean {
        val role = runCatching {
            val manager = context.getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                manager.createRequestRoleIntent(RoleManager.ROLE_HOME)
            } else {
                null
            }
        }.getOrNull()
        if (role != null && launch(role)) return true
        return requestHomeFallback(context)
    }

    /** الطرق الاحتياطية لو RoleManager مش مدعوم على الجهاز. */
    fun requestHomeFallback(context: Context): Boolean = firstReachable(
        context,
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        Intent(Settings.ACTION_HOME_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    /** صلاحية الرسم فوق التطبيقات، وبعدها صفحة التطبيق لو شاشة الصلاحية مش موجودة. */
    fun requestOverlay(context: Context): Boolean {
        val packageUri = Uri.parse("package:" + context.packageName)
        return firstReachable(
            context,
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
    }

    /** 0.90.27: «إمكانية الدخول» — بتفتح على شاشة الخدمة نفسها لو النظام قبل، وبعدها القايمة العادية. */
    fun requestAccessibility(context: Context): Boolean {
        val component = context.packageName + "/com.saqoula.tv.home.TvHomeOverrideService"
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
            putExtra(Intent.EXTRA_COMPONENT_NAME, component)
        }
        val list = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            putExtra(Intent.EXTRA_COMPONENT_NAME, component)
        }
        return firstReachable(context, details, list, Intent(Settings.ACTION_SETTINGS))
    }

    /** أول شاشة موجودة على الجهاز بنفتحها؛ اللي مش موجودة بنتخطاها من غير ما يقع. */
    private fun firstReachable(context: Context, vararg intents: Intent): Boolean {
        for (intent in intents) {
            val opened = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (opened) return true
        }
        return false
    }
}

/**
 * 0.84.0: «Espi TV شاشتك الرئيسية» — 3 خطوات بحالة كل واحدة (✓ أخضر / زرار ذهبي)،
 * والشاشة بتعيد الفحص كل نص ثانية فبتوري ✓ أول ما المستخدم يرجع من شاشة النظام.
 */
@Composable
fun HomeSetupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onBack() }

    val accessibility = HomeLauncher.accessibilityActive

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        HomeLauncher.refresh(context)
    }

    // 0.90.30: مفيش فحص كل نص ثانية على خيط الواجهة — MainActivity.onResume بيعيد الفحص
    // لما نرجع من شاشات النظام، وrememberAccessibilityActive بتقرا الحالة في الخلفية.

    val launch: (Intent) -> Boolean = { intent ->
        runCatching { roleLauncher.launch(intent) }.isSuccess
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
CollapsibleBand(listState = listState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column {
                    Text(
                        text = "Espi TV شاشتك الرئيسية",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "3 خطوات: إمكانية الدخول، الشاشة الرئيسية، والرسم فوق التطبيقات",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                item {
                    SetupStepCard(
                        number = "★",
                        title = "تفعيل الشاشة الرئيسية / إمكانية الدخول",
                        done = accessibility,
                        doneText = "✓ مفعّلة",
                        notDoneText = "مش مفعّلة",
                        hint = "اختصار مباشر يفتح شاشة «إمكانية الدخول» — فعّل Espi TV (TvHomeOverrideService) من القايمة، وبعدها الشاشة الرئيسية تفضل ثابتة.",
                        actionLabel = "فتح إمكانية الدخول",
                        onAction = { HomeLauncher.requestAccessibility(context) },
                    )
                }
                item {
                    SetupStepCard(
                        number = "1",
                        title = "شاشتك الرئيسية",
                        done = HomeLauncher.isDefaultHome,
                        hint = "اختار Espi TV من القايمة اللي هتفتح. بعد كده زر الهوم في الريموت بيفتح التطبيق على طول.",
                        actionLabel = "فعّل الشاشة الرئيسية",
                        onAction = { HomeLauncher.requestHomeRole(context, launch) },
                    )
                }
                item {
                    SetupStepCard(
                        number = "2",
                        title = "الرسم فوق التطبيقات",
                        done = HomeLauncher.overlayAllowed,
                        hint = "عشان الجزيرة الديناميكية تظهر فوق أي تطبيق وفوق شاشة النظام، مش جوه التطبيق بس.",
                        actionLabel = "فعّل الصلاحية",
                        onAction = { HomeLauncher.requestOverlay(context) },
                    )
                }
                item {
                    SetupStepCard(
                        number = "3",
                        title = "خدمة الدخول",
                        done = accessibility,
                        doneText = "✓ مفعّلة",
                        notDoneText = "مش مفعّلة",
                        hint = "الخدمة دي بتخلي Espi TV يفضل الشاشة الرئيسية — بتفتحه تاني لو التلفاز رجّعك للنظام",
                        actionLabel = "تفعيل إمكانية الدخول",
                        onAction = { HomeLauncher.requestAccessibility(context) },
                    )
                }
                item {
                    HomeAliasCard()
                }
                item {
                    SetupStepCard(
                        number = "+",
                        title = "طرق احتياطية للشاشة الرئيسية",
                        done = HomeLauncher.isDefaultHome,
                        hint = "بعض أجهزة التلفزيون مابتدعمش RoleManager: الزرار ده بيجرب «التطبيقات الافتراضية» وبعدها «إعدادات الشاشة الرئيسية» وبعدها إعدادات النظام، واحدة ورا التانية.",
                        actionLabel = "جرّب الطرق التانية",
                        onAction = { HomeLauncher.requestHomeFallback(context) },
                    )
                }
            }
        }
    }
}

/** كارت خطوة واحدة: الرقم، العنوان، حالة ✓، الشرح، وزرار ذهبي. */
@Composable
private fun SetupStepCard(
    number: String,
    title: String,
    done: Boolean,
    doneText: String = "✓ مفعّل",
    notDoneText: String = "مش مفعّل",
    hint: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, if (done) Success else Line, shape)
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Text(
                text = number,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = title,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (done) doneText else notDoneText,
                color = if (done) Success else Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
        Text(
            text = hint,
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        ChipButton(label = actionLabel, onAction = onAction)
    }
}

/** 0.90.27: حالة خدمة «إمكانية الدخول» — بتتحدث كل ثانية عشان الشاشة تعرض ✓ مفعّلة. */
@Composable
fun rememberAccessibilityActive(): Boolean {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        // 0.90.30: قراءة إعدادات النظام مرة واحدة في الخلفية بدل كل ثانية على خيط الواجهة.
        val active = withContext(Dispatchers.IO) { HomeLauncher.accessibilityEnabled(context) }
        HomeLauncher.updateAccessibilityActive(active)
    }
    return HomeLauncher.accessibilityActive
}

/**
 * 0.90.27: الاختصار البارز لتفعيل الشاشة الرئيسية / إمكانية الدخول.
 * لو الخدمة مش مفعّلة بيعرض زر ذهبي بيفتح شاشة «إمكانية الدخول» على طول،
 * ولو مفعّلة بيعرض ✓ مفعّلة.
 */
@Composable
fun AccessibilityShortcut(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = rememberAccessibilityActive(),
) {
    val context = LocalContext.current
    if (enabled) {
        Text(
            text = "✓ مفعّلة",
            color = Success,
            fontSize = if (compact) SaqoulaType.caption else SaqoulaType.body,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = modifier,
        )
        return
    }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Box(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) SoftWhite else Gold, shape)
            .border(2.dp, if (focused) SoftWhite else Gold, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { HomeLauncher.requestAccessibility(context) }
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 4.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (compact) "تفعيل إمكانية الدخول" else "تفعيل الشاشة الرئيسية / إمكانية الدخول",
            color = Color(0xFF0E1626),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
