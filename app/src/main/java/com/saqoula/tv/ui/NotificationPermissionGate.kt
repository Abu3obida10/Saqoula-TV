package com.saqoula.tv.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.AlertStore
import com.saqoula.tv.alerts.SaqoulaNotifications
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay

/**
 * شاشة صغيرة بتظهر مرة واحدة بس أول ما التطبيق يفتح (أندرويد 13+):
 * بتشرح ليه محتاجين إذن الإشعارات وبتطلبه بشكل مؤدب.
 * لو المستخدم رفض، بنسجل إننا سألنا ومش بنسأل تاني خالص — وتقدر تفتحها من الإعدادات.
 */
@Composable
fun NotificationPermissionGate() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        AlertStore.markPermissionAsked(context)
        AlertStore.recordState(
            context,
            if (granted) AlertStore.STATE_GRANTED else AlertStore.STATE_DENIED,
        )
        visible = false
    }

    LaunchedEffect(Unit) {
        // بنستنى ثانية عشان الشاشة الأولى ترسم الأول، وبعدها نسأل لو لسه محتاجين.
        delay(1_200)
        if (!SaqoulaNotifications.permissionGranted(context) && !AlertStore.permissionAsked(context)) {
            visible = true
        }
    }

    LaunchedEffect(visible) {
        if (visible) runCatching { focusRequester.requestFocus() }
    }

    if (!visible) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(660.dp)
                .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold, RoundedCornerShape(SaqoulaRadius.M))
                .padding(SaqoulaSpace.S24),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Text(
                text = "خلي التطبيق ينبّهك",
                color = Gold,
                fontSize = SaqoulaType.title,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "عشان نبلّغك قبل المباراة اللي تختارها وبوقت كل صلاة، التطبيق محتاج إذن " +
                    "الإشعارات. مش هنطلب تاني لو رفضت، وتقدر تفتحها في أي وقت من إعدادات النظام.",
                color = SoftWhite,
                fontSize = SaqoulaType.caption,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12)) {
                ChipButton(
                    label = "تمام، فعّل الإشعارات",
                    selected = true,
                    modifier = Modifier.focusRequester(focusRequester),
                    onAction = { runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) } },
                )
                ChipButton(
                    label = "مش دلوقتي",
                    onAction = {
                        AlertStore.markPermissionAsked(context)
                        AlertStore.recordState(context, AlertStore.STATE_DENIED)
                        visible = false
                    },
                )
            }
        }
    }
}
