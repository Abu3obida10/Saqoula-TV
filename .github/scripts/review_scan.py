#!/usr/bin/env python3
# temp: review scan helper (deleted with its workflow after the fix commit)
import re
from pathlib import Path

ROOT = Path('.')
SRC = ROOT / 'app' / 'src' / 'main'
OUT = ROOT / 'docs' / 'review' / 'scan.md'

lines = []

def w(s=''):
    lines.append(s)

files = sorted(p for p in SRC.rglob('*.kt'))
texts = {}
for p in files:
    try:
        texts[p] = p.read_text(encoding='utf-8', errors='ignore')
    except Exception:
        texts[p] = ''

def rel(p):
    return str(p).replace('app/src/main/java/com/saqoula/tv/', '')

gradle = (ROOT / 'app' / 'build.gradle.kts').read_text(encoding='utf-8', errors='ignore')
vc = re.search(r'versionCode\s*=\s*(\d+)', gradle)
vn = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)

w('# review scan')
w()
w('- versionName: %s' % (vn.group(1) if vn else '?'))
w('- versionCode: %s' % (vc.group(1) if vc else '?'))
w('- kotlin files: %d' % len(files))
w('- total lines: %d' % sum(len(t.splitlines()) for t in texts.values()))
w()

PATTERNS = [
    ('A. non-null assert !!', r'(?<![!=])!!(?![=])'),
    ('B. first()/single()/last()', r'\.(first|single|last)\(\)'),
    ('C. unsafe cast "as X"', r'\bas\s+[A-Z][A-Za-z0-9_.]*'),
    ('D. AutoSizeText(', r'AutoSizeText\('),
    ('E. IntrinsicSize', r'Intrinsic(Size|Measure)'),
    ('F. runBlocking', r'runBlocking'),
    ('G. Thread.sleep / SystemClock.sleep', r'Thread\.sleep|SystemClock\.sleep'),
    ('H. while(true)', r'while\s*\(\s*true\s*\)'),
    ('I. requestFocus()', r'requestFocus\('),
    ('J. FocusRequester', r'FocusRequester'),
    ('K. onKeyEvent', r'onKeyEvent|onPreviewKeyEvent'),
    ('L. BackHandler / KEYCODE_BACK', r'BackHandler|KEYCODE_BACK'),
    ('M. startForeground', r'startForeground'),
    ('N. main-thread file IO', r'\bFile\(|readText\(|readLines\(|writeText\('),
    ('O. HttpURLConnection/URL(', r'openConnection\(|HttpURLConnection'),
    ('P. JSON read getString(', r'\.getString\('),
    ('Q. empty onClick {}', r'onClick\s*=\s*\{\s*\}'),
    ('R. TextOverflow.Ellipsis', r'TextOverflow\.Ellipsis'),
    ('S. placeholder words', r'"(—|–|-|null|NULL|N/A|undefined|غير معروف|لم يُعلن|لم يعلن|غير محدد)"'),
    ('T. delay(1000) tickers', r'delay\(1_?000\)'),
]

for label, pat in PATTERNS:
    rx = re.compile(pat)
    hits = []
    for p in files:
        for i, line in enumerate(texts[p].splitlines(), 1):
            if rx.search(line):
                hits.append((rel(p), i, line.strip()[:150]))
    w('## %s  (%d)' % (label, len(hits)))
    for h in hits[:120]:
        w('- %s:%d  %s' % h)
    if len(hits) > 120:
        w('- ... %d more' % (len(hits) - 120))
    w()

# auto-size inside lazy
w('## U. AutoSizeText inside lazy containers (freeze risk)')
for p in files:
    t = texts[p]
    lazy = len(re.findall(r'LazyColumn|LazyRow|LazyVerticalGrid|LazyHorizontalGrid', t))
    autos = len(re.findall(r'AutoSizeText\(', t))
    if lazy and autos:
        w('- %s  lazy=%d autosize=%d' % (rel(p), lazy, autos))
        for i, line in enumerate(t.splitlines(), 1):
            if 'AutoSizeText(' in line:
                w('    %d: %s' % (i, line.strip()[:130]))
w()

# screens inventory
w('## V. composable screens inventory')
for p in files:
    t = texts[p]
    lazy = len(re.findall(r'LazyColumn|LazyRow|LazyVerticalGrid|LazyHorizontalGrid', t))
    foc = len(re.findall(r'focusable\(', t))
    req = len(re.findall(r'requestFocus\(', t))
    fr = len(re.findall(r'FocusRequester\(', t))
    key = len(re.findall(r'onKeyEvent|onPreviewKeyEvent', t))
    back = len(re.findall(r'BackHandler', t))
    if lazy or foc:
        w('- %s  lazy=%d focusable=%d requester=%d requestFocus=%d key=%d back=%d' % (rel(p), lazy, foc, fr, req, key, back))
w()

# drawer / menu blocks
w('## W. drawer / side menu occurrences')
rxs = [re.compile(r'(?i)drawer'), re.compile(r'KEYCODE_MENU'), re.compile(r'(?i)sidepanel|side_panel|SideMenu|NavigationDrawer')]
for p in files:
    t = texts[p]
    ls = t.splitlines()
    idxs = sorted({i for i, line in enumerate(ls, 1) if any(r.search(line) for r in rxs)})
    if not idxs:
        continue
    w('### %s  (%d hits)' % (rel(p), len(idxs)))
    shown = []
    for i in idxs:
        if any(abs(i - s) < 12 for s in shown):
            continue
        shown.append(i)
        lo = max(1, i - 14)
        hi = min(len(ls), i + 14)
        w('```')
        for k in range(lo, hi + 1):
            w('%d: %s' % (k, ls[k - 1]))
        w('```')
        if len(shown) >= 5:
            w('... more hits not shown')
            break
    w()

# back / key handling blocks in navigation
w('## X. back / key handling in navigation files')
for name in ['MainActivity.kt', 'ui/TvNavigation.kt', 'ui/ScrollHideHeader.kt', 'ui/Controls.kt']:
    for p in files:
        if rel(p) == name:
            ls = texts[p].splitlines()
            w('### %s (%d lines)' % (name, len(ls)))
            for i, line in enumerate(ls, 1):
                if re.search(r'BackHandler|KEYCODE_BACK|KEYCODE_MENU|dispatchKeyEvent|onBackPressed', line):
                    lo = max(1, i - 6)
                    hi = min(len(ls), i + 12)
                    w('```')
                    for k in range(lo, hi + 1):
                        w('%d: %s' % (k, ls[k - 1]))
                    w('```')
            w()

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
print('wrote', OUT, len(lines), 'lines')
