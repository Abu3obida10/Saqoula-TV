#!/usr/bin/env python3
"""تقرير أرقام جودة البيانات في fixtures.json — بيتشغل آخر خطوة قبل الـcommit.

بيعد لكل مباراة: هل فيه تشكيل كامل (11+11)؟ حكم؟ ملعب؟ قناة؟ معلق؟ حضور؟
وبيكتب docs/data/stats_report.json — عشان الأرقام تبقى من الملف اللي التطبيق
بيقرأه فعلاً، مش من كاش سكربت معين.

قبل ما يحسب، بينادي scripts/sportmonks.py --merge-only عشان يرجّع حقول SportMonks
المحفوظة في الكاش بعد أي refresh (من غير أي طلب API).

التشكيل بيتقرا من أي شكل من التلاتة:
  - lineups.home/away كـ **مصفوفة لاعبين** (شكل ESPN وقارئ التطبيق)،
  - lineups.home/away كـ **كائن** فيه starters/bench (شكل docs/data/lineups.json)،
  - lineups_365.home/away كأعداد (الملخص اللي scripts/collect_lineups.py بيكتبه).
"""

from __future__ import annotations

import json
import pathlib
import subprocess
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, now_cairo, write_json  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
REPORT_PATH = DATA_DIR / "stats_report.json"


def load(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def starters(entry: dict, side: str) -> int:
    lineups = entry.get("lineups") if isinstance(entry.get("lineups"), dict) else {}
    players = lineups.get(side)
    if isinstance(players, list):
        return len(players)
    if isinstance(players, dict):
        named = players.get("starters")
        if isinstance(named, list):
            return len(named)
    summary = entry.get("lineups_365")
    if isinstance(summary, dict):
        value = summary.get(side)
        if isinstance(value, int) and not isinstance(value, bool):
            return value
    return 0


def main() -> int:
    # SportMonks: دمج آخر بيانات محفوظة في الكاش قبل حساب الأرقام (من غير طلبات API)
    try:
        subprocess.run(
            [sys.executable, str(pathlib.Path(__file__).resolve().parent / "sportmonks.py"), "--merge-only"],
            check=False,
            timeout=120,
        )
    except Exception as error:  # noqa: BLE001
        print(f"sportmonks merge-only فشل: {error}")

    payload = load(FIXTURES_PATH)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json مش موجود")
        return 1
    entries = [entry for entry in payload["matches"] if isinstance(entry, dict)]
    total = len(entries)
    now = now_cairo()

    def count(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))

    complete = [entry for entry in entries if starters(entry, "home") >= 11 and starters(entry, "away") >= 11]
    any_lineup = [entry for entry in entries if starters(entry, "home") or starters(entry, "away")]
    sources: dict[str, int] = {}
    for entry in complete:
        key = str(entry.get("lineup_source") or "unknown")
        sources[key] = sources.get(key, 0) + 1

    per_competition: dict[str, dict] = {}
    for entry in entries:
        name = entry.get("competition_ar") or entry.get("competition") or "؟"
        row = per_competition.setdefault(name, {"total": 0, "lineups_complete": 0, "referee": 0, "venue": 0, "channel": 0})
        row["total"] += 1
        if starters(entry, "home") >= 11 and starters(entry, "away") >= 11:
            row["lineups_complete"] += 1
        for field in ("referee", "venue", "channel"):
            if entry.get(field):
                row[field] += 1

    report = {
        "updated_at": now.isoformat(),
        "fixtures_total": total,
        "lineups_complete": len(complete),
        "lineups_complete_pct": round(len(complete) / max(total, 1) * 100, 1),
        "lineups_partial": len(any_lineup) - len(complete),
        "lineups_available_flag": sum(1 for entry in entries if entry.get("lineups_available") is True),
        "lineups_complete_by_source": sources,
        "lineups_365_games": sum(1 for entry in entries if isinstance(entry.get("lineups_365"), dict)),
        "lineups_starters_total": sum(starters(entry, side) for entry in entries for side in ("home", "away")),
        "referee": count("referee"),
        "referee_ar": count("referee_ar"),
        "venue": count("venue"),
        "venue_ar": count("venue_ar"),
        "attendance": sum(1 for entry in entries if entry.get("attendance") is not None),
        "channel": count("channel"),
        "channels_list": sum(1 for entry in entries if entry.get("channels")),
        "var_referees": count("var_referees"),
        "commentator": count("commentator") + count("commentator_ar"),
        "fotmob_id": count("fotmob_id"),
        "espn_id": count("espn_id"),
        "per_competition": dict(
            sorted(per_competition.items(), key=lambda item: -item[1]["total"])
        ),
    }
    write_json(REPORT_PATH, report)
    print(
        f"الأرقام: {total} مباراة • تشكيل كامل {len(complete)} • حكم {report['referee']} • "
        f"ملعب {report['venue']} (عربي {report['venue_ar']}) • قناة {report['channel']} • "
        f"حضور {report['attendance']} • VAR {report['var_referees']}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
