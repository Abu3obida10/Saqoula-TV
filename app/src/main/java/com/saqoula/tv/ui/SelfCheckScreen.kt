package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.SelfCheck
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.DeepNavy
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
 * 0.88.0 — شاشة «الفحص الذاتي»:
 * كروت ✓/✗ لكل ملف بيانات بعدد الصفوف ونسبة تغطية الحقول، ومقارنة fixtures
 * بـ match_center، وجدول بكل مباراة فيها نقص (اسم الماتش + الحقول الناقصة).
 * زرار «إعادة الفحص» بيحمّل الملفات fresh، و«إرسال التقرير» بيكتب JSON في ملف
 * محلي ويفتح المشاركة، و«طلّع CSV» بيطلع جدول CSV بكل الملفات والمباريات.
 */
@Composable
fun SelfCheckScreen(onBack: () -> Unit) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<SelfCheck.Report?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun scan() {
        if (scanning) return
        scanning = true
        note = "بيحمّل الملفات من الشبكة…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SelfCheck.run(fresh = true) }.getOrNull()
            }
            report = result
            scanning = false
            note = if (result == null) "الفحص وقع — جرّب تاني" else null
        }
    }

    fun copy(text: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText(label, text)) }
    }

    fun sendReport() {
        val current = report ?: return
        scope.launch {
            val json = withContext(Dispatchers.IO) { SelfCheck.reportJson(current) }
            val name = "selfcheck-${SelfCheck.fileStamp(current.generatedAt)}.json"
            val path = withContext(Dispatchers.IO) {
                SelfCheck.saveReport(context, name, json)
            }
            copy(json, "تقرير الفحص الذاتي")
            note = if (path != null) {
                "التقرير اتحفظ: $path — واتنسخ على الحافظة"
            } else {
                "معرفتش أحفظ الملف — التقرير اتنسخ على الحافظة"
            }
            val summary = "تقرير Espi TV — الجودة: ${current.filesOk}/${current.files.size} ملف تمام • " +
                "${current.matchesWithGaps} مباراة فيها نقص • ${current.totalIssues} ملاحظة"
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Espi TV — تقرير الفحص الذاتي")
                    putExtra(Intent.EXTRA_TEXT, summary + "\n\n" + json)
                }
                context.startActivity(Intent.createChooser(intent, "إرسال تقرير الفحص"))
            }
        }
    }

    fun exportCsv() {
        val current = report ?: return
        scope.launch {
            val csv = withContext(Dispatchers.IO) { SelfCheck.reportCsv(current) }
            val name = "selfcheck-${SelfCheck.fileStamp(current.generatedAt)}.csv"
            val path = withContext(Dispatchers.IO) {
                SelfCheck.saveReport(context, name, csv)
            }
            copy(csv, "CSV الفحص الذاتي")
            note = if (path != null) {
                "الـCSV اتحفظ: $path — واتنسخ على الحافظة"
            } else {
                "معرفتش أحفظ الـCSV — اتحط على الحافظة"
            }
        }
    }

    LaunchedEffect(Unit) { scan() }

    val current = report
    val summary = when {
        scanning -> "بيفحص الملفات…"
        current == null -> "لسه مافيش نتيجة"
        else -> "${current.filesOk} ✅ • ${current.filesBad} ❌ • " +
            "${current.matchesWithGaps} مباراة فيها نقص من ${current.totalMatchesChecked}"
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
                        text = "الفحص الذاتي للبيانات",
                        color = Gold,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = summary,
                        color = Muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
            ) {
                ChipButton(label = if (scanning) "بيفحص…" else "إعادة الفحص", onAction = { scan() })
                ChipButton(label = "إرسال التقرير", onAction = { sendReport() })
                ChipButton(label = "طلّع CSV", onAction = { exportCsv() })
                Text(
                    text = note ?: "",
                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clipToBounds(),
                contentPadding = PaddingValues(top = SaqoulaSpace.S8),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (current == null) {
                    item(key = "loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.Xs))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (scanning) "بيحمّل الملفات من الشبكة ويتحقق منها…" else "لسه مافيش نتيجة",
                                color = Muted,
                                fontSize = 13.sp,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    item(key = "files-header") { SelfCheckHeader("ملفات البيانات (${current.files.size})") }
                    items(items = current.files, key = { file -> "f:${file.id}" }) { file ->
                        SelfCheckFileCard(file)
                    }

                    item(key = "cross-header") { SelfCheckHeader("مقارنة fixtures بـ match_center") }
                    if (current.crossIssues.isEmpty()) {
                        item(key = "cross-none") { SelfCheckLine("مفيش ملاحظات مقارنة", Gold) }
                    } else {
                        items(items = current.crossIssues, key = { issue -> "c:$issue" }) { issue ->
                            SelfCheckLine(issue, SoftWhite)
                        }
                    }

                    item(key = "matches-header") {
                        SelfCheckHeader(
                            "كل المباريات اللي فيها نقص (${current.matches.size} من ${current.totalMatchesChecked})",
                        )
                    }
                    if (current.matches.isEmpty()) {
                        item(key = "matches-none") {
                            SelfCheckLine("مفيش مباراة ناقصة — كل الحقول مكتملة", Gold)
                        }
                    } else {
                        items(items = current.matches, key = { gap -> "m:${gap.source}:${gap.key}" }) { gap ->
                            SelfCheckMatchRow(gap)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelfCheckHeader(title: String) {
    Text(
        text = title,
        color = Gold,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 2.dp, end = 2.dp),
    )
}

@Composable
private fun SelfCheckLine(text: String, color: Color) {
    Text(
        text = text,
        color = color,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.Xs))
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}

@Composable
private fun SelfCheckFileCard(file: SelfCheck.FileReport) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (focused) Gold.copy(alpha = 0.12f) else CardNavyHigh,
                shape,
            )
            .border(1.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (file.passed) "✅" else "❌",
                fontSize = 13.sp,
                maxLines = 1,
            )
            Text(
                text = file.title,
                color = if (file.passed) SoftWhite else Live,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = file.rowsText,
                color = Gold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.7f),
            )
        }
        if (file.coverage.isNotEmpty()) {
            Text(
                text = file.coverage.joinToString(" • ") { cov ->
                    "${cov.label} ${cov.percent}% (${cov.present}/${cov.total})"
                },
                color = Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (file.issues.isNotEmpty()) {
            Text(
                text = file.issues.joinToString(" • "),
                color = Live,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SelfCheckMatchRow(gap: SelfCheck.MatchGap) {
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
        Text(
            text = gap.name,
            color = SoftWhite,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.2f),
        )
        Text(
            text = if (gap.missing.isEmpty()) "مفيش" else gap.missing.joinToString("، "),
            color = Live,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.2f),
        )
        Text(
            text = listOfNotNull(
                gap.competition,
                gap.date?.take(10),
                gap.issues.joinToString("، ").ifBlank { null },
            ).joinToString(" • "),
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.1f),
        )
    }
}
