#!/usr/bin/env python3
"""طبقة بيانات المباريات — الأهلي وريال مدريد ومانشستر يونايتد.

بتجمع من مصادر عامة مجانية (من غير تسجيل دخول ومن غير مفتاح):

  1) 365Scores (webws.365scores.com) — المواعيد، الحالة، النتيجة، الدقيقة، الهدافين،
     ترتيب الدوري، آخر النتائج، المباريات الجاية، وجدول هدافي الدوري.
  2) يلا كورة (yallakora.com) — أسماء الفرق بالعربي والقناة الناقلة لمباريات اليوم.
  3) ESPN (site.api.espn.com) — بديل لترتيب الدوري لو 365scores وقع (ريال مدريد ويونايتد بس).

الملفات اللي بتتكتب:
  - docs/data/matches.json — كارت لكل نادي (زي ما هو، نفس العقد القديم).
  - docs/data/team_<club_id>.json — الترتيب + آخر 5 مباريات خلصت + أقرب 3 مباريات جاية.
  - docs/data/scorers_<club_id>.json — أول 15 هداف في بطولة النادي.

قواعد:
  - ممنوع اختراع أي بيانات: اللي مش موجود من المصدر بيتكتب null أو {} أو [].
  - كل ملف فيه source و fetched_at.
  - لو المصدر الأساسي فشل تمامًا في وضع matches، الملف القديم بيفضل زي ما هو (مفيش كتابة).
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import re
import sys
import urllib.parse
import urllib.request
from html import unescape

try:
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover - Python 3.9+
    ZoneInfo = None

TIMEZONE = "Africa/Cairo"
OUT_PATH = pathlib.Path("docs/data/matches.json")
DATA_DIR = pathlib.Path("docs/data")
UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)

# الأندية التلاتة: الاسم العربي زي ما التطبيق بيعرضه، والاسم الإنجليزي زي ما المصدر بيسميه،
# ورقم النادي في 365scores (competitor_id) ورقم بطولته (competition_id) — كلهم من الـAPI نفسه.
CLUBS = [
    {
        "club_id": "ahly",
        "club_name": "الأهلي",
        "ar_name": "الأهلي",
        "en_name": "Al Ahly SC",
        "competitor_id": 8200,
        "competition_id": 552,
        "competition_name_ar": "الدوري المصري",
        "espn_slug": None,
    },
    {
        "club_id": "madrid",
        "club_name": "ريال مدريد",
        "ar_name": "ريال مدريد",
        "en_name": "Real Madrid",
        "competitor_id": 131,
        "competition_id": 11,
        "competition_name_ar": "الدوري الإسباني",
        "espn_slug": "esp.1",
    },
    {
        "club_id": "united",
        "club_name": "مانشستر يونايتد",
        "ar_name": "مانشستر يونايتد",
        "en_name": "Manchester United",
        "competitor_id": 105,
        "competition_id": 7,
        "competition_name_ar": "الدوري الإنجليزي",
        "espn_slug": "eng.1",
    },
]

API_ROOT = "https://webws.365scores.com/web"
SCORES_URL = f"{API_ROOT}/games/allscores/"
SCORES_GAME_URL = f"{API_ROOT}/game/"
STANDINGS_URL = f"{API_ROOT}/standings/"
RESULTS_URL = f"{API_ROOT}/games/results/"
FIXTURES_URL = f"{API_ROOT}/games/fixtures/"
STATS_URL = f"{API_ROOT}/stats/"
YALLA_URL = "https://www.yallakora.com/matches"
ESPN_STANDINGS_URL = "https://site.api.espn.com/apis/v2/sports/soccer/{slug}/standings"

SOURCE_SCORES = "365scores.com"
SOURCE_YALLA = "yallakora.com"
SOURCE_ESPN = "espn.com"

API_PARAMS = {
    "appTypeId": 5,
    "langId": 1,
    "timezoneName": TIMEZONE,
    "userCountryId": 63,
}


# ---------------------------------------------------------------- helpers


def now_cairo() -> dt.datetime:
    if ZoneInfo is not None:
        return dt.datetime.now(ZoneInfo(TIMEZONE))
    return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))


def fetch(url: str, timeout: int = 45) -> str:
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "application/json, text/html;q=0.9, */*;q=0.8",
            "Accept-Language": "ar,en;q=0.8",
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        return response.read().decode("utf-8", errors="replace")


def fetch_json(url: str) -> dict:
    return json.loads(fetch(url))


def parse_iso(value: str | None) -> dt.datetime | None:
    if not value:
        return None
    try:
        return dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None


def api_get(path: str, params: dict) -> dict:
    query = urllib.parse.urlencode({**API_PARAMS, **params})
    return fetch_json(f"{path}?{query}")


# ---------------------------------------------------------------- 365Scores: games


def scores_window(start: dt.date, end: dt.date) -> list[dict]:
    payload = api_get(
        SCORES_URL,
        {
            "sports": 1,
            "startDate": start.strftime("%d/%m/%Y"),
            "endDate": end.strftime("%d/%m/%Y"),
        },
    )
    games = payload.get("games") or []
    print(f"365scores: {len(games)} games asked for {start} .. {end}")
    return games


def scores_around(today: dt.date, days_ahead: int = 14, chunk: int = 2) -> list[dict]:
    """المصدر بيرجّع نافذة أيام محدودة (حوالي 3 أيام)، فبنجمعها على دفعات 2 أيام وبنشيل المكرر.
    دفعة 5 أيام كانت بترجّع أول 3 أيام بس، فمباريات اليوم الرابع والخامس (مثل أرسنال × مانشستر يونايتد 20 ديسمبر) كانت بتضيع."""
    seen: dict[object, dict] = {}
    ok_windows = 0
    start = today
    while start <= today + dt.timedelta(days=days_ahead):
        end = min(start + dt.timedelta(days=chunk - 1), today + dt.timedelta(days=days_ahead))
        try:
            for game in scores_window(start, end):
                key = game.get("id") or (
                    (competitor_of(game, "home").get("name") or ""),
                    (competitor_of(game, "away").get("name") or ""),
                    game.get("startTime"),
                )
                seen[key] = game
            ok_windows += 1
        except Exception as error:  # noqa: BLE001 - دفعة فشلت مش بتوقف الباقي
            print(f"365scores window {start}..{end} failed: {error}")
        start = end + dt.timedelta(days=1)
    print(f"365scores: {len(seen)} unique games, {ok_windows} windows ok")
    if ok_windows == 0:
        raise RuntimeError("كل نوافذ 365scores فشلت")
    return list(seen.values())


def competitor_of(game: dict, side: str) -> dict:
    return game.get(f"{side}Competitor") or {}


def club_side(game: dict, club: dict) -> str | None:
    for side in ("home", "away"):
        name = (competitor_of(game, side).get("name") or "").strip()
        if name == club["en_name"]:
            return side
    return None


def map_status(game: dict) -> str:
    text = (game.get("statusText") or "").lower()
    group = game.get("statusGroup")
    if any(word in text for word in ("postpon", "cancel", "delay", "abandon")):
        return "delayed"
    if group == 3:
        if "half" in text or "break" in text:
            return "halftime"
        return "live"
    if group == 4:
        return "finished"
    if group == 2:
        return "scheduled"
    return "unknown"


def score_value(game: dict, side: str) -> int | None:
    value = competitor_of(game, side).get("score")
    if isinstance(value, (int, float)) and value >= 0:
        return int(value)
    return None


def live_minute(game: dict) -> int | None:
    value = game.get("gameTime")
    if isinstance(value, (int, float)) and 0 < value <= 130:
        return int(value)
    return None


def pick_game(games: list[dict], club: dict, now: dt.datetime) -> dict | None:
    """المباراة الشغالة، وإلا أقرب مباراة جاية، وإلا آخر مباراة خلصت."""
    mine = [g for g in games if club_side(g, club)]
    if not mine:
        return None

    def start_of(game: dict) -> dt.datetime | None:
        return parse_iso(game.get("startTime"))

    live = [g for g in mine if map_status(g) in ("live", "halftime")]
    if live:
        return min(live, key=lambda g: start_of(g) or now)

    upcoming = [
        g
        for g in mine
        if map_status(g) == "scheduled"
        and start_of(g) is not None
        and start_of(g) >= now - dt.timedelta(minutes=30)
    ]
    if upcoming:
        return min(upcoming, key=lambda g: start_of(g))

    finished = [g for g in mine if map_status(g) == "finished" and start_of(g) is not None]
    if finished:
        return max(finished, key=lambda g: start_of(g))
    return None


def scorers_for(game: dict) -> tuple[list[str], list[str]]:
    """الهدافين من تفاصيل المباراة (أحداث الأهداف بس)."""
    game_id = game.get("id")
    if not game_id:
        return [], []
    try:
        detail = api_get(SCORES_GAME_URL, {"gameId": game_id})
    except Exception as error:  # noqa: BLE001 - مفيش هدافين أحسن من بيانات غلط
        print(f"365scores events failed for {game_id}: {error}")
        return [], []

    payload = detail.get("game") or {}
    names = {
        member.get("id"): (member.get("name") or "").strip()
        for member in payload.get("members") or []
        if member.get("id")
    }

    home: list[str] = []
    away: list[str] = []
    home_id = competitor_of(payload, "home").get("id")
    away_id = competitor_of(payload, "away").get("id")

    for event in payload.get("events") or []:
        kind = (event.get("eventType") or {}).get("name") or ""
        if kind != "Goal":
            continue
        name = names.get(event.get("playerId"))
        if not name:
            continue
        minute = event.get("gameTime")
        label = f"{name} {int(minute)}'" if isinstance(minute, (int, float)) and minute > 0 else name
        if event.get("competitorId") == home_id:
            home.append(label)
        elif event.get("competitorId") == away_id:
            away.append(label)
    return home, away


# ---------------------------------------------------------------- يلا كورة


def clean_text(raw: str) -> str:
    text = re.sub(r"<script.*?</script>", " ", raw, flags=re.S | re.I)
    text = re.sub(r"<style.*?</style>", " ", text, flags=re.S | re.I)
    text = re.sub(r"<[^>]+>", " ", text)
    return re.sub(r"\s+", " ", unescape(text)).strip()


TIME_RE = re.compile(r"(\d{1,2}:\d{2})")
STATUS_WORDS = {
    "لم تبدأ": "scheduled",
    "انتهت": "finished",
    "انتهى": "finished",
    "مباشر": "live",
    "جارية الآن": "live",
    "الشوط الأول": "halftime",
    "انتهى الشوط الأول": "halftime",
    "انتهت المباراة": "finished",
}


def score_like(token: str) -> tuple[int, int] | None:
    match = re.fullmatch(r"(\d{1,2})\s*[-–:]\s*(\d{1,2})", (token or "").strip())
    if match:
        return int(match.group(1)), int(match.group(2))
    return None


def is_placeholder(token: str) -> bool:
    return bool(re.fullmatch(r"[-\s–—]*", (token or "").strip()))


def parse_block(inner_html: str) -> dict | None:
    """كارت مباراة واحد جوّه لينك «تفاصيل المباراة».

    الشكل المتوقع للكارت: القناة، الجولة، الحالة، الفريق الأول، النتيجة، الوقت، الفريق التاني.
    """
    text = re.sub(r"<img[^>]*>", " ", inner_html, flags=re.I)
    text = re.sub(r"<[^>]+>", "|", text)
    # الكروت في الصفحة بتفصل الأجزاء بشرطة مائلة أو مسافة غير قابلة للكسر، مش بوسوم بس.
    text = re.sub(r"\\+", "|", text)
    text = re.sub(r"\u00a0+", "|", text)
    tokens = [re.sub(r"\s+", " ", unescape(part)).strip() for part in text.split("|")]
    tokens = [token for token in tokens if token]

    time_index = None
    time_match = None
    for index, token in enumerate(tokens):
        found = TIME_RE.search(token)
        if found:
            time_index, time_match = index, found
            break
    if time_index is None or time_index < 1 or time_index + 1 >= len(tokens):
        return None

    time_text = time_match.group(1)
    away = tokens[time_index + 1]
    prefix = tokens[time_index][: time_match.start()].strip()

    score = None
    home_index = None
    if prefix and not is_placeholder(prefix):
        score = score_like(prefix)
        home_index = time_index - 1
    elif prefix:
        home_index = time_index - 1
    else:
        previous = tokens[time_index - 1]
        glued = score_like(previous)
        if is_placeholder(previous):
            # النتيجة أو الشوط ممكن ييجوا متقطعين على كذا توكن: «- - - 20:00» أو «2 - 1 20:00».
            j = time_index - 1
            while j >= 0 and is_placeholder(tokens[j]):
                j -= 1
            if (
                j >= 2
                and re.fullmatch(r"\d{1,2}", tokens[j])
                and re.fullmatch(r"[-–:]", tokens[j - 1])
                and re.fullmatch(r"\d{1,2}", tokens[j - 2])
            ):
                score = (int(tokens[j - 2]), int(tokens[j]))
                home_index = j - 3
            else:
                home_index = j
        elif glued is not None:
            score = glued
            home_index = time_index - 2
        elif (
            re.fullmatch(r"\d{1,2}", previous)
            and time_index - 3 >= 0
            and re.fullmatch(r"[-–:]", tokens[time_index - 2])
            and re.fullmatch(r"\d{1,2}", tokens[time_index - 3])
        ):
            score = (int(tokens[time_index - 3]), int(previous))
            home_index = time_index - 4
        else:
            home_index = time_index - 1

    if home_index is None or home_index < 0:
        return None
    home = tokens[home_index]
    if not home or len(home) > 40 or len(away) > 40:
        return None
    if score_like(home) or is_placeholder(home):
        return None

    head = tokens[:home_index]
    channel = ""
    if head and re.search(r"[A-Za-z]", head[0]):
        channel = head[0]

    status = None
    for token in head:
        if token in STATUS_WORDS:
            status = STATUS_WORDS[token]

    return {
        "channel": channel,
        "status": status,
        "home": home,
        "away": away,
        "time": time_text,
        "score": score,
    }


def yallakora_matches() -> list[dict]:
    """مباريات صفحة «مباريات اليوم» بالعربي + القناة."""
    html = fetch(YALLA_URL)
    marks: list[tuple[int, str, str]] = []
    for match in re.finditer(r"<h[1-4][^>]*>(.*?)</h[1-4]>", html, flags=re.S | re.I):
        marks.append((match.start(), "head", clean_text(match.group(1))))
    anchors = 0
    for match in re.finditer(
        r"<a\b[^>]*title=[\"']?تفاصيل المباراة[\"']?[^>]*>(.*?)</a>", html, flags=re.S | re.I
    ):
        anchors += 1
        marks.append((match.start(), "match", match.group(1)))
    marks.sort(key=lambda item: item[0])

    section = ""
    blocks: list[dict] = []
    for _, kind, payload in marks:
        if kind == "head":
            section = payload
            continue
        block = parse_block(payload)
        if block:
            block["section"] = section
            blocks.append(block)
    print(f"yallakora: {anchors} match links, {len(blocks)} parsed blocks")
    return blocks


def yalla_for(club: dict, game: dict, blocks: list[dict], now: dt.datetime) -> dict | None:
    """كارت يلا كورة لنفس المباراة بالظبط: نفس النادي + نفس موعد الانطلاق."""
    start = parse_iso(game.get("startTime"))
    if start is None:
        return None
    start_cairo = start.astimezone(now.tzinfo) if now.tzinfo else start
    if start_cairo.date() != now.date():
        return None  # صفحة «مباريات اليوم» بتخص النهاردة بس
    kickoff_time = start_cairo.strftime("%H:%M")

    candidates = [
        block
        for block in blocks
        if club["ar_name"] in (block["home"], block["away"])
        and block["time"] == kickoff_time
        and "سلة" not in (block.get("section") or "")
    ]
    if len(candidates) != 1:
        if len(candidates) > 1:
            print(f"yallakora: {len(candidates)} candidates for {club['club_name']}, skipped")
        return None
    return candidates[0]


# ---------------------------------------------------------------- 365Scores: standings / scorers


def competition_standings(competition_id: int) -> dict | None:
    """جدول الترتيب الحالي لبطولة واحدة (standings[0] زي ما الـAPI بيرجّعه)."""
    try:
        payload = api_get(STANDINGS_URL, {"competitions": competition_id})
    except Exception as error:  # noqa: BLE001
        print(f"365scores standings failed for competition {competition_id}: {error}")
        return None
    tables = payload.get("standings") or []
    for table in tables:
        if table.get("competitionId") == competition_id:
            return table
    return tables[0] if tables else None


def standing_row(table: dict | None, competitor_id: int) -> dict | None:
    if not table:
        return None
    for row in table.get("rows") or []:
        if (row.get("competitor") or {}).get("id") == competitor_id:
            return row
    return None


def points_value(value: object) -> float | int | None:
    if isinstance(value, (int, float)):
        if isinstance(value, float) and value.is_integer():
            return int(value)
        return round(value, 2) if isinstance(value, float) else value
    return None


def standing_card(row: dict | None, table: dict | None) -> dict:
    """المركز والنقاط والمباريات الملعوبة — كلها من صف الترتيب نفسه."""
    if row is None or table is None:
        return {}
    competitor = row.get("competitor") or {}
    card = {
        "competition_id": table.get("competitionId"),
        "competition_name": (table.get("displayName") or "").strip(),
        "season": table.get("seasonNum"),
        "team": (competitor.get("name") or "").strip(),
        "position": row.get("position"),
        "points": points_value(row.get("points")),
        "played": row.get("gamePlayed"),
        "wins": row.get("gamesWon"),
        "draws": row.get("gamesEven"),
        "losses": row.get("gamesLost"),
        "goals_for": row.get("for"),
        "goals_against": row.get("against"),
        "rows_in_table": len(table.get("rows") or []),
    }
    return {key: value for key, value in card.items() if value is not None}


def espn_standing(club: dict) -> dict | None:
    """بديل لترتيب الدوري من ESPN (بيغطي الليجا والبريميرليج، مش الدوري المصري)."""
    slug = club.get("espn_slug")
    if not slug:
        return None
    try:
        payload = fetch_json(ESPN_STANDINGS_URL.format(slug=slug))
    except Exception as error:  # noqa: BLE001
        print(f"espn standings failed for {slug}: {error}")
        return None

    for child in payload.get("children") or []:
        entries = (child.get("standings") or {}).get("entries") or []
        for entry in entries:
            team = entry.get("team") or {}
            if (team.get("displayName") or "").strip() != club["en_name"]:
                continue
            stats = {
                (stat.get("name") or ""): stat.get("value")
                for stat in entry.get("stats") or []
            }
            card = {
                "competition_id": None,
                "competition_name": (payload.get("name") or "").strip(),
                "season": (payload.get("season") or {}).get("year"),
                "team": club["en_name"],
                "position": int(stats["rank"]) if isinstance(stats.get("rank"), (int, float)) else None,
                "points": points_value(stats.get("points")),
                "played": int(stats["gamesPlayed"]) if isinstance(stats.get("gamesPlayed"), (int, float)) else None,
                "wins": int(stats["wins"]) if isinstance(stats.get("wins"), (int, float)) else None,
                "draws": int(stats["ties"]) if isinstance(stats.get("ties"), (int, float)) else None,
                "losses": int(stats["losses"]) if isinstance(stats.get("losses"), (int, float)) else None,
                "goals_for": int(stats["pointsFor"]) if isinstance(stats.get("pointsFor"), (int, float)) else None,
                "goals_against": int(stats["pointsAgainst"]) if isinstance(stats.get("pointsAgainst"), (int, float)) else None,
                "rows_in_table": len(entries),
                "source": SOURCE_ESPN,
            }
            return {key: value for key, value in card.items() if value is not None}
    return None


def club_games(path: str, competitor_id: int, label: str) -> list[dict]:
    """آخر النتائج أو المباريات الجاية لنادي واحد من 365scores."""
    try:
        payload = api_get(path, {"competitors": competitor_id})
    except Exception as error:  # noqa: BLE001
        print(f"365scores {label} failed for competitor {competitor_id}: {error}")
        return []
    games = payload.get("games") or []
    print(f"365scores {label}: {len(games)} games for competitor {competitor_id}")
    return games


def match_entry(game: dict) -> dict:
    """كائن مباراة مصغّر: أسماء، نتيجة، موعد، حالة، بطولة، جولة."""
    home = competitor_of(game, "home")
    away = competitor_of(game, "away")
    status = map_status(game)
    entry = {
        "game_id": game.get("id"),
        "home": (home.get("name") or "").strip(),
        "away": (away.get("name") or "").strip(),
        "home_score": score_value(game, "home"),
        "away_score": score_value(game, "away"),
        "kickoff": game.get("startTime"),
        "status": status,
        "competition": (game.get("competitionDisplayName") or "").strip(),
        "round": game.get("roundNum"),
        "stage": (game.get("stageName") or "").strip(),
    }
    return entry


def last_finished(games: list[dict], limit: int = 5) -> list[dict]:
    finished = [
        game
        for game in games
        if map_status(game) == "finished" and parse_iso(game.get("startTime")) is not None
    ]
    finished.sort(key=lambda game: parse_iso(game.get("startTime")), reverse=True)
    return [match_entry(game) for game in finished[:limit]]


def upcoming(games: list[dict], limit: int = 3) -> list[dict]:
    live_and_next = [
        game
        for game in games
        if map_status(game) in ("live", "halftime", "scheduled")
        and parse_iso(game.get("startTime")) is not None
    ]
    live_and_next.sort(key=lambda game: parse_iso(game.get("startTime")))
    return [match_entry(game) for game in live_and_next[:limit]]


def recent_from_standing(row: dict | None) -> list[dict]:
    """بديل لآخر 5 مباريات: detailedRecentForm اللي جوه صف الترتيب (مباريات الدوري بس)."""
    if not row:
        return []
    entries: list[dict] = []
    for game in row.get("detailedRecentForm") or []:
        entries.append(match_entry(game))
    entries.sort(key=lambda entry: entry.get("kickoff") or "", reverse=True)
    return entries


def next_from_standing(row: dict | None) -> list[dict]:
    if not row:
        return []
    game = row.get("nextMatch")
    return [match_entry(game)] if game else []


def league_scorers(competition_id: int) -> list[dict]:
    """أول 15 هداف في البطولة: الاسم، الفريق، الأهداف، ضربات الجزاء (لو موجودة)."""
    try:
        payload = api_get(STATS_URL, {"competitions": competition_id})
    except Exception as error:  # noqa: BLE001
        print(f"365scores stats failed for competition {competition_id}: {error}")
        return []

    stats = payload.get("stats") or {}
    teams = {
        competitor.get("id"): (competitor.get("name") or "").strip()
        for competitor in payload.get("competitors") or []
    }
    tables = (stats.get("athletesStats") or {}).get("tables") or []
    goals_table = next(
        (table for table in tables if (table.get("name") or "").strip().lower() == "goals"),
        None,
    )
    if goals_table is None:
        print(f"365scores stats: no goals table for competition {competition_id}")
        return []

    scorers: list[dict] = []
    for index, row in enumerate(goals_table.get("rows") or [], start=1):
        entity = row.get("entity") or {}
        name = (entity.get("name") or "").strip()
        if not name:
            continue
        values = {
            stat.get("typeId"): stat.get("value") for stat in row.get("stats") or []
        }
        goals = values.get(1)
        penalties = values.get(10)
        scorers.append(
            {
                "rank": index,
                "name": name,
                "team": teams.get(entity.get("competitorId"), ""),
                "goals": int(goals) if isinstance(goals, (int, float)) or str(goals).isdigit() else None,
                "penalties": int(penalties)
                if isinstance(penalties, (int, float)) or str(penalties).isdigit()
                else None,
            }
        )
    print(f"365scores stats: {len(scorers)} scorers for competition {competition_id}")
    return scorers[:15]


# ---------------------------------------------------------------- build


def build_card(club: dict, game: dict | None, blocks: list[dict], now: dt.datetime) -> dict:
    card = {
        "club_id": club["club_id"],
        "club_name": club["club_name"],
        "home": club["club_name"],
        "away": "",
        "kickoff": None,
        "status": "unknown",
        "minute": None,
        "home_score": None,
        "away_score": None,
        "channels": [],
        "scorers_home": [],
        "scorers_away": [],
    }
    sources: list[str] = []
    if game is None:
        card["source"] = ""
        card["fetched_at"] = now.isoformat()
        return card

    sources.append(SOURCE_SCORES)
    card["kickoff"] = game.get("startTime")
    card["status"] = map_status(game)
    card["minute"] = live_minute(game) if card["status"] == "live" else None
    card["home_score"] = score_value(game, "home")
    card["away_score"] = score_value(game, "away")
    card["home"] = (competitor_of(game, "home").get("name") or "").strip()
    card["away"] = (competitor_of(game, "away").get("name") or "").strip()

    if card["status"] in ("live", "halftime", "finished"):
        card["scorers_home"], card["scorers_away"] = scorers_for(game)
        card["scorers_home"] = card["scorers_home"][:6]
        card["scorers_away"] = card["scorers_away"][:6]

    block = yalla_for(club, game, blocks, now)
    if block is not None:
        side_365 = club_side(game, club)
        side_yalla = "home" if block["home"] == club["ar_name"] else "away"
        if side_365 == side_yalla:
            card["home"] = block["home"]
            card["away"] = block["away"]
            sources.append(SOURCE_YALLA)
            if block["channel"]:
                card["channels"] = [
                    {"platform": "", "name": block["channel"], "commentator": ""}
                ]
        else:
            print(f"yallakora: side mismatch for {club['club_name']}, kept the English names")

    card["source"] = " + ".join(sources)
    card["fetched_at"] = now.isoformat()
    channel_name = card["channels"][0]["name"] if card["channels"] else "-"
    print(
        f"{club['club_id']}: {card['home']} vs {card['away']} | {card['status']} | "
        f"channel={channel_name} | scorers={len(card['scorers_home'])}/{len(card['scorers_away'])}"
    )
    return card


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


def build_team_file(club: dict, now: dt.datetime) -> dict:
    """ترتيب النادي + آخر 5 مباريات خلصت + أقرب 3 مباريات جاية."""
    sources: list[str] = []
    table = competition_standings(club["competition_id"])
    row = standing_row(table, club["competitor_id"])
    standing = standing_card(row, table)
    if standing:
        sources.append(SOURCE_SCORES)
    else:
        fallback = espn_standing(club)
        if fallback:
            standing = fallback
            sources.append(SOURCE_ESPN)

    results = club_games(RESULTS_URL, club["competitor_id"], "results")
    fixtures = club_games(FIXTURES_URL, club["competitor_id"], "fixtures")
    if results:
        sources.append(SOURCE_SCORES)
    if fixtures:
        sources.append(SOURCE_SCORES)

    last_matches = last_finished(results) or recent_from_standing(row)
    next_matches = upcoming(fixtures, 3) or next_from_standing(row)

    current = None
    for entry in next_matches:
        if entry.get("status") in ("live", "halftime"):
            current = entry
            break
    if current is None and next_matches:
        current = next_matches[0]

    team = {
        "club_id": club["club_id"],
        "club_name": club["club_name"],
        "competition": {
            "id": club["competition_id"],
            "name": (table or {}).get("displayName") or (standing.get("competition_name") if standing else ""),
            "name_ar": club.get("competition_name_ar", ""),
            "season": (table or {}).get("seasonNum"),
        },
        "standing": standing,
        "current_or_next": current,
        "next_matches": next_matches,
        "last_matches": last_matches,
        "source": " + ".join(dict.fromkeys(sources)),
        "fetched_at": now.isoformat(),
    }
    position = standing.get("position") if standing else "-"
    print(
        f"{club['club_id']}: standing={position} | last={len(last_matches)} | "
        f"next={len(next_matches)} | current={current.get('game_id') if current else '-'}"
    )
    return team


def build_scorers_file(club: dict, competition_name: str, season: object, now: dt.datetime) -> dict:
    scorers = league_scorers(club["competition_id"])
    payload = {
        "club_id": club["club_id"],
        "club_name": club["club_name"],
        "competition": {
            "id": club["competition_id"],
            "name": competition_name,
            "name_ar": club.get("competition_name_ar", ""),
            "season": season,
        },
        "ranked_by": "goals",
        "scorers": scorers,
        "source": SOURCE_SCORES if scorers else "",
        "fetched_at": now.isoformat(),
    }
    return payload


def run_matches(now: dt.datetime) -> int:
    today = now.date()

    try:
        games = scores_around(today)
    except Exception as error:  # noqa: BLE001
        print(f"365scores failed: {error}")
        print("المصدر الأساسي فشل — الملف القديم بيفضل زي ما هو")
        return 1

    blocks: list[dict] = []
    try:
        blocks = yallakora_matches()
    except Exception as error:  # noqa: BLE001 - القناة مش أساسية
        print(f"yallakora failed: {error} (channels will stay empty)")

    cards = []
    for club in CLUBS:
        game = pick_game(games, club, now)
        if game is not None:
            print(f"{club['club_id']}: game {game.get('id')} {game.get('name') or ''} {game.get('startTime')}")
        else:
            print(f"{club['club_id']}: no game found")
        cards.append(build_card(club, game, blocks, now))

    write_json(OUT_PATH, cards)
    return 0


def run_teams(now: dt.datetime) -> int:
    failures = 0
    for club in CLUBS:
        team = build_team_file(club, now)
        if not team["standing"] and not team["last_matches"] and not team["next_matches"]:
            failures += 1
            print(f"{club['club_id']}: كل مصادر الفريق فشلت — مش هيتكتب ملف")
            continue
        write_json(DATA_DIR / f"team_{club['club_id']}.json", team)
    return 1 if failures == len(CLUBS) else 0


def run_scorers(now: dt.datetime) -> int:
    names: dict[int, tuple[str, object]] = {}
    failures = 0
    for club in CLUBS:
        competition_id = club["competition_id"]
        if competition_id not in names:
            table = competition_standings(competition_id) or {}
            names[competition_id] = (
                (table.get("displayName") or "").strip(),
                table.get("seasonNum"),
            )
        competition_name, season = names[competition_id]
        payload = build_scorers_file(club, competition_name, season, now)
        if not payload["scorers"]:
            failures += 1
            print(f"{club['club_id']}: مفيش هدافين من المصدر — مش هيتكتب ملف")
            continue
        write_json(DATA_DIR / f"scorers_{club['club_id']}.json", payload)
    return 1 if failures == len(CLUBS) else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV — طبقة بيانات المباريات")
    parser.add_argument(
        "--only",
        choices=("matches", "teams", "scorers", "all"),
        default="all",
        help="ينفّذ جزء واحد بس من التجميع (الافتراضي: كله)",
    )
    args = parser.parse_args()

    now = now_cairo()
    status = 0
    if args.only in ("matches", "all"):
        status = max(status, run_matches(now))
    if args.only in ("teams", "all"):
        status = max(status, run_teams(now))
    if args.only in ("scorers", "all"):
        status = max(status, run_scorers(now))
    return status


if __name__ == "__main__":
    sys.exit(main())
