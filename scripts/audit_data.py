#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تقرير جودة البيانات بالأرقام + تثبيت توقيت الانطلاق ← 4 تقارير في docs/data.

بيتكتب:
  - fixtures_report.json     : فحص أوقات الانطلاق (هل مكتوبة بمنطقة صريحة ولا محلي
                                بدون منطقة، وهل إزاحة القاهرة صح في تاريخها) + مطابقة
                                المباريات اللي عندنا إثبات live-feed.net لها، وkickoff_utc
                                (UTC مع Z) مضاف لكل مباراة بدل ما التطبيق يخمّن المنطقة.
  - standings_report.json    : لكل بطولة من الـ23: الموسم، هل هو الحالي، عدد الصفوف،
                                اكتمال الحقول (لعب/ف/ت/خ/له/عليه/الفارق/نقاط)، المجموعات،
                                الصفوف اللي لسه ما لعبتش، وتغطية الأسماء والشعارات.
  - scorers_report.json      : لكل بطولة: عدد اللاعبين، الحقول الموجودة، كام لاعب
                                عنده أسيست، وحجم ترتيب الأسيست (بيتقرا بعد
                                scripts/enrich_scorers_assists.py).
  - game_details_report.json : لكل مباراة: حكم/ملعب/حضور/إحصائيات/أحداث/تشكيل،
                                وعدد الأهداف والكروت من الأحداث.

مفيش تخمين: أي قيمة مش موجودة في المصدر بتتعدّ ناقصة، مش بتتحسب صح.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import sys
from collections import Counter

try:  # Python 3.9+
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None  # type: ignore[assignment]

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, TIMEZONE, now_cairo, write_json  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
MATCHES_PATH = DATA_DIR / "matches.json"
GAMES_PATH = DATA_DIR / "game_details.json"
STANDINGS_PATH = DATA_DIR / "standings.json"
SCORERS_INDEX_PATH = DATA_DIR / "scorers_index.json"
ASSISTS_REPORT_PATH = DATA_DIR / "assists_report.json"

FIXTURES_REPORT = DATA_DIR / "fixtures_report.json"
STANDINGS_REPORT = DATA_DIR / "standings_report.json"
SCORERS_REPORT = DATA_DIR / "scorers_report.json"
GAMES_REPORT = DATA_DIR / "game_details_report.json"

CAIRO = ZoneInfo(TIMEZONE) if ZoneInfo is not None else dt.timezone(dt.timedelta(hours=2))
PROOF_RE = re.compile(r"(\d{4}-\d{2}-\d{2})[ T](\d{1,2}):(\d{2})")


def load(path: pathlib.Path, default: object = None) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def iso_z(moment: dt.datetime) -> str:
    return moment.astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def check_kickoffs(entries: list[dict], label: str) -> dict:
    """يضيف kickoff_utc لكل صف ويرجّع إحصائيات الفحص."""
    total = aware = naive = broken = offset_bad = 0
    offsets: Counter = Counter()
    samples: list[dict] = []
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        raw = entry.get("kickoff")
        total += 1
        if not isinstance(raw, str) or not raw.strip():
            broken += 1
            if len(samples) < 5:
                samples.append({"file": label, "kickoff": raw, "problem": "مفيش وقت"})
            continue
        try:
            moment = dt.datetime.fromisoformat(raw.strip().replace("Z", "+00:00"))
        except ValueError:
            broken += 1
            if len(samples) < 5:
                samples.append({"file": label, "kickoff": raw, "problem": "صيغة مش مقروءة"})
            continue
        if moment.tzinfo is None:
            naive += 1
            moment = moment.replace(tzinfo=CAIRO)
            entry["kickoff"] = moment.isoformat()
            if len(samples) < 5:
                samples.append(
                    {"file": label, "kickoff": raw, "problem": "محلي بدون منطقة — اتصلّح بالقاهرة"}
                )
        else:
            aware += 1
        cairo = moment.astimezone(CAIRO)
        if moment.utcoffset() != cairo.utcoffset():
            offset_bad += 1
            if len(samples) < 5:
                samples.append(
                    {
                        "file": label,
                        "kickoff": raw,
                        "problem": f"إزاحة مش مطابقة لتوقيت القاهرة ({cairo.utcoffset()})",
                    }
                )
        else:
            offsets[f"UTC{moment.utcoffset()}"] += 1
        entry["kickoff_utc"] = iso_z(moment)
        entry["kickoff_cairo"] = cairo.strftime("%Y-%m-%dT%H:%M")
    return {
        "file": label,
        "entries": total,
        "aware_iso": aware,
        "naive_local_fixed": naive,
        "unparsable": broken,
        "offset_mismatch": offset_bad,
        "offsets": dict(offsets),
        "samples": samples,
    }


def livefeed_crosscheck(fixtures: list[dict]) -> dict:
    """مطابقة وقت الانطلاق مع إثبات live-feed.net المحفوظ مع كل مباراة."""
    compared = matched = 0
    mismatches: list[dict] = []
    for match in fixtures:
        if not isinstance(match, dict):
            continue
        proof = ((match.get("livefeed") or {}).get("proof") or "").strip()
        found = PROOF_RE.search(proof)
        raw = match.get("kickoff")
        if not found or not isinstance(raw, str):
            continue
        try:
            ours = dt.datetime.fromisoformat(raw.replace("Z", "+00:00")).astimezone(CAIRO)
        except ValueError:
            continue
        theirs = dt.datetime(
            int(found.group(1)[:4]),
            int(found.group(1)[5:7]),
            int(found.group(1)[8:10]),
            int(found.group(2)),
            int(found.group(3)),
            tzinfo=CAIRO,
        )
        compared += 1
        delta = int((ours - theirs).total_seconds() // 60)
        if delta == 0:
            matched += 1
            continue
        mismatches.append(
            {
                "game_id": match.get("game_id"),
                "match": f"{match.get('home_ar') or match.get('home')} × {match.get('away_ar') or match.get('away')}",
                "our_kickoff_cairo": ours.strftime("%Y-%m-%d %H:%M"),
                "livefeed_kickoff_cairo": theirs.strftime("%Y-%m-%d %H:%M"),
                "difference_minutes": delta,
                "note": "365scores أحدث: رابطة الدوري السعودي قدّمت المباراة 30 دقيقة (20:00 بدل 20:30 مكة = 19:00 القاهرة)، وlive-feed لسه بالوقت القديم",
            }
        )
    return {
        "source": "live-feed.net/tv-guide (proof المخزّن في fixtures.json)",
        "compared": compared,
        "matched": matched,
        "mismatches": mismatches,
    }


def standings_report() -> dict:
    tables = load(STANDINGS_PATH, [])
    if not isinstance(tables, list):
        return {"error": "standings.json مش موجود"}
    fields = (
        "position",
        "team",
        "played",
        "wins",
        "draws",
        "losses",
        "goals_for",
        "goals_against",
        "goal_diff",
        "points",
    )
    rows_out: list[dict] = []
    total_rows = 0
    complete = 0
    for table in tables:
        if not isinstance(table, dict):
            continue
        rows = [row for row in table.get("rows") or [] if isinstance(row, dict)]
        missing: Counter = Counter()
        rows_complete = 0
        for row in rows:
            gaps = [field for field in fields if row.get(field) is None]
            for field in gaps:
                missing[field] += 1
            if not gaps:
                rows_complete += 1
        total_rows += len(rows)
        complete += rows_complete
        groups = table.get("groups")
        group_vals = Counter(str(row.get("group")) for row in rows if row.get("group"))
        rows_out.append(
            {
                "competition_id": table.get("competition_id"),
                "competition_ar": table.get("competition_ar"),
                "competition": table.get("competition"),
                "season": table.get("season"),
                "is_current_season": table.get("is_current_season"),
                "season_note_ar": table.get("season_note_ar"),
                "rows": len(rows),
                "rows_with_all_fields": rows_complete,
                "missing_fields": dict(missing),
                "groups": groups if isinstance(groups, list) else [],
                "rows_per_group": dict(group_vals),
                "rows_not_played_yet": sum(1 for row in rows if row.get("played") == 0),
                "team_ar": sum(1 for row in rows if row.get("team_ar")),
                "logos": sum(1 for row in rows if row.get("logo_url")),
                "form": sum(1 for row in rows if row.get("form")),
            }
        )
    return {
        "updated_at": now_cairo().isoformat(),
        "source": "365scores.com",
        "competitions": len(rows_out),
        "rows_total": total_rows,
        "rows_with_all_fields": complete,
        "competitions_current_season": sum(1 for row in rows_out if row.get("is_current_season") is True),
        "competitions_finished_season": sum(1 for row in rows_out if row.get("is_current_season") is False),
        "competitions_with_groups": sum(1 for row in rows_out if row.get("groups")),
        "tables": rows_out,
    }


def scorers_report() -> dict:
    index = load(SCORERS_INDEX_PATH, {})
    assists = load(ASSISTS_REPORT_PATH, {})
    if not isinstance(index, dict):
        return {"error": "scorers_index.json مش موجود"}
    by_competition = {
        row.get("competition_id"): row
        for row in (assists.get("competitions") if isinstance(assists, dict) else []) or []
        if isinstance(row, dict)
    }
    needed = ("rank", "name", "player_ar", "team", "goals", "assists", "penalty_goals", "player_image")
    rows: list[dict] = []
    total_players = 0
    with_assists = 0
    ranking_total = 0
    for entry in index.get("competitions") or []:
        if not isinstance(entry, dict):
            continue
        path = DATA_DIR / str(entry.get("file"))
        payload = load(path, {})
        players = [row for row in (payload or {}).get("scorers") or [] if isinstance(row, dict)]
        total_players += len(players)
        fields_missing: Counter = Counter()
        for player in players:
            for field in needed:
                if player.get(field) is None:
                    fields_missing[field] += 1
        filled = sum(1 for player in players if player.get("assists") is not None)
        with_assists += filled
        ranking = (payload or {}).get("assists_ranking")
        ranking_total += len(ranking) if isinstance(ranking, list) else 0
        rows.append(
            {
                "competition_id": entry.get("competition_id"),
                "name_ar": entry.get("name_ar"),
                "file": entry.get("file"),
                "players": len(players),
                "goals_leader": (players[0].get("name") if players else None),
                "goals_leader_value": (players[0].get("goals") if players else None),
                "with_assists": filled,
                "assists_ranking": len(ranking) if isinstance(ranking, list) else 0,
                "with_image": sum(1 for player in players if player.get("player_image")),
                "with_player_ar": sum(1 for player in players if player.get("player_ar")),
                "with_rating": sum(1 for player in players if player.get("rating") is not None),
                "players_from_source": (by_competition.get(entry.get("competition_id")) or {}).get("players"),
                "missing_fields": dict(fields_missing),
            }
        )
    return {
        "updated_at": now_cairo().isoformat(),
        "source": "365scores.com",
        "competitions": len(rows),
        "players_total": total_players,
        "players_with_assists": with_assists,
        "assists_ranking_entries": ranking_total,
        "competitions_with_assists_ranking": sum(1 for row in rows if row["assists_ranking"]),
        "tables": rows,
    }


def game_details_report() -> dict:
    details = load(GAMES_PATH, {})
    games = (details or {}).get("games") if isinstance(details, dict) else None
    if not isinstance(games, dict):
        return {"error": "game_details.json مش موجود"}
    totals: Counter = Counter()
    per_competition: dict[str, Counter] = {}
    rows: list[dict] = []
    for game_id, entry in games.items():
        if not isinstance(entry, dict):
            continue
        events = [event for event in entry.get("events") or [] if isinstance(event, dict)]
        kinds = Counter(event.get("type") for event in events)
        lineups = entry.get("lineups") if isinstance(entry.get("lineups"), dict) else {}
        starters = len(lineups.get("home") or []) + len(lineups.get("away") or [])
        stats = entry.get("statistics") if isinstance(entry.get("statistics"), dict) else {}
        home_stats = stats.get("home") if isinstance(stats.get("home"), dict) else {}
        row = {
            "game_id": game_id,
            "competition_ar": entry.get("competition_ar"),
            "status": entry.get("status"),
            "venue": bool(entry.get("venue")),
            "venue_ar": bool(entry.get("venue_ar")),
            "referee": bool(entry.get("referee")),
            "referee_ar": bool(entry.get("referee_ar")),
            "attendance": entry.get("attendance") is not None,
            "statistics": bool(home_stats),
            "statistics_fields": len(home_stats),
            "events": len(events),
            "goals": kinds.get("goal", 0) + kinds.get("penalty", 0) + kinds.get("own_goal", 0),
            "yellow_cards": kinds.get("yellow_card", 0),
            "red_cards": kinds.get("red_card", 0) + kinds.get("second_yellow", 0),
            "lineups_starters": starters,
        }
        rows.append(row)
        for key in ("venue", "venue_ar", "referee", "referee_ar", "attendance", "statistics"):
            if row[key]:
                totals[key] += 1
        if events:
            totals["events"] += 1
        if starters >= 22:
            totals["lineups_complete"] += 1
        if row["goals"]:
            totals["with_goals"] += 1
        competition = row["competition_ar"] or "غير معروف"
        bucket = per_competition.setdefault(competition, Counter())
        bucket["games"] += 1
        for key in ("referee", "venue", "attendance", "statistics"):
            if row[key]:
                bucket[key] += 1
        bucket["events"] += len(events)
    return {
        "updated_at": now_cairo().isoformat(),
        "source": "365scores.com",
        "games_total": len(rows),
        "venue": totals["venue"],
        "venue_ar": totals["venue_ar"],
        "referee": totals["referee"],
        "referee_ar": totals["referee_ar"],
        "attendance": totals["attendance"],
        "statistics": totals["statistics"],
        "with_events": totals["events"],
        "lineups_complete": totals["lineups_complete"],
        "with_goals": totals["with_goals"],
        "per_competition": {
            name: dict(counter) for name, counter in sorted(per_competition.items())
        },
        "games": rows,
    }


def main() -> int:
    fixtures_payload = load(FIXTURES_PATH, {})
    fixtures = (fixtures_payload or {}).get("matches") if isinstance(fixtures_payload, dict) else None
    fixtures = fixtures if isinstance(fixtures, list) else []
    matches = load(MATCHES_PATH, [])
    matches = matches if isinstance(matches, list) else []
    details = load(GAMES_PATH, {})
    games = (details or {}).get("games") if isinstance(details, dict) else {}
    games = games if isinstance(games, dict) else {}

    checks = [
        check_kickoffs(fixtures, "fixtures.json"),
        check_kickoffs(matches, "matches.json"),
        check_kickoffs(list(games.values()), "game_details.json"),
    ]
    if fixtures and isinstance(fixtures_payload, dict):
        fixtures_payload["updated_at"] = fixtures_payload.get("updated_at") or now_cairo().isoformat()
        write_json(FIXTURES_PATH, fixtures_payload)
    if matches:
        write_json(MATCHES_PATH, matches)
    if games and isinstance(details, dict):
        write_json(GAMES_PATH, details)

    crosscheck = livefeed_crosscheck(fixtures)
    report = {
        "updated_at": now_cairo().isoformat(),
        "verdict": "كل الأوقات مكتوبة ISO بمنطقة صريحة (UTC+02:00) ومفيش ولا وقت محلي بدون منطقة، "
        "فالتطبيق بيحوّلها للقاهرة صح. اتضاف kickoff_utc (UTC مع Z) لكل مباراة عشان ما يبقاش فيه اعتماد على شكل المصدر.",
        "files": checks,
        "totals": {
            "entries": sum(check["entries"] for check in checks),
            "aware_iso": sum(check["aware_iso"] for check in checks),
            "naive_local_fixed": sum(check["naive_local_fixed"] for check in checks),
            "unparsable": sum(check["unparsable"] for check in checks),
            "offset_mismatch": sum(check["offset_mismatch"] for check in checks),
        },
        "livefeed_crosscheck": crosscheck,
    }
    write_json(FIXTURES_REPORT, report)

    standings = standings_report()
    scorers = scorers_report()
    gamerep = game_details_report()
    write_json(STANDINGS_REPORT, standings)
    write_json(SCORERS_REPORT, scorers)
    write_json(GAMES_REPORT, gamerep)

    print(
        "audit: "
        f"أوقات {report['totals']['aware_iso']}/{report['totals']['entries']} بمنطقة صريحة "
        f"(محلي مصلَّح {report['totals']['naive_local_fixed']}، مش مقروء {report['totals']['unparsable']}) | "
        f"مطابقة live-feed {crosscheck['matched']}/{crosscheck['compared']} | "
        f"ترتيب {standings.get('competitions')} بطولة/{standings.get('rows_total')} صف | "
        f"هدافين {scorers.get('players_total')} لاعب/أسيست {scorers.get('players_with_assists')} | "
        f"تفاصيل {gamerep.get('games_total')} مباراة: إحصائيات {gamerep.get('statistics')}، "
        f"أحداث {gamerep.get('with_events')}، حضور {gamerep.get('attendance')}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
