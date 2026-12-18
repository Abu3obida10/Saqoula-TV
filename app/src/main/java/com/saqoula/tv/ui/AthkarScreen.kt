package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.audio.SaqoulaAudio
import com.saqoula.tv.data.AthkarGroup
import com.saqoula.tv.data.AthkarLine
import com.saqoula.tv.data.QuranRepository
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
import com.saqoula.tv.ui.theme.Success

/**
 * شاشة «حصن المسلم»: الفهرس الكامل للأبواب مع البحث والعدّادات والتخريج
 * وتشغيل الصوت، والنص من hisnmuslim.com في assets/athkar.json.
 */
@Composable
fun AthkarScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val chapters = remember(attempt) { QuranRepository.athkar(context) }
    var selectedChapter by remember { mutableStateOf(-1) }
    var query by remember { mutableStateOf("") }
    val counters = remember { mutableStateMapOf<String, Int>() }
    val totalItems = remember(chapters) { chapters.sumOf { it.lines.size } }

    BackHandler {
        if (selectedChapter >= 0) selectedChapter = -1 else onBack()
    }

    val normalizedQuery = query.trim()
    val visibleChapters = remember(chapters, normalizedQuery) {
        if (normalizedQuery.isEmpty()) chapters
        else chapters.filter { ch ->
            ch.title.contains(normalizedQuery, ignoreCase = true) ||
                ch.lines.any { it.text.contains(normalizedQuery, ignoreCase = true) }
        }
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S8),
        ) {
            val chapter: AthkarGroup? = chapters.getOrNull(selectedChapter)
CollapsibleBand(listState = listState) {
                        Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .zIndex(1f)
                    .clipToBounds()
                    .background(DeepNavy)
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                ChipButton(label = "رجوع", onAction = {
                    if (selectedChapter >= 0) selectedChapter = -1 else onBack()
                })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (chapter != null) "حصن المسلم • ${chapter.title}" else "حصن المسلم",
                        color = Gold,
                        fontSize = SaqoulaType.title,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (chapter != null) "${chapter.lines.size} ذكر"
                        else "${chapters.size} باب • $totalItems ذكر",
                        color = Muted,
                        fontSize = SaqoulaType.caption,
                        maxLines = 1,
                    )
                }
                if (chapter != null) {
                    val firstAudio = chapter.lines.firstOrNull { it.audioUrl.isNotBlank() }
                    if (firstAudio != null) {
                        ChipButton(
                            label = if (SaqoulaAudio.isPlaying(firstAudio.audioUrl)) "إيقاف الصوت" else "تشغيل الباب",
                            onAction = {
                                SaqoulaAudio.toggle(
                                    key = firstAudio.audioUrl,
                                    title = chapter.title,
                                    subtitle = "حصن المسلم",
                                    url = firstAudio.audioUrl,
                                )
                            },
                        )
                    }
                }
                ChipButton(label = "تصفير العدادات", onAction = { counters.clear() })
            }
            }

            Spacer(Modifier.height(SaqoulaSpace.S8))

            if (chapters.isEmpty()) {
                ErrorPanelState(
                    title = "ملف حصن المسلم مش موجود في التطبيق",
                    message = "الملف اللي فيه الأذكار مش مقروء دلوقتي. جرّب تحمّل النسخة من الأول، أو افتح الشاشة تاني.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )
            } else if (chapter != null) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                    contentPadding = PaddingValues(bottom = 6.dp),
                ) {
                    itemsIndexed(items = chapter.lines) { index, line ->
                        val key = "$selectedChapter|$index"
                        val done = counters[key] ?: 0
                        AthkarCard(
                            index = index,
                            line = line,
                            count = done,
                            playing = line.audioUrl.isNotBlank() && SaqoulaAudio.isPlaying(line.audioUrl),
                            onTap = {
                                val next = done + 1
                                counters[key] = if (next > line.repeat) 0 else next
                                if (line.audioUrl.isNotBlank()) {
                                    SaqoulaAudio.toggle(
                                        key = line.audioUrl,
                                        title = chapter.title,
                                        subtitle = "حصن المسلم",
                                        url = line.audioUrl,
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                val searchShape = RoundedCornerShape(SaqoulaRadius.S)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardNavy, searchShape)
                        .border(1.dp, Line, searchShape)
                        .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    Text(text = "بحث", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "اكتب اسم الباب أو أي ذكر للبحث…",
                                color = Muted,
                                fontSize = 14.sp,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = SoftWhite, fontSize = 14.sp),
                            cursorBrush = SolidColor(Gold),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        ChipButton(label = "مسح", onAction = { query = "" })
                    }
                    Text(
                        text = "${visibleChapters.size} باب",
                        color = Muted,
                        fontSize = 12.sp,
                    )
                }

                Spacer(Modifier.height(SaqoulaSpace.S8))

                if (visibleChapters.isEmpty()) {
                    Text(
                        text = "مفيش باب أو ذكر فيه «$normalizedQuery»",
                        color = Muted,
                        fontSize = SaqoulaType.body,
                        modifier = Modifier.padding(SaqoulaSpace.S16),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
                        contentPadding = PaddingValues(bottom = 6.dp),
                    ) {
                        itemsIndexed(items = visibleChapters) { _, item ->
                            val realIndex = chapters.indexOf(item)
                            ChapterRow(
                                index = realIndex,
                                group = item,
                                onClick = { selectedChapter = realIndex },
                            )
                        }
                    }
                }
            }

        }
    }
}

@Composable
private fun ChapterRow(
    index: Int,
    group: AthkarGroup,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(if (focused) CardNavyHigh else CardNavy, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Box(
            modifier = Modifier.size(32.dp).background(Gold.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = (index + 1).toString(),
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = group.title,
            color = if (focused) Gold else SoftWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${group.lines.size} ذكر",
            color = Muted,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun AthkarCard(
    index: Int,
    line: AthkarLine,
    count: Int,
    playing: Boolean,
    onTap: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    val finished = count >= line.repeat
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .background(
                color = when {
                    playing -> Gold.copy(alpha = 0.14f)
                    finished -> CardNavy.copy(alpha = 0.6f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(if (focused || playing) 2.dp else 1.dp, when { playing -> Gold; focused -> Gold; else -> Line }, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onTap() }
            .padding(horizontal = SaqoulaSpace.S12, vertical = SaqoulaSpace.S8),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
        ) {
            Box(
                modifier = Modifier.size(30.dp).background(Gold.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (index + 1).toString(),
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = when {
                    finished -> "تم ✓"
                    line.repeat > 1 -> "${line.repeat - count}× باقي"
                    else -> "×1"
                },
                color = if (finished) Success else Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            if (playing) {
                PulseDot(dotSize = 8.dp)
                Text(text = "بيشتغل", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            if (line.audioUrl.isNotBlank()) {
                Text(text = "🔊 صوت", color = Muted, fontSize = 11.sp)
            }
        }
        Text(
            text = line.text,
            color = if (finished) Muted else SoftWhite,
            fontSize = 16.sp,
            lineHeight = 26.sp,
        )
        if (line.reference.isNotBlank()) {
            Text(
                text = "التخريج: ${line.reference}",
                color = Muted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
            )
        }
    }
}
