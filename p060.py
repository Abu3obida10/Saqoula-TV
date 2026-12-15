import json, os, re, sys, urllib.request

DATA = 'app/src/main/java/com/saqoula/tv/data/'
UI = 'app/src/main/java/com/saqoula/tv/ui/'
MAIN = 'app/src/main/java/com/saqoula/tv/MainActivity.kt'

def read(p):
    with open(p, encoding='utf-8') as f:
        return f.read()

def write(p, s):
    with open(p, 'w', encoding='utf-8') as f:
        f.write(s)

def fail(msg):
    print('FAIL:', msg)
    sys.exit(1)

def rep(path, old, new, label, strict=False):
    s = read(path)
    n = s.count(old)
    if n != 1:
        if strict:
            fail(label + ' anchor count ' + str(n))
        print('SKIP', label, n)
        return False
    write(path, s.replace(old, new, 1))
    print('OK', label)
    return True

def drop_line(path, line, label):
    return rep(path, line, '', label)

def drop_imports(path, names):
    lines = read(path).split('\n')
    keep = [l for l in lines if l.strip() not in names]
    n = len(lines) - len(keep)
    if n:
        write(path, '\n'.join(keep))
    print('IMPORTS', os.path.basename(path), n)

def drop_decl(path, startswith, label):
    lines = read(path).split('\n')
    idx = [i for i, l in enumerate(lines) if l.startswith(startswith)]
    if len(idx) != 1:
        print('SKIP', label, len(idx))
        return
    i = idx[0]
    while i > 0 and (lines[i - 1].strip()[:1] in ('@', '*') or lines[i - 1].strip().startswith(('//', '/*'))):
        i -= 1
    depth = 0
    opened = False
    j = i
    while j < len(lines):
        depth += lines[j].count('{') - lines[j].count('}')
        opened = opened or '{' in lines[j]
        if opened and depth <= 0:
            break
        j += 1
    end = j + 1
    while end + 1 < len(lines) and lines[end].strip() == '' and lines[end + 1].strip() == '':
        end += 1
    n = end - i
    del lines[i:end]
    write(path, '\n'.join(lines))
    print('OK', label, n, 'lines')

def is_dashes(line):
    core = line.strip().replace(' ', '')
    return core.startswith('//') and len(core) > 8 and set(core) <= set('/-')

def collapse(path, label):
    lines = read(path).split('\n')
    n = 0
    i = 0
    while i + 3 < len(lines):
        if is_dashes(lines[i]) and not is_dashes(lines[i + 1]) and is_dashes(lines[i + 2]):
            k = i + 3
            while k < len(lines) and lines[k].strip() == '':
                k += 1
            if k < len(lines) and is_dashes(lines[k]):
                del lines[i:k]
                n += k - i
                continue
        i += 1
    if n:
        write(path, '\n'.join(lines))
    print('OK' if n else 'SKIP', label, n)

# 1) الملفات الميتة والمؤقتة
dead = [UI + 'MatchRowCard.kt', UI + 'MatchSideTables.kt', 'scripts/.b64_check.txt',
        'scripts/.probe_check.txt', '.github/workflows/ui-matches-r3.yml']
dead_lines = 0
for p in dead:
    if os.path.exists(p):
        dead_lines += len(read(p).split('\n'))
        os.remove(p)
        print('DELETED', p)
    else:
        print('MISSING', p)

# 2) ربط شاشة الابتهالات (إجباري)
rep(MAIN, '    data object Athkar : Screen()\n    data object AllApps : Screen()\n',
    '    data object Athkar : Screen()\n    /** 0.60.0: شاشة «الابتهالات» المستقلة (assets/ibtihalat.json). */\n    data object Ibtihalat : Screen()\n    data object AllApps : Screen()\n',
    'screen object', True)
rep(MAIN, '            is Screen.Athkar -> listOf("athkar")\n',
    '            is Screen.Athkar -> listOf("athkar")\n            is Screen.Ibtihalat -> listOf("ibtihalat")\n',
    'screen saver', True)
rep(MAIN, '            "athkar" -> Screen.Athkar\n            "apps" -> Screen.AllApps\n',
    '            "athkar" -> Screen.Athkar\n            "ibtihalat" -> Screen.Ibtihalat\n            "apps" -> Screen.AllApps\n',
    'restore', True)
rep(MAIN, '            is Screen.Athkar -> Screen.Home\n            is Screen.AllApps -> Screen.Home\n',
    '            is Screen.Athkar -> Screen.Home\n            is Screen.Ibtihalat -> Screen.Home\n            is Screen.AllApps -> Screen.Home\n',
    'back handler', True)
rep(MAIN, '            "athkar" -> Screen.Athkar\n            "settings" -> Screen.Settings\n',
    '            "athkar" -> Screen.Athkar\n            "ibtihalat" -> Screen.Ibtihalat\n            "settings" -> Screen.Settings\n',
    'route', True)
rep(MAIN, '            is Screen.Athkar -> AthkarScreen(\n                onBack = { screen = Screen.Home },\n            )\n',
    '            is Screen.Athkar -> AthkarScreen(\n                onBack = { screen = Screen.Home },\n            )\n\n            is Screen.Ibtihalat -> IbtihalatScreen(\n                onBack = { screen = Screen.Home },\n            )\n',
    'composable', True)
rep(MAIN, 'import com.saqoula.tv.ui.HomeScreen\n',
    'import com.saqoula.tv.ui.HomeScreen\nimport com.saqoula.tv.ui.IbtihalatScreen\n', 'import', True)

home = UI + 'HomeScreen.kt'
lines = read(home).split('\n')
doors = [i for i, l in enumerate(lines) if l.startswith('    FaithDoor(')]
if len(doors) == 4:
    line = lines[doors[1]].rstrip()
    if line.endswith('"quran"),'):
        lines[doors[1]] = line[:-len('"quran"),')] + '"ibtihalat"),'
        write(home, '\n'.join(lines))
        print('OK faith door')
    else:
        fail('faith door route changed: ' + line)
else:
    fail('faith doors count ' + str(len(doors)))

if read(MAIN).count('Ibtihalat') < 7:
    fail('MainActivity wiring incomplete')

# 3) عن التطبيق + تلميح IPTV
rep(UI + 'AboutScreen.kt', 'private val changelog: List<Pair<String, String>> = listOf(\n',
    'private val changelog: List<Pair<String, String>> = listOf(\n    "0.60.0" to "شاشة «الابتهالات» المستقلة من صف التطبيقات، وتنظيف الكود الميت والفروع القديمة",\n',
    'about changelog')
rep(UI + 'AboutScreen.kt', 'private val sources: List<Pair<String, String>> = listOf(\n',
    'private val sources: List<Pair<String, String>> = listOf(\n    "أرشيف الإنترنت" to "الابتهالات",\n',
    'about sources')
rep(UI + 'IptvPlaylistsScreen.kt',
    '                maxLines = 2,\n                overflow = TextOverflow.Ellipsis,\n            )\n        }\n\n        Spacer(Modifier.height(6.dp))\n',
    '                maxLines = 2,\n                overflow = TextOverflow.Ellipsis,\n            )\n        }\n\n        // 0.60.0: تلميح IPTV — استيراد حسابات Xtream من ملف.\n        Text(\n            text = "تلميح: «استيراد من ملف» بيقرا ملف .txt فيه حسابات Xtream ويضيف الشغال بس",\n            color = Muted,\n            fontSize = 11.sp,\n            maxLines = 1,\n            overflow = TextOverflow.Ellipsis,\n        )\n\n        Spacer(Modifier.height(6.dp))\n',
    'iptv hint')

# 4) كود ميت
theme = UI + 'theme/Theme.kt'
for name in ['NavyTop', 'NavyMid', 'LineStrong', 'GoldDeep', 'Slate']:
    s = read(theme)
    m = re.search(r'^val ' + name + r': Color get\(\) = .*\n', s, re.M)
    if m:
        write(theme, s[:m.start()] + s[m.end():])
        print('OK theme', name)
    else:
        print('SKIP theme', name)
drop_line(theme, 'const val GOLD_BUDGET = 0.15f\n', 'GOLD_BUDGET')
drop_decl(UI + 'Motion.kt', 'fun ShimmerEffect(', 'ShimmerEffect')
collapse(UI + 'Motion.kt', 'empty section')
drop_decl(UI + 'MediaScreen.kt', 'private class MediaHolder {', 'MediaHolder')
drop_line(UI + 'MediaScreen.kt', 'private const val SEEK_STEP_MS = 10_000\n', 'SEEK_STEP_MS')
drop_line(UI + 'MatchesScreen.kt', 'private val MatchRowHeight = 112.dp\n', 'MatchRowHeight')
drop_line(UI + 'MatchesScreen.kt', 'private val MiddleWidth = 58.dp\n', 'MiddleWidth')
drop_line(UI + 'MatchesScreen.kt', 'private const val DayFilterCount = 4\n', 'DayFilterCount')
drop_decl(UI + 'MatchesScreen.kt', 'private fun fixtureMiddle(', 'fixtureMiddle')
drop_decl(UI + 'MatchesScreen.kt', 'private fun fixtureMeta(', 'fixtureMeta')

unused = {
    UI + 'ErrorPanel.kt': ['import com.saqoula.tv.ui.theme.Gold', 'import com.saqoula.tv.ui.theme.Line'],
    UI + 'IptvScreen.kt': ['import androidx.compose.foundation.lazy.LazyListState'],
    UI + 'MatchesScreen.kt': ['import androidx.compose.foundation.layout.Spacer', 'import androidx.compose.foundation.layout.width',
        'import androidx.compose.ui.text.style.TextAlign', 'import com.saqoula.tv.data.ClubDirectory',
        'import com.saqoula.tv.image.RemoteImage', 'import com.saqoula.tv.ui.theme.CardNavyHigh'],
    UI + 'MediaScreen.kt': ['import androidx.compose.foundation.focusable', 'import androidx.compose.foundation.layout.fillMaxHeight',
        'import androidx.compose.runtime.key', 'import androidx.compose.ui.focus.FocusRequester',
        'import androidx.compose.ui.focus.focusRequester', 'import androidx.compose.ui.graphics.Color',
        'import androidx.compose.ui.input.key.Key', 'import androidx.compose.ui.input.key.KeyEventType',
        'import androidx.compose.ui.input.key.key', 'import androidx.compose.ui.input.key.onKeyEvent',
        'import androidx.compose.ui.input.key.type', 'import androidx.compose.ui.viewinterop.AndroidView',
        'import androidx.lifecycle.Lifecycle', 'import androidx.lifecycle.LifecycleEventObserver',
        'import androidx.lifecycle.compose.LocalLifecycleOwner', 'import com.saqoula.tv.ui.theme.AlertRedSoft',
        'import com.saqoula.tv.ui.theme.NavyDeepLine', 'import kotlinx.coroutines.delay'],
    UI + 'TeamScreen.kt': ['import androidx.compose.foundation.layout.height'],
    UI + 'WaazScreen.kt': ['import com.saqoula.tv.data.MatchExtrasRepository', 'import com.saqoula.tv.net.NetGate'],
}
for path, names in unused.items():
    if os.path.exists(path):
        drop_imports(path, names)

ch = UI + 'ChannelNames.kt'
if os.path.exists(ch) and '\u00bb\u00d8\u008c' in read(ch):
    write(ch, read(ch).replace('\u00bb\u00d8\u008c', '\u00bb\u060c'))
    print('OK ChannelNames comma')

# 5) ملف الابتهالات من أرشيف الإنترنت
SHEIKHS = [
    ('Naqshbandii', 'الشيخ سيد النقشبندي', 12),
    ('Sheikh-Abdulsameem-Bayoumi-Ibtihalat', 'الشيخ عبدالسميع بيومي', 10),
    ('Sheikh-Taha-Al-Fashni-Ibtihalat', 'الشيخ طه الفشني', 10),
    ('tubar', 'الشيخ نصر الدين طوبار', 2),
]
STOP = {'ابتهالات', 'ابتهال', 'YouTube', 'youtube', 'mp3'}

def archive(item):
    req = urllib.request.Request('https://archive.org/metadata/' + item + '/files',
                                 headers={'User-Agent': 'Mozilla/5.0 (SaqoulaTV)'})
    with urllib.request.urlopen(req, timeout=90) as r:
        return (json.loads(r.read().decode('utf-8')) or {}).get('result') or []

def clean(t):
    return re.sub(r'^\s*\d+\s*[-.)]\s*', '', t).strip().strip(' ._-')

sheikhs = []
for item, name, cap in SHEIKHS:
    short = name.replace('الشيخ ', '')
    tracks = []
    for f in archive(item):
        if str(f.get('format', '')).lower() != 'vbr mp3':
            continue
        fn = f.get('name', '')
        if not fn.lower().endswith('.mp3'):
            continue
        parts = re.split(r'\s{2,}', fn[:-4])
        title = clean(parts[0])
        notes = []
        for p in parts[1:]:
            p = clean(p)
            if not p or p in STOP or short in p or name in p:
                continue
            notes.append(p)
        if not title:
            continue
        try:
            length = int(float(f.get('length') or 0))
        except ValueError:
            length = 0
        tracks.append({'title': title, 'note': ' • '.join(notes) or None, 'file': fn, 'duration': length})
    tracks.sort(key=lambda t: t['file'])
    tracks = tracks[:cap]
    if tracks:
        sheikhs.append({'name': name, 'item': item, 'tracks': tracks})
    print('asset', name, len(tracks))

total = sum(len(s['tracks']) for s in sheikhs)
if len(sheikhs) < 3 or total < 20:
    fail('asset too small: ' + str(total))
write('app/src/main/assets/ibtihalat.json',
      json.dumps({'updated_at': '2026-12-15', 'source': 'archive.org', 'sheikhs': sheikhs},
                 ensure_ascii=False, indent=1) + '\n')
print('OK ibtihalat.json', total, 'tracks')

# 6) رقم النسخة
g = 'app/build.gradle.kts'
s = read(g)
code = int(re.search(r'versionCode\s*=\s*(\d+)', s).group(1))
name = re.search(r'versionName\s*=\s*"([^"]+)"', s).group(1)
newcode = code + 1
newname = '0.60.0' if tuple(int(x) for x in name.split('.')[:3]) < (0, 60, 0) else name
s = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = ' + str(newcode), s, count=1)
s = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "' + newname + '"', s, count=1)
write(g, s)
print('VERSION', newname, newcode)
print('DEAD-LINES', dead_lines)
