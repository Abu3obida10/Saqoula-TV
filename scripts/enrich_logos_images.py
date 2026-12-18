#!/usr/bin/env python3
"""إكمال شعارات الفرق الناقصة + صور اللاعبين الناقصة في docs/data.

المصادر (كلها مفتوحة ومجانية، وكل رابط بيتأكد HTTP 200 + content-type صورة + جسم صورة حقيقي قبل الحفظ):
- شعارات الفرق: FotMob CDN (teamlogo) ← TheSportsDB ← JoseArroyave/football-logos (raw svg) ← Wikipedia pageimage
- شعارات البطولات: FotMob leaguelogo / TheSportsDB league badge (الدوري المصري + كأس مصر)
- صور اللاعبين: FotMob CDN (playerimages) من قوائم فرق FotMob ← TheSportsDB (strCutout/strThumb)

مفيش حقل موجود بيتغير — بس الناقص بيتعبى، ومعاه source لكل واحد:
  teams_rich:  crest + crest_source + field_sources.crest
  players_rich: image + image_source
  clubs.json:   logo_url + logo_source
والتقرير في docs/data/logos_images_report.json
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
from datetime import datetime, timezone, timedelta

DATA_DIR = pathlib.Path(__file__).resolve().parent.parent / "docs" / "data"
CAIRO = timezone(timedelta(hours=2))

UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
)

TEAMS_PATH = DATA_DIR / "teams_rich.json"
PLAYERS_PATH = DATA_DIR / "players_rich.json"
CLUBS_PATH = DATA_DIR / "clubs.json"
COMP_PATH = DATA_DIR / "competition_logos.json"
REPORT_PATH = DATA_DIR / "logos_images_report.json"

FETCH_CACHE: dict[str, tuple[int, str, bytes, str]] = {}
STATS = {
    "candidate_urls_failed": 0,
    "failed_urls": [],
    "http_requests": 0,
}


def now_cairo() -> str:
    return datetime.now(CAIRO).replace(microsecond=0).isoformat()


def log(msg: str) -> None:
    print(msg, flush=True)


def fetch(url: str, timeout: int = 18, max_bytes: int | None = None, headers: dict | None = None):
    """GET <url>. يرجع (status, content_type, body, error)."""
    h = {
        "User-Agent": UA,
        "Accept": "image/avif,image/webp,image/png,image/svg+xml,image/*,*/*;q=0.8",
        "Accept-Language": "en-US,en;q=0.9,ar;q=0.8",
    }
    if headers:
        h.update(headers)
    req = urllib.request.Request(url, headers=h)
    STATS["http_requests"] += 1
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            ct = (resp.headers.get("Content-Type") or "").split(";")[0].strip().lower()
            body = resp.read(max_bytes) if max_bytes else resp.read()
            return resp.status, ct, body, ""
    except urllib.error.HTTPError as e:
        ct = (e.headers.get("Content-Type") or "").split(";")[0].strip().lower() if e.headers else ""
        try:
            body = e.read(2048) if e.fp else b""
        except Exception:
            body = b""
        return e.code, ct, body, f"HTTP {e.code}"
    except Exception as e:  # timeout, DNS, SSL...
        return 0, "", b"", str(e)[:160]


def json_get(url: str, timeout: int = 18):
    status, ct, body, err = fetch(url, timeout=timeout, headers={"Accept": "application/json"})
    if status != 200 or not body:
        return None, f"status={status} err={err}"
    try:
        return json.loads(body.decode("utf-8", "replace")), ""
    except Exception as e:
        return None, f"json error: {e}"


def image_bytes_ok(ct: str, body: bytes) -> bool:
    if not body or len(body) < 200:
        return False
    head = body[:1024]
    if b"<svg" in head or b"<?xml" in head:
        return True
    if head.startswith(b"\x89PNG\r\n\x1a\n"):
        return True
    if head.startswith(b"\xff\xd8\xff"):
        return True
    if head[:6] in (b"GIF87a", b"GIF89a"):
        return True
    if head[:4] == b"RIFF" and head[8:12] == b"WEBP":
        return True
    if head.lstrip().startswith(b"<"):
        return False  # html error page
    return ct.startswith("image/")


def check_image(url: str, timeout: int = 18) -> tuple[bool, dict]:
    """يتأكد إن الرابط صورة حقيقية (200 + صورة). الكاش بالـ URL."""
    if not url or not url.startswith("http"):
        return False, {"url": url, "ok": False, "reason": "bad url"}
    if url in FETCH_CACHE:
        status, ct, body, err = FETCH_CACHE[url]
    else:
        status, ct, body, err = fetch(url, timeout=timeout, max_bytes=4096)
        # نخزن أول 4KB بس (كافي للتحقق)
        FETCH_CACHE[url] = (status, ct, body, err)
        time.sleep(0.03)
    ok = status == 200 and image_bytes_ok(ct, body)
    info = {"url": url, "ok": ok, "status": status, "content_type": ct, "bytes_read": len(body)}
    if not ok:
        STATS["candidate_urls_failed"] += 1
        if len(STATS["failed_urls"]) < 300:
            STATS["failed_urls"].append({"url": url, "status": status, "content_type": ct, "error": err})
    return ok, info


# ---------------------------------------------------------------- تطبيع الأسماء

DROP_TEAM_TOKENS = {
    "fc", "sc", "cf", "cd", "club", "football", "sport", "sports", "team", "the",
    "of", "aif", "fk", "sk", "ac", "as", "ca", "bk", "if", "afc", "cfc",
}
ARABIC_ARTICLES = {"al", "el", "ben", "bin", "de", "da", "dos", "van", "von", "del", "la", "le", "du"}

NAME_VARIANTS = {
    "mohammed": "mohamed", "mohammad": "mohamed", "muhammad": "mohamed",
    "mohamad": "mohamed", "mohmd": "mohamed", "mohamed": "mohamed",
    "ahmad": "ahmed", "ahmet": "ahmed",
    "youssef": "youssef", "yousseff": "youssef", "yusuf": "youssef", "yousef": "youssef",
    "youssif": "youssef", "yousuf": "youssef",
    "hussein": "hussein", "hussien": "hussein", "hosein": "hussein", "hossein": "hussein",
    "hassan": "hassan", "hasan": "hassan",
    "ibrahim": "ibrahim", "ibraheem": "ibrahim",
    "ismail": "ismail", "ismaeel": "ismail", "esmail": "ismail",
    "abdelrahman": "abdulrahman", "abdelrahman": "abdulrahman",
    "abdullah": "abdullah", "abdallah": "abdullah", "abdalla": "abdullah",
    "omr": "omar", "umer": "omar",
    "kareem": "karim", "kerim": "karim",
    "mahmoud": "mahmoud", "mahmood": "mahmoud",
    "mostafa": "mostafa", "mustafa": "mostafa", "moustafa": "mostafa",
    "tarek": "tarek", "tareq": "tarek", "tarik": "tarek",
    "wael": "wael", "wail": "wael",
    "amr": "amr", "amro": "amr",
    "ashraf": "ashraf", "ashraff": "ashraf",
    "salah": "salah", "salh": "salah",
    "saeed": "saeed", "said": "saeed", "syed": "saeed",
    "nasser": "nasser", "naser": "nasser",
    "khaled": "khaled", "khalid": "khaled",
    "walid": "walid", "waled": "walid",
    "taha": "taha", "taaha": "taha",
    "ziad": "ziad", "ziyad": "ziad",
    "adel": "adel", "adil": "adel",
    "ayman": "ayman", "aiman": "ayman",
    "hany": "hany", "hani": "hany",
    "samir": "samir", "sameer": "samir",
    "amir": "amir", "ameer": "amir",
    "yasser": "yasser", "yaser": "yasser",
    "nabil": "nabil", "nabeel": "nabil",
    "gaber": "gaber", "jaber": "gaber",
    "gamal": "gamal", "jamal": "gamal",
    "gehad": "gehad", "gihad": "gehad",
    "hamza": "hamza", "hamzah": "hamza",
    "maged": "maged", "majed": "maged",
    "mazen": "mazen", "mazan": "mazen",
    "ramy": "ramy", "rami": "ramy",
    "shady": "shady", "shadi": "shady",
    "wessam": "wessam", "wisam": "wessam", "wissam": "wessam",
    "bashar": "bashar", "bashaar": "bashar",
    "fares": "fares", "faris": "fares",
    "ghaly": "ghaly", "ghali": "ghaly",
    "mahdy": "mahdi", "mehdi": "mahdi", "mahdi": "mahdi",
    "sami": "sami", "samee": "sami",
    "sherif": "sherif", "sharif": "sherif", "shareef": "sherif",
    "tamer": "tamer", "tamir": "tamer",
    "amr": "amr",
    "el": "al", "al": "al",
}


def strip_accents(s: str) -> str:
    s = unicodedata.normalize("NFKD", s or "")
    return "".join(ch for ch in s if not unicodedata.combining(ch))


def ascii_lower(s: str) -> str:
    s = strip_accents(s or "").lower()
    s = s.replace("ø", "o").replace("ł", "l").replace("đ", "d").replace("ß", "ss")
    s = re.sub(r"[^a-z0-9 ]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def team_key(name: str) -> tuple[str, ...]:
    toks = [t for t in ascii_lower(name).split() if t]
    toks = [NAME_VARIANTS.get(t, t) for t in toks]
    toks = [t for t in toks if t not in DROP_TEAM_TOKENS and t not in ARABIC_ARTICLES]
    if not toks:
        toks = ascii_lower(name).split()
    return tuple(toks)


def player_key(name: str) -> tuple[str, ...]:
    toks = [t for t in ascii_lower(name).split() if t]
    toks = [NAME_VARIANTS.get(t, t) for t in toks]
    # لو فيه توكن عربي (ال / عبد...) نشيله للمقارنة
    toks = [t for t in toks if t not in ARABIC_ARTICLES]
    # عبد الرحمن / عبدالرحمن
    out = []
    for i, t in enumerate(toks):
        if t == "abd" and i + 1 < len(toks):
            continue
        if t.startswith("abd") and len(t) > 4:
            out.append("abdul" + t[3:])
        else:
            out.append(t)
    return tuple(out) if out else tuple(toks)


def similarity(a: tuple[str, ...], b: tuple[str, ...]) -> float:
    if not a or not b:
        return 0.0
    if a == b:
        return 1.0
    sa, sb = set(a), set(b)
    inter = len(sa & sb)
    union = len(sa | sb)
    jac = inter / union if union else 0.0
    if sa == sb:
        return 0.97
    # تطابق جزئي قوي (اسم أطول فيه كل اسم أقصر)
    if sa <= sb or sb <= sa:
        return 0.8 + 0.15 * jac
    return jac


# ---------------------------------------------------------------- FotMob

FOTMOB_BASES = [
    "https://www.fotmob.com/api",
    "https://apigw.fotmob.com/api",
]

ALIASES = {
    "al ittehad": "Al Ittihad Alexandria",
    "el geish": "Tala'ea El Gaish",
    "el gounah": "El Gouna",
    "abo qir semad": "Abu Qir Semad",
    "al mokawloon al arab": "Al Mokawloon",
    "national bank of egypt": "National Bank of Egypt",
    "modern sport fc": "Modern Sport",
    "zed fc": "ZED FC",
    "el qanah fc": "El Qanah",
    "al riyadh sc": "Al Riyadh",
    "deportivo a coruna": "Deportivo La Coruna",
    "al masry": "Al Masry",
    "ghazl el mehalla": "Ghazl El Mahalla",
    "petrojet": "Petrojet",
    "adelaide united fc": "Adelaide United",
    "ulson hd": "Ulsan HD",
    "ulsan hd": "Ulsan HD",
    "sparta praha": "Sparta Prague",
    "mjallby aif": "Mjallby",
    "shabab al urdon": "Shabab Al Ordon",
    "armée patriotique rwandaise": "APR FC",
    "armee patriotique rwandaise": "APR FC",
    "p. bazar brothers": "Bazar Brothers",
    "olympique real de bangui": "Olympique Real de Bangui",
    "mighty wanderers be forward fc": "Mighty Wanderers",
    "welwalo adigrat uni": "Welwalo Adigrat University",
    "nations fc": "Nations FC",
    "the panthers": "The Panthers",
    "panthere": "Panthere",
    "rayon sports": "Rayon Sports",
    "tusker fc": "Tusker",
    "shooting stars": "Shooting Stars",
    "mogadishu city": "Mogadishu City",
    "medeama sc": "Medeama SC",
    "rivers united": "Rivers United",
    "power dynamos": "Power Dynamos",
    "stade malien": "Stade Malien",
    "san pedro": "San Pedro",
    "teungueth": "Teungueth",
    "vipers": "Vipers SC",
    "medina united": "Medina United",
    "lijabatho": "Lijabatho",
    "star sport academy": "Star Sport Academy",
    "scottland f.c.": "Scottland FC",
    "sidama bunna": "Sidama Bunna",
    "merriekh bentiu": "Merriekh Bentiu",
    "watanga": "Watanga",
    "mangasport": "Mangasport",
    "rahimo": "Rahimo",
    "nsingizini hotspurs": "Nsingizini Hotspurs",
    "wiliete sc": "Wiliete SC",
    "petro luanda": "Petro de Luanda",
    "tp mazembe": "TP Mazembe",
    "moghreb as de fes": "Maghreb AS de Fes",
    "neftchi fargona": "Neftchi Fergana",
    "tractor fc": "Tractor SC",
    "thai port fc": "Port FC",
    "manila digger": "Manila Digger",
    "svay rieng": "Svay Rieng",
    "phnom penh crown": "Phnom Penh Crown",
    "persib bandung": "Persib Bandung",
    "shanghai shenhua": "Shanghai Shenhua",
    "nasaf qarshi": "Nasaf Qarshi",
    "tampines rovers": "Tampines Rovers",
    "pohang steelers": "Pohang Steelers",
    "sparta praha": "Sparta Prague",
}


def walk_dicts(obj):
    if isinstance(obj, dict):
        yield obj
        for v in obj.values():
            yield from walk_dicts(v)
    elif isinstance(obj, list):
        for v in obj:
            yield from walk_dicts(v)


def fotmob_search(query: str) -> list[dict]:
    """نتيجة بحث FotMob: قائمة مرشحين {id, name, kind}."""
    out: list[dict] = []
    q = urllib.parse.quote(query)
    for base in FOTMOB_BASES:
        data, err = json_get(f"{base}/searchapi/suggest?term={q}&lang=en")
        if data is None:
            data, err2 = json_get(f"{base}/search/suggest?term={q}&lang=en")
            if data is None:
                continue
        for d in walk_dicts(data):
            if not isinstance(d, dict):
                continue
            pid = d.get("id")
            nm = d.get("name") or d.get("teamName") or d.get("title")
            if isinstance(pid, int) and isinstance(nm, str) and nm.strip():
                kind = str(d.get("type") or d.get("kind") or "").lower()
                if "player" in kind:
                    continue
                if "position" in d and "shirtNumber" in d:
                    continue
                out.append({"id": pid, "name": nm.strip(), "kind": kind or "team"})
        if out:
            break
    # شيل التكرار
    seen = set()
    uniq = []
    for c in out:
        if c["id"] not in seen:
            seen.add(c["id"])
            uniq.append(c)
    return uniq


def pick_team_match(query: str, target_name: str, candidates: list[dict]) -> dict | None:
    tk = team_key(target_name)
    best = None
    best_score = 0.0
    for c in candidates:
        ck = team_key(c["name"])
        sc = similarity(tk, ck)
        if query:
            qk = team_key(query)
            sc = max(sc, similarity(qk, ck))
        if sc > best_score:
            best_score, best = sc, c
    if best and best_score >= 0.78:
        return {**best, "score": round(best_score, 2)}
    return None


_FOTMOB_SEARCH_MEMO: dict[str, dict | None] = {}


def fotmob_find_team(name: str) -> dict | None:
    if name in _FOTMOB_SEARCH_MEMO:
        return _FOTMOB_SEARCH_MEMO[name]
    queries = []
    alias = ALIASES.get(ascii_lower(name))
    if alias:
        queries.append(alias)
    queries.append(name)
    nk = " ".join(team_key(name))
    if nk and nk != ascii_lower(name):
        queries.append(nk.title())
    candidates = []
    for q in queries:
        c = fotmob_search(q)
        if c:
            candidates.extend(c)
            m = pick_team_match(q, name, candidates)
            if m:
                _FOTMOB_SEARCH_MEMO[name] = m
                return m
    if not candidates and nk:
        c = fotmob_search(nk)
        if c:
            m = pick_team_match("", name, c)
            if m:
                _FOTMOB_SEARCH_MEMO[name] = m
                return m
    _FOTMOB_SEARCH_MEMO[name] = None
    return None


_FOTMOB_SQUAD_MEMO: dict[int, list[dict]] = {}


def fotmob_squad(team_id: int) -> list[dict]:
    if team_id in _FOTMOB_SQUAD_MEMO:
        return _FOTMOB_SQUAD_MEMO[team_id]
    players: list[dict] = []
    for base in FOTMOB_BASES:
        data, err = json_get(f"{base}/teams?id={team_id}")
        if data is None:
            continue
        for d in walk_dicts(data):
            if not isinstance(d, dict):
                continue
            pid = d.get("id")
            nm = d.get("name")
            if not (isinstance(pid, int) and isinstance(nm, str) and nm.strip()):
                continue
            if pid == team_id:
                continue
            is_player = any(k in d for k in ("role", "shirtNumber", "shirt_number", "positionIds", "positionId"))
            is_player = is_player or ("position" in d and "teamId" in d)
            if is_player:
                players.append({"id": pid, "name": nm.strip()})
        if players:
            break
        # ممكن الفريق ميكونش ليه ناشئة (squad فاضي) — نوقف بعد أول رد ناجح
        if data is not None:
            break
    # شيل التكرار
    seen = set()
    uniq = []
    for p in players:
        if p["id"] not in seen:
            seen.add(p["id"])
            uniq.append(p)
    _FOTMOB_SQUAD_MEMO[team_id] = uniq
    return uniq


def match_in_squad(player_name: str, squad: list[dict]) -> dict | None:
    """تطابق دقيق/متسامح بس جوه قائمة نفس الفريق، وبس لو المرشح واحد."""
    pk = player_key(player_name)
    if not pk:
        return None
    exact, strong, weak = [], [], []
    for c in squad:
        ck = player_key(c["name"])
        if not ck:
            continue
        if ck == pk:
            exact.append(c)
        elif set(ck) == set(pk):
            strong.append(c)
        else:
            sc = similarity(pk, ck)
            if sc >= 0.78:
                weak.append((sc, c))
    if len(exact) == 1:
        return exact[0]
    if len(strong) == 1:
        return strong[0]
    if not exact and not strong and len(weak) == 1:
        return weak[0][1]
    return None


# ---------------------------------------------------------------- TheSportsDB

TSDB_KEYS = ["3", "123"]
_TSDB_TEAM_MEMO: dict[str, dict | None] = {}
_TSDB_SQUAD_MEMO: dict[str, list[dict]] = {}


def tsdb_get(endpoint: str):
    for key in TSDB_KEYS:
        url = f"https://www.thesportsdb.com/api/v1/json/{key}/{endpoint}"
        data, err = json_get(url)
        if isinstance(data, dict):
            return data
    return None


def tsdb_find_team(name: str) -> dict | None:
    if name in _TSDB_TEAM_MEMO:
        return _TSDB_TEAM_MEMO[name]
    queries = []
    alias = ALIASES.get(ascii_lower(name))
    if alias:
        queries.append(alias)
    queries.append(name)
    if " " in name:
        queries.append(name.split()[0] + " " + name.split()[-1])
    for q in queries:
        data = tsdb_get("searchteams.php?t=" + urllib.parse.quote(q))
        teams = (data or {}).get("teams") or []
        best = None
        best_sc = 0.0
        tk = team_key(name)
        for t in teams:
            if not isinstance(t, dict):
                continue
            tn = t.get("strTeam") or ""
            sc = similarity(tk, team_key(tn))
            qk = team_key(q)
            sc = max(sc, similarity(qk, team_key(tn)))
            if sc > best_sc:
                best_sc, best = sc, t
        if best and best_sc >= 0.78:
            res = {
                "id": best.get("idTeam"),
                "name": best.get("strTeam"),
                "badge": best.get("strTeamBadge") or best.get("strTeamLogo"),
                "logo": best.get("strTeamLogo") or best.get("strTeamBadge"),
            }
            _TSDB_TEAM_MEMO[name] = res
            return res
    _TSDB_TEAM_MEMO[name] = None
    return None


def tsdb_squad(team_id: str) -> list[dict]:
    if team_id in _TSDB_SQUAD_MEMO:
        return _TSDB_SQUAD_MEMO[team_id]
    data = tsdb_get("lookup_all_players.php?id=" + urllib.parse.quote(str(team_id)))
    arr = (data or {}).get("player") or []
    out = []
    for p in arr if isinstance(arr, list) else []:
        if not isinstance(p, dict):
            continue
        nm = p.get("strPlayer")
        if not nm:
            continue
        img = p.get("strCutout") or p.get("strThumb") or p.get("strRender")
        out.append({
            "id": p.get("idPlayer"),
            "name": nm,
            "image": img if isinstance(img, str) and img.startswith("http") else None,
        })
    _TSDB_SQUAD_MEMO[team_id] = out
    return out


def tsdb_search_player(name: str, team_name: str) -> dict | None:
    """بحث مباشر باسم اللاعب ومطابقة اسم الفريق كمان."""
    data = tsdb_get("searchplayers.php?p=" + urllib.parse.quote(name))
    arr = (data or {}).get("player") or []
    if not isinstance(arr, list):
        return None
    pk = player_key(name)
    tk = team_key(team_name)
    hits = []
    for p in arr:
        if not isinstance(p, dict):
            continue
        nm = p.get("strPlayer") or ""
        img = p.get("strCutout") or p.get("strThumb") or p.get("strRender")
        if not (isinstance(img, str) and img.startswith("http")):
            continue
        score = similarity(pk, player_key(nm))
        if score < 0.9:
            continue
        pteam = p.get("strTeam") or ""
        hist = p.get("strTeam2") or ""
        tscore = max(similarity(tk, team_key(pteam)), similarity(tk, team_key(hist)) if hist else 0.0)
        if tscore >= 0.6:
            hits.append((score + tscore, p, img))
    if len(hits) == 1:
        return {"name": hits[0][1].get("strPlayer"), "image": hits[0][2]}
    if hits:
        hits.sort(key=lambda x: -x[0])
        return {"name": hits[0][1].get("strPlayer"), "image": hits[0][2]}
    return None


# ---------------------------------------------------------------- JoseArroyave/football-logos

_FOOTBALL_LOGOS_INDEX: dict[tuple[str, ...], str] | None = None


def football_logos_index() -> dict[tuple[str, ...], str]:
    global _FOOTBALL_LOGOS_INDEX
    if _FOOTBALL_LOGOS_INDEX is not None:
        return _FOOTBALL_LOGOS_INDEX
    idx: dict[tuple[str, ...], str] = {}
    try:
        data, err = json_get(
            "https://api.github.com/repos/JoseArroyave/football-logos/git/trees/main?recursive=1",
            timeout=30,
        )
        if isinstance(data, dict):
            for item in data.get("tree") or []:
                p = item.get("path") or ""
                if item.get("type") != "blob":
                    continue
                if not p.lower().endswith((".svg", ".png")):
                    continue
                stem = pathlib.Path(p).stem
                key = team_key(stem)
                if key:
                    # فضّل svg
                    if key not in idx or p.lower().endswith(".svg"):
                        idx[key] = p
    except Exception as e:
        log(f"football-logos tree error: {e}")
    _FOOTBALL_LOGOS_INDEX = idx
    log(f"football-logos index: {len(idx)} logo")
    return idx


def football_logo_url(name: str) -> str | None:
    idx = football_logos_index()
    if not idx:
        return None
    key = team_key(name)
    if key in idx:
        return "https://raw.githubusercontent.com/JoseArroyave/football-logos/main/" + urllib.parse.quote(idx[key])
    # أقرب تطابق
    best = None
    best_sc = 0.0
    for k, p in idx.items():
        sc = similarity(key, k)
        if sc > best_sc:
            best_sc, best = sc, p
    if best and best_sc >= 0.9:
        return "https://raw.githubusercontent.com/JoseArroyave/football-logos/main/" + urllib.parse.quote(best)
    return None


# ---------------------------------------------------------------- Wikipedia

def wikipedia_logo_url(name: str) -> str | None:
    """صورة صندوق المعلومات من ويكيبيديا الإنجليزية (عادةً شعار النادي)."""
    try:
        q = urllib.parse.quote(name)
        data, err = json_get(
            "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch="
            f"{q}%20football%20club&format=json&srlimit=3&srnamespace=0"
        )
        hits = ((data or {}).get("query") or {}).get("search") or []
        for h in hits:
            title = h.get("title") or ""
            sc = similarity(team_key(name), team_key(title))
            if sc < 0.55:
                continue
            tq = urllib.parse.quote(title)
            d2, _ = json_get(
                "https://en.wikipedia.org/w/api.php?action=query&titles="
                f"{tq}&prop=pageimages&piprop=original|thumbnail&pithumbsize=400&format=json&redirects=1"
            )
            pages = ((d2 or {}).get("query") or {}).get("pages") or {}
            for page in pages.values():
                orig = (page.get("original") or {}).get("source")
                thumb = (page.get("thumbnail") or {}).get("source")
                url = orig or thumb
                if url and url.startswith("http"):
                    return url
    except Exception as e:
        log(f"wikipedia error {name}: {e}")
    return None


# ---------------------------------------------------------------- حلول الشعارات

def resolve_team_crest(name: str, log_fail: list) -> dict | None:
    """يدور على شعار متأكد منه لأي فريق. يرجع {url, source} أو None."""
    # 1) FotMob
    try:
        team = fotmob_find_team(name)
        if team:
            url = f"https://images.fotmob.com/image_resources/logo/teamlogo/{team['id']}.png"
            ok, info = check_image(url)
            if ok:
                return {"url": url, "source": "fotmob.com", "match": team["name"]}
            log_fail.append({"team": name, "source": "fotmob", "url": url, "status": info.get("status")})
    except Exception as e:
        log(f"fotmob crest error {name}: {e}")
    # 2) TheSportsDB
    try:
        team = tsdb_find_team(name)
        if team:
            for url in (team.get("badge"), team.get("logo")):
                if not url:
                    continue
                ok, info = check_image(url)
                if ok:
                    return {"url": url, "source": "thesportsdb.com", "match": team["name"]}
                log_fail.append({"team": name, "source": "thesportsdb", "url": url, "status": info.get("status")})
    except Exception as e:
        log(f"thesportsdb crest error {name}: {e}")
    # 3) football-logos repo
    try:
        url = football_logo_url(name)
        if url:
            ok, info = check_image(url)
            if ok:
                return {"url": url, "source": "github.com/JoseArroyave/football-logos", "match": "repo"}
            log_fail.append({"team": name, "source": "football-logos", "url": url, "status": info.get("status")})
    except Exception as e:
        log(f"football-logos crest error {name}: {e}")
    # 4) Wikipedia
    try:
        url = wikipedia_logo_url(name)
        if url:
            ok, info = check_image(url)
            if ok:
                return {"url": url, "source": "wikipedia.org", "match": "pageimage"}
            log_fail.append({"team": name, "source": "wikipedia", "url": url, "status": info.get("status")})
    except Exception as e:
        log(f"wikipedia crest error {name}: {e}")
    return None


def resolve_competition_logo(names: list[str]) -> dict | None:
    """يدور على شعار بطولة (FotMob leaguelogo → TheSportsDB)."""
    # FotMob leagues search
    for nm in names:
        try:
            candidates = fotmob_search(nm)
            nmk = team_key(nm)
            for c in candidates:
                if similarity(nmk, team_key(c["name"])) < 0.6:
                    continue
                url = f"https://images.fotmob.com/image_resources/logo/leaguelogo/{c['id']}.png"
                ok, info = check_image(url)
                if ok:
                    return {"url": url, "source": "fotmob.com", "match": c["name"], "id": c["id"]}
        except Exception as e:
            log(f"fotmob league error {nm}: {e}")
    # TheSportsDB leagues
    for nm in names:
        try:
            data = tsdb_get("search_all_leagues.php?c=Egypt&s=Soccer")
            leagues = (data or {}).get("countries") or (data or {}).get("leagues") or []
            for lg in leagues if isinstance(leagues, list) else []:
                if not isinstance(lg, dict):
                    continue
                lname = lg.get("strLeague") or ""
                if similarity(team_key(nm), team_key(lname)) < 0.6:
                    continue
                for key in ("strBadge", "strLogo", "strTrophy"):
                    url = lg.get(key)
                    if isinstance(url, str) and url.startswith("http"):
                        ok, info = check_image(url)
                        if ok:
                            return {"url": url, "source": "thesportsdb.com", "match": lname, "id": lg.get("idLeague")}
        except Exception as e:
            log(f"thesportsdb league error {nm}: {e}")
    return None


# ---------------------------------------------------------------- صور اللاعبين

def resolve_player_image_via_fotmob(player: dict) -> dict | None:
    team_name = player.get("team") or ""
    pname = player.get("name") or ""
    if not pname:
        return None
    team = fotmob_find_team(team_name)
    if not team:
        return None
    squad = fotmob_squad(team["id"])
    if not squad:
        return None
    hit = match_in_squad(pname, squad)
    if not hit:
        return None
    url = f"https://images.fotmob.com/image_resources/playerimages/{hit['id']}.png"
    ok, info = check_image(url)
    if ok:
        return {"url": url, "source": "fotmob.com", "match": hit["name"], "fotmob_id": hit["id"]}
    return None


def resolve_player_image_via_tsdb(player: dict) -> dict | None:
    team_name = player.get("team") or ""
    pname = player.get("name") or ""
    team = tsdb_find_team(team_name)
    if team and team.get("id"):
        squad = tsdb_squad(team["id"])
        hit = match_in_squad(pname, [p for p in squad if p.get("image")])
        if hit:
            ok, info = check_image(hit["image"])
            if ok:
                return {"url": hit["image"], "source": "thesportsdb.com", "match": hit["name"]}
    # بحث مباشر بالاسم
    hit = tsdb_search_player(pname, team_name)
    if hit:
        ok, info = check_image(hit["image"])
        if ok:
            return {"url": hit["image"], "source": "thesportsdb.com", "match": hit["name"]}
    return None


# ---------------------------------------------------------------- main

def save_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    tmp.replace(path)
    log(f"wrote {path.name} ({path.stat().st_size} bytes)")


def main() -> int:
    started = time.time()
    report = {
        "updated_at": now_cairo(),
        "sources": {
            "teams": ["images.fotmob.com teamlogo", "thesportsdb.com", "JoseArroyave/football-logos", "wikipedia.org"],
            "players": ["images.fotmob.com playerimages", "thesportsdb.com"],
            "competitions": ["images.fotmob.com leaguelogo", "thesportsdb.com"],
        },
        "teams_missing_before": 0,
        "teams_logos_added": 0,
        "teams_logo_sources": {},
        "teams_still_missing": [],
        "clubs_missing_before": 0,
        "clubs_logos_added": 0,
        "clubs_still_missing": [],
        "players_missing_before": 0,
        "player_images_added": 0,
        "player_image_sources": {},
        "players_still_missing": 0,
        "players_still_missing_by_team": {},
        "competition_logos": {},
        "candidate_urls_failed": 0,
        "failed_urls": [],
        "failed_candidates": [],
    }

    # ---------- 1) شعارات الفرق في teams_rich.json
    teams = None
    try:
        teams = json.loads(TEAMS_PATH.read_text(encoding="utf-8"))
    except Exception as e:
        log(f"teams_rich.json read error: {e}")
    crest_cache: dict[str, dict | None] = {}
    if isinstance(teams, dict):
        missing = [(k, v) for k, v in teams.items() if isinstance(v, dict) and not v.get("crest")]
        report["teams_missing_before"] = len(missing)
        log(f"teams_rich: {len(teams)} فريق، {len(missing)} بدون شعار")
        # الأولوية للفرق اللي ليها لاعيبة ناقصة أو فرق مصرية
        for i, (k, v) in enumerate(missing, 1):
            name = v.get("name") or ""
            res = resolve_team_crest(name, report["failed_candidates"])
            if res:
                v["crest"] = res["url"]
                v["crest_source"] = res["source"]
                fs = v.get("field_sources") if isinstance(v.get("field_sources"), dict) else {}
                fs["crest"] = res["source"]
                v["field_sources"] = fs
                crest_cache[name] = res
                report["teams_logos_added"] += 1
                report["teams_logo_sources"][res["source"]] = report["teams_logo_sources"].get(res["source"], 0) + 1
                log(f"[{i}/{len(missing)}] ✓ {name} ← {res['source']} ({res.get('match')})")
            else:
                crest_cache[name] = None
                report["teams_still_missing"].append({"team_id": k, "name": name})
                log(f"[{i}/{len(missing)}] ✗ {name} (مفيش شعار متأكد)")
        if report["teams_logos_added"]:
            save_json(TEAMS_PATH, teams)

    # ---------- 2) شعارات البطولات (الدوري المصري + كأس مصر)
    comps = []
    existing_comp = {}
    try:
        old = json.loads(COMP_PATH.read_text(encoding="utf-8"))
        for c in old.get("competitions") or []:
            if isinstance(c, dict) and c.get("key"):
                existing_comp[c["key"]] = c
    except Exception:
        pass
    comp_targets = [
        {"key": "egyptian_premier_league", "name": "Egyptian Premier League", "name_ar": "الدوري المصري", "competition_id": 552, "queries": ["Egyptian Premier League", "Egypt Premier League", "Egyptian League"]},
        {"key": "egypt_cup", "name": "Egypt Cup", "name_ar": "كأس مصر", "competition_id": None, "queries": ["Egypt Cup", "Egyptian Cup"]},
    ]
    for target in comp_targets:
        prev = existing_comp.get(target["key"])
        if prev and prev.get("logo_url") and check_image(prev["logo_url"])[0]:
            comps.append(prev)
            report["competition_logos"][target["key"]] = prev
            continue
        res = resolve_competition_logo(target["queries"])
        entry = {
            "key": target["key"],
            "name": target["name"],
            "name_ar": target["name_ar"],
            "competition_id": target["competition_id"],
            "logo_url": res["url"] if res else None,
            "source": res["source"] if res else None,
            "verified": bool(res),
            "match": res.get("match") if res else None,
        }
        comps.append(entry)
        report["competition_logos"][target["key"]] = entry
        log(f"بطولة {target['name_ar']}: {'✓ ' + res['source'] + ' ' + str(res['url']) if res else '✗ مفيش شعار متأكد'}")
    save_json(COMP_PATH, {"updated_at": now_cairo(), "competitions": comps})

    # ---------- 3) شعارات الأندية في clubs.json
    clubs = None
    try:
        raw_clubs = json.loads(CLUBS_PATH.read_text(encoding="utf-8"))
        clubs_wrapped = isinstance(raw_clubs, dict)
        clubs = raw_clubs.get("clubs") if clubs_wrapped else raw_clubs
        if not isinstance(clubs, list):
            clubs = None
    except Exception as e:
        log(f"clubs.json read error: {e}")
    if isinstance(clubs, list):
        missing_clubs = [c for c in clubs if isinstance(c, dict) and not c.get("logo_url")]
        report["clubs_missing_before"] = len(missing_clubs)
        log(f"clubs.json: {len(clubs)} نادي، {len(missing_clubs)} بدون شعار")
        for i, c in enumerate(missing_clubs, 1):
            name = (c.get("name") or "").strip()
            res = None
            # reuse from teams resolution
            for tname, tres in crest_cache.items():
                if tres and similarity(team_key(name), team_key(tname)) >= 0.85:
                    res = tres
                    break
            if not res:
                res = resolve_team_crest(name, report["failed_candidates"])
            if res:
                c["logo_url"] = res["url"]
                c["logo_source"] = res["source"]
                report["clubs_logos_added"] += 1
                log(f"[club {i}/{len(missing_clubs)}] ✓ {name} ← {res['source']}")
            else:
                report["clubs_still_missing"].append({"name": name, "competition": c.get("competition")})
                log(f"[club {i}/{len(missing_clubs)}] ✗ {name}")
        if report["clubs_logos_added"]:
            save_json(CLUBS_PATH, {"clubs": clubs} if clubs_wrapped else clubs)

    # ---------- 4) صور اللاعبين في players_rich.json
    pr = None
    try:
        pr = json.loads(PLAYERS_PATH.read_text(encoding="utf-8"))
    except Exception as e:
        log(f"players_rich.json read error: {e}")
    if isinstance(pr, dict) and isinstance(pr.get("players"), dict):
        players = pr["players"]
        missing_players = [p for p in players.values() if isinstance(p, dict) and not p.get("image")]
        report["players_missing_before"] = len(missing_players)
        log(f"players_rich: {len(players)} لاعب، {len(missing_players)} بدون صورة")
        # رتّب: الفرق المصرية الأول
        missing_players.sort(key=lambda p: (0 if p.get("competition_id") == 552 else 1, p.get("team") or "", p.get("name") or ""))

        results: dict[int, dict] = {}

        def work(item):
            idx, p = item
            try:
                r = resolve_player_image_via_fotmob(p)
                if r:
                    return idx, r
                r = resolve_player_image_via_tsdb(p)
                if r:
                    return idx, r
            except Exception as e:
                log(f"player error {p.get('name')}: {e}")
            return idx, None

        # pre-warm squads sequentially (FotMob + TSDB) per team عشان التوكنز/الكاش
        teams_order = []
        seen_t = set()
        for p in missing_players:
            t = (p.get("team") or "", p.get("team_id"))
            if t not in seen_t:
                seen_t.add(t)
                teams_order.append(t)
        log(f"prefetch {len(teams_order)} فريق...")
        for tname, _tid in teams_order:
            try:
                ft = fotmob_find_team(tname)
                if ft:
                    n = len(fotmob_squad(ft["id"]))
                    log(f"  FotMob {tname} → {ft['name']} ({ft['id']}) squad={n}")
                else:
                    log(f"  FotMob {tname} → مش موجود")
            except Exception as e:
                log(f"  FotMob prefetch {tname}: {e}")
            time.sleep(0.15)

        done = 0
        with ThreadPoolExecutor(max_workers=6) as pool:
            futs = [pool.submit(work, (i, p)) for i, p in enumerate(missing_players)]
            for fut in as_completed(futs):
                idx, r = fut.result()
                results[idx] = r
                done += 1
                if done % 25 == 0:
                    got = sum(1 for v in results.values() if v)
                    log(f"  players progress {done}/{len(missing_players)} — صور جديدة {got}")

        still_by_team: dict[str, int] = {}
        for i, p in enumerate(missing_players):
            r = results.get(i)
            if r:
                p["image"] = r["url"]
                p["image_source"] = "fotmob" if r["source"] == "fotmob.com" else "thesportsdb"
                report["player_images_added"] += 1
                report["player_image_sources"][r["source"]] = report["player_image_sources"].get(r["source"], 0) + 1
            else:
                report["players_still_missing"] += 1
                t = p.get("team") or "?"
                still_by_team[t] = still_by_team.get(t, 0) + 1
        report["players_still_missing_by_team"] = dict(sorted(still_by_team.items(), key=lambda x: -x[1]))
        if report["player_images_added"]:
            pr["updated_at"] = now_cairo()
            pr["image_sources"] = {k: v for k, v in report["player_image_sources"].items()}
            pr["image_source"] = "+".join(sorted(pr["image_sources"].keys()))
            # نخلي المفتاح القديم لو كان موجود زي ما هو — بس بنضيف_overall فوق
            save_json(PLAYERS_PATH, pr)

    report["candidate_urls_failed"] = STATS["candidate_urls_failed"]
    report["failed_urls"] = STATS["failed_urls"]
    report["http_requests"] = STATS["http_requests"]
    report["elapsed_seconds"] = round(time.time() - started, 1)
    save_json(REPORT_PATH, report)
    log("===== SUMMARY =====")
    log(json.dumps({k: v for k, v in report.items() if k not in ("failed_urls", "failed_candidates", "teams_still_missing", "clubs_still_missing", "players_still_missing_by_team")}, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
