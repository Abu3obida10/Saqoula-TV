#!/usr/bin/env python3
import json, sys, os, pathlib, unicodedata, urllib.request, datetime as dt
R = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(R / 'scripts'))
import complete_satellites as cs
D = R / 'docs' / 'data'
W = os.environ.get('MADRID_WORKER_BASE', 'https://madrid-live.mostafahassan1582000.workers.dev')
BAD = {'', 'unknown', 'undefined', 'null', 'none', 'n/a', 'na', '—', '-', '--', 'لم يعلن', 'لم يُعلن', 'غير معروف', 'غير متاح'}
Q = {'hd', 'fhd', 'uhd', '4k', '8k', 'sd', 'raw', 'hevc', '265', '264', 'fullhd', 'full', '1080', '720', '2160', '1080p', '720p', '2160p'}

def fg(n):
    q = urllib.request.Request(W + '/v1/file/' + n, headers={'User-Agent': 'SaqoulaTV/1.0'})
    with urllib.request.urlopen(q, timeout=90) as r:
        return json.loads(r.read().decode('utf-8', 'replace'))

def cl(v):
    if not isinstance(v, str):
        return None
    v = cs.text(v)
    return None if (not v or v.lower() in BAD) else v

def ck(v):
    s = ''.join(c for c in unicodedata.normalize('NFKC', str(v or '')).lower() if not (0x64b <= ord(c) <= 0x65f or ord(c) in (0x670, 0x640)))
    for a, b in (('أ', 'ا'), ('إ', 'ا'), ('آ', 'ا'), ('ٱ', 'ا'), ('ى', 'ي'), ('ئ', 'ي'), ('ؤ', 'و'), ('ة', 'ه')):
        s = s.replace(a, b)
    s = s.replace('بين سبورت', 'بي ان سبورت').replace('بي ان', 'bein').replace('بى ان', 'bein')
    s = s.replace('beinsports', 'bein sports').replace('bein sport ', 'bein sports ').replace('سبورتس', 'sport').replace('سبورت', 'sport')
    out = []
    for t in ''.join(c if c.isalnum() else ' ' for c in s).split():
        if t == 'sports':
            t = 'sport'
        if t not in Q:
            out.append(t)
    return ' '.join(out)

def keys(r):
    ks = set()
    for k in ('channel_id', 'id', 'name_ar', 'name_en', 'name', 'channel_ar', 'ledger_name'):
        if isinstance(r.get(k), str) and r[k].strip():
            v = ck(r[k])
            if v:
                ks.add(v)
    for k in ('aliases', 'aliases_ar'):
        for a in r.get(k) or []:
            if isinstance(a, str):
                v = ck(a)
                if v:
                    ks.add(v)
    return ks

def cid(r):
    for k in ('channel_id', 'id'):
        if isinstance(r.get(k), str) and r[k].strip():
            return cs.text(r[k])
    return None

def mkl(sat, tab, rsrc, chid):
    nm, pos = cs.canonical_satellite(sat.get('satellite') or sat.get('sat') or sat.get('name'), sat.get('position') or sat.get('sat'))
    fq = cs.num(sat.get('frequency', sat.get('frequency_mhz')))
    if not fq or not nm:
        return None
    enc = sat.get('encryption')
    if isinstance(enc, list):
        enc = next((x for x in enc if isinstance(x, str) and cl(x)), None)
    sr = sat.get('symbol_rate') or sat.get('symbol_rate_ks') or sat.get('symbol_rate_ksps')
    return {'satellite': nm, 'position': cs.norm_position(sat.get('position')) or pos, 'frequency': fq,
            'polarity': (cl(sat.get('polarity')) or '').upper() or None, 'symbol_rate': sr,
            'fec': cl(sat.get('fec')), 'standard': cl(sat.get('standard') or sat.get('system')),
            'encryption': cl(enc), 'service_name': cl(sat.get('service_name')),
            'primary': bool(sat.get('primary') or sat.get('is_default')), 'verified': True, 'source': tab,
            'sources': sorted(set(cs.evidence_list(sat.get('sources')) + cs.evidence_list(rsrc) + [tab + ':' + str(chid or ck(sat.get('service_name')))]) )}

def lk(l):
    return ((l.get('satellite') or '').lower(), cs.norm_position(l.get('position')) or '', round(float(l.get('frequency') or 0), 1), (l.get('polarity') or '').upper())

def merge(ls):
    out = {}
    for l in ls:
        k = lk(l)
        if k not in out:
            out[k] = l
            continue
        e = out[k]
        for f in ('symbol_rate', 'fec', 'standard', 'encryption', 'service_name'):
            if not e.get(f) and l.get(f):
                e[f] = l[f]
        e['sources'] = sorted(set((e.get('sources') or []) + (l.get('sources') or [])))
        e['source'] = '+'.join(sorted(t for t in set((e.get('source') or '').split('+')) | {l.get('source')} if t))
        e['primary'] = bool(e.get('primary')) or bool(l.get('primary'))
    return list(out.values())

cf = fg('channels_frequencies.json')
csm = fg('channel_sat_map.json')
mc = fg('match_channels.json')
cd = json.loads((D / 'channels.json').read_text(encoding='utf-8'))
rows = [r for r in (cd.get('channels') or []) if isinstance(r, dict)]
lb = sum(len(r.get('satellites') or []) for r in rows)
wb = sum(1 for r in rows if r.get('satellites'))
cfr = [r for r in (cf.get('channels') or []) if isinstance(r, dict)]
csr = [r for r in (csm.get('channels') or []) if isinstance(r, dict)]
samp = {}
for r in rows:
    t = cid(r)
    tk = keys(r)
    ls = []
    used = set()
    for tab, srcs in (('channels_frequencies', cfr), ('channel_sat_map', csr)):
        for s in srcs:
            rid = cid(s)
            if not (t and rid and str(t).lower() == str(rid).lower()) and not (keys(s) & tk):
                continue
            rs = s.get('sources') if tab == 'channels_frequencies' else [x.get('url') if isinstance(x, dict) else x for x in (s.get('sources') or [])]
            for sat in s.get('satellites') or []:
                if not isinstance(sat, dict):
                    continue
                sv = cl(sat.get('service_name'))
                if sv and ck(sv) not in tk:
                    continue
                l = mkl(sat, tab, rs, t or rid)
                if l:
                    ls.append(l)
                    used.add(tab)
    ls = merge(ls)
    ls.sort(key=lambda x: (0 if x.get('primary') else 1, (x.get('satellite') or '').lower(), float(x.get('frequency') or 0)))
    if ls and not any(x.get('primary') for x in ls):
        ls[0]['primary'] = True
    bn = len(r.get('satellites') or [])
    r['satellites'] = ls
    r['sources'] = sorted(used)
    r['source'] = ' + '.join(r['sources'])
    if t in ('arenapremium1srb', 'diemasport2'):
        samp[t] = {'before': bn, 'after': len(ls), 'lines': [str(x['satellite']) + ' ' + str(x['frequency']) + ' ' + str(x.get('polarity') or '') for x in ls]}
la = sum(len(r.get('satellites') or []) for r in rows)
wa = sum(1 for r in rows if r.get('satellites'))
gen = dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace('+00:00', 'Z')
cd['generated_at_utc'] = gen
cd['counts'] = {'channels': len(rows), 'with_frequency': wa, 'frequency_lines': la}
cd['note'] = 'ترددات كل قناة من جدولها الخاص (channels_frequencies + channel_sat_map) بمطابقة اسم مطبّع او معرّف دقيقة.'
(D / 'channels.json').write_text(json.dumps(cd, ensure_ascii=False, indent=2), encoding='utf-8')
ui = []
for r in rows:
    ls = r.get('satellites') or []
    p = next((l for l in ls if l.get('primary')), ls[0] if ls else {})
    f = p.get('frequency')
    ft = ' '.join(x for x in [cs.fmt_num(f) if f is not None else '', p.get('polarity') or '', str(p.get('symbol_rate')) if p.get('symbol_rate') else ''] if x) if f is not None else None
    ui.append({'i': r.get('channel_id'), 'a': r.get('name_ar') or r.get('name_en') or r.get('channel_id'), 'e': r.get('name_en'), 's': p.get('satellite'), 'f': ft, 'st': p.get('standard'), 'c': p.get('encryption'), 'x': bool(r.get('app_only')), 'n': len(ls)})
(D / 'channels_ui.json').write_text(json.dumps({'schema': 'saqoula-channels-ui/1', 'generated_at_utc': gen, 'count': len(ui), 'channels': ui}, ensure_ascii=False, indent=2), encoding='utf-8')
catid = {str(r.get('channel_id')): r for r in rows if r.get('channel_id')}
catk = {}
for r in rows:
    for k in keys(r):
        catk.setdefault(k, r)

def cat(c, ns):
    if c and str(c) in catid:
        return catid[str(c)]
    for n in ns:
        k = ck(n)
        if k and k in catk:
            return catk[k]
    return None

def fxs(row):
    o = []
    for l in (row or {}).get('satellites') or []:
        sat = ((l.get('satellite') or '') + ((' ' + l['position']) if l.get('position') else '')).strip() or None
        tp = []
        if l.get('frequency') is not None:
            tp.append(cs.fmt_num(l['frequency']))
        if l.get('polarity'):
            tp.append(str(l['polarity']))
        if l.get('symbol_rate'):
            tp.append(str(int(float(l['symbol_rate']))) if float(l['symbol_rate']).is_integer() else str(l['symbol_rate']))
        o.append({'sat': sat, 'tp': ' '.join(tp) if tp else None, 'satellite': l.get('satellite'), 'frequency': l.get('frequency'), 'polarity': l.get('polarity'), 'symbol_rate': l.get('symbol_rate'), 'source': 'channels.json:' + str(l.get('source') or 'strict'), 'sources': l.get('sources') or []})
    return o

mi = {}
for m in mc.get('matches') or []:
    if not isinstance(m, dict):
        continue
    d = cl(m.get('date'))
    tm = cl(m.get('kickoff_gmt'))
    hk = {cs.nkey(m.get(k)) for k in ('home', 'home_en', 'home_name_ar') if isinstance(m.get(k), str) and m.get(k).strip()}
    ak = {cs.nkey(m.get(k)) for k in ('away', 'away_en', 'away_name_ar') if isinstance(m.get(k), str) and m.get(k).strip()}
    if d and hk and ak:
        mi.setdefault((d, tm), []).append((hk, ak, m))

def fm(fx):
    try:
        raw = str(fx.get('kickoff') or '').replace('Z', '+00:00')
        mo = dt.datetime.fromisoformat(raw)
        if mo.tzinfo is None:
            mo = mo.replace(tzinfo=dt.timezone.utc)
        mo = mo.astimezone(dt.timezone.utc)
        d = mo.date().isoformat()
        tm = mo.strftime('%H:%M')
    except Exception:
        d = None
        tm = None
    hk = {cs.nkey(x) for x in (fx.get('home_ar'), fx.get('home'), fx.get('home_en')) if isinstance(x, str) and x.strip()}
    ak = {cs.nkey(x) for x in (fx.get('away_ar'), fx.get('away'), fx.get('away_en')) if isinstance(x, str) and x.strip()}
    for dd in (d, None):
        for tt in (tm, None):
            for h, a, m in mi.get((dd, tt), []):
                if (hk & h) and (ak & a):
                    return m
    for (dd, tt), items in mi.items():
        if d and dd and dd != d:
            continue
        for h, a, m in items:
            if (hk & h) and (ak & a):
                return m
    return None

def srcs_of(p):
    ss = [s for s in (p.get('sources') or []) if isinstance(s, str) and s.strip()]
    for tg in p.get('tags') or []:
        if isinstance(tg, dict) and isinstance(tg.get('source'), str) and tg['source'].strip():
            ss.append(tg['source'])
    return list(dict.fromkeys(ss))

fdoc = json.loads((D / 'fixtures.json').read_text(encoding='utf-8'))
fb = {'channels': 0, 'unknown': 0}
fa = {'channels': 0, 'unknown': 0}
sm = {}
for arr in (fdoc.get('matches') or [], fdoc.get('results') or []):
    for fx in arr:
        if not isinstance(fx, dict):
            continue
        old = [c for c in (fx.get('channels') or []) if isinstance(c, dict)]
        fb['channels'] += len(old)
        fb['unknown'] += sum(1 for c in old if str(c.get('platform') or '').lower() == 'unknown')
        m = fm(fx)
        new = []
        seen = {}
        pairs = [q for q in (m or {}).get('pairs') or [] if isinstance(q, dict)] if m else []
        if pairs:
            for q in pairs:
                ci = cl(q.get('channel_id'))
                nm = cl(q.get('channel'))
                ln = cl(q.get('channel_ledger_name'))
                al = [cl(a) for a in (q.get('channel_aliases') or [])]
                al = [a for a in al if a]
                if not (ci or nm or ln):
                    continue
                key = (ci or ck(nm or ln)).lower()
                if key in seen:
                    for s in srcs_of(q):
                        if s not in seen[key]['sources']:
                            seen[key]['sources'].append(s)
                    seen[key]['source'] = ' + '.join(seen[key]['sources'])
                    continue
                row = cat(ci, [nm, ln] + al)
                name = nm or ln or (cl(row.get('name_ar')) if row else None) or (cl(row.get('name_en')) if row else None) or ci
                ch = {'name': name, 'name_ar': (cl(row.get('name_ar')) if row else None) or name,
                      'name_en': cl(row.get('name_en')) if row else None,
                      'channel_id': ci or (cl(row.get('channel_id')) if row else None),
                      'platform': cl(q.get('platform')),
                      'commentator': cl(q.get('commentator')),
                      'kind': cl(q.get('channel_kind')) or 'tv',
                      'sources': srcs_of(q), 'satellites': fxs(row)}
                ch['source'] = ' + '.join(ch['sources'])
                for k in ('platform', 'commentator', 'name_en', 'kind'):
                    if isinstance(ch.get(k), str) and cl(ch[k]) is None:
                        ch.pop(k, None)
                seen[key] = ch
                new.append(ch)
        else:
            for c in old:
                ci = cl(c.get('channel_id'))
                nm = cl(c.get('name')) or cl(c.get('name_ar')) or cl(c.get('name_en'))
                if not nm:
                    continue
                key = (ci or ck(nm)).lower()
                if key in seen:
                    continue
                row = cat(ci, [c.get('name'), c.get('name_ar'), c.get('name_en')])
                good = [s for s in (c.get('sources') or []) if isinstance(s, str)] or ([c.get('source')] if isinstance(c.get('source'), str) else [])
                ch = {'name': nm, 'name_ar': cl(c.get('name_ar')) or nm, 'name_en': cl(c.get('name_en')),
                      'channel_id': ci, 'platform': cl(c.get('platform')), 'commentator': cl(c.get('commentator')),
                      'kind': cl(c.get('kind')) or 'tv', 'sources': good, 'satellites': fxs(row)}
                ch['source'] = ' + '.join(ch['sources'])
                for k in ('platform', 'commentator', 'name_en', 'kind'):
                    if isinstance(ch.get(k), str) and cl(ch[k]) is None:
                        ch.pop(k, None)
                seen[key] = ch
                new.append(ch)
        for k in ('platform', 'platform_ar', 'commentator', 'commentator_ar', 'channel', 'channel_en', 'channel_ar', 'venue', 'venue_ar', 'referee', 'referee_ar'):
            if isinstance(fx.get(k), str) and cl(fx[k]) is None:
                fx.pop(k, None)
        fx['channels'] = new
        fx['satellites'] = [{'sat': s.get('sat'), 'tp': s.get('tp'), 'satellite': s.get('satellite'), 'frequency': s.get('frequency'), 'source': s.get('source')} for ch in new for s in (ch.get('satellites') or [])]
        fx['satellites_source'] = 'channels.json: channels_frequencies + channel_sat_map فقط'
        fa['channels'] += len(new)
        fa['unknown'] += sum(1 for c in new if str(c.get('platform') or '').lower() == 'unknown')
        if str(fx.get('home') or '') == 'Manchester City' and 'Hull' in str(fx.get('away') or ''):
            sm['mancity_hull'] = {'before': [c.get('name') for c in old], 'after': [c.get('name') for c in new],
                                 'with_freq': sum(1 for c in new if c.get('satellites')),
                                 'no_freq': sum(1 for c in new if not c.get('satellites')),
                                 'detail': [{'name': c.get('name'), 'sats': [str(x.get('satellite')) + ' ' + str(x.get('tp')) for x in (c.get('satellites') or [])]} for c in new]}
(D / 'fixtures.json').write_text(json.dumps(fdoc, ensure_ascii=False, indent=2), encoding='utf-8')
rep = {'generated_at_utc': gen, 'catalog': {'lines_before': lb, 'lines_after': la, 'with_before': wb, 'with_after': wa, 'samples': samp}, 'fixtures': {'before': fb, 'after': fa, 'sample': sm}}
(D / 'channels_sat_report.json').write_text(json.dumps(rep, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps({'lines_before': lb, 'lines_after': la, 'fixtures_before': fb, 'fixtures_after': fa, 'samples': samp}, ensure_ascii=False))
