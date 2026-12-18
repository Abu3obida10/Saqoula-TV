package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

/** 0.90.33: شرح خدمة إمكانية الدخول بالنص المطلوب. */
const val HOME_ACCESSIBILITY_EXPLANATION =
    "الخدمة دي بتخلي Espi TV يفضل الشاشة الرئيسية — بتفتحه تاني لو التلفاز رجّعك للنظام"

/**
 * 0.90.33: كارت «الشاشة الرئيسية والرجوع لانشر التلفاز» — بيظهر في الإعدادات
 * وفي شاشة «Espi TV شاشتك الرئيسية».
 * - «إيقاف الشاشة الرئيسية والرجوع لانشر التلفاز»: بيعرض تأكيد (وتأكيد إضافي لو
 *   Espi TV هو اللانشر الوحيد المتاح)، وبعدها بيعطّل الـHOME alias ويفتح شاشة
 *   اختيار الشاشة الرئيسية في النظام.
 * - «رجّعني لانشر Espi»: بيفعّل الـHOME alias تاني.
 */
@Composable
fun HomeAliasCard(modifier: Modifier = Modifier, onNote: (String?) -> Unit = {}) {
    val context = LocalContext.current
    val enabled = HomeLauncher.homeAliasEnabled
    var confirming by remember { mutableStateOf(false) }
    var onlyHome by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, if (enabled) Line else Gold, shape)
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        Text(
            text = "الشاشة الرئيسية والرجوع لانشر التلفاز",
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = HOME_ACCESSIBILITY_EXPLANATION,
            color = Muted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (enabled) {
                "شاشة Espi TV الرئيسية: مفعّلة"
            } else {
                "شاشة Espi TV الرئيسية: متوقفة — التلفاز رجع للانشر الأصلي"
            },
            color = if (enabled) Success else Gold,
            fontSize = SaqoulaType.caption,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when {
            confirming -> {
                Text(
                    text = if (onlyHome) {
                        "Espi TV هو اللانشر الوحيد المتاح على الجهاز — لو وقفته ممكن متلاقيش شاشة رئيسية بديلة. متأكد؟"
                    } else {
                        "هيتوقف Espi TV كلانشر وتفتح قائمة الشاشة الرئيسية عشان تختار لانشر التلفاز. متأكد؟"
                    },
                    color = SoftWhite,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    ChipButton(
                        label = if (onlyHome) "أيوه، أوقفه رغم كده" else "أيوه، أوقفها",
                        onAction = {
                            confirming = false
                            if (HomeLauncher.disableHomeAlias(context)) {
                                onNote("اتقفلت شاشة Espi TV الرئيسية — اختار لانشر التلفاز من القايمة")
                                HomeAliasManager.openSystemHomeSettings(context)
                            } else {
                                onNote("مقدرتش أوقف الشاشة الرئيسية")
                            }
                        },
                    )
                    ChipButton(label = "إلغاء", onAction = { confirming = false })
                }
            }
            enabled -> {
                ChipButton(
                    label = "إيقاف الشاشة الرئيسية والرجوع لانشر التلفاز",
                    onAction = {
                        onlyHome = HomeLauncher.isOnlyHome(context)
                        confirming = true
                    },
                )
            }
            else -> {
                ChipButton(
                    label = "رجّعني لانشر Espi",
                    onAction = {
                        if (HomeLauncher.enableHomeAlias(context)) {
                            onNote("لانشر Espi رجع مفعّل — اختار Espi TV من قايمة الشاشة الرئيسية")
                            HomeAliasManager.openSystemHomeSettings(context)
                        } else {
                            onNote("مقدرتش أرجّع لانشر Espi")
                        }
                    },
                )
            }
        }
    }
}
