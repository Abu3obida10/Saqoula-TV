#!/usr/bin/env python3
"""تعبئة شعارات الفرق (home_logo / away_logo) الناقصة في ملفات البيانات.

المصادر بالترتيب (وممنوع التخمين — لازم تطابق اسم مؤكد + رابط صورة متأكد HTTP 200):
  1) نفس الـgame_id في أي ملف تاني (fixtures / fixtures_upcoming / results_recent)
  2) شعار الفريق نفسه مستخدم بالفعل في صف تاني بنفس الاسم الإنجليزي أو العربي بالظبط
  3) clubs.json (logo_url) بنفس الاسم الإنجليزي/العربي
  4) espn_teams.json (logo) بنفس الاسم الإنجليزي/العربي
  5) crests_worker.json (by_team_ar) بنفس الاسم العربي بالظبط
  6) بحث بعيد مؤكد: ESPN teams للدوريات (نفس الدولة) ثم TheSportsDB (نفس الدولة والاسم)
  7) أي حاجة مش متأكد منها تتساب فاضية وتتسجل في التقرير

كمان بيشيل أي رابط ميت (404/410 أو 200 ورد HTML مش صورة)، وبيكمّل logo_url الناقص
في clubs.json وضيف الأندية الغايبة اللي شعارها اتأكد عشان المرات الجاية.

بيتكتب التقرير في docs/data/fixture_logos_report.json
"""
from __future__ import annotations

import json
import pathlib
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timedelta, timezone

DATA_DIR = pathlib.Path(__file__).resolve().parent.parent / "docs" / "data"
CAIRO = timezone(timedelta(hours=2))
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
)

FIXTURES_PATH = DATA_DIR / "fixtures.json"
UPCOMING_PATH = DATA_DIR / "fixtures_upcoming.json"
RESULTS_PATH = DATA_DIR / "results_recent.json"
CLUBS_PATH = DATA_DIR / "clubs.json"
CRESTS_PATH = DATA_DIR / "crests_worker.json"
ESPN_TEAMS_PATH = DATA_DIR / "espn_teams.json"
REPORT_PATH = DATA_DIR / "fixture_logos_report.json"

DOC_PATHS = {
    "fixtures.json": FIXTURES_PATH,
    "fixtures_upcoming.json": UPCOMING_PATH,
    "results_recent.json": RESULTS_PATH,
}

FETCH_CACHE: dict[str, tuple[int, str, bytes, str]] = {}
JSON_CACHE: dict[str, object] = {}


def now_cairo() -> str:
    return datetime.now(CAIRO).replace(microsecond=0).isoformat()


def log(msg: str) -> None:
    print(msg, flush=True)


def fetch(url: str, timeout: int = 20, max_bytes: int | None = 4096):
    key = f"{url}|{max_bytes}"
    if key in FETCH_CACHE:
        return FETCH_CACHE[key]
    headers = {
        "User-Agent": UA,
        "Accept": "image/avif,image/webp,image/png,image/svg+xml,image/*,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9,ar;q=0.8",
    }
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            status = resp.status
            ct = (resp.headers.get("Content-Type") or "").split(";")[0].strip().lower()
            body = resp.read(max_bytes) if max_bytes else resp.read()
            err = ""
    except urllib.error.HTTPError as e:
        status = e.code
        ct = (e.headers.get("Content-Type") or "").split(";")[0].strip().lower() if e.headers else ""
        try:
            body = e.read(1024) if e.fp else b""
        except Exception:
            body = b""
        err = f"HTTP {e.code}"
    except Exception as e:
        status, ct, body, err = 0, "", b"", str(e)[:160]
    FETCH_CACHE[key] = (status, ct, body, err)
    return FETCH_CACHE[key]


def json_get(url: str, timeout: int = 25):
    if url in JSON_CACHE:
        return JSON_CACHE[url]
    status, ct, body, err = fetch(url, timeout=timeout, max_bytes=None)
    data = None
    if status == 200 and body:
        try:
            data = json.loads(body.decode("utf-8", "replace"))
        except Exception:
            data = None
    JSON_CACHE[url] = data
    return data


def image_ok(ct: str, body: bytes) -> bool:
    if not body or len(body) < 100:
        return False
    head = body[:2048]
    if b"<svg" in head or b"<?xml" in head:
        return True
    if head.startswith(b"\x89PNG\r\n\x1a\n") or head.startswith(b"\xff\xd8\xff"):
        return True
    if head[:6] in (b"GIF87a", b"GIF89a"):
        return True
    if head[:4] == b"RIFF" and head[8:12] == b"WEBP":
        return True
    if head.lstrip().startswith(b"<"):
        return False  # صفحة HTML مش صورة
    return ct.startswith("image/")


def check_url(url: str):
    """(ok, status, content_type) — HTTP 200 + جسم صورة حقيقي."""
    if not isinstance(url, str) or not url.startswith("http"):
        return False, 0, ""
    status, ct, body, _err = fetch(url)
    ok = status == 200 and image_ok(ct, body)
    return ok, status, ct


def is_dead(url: str, status: int, ok: bool) -> bool:
    if status in (404, 410):
        return True
    if status == 200 and not ok:
        return True
    return False


# ---------------------------------------------------------------- تطبيع أسماء الفرق

def strip_accents(s: str) -> str:
    s = unicodedata.normalize("NFKD", s or "")
    return "".join(ch for ch in s if not unicodedata.combining(ch))


GENERIC_TOKENS = {
    "fc", "cf", "sc", "cd", "ud", "ue", "ce", "ac", "as", "ca", "sad", "ad",
    "club", "de", "del", "la", "el", "al", "the", "of", "and", "futbol",
    "futebol", "football", "sport", "sports", "team", "if", "fk", "sk", "bk",
    "aif", "afc", "cfc", "krc", "rcd", "sd", "ssc", "ss", "us", "cs", "cska",
}


def norm_tokens(name: str) -> frozenset[str]:
    s = strip_accents(name or "").lower()
    s = s.replace("&", " and ")
    s = re.sub(r"[^a-z0-9]+", " ", s)
    toks = [t for t in s.split() if t and t not in GENERIC_TOKENS]
    return frozenset(toks)


def names_match(target: str, candidate: str) -> bool:
    a, b = norm_tokens(target), norm_tokens(candidate)
    if not a or not b:
        return False
    if a == b:
        return True
    diff = a.symmetric_difference(b)
    if diff and diff <= {"real"}:
        return True
    return False


COUNTRY_AR = {
    "إسبانيا": "Spain", "أسبانيا": "Spain", "إنجلترا": "England", "انجلترا": "England",
    "إيطاليا": "Italy", "ألمانيا": "Germany", "فرنسا": "France", "مصر": "Egypt",
    "السعودية": "Saudi Arabia", "الأردن": "Jordan", "المغرب": "Morocco",
    "الجزائر": "Algeria", "تونس": "Tunisia", "تنزانيا": "Tanzania", "ليبيا": "Libya",
    "السودان": "Sudan", "أنغولا": "Angola", "موزمبيق": "Mozambique", "البرتغال": "Portugal",
    "هولندا": "Netherlands", "بلجيكا": "Belgium", "تركيا": "Turkey", "اليونان": "Greece",
    "أمريكا": "United States", "الأرجنتين": "Argentina", "البرازيل": "Brazil",
    "تشيلي": "Chile", "كولومبيا": "Colombia", "المكسيك": "Mexico", "كوت ديفوار": "Ivory Coast",
    "غانا": "Ghana", "نيجيريا": "Nigeria", "كينيا": "Kenya", "إثيوبيا": "Ethiopia",
    "أوغندا": "Uganda", "رواندا": "Rwanda", "بوركينا فاسو": "Burkina Faso", "مالي": "Mali",
    "الكونغو": "Congo", "الكاميرون": "Cameroon", "زامبيا": "Zambia", "زيمبابوي": "Zimbabwe",
    "جنوب أفريقيا": "South Africa", "مدغشقر": "Madagascar", "موريتانيا": "Mauritania",
    "النيجر": "Niger", "غينيا": "Guinea", "السنغال": "Senegal", "البحرين": "Bahrain",
    "قطر": "Qatar", "الكويت": "Kuwait", "الإمارات": "United Arab Emirates", "عمان": "Oman",
    "العراق": "Iraq", "إيران": "Iran", "أوزبكستان": "Uzbekistan", "الهند": "India",
    "إندونيسيا": "Indonesia", "تايلاند": "Thailand", "ماليزيا": "Malaysia",
    "سنغافورة": "Singapore", "فيتنام": "Vietnam", "الصين": "China", "اليابان": "Japan",
    "كوريا الجنوبية": "South Korea", "أستراليا": "Australia", "نيوزيلندا": "New Zealand",
}


def expected_country(match: dict) -> str | None:
    car = (match.get("country_ar") or "").strip()
    if car in COUNTRY_AR:
        return COUNTRY_AR[car]
    comp = (match.get("competition") or "").strip().lower()
    comp_ar = (match.get("competition_ar") or "").strip()
    hints = [
        ("copa del rey", "Spain"), ("la liga", "Spain"), ("laliga", "Spain"),
        ("efl cup", "England"), ("premier league", "England"), ("fa cup", "England"),
        ("coppa italia", "Italy"), ("serie a", "Italy"),
        ("dfb", "Germany"), ("bundesliga", "Germany"),
        ("coupe de france", "France"),
    ]
    for needle, country in hints:
        if needle in comp:
            return country
    hints_ar = [
        ("كأس ملك إسبانيا", "Spain"), ("كأس الرابطة الإنجليزية", "England"),
        ("كأس إيطاليا", "Italy"), ("كأس ألمانيا", "Germany"), ("كأس فرنسا", "France"),
    ]
    for needle, country in hints_ar:
        if needle in comp_ar:
            return country
    return None


# ---------------------------------------------------------------- البحث البعيد المؤكد

_ESPN_LEAGUE_TEAMS: dict[str, list[dict]] | None = None
ESPN_LEAGUES = ["eng.1", "eng.2", "eng.3", "eng.4", "esp.1", "esp.2", "esp.3", "ita.1", "ita.2", "ger.1", "ger.2", "fra.1", "fra.2"]
LEAGUE_COUNTRY = {
    "eng": "England", "esp": "Spain", "ita": "Italy", "ger": "Germany", "fra": "France",
}


def espn_remote_teams() -> dict[str, list[dict]]:
    global _ESPN_LEAGUE_TEAMS
    if _ESPN_LEAGUE_TEAMS is not None:
        return _ESPN_LEAGUE_TEAMS
    out: dict[str, list[dict]] = {}
    for code in ESPN_LEAGUES:
        url = f"https://site.api.espn.com/apis/site/v2/sports/soccer/{code}/teams"
        data = json_get(url)
        teams = []
        if isinstance(data, dict):
            for sport in data.get("sports") or []:
                for league in sport.get("leagues") or []:
                    for entry in league.get("teams") or []:
                        t = entry.get("team") if isinstance(entry, dict) else None
                        if not isinstance(t, dict):
                            continue
                        nm = t.get("displayName") or t.get("name") or ""
                        logo = t.get("logo") or ""
                        if not logo and isinstance(t.get("logos"), list) and t["logos"]:
                            logo = t["logos"][0].get("href") or ""
                        if nm and logo:
                            teams.append({"name": nm, "logo": logo})
        out[code] = teams
    _ESPN_LEAGUE_TEAMS = out
    log(f"ESPN remote leagues fetched: {sum(len(v) for v in out.values())} teams")
    return out


def resolve_espn_remote(name: str, country: str | None):
    if not country:
        return None
    leagues = espn_remote_teams()
    for code, teams in leagues.items():
        if LEAGUE_COUNTRY.get(code.split(".")[0]) != country:
            continue
        for t in teams:
            if names_match(name, t["name"]):
                ok, status, ct = check_url(t["logo"])
                if ok:
                    return {"url": t["logo"], "source": "espn.com", "match": t["name"], "league": code}
    return None


_TSDB_MEMO: dict[tuple[str, str | None], dict | None] = {}


def tsdb_search(name: str) -> list[dict]:
    queries = []
    stripped = " ".join(t for t in re.sub(r"[^A-Za-z0-9 ]+", " ", strip_accents(name)).split() if t.lower() not in GENERIC_TOKENS)
    sorted_q = " ".join(sorted(norm_tokens(name))).title()
    for q in (name, stripped, sorted_q):
        q = q.strip()
        if q and q not in queries:
            queries.append(q)
    found: list[dict] = []
    seen = set()
    for q in queries:
        for key in ("3", "123"):
            url = "https://www.thesportsdb.com/api/v1/json/" + key + "/searchteams.php?t=" + urllib.parse.quote(q)
            data = json_get(url)
            teams = (data or {}).get("teams") if isinstance(data, dict) else None
            if not teams:
                continue
            for t in teams:
                if not isinstance(t, dict):
                    continue
                tid = t.get("idTeam")
                if tid in seen:
                    continue
                seen.add(tid)
                found.append(t)
            if found:
                break
        if found:
            break
    return found


def resolve_tsdb(name: str, country: str | None):
    if not country:
        return None
    memo_key = (name, country)
    if memo_key in _TSDB_MEMO:
        return _TSDB_MEMO[memo_key]
    candidates = tsdb_search(name)
    best = None
    for t in candidates:
        if (t.get("strSport") or "").lower() != "soccer":
            continue
        tname = (t.get("strTeam") or "").strip()
        if not names_match(name, tname):
            continue
        if country:
            tc = (t.get("strCountry") or "").strip()
            if strip_accents(tc).lower() != strip_accents(country).lower():
                continue
        badge = t.get("strTeamBadge") or t.get("strTeamLogo")
        if not isinstance(badge, str) or not badge.startswith("http"):
            continue
        rank = (
            0 if tname.lower() == name.lower() else (1 if names_match(name, tname) else 2),
            0 if re.search(r"\b(fc|cf|cd|sc|ud|ue|ce|ac|club|sporting|real)\b", tname, re.I) else 1,
        )
        cand = (rank, tname, badge, t.get("strLeague") or "")
        if best is None or cand[0] < best[0]:
            best = cand
    if best:
        _rank, tname, badge, league = best
        ok, status, ct = check_url(badge)
        if ok:
            res = {"url": badge, "source": "thesportsdb.com", "match": tname, "league": league}
            _TSDB_MEMO[memo_key] = res
            return res
        log(f"TSDB badge not image for {name}: {tname} {badge} status={status} ct={ct}")
    _TSDB_MEMO[memo_key] = None
    return None



# ---------------------------------------------------------------- JoseArroyave/football-logos

_FOOTBALL_LOGOS_INDEX: dict[str, list[tuple[str, str]]] | None = None
COUNTRY_FOLDER = {
    "Spain": "spain", "England": "england", "Italy": "italy", "Germany": "germany",
    "France": "france", "Egypt": "egypt", "Saudi Arabia": "saudi-arabia", "Jordan": "jordan",
    "Morocco": "morocco", "Algeria": "algeria", "Tunisia": "tunisia", "Tanzania": "tanzania",
}


def football_logos_index() -> dict[str, list[tuple[str, str]]]:
    global _FOOTBALL_LOGOS_INDEX
    if _FOOTBALL_LOGOS_INDEX is not None:
        return _FOOTBALL_LOGOS_INDEX
    idx: dict[str, list[tuple[str, str]]] = {}
    data = json_get(
        "https://api.github.com/repos/JoseArroyave/football-logos/git/trees/main?recursive=1",
        timeout=40,
    )
    if isinstance(data, dict):
        for item in data.get("tree") or []:
            if not isinstance(item, dict) or item.get("type") != "blob":
                continue
            pp = item.get("path") or ""
            if not pp.lower().endswith((".svg", ".png")):
                continue
            parts = pp.split("/")
            if len(parts) < 3 or parts[0] != "logos":
                continue
            folder = parts[1].lower()
            stem = pathlib.Path(pp).stem
            idx.setdefault(folder, []).append((stem, pp))
    _FOOTBALL_LOGOS_INDEX = idx
    log(f"football-logos index folders: {len(idx)}")
    return idx


def resolve_football_logos(name: str, country: str | None):
    if not country:
        return None
    folder = COUNTRY_FOLDER.get(country)
    if not folder:
        return None
    idx = football_logos_index()
    entries = idx.get(folder) or []
    exact = []
    loose = []
    for stem, pp in entries:
        if norm_tokens(stem) == norm_tokens(name):
            exact.append((stem, pp))
        elif names_match(name, stem):
            loose.append((stem, pp))
    pool = exact or loose
    for stem, pp in pool:
        url = "https://raw.githubusercontent.com/JoseArroyave/football-logos/main/" + urllib.parse.quote(pp)
        ok, status, ct = check_url(url)
        if ok:
            return {"url": url, "source": "github.com/JoseArroyave/football-logos", "match": stem, "league": folder}
    return None


# ---------------------------------------------------------------- أدوات الملفات

def load_json(path: pathlib.Path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception as e:
        log(f"read error {path.name}: {e}")
        return None


def iter_rows(doc):
    if not isinstance(doc, dict):
        return
    for bucket in ("matches", "results"):
        rows = doc.get(bucket)
        if isinstance(rows, list):
            for row in rows:
                if isinstance(row, dict):
                    yield row


def detect_indent(path: pathlib.Path) -> int:
    try:
        txt = path.read_text(encoding="utf-8")
        m = re.match(r"^[\[{]\n( +)", txt)
        if m:
            return max(1, len(m.group(1)))
    except Exception:
        pass
    return 2


def save_json(path: pathlib.Path, payload, newline: bool = False) -> None:
    text = json.dumps(payload, ensure_ascii=False, indent=detect_indent(path))
    if newline:
        text += "\n"
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(text, encoding="utf-8")
    tmp.replace(path)
    log(f"wrote {path.name} ({path.stat().st_size} bytes)")


def side_logo_counts(doc) -> tuple[int, int, int]:
    total = both = missing = 0
    for row in iter_rows(doc):
        total += 1
        hl, al = row.get("home_logo"), row.get("away_logo")
        if hl and al:
            both += 1
        if not hl:
            missing += 1
        if not al:
            missing += 1
    return total, both, missing


def main() -> int:
    started = time.time()
    docs = {}
    for name, path in DOC_PATHS.items():
        d = load_json(path)
        if isinstance(d, dict):
            docs[name] = d
    before_stats = {name: side_logo_counts(d) for name, d in docs.items()}

    # ---------- 1) فحص كل روابط الشعارات الموجودة حاليًا
    all_urls: set[str] = set()
    for doc in docs.values():
        for row in iter_rows(doc):
            for f in ("home_logo", "away_logo"):
                u = row.get(f)
                if isinstance(u, str) and u.startswith("http"):
                    all_urls.add(u)
    url_check: dict[str, tuple[bool, int, str]] = {}
    with ThreadPoolExecutor(max_workers=8) as pool:
        futs = {pool.submit(check_url, u): u for u in all_urls}
        for fut in as_completed(futs):
            u = futs[fut]
            try:
                url_check[u] = fut.result()
            except Exception as e:
                url_check[u] = (False, 0, str(e)[:80])
    dead_urls: set[str] = set()
    dead_list = []
    unverified = []
    for u, (ok, status, ct) in url_check.items():
        if is_dead(u, status, ok):
            dead_urls.add(u)
            dead_list.append({"url": u, "status": status, "content_type": ct})
        elif not ok:
            unverified.append({"url": u, "status": status, "content_type": ct})
    log(f"existing logo urls: {len(all_urls)} · dead: {len(dead_urls)} · unverified: {len(unverified)}")

    # شيل الروابط الميتة
    dead_removed = 0
    for doc in docs.values():
        for row in iter_rows(doc):
            for f in ("home_logo", "away_logo"):
                if row.get(f) in dead_urls:
                    row[f] = None
                    dead_removed += 1

    # ---------- 2) بناء خرائط الشعارات الموثوقة
    by_game: dict[tuple[str, str], str] = {}
    existing_en: dict[str, tuple[str, str]] = {}
    existing_ar: dict[str, tuple[str, str]] = {}

    for fname, doc in docs.items():
        for row in iter_rows(doc):
            gid = row.get("game_id")
            for side in ("home", "away"):
                u = row.get(side + "_logo")
                if isinstance(u, str) and u.startswith("http") and u not in dead_urls:
                    if gid is not None:
                        by_game.setdefault((str(gid), side), u)
                    en = (row.get(side) or "").strip().lower()
                    ar = (row.get(side + "_ar") or "").strip()
                    if en:
                        existing_en.setdefault(en, (u, f"other_match:{fname}"))
                    if ar:
                        existing_ar.setdefault(ar, (u, f"other_match_ar:{fname}"))

    # نفس الـgame_id: نضمن إن الطرفين في الصف التاني نفس الفريقين
    def game_map_for(row, side):
        gid = row.get("game_id")
        if gid is None:
            return None
        other_side = "away" if side == "home" else "home"
        for doc in docs.values():
            for r in iter_rows(doc):
                if r is row or str(r.get("game_id")) != str(gid):
                    continue
                if (r.get(side) or "").strip().lower() == (row.get(side) or "").strip().lower() and \
                   (r.get(other_side) or "").strip().lower() == (row.get(other_side) or "").strip().lower():
                    u = r.get(side + "_logo")
                    if isinstance(u, str) and u.startswith("http") and u not in dead_urls:
                        return u
        return None

    clubs_doc = load_json(CLUBS_PATH)
    clubs_list = None
    clubs_wrapped = False
    if isinstance(clubs_doc, dict) and isinstance(clubs_doc.get("clubs"), list):
        clubs_list = clubs_doc["clubs"]
        clubs_wrapped = True
    elif isinstance(clubs_doc, list):
        clubs_list = clubs_doc
    clubs_en: dict[str, str] = {}
    clubs_ar: dict[str, str] = {}
    for c in clubs_list or []:
        if not isinstance(c, dict):
            continue
        u = c.get("logo_url")
        if not (isinstance(u, str) and u.startswith("http")) or u in dead_urls:
            continue
        en = (c.get("name") or "").strip().lower()
        ar = (c.get("name_ar") or "").strip()
        if en:
            clubs_en.setdefault(en, u)
        if ar:
            clubs_ar.setdefault(ar, u)

    espn_en: dict[str, str] = {}
    espn_ar: dict[str, str] = {}
    espn_doc = load_json(ESPN_TEAMS_PATH)
    if isinstance(espn_doc, dict):
        for league in (espn_doc.get("leagues") or {}).values():
            if not isinstance(league, dict):
                continue
            for t in league.get("teams") or []:
                if not isinstance(t, dict):
                    continue
                u = t.get("logo")
                if not (isinstance(u, str) and u.startswith("http")) or u in dead_urls:
                    continue
                en = (t.get("name") or "").strip().lower()
                ar = (t.get("name_ar") or "").strip()
                if en:
                    espn_en.setdefault(en, u)
                if ar:
                    espn_ar.setdefault(ar, u)

    crests_ar: dict[str, str] = {}
    crests_doc = load_json(CRESTS_PATH)
    if isinstance(crests_doc, dict):
        for ar, u in (crests_doc.get("by_team_ar") or {}).items():
            if isinstance(ar, str) and isinstance(u, str) and u.startswith("http") and u not in dead_urls:
                crests_ar.setdefault(ar.strip(), u)

    def try_verified(url: str):
        if not url or url in dead_urls:
            return False
        ok, status, ct = check_url(url)
        if not ok:
            if is_dead(url, status, ok):
                dead_urls.add(url)
            return False
        return True

    def internal_candidates(row, side):
        en = (row.get(side) or "").strip().lower()
        ar = (row.get(side + "_ar") or "").strip()
        gm = game_map_for(row, side)
        if gm:
            yield gm, "same_game_id"
        if en and en in existing_en:
            yield existing_en[en][0], existing_en[en][1]
        if ar and ar in existing_ar:
            yield existing_ar[ar][0], existing_ar[ar][1]
        if en and en in clubs_en:
            yield clubs_en[en], "clubs.json"
        if ar and ar in clubs_ar:
            yield clubs_ar[ar], "clubs.json"
        if en and en in espn_en:
            yield espn_en[en], "espn_teams.json"
        if ar and ar in espn_ar:
            yield espn_ar[ar], "espn_teams.json"
        if ar and ar in crests_ar:
            yield crests_ar[ar], "crests_worker.json"

    filled_by_source: dict[str, int] = {}
    filled_total = 0
    still_missing: list[dict] = []
    remote_checked: dict[tuple[str, str, str], dict | None] = {}

    def remote_resolve(name: str, country: str | None, competition: str):
        key = (name.lower(), country or "", competition)
        if key in remote_checked:
            return remote_checked[key]
        if not country:
            remote_checked[key] = None
            return None
        res = resolve_espn_remote(name, country)
        if not res:
            res = resolve_tsdb(name, country)
        if not res:
            res = resolve_football_logos(name, country)
        if res:
            log(f"  remote ✓ {name} ({country}) ← {res['source']} {res.get('match')} [{res.get('league')}]")
        else:
            log(f"  remote ✗ {name} ({country})")
        remote_checked[key] = res
        return res

    # ---------- 3) تعبئة الناقص في كل الملفات
    for fname, doc in docs.items():
        for row in iter_rows(doc):
            for side in ("home", "away"):
                field = side + "_logo"
                if row.get(field):
                    continue
                chosen = None
                for u, src in internal_candidates(row, side):
                    if try_verified(u):
                        chosen = (u, src)
                        break
                if not chosen:
                    en = (row.get(side) or "").strip()
                    ar = (row.get(side + "_ar") or "").strip()
                    country = expected_country(row)
                    comp = (row.get("competition") or "").strip()
                    res = remote_resolve(en, country, comp) if en else None
                    if res:
                        chosen = (res["url"], res["source"])
                if chosen:
                    row[field] = chosen[0]
                    filled_total += 1
                    filled_by_source[chosen[1]] = filled_by_source.get(chosen[1], 0) + 1
                else:
                    still_missing.append({
                        "file": fname,
                        "game_id": row.get("game_id"),
                        "side": side,
                        "name": row.get(side),
                        "name_ar": row.get(side + "_ar"),
                        "competition": row.get("competition") or row.get("competition_ar"),
                        "reason": "no verified matching logo source",
                    })

    # ---------- 4) clubs.json: كمّل الناقص وضيف الأندية الغايبة اللي شعارها اتأكد
    clubs_added = 0
    clubs_logos_filled = 0
    if isinstance(clubs_list, list):
        existing_club_en = {(c.get("name") or "").strip().lower() for c in clubs_list if isinstance(c, dict)}
        existing_club_ar = {(c.get("name_ar") or "").strip() for c in clubs_list if isinstance(c, dict)}
        for c in clubs_list:
            if not isinstance(c, dict) or c.get("logo_url"):
                continue
            en = (c.get("name") or "").strip().lower()
            ar = (c.get("name_ar") or "").strip()
            cands = []
            if en and en in existing_en:
                cands.append(existing_en[en][0])
            if ar and ar in existing_ar:
                cands.append(existing_ar[ar][0])
            if en and en in clubs_en:
                cands.append(clubs_en[en])
            if ar and ar in clubs_ar:
                cands.append(clubs_ar[ar])
            if en and en in espn_en:
                cands.append(espn_en[en])
            if ar and ar in espn_ar:
                cands.append(espn_ar[ar])
            if ar and ar in crests_ar:
                cands.append(crests_ar[ar])
            for u in cands:
                if try_verified(u):
                    c["logo_url"] = u
                    c["logo_source"] = "verified-fill"
                    clubs_logos_filled += 1
                    break

        # أندية ظهرت في الملفات ومعناهاش صف في clubs.json
        seen_team: dict[tuple[str, str], dict] = {}
        for doc in docs.values():
            for row in iter_rows(doc):
                for side in ("home", "away"):
                    en = (row.get(side) or "").strip()
                    ar = (row.get(side + "_ar") or "").strip()
                    u = row.get(side + "_logo")
                    if not en or not u:
                        continue
                    if en.lower() in existing_club_en or (ar and ar in existing_club_ar):
                        continue
                    key = (en.lower(), ar)
                    if key not in seen_team:
                        seen_team[key] = {
                            "name": en,
                            "name_ar": ar or None,
                            "logo_url": u,
                            "competition": row.get("competition_ar") or row.get("competition") or None,
                        }
        for key, item in seen_team.items():
            if try_verified(item["logo_url"]):
                clubs_list.append(item)
                existing_club_en.add(key[0])
                if key[1]:
                    existing_club_ar.add(key[1])
                clubs_added += 1

    # ---------- 5) الحفظ
    changed_files = []
    for fname, doc in docs.items():
        if doc is not None:
            old = json.loads(DOC_PATHS[fname].read_text(encoding="utf-8"))
            if doc != old:
                save_json(DOC_PATHS[fname], doc)
                changed_files.append(fname)
    if isinstance(clubs_list, list) and (clubs_logos_filled or clubs_added):
        save_json(CLUBS_PATH, {"clubs": clubs_list} if clubs_wrapped else clubs_list)
        changed_files.append("clubs.json")

    after_stats = {name: side_logo_counts(d) for name, d in docs.items()}
    report = {
        "updated_at": now_cairo(),
        "sources": [
            "same_game_id (fixtures_upcoming/fixtures/results_recent)",
            "existing verified logos in docs/data by exact English/Arabic team name",
            "docs/data/clubs.json",
            "docs/data/espn_teams.json",
            "docs/data/crests_worker.json",
            "ESPN teams API for the team's country leagues",
            "thesportsdb.com (same country + exact name)",
            "github.com/JoseArroyave/football-logos (same country folder + exact name)",
        ],
        "files": {},
        "filled_sides": filled_total,
        "filled_by_source": filled_by_source,
        "dead_links_removed": dead_list,
        "dead_fields_cleared": dead_removed,
        "unverified_existing_kept": unverified,
        "clubs_logos_filled": clubs_logos_filled,
        "clubs_added_with_verified_logo": clubs_added,
        "still_missing_sides": still_missing,
        "still_missing_unique_teams": sorted({(x["name"], x["name_ar"], x["reason"]) for x in still_missing}, key=lambda t: (t[0] or "")),
        "http_requests": len(FETCH_CACHE),
        "elapsed_seconds": round(time.time() - started, 1),
    }
    for name, (total, both_before, missing_before) in before_stats.items():
        total2, both_after, missing_after = after_stats[name]
        report["files"][name] = {
            "matches_total": total,
            "both_logos_before": both_before,
            "missing_logo_sides_before": missing_before,
            "both_logos_after": both_after,
            "missing_logo_sides_after": missing_after,
        }
    save_json(REPORT_PATH, report, newline=True)

    log("===== SUMMARY =====")
    log(json.dumps({
        "files": report["files"],
        "filled_sides": report["filled_sides"],
        "filled_by_source": report["filled_by_source"],
        "dead_fields_cleared": report["dead_fields_cleared"],
        "clubs_logos_filled": report["clubs_logos_filled"],
        "clubs_added_with_verified_logo": report["clubs_added_with_verified_logo"],
        "still_missing_count": len(report["still_missing_unique_teams"]),
        "still_missing": report["still_missing_unique_teams"],
        "elapsed_seconds": report["elapsed_seconds"],
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
