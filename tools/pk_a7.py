import os, re

def read(p):
    return open(p, encoding='utf-8', errors='replace').read()

out = []
A = out.append
A('# Peek A7')
root = 'app/src/main/java/com/saqoula/tv'
hs = read(os.path.join(root, 'ui', 'HomeScreen.kt'))
A('## HomeScreen refs')
for i, ln in enumerate(hs.splitlines(), 1):
    if re.search(r'(SideMenu|menuOpen|menuItems|waaz|audioplayer|المشغل|الإنشاء|searchQuery|searchResults|SearchPanel|quick)', ln):
        A('  %d: %s' % (i, ln.strip()[:150]))
A('')

A('## other files refs')
for r, _, files in os.walk(root):
    for fn in files:
        if fn.endswith('.kt') and fn != 'HomeScreen.kt':
            p = os.path.join(r, fn)
            for i, ln in enumerate(read(p).splitlines(), 1):
                if re.search(r'("waaz"|"audioplayer"|"reciters"|"ibtihalat"|"radio"|Screen\.waaz|Screen\.Waaz|Screen\.AudioPlayer|AudioPlayer\()', ln):
                    A('  %s:%d: %s' % (fn, i, ln.strip()[:140]))
A('')

A('## HomeScreen 476-560')
l = hs.splitlines()
for i in range(475, min(560, len(l))):
    A('%d: %s' % (i + 1, l[i][:150]))

open('peek-a7.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
