#!/usr/bin/env python3
"""Build ONE+ seed (docs/data/one_plus.json) from its public catalog.json.
Usage: python3 scripts/collect_oneplus.py [local_catalog.json]"""
import json, re, sys, os
from collections import OrderedDict
from datetime import datetime, timezone, timedelta
from urllib.request import Request, urlopen
CATALOGS = [
    "https://oneplus-bot.nullsave-ai.workers.dev/catalog.json",
    "https://apklive.web.app/catalog.json",
]
def sanitize(url):
    url = (url or '').strip()
    if '|' in url: url = url.split('|', 1)[0]
    m = re.match(r'^([^?]+)\?([^#]*)(#.*)?$', url)
    if m:
        base, q, frag = m.group(1), m.group(2), m.group(3) or ''
        keep = [p for p in q.split('&') if not any(t in p.split('=',1)[0].lower() for t in ('token','cookie','hdnts','hmac','sig','key','auth','exp','pass','user'))]
        url = base + ('?' + '&'.join(keep) if keep else '') + frag
    return url
def slugify(name, seen):
    s = re.sub(r'[^\w\u0600-\u06FF]+', '-', name.strip().lower()).strip('-') or 'channel'
    n = seen.get(s, 0) + 1; seen[s] = n
    return s if n == 1 else f"{s}-{n}"
def fetch(url, local=None):
    if local: return json.load(open(local, encoding='utf-8'))
    req = Request(url, headers={'User-Agent': 'SaqoulaTV-collect/1.0'})
    return json.loads(urlopen(req, timeout=30).read().decode('utf-8'))
def build():
    fa = datetime.now(timezone(timedelta(hours=2))).isoformat(timespec='seconds')
    local = sys.argv[1] if len(sys.argv) > 1 else None
    seen, byid, gc = {}, OrderedDict(), OrderedDict()
    for i, url in enumerate(CATALOGS):
        try: d = fetch(url, local if i == 0 else None)
        except Exception: continue
        for c in d.get('channels', []):
            key = c.get('id') or c.get('name')
            if key in byid: continue
            g = c.get('group') or 'أخرى'; title = (c.get('name') or '').strip()
            byid[key] = {'id': slugify(title, seen), 'name': title, 'title': title,
                'groups': [re.sub(r'\s+', '_', g)], 'group_labels': [g], 'icon': 'tv',
                'logo': c.get('logo') or '', 'source': url,
                'servers': [{'name': 'Server 1', 'url': sanitize(c.get('stream_url') or c.get('url')), 'type': 'hls' if '.m3u8' in (c.get('url') or '') else 'stream', 'kind': 'stream', 'playable': True, 'source': url}]}
            gc[g] = gc.get(g, 0) + 1
    channels = list(byid.values())
    groups = [{'id': re.sub(r'\s+', '_', g), 'label': g, 'count': n} for g, n in gc.items()]
    return {'source': CATALOGS[0], 'source_file': CATALOGS[0], 'fetched_at': fa,
        'note': 'Stream URLs stored without pipe headers and token-like query params removed.',
        'counts': {'channels': len(channels), 'servers': len(channels), 'playable_servers': len(channels), 'stream_channels': len(channels), 'page_only_channels': 0, 'groups': len(groups)},
        'groups': groups, 'channels': channels}
if __name__ == '__main__':
    out = os.path.join('docs', 'data', 'one_plus.json')
    json.dump(build(), open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print('wrote', out)
