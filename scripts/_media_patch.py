"""0.92.2 — «أفلام ومسلسلات»: ربط شاشة المحتوى الجديدة بتطبيق Espi TV.

بيتطبّق على آخر main وقت الدفع:
  1) MainActivity: Screen.MediaContent + مسار media_content + النداء + openRoute/decode.
  2) HomeScreen: مدخل «أفلام ومسلسلات» في القائمة الجانبية + أيقونته.
  3) MediaScreen: زرار «أفلام ومسلسلات» في الهيدر.
  4) app/build.gradle.kts: نسخة أعلى (0.92.2 / 189 أو أعلى من اللي على main).
"""
import pathlib
import re
import sys

R = pathlib.Path('.').resolve()


def rd(p):
    return (R / p).read_text(encoding='utf-8')


def wr(p, t):
    (R / p).write_text(t, encoding='utf-8')


def fail(msg):
    print('PATCH_FAILED: ' + msg)
    sys.exit(1)


# ---------- 0) إصلاح نص الشاشة (placeholder) ----------
p0 = 'app/src/main/java/com/saqoula/tv/ui/MediaContentScreen.kt'
if (R / p0).exists():
    t0 = rd(p0)
    if 'في «typeLabel»' in t0:
        wr(p0, t0.replace('في «typeLabel»', 'في «$typeLabel»'))

# ---------- 1) MainActivity ----------
p = 'app/src/main/java/com/saqoula/tv/MainActivity.kt'
t = rd(p)
if 'data object MediaContent' not in t:
    anchor = 'data object Media : Screen()'
    if anchor not in t:
        fail('MainActivity: data object Media مش موجود')
    t = t.replace(
        anchor,
        anchor + '\n    /** 0.92.2: «أفلام ومسلسلات» — كتالوج المحتوى من Mood TV Firestore. */\n'
                 '    data object MediaContent : Screen()',
        1,
    )

if 'is Screen.MediaContent -> "أفلام ومسلسلات"' not in t:
    anchor = 'is Screen.Media -> "الوسائط"'
    if anchor not in t:
        fail('MainActivity: سطر وسائط في screenLabel مش موجود')
    t = t.replace(anchor, anchor + '\n    is Screen.MediaContent -> "أفلام ومسلسلات"', 1)

if 'is Screen.MediaContent -> listOf("media_content")' not in t:
    anchor = 'is Screen.Media -> listOf("media")'
    if anchor not in t:
        fail('MainActivity: سطر وسائط في screenFields مش موجود')
    t = t.replace(anchor, anchor + '\n    is Screen.MediaContent -> listOf("media_content")', 1)

if 'is Screen.MediaContent -> "media_content"' not in t:
    anchor = 'is Screen.Media -> "media"'
    if anchor not in t:
        fail('MainActivity: سطر وسائط في screenStateKey مش موجود')
    t = t.replace(anchor, anchor + '\n    is Screen.MediaContent -> "media_content"', 1)

count_route = t.count('"media" -> Screen.Media')
if '"media_content" -> Screen.MediaContent' not in t:
    if count_route < 1:
        fail('MainActivity: مسار media مش موجود')
    t = t.replace(
        '"media" -> Screen.Media',
        '"media" -> Screen.Media\n            "media_content" -> Screen.MediaContent',
    )
print('MainActivity routes patched:', count_route)

if 'is Screen.MediaContent -> com.saqoula.tv.ui.MediaContentScreen(' not in t:
    anchor = 'is Screen.Quran -> QuranScreen('
    if anchor not in t:
        fail('MainActivity: بلوك QuranScreen مش موجود')
    block = (
        'is Screen.MediaContent -> com.saqoula.tv.ui.MediaContentScreen(\n'
        '                onBack = goBack,\n'
        '            )\n\n            '
    )
    t = t.replace(anchor, block + anchor, 1)

if 'onOpenMediaContent' not in t:
    m = re.search(r'(is Screen\.Media -> MediaScreen\(\s*\n\s*onBack = goBack,\s*\n)(\s*\))', t)
    if m:
        t = t[:m.start(2)] + '                onOpenMediaContent = { pushScreen(Screen.MediaContent) },\n' + t[m.start(2):]
    else:
        print('WARN: MediaScreen call not patched (drawer entry still works)')
wr(p, t)

# ---------- 2) HomeScreen ----------
p = 'app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt'
t = rd(p)
if 'route = "media_content"' not in t:
    m = re.search(r'^.*MenuItem\([^\n]*route = "media"\)[^\n]*\n', t, re.MULTILINE)
    if not m:
        fail('HomeScreen: سطر الوسائط في menuItems مش موجود')
    line = '    MenuItem("أفلام ومسلسلات", ready = true, route = "media_content"),\n'
    t = t[:m.end()] + line + t[m.end():]

if '"🎞"' not in t:
    m = re.search(r'(private val menuIcons = listOf\([\s\S]*?)("🎬",)([\s\S]*?\))', t)
    if not m:
        fail('HomeScreen: menuIcons مش موجود')
    t = t[:m.end(2)] + ' "🎞",' + t[m.end(2):]
wr(p, t)

# ---------- 3) MediaScreen: زرار يفتح المحتوى ----------
p = 'app/src/main/java/com/saqoula/tv/ui/MediaScreen.kt'
t = rd(p)
if 'fun MediaScreen(onBack: () -> Unit)' in t:
    t = t.replace(
        'fun MediaScreen(onBack: () -> Unit)',
        'fun MediaScreen(onBack: () -> Unit, onOpenMediaContent: (() -> Unit)? = null)',
        1,
    )
if 'onOpenMediaContent' in t and 'label = "أفلام ومسلسلات"' not in t:
    anchor = 'ChipButton(label = "اختار مجلد", onAction = openPicker)'
    if anchor in t:
        block = '''if (onOpenMediaContent != null) {
                            ChipButton(label = "أفلام ومسلسلات", onAction = onOpenMediaContent)
                        }
                        '''
        t = t.replace(anchor, anchor + '\n                        ' + block, 1)
    else:
        print('WARN: MediaScreen header anchor missing; chip not added')
wr(p, t)

# ---------- 4) النسخة ----------
p = 'app/build.gradle.kts'
t = rd(p)
m_code = re.search(r'versionCode\s*=\s*(\d+)', t)
m_name = re.search(r'versionName\s*=\s*"([^"]+)"', t)
if not m_code or not m_name:
    fail('build.gradle.kts: مفيش versionCode/versionName')
code = int(m_code.group(1))
name = m_name.group(1)
parts = (name.split('.') + ['0', '0', '0'])[:3]
patch_no = int(re.sub(r'\D', '', parts[2]) or 0)
if code <= 189 and name == '0.92.1':
    new_name, new_code = '0.92.2', 189
elif code < 189:
    new_name, new_code = '0.92.2', 189
else:
    new_name = '%s.%s.%d' % (parts[0], parts[1], patch_no + 1)
    new_code = code + 1
t = t[:m_code.start(1)] + str(new_code) + t[m_code.end(1):]
m_name = re.search(r'versionName\s*=\s*"([^"]+)"', t)
t = t[:m_name.start(1)] + new_name + t[m_name.end(1):]
wr(p, t)
print('version: %s (%d) -> %s (%d)' % (name, code, new_name, new_code))

# ---------- تحقق ----------
checks = [
    ('app/src/main/java/com/saqoula/tv/MainActivity.kt', 'data object MediaContent'),
    ('app/src/main/java/com/saqoula/tv/MainActivity.kt', 'MediaContentScreen('),
    ('app/src/main/java/com/saqoula/tv/MainActivity.kt', '"media_content" -> Screen.MediaContent'),
    ('app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt', 'route = "media_content"'),
    ('app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt', '"🎞"'),
    ('app/src/main/java/com/saqoula/tv/data/MediaContent.kt', 'object MediaContentRepository'),
    ('app/src/main/java/com/saqoula/tv/ui/MediaContentScreen.kt', 'fun MediaContentScreen'),
    ('docs/data/media_content.json', '"episodes"'),
]
for path, needle in checks:
    try:
        if needle not in rd(path):
            fail('تحقق: %s مش فيه %s' % (path, needle))
    except FileNotFoundError:
        fail('تحقق: ملف مش موجود %s' % path)
print('PATCH_OK versionCode=%s' % new_code)
