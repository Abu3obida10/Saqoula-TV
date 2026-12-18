import os

def read(p):
    return open(p, encoding='utf-8', errors='replace').read()

out = []
A = out.append
A('# Peek A4')
root = 'app/src/main/java/com/saqoula/tv'

A('## MainActivity 690-940')
lines = read(os.path.join(root, 'MainActivity.kt')).splitlines()
for i in range(689, min(940, len(lines))):
    A('%d: %s' % (i + 1, lines[i][:160]))
A('')

A('## ErrorPanel.kt')
A(read(os.path.join(root, 'ui', 'ErrorPanel.kt'))[:7000])
A('')

A('## ScreenStates signatures')
for i, ln in enumerate(read(os.path.join(root, 'ui', 'ScreenStates.kt')).splitlines(), 1):
    if 'fun ' in ln or 'object ' in ln or 'class ' in ln:
        A('%d: %s' % (i, ln.strip()[:150]))
A('')

A('## ErrorLog signatures')
for i, ln in enumerate(read(os.path.join(root, 'diagnostics', 'ErrorLog.kt')).splitlines(), 1):
    if 'fun ' in ln or 'object ' in ln or 'class ' in ln:
        A('%d: %s' % (i, ln.strip()[:150]))

open('peek-a4.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
