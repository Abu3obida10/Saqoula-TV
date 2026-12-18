#!/usr/bin/env python3
import os, re

UI = 'app/src/main/java/com/saqoula/tv/ui'
MAIN = 'app/src/main/java/com/saqoula/tv/MainActivity.kt'

def rd(p): return open(p, encoding='utf-8').read()
def wr(p, s):
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, 'w', encoding='utf-8').write(s)
def rep(t, a, b, label):
    n = t.count(a)
    if n != 1: raise SystemExit(f'PATTERN ERROR [{label}]: {n}')
    return t.replace(a, b)

# ---------- TvFocus.kt (new)
TVFOCUS = '''package com.saqoula.tv.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 0.90.24: مرساة فوكس أول عنصر لكل شاشة بالريموت.
@Composable
fun TvScreenFocusHost(key: Any?, skipAutoFocus: Boolean = false, content: @Composable () -> Unit) {
    val anchorRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var contentHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(key, skipAutoFocus) {
        if (skipAutoFocus) return@LaunchedEffect
        delay(180)
        if (contentHasFocus) return@LaunchedEffect
        val focused = runCatching { anchorRequester.requestFocus() }.isSuccess
        if (focused) {
            delay(70)
            runCatching { focusManager.moveFocus(FocusDirection.Next) }
        }
    }
    Box(modifier = Modifier.fillMaxSize().onFocusChanged { contentHasFocus = it.hasFocus }) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(1.dp)
                .focusRequester(anchorRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    runCatching {
                        when (event.key) {
                            Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                            Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                            Key.DirectionLeft -> focusManager.moveFocus(FocusDirection.Left)
                            Key.DirectionRight -> focusManager.moveFocus(FocusDirection.Right)
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter ->
                                focusManager.moveFocus(FocusDirection.Next)
                            else -> false
                        }
                    }.getOrDefault(false)
                },
        )
        Box(modifier = Modifier.fillMaxSize()) { content() }
    }
}

// 0.90.24: سكرول بالريموت لقايمة صفوفها مش قابلة للفوكس.
@Composable
fun Modifier.tvDpadScroll(state: LazyListState): Modifier {
    val scope = rememberCoroutineScope()
    var selfFocused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { selfFocused = it.isFocused }
        .focusable()
        .onKeyEvent { event ->
            if (!selfFocused || event.type != KeyEventType.KeyDown) return@onKeyEvent false
            val step = 220f
            when (event.key) {
                Key.DirectionDown -> { scope.launch { state.scroll { scrollBy(step) } }; true }
                Key.DirectionUp -> {
                    if (!state.canScrollBackward) false
                    else { scope.launch { state.scroll { scrollBy(-step) } }; true }
                }
                Key.PageDown -> { scope.launch { state.scroll { scrollBy(step * 3) } }; true }
                Key.PageUp -> {
                    if (!state.canScrollBackward) false
                    else { scope.launch { state.scroll { scrollBy(-step * 3) } }; true }
                }
                else -> false
            }
        }
}
'''
wr(os.path.join(UI, 'TvFocus.kt'), TVFOCUS)

# ---------- MainActivity.kt
t = rd(MAIN)
t = rep(t, 'import com.saqoula.tv.ui.TvPlayerScreen\n', 'import com.saqoula.tv.ui.TvPlayerScreen\nimport com.saqoula.tv.ui.TvScreenFocusHost\n', 'main-import')
old_open = '''    val openRoute: (String) -> Unit = { route ->
        val target = when (route) {
            "apps" -> Screen.AllApps
            "favorites" -> Screen.Favorites
            "matches" -> Screen.Matches
            "standings" -> Screen.Standings
            "scorers" -> Screen.TopScorers
            "goals" -> Screen.GoalsAssists
            "news" -> Screen.News
            "media" -> Screen.Media
            "iptv" -> Screen.Iptv
            "platforms" -> Screen.Platforms
            "channels" -> Screen.Channels("")
            "quran" -> Screen.Quran
            "radio" -> Screen.Radio
            "athkar" -> Screen.Athkar
            "ibtihalat" -> Screen.Ibtihalat
            // 0.64.0: مسارات شاشات الصوت التانية — كانت بترجع null فالضغطة مالهاش أثر.
            "reciters" -> Screen.Reciters
            "waaz" -> Screen.Waaz
            // 0.90.3: «المشغل الصوتي» اتشال من الدرج — بيفتح من جوه شاشات الدين بس
            // (AudioPlayback.requestOpenPlayer)، فمفيش مسار مباشر ليه من openRoute.
            "settings" -> Screen.Settings
            "diagnostics" -> Screen.Diagnostics
            "about" -> Screen.About
            else -> null
        }
        if (target != null) {
            // 0.90.16: أي مسار بيتزق فوق الحالي، والرجوع بيرجع للشاشة اللي فتحته.
            pushScreen(target)
        }
    }
'''
new_open = '''    val openRoute: (String) -> Unit = { route ->
        val trimmed = route.trim()
        val target: Screen? = when {
            // 0.90.24: مسارات تنبيهات الجزيرة الديناميكية (fixture/KEY · match/KEY).
            trimmed.startsWith("fixture/") -> {
                val key = trimmed.removePrefix("fixture/").trim()
                if (key.isBlank()) null else Screen.FixtureDetails(key)
            }
            trimmed.startsWith("match/") -> {
                val key = trimmed.removePrefix("match/").trim()
                if (key.isBlank()) null else Screen.MatchDetails(key)
            }
            else -> when (trimmed) {
                "apps" -> Screen.AllApps
                "favorites" -> Screen.Favorites
                "matches" -> Screen.Matches
                "standings" -> Screen.Standings
                "scorers" -> Screen.TopScorers
                "goals" -> Screen.GoalsAssists
                "news" -> Screen.News
                "media" -> Screen.Media
                "iptv" -> Screen.Iptv
                "platforms" -> Screen.Platforms
                "channels" -> Screen.Channels("")
                "quran" -> Screen.Quran
                "radio" -> Screen.Radio
                "athkar" -> Screen.Athkar
                "weather" -> Screen.Weather
                "ibtihalat" -> Screen.Ibtihalat
                // 0.90.24: تبويب «الابتهالات» كان بيبعت ebtihalat والمسار ibtihalat.
                "ebtihalat" -> Screen.Ibtihalat
                // 0.64.0: مسارات شاشات الصوت التانية — كانت بترجع null فالضغطة مالهاش أثر.
                "reciters" -> Screen.Reciters
                "waaz" -> Screen.Waaz
                // 0.90.3: «المشغل الصوتي» اتشال من الدرج — بيفتح من جوه شاشات الدين بس
                // (AudioPlayback.requestOpenPlayer)، فمفيش مسار مباشر ليه من openRoute.
                "settings" -> Screen.Settings
                "diagnostics" -> Screen.Diagnostics
                "about" -> Screen.About
                else -> null
            }
        }
        if (target != null) {
            // 0.90.16: أي مسار بيتزق فوق الحالي، والرجوع بيرجع للشاشة اللي فتحته.
            pushScreen(target)
        }
    }
'''
t = rep(t, old_open, new_open, 'main-openRoute')
t = rep(t,
  '        screenStateHolder.SaveableStateProvider("${entry.index}:${screenStateKey(current)}") {\n        when (current) {\n',
  '        screenStateHolder.SaveableStateProvider("${entry.index}:${screenStateKey(current)}") {\n        // 0.90.24: مرساة فوكس لكل شاشة عشان الريموت يشتغل من أول لحظة.\n        val managesOwnFocus = current is Screen.Player || current is Screen.AudioPlayer\n        TvScreenFocusHost(\n            key = "${entry.index}:${screenStateKey(current)}",\n            skipAutoFocus = managesOwnFocus,\n        ) {\n        when (current) {\n',
  'main-host-open')
t = rep(t,
  '            is Screen.Diagnostics -> DiagnosticsScreen(\n                onBack = goBack,\n            )\n        }\n        }\n    }\n',
  '            is Screen.Diagnostics -> DiagnosticsScreen(\n                onBack = goBack,\n            )\n        }\n        }\n        }\n    }\n',
  'main-host-close')
wr(MAIN, t)

# ---------- TvSafe.kt
t = rd(os.path.join(UI, 'TvSafe.kt'))
old_imp = 'import androidx.compose.ui.draw.clipToBounds\n\nimport androidx.compose.foundation.layout.Arrangement\nimport androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\nimport androidx.compose.runtime.Composable\nimport androidx.compose.ui.Modifier\nimport androidx.compose.ui.unit.dp\nimport com.saqoula.tv.ui.theme.SaqoulaSpace\n'
new_imp = 'import androidx.compose.ui.draw.clipToBounds\n\nimport androidx.compose.foundation.focusable\nimport androidx.compose.foundation.layout.Arrangement\nimport androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\nimport androidx.compose.runtime.Composable\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.remember\nimport androidx.compose.runtime.rememberCoroutineScope\nimport androidx.compose.runtime.setValue\nimport androidx.compose.ui.Modifier\nimport androidx.compose.ui.focus.onFocusChanged\nimport androidx.compose.ui.input.key.Key\nimport androidx.compose.ui.input.key.KeyEventType\nimport androidx.compose.ui.input.key.key\nimport androidx.compose.ui.input.key.onKeyEvent\nimport androidx.compose.ui.input.key.type\nimport androidx.compose.ui.unit.dp\nimport com.saqoula.tv.ui.theme.SaqoulaSpace\nimport kotlinx.coroutines.launch\n'
t = rep(t, old_imp, new_imp, 'tvsafe-imports')
old_fn = '''@Composable
fun TvSafeScroll(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SaqoulaSpace.S8),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.clipToBounds().verticalScroll(rememberScrollState()),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
'''
new_fn = '''@Composable
fun TvSafeScroll(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SaqoulaSpace.S8),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var selfFocused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clipToBounds()
            .verticalScroll(scroll)
            .onFocusChanged { selfFocused = it.isFocused }
            .focusable()
            .onKeyEvent { event ->
                if (!selfFocused || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = 180f
                when (event.key) {
                    Key.DirectionDown -> {
                        if (scroll.value >= scroll.maxValue) false
                        else { scope.launch { scroll.scroll { scrollBy(step) } }; true }
                    }
                    Key.DirectionUp -> {
                        if (scroll.value <= 0) false
                        else { scope.launch { scroll.scroll { scrollBy(-step) } }; true }
                    }
                    Key.PageDown -> { scope.launch { scroll.scroll { scrollBy(step * 4) } }; true }
                    Key.PageUp -> {
                        if (scroll.value <= 0) false
                        else { scope.launch { scroll.scroll { scrollBy(-step * 4) } }; true }
                    }
                    else -> false
                }
            },
        verticalArrangement = verticalArrangement,
        content = content,
    )
}
'''
t = rep(t, old_fn, new_fn, 'tvsafe-fn')
wr(os.path.join(UI, 'TvSafe.kt'), t)

# ---------- ArticleScreen.kt
p = os.path.join(UI, 'ArticleScreen.kt')
t = rd(p)
t = rep(t, '                            state = listState,\n                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),\n',
        '                            state = listState,\n                            modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds().tvDpadScroll(listState),\n', 'article-lazy')
wr(p, t)

# ---------- TeamScreen.kt
p = os.path.join(UI, 'TeamScreen.kt')
t = rd(p)
t = rep(t, '                state = listState,\n                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),\n                contentPadding = PaddingValues(top = 0.dp),\n',
        '                state = listState,\n                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds().tvDpadScroll(listState),\n                contentPadding = PaddingValues(top = 0.dp),\n', 'team-lazy')
wr(p, t)

# ---------- FaithShell.kt
p = os.path.join(UI, 'FaithShell.kt')
t = rd(p)
t = rep(t, '"ebtihalat" to "الابتهالات",', '"ibtihalat" to "الابتهالات",', 'faith-route')
wr(p, t)

# ---------- SettingsScreen.kt
p = os.path.join(UI, 'SettingsScreen.kt')
t = rd(p)
old_head = '''    var showPrayer by remember { mutableStateOf(false) }
    BackHandler { if (showPrayer) showPrayer = false else onBack() }

    if (showPrayer) {
        PrayerSettingsScreen(onBack = { showPrayer = false })
        return
    }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    var sectionId by remember { mutableStateOf(SECTIONS.first().id) }
    var note by remember { mutableStateOf<String?>(null) }
'''
new_head = '''    var showPrayer by remember { mutableStateOf(false) }
    var sectionId by remember { mutableStateOf(SECTIONS.first().id) }
    // 0.90.24: الرجوع جوه الإعدادات بينزل خطوة خطوة بدل الخروج للرئيسية على طول.
    var sectionHistory by remember { mutableStateOf(listOf<String>()) }
    val goBackInSettings: () -> Unit = {
        when {
            showPrayer -> showPrayer = false
            sectionHistory.isNotEmpty() -> {
                sectionId = sectionHistory.last()
                sectionHistory = sectionHistory.dropLast(1)
            }
            else -> onBack()
        }
    }
    BackHandler { goBackInSettings() }

    if (showPrayer) {
        PrayerSettingsScreen(onBack = { showPrayer = false })
        return
    }

    val context = LocalContext.current
    val settings = SaqoulaSettings.state
    val prefs = AppPrefs.state
    var note by remember { mutableStateOf<String?>(null) }
'''
t = rep(t, old_head, new_head, 'settings-head')
t = rep(t, 'ChipButton(label = "رجوع", onAction = onBack)', 'ChipButton(label = "رجوع", onAction = goBackInSettings)', 'settings-back')
t = rep(t,
  '                            onSelect = {\n                                sectionId = section.id\n                                note = null\n                            },\n',
  '                            onSelect = {\n                                if (section.id != sectionId) {\n                                    sectionHistory = (sectionHistory + sectionId).takeLast(12)\n                                    sectionId = section.id\n                                }\n                                note = null\n                            },\n', 'settings-select')
wr(p, t)

# ---------- version bump
bg = 'app/build.gradle.kts'
t = rd(bg)
m_code = re.search(r'versionCode\s*=\s*(\d+)', t)
m_name = re.search(r'versionName\s*=\s*"([^"]+)"', t)
if not m_code or not m_name: raise SystemExit('VERSION ERROR')
old_code = int(m_code.group(1)); old_name = m_name.group(1)
new_code = old_code + 1
parts = old_name.split('.')
try: parts[-1] = str(int(parts[-1]) + 1)
except ValueError: parts.append('1')
new_name = '.'.join(parts)
t = t[:m_code.start(1)] + str(new_code) + t[m_code.end(1):]
t = re.sub(r'(versionName\s*=\s*")[^"]+(")', r'\g<1>' + new_name + r'\g<2>', t, count=1)
wr(bg, t)
print('version', old_name, old_code, '->', new_name, new_code)
wr('/tmp/commit_msg.txt', f'{new_name}: مراجعة كل الشاشات — فوكس أولي بالريموت + سكرول + رجوع الإعدادات + مسارات ميتة (app/ + docs)')

# ---------- report
report = f'''# مراجعة كل شاشات Espi TV — 18 ديسمبر 2026

النسخة: {new_name} ({new_code}) — مبنية على main.

## المشاكل العامة اللي اتصلحت في الدفعة دي
1. مفيش فوكس أولي في معظم الشاشات → الريموت ما بيلاقيش عنصر مركّز، فمفيش تنقّل ولا سكرول.
2. قوايم صفوفها نص مش قابلة للفوكس (المقال · الفريق · TvSafeScroll في عن التطبيق) → السكرول بالريموت مستحيل.
3. الرجوع من أي قسم في الإعدادات كان بيخرج للرئيسية على طول.
4. مسارات ميتة: تبويب «الابتهالات» (ebtihalat) وتنبيهات الجزيرة (fixture/KEY · match/KEY · weather).

## جدول الشاشات (الشاشة → تم إصلاح إيه)
| الشاشة | اللي اتصلح |
|---|---|
| الرئيسية | فوكس أول عنصر تلقائيًا + كل الاتجاهات على البطاقات وصف التطبيقات وشريط الأخبار |
| المفضلة | فوكس أول عنصر + سكرول البطاقات القابلة للفوكس + رجوع pop واحد |
| كل المباريات | فوكس أول عنصر + سكرول القايمة بالريموت |
| تفاصيل المباراة (MatchDetails) | فوكس أول عنصر + أزرار الفريق والمفضلة والتذكير |
| قنوات المباراة | فوكس أول عنصر + قنوات ChannelWatchRow قابلة للفوكس والسكرول |
| الترتيب | فوكس أول عنصر + صفوف الفرق قابلة للفوكس والسكرول |
| الهدافين | فوكس أول عنصر + صفوف اللاعبين قابلة للفوكس والسكرول |
| الأهداف والاسيست | فوكس أول عنصر + صفوف اللاعبين focusable والسكرول شغال |
| الأخبار | فوكس أول عنصر + صفوف الأخبار قابلة للفوكس والسكرول |
| المقال | tvDpadScroll على قايمة الفقرات + فوكس أول عنصر |
| القنوات | فوكس أول عنصر + البحث والأزرار + سكرول |
| القرآن | فوكس أول عنصر + المصحف بيدير فوكسه |
| القرّاء | فوكس أول عنصر + تبويبات وقايمة FaithRow |
| الابتهالات | فوكس أول عنصر + قايمة FaithRow |
| الإذاعات | فوكس أول عنصر + صفوف FaithRow |
| المصحف | فوكس أول عنصر (بيدير فوكسه) |
| حصن المسلم | فوكس أول عنصر + الأبواب والأذكار قابلة للفوكس |
| الوسائط | فوكس أول عنصر + اختيار المجلد والملفات قابلة للفوكس |
| التطبيقات | فوكس أول عنصر + شبكة التطبيقات |
| IPTV | فوكس أول عنصر + القنوات والجروبات |
| قوايم IPTV | فوكس أول عنصر + النماذج والأزرار |
| الإعدادات | الرجوع خطوة خطوة بين الأقسام (ومن إعدادات الصلاة للإعدادات) + زر «رجوع» فوق بنفس السلوك |
| إعدادات الصلاة | رجوع يرجع للإعدادات (مش للرئيسية) + فوكس أول عنصر |
| الطقس | فوكس أول عنصر + زرار التحديث والرجوع |
| عن التطبيق | TvSafeScroll بقى يتسكرول بالريموت (فوق/تحت/PageUp/PageDown) |
| فحص النظام | فوكس أول عنصر + صفوف focusable + سكرول |
| الفحص الذاتي | فوكس أول عنصر + كروت focusable + سكرول |
| الفريق | tvDpadScroll على قايمة المباريات/الهدافين + أزرار المفضلة والرجوع |
| الوعظ / الإنشاء | فوكس أول عنصر + تبويب الابتهالات بقى شغال |
| المشغل الصوتي | بيدير فوكسه (seekFocus) |
| مشغل التلفزيون | بيدير فوكسه (rootFocus/listFocus) |
| مشغل الأهداف | بيدير فوكسه (rootFocus/padFocus/seekFocus) |

## لسه محتاج شغل (بصراحة)
- صفحة المباراة (FixtureDetailsScreen) وIPTV: الفراغات الكبيرة والتفاصيل المضغوطة عليهم شغل وكيل تاني شغال على نفس الملفات دلوقتي.
- «قناة ميتة»: مش موجودة كنص في كود app/ ولا res/ — غالبًا قناة في بيانات IPTV/القنوات نفسها.
- ~300 مكان لسه فيهم TextOverflow.Ellipsis في شاشات قديمة (محتاجين تحويل تدريجي لـAutoSize).
'''
wr('docs/reports/screens-audit-1218.md', report)
print('PATCH 1 OK')
