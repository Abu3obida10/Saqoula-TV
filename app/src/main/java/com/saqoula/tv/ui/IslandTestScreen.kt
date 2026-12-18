package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.saqoula.tv.data.IslandTestAlert
import com.saqoula.tv.island.IslandOverlay
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.delay

/**
 * 0.90.x: شاشة تجربة الجزيرة — زرار «تجربة الجزيرة» بيشغّل هدف وهمي 45 ثانية
 * (صورة اللاعب والاسيست والدقيقة الحمراء) فوق كل التطبيقات، وبعدها ترجع الحالة الطبيعية.
 */
@Composable
fun IslandTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onBack() }
    var remaining by remember { mutableStateOf(IslandTestAlert.remainingMs()) }
    var refresh by remember { mutableStateOf(0) }
    val overlayAllowed = HomeLauncher.overlayAllowed
    val accessibility = HomeLauncher.accessibilityActive
    val overlayAttached = IslandOverlay.attached

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                HomeLauncher.refresh(context)
                IslandOverlay.sync(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refresh) {
        while (true) {
            remaining = IslandTestAlert.remainingMs()
            delay(500L)
        }
    }
    val testing = remaining > 0L
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column {
                    AutoSizeText(
                        text = "شاشة تجربة الجزيرة",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold
                    )
                    AutoSizeText(
                        text = "هدف وهمي 45 ثانية — وبعدها ترجع الحالة الطبيعية",
                        color = Muted,
                        fontSize = 10.sp
                    )
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                item {
                    TrialCard(title = "حالة الجزيرة فوق التطبيقات") {
                        Text(
                            text = when {
                                overlayAttached -> "✓ العزل شغال — الجزيرة هتظهر فوق كل التطبيقات"
                                accessibility -> "إمكانية الدخول مفعّلة — الجزيرة هتشتغل أول ما الخدمة تتوصل"
                                overlayAllowed -> "الصلاحية موجودة — الجزيرة هتشتغل أول ما التطبيق يتفتح"
                                else -> "محتاجة صلاحية «الرسم فوق التطبيقات» أو «إمكانية الدخول»"
                            },
                            color = if (overlayAttached || accessibility || overlayAllowed) Success else Live,
                            fontSize = SaqoulaType.body,
                            fontWeight = FontWeight.Bold,
                        )
                        if (!accessibility && !overlayAllowed) {
                            ChipButton(
                                label = "فعّل الرسم فوق التطبيقات",
                                onAction = { HomeLauncher.requestOverlay(context) },
                            )
                        }
                    }
                }
                item {
                    TrialCard(title = "تجربة الجزيرة") {
                        AutoSizeText(
                            text = "بيطلّع هدف وهمي لمباراة مفضلة: صورة اللاعب، الاسيست، الدقيقة الحمراء، والنتيجة — عشان تجرب شكل وحجم النص على التلفزيون من غير انتظار ماتش حقيقية.",
                            color = Muted,
                            fontSize = 10.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                            ChipButton(
                                label = if (testing) "التجربة شغالة — باقي ${remaining / 1000L} ث" else "تجربة الجزيرة",
                                selected = testing,
                                onAction = {
                                    IslandTestAlert.start()
                                    refresh += 1
                                    remaining = IslandTestAlert.remainingMs()
                                    IslandOverlay.sync(context)
                                },
                            )
                            ChipButton(
                                label = "إيقاف التجربة",
                                onAction = {
                                    IslandTestAlert.stop()
                                    remaining = 0L
                                    refresh += 1
                                },
                            )
                        }
                    }
                }
                item {
                    TrialCard(title = "إزاي تتأكد إنها فوق كل التطبيقات") {
                        AutoSizeText(
                            text = "شغّل التجربة، اخرج من Espi TV (زر الهوم أو افتح أي تطبيق تاني أو HDMI 1 و 2) وهتلاقي الجزيرة ظاهرة فوق أعلى الشاشة. بعد 45 ثانية بتختفي لوحدها وترجع الحالة الطبيعية.",
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrialCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
            .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
    ) {
        AutoSizeText(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.body,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}
