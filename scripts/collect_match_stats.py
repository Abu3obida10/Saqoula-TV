#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إحصائيات المباراة وأحداثها وحضور الجمهور ← docs/data/game_details.json.

ليه الملف ده: تفاصيل المباراة كانت فيها الملعب والحكم والتشكيل والأهداف بس،
من غير **إحصائيات** (استحواذ/تسديدات/على المرمى/ركنيات/أخطاء/تسلل/كروت) ومن غير
أحداث الكروت، والحضور كان بيتكتب صفر أو مش موجود.

المصدر (365scores نفسه اللي التطبيق بيقرأ منه):
  - /web/game/stats/?games=<gameId>  → statistics[] مسطّحة، كل صف:
      {id, name, competitorId, value, valuePercentage, categoryName, order}
    فبنطابق بالأسماء (Possession / Total Shots / Shots On Target / Corners /
    Offsides / Fouls / Yellow Cards / Red Cards / Passes Completed ...) مش بالـid،
    عشان أي إضافة عند المصدر ما تكسرش السكربت.
  - /web/game/?gameId=<gameId>       → events[] (eventType.id/name/subTypeName،
    gameTime، addedTime، competitorId، playerId، extraPlayers) وvenue.attendance.

الكتابة:
  - game_details.json → games.<id>.statistics = {home:{...}, away:{...}, source, updated_at}
    و games.<id>.events = [{minute, added_time, side, type, player, player_ar, ...}]
    و games.<id>.attendance (رقم من المصدر بس — مفيش تخمين).
  - fixtures.json → attendance لنفس الـgame_id (لو المباراة موجودة فيه).
  - كاش docs/data/match_stats.json (المباراة الخالصة تتحفظ مرة، والجارية بتتحدّث،
    والقادمة كل 6 ساعات) + تقرير docs/data/match_stats_report.json.

قواعد: ممنوع اختراع رقم — أي حقل المصدر ما بيديهوش يفضل None، وأي مباراة المصدر
ما بيرجّعش لها إحصائيات بتتسجل في التقرير باسمها مش بتتكتب أصفار.
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    API_ROOT,
    DATA_DIR,
    api_get,
    now_cairo,
    parse_iso,
    write_json,
)
from player_names import player_name_ar  # noqa: E402

GAMES_PATH = DATA_DIR / "game_details.json"
FIXTURES_PATH = DATA_DIR / "fixtures.json"
CACHE_PATH = DATA_DIR / "match_stats.json"
REPORT_PATH = DATA_DIR / "match_stats_report.json"

STATS_URL = f"{API_ROOT}/game/stats/"
GAME_URL = f"{API_ROOT}/game/"

SOURCE = "365scores.com"
MAX_FETCH = 40
LIVE_REFRESH_MINUTES = 3
SCHEDULED_REFRESH_HOURS = 6

# اسم الإحصائية عند المصدر (lower) → الحقل اللي التطبيق بيقراه
STAT_FIELDS: dict[str, str] = {
    "possession": "possession",
    "total shots": "shots",
    "shots on target": "shots_on_target",
    "corners": "corners",
    "offsides": "offsides",
    "fouls": "fouls",
    "yellow cards": "yellow_cards",
    "red cards": "red_cards",
    "passes completed": "passes_completed",
    "pass accuracy": "pass_accuracy",
    "expected goals": "expected_goals",
    "big chances created": "big_chances_created",
    "saves": "saves",
}

# أنواع الأحداث اللي بنكتبها (eventType.name, lower)
EVENT_TYPES: dict[str, str] = {
    "goal": "goal",
    "yellow card": "yellow_card",
    "red card": "red_card",
    "second yellow card": "second_yellow",
    "substitution": "substitution",
    "penalty": "penalty",
    "own goal": "own_goal",
}

NUMBER_RE = re.compile(r"-?\d+(?:\.\d+)?")


def number(value: object) -> float | int | None:
    """رقم من نص المصدر ("36%"، "1.86"، "4") — أو None لو مش رقم."""
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, (int, float)):
        return int(value) if float(value).is_integer() else round(float(value), 2)
    if not isinstance(value, str):
        return None
    match = NUMBER_RE.search(value.replace(",", ""))
    if not match:
        return None
    parsed = float(match.group(0))
    return int(parsed) if parsed.is_integer() else round(parsed, 2)


def load(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def minutes_since(stamp: object) -> float | None:
    moment = parse_iso(stamp) if isinstance(stamp, str) else None
    if moment is None:
        return None
    return (now_cairo() - moment.astimezone(now_cairo().tzinfo)).total_seconds() / 60


def should_fetch(status: str, cached: dict | None) -> bool:
    if not cached:
        return True
    age = minutes_since(cached.get("checked_at"))
    if age is None:
        return True
    if cached.get("ok") and status in ("finished", "ft", "ended"):
        return False  # مباراة خلصت وإحصائياتها اتكتبت: مش بنعيد الطلب
    if status in ("live", "halftime", "first_half", "second_half"):
        return age >= LIVE_REFRESH_MINUTES
    return age >= SCHEDULED_REFRESH_HOURS * 60


def side_map(game: dict) -> dict[int, str]:
    sides: dict[int, str] = {}
    for side in ("home", "away"):
        competitor = game.get(f"{side}Competitor") or {}
        competitor_id = competitor.get("id")
        if isinstance(competitor_id, int) and not isinstance(competitor_id, bool):
            sides[competitor_id] = side
    return sides


def player_names(game: dict) -> dict[int, str]:
    names: dict[int, str] = {}
    for member in game.get("members") or []:
        if not isinstance(member, dict):
            continue
        member_id = member.get("id")
        name = (member.get("name") or "").strip()
        if isinstance(member_id, int) and name:
            names[member_id] = name
    for category in ((game.get("topPerformers") or {}).get("categories") or []):
        for key in ("homePlayer", "awayPlayer"):
            player = category.get(key) if isinstance(category, dict) else None
            if not isinstance(player, dict):
                continue
            player_id = player.get("id")
            name = (player.get("name") or "").strip()
            if isinstance(player_id, int) and name:
                names.setdefault(player_id, name)
    return names


def build_statistics(payload: dict, sides: dict[int, str]) -> dict | None:
    rows = payload.get("statistics")
    if not isinstance(rows, list) or not rows:
        return None
    out: dict[str, dict] = {"home": {}, "away": {}}
    found = False
    for row in rows:
        if not isinstance(row, dict):
            continue
        name = (row.get("name") or "").strip().lower()
        field = STAT_FIELDS.get(name)
        side = sides.get(row.get("competitorId"))
        if field is None or side is None:
            continue
        value = number(row.get("value"))
        if value is None:
            continue
        out[side][field] = value
        found = True
    if not found:
        return None
    out["source"] = SOURCE
    out["updated_at"] = now_cairo().isoformat()
    return out


def build_events(game: dict, sides: dict[int, str], names: dict[int, str]) -> list[dict]:
    events: list[dict] = []
    for event in game.get("events") or []:
        if not isinstance(event, dict):
            continue
        kind = event.get("eventType") or {}
        type_name = (kind.get("name") or "").strip()
        event_type = EVENT_TYPES.get(type_name.lower())
        if event_type is None:
            continue
        side = sides.get(event.get("competitorId"))
        if side is None:
            continue
        player_id = event.get("playerId")
        player = names.get(player_id)
        sub_type = (kind.get("subTypeName") or "").strip() or None
        if event_type == "goal" and sub_type:
            lowered = sub_type.lower()
            if "penalty" in lowered:
                event_type = "penalty"
            elif "own" in lowered:
                event_type = "own_goal"
        extra = [names.get(pid) for pid in event.get("extraPlayers") or []]
        events.append(
            {
                "minute": number(event.get("gameTime")),
                "added_time": number(event.get("addedTime")),
                "side": side,
                "type": event_type,
                "detail": sub_type,
                "player": player,
                "player_ar": player_name_ar(player) if player else None,
                "player_id": player_id if isinstance(player_id, int) else None,
                "related": [name for name in extra if name] or None,
            }
        )
    events.sort(key=lambda item: (item.get("minute") or 0, item.get("added_time") or 0))
    return events


def main() -> int:
    details = load(GAMES_PATH, None)
    if not isinstance(details, dict) or not isinstance(details.get("games"), dict):
        print("game_details.json مش موجود أو شكله غريب — مفيش كتابة")
        return 1
    cache = load(CACHE_PATH, {})
    if not isinstance(cache, dict):
        cache = {}

    games = details["games"]
    fetched = 0
    failures: list[str] = []
    targets = []
    for game_id, entry in games.items():
        if not isinstance(entry, dict):
            continue
        status = str(entry.get("status") or "")
        if should_fetch(status, cache.get(str(game_id))):
            targets.append((str(game_id), entry))
    print(f"match stats: {len(targets)} مباراة محتاجة تحديث من {len(games)}")

    for game_id, entry in targets[:MAX_FETCH]:
        cached = {
            "checked_at": now_cairo().isoformat(),
            "ok": False,
            "statistics": None,
            "events": None,
            "attendance": None,
        }
        try:
            game_payload = api_get(GAME_URL, {"gameId": game_id})
        except Exception as error:  # noqa: BLE001 - مباراة وقعت مش بتوقف الباقي
            print(f"{game_id}: game details فشل — {error}")
            failures.append(f"{game_id}: game details")
            cache[game_id] = cached
            continue
        game = game_payload.get("game") or game_payload
        sides = side_map(game)
        names = player_names(game)
        cached["events"] = build_events(game, sides, names)
        venue = game.get("venue") if isinstance(game.get("venue"), dict) else {}
        cached["attendance"] = number(venue.get("attendance"))

        try:
            stats_payload = api_get(STATS_URL, {"games": game_id})
            cached["statistics"] = build_statistics(stats_payload, sides)
        except Exception as error:  # noqa: BLE001
            print(f"{game_id}: game stats فشل — {error}")
            failures.append(f"{game_id}: game stats")
            cached["statistics"] = None
        cached["ok"] = bool(cached["statistics"])
        fetched += 1
        cache[game_id] = cached

    written = 0
    for game_id, entry in games.items():
        record = cache.get(str(game_id))
        if not isinstance(record, dict):
            continue
        changed = False
        if record.get("statistics") and entry.get("statistics") != record["statistics"]:
            entry["statistics"] = record["statistics"]
            changed = True
        if record.get("events") and entry.get("events") != record["events"]:
            entry["events"] = record["events"]
            changed = True
        if record.get("attendance") is not None and entry.get("attendance") != record["attendance"]:
            entry["attendance"] = record["attendance"]
            changed = True
        if changed:
            written += 1

    details["updated_at"] = now_cairo().isoformat()
    write_json(GAMES_PATH, details)
    write_json(CACHE_PATH, cache)

    fixtures = load(FIXTURES_PATH, None)
    fixtures_updated = 0
    if isinstance(fixtures, dict) and isinstance(fixtures.get("matches"), list):
        for match in fixtures["matches"]:
            if not isinstance(match, dict):
                continue
            record = cache.get(str(match.get("game_id")))
            if not isinstance(record, dict) or record.get("attendance") is None:
                continue
            if match.get("attendance") != record["attendance"]:
                match["attendance"] = record["attendance"]
                fixtures_updated += 1
        if fixtures_updated:
            write_json(FIXTURES_PATH, fixtures)

    with_stats = sum(1 for record in cache.values() if isinstance(record, dict) and record.get("statistics"))
    with_events = sum(1 for record in cache.values() if isinstance(record, dict) and record.get("events"))
    with_attendance = sum(
        1 for record in cache.values() if isinstance(record, dict) and record.get("attendance") is not None
    )
    report = {
        "updated_at": now_cairo().isoformat(),
        "source": SOURCE,
        "endpoints": {
            "statistics": f"{STATS_URL}?games=<gameId>",
            "events": f"{GAME_URL}?gameId=<gameId>",
        },
        "games_total": len(games),
        "games_fetched_this_run": fetched,
        "games_with_statistics": with_stats,
        "games_with_events": with_events,
        "games_with_attendance": with_attendance,
        "games_written_this_run": written,
        "fixtures_attendance_updated": fixtures_updated,
        "failures": failures[:40],
        "note_ar": "أي مباراة المصدر ما بيرجّعش لها إحصائيات بتفضل من غير الحقل — مش أصفار.",
    }
    write_json(REPORT_PATH, report)
    print(
        f"match stats: اتجاب {fetched} | إحصائيات {with_stats}/{len(games)} | "
        f"أحداث {with_events} | حضور {with_attendance} | اتكتب {written}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
