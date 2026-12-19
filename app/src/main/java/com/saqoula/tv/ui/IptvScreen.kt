package com.saqoula.tv.ui

import com.saqoula.tv.ui.theme.DeepNavy

import androidx.compose.ui.draw.clipToBounds

import androidx.compose.ui.zIndex

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.saqoula.tv.data.IptvBuildResult
import com.saqoula.tv.data.IptvImport
import com.saqoula.tv.data.IptvImportOutcome
import com.saqoula.tv.data.IptvIndex
import com.saqoula.tv.data.IptvKind
import com.saqoula.tv.data.IptvRepository
import com.saqoula.tv.data.IptvRow
import com.saqoula.tv.data.IptvRows
import com.saqoula.tv.data.IptvSource
import com.saqoula.tv.data.IptvSources
import com.saqoula.tv.data.IptvSummary
import com.saqoula.tv.data.XtreamProbe
import com.saqoula.tv.data.XtreamSource
import com.saqoula.tv.data.XtreamTest
import com.saqoula.tv.image.RemoteImage
import com.saqoula.tv.ui.theme.CardNavy
import com.saqoula.tv.ui.theme.CardNavyHigh
import com.saqoula.tv.ui.theme.Gold
import com.saqoula.tv.ui.theme.Line
import com.saqoula.tv.ui.theme.Muted
import com.saqoula.tv.ui.theme.SoftWhite
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * شاشة IPTV متعددة المصادر — 0.65.0.
 *
 * أوضاع: «القوايم» (كل حساب Xtream في سطره + كروت M3U + إضافة + استيراد)،
 * «القنوات» (عرض مدمج لكل المصادر النشطة أو لمصدر واحد، بحث، جروبات، صفحات)،
 * نموذج إضافة/تعديل حساب Xtream (فيه اختبار اتصال قبل الحفظ)، نموذج M3U، ولوحة استيراد.
 *
 * كل مصدر ليه فهرسه على القرص (IptvSources) فالحذف والتحديث والفتح بيمشوا على
 * المصدر المطلوب بس، والقنوات بتتدمج بترتيب المصادر مع علامة رقم صغيرة جنب الاسم.
 * ممنوع فوكس جوه فوكس: كل زرار عنصر فوكس مستقل.
 */
@Composable
fun IptvScreen(onBack: () -> Unit, initialQuery: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // شاشة المباراة بتفتح الشاشة دي على اسم القناة جاهز في البحث.
    val starter = initialQuery?.trim().orEmpty()

    var mode by remember {
        mutableStateOf(if (starter.isEmpty()) IptvMode.Playlists else IptvMode.Browser)
    }
    var sources by remember { mutableStateOf<List<IptvSource>>(emptyList()) }
    var note by remember { mutableStateOf<String?>(null) }

    // عمليات الشبكة (إضافة / تحديث / اختبار)
    var busyId by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var percent by remember { mutableStateOf(-1) }
    var scanned by remember { mutableStateOf(0) }

    // نماذج الإضافة
    var m3uName by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var xHost by remember { mutableStateOf("") }
    var xUser by remember { mutableStateOf("") }
    var xPass by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }

    // الاستيراد من ملف
    var importBusy by remember { mutableStateOf(false) }
    var importDone by remember { mutableStateOf(0) }
    var importTotal by remember { mutableStateOf(0) }
    var importLabel by remember { mutableStateOf("") }
    var importOutcome by remember { mutableStateOf<IptvImportOutcome?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }

    // المتصفح
    var selectedId by remember { mutableStateOf<String?>(null) }
    var groupId by remember { mutableStateOf(IptvRepository.ALL_GROUPS) }
    var query by remember { mutableStateOf(starter) }
    var appliedQuery by remember { mutableStateOf(starter) }
    var searchOpen by remember { mutableStateOf(starter.isNotEmpty()) }
    var searchFocused by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<IptvRow>>(emptyList()) }
    var hasMore by remember { mutableStateOf(false) }
    var searchCapped by remember { mutableStateOf(false) }
    var loadingFirst by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf<String?>(null) }
    var indexMissing by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var reloadToken by remember { mutableStateOf(0) }
    var firstPageTick by remember { mutableStateOf(0) }
    var groupSummary by remember { mutableStateOf<IptvSummary?>(null) }
    var playing by remember { mutableStateOf<IptvPlay?>(null) }

    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    val firstChannelFocus = remember { FocusRequester() }

    // 0.90.30: البحث بيتطبق بعد آخر حرف بـ250ms (debounce) والنص بيفضل في الحقل.
    LaunchedEffect(query) {
        val clean = query.trim()
        if (clean == appliedQuery.trim()) return@LaunchedEffect
        if (clean.isNotEmpty()) delay(250)
        appliedQuery = clean
    }

    // أول قراءة: الفهرس القديم (والقائمة القديمة لو موجودة) وبعدين السجل.
    LaunchedEffect(Unit) {
        sources = withContext(Dispatchers.IO) { IptvSources.bootstrap(context) }
    }

    // 0.91.9: مصدر PITA بيتسجل في الخلفية بعد فتح الشاشة — القايمة تتحدث لوحدها.
    LaunchedEffect(com.saqoula.tv.data.RefreshBus.tick) {
        if (com.saqoula.tv.data.RefreshBus.tick == 0) return@LaunchedEffect
        sources = withContext(Dispatchers.IO) { IptvSources.bootstrap(context) }
    }

    val runImport: (List<Uri>) -> Unit = { uris ->
        if (!importBusy && busyId == null) {
            importBusy = true
            importOutcome = null
            importError = null
            importDone = 0
            importTotal = 0
            importLabel = ""
            scope.launch {
                val texts = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri -> IptvImport.readText(context, uri) }
                }
                if (texts.isEmpty()) {
                    importBusy = false
                    importError = "مش قادر أقرا الملف — جرّب ملف .txt تاني"
                } else {
                    val candidates = IptvImport.parse(texts.joinToString("\n"))
                    if (candidates.isEmpty()) {
                        importBusy = false
                        importError = "مفيش حسابات مفهومة في الملف. كل حساب: سطر get.php " +
                            "أو host,user,pass أو البلوك (السيرفر ثم player_api ثم اليوزر ثم الباسورد)"
                    } else {
                        importTotal = candidates.size
                        val outcome = IptvImport.import(context, candidates) { done, total, label ->
                            importDone = done
                            importTotal = total
                            importLabel = label
                        }
                        importOutcome = outcome
                        importLabel = ""
                        importBusy = false
                        sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                        reloadToken += 1
                    }
                }
            }
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) runImport(uris)
    }

    val submitM3u: () -> Unit = {
        val url = m3uUrl.trim()
        when {
            busyId != null -> Unit
            !IptvRepository.isSupportedUrl(url) -> {
                note = "الرابط لازم يبدأ بـ http:// أو https://"
            }

            else -> {
                busyId = "add-m3u"
                note = null
                percent = 0
                scanned = 0
                scope.launch {
                    val created = withContext(Dispatchers.IO) {
                        IptvSources.addM3u(context, m3uName, url)
                    }
                    if (created == null) {
                        busyId = null
                        note = "مش قادر أضيف القائمة"
                    } else {
                        val result = IptvRepository.build(context, url, created.id) { value, count ->
                            percent = value
                            scanned = count
                        }
                        busyId = null
                        percent = -1
                        when (result) {
                            is IptvBuildResult.Ok -> {
                                m3uName = ""
                                m3uUrl = ""
                                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                                selectedId = created.id
                                groupId = IptvRepository.ALL_GROUPS
                                query = ""
                                appliedQuery = ""
                                searchOpen = false
                                firstPageTick = 0
                                reloadToken += 1
                                mode = IptvMode.Browser
                                note = "اتضافت «${created.name}» — " +
                                    "${iptvCount(result.summary.total)} قناة في " +
                                    "${iptvCount(result.summary.groups.size)} جروب"
                            }

                            is IptvBuildResult.Error -> {
                                withContext(Dispatchers.IO) { IptvSources.remove(context, created.id) }
                                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                                note = result.message
                            }
                        }
                    }
                }
            }
        }
    }

    // إضافة حساب جديد أو حفظ تعديل حساب موجود: اختبار الأول، وبعدين حفظ وفهرسة.
    val submitXtream: () -> Unit = {
        val host = XtreamSource.normalizeHost(xHost)
        val editing = editingId?.let { id -> sources.firstOrNull { it.id == id } }
        when {
            busyId != null || testing -> Unit
            host.isBlank() || xUser.isBlank() || xPass.isBlank() -> {
                note = "كمّل التلات حقول: السيرفر واسم المستخدم وكلمة السر"
            }

            else -> {
                busyId = "add-xtream"
                note = null
                percent = 0
                scanned = 0
                val user = xUser.trim()
                val pass = xPass
                scope.launch {
                    val test = XtreamProbe.test(host, user, pass)
                    if (test is XtreamTest.Error) {
                        busyId = null
                        percent = -1
                        note = test.message
                        return@launch
                    }
                    val created = withContext(Dispatchers.IO) {
                        IptvSources.addXtream(context, "", host, user, pass)
                    }
                    if (created == null) {
                        busyId = null
                        percent = -1
                        note = "مش قادر أحفظ الحساب على الجهاز"
                        return@launch
                    }
                    val result = XtreamSource.index(
                        context = context,
                        sourceId = created.id,
                        rawHost = host,
                        user = user,
                        password = pass,
                    ) { value, count ->
                        percent = value
                        scanned = count
                    }
                    busyId = null
                    percent = -1
                    when (result) {
                        is XtreamSource.Result.Ok -> {
                            if (editing != null) {
                                withContext(Dispatchers.IO) { IptvSources.remove(context, editing.id) }
                            }
                            editingId = null
                            xHost = ""
                            xUser = ""
                            xPass = ""
                            sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                            selectedId = created.id
                            groupId = IptvRepository.ALL_GROUPS
                            query = ""
                            appliedQuery = ""
                            searchOpen = false
                            firstPageTick = 0
                            reloadToken += 1
                            mode = IptvMode.Browser
                            note = "اتضاف «${created.name}» — ${iptvCount(result.total)} قناة، " +
                                iptvDaysText(result.expiresAtMs)
                        }

                        is XtreamSource.Result.Error -> {
                            withContext(Dispatchers.IO) { IptvSources.remove(context, created.id) }
                            sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                            note = result.message
                        }
                    }
                }
            }
        }
    }

    // اختبار الحساب من نموذج الإضافة/التعديل — من غير أي حفظ.
    val testForm: () -> Unit = {
        val host = XtreamSource.normalizeHost(xHost)
        if (!testing && busyId == null) {
            if (host.isBlank() || xUser.isBlank() || xPass.isBlank()) {
                note = "كمّل التلات حقول الأول وبعدين جرّب"
            } else {
                testing = true
                note = null
                scope.launch {
                    note = when (val test = XtreamProbe.test(host, xUser.trim(), xPass)) {
                        is XtreamTest.Error -> test.message
                        is XtreamTest.Ok -> XtreamProbe.summary(test)
                    }
                    testing = false
                }
            }
        }
    }

    // اختبار حساب محفوظ: بنفك كلمة السر من الخزنة ومنكتبهاش في أي مكان.
    val testSaved: (IptvSource) -> Unit = { source ->
        if (!testing && busyId == null) {
            testing = true
            note = null
            scope.launch {
                val saved = withContext(Dispatchers.IO) { IptvSources.password(context, source.id) }
                note = if (saved.isNullOrBlank()) {
                    "كلمة السر مش محفوظة — احذف الحساب وأضفه تاني"
                } else {
                    when (val test =
                        XtreamProbe.test(source.endpoint, source.user.orEmpty(), saved)) {
                        is XtreamTest.Error -> "«${source.name}» — ${test.message}"
                        is XtreamTest.Ok -> "«${source.name}» — ${XtreamProbe.summary(test)}"
                    }
                }
                testing = false
            }
        }
    }

    val refresh: (IptvSource) -> Unit = { source ->
        if (busyId == null) {
            busyId = source.id
            percent = 0
            scanned = 0
            note = null
            scope.launch {
                val message = when (source.kind) {
                    IptvKind.M3U -> {
                        val result = IptvRepository.build(
                            context = context,
                            rawUrl = source.endpoint,
                            sourceId = source.id,
                        ) { value, count ->
                            percent = value
                            scanned = count
                        }
                        when (result) {
                            is IptvBuildResult.Ok -> {
                                "اتحدثت «${source.name}» — ${iptvCount(result.summary.total)} قناة"
                            }

                            is IptvBuildResult.Error -> result.message
                        }
                    }

                    IptvKind.XTREAM -> {
                        val saved = withContext(Dispatchers.IO) {
                            IptvSources.password(context, source.id)
                        }
                        if (saved.isNullOrBlank()) {
                            "كلمة السر مش محفوظة — احذف الحساب وأضفه تاني"
                        } else {
                            val result = XtreamSource.index(
                                context = context,
                                sourceId = source.id,
                                rawHost = source.endpoint,
                                user = source.user.orEmpty(),
                                password = saved,
                            ) { value, count ->
                                percent = value
                                scanned = count
                            }
                            when (result) {
                                is XtreamSource.Result.Ok -> {
                                    "اتحدث «${source.name}» — ${iptvCount(result.total)} قناة"
                                }

                                is XtreamSource.Result.Error -> result.message
                            }
                        }
                    }
                }
                busyId = null
                percent = -1
                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                reloadToken += 1
                note = message
            }
        }
    }

    val toggle: (IptvSource) -> Unit = { source ->
        if (busyId == null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    IptvSources.setActive(context, source.id, !source.active)
                }
                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                reloadToken += 1
                note = if (source.active) {
                    "«${source.name}» اتوقفت — مش هتظهر في «كل القوايم»"
                } else {
                    "«${source.name}» بقت نشطة"
                }
            }
        }
    }

    val remove: (IptvSource) -> Unit = { source ->
        if (busyId == null) {
            scope.launch {
                withContext(Dispatchers.IO) { IptvSources.remove(context, source.id) }
                if (selectedId == source.id) selectedId = null
                if (editingId == source.id) editingId = null
                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                reloadToken += 1
                note = "اتحذفت «${source.name}»"
            }
        }
    }

    val editAccount: (IptvSource) -> Unit = { source ->
        if (busyId == null) {
            editingId = source.id
            xHost = source.endpoint
            xUser = source.user.orEmpty()
            xPass = ""
            note = "عدّل السيرفر أو اسم المستخدم، واكتب كلمة السر تاني، وجرب الاتصال"
            mode = IptvMode.AddXtream
        }
    }

    val openBrowser: (String?) -> Unit = { id ->
        selectedId = id
        groupId = IptvRepository.ALL_GROUPS
        query = ""
        appliedQuery = ""
        searchOpen = false
        firstPageTick = 0
        mode = IptvMode.Browser
    }

    val visible = if (selectedId == null) {
        sources.filter { it.active }
    } else {
        sources.filter { it.id == selectedId }
    }
    val visibleKey = visible.joinToString("|") { it.id + ":" + it.total }

    LaunchedEffect(selectedId, reloadToken) {
        val id = selectedId
        groupSummary = if (id == null) {
            null
        } else {
            withContext(Dispatchers.IO) { IptvRepository.summary(context, id) }
        }
    }

    LaunchedEffect(mode, selectedId, groupId, appliedQuery, reloadToken, visibleKey) {
        if (mode != IptvMode.Browser) return@LaunchedEffect
        generation += 1
        val mine = generation
        loadingFirst = true
        loadingMore = false
        readError = null
        indexMissing = false
        // 0.90.30: لما النص يتغير بس، النتايج القديمة تفضل ظاهرة لحد ما الجديدة توصل.
        if (appliedQuery.isBlank()) {
            rows = emptyList()
            hasMore = false
            searchCapped = false
        }
        try {
            val wanted = visible
            val load = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
                if (wanted.isEmpty()) {
                    PageLoad(null, false)
                } else {
                    var present = false
                    for (source in wanted) {
                        if (IptvIndex.present(context, source.id)) {
                            present = true
                            break
                        }
                    }
                    if (!present) {
                        PageLoad(null, false)
                    } else {
                        PageLoad(
                            rows = IptvSources.rows(
                                context = context,
                                sources = wanted,
                                selectedId = selectedId,
                                groupId = groupId,
                                query = appliedQuery,
                                start = 0,
                                size = IptvRepository.PAGE_SIZE,
                            ),
                            present = true,
                        )
                    }
                }
            }
            if (mine != generation) return@LaunchedEffect
            val expected = when {
                selectedId == null -> wanted.sumOf { it.total }
                groupId == IptvRepository.ALL_GROUPS -> groupSummary?.total ?: 0
                else -> groupSummary?.groups?.firstOrNull { it.id == groupId }?.count ?: 0
            }
            val page = load?.rows
            when {
                load == null -> readError = TIMEOUT_MESSAGE
                !load.present -> indexMissing = true
                page == null -> readError = READ_FAILED_MESSAGE
                page.rows.isEmpty() && appliedQuery.isBlank() && expected > 0 -> {
                    readError = READ_FAILED_MESSAGE
                }

                else -> {
                    rows = page.rows
                    hasMore = page.hasMore
                    searchCapped = page.searchCapped
                    firstPageTick += 1
                }
            }
        } catch (error: Exception) {
            if (mine == generation) readError = READ_FAILED_MESSAGE
        } finally {
            if (mine == generation) loadingFirst = false
        }
    }

    LaunchedEffect(listState, rows.size, hasMore, generation) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (last < 0) return@collect
                if (!hasMore || loadingFirst || loadingMore) return@collect
                if (last < rows.size - PAGE_LOOKAHEAD) return@collect
                val wanted = visible
                if (wanted.isEmpty()) return@collect
                val mine = generation
                val from = rows.size
                val wantedSelected = selectedId
                val wantedGroup = groupId
                val wantedQuery = appliedQuery
                loadingMore = true
                try {
                    val page = withTimeoutOrNull(PAGE_TIMEOUT_MS) {
                        IptvSources.rows(
                            context = context,
                            sources = wanted,
                            selectedId = wantedSelected,
                            groupId = wantedGroup,
                            query = wantedQuery,
                            start = from,
                            size = IptvRepository.PAGE_SIZE,
                        )
                    }
                    if (mine == generation && page != null) {
                        rows = rows + page.rows
                        hasMore = page.hasMore
                        searchCapped = page.searchCapped
                    }
                } catch (error: Exception) {
                    if (mine == generation) readError = READ_FAILED_MESSAGE
                } finally {
                    if (mine == generation) loadingMore = false
                }
            }
    }

    LaunchedEffect(firstPageTick) {
        if (firstPageTick <= 0) return@LaunchedEffect
        // 0.90.30: ممنوع سرقة الفوكس من حقل البحث — ده كان سبب إن البحث يقف
        // بعد أول حرف (النتيجة توصل → الفوكس ينط لأول قناة).
        if (searchOpen || searchFocused) return@LaunchedEffect
        delay(80)
        runCatching { firstChannelFocus.requestFocus() }
    }

    // 0.90.30: نتيجة بحث/تغيير مصدر جديدة تبدأ من أول القايمة والهيدر مفتوح.
    LaunchedEffect(appliedQuery, selectedId, groupId) {
        runCatching { listState.scrollToItem(0) }
    }

    BackHandler(enabled = playing == null && busyId == null && !importBusy && !testing) {
        if (mode == IptvMode.Playlists) {
            onBack()
        } else {
            editingId = null
            mode = IptvMode.Playlists
            note = null
        }
    }

    val play: (IptvRow) -> Unit = { row ->
        val primary = IptvSources.playUrl(context, row)
        playing = IptvPlay(
            title = row.channel.name,
            subtitle = groupLabel(row.channel.group),
            url = primary,
        )
        // 0.91.x: القناة اللي ليها أكتر من سيرفر في نفس المصدر — المشغل يجربهم ورا بعض.
        scope.launch {
            val siblings = withContext(Dispatchers.IO) { siblingSources(context, row) }
            val current = playing
            if (current != null && current.url == primary && siblings.size > 1) {
                playing = current.copy(sources = siblings)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        GradientBackdrop {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(TvSafe.SAFE_INSET_DP.dp),
            ) {
                when (mode) {
                    IptvMode.Playlists -> IptvPlaylistsPanel(
                        sources = sources,
                        busyId = busyId,
                        percent = percent,
                        scanned = scanned,
                        note = note,
                        onOpenAll = { openBrowser(null) },
                        onOpen = { source -> openBrowser(source.id) },
                        onRefresh = refresh,
                        onToggle = toggle,
                        onDelete = remove,
                        onEdit = editAccount,
                        onTest = testSaved,
                        onAddM3u = {
                            note = null
                            mode = IptvMode.AddM3u
                        },
                        onAddXtream = {
                            editingId = null
                            xHost = ""
                            xUser = ""
                            xPass = ""
                            note = null
                            mode = IptvMode.AddXtream
                        },
                        onImport = {
                            note = null
                            importOutcome = null
                            importError = null
                            importDone = 0
                            importTotal = 0
                            mode = IptvMode.Import
                        },
                        onQr = {
                            note = null
                            mode = IptvMode.Qr
                        },
                    )

                    IptvMode.AddM3u -> IptvM3uForm(
                        name = m3uName,
                        url = m3uUrl,
                        busy = busyId != null,
                        percent = percent,
                        scanned = scanned,
                        message = note,
                        onName = { m3uName = it },
                        onUrl = { m3uUrl = it },
                        onPaste = {
                            val text = clipboardText(context)
                            if (text.isNullOrBlank()) {
                                note = "مفيش رابط في الحافظة"
                            } else {
                                m3uUrl = text.trim()
                                note = "الرابط اتلزق، اضغط تحميل وإضافة"
                            }
                        },
                        onSubmit = submitM3u,
                        onCancel = {
                            note = null
                            mode = IptvMode.Playlists
                        },
                    )

                    IptvMode.AddXtream -> IptvXtreamForm(
                        editing = editingId != null,
                        host = xHost,
                        user = xUser,
                        password = xPass,
                        busy = busyId != null,
                        testing = testing,
                        percent = percent,
                        scanned = scanned,
                        message = note,
                        onHost = { xHost = it },
                        onUser = { xUser = it },
                        onPassword = { xPass = it },
                        onTest = testForm,
                        onSubmit = submitXtream,
                        onCancel = {
                            editingId = null
                            note = null
                            mode = IptvMode.Playlists
                        },
                    )

                    IptvMode.Import -> IptvImportPanel(
                        busy = importBusy,
                        done = importDone,
                        total = importTotal,
                        label = importLabel,
                        outcome = importOutcome,
                        error = importError,
                        onPick = {
                            importError = null
                            importOutcome = null
                            runCatching { importPicker.launch(arrayOf("*/*")) }
                                .onFailure { importError = "مفيش منتقي ملفات على الجهاز" }
                        },
                        onClose = {
                            importError = null
                            mode = IptvMode.Playlists
                        },
                    )

                    IptvMode.Qr -> IptvQrImportPanel(
                        onClose = {
                            note = null
                            mode = IptvMode.Playlists
                        },
                        onImported = {
                            scope.launch {
                                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }
                                reloadToken += 1
                            }
                        },
                    )

                    IptvMode.Browser -> {
                        val current = sources.firstOrNull { it.id == selectedId }
                        CollapsibleBand(listState = listState, forceExpanded = searchOpen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .zIndex(1f)
                                .clipToBounds()
                                .background(DeepNavy)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AutoSizeText(
                                    text = if (current == null) {
                                        "كل القوايم • ${iptvCount(visible.sumOf { it.total })}"
                                    } else {
                                        "القنوات • ${iptvCount(groupSummary?.total ?: current.total)}"
                                    },
                                    color = Gold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                AutoSizeText(
                                    text = if (current == null) {
                                        "${visible.size} مصدر نشط — القنوات مدموجة بترتيبها"
                                    } else {
                                        "${current.name} • ${iptvCount(current.groupCount)} جروب"
                                    },
                                    color = Muted,
                                    fontSize = 11.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (searchOpen) {
                                    SearchFieldBar(
                                        query = query,
                                        onQuery = { query = it },
                                        onFocus = { searchFocused = it },
                                    )
                                }
                                BarButton(
                                    label = if (searchOpen) "قفل البحث" else "بحث",
                                    onAction = {
                                        searchOpen = !searchOpen
                                        if (!searchOpen) {
                                            query = ""
                                            appliedQuery = ""
                                        }
                                    },
                                )
                                if (current != null) {
                                    BarButton(label = "تحديث", onAction = { refresh(current) })
                                }
                                BarButton(
                                    label = "القوايم",
                                    onAction = {
                                        note = null
                                        mode = IptvMode.Playlists
                                    },
                                )
                            }
                        }
                        }

                        if (busyId != null) {
                            Spacer(Modifier.height(4.dp))
                            IptvProgressBar(percent = percent, scanned = scanned)
                        }

                        val hint = note
                        if (hint != null && busyId == null) {
                            Spacer(Modifier.height(4.dp))
                            AutoSizeText(
                                text = hint,
                                color = Gold,
                                fontSize = 11.sp
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // عمود الفلترة: المصادر + جروبات المصدر المختار.
                            Column(
                                modifier = Modifier
                                    .weight(0.3f)
                                    .fillMaxHeight()
                                    .background(CardNavy, IPTV_PANEL_SHAPE)
                                    .border(1.dp, Line, IPTV_PANEL_SHAPE)
                                    .padding(3.dp),
                            ) {
                                val groups = groupSummary?.groups.orEmpty()
                                LazyColumn(modifier = Modifier.fillMaxSize().clipToBounds()) {
                                    item(key = "src:all") {
                                        GroupRow(
                                            name = "كل القوايم",
                                            count = sources.filter { it.active }.sumOf { it.total },
                                            selected = current == null,
                                            onSelect = { openBrowser(null) },
                                        )
                                    }
                                    items(
                                        items = sources.filter { it.active },
                                        key = { source -> "src:" + source.id },
                                    ) { source ->
                                        GroupRow(
                                            name = "#${source.slot} ${source.name}",
                                            count = source.total,
                                            selected = current?.id == source.id,
                                            onSelect = { openBrowser(source.id) },
                                        )
                                    }
                                    if (current != null) {
                                        item(key = "groups:title") {
                                            Text(
                                                text = "الجروبات",
                                                color = Muted,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(
                                                    horizontal = 4.dp,
                                                    vertical = 2.dp,
                                                ),
                                            )
                                        }
                                        item(key = "g:all") {
                                            GroupRow(
                                                name = "الكل",
                                                count = groupSummary?.total ?: 0,
                                                selected = groupId == IptvRepository.ALL_GROUPS,
                                                onSelect = {
                                                    groupId = IptvRepository.ALL_GROUPS
                                                    firstPageTick = 0
                                                },
                                            )
                                        }
                                        items(items = groups, key = { group -> "g:" + group.id }) { group ->
                                            GroupRow(
                                                name = groupLabel(group.name),
                                                count = group.count,
                                                selected = groupId == group.id,
                                                onSelect = {
                                                    groupId = group.id
                                                    firstPageTick = 0
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            // عمود القنوات
                            Column(
                                modifier = Modifier
                                    .weight(0.7f)
                                    .fillMaxHeight()
                                    .background(CardNavy, IPTV_PANEL_SHAPE)
                                    .border(1.dp, Line, IPTV_PANEL_SHAPE)
                                    .padding(3.dp),
                            ) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxWidth().fillMaxHeight().clipToBounds(),
                                ) {
                                    if (rows.isEmpty()) {
                                        item(key = "state") {
                                            Box(
                                                modifier = Modifier.fillParentMaxSize(),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                AutoSizeText(
                                                    text = when {
                                                        loadingFirst -> "بندوّر في الفهرس…"
                                                        indexMissing -> "مفيش فهرس للمصدر ده — حدثه الأول"
                                                        readError != null -> {
                                                            readError ?: READ_FAILED_MESSAGE
                                                        }

                                                        query.isNotBlank() -> "مفيش قناة بالاسم ده"
                                                        else -> "مفيش قنوات في الجروب ده"
                                                    },
                                                    color = Muted,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(items = rows) { index, row ->
                                            ChannelRow(
                                                row = row,
                                                showSource = selectedId == null,
                                                sourceLabel = visible.firstOrNull { it.id == row.sourceId }?.name,
                                                modifier = if (index == 0) {
                                                    Modifier.focusRequester(firstChannelFocus)
                                                } else {
                                                    Modifier
                                                },
                                                onPlay = { play(row) },
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(Line.copy(alpha = 0.55f)),
                                            )
                                        }
                                    }
                                    if (searchCapped) {
                                        item(key = "capped") {
                                            Text(
                                                text = "ظهرت أول نتيجة من كل قائمة — اكتب كلمة أدق",
                                                color = Gold,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(
                                                    horizontal = 4.dp,
                                                    vertical = 2.dp,
                                                ),
                                            )
                                        }
                                    }
                                    if (loadingMore) {
                                        item(key = "more") {
                                            Text(
                                                text = "بنحمّل صفحة كمان…",
                                                color = Muted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                modifier = Modifier.padding(
                                                    horizontal = 4.dp,
                                                    vertical = 2.dp,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        AutoSizeText(
                            text = when {
                                busyId != null -> {
                                    "بيتم تحميل القنوات…" + if (percent >= 0) " $percent%" else ""
                                }

                                loadingFirst || loadingMore -> "بيتم تحميل القنوات…"
                                else -> {
                                    val stamp = (current?.builtAtMs ?: groupSummary?.builtAtMs) ?: 0L
                                    "آخر تحديث ${iptvClock(stamp)} • " +
                                        "${iptvCount(rows.size)} قناة محمّلة"
                                }
                            },
                            color = Muted,
                            fontSize = 11.sp,
                            modifier = Modifier.fillMaxWidth(),
                            expand = true
                        )
                    }
                }
            }
        }

        val movie = playing
        if (movie != null) {
            TvPlayerScreen(
                title = movie.title,
                subtitle = movie.subtitle,
                url = movie.url,
                isLive = true,
                sources = movie.sources,
                onClose = { playing = null },
            )
        }
    }
}

// ---------------------------------------------------------------------------

private enum class IptvMode { Playlists, Browser, AddM3u, AddXtream, Import, Qr }

private data class IptvPlay(
    val title: String,
    val subtitle: String,
    val url: String,
    val sources: List<com.saqoula.tv.data.PlayerSource> = emptyList(),
)

/**
 * 0.91.x: كل سيرفرات نفس القناة في المصدر المفتوح — القنوات اللي ليها أكتر من سيرفر
 * بتتسجل في M3U بأكتر من سطر بنفس الاسم (أو «الاسم — سيرفر N») والمشغل بيبدل بينهم
 * تلقائيًا لو الأول ما اشتغلش (TvPlayerScreen).
 */
private suspend fun siblingSources(
    context: Context,
    row: IptvRow,
): List<com.saqoula.tv.data.PlayerSource> {
    val base = channelBaseName(row.channel.name)
    val primary = com.saqoula.tv.data.PlayerSource(
        row.channel.name,
        IptvSources.playUrl(context, row),
    )
    // 0.92.0: same channel from every active source, current source first.
    val out = ArrayList<com.saqoula.tv.data.PlayerSource>(8)
    val order = ArrayList<String>(8)
    order.add(row.sourceId)
    runCatching {
        IptvSources.list(context)
            .filter { it.active && it.id != row.sourceId }
            .forEach { order.add(it.id) }
    }
    for (sourceId in order) {
        val page = runCatching {
            IptvRepository.page(
                context = context,
                sourceId = sourceId,
                groupId = IptvRepository.ALL_GROUPS,
                query = base,
                start = 0,
                size = 40,
            )
        }.getOrNull() ?: continue
        page.channels.forEach { channel ->
            if (channelBaseName(channel.name) != base) return@forEach
            val url = IptvSources.playUrl(context, IptvRow(channel, sourceId, row.slot))
            if (url.isNotBlank() && out.none { it.url == url }) {
                out.add(com.saqoula.tv.data.PlayerSource(channel.name, url))
            }
        }
        if (out.size >= 12) break
    }
    if (out.isEmpty()) out.add(primary)
    return out
}

/** اسم القناة بدون لاحقة السيرفر اللي في M3U («Bein Sport 1 — سيرفر 2» ← «Bein Sport 1»). */
private fun channelBaseName(name: String): String {
    val cut = name.indexOf(" — ")
    return (if (cut > 0) name.substring(0, cut) else name).trim()
}

/** نتيجة قراءة أول صفحة: [present] = فيه فهرس على القرص، [rows] = القنوات (أو null). */
private data class PageLoad(val rows: IptvRows?, val present: Boolean)

private const val PAGE_LOOKAHEAD = 12
private const val PAGE_TIMEOUT_MS = 5_000L
private const val TIMEOUT_MESSAGE = "تعذر قراءة الفهرس — حاول تاني"
private const val READ_FAILED_MESSAGE = "تعذر قراءة الفهرس — حاول تاني"

/** أسماء الجروبات الشائعة بالعربي؛ أي جروب مش في القايمة بيتعرض زي ما هو. */
private val groupNames: Map<String, String> = mapOf(
    "general" to "عام",
    "sports" to "رياضة",
    "news" to "أخبار",
    "movies" to "أفلام",
    "kids" to "أطفال",
    "music" to "موسيقى",
    "documentary" to "وثائقي",
    "education" to "تعليم",
    "business" to "أعمال",
    "religious" to "ديني",
    "entertainment" to "ترفيه",
)

private fun groupLabel(raw: String): String {
    val cleaned = raw.trim().substringBefore(";").trim()
    if (cleaned.isEmpty()) return "عام"
    return groupNames[cleaned.lowercase(Locale.ROOT)] ?: cleaned
}

/** «باقي 43 يوم» / «انتهى الاشتراك» / «مش معروف» لرسالة إضافة حساب. */
private fun iptvDaysText(expiresAtMs: Long): String {
    val days = iptvDaysLeft(expiresAtMs)
    return when {
        days < 0L -> "الاشتراك مش معروف"
        days == 0L -> "الاشتراك منتهي"
        else -> "باقي $days يوم"
    }
}

/** زرار صغير 28dp بخط 11sp (نفس مقاس أزرار الرندر). */
@Composable
private fun BarButton(
    label: String,
    modifier: Modifier = Modifier,
    onAction: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .height(IPTV_BAR_HEIGHT)
            .background(if (focused) CardNavyHigh else CardNavy, IPTV_SMALL_RADIUS)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, IPTV_SMALL_RADIUS)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onAction() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (focused) Gold else SoftWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** حقل البحث بنفس ارتفاع الشريط (28dp) وخط 11sp. */
@Composable
private fun SearchFieldBar(
    query: String,
    onQuery: (String) -> Unit,
    onFocus: (Boolean) -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        modifier = Modifier
            .width(220.dp)
            .height(IPTV_BAR_HEIGHT)
            .background(CardNavyHigh, IPTV_SMALL_RADIUS)
            .border(2.dp, Gold, IPTV_SMALL_RADIUS)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (query.isBlank()) {
            Text(text = "اسم القناة…", color = Muted, fontSize = 11.sp, maxLines = 1)
        }
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(color = SoftWhite, fontSize = 11.sp),
            cursorBrush = SolidColor(Gold),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrect = false,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .onFocusChanged { onFocus(it.isFocused) },
        )
    }
}

/** صف جروب/مصدر: 28dp، خط 12sp، العدد على الشمال، وخط ذهبي على الحافة للنشط. */
@Composable
private fun GroupRow(
    name: String,
    count: Int,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IPTV_GROUP_ROW_HEIGHT)
            .padding(vertical = 1.dp)
            .background(
                color = when {
                    selected -> Gold.copy(alpha = 0.12f)
                    focused -> CardNavyHigh
                    else -> CardNavy
                },
                shape = IPTV_SMALL_RADIUS,
            )
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Gold else Color.Transparent,
                IPTV_SMALL_RADIUS,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // الحافة اليمين في RTL هي أول عنصر في الصف: خط ذهبي للنشط.
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (selected) Gold else Color.Transparent),
        )
        Spacer(Modifier.width(4.dp))
        AutoSizeText(
            text = name,
            color = if (selected) Gold else SoftWhite,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
            expand = true
        )
        Text(text = iptvCount(count), color = Muted, fontSize = 11.sp, maxLines = 1)
    }
}

/** صف قناة: 30dp — شعار 20dp + علامة المصدر + اسم 12sp سطر واحد + «تشغيل». */
@Composable
private fun ChannelRow(
    row: IptvRow,
    showSource: Boolean,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    sourceLabel: String? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IPTV_CHANNEL_ROW_HEIGHT)
            .background(if (focused) CardNavyHigh else Color.Transparent, IPTV_SMALL_RADIUS)
            .border(
                if (focused) 2.dp else 0.dp,
                if (focused) Gold else Color.Transparent,
                IPTV_SMALL_RADIUS,
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onPlay() }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RemoteImage(url = row.channel.logo, size = IPTV_LOGO_SIZE, letter = row.channel.name)
        if (showSource) SourceBadge(slot = row.slot)
        val meta = buildString {
            if (showSource && !sourceLabel.isNullOrBlank()) {
                append("#").append(row.slot).append(" ").append(sourceLabel)
            }
            val groupText = groupLabel(row.channel.group)
            if (groupText.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(groupText)
            }
        }
        if (meta.isNotBlank()) {
            AutoSizeText(
                text = refLtr(meta),
                color = Gold,
                fontSize = 10.sp,
                modifier = Modifier.weight(0.45f),
                expand = true
            )
        }
        AutoSizeText(
            text = refLtr(row.channel.name),
            color = SoftWhite,
            fontSize = 12.sp,
            modifier = Modifier.weight(if (meta.isNotBlank()) 0.55f else 1f),
            expand = true
        )
        Box(
            modifier = Modifier
                .height(IPTV_PLAY_BUTTON_HEIGHT)
                .background(
                    if (focused) Gold.copy(alpha = 0.16f) else CardNavy,
                    IPTV_SMALL_RADIUS,
                )
                .border(1.dp, if (focused) Gold else Line, IPTV_SMALL_RADIUS)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "تشغيل",
                color = if (focused) Gold else Muted,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }
}

/** علامة المصدر: مربع 16×14dp برقم القائمة — الشكل الصغير لتعدد المصادر. */
@Composable
private fun SourceBadge(slot: Int) {
    Box(
        modifier = Modifier
            .width(IPTV_BADGE_WIDTH)
            .height(IPTV_BADGE_HEIGHT)
            .background(Gold.copy(alpha = 0.18f), RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "$slot", color = Gold, fontSize = 9.sp, maxLines = 1)
    }
}

private fun clipboardText(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val clip = manager.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context).toString()
}
