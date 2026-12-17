#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""300 مشروع GitHub كمصادر بيانات لكرة القدم: كتالوج + اختبار + دمج.

المخرجات (كلها في docs/data):
  football_sources.json            — الكتالوج الكامل للـ300: repo · url · description · type ·
                                     has_public_api · needs_key · github meta · test (status/http/reason/extracted)
  football_sources_extracted.json  — الصفوف المستخرجة من كل مصدر نجح (نوع + عيّنة + مباريات مطبّعة)
  football_sources_report.json     — ملخص الاختبار + جدول مصدر → نتيجة → حقول + أرقام قبل/بعد

قواعد صاحب المشروع:
  - مفيش «محظور»: بنجرب هيدرز متصفح كاملة ثم raw.githubusercontent ثم بدائل/API بديل، ونسجّل كل محاولة.
  - ممنوع اختراع: الحقل اللي مش من مصدر مش موجود. كل صف مدموج عليه source = github:owner/repo.
  - dedupe على (دقيقة الانطلاق UTC + الفريقين) عشان مفيش تكرار.
  - أي مصدر في القائمة المولّدة football-open-tools/soccer-repo-NNN بيتسجل synthetic=true.
  - scripts/ و docs/data/ بس — ممنوع لمس app/.
"""

from __future__ import annotations

import argparse
import base64
import csv
import io
import json
import lzma
import os
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATA = os.path.join(ROOT, "docs", "data")
CAT_PATH = os.path.join(DATA, "football_sources.json")
EXT_PATH = os.path.join(DATA, "football_sources_extracted.json")
REP_PATH = os.path.join(DATA, "football_sources_report.json")
NOW = datetime.now(timezone.utc)

REPOS_Z = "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"

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")

TOKEN = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
API_DEAD = False


def decode_repos():
    raw = lzma.decompress(base64.b64decode(REPOS_Z))
    doc = json.loads(raw.decode("utf-8"))
    cats, descs = doc["cats"], doc["descs"]
    out = []
    for n, repo, di, ci in doc["items"]:
        out.append({
            "n": n, "repo": repo, "url": "https://github.com/" + repo,
            "description": descs[di], "category": cats[ci],
        })
    return out


def sleep(a=0.35, b=0.9):
    time.sleep(random.uniform(a, b))


def http(url, data=None, headers=None, timeout=15):
    """GET/POST بسيط → (status, headers_dict, bytes). 0 = فشل شبكة."""
    h = {"User-Agent": UA, "Accept-Language": "ar,en-US;q=0.9,en;q=0.8"}
    if headers:
        h.update(headers)
    req = urllib.request.Request(url, data=data, headers=h, method="POST" if data else "GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, {k.lower(): v for k, v in r.headers.items()}, r.read(6_000_000)
    except urllib.error.HTTPError as e:
        try:
            body = e.read(400_000)
        except Exception:
            body = b""
        return e.code, {k.lower(): v for k, v in (e.headers or {}).items()}, body
    except Exception as e:  # noqa: BLE001
        return 0, {}, str(e).encode("utf-8", "ignore")


def browser_headers(url, alt=False):
    p = urllib.parse.urlparse(url)
    origin = f"{p.scheme}://{p.netloc}"
    h = {
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.9,*/*;q=0.8",
        "Referer": origin + "/",
        "Upgrade-Insecure-Requests": "1",
        "Sec-Fetch-Dest": "document",
        "Sec-Fetch-Mode": "navigate",
        "Sec-Fetch-Site": "none",
        "Sec-Fetch-User": "?1",
        "Cache-Control": "no-cache",
        "Pragma": "no-cache",
    }
    if alt:
        h["Accept-Language"] = "en-US,en;q=0.9"
        h["Sec-Fetch-Site"] = "cross-site"
        h["DNT"] = "1"
    return h


def gh_api(path, timeout=15):
    global API_DEAD
    if API_DEAD:
        return 0, {}, b""
    h = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
    if TOKEN:
        h["Authorization"] = "Bearer " + TOKEN
    st, hd, body = http("https://api.github.com/" + path, headers=h, timeout=timeout)
    rem = hd.get("x-ratelimit-remaining")
    if st in (403, 429) and rem in ("0", 0):
        API_DEAD = True
    return st, hd, body


def gql_meta(repos):
    """GraphQL بدفعات 20 → dict(repo.lower → meta). لو فشل بيرجّع اللي جمعه."""
    out = {}
    if not TOKEN:
        return out
    for i in range(0, len(repos), 20):
        chunk = repos[i:i + 20]
        parts = []
        for j, r in enumerate(chunk):
            o, n = r.split("/", 1)
            o = o.replace('"', "")
            n = n.replace('"', "")
            parts.append(
                'r%d: repository(owner:"%s", name:"%s") { nameWithOwner description homepageUrl '
                'stargazerCount forkCount pushedAt isArchived primaryLanguage { name } '
                'defaultBranchRef { name } repositoryTopics(first:10) { nodes { topic { name } } } }'
                % (j, o, n))
        q = "query { " + " ".join(parts) + " }"
        payload = json.dumps({"query": q}).encode()
        h = {"Accept": "application/json", "Content-Type": "application/json"}
        if TOKEN:
            h["Authorization"] = "Bearer " + TOKEN
        st, _, body = http("https://api.github.com/graphql", data=payload, headers=h, timeout=25)
        if st != 200:
            continue
        try:
            data = json.loads(body.decode("utf-8", "ignore")).get("data") or {}
        except Exception:
            continue
        for j, r in enumerate(chunk):
            node = data.get("r%d" % j)
            if not node:
                continue
            topics = [((t or {}).get("topic") or {}).get("name") for t in
                      ((node.get("repositoryTopics") or {}).get("nodes") or [])]
            out[r.lower()] = {
                "exists": True,
                "full_name": node.get("nameWithOwner"),
                "description_en": node.get("description"),
                "homepage": node.get("homepageUrl") or "",
                "stars": node.get("stargazerCount"),
                "forks": node.get("forkCount"),
                "pushed_at": node.get("pushedAt"),
                "archived": bool(node.get("isArchived")),
                "language": (node.get("primaryLanguage") or {}).get("name"),
                "branch": (node.get("defaultBranchRef") or {}).get("name") or "main",
                "topics": [t for t in topics if t],
            }
        sleep(0.2, 0.4)
    return out


def rest_meta(repo):
    st, _, body = gh_api("repos/" + repo)
    if st == 404:
        return {"exists": False}
    if st != 200:
        return {"exists": None, "api_status": st}
    try:
        d = json.loads(body)
    except Exception:
        return {"exists": None, "api_status": st}
    return {
        "exists": True,
        "full_name": d.get("full_name"),
        "description_en": d.get("description"),
        "homepage": d.get("homepage") or "",
        "stars": d.get("stargazers_count"),
        "forks": d.get("forks_count"),
        "pushed_at": d.get("pushed_at"),
        "archived": bool(d.get("archived")),
        "language": d.get("language"),
        "branch": d.get("default_branch") or "main",
        "topics": d.get("topics") or [],
    }


def fetch_readme(repo, branch):
    for name in ("README.md", "readme.md", "README.rst", "README.txt", "Readme.md", "docs/README.md"):
        st, _, body = http("https://raw.githubusercontent.com/%s/%s/%s" % (repo, branch, name),
                           headers={"Accept": "text/plain,*/*"}, timeout=12)
        if st == 200 and body:
            return body.decode("utf-8", "ignore")[:500_000], name
        sleep(0.05, 0.15)
    return "", ""


def fetch_tree(repo, branch):
    st, _, body = gh_api("repos/%s/git/trees/%s?recursive=1" % (repo, urllib.parse.quote(branch)))
    if st != 200:
        return []
    try:
        d = json.loads(body)
    except Exception:
        return []
    if d.get("truncated"):
        pass
    return d.get("tree") or []


DATA_EXT = (".json", ".csv", ".geojson", ".sqlite", ".db", ".sql")
BAD_PATH = ("node_modules/", "/.github/", "package-lock", "package.json", "tsconfig",
            "composer.json", "yarn.lock", "pnpm-lock", ".min.", "test/", "tests/", "fixtures/",
            "__tests__", "spec/")
KW_SCORE = (("fixture", 12), ("matches", 11), ("match", 9), ("result", 10), ("score", 8),
            ("standing", 8), ("table", 7), ("team", 6), ("player", 6), ("scorer", 7),
            ("league", 6), ("worldcup", 6), ("world_cup", 6), ("euro", 4), ("season", 5),
            ("data", 4), ("sample", 4), ("example", 4), ("database", 5), ("football", 3),
            ("soccer", 3), ("goal", 4), ("lineup", 6), ("squad", 5))


def data_candidates(tree):
    cands = []
    for e in tree:
        if e.get("type") != "blob":
            continue
        p = (e.get("path") or "").lower()
        size = e.get("size") or 0
        if not p.endswith(DATA_EXT):
            continue
        if size < 400 or size > 3_000_000:
            continue
        if any(b in p for b in BAD_PATH):
            continue
        sc = sum(w for k, w in KW_SCORE if k in p)
        if sc <= 0:
            continue
        cands.append((sc, -size, e["path"], size))
    cands.sort(reverse=True)
    seen, out = set(), []
    for sc, _, path, size in cands:
        if path in seen:
            continue
        seen.add(path)
        out.append({"path": path, "size": size, "score": sc})
        if len(out) >= 4:
            break
    return out


URL_RE = re.compile(r"https?://[^\s\)\]\>\"'<`]+")
BAD_URL = ("github.com", "githubusercontent.com", "shields.io", "badge", "travis-ci",
           "codecov", "coveralls", "opencollective", "doi.org", "zenodo", "sponsor",
           "twitter.com", "x.com", "discord", "stackoverflow", "wikipedia", "youtube.com",
           "npmjs.com", "pypi.org", "crates.io", "bintray", "gitter", "readthedocs",
           ".svg", ".png", ".jpg", ".gif", ".css", ".js", "paypal", "ko-fi", "buymeacoffee")
URL_BOOST = ("api", "json", "csv", "data", "fixture", "match", "result", "score", "standings",
             "football", "soccer", "league", "live")


def extract_urls(text):
    seen, urls = set(), []
    for m in URL_RE.findall(text or ""):
        u = m.rstrip(".,;:)")
        low = u.lower()
        if u in seen or any(b in low for b in BAD_URL):
            continue
        seen.add(u)
        sc = sum(3 if k in low else 0 for k in URL_BOOST)
        if "api" in low:
            sc += 4
        urls.append((sc, u))
    urls.sort(reverse=True)
    return [u for _, u in urls]


def classify_type(desc, readme, cat, has_data, meta):
    d = (desc or "") + " " + (meta.get("description_en") or "") + " " + " ".join(meta.get("topics") or [])
    r = (readme or "")[:40000].lower()
    t = (d + " " + r)
    c = cat or ""
    if c.startswith("3.") or has_data:
        return "dataset"
    if c.startswith("7."):
        return "api"
    if "scrap" in t or "crawler" in t or "سحب" in t or "scraper" in t or c.startswith("2."):
        return "scraper"
    if "api" in (d.lower() + " " + " ".join(meta.get("topics") or [])) or c.startswith("4."):
        return "api"
    if "dataset" in t or "open data" in t or "بيانات" in (desc or ""):
        return "dataset"
    return "library"


def needs_key_hint(readme, desc):
    t = ((readme or "")[:60000] + " " + (desc or "")).lower()
    if re.search(r"(no|without|بدون|من غير)\s*(api\s*)?key", t) or "no api key" in t or "free without key" in t:
        return False
    if re.search(r"(api[_ ]?key|api[_ ]?token|x-rapidapi-key|access[_ ]?token|apikey|requires? (an? )?(api )?key|مفتاح|اشتراك|subscription)", t):
        return True
    return False


def record_container(obj):
    if isinstance(obj, list):
        return obj
    if isinstance(obj, dict):
        best = []
        for v in obj.values():
            if isinstance(v, list) and len(v) > len(best) and v and isinstance(v[0], dict):
                best = v
        if best:
            return best
        dd = [v for v in obj.values() if isinstance(v, dict)]
        for v in dd:
            sub = record_container(v)
            if len(sub) > len(best):
                best = sub
        if best:
            return best
    return []


def _name(v):
    if isinstance(v, dict):
        for k in ("name", "title", "team", "team_name", "short_name", "full_name"):
            if v.get(k):
                return _name(v[k])
        return None
    if isinstance(v, str):
        return v.strip() or None
    return None


def _date(v):
    if v is None:
        return None
    if isinstance(v, (int, float)):
        try:
            sec = v / 1000.0 if v > 1e11 else float(v)
            return datetime.fromtimestamp(sec, tz=timezone.utc)
        except Exception:
            return None
    s = str(v).strip()
    if not s:
        return None
    if s.isdigit():
        return _date(int(s))
    s2 = s.replace("Z", "+00:00")
    try:
        dt = datetime.fromisoformat(s2)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(timezone.utc)
    except Exception:
        pass
    for f in ("%Y-%m-%d", "%d/%m/%Y", "%Y/%m/%d", "%d.%m.%Y", "%d-%m-%Y", "%Y-%m-%d %H:%M:%S"):
        try:
            return datetime.strptime(s[:19], f).replace(tzinfo=timezone.utc)
        except Exception:
            continue
    return None


def _get(row, *keys):
    for k in keys:
        if isinstance(row, dict) and k in row and row[k] not in (None, ""):
            return row[k]
    return None


def norm_match(row):
    if not isinstance(row, dict):
        return None
    home = _name(_get(row, "home", "homeTeam", "home_team", "team1", "home_name", "localteam", "homeTeamName", "homeName"))
    away = _name(_get(row, "away", "awayTeam", "away_team", "team2", "away_name", "visitorteam", "awayTeamName", "awayName"))
    dt = _date(_get(row, "kickoff", "date", "utcDate", "datetime", "start_time", "startTime", "utc_date", "time", "date_utc"))
    if not home or not away or not dt:
        return None
    hs = as_ = None
    sc = row.get("score")
    if isinstance(sc, dict):
        inner = sc.get("fullTime") or sc.get("ft") or sc.get("full_time") or sc.get("regularTime") or sc
        if isinstance(inner, dict):
            hs = _get(inner, "home", "homeTeam", "home_score", "localteam")
            as_ = _get(inner, "away", "awayTeam", "away_score", "visitorteam")
        elif isinstance(inner, list) and len(inner) >= 2:
            hs, as_ = inner[0], inner[1]
    if hs is None:
        hs = _get(row, "home_score", "homeScore", "score_home", "goals_home", "homeGoals", "home_goals", "score1")
    if as_ is None:
        as_ = _get(row, "away_score", "awayScore", "score_away", "goals_away", "awayGoals", "away_goals", "score2")
    if isinstance(sc, str) and "-" in sc and hs is None:
        parts = sc.split("-")
        if len(parts) == 2 and parts[0].strip().isdigit() and parts[1].strip().isdigit():
            hs, as_ = int(parts[0]), int(parts[1])
    if isinstance(hs, str) and hs.strip().isdigit():
        hs = int(hs)
    if isinstance(as_, str) and as_.strip().isdigit():
        as_ = int(as_)
    if isinstance(hs, bool) or (hs is not None and not isinstance(hs, int)):
        try:
            hs = int(hs)
        except Exception:
            hs = None
    if isinstance(as_, bool) or (as_ is not None and not isinstance(as_, int)):
        try:
            as_ = int(as_)
        except Exception:
            as_ = None
    comp = _get(row, "competition", "league", "tournament", "competition_name", "league_name", "stage")
    comp = _name(comp) if comp is not None else None
    st = _get(row, "status", "state")
    st = str(st).lower() if st is not None else ""
    minute = _get(row, "minute", "elapsed", "time_elapsed")
    live_words = ("live", "inplay", "in_play", "1h", "2h", "ht", "halftime", "playing", "in_progress")
    if any(w == st for w in live_words) or (minute not in (None, "", 0) and not st.startswith("fin")):
        status = "live"
    elif any(w in st for w in ("finish", "ended", "ft", "full", "complete")) or (hs is not None and as_ is not None and dt < NOW - timedelta(hours=3)):
        status = "finished"
    elif "postpon" in st or "cancel" in st or "susp" in st:
        status = "postponed"
    else:
        status = "scheduled"
    out = {
        "home": home, "away": away,
        "kickoff": dt.replace(microsecond=0).isoformat().replace("+00:00", "Z"),
        "status": status,
    }
    if hs is not None:
        out["home_score"] = hs
    if as_ is not None:
        out["away_score"] = as_
    if comp:
        out["competition"] = comp
    return out


def parse_payload(body, hint=""):
    """يرجع dict: {kind, records, fields, sample, matches}."""
    text = body.decode("utf-8", "ignore")
    head = text.lstrip()[:1]
    obj = None
    if head in ("{", "["):
        try:
            obj = json.loads(text)
        except Exception:
            obj = None
    if obj is None and (hint.endswith(".csv") or "," in text[:1000]):
        try:
            rows = list(csv.DictReader(io.StringIO(text)))
            if rows:
                obj = rows
        except Exception:
            obj = None
    if obj is None:
        return None
    rows = record_container(obj)
    records = len(rows)
    if records == 0 and isinstance(obj, dict):
        records = len(obj)
        fields = len(obj)
        return {"kind": "object", "records": records, "fields": fields, "sample": [], "matches": []}
    if records == 0:
        return None
    fields = 0
    for r in rows[:25]:
        if isinstance(r, dict):
            fields = max(fields, len(r))
    matches = []
    for r in rows[:3000]:
        m = norm_match(r)
        if m:
            matches.append(m)
    lower_keys = set()
    for r in rows[:10]:
        if isinstance(r, dict):
            for k in r.keys():
                if isinstance(k, str):
                    lower_keys.add(k.lower())
    if any(k in lower_keys for k in ("points", "position", "rank", "pts", "played")) and any(k in lower_keys for k in ("team", "team_name", "teamname")):
        kind = "standings"
    elif any(k in lower_keys for k in ("player", "player_name", "playername")) and any(k in lower_keys for k in ("goals", "goal", "scorer")):
        kind = "scorers"
    elif matches:
        kind = "matches"
    elif any(k in lower_keys for k in ("formation", "lineup", "starters", "lineups")):
        kind = "lineups"
    elif any(k in lower_keys for k in ("team", "team_name", "club", "crest", "logo")):
        kind = "teams"
    elif any(k in lower_keys for k in ("player", "player_name", "nationality")):
        kind = "players"
    else:
        kind = "records"
    sample = []
    for r in rows[:3]:
        try:
            json.dumps(r, ensure_ascii=False)
            sample.append(r)
        except Exception:
            sample.append(str(r)[:300])
    return {"kind": kind, "records": records, "fields": fields, "sample": sample,
            "matches": matches[:1500]}


def to_raw_github(u):
    m = re.match(r"https?://github\.com/([^/]+/[^/]+)/(?:blob|tree)/[^/]+/(.+)", u)
    if m:
        return "https://raw.githubusercontent.com/%s/%s" % (m.group(1), m.group(2)), True
    m = re.match(r"https?://github\.com/([^/]+/[^/]+)/?$", u)
    if m:
        return "https://raw.githubusercontent.com/%s/HEAD/README.md" % m.group(1), True
    return u, False


def test_url(url, repo_url, tries):
    """جرّب URL بهيدرز متصفح كاملة ثم هيدرز بديلة. يرجع (st, body, hd)."""
    rawed, converted = to_raw_github(url)
    u = rawed if converted else url
    body, hd = b"", {}
    st = 0
    for attempt, alt in enumerate((False, True)):
        if alt:
            sleep(0.8, 1.8)
        st, hd, body = http(u, headers=browser_headers(u, alt=alt), timeout=15)
        tries.append({"url": u, "attempt": "browser" if not alt else "browser_alt",
                      "http": st, "bytes": len(body)})
        if st == 200:
            return st, body, hd
        if st in (401,):
            return st, body, hd
        if st in (403, 406, 429, 503, 0):
            continue
        break
    return st, body, hd


def test_source(entry, meta, readme, tree, tries):
    repo = entry["repo"]
    branch = meta.get("branch") or "main"
    status = "no_endpoint"
    reason = ""
    http_code = None
    used = None
    has_data = False
    cands = data_candidates(tree) if tree else []
    if cands:
        has_data = True
        for c in cands[:2]:
            u = "https://raw.githubusercontent.com/%s/%s/%s" % (repo, branch, urllib.parse.quote(c["path"]))
            st, body, hd = test_url(u, entry["url"], tries)
            http_code, used = st, u
            if st == 200:
                parsed = parse_payload(body, c["path"])
                if parsed and parsed["records"] > 0:
                    return {"status": "ok", "http_status": 200, "url": u,
                            "reason": "raw.githubusercontent data file", "extracted": dict(parsed, file=c["path"])}, has_data
                reason = "file parsed but 0 records"
            else:
                reason = "http %s on %s" % (st, c["path"])
            sleep(0.2, 0.5)
    urls = extract_urls(readme)[:2]
    home = (meta.get("homepage") or "").strip()
    if home and home not in urls and not any(b in home.lower() for b in BAD_URL):
        urls.insert(0, home)
    for u in urls[:3]:
        st, body, hd = test_url(u, entry["url"], tries)
        http_code, used = st, u
        if st == 200:
            ct = (hd.get("content-type") or "").lower()
            parsed = parse_payload(body, u)
            if parsed and parsed["records"] > 0:
                return {"status": "ok", "http_status": 200, "url": u,
                        "reason": "endpoint returned %s rows" % parsed["records"], "extracted": parsed}, has_data
            if "html" in ct or body.lstrip().startswith(b"<"):
                txt = body.decode("utf-8", "ignore").lower()
                hint = "key" in txt and ("api key" in txt or "api_key" in txt)
                return {"status": "ok_page", "http_status": 200, "url": u,
                        "reason": "HTML page only" + (" (mentions api key)" if hint else ""),
                        "extracted": {"kind": "html", "records": 0, "fields": 0, "sample": []}}, has_data
            return {"status": "ok_text", "http_status": 200, "url": u,
                    "reason": "non-JSON response (%d bytes)" % len(body),
                    "extracted": {"kind": "text", "records": 0, "fields": 0, "sample": []}}, has_data
        if st == 401:
            return {"status": "needs_key", "http_status": 401, "url": u,
                    "reason": "401 unauthorized", "extracted": None}, has_data
        if st == 404:
            reason = "404 not found"
        elif st in (403, 406, 429, 503):
            reason = "blocked http %s after 2 header profiles" % st
        elif st == 0:
            reason = "network error"
        else:
            reason = "http %s" % st
        if urls:
            sleep(0.4, 1.0)
    if not urls and not cands:
        reason = "no data file and no public endpoint in repo/readme"
    status_final = "blocked" if (reason.startswith("blocked") or reason.startswith("http 403") or reason.startswith("http 429")) else status
    if reason.startswith("404"):
        status_final = "not_found_url"
    return {"status": status_final, "http_status": http_code, "url": used, "reason": reason,
            "extracted": None}, has_data


def load_json(path, default=None):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def dump_json(path, obj, compact=True):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        if compact:
            json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))
        else:
            json.dump(obj, f, ensure_ascii=False, indent=1)


def norm_key(name):
    s = (name or "").lower()
    s = re.sub(r"[^\w\u0600-\u06FF]+", " ", s)
    return " ".join(s.split())


def mkey(kickoff, home, away):
    dt = _date(kickoff)
    stamp = dt.strftime("%Y-%m-%dT%H:%M") if dt else str(kickoff)[:16]
    return (stamp, norm_key(home), norm_key(away))


def counts_of():
    fx = load_json(os.path.join(DATA, "fixtures.json"), {}) or {}
    rr = load_json(os.path.join(DATA, "results_recent.json"), {}) or {}
    lt = load_json(os.path.join(DATA, "live_ticks.json"), {}) or {}
    lu = load_json(os.path.join(DATA, "lineups.json"), {}) or {}
    st = load_json(os.path.join(DATA, "standings.json"), {}) or {}
    scorers = [f for f in os.listdir(DATA) if f.startswith("scorers_") and f.endswith(".json")] if os.path.isdir(DATA) else []
    sc_players = 0
    for f in scorers:
        d = load_json(os.path.join(DATA, f), {}) or {}
        rows = d.get("scorers") or d.get("players") or (d if isinstance(d, list) else [])
        sc_players += len(rows) if isinstance(rows, list) else 0
    return {
        "fixtures_matches": len(fx.get("matches") or []),
        "fixtures_results": len(fx.get("results") or []),
        "results_recent": len(rr.get("matches") or []),
        "live_ticks_matches": len((lt.get("matches") or {})) if isinstance(lt.get("matches"), dict) else len(lt.get("matches") or []),
        "lineups_games": len(lu.get("games") or {}) if isinstance(lu.get("games"), dict) else len(lu.get("games") or []),
        "standings_rows": len(st.get("standings") or st.get("tables") or st.get("competitions") or []) if isinstance(st, dict) else len(st),
        "scorers_players": sc_players,
        "scorers_files": len(scorers),
    }


def merge_all(entries, extracted, report):
    fx_path = os.path.join(DATA, "fixtures.json")
    rr_path = os.path.join(DATA, "results_recent.json")
    fx = load_json(fx_path, {}) or {}
    rr = load_json(rr_path, {}) or {}
    fx_m = fx.get("matches") if isinstance(fx.get("matches"), list) else []
    fx_r = fx.get("results") if isinstance(fx.get("results"), list) else []
    rr_m = rr.get("matches") if isinstance(rr.get("matches"), list) else []
    seen = set()
    for m in list(fx_m) + list(fx_r) + list(rr_m):
        try:
            seen.add(mkey(m.get("kickoff"), m.get("home"), m.get("away")))
        except Exception:
            pass
    up_lo, up_hi = NOW - timedelta(hours=3), NOW + timedelta(days=8)
    res_lo = NOW - timedelta(days=5)
    added_fx, added_rr = [], []
    skipped_window, skipped_dup = 0, 0
    per_source = {}
    for e in entries:
        repo = e["repo"]
        ex = extracted.get(repo)
        src = "github:" + repo
        n_add = 0
        if not ex or not ex.get("matches"):
            continue
        for m in ex["matches"]:
            dt = _date(m.get("kickoff"))
            if not dt:
                continue
            k = mkey(m.get("kickoff"), m.get("home"), m.get("away"))
            rec = {
                "competition": m.get("competition") or "Unknown",
                "home": m["home"], "away": m["away"],
                "kickoff": m["kickoff"], "status": m.get("status") or "scheduled",
                "source": src,
            }
            if m.get("home_score") is not None:
                rec["home_score"] = m["home_score"]
            if m.get("away_score") is not None:
                rec["away_score"] = m["away_score"]
            if rec["status"] == "finished" and res_lo <= dt <= NOW + timedelta(hours=2):
                if k in seen:
                    skipped_dup += 1
                    continue
                seen.add(k)
                rr_m.append(rec)
                if fx.get("results") is not None:
                    fx_r.append(dict(rec))
                added_rr.append({"repo": repo, "home": rec["home"], "away": rec["away"], "kickoff": rec["kickoff"]})
                n_add += 1
            elif rec["status"] in ("scheduled", "live") and up_lo <= dt <= up_hi:
                if k in seen:
                    skipped_dup += 1
                    continue
                seen.add(k)
                fx_m.append(rec)
                added_fx.append({"repo": repo, "home": rec["home"], "away": rec["away"], "kickoff": rec["kickoff"]})
                n_add += 1
            else:
                skipped_window += 1
        per_source[repo] = {"matches_in_source": len(ex.get("matches") or []), "added": n_add,
                            "kind": ex.get("kind"), "records": ex.get("records"), "fields": ex.get("fields")}
    if added_fx:
        fx["matches"] = fx_m
        fx["count"] = len(fx_m)
        fx["github_sources"] = sorted(set((fx.get("github_sources") or []) + [a["repo"] for a in added_fx]))
    if added_rr:
        rr["matches"] = rr_m
        rr["count"] = len(rr_m)
        if fx.get("results") is not None:
            fx["results"] = fx_r
            fx["results_count"] = len(fx_r)
        rr["github_sources"] = sorted(set((rr.get("github_sources") or []) + [a["repo"] for a in added_rr]))
    stamp = NOW.replace(microsecond=0).isoformat().replace("+00:00", "Z")
    if added_fx:
        dump_json(fx_path, fx)
    if added_rr:
        dump_json(rr_path, rr)
    report["merge"] = {
        "added_fixtures": len(added_fx), "added_results": len(added_rr),
        "skipped_outside_window": skipped_window, "skipped_duplicate": skipped_dup,
        "per_source": per_source,
        "live_ticks_added": 0, "lineups_added": 0, "standings_added": 0, "scorers_added": 0,
        "note": "الحقول التانية (live_ticks/lineups/standings/scorers) بتتدمج بس لو المصدر رجّع نفس سكيما الملفات الحالية — أي مصفوفة مفيهاش تطابق مؤكد ما بتتكتبش.",
        "updated_at": stamp,
    }


def run(args):
    repos = decode_repos()
    if args.limit:
        repos = repos[:args.limit]
    report = {"started_at": NOW.isoformat(), "total": len(repos), "tool": "multi_source_football.py"}
    before = counts_of()
    report["before"] = before
    print("before:", json.dumps(before), flush=True)

    metas = gql_meta([r["repo"] for r in repos])
    entries, extracted = [], {}
    summary = {"ok": 0, "ok_page": 0, "ok_text": 0, "blocked": 0, "needs_key": 0,
               "not_found": 0, "not_found_url": 0, "no_endpoint": 0, "error": 0, "deferred": 0}
    type_counts = {}
    cat_counts = {}
    t_start = time.time()

    for idx, r in enumerate(repos):
        repo = r["repo"]
        if idx > 0 and time.time() - t_start > args.max_seconds:
            entry = dict(r)
            entry["synthetic"] = bool(re.match(r"^football-open-tools/soccer-repo-\d+$", repo))
            entry["github"] = metas.get(repo.lower()) or {"exists": None}
            entry["type"] = classify_type(r["description"], "", r["category"], False, entry["github"])
            entry["has_public_api"] = False
            entry["needs_key"] = False
            entry["test"] = {"status": "deferred", "http_status": None, "url": r["url"],
                             "reason": "time budget ended in this run; next session continues", "tried": [], "extracted": None}
            entries.append(entry)
            summary["deferred"] = summary.get("deferred", 0) + 1
            type_counts[entry["type"]] = type_counts.get(entry["type"], 0) + 1
            continue
        synthetic = bool(re.match(r"^football-open-tools/soccer-repo-\d+$", repo))
        meta = metas.get(repo.lower())
        if meta is None:
            meta = rest_meta(repo) if not API_DEAD else {"exists": None}
            sleep(0.05, 0.15)
        entry = dict(r)
        entry["synthetic"] = synthetic
        entry["url"] = r["url"]
        entry["github"] = meta
        tries = []
        ex_obj = None
        test = None
        readme = ""
        tree = []
        if meta.get("exists") is False:
            test = {"status": "not_found", "http_status": 404, "url": r["url"],
                    "reason": "repo does not exist on GitHub (404)", "tried": tries, "extracted": None}
        elif meta.get("exists") is not True:
            test = {"status": "error", "http_status": meta.get("api_status"), "url": r["url"],
                    "reason": "could not read repo metadata", "tried": tries, "extracted": None}
        else:
            branch = meta.get("branch") or "main"
            if not synthetic:
                readme, rname = fetch_readme(repo, branch)
                if rname:
                    tries.append({"url": "raw:%s" % rname, "http": 200, "bytes": len(readme)})
                tree = fetch_tree(repo, branch)
                sleep(0.05, 0.15)
            if args.test_all or not synthetic or True:
                try:
                    test, has_data = test_source(entry, meta, readme, tree, tries)
                except Exception as e:  # noqa: BLE001
                    test = {"status": "error", "http_status": None, "url": r["url"],
                            "reason": "%s: %s" % (type(e).__name__, str(e)[:180]), "extracted": None}
            entry["type"] = classify_type(r["description"], readme, r["category"], bool(data_candidates(tree)) if tree else False, meta)
            entry["has_public_api"] = test["status"] in ("ok",)
            entry["needs_key"] = (test["status"] == "needs_key") or needs_key_hint(readme, r["description"])
            if test.get("extracted"):
                ex = test["extracted"]
                ex_obj = {"repo": repo, "url": test.get("url"), "kind": ex.get("kind"),
                          "file": ex.get("file"), "records": ex.get("records"),
                          "fields": ex.get("fields"), "sample": ex.get("sample"),
                          "matches": ex.get("matches") or []}
                extracted[repo] = ex_obj
            if synthetic:
                test["reason"] = ("generated/synthetic placeholder repo (football-open-tools/soccer-repo-NNN); "
                                  "not found/not a real project. ") + (test.get("reason") or "")
        if "type" not in entry:
            entry["type"] = classify_type(r["description"], "", r["category"], False, meta or {})
        if "has_public_api" not in entry:
            entry["has_public_api"] = False
        if "needs_key" not in entry:
            entry["needs_key"] = False
        test["tried"] = tries
        entry["test"] = test
        entries.append(entry)
        st = test["status"]
        summary[st] = summary.get(st, 0) + 1
        type_counts[entry["type"]] = type_counts.get(entry["type"], 0) + 1
        cat_counts[r["category"]] = cat_counts.get(r["category"], 0) + 1
        if (idx + 1) % 20 == 0 or idx + 1 == len(repos):
            print("progress %d/%d ok=%d blocked=%d needs_key=%d no_endpoint=%d not_found=%d" % (
                idx + 1, len(repos), summary.get("ok", 0), summary.get("blocked", 0),
                summary.get("needs_key", 0), summary.get("no_endpoint", 0), summary.get("not_found", 0)), flush=True)
            dump_json(CAT_PATH, {"updated_at": NOW.isoformat(), "total": len(entries),
                                 "summary": summary, "sources": entries})
            dump_json(EXT_PATH, extracted)
        sleep(0.15, 0.4)

    report["summary"] = summary
    report["type_counts"] = type_counts
    report["category_counts"] = cat_counts
    report["synthetic_count"] = sum(1 for e in entries if e.get("synthetic"))
    dump_json(CAT_PATH, {"updated_at": NOW.replace(microsecond=0).isoformat().replace("+00:00", "Z"),
                         "input": "top_300_github_football_projects.txt",
                         "total": len(entries), "summary": summary, "type_counts": type_counts,
                         "sources": entries})
    dump_json(EXT_PATH, extracted)

    try:
        merge_all(entries, extracted, report)
    except Exception as e:  # noqa: BLE001
        report["merge"] = {"error": "%s: %s" % (type(e).__name__, str(e)[:200])}
    report["after"] = counts_of()
    report["finished_at"] = datetime.now(timezone.utc).isoformat()
    dump_json(REP_PATH, report)
    print("DONE " + json.dumps({"summary": summary, "before": before, "after": report["after"],
                                "merge": {k: v for k, v in report["merge"].items() if k != "per_source"}},
                               ensure_ascii=False), flush=True)
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--all", action="store_true", help="فهرس + اختبر + ادمج")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--test-all", action="store_true")
    ap.add_argument("--no-merge-check", action="store_true")
    ap.add_argument("--max-seconds", type=int, default=2100)
    args = ap.parse_args()
    return run(args)


if __name__ == "__main__":
    sys.exit(main())
