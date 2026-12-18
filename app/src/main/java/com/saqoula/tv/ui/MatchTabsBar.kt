package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SoftWhite

/**
 * 0.39.0 — شريط تبويبات موحّد لكل الشاشات اللي فيها تبويبات
 * (كل المباريات، الترتيب، الهدافين)، بنفس شكل شريط المرجع:
 *
 *  - حبة (pill) لكل تبويب، حدود رفيعة 1dp وخلفية داكنة.
 *  - التبويب النشط: إطاره ذهبي 2dp وخلفيته أفتح شوية وخطه ذهبي عريض.
 *  - التبويب اللي عليه فوكس: إطار ذهبي زي النشط، فالفوكس دايماً واضح.
 *  - ارتفاع 30dp وخط 13sp، والشريط نفسه LazyRow بيتزحلق بالريموت لو التبويبات
 *    أكتر من عرض الشاشة.
 *
 * 0.80.0: التمرير بيبدأ عند التبويب المختار (startIndex) — فاللي راجع للشاشة
 * والبطولة المختارة بعيدة بيلاقيها ظاهرة، ولو التبويب المختار خرج بره الشاشة
 * الشريط بيوديه عليه لوحده من غير ما يتحرك الفوكس.
 */
val TabStripHeight = 30.dp
val TabStripFontSize = 13.sp

/** تبويب واحد في الشريط: اسم + عدّاد اختياري. */
data class TabItem(val label: String, val count: Int? = null)

@Composable
fun TabStrip(
    tabs: List<TabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    startIndex: Int = 0,
    trailing: (@Composable () -> Unit)? = null,
) {
    val state = rememberLazyListState(
        initialFirstVisibleItemIndex = startIndex.coerceAtLeast(0),
    )

    // التبويب المختار يفضل ظاهر: أول ما يتغيّر، لو مش على الشاشة بنزحلق عليه.
    LaunchedEffect(selectedIndex, tabs.size) {
        if (tabs.isEmpty()) {
            return@LaunchedEffect
        }
        val target = selectedIndex.coerceIn(0, tabs.lastIndex)
        val visible = state.layoutInfo.visibleItemsInfo.any { it.index == target }
        if (!visible) {
            state.animateScrollToItem(target)
        }
    }

    LazyRow(
        state = state,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(items = tabs) { index, tab ->
            TabPill(
                label = tab.label,
                count = tab.count,
                selected = index == selectedIndex,
                onAction = { onSelect(index) },
            )
        }
        if (trailing != null) {
            item { trailing() }
        }
    }
}

/** زرار شكله زي التبويب بس مش بيبقى «نشط» أبداً (تحديث / إغلاق). */
@Composable
fun TabAction(label: String, onAction: () -> Unit) {
    TabPill(label = label, count = null, selected = false, onAction = onAction)
}

@Composable
private fun TabPill(
    label: String,
    count: Int?,
    selected: Boolean,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Pill)
    Row(
        modifier = Modifier
            .height(TabStripHeight)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Pill)
            .pressBounce()
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.22f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = shape,
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected || focused) Gold else Line,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AutoSizeText(
            text = label,
            color = if (selected) Gold else SoftWhite,
            fontSize = TabStripFontSize,
            lineHeight = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) {
            Text(
                text = "$count",
                color = Muted,
                fontSize = TabStripFontSize,
                lineHeight = 16.sp,
                maxLines = 1,
            )
        }
    }
}
