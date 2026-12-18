package com.saqoula.tv.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.IptvImportOutcome
import com.saqoula.tv.data.IptvKind
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.data.XtreamSeed
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Live
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import com.saqoula.tv.ui.theme.Success
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * شاشة «القوايم» — 0.65.0.
 *
 * من فوق: سطر عنوان + زرار **«+ إضافة حساب Xtream»** ذهبي بارز، وأزرار الإضافة
 * والاستيراد التانية. وبعدين قسم **«حسابات Xtream»** اللي بيسرد كل حساب بسطر فيه
 * الاسم والسيرفر واسم المستخدم وعدد القنوات وآخر الاشتراك — ومعاه أزرار
 * فتح / تعديل / تحديث / اختبار / حذف. وقوايم M3U بترجع كروت تحت.
 *
 * 0.69.0: سطر التقرير «6 حسابات مبدئية · جربت X · نجح Y · فشل Z» تحت العنوان،
 * ومعاه زرار **«ارزع الحسابات المبدئية»** اللي بيشغل نفس الزرع يدويًا ويوري
 * نتيجة كل حساب (نجح بعدد القنوات / فشل وسببه).
 *
 * كل الأزرار عناصر فوكس مستقلة (مفيش فوكس جوه فوكس)، والمقاسات الصغيرة زي الرندر:
 * خط 10–12sp وأزرار 22dp وصفوف 30dp.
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
    onEdit: (IptvSource) -> Unit,
    onTest: (IptvSource) -> Unit,
    onAddM3u: () -> Unit,
    onAddXtream: () -> Unit,
    onImport: () -> Unit,
    onQr: () -> Unit,
) {
    val accounts = sources.filter { it.kind == IptvKind.XTREAM }
    val lists = sources.filter { it.kind != IptvKind.XTREAM }
    val activeSources = sources.filter { it.active }
    val totalChannels = activeSources.sumOf { it.total }
    val idle = busyId == null

    // 0.82.0: بحث في الحسابات لما يعدوا 8 (القايمة نفسها بتتمرر عادي).
    var accountQuery by remember { mutableStateOf("") }
    val shownAccounts = if (accountQuery.isBlank()) {
        accounts
    } else {
        val needle = accountQuery.trim().lowercase()
        accounts.filter { source ->
            source.name.lowercase().contains(needle) ||
                source.endpoint.lowercase().contains(needle) ||
                source.user.orEmpty().lowercase().contains(needle)
        }
    }

    // 0.69.0: تقرير زرع الحسابات المبدئية + الزرع اليدوي.
    val seedContext = LocalContext.current
    val scope = rememberCoroutineScope()
    var seedLine by remember { mutableStateOf(XtreamSeed.line(seedContext)) }
    var seedReport by remember { mutableStateOf(XtreamSeed.report(seedContext)) }
    var seeding by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        var waited = 0
        while (XtreamSeed.line(seedContext) == null && XtreamSeed.running && waited < 36) {
            delay(5_000)
            waited += 1
        }
        seedLine = XtreamSeed.line(seedContext)
        seedReport = XtreamSeed.report(seedContext)
    }

    val runSeed: () -> Unit = {
        if (!seeding && idle) {
            seeding = true
            scope.launch {
                val result = XtreamSeed.seedNow(seedContext)
                seedReport = result
                seedLine = XtreamSeed.line(seedContext)
                seeding = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        rememberTvListFocus(listState)
        CollapsibleBand(listState = listState) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .zIndex(1f)
                .clipToBounds()
                .background(DeepNavy),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                        "مفيش حسابات ولا قوايم مضافة"
                    } else {
                        "${accounts.size} حساب Xtream • ${lists.size} قائمة M3U • " +
                            "${iptvCount(totalChannels)} قناة نشطة"
                    },
                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (activeSources.isNotEmpty()) {
                    SmallButton(label = "فتح الكل", enabled = idle, onAction = onOpenAll)
                }
                GoldButton(
                    label = "+ إضافة حساب Xtream",
                    enabled = idle,
                    onAction = onAddXtream,
                )
                SmallButton(label = "إضافة قائمة M3U", enabled = idle, onAction = onAddM3u)
                SmallButton(label = "استيراد من ملف", enabled = idle, onAction = onImport)
                SmallButton(label = "استيراد من الموبايل (QR)", enabled = idle, onAction = onQr)
            }
        }
        }

        // 0.69.0: التقرير على اليمين وزرار الزرع اليدوي على الشمال.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val seeded = seedLine
            if (seeded != null) {
                Text(
                    text = seeded,
                    color = if ((seedReport?.ok ?: 0) > 0) Success else Live,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            SmallButton(
                label = if (seeding) "بيرزع…" else "ارزع الحسابات المبدئية",
                enabled = !seeding && idle,
                onAction = runSeed,
            )
        }

        // نتيجة كل حساب من آخر زرع (نجح بعدد القنوات / فشل وسببه).
        val current = seedReport
        if (current != null && current.outcomes.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                current.outcomes.forEach { outcome ->
                    Text(
                        text = if (outcome.working) {
                            "✓ ${outcome.name} — ${iptvCount(outcome.channels)} قناة"
                        } else {
                            "✗ ${outcome.name} — ${outcome.reason ?: "فشل"}"
                        },
                        color = if (outcome.working) Success else Muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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

        Spacer(Modifier.height(5.dp))

        if (sources.isEmpty()) {
            EmptyHint(modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (accounts.isNotEmpty()) {
                    item(key = "accounts-title") {
                        SectionTitle("حسابات Xtream — ${accounts.size}")
                    }
                    if (accounts.size > 8) {
                        item(key = "acc-search") {
                            FormField(
                                label = "بحث في الحسابات (${shownAccounts.size} من ${accounts.size})",
                                value = accountQuery,
                                hint = "اسم الحساب أو السيرفر",
                                onChange = { accountQuery = it },
                            )
                        }
                    }
                    items(items = shownAccounts, key = { source -> "acc:" + source.id }) { source ->
                        XtreamAccountRow(
                            source = source,
                            busy = busyId == source.id,
                            onOpen = { onOpen(source) },
                            onEdit = { onEdit(source) },
                            onRefresh = { onRefresh(source) },
                            onTest = { onTest(source) },
                            onDelete = { onDelete(source) },
                        )
                    }
                }
                if (lists.isNotEmpty()) {
                    item(key = "lists-title") {
                        SectionTitle("قوايم M3U — ${lists.size}")
                    }
                    val chunks = lists.chunked(2)
                    items(items = chunks, key = { chunk -> "m3u:" + chunk.first().id }) { chunk ->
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
                item(key = "tip") {
                    Text(
                        text = "تلميح: «استيراد من ملف» بيقرا سطر get.php أو host,user,pass " +
                            "أو صيغة host/api/user/pass ويضيف الشغال بس",
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Gold,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = Modifier.padding(top = 2.dp, bottom = 1.dp),
    )
}

@Composable
private fun EmptyHint(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "لسه مفيش حسابات — اضغط «+ إضافة حساب Xtream» (السيرفر واسم المستخدم " +
                "وكلمة السر) أو «استيراد من ملف»",
            color = Muted,
            fontSize = 12.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * سطر حساب Xtream: الاسم والسيرفر واسم المستخدم وعدد القنوات وآخر الاشتراك،
 * ومعاه خمس أزرار صغيرة (فتح / تعديل / تحديث / اختبار / حذف).
 */
@Composable
private fun XtreamAccountRow(
    source: IptvSource,
    busy: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = iptvStatusLine(source)
    val host = source.endpoint.removePrefix("http://").removePrefix("https://")
    val user = source.user.orEmpty().ifBlank { "مش متاح" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, IPTV_PANEL_SHAPE)
            .border(1.dp, if (source.active) Line else Line.copy(alpha = 0.5f), IPTV_PANEL_SHAPE)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#${source.slot}  ${source.name}",
                    color = Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$host • $user • ${iptvCount(source.total)} قناة • " +
                        "${iptvCount(source.groupCount)} جروب",
                    color = SoftWhite,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = status.first,
                    color = if (status.second) Live else Muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallButton(
                    label = if (busy) "بيتم التحديث…" else "فتح",
                    enabled = !busy,
                    onAction = onOpen,
                )
                SmallButton(label = "تعديل", enabled = !busy, onAction = onEdit)
                SmallButton(label = "تحديث", enabled = !busy, onAction = onRefresh)
                SmallButton(label = "اختبار", enabled = !busy, onAction = onTest)
                SmallButton(label = "حذف", enabled = !busy, onAction = onDelete)
            }
        }
    }
}

/** كارت قائمة M3U: 4 أزرار كل واحدة عنصر فوكس مستقل (مفيش فوكس جوه فوكس). */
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
            text = "${source.kind.label} • ${iptvCount(source.total)} قناة • " +
                "${iptvCount(source.groupCount)} جروب",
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

/** زرار ذهبي بارز للإضافة — 28dp بخط 11sp عشان ما يتوهش وسط الأزرار. */
@Composable
private fun GoldButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(IPTV_BAR_HEIGHT)
            .background(
                color = if (focused) Gold else Gold.copy(alpha = 0.22f),
                shape = IPTV_SMALL_RADIUS,
            )
            .border(if (focused) 2.dp else 1.dp, Gold, IPTV_SMALL_RADIUS)
            .onFocusChanged { focused = it.isFocused }
            .clickable { if (enabled) onAction() }
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (!enabled) Muted else if (focused) CardNavy else Gold,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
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
                append(if (percent >= 0) "$percent%" else "مش متاح")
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

/** حقل إدخال 30dp بخط 11sp — بيكتب من ريموت التلفزيون (لوحة المفاتيح على الشاشة). */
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
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrect = false,
                ),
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

/**
 * نموذج Xtream: 3 حقول (السيرفر، اسم المستخدم، كلمة السر) + **اختبار الاتصال قبل
 * الحفظ**، وبعدين حفظ وفهرسة القنوات. نفس النموذج بيستخدم للتعديل كمان
 * ([editing] = true).
 */
@Composable
internal fun IptvXtreamForm(
    editing: Boolean,
    host: String,
    user: String,
    password: String,
    busy: Boolean,
    testing: Boolean,
    percent: Int,
    scanned: Int,
    message: String?,
    onHost: (String) -> Unit,
    onUser: (String) -> Unit,
    onPassword: (String) -> Unit,
    onTest: () -> Unit,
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
            text = if (editing) "تعديل حساب Xtream" else "إضافة حساب Xtream",
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = "السيرفر زي ما مزوّد الخدمة باعته: host:port أو رابط player_api كامل",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        FormField(label = "السيرفر", value = host, hint = "host:port", onChange = onHost)
        FormField(label = "اسم المستخدم", value = user, hint = "username", onChange = onUser)
        FormField(
            label = "كلمة السر",
            value = password,
            hint = if (editing) "اكتبها تاني للتعديل" else "••••",
            password = true,
            onChange = onPassword,
        )
        if (busy) IptvProgressBar(percent = percent, scanned = scanned, prefix = "بنسحب القنوات…")
        if (testing) IptvProgressBar(percent = -1, scanned = 0, prefix = "بنجرب الحساب…")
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
                label = if (busy) "بيضيف…" else if (editing) "حفظ التعديل" else "حفظ وإضافة القنوات",
                modifier = Modifier.focusRequester(submitFocus),
                enabled = !busy && !testing,
                onAction = onSubmit,
            )
            SmallButton(
                label = if (testing) "بنجرب…" else "اختبار الاتصال",
                enabled = !busy && !testing,
                onAction = onTest,
            )
            SmallButton(label = "رجوع", enabled = !busy && !testing, onAction = onCancel)
        }
        Text(
            text = "اختبار الاتصال بيسأل player_api.php ويقول: الحساب شغال • صلاحية لحد إمتى • " +
                "عدد القنوات. كلمة السر بتتخزن مشفّرة على الجهاز ومش بتظهر على الشاشة",
            color = Muted,
            fontSize = 10.sp,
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
            text = "ملف .txt — كل حساب ممكن يبقى سطر get.php?username=X&password=Y أو " +
                "host:port,user,pass أو البلوك: السيرفر ثم player_api ثم اليوزر ثم الباسورد",
            color = Muted,
            fontSize = 11.sp,
            maxLines = 3,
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
                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
                contentPadding = PaddingValues(top = 0.dp),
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
