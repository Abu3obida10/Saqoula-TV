import os

def read(p):
    return open(p, encoding='utf-8', errors='replace').read()

out = []
A = out.append
A('# Peek A6 - drawer detail')
root = 'app/src/main/java/com/saqoula/tv'

A('## HomeScreen 330-475')
l = read(os.path.join(root, 'ui', 'HomeScreen.kt')).splitlines()
for i in range(329, min(475, len(l))):
    A('%d: %s' % (i + 1, l[i][:160]))
A('')

A('## HomeScreen 960-1180')
for i in range(959, min(1180, len(l))):
    A('%d: %s' % (i + 1, l[i][:160]))
A('')

A('## MainActivity 560-665')
m = read(os.path.join(root, 'MainActivity.kt')).splitlines()
for i in range(559, min(665, len(m))):
    A('%d: %s' % (i + 1, m[i][:160]))
A('')

A('## MainActivity 118-180')
for i in range(117, min(180, len(m))):
    A('%d: %s' % (i + 1, m[i][:160]))

open('peek-a6.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
