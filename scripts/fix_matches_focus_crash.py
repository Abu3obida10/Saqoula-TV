#!/usr/bin/env python3
"""fix_matches_focus_crash.py — 0.90.37

1) قفل التطبيق عند الضغط على أي مباراة في «كل المباريات»:
   FixtureDetailsScreen كان فيها Row(Modifier.height(IntrinsicSize.Min)) وجواها
   ShrinkText اللي بقى AutoSizeText (BoxWithConstraints = SubcomposeLayout) بعد تحويل
   0.90.36 — وقياس intrinsics على SubcomposeLayout بيرمي
   IllegalStateException: Asking for intrinsic measurements of SubcomposeLayout
   layouts is not supported.
   الحل: شيل IntrinsicSize.Min من DetailsGrid (ارتفاع تلقائي عادي)، وShrinkText يرجع
   Text عادي (هو أصلاً بيحسب حجم الخط من طول النص).

2) تجميد «كل المباريات» + الفوكس مش شغال:
   - game_details.json (~1MB) وresults_details.json كانوا بيتحللوا على خيط الواجهة
     (GameDetailsSource.load / ResultsDetailsSource.loadAll) → اتنقلوا لـ IO.
   - rows كانت remember على خريطة ticks كلها (بتتغير كل 2 ثانية) → بقت على بصمة
     حالة (جاري/منتهي) + دقيقة واحدة.
   - طلب فوكس أول مرة على فلتر «الكل» بعد الفوكس الأولي للتطبيق.

3) رفع رقم النسخة فوق آخر رقم على main.
"""
from __future__ import annotations
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]


def replace_once(relpath: str, old: str, new: str, label: str = "") -> None:
    path = ROOT / relpath
    text = path.read_text(encoding="utf-8")
    if new and new in text:
        print(f"already applied: {relpath} {label}")
        return
    if not new and old not in text:
        print(f"already applied: {relpath} {label}")
        return
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"ANCHOR FAIL ({count} matches) in {relpath} [{label}]: {old[:90]!r}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"patched {relpath} {label}")


FIX = "app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt"

replace_once(
    FIX,
    "import androidx.compose.ui.text.style.TextAlign\n",
    "import androidx.compose.ui.text.style.TextAlign\n"
    "import androidx.compose.ui.text.style.TextOverflow\n",
    "TextOverflow import",
)
replace_once(
    FIX,
    "import androidx.compose.foundation.layout.IntrinsicSize\n",
    "",
    "drop IntrinsicSize import",
)
replace_once(
    FIX,
    """    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {""",
    """    // 0.90.37: ممنوع IntrinsicSize هنا — جواه AutoSizeText/BoxWithConstraints (SubcomposeLayout)
    // وقياس الـintrinsics عليهم بيرمي IllegalStateException ويقفل التطبيق أول ما تفتح أي مباراة.
    // الارتفاع بقى تلقائي (أطول عمود) وكل عمود بياخد وزنه من غير fillMaxHeight.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {""",
    "DetailsGrid Row no IntrinsicSize",
)
replace_once(
    FIX,
    """        DetailSection(
            title = "معلومات المباراة",
            modifier = Modifier.weight(if (showLast) 1.2f else 1f).fillMaxHeight(),
        ) {""",
    """        DetailSection(
            title = "معلومات المباراة",
            modifier = Modifier.weight(if (showLast) 1.2f else 1f),
        ) {""",
    "drop fillMaxHeight 1.2",
)
replace_once(
    FIX,
    """            DetailSection(
                title = "آخر 5 مباريات",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {""",
    """            DetailSection(
                title = "آخر 5 مباريات",
                modifier = Modifier.weight(1f),
            ) {""",
    "drop fillMaxHeight 1",
)
replace_once(
    FIX,
    """    val size = (maxFontSize.value * factor).coerceAtLeast(minFontSize.value).sp
    AutoSizeText(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 2f).sp,
        fontWeight = fontWeight,
        textAlign = textAlign,
        modifier = modifier
    )
}""",
    """    val size = (maxFontSize.value * factor).coerceAtLeast(minFontSize.value).sp
    // 0.90.37: Text عادي بدل AutoSizeText — الـSubcomposeLayout مش متوافق مع IntrinsicSize
    // وسطر فيه نص طويل بيتصغّر بالفعل من الحسبة اللي فوق.
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 2f).sp,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}""",
    "ShrinkText plain Text",
)

MS = "app/src/main/java/com/saqoula/tv/ui/MatchesScreen.kt"

replace_once(
    MS,
    "import com.saqoula.tv.data.LiveTick\n",
    "import com.saqoula.tv.data.LiveTick\nimport com.saqoula.tv.data.LiveTicks\n",
    "LiveTicks import",
)
replace_once(
    MS,
    "import kotlinx.coroutines.delay\n",
    "import kotlinx.coroutines.Dispatchers\nimport kotlinx.coroutines.delay\nimport kotlinx.coroutines.withContext\n",
    "coroutines imports",
)
replace_once(
    MS,
    """    val context = LocalContext.current
    val ticks = rememberLiveTicks()
    val activeFilter = MatchesFilter.fromKey(AppPrefs.state.matchesFilter)
""",
    """    val context = LocalContext.current
    // 0.90.37: بنسمع للتيك اللحظي من غير ما كل تحديث (نتيجة/دقيقة كل 2 ثانية) يعيد رسم
    // الشاشة كلها. بنسجّل بس بصمة حالة المباريات (جاري / منتهي / عادي) وبتتغير بس لما
    // حالة مباراة تتغير — فالقايمة مش بتتبني تاني ولا الكروت بتتعاد كل ثانية.
    var liveStatusTick by remember { mutableStateOf(0) }
    var liveStatusSignature by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        LiveTicks.start(context.applicationContext)
        LiveTicks.acquire()
        try {
            LiveTicks.ticks.collect { map ->
                val next = map.values.joinToString("|") { t ->
                    val state = when {
                        t.isLive -> 1
                        t.isFinished -> 2
                        else -> 0
                    }
                    t.gameId.toString() + ":" + state
                }
                if (next != liveStatusSignature) {
                    liveStatusSignature = next
                    liveStatusTick += 1
                }
            }
        } finally {
            LiveTicks.release()
        }
    }
    val activeFilter = MatchesFilter.fromKey(AppPrefs.state.matchesFilter)
""",
    "live status signature",
)
replace_once(
    MS,
    """    val dayOffset = MatchesUiMemory.dayOffset
    val allDays = MatchesUiMemory.allDays
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
""",
    """    val dayOffset = MatchesUiMemory.dayOffset
    val allDays = MatchesUiMemory.allDays
    val listState = rememberLazyListState()
    rememberTvListFocus(listState)
    // 0.90.37: أول فوكس في الشاشة على فلتر «الكل» — من غيرها الشاشة كانت بتفتح
    // والفوكس ضايع على الجذر فأسهم الريموت مش بتنقل بين التبويبات/الفلاتر/الكروت.
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(240L)
        runCatching { initialFocus.requestFocus() }
    }
""",
    "initial focus",
)
replace_once(
    MS,
    """    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = mutableMapOf<String, String>()
        for (clubId in clubIds) {
            val name = RemoteData.teamProfile(clubId)?.competition
            if (name != null) loaded[clubId] = name
        }
        if (loaded.isNotEmpty()) competitions = loaded
    }

    LaunchedEffect(attempt) {
        loading = true
        failed = false
        val loaded = RemoteData.fixtures()
        fixtures = loaded.orEmpty()
        fixturesLoadedAt = System.currentTimeMillis()
        failed = loaded.isNullOrEmpty()
        loading = false
    }
""",
    """    LaunchedEffect(matches) {
        val clubIds = matches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
        if (clubIds.isEmpty()) return@LaunchedEffect
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val map = mutableMapOf<String, String>()
                for (clubId in clubIds) {
                    val name = RemoteData.teamProfile(clubId)?.competition
                    if (name != null) map[clubId] = name
                }
                map
            }
        }.getOrDefault(emptyMap())
        if (loaded.isNotEmpty()) competitions = loaded
    }

    LaunchedEffect(attempt) {
        loading = true
        failed = false
        // 0.90.37: قراءة الشبكة والتحليل على خيط IO — مفيش شغل تقيل على خيط الواجهة.
        val loaded = runCatching {
            withContext(Dispatchers.IO) { RemoteData.fixtures() }
        }.getOrNull()
        fixtures = loaded.orEmpty()
        fixturesLoadedAt = System.currentTimeMillis()
        failed = loaded.isNullOrEmpty()
        loading = false
    }
""",
    "fixtures load IO",
)
replace_once(
    MS,
    """        while (true) {
            val fresh = RemoteData.fixtures()
            if (!fresh.isNullOrEmpty()) {
                fixtures = fresh
                fixturesLoadedAt = System.currentTimeMillis()
                failed = false
            }
            delay(60_000L)
        }
""",
    """        while (true) {
            val fresh = runCatching {
                withContext(Dispatchers.IO) { RemoteData.fixtures() }
            }.getOrNull()
            if (!fresh.isNullOrEmpty()) {
                fixtures = fresh
                fixturesLoadedAt = System.currentTimeMillis()
                failed = false
            }
            delay(60_000L)
        }
""",
    "fixtures refresh IO",
)
replace_once(
    MS,
    """    LaunchedEffect(attempt) {
        val loaded = GameDetailsSource.load()
        if (!loaded.isNullOrEmpty()) details = loaded
        val loadedResults = ResultsDetailsSource.loadAll()
        if (!loadedResults.isNullOrEmpty()) resultDetails = loadedResults
    }
""",
    """    // 0.90.37: game_details (~1MB) وresults_details بيتحللوا على IO مش على خيط الواجهة؛
    // قبل كده كانوا بيجمّدوا الشاشة ثواني أول ما تفتح (وكانت بتوصل لشاشة «مفيش استجابة»).
    LaunchedEffect(attempt) {
        val loaded = runCatching {
            withContext(Dispatchers.IO) {
                val gameMap = runCatching { GameDetailsSource.load() }.getOrNull()
                val resultsMap = runCatching { ResultsDetailsSource.loadAll() }.getOrNull()
                gameMap to resultsMap
            }
        }.getOrNull()
        val gameMap = loaded?.first
        val resultsMap = loaded?.second
        if (!gameMap.isNullOrEmpty()) details = gameMap
        if (!resultsMap.isNullOrEmpty()) resultDetails = resultsMap
    }
""",
    "details/results IO",
)
replace_once(
    MS,
    """    val zone = remember { CairoZone }
    val today = LocalDate.now(CairoZone)
    val favoriteTeams = (FavoritesRepository.teams + AppPrefs.state.favoriteTeam)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val favoriteCompetitions = AppPrefs.state.favoriteCompetitions
    val rows = remember(
        filterIndex,
        dayOffset,
        allDays,
        activeFilter,
        ordered,
        fixtures,
        competitions,
        details,
        ticks,
        favoriteTeams,
        favoriteCompetitions,
    ) {
        buildRows(
            filterIndex = filterIndex,
            dayOffset = dayOffset,
            filter = activeFilter,
            ticks = ticks,
            followed = ordered,
            fixtures = fixtures,
            competitions = competitions,
            details = details,
            favoriteTeams = favoriteTeams,
            favoriteCompetitions = favoriteCompetitions,
            zone = zone,
            today = today,
        )
    }
""",
    """    val zone = remember { CairoZone }
    // 0.90.37: دقيقة واحدة بتغيّر مفاتيح الفلترة الزمنية (قادمة ← مباشر ← انتهت) من غير
    // ما القايمة تتبني كل ثانيتين مع كل تيك.
    var minuteBucket by remember { mutableStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            val next = System.currentTimeMillis() / 60_000L
            if (next != minuteBucket) minuteBucket = next
        }
    }
    val today = LocalDate.now(CairoZone)
    val favoriteTeams = (FavoritesRepository.teams + AppPrefs.state.favoriteTeam)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val favoriteCompetitions = AppPrefs.state.favoriteCompetitions
    val rows = remember(
        filterIndex,
        dayOffset,
        allDays,
        activeFilter,
        ordered,
        fixtures,
        competitions,
        details,
        liveStatusTick,
        minuteBucket,
        today,
        favoriteTeams,
        favoriteCompetitions,
    ) {
        buildRows(
            filterIndex = filterIndex,
            dayOffset = dayOffset,
            filter = activeFilter,
            ticks = LiveTicks.ticks.value,
            followed = ordered,
            fixtures = fixtures,
            competitions = competitions,
            details = details,
            favoriteTeams = favoriteTeams,
            favoriteCompetitions = favoriteCompetitions,
            zone = zone,
            today = today,
        )
    }
""",
    "rows keyed on status not ticks",
)
replace_once(
    MS,
    """                    MatchesFilter.values().forEach { filter ->
                        ChipButton(
                            label = filter.label,
                            selected = activeFilter == filter,
                            onAction = {
                                AppPrefs.setMatchesFilter(context, filter.key)
                            },
                        )
                    }
""",
    """                    MatchesFilter.values().forEach { filter ->
                        ChipButton(
                            label = filter.label,
                            selected = activeFilter == filter,
                            modifier = if (filter == activeFilter) {
                                Modifier.focusRequester(initialFocus)
                            } else {
                                Modifier
                            },
                            onAction = {
                                AppPrefs.setMatchesFilter(context, filter.key)
                            },
                        )
                    }
""",
    "filter chip focusRequester",
)

gradle = ROOT / "app/build.gradle.kts"
text = gradle.read_text(encoding="utf-8")
m = re.search(r"versionCode\s*=\s*(\d+)", text)
if not m:
    raise SystemExit("versionCode not found")
old_code = int(m.group(1))
new_code = old_code + 1
text = text[: m.start(1)] + str(new_code) + text[m.end(1):]
nv = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', text)
if not nv:
    raise SystemExit("versionName not found")
old_name = f"{nv.group(1)}.{nv.group(2)}.{nv.group(3)}"
new_name = f"{nv.group(1)}.{nv.group(2)}.{int(nv.group(3)) + 1}"
text = text[: nv.start(0)] + f'versionName = "{new_name}"' + text[nv.end(0):]
gradle.write_text(text, encoding="utf-8")
print(f"version {old_name} ({old_code}) -> {new_name} ({new_code})")
print("ALL PATCHES APPLIED")
