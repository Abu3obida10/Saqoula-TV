#!/usr/bin/env python3
"""تشكيلات المباريات من 365scores — الأساسي (11) والبدلاء والخطة وأرقام القمصان والصور.

المصدر هو نفسه اللي التطبيق بيقرأ منه أصلاً: webws.365scores.com/web/game/?gameId=
(اتأكد إن /web/game/lineups/ مش موجود في المصدر — بيرجّع 404، فالتشكيل جوه رد
تفاصيل المباراة نفسه في homeCompetitor.lineups / awayCompetitor.lineups).

شكل رد المصدر (اتفحص بمباراة جارية ومباريات خلصت):
  lineups = {
    "status": "مؤكد",
    "formation": "4-2-3-1",
    "hasFieldPositions": true,
    "members": [ {status: 1 Starting | 2 Substitute | 3 Missing | 4 Management,
                  position {id,name,shortName}, formation {id,name,shortName},
                  yardFormation {line, fieldPosition, fieldLine, fieldSide},
                  ranking, id}, ... ]
  }
والأسماء وأرقام القمصان و athleteId في game.members[{id, athleteId, name, jerseyNumber}].

قاعدتان مهمتان:
  - langId=27 بيرجّع الأسماء والمراكز والخطة بالعربي، و langId=1 بالإنجليزي،
    فبنجيب العربي الأول، ولو فيه تشكيلة حقيقية بنجيب الإنجليزي مرة كمان
    (الاسم والمركز الإنجليزي)، والأسماء الإنجليزية بتتحفظ في الكاش فما تتكررش.
  - المباراة البعيدة بيرجّع فيها المصدر members بstatus=3 (Missing) بس — مفيش
    تشكيلة، فبنكتب null من غير أي تخمين. التشكيلة الحقيقية بتظهر قرب الانطلاق.

الملفات:
  - docs/data/lineups.json              → الكاش + الناتج الكامل (formation/starters/bench)
  - docs/data/game_details.json         → lineups (الأساسيين + البدلاء + الخطة، بشكل قارئ التطبيق)
  - docs/data/fixtures.json             → ملخص صغير lineups_365 (عدد كل فريق + الخطة)
  - docs/data/lineups_report.json       → تقرير التشغيلة
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    DATA_DIR,
    SCORES_GAME_URL,
    SOURCE_SCORES,
    api_get,
    now_cairo,
    parse_iso,
    write_json,
)
from enrich_arabic import athlete_photo_url, verified  # noqa: E402

LINEUPS_PATH = DATA_DIR / "lineups.json"
REPORT_PATH = DATA_DIR / "lineups_report.json"
DETAILS_PATH = DATA_DIR / "game_details.json"
FIXTURES_PATH = DATA_DIR / "fixtures.json"

LANG_AR = 27
LANG_EN = 1

MAX_FETCH = 34                 # أقصى عدد مباريات تتسأل في التشغيلة الواحدة
MAX_IMAGE_CHECKS = 700         # حد فحص صور اللاعبين في التشغيلة (الباقي التشغيلة اللي بعدها)
IMAGE_RECHECK = dt.timedelta(days=10)

LIVE_REFRESH = dt.timedelta(minutes=10)
SOON_REFRESH = dt.timedelta(minutes=30)     # قبل الانطلاق بـ3 ساعات
SOON = dt.timedelta(hours=3)
SCHEDULED_REFRESH = dt.timedelta(hours=6)
FINISHED_RECHECK = dt.timedelta(days=7)

STATUS_STARTING = 1
STATUS_SUBSTITUTE = 2


def write_compact(path: pathlib.Path, payload: object) -> None:
    """نسخة مضغوطة (من غير مسافات) — الملف بيتنزّل على تلفزيون برام 1 جيجا."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def load(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def clean(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    text = " ".join(value.split())
    return text or None


def as_int(value: object) -> int | None:
    if isinstance(value, bool):
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, float) and value.is_integer():
        return int(value)
    return None


def as_rating(value: object) -> float | None:
    if isinstance(value, bool):
        return None
    if isinstance(value, (int, float)) and 0 < value <= 10:
        return round(float(value), 1)
    return None


# ---------------------------------------------------------------- المصدر


def fetch_game(game_id: str, lang_id: int) -> dict | None:
    try:
        payload = api_get(SCORES_GAME_URL, {"gameId": int(game_id), "langId": lang_id})
    except Exception as error:  # noqa: BLE001 - مباراة واحدة فشلت مش بتوقف الباقي
        print(f"365scores game {game_id} (langId={lang_id}) failed: {error}")
        return None
    game = payload.get("game")
    return game if isinstance(game, dict) else None


def member_index(game: dict) -> tuple[dict[int, dict], dict[int, dict]]:
    """game.members مفهرسين بالـid وبـathleteId."""
    by_id: dict[int, dict] = {}
    by_athlete: dict[int, dict] = {}
    for member in game.get("members") or []:
        if not isinstance(member, dict):
            continue
        key = as_int(member.get("id"))
        if key is not None:
            by_id[key] = member
        athlete = as_int(member.get("athleteId"))
        if athlete is not None:
            by_athlete.setdefault(athlete, member)
    return by_id, by_athlete


def side_lineup(
    competitor: dict,
    members: dict[int, dict],
    english: dict[int, str],
    photo_for,
) -> dict:
    """تشكيلة فريق واحد: الخطة + الأساسيين + البدلاء (من غير Missing/Management)."""
    lineups = competitor.get("lineups") if isinstance(competitor.get("lineups"), dict) else {}
    formation = clean(lineups.get("formation"))
    status = clean(lineups.get("status"))
    starters: list[dict] = []
    bench: list[dict] = []

    for member in lineups.get("members") or []:
        if not isinstance(member, dict):
            continue
        state = as_int(member.get("status"))
        if state not in (STATUS_STARTING, STATUS_SUBSTITUTE):
            continue
        member_id = as_int(member.get("id"))
        info = members.get(member_id) if member_id is not None else None
        info = info or {}
        athlete_id = as_int(info.get("athleteId"))
        position = member.get("position") if isinstance(member.get("position"), dict) else {}
        role = member.get("formation") if isinstance(member.get("formation"), dict) else {}
        yard = member.get("yardFormation") if isinstance(member.get("yardFormation"), dict) else {}
        player = {
            "id": member_id,
            "athlete_id": athlete_id,
            "name": clean(english.get(member_id)) if member_id is not None else None,
            "name_ar": clean(info.get("name")),
            "number": as_int(info.get("jerseyNumber")),
            "position": clean(position.get("shortName")),
            "position_ar": clean(position.get("name")),
            "role": clean(role.get("shortName")),
            "line": as_int(yard.get("line")),
            "field_position": as_int(yard.get("fieldPosition")),
            "rating": as_rating(member.get("ranking")),
            "image": photo_for(athlete_id),
        }
        (starters if state == STATUS_STARTING else bench).append(player)

    return {
        "team": clean(competitor.get("name")),
        "formation": formation,
        "status": status,
        "starters": starters,
        "bench": bench,
    }


def english_names(game: dict | None) -> dict[int, str]:
    if not isinstance(game, dict):
        return {}
    by_id, _ = member_index(game)
    names: dict[int, str] = {}
    for member_id, member in by_id.items():
        name = clean(member.get("name"))
        if name:
            names[member_id] = name
    return names


# ---------------------------------------------------------------- الصور


def photo_resolver(players: dict, budget: list[int]):
    def photo_for(athlete_id: object) -> str | None:
        if not isinstance(athlete_id, int) or isinstance(athlete_id, bool) or athlete_id <= 0:
            return None
        key = str(athlete_id)
        cached = players.get(key)
        if isinstance(cached, dict):
            if cached.get("url"):
                return cached["url"]
            checked = parse_iso(cached.get("checked_at"))
            if checked is not None and dt.datetime.now(checked.tzinfo) - checked < IMAGE_RECHECK:
                return None
        if budget[0] <= 0:
            return None
        budget[0] -= 1
        url = athlete_photo_url(athlete_id)
        live = url if url and verified(url) else None
        players[key] = {"url": live, "checked_at": now_cairo().isoformat()}
        return live

    return photo_for


# ---------------------------------------------------------------- الأهداف


def targets(fixtures: object, details: object) -> dict[str, dict]:
    """كل مباراة ليها hasLineups (أو فيها تشكيل محفوظ) من الملفين المنشورين."""
    found: dict[str, dict] = {}

    def add(game_id: object, home: object, away: object, kickoff: object, status: object, where: str) -> None:
        key = str(game_id) if as_int(game_id) else None
        if not key:
            return
        row = found.setdefault(
            key,
            {"home": clean(home), "away": clean(away), "kickoff": kickoff, "status": status, "in": set()},
        )
        row["in"].add(where)

    matches = fixtures.get("matches") if isinstance(fixtures, dict) else None
    for entry in matches or []:
        if not isinstance(entry, dict):
            continue
        has = entry.get("lineups_available") is True
        stored = isinstance(entry.get("lineups_365"), dict)
        if has or stored:
            add(entry.get("game_id"), entry.get("home"), entry.get("away"), entry.get("kickoff"), entry.get("status"), "fixtures")

    games = details.get("games") if isinstance(details, dict) else None
    for game_id, card in (games or {}).items():
        if not isinstance(card, dict):
            continue
        if (card.get("lineups_available") is True or isinstance(card.get("lineups"), dict)
                or isinstance(card.get("lineups_detail"), dict)):
            add(game_id, card.get("home"), card.get("away"), card.get("kickoff"), card.get("status"), "game_details")

    return found


def needs_refresh(cached: object, kickoff: dt.datetime | None, status: str | None, now: dt.datetime) -> bool:
    if not isinstance(cached, dict) or not cached.get("checked_at"):
        return True
    checked = parse_iso(cached.get("checked_at"))
    if checked is None:
        return True
    home = (cached.get("home") or {}).get("starters") or []
    away = (cached.get("away") or {}).get("starters") or []
    complete = len(home) >= 11 and len(away) >= 11
    if status == "finished":
        return not complete or now - checked > FINISHED_RECHECK
    if status in ("live", "halftime"):
        return now - checked > LIVE_REFRESH
    if kickoff is not None and kickoff - now <= SOON:
        return now - checked > SOON_REFRESH
    return now - checked > SCHEDULED_REFRESH


# ---------------------------------------------------------------- الكتابة


def apply_to_details(details: object, game_id: str, row: dict, now: dt.datetime) -> bool:
    """بيحط التشكيل في game_details.json بالشكل اللي قارئ التطبيق بيفهمه."""
    if not isinstance(details, dict) or not isinstance(details.get("games"), dict):
        return False
    card = details["games"].get(game_id)
    if not isinstance(card, dict):
        return False
    home = row.get("home") or {}
    away = row.get("away") or {}
    starters_home = home.get("starters") or []
    starters_away = away.get("starters") or []
    if not starters_home and not starters_away:
        return False

    def plain(players: list[dict]) -> list[dict]:
        return [
            {
                "id": player.get("id"),
                "name": player.get("name"),
                "name_ar": player.get("name_ar"),
                "number": player.get("number"),
                "position": player.get("position"),
                "position_ar": player.get("position_ar"),
                "image": player.get("image"),
                "rating": player.get("rating"),
            }
            for player in players
        ]

    card["lineups"] = {
        "formation": home.get("formation") or away.get("formation"),
        "home": plain(starters_home),
        "away": plain(starters_away),
        "home_formation": home.get("formation"),
        "away_formation": away.get("formation"),
        "home_bench": plain(home.get("bench") or []),
        "away_bench": plain(away.get("bench") or []),
        "home_status": home.get("status"),
        "away_status": away.get("status"),
        "source": SOURCE_SCORES,
        "checked_at": now.isoformat(),
    }
    card.pop("lineups_detail", None)   # نسخة قديمة مكررة — lineups فيها الأساسيين والبدلاء
    card["lineups_available"] = True
    card["lineup_source"] = SOURCE_SCORES
    return True


def apply_to_fixtures(fixtures: object, game_id: str, row: dict) -> bool:
    """ملخص صغير في fixtures.json — الأسماء الكاملة بتفضل في lineups.json."""
    if not isinstance(fixtures, dict):
        return False
    for entry in fixtures.get("matches") or []:
        if not isinstance(entry, dict) or str(entry.get("game_id")) != game_id:
            continue
        home = row.get("home") or {}
        away = row.get("away") or {}
        entry["lineups_365"] = {
            "home": len(home.get("starters") or []),
            "away": len(away.get("starters") or []),
            "home_formation": home.get("formation"),
            "away_formation": away.get("formation"),
            "source": SOURCE_SCORES,
        }
        entry["lineup_source"] = SOURCE_SCORES
        return True
    return False


def main() -> int:
    now = now_cairo()
    fixtures = load(FIXTURES_PATH, {})
    details = load(DETAILS_PATH, {})
    cache = load(LINEUPS_PATH, {})
    cache = cache if isinstance(cache, dict) else {}
    games = cache.get("games") if isinstance(cache.get("games"), dict) else {}
    players = cache.get("players") if isinstance(cache.get("players"), dict) else {}

    wanted = targets(fixtures, details)
    if not wanted:
        print("مفيش مباريات عليها hasLineups في الملفات المنشورة — مفيش حاجة تتعمل")
        return 0
    print(f"هدف التشكيلات: {len(wanted)} مباراة (فيها hasLineups)")

    def sort_key(item: tuple[str, dict]) -> tuple[int, str]:
        start = parse_iso(item[1].get("kickoff"))
        return (0 if (item[1].get("status") in ("live", "halftime") or item[1].get("status") == "finished") else 1,
                start.isoformat() if start else "9")

    budget = [MAX_IMAGE_CHECKS]
    photo_for = photo_resolver(players, budget)
    names_cache: dict[str, dict[int, str]] = {}
    fetched = reused = failed = 0
    refused: list[dict] = []
    endpoints: dict[str, int] = {}

    for game_id, info in sorted(wanted.items(), key=sort_key):
        cached = games.get(game_id)
        start = parse_iso(info.get("kickoff"))
        if not needs_refresh(cached, start, info.get("status") or (cached or {}).get("status"), now):
            reused += 1
            continue
        if fetched >= MAX_FETCH:
            print(f"وصلنا حد {MAX_FETCH} مباراة في التشغيلة — الباقي التشغيلة اللي بعدها")
            break

        game = fetch_game(game_id, LANG_AR)
        endpoints["langId=27"] = endpoints.get("langId=27", 0) + 1
        if game is None:
            failed += 1
            refused.append({"game_id": game_id, "reason": "request failed"})
            continue
        fetched += 1

        by_id, _ = member_index(game)
        home_comp = game.get("homeCompetitor") or {}
        away_comp = game.get("awayCompetitor") or {}
        home_raw = home_comp.get("lineups") if isinstance(home_comp.get("lineups"), dict) else {}
        away_raw = away_comp.get("lineups") if isinstance(away_comp.get("lineups"), dict) else {}
        has_real = any(
            as_int(member.get("status")) in (STATUS_STARTING, STATUS_SUBSTITUTE)
            for raw in (home_raw, away_raw)
            for member in raw.get("members") or []
            if isinstance(member, dict)
        )

        english: dict[int, str] = {}
        if has_real:
            english = names_cache.get(game_id)
            if english is None:
                # الأسماء الإنجليزية اللي اتجابت قبل كده بتتقرا من الكاش نفسه
                english = {}
                for side in ("home", "away"):
                    for player in ((cached or {}).get(side) or {}).get("starters") or []:
                        player_id = as_int(player.get("id"))
                        name_en = clean(player.get("name"))
                        if player_id is not None and name_en:
                            english[player_id] = name_en
                wanted_ids = {
                    as_int(member.get("id"))
                    for raw in (home_raw, away_raw)
                    for member in raw.get("members") or []
                    if isinstance(member, dict) and as_int(member.get("status")) in (STATUS_STARTING, STATUS_SUBSTITUTE)
                }
                if [pid for pid in wanted_ids if pid is not None and pid not in english]:
                    english_game = fetch_game(game_id, LANG_EN)
                    endpoints["langId=1"] = endpoints.get("langId=1", 0) + 1
                    english.update(english_names(english_game))
                names_cache[game_id] = english

        row = {
            "status": (cached or {}).get("status"),
            "home": side_lineup(home_comp, by_id, english, photo_for),
            "away": side_lineup(away_comp, by_id, english, photo_for),
            "has_lineups": has_real,
            "checked_at": now.isoformat(),
            "endpoint": "webws.365scores.com/web/game/?gameId=%s&langId=27" % game_id,
        }
        # الحالة والقائمة من نفس رد game_details (الأحدث) — بنقراها من الكاش بتاعه
        card = ((details.get("games") or {}).get(game_id) if isinstance(details, dict) else None) or {}
        row["status"] = card.get("status") or (cached or {}).get("status")
        row["home"]["team"] = row["home"]["team"] or clean(card.get("home"))
        row["away"]["team"] = row["away"]["team"] or clean(card.get("away"))
        games[game_id] = row

    # تعبئة صور اللاعبين الناقصة في الكاش من غير أي نداء للمصدر — بميزانية كل تشغيلة
    images_filled = 0
    for row in games.values():
        if budget[0] <= 0:
            break
        for side in ("home", "away"):
            block = row.get(side) or {}
            for bucket in ("starters", "bench"):
                for player in block.get(bucket) or []:
                    if budget[0] <= 0:
                        break
                    if player.get("image"):
                        continue
                    photo = photo_for(player.get("athlete_id"))
                    if photo:
                        player["image"] = photo
                        images_filled += 1

    # الكاش: مباريات النافذة بس، وصور اللاعبين اللي لسه مستخدمة
    _cutoff = now - dt.timedelta(days=10)
    games = {
        key: value
        for key, value in games.items()
        if key in wanted
        or (
            isinstance(value, dict)
            and parse_iso(value.get("checked_at")) is not None
            and parse_iso(value.get("checked_at")) >= _cutoff
        )
    }
    used = {
        str(player.get("athlete_id"))
        for row in games.values()
        for side in ("home", "away")
        for player in (row.get(side) or {}).get("starters") or []
        if player.get("athlete_id")
    }
    used |= {
        str(player.get("athlete_id"))
        for row in games.values()
        for side in ("home", "away")
        for player in (row.get(side) or {}).get("bench") or []
        if player.get("athlete_id")
    }
    players = {key: value for key, value in players.items() if key in used}

    cache = {
        "updated_at": now.isoformat(),
        "source": SOURCE_SCORES,
        "endpoint": "webws.365scores.com/web/game/?gameId=<id>&langId=27",
        "games": games,
        "players": players,
    }
    write_compact(LINEUPS_PATH, cache)

    applied_details = applied_fixtures = 0
    for game_id, row in games.items():
        if apply_to_details(details, game_id, row, now):
            applied_details += 1
        if apply_to_fixtures(fixtures, game_id, row):
            applied_fixtures += 1
    if applied_details and isinstance(details, dict):
        write_json(DETAILS_PATH, details)
    if applied_fixtures and isinstance(fixtures, dict):
        write_json(FIXTURES_PATH, fixtures)

    def pairs(row: dict) -> tuple[int, int]:
        return (
            len(((row.get("home") or {}).get("starters") or [])),
            len(((row.get("away") or {}).get("starters") or [])),
        )

    complete_games = [key for key, row in games.items() if min(pairs(row)) >= 11]
    partial = [
        key
        for key, row in games.items()
        if max(pairs(row)) > 0 and not min(pairs(row)) >= 11
    ]
    players_total = sum(
        len(((row.get(side) or {}).get("starters") or []))
        for row in games.values()
        for side in ("home", "away")
    )
    missing_images = sum(
        1
        for row in games.values()
        for side in ("home", "away")
        for player in ((row.get(side) or {}).get("starters") or []) + ((row.get(side) or {}).get("bench") or [])
        if not player.get("image")
    )
    fixtures_total = len([entry for entry in (fixtures.get("matches") or []) if isinstance(entry, dict)])
    complete_in_fixtures = 0
    for entry in fixtures.get("matches") or []:
        summary = entry.get("lineups_365") if isinstance(entry, dict) else None
        if isinstance(summary, dict) and (summary.get("home") or 0) >= 11 and (summary.get("away") or 0) >= 11:
            complete_in_fixtures += 1

    report = {
        "updated_at": now.isoformat(),
        "source": SOURCE_SCORES,
        "endpoint_used": "webws.365scores.com/web/game/?gameId=<id>&langId=27 (الأسماء الإنجليزية من langId=1)",
        "endpoint_missing": "webws.365scores.com/web/game/lineups/?gameId= → 404 (مش موجود في المصدر)",
        "fixtures_total": fixtures_total,
        "targets": len(wanted),
        "fetched": fetched,
        "reused_from_cache": reused,
        "failed": failed,
        "calls_by_lang": endpoints,
        "games_with_full_lineup_11_11": len(complete_games),
        "games_with_partial_lineup": len(partial),
        "starters_total": players_total,
        "complete_ids": sorted(complete_games),
        "partial_ids": sorted(partial),
        "refused": refused,
        "applied_to_game_details": applied_details,
        "applied_to_fixtures": applied_fixtures,
        "fixtures_complete_after": complete_in_fixtures,
        "images_filled_this_run": images_filled,
        "players_without_image": missing_images,
        "image_budget_left": budget[0],
    }
    write_json(REPORT_PATH, report)
    print(
        f"التشكيلات: اتجابت {fetched} • من الكاش {reused} • فشلت {failed} | "
        f"كامل 11+11: {len(complete_games)} مباراة • جزئي: {len(partial)} • "
        f"لاعبين أساسيين: {players_total} | صور اتكمّلت {images_filled} (ناقص {missing_images}) | "
        f"game_details {applied_details} • fixtures {applied_fixtures} • "
        f"كامل في fixtures: {complete_in_fixtures}/{fixtures_total}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
