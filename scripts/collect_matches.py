#!/usr/bin/env python3
"""طبقة بيانات المباريات — الأهلي وريال مدريد ومانشستر يونايتد.

بتجمع مباريات الأندية التلاتة من مصادر عامة مجانية (من غير تسجيل دخول ومن غير مفتاح):

  1) 365Scores (webws.365scores.com) — المواعيد، الحالة، النتيجة، الدقيقة، والهدافين.
  2) يلا كورة (yallakora.com) — أسماء الفرق بالعربي والقناة الناقلة لمباريات اليوم.

قواعد:
  - ممنوع اختراع أي بيانات. القناة أو المعلق لو مش موجودين من مصدر، بيتكتبوا "".
  - ملف الناتج بيفضل بنفس عقد app/src/main/assets/matches.json (مصفوفة من كائنات،
    كائن واحد لكل نادي)، وبيتضاف لكل كائن حقلي source و fetched_at.
  - لو المصدر الأساسي فشل تمامًا، الملف القديم بيفضل زي ما هو (مفيش كتابة).
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import urllib.parse
import urllib.request
from html import unescape

try:
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover - Python 3.9+
    ZoneInfo = None

TIMEZONE = "Africa/Cairo"
OUT_PATH = pathlib.Path("docs/data/matches.json")
UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)

# الأندية التلاتة: الاسم العربي زي ما التطبيق بيعرضه، والاسم الإنجليزي زي ما المصدر بيسميه.
CLUBS = [
    {"club_id": "ahly", "club_name": "الأهلي", "ar_name": "الأهلي", "en_name": "Al Ahly SC"},
    {"club_id": "madrid", "club_name": "ريال مدريد", "ar_name": "ريال مدريد", "en_name": "Real Madrid"},
    {"club_id": "united", "club_name": "مانشستر يونايتد", "ar_name": "مانشستر يونايتد", "en_name": "Manchester United"},
]

SCORES_URL = "https://webws.365scores.com/web/games/allscores/"
SCORES_GAME_URL = "https://webws.365scores.com/web/game/"
YALLA_URL = "https://www.yallakora.com/matches"

SOURCE_SCORES = "365scores.com"
SOURCE_YALLA = "yallakora.com"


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


# ---------------------------------------------------------------- 365Scores


def scores_window(start: dt.date, end: dt.date) -> list[dict]:
    query = urllib.parse.urlencode(
        {
            "appTypeId": 5,
            "langId": 1,
            "timezoneName": TIMEZONE,
            "userCountryId": 63,
            "sports": 1,
            "startDate": start.strftime("%d/%m/%Y"),
            "endDate": end.strftime("%d/%m/%Y"),
        }
    )
    payload = fetch_json(f"{SCORES_URL}?{query}")
    games = payload.get("games") or []
    print(f"365scores: {len(games)} games asked for {start} .. {end}")
    return games


def scores_around(today: dt.date, days_ahead: int = 14, chunk: int = 5) -> list[dict]:
    """المصدر بيرجّع نافذة أيام محدودة، فبنجمعها على دفعات وبنشيل المكرر."""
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
    query = urllib.parse.urlencode(
        {
            "gameId": game_id,
            "appTypeId": 5,
            "langId": 1,
            "timezoneName": TIMEZONE,
            "userCountryId": 63,
        }
    )
    try:
        detail = fetch_json(f"{SCORES_GAME_URL}?{query}")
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
            home_index = time_index - 2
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
    for match in re.finditer(
        r"<a\b[^>]*title=\"تفاصيل المباراة\"[^>]*>(.*?)</a>", html, flags=re.S | re.I
    ):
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
    print(f"yallakora: {len(blocks)} match blocks on the page")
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


def main() -> None:
    now = now_cairo()
    today = now.date()

    games: list[dict] = []
    try:
        games = scores_around(today)
    except Exception as error:  # noqa: BLE001
        print(f"365scores failed: {error}")
        print("المصدر الأساسي فشل — الملف القديم بيفضل زي ما هو")
        raise SystemExit(1)

    blocks: list[dict] = []
    try:
        blocks = yallakora_matches()
    except Exception as error:  # noqa: BLE001 - القناة مش أساسية
        print(f"yallakora failed: {error} (channels will stay empty)")

    cards = []
    for club in CLUBS:
        game = pick_game(games, club, now)
        if game is not None:
            start = game.get("startTime")
            print(f"{club['club_id']}: game {game.get('id')} {game.get('name') or ''} {start}")
        else:
            print(f"{club['club_id']}: no game found")
        cards.append(build_card(club, game, blocks, now))

    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(
        json.dumps(cards, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {OUT_PATH}")


if __name__ == "__main__":
    main()
