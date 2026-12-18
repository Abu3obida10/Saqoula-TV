import os, re, sys

def read(p):
    return open(p, encoding='utf-8').read()

def write(p, s):
    open(p, 'w', encoding='utf-8').write(s)

root = 'app/src/main/java/com/saqoula/tv'
rep = []

# 1) HomeScreen.kt — drawer 13 items
p = os.path.join(root, 'ui', 'HomeScreen.kt')
t = read(p)
old = '''    MenuItem("الإذاعات", ready = true, route = "radio"),
    MenuItem("الإنشاء والابتهالات", ready = true, route = "waaz"),
    MenuItem("المشغل الصوتي", ready = true, route = "audioplayer"),
    MenuItem("الوسائط", ready = true, route = "media"),
'''
new = '''    MenuItem("الإذاعات", ready = true, route = "radio"),
    MenuItem("الوسائط", ready = true, route = "media"),
'''
assert old in t, 'HomeScreen menuItems anchor not found'
t = t.replace(old, new, 1)
anchor = 'private val menuItems = listOf('
assert anchor in t, 'menuItems anchor missing'
note = ('// 0.90.3: الدرج 13 مدخل بس — «الإنشاء والابتهالات» و«المشغل الصوتي» اتشالوا منه؛\n'
        '// «الإنشاء والابتهالات» تبويب جوه شاشات الدين، والمشغل الصوتي بيفتح من جوه\n'
        '// شاشات القرآن/القرّاء/الإذاعات/الابتهالات بس.\n')
t = t.replace(anchor, note + anchor, 1)
write(p, t)
rep.append('HomeScreen.kt patched')

# verify drawer list
m = re.search(r'private val menuItems = listOf\((.*?)\n\)', t, re.S)
assert m, 'menuItems block not found'
items = re.findall(r'MenuItem\("([^"]+)"', m.group(1))
assert len(items) == 13, 'drawer count != 13: %d %s' % (len(items), items)
assert 'الإنشاء والابتهالات' not in items and 'المشغل الصوتي' not in items
rep.append('drawer items (%d): %s' % (len(items), ' · '.join(items)))

# 2) MainActivity.kt — no openRoute for audioplayer
p = os.path.join(root, 'MainActivity.kt')
t = read(p)
old = '''            // 0.88.7: مدخل «المشغل الصوتي» من الدرج — شاشة المشغل الموحّد مباشرة.\n            "audioplayer" -> {\n                if (screen != Screen.AudioPlayer) audioReturn = screen\n                Screen.AudioPlayer\n            }\n'''
new = '''            // 0.90.3: «المشغل الصوتي» اتشال من الدرج — بيفتح من جوه شاشات الدين بس\n            // (AudioPlayback.requestOpenPlayer)، فمفيش مسار مباشر ليه من openRoute.\n'''
assert old in t, 'MainActivity audioplayer route anchor not found'
t = t.replace(old, new, 1)
write(p, t)
rep.append('MainActivity.kt patched')

# 3) build.gradle.kts — version bump
g = read('app/build.gradle.kts')
assert 'versionCode = 126' in g and 'versionName = "0.90.2"' in g, 'version anchor not found'
g = g.replace('versionCode = 126', 'versionCode = 127', 1).replace('versionName = "0.90.2"', 'versionName = "0.90.3"', 1)
write('app/build.gradle.kts', g)
rep.append('version 0.90.2 (126) -> 0.90.3 (127)')

# 4) header 46 -> 44
p = os.path.join(root, 'ui', 'ChannelsScreen.kt')
t = read(p)
assert 'private val ChannelsHeaderHeight = 46.dp' in t
write(p, t.replace('private val ChannelsHeaderHeight = 46.dp', 'private val ChannelsHeaderHeight = 44.dp', 1))
rep.append('ChannelsScreen header 46 -> 44dp')

p = os.path.join(root, 'ui', 'TopScorersScreen.kt')
t = read(p)
assert 'private val HeaderHeight = 46.dp' in t
write(p, t.replace('private val HeaderHeight = 46.dp', 'private val HeaderHeight = 44.dp', 1))
rep.append('TopScorersScreen header 46 -> 44dp')

# 5) AboutScreen changelog
p = os.path.join(root, 'ui', 'AboutScreen.kt')
t = read(p)
m = re.search(r'(?m)^([ \t]*)"0\.84\.1" to "', t)
assert m, 'AboutScreen 0.84.1 anchor not found'
indent = m.group(1)
line = indent + '"0.90.3" to "الدرج بقى 13 مدخل: اتشال «الإنشاء والابتهالات» و«المشغل الصوتي»، والمشغل الصوتي بيفتح من جوه شاشات الدين، وهيدر القنوات والهدافين 44dp",\n'
t = t[:m.start()] + line + t[m.start():]
write(p, t)
rep.append('AboutScreen changelog 0.90.3 added')

# 6) clean temp peek files
cleaned = []
for f in ['peek-a1.md', 'peek-a2.md', 'peek-a3.md', 'peek-a4.md', 'peek-a5.md', 'peek-a6.md', 'peek-a7.md',
          'tools/pk_a1.py', 'tools/pk_a2.py', 'tools/pk_a3.py', 'tools/pk_a4.py', 'tools/pk_a5.py', 'tools/pk_a6.py', 'tools/pk_a7.py']:
    if os.path.exists(f):
        os.remove(f)
        cleaned.append(f)
rep.append('cleaned temp files: %d' % len(cleaned))

# 7) verify audio player entry points
callers = []
for r, _, files in os.walk(root):
    for fn in files:
        if fn.endswith('.kt'):
            fp = os.path.join(r, fn)
            tx = read(fp)
            if 'requestOpenPlayer' in tx or 'openRequest' in tx:
                callers.append(os.path.relpath(fp, root))
rep.append('requestOpenPlayer/openRequest refs: ' + ', '.join(sorted(set(callers))))

# 8) report
os.makedirs('docs/reports', exist_ok=True)
body = ['# إصلاح الدرج — 0.90.3 (127)', '', '## ما تم', '']
for r in rep:
    body.append('- ' + r)
body.append('')
body.append('## مداخل الدرج بعد الإصلاح')
for i, it in enumerate(items, 1):
    body.append('%d. %s' % (i, it))
body.append('')
body.append('المصدر: app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt (menuItems)')
write('docs/reports/drawer-1218.md', '\n'.join(body) + '\n')
print('\n'.join(rep))
