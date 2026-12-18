import os, re

def read(p):
    return open(p, encoding='utf-8', errors='replace').read()

out = []
A = out.append
A('# Peek A5 - drawer')
root = 'app/src/main/java/com/saqoula/tv'
hits = []
for r, _, files in os.walk(root):
    for fn in files:
        if fn.endswith('.kt'):
            p = os.path.join(r, fn)
            t = read(p)
            for i, ln in enumerate(t.splitlines(), 1):
                if re.search(r'(الإنشاء|الابتهالات|المشغل الصوتي|Drawer|drawer|الدرج|الإذاعات)', ln):
                    hits.append('%s:%d: %s' % (os.path.relpath(p, root), i, ln.strip()[:150]))
for h in hits[:160]:
    A(h)
A('total hits: %d' % len(hits))

open('peek-a5.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
