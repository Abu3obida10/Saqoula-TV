import os, re, json

def read(p, e='utf-8'):
    return open(p, encoding=e, errors='replace').read()

out = []
A = out.append
A('# Peek A1')

g = read('app/build.gradle.kts')
v = re.findall(r'version(?:Code|Name)\s*=\s*"?([^";\n]+)', g)
A('version: ' + ', '.join(x.strip() for x in v))
A('')

ui = 'app/src/main/java/com/saqoula/tv/ui'
screens = ['ChannelsScreen.kt', 'FavoritesScreen.kt', 'SettingsScreen.kt', 'MatchDetailsScreen.kt', 'MatchesScreen.kt', 'TopScorersScreen.kt', 'GoalsAssistsScreen.kt', 'TeamScreen.kt', 'IptvScreen.kt', 'IptvPlaylistsScreen.kt', 'PlatformsScreen.kt']
for s in screens:
    p = os.path.join(ui, s)
    if not os.path.exists(p):
        A('## ' + s + ' MISSING')
        continue
    t = read(p)
    lines = t.splitlines()
    A('## %s (%d lines, %d bytes)' % (s, len(lines), len(t)))
    hits = []
    for i, ln in enumerate(lines, 1):
        if re.search(r'(Header\w*\s*=|Header\(|contentPadding|zIndex|clipToBounds|TopBar)', ln):
            hits.append('%d: %s' % (i, ln.strip()[:140]))
    for h in hits[:14]:
        A('  ' + h)
    if len(hits) > 14:
        A('  ... +%d' % (len(hits) - 14))
A('')

risky = ['RecitersScreen.kt', 'QuranScreen.kt', 'MushafScreen.kt', 'MainActivity.kt', 'TvPlayerScreen.kt']
for s in risky:
    p = os.path.join(ui, s) if s != 'MainActivity.kt' else 'app/src/main/java/com/saqoula/tv/MainActivity.kt'
    t = read(p)
    lines = t.splitlines()
    bang = [('%d: %s' % (i, ln.strip()[:120])) for i, ln in enumerate(lines, 1) if '!!' in ln]
    jget = [('%d: %s' % (i, ln.strip()[:120])) for i, ln in enumerate(lines, 1) if ('.getJSON' in ln or '.optJSON' in ln or '.getString(' in ln or '.getInt(' in ln or '.getDouble(' in ln)]
    A('## %s: lines=%d bangs=%d jsonreads=%d' % (s, len(lines), len(bang), len(jget)))
    for x in bang[:12]:
        A('  !! ' + x)
    if len(bang) > 12:
        A('  ... +%d bangs' % (len(bang) - 12))
    for x in jget[:10]:
        A('  j ' + x)
    if len(jget) > 10:
        A('  ... +%d json' % (len(jget) - 10))
A('')

ma = read('app/src/main/java/com/saqoula/tv/MainActivity.kt')
routes = sorted(set(re.findall(r'\b([A-Z][A-Za-z0-9]+Screen)\b', ma)))
A('routes: ' + ' '.join(routes))
A('has IptvQr: %s' % ('IptvQr' in ma))
A('')

tot = {}
for root, _, files in os.walk(ui):
    for fn in files:
        if fn.endswith('.kt'):
            t = read(os.path.join(root, fn))
            for key in ['لم يُعلن', 'TextOverflow.Ellipsis', 'ShrinkText', 'AutoSizeText']:
                c = t.count(key)
                if c:
                    tot[key] = tot.get(key, 0) + c
A('ui counts: ' + json.dumps(tot, ensure_ascii=False))
A('')

A('## data files')
for base in ['docs/data', 'app/src/main/assets']:
    if os.path.isdir(base):
        for fn in sorted(os.listdir(base)):
            p = os.path.join(base, fn)
            if os.path.isfile(p):
                A('- %s (%d bytes)' % (p, os.path.getsize(p)))
A('')

def loadj(p):
    try:
        return json.loads(read(p))
    except Exception as e:
        A('ERR %s %s' % (p, e))
        return None

fx = loadj('docs/data/fixtures.json')
if fx is not None:
    items = fx if isinstance(fx, list) else (fx.get('fixtures') or fx.get('matches') or [])
    n = len(items)
    stats = {}
    for k in ['channels', 'commentator', 'stadium', 'referee', 'summary_url', 'goals']:
        stats[k] = sum(1 for f in items if f.get(k) or (k == 'channels' and f.get('channel')))
    A('fixtures=%d %s' % (n, json.dumps(stats, ensure_ascii=False)))
    if items:
        A('fixture keys: ' + ', '.join(list(items[0].keys())[:30]))
    A('')

for p in ['docs/data/goal_clips.json', 'docs/data/match_center.json', 'docs/data/channels.json']:
    d = loadj(p)
    if d is not None:
        if isinstance(d, list):
            A('%s: list %d' % (p, len(d)))
        elif isinstance(d, dict):
            A('%s: dict %d keys %s' % (p, len(d), list(d.keys())[:8]))
A('')

tv = read(os.path.join(ui, 'TvPlayerScreen.kt'))
for kw in ['FullScreen', 'fullscreen', 'setDecorFitsSystemWindows', 'FLAG_FULLSCREEN', 'pointerInput', 'clickable', 'controlsVisible', 'showControls']:
    A('tv %s: %d' % (kw, tv.count(kw)))
A('')

open('peek-a1.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
