package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.zIndex
import com.saqoula.tv.ui.theme.DeepNavy

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.diagnostics.Diagnostics
import com.saqoula.tv.diagnostics.ErrorLog
import com.saqoula.tv.diagnostics.PerfWatchdog
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SaqoulaRadius
import com.saqoula.tv.ui.theme.SaqoulaSpace
import com.saqoula.tv.ui.theme.SoftWhite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 0.60.0 — شاشة «فحص النظام»: كل تشييكات التطبيق في مكان واحد.
 *
 * المقاسات زي باقي الشاشات الصغيرة (0.53.0): هيدر 46dp، صف 32dp، خط 12sp،
 * والسكرول بيمشي مع الفوكس لأن كل صف بياخد فوكس.
 *
 * الفحص بيبدأ لوحده أول ما الشاشة تفتح (وزرار «فحص شامل» بيعيده)، والنتايج
 * بتنزل صف صف وهي بترجع. «نسخ التقرير» بيحفظ ملف txt في filesDir/reports
 * وبيعرض مساره وبيحط نصه على الحافظة، وفي الآخر سجل الأخطاء بآخر 20 سطر
 * وزرار «امسح السجل».
 *
 * 0.88.0 — زرار «الفحص الذاتي» بيفتح شاشة SelfCheckScreen: فحص كل ملفات
 * البيانات بالتفصيل (تغطية الحقول + مقارنة fixtures بـ match_center + جدول
 * بكل مباراة فيها نقص + تصدير JSON و CSV).
 */
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    var showSelfCheck by remember { mutableStateOf(false) }
    if (showSelfCheck) {
        SelfCheckScreen(onBack = { showSelfCheck = false })
        return
    }
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val board = remember { DiagnosticsBoard() }
    var tick by remember { mutableStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var startedAt by remember { mutableStateOf(0L) }
    var finishedAt by remember { mutableStateOf(0L) }
    var reportPath by remember { mutableStateOf<String?>(null) }
    var logLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var slowScreens by remember { mutableStateOf<List<PerfWatchdog.SlowScreen>>(emptyList()) }

    fun reloadLog() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                ErrorLog.tail(20) to PerfWatchdog.snapshot(5)
            }
            logLines = loaded.first
            slowScreens = loaded.second
        }
    }

    fun startScan() {
        if (scanning) return
        scanning = true
        startedAt = System.currentTimeMillis()
        finishedAt = 0L
        reportPath = null
        board.reset()
        tick += 1
        scope.launch {
            Diagnostics.run(context) { item ->
                board.put(item)
                tick += 1
            }
            finishedAt = System.currentTimeMillis()
            scanning = false
            tick += 1
            reloadLog()
        }
    }

    fun saveReport() {
        scope.launch {
            val fresh = withContext(Dispatchers.IO) {
                ErrorLog.tail(20) to PerfWatchdog.snapshot(5)
            }
            logLines = fresh.first
            slowScreens = fresh.second
            val text = Diagnostics.reportText(
                items = board.flatten(),
                startedAt = startedAt,
                finishedAt = finishedAt,
                logLines = fresh.first,
                slowScreens = fresh.second,
            )
            val path = withContext(Dispatchers.IO) { Diagnostics.saveReport(context, text) }
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText("فحص النظام", text)) }
            reportPath = if (path != null) {
                "التقرير اتحفظ على: $path"
            } else {
                "معرفتش أحفظ التقرير — النص اتنسخ على الحافظة"
            }
        }
    }

    fun clearLog() {
        scope.launch {
            withContext(Dispatchers.IO) {
                ErrorLog.clear()
                PerfWatchdog.clear()
            }
            logLines = emptyList()
            slowScreens = emptyList()
            tick += 1
        }
    }

    LaunchedEffect(Unit) {
        reloadLog()
        startScan()
    }

    val snapshot = remember(tick) { board.snapshot() }
    val summary = when {
        scanning -> "بيفحص… ${snapshot.ok + snapshot.warn + snapshot.fail} من ${snapshot.total}"
        snapshot.total == 0 -> "لسه مافيش نتايج"
        else -> "${snapshot.ok} ✅ • ${snapshot.warn} ⚠️ • ${snapshot.fail} ❌"
    }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    GradientBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
        ) {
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
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)
                Column {
                    Text(
                        text = "فحص النظام",
                        color = Gold,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    AutoSizeText(
                        text = summary,
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                ChipButton(
                    label = if (scanning) "بيفحص…" else "فحص شامل",
                    onAction = { startScan() },
                )
                ChipButton(label = "الفحص الذاتي", onAction = { showSelfCheck = true })
                ChipButton(label = "نسخ التقرير", onAction = { saveReport() })
                ChipButton(label = "امسح السجل", onAction = { clearLog() })
                AutoSizeText(
                    text = reportPath ?: "",
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                    expand = true
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = SaqoulaSpace.S8),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = snapshot.rows, key = { row -> row.key }) { row ->
                    when (row) {
                        is DiagRow.Header -> GroupHeader(row.title)
                        is DiagRow.Line -> ResultRow(row.item)
                    }
                }

                // 0.90.44: قسم «أبطء شاشات» — أعلى الشاشات اللي وقفت/جمّدت من مراقب الأداء.
                item(key = "perf-header") {
                    GroupHeader("أبطء شاشات")
                }
                if (slowScreens.isEmpty()) {
                    item(key = "perf-empty") {
                        ResultRow(
                            Diagnostics.Item(
                                id = "perf_empty",
                                group = "",
                                title = "مفيش تجميد مسجل",
                                state = Diagnostics.State.OK,
                                detail = "الحد ${PerfWatchdog.STALL_MS} مللي",
                            ),
                        )
                    }
                } else {
                    items(items = slowScreens, key = { screen -> "perf:" + screen.screen }) { screen ->
                        ResultRow(
                            Diagnostics.Item(
                                id = "perf:" + screen.screen,
                                group = "",
                                title = screen.screen,
                                state = Diagnostics.State.WARN,
                                detail = "أقصى ${PerfWatchdog.formatMs(screen.maxMs)} • ${screen.count} تجميد",
                            ),
                        )
                    }
                }

                item(key = "log-header") {
                    GroupHeader("سجل الفحص والأخطاء (آخر 20 سطر)")
                }
                if (logLines.isEmpty()) {
                    item(key = "log-empty") {
                        ResultRow(
                            Diagnostics.Item(
                                id = "log_empty",
                                group = "",
                                title = "مفيش أخطاء مسجلة",
                                state = Diagnostics.State.OK,
                                detail = "السجل فاضي",
                            ),
                        )
                    }
                } else {
                    items(items = logLines) { line -> LogRow(line) }
                }
            }
        }
    }
}

/** صف في الشاشة: عنوان جروب أو نتيجة فحص أو سطر من السجل. */
private sealed interface DiagRow {
    val key: String

    data class Header(val title: String) : DiagRow {
        override val key: String get() = "h:$title"
    }

    data class Line(val item: Diagnostics.Item) : DiagRow {
        override val key: String get() = "i:${item.id}"
    }
}

/** لقطة من النتايج اللي وصلت لحد دلوقتي — بتتبني من جديد مع كل نتيجة. */
private data class DiagSnapshot(
    val rows: List<DiagRow>,
    val ok: Int,
    val warn: Int,
    val fail: Int,
    val total: Int,
)

/**
 * حالة الشاشة: كل جروب وعناصره بترتيب الخطة، وأي عنصر بيتبدّل مكانه لما نتيجته
 * تيجي (والـIPTV بيضيف عنصر لكل مصدر لوحده).
 */
private class DiagnosticsBoard {

    private val groups = LinkedHashMap<String, MutableList<Diagnostics.Item>>()

    init {
        reset()
    }

    fun reset() {
        groups.clear()
        Diagnostics.plan().forEach { group ->
            groups[group.title] = group.slots.map { slot ->
                Diagnostics.Item(
                    id = slot.id,
                    group = group.title,
                    title = slot.title,
                    state = Diagnostics.State.PENDING,
                    detail = "لسه بيتفحص",
                )
            }.toMutableList()
        }
    }

    fun put(item: Diagnostics.Item) {
        val list = groups.getOrPut(item.group) { mutableListOf() }
        val index = list.indexOfFirst { it.id == item.id }
        if (index >= 0) list[index] = item else list.add(item)
    }

    fun flatten(): List<Diagnostics.Item> = groups.values.flatten()

    fun snapshot(): DiagSnapshot {
        val rows = mutableListOf<DiagRow>()
        var ok = 0
        var warn = 0
        var fail = 0
        var total = 0
        groups.forEach { (title, items) ->
            rows += DiagRow.Header(title)
            items.forEach { item ->
                total += 1
                when (item.state) {
                    Diagnostics.State.OK -> ok += 1
                    Diagnostics.State.WARN -> warn += 1
                    Diagnostics.State.FAIL -> fail += 1
                    Diagnostics.State.PENDING -> Unit
                }
                rows += DiagRow.Line(item)
            }
        }
        return DiagSnapshot(rows, ok, warn, fail, total)
    }
}

@Composable
private fun GroupHeader(title: String) {
    AutoSizeText(
        text = title,
        color = Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 2.dp, end = 2.dp),
        expand = true
    )
}

@Composable
private fun ResultRow(item: Diagnostics.Item) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(if (focused) Gold.copy(alpha = 0.14f) else Color.Transparent, shape)
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text = icon(item.state), fontSize = 12.sp, maxLines = 1)
        AutoSizeText(
            text = item.title,
            color = if (item.state == Diagnostics.State.FAIL) Live else SoftWhite,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            expand = true
        )
        AutoSizeText(
            text = item.detail,
            color = Muted,
            fontSize = 12.sp,
            modifier = Modifier.weight(1.4f),
            expand = true
        )
    }
}

@Composable
private fun LogRow(line: String) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    AutoSizeText(
        text = line,
        color = if (focused) SoftWhite else Muted,
        fontSize = 12.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (focused) CardNavyHigh else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        expand = true
    )
}

private fun icon(state: Diagnostics.State): String = when (state) {
    Diagnostics.State.OK -> "✅"
    Diagnostics.State.WARN -> "⚠️"
    Diagnostics.State.FAIL -> "❌"
    Diagnostics.State.PENDING -> "⏳"
}
