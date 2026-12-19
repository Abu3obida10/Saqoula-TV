#!/usr/bin/env python3
"""بيانات غنية بالأرقام لكل فريق ولاعب — Saqoula TV.

المخرجات (كلها أرقام حقيقية من المصادر، وأي حقل مش موجود بيتشال خالص):

  docs/data/teams_rich.json   — فريق → أرقام الموسم + المعدلات + آخر 10 + الهداف/الصانع
  docs/data/team_form.json    — فريق → آخر 10 مباريات (نتيجة/خصم/تاريخ) + معدل النقاط
  docs/data/squads.json       — فريق → التشكيلة (رقم القميص/المركز/الصورة/إحصاءات)
  docs/data/players_rich.json — لاعب → إحصاءات الموسم وترتيبه في البطولة
  docs/data/teams_rich_report.json — الأرقام النهائية + الحقول اللي ملهاش مصدر

المصادر:
  1) ملفات الريبو نفسها (كلها متجمّعة قبل كده من 365scores والوركر):
     standings.json · clubs.json · scorers_*.json · player_stats.json · lineups.json
     player_names_ar.json · crests_worker.json · results_recent.json
  2) 365scores مباشرة (وقت التشغيل بس، بالكاش 12 ساعة):
     /web/games/results/?competitors=<id>  → آخر نتايج الفريق
     /web/standings/?competitions=<id>&seasonNum=<n> → آخر 5 مواسم (مركز/نقاط/أهداف)

قواعد صاحب المشروع:
  - ممنوع اختراع بيانات. الحقل اللي مش من مصدر = يتشال (مش null ومش 0).
  - مفيش تعديل في app/ ولا في أي مشروع تاني.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import re
import sys
import time
import unicodedata
import urllib.parse
import urllib.request

try:  # pragma: no cover
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None

try:  # حارس last5 المشترك (scripts/last5_guard.py) — نفس قواعد «آخر مباريات»: ممنوع مستقبلي/سالب/ناقص/مكرر
    import last5_guard as _last5_guard
except Exception as _last5_err:  # pragma: no cover — الحارس مش موجود؟ القاعدة محفوظة هنا كمان
    _last5_guard = None

TZ = "Africa/Cairo"
DATA_DIR = pathlib.Path("docs/data")

API_ROOT = "https://webws.365scores.com"
API_PARAMS = {
    "appTypeId": 5,
    "langId": 1,
    "timezoneName": TZ,
    "userCountryId": 63,
}
UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)

RESULTS_URL = f"{API_ROOT}/web/games/results/"
STANDINGS_URL = f"{API_ROOT}/web/standings/"

SOURCE = "365scores.com"

CACHE_TTL = dt.timedelta(hours=12)      # تحديث كل فريق/بطولة كل 12 ساعة
HISTORY_SEASONS = 5                     # آخر 5 مواسم
LAST_N = 10                             # آخر 10 مباريات
MAX_TEAMS_PER_RUN = 700                 # سقف الطلبات في التشغيلة
FOCUS_TEAMS = (131, 8200, 105)          # ريال مدريد · الأهلي · مانشستر يونايتد
# بطولات منتخبات (مش أندية) — مش داخلة في ملفات الأندية
NATIONAL_COMPS = {588, 5452, 5582, 5930, 6196, 7016}

OUT_TEAMS = DATA_DIR / "teams_rich.json"
OUT_FORM = DATA_DIR / "team_form.json"
OUT_SQUADS = DATA_DIR / "squads.json"
OUT_PLAYERS = DATA_DIR / "players_rich.json"
OUT_REPORT = DATA_DIR / "teams_rich_report.json"

CACHE_RESULTS = DATA_DIR / "team_rich_cache.json"
CACHE_HISTORY = DATA_DIR / "team_history_cache.json"

POSITION_ORDER = {"GK": 0, "DF": 1, "MF": 2, "FW": 3}


# ------------------------------------------------------------------ أدوات عامة


def now_cairo() -> dt.datetime:
    if ZoneInfo is not None:
        return dt.datetime.now(ZoneInfo(TZ))
    return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))


def load_json(path: pathlib.Path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def write_json(path: pathlib.Path, payload, indent: int | None = None) -> int:
    path.parent.mkdir(parents=True, exist_ok=True)
    if indent is None:
        text = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    else:
        text = json.dumps(payload, ensure_ascii=False, indent=indent)
    path.write_text(text + "\n", encoding="utf-8")
    size = path.stat().st_size
    print(f"wrote {path} ({size / 1024:.0f} KB)")
    return size


def parse_iso(value) -> dt.datetime | None:
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        return dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None


def strip_empty(value):
    """يشيل None و{} و[] — الحقل الغائب ما يتكتبش خالص (مش null ومش 0)."""
    if isinstance(value, dict):
        out = {}
        for key, item in value.items():
            cleaned = strip_empty(item)
            if cleaned is None:
                continue
            if isinstance(cleaned, (dict, list)) and not cleaned:
                continue
            out[key] = cleaned
        return out
    if isinstance(value, list):
        items = [strip_empty(item) for item in value]
        return [item for item in items if item is not None and item != {} and item != []]
    return value


AR_DIACRITICS = re.compile(r"[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed]")


def norm_name(value) -> str:
    """تطبيع الاسم للمطابقة بس (مش للعرض): توحيد الهمزات والتاء المربوطة واللام."""
    if not isinstance(value, str):
        return ""
    text = unicodedata.normalize("NFKC", value)
    text = AR_DIACRITICS.sub("", text)
    text = text.replace("ـ", "")
    text = re.sub(r"[^\w\s]", " ", text)
    text = (
        text.replace("أ", "ا")
        .replace("إ", "ا")
        .replace("آ", "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
        .replace("ؤ", "و")
        .replace("ئ", "ي")
    )
    text = re.sub(r"\s+", " ", text).strip().lower()
    # «ال» التعريف في أول كل كلمة عشان «الأهلي» = «اهلي»
    return " ".join(word[2:] if word.startswith("ال") and len(word) > 3 else word for word in text.split())


def int_value(value):
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, float):
        return int(value) if float(value).is_integer() else None
    if isinstance(value, str) and re.fullmatch(r"-?\d+", value.strip()):
        return int(value.strip())
    return None


def round2(value):
    return None if value is None else round(float(value) + 0.0, 2)


# ------------------------------------------------------------------ 365scores


def http_json(path: str, params: dict, timeout: int = 25):
    query = urllib.parse.urlencode({**API_PARAMS, **params})
    url = f"{path}?{query}"
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "application/json, text/plain, */*",
            "Accept-Language": "ar,en;q=0.8",
            "Referer": "https://www.365scores.com/",
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return json.loads(response.read().decode("utf-8", errors="replace"))


def fetch_team_results(team_id: int) -> list[dict] | None:
    try:
        payload = http_json(RESULTS_URL, {"competitors": team_id})
    except Exception as error:  # noqa: BLE001 — فشل فريق واحد ما يوقفش التشغيلة
        print(f"  365 results failed for {team_id}: {error}")
        return None
    games = payload.get("games")
    if not isinstance(games, list):
        return None
    compact = []
    for game in games:
        if not isinstance(game, dict):
            continue
        home = game.get("homeCompetitor") or {}
        away = game.get("awayCompetitor") or {}
        compact.append(
            {
                "id": game.get("id"),
                "startTime": game.get("startTime"),
                "statusGroup": game.get("statusGroup"),
                "competition": game.get("competitionDisplayName"),
                "round": game.get("roundNum"),
                "home": {
                    "id": home.get("id"),
                    "name": home.get("name"),
                    "score": home.get("score"),
                },
                "away": {
                    "id": away.get("id"),
                    "name": away.get("name"),
                    "score": away.get("score"),
                },
            }
        )
    return compact


def refresh_results_cache(cache: dict, teams: list[int], now: dt.datetime, cap: int = MAX_TEAMS_PER_RUN) -> int:
    """يحدّث نتايج الفرق اللي كاشها قديم (12 ساعة)، الأقدم الأول، بسقف لكل تشغيلة."""
    stored = cache.get("teams") if isinstance(cache.get("teams"), dict) else {}
    stale: list[tuple[dt.datetime, int]] = []
    for team_id in teams:
        entry = stored.get(str(team_id))
        fetched = parse_iso(entry.get("fetched_at")) if isinstance(entry, dict) else None
        if fetched is None or now - fetched > CACHE_TTL:
            stale.append((fetched or dt.datetime(1970, 1, 1, tzinfo=now.tzinfo), team_id))
    stale.sort()
    fetched_count = 0
    for _, team_id in stale[:cap]:
        games = fetch_team_results(team_id)
        if games is None:
            continue
        stored[str(team_id)] = {"fetched_at": now.isoformat(), "games": games}
        fetched_count += 1
        time.sleep(0.12)
    cache["teams"] = stored
    cache["updated_at"] = now.isoformat()
    cache["source"] = SOURCE
    print(f"365 results: fetched {fetched_count} teams (stale {len(stale)}, cap {cap})")
    return fetched_count


def refresh_history_cache(cache: dict, competitions: list[dict], now: dt.datetime) -> int:
    """آخر 5 مواسم لكل بطولة (مركز/نقاط/أهداف) — مرة كل 12 ساعة للبطولة."""
    stored = cache.get("teams") if isinstance(cache.get("teams"), dict) else {}
    meta = cache.get("competitions") if isinstance(cache.get("competitions"), dict) else {}
    fetched_comps = 0
    for comp in competitions:
        comp_key = str(comp["competition_id"])
        info = meta.get(comp_key) if isinstance(meta.get(comp_key), dict) else {}
        fetched = parse_iso(info.get("fetched_at"))
        if fetched is not None and now - fetched <= CACHE_TTL:
            continue
        current = comp.get("season")
        try:
            base = http_json(STANDINGS_URL, {"competitions": comp["competition_id"]})
        except Exception as error:  # noqa: BLE001
            print(f"  365 standings failed for competition {comp_key}: {error}")
            continue
        competitions_meta = base.get("competitions") or []
        seasons = []
        if competitions_meta and isinstance(competitions_meta[0], dict):
            seasons = competitions_meta[0].get("seasons") or []
        labels = {}
        nums = []
        for season in seasons:
            if not isinstance(season, dict):
                continue
            num = int_value(season.get("num"))
            if num is None:
                continue
            labels[num] = season.get("name")
            if current is None or num < current:
                nums.append(num)
        nums = sorted(nums, reverse=True)[:HISTORY_SEASONS]

        for num in nums:
            try:
                payload = http_json(
                    STANDINGS_URL, {"competitions": comp["competition_id"], "seasonNum": num}
                )
            except Exception as error:  # noqa: BLE001
                print(f"  365 standings {comp_key}/{num} failed: {error}")
                continue
            for table in payload.get("standings") or []:
                if not isinstance(table, dict):
                    continue
                if int_value(table.get("competitionId")) not in (None, comp["competition_id"]):
                    continue
                for row in table.get("rows") or []:
                    if not isinstance(row, dict):
                        continue
                    competitor = row.get("competitor") or {}
                    team_id = int_value(competitor.get("id"))
                    if team_id is None:
                        continue
                    entry = {
                        "competition_id": comp["competition_id"],
                        "season_num": num,
                        "season": labels.get(num),
                        "position": int_value(row.get("position")),
                        "played": int_value(row.get("gamePlayed")),
                        "wins": int_value(row.get("gamesWon")),
                        "draws": int_value(row.get("gamesEven")),
                        "losses": int_value(row.get("gamesLost")),
                        "goals_for": int_value(row.get("for")),
                        "goals_against": int_value(row.get("against")),
                        "points": int_value(row.get("points")),
                    }
                    entry = strip_empty(entry)
                    if not entry:
                        continue
                    history = stored.get(str(team_id))
                    history = history if isinstance(history, list) else []
                    history = [
                        item
                        for item in history
                        if not (
                            isinstance(item, dict)
                            and item.get("competition_id") == comp["competition_id"]
                            and item.get("season_num") == num
                        )
                    ]
                    history.append(entry)
                    history.sort(key=lambda item: (item.get("season_num") or 0), reverse=True)
                    stored[str(team_id)] = history
            time.sleep(0.1)
        meta[comp_key] = {
            "fetched_at": now.isoformat(),
            "current_season": current,
            "season_labels": {str(num): name for num, name in labels.items() if name},
            "seasons_done": nums,
        }
        fetched_comps += 1
        time.sleep(0.12)
    cache["teams"] = stored
    cache["competitions"] = meta
    cache["updated_at"] = now.isoformat()
    cache["source"] = SOURCE
    print(f"365 history: refreshed {fetched_comps} competitions, {len(stored)} teams with history")
    return fetched_comps


# ------------------------------------------------------------------ قراءة الريبو


def load_tables():
    """جداول الترتيب الحالية من standings.json (بطولات الأندية بس)."""
    raw = load_json(DATA_DIR / "standings.json", [])
    tables = []
    if isinstance(raw, dict):
        raw = raw.get("tables") or raw.get("standings") or []
    for table in raw if isinstance(raw, list) else []:
        if not isinstance(table, dict):
            continue
        comp_id = int_value(table.get("competition_id"))
        rows = table.get("rows") or []
        if comp_id is None or comp_id in NATIONAL_COMPS or not rows:
            continue
        tables.append(
            {
                "competition_id": comp_id,
                "competition": table.get("competition"),
                "competition_ar": table.get("competition_ar"),
                "country_ar": table.get("competition_country_ar"),
                "season": int_value(table.get("season")),
                "current": table.get("is_current_season"),
                "rows": rows,
            }
        )
    return tables


def build_team_index(tables: list[dict]):
    """فهرس الفرق: id → الاسم والبطولة الأساسية، وخريطة أسماء للمطابقة."""
    teams: dict[int, dict] = {}
    for table in tables:
        for row in table["rows"]:
            if not isinstance(row, dict):
                continue
            team_id = int_value(row.get("competitor_id"))
            if team_id is None:
                continue
            played = int_value(row.get("played")) or 0
            entry = teams.get(team_id)
            if entry is None:
                teams[team_id] = {
                    "team_id": team_id,
                    "name": row.get("team"),
                    "name_ar": row.get("team_ar"),
                    "crest": row.get("logo_url"),
                    "table": table,
                    "row": row,
                    "played": played,
                }
                continue
            # البطولة الأساسية = اللي لعب فيها أكتر (الدوري مش الكأس)
            if played > entry["played"]:
                entry.update({"table": table, "row": row, "played": played})
                entry["name"] = entry["name"] or row.get("team")
            entry["name_ar"] = entry["name_ar"] or row.get("team_ar")
            entry["crest"] = entry["crest"] or row.get("logo_url")

    by_en, by_ar = {}, {}
    for team_id, team in teams.items():
        for key, mapping in ((team.get("name"), by_en), (team.get("name_ar"), by_ar)):
            clean = norm_name(key)
            if clean and clean not in mapping:
                mapping[clean] = team_id
    return teams, by_en, by_ar


def load_clubs():
    """clubs.json: شعارات وأسماء عربية إضافية — بس لو مش موجودة في standings."""
    raw = load_json(DATA_DIR / "clubs.json", [])
    items = raw.get("clubs") if isinstance(raw, dict) else raw
    out = {}
    for item in items if isinstance(items, list) else []:
        if not isinstance(item, dict):
            continue
        key = norm_name(item.get("name"))
        if key:
            out[key] = item
    return out


def load_crests():
    raw = load_json(DATA_DIR / "crests_worker.json", {})
    items = raw.get("crests") if isinstance(raw, dict) else None
    if isinstance(items, dict):
        return {str(k): v for k, v in items.items() if isinstance(v, str)}
    return {}


def load_player_names():
    raw = load_json(DATA_DIR / "player_names_ar.json", {})
    names = raw.get("names") if isinstance(raw, dict) else None
    return names if isinstance(names, dict) else {}


def load_player_stats():
    """player_stats.json: «comp:team» → لاعبين بإحصاءاتهم."""
    raw = load_json(DATA_DIR / "player_stats.json", {})
    teams = raw.get("teams") if isinstance(raw, dict) else None
    return teams if isinstance(teams, dict) else {}


def load_scorers():
    """كل scorers_<comp>.json: هدافين البطولة بإحصاءاتهم وترتيبهم."""
    out = {}
    for path in sorted(DATA_DIR.glob("scorers_*.json")):
        if path.name in ("scorers_index.json", "scorers_report.json", "scorers_rotation.json"):
            continue
        payload = load_json(path, None)
        if not isinstance(payload, dict):
            continue
        scorers = payload.get("scorers")
        if not isinstance(scorers, list) or not scorers:
            continue
        competition = payload.get("competition") or {}
        comp_id = int_value(competition.get("id"))
        if comp_id is None:
            continue
        out.setdefault(comp_id, []).extend(
            [item for item in scorers if isinstance(item, dict)]
        )
    return out


def load_fixture_teams(teams: dict[int, dict]) -> dict[str, dict]:
    raw = load_json(DATA_DIR / "fixtures.json", {})
    matches = raw.get("matches") if isinstance(raw, dict) else None
    matches = list(matches or []) + list((raw.get("results") if isinstance(raw, dict) else None) or [])
    cand_en: dict[str, set[int]] = {}
    cand_ar: dict[str, set[int]] = {}
    for team_id, team in teams.items():
        for key, bucket in ((team.get("name"), cand_en), (team.get("name_ar"), cand_ar)):
            clean = norm_name(key)
            if clean:
                bucket.setdefault(clean, set()).add(team_id)

    def resolve(name_en, name_ar):
        for bucket, key in ((cand_en, name_en), (cand_en, name_ar), (cand_ar, name_ar), (cand_ar, name_en)):
            clean = norm_name(key)
            if not clean:
                continue
            ids = bucket.get(clean) or set()
            if len(ids) == 1:
                return next(iter(ids))
        return None

    out: dict[str, dict] = {}
    for match in matches:
        if not isinstance(match, dict) or match.get("game_id") is None:
            continue
        out[str(match.get("game_id"))] = {
            "home": resolve(match.get("home"), match.get("home_ar")),
            "away": resolve(match.get("away"), match.get("away_ar")),
        }
    return out


def load_lineups(teams: dict[int, dict], by_ar: dict, by_en: dict):
    """lineups.json: أعضاء التشكيلات (رقم القميص/المركز/الصورة) لكل فريق."""
    raw = load_json(DATA_DIR / "lineups.json", {})
    games = raw.get("games") if isinstance(raw, dict) else None
    fixture_teams = load_fixture_teams(teams)
    name_candidates: dict[str, set[int]] = {}
    for team_id, team in teams.items():
        for key in (team.get("name"), team.get("name_ar")):
            clean = norm_name(key)
            if clean:
                name_candidates.setdefault(clean, set()).add(team_id)

    def team_for(game_id, side: str, block: dict):
        mapped = fixture_teams.get(str(game_id)) or {}
        team_id = mapped.get(side)
        if team_id in teams:
            return team_id
        # fallback للأسماء الفريدة فقط: ممنوع تخمين فريقين بنفس الاسم زي «الأهلي»
        ids = name_candidates.get(norm_name(block.get("team"))) or set()
        return next(iter(ids)) if len(ids) == 1 else None

    squads: dict[int, dict[int, dict]] = {}
    for game_id, game in (games or {}).items():
        if not isinstance(game, dict):
            continue
        for side in ("home", "away"):
            block = game.get(side)
            if not isinstance(block, dict):
                continue
            team_id = team_for(game_id, side, block)
            if team_id is None:
                continue
            bucket = squads.setdefault(team_id, {})
            for group in ("starters", "bench"):
                for player in block.get(group) or []:
                    if not isinstance(player, dict):
                        continue
                    # id هو معرّف 365scores المستخدم في player_stats/scorers؛ athlete_id في بيانات المتصفح معرّف داخلي مختلف
                    player_id = int_value(player.get("id")) or int_value(player.get("athlete_id"))
                    if player_id is None:
                        continue
                    current = bucket.setdefault(player_id, {})
                    current["number"] = current.get("number") or int_value(player.get("number"))
                    current["position"] = current.get("position") or player.get("position")
                    current["position_ar"] = current.get("position_ar") or player.get("position_ar")
                    current["name_ar"] = current.get("name_ar") or player.get("name_ar")
                    current["name"] = current.get("name") or player.get("name")
                    current["image"] = current.get("image") or player.get("image")
    return squads


# ------------------------------------------------------------------ التجميع


def _row_time(value, tzinfo) -> dt.datetime | None:
    """وقت المباراة كـ datetime واعٍ بالمنطقة (نفس قراءة last5_guard)."""
    parsed = parse_iso(value)
    if parsed is None and _last5_guard is not None:
        parsed = _last5_guard.parse_dt(value)
    if parsed is None:
        return None
    return parsed if parsed.tzinfo else parsed.replace(tzinfo=tzinfo)


def summarize_recent(games: list[dict], team_id: int, limit: int = LAST_N, now: dt.datetime | None = None):
    """آخر N مباريات خلصت فعلًا: النتيجة والشكل ومعدل النقاط ونظافة الشباك.

    نفس قاعدة last5_guard.py (عيب 19 ديسمبر 2026 — ‎-1--1‎ والمستقبلي):
      • الماتش لازم يكون statusGroup=4 وكيك أوفه قبل دلوقتي (ممنوع مستقبلي)
      • النتيجة لازم تكون موجودة وصحيحة وغير سالبة (ممنوع null أو -1)
      • ممنوع تكرار بنفس game_id
      وبعد الفلترة: الأحدث أولًا وآخر limit (10 = FORM_LIMIT في الحارس)،
      والشكل/النقاط/الأرقام كلها تتحسب من الصفوف المتبقية بس.
    """
    now = now or now_cairo()
    tzinfo = now.tzinfo or dt.timezone(dt.timedelta(hours=2))
    finished = []
    seen: set = set()
    for game in games or []:
        if not isinstance(game, dict):
            continue
        if int_value(game.get("statusGroup")) != 4:
            continue
        start = _row_time(game.get("startTime"), tzinfo)
        if start is None:
            continue
        if start > now:  # ماتش لسه ما خلصش — ممنوع يدخل last5
            continue
        home, away = game.get("home") or {}, game.get("away") or {}
        home_score = int_value(home.get("score"))
        away_score = int_value(away.get("score"))
        if home_score is None or away_score is None or home_score < 0 or away_score < 0:
            continue
        game_id = game.get("id")
        key = str(game_id) if game_id is not None else "%s|%s|%s" % (home.get("id"), away.get("id"), start.isoformat())
        if key in seen:
            continue
        if int_value(home.get("id")) == team_id:
            ours, theirs, side = home_score, away_score, "home"
            opponent = away.get("name")
        elif int_value(away.get("id")) == team_id:
            ours, theirs, side = away_score, home_score, "away"
            opponent = home.get("name")
        else:
            continue
        seen.add(key)
        result = "W" if ours > theirs else "L" if ours < theirs else "D"
        finished.append(
            {
                "date": start.date().isoformat(),
                "kickoff": game.get("startTime"),
                "competition": game.get("competition"),
                "round": int_value(game.get("round")),
                "opponent": opponent,
                "side": side,
                "score": f"{ours}-{theirs}",
                "goals_for": ours,
                "goals_against": theirs,
                "result": result,
                "game_id": game_id,
            }
        )
    finished.sort(key=lambda item: _row_time(item.get("kickoff"), tzinfo) or dt.datetime.min.replace(tzinfo=tzinfo), reverse=True)
    picked = finished[:limit]
    if not picked:
        return {}, []
    wins = sum(1 for item in picked if item["result"] == "W")
    draws = sum(1 for item in picked if item["result"] == "D")
    losses = sum(1 for item in picked if item["result"] == "L")
    points = wins * 3 + draws
    goals_for = sum(item["goals_for"] for item in picked)
    goals_against = sum(item["goals_against"] for item in picked)
    clean_sheets = sum(1 for item in picked if item["goals_against"] == 0)
    failed_to_score = sum(1 for item in picked if item["goals_for"] == 0)
    form = "".join(item["result"] for item in reversed(picked))  # من الأقدم للأحدث
    streak_letter = picked[0]["result"]
    streak = 0
    for item in picked:
        if item["result"] != streak_letter:
            break
        streak += 1
    summary = {
        "matches": len(picked),
        "wins": wins,
        "draws": draws,
        "losses": losses,
        "points": points,
        "points_per_game": round2(points / len(picked)),
        "goals_for": goals_for,
        "goals_against": goals_against,
        "goals_for_per_game": round2(goals_for / len(picked)),
        "goals_against_per_game": round2(goals_against / len(picked)),
        "clean_sheets": clean_sheets,
        "failed_to_score": failed_to_score,
        "form": form,
        "streak": {"result": streak_letter, "count": streak},
        "last_match_date": picked[0]["date"],
    }
    return summary, picked


def team_match_stats(team_id: int, team_maps, recent_matches: list[dict]) -> dict:
    """متوسطات الإحصاءات من المباريات اللي ليها statistics (العيّنة الحقيقية المتاحة)."""
    totals: dict[str, float] = {}
    count = 0
    for match in recent_matches:
        stats = match.get("statistics")
        if not isinstance(stats, dict):
            continue
        home_id = team_maps["by_name"].get(norm_name(match.get("home")))
        away_id = team_maps["by_name"].get(norm_name(match.get("away")))
        side = "home" if home_id == team_id else "away" if away_id == team_id else None
        if side is None:
            continue
        block = stats.get(side)
        if not isinstance(block, dict):
            continue
        count += 1
        for key, value in block.items():
            if isinstance(value, (int, float)) and not isinstance(value, bool):
                totals[key] = totals.get(key, 0.0) + float(value)
    if not count:
        return {}
    wanted = ("possession", "expected_goals", "shots", "shots_on_target", "corners", "passes_completed", "fouls")
    out = {}
    for key in wanted:
        if key in totals:
            out[key] = round2(totals[key] / count)
    if out:
        out["matches_with_stats"] = count
    return out


def build_players(teams, squads, player_stats, scorers, names_ar, by_en):
    """دمج إحصاءات اللاعبين من كل المصادر بمفتاح player_id."""
    players: dict[int, dict] = {}

    def merge(player_id: int, team_id: int | None, payload: dict):
        entry = players.setdefault(player_id, {})
        if team_id is not None:
            entry.setdefault("team_id", team_id)
        for key, value in payload.items():
            if value is None:
                continue
            entry.setdefault(key, value)

    # 1) التشكيلات: الأرقام والمراكز والصور
    for team_id, members in squads.items():
        for player_id, info in members.items():
            merge(
                player_id,
                team_id,
                {
                    "name": info.get("name"),
                    "name_ar": info.get("name_ar"),
                    "image": info.get("image"),
                    "number": info.get("number"),
                    "position": info.get("position"),
                    "position_ar": info.get("position_ar"),
                },
            )

    # 2) إحصاءات الموسم لكل فريق من player_stats.json
    for key, block in player_stats.items():
        if not isinstance(block, dict):
            continue
        comp_part, _, team_part = str(key).partition(":")
        team_id = int_value(team_part)
        if team_id is None:
            continue
        for player_id_raw, stats in (block.get("players") or {}).items():
            player_id = int_value(player_id_raw)
            if player_id is None or not isinstance(stats, dict):
                continue
            merge(
                player_id,
                team_id,
                {
                    "name": stats.get("name"),
                    "goals": int_value(stats.get("goals")),
                    "assists": int_value(stats.get("assists")),
                    "penalty_goals": int_value(stats.get("penalty_goals")),
                    "penalty_missed": int_value(stats.get("penalty_missed")),
                    "yellow_cards": int_value(stats.get("yellow_cards")),
                    "red_cards": int_value(stats.get("red_cards")),
                    "rating": stats.get("rating"),
                },
            )

    # 3) هدافو البطولات: الترتيب + الأهداف + الأسيست + الجزاءات
    for comp_id, rows in scorers.items():
        for row in rows:
            player_id = int_value(row.get("player_id") or row.get("id"))
            if player_id is None:
                continue
            team_id = None
            team_key = norm_name(row.get("team"))
            if team_key:
                team_id = by_en.get(team_key)
            merge(
                player_id,
                team_id,
                {
                    "name": row.get("name"),
                    "name_ar": row.get("player_ar"),
                    "image": row.get("player_image"),
                    "goals": int_value(row.get("goals")),
                    "assists": int_value(row.get("assists")),
                    "penalty_goals": int_value(row.get("penalty_goals")),
                    "penalty_missed": int_value(row.get("penalty_missed")),
                    "yellow_cards": int_value(row.get("yellow_cards")),
                    "red_cards": int_value(row.get("red_cards")),
                    "rating": row.get("rating"),
                    "competition_id": comp_id,
                    "competition_rank": int_value(row.get("rank")),
                },
            )

    # 4) الاسم العربي من قاموس الوركر (7734 اسم) لو ناقص
    for player_id, entry in players.items():
        if not entry.get("name_ar"):
            arabic = names_ar.get(entry.get("name"))
            if isinstance(arabic, str) and arabic.strip():
                entry["name_ar"] = arabic.strip()

    # 5) الفريق لازم يكون معروف (عشان الربط بـfixtures)
    linked = {}
    for player_id, entry in players.items():
        team_id = entry.get("team_id")
        if team_id is None or team_id not in teams:
            continue
        linked[player_id] = entry
    return linked


def build_squads(players: dict[int, dict], squads_raw: dict[int, dict]):
    out: dict[str, list[dict]] = {}
    for player_id, entry in players.items():
        out.setdefault(str(entry["team_id"]), []).append({**entry, "player_id": player_id})
    for team_id, rows in out.items():
        rows.sort(
            key=lambda item: (
                POSITION_ORDER.get(item.get("position") or "", 9),
                item.get("number") if isinstance(item.get("number"), int) else 99,
                item.get("name") or "",
            )
        )
    return out


def build_teams(
    teams,
    players,
    recent_games,
    history_cache,
    recent_matches,
    team_maps,
    now,
):
    squads_by_team: dict[int, list[dict]] = {}
    for player_id, entry in players.items():
        squads_by_team.setdefault(entry["team_id"], []).append({**entry, "player_id": player_id})

    teams_rich = {}
    team_form = {}
    for team_id, team in teams.items():
        table = team["table"]
        row = team["row"]
        played = int_value(row.get("played"))
        wins = int_value(row.get("wins"))
        draws = int_value(row.get("draws"))
        losses = int_value(row.get("losses"))
        gf = int_value(row.get("goals_for"))
        ga = int_value(row.get("goals_against"))
        points = int_value(row.get("points"))

        payload = {
            "team_id": team_id,
            "name": team.get("name"),
            "name_ar": team.get("name_ar"),
            "crest": team.get("crest"),
            "crest_source": team.get("crest_source"),
            "competition_id": table["competition_id"],
            "competition": table.get("competition"),
            "competition_ar": table.get("competition_ar"),
            "season": table.get("season"),
            "table": {
                "position": int_value(row.get("position")),
                "played": played,
                "wins": wins,
                "draws": draws,
                "losses": losses,
                "goals_for": gf,
                "goals_against": ga,
                "goal_diff": int_value(row.get("goal_diff")),
                "points": points,
                "rows_in_table": len(table["rows"]),
            },
            "form": row.get("form"),
        }
        if played:
            payload["rates"] = {
                "points_per_game": round2(points / played) if points is not None else None,
                "goals_for_per_game": round2(gf / played) if gf is not None else None,
                "goals_against_per_game": round2(ga / played) if ga is not None else None,
                "win_rate": round2(wins / played) if wins is not None else None,
                "goals_per_game_total": round2((gf + ga) / played) if gf is not None and ga is not None else None,
            }

        summary, matches = summarize_recent(recent_games.get(team_id), team_id, now=now)
        if summary:
            payload["recent_10"] = summary
            team_form[str(team_id)] = {
                **strip_empty(
                    {
                        "team_id": team_id,
                        "name": team.get("name"),
                        "name_ar": team.get("name_ar"),
                        "competition_id": table["competition_id"],
                        "season": table.get("season"),
                    }
                ),
                **summary,
                "matches": matches,
            }

        stats_avg = team_match_stats(team_id, team_maps, recent_matches)
        if stats_avg:
            payload["match_stats_avg"] = stats_avg

        history = []
        for item in (history_cache.get(str(team_id)) or []):
            if isinstance(item, dict) and item.get("competition_id") == table["competition_id"]:
                history.append(item)
        history.sort(key=lambda item: item.get("season_num") or 0, reverse=True)
        if history:
            payload["seasons_history"] = history[:HISTORY_SEASONS]

        roster = squads_by_team.get(team_id) or []
        if roster:
            with_goals = [p for p in roster if isinstance(p.get("goals"), int)]
            if with_goals:
                top = max(with_goals, key=lambda p: (p["goals"], p.get("assists") or 0))
                payload["top_scorer"] = {
                    "player_id": top["player_id"],
                    "name": top.get("name"),
                    "name_ar": top.get("name_ar"),
                    "goals": top.get("goals"),
                    "assists": top.get("assists"),
                }
            with_assists = [p for p in roster if isinstance(p.get("assists"), int) and p["assists"] > 0]
            if with_assists:
                top = max(with_assists, key=lambda p: (p["assists"], p.get("goals") or 0))
                payload["top_assister"] = {
                    "player_id": top["player_id"],
                    "name": top.get("name"),
                    "name_ar": top.get("name_ar"),
                    "assists": top.get("assists"),
                    "goals": top.get("goals"),
                }
            payload["squad"] = {
                "players": len(roster),
                "with_number": sum(1 for p in roster if isinstance(p.get("number"), int)),
                "with_image": sum(1 for p in roster if p.get("image")),
                "goalkeepers": sum(1 for p in roster if p.get("position") == "GK"),
                "defenders": sum(1 for p in roster if p.get("position") == "DF"),
                "midfielders": sum(1 for p in roster if p.get("position") == "MF"),
                "forwards": sum(1 for p in roster if p.get("position") == "FW"),
            }

        payload["source"] = SOURCE
        payload["updated_at"] = now.isoformat()
        if team_id in FOCUS_TEAMS:
            payload["focus"] = True
        teams_rich[str(team_id)] = strip_empty(payload)

    return teams_rich, team_form


def build_players_file(players: dict[int, dict], teams: dict[int, dict], now) -> dict:
    out = {}
    for player_id, entry in players.items():
        team = teams.get(entry["team_id"]) or {}
        row = {
            **entry,
            "player_id": player_id,
            "team": entry.get("team") or team.get("name"),
            "team_name_ar": team.get("name_ar"),
            "competition_id": entry.get("competition_id") or (team.get("table") or {}).get("competition_id"),
        }
        out[str(player_id)] = strip_empty(row)
    return {
        "updated_at": now.isoformat(),
        "source": SOURCE,
        "count": len(out),
        "players": out,
    }


def coverage(rows, key):
    return sum(1 for row in rows if isinstance(row, dict) and row.get(key) not in (None, "", [], {}))


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV — بيانات غنية بالأرقام")
    parser.add_argument("--offline", action="store_true", help="من غير أي طلب نت (من الكاش والريبو بس)")
    parser.add_argument("--max-teams", type=int, default=MAX_TEAMS_PER_RUN)
    args = parser.parse_args()

    now = now_cairo()
    print(f"now: {now.isoformat()}")

    tables = load_tables()
    teams, by_en, by_ar = build_team_index(tables)
    print(f"tables: {len(tables)} · teams: {len(teams)}")
    if not teams:
        print("مفيش standings.json — مش هتكتب ملفات")
        return 1

    clubs = load_clubs()
    crests = load_crests()
    for team_id, team in teams.items():
        if not team.get("crest"):
            club = clubs.get(norm_name(team.get("name")))
            if club:
                team["crest"] = club.get("logo_url")
        if not team.get("crest"):
            team["crest"] = crests.get(str(team_id))
        if not team.get("name_ar"):
            club = clubs.get(norm_name(team.get("name")))
            if club:
                team["name_ar"] = club.get("name_ar")

    # الكاش: نتايج الفرق + تاريخ البطولات
    results_cache = load_json(CACHE_RESULTS, {})
    results_cache = results_cache if isinstance(results_cache, dict) else {}
    history_cache = load_json(CACHE_HISTORY, {})
    history_cache = history_cache if isinstance(history_cache, dict) else {}

    if not args.offline:
        ordered = [team_id for team_id in FOCUS_TEAMS if team_id in teams] + [
            team_id for team_id in teams if team_id not in FOCUS_TEAMS
        ]
        refresh_results_cache(results_cache, ordered, now, args.max_teams)
        refresh_history_cache(history_cache, tables, now)

    write_json(CACHE_RESULTS, results_cache)
    write_json(CACHE_HISTORY, history_cache)

    recent_games = {
        int(team_id): entry.get("games") or []
        for team_id, entry in (results_cache.get("teams") or {}).items()
        if str(team_id).isdigit() and isinstance(entry, dict)
    }

    # إحصاءات المباريات المتاحة (نتايج آخر 4 جولات)
    recent_matches = []
    raw_recent = load_json(DATA_DIR / "results_recent.json", {})
    if isinstance(raw_recent, dict):
        recent_matches = [m for m in raw_recent.get("matches") or [] if isinstance(m, dict)]
    by_name = {}
    for team_id, team in teams.items():
        for key in (team.get("name"), team.get("name_ar")):
            clean = norm_name(key)
            if clean and clean not in by_name:
                by_name[clean] = team_id
    for match in recent_matches:
        for pair in (("home", "home_ar"), ("away", "away_ar")):
            clean = norm_name(match.get(pair[1]))
            english = by_en.get(norm_name(match.get(pair[0])))
            if english is not None and clean and clean not in by_name:
                by_name[clean] = english
    team_maps = {"by_name": by_name}

    names_ar = load_player_names()
    player_stats = load_player_stats()
    scorers = load_scorers()
    squads_raw = load_lineups(teams, by_ar, by_en)
    print(
        f"squads raw: {len(squads_raw)} teams · player_stats: {len(player_stats)} · "
        f"scorers comps: {len(scorers)} · names_ar: {len(names_ar)}"
    )

    players = build_players(teams, squads_raw, player_stats, scorers, names_ar, by_en)

    # استكمال الصور من آخر نسخة منشورة (إثراء مزوّدين) بدون تغطية أي بيانات جديدة
    prev_players = load_json(OUT_PLAYERS, {})
    prev_players = prev_players.get("players") if isinstance(prev_players, dict) else None
    prev_squads = load_json(OUT_SQUADS, {})
    prev_images = {}
    if isinstance(prev_players, dict):
        for pid, row in prev_players.items():
            if isinstance(row, dict) and row.get("image"):
                prev_images[str(pid)] = row
    if isinstance(prev_squads, dict):
        for rows in prev_squads.values():
            for row in rows if isinstance(rows, list) else []:
                if isinstance(row, dict) and row.get("image") and str(row.get("player_id")) not in prev_images:
                    prev_images[str(row.get("player_id"))] = row
    for player_id, entry in players.items():
        if not entry.get("image"):
            old = prev_images.get(str(player_id))
            if old:
                entry["image"] = old.get("image")
                if old.get("image_source"):
                    entry["image_source"] = old.get("image_source")
    if isinstance(prev_players, dict):
        for pid_raw, row in prev_players.items():
            pid = int_value(pid_raw)
            tid = int_value(row.get("team_id")) if isinstance(row, dict) else None
            if pid is None or pid in players or tid not in teams:
                continue
            entry = dict(row)
            entry.pop("team", None)
            entry.pop("team_name_ar", None)
            entry["team_id"] = tid
            players[pid] = entry

    prev_teams = load_json(OUT_TEAMS, {})
    if isinstance(prev_teams, dict):
        for team_id, team in teams.items():
            if not team.get("crest"):
                old_team = prev_teams.get(str(team_id))
                if isinstance(old_team, dict) and old_team.get("crest"):
                    team["crest"] = old_team.get("crest")
                    if old_team.get("crest_source"):
                        team["crest_source"] = old_team.get("crest_source")

    squads = build_squads(players, squads_raw)
    teams_rich, team_form = build_teams(
        teams, players, recent_games, history_cache.get("teams") or {}, recent_matches, team_maps, now
    )
    players_file = build_players_file(players, teams, now)

    sizes = {}
    sizes["teams_rich.json"] = write_json(OUT_TEAMS, teams_rich)
    sizes["team_form.json"] = write_json(OUT_FORM, team_form)
    sizes["squads.json"] = write_json(OUT_SQUADS, squads)
    sizes["players_rich.json"] = write_json(OUT_PLAYERS, players_file)

    # تحقق أخير بحارس last5 (نفس قواعد team_form): ممنوع مستقبلي/سكور سالب أو ناقص/مكرر
    # وبعد أي تعديل يتعاد حساب الشكل والنقاط من الصفوف المتبقية — والحارس بيكتب تقريره
    if _last5_guard is not None:
        try:
            _last5_guard.run(str(DATA_DIR), now=now)
            team_form = load_json(OUT_FORM, team_form)
        except Exception as error:  # noqa: BLE001 — الحارس مبيوقفش خط البيانات
            print(f"last5_guard sweep failed: {error}")

    player_rows = list(players_file["players"].values())
    squad_counts = {team_id: len(rows) for team_id, rows in squads.items()}
    report = {
        "updated_at": now.isoformat(),
        "source": SOURCE,
        "windows": {"results_cache_ttl_hours": 12, "history_seasons": HISTORY_SEASONS, "last_matches": LAST_N},
        "totals": {
            "teams": len(teams_rich),
            "teams_with_table_numbers": coverage(list(teams_rich.values()), "table"),
            "teams_with_recent_10": coverage(list(teams_rich.values()), "recent_10"),
            "teams_with_seasons_history": coverage(list(teams_rich.values()), "seasons_history"),
            "teams_with_top_scorer": coverage(list(teams_rich.values()), "top_scorer"),
            "teams_with_top_assister": coverage(list(teams_rich.values()), "top_assister"),
            "teams_with_squad": len([t for t, n in squad_counts.items() if n]),
            "teams_with_match_stats": coverage(list(teams_rich.values()), "match_stats_avg"),
            "players": len(player_rows),
            "players_with_number": coverage(player_rows, "number"),
            "players_with_position": coverage(player_rows, "position"),
            "players_with_image": coverage(player_rows, "image"),
            "players_with_goals": coverage(player_rows, "goals"),
            "players_with_assists": coverage(player_rows, "assists"),
            "players_with_rating": coverage(player_rows, "rating"),
            "players_with_arabic_name": coverage(player_rows, "name_ar"),
            "players_with_cards": coverage(player_rows, "yellow_cards"),
            "form_matches_total": sum(len(rows.get("matches") or []) for rows in team_form.values()),
            "teams_with_crest": coverage(list(teams_rich.values()), "crest"),
        },
        "crests_from_thesportsdb": sum(
            1 for row in teams_rich.values() if row.get("crest_source") == "thesportsdb.com"
        ),
        "squad_sizes": {
            "avg": round2(sum(squad_counts.values()) / len(squad_counts)) if squad_counts else 0,
            "max": max(squad_counts.values()) if squad_counts else 0,
            "min": min(squad_counts.values()) if squad_counts else 0,
        },
        "focus": {
            str(team_id): {
                "name": (teams_rich.get(str(team_id)) or {}).get("name"),
                "recent_10": (teams_rich.get(str(team_id)) or {}).get("recent_10"),
                "top_scorer": (teams_rich.get(str(team_id)) or {}).get("top_scorer"),
                "squad": (teams_rich.get(str(team_id)) or {}).get("squad"),
                "seasons_history": len((teams_rich.get(str(team_id)) or {}).get("seasons_history") or []),
            }
            for team_id in FOCUS_TEAMS
        },
        "file_sizes_kb": {name: round(size / 1024) for name, size in sizes.items()},
        "sources_used": [
            name
            for name in (
                "standings.json",
                "clubs.json",
                "crests_worker.json",
                "player_stats.json",
                "scorers_*.json",
                "lineups.json",
                "player_names_ar.json",
                "results_recent.json",
                "365scores /web/games/results/",
                "365scores /web/standings/?seasonNum=",
            )
            if name.startswith("365scores") or (DATA_DIR / name).exists() or list(DATA_DIR.glob(name))
        ],
        "not_available_yet": {
            "avg_age_and_squad_age": "محتاج تاريخ ميلاد كل لاعب — 365 مش بيرجّعه في أي endpoint متاح لينا",
            "market_value_and_contract": "محتاج Transfermarkt/365 player profile — مش متاح من غير مفتاح",
            "coach_and_tenure": "الوركر team_blocks_index فيه المدرب — بس team_blocks.json فاضي عندنا (الوركر مردّش)",
            "appearances_and_minutes": "365 stats endpoint بيرجّع أهداف/أسيست/كرت/تقييم بس — مفيش دقايق",
            "all_time_titles_and_records": "مفيش مصدر مفتوح بيرجّعها بالأرقام — محتاج ملف تاريخي مقيس",
        },
    }
    write_json(OUT_REPORT, strip_empty(report), indent=2)

    print(
        f"teams {report['totals']['teams']} · recent10 {report['totals']['teams_with_recent_10']} · "
        f"history {report['totals']['teams_with_seasons_history']} · squads {report['totals']['teams_with_squad']} · "
        f"players {report['totals']['players']} (numbers {report['totals']['players_with_number']}, "
        f"images {report['totals']['players_with_image']}, goals {report['totals']['players_with_goals']})"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
