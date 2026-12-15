package com.saqoula.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.saqoula.tv.data.AthkarGroup
import com.saqoula.tv.data.AthkarLine
import com.saqoula.tv.data.QuranRepository
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SaqoulaType
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success

/**
 * شاشة «الأذكار»: أذكار الصباح والمساء وأذكار النوم بنصها الكامل.
 * النص منقول كما هو من حصن المسلم (hisnmuslim.com) في assets/athkar.json،
 * وكل ذكر عليه عدّاده: كل ضغطة على الذكر بتنقص واحدة لحد ما تخلص.
 *
 * 0.22.0: لو ملف الأذكار مش مقروء بتظهر ErrorPanelState بنفس شكل باقي
 * الشاشات، وزرار «حاول تاني» بيقرأ الملف تاني.
 */
@Composable
fun AthkarScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    val groups = remember(attempt) { QuranRepository.athkar(context) }
    var selected by remember { mutableStateOf(0) }
    val counters = remember { mutableStateMapOf<String, Int>() }
    val group: AthkarGroup? = groups.getOrNull(selected) ?: groups.firstOrNull()

    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                ) {
                    ChipButton(label = "رجوع", onAction = onBack)
                    Column {
                        Text(
                            text = "الأذكار",
                            color = Gold,
                            fontSize = SaqoulaType.title,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "حصن المسلم • ${group?.lines?.size ?: 0} ذكر",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8)) {
                    groups.forEachIndexed { index, item ->
                        ChipButton(
                            label = item.title,
                            selected = index == selected,
                            onAction = { selected = index },
                        )
                    }
                    ChipButton(
                        label = "تصفير العدادات",
                        onAction = { counters.clear() },
                    )
                }
            }

            Spacer(Modifier.height(SaqoulaSpace.S12))

            if (group == null) {
                ErrorPanelState(
                    title = "ملف الأذكار مش موجود في التطبيق",
                    message = "الملف اللي فيه الأذكار مش مقروء دلوقتي. جرّب تحمّل النسخة من الأول، أو افتح الشاشة تاني.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    itemsIndexed(items = group.lines) { index, line ->
                        val key = "$selected|$index"
                        val done = counters[key] ?: 0
                        AthkarCard(
                            index = index,
                            line = line,
                            count = done,
                            onTap = {
                                val next = done + 1
                                counters[key] = if (next > line.repeat) 0 else next
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AthkarCard(
    index: Int,
    line: AthkarLine,
    count: Int,
    onTap: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.M)
    val finished = count >= line.repeat
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .entranceStagger(index.coerceAtMost(6))
            .focusLift(focused, cornerRadius = SaqoulaRadius.M)
            .pressBounce()
            .background(
                color = when {
                    finished -> CardNavy.copy(alpha = 0.55f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onTap() }
            .padding(SaqoulaSpace.S16),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        Column(
            modifier = Modifier.width(64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),
        ) {
            Text(
                text = "${index + 1}",
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = when {
                    finished -> "تمّ"
                    line.repeat > 1 -> "${line.repeat - count}×"
                    else -> "×1"
                },
                color = if (finished) Success else Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = line.text,
            color = if (finished) Muted else SoftWhite,
            fontSize = SaqoulaType.body,
        )
    }
}
