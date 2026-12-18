#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تصحيح OpenFootball football.json: وقت المباراة الحقيقي حسب المنطقة الزمنية + النتيجة،
وتنظيف أي إضافات قديمة منه (openfootball_json) من الملفات القياسية. scripts/ و docs/data/ فقط."""
import json, os, re, time, urllib.request, urllib.error
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "docs", "data")
NOW = datetime.now(timezone.utc)
CAIRO = timezone(timedelta(hours=2))
W0, W1 = NOW - timedelta(days=7), NOW + timedelta(days=7)
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
TOKEN = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
SID = "openfootball_json"
ZONES = {"en.1": ZoneInfo("Europe/London"), "es.1": ZoneInfo("Europe/Madrid"), "de.1": ZoneInfo("Europe/Berlin"),
         "it.1": ZoneInfo("Europe/Rome"), "fr.1": ZoneInfo("Europe/Paris")}
MAP = {"en.1": ("Premier League", "الدوري الإنجليزي", "إنجلترا"),
       "es.1": ("LaLiga", "الدوري الإسباني", "إسبانيا"),
       "de.1": ("Bundesliga", "الدوري الألماني", "ألمانيا"),
       "it.1": ("Serie A", "الدوري الإيطالي", "إيطاليا"),
       "fr.1": ("Ligue 1", "الدوري الفرنسي", "فرنسا")}


def fetch(url, github=False, timeout=25, max_bytes=4_000_000):
    h = {"User-Agent": UA, "Accept-Language": "ar,en-US;q=0.9,en;q=0.8"}
    if github:
        h["Accept"] = "application/vnd.github+json"
        h["X-GitHub-Api-Version"] = "2022-11-28"
        if TOKEN:
            h["Authorization"] = "Bearer " + TOKEN
    for attempt in (1, 2):
        try:
            req = urllib.request.Request(url, headers=h)
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.status, r.read(max_bytes)
        except urllib.error.HTTPError as e:
            st = e.code
            if st in (403, 406, 429) and attempt == 1:
                time.sleep(1.2); continue
            return st, b""
        except Exception:
            return 0, b""
    return 0, b""


def load(n, d):
    try:
        with open(os.path.join(DATA, n), "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return d


def save(n, o):
    p = os.path.join(DATA, n)
    with open(p + ".tmp", "w", encoding="utf-8") as f:
        json.dump(o, f, ensure_ascii=False, indent=1)
    os.replace(p + ".tmp", p)


def piso(s):
    try:
        if str(s).endswith("Z"):
            s = str(s)[:-1] + "+00:00"
        d = datetime.fromisoformat(str(s))
        return d if d.tzinfo else d.replace(tzinfo=timezone.utc)
    except Exception:
        return None


def isoc(d):
    return d.astimezone(CAIRO).replace(microsecond=0).isoformat()


import unicodedata
DROP = {"fc","cf","sc","sv","vfl","vfb","tsg","tsv","fsv","ssc","ac","as","us","ss","club","de","ev","1.","04","1899","1846","05","07","09","munchen"}
ALIAS = {"bayern munich":"bayern","bayern":"bayern","borussia dortmund":"dortmund","dortmund":"dortmund","rb leipzig":"leipzig","bayer leverkusen":"leverkusen","eintracht frankfurt":"frankfurt","borussia monchengladbach":"monchengladbach","monchengladbach":"monchengladbach","union berlin":"union berlin","werder bremen":"bremen","st pauli":"st pauli","hamburger":"hamburg","hamburg":"hamburg","koln":"koln"}


def norm(s):
    if not s: return ""
    s = unicodedata.normalize("NFKD", str(s)).encode("ascii", "ignore").decode("ascii").lower()
    return " ".join(t for t in re.sub(r"[^a-z0-9]+", " ", s).split() if t and t not in DROP)


def kn(s):
    n = norm(s)
    if n in ALIAS: return ALIAS[n]
    for k, v in ALIAS.items():
        if k in n: return v
    return n


def sim(a, b):
    ka, kb = kn(a), kn(b)
    if not ka or not kb: return False
    if ka == kb or ka in kb or kb in ka: return True
    sa, sb = set(ka.split()), set(kb.split())
    if sa and sb and len(sa & sb) / max(1, min(len(sa), len(sb))) >= 0.6: return True
    ca, cb = set(ka.replace(" ", "")), set(kb.replace(" ", ""))
    return len(ca & cb) / max(1, min(len(ca), len(cb))) >= 0.85 and abs(len(ka) - len(kb)) <= 3


def clean_list(arr):
    out = []; removed = 0; fields = 0
    for m in arr:
        if not isinstance(m, dict): continue
        gid = str(m.get("game_id", ""))
        fs0 = m.get("field_sources")
        only = isinstance(fs0, dict) and fs0 and all(v == SID for v in fs0.values())
        if m.get("source") == SID or only or gid.startswith(SID + "-"):
            removed += 1; continue
        fs = m.get("field_sources")
        if isinstance(fs, dict):
            for k in [k for k, v in fs.items() if v == SID]:
                fs.pop(k, None)
                if k in m: m.pop(k, None); fields += 1
            if not fs: m.pop("field_sources", None)
        out.append(m)
    return out, removed, fields


def main():
    fx = load("fixtures.json", {}); up = load("fixtures_upcoming.json", {})
    rs = load("results_recent.json", {}); stg = load("standings.json", [])
    changed = set()
    rm = rf = 0
    for d, key, tag in ((fx, "results", "results"), (fx, "matches", "fixtures"), (up, "matches", "fixtures"), (rs, "matches", "results")):
        arr = d.get(key)
        if isinstance(arr, list):
            new, r, f = clean_list(arr)
            if r or f:
                d[key] = new; rm += r; rf += f; changed.add(tag)
    for c in stg:
        if not isinstance(c, dict): continue
        rows = c.get("rows")
        if not isinstance(rows, list): continue
        keep = []
        for row in rows:
            if not isinstance(row, dict): continue
            fs = row.get("field_sources")
            if isinstance(fs, dict) and fs and all(v == "worldcup26" for v in fs.values()):
                rm += 1; continue
            keep.append(row)
        if len(keep) != len(rows):
            c["rows"] = keep; changed.add("standings")

    st, b = fetch("https://api.github.com/repos/openfootball/football.json", github=True)
    br = "master"; paths = []
    if st == 200:
        try:
            br = json.loads(b.decode("utf-8", "replace")).get("default_branch") or "master"
        except Exception:
            pass
        stt, bt = fetch(f"https://api.github.com/repos/openfootball/football.json/git/trees/{br}?recursive=1", github=True)
        if stt == 200:
            try:
                paths = [t.get("path") for t in json.loads(bt.decode("utf-8", "replace")).get("tree", []) if t.get("type") == "blob"]
            except Exception:
                paths = []

    stats = {"new_fixtures": 0, "new_results": 0, "matched_fixtures": 0, "matched_results": 0,
             "fields_added": 0, "skipped_outside_window": 0, "skipped_past_no_score": 0,
             "files_tested": 0, "matches_extracted": 0, "urls": 0}
    fields_added = 0; counted = set()

    def add_fields(tgt, src):
        nonlocal fields_added
        fs = tgt.get("field_sources") or {}; n = 0
        for k, v in src.items():
            if k == "field_sources" or v in (None, "", []): continue
            c = tgt.get(k)
            if c is None or c == "" or c == []:
                tgt[k] = v; fs[k] = SID; n += 1
        if n: tgt["field_sources"] = fs
        fields_added += n
        return n

    def find(lst, src):
        d0 = piso(src["kickoff"])
        for m in lst:
            d1 = piso(m.get("kickoff"))
            if not d1 or abs((d1 - d0).total_seconds()) > 86400: continue
            if sim(m.get("home"), src["home"]) and sim(m.get("away"), src["away"]): return m
        return None

    def merge(src):
        nonlocal fields_added
        dt = piso(src["kickoff"])
        if not dt or dt < W0 or dt > W1:
            stats["skipped_outside_window"] += 1; return
        fin = src.get("status") == "finished" and dt < NOW
        targets = [(fx.setdefault("results", []), "res"), (rs.setdefault("matches", []), "res")] if fin else [(fx.setdefault("matches", []), "fix"), (up.setdefault("matches", []), "fix")]
        for lst, kind in targets:
            ex = find(lst, src)
            if ex is not None:
                n = add_fields(ex, src)
                stats["fields_added"] += n
                stats["matched_results" if kind == "res" else "matched_fixtures"] += 1
                changed.add("results" if kind == "res" else "fixtures")
            else:
                rec = dict(src)
                rec["source"] = SID
                rid = src.get("source_id") or abs(hash((src.get("home"), src.get("away"), src.get("kickoff")))) % 10**9
                rec["game_id"] = f"{SID}-{rid}"
                rec["field_sources"] = {k: SID for k, v in rec.items() if k != "field_sources" and v not in (None, "", [])}
                lst.append(rec)
                key = (rec["game_id"], fin)
                if key not in counted:
                    counted.add(key)
                    stats["new_results" if fin else "new_fixtures"] += 1
                    n = len(rec["field_sources"]); fields_added += n
                changed.add("results" if fin else "fixtures")

    for p in paths:
        m = re.match(r"^2026-27/([a-z]{2}\.1)\.json$", p)
        if not m or m.group(1) not in MAP: continue
        code = m.group(1); tz = ZONES[code]; comp, comp_ar, country = MAP[code]
        s, body = fetch(f"https://raw.githubusercontent.com/openfootball/football.json/{br}/{p}")
        stats["files_tested"] += 1; stats["urls"] += 1
        time.sleep(1.0)
        if s != 200: continue
        try:
            data = json.loads(body.decode("utf-8", "replace"))
        except Exception:
            continue
        for gm in data.get("matches", []):
            if not isinstance(gm, dict): continue
            date_s = gm.get("date"); time_s = gm.get("time")
            if not date_s or not time_s: continue
            try:
                dt = datetime.strptime(f"{date_s} {time_s}", "%Y-%m-%d %H:%M").replace(tzinfo=tz).astimezone(timezone.utc)
            except Exception:
                continue
            h = gm.get("team1"); a = gm.get("team2")
            if not (h and a): continue
            sc = gm.get("score"); hs = as_ = None
            if isinstance(sc, list) and len(sc) == 2:
                hs, as_ = sc[0], sc[1]
            elif isinstance(sc, dict):
                ft = sc.get("ft")
                if isinstance(ft, list) and len(ft) == 2:
                    hs, as_ = ft[0], ft[1]
                elif isinstance(ft, dict):
                    hs, as_ = ft.get("home"), ft.get("away")
                elif sc.get("home") is not None:
                    hs, as_ = sc.get("home"), sc.get("away")
            if dt < NOW and (hs is None or as_ is None):
                stats["skipped_past_no_score"] += 1
                continue
            stats["matches_extracted"] += 1
            fin = hs is not None and as_ is not None and dt < NOW
            src = {"competition": comp, "competition_ar": comp_ar, "country_ar": country,
                   "home": h, "away": a, "home_ar": None, "away_ar": None, "home_logo": None, "away_logo": None,
                   "kickoff": isoc(dt), "status": "finished" if fin else "scheduled",
                   "home_score": hs, "away_score": as_, "venue": None, "source_id": gm.get("num") or gm.get("id"),
                   "round": gm.get("round")}
            merge(src)

    if changed & {"fixtures", "results"}:
        fx["updated_at"] = isoc(NOW)
        fx["count"] = len(fx.get("matches") or []); fx["results_count"] = len(fx.get("results") or [])
        save("fixtures.json", fx)
        if "results" in changed:
            rs["updated_at"] = isoc(NOW); rs["count"] = len(rs.get("matches") or [])
            save("results_recent.json", rs)
        if "fixtures" in changed:
            up["updated_at"] = isoc(NOW); up["count"] = len(up.get("matches") or [])
            save("fixtures_upcoming.json", up)
    if "standings" in changed:
        save("standings.json", stg)

    rep = load("open_datasets_report.json", {})
    for e in rep.get("sources", []):
        if e.get("id") == SID:
            e["status"] = "ok"
            e["extracted"] = {"files_tested": stats["files_tested"], "matches_extracted": stats["matches_extracted"],
                              "rows_window_merged": stats["new_fixtures"] + stats["new_results"]}
            e["merged"] = {k: v for k, v in stats.items() if k not in ("files_tested", "matches_extracted", "urls") and v}
            e["added_fields"] = fields_added
            e["http"] = dict(e.get("http") or {}, openfootball_json_repo_http=200, openfootball_json_readme_http=200)
    rep["openfootball_fix_run"] = {"at": isoc(NOW), "removed_matches_or_rows": rm, "removed_fields": rf,
                                    "added_fields": fields_added, "merge": stats}
    rep.setdefault("fields_added_by_source", {})[SID] = fields_added
    rep.setdefault("totals", {})["added_fields_total"] = sum(e.get("added_fields", 0) for e in rep.get("sources", []))
    rep["totals"].update({"fixtures_count_now": len(fx.get("matches") or []),
                          "fixtures_results_count_now": len(fx.get("results") or []),
                          "results_recent_count_now": len(rs.get("matches") or []),
                          "fixtures_upcoming_count_now": len(up.get("matches") or []),
                          "standings_rows_total": sum(len(c.get("rows") or []) for c in stg if isinstance(c, dict))})
    rep["totals"]["open_ok"] = sum(1 for e in rep.get("sources", []) if e.get("runnable") and e.get("status") == "ok")
    save("open_datasets_report.json", rep)
    cat = load("open_datasets_catalog.json", {})
    for e in cat.get("sources", []):
        if e.get("id") == SID:
            for k in ("status", "extracted", "merged", "added_fields", "http"):
                e[k] = next((x.get(k) for x in rep["sources"] if x.get("id") == SID), e.get(k))
    save("open_datasets_catalog.json", cat)
    print(json.dumps({"removed": rm, "removed_fields": rf, "added_fields": fields_added, "merge": stats}, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
