package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn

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
 * 0.88.6: «قنوات المباراة» — كل القنوات اللي بتنقل الماتش ده بس (من fixtures.json -> channels)،
 * بالقمر والتردد والمعلق والمنصة، ومعاها زر «شاهد» لكل قناة (ChannelWatchRow).
 * اتشالت منها صفوف التنقّل الغلط اللي المتصفح سحبها من صفحات المواقع (المباريات ·
 * الفيديوهات · الأخبار · الترتيب · الانتقالات · الإعدادات …) والعدّاد بقى العدد الحقيقي.
 *
 * 0.90.30: الكارت بقى بعرض الشاشة كلها ويتمدّد لما القنوات قليلة (قناة واحدة = الكارت
 * واخد كل الارتفاع) ومفيش فراغ أزرق كبير، وتحته تفاصيل الماتش (الملعب · الحكم · الموعد)
 * وزر «شاهد» كبير.
 */

/** عناوين أقسام وتنقّل وحاجات مش قنوات خالص — مستخدمة في الشاشة والسكريبتات. */
internal val BlockedChannelLabels = setOf(
    "المباريات", "مباريات", "الفيديوهات", "فيديوهات", "الأخبار", "أخبار",
    "الترتيب", "ترتيب", "الانتقالات", "انتقالات", "البث المباشر", "من نحن",
    "اتصل بنا", "الرئيسية", "الإعدادات", "الأندية", "الأهداف", "النقاط",
    "فاز", "تعادل", "اكتشاف المزيد", "اشتر خرائط", "اقرأ أخبار الرياضة",
    "استكشف المدن", "اقرأ أدلة السفر", "اكتشف الثقافة", "آخر لقاءات جمعت الفريقين",
    "آخر 5 مباريات لكل فريق",
    "من اليمين: آخر مباراة · اضغط على الحرف لعرض التفاصيل",
    "Do Not Sell or Share My Personal Information", "Discover more", "More",
    "settings", "Settings",
)

internal fun isBlockedChannelLabel(raw: String?): Boolean {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return false
    if (text in BlockedChannelLabels) return true
    if (text.lowercase() in BlockedChannelLabels.map { it.lowercase() }) return true
    if (text.length <= 1) return true
    if (text.all { it.isDigit() || it == '.' || it == '-' || it == '/' || it == ' ' }) return true
    if (Regex("""\d{4}-\d{2}-\d{2}""").matches(text)) return true
    if (text.contains('·')) return true
    if (text.length > 60) return true
    if (text.startsWith("تقام مباراة")) return true
    // 0.90.24: أي قناة محكومة ميتة/مش حقيقية تتشال من العرض
    val lower = text.lowercase()
    val deadWords = listOf(
        "قناة ميتة", "ميتة", "ميت", "dead", "offline", "غير متاح", "متوقف",
        "مغلق", "محذوف", "لا يعمل", "not available", "unknown", "undefined",
    )
    if (deadWords.any { word -> lower.contains(word) }) return true
    if (Regex("(^|\\s)(ميت|ميتة|dead|offline)(\\s|$)").containsMatchIn(lower)) return true
    return false
}

/** قنوات الماتش الحقيقية بس: صفوف التنقّل والأرقام والتواريخ بتتشال قبل العرض. */
internal fun cleanMatchChannels(fixture: Fixture): List<MatchChannel> {
    val direct = fixture.channels.filter { channel ->
        val name = channel.name ?: channel.nameAr ?: channel.nameEn
        !name.isNullOrBlank() &&
            !isBlockedChannelLabel(name) &&
            !isBlockedChannelLabel(channel.nameAr) &&
            !isBlockedChannelLabel(channel.nameEn) &&
            !isBlockedChannelLabel(channel.commentator)
    }
    if (direct.isNotEmpty()) return dedupeMatchChannels(direct)
    val singleLabel = channelArabicLabel(fixture.channel) ?: cleanName(fixture.channelEn)
    if (isBlockedChannelLabel(fixture.channel) || isBlockedChannelLabel(singleLabel)) return emptyList()
    if (singleLabel.isNullOrBlank() && fixture.satellites.isEmpty()) return emptyList()
    return dedupeMatchChannels(
        listOf(
            MatchChannel(
                name = fixture.channel ?: singleLabel,
                nameAr = singleLabel,
                nameEn = fixture.channelEn,
                platform = fixture.platformAr ?: fixture.platform,
                commentator = fixture.commentator,
                satellites = fixture.satellites,
            )
        )
    )
}

/** مفتاح الدمج: الاسم المعروض (عربي/إنجليزي) بعد توحيد الشكل — نفس القناة تبقى سطر واحد. */
private fun channelMergeKey(channel: MatchChannel): String? {
    val candidates = listOfNotNull(
        cleanName(channel.nameAr),
        channelArabicLabel(channel.nameEn),
        channelArabicLabel(channel.name),
        cleanName(channel.nameEn),
        cleanName(channel.name),
    )
    val raw = candidates.firstOrNull { !it.isNullOrBlank() } ?: return null
    return raw.lowercase()
        .replace("beinsports", "bein sports")
        .replace("bein sport ", "bein sports ")
        .replace(Regex("\\b(hd|fhd|uhd)\\b"), "")
        .replace(Regex("[\\s\\-_]+"), " ")
        .trim()
        .ifBlank { null }
}

/** دمج القنوات المكررة بنفس الاسم (عربي/إنجليزي) في قناة واحدة مع كل أقمارها. */
internal fun dedupeMatchChannels(items: List<MatchChannel>): List<MatchChannel> {
    val merged = LinkedHashMap<String, MatchChannel>()
    for (channel in items) {
        val key = channelMergeKey(channel) ?: continue
        val existing = merged[key]
        if (existing == null) {
            merged[key] = channel
        } else {
            val satellites = (existing.satellites + channel.satellites)
                .filter { !it.sat.isNullOrBlank() || !it.tp.isNullOrBlank() }
                .distinctBy { "${it.sat.orEmpty()}|${it.tp.orEmpty()}" }
            merged[key] = existing.copy(
                name = existing.name ?: channel.name,
                nameAr = existing.nameAr ?: channel.nameAr,
                nameEn = existing.nameEn ?: channel.nameEn,
                platform = existing.platform ?: channel.platform,
                commentator = existing.commentator ?: channel.commentator,
                kind = existing.kind ?: channel.kind,
                satellites = satellites,
            )
        }
    }
    return merged.values.toList()
}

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

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val current = fixture
    val channels = remember(current?.gameId, current?.channel, current?.channels) {
        current?.let { cleanMatchChannels(it) }.orEmpty()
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
            CollapsibleBand(listState = listState) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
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
            }

            when {
                loading -> Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "بنجيب قنوات الماتش…",
                        color = Muted,
                        fontSize = 13.sp,
                    )
                }

                channels.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "القناة لسه مش معلنة — ارجع لصفحة المباراة",
                        color = Muted,
                        fontSize = 13.sp,
                    )
                }

                channels.size <= 3 -> Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    channels.forEachIndexed { index, channel ->
                        MatchChannelCard(
                            fixture = current,
                            index = index,
                            total = channels.size,
                            channel = channel,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                    contentPadding = PaddingValues(top = 0.dp),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    itemsIndexed(channels) { index, channel ->
                        MatchChannelCard(
                            fixture = current,
                            index = index,
                            total = channels.size,
                            channel = channel,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchChannelCard(
    fixture: Fixture?,
    index: Int,
    total: Int,
    channel: MatchChannel,
    modifier: Modifier = Modifier,
) {
    val isApp = channel.kind == "app"
    val label = (channel.name ?: channel.nameAr ?: channel.nameEn)?.trim().orEmpty()
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = modifier
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (total > 1) {
                    Text(
                        text = ltr("${index + 1}"),
                        color = Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Text(
                    text = label.ifBlank { "قناة الماتش" },
                    color = SoftWhite,
                    fontSize = if (total == 1) 22.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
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
                    fontSize = 12.sp,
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
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val matchInfo = matchInfoLines(fixture)
            if (matchInfo.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    matchInfo.forEach { line ->
                        Text(
                            text = line,
                            color = Gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        ChannelWatchBigButton(
            name = channel.name ?: label,
            nameEn = channel.nameEn,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        )
    }
}

/** تفاصيل الماتش تحت الكارت: الملعب · الحكم · الموعد — وأي حقل ناقص سطره يختفي. */
private fun matchInfoLines(fixture: Fixture?): List<String> {
    if (fixture == null) return emptyList()
    val out = ArrayList<String>()
    cleanName(fixture.venue)?.let { out.add(refLtr("الملعب: $it")) }
    cleanName(fixture.referee)?.let { out.add(refLtr("الحكم: $it")) }
    fixtureKickoffLine(fixture)?.let { out.add("الموعد: $it") }
    return out
}

private fun fixtureKickoffLine(fixture: Fixture): String? {
    val raw = fixture.kickoff?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return runCatching {
        val zoned = java.time.OffsetDateTime.parse(raw).inCairo()
        refLtr(matchFullFormat.format(zoned))
    }.getOrNull()
}
