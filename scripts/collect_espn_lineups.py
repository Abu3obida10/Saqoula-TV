#!/usr/bin/env python3
"""تشكيلات ESPN للمباريات القريبة من الانطلاق مهمة التشكيلة.

ESPN بيرجع `rosters` في summary بس لما التشكيلة تتعلن (حوالي ساعة قبل المباراة)،
فالسكربت ده بيسأل عن نافذة صغيرة بس (من 6 ساعات قبل الانطلاق لحد 4 ساعات بعده)
بدل ما يضرب 40 ملخص كل نص ساعة لمباريات لسه بعيدة.

بيشتغل بعد scripts/collect_espn.py وبيستعمل نفس الدوال (scoreboard/summary/slug).

  fixtures.json → المباريات اللي مفيهاش 11+11
  scoreboard?dates=YYYYMMDD → رقم الحدث في اليوم
  summary?event=ID → rosters (starter/jersey/position/formationPlace) + gameInfo

الكتابة: lineups (home/away/formation/subs) + lineups_available + lineup_source=espn
في fixtures.json وgame_details.json، والتقرير docs/data/espn_lineups_report.json.
ممنوع التخمين: مطابقة بالتاريخ + اسمي الفريقين + مرشح واحد بس.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_espn import (  # noqa: E402
    SITE,
    get_json,
    in_cairo,
    scoreboard_events,
    slug_for,
    summary_detail,
)
from collect_matches import DATA_DIR, now_cairo, parse_iso, write_json  # noqa: E402
from team_match import find_match  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
GAME_DETAILS_PATH = DATA_DIR / "game_details.json"
REPORT_PATH = DATA_DIR / "espn_lineups_report.json"

EARLY = dt.timedelta(hours=6)   # المباراة اللي بدأت من 6 ساعات
LATE = dt.timedelta(hours=4)    # والمباراة اللي هتبدأ خلال 4 ساعات
MAX_SUMMARIES = 30


def starters(entry: dict, side: str) -> int:
    lineups = entry.get("lineups") if isinstance(entry.get("lineups"), dict) else {}
    players = lineups.get(side)
    return len(players) if isinstance(players, list) else 0


def has_full_lineup(entry: dict) -> bool:
    return starters(entry, "home") >= 11 and starters(entry, "away") >= 11


def load(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def main() -> int:
    now = now_cairo()
    tz = now.tzinfo
    payload = load(FIXTURES_PATH)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json مش موجود")
        return 1
    entries = [entry for entry in payload["matches"] if isinstance(entry, dict)]

    # 1) المرشحين: قريبين من الانطلاق ومفيهمش تشكيل كامل وليهم بطولة عند ESPN
    groups: dict[tuple[str, str], list[tuple[int, dict]]] = {}
    for index, entry in enumerate(entries):
        if has_full_lineup(entry):
            continue
        kickoff = parse_iso(entry.get("kickoff"))
        if kickoff is None:
            continue
        local = in_cairo(kickoff, tz) or kickoff
        if not (now - EARLY <= local <= now + LATE):
            continue
        slug = slug_for(entry)
        if slug is None:
            continue
        groups.setdefault((slug, local.date().strftime("%Y%m%d")), []).append((index, entry))

    print(f"نافذة التشكيلات: {sum(len(v) for v in groups.values())} مباراة في {len(groups)} يوم/بطولة")

    log: list[dict] = []
    matched = 0
    filled = 0
    complete = 0
    game_details = load(GAME_DETAILS_PATH)
    summaries = 0

    for (slug, day), wanted in sorted(groups.items()):
        scoreboard = get_json(f"{SITE}/{slug}/scoreboard?dates={day}", log, f"scoreboard:{slug}:{day}")
        events = scoreboard_events(scoreboard) if scoreboard is not None else []
        for index, entry in wanted:
            hit, _reason = find_match(entry, events, "home", "away", "home", "away")
            if hit is None or summaries >= MAX_SUMMARIES:
                continue
            matched += 1
            summaries += 1
            summary = get_json(
                f"{SITE}/{slug}/summary?event={hit.get('id')}", log, f"summary:{slug}:{hit.get('id')}"
            )
            if summary is None:
                continue
            detail = summary_detail(summary, hit)
            if not detail.get("lineups_available"):
                continue
            entry["lineups"] = detail["lineups"]
            entry["lineups_available"] = True
            entry["lineup_source"] = "espn"
            entry["espn_id"] = hit.get("id")
            filled += 1
            if has_full_lineup(entry):
                complete += 1
            if not entry.get("venue") and detail.get("venue"):
                entry["venue"] = detail["venue"]
            if entry.get("attendance") is None and detail.get("attendance") is not None:
                entry["attendance"] = detail["attendance"]
            if isinstance(game_details, dict) and isinstance(game_details.get("games"), dict):
                card = game_details["games"].get(str(entry.get("game_id") or ""))
                if isinstance(card, dict):
                    card["lineups"] = detail["lineups"]
                    card["lineups_available"] = True
                    card["lineup_source"] = "espn"
                    card["espn_id"] = hit.get("id")

    if filled:
        write_json(FIXTURES_PATH, payload)
        if isinstance(game_details, dict) and isinstance(game_details.get("games"), dict):
            write_json(GAME_DETAILS_PATH, game_details)

    report = {
        "updated_at": now.isoformat(),
        "window_hours": {"before": EARLY.total_seconds() / 3600, "after": LATE.total_seconds() / 3600},
        "candidates": sum(len(value) for value in groups.values()),
        "matched": matched,
        "summaries": summaries,
        "filled": filled,
        "complete": complete,
        "http_statuses": sorted({row["status"] for row in log}),
        "endpoints": log[-20:],
    }
    write_json(REPORT_PATH, report)
    print(f"اتعبّت {filled} مباراة (كاملة {complete}) من {summaries} ملخص | HTTP {report['http_statuses']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
