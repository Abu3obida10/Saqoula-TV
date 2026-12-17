#!/usr/bin/env python3
"""collect_livefeed_api.py — كل قنوات المباراة من live-feed.net عبر API المعرض (gallery).

الصفحة بقت بترجع HTML جوّه script#initial وأسماء القنوات masked بـ data-chm.
السكربت ده:b
  1) يجيب الصفحة بكوكي جار، يقرا script#initial ويفك القنوات المضغوطة/الكاملة data-full-channels.
  2) يفتح جلسة /api/key/session بالـ challenge (من ريديرهيدر أو /api/gallery/guide).
  3) يطلب /api/gallery/guide/channels (mode=details, matches=[revealScope]) ويربط token -> الاسم.
  4) يكتب livefeed_channels[] في fixtures.json بإضافة القنوات (كل صف بكاورته) من غير دمج
     المكرر الحقيقي (نفس token على أكتر من قمر يتجمع كصف واحد بأقماره؛ token مختلف = صف لوحده).
"""

import datetime as dt
import html
import http.cookiejar
import json
import pathlib
import re
import sys
import time
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import collect_livefeed as cl  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parent.parent
FIXTURES = ROOT / "docs" / "data" / "fixtures.json"
REPORT = ROOT / "docs" / "data" / "livefeed_channels_report.json"
URL = "https://live-feed.net/tv-guide"
UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36"

def get(url, opener, headers=None):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "text/html,application/json", **(headers or {})})
    return opener.open(req, timeout=45)

def text_of(raw):
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", raw or ""))).strip()

def unescape_u(s):
    return re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), s)

def clean_comment(raw):
    t = text_of(raw)
    return re.sub(r"^[^\w\u0600-\u06FF]+", "", t).strip() or None

def row_channels(html_text, token_map):
    out = []
    parts = re.split(r'<section class="sch-sat-block', html_text)
    for part in parts:
        label = ""
        lm = re.search(r'class="sch-sat-group-label"[^>]*>(.*?)</span>', part, re.S)
        if lm:
            label = text_of(lm.group(1))
            if not re.search(r'[0-9]', label):
                label = ""
        chunks = part.split('<div class="sch-ch-row">')[1:] if '<div class="sch-ch-row">' in part else []
        for chunk in chunks:
            tok = re.search(r'data-chm="([^"]+)"', chunk)
            token = tok.group(1) if tok else None
            name_m = re.search(r'class="sch-chm"[^>]*>(.*?)</span>', chunk, re.S)
            name = text_of(name_m.group(1)) if name_m else ""
            if not name or re.fullmatch(r"[•.\s]+", name):
                nm2 = re.search(r'class="sch-ch-name"[^>]*>\s*<strong>(.*?)</strong>', chunk, re.S)
                name = text_of(nm2.group(1)) if nm2 else name
            entry = token_map.get(token or "") or {}
            resolved = entry.get("n") or name
            comm = clean_comment((re.search(r'class="sch-ch-commentator"[^>]*>(.*?)</div>', chunk, re.S) or [None, ""])[1])
            online = ('sch-online-badge' in chunk) or ('sch-channel-link-online' in chunk)
            covs = []
            for cov in re.findall(r'<div class="sch-ch-coverage">(.*?)</div>\s*(?=<div class="sch-ch-coverage">|</div>)' , chunk, re.S):
                sat = text_of((re.search(r'class="sch-ch-sat-name"[^>]*>(.*?)</div>', cov, re.S) or [None, ""])[1]) or label
                tp = text_of((re.search(r'class="sch-ch-tp"[^>]*>(.*?)</span>', cov, re.S) or [None, ""])[1])
                if sat:
                    covs.append({"sat": sat, "tp": tp or None})
            if not covs and label and not online:
                covs.append({"sat": label, "tp": None})
            if not covs and not online:
                sat = text_of((re.search(r'class="sch-ch-sat-name"[^>]*>(.*?)</div>', chunk, re.S) or [None, ""])[1])
                tp = text_of((re.search(r'class="sch-ch-tp"[^>]*>(.*?)</span>', chunk, re.S) or [None, ""])[1])
                if sat:
                    covs.append({"sat": sat, "tp": tp or None})
            out.append({"token": token, "name": resolved, "commentator": comm, "online": online, "satellites": covs})
    return out

def main():
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    resp = get(URL, opener)
    page = resp.read().decode("utf-8", "replace")
    challenge = resp.headers.get("x-gallery-challenge")
    rev_m = re.search(r'let revision="([0-9a-f]+)"', page) or re.search(r'x-gallery-revision[^0-9a-f]+([0-9a-f]{12,})', page)
    revision = resp.headers.get("x-gallery-revision") or (resp.headers.get("etag") or "").strip('"') or (rev_m.group(1) if rev_m else "")
    print("rev header", revision)
    tag = re.search(r'<meta[^>]*id="fk-challenge"[^>]*>', page)
    if tag:
        cm = re.search(r'content="([^"]+)"', tag.group(0))
        if cm:
            challenge = cm.group(1)
    print("challenge page", (challenge or "")[:16])
    try:
        g = get("https://live-feed.net/api/gallery/guide", opener, {"If-None-Match": """ + revision + """})
        print("guide status", g.status)
        if g.headers.get("x-gallery-revision"):
            revision = g.headers.get("x-gallery-revision")
        if g.headers.get("x-gallery-challenge"):
            challenge = g.headers.get("x-gallery-challenge")
        g.read()
    except urllib.error.HTTPError as err:
        print("guide http", err.code)

    init_m = re.search(r'<script[^>]*id="initial"[^>]*>(.*?)</script>', page, re.S)
    if not init_m:
        print("no initial script")
        return 1
    doc = json.loads(init_m.group(1))
    if not challenge:
        r2 = get(URL, opener, {"If-None-Match": '"' + revision + '"'})
        challenge = r2.headers.get("x-gallery-challenge")
    if not challenge:
        r2 = get("https://live-feed.net/api/gallery/guide", opener, {"If-None-Match": '"' + revision + '"'})
        challenge = r2.headers.get("x-gallery-challenge")
    if not challenge:
        print("no challenge")
        return 1
    ses_req = urllib.request.Request("https://live-feed.net/api/key/session", data=challenge.encode(), headers={"User-Agent": UA, "Content-Type": "text/plain;charset=UTF-8", "Origin": "https://live-feed.net", "Referer": URL}, method="POST")
    ses = opener.open(ses_req, timeout=45)
    ses.read()
    print("session", ses.status, [c.name for c in jar])
    arts = list(re.finditer(r'<article class="sch-match[^"]*"(.*?)</article>', doc, re.S))
    ids = []
    for m in arts:
        scope = re.search(r'data-reveal-scope="(\d+)"', m.group(1))
        if scope:
            ids.append(scope.group(1))
    idmap = {}
    if ids:
        idmap = {}
        for scope_id in ids:
            time.sleep(2)
            jar2 = http.cookiejar.CookieJar()
            op2 = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar2))
            try:
                pg = get(URL, op2).read().decode("utf-8", "replace")
                m2 = re.search(r'<meta[^>]*id="fk-challenge"[^>]*>', pg)
                ch = None
                if m2:
                    cm = re.search(r'content="([^"]+)"', m2.group(0))
                    ch = cm.group(1) if cm else None
                g2 = get("https://live-feed.net/api/gallery/guide", op2, {"If-None-Match": "\"" + revision + "\""})
                rev2 = g2.headers.get("x-gallery-revision") or revision
                if g2.headers.get("x-gallery-challenge"):
                    ch = g2.headers.get("x-gallery-challenge")
                g2.read()
                if not ch:
                    print("no challenge", scope_id)
                    continue
                sreq = urllib.request.Request("https://live-feed.net/api/key/session", data=ch.encode(), headers={"User-Agent": UA, "Content-Type": "text/plain;charset=UTF-8", "Origin": "https://live-feed.net", "Referer": URL}, method="POST")
                op2.open(sreq, timeout=45).read()
                payload = {"mode": "details", "matches": [str(scope_id)], "revision": rev2}
                body = json.dumps(payload).encode()
                hdrs = {"User-Agent": UA, "Content-Type": "application/json", "Accept": "*/*", "Origin": "https://live-feed.net", "Referer": URL}
                req = urllib.request.Request("https://live-feed.net/api/gallery/guide/channels", data=body, headers=hdrs, method="POST")
                raw = op2.open(req, timeout=45).read().decode("utf-8", "replace")
                part = json.loads(raw)
                if isinstance(part, dict):
                    idmap.update(part)
                print("ok", scope_id, len(raw), list(part.keys())[:2] if isinstance(part, dict) else None)
            except Exception as error:
                print("err", scope_id, type(error).__name__, str(error)[:80])
    fx = json.loads(FIXTURES.read_text(encoding="utf-8"))
    matches = fx.get("matches") or []
    rows_report = []
    updated = 0
    for m in arts:
        attrs = m.group(1)
        scope = (re.search(r'data-reveal-scope="(\d+)"', attrs) or [None, None])[1]
        def attr(name):
            mm = re.search(name + r'="([^"]*)"', attrs, re.S)
            return html.unescape(mm.group(1)) if mm else ""
        day = attr("data-server-date")
        clock = attr("data-server-time")
        if not day or not clock:
            mm = re.search(r'data-server-date="([^"]+)"[^>]*data-server-time="([^"]+)"', attrs)
            if mm:
                day, clock = mm.group(1), mm.group(2)
        teams = re.findall(r'data-i18n-en="([^"]*)" data-i18n-ar="([^"]*)"', m.group(0))
        if len(teams) < 2 or not day or not clock:
            continue
        row = {"home": text_of(teams[0][0]), "home_ar": text_of(teams[0][1]), "away": text_of(teams[1][0]), "away_ar": text_of(teams[1][1]), "kickoff": cl.kickoff_cairo(day, clock, 3.0)}
        if row["kickoff"] is None:
            continue
        row["kickoff"] = row["kickoff"].isoformat()
        fc_raw = attr("data-full-channels")
        fc_html = ""
        if fc_raw:
            val = fc_raw.strip()
            if val.startswith('"'):
                try:
                    fc_html = json.loads(val)
                except Exception:
                    fc_html = unescape_u(val[1:-1].replace('\\"', '"'))
            else:
                fc_html = val
        token_map = idmap.get(scope, {}) if isinstance(idmap, dict) else {}
        chans = row_channels(fc_html, token_map) if fc_html else []
        if not chans:
            chans = row_channels(m.group(0), token_map)
        merged = []
        index = {}
        for c in chans:
            key = (c.get("token"), c.get("commentator"), c.get("online"))
            if key in index:
                have = index[key]["satellites"]
                for s in c["satellites"]:
                    if not any(x.get("sat") == s.get("sat") and x.get("tp") == s.get("tp") for x in have):
                        have.append(s)
                continue
            index[key] = c
            merged.append(c)
        clean = []
        for c in merged:
            name = (c.get("name") or "").strip()
            if not name or re.fullmatch(r"[•.\s]+", name):
                continue
            clean.append({"name": name, "name_ar": None, "name_en": name, "online": bool(c.get("online")), "commentator": c.get("commentator"), "satellites": c.get("satellites") or []})
        hit = None
        for fx_m in matches:
            if cl.row_matches_fixture(row, fx_m):
                hit = fx_m
                break
        rows_report.append({"match": row["home"] + " x " + row["away"], "scope": scope, "channels": len(clean), "matched": hit.get("home") if hit else None})
        if hit is not None and clean:
            hit["livefeed_channels"] = clean
            hit["livefeed_channels_count"] = len(clean)
            hit.setdefault("livefeed", {})["source"] = "live-feed.net/tv-guide"
            hit["livefeed"]["fetched_at"] = dt.datetime.now(dt.timezone.utc).isoformat()
            updated += 1
    FIXTURES.write_text(json.dumps(fx, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    REPORT.write_text(json.dumps({"rows": rows_report, "updated": updated, "revision": revision}, ensure_ascii=False, indent=2), encoding="utf-8")
    print("updated", updated, "rows", len(rows_report))
    for r in rows_report:
        print(r)
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
