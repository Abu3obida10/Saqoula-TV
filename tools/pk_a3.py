import os, re, json

def read(p, e='utf-8'):
    return open(p, encoding=e, errors='replace').read()

out = []
A = out.append
A('# Peek A3')
root = 'app/src/main/java/com/saqoula/tv'

A('## brand strings in ui')
for r, _, files in os.walk(root):
    for fn in files:
        if fn.endswith('.kt'):
            p = os.path.join(r, fn)
            for i, ln in enumerate(read(p).splitlines(), 1):
                s = ln
                if re.search(r'("Saqoula|Saqoula TV|ريال TV|ريال تيفي|ريال تي في|Espi TV|"إسبي|SaqoulaTv)', s):
                    A('  %s:%d: %s' % (fn, i, s.strip()[:130]))
A('')

A('## TvPlayer 1100-1210')
lines = read(os.path.join(root, 'ui', 'TvPlayerScreen.kt')).splitlines()
for i in range(1099, min(1210, len(lines))):
    A('%d: %s' % (i + 1, lines[i][:150]))
A('')

A('## TvPlayer 1700-1766')
for i in range(1699, len(lines)):
    A('%d: %s' % (i + 1, lines[i][:150]))
A('')

A('## AboutScreen version list')
t = read(os.path.join(root, 'ui', 'AboutScreen.kt'))
l2 = t.splitlines()
for i, ln in enumerate(l2, 1):
    if re.search(r'(0\.\d+\.\d+|versionName|BuildConfig|Espi|Saqoula)', ln):
        A('  %d: %s' % (i, ln.strip()[:140]))
A('')

A('## MainActivity routes snippet')
ma = read(os.path.join(root, 'MainActivity.kt'))
ml = ma.splitlines()
for i, ln in enumerate(ml, 1):
    if re.search(r'(RecitersScreen|QuranScreen|MushafScreen|IptvScreen\(|ErrorPanel|ErrorBoundary|runCatching|catch \(|screen ==|Screen\()', ln):
        A('  %d: %s' % (i, ln.strip()[:140]))
A('')

A('## MainActivity 1-60')
for i in range(0, min(60, len(ml))):
    A('%d: %s' % (i + 1, ml[i][:140]))
A('')

open('peek-a3.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
