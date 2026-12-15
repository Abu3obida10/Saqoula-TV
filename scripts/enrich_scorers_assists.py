#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""ترتيب الأسيست + تمريرات كل هداف ← docs/data/scorers_<id>.json.

المشكلة اللي بيعالجها: ملف الهدافين كان مرتب بالأهداف بس، والأسيست كان ناقص
لأغلب اللاعبين (المصدر بيرجّع جدول Assists كامل، ومكانش بيتقرا منه غير اللي
بيتصادف إنه في جدول الأهداف). النتيجة إن شاشة «الأهداف والأسيست» مكانت
هتلاقي ترتيب أسيست أصلًا.

اللي بيتعمل لكل بطولة في docs/data/scorers_index.json:
  1) /web/stats/?competitions=<id> → جدول Assists (وبعده Goals للاحتياط).
  2) كل هداف في الملف: لو assists فاضي بيتكتب من جدول الأسيست بنفس player_id.
  3) assists_ranking: أول 15 لاعب في جدول الأسيست (rank/name/player_ar/team/
     assists/player_image) — ترتيب المصدر نفسه، مش محسوب عندنا.
  4) assists_report.json: الأرقام لكل بطولة.

الكاش docs/data/assists_cache.json: البطولة تتسأل كل 3 ساعات (التمريرات مش
بتتغير كل نص ساعة)، وأي بطولة المصدر ما بيرجّعش لها جدول أسيست بتتسجل بالتقرير.
"""

from __future__ import annotations

import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    DATA_DIR,
    STATS_URL,
    api_get,
    now_cairo,
    parse_iso,
    write_json,
)
from player_names import player_name_ar  # noqa: E402

INDEX_PATH = DATA_DIR / "scorers_index.json"
IMAGES_PATH = DATA_DIR / "player_images.json"
CACHE_PATH = DATA_DIR / "assists_cache.json"
REPORT_PATH = DATA_DIR / "assists_report.json"

TYPE_ASSISTS = 2
TOP_ASSISTS = 15
CACHE_HOURS = 3


def load(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def as_int(value: object) -> int | None:
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, float) and value.is_integer():
        return int(value)
    if isinstance(value, str):
        text = value.strip()
        if text.isdigit() or (text.startswith("-") and text[1:].isdigit()):
            return int(text)
    return None


def stat_of(row: dict, type_id: int) -> object:
    for stat in row.get("stats") or []:
        if isinstance(stat, dict) and stat.get("typeId") == type_id:
            return stat.get("value")
    return None


def tables_of(payload: dict) -> dict[str, list]:
    """جداول athletesStats بالاسم — المصدر بيرجّعها dict أو list (الاتنين حقيقيين)."""
    stats = payload.get("stats")
    if not isinstance(stats, dict):
        return {}
    athletes = stats.get("athletesStats")
    tables: object = None
    if isinstance(athletes, dict):
        tables = athletes.get("tables")
    elif isinstance(athletes, list):
        tables = athletes
    if not isinstance(tables, list):
        return {}
    out: dict[str, list] = {}
    for table in tables:
        if not isinstance(table, dict):
            continue
        name = (table.get("name") or "").strip().lower()
        rows = table.get("rows")
        if name and isinstance(rows, list):
            out[name] = rows
    return out


def team_names(payload: dict) -> dict[int, str]:
    teams: dict[int, str] = {}
    for competitor in payload.get("competitors") or []:
        if not isinstance(competitor, dict):
            continue
        competitor_id = competitor.get("id")
        name = (competitor.get("name") or "").strip()
        if isinstance(competitor_id, int) and name:
            teams[competitor_id] = name
    return teams


def fresh(cached: object) -> bool:
    if not isinstance(cached, dict):
        return False
    stamp = parse_iso(cached.get("checked_at")) if isinstance(cached.get("checked_at"), str) else None
    if stamp is None:
        return False
    age_hours = (now_cairo() - stamp.astimezone(now_cairo().tzinfo)).total_seconds() / 3600
    return age_hours < CACHE_HOURS


def assists_from(payload: dict) -> tuple[dict[int, int], dict[int, dict], dict[int, str]]:
    """(player_id → assists، player_id → بيانات اللاعب، competitor_id → اسم الفريق)."""
    tables = tables_of(payload)
    teams = team_names(payload)
    assists: dict[int, int] = {}
    players: dict[int, dict] = {}
    for row in tables.get("assists") or []:
        entity = row.get("entity") if isinstance(row, dict) else None
        if not isinstance(entity, dict):
            continue
        player_id = as_int(entity.get("id"))
        value = as_int(stat_of(row, TYPE_ASSISTS))
        if player_id is None:
            continue
        if value is not None:
            assists[player_id] = max(assists.get(player_id, 0), value)
        players[player_id] = {
            "name": (entity.get("name") or "").strip() or None,
            "competitor_id": as_int(entity.get("competitorId")),
        }
    # جدول الأهداف فيه assists كمان لبعض اللاعبين (احتياط)
    for row in tables.get("goals") or []:
        entity = row.get("entity") if isinstance(row, dict) else None
        if not isinstance(entity, dict):
            continue
        player_id = as_int(entity.get("id"))
        value = as_int(stat_of(row, TYPE_ASSISTS))
        if player_id is None or value is None:
            continue
        assists[player_id] = max(assists.get(player_id, 0), value)
        players.setdefault(
            player_id,
            {
                "name": (entity.get("name") or "").strip() or None,
                "competitor_id": as_int(entity.get("competitorId")),
            },
        )
    return assists, players, teams


def main() -> int:
    index = load(INDEX_PATH, None)
    if not isinstance(index, dict) or not isinstance(index.get("competitions"), list):
        print("scorers_index.json مش موجود — مفيش كتابة")
        return 1
    cache = load(CACHE_PATH, {})
    if not isinstance(cache, dict):
        cache = {}
    images = load(IMAGES_PATH, {})
    image_map: dict[int, str] = {}
    if isinstance(images, dict):
        source = images.get("players") if isinstance(images.get("players"), dict) else images
        for key, value in source.items():
            player_id = as_int(key)
            if player_id is not None and isinstance(value, str) and value.startswith("http"):
                image_map[player_id] = value

    report_rows: list[dict] = []
    total_players = 0
    total_filled = 0
    total_rankings = 0
    missing_tables: list[str] = []

    for entry in index["competitions"]:
        if not isinstance(entry, dict):
            continue
        competition_id = as_int(entry.get("competition_id"))
        file_name = entry.get("file")
        if competition_id is None or not file_name:
            continue
        path = DATA_DIR / file_name
        payload = load(path, None)
        if not isinstance(payload, dict) or not isinstance(payload.get("scorers"), list):
            report_rows.append(
                {
                    "competition_id": competition_id,
                    "name_ar": entry.get("name_ar"),
                    "file": file_name,
                    "players": 0,
                    "assists_filled": 0,
                    "assists_ranking": 0,
                    "status": "ملف الهدافين مش موجود",
                }
            )
            continue

        key = str(competition_id)
        record = cache.get(key)
        if not fresh(record):
            try:
                stats_payload = api_get(STATS_URL, {"competitions": competition_id})
            except Exception as error:  # noqa: BLE001
                print(f"{competition_id} {entry.get('name_ar')}: stats فشل — {error}")
                report_rows.append(
                    {
                        "competition_id": competition_id,
                        "name_ar": entry.get("name_ar"),
                        "file": file_name,
                        "players": len(payload["scorers"]),
                        "assists_filled": 0,
                        "assists_ranking": 0,
                        "status": f"فشل الطلب: {error}",
                    }
                )
                continue
            assists, players, teams = assists_from(stats_payload)
            record = {
                "checked_at": now_cairo().isoformat(),
                "assists": {str(pid): value for pid, value in assists.items()},
                "players": {str(pid): info for pid, info in players.items()},
                "teams": {str(cid): name for cid, name in teams.items()},
            }
            cache[key] = record

        assists = {int(pid): value for pid, value in (record.get("assists") or {}).items()}
        players = {int(pid): info for pid, info in (record.get("players") or {}).items()}
        teams = {int(cid): name for cid, name in (record.get("teams") or {}).items()}

        scorers = [row for row in payload["scorers"] if isinstance(row, dict)]
        filled = 0
        known: dict[int, dict] = {}
        for scorer in scorers:
            player_id = as_int(scorer.get("player_id"))
            if player_id is None:
                continue
            if scorer.get("assists") is None and player_id in assists:
                scorer["assists"] = assists[player_id]
            if scorer.get("assists") is not None:
                filled += 1
            known[player_id] = scorer

        ranking = []
        for player_id, value in sorted(assists.items(), key=lambda item: (-item[1], item[0])):
            if value <= 0:
                continue
            info = players.get(player_id) or {}
            scorer = known.get(player_id) or {}
            name = scorer.get("name") or info.get("name")
            if not name:
                continue
            team = scorer.get("team") or teams.get(info.get("competitor_id"))
            ranking.append(
                {
                    "rank": len(ranking) + 1,
                    "name": name,
                    "player_ar": scorer.get("player_ar") or player_name_ar(name),
                    "player_id": player_id,
                    "team": team,
                    "team_ar": scorer.get("team_ar"),
                    "assists": value,
                    "player_image": scorer.get("player_image") or image_map.get(player_id),
                }
            )
            if len(ranking) >= TOP_ASSISTS:
                break

        payload["assists_ranking"] = ranking
        payload["assists_source"] = "365scores.com"
        payload["assists_updated_at"] = now_cairo().isoformat()
        write_json(path, payload)

        total_players += len(scorers)
        total_filled += filled
        total_rankings += len(ranking)
        if not ranking:
            missing_tables.append(str(entry.get("name_ar") or competition_id))
        report_rows.append(
            {
                "competition_id": competition_id,
                "name_ar": entry.get("name_ar"),
                "file": file_name,
                "players": len(scorers),
                "assists_filled": filled,
                "assists_ranking": len(ranking),
                "top_assists": ranking[0]["assists"] if ranking else None,
                "status": "تم" if ranking else "المصدر مفيش فيه جدول أسيست",
            }
        )
        print(
            f"{entry.get('name_ar') or competition_id}: لاعبين {len(scorers)} | "
            f"أسيست متعبّي {filled} | ترتيب أسيست {len(ranking)}"
        )

    write_json(CACHE_PATH, cache)
    report = {
        "updated_at": now_cairo().isoformat(),
        "source": "365scores.com",
        "endpoint": f"{STATS_URL}?competitions=<competition_id>",
        "type_id": TYPE_ASSISTS,
        "competitions_total": len(report_rows),
        "players_total": total_players,
        "players_with_assists": total_filled,
        "assists_ranking_entries": total_rankings,
        "competitions_without_assists_table": missing_tables,
        "competitions": report_rows,
    }
    write_json(REPORT_PATH, report)
    print(
        f"assists: {len(report_rows)} بطولة | لاعبين {total_players} | "
        f"أسيست متعبّي {total_filled} | صفوف ترتيب {total_rankings}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
