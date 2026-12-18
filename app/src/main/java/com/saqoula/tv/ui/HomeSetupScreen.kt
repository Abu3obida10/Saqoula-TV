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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.delay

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

    fun refresh(context: Context) {
        val app = context.applicationContext
        isDefaultHome = runCatching {
            defaultHomePackage(app)?.equals(app.packageName, ignoreCase = true) == true
        }.getOrDefault(false)
        overlayAllowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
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

    /** «إمكانية الدخول» — خدمة TvHomeOverrideService بتتفعّل من هنا. */
    fun requestAccessibility(context: Context): Boolean = firstReachable(
        context,
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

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

    var accessibility by remember {
        mutableStateOf(HomeLauncher.accessibilityEnabled(context))
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        HomeLauncher.refresh(context)
        accessibility = HomeLauncher.accessibilityEnabled(context)
    }

    // شاشات النظام مش بترجع نتيجة، فالفحص المستمر هو اللي بيخلي العلامات تتحدث لوحدها.
    LaunchedEffect(Unit) {
        while (true) {
            HomeLauncher.refresh(context)
            accessibility = HomeLauncher.accessibilityEnabled(context)
            delay(500L)
        }
    }

    val launch: (Intent) -> Boolean = { intent ->
        runCatching { roleLauncher.launch(intent) }.isSuccess
    }

    val listState = rememberLazyListState()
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
                        text = "3 خطوات: الشاشة الرئيسية، الرسم فوق التطبيقات، وخدمة الدخول",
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
                        hint = "فعّلها من «إمكانية الدخول» عشان زر الهوم يرجع لـEspi TV من أي مكان.",
                        actionLabel = "افتح إمكانية الدخول",
                        onAction = { HomeLauncher.requestAccessibility(context) },
                    )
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
                text = if (done) "✓ مفعّل" else "مش مفعّل",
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
