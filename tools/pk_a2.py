import os, re, json

def read(p, e='utf-8'):
    return open(p, encoding=e, errors='replace').read()

out = []
A = out.append
A('# Peek A2')
ui = 'app/src/main/java/com/saqoula/tv/ui'

screens = ['ChannelsScreen.kt', 'FavoritesScreen.kt', 'SettingsScreen.kt', 'MatchDetailsScreen.kt', 'MatchesScreen.kt', 'TopScorersScreen.kt', 'GoalsAssistsScreen.kt', 'TeamScreen.kt', 'IptvScreen.kt', 'IptvPlaylistsScreen.kt', 'PlatformsScreen.kt']
for s in screens:
    t = read(os.path.join(ui, s))
    lines = t.splitlines()
    A('## ' + s)
    c = 0
    for i, ln in enumerate(lines, 1):
        if re.search(r'(Header|HeaderHeight)', ln) and re.search(r'(\d+\.dp|val |fun )', ln):
            A('  %d: %s' % (i, ln.strip()[:130]))
            c += 1
            if c >= 10:
                break
A('')

A('## placeholder lines')
for root, _, files in os.walk(ui):
    for fn in files:
        if fn.endswith('.kt'):
            p = os.path.join(root, fn)
            for i, ln in enumerate(read(p).splitlines(), 1):
                if 'لم يُعلن' in ln:
                    A('  %s:%d: %s' % (fn, i, ln.strip()[:140]))
A('')

A('## IptvQr refs')
for root, _, files in os.walk('app/src/main/java/com/saqoula/tv'):
    for fn in files:
        if fn.endswith('.kt'):
            p = os.path.join(root, fn)
            for i, ln in enumerate(read(p).splitlines(), 1):
                if 'IptvQr' in ln:
                    A('  %s:%d: %s' % (fn, i, ln.strip()[:120]))
A('')

A('## TvPlayerScreen markers')
t = read(os.path.join(ui, 'TvPlayerScreen.kt'))
for i, ln in enumerate(t.splitlines(), 1):
    if re.search(r'(fullscreen|FullScreen|DecorFits|Immersive|pointerInput|clickable|controls|Controls|window\.|Dialog\()', ln):
        A('  %d: %s' % (i, ln.strip()[:130]))
A('')

A('## data reports')
for p in ['docs/data/gaps_report.json', 'docs/data/match_enrich_report.json', 'docs/data/commentators_report.json']:
    try:
        A('-- ' + p)
        A(read(p)[:4000])
    except Exception as e:
        A('ERR ' + str(e))
A('')

def loadj(p):
    try:
        return json.loads(read(p))
    except Exception as e:
        A('ERR %s %s' % (p, e))
        return None

fx = loadj('docs/data/fixtures.json')
items = fx if isinstance(fx, list) else (fx.get('fixtures') or fx.get('matches') or [])
for k in ['commentator', 'commentator_ar', 'referee', 'referee_ar', 'venue', 'venue_ar', 'channel']:
    A('fixtures %s: %d/%d' % (k, sum(1 for f in items if f.get(k)), len(items)))
A('sample fixture: ' + json.dumps({k: items[0].get(k) for k in ['home_ar', 'away_ar', 'commentator', 'referee', 'venue_ar', 'channel_ar']}, ensure_ascii=False))
A('')

comm = loadj('docs/data/commentators.json')
if isinstance(comm, dict):
    A('commentators keys: ' + str(list(comm.keys())[:10]))
    for k in list(comm.keys())[:5]:
        v = comm[k]
        A('  %s -> %s' % (k, str(v)[:200]))
elif isinstance(comm, list):
    A('commentators list %d sample %s' % (len(comm), json.dumps(comm[:2], ensure_ascii=False)[:400]))
A('')

mc = loadj('docs/data/match_center.json')
matches = mc.get('matches') if isinstance(mc, dict) else None
if matches is None and isinstance(mc, dict):
    matches = mc.get('overlay')
if isinstance(matches, dict):
    A('match_center.matches dict %d' % len(matches))
    vals = list(matches.values())
    if vals and isinstance(vals[0], dict):
        A('sample keys: ' + ', '.join(list(vals[0].keys())[:30]))
        A('sample: ' + json.dumps(vals[0], ensure_ascii=False)[:600])
elif isinstance(matches, list):
    A('match_center.matches list %d' % len(matches))
    if matches:
        A('sample keys: ' + ', '.join(list(matches[0].keys())[:30]))
        A('sample: ' + json.dumps(matches[0], ensure_ascii=False)[:600])
else:
    A('match_center sr: ' + str(type(matches)))
A('')

gc = loadj('docs/data/goal_clips.json')
if isinstance(gc, dict):
    its = gc.get('items') or []
    A('goal_clips count=%s items=%d' % (gc.get('count'), len(its)))
    if its:
        A('sample: ' + json.dumps(its[0], ensure_ascii=False)[:400])
A('')

open('peek-a2.md', 'w', encoding='utf-8').write('\n'.join(out))
print('WROTE', len('\n'.join(out)))
