package com.saqoula.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.IptvImportOutcome
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success

/**
 * شاشة «القوايم»: كارت صغير لكل مصدر (اسم، عدد القنوات، آخر تحديث/باقي الاشتراك،
 * نشطة/متوقفة) مع أزرار فتح/تحديث/إيقاف/حذف للمصدر ده لوحده، وزرارين للإضافة
 * وزرار استيراد من ملف — كلها بالمقاسات الصغيرة الحالية (خط 11–12sp).
 */
@Composable
internal fun IptvPlaylistsPanel(
    sources: List<IptvSource>,
    busyId: String?,
    percent: Int,
    scanned: Int,
    note: String?,
    onOpenAll: () -> Unit,
    onOpen: (IptvSource) -> Unit,
    onRefresh: (IptvSource) -> Unit,
    onToggle: (IptvSource) -> Unit,
    onDelete: (IptvSource) -> Unit,
    onAddM3u: () -> Unit,
    onAddXtream: () -> Unit,
    onImport: () -> Unit,
) {
    val activeSources = sources.filter { it.active }
    val totalChannels = activeSources.sumOf { it.total }
    val idle = busyId == null

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "القوايم",
                    color = Gold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(
                    text = if (sources.isEmpty()) {
                        "مفيش قوايم مضافة"
                    } else {
                        "${sources.size} مصدر • ${iptvCount(totalChannels)} قناة نشطة"
                    },
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (activeSources.isNotEmpty()) {
                    SmallButton(label = "فتح كل القوايم", enabled = idle, onAction = onOpenAll)
                }
                SmallButton(label = "إضافة قائمة M3U", enabled = idle, onAction = onAddM3u)
                SmallButton(label = "إضافة حساب Xtream", enabled = idle, onAction = onAddXtream)
                SmallButton(label = "استيراد من ملف", enabled = idle, onAction = onImport)
            }
        }

        if (busyId != null) {
            Spacer(Modifier.height(4.dp))
            IptvProgressBar(percent = percent, scanned = scanned)
        }

        val hint = note
        if (hint != null && idle) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = hint,
                color = Gold,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // 0.60.0: تلميح IPTV — استيراد حسابات Xtream من ملف.
        Text(
            text = "تلميح: «استيراد من ملف» بيقرا ملف .txt فيه حسابات Xtream ويضيف الشغال بس",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(6.dp))

        if (sources.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "لسه مفيش قوايم — اضغط «إضافة قائمة M3U» أو «إضافة حساب Xtream» أو «استيراد من ملف»",
                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            val chunks = sources.chunked(2)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items = chunks, key = { chunk -> chunk.first().id }) { chunk ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        chunk.forEach { source ->
                            SourceCard(
                                source = source,
                                busy = busyId == source.id,
                                modifier = Modifier.weight(1f),
                                onOpen = { onOpen(source) },
                                onRefresh = { onRefresh(source) },
                                onToggle = { onToggle(source) },
                                onDelete = { onDelete(source) },
                            )
                        }
                        if (chunk.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** كارت مصدر: 4 أزرار كل واحدة عنصر فوكس مستقل (مفيش فوكس جوه فوكس). */
@Composable
private fun SourceCard(
    source: IptvSource,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = iptvStatusLine(source)
    Column(
        modifier = modifier
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, if (source.active) Line else Line.copy(alpha = 0.5f), IPTV_PANEL_SHAPE)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "#${source.slot}  ${source.name}",
                color = Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            StatusPill(active = source.active)
        }
        Text(
            text = "${source.kind.label} • ${iptvCount(source.total)} قناة • ${iptvCount(source.groupCount)} جروب",
            color = SoftWhite,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = status.first,
            color = if (status.second) Live else Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallButton(
                label = if (busy) "بيتم التحديث…" else "فتح",
                enabled = !busy,
                onAction = onOpen,
            )
            SmallButton(label = "تحديث", enabled = !busy, onAction = onRefresh)
            SmallButton(
                label = if (source.active) "إيقاف" else "تشغيل",
                enabled = !busy,
                onAction = onToggle,
            )
            SmallButton(label = "حذف", enabled = !busy, onAction = onDelete)
        }
    }
}

@Composable
private fun StatusPill(active: Boolean) {
    Box(
        modifier = Modifier
            .height(16.dp)
            .background(
                color = if (active) Gold.copy(alpha = 0.18f) else CardNavyHigh,
                shape = RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (active) "نشطة" else "متوقفة",
            color = if (active) Gold else Muted,
            fontSize = 9.sp,
            maxLines = 1,
        )
    }
}

/** زرار صغير 22dp بخط 10sp — نفس سلم المقاسات الصغيرة في الشاشة. */
@Composable
internal fun SmallButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(IPTV_CARD_BUTTON_HEIGHT)
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.20f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = IPTV_SMALL_RADIUS,
            )
            .border(1.dp, if (focused || selected) Gold else Line, IPTV_SMALL_RADIUS)
            .onFocusChanged { focused = it.isFocused }
            .clickable { if (enabled) onAction() }
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> Muted
                focused || selected -> Gold
                else -> SoftWhite
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** شريط تقدم: سطر 11sp + شريط رفيع 4dp (نسبة حقيقية أو — لو مش معروفة). */
@Composable
internal fun IptvProgressBar(
    percent: Int,
    scanned: Int,
    prefix: String = "بيتم تحميل القنوات…",
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = buildString {
                append(prefix)
                append(' ')
                append(if (percent >= 0) "$percent%" else "—")
                if (scanned > 0) {
                    append(" • ")
                    append(iptvCount(scanned))
                    append(" قناة")
                }
            },
            color = Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Line, RoundedCornerShape(2.dp)),
        ) {
            val fraction = if (percent > 0) (percent.toFloat() / 100f).coerceIn(0.02f, 1f) else 0.02f
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .background(Gold, RoundedCornerShape(2.dp)),
            )
        }
    }
}

/** حقل إدخال 30dp بخط 11sp — نفس حقول الشاشة القديمة. */
@Composable
private fun FormField(
    label: String,
    value: String,
    hint: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    onChange: (String) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = label, color = Muted, fontSize = 11.sp, maxLines = 1)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IPTV_FIELD_HEIGHT)
                .background(CardNavyHigh, IPTV_SMALL_RADIUS)
                .border(1.dp, Line, IPTV_SMALL_RADIUS)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(text = hint, color = Muted, fontSize = 11.sp, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = SoftWhite, fontSize = 11.sp),
                cursorBrush = SolidColor(Gold),
                visualTransformation = if (password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** نموذج إضافة قائمة M3U: اسم اختياري + الرابط. */
@Composable
internal fun IptvM3uForm(
    name: String,
    url: String,
    busy: Boolean,
    percent: Int,
    scanned: Int,
    message: String?,
    onName: (String) -> Unit,
    onUrl: (String) -> Unit,
    onPaste: () -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    val submitFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { submitFocus.requestFocus() } }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, Line, IPTV_PANEL_SHAPE)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "إضافة قائمة M3U",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = "الاسم اختياري — لو سيبته فاضي هنسميها برقمها",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FormField(label = "اسم القائمة", value = name, hint = "مثال: قائمتي", onChange = onName)
        FormField(
            label = "رابط القائمة",
            value = url,
            hint = "http:// أو https://",
            onChange = onUrl,
        )
        if (busy) IptvProgressBar(percent = percent, scanned = scanned, prefix = "بيتم قراءة القائمة…")
        val hint = message
        if (hint != null) {
            Text(
                text = hint,
                color = Gold,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton(
                label = if (busy) "بنقرا…" else "تحميل وإضافة",
                modifier = Modifier.focusRequester(submitFocus),
                enabled = !busy,
                onAction = onSubmit,
            )
            SmallButton(label = "لصق من الحافظة", enabled = !busy, onAction = onPaste)
            SmallButton(label = "مسح", enabled = !busy, onAction = { onUrl("") })
            SmallButton(label = "رجوع", enabled = !busy, onAction = onCancel)
        }
        Text(
            text = "القنوات بتظهر على طول بعد الإضافة، وكل قائمة ليها فهرسها لوحده",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** نموذج Xtream: 3 حقول (السيرفر، اسم المستخدم، كلمة السر) + اختبار. */
@Composable
internal fun IptvXtreamForm(
    host: String,
    user: String,
    password: String,
    busy: Boolean,
    percent: Int,
    scanned: Int,
    message: String?,
    onHost: (String) -> Unit,
    onUser: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    val submitFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { submitFocus.requestFocus() } }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, Line, IPTV_PANEL_SHAPE)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = "إضافة حساب Xtream",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        FormField(label = "السيرفر", value = host, hint = "http://host:port أو host", onChange = onHost)
        FormField(label = "اسم المستخدم", value = user, hint = "username", onChange = onUser)
        FormField(
            label = "كلمة السر",
            value = password,
            hint = "••••",
            password = true,
            onChange = onPassword,
        )
        if (busy) IptvProgressBar(percent = percent, scanned = scanned, prefix = "بنسحب القنوات…")
        val hint = message
        if (hint != null) {
            Text(
                text = hint,
                color = Gold,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton(
                label = if (busy) "بنجرب…" else "تسجيل الدخول واختبار",
                modifier = Modifier.focusRequester(submitFocus),
                enabled = !busy,
                onAction = onSubmit,
            )
            SmallButton(label = "رجوع", enabled = !busy, onAction = onCancel)
        }
        Text(
            text = "كلمة السر بتتخزن مشفّرة على الجهاز ومش بتظهر على الشاشة ولا في أي رسالة",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * لوحة الاستيراد: منتقي ملفات SAF (ملف أو أكتر) → تحليل → اختبار كل حساب وإضافة
 * الشغال بس → «تم إضافة N من M حساب» + قائمة اللي ما اتضافش بسبب واضح.
 */
@Composable
internal fun IptvImportPanel(
    busy: Boolean,
    done: Int,
    total: Int,
    label: String,
    outcome: IptvImportOutcome?,
    error: String?,
    onPick: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, Line, IPTV_PANEL_SHAPE)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "استيراد حسابات من ملف",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = "ملف .txt فيه لكل حساب: السيرفر، سطر player_api، اسم المستخدم، كلمة السر — والفاصل بينهم زي -----&&&-------",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallButton(
                label = if (busy) "بيتم الاستيراد…" else "اختار ملف .txt",
                enabled = !busy,
                onAction = onPick,
            )
            SmallButton(label = "رجوع", enabled = !busy, onAction = onClose)
        }
        if (busy) {
            Text(
                text = buildString {
                    append("بيتم اختبار ")
                    append(done)
                    append(" من ")
                    append(total)
                    if (label.isNotBlank()) {
                        append(" — ")
                        append(label)
                    }
                },
                color = Gold,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IptvProgressBar(
                percent = if (total > 0) (done * 100 / total).coerceIn(0, 100) else 0,
                scanned = 0,
                prefix = "بيتم الاستيراد…",
            )
        }
        val problem = error
        if (problem != null) {
            Text(
                text = problem,
                color = Live,
                fontSize = 11.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val result = outcome
        if (result != null) {
            Text(
                text = "تم إضافة ${result.added.size} من ${result.total} حساب",
                color = if (result.failed.isEmpty()) Success else Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = result.added, key = { line -> "ok:$line" }) { line ->
                    Text(
                        text = "✓ $line",
                        color = Success,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (result.failed.isNotEmpty()) {
                    item(key = "failed-title") {
                        Text(
                            text = "حسابات لم تُضف",
                            color = Live,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    items(items = result.failed, key = { item -> "no:" + item.label }) { item ->
                        Text(
                            text = "• ${item.label} — ${item.reason}",
                            color = Muted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
