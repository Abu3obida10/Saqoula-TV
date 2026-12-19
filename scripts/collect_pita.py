#!/usr/bin/env python3
"""Build PITA TV IPTV files (M3U + JSON) from pitadz14/PITA_Tv channels.js.
Usage: python3 scripts/collect_pita.py [local_channels.js]
Writes docs/data/pita_channels.json and docs/data/pita_tv.m3u."""
import json, re, sys, os
from collections import OrderedDict
PROXY_BASE = "https://pita-proxy.khaled26101992.workers.dev/"
SITE_BASE = "https://pitadz14.github.io/PITA_Tv/"
SOURCE_URL = "https://pitadz14.github.io/PITA_Tv/"
GROUP_LABELS = OrderedDict([
    ("algerian", "جزائرية"), ("moroccan", "مغربية"), ("egyptian", "مصرية"),
    ("palestinian", "فلسطينية"), ("tunisian", "تونسية"), ("french", "فرنسية"),
    ("saudi", "سعودية"), ("iraqi", "عراقية"),
    ("news", "أخبار"), ("sports", "رياضة"), ("sports_fr", "رياضة فرنسية"),
    ("sports_other", "رياضة أخرى"), ("islamic", "إسلامية"), ("docs", "وثائقية"),
    ("movies", "أفلام ومسلسلات"), ("kids", "أطفال"),
])
def parse_channels_js(src):
    start = src.find('var CHANNELS = [')
    if start < 0: raise SystemExit('CHANNELS array not found')
    body = src[start + len('var CHANNELS = '):]
    out=[]; i=0; n=len(body); in_str=None; esc=False
    while i<n:
        c=body[i]
        if in_str:
            out.append(c)
            if esc: esc=False
            elif c=='\\': esc=True
            elif c==in_str: in_str=None
            i+=1; continue
        if c in '"\'':
            in_str=c; out.append(c); i+=1; continue
        if c=='/' and i+1<n and body[i+1]=='/':
            while i<n and body[i] != '\n': i+=1
            continue
        if c=='/' and i+1<n and body[i+1]=='*':
            i+=2
            while i+1<n and not (body[i]=='*' and body[i+1]=='/'): i+=1
            i+=2
            continue
        out.append(c); i+=1
    js=''.join(out)
    js = re.sub(r',\s*([}\]])', r'\1', js)
    js = re.sub(r'([{,]\s*)([A-Za-z_][A-Za-z0-9_]*)\s*:', r'\1"\2":', js)
    return json.JSONDecoder().raw_decode(js.lstrip())[0]
def slugify(name, seen):
    s = re.sub(r'[^\w\u0600-\u06FF]+', '-', name.strip().lower()).strip('-') or 'channel'
    n = seen.get(s, 0) + 1
    seen[s] = n
    return s if n == 1 else f"{s}-{n}"
def resolve(url):
    if url.startswith('{proxy}'): return PROXY_BASE + url[len('{proxy}'):]
    if re.match(r'^https?://', url): return url
    if url.startswith('//'): return 'https:' + url
    return SITE_BASE + url.lstrip('/')
def build(src_text, fetched_at):
    raw = parse_channels_js(src_text)
    seen = {}; channels = []; playable_servers = 0; total_servers = 0; group_counts = OrderedDict()
    for c in raw:
        name = c.get('name', '').strip()
        if not name: continue
        title = (c.get('title') or name).strip()
        groups = [g for g in (c.get('groups') or []) if g]
        if not groups: continue
        for g in groups: group_counts[g] = group_counts.get(g, 0) + 1
        srv_raw = c.get('servers') or [{'name': 'Server 1', 'url': c.get('url', ''), 'type': c.get('type', '') or ('hls' if str(c.get('url','')).startswith('{proxy}') else '')}]
        servers = []
        for idx, s in enumerate(srv_raw):
            raw_url = (s.get('url') or '').strip()
            if not raw_url: continue
            typ = (s.get('type') or '').strip()
            url = resolve(raw_url)
            is_page = typ == 'iframe' or typ == 'open' or raw_url.startswith('watch-') or ('elahmad' in raw_url and typ not in ('hls','ts'))
            if not typ:
                typ = 'hls' if ('.m3u8' in url or raw_url.startswith('{proxy}')) else ('ts' if '.ts' in url else 'iframe')
                is_page = typ == 'iframe'
            kind = 'page' if is_page else 'stream'
            playable = kind == 'stream' and typ in ('hls', 'ts')
            total_servers += 1
            if playable: playable_servers += 1
            servers.append({'name': (s.get('name') or f'Server {idx+1}').strip(), 'url': url, 'source_url': raw_url, 'type': typ, 'kind': kind, 'playable': playable, 'source': SOURCE_URL})
        logo = (c.get('logo') or '').strip()
        if logo and not re.match(r'^https?://', logo): logo = SITE_BASE + logo.lstrip('/')
        channels.append({'id': slugify(title, seen), 'name': name, 'title': title, 'groups': groups, 'group_labels': [GROUP_LABELS.get(g, g) for g in groups], 'icon': c.get('icon') or '', 'logo': logo, 'source': SOURCE_URL, 'servers': servers})
    groups_out = []
    for gid, count in sorted(group_counts.items(), key=lambda kv: list(GROUP_LABELS).index(kv[0]) if kv[0] in GROUP_LABELS else 99):
        groups_out.append({'id': gid, 'label': GROUP_LABELS.get(gid, gid), 'count': count})
    doc = {
        'source': SOURCE_URL,
        'source_repo': 'https://github.com/pitadz14/PITA_Tv',
        'source_file': 'https://raw.githubusercontent.com/pitadz14/PITA_Tv/main/channels.js',
        'fetched_at': fetched_at,
        'proxy_base': PROXY_BASE,
        'note': 'iframe/page servers are page links only (PITA embeds an external player); the M3U carries the playable stream servers (hls/ts).',
        'counts': {
            'channels': len(channels), 'servers': total_servers, 'playable_servers': playable_servers,
            'stream_channels': sum(1 for ch in channels if any(s['playable'] for s in ch['servers'])),
            'page_only_channels': sum(1 for ch in channels if not any(s['playable'] for s in ch['servers'])),
            'groups': len(groups_out),
        },
        'groups': groups_out, 'channels': channels,
    }
    m3u = ['#EXTM3U']
    for ch in channels:
        label = GROUP_LABELS.get(ch['groups'][0], ch['groups'][0])
        playable = [s for s in ch['servers'] if s['playable']]
        if not playable: continue
        seen_urls = set(); primary = True
        for s in playable:
            if s['url'] in seen_urls: continue
            seen_urls.add(s['url'])
            display = ch['name']
            if not primary:
                suffix = s['name'].replace('Server', 'سيرفر').strip()
                display = f"{ch['name']} — {suffix}"
            attrs = [f'tvg-id="{ch["id"]}"', f'tvg-name="{ch["title"]}"']
            if ch['logo']: attrs.append(f'tvg-logo="{ch["logo"]}"')
            attrs.append(f'group-title="{label}"')
            m3u.append('#EXTINF:-1 ' + ' '.join(attrs) + f',{display}')
            m3u.append(s['url'])
            primary = False
    return doc, '\n'.join(m3u) + '\n'
CHANNELS_JS_URL = 'https://raw.githubusercontent.com/pitadz14/PITA_Tv/main/channels.js'
if __name__ == '__main__':
    from datetime import datetime, timezone, timedelta
    src_path = sys.argv[1] if len(sys.argv) > 1 else None
    fetched_at = datetime.now(timezone(timedelta(hours=2))).isoformat(timespec='seconds')
    out_dir = os.path.join('docs', 'data') if os.path.isdir(os.path.join('docs', 'data')) else '.'
    out_json = sys.argv[2] if len(sys.argv) > 2 else os.path.join(out_dir, 'pita_channels.json')
    out_m3u = sys.argv[3] if len(sys.argv) > 3 else os.path.join(out_dir, 'pita_tv.m3u')
    if src_path and os.path.isfile(src_path):
        text = open(src_path, encoding='utf-8').read()
    else:
        from urllib.request import Request, urlopen
        req = Request(CHANNELS_JS_URL, headers={'User-Agent': 'SaqoulaTV-collect/1.0'})
        text = urlopen(req, timeout=30).read().decode('utf-8')
    doc, m3u = build(text, fetched_at)
    with open(out_json, 'w', encoding='utf-8') as f:
        json.dump(doc, f, ensure_ascii=False, indent=1)
    with open(out_m3u, 'w', encoding='utf-8') as f:
        f.write(m3u)
    print(json.dumps(doc['counts'], ensure_ascii=False))
    print('m3u entries', sum(1 for line in m3u.splitlines() if line.startswith('#EXTINF')))
