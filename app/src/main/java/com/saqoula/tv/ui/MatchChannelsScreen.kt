package com.saqoula.tv.ui

import androidx.compose.foundation.layout.PaddingValues

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.alerts.MatchAlerts
import com.saqoula.tv.data.Fixture
import com.saqoula.tv.data.MatchChannel
import com.saqoula.tv.data.cleanName
import com.saqoula.tv.net.RemoteData
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.84.0: «قنوات المباراة» — كل القنوات اللي بتنقل الماتش ده بس (من fixtures.json -> channels)،
 * بالقمر والتردد والمعلق والمنصة، ومعاها زر «شاهد» لكل قناة (ChannelWatchRow).
 * لو الماتش مالوش غير قناة واحدة في القناة الأساسية، بتظهر هي بالترددات بتاعتها.
 */
@Composable
fun MatchChannelsScreen(
    fixtureKey: String,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var fixture by remember(fixtureKey) { mutableStateOf<Fixture?>(null) }
    var loading by remember(fixtureKey) { mutableStateOf(true) }
    var attempt by remember(fixtureKey) { mutableStateOf(0) }

    LaunchedEffect(fixtureKey, attempt) {
        loading = true
        val found = runCatching {
            RemoteData.fixtures().orEmpty().firstOrNull { MatchAlerts.fixtureKey(it) == fixtureKey }
        }.getOrNull()
        fixture = found
        loading = false
    }

    val current = fixture
    val channels = remember(current?.gameId, current?.channel) {
        current?.let { channelsOf(it) }.orEmpty()
    }
    val matchTitle = current?.let { fx ->
        val home = cleanName(fx.homeAr) ?: fx.home
        val away = cleanName(fx.awayAr) ?: fx.away
        "$home × $away"
    }.orEmpty()

    Box(modifier = Modifier.fillMaxSize().background(DeepNavy)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "قنوات المباراة",
                        color = Gold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (matchTitle.isBlank()) {
                            "كل القنوات الناقلة للماتش ده"
                        } else {
                            "$matchTitle • ${ltr(channels.size.toString())} قناة"
                        },
                        color = Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                loading -> Text(
                    text = "بنجيب قنوات الماتش…",
                    color = Muted,
                    fontSize = 13.sp,
                )

                channels.isEmpty() -> Text(
                    text = "القناة لسه مش معلنة — ارجع لصفحة المباراة",
                    color = Muted,
                    fontSize = 13.sp,
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentPadding = PaddingValues(top = 0.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    itemsIndexed(channels) { index, channel ->
                        MatchChannelCard(index = index, channel = channel)
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchChannelCard(index: Int, channel: MatchChannel) {
    val isApp = channel.kind == "app"
    val label = channelArabicLabel(channel.name) ?: channel.nameAr ?: cleanName(channel.nameEn)
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (!label.isNullOrBlank()) {
            ChannelWatchRow(
                name = channel.name ?: label,
                nameEn = channel.nameEn,
                satellite = null,
            )
        }
        val details = listOfNotNull(
            cleanName(channel.commentator)?.let { "المعلق: $it" },
            cleanName(channel.platform)?.let { "المنصة: $it" } ?: if (isApp) "منصة" else null,
        ).joinToString(" · ")
        if (details.isNotBlank()) {
            Text(
                text = refLtr(details),
                color = SoftWhite,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        channel.satellites.forEach { satellite ->
            val line = listOfNotNull(satellite.sat, satellite.tp)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (line.isNotBlank()) {
                Text(
                    text = refLtr(line),
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (channel.satellites.isEmpty() && details.isBlank() && !isApp) {
            Text(
                text = "القمر والتردد لسه مش معلنين",
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

/** كل قنوات الماتش: قايمة channels من الداتا، أو القناة الأساسية وتردداتها لو القايمة فاضية. */
private fun channelsOf(fixture: Fixture): List<MatchChannel> {
    val direct = fixture.channels.filter { channel ->
        !channel.name.isNullOrBlank() || !channel.nameAr.isNullOrBlank() || !channel.nameEn.isNullOrBlank()
    }
    if (direct.isNotEmpty()) return direct
    val singleLabel = channelArabicLabel(fixture.channel) ?: cleanName(fixture.channelEn)
    if (singleLabel.isNullOrBlank() && fixture.satellites.isEmpty()) return emptyList()
    return listOf(
        MatchChannel(
            name = fixture.channel ?: singleLabel,
            nameAr = singleLabel,
            nameEn = fixture.channelEn,
            platform = fixture.platformAr ?: fixture.platform,
            commentator = fixture.commentator,
            satellites = fixture.satellites,
        )
    )
}
