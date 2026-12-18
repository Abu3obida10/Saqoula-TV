#!/usr/bin/env python3
# temp: review scan helper (deleted with its workflow after the fix commit)
import re
from pathlib import Path

ROOT = Path('.')
SRC = ROOT / 'app' / 'src' / 'main'
OUT = ROOT / 'docs' / 'review' / 'context.md'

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

w('# context dump')
w('- versionName: %s code: %s' % (vn.group(1) if vn else '?', vc.group(1) if vc else '?'))
w('- files: %d' % len(files))
w()

GROUPS = [
    ('B first/single/last', r'\.(first|single|last)\(\)', 10, 40),
    ('A bangbang', r'(?<![!=])!!(?![=])', 8, 10),
    ('M startForeground', r'startForeground', 12, 14),
    ('R ellipsis', r'TextOverflow\.Ellipsis', 8, 2),
    ('X throws', r'throw IllegalStateException|requireNotNull\(|checkNotNull\(', 4, 20),
    ('P getString(', r'\.getString\(', 3, 40),
]

for label, pat, ctx, cap in GROUPS:
    rx = re.compile(pat)
    w('## %s' % label)
    n = 0
    for p in files:
        ls = texts[p].splitlines()
        for i, line in enumerate(ls, 1):
            if not rx.search(line):
                continue
            if line.strip().startswith('//') or line.strip().startswith('*'):
                continue
            n += 1
            if n > cap:
                continue
            lo = max(1, i - ctx)
            hi = min(len(ls), i + ctx)
            w('### %s:%d' % (rel(p), i))
            w('```')
            for k in range(lo, hi + 1):
                mark = '>>' if k == i else '  '
                w('%s %d: %s' % (mark, k, ls[k - 1]))
            w('```')
    if n > cap:
        w('(%d hits, %d shown)' % (n, cap))
    w()

OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text('\n'.join(lines) + '\n', encoding='utf-8')
print('wrote', OUT, len(lines), 'lines')
