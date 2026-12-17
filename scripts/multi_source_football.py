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

REPOS_Z = "__BLOB__"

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
            lower_keys.update(k.lower() for k in r.keys())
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
            test, has_data = test_source(entry, meta, readme, tree, tries)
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

    merge_all(entries, extracted, report)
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
