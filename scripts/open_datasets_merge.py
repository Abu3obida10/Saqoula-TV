#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""المصادر المفتوحة: تنظيف إضافات التشغيل الأول + اختبار ودمج في docs/data.

scripts/ و docs/data/ بس — ممنوع لمس app/.
"""
import csv, io, json, os, random, re, time, unicodedata, urllib.error, urllib.request
from datetime import datetime, timedelta, timezone

import sys as _sys
_sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from preserve_fields import merge_by_game_id  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "docs", "data")
NOW = datetime.now(timezone.utc)
CAIRO = timezone(timedelta(hours=2))
W0, W1 = NOW - timedelta(days=7), NOW + timedelta(days=7)
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
TOKEN = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
F1, F2 = "enterprise_and_high_performance_football_apis.txt", "additional_football_apis_and_open_datasets.txt"

OWN = {"openligadb", "worldcup26", "open_matchday", "openfootball", "openfootball_json", "football_csv",
       "datahub_football", "statsbomb_open_data", "schochastics_mega", "football_data_topic", "football_api_examples"}

CAT = [
 ("genius_sports","Genius Sports",F1,"enterprise",0,"https://www.geniussports.com/sports-data/football/","Official Data/Push برخص enterprise"),
 ("opta_statsperform","Stats Perform / Opta",F1,"enterprise",0,"https://www.statsperform.com/sports-data-feeds/","تغذيات Opta enterprise"),
 ("sportradar","Sportradar Soccer Push API",F1,"enterprise",0,"https://developer.sportradar.com/","Push stream بعقد enterprise"),
 ("img_arena","IMG ARENA",F1,"enterprise",0,"https://www.imgarena.com/","بيانات رسمية enterprise"),
 ("lsports","LSports",F1,"enterprise",0,"https://www.lsports.eu/","RabbitMQ/Push enterprise"),
 ("feedconstruct","FeedConstruct",F1,"enterprise",0,"https://www.feedconstruct.com/","Scouting feeds enterprise"),
 ("statscore","STATSCORE",F1,"enterprise",0,"https://www.statscore.com/","ScoutsFeed enterprise"),
 ("gracenote","Gracenote Sports",F1,"enterprise",0,"https://www.nielsen.com/solutions/content-metadata/gracenote-sports/","مرخص enterprise"),
 ("roanuz","Roanuz Football API",F1,"free_key",0,"https://www.sports.roanuz.com/football-api/","خطة مجانية بمفتاح API"),
 ("heimspiel","Heimspiel Medien",F1,"paid",0,"https://www.heimspiel-medien.de/en/","تغذيات بعقد"),
 ("xmlsoccer","XMLSoccer.com",F1,"free_key",0,"http://www.xmlsoccer.com/","محتاج مفتاح/اشتراك"),
 ("sportmonks","SportMonks v3",F1,"free_key",0,"https://docs.sportmonks.com/football/","محتاج SPORTMONKS_TOKEN (لسه ما وصلش)"),
 ("open_football_project","Open-Football-Project API (Kotlin)",F1,"open",1,"https://github.com/Open-Football-Project/open-football-api",None),
 ("openligadb","OpenLigaDB",F1,"open",1,"https://api.openligadb.de/",None),
 ("football_data_topic","Football-Data-API (GitHub topic)",F1,"open",1,"https://github.com/topics/football-data",None),
 ("dsg","Data Sports Group (DSG)",F2,"paid",0,"https://datasportsgroup.com/coverage/soccer/","تريال بتواصل مبيعات"),
 ("sportsdataio","SportsDataIO",F2,"free_key",0,"https://sportsdata.io/soccer-api","حساب تجريبي بمفتاح"),
 ("broadage","Broadage Sports Data API",F2,"free_key",0,"https://www.broadage.com/developers/soccer-api/team-squad-statistics","تريال بمفتاح"),
 ("enetpulse","Enetpulse",F2,"enterprise",0,"https://enetpulse.com/products-solutions/","XML feeds بعقد"),
 ("api_ninjas","API-Ninjas Football API",F2,"free_key",0,"https://api-ninjas.com/api/football","باقة مجانية بمفتاح"),
 ("sports_open_data","Sports Open Data API (RapidAPI)",F2,"free_key",0,"https://rapidapi.com/","عبر RapidAPI بمفتاح"),
 ("fantasydata","FantasyData Soccer API",F2,"paid",0,"https://datarade.ai/top-lists/best-soccer-apis","مدفوع"),
 ("sportsfirst","SportsFirst Football APIs",F2,"paid",0,"https://www.sportsfirst.net/sportsapi/uefa-champions-league-api","تجاري"),
 ("worldcup26","WorldCup26 Free Live Football API",F2,"open",1,"https://worldcup26.ir/football-api",None),
 ("open_matchday","Open-Matchday 2026/2027",F2,"open",1,"https://github.com/oladeeayo/open-matchday",None),
 ("openfootball","OpenFootball World (CC0)",F2,"open",1,"https://github.com/withqwerty/open-football",None),
 ("openfootball_json","OpenFootball football.json",F2,"open",1,"https://github.com/openfootball/football.json",None),
 ("football_csv","Football.csv (CC0)",F2,"open",1,"https://footballcsv.github.io/",None),
 ("datahub_football","DataHub Football Datasets",F2,"open",1,"https://github.com/datasets/football-datasets",None),
 ("schochastics_mega","Schochastics Mega Football Dataset",F2,"open",1,"https://github.com/schochastics/football",None),
 ("statsbomb_open_data","Hudl / StatsBomb Open Data",F2,"open",1,"https://github.com/hudl/open-data",None),
 ("football_api_examples","Abdulnasserh/football-api-examples",F2,"open",1,"https://github.com/topics/soccer-api?l=html",None),
 ("open_football_map","Curated Map of Open Football Data",F2,"open",1,"https://github.com/withqwerty/open-football",None),
]
REP, SAMPLES, FIELDS = {}, {}, {}
CLEAN = {"removed_matches": 0, "removed_rows": 0, "removed_fields": 0}


def nf(src, n=1):
    FIELDS[src] = FIELDS.get(src, 0) + n


def pause(a=0.8, b=1.9):
    time.sleep(random.uniform(a, b))


def hdrs(alt=False):
    h = {"User-Agent": UA, "Accept": "application/json,text/csv,text/plain,text/html,application/xhtml+xml,*/*;q=0.8",
         "Accept-Language": "ar,en-US;q=0.9,en;q=0.8", "Cache-Control": "no-cache",
         "Upgrade-Insecure-Requests": "1", "Sec-Fetch-Dest": "empty", "Sec-Fetch-Mode": "cors", "Sec-Fetch-Site": "none"}
    if alt:
        h["Accept-Language"] = "en-US,en;q=0.9"; h["Sec-Fetch-Site"] = "cross-site"; h["DNT"] = "1"
    return h


def fetch(url, src, github=False, timeout=25, max_bytes=5_000_000):
    rec = {"url": url, "attempts": []}
    last = (0, b"", "")
    for attempt in (1, 2):
        h = hdrs(alt=(attempt == 2))
        if github:
            h["Accept"] = "application/vnd.github+json"; h["X-GitHub-Api-Version"] = "2022-11-28"
            if TOKEN:
                h["Authorization"] = "Bearer " + TOKEN
        req = urllib.request.Request(url, headers=h, method="GET")
        try:
            with urllib.request.urlopen(req, timeout=timeout) as r:
                body = r.read(max_bytes); ct = r.headers.get("Content-Type", ""); st = r.status
                rec["attempts"].append({"a": attempt, "http": st, "bytes": len(body)})
                last = (st, body, ct)
                if st == 200:
                    break
        except urllib.error.HTTPError as e:
            try:
                body = e.read(120_000)
            except Exception:
                body = b""
            ct = (e.headers or {}).get("Content-Type", "") if e.headers else ""
            rec["attempts"].append({"a": attempt, "http": e.code, "bytes": len(body)})
            last = (e.code, body, ct)
            if e.code not in (403, 406, 429):
                break
        except Exception as e:  # noqa: BLE001
            rec["attempts"].append({"a": attempt, "http": 0, "error": str(e)[:150]})
            last = (0, str(e).encode("utf-8", "ignore"), "")
        pause(0.7, 1.5)
    st, body, ct = last
    rec.update({"status": st, "bytes": len(body)})
    REP.setdefault(src, {"requests": []})["requests"].append(rec)
    return st, body, ct


def jl(b):
    try:
        return json.loads(b.decode("utf-8-sig", "replace"))
    except Exception:
        return None


DROP = {"fc","cf","sc","sv","vfl","vfb","tsg","tsv","fsv","ssc","ac","as","us","ss","club","de","ev","1.","04","1899","1846","05","07","09","munchen"}
ALIAS = {"bayern munich":"bayern","bayern":"bayern","borussia dortmund":"dortmund","dortmund":"dortmund","rb leipzig":"leipzig","bayer leverkusen":"leverkusen","eintracht frankfurt":"frankfurt","borussia monchengladbach":"monchengladbach","monchengladbach":"monchengladbach","union berlin":"union berlin","werder bremen":"bremen","st pauli":"st pauli","hamburger":"hamburg","hamburg":"hamburg","koln":"koln","manchester city":"manchester city","manchester united":"manchester united","nottingham forest":"nottingham forest","wolverhampton":"wolves","wolves":"wolves"}


def norm(s):
    if not s:
        return ""
    s = unicodedata.normalize("NFKD", str(s)).encode("ascii", "ignore").decode("ascii").lower()
    return " ".join(t for t in re.sub(r"[^a-z0-9]+", " ", s).split() if t and t not in DROP)


def kn(s):
    n = norm(s)
    if n in ALIAS:
        return ALIAS[n]
    for k, v in ALIAS.items():
        if k in n:
            return v
    return n


def sim(a, b):
    ka, kb = kn(a), kn(b)
    if not ka or not kb:
        return False
    if ka == kb or ka in kb or kb in ka:
        return True
    sa, sb = set(ka.split()), set(kb.split())
    if sa and sb and len(sa & sb) / max(1, min(len(sa), len(sb))) >= 0.6:
        return True
    ca, cb = set(ka.replace(" ", "")), set(kb.replace(" ", ""))
    return len(ca & cb) / max(1, min(len(ca), len(cb))) >= 0.85 and abs(len(ka) - len(kb)) <= 3


def piso(s):
    if not s:
        return None
    try:
        s = str(s)
        if s.endswith("Z"):
            s = s[:-1] + "+00:00"
        d = datetime.fromisoformat(s)
        if d.tzinfo is None:
            d = d.replace(tzinfo=timezone.utc)
        return d.astimezone(timezone.utc)
    except Exception:
        return None


def isoc(d):
    return d.astimezone(CAIRO).replace(microsecond=0).isoformat()


def load(n, d):
    p = os.path.join(DATA, n)
    try:
        with open(p, "r", encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return d


def save(n, o):
    p = os.path.join(DATA, n); t = p + ".tmp"
    with open(t, "w", encoding="utf-8") as f:
        json.dump(o, f, ensure_ascii=False, indent=1)
    os.replace(t, p)


def clean_records(arr, counter_key="removed_matches"):
    out = []
    for m in arr:
        if not isinstance(m, dict):
            continue
        gid = str(m.get("game_id", ""))
        fs0 = m.get("field_sources")
        only_ours = isinstance(fs0, dict) and bool(fs0) and all(v in OWN for v in fs0.values())
        if m.get("source") in OWN or only_ours or any(gid.startswith(o + "-") for o in OWN):
            CLEAN[counter_key] += 1
            continue
        fs = m.get("field_sources")
        if isinstance(fs, dict):
            for k in [k for k, v in fs.items() if v in OWN]:
                fs.pop(k, None)
                if k in m:
                    m.pop(k, None)
                    CLEAN["removed_fields"] += 1
            if not fs:
                m.pop("field_sources", None)
        out.append(m)
    return out


class Merger:
    def __init__(self):
        self.fx = load("fixtures.json", {})
        self.up = load("fixtures_upcoming.json", {})
        self.rs = load("results_recent.json", {})
        self.stg = load("standings.json", [])
        self.tr = load("teams_rich.json", {})
        self.changed = set(); self.stats = {}; self.counted = set()

    def cleanup(self):
        for key in ("matches", "results"):
            arr = self.fx.get(key)
            if isinstance(arr, list):
                new = clean_records(arr)
                if len(new) != len(arr):
                    self.fx[key] = new; self.changed.add("fixtures")
        for d, key in ((self.up, "matches"), (self.rs, "matches")):
            arr = d.get(key)
            if isinstance(arr, list):
                new = clean_records(arr)
                if len(new) != len(arr):
                    d[key] = new
                    self.changed.add("results" if d is self.rs else "fixtures")
        for c in self.stg:
            if not isinstance(c, dict):
                continue
            rows = c.get("rows")
            if isinstance(rows, list):
                new = clean_records(rows, "removed_rows")
                if len(new) != len(rows):
                    c["rows"] = new; self.changed.add("standings")
        for tid, t in self.tr.items():
            if not isinstance(t, dict):
                continue
            fs = t.get("field_sources")
            if isinstance(fs, dict):
                for k in [k for k, v in fs.items() if v in OWN]:
                    fs.pop(k, None)
                    if k in t:
                        t.pop(k, None); CLEAN["removed_fields"] += 1
                if not fs:
                    t.pop("field_sources", None)
                else:
                    t["field_sources"] = fs
        if self.changed:
            self.flush()

    def st(self, s):
        return self.stats.setdefault(s, {"new_fixtures": 0, "new_results": 0, "matched_fixtures": 0,
            "matched_results": 0, "fields_added": 0, "standings_fields_added": 0,
            "standings_rows_added": 0, "teams_fields_added": 0, "skipped_outside_window": 0})

    def find(self, lst, src):
        d0 = piso(src.get("kickoff"))
        if not d0:
            return None
        for m in lst:
            d1 = piso(m.get("kickoff"))
            if not d1 or abs((d1 - d0).total_seconds()) > 86400:
                continue
            if sim(m.get("home"), src.get("home")) and sim(m.get("away"), src.get("away")):
                return m
        return None

    def mfields(self, tgt, src, sid):
        fs = tgt.get("field_sources") or {}
        n = 0
        for k, v in src.items():
            if k == "field_sources" or v in (None, "", []):
                continue
            c = tgt.get(k)
            if c is None or c == "" or c == []:
                tgt[k] = v; fs[k] = sid; n += 1; nf(sid)
        if n:
            tgt["field_sources"] = fs
        return n

    def match(self, src, sid):
        k = piso(src.get("kickoff"))
        if not k:
            return
        s = self.st(sid)
        if k < W0 or k > W1:
            s["skipped_outside_window"] += 1
            return
        res = src.get("status") == "finished" and k < NOW
        targets = [(self.fx.setdefault("results", []), "res"), (self.rs.setdefault("matches", []), "res")] if res else [(self.fx.setdefault("matches", []), "fix"), (self.up.setdefault("matches", []), "fix")]
        seen = set()
        for lst, kind in targets:
            if id(lst) in seen:
                continue
            seen.add(id(lst))
            ex = self.find(lst, src)
            if ex is not None:
                n = self.mfields(ex, src, sid)
                s["fields_added"] += n
                s["matched_results" if kind == "res" else "matched_fixtures"] += 1
                self.changed.add("results" if kind == "res" else "fixtures")
            else:
                rec = dict(src)
                rec["source"] = sid
                raw_id = src.get("source_id") or src.get("game_id") or abs(hash((str(src.get("home")), str(src.get("away")), str(src.get("kickoff"))))) % 10**9
                rec["game_id"] = f"{sid}-{raw_id}"
                rec["field_sources"] = {kk: sid for kk, vv in rec.items() if kk != "field_sources" and vv not in (None, "", [])}
                lst.append(rec)
                lk = (sid, rec["game_id"], res)
                if lk not in self.counted:
                    self.counted.add(lk)
                    n = len(rec["field_sources"])
                    s["fields_added"] += n; nf(sid, n)
                    if res:
                        s["new_results"] += 1
                    else:
                        s["new_fixtures"] += 1
                self.changed.add("results" if res else "fixtures")

    def standings(self, rows, sid, comp_id, comp_name, comp_ar, snapshot=None):
        if not rows:
            return
        s = self.st(sid)
        comp = next((c for c in self.stg if isinstance(c, dict) and str(c.get("competition_id")) == str(comp_id)), None)
        if comp is None:
            comp = {"competition_id": comp_id, "competition": comp_name, "competition_ar": comp_ar,
                    "season": 2026, "updated_at": isoc(NOW), "source": sid, "rows": []}
            self.stg.append(comp); self.changed.add("standings")
        cr = comp.setdefault("rows", [])
        for r in rows:
            ex = next((x for x in cr if sim(x.get("team"), r.get("team"))), None)
            if ex is None:
                rec = dict(r); rec["field_sources"] = {k: sid for k, v in rec.items() if v not in (None, "", [])}
                cr.append(rec); s["standings_rows_added"] += 1
                s["standings_fields_added"] += len(rec["field_sources"]); nf(sid, len(rec["field_sources"]))
                self.changed.add("standings")
            else:
                fs = ex.get("field_sources") or {}; n = 0
                for k, v in r.items():
                    if v in (None, "", []) or k in fs:
                        continue
                    c = ex.get(k)
                    if c is None or c == "" or c == []:
                        ex[k] = v; fs[k] = sid; n += 1; nf(sid)
                if n:
                    ex["field_sources"] = fs
                    s["standings_fields_added"] += n; self.changed.add("standings")
        if snapshot:
            save(snapshot, {"updated_at": isoc(NOW), "source": sid, "competition": comp_name,
                            "competition_ar": comp_ar, "season": 2026, "rows": rows})

    def team(self, name, fields, sid):
        t = next((v for v in self.tr.values() if isinstance(v, dict) and sim(v.get("name"), name)), None)
        if t is None:
            return
        fs = t.get("field_sources") or {}; n = 0
        for k, v in fields.items():
            if v in (None, "", []) or k in fs:
                continue
            c = t.get(k)
            if c is None or c == "" or c == []:
                t[k] = v; fs[k] = sid; n += 1; nf(sid)
        if n:
            t["field_sources"] = fs; self.st(sid)["teams_fields_added"] += n; self.changed.add("teams")

    def flush(self):
        if self.changed & {"fixtures", "results"}:
            fx_path = os.path.join(DATA, "fixtures.json")
            merge_by_game_id(self.fx.get("matches") or [], fx_path, section="matches")
            merge_by_game_id(self.fx.get("results") or [], fx_path, section="results")
            merge_by_game_id(self.rs.get("matches") or [], os.path.join(DATA, "results_recent.json"), section="matches")
            merge_by_game_id(self.up.get("matches") or [], os.path.join(DATA, "fixtures_upcoming.json"), section="matches")
            self.fx["updated_at"] = isoc(NOW)
            if isinstance(self.fx.get("matches"), list):
                self.fx["count"] = len(self.fx["matches"])
            if isinstance(self.fx.get("results"), list):
                self.fx["results_count"] = len(self.fx["results"])
            save("fixtures.json", self.fx)
            if "results" in self.changed:
                self.rs["updated_at"] = isoc(NOW)
                if isinstance(self.rs.get("matches"), list):
                    self.rs["count"] = len(self.rs["matches"])
                save("results_recent.json", self.rs)
            if "fixtures" in self.changed:
                self.up["updated_at"] = isoc(NOW)
                if isinstance(self.up.get("matches"), list):
                    self.up["count"] = len(self.up["matches"])
                save("fixtures_upcoming.json", self.up)
        if "standings" in self.changed:
            save("standings.json", self.stg)
        if "teams" in self.changed:
            save("teams_rich.json", self.tr)


def mk(sid, sid_id, comp, comp_ar, country, home, away, kick, status, hs=None, as_=None, venue=None, goals=None, hl=None, al=None):
    m = {"competition": comp, "competition_ar": comp_ar, "country_ar": country, "home": home, "away": away,
         "home_ar": None, "away_ar": None, "home_logo": hl, "away_logo": al, "kickoff": kick, "status": status,
         "home_score": hs, "away_score": as_, "venue": venue, "source_id": sid_id}
    if goals:
        m["goals"] = goals
    return m


def test_openligadb(M):
    sid = "openligadb"; o = {}
    base = "https://api.openligadb.de"
    st, b, _ = fetch(base + "/getavailableleagues", sid)
    lg = jl(b); o["leagues_http"] = st; o["leagues_count"] = len(lg) if isinstance(lg, list) else 0
    if isinstance(lg, list):
        SAMPLES.setdefault(sid, {})["leagues"] = lg[:3]
    stm, bm, _ = fetch(base + "/getmatchdata/bl1/2026", sid)
    stt, bt, _ = fetch(base + "/getbltable/bl1/2026", sid)
    o["matches_http"] = stm; o["table_http"] = stt
    ms = jl(bm) if stm == 200 else None
    tb = jl(bt) if stt == 200 else None
    n = gcount = 0; sc = {}
    for m in (ms or []):
        if not isinstance(m, dict):
            continue
        t1 = (m.get("team1") or {}).get("teamName"); t2 = (m.get("team2") or {}).get("teamName")
        dt = piso(m.get("matchDateTimeUTC") or m.get("matchDateTime"))
        if not (t1 and t2 and dt):
            continue
        res = m.get("matchResults") or []
        fin = [r for r in res if r.get("resultTypeID") == 2]
        use = fin[-1] if fin else (res[-1] if res else None)
        hs = use.get("pointsTeam1") if isinstance(use, dict) else None
        as_ = use.get("pointsTeam2") if isinstance(use, dict) else None
        finished = bool(m.get("matchIsFinished")) or bool(fin)
        goals = []; p1 = p2 = 0
        for g in (m.get("goals") or []):
            minute = int(g.get("matchMinute") or 0) if str(g.get("matchMinute") or 0).isdigit() else 0
            s1, s2 = g.get("scoreTeam1"), g.get("scoreTeam2")
            team = "home" if (s1 is not None and s1 > p1) else ("away" if (s2 is not None and s2 > p2) else "home")
            p1 = s1 if s1 is not None else p1; p2 = s2 if s2 is not None else p2
            gg = g.get("goalGetter")
            name = g.get("goalGetterName") or (gg.get("name") if isinstance(gg, dict) else None)
            if not name:
                continue
            goals.append({"minute": minute, "team": team, "player": name,
                          "penalty": bool(g.get("isPenalty")), "own_goal": bool(g.get("isOwnGoal"))})
            gcount += 1
            sc[(name, t1 if team == "home" else t2)] = sc.get((name, t1 if team == "home" else t2), 0) + 1
        sm = mk(sid, m.get("matchID"), "Bundesliga", "الدوري الألماني", "ألمانيا", t1, t2, isoc(dt),
                "finished" if finished else "scheduled", hs, as_,
                hl=(m.get("team1") or {}).get("teamIconUrl"), al=(m.get("team2") or {}).get("teamIconUrl"),
                goals=goals or None)
        n += 1
        if n <= 5:
            SAMPLES.setdefault(sid, {}).setdefault("matches", []).append(sm)
        M.match(sm, sid)
        for tname, logo in ((t1, (m.get("team1") or {}).get("teamIconUrl")), (t2, (m.get("team2") or {}).get("teamIconUrl"))):
            if logo:
                M.team(tname, {"crest": logo}, sid)
    o["matches_extracted"] = n; o["goals_extracted"] = gcount
    rows = []
    for r in (tb or []):
        if isinstance(r, dict):
            rows.append({"position": r.get("rank"), "team": r.get("teamName"), "played": r.get("matches"),
                         "wins": r.get("won"), "draws": r.get("draw"), "losses": r.get("lost"),
                         "goals_for": r.get("goals"), "goals_against": r.get("opponentGoals"),
                         "goal_diff": r.get("goalDiff"), "points": r.get("points"), "logo_url": r.get("teamIconUrl")})
    o["table_extracted"] = len(rows)
    if rows:
        M.standings(rows, sid, 25, "Bundesliga", "الدوري الألماني", snapshot="standings_openligadb.json")
        for r in rows:
            if r.get("logo_url"):
                M.team(r["team"], {"crest": r["logo_url"]}, sid)
    ranking = sorted([{"player": p, "team": t, "goals": g} for (p, t), g in sc.items()], key=lambda x: -x["goals"])
    for i, r in enumerate(ranking, 1):
        r["position"] = i; r["source"] = sid
    save("scorers_openligadb.json", {"updated_at": isoc(NOW), "source": sid, "competition": "Bundesliga",
         "competition_ar": "الدوري الألماني", "season": 2026, "count": len(ranking), "players": ranking[:100]})
    if ranking:
        o["scorers_extracted"] = len(ranking)
    o["result"] = "ok" if (stm == 200 and n) else ("empty" if stm == 200 else f"http_{stm}")
    REP.setdefault(sid, {}).update(o)


def wc26_standings_rows(data):
    rows = []
    tops = data if isinstance(data, list) else []
    if isinstance(data, dict):
        for k in ("leagues", "standings", "data", "children"):
            if isinstance(data.get(k), list):
                tops = data[k]; break
        if not tops:
            tops = [data]
    def ival(stats, *names):
        for n in names:
            if n in stats:
                try:
                    return int(float(str(stats[n])))
                except Exception:
                    return stats[n]
        return None
    for top in tops:
        if not isinstance(top, dict):
            continue
        children = top.get("children") if isinstance(top.get("children"), list) else [top]
        for ch in children:
            std = ch.get("standings") if isinstance(ch.get("standings"), dict) else {}
            entries = std.get("entries") or ch.get("entries") or []
            for e in entries:
                if not isinstance(e, dict):
                    continue
                team = e.get("team") if isinstance(e.get("team"), dict) else {}
                name = team.get("name") or team.get("displayName") or e.get("teamName")
                if not name:
                    continue
                stats = {}
                for s in (e.get("stats") or []):
                    if isinstance(s, dict) and s.get("name"):
                        stats[s["name"]] = s.get("displayValue")
                rows.append({"position": ival(stats, "rank"), "team": name,
                             "played": ival(stats, "gamesPlayed"), "wins": ival(stats, "wins"),
                             "draws": ival(stats, "ties"), "losses": ival(stats, "losses"),
                             "goals_for": ival(stats, "pointsFor"), "goals_against": ival(stats, "pointsAgainst"),
                             "goal_diff": ival(stats, "pointDifferential"), "points": ival(stats, "points"),
                             "logo_url": team.get("logo") or None})
    return rows


def test_worldcup26(M):
    sid = "worldcup26"; o = {}
    base = "https://worldcup26.ir"
    for label, path in (("leagues", "/get/soccer/leagues"), ("scoreboard", "/get/soccer/eng.1/scoreboard"),
                        ("standings", "/get/soccer/eng.1/standings")):
        st, b, _ = fetch(base + path, sid)
        o[label + "_http"] = st
        data = jl(b) if st == 200 else None
        if data is None:
            continue
        o[label + "_keys"] = list(data.keys())[:8] if isinstance(data, dict) else f"list[{len(data)}]"
        SAMPLES.setdefault(sid, {})[label] = data[:1] if isinstance(data, list) else {k: data[k] for k in list(data)[:3]}
        if label == "standings":
            rows = wc26_standings_rows(data)
            o["standings_extracted"] = len(rows)
            if len(rows) >= 5:
                M.standings(rows, sid, 7, "Premier League", "الدوري الإنجليزي", snapshot="standings_worldcup26.json")
                for r in rows:
                    if r.get("logo_url"):
                        M.team(r["team"], {"crest": r["logo_url"]}, sid)
        if label == "leagues" and isinstance(data, dict):
            lgs = data.get("leagues") or []
            o["leagues_count"] = len(lgs) if isinstance(lgs, list) else 0
            SAMPLES.setdefault(sid, {})["leagues"] = lgs[:2]
    parsed = any(k.endswith("_keys") for k in o)
    o["result"] = "ok" if parsed else ("http_200_non_json" if any(o.get(k) == 200 for k in o if k.endswith("_http")) else "failed")
    o["matches_extracted"] = 0
    REP.setdefault(sid, {}).update(o)


def parse_csv(text, sid, comp, comp_ar, country, M):
    rdr = csv.DictReader(io.StringIO(text))
    if not rdr.fieldnames:
        return 0, 0, None
    cols = {c.lower().strip(): c for c in rdr.fieldnames if c}
    def pick(*names):
        for n in names:
            for k, c in cols.items():
                if n == k or n in k:
                    return c
        return None
    ch = pick("hometeam", "home_team", "home team", "home")
    ca = pick("awayteam", "away_team", "away team", "away")
    cd = pick("date", "kickoff", "datetime")
    ct = pick("time", "kickoff_time")
    chs = pick("fthg", "ft_home", "homescore", "home_goals", "home score", "hg")
    cas = pick("ftag", "ft_away", "awayscore", "away_goals", "away score", "ag")
    cr = pick("round", "matchday", "week")
    if not (ch and ca and cd):
        return 0, 0, rdr.fieldnames[:12]
    rows = merged = 0
    for r in rdr:
        rows += 1
        home, away, raw = (r.get(ch) or "").strip(), (r.get(ca) or "").strip(), (r.get(cd) or "").strip()
        if not (home and away and raw):
            continue
        if ct and r.get(ct) and ":" not in raw:
            raw = raw + " " + (r.get(ct) or "").strip()
        dt = None
        for fmt in ("%Y-%m-%d %H:%M:%S", "%Y-%m-%d %H:%M", "%Y-%m-%dT%H:%M:%S", "%Y-%m-%d", "%d/%m/%Y %H:%M", "%d/%m/%Y"):
            try:
                dt = datetime.strptime(raw[:19], fmt).replace(tzinfo=timezone.utc); break
            except Exception:
                pass
        dt = dt or piso(raw)
        if not dt or dt < W0 or dt > W1:
            continue
        def ti(v):
            try:
                return int(str(v).strip())
            except Exception:
                return None
        hs, as_ = (ti(r.get(chs)) if chs else None), (ti(r.get(cas)) if cas else None)
        fin = hs is not None and as_ is not None and dt < NOW
        sm = mk(sid, None, comp, comp_ar, country, home, away, isoc(dt), "finished" if fin else "scheduled", hs, as_)
        if cr and r.get(cr):
            sm["round"] = r.get(cr)
        M.match(sm, sid); merged += 1
    return rows, merged, rdr.fieldnames[:12]


def test_open_matchday(M):
    sid = "open_matchday"; o = {}
    st, b, _ = fetch("https://api.github.com/repos/oladeeayo/open-matchday/contents/data", sid, github=True)
    o["contents_http"] = st
    items = jl(b) if st == 200 else None
    if not isinstance(items, list):
        o["result"] = f"http_{st}"; REP.setdefault(sid, {}).update(o); return
    o["league_folders"] = len(items)
    meta = {"ENG_1": ("Premier League", "الدوري الإنجليزي", "إنجلترا"), "ESP_1": ("LaLiga", "الدوري الإسباني", "إسبانيا"),
            "ITA_1": ("Serie A", "الدوري الإيطالي", "إيطاليا"), "GER_1": ("Bundesliga", "الدوري الألماني", "ألمانيا"),
            "FRA_1": ("Ligue 1", "الدوري الفرنسي", "فرنسا"), "EGY_1": ("Premier League", "الدوري المصري", "مصر"),
            "SAU_1": ("Saudi League", "الدوري السعودي", "السعودية"), "UCL_1": ("UEFA Champions League", "دوري أبطال أوروبا", "أوروبا"),
            "ENG_2": ("Championship", "دوري الدرجة الأولى الإنجليزي", "إنجلترا")}
    total = merged = dl = 0
    for it in items:
        if it.get("type") != "dir":
            continue
        folder = it.get("name", ""); code = "_".join(folder.split("_")[:2])
        if code not in meta:
            continue
        comp, comp_ar, country = meta[code]
        raw = f"https://raw.githubusercontent.com/oladeeayo/open-matchday/master/data/{folder}/results_2627.csv"
        stf, bf, _ = fetch(raw, sid, timeout=20, max_bytes=3_000_000)
        if stf != 200:
            raw = raw.replace("/master/", "/main/")
            stf, bf, _ = fetch(raw, sid, timeout=20, max_bytes=3_000_000)
        if stf == 200 and len(bf) > 20:
            dl += 1
            text = bf.decode("utf-8-sig", "replace")
            if dl <= 3:
                SAMPLES.setdefault(sid, {}).setdefault("csv", {})[folder] = text[:900]
            rows, mrg, hdr = parse_csv(text, sid, comp, comp_ar, country, M)
            total += rows; merged += mrg
            if hdr and dl <= 3:
                SAMPLES.setdefault(sid, {}).setdefault("headers", {})[folder] = hdr
        if dl >= 10:
            break
    o.update({"csv_downloaded": dl, "rows_extracted": total, "rows_window_merged": merged,
              "result": "ok" if dl else "empty"})
    REP.setdefault(sid, {}).update(o)


def test_openfootball(M):
    o = {}
    for sid, owner, repo in (("openfootball", "withqwerty", "open-football"), ("openfootball_json", "openfootball", "football.json")):
        st, b, _ = fetch(f"https://api.github.com/repos/{owner}/{repo}", sid, github=True)
        o[sid + "_repo_http"] = st
        if st != 200:
            o[sid + "_result"] = f"http_{st}"; continue
        d = jl(b) or {}; br = d.get("default_branch") or "master"
        o[sid + "_default_branch"] = br; o[sid + "_desc"] = d.get("description")
        stt, bt, _ = fetch(f"https://api.github.com/repos/{owner}/{repo}/git/trees/{br}?recursive=1", sid, github=True)
        tree = (jl(bt) or {}).get("tree", []) if stt == 200 else []
        paths = [t.get("path") for t in tree if t.get("type") == "blob"]
        o[sid + "_files"] = len(paths)
        SAMPLES.setdefault(sid, {})["sample_paths"] = paths[:20]
        rd = next((p for p in paths if p.lower().startswith("readme")), None)
        if rd:
            sr, brd, _ = fetch(f"https://raw.githubusercontent.com/{owner}/{repo}/{br}/{rd}", sid)
            o[sid + "_readme_http"] = sr
            if sr == 200:
                SAMPLES.setdefault(sid, {})["readme"] = brd.decode("utf-8", "replace")[:900]
        if repo == "football.json":
            mapping = {"en.1": ("Premier League", "الدوري الإنجليزي", "إنجلترا"),
                       "es.1": ("LaLiga", "الدوري الإسباني", "إسبانيا"),
                       "de.1": ("Bundesliga", "الدوري الألماني", "ألمانيا"),
                       "it.1": ("Serie A", "الدوري الإيطالي", "إيطاليا"),
                       "fr.1": ("Ligue 1", "الدوري الفرنسي", "فرنسا")}
            tested = 0; sm_count = 0
            for p in paths:
                m = re.match(r"^2026-27/([a-z]{2}\.1)\.json$", p)
                if not m or m.group(1) not in mapping:
                    continue
                sj, bj, _ = fetch(f"https://raw.githubusercontent.com/{owner}/{repo}/{br}/{p}", sid)
                tested += 1
                if sj == 200:
                    comp, comp_ar, country = mapping[m.group(1)]
                    data = jl(bj); gms = data.get("matches") if isinstance(data, dict) and isinstance(data.get("matches"), list) else []
                    for gm in gms:
                        if not isinstance(gm, dict):
                            continue
                        h = gm.get("team1") or gm.get("home")
                        a = gm.get("team2") or gm.get("away")
                        h = h if isinstance(h, str) else (h.get("name") if isinstance(h, dict) else None)
                        a = a if isinstance(a, str) else (a.get("name") if isinstance(a, dict) else None)
                        dt = piso(gm.get("date") or gm.get("utcDate"))
                        scd = gm.get("score") if isinstance(gm.get("score"), dict) else {}
                        ft = scd.get("ft") if isinstance(scd.get("ft"), list) else []
                        hs = ft[0] if len(ft) == 2 else None; as_ = ft[1] if len(ft) == 2 else None
                        if not (h and a and dt):
                            continue
                        sm_count += 1
                        fin = hs is not None and as_ is not None and dt < NOW
                        M.match(mk(sid, gm.get("num") or gm.get("id"), comp, comp_ar, country, h, a,
                                   isoc(dt), "finished" if fin else "scheduled", hs, as_), sid)
                if tested >= 5:
                    break
            o[sid + "_files_tested"] = tested; o[sid + "_sample_matches"] = sm_count
        o[sid + "_result"] = "ok"
    REP.setdefault("openfootball", {}).update({k: v for k, v in o.items() if k.startswith("openfootball_")})
    REP["openfootball"]["result"] = o.get("openfootball_result", "ok")
    REP.setdefault("openfootball_json", {}).update({k: v for k, v in o.items() if k.startswith("openfootball_json_")})
    REP["openfootball_json"]["result"] = o.get("openfootball_json_result", "ok")


def test_football_csv(M):
    sid = "football_csv"; o = {}
    st, b, _ = fetch("https://footballcsv.github.io/", sid)
    o["index_http"] = st
    html = b.decode("utf-8", "replace")
    SAMPLES.setdefault(sid, {})["index_head"] = html[:600]
    leagues = [("england", "eng.1.csv", "Premier League", "الدوري الإنجليزي", "إنجلترا"),
               ("espana", "esp.1.csv", "LaLiga", "الدوري الإسباني", "إسبانيا"),
               ("italy", "ita.1.csv", "Serie A", "الدوري الإيطالي", "إيطاليا"),
               ("germany", "deu.1.csv", "Bundesliga", "الدوري الألماني", "ألمانيا"),
               ("france", "fra.1.csv", "Ligue 1", "الدوري الفرنسي", "فرنسا")]
    ok = rows_t = merged_t = 0; o["http"] = {}
    tested = 0
    for repo, fname, comp, comp_ar, country in leagues:
        sti, bi, _ = fetch(f"https://api.github.com/repos/footballcsv/{repo}", sid, github=True)
        if sti != 200:
            o["http"][repo] = sti; continue
        br = (jl(bi) or {}).get("default_branch") or "master"
        stt, bt, _ = fetch(f"https://api.github.com/repos/footballcsv/{repo}/git/trees/{br}?recursive=1", sid, github=True)
        paths = [t.get("path") for t in ((jl(bt) or {}).get("tree", []) if stt == 200 else []) if t.get("type") == "blob"]
        cands = sorted([p for p in paths if p.endswith(fname)], reverse=True)
        if not cands:
            o["http"][repo] = "no_csv"; continue
        p = cands[0]
        sf, bf, _ = fetch(f"https://raw.githubusercontent.com/footballcsv/{repo}/{br}/{p}", sid)
        o["http"][repo] = sf
        if sf == 200 and len(bf) > 50:
            ok += 1; text = bf.decode("utf-8-sig", "replace")
            if ok <= 2:
                SAMPLES.setdefault(sid, {}).setdefault("csv", {})[p] = text[:600]
            rows, mrg, hdr = parse_csv(text, sid, comp, comp_ar, country, M)
            if rows == 0:
                rdr = list(csv.reader(io.StringIO(text)))
                rows = max(0, len(rdr) - 1)
                SAMPLES.setdefault(sid, {}).setdefault("headers", {})[p] = rdr[0][:12] if rdr else []
            rows_t += rows; merged_t += mrg
        tested += 1
        if tested >= 5:
            break
    o.update({"files_ok": ok, "rows_extracted": rows_t, "rows_window_merged": merged_t,
              "result": "ok" if ok else ("index_only" if st == 200 else f"http_{st}")})
    REP.setdefault(sid, {}).update(o)


def test_datahub(M):
    sid = "datahub_football"; o = {}
    st, b, _ = fetch("https://api.github.com/repos/datasets/football-datasets", sid, github=True)
    o["repo_http"] = st
    if st != 200:
        o["result"] = f"http_{st}"; REP.setdefault(sid, {}).update(o); return
    d = jl(b) or {}; br = d.get("default_branch") or "main"
    stt, bt, _ = fetch(f"https://api.github.com/repos/datasets/football-datasets/git/trees/{br}?recursive=1", sid, github=True)
    paths = [t.get("path") for t in ((jl(bt) or {}).get("tree", []) if stt == 200 else []) if t.get("type") == "blob"]
    o["tree_http"] = stt; o["files_count"] = len(paths); o["sample_files"] = paths[:12]
    rows_t = 0; tested = 0
    for p in paths[:40]:
        if not (p.endswith(".csv") or p.endswith(".json")):
            continue
        u = f"https://raw.githubusercontent.com/datasets/football-datasets/{br}/{p}"
        sf, bf, _ = fetch(u, sid, max_bytes=2_000_000); tested += 1
        if sf == 200 and p.endswith(".csv"):
            rows_t += max(0, sum(1 for _ in csv.reader(io.StringIO(bf.decode("utf-8-sig", "replace")))) - 1)
        if tested >= 3:
            break
    o.update({"resources_tested": tested, "rows_extracted": rows_t, "result": "ok" if paths else "empty"})
    REP.setdefault(sid, {}).update(o)


def test_statsbomb(M):
    sid = "statsbomb_open_data"; o = {}
    st, b, _ = fetch("https://raw.githubusercontent.com/hudl/open-data/master/data/competitions.json", sid)
    o["competitions_http"] = st
    if st == 200:
        d = jl(b)
        if isinstance(d, list) and d:
            o["competitions_count"] = len(d); SAMPLES.setdefault(sid, {})["competitions"] = d[:2]
            c = d[0]; u = f"https://raw.githubusercontent.com/hudl/open-data/master/data/matches/{c.get('competition_id')}/{c.get('season_id')}.json"
            s2, b2, _ = fetch(u, sid); o["matches_http"] = s2
            ms = jl(b2) if s2 == 200 else None
            o["matches_extracted"] = len(ms) if isinstance(ms, list) else 0
            o["result"] = "ok"
        else:
            o["result"] = "empty"
    else:
        o["result"] = f"http_{st}"
    REP.setdefault(sid, {}).update(o)


def test_repo_readme(owner, repo, sid):
    o = {}
    st, b, _ = fetch(f"https://api.github.com/repos/{owner}/{repo}", sid, github=True)
    o["repo_http"] = st
    if st == 200:
        d = jl(b) or {}; br = d.get("default_branch") or "master"
        o.update({"default_branch": br, "description": d.get("description"), "stars": d.get("stargazers_count")})
        s2, b2, _ = fetch(f"https://raw.githubusercontent.com/{owner}/{repo}/{br}/README.md", sid)
        o["readme_http"] = s2
        if s2 == 200:
            txt = b2.decode("utf-8", "replace")
            SAMPLES.setdefault(sid, {})["readme"] = txt[:900]
            o["endpoints_found"] = re.findall(r'https?://[^\s)"\']+', txt)[:12]
        o["result"] = "ok"
    else:
        o["result"] = f"http_{st}"
    REP.setdefault(sid, {}).update(o)


def test_schochastics():
    sid = "schochastics_mega"; o = {}
    st, b, _ = fetch("https://api.github.com/search/repositories?q=schochastics+football", sid, github=True)
    o["search_http"] = st
    if st == 200:
        items = (jl(b) or {}).get("items") or []
        o["repos_found"] = len(items)
        if items:
            it = items[0]; owner, repo = it["full_name"].split("/", 1)
            o.update({"repo": it.get("full_name"), "description": it.get("description")})
            br = it.get("default_branch") or "main"
            s2, b2, _ = fetch(f"https://api.github.com/repos/{owner}/{repo}/git/trees/{br}?recursive=1", sid, github=True)
            paths = [t.get("path") for t in ((jl(b2) or {}).get("tree", []) if s2 == 200 else []) if t.get("type") == "blob"]
            o["files_count"] = len(paths); o["sample_files"] = paths[:10]
            o["result"] = "ok" if paths else "empty"
        else:
            o["result"] = "not_found"
    else:
        o["result"] = f"http_{st}"
    REP.setdefault(sid, {}).update(o)


def test_topic():
    sid = "football_data_topic"; o = {}
    st, b, _ = fetch("https://api.github.com/search/repositories?q=topic:football-data&per_page=5", sid, github=True)
    o["search_http"] = st
    if st == 200:
        d = jl(b) or {}; o["total_count"] = d.get("total_count")
        o["sample"] = [it.get("full_name") for it in (d.get("items") or [])]
        o["result"] = "ok"
    else:
        o["result"] = f"http_{st}"
    REP.setdefault(sid, {}).update(o)


def test_examples():
    sid = "football_api_examples"; o = {}
    st, b, _ = fetch("https://api.github.com/search/repositories?q=football-api-examples", sid, github=True)
    o["search_http"] = st
    if st == 200:
        items = (jl(b) or {}).get("items") or []
        o["repos_found"] = len(items)
        if items:
            o["top_repo"] = items[0].get("full_name")
        o["result"] = "ok" if items else "empty"
    else:
        o["result"] = f"http_{st}"
    REP.setdefault(sid, {}).update(o)


def main():
    M = Merger()
    M.cleanup()
    for fn, name in ((test_openligadb, "openligadb"), (test_worldcup26, "worldcup26"), (test_open_matchday, "open_matchday"),
                     (test_football_csv, "football_csv"), (test_datahub, "datahub_football"),
                     (test_statsbomb, "statsbomb_open_data"), (test_schochastics, "schochastics_mega"),
                     (test_topic, "football_data_topic"), (test_examples, "football_api_examples")):
        try:
            if name in ("schochastics_mega", "football_data_topic", "football_api_examples"):
                fn()
            else:
                fn(M)
        except Exception as e:  # noqa: BLE001
            REP.setdefault(name, {})["error"] = str(e)[:300]; REP[name]["result"] = "error"
    try:
        test_openfootball(M)
    except Exception as e:  # noqa: BLE001
        REP.setdefault("openfootball_json", {})["error"] = str(e)[:300]; REP["openfootball_json"]["result"] = "error"
    for args in (("Open-Football-Project", "open-football-api", "open_football_project"),
                 ("withqwerty", "open-football", "open_football_map")):
        try:
            test_repo_readme(*args)
        except Exception as e:  # noqa: BLE001
            REP.setdefault(args[2], {})["error"] = str(e)[:200]; REP[args[2]]["result"] = "error"

    M.flush()

    srcs = []
    for cid, name, f, typ, run, url, why in CAT:
        r = REP.get(cid, {}); st = M.stats.get(cid, {})
        e = {"id": cid, "name": name, "list_file": f, "type": typ, "runnable": bool(run), "url": url,
             "status": r.get("result") if run else ("excluded_" + typ),
             "http": {k: v for k, v in r.items() if k.endswith("_http")},
             "extracted": {k: v for k, v in r.items() if k in ("matches_extracted", "table_extracted", "rows_extracted",
                 "standings_extracted", "scorers_extracted", "goals_extracted", "csv_downloaded", "league_folders",
                 "files_count", "competitions_count", "repos_found", "resources_count", "files_ok", "rows_window_merged")},
             "merged": {k: v for k, v in st.items() if v},
             "added_fields": FIELDS.get(cid, 0),
             "notes": r.get("error") or why}
        srcs.append(e)
    report = {"generated_at": isoc(NOW), "window": {"from": isoc(W0), "to": isoc(W1)}, "sources": srcs,
              "totals": {"sources_total": len(srcs), "open_tested": sum(1 for e in srcs if e["runnable"]),
                         "open_ok": sum(1 for e in srcs if e["runnable"] and e["status"] == "ok"),
                         "excluded_enterprise_paid_or_key": sum(1 for e in srcs if not e["runnable"]),
                         "added_fields_total": sum(e["added_fields"] for e in srcs),
                         "fixtures_count_now": len(M.fx.get("matches") or []),
                         "fixtures_results_count_now": len(M.fx.get("results") or []),
                         "results_recent_count_now": len(M.rs.get("matches") or []),
                         "fixtures_upcoming_count_now": len(M.up.get("matches") or []),
                         "standings_rows_total": sum(len(c.get("rows") or []) for c in M.stg if isinstance(c, dict))},
              "cleanup_first_run": CLEAN, "fields_added_by_source": FIELDS, "merge_stats": M.stats}
    save("open_datasets_report.json", report)
    save("open_datasets_catalog.json", {"generated_at": isoc(NOW), "sources": srcs})
    save("open_datasets_extracted.json", {"generated_at": isoc(NOW), "samples": SAMPLES})
    print(json.dumps(report["totals"], ensure_ascii=False, indent=1))
    print("cleanup:", CLEAN)
    for e in srcs:
        print(f"- {e['id']}: {e['type']} / {e['status']} / +{e['added_fields']} / {e['extracted']}")


if __name__ == "__main__":
    main()
