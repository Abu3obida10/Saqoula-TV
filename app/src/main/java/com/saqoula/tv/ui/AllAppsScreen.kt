package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AppsRepository
import com.saqoula.tv.data.DeviceApp
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * شاشة «كل التطبيقات»: شبكة بكل تطبيقات الجهاز.
 *
 * 0.67.0 — من الحافة للحافة (هامش 8dp أفقي وبلا حشو رأسي)، الهيدر 44dp،
 * الشبكة weight(1f) بتاخد باقي الشاشة، والمربع بقى 104dp وأيقونته 48dp
 * والاسم 14sp عشان يتشاف من بعيد.
 */
@Composable
fun AllAppsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val apps = remember(attempt) { AppsRepository.launchableApps(context) }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val gridState = rememberLazyGridState()
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = FAITH_SIDE_PAD_DP.dp),
        ) {
CollapsibleBand(gridState = gridState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(FAITH_HEADER_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "كل التطبيقات",
                        color = Gold,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = "${apps.size} تطبيق على الجهاز",
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                    )
                }
                FaithBackButton(onBack = onBack)
            }
            }

            if (apps.isEmpty()) {
                TvEmptyState(
                    icon = "▦",
                    title = "مفيش تطبيقات ظاهرة لسه",
                    hint = "الجهاز مش معلن عن تطبيقات بتفتح من هنا — جرّب تحديث القايمة.",
                    actionLabel = "حدّث القايمة",
                    onAction = { attempt += 1 },
                    tech = "launchableApps • 0 تطبيق",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    state = gridState,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    items(items = apps, key = { app -> app.packageName }) { app ->
                        AppTile(
                            app = app,
                            onOpen = { AppsRepository.launch(context, app.packageName) },
                        )
                    }
                }
            }
        }
    }
}

private val TileHeight = 104.dp
private val TileIcon = SaqoulaSpace.S48

@Composable
private fun AppTile(app: DeviceApp, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(TileHeight)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = SaqoulaSpace.S4, vertical = SaqoulaSpace.S8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        val icon = app.icon
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = app.label,
                modifier = Modifier.size(TileIcon),
            )
        } else {
            Box(modifier = Modifier.size(TileIcon).background(Gold.copy(alpha = 0.2f), CircleShape))
        }
        Text(
            text = app.label,
            color = SoftWhite,
            fontSize = 14.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
