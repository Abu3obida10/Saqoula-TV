#!/usr/bin/env python3
"""جداول الترتيب الكاملة للبطولات المهمة ← docs/data/standings.json.

بيشتغل مع scripts/collect_matches.py: بياخد منه نفس دالة جدول الترتيب في 365scores
(نفس الـAPI ونفس الـparams) ونفس كاتب الملفات، وبيكمّل عليها الأسماء العربية من
scripts/team_names.py والشعارات من docs/data/clubs.json.

البطولات: الدوري المصري (552) والإسباني (11) والإنجليزي (7) ودوري أبطال أوروبا (572).

قواعد:
  - ممنوع اختراع أي بيانات: أي فريق مش في قاموس الأسماء بيتكتب team_ar = null،
    وأي شعار مش في clubs.json بيتكتب logo_url = null.
  - الفارق (goal_diff) والفورمة (form) بيتحسبوا من أرقام المصدر نفسه، مش مخترعين.
  - competitor_id بيتكتب زي ما المصدر رجّعه — عليه بيتجاب شعار النادي من CDN
    (scripts/enrich_clubs.py)، فممنوع يتشال أو يتغيّر اسمه.
  - أي بطولة ترجع فاضية أو تفشل مش بتتكتب، والباقي بيكمل.
  - لو كل البطولات فشلت مفيش كتابة، والملف القديم بيفضل زي ما هو.
"""

from __future__ import annotations

import json
import pathlib
import re
import sys

# المسار لازم يتظبط قبل الاستيراد عشان collect_matches وteam_names يلاقوا بعض
# سواء السكربت اتنفّذ من جذر الريبو (زي الـworkflow) أو من جوه scripts/.
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    DATA_DIR,
    SOURCE_SCORES,
    competition_standings,
    now_cairo,
    parse_iso,
    points_value,
    write_json,
)
from team_names import competition_name_ar, team_name_ar  # noqa: E402

OUT_PATH = DATA_DIR / "standings.json"
CLUBS_PATH = DATA_DIR / "clubs.json"

# الـids متأكدة من المصدر نفسه: كل جدول اتأكدنا إن displayName بتاعه
# هو البطولة المطلوبة (مش بالاسم، لأن «Premier League» بتتكرر).
COMPETITIONS = (
    (552, "الدوري المصري"),
    (11, "الدوري الإسباني"),
    (7, "الدوري الإنجليزي"),
    (572, "دوري أبطال أوروبا"),
)


# ---------------------------------------------------------------- helpers


def normalize(value: object) -> str:
    return re.sub(r"\s+", " ", str(value or "")).strip()


def int_value(value: object) -> int | None:
    """رقم صحيح من المصدر، أو None — من غير تخمين ولا تقريب."""
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, float):
        return int(value) if float(value).is_integer() else None
    if isinstance(value, str) and re.fullmatch(r"-?\d+", value.strip()):
        return int(value.strip())
    return None


def load_logos() -> dict[str, str]:
    """فهرس الشعارات من docs/data/clubs.json: الاسم الإنجليزي والعربي → رابط الشعار."""
    if not CLUBS_PATH.is_file():
        print("clubs.json مش موجود — الشعارات هتكون null")
        return {}
    try:
        raw = json.loads(CLUBS_PATH.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        print(f"clubs.json مش مقروء ({error}) — الشعارات هتكون null")
        return {}
    items = raw.get("clubs") if isinstance(raw, dict) else raw
    if not isinstance(items, list):
        print("clubs.json شكله غريب — الشعارات هتكون null")
        return {}

    logos: dict[str, str] = {}
    for item in items:
        if not isinstance(item, dict):
            continue
        url = normalize(item.get("logo_url"))
        if not url:
            continue
        for key in (item.get("name"), item.get("name_ar")):
            clean = normalize(key)
            if clean:
                logos.setdefault(clean.lower(), url)
    print(f"clubs.json: {len(logos)} مفتاح شعار")
    return logos


def form_string(row: dict) -> str | None:
    """آخر 5 نتائج (الأقدم → الأحدث) حروف W/D/L من نتائج المصدر نفسه."""
    competitor_id = (row.get("competitor") or {}).get("id")
    if competitor_id is None:
        return None
    games: list[tuple[object, int, int]] = []
    for game in row.get("detailedRecentForm") or []:
        if not isinstance(game, dict):
            continue
        start = parse_iso(game.get("startTime"))
        home = game.get("homeCompetitor") or {}
        away = game.get("awayCompetitor") or {}
        home_goals = int_value(home.get("score"))
        away_goals = int_value(away.get("score"))
        if start is None or home_goals is None or away_goals is None:
            continue
        if home.get("id") == competitor_id:
            ours, theirs = home_goals, away_goals
        elif away.get("id") == competitor_id:
            ours, theirs = away_goals, home_goals
        else:
            continue
        games.append((start, ours, theirs))
    if not games:
        return None
    games.sort(key=lambda game: game[0])
    letters = []
    for _, ours, theirs in games[-5:]:
        if ours > theirs:
            letters.append("W")
        elif ours < theirs:
            letters.append("L")
        else:
            letters.append("D")
    return "".join(letters)


def standing_entry(row: dict, logos: dict[str, str]) -> dict | None:
    """صف واحد بعقد التطبيق: المركز، الفريق بالعربي والإنجليزي، الأرقام، الشعار، الفورمة."""
    competitor = row.get("competitor") or {}
    team = normalize(competitor.get("name"))
    if not team:
        return None
    goals_for = int_value(row.get("for"))
    goals_against = int_value(row.get("against"))
    goal_diff = (
        goals_for - goals_against
        if goals_for is not None and goals_against is not None
        else None
    )
    return {
        "position": int_value(row.get("position")),
        "team": team,
        "team_ar": team_name_ar(team),
        # رقم النادي عند المصدر: عليه بيتجاب الشعار في scripts/enrich_clubs.py
        "competitor_id": int_value(competitor.get("id")),
        "played": int_value(row.get("gamePlayed")),
        "wins": int_value(row.get("gamesWon")),
        "draws": int_value(row.get("gamesEven")),
        "losses": int_value(row.get("gamesLost")),
        "goals_for": goals_for,
        "goals_against": goals_against,
        "goal_diff": goal_diff,
        "points": points_value(row.get("points")),
        "logo_url": logos.get(team.lower()),
        "form": form_string(row),
    }


def build_table(
    competition_id: int,
    name_ar: str,
    table: dict | None,
    logos: dict[str, str],
    now,
) -> dict | None:
    if not table:
        return None
    entries = [standing_entry(row, logos) for row in table.get("rows") or []]
    entries = [entry for entry in entries if entry]
    if not entries:
        return None
    entries.sort(key=lambda entry: (entry["position"] is None, entry["position"] or 0))

    display_name = normalize(table.get("displayName"))
    return {
        "competition_id": competition_id,
        "competition": display_name or None,
        "competition_ar": competition_name_ar(competition_id, display_name) or name_ar,
        "season": int_value(table.get("seasonNum")),
        "updated_at": now.isoformat(),
        "source": SOURCE_SCORES,
        "rows": entries,
    }


def main() -> int:
    now = now_cairo()
    logos = load_logos()

    tables: list[dict] = []
    failures = 0
    for competition_id, name_ar in COMPETITIONS:
        try:
            table = competition_standings(competition_id)
        except Exception as error:  # noqa: BLE001 - بطولة وقعت مش بتوقف الباقي
            print(f"{name_ar}: جدول الترتيب فشل — {error}")
            failures += 1
            continue
        built = build_table(competition_id, name_ar, table, logos, now)
        if built is None:
            print(f"{name_ar}: مفيش صفوف من المصدر — مش هتتكتب")
            failures += 1
            continue
        tables.append(built)
        named = sum(1 for entry in built["rows"] if entry["team_ar"])
        logos_found = sum(1 for entry in built["rows"] if entry["logo_url"])
        print(
            f"{name_ar} ({competition_id}): {len(built['rows'])} صف | "
            f"أسماء عربية {named}/{len(built['rows'])} | شعارات {logos_found}/{len(built['rows'])}"
        )

    if not tables:
        print("كل البطولات فشلت — standings.json القديم بيفضل زي ما هو")
        return 1

    write_json(OUT_PATH, tables)
    total = sum(len(table["rows"]) for table in tables)
    print(f"standings: {len(tables)} بطولة، {total} صف")
    return 0 if failures < len(COMPETITIONS) else 1


if __name__ == "__main__":
    sys.exit(main())
