#!/usr/bin/env python3
"""تفاصيل كل مباراة: الاستاد والحكم والتشكيلات وأهداف كل فريق بصور اللعيبة.

بيشتغل بعد التعريب (scripts/enrich_arabic.py) وقبل الـcommit، وبيقرا الملفات اللي
التجميع كتبها:

  - docs/data/matches.json      → كارت كل نادي
  - docs/data/team_<club>.json  → current_or_next + next_matches + last_matches
  - docs/data/fixtures.json     → أول 60 مباراة (الأقرب في الوقت)

وبيكمّل على كل مباراة من 365scores game details endpoint (نفس اللي
scripts/collect_matches.py بيستخدمه في نافذة الأيام):

  venue, venue_ar, referee, referee_ar, lineups_available, goals[]

شكل الـgoals (كل هدف من مصفوفة events بتاعة المصدر):
  {minute, team: home|away, player, player_id, player_image, assist, own_goal, penalty}

قواعد:
  - ممنوع اختراع حقل أو قيمة: اللي المصدر مش بيرجعه بيتكتب null، واللي مش معروف
    الاسم بتاعه بيتكتب null، ومفيش أي ترجمة أو تخمين.
  - venue_ar: من المصدر لو رجع عربي، وإلا من قاموس اسمه scripts/venue_names.py
    (ملاعب شهيرة بس)؛ اللي مش في القاموس بيفضل إنجليزي.
  - الصورة بتتحط بس لو الرابط رجع HTTP 200 ومحتواه صورة (نفس فحص الهدافين في
    scripts/enrich_arabic.py)، وإلا null.
  - docs/data/game_details.json كاش التفاصيل: المباراة اللي خلصت تفاصيلها ثابتة
    فبتتقرا من الكاش، والجارية بتتحدث كل تشغيل، والقادمة كل 3 ساعات (أو أول ما
    تبدأ) عشان السكربت ما يضربش المصدر كل نص ساعة.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    CLUBS,
    DATA_DIR,
    SCORES_GAME_URL,
    SOURCE_SCORES,
    api_get,
    map_status,
    now_cairo,
    parse_iso,
    write_json,
)
from enrich_arabic import athlete_photo_url, image_is_live  # noqa: E402
from team_names import team_name_ar  # noqa: E402
from venue_names import venue_name_ar  # noqa: E402

DETAILS_PATH = DATA_DIR / "game_details.json"
FIXTURES_PATH = DATA_DIR / "fixtures.json"

FIXTURES_LIMIT = 60              # أول 60 مباراة قادمة من fixtures.json
SCHEDULED_REFRESH = dt.timedelta(hours=3)
PHOTO_RECHECK = dt.timedelta(days=7)   # صورة ناقصة بتتفحص تاني بعد أسبوع

# المصدر بيرجّع أسماء عربية في حقل زي ده لو كان متاح — بنقراه بالاسم بس، مش بنخمّنه
ARABIC_NAME_KEYS = ("nameAr", "name_ar", "arabicName", "nameArabic")

DETAIL_FIELDS = (
    "venue",
    "venue_ar",
    "referee",
    "referee_ar",
    "lineups_available",
    "goals",
)


# ---------------------------------------------------------------- helpers


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def arabic_name(payload: object) -> str | None:
    """الاسم العربي من المصدر لو راجعه فعلاً، وإلا None."""
    if not isinstance(payload, dict):
        return None
    for key in ARABIC_NAME_KEYS:
        value = payload.get(key)
        if isinstance(value, str) and value.strip():
            return value.strip()
    return None


def clean(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    text = " ".join(value.split())
    return text or None


def game_key(entry: object) -> str | None:
    if not isinstance(entry, dict):
        return None
    value = entry.get("game_id")
    if isinstance(value, int) and not isinstance(value, bool) and value > 0:
        return str(value)
    return None


# ---------------------------------------------------------------- قراءة الملفات


def team_entries(team: dict) -> list[dict]:
    entries: list[dict] = []
    if isinstance(team.get("current_or_next"), dict):
        entries.append(team["current_or_next"])
    for key in ("next_matches", "last_matches"):
        entries.extend(entry for entry in team.get(key) or [] if isinstance(entry, dict))
    return entries


def collect_targets(
    cards: object, teams: dict[str, object], fixtures: object
) -> tuple[dict[str, list[dict]], dict[str, int]]:
    """كل عنصر مباراة في الملفات المنشورة، مفهرس برقم المباراة."""
    targets: dict[str, list[dict]] = {}
    counts = {"matches": 0, "teams": 0, "fixtures": 0}

    def add(entry: dict) -> None:
        key = game_key(entry)
        if key:
            targets.setdefault(key, []).append(entry)

    for card in cards if isinstance(cards, list) else []:
        if isinstance(card, dict):
            counts["matches"] += 1
            add(card)

    for team in teams.values():
        if isinstance(team, dict):
            for entry in team_entries(team):
                counts["teams"] += 1
                add(entry)

    matches = fixtures.get("matches") if isinstance(fixtures, dict) else None
    for entry in (matches or [])[:FIXTURES_LIMIT]:
        if isinstance(entry, dict):
            counts["fixtures"] += 1
            add(entry)

    return targets, counts


def kickoff_of(entries: list[dict]) -> dt.datetime | None:
    for entry in entries:
        start = parse_iso(entry.get("kickoff"))
        if start is not None:
            return start
    return None


# ---------------------------------------------------------------- المصدر


def fetch_game(game_id: str) -> dict | None:
    try:
        payload = api_get(SCORES_GAME_URL, {"gameId": int(game_id)})
    except Exception as error:  # noqa: BLE001 - مباراة واحدة فشلت مش بتوقف الباقي
        print(f"365scores game {game_id} failed: {error}")
        return None
    game = payload.get("game")
    return game if isinstance(game, dict) else None


def venue_of(game: dict) -> tuple[str | None, str | None]:
    """الاستاد: الاسم العربي من المصدر لو رجعه، وإلا من قاموس الملاعب الشهيرة، وإلا null."""
    venue = game.get("venue")
    if not isinstance(venue, dict):
        return None, None
    name = clean(venue.get("name"))
    return name, arabic_name(venue) or venue_name_ar(name)


def referee_of(game: dict) -> tuple[str | None, str | None]:
    """الحكم من مصفوفة officials. كل المباريات اللي اتفحصت رجّعت حكم واحد بس،
    ولو رجعت أكتر من واحد بناخد الأول زي ما المصدر رتّبه."""
    officials = [
        official
        for official in game.get("officials") or []
        if isinstance(official, dict) and clean(official.get("name"))
    ]
    if not officials:
        return None, None
    main = officials[0]
    return clean(main.get("name")), arabic_name(main)


def competitor_name(game: dict, side: str) -> str | None:
    return (game.get(f"{side}Competitor") or {}).get("name")


def lineups_available(game: dict) -> bool | None:
    value = game.get("hasLineups")
    return value if isinstance(value, bool) else None


def goals_of(game: dict, photo_for) -> list[dict]:
    """أهداف المباراة من events: الدقيقة، الفريق، اللاعب وصورته، والمساعد."""
    by_id: dict[int, dict] = {}
    by_athlete: dict[int, dict] = {}
    for member in game.get("members") or []:
        if not isinstance(member, dict):
            continue
        if isinstance(member.get("id"), int):
            by_id[member["id"]] = member
        if isinstance(member.get("athleteId"), int):
            by_athlete.setdefault(member["athleteId"], member)

    home_id = (game.get("homeCompetitor") or {}).get("id")
    away_id = (game.get("awayCompetitor") or {}).get("id")

    goals: list[dict] = []
    for event in game.get("events") or []:
        if not isinstance(event, dict):
            continue
        kind = event.get("eventType") or {}
        if (kind.get("name") or "") != "Goal":
            continue
        competitor = event.get("competitorId")
        side = "home" if competitor == home_id else "away" if competitor == away_id else None
        if side is None:
            continue
        player_id = event.get("playerId")
        member = by_id.get(player_id) or by_athlete.get(player_id) or {}
        minute = event.get("gameTime")

        assist = None
        for extra in event.get("extraPlayers") or []:
            helper = by_id.get(extra) or by_athlete.get(extra) or {}
            name = clean(helper.get("name"))
            if name:
                assist = name
                break

        sub_type = (kind.get("subTypeName") or "").lower()
        goals.append(
            {
                "minute": int(minute) if isinstance(minute, (int, float)) and minute > 0 else None,
                "team": side,
                "player": clean(member.get("name")),
                "player_id": player_id if isinstance(player_id, int) else None,
                "player_image": photo_for(member.get("athleteId")),
                "assist": assist,
                "own_goal": "own" in sub_type,
                "penalty": "penalty" in sub_type,
            }
        )
    return goals


def build_detail(game: dict, photo_for, now: dt.datetime) -> dict:
    venue, venue_ar = venue_of(game)
    referee, referee_ar = referee_of(game)
    return {
        "status": map_status(game),
        # هوية المباراة: كارت matches.json مفيهوش game_id، فبنطابقه بالميعاد والأسماء
        "home": clean(competitor_name(game, "home")),
        "away": clean(competitor_name(game, "away")),
        "kickoff": game.get("startTime"),
        "venue": venue,
        "venue_ar": venue_ar,
        "referee": referee,
        "referee_ar": referee_ar,
        "lineups_available": lineups_available(game),
        "goals": goals_of(game, photo_for),
        "source": SOURCE_SCORES,
        "checked_at": now.isoformat(),
    }


def needs_refresh(cached: object, kickoff: dt.datetime | None, now: dt.datetime) -> bool:
    """الكاش كفاية؟ خلصت = ثابتة، جارية = كل تشغيل، قادمة = كل 3 ساعات أو أول ما تبدأ."""
    if not isinstance(cached, dict) or not cached.get("checked_at"):
        return True
    if not cached.get("kickoff") or not cached.get("home"):
        return True
    checked = parse_iso(cached.get("checked_at"))
    if checked is None:
        return True
    status = cached.get("status")
    if status == "finished":
        return False
    if status in ("live", "halftime"):
        return True
    if kickoff is not None and kickoff <= now:
        return True
    return now - checked > SCHEDULED_REFRESH


# ---------------------------------------------------------------- صور اللعيبة


def photo_resolver(players: dict) -> object:
    """رابط صورة اللاعب من CDN المصدر، متأكد HTTP 200 + صورة، ومحفوظ في الكاش."""

    def photo_for(athlete_id: object) -> str | None:
        if not isinstance(athlete_id, int) or isinstance(athlete_id, bool) or athlete_id <= 0:
            return None
        key = str(athlete_id)
        cached = players.get(key)
        if isinstance(cached, dict):
            if cached.get("url"):
                return cached["url"]
            checked = parse_iso(cached.get("checked_at"))
            if checked is not None and dt.datetime.now(checked.tzinfo) - checked < PHOTO_RECHECK:
                return None
        url = athlete_photo_url(athlete_id)
        live = url if url and image_is_live(url) else None
        players[key] = {"url": live, "checked_at": now_cairo().isoformat()}
        return live

    return photo_for


def norm_name(value: object) -> str:
    return " ".join(str(value or "").split()).lower()


def entry_names(entry: dict, side: str) -> set[str]:
    """أسماء الفريق في العنصر (عربي وإنجليزي) للتطابق مع أسماء المصدر."""
    names = set()
    for field in (f"{side}_ar", f"{side}_name_ar", side):
        value = norm_name(entry.get(field))
        if value:
            names.add(value)
    return names


def detail_names(detail: dict, side: str) -> set[str]:
    names = {norm_name(detail.get(side))}
    arabic = team_name_ar(detail.get(side))
    if arabic:
        names.add(norm_name(arabic))
    names.discard("")
    return names


def find_detail(entry: dict, details: dict[str, dict]) -> dict | None:
    """تفاصيل المباراة لعنصر من غير game_id — بنفس الميعاد، وبالأسماء لو مش وحيد."""
    kickoff = (entry.get("kickoff") or "").strip()
    if not kickoff:
        return None
    home = entry_names(entry, "home")
    away = entry_names(entry, "away")
    candidates: list[tuple[int, dict]] = []
    for detail in details.values():
        if (detail.get("kickoff") or "").strip() != kickoff:
            continue
        hits = (1 if home & detail_names(detail, "home") else 0) + (
            1 if away & detail_names(detail, "away") else 0
        )
        candidates.append((hits, detail))
    if not candidates:
        return None
    candidates.sort(key=lambda item: -item[0])
    top = candidates[0]
    if top[0] == 0:
        return None  # مفيش أي اسم مطابق — ممنوع التخمين
    if len(candidates) == 1:
        return top[1]
    # لو أكتر من مباراة بنفس الميعاد، لازم واحدة بس تكون أسماءها مطابقة
    return top[1] if top[0] > candidates[1][0] else None


# ---------------------------------------------------------------- التطبيق


def apply_detail(entry: dict, detail: dict | None) -> bool:
    """بيحط الحقول الستة على عنصر مباراة. بيرجع True لو فيه تفاصيل معروفة."""
    for field in DETAIL_FIELDS:
        entry[field] = detail.get(field) if isinstance(detail, dict) else None
    # الكاش القديم ممكن يكون اتكتب قبل قاموس الملاعب — بنكمّل العربي هنا كمان
    if entry.get("venue_ar") is None:
        entry["venue_ar"] = venue_name_ar(entry.get("venue"))
    if entry.get("goals") is None:
        entry["goals"] = []
    return isinstance(detail, dict)


def write_published(
    cards: object, teams: dict[str, object], fixtures: object, details: dict[str, dict]
) -> None:
    """بيحط الحقول على نفس العناصر اللي اتقرأت، وبيكتب الملفات زي ما هي."""
    for card in cards if isinstance(cards, list) else []:
        if isinstance(card, dict):
            key = game_key(card)
            detail = details.get(key) if key else find_detail(card, details)
            apply_detail(card, detail)
    if isinstance(cards, list):
        write_json(DATA_DIR / "matches.json", cards)
    else:
        print("matches.json مش موجود — تخطي")

    for club in CLUBS:
        team = teams.get(club["club_id"])
        if not isinstance(team, dict):
            print(f"team_{club['club_id']}.json مش موجود — تخطي")
            continue
        for entry in team_entries(team):
            key = game_key(entry)
            apply_detail(entry, details.get(key) if key else None)
        write_json(DATA_DIR / f"team_{club['club_id']}.json", team)

    matches = fixtures.get("matches") if isinstance(fixtures, dict) else None
    if not isinstance(matches, list):
        print("fixtures.json مش موجود — تخطي")
        return
    for index, entry in enumerate(matches):
        if not isinstance(entry, dict):
            continue
        key = game_key(entry)
        detail = details.get(key) if key else None
        # أول 60 مباراة دايمًا بتتكتب (ولو null)، والباقي بيتكتب بس لو بقى معروف
        if detail is not None or index < FIXTURES_LIMIT:
            apply_detail(entry, detail)
    write_json(FIXTURES_PATH, fixtures)


# ---------------------------------------------------------------- main


def main() -> int:
    now = now_cairo()
    cards = load_json(DATA_DIR / "matches.json", None)
    teams = {
        club["club_id"]: load_json(DATA_DIR / f"team_{club['club_id']}.json", None)
        for club in CLUBS
    }
    fixtures = load_json(FIXTURES_PATH, None)
    targets, counts = collect_targets(cards, teams, fixtures)
    if not targets and not (isinstance(cards, list) and cards):
        print("مفيش مباريات في الملفات المنشورة — مفيش حاجة تتعمل")
        return 1
    print(
        f"هدف التفاصيل: {len(targets)} مباراة "
        f"(matches {counts['matches']} • teams {counts['teams']} • fixtures {counts['fixtures']})"
    )

    cache = load_json(DETAILS_PATH, {})
    cache = cache if isinstance(cache, dict) else {}
    games = cache.get("games") if isinstance(cache.get("games"), dict) else {}
    # كاش قديم قبل قاموس الملاعب: بنكمّل الاسم العربي من القاموس
    for detail in games.values():
        if isinstance(detail, dict) and detail.get("venue_ar") is None:
            detail["venue_ar"] = venue_name_ar(detail.get("venue"))
    players = cache.get("players") if isinstance(cache.get("players"), dict) else {}
    photo_for = photo_resolver(players)

    fetched = reused = failed = 0
    for key in sorted(targets, key=lambda value: int(value)):
        entries = targets[key]
        cached = games.get(key)
        if not needs_refresh(cached, kickoff_of(entries), now):
            reused += 1
            continue
        game = fetch_game(key)
        if game is None:
            failed += 1
            continue
        games[key] = build_detail(game, photo_for, now)
        fetched += 1

    # الكاش: نشيل اللي مش في النافذة الحالية، وصور اللاعبين اللي مابقاش ليها لازمة
    games = {key: value for key, value in games.items() if key in targets}
    used_athletes = {
        str(goal.get("player_image") or "").rsplit("/", 1)[-1]
        for detail in games.values()
        for goal in detail.get("goals") or []
        if goal.get("player_image")
    }
    players = {key: value for key, value in players.items() if key in used_athletes}
    cache = {"updated_at": now.isoformat(), "games": games, "players": players}
    write_json(DETAILS_PATH, cache)

    write_published(cards, teams, fixtures, games)

    def counted(values: list[dict], field: str) -> int:
        return sum(1 for entry in values if entry.get(field))

    entries_all = [entry for key, values in targets.items() for entry in values]
    venues = counted(entries_all, "venue")
    referees = counted(entries_all, "referee")
    goals_entries = [entry for entry in entries_all if entry.get("goals")]
    goals_total = sum(len(entry.get("goals") or []) for entry in entries_all)
    with_images = sum(
        1
        for entry in entries_all
        for goal in entry.get("goals") or []
        if goal.get("player_image")
    )
    lineups = sum(1 for entry in entries_all if entry.get("lineups_available") is True)
    venues_ar = sum(1 for entry in entries_all if entry.get("venue_ar"))
    stadiums_ar = {
        detail.get("venue")
        for detail in games.values()
        if detail.get("venue") and detail.get("venue_ar")
    }
    stadiums = {detail.get("venue") for detail in games.values() if detail.get("venue")}
    total = len(entries_all)
    print(
        f"التفاصيل: اتجابت {fetched} مباراة • من الكاش {reused} • فشلت {failed} | "
        f"استاد {venues}/{total} (عربي {venues_ar}/{total}، ملاعب متعربة "
        f"{len(stadiums_ar)}/{len(stadiums)}) • حكم {referees}/{total} • "
        f"تشكيلات {lineups}/{total} • "
        f"أهداف {len(goals_entries)} مباراة ({goals_total} هدف، {with_images} بصورة لاعب)"
    )
    for entry in entries_all:
        if entry.get("venue") and entry.get("referee") and entry.get("goals"):
            print(
                f"  مثال: {entry.get('home')} × {entry.get('away')} | {entry.get('venue')} | "
                f"{entry.get('referee')} | {len(entry['goals'])} هدف"
            )
            break
    if fetched == 0 and reused == 0:
        print("مفيش تفاصيل اتجابت من المصدر خالص — الملفات اتكتبت بالكاش/null")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
