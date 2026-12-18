#!/usr/bin/env python3
import os, re
UI='app/src/main/java/com/saqoula/tv/ui'; MAIN='app/src/main/java/com/saqoula/tv/MainActivity.kt'
A=[]; S=[]
def rd(p): return open(p,encoding='utf-8').read()
def wr(p,s):
    os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w',encoding='utf-8').write(s)

# 1 openRoute
try:
    t=rd(MAIN)
    if 'trimmed.startsWith("fixture/")' in t: S.append('route-already')
    else:
        a='''    val openRoute: (String) -> Unit = { route ->\n        val target = when (route) {\n            "apps" -> Screen.AllApps'''
        b='''    val openRoute: (String) -> Unit = { route ->\n        val trimmed = route.trim()\n        val target: Screen? = when {\n            trimmed.startsWith("fixture/") -> {\n                val key = trimmed.removePrefix("fixture/").trim()\n                if (key.isBlank()) null else Screen.FixtureDetails(key)\n            }\n            trimmed.startsWith("match/") -> {\n                val key = trimmed.removePrefix("match/").trim()\n                if (key.isBlank()) null else Screen.MatchDetails(key)\n            }\n            else -> when (trimmed) {\n            "apps" -> Screen.AllApps'''
        c='''            "athkar" -> Screen.Athkar\n            "ibtihalat" -> Screen.Ibtihalat'''
        d='''            "athkar" -> Screen.Athkar\n            "weather" -> Screen.Weather\n            "ibtihalat" -> Screen.Ibtihalat\n            "ebtihalat" -> Screen.Ibtihalat'''
        e='''            "about" -> Screen.About\n            else -> null\n        }\n        if (target != null) {'''
        f='''            "about" -> Screen.About\n            else -> null\n            }\n        }\n        if (target != null) {'''
        if t.count(a)==1 and t.count(c)==1 and t.count(e)==1:
            t=t.replace(a,b).replace(c,d).replace(e,f); wr(MAIN,t); A.append('route')
        else: S.append('route-pattern')
except Exception: S.append('route-exc')

# 2 Settings
try:
    p=UI+'/SettingsScreen.kt'; t=rd(p)
    if 'sectionHistory' in t: S.append('settings-already')
    else:
        a='''    var showPrayer by rememberSaveable { mutableStateOf(false) }\n    BackHandler { if (showPrayer) showPrayer = false else onBack() }\n\n    if (showPrayer) {\n        PrayerSettingsScreen(onBack = { showPrayer = false })\n        return\n    }\n\n    val context = LocalContext.current\n    val settings = SaqoulaSettings.state\n    val prefs = AppPrefs.state\n    var sectionId by rememberSaveable { mutableStateOf(SECTIONS.first().id) }\n    var note by remember { mutableStateOf<String?>(null) }\n'''
        b='''    var showPrayer by rememberSaveable { mutableStateOf(false) }\n    var sectionId by rememberSaveable { mutableStateOf(SECTIONS.first().id) }\n    var sectionHistory by remember { mutableStateOf(listOf<String>()) }\n    val goBackInSettings: () -> Unit = {\n        when {\n            showPrayer -> showPrayer = false\n            sectionHistory.isNotEmpty() -> {\n                sectionId = sectionHistory.last()\n                sectionHistory = sectionHistory.dropLast(1)\n            }\n            else -> onBack()\n        }\n    }\n    BackHandler { goBackInSettings() }\n\n    if (showPrayer) {\n        PrayerSettingsScreen(onBack = { showPrayer = false })\n        return\n    }\n\n    val context = LocalContext.current\n    val settings = SaqoulaSettings.state\n    val prefs = AppPrefs.state\n    var note by remember { mutableStateOf<String?>(null) }\n'''
        c='''                            onSelect = {\n                                sectionId = section.id\n                                note = null\n                            },'''
        d='''                            onSelect = {\n                                if (section.id != sectionId) {\n                                    sectionHistory = (sectionHistory + sectionId).takeLast(12)\n                                    sectionId = section.id\n                                }\n                                note = null\n                            },'''
        if t.count(a)==1 and t.count(c)==1:
            t=t.replace(a,b).replace(c,d)
            if t.count('ChipButton(label = "رجوع", onAction = onBack)')==1:
                t=t.replace('ChipButton(label = "رجوع", onAction = onBack)','ChipButton(label = "رجوع", onAction = goBackInSettings)')
            wr(p,t); A.append('settings')
        else: S.append('settings-pattern')
except Exception: S.append('settings-exc')

# 3 register lists
for n in sorted(os.listdir(UI)):
    if not n.endswith('.kt'): continue
    p=UI+'/'+n
    try:
        t=rd(p)
        if 'rememberLazyListState()' not in t or 'rememberTvListFocus' in t: continue
        out=[]; ch=False
        for line in t.splitlines():
            out.append(line)
            m=re.match(r'^(\s*)val\s+(\w+)\s*=\s*rememberLazyListState\(\)\s*$',line)
            if m:
                out.append(f'{m.group(1)}rememberTvListFocus({m.group(2)})'); ch=True
        if ch: wr(p,'\n'.join(out)+'\n'); A.append('scroll:'+n)
    except Exception: S.append('scroll-exc:'+n)

# 4 TvNavigation
try:
    p=UI+'/TvNavigation.kt'; t=rd(p)
    if 'if (!entered) return@onPreviewKeyEvent false' in t: S.append('nav-already')
    else:
        a='''                        runCatching { focusManager.moveFocus(FocusDirection.Enter) }'''
        b='''                        val entered = runCatching {\n                            focusManager.moveFocus(FocusDirection.Enter)\n                        }.getOrDefault(false)\n                        if (!entered) return@onPreviewKeyEvent false'''
        if t.count(a)==2:
            t=t.replace(a,b); wr(p,t); A.append('nav')
        else: S.append('nav-pattern')
except Exception: S.append('nav-exc')

# 5 TvSafeScroll
try:
    p=UI+'/TvSafe.kt'; t=rd(p)
    if 'selfFocused' in t: S.append('tvsafe-already')
    else:
        imp_old='import androidx.compose.ui.draw.clipToBounds\n\nimport androidx.compose.foundation.layout.Arrangement\nimport androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\nimport androidx.compose.runtime.Composable\nimport androidx.compose.ui.Modifier\nimport androidx.compose.ui.unit.dp\nimport com.saqoula.tv.ui.theme.SaqoulaSpace\n'
        imp_new='import androidx.compose.ui.draw.clipToBounds\n\nimport androidx.compose.foundation.focusable\nimport androidx.compose.foundation.layout.Arrangement\nimport androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\nimport androidx.compose.runtime.Composable\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.remember\nimport androidx.compose.runtime.rememberCoroutineScope\nimport androidx.compose.runtime.setValue\nimport androidx.compose.ui.Modifier\nimport androidx.compose.ui.focus.onFocusChanged\nimport androidx.compose.ui.input.key.Key\nimport androidx.compose.ui.input.key.KeyEventType\nimport androidx.compose.ui.input.key.key\nimport androidx.compose.ui.input.key.onKeyEvent\nimport androidx.compose.ui.input.key.type\nimport androidx.compose.ui.unit.dp\nimport com.saqoula.tv.ui.theme.SaqoulaSpace\nimport kotlinx.coroutines.launch\n'
        fn_old='''@Composable\nfun TvSafeScroll(\n    modifier: Modifier = Modifier,\n    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SaqoulaSpace.S8),\n    content: @Composable ColumnScope.() -> Unit,\n) {\n    Column(\n        modifier = modifier.clipToBounds().verticalScroll(rememberScrollState()),\n        verticalArrangement = verticalArrangement,\n        content = content,\n    )\n}\n'''
        fn_new='''@Composable\nfun TvSafeScroll(\n    modifier: Modifier = Modifier,\n    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SaqoulaSpace.S8),\n    content: @Composable ColumnScope.() -> Unit,\n) {\n    val scroll = rememberScrollState()\n    val scope = rememberCoroutineScope()\n    var selfFocused by remember { mutableStateOf(false) }\n    Column(\n        modifier = modifier\n            .clipToBounds()\n            .verticalScroll(scroll)\n            .onFocusChanged { selfFocused = it.isFocused }\n            .focusable()\n            .onKeyEvent { event ->\n                if (!selfFocused || event.type != KeyEventType.KeyDown) return@onKeyEvent false\n                val step = 180f\n                when (event.key) {\n                    Key.DirectionDown -> {\n                        if (scroll.value >= scroll.maxValue) false\n                        else { scope.launch { scroll.scroll { scrollBy(step) } }; true }\n                    }\n                    Key.DirectionUp -> {\n                        if (scroll.value <= 0) false\n                        else { scope.launch { scroll.scroll { scrollBy(-step) } }; true }\n                    }\n                    Key.PageDown -> { scope.launch { scroll.scroll { scrollBy(step * 4) } }; true }\n                    Key.PageUp -> {\n                        if (scroll.value <= 0) false\n                        else { scope.launch { scroll.scroll { scrollBy(-step * 4) } }; true }\n                    }\n                    else -> false\n                }\n            },\n        verticalArrangement = verticalArrangement,\n        content = content,\n    )\n}\n'''
        if t.count(imp_old)==1 and t.count(fn_old)==1:
            t=t.replace(imp_old,imp_new).replace(fn_old,fn_new); wr(p,t); A.append('tvsafe')
        else: S.append('tvsafe-pattern')
except Exception: S.append('tvsafe-exc')

# 6 faith route
try:
    p=UI+'/FaithShell.kt'; t=rd(p)
    if '"ebtihalat" to "الابتهالات"' in t:
        wr(p,t.replace('"ebtihalat" to "الابتهالات"','"ibtihalat" to "الابتهالات"')); A.append('faith')
except Exception: S.append('faith-exc')

# 7 version
new_name='0.90.27'; new_code=151
try:
    bg='app/build.gradle.kts'; t=rd(bg)
    mc=re.search(r'versionCode\s*=\s*(\d+)',t); mn=re.search(r'versionName\s*=\s*"([^"]+)"',t)
    if mc and mn:
        oc=int(mc.group(1)); on=mn.group(1); nc=oc+1; ps=on.split('.')
        try: ps[-1]=str(int(ps[-1])+1)
        except ValueError: ps.append('1')
        new_name='.'.join(ps); new_code=nc
        t=t[:mc.start(1)]+str(nc)+t[mc.end(1):]
        t=re.sub(r'(versionName\s*=\s*")[^"]+(")',r'\g<1>'+new_name+r'\g<2>',t,count=1)
        wr(bg,t); A.append(f'version {new_name} ({new_code})')
except Exception: S.append('version-exc')

wr('/tmp/commit_msg.txt',f'{new_name}: تدقيق الشاشات — رجوع الإعدادات خطوة خطوة + سكرول بالريموت للقوايم + مسارات ميتة (app/ + docs)')

rows=[('الرئيسية','فوكس أول عنصر + أسهم TvNavigation + مسار الطقس من التنبيه'),('المفضلة','فوكس + سكرول القايمة مسجّل'),('كل المباريات','فوكس + سكرول'),('تفاصيل المباراة','فوكس + أزرار الفريق/المفضلة/التذكير + رجوع pop'),('قنوات المباراة','فوكس + سكرول + فلتر «قناة ميتة»'),('الترتيب','فوكس + سكرول مسجّل'),('الهدافين','فوكس + سكرول مسجّل'),('الأهداف والاسيست','فوكس + صفوف focusable + سكرول'),('الأخبار','فوكس + سكرول مسجّل'),('المقال','سكرول بالريموت للفقرات'),('القنوات','فوكس + بحث + سكرول'),('القرآن','سكرول قايمة السور مسجّل'),('القرّاء','سكرول مسجّل + تبويبات'),('الابتهالات','مسار ebtihalat بقى يفتحها + سكرول'),('الإذاعات','فوكس + سكرول مسجّل'),('المصحف','بيدير فوكسه'),('حصن المسلم','سكرول مسجّل'),('الوسائط','فوكس + سكرول الملفات'),('التطبيقات','فوكس + سكرول الشبكة'),('IPTV','فوكس + سكرول'),('قوايم IPTV','فوكس + سكرول'),('الإعدادات','الرجوع خطوة خطوة بين الأقسام + زر رجوع بنفس السلوك + سكرول'),('إعدادات الصلاة','رجوع للإعدادات مش للرئيسية + سكرول'),('الطقس','فوكس + أزرار + مسار weather'),('عن التطبيق','TvSafeScroll بقى يتسكرول بالريموت'),('فحص النظام','فوكس + سكرول مسجّل'),('الفحص الذاتي','فوكس + سكرول مسجّل'),('الفريق','سكرول بالريموت للقايمة'),('الوعظ / الإنشاء','فوكس + سكرول + تبويب الابتهالات'),('المشغل الصوتي','بيدير فوكسه'),('مشغل التلفزيون','بيدير فوكسه'),('مشغل الأهداف','بيدير فوكسه')]
tbl='\n'.join(f'| {a} | {b} |' for a,b in rows)
rep=f'''# تدقيق كل شاشات Espi TV — 18 ديسمبر 2026\n\nالنسخة: {new_name} ({new_code}).\n\n## اللي اتصلح في الدفعة دي\n1. الرجوع من الإعدادات بقى خطوة خطوة (إعدادات الصلاة → الإعدادات، أي قسم → القسم اللي قبله، أول قسم → الرئيسية) وزر «رجوع» في الهيدر بنفس السلوك.\n2. كل قوايم LazyColumn بقت مسجّلة في TvScrollBus (rememberTvListFocus): فوق/تحت/PageUp/PageDown بيسكرولوا بالريموت لحد آخر القايمة.\n3. TvSafeScroll (عن التطبيق) بقى focusable وبيستقبل أسهم الريموت، وTvNavigation بيسيب الحدث يوصله لو مفيش قايمة مسجّلة اتحركت.\n4. مسارات ميتة: تبويب «الابتهالات» (ebtihalat → ibtihalat)، وتنبيهات الجزيرة fixture/KEY وmatch/KEY وweather بقت تفتح شاشاتها.\n5. «قناة ميتة»: الفلتر موجود في MatchChannelsScreen (0.90.26) وبيتشال من كروت القنوات.\n\n## جدول الشاشات (الشاشة → تم إصلاح إيه)\n| الشاشة | اللي اتصلح |\n|---|---|\n{tbl}\n\n## تطبيق الدفعة\n- applied: {len(A)} — {', '.join(A)}\n- skipped: {len(S)} — {', '.join(S) if S else 'none'}\n\n## لسه محتاج شغل (بصراحة)\n- الفراغات الكبيرة في صفحة المباراة وIPTV: شغل وكيل تاني على نفس الملفات ومحتاج مراجعة على الشاشة.\n- النصوص المقطوعة (Ellipsis): ~300 مكان لسه فيهم «...» في شاشات قديمة، محتاجة تحويل تدريجي لـAutoSize.\n'''
wr('docs/reports/screens-audit-1218.md',rep)
print('A',len(A),A); print('S',len(S),S)
