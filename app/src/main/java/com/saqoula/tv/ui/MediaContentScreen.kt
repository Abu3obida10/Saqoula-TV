package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as listItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.saqoula.tv.data.MediaCatalog
import com.saqoula.tv.data.MediaCategory
import com.saqoula.tv.data.MediaContentRepository
import com.saqoula.tv.data.MediaEpisode
import com.saqoula.tv.data.MediaItem
import com.saqoula.tv.data.MediaStream
import com.saqoula.tv.data.PlayerSource
import com.saqoula.tv.data.RefreshBus
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.delay

/**
 * 0.92.2 — شاشة «أفلام ومسلسلات»: كتالوج المحتوى من Mood TV Firestore.
 *
 * - بتجيب docs/data/media_content.json أول ما تفتح (fetch على الفتح) + زرار تحديث + RefreshBus،
 *   وكل دقيقة بتتأكد لو الفهرس اتحدّث في الخلفية، والكاش على القرص بيشتغل أوفلاين.
 * - فوق: تبويبات النوع (الكل · أفلام · مسلسلات · أنمي) وتحتهم فئات المصدر.
 * - بوسترات في شبكة، والضغط على فيلم يشغّله على طول بالمشغل الداخلي (PlayerLaunch)،
 *   والضغط على مسلسل يفتح حلقاته (الموسم/الحلقة) وكل حلقة بتشغّل باختيار أفضل جودة.
 */
@Composable
fun MediaContentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<MediaCatalog?>(null) }
    var loading by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }
    var reloadSeq by remember { mutableIntStateOf(0) }
    var typeFilter by remember { mutableStateOf("all") }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<MediaItem?>(null) }

    val tick = RefreshBus.tick

    LaunchedEffect(tick, reloadSeq) {
        loading = catalog == null
        val force = reloadSeq > 0 || tick > 0 || catalog == null
        val loaded = MediaContentRepository.load(context, force)
        if (loaded != null) {
            catalog = loaded
            note = null
        } else if (catalog == null) {
            note = MediaContentRepository.lastError() ?: "مش قادر أجيب الفهرس"
        }
        loading = false
        RefreshBus.done()
    }

    // تحديث تلقائي هادي كل دقيقة طول ما الشاشة مفتوحة (أول تحميل بيحصل فوق على طول).
    LaunchedEffect(Unit) {
        while (true) {
            delay(15 * 60_000L)
            val fresh = MediaContentRepository.load(context, force = true) ?: continue
            val current = catalog
            if (current == null || current.updated != fresh.updated) {
                catalog = fresh
                loading = false
                note = null
            }
        }
    }

    BackHandler(enabled = selected != null) { selected = null }
    BackHandler(enabled = selected == null) { onBack() }

    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            val current = catalog
            val item = selected
            if (item != null && current != null) {
                MediaDetail(
                    item = item,
                    episodes = current.episodesBySeries[item.id].orEmpty(),
                    onBack = { selected = null },
                    onPlay = { title, subtitle, streams -> playMedia(title, subtitle, streams) },
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeepNavy)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    ) {
                        ChipButton(label = "رجوع", onAction = onBack)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "أفلام ومسلسلات",
                                color = Gold,
                                fontSize = SaqoulaType.title,
                                fontWeight = FontWeight.Bold,
                            )
                            AutoSizeText(
                                text = when {
                                    loading && current == null -> "بنجيب الفهرس…"
                                    current == null -> note ?: "الفهرس مش متاح"
                                    else -> {
                                        val upd = current.updated.replace("T", " ").removeSuffix("Z")
                                        "${current.items.size} عمل • ${current.episodeCount} حلقة • آخر تحديث $upd UTC"
                                    }
                                },
                                color = Muted,
                                fontSize = SaqoulaType.caption,
                            )
                        }
                        ChipButton(label = "تحديث", onAction = { reloadSeq += 1; MediaContentRepository.resetRemote() })
                    }

                    Spacer(Modifier.height(SaqoulaSpace.S8))

                    when {
                        loading && current == null -> TvLoadingState(
                            label = "بنجيب أفلام ومسلسلات…",
                            rows = 6,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        current == null -> EmptyCatalog(
                            title = "الفهرس مش متاح",
                            text = note ?: "مش قادر أجيب الفهرس دلوقتي — جرّب «تحديث»",
                            onRetry = { reloadSeq += 1; MediaContentRepository.resetRemote() },
                        )

                        else -> {
                            val typeLabel = when (typeFilter) {
                                "movie" -> "أفلام"
                                "series" -> "مسلسلات"
                                "anime" -> "أنمي"
                                else -> "الكل"
                            }
                            val types = listOf(
                                Triple("all", "الكل", current.items.size),
                                Triple("movie", "أفلام", current.movies),
                                Triple("series", "مسلسلات", current.series),
                                Triple("anime", "أنمي", current.anime),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                types.forEach { entry ->
                                    ChipButton(
                                        label = "${entry.second} ${entry.third}",
                                        selected = typeFilter == entry.first,
                                        onAction = {
                                            typeFilter = entry.first
                                            categoryFilter = null
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(SaqoulaSpace.S8))

                            val cats = current.categories.filter { cat ->
                                when (typeFilter) {
                                    "movie" -> cat.type == "movies"
                                    "series" -> cat.type == "series"
                                    "anime" -> cat.type == "animation"
                                    else -> true
                                }
                            }
                            if (cats.isNotEmpty()) {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                                ) {
                                    item {
                                        ChipButton(
                                            label = "كل الفئات",
                                            selected = categoryFilter == null,
                                            onAction = { categoryFilter = null },
                                        )
                                    }
                                    listItems(cats, key = { it.id }) { cat ->
                                        ChipButton(
                                            label = categoryLabel(cat),
                                            selected = categoryFilter == cat.id,
                                            onAction = {
                                                categoryFilter = if (categoryFilter == cat.id) null else cat.id
                                            },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(SaqoulaSpace.S8))
                            }

                            val filtered = current.items.filter { itm ->
                                val typeOk = when (typeFilter) {
                                    "movie" -> itm.kind == "movie"
                                    "series" -> itm.kind == "series"
                                    "anime" -> itm.kind == "anime"
                                    else -> true
                                }
                                val catOk = categoryFilter == null || itm.categoryId == categoryFilter
                                typeOk && catOk && itm.name.isNotBlank()
                            }

                            if (filtered.isEmpty()) {
                                EmptyCatalog(
                                    title = "مفيش محتوى في «$typeLabel»",
                                    text = "جرّب فئة تانية أو اضغط «تحديث»",
                                    onRetry = { reloadSeq += 1; MediaContentRepository.resetRemote() },
                                )
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 118.dp),
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                        top = 0.dp,
                                        bottom = SaqoulaSpace.S16,
                                    ),
                                ) {
                                    items(filtered, key = { it.id }) { content ->
                                        MediaPosterCard(
                                            item = content,
                                            episodeCount = current.episodesBySeries[content.id]?.size ?: 0,
                                            onClick = {
                                                val streams = content.streams
                                                if (content.kind == "movie" && streams.isNotEmpty()) {
                                                    playMedia(
                                                        content.name,
                                                        movieSubtitle(content),
                                                        streams,
                                                    )
                                                } else {
                                                    selected = content
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun movieSubtitle(item: MediaItem): String {
    val parts = ArrayList<String>()
    if (item.year.isNotBlank()) parts.add(item.year)
    if (item.genre.isNotBlank()) parts.add(item.genre)
    if (item.rating > 0.0) parts.add("★ ${item.rating}")
    return parts.joinToString(" · ")
}

private fun pickBestStream(streams: List<MediaStream>): MediaStream? {
    val order = listOf("1080p", "720p", "480p", "360p", "auto", "تلقائي")
    return streams.minByOrNull { stream ->
        val idx = order.indexOfFirst { it.equals(stream.quality, ignoreCase = true) }
        if (idx >= 0) idx else 50
    } ?: streams.firstOrNull()
}

private fun playMedia(title: String, subtitle: String?, streams: List<MediaStream>) {
    val best = pickBestStream(streams) ?: return
    PlayerLaunch.open(
        PlayerRequest(
            title = title,
            url = best.url,
            subtitle = subtitle,
            isLive = false,
            closeLabel = "رجوع",
            sources = streams.map { PlayerSource(it.quality, it.url) },
        ),
    )
}

@Composable
private fun MediaPosterCard(
    item: MediaItem,
    episodeCount: Int,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .clip(shape)
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(SaqoulaRadius.S))
                .background(DeepNavy),
            contentAlignment = Alignment.Center,
        ) {
            if (item.poster.isNotBlank()) {
                AsyncImage(
                    model = item.poster,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = item.name.take(1),
                    color = Gold,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (episodeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(4.dp)
                        .background(DeepNavy.copy(alpha = 0.82f), RoundedCornerShape(SaqoulaRadius.Xs))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "$episodeCount حلقة",
                        color = SoftWhite,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        AutoSizeText(
            text = item.name,
            color = if (focused) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        AutoSizeText(
            text = listOfNotNull(
                item.year.takeIf { it.isNotBlank() },
                item.rating.takeIf { it > 0.0 }?.let { "★ $it" },
            ).joinToString(" "),
            color = Muted,
            fontSize = 9.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MediaDetail(
    item: MediaItem,
    episodes: List<MediaEpisode>,
    onBack: () -> Unit,
    onPlay: (String, String?, List<MediaStream>) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepNavy.copy(alpha = 0.94f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            ChipButton(label = "رجوع", onAction = onBack)
            AutoSizeText(
                text = item.name,
                color = Gold,
                fontSize = SaqoulaType.title,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (item.kind == "movie" && item.streams.isNotEmpty()) {
                ChipButton(
                    label = "تشغيل",
                    selected = true,
                    onAction = { onPlay(item.name, movieSubtitle(item), item.streams) },
                )
            }
        }
        Spacer(Modifier.height(SaqoulaSpace.S8))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
        ) {
            Box(
                modifier = Modifier
                    .width(132.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(SaqoulaRadius.M))
                    .background(CardNavy)
                    .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M)),
                contentAlignment = Alignment.Center,
            ) {
                if (item.poster.isNotBlank()) {
                    AsyncImage(
                        model = item.poster,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(item.name.take(1), color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                val info = listOfNotNull(
                    item.year.takeIf { it.isNotBlank() },
                    item.genre.takeIf { it.isNotBlank() },
                    item.rating.takeIf { it > 0.0 }?.let { "التقييم ★ $it" },
                    if (episodes.isNotEmpty()) "${episodes.size} حلقة" else null,
                    item.language.takeIf { it.isNotBlank() }?.let { "اللغة: $it" },
                ).joinToString(" · ")
                if (info.isNotBlank()) {
                    AutoSizeText(
                        text = info,
                        color = Gold,
                        fontSize = SaqoulaType.caption,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                }
                if (item.overview.isNotBlank()) {
                    Text(
                        text = item.overview,
                        color = SoftWhite,
                        fontSize = SaqoulaType.caption,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (item.director.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    AutoSizeText(
                        text = "إخراج: ${item.director}",
                        color = Muted,
                        fontSize = 10.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (item.cast.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    AutoSizeText(
                        text = "تمثيل: ${item.cast}",
                        color = Muted,
                        fontSize = 10.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(SaqoulaSpace.S12))

        if (item.kind != "movie" || episodes.isNotEmpty()) {
            if (episodes.isEmpty()) {
                EmptyCatalog(
                    title = "مفيش حلقات متاحة لسه",
                    text = "المسلسل موجود في الفهرس بس الحلقات لسه ما نزلتش",
                    onRetry = onBack,
                    retryLabel = "رجوع",
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listItems(episodes, key = { "${it.seriesId}-${it.season}-${it.episode}-${it.name}" }) { ep ->
                        EpisodeRow(
                            episode = ep,
                            onPlay = {
                                val label = if (ep.season > 0) {
                                    "S${ep.season.toString().padStart(2, '0')}E${ep.episode.toString().padStart(2, '0')}"
                                } else {
                                    "حلقة ${ep.episode}"
                                }
                                onPlay("${item.name} · $label", ep.name, ep.streams)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(episode: MediaEpisode, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        Box(
            modifier = Modifier
                .background(Gold.copy(alpha = 0.16f), RoundedCornerShape(SaqoulaRadius.Xs))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = if (episode.season > 0) {
                    "S${episode.season}E${episode.episode}"
                } else {
                    "${episode.episode}"
                },
                color = Gold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        AutoSizeText(
            text = episode.name,
            color = if (focused) Gold else SoftWhite,
            fontSize = SaqoulaType.caption,
            modifier = Modifier.weight(1f),
        )
        val best = pickBestStream(episode.streams)
        val quality = best?.quality ?: ""
        if (quality.isNotBlank()) {
            Text(text = quality, color = Muted, fontSize = 10.sp)
        }
        Text(
            text = if (focused) "تشغيل ‹" else "",
            color = Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun EmptyCatalog(
    title: String,
    text: String,
    onRetry: () -> Unit,
    retryLabel: String = "حاول تاني",
) {
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, shape)
            .border(1.dp, Line, shape)
            .padding(SaqoulaSpace.S24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(Gold.copy(alpha = 0.12f), RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M)),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "🎬", fontSize = 30.sp)
        }
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(SaqoulaSpace.S16))
        ChipButton(label = retryLabel, onAction = onRetry)
    }
}

/** أسماء الفئات من المصدر إنجليزي — بنعرضها بالعربي لو النمط معروف. */
private fun categoryLabel(cat: MediaCategory): String {
    val raw = cat.name.trim()
    val upper = raw.uppercase()
    if (upper == "ARABIC MOVIES") return "أفلام عربية"
    if (upper == "ANIMATION" || upper.startsWith("ANIMATION")) return "أنمي"
    val enMovie = Regex("^ENGLISH MOVIES\\s+(\\d{4})\\s*\\[SUB AR\\]$").find(upper)
    if (enMovie != null) return "أفلام إنجليزية ${enMovie.groupValues[1]}"
    if (upper == "ENGLISH MOVIES [SUB AR]") return "أفلام إنجليزية"
    if (upper == "ARABIC SERIES") return "مسلسلات عربية"
    if (upper == "EGYPTIAN SERIES") return "مسلسلات مصرية"
    if (upper == "TURKISH SERIES") return "مسلسلات تركية"
    if (upper == "TURKISH SERIES [مدبلج]") return "مسلسلات تركية مدبلجة"
    if (upper == "ENGLISH SERIES") return "مسلسلات إنجليزية"
    if (upper == "ALGERIAN SERIES") return "مسلسلات جزائرية"
    if (upper == "MOROCCAN SERIES") return "مسلسلات مغربية"
    if (upper == "LIBANON SERIES") return "مسلسلات لبنانية"
    if (upper == "ASIAN SERIES") return "مسلسلات آسيوية"
    if (upper == "FRANCE SERIES") return "مسلسلات فرنسية"
    if (upper == "FRANCE SERIES KIDS") return "مسلسلات أطفال فرنسية"
    if (upper == "FRANCE SERIES MANGAS") return "مسلسلات مانغا فرنسية"
    return raw
}
