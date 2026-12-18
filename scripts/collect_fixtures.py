#!/usr/bin/env python3
"""كل مباريات اليوم + الـ7 أيام الجاية من البطولات المهمة ← docs/data/fixtures.json.

بيشتغل مع scripts/collect_matches.py: بياخد منه نفس دوال 365scores (نفس الـAPI ونفس
نافذة الأيام ونفس تحويل الحالة والنتيجة) ونفس كاتب الملفات، وبيكمّل عليه الأسماء
العربية من scripts/team_names.py والقناة الناقلة من صفحة «مباريات اليوم» في يلا كورة.

البطولات: كل اللي في team_names.COMPETITIONS_BY_ID_AR — الدوريات الكبيرة في مصر
وإنجلترا وإسبانيا وإيطاليا وألمانيا وفرنسا والسعودية والأردن، والبطولات الأوروبية
والأفريقية والآسيوية والكؤوس وكأس العالم والوديات الدولية.

قواعد:
  - ممنوع اختراع أي بيانات: أي اسم مش في القاموس بيتكتب null، وأي قناة مش متأكد
    منها بتتكتب null.
  - الفلتر بالـid بس: الاسم الإنجليزي بيتكرر بين بلاد مختلفة (King's Cup في
    السعودية والبحرين، Super Cup في عشرين بلد)، فالاسم مايتقبلش كبديل.
  - الترتيب بالوقت، والحد الأقصى 400 مباراة.
  - لو المصدر فشل تمامًا مفيش كتابة، والملف القديم بيفضل زي ما هو.
"""

from __future__ import annotations

import datetime as dt
import pathlib
import sys

# المسار لازم يتظبط قبل الاستيراد عشان collect_matches وteam_names يلاقوا بعض
# سواء السكربت اتنفّذ من جذر الريبو (زي الـworkflow) أو من جوه scripts/.
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    DATA_DIR,
    SOURCE_SCORES,
    SOURCE_YALLA,
    competitor_of,
    map_status,
    now_cairo,
    parse_iso,
    score_value,
    scores_around,
    write_json,
    yallakora_matches,
)
from sanitize_fixtures import sanitize_fixture_doc  # noqa: E402
from preserve_fields import merge_by_game_id  # noqa: E402
from team_names import (  # noqa: E402
    COMPETITIONS_BY_ID_AR,
    competition_country_ar,
    competition_name_ar,
    team_name_ar,
)

OUT_PATH = DATA_DIR / "fixtures.json"

# البطولات اللي بتهم المستخدم — بالـid بس (من كتالوج 365scores).
COMPETITION_IDS = frozenset(COMPETITIONS_BY_ID_AR)

DAYS_AHEAD = 7
MAX_FIXTURES = 400


def competition_of(game: dict) -> str:
    return (game.get("competitionDisplayName") or "").strip()


def base_competition(game: dict) -> str:
    """اسم البطولة من غير المرحلة: «Copa del Rey - 3rd Round» → «Copa del Rey»."""
    return competition_of(game).split(" - ")[0].strip()


def is_wanted(game: dict) -> bool:
    """مطلوبة لو الـcompetitionId بتاعها في قائمتنا — مفيش مطابقة بالأسماء."""
    competition_id = game.get("competitionId")
    return isinstance(competition_id, int) and competition_id in COMPETITION_IDS


def channel_index(blocks: list[dict]) -> dict[tuple[str, str, str], dict]:
    """كروت يلا كورة مفهرسة بـ(الفريق الأول، الفريق التاني، الوقت) — من غير تخمين."""
    index: dict[tuple[str, str, str], dict] = {}
    for block in blocks:
        if "سلة" in (block.get("section") or ""):
            continue
        key = (block.get("home") or "", block.get("away") or "", block.get("time") or "")
        index.setdefault(key, block)
    return index


def channel_for(
    index: dict[tuple[str, str, str], dict],
    home_ar: str | None,
    away_ar: str | None,
    start: dt.datetime | None,
    tz,
    today: dt.date,
) -> str | None:
    """القناة الناقلة لمباريات النهاردة بس (صفحة يلا كورة بتخص اليوم)."""
    if start is None or not home_ar or not away_ar:
        return None
    local = start.astimezone(tz) if tz is not None else start
    if local.date() != today:
        return None
    block = index.get((home_ar, away_ar, local.strftime("%H:%M")))
    if block is None:
        return None
    channel = (block.get("channel") or "").strip()
    return channel or None


def fixture_entry(game: dict, index: dict, tz, today: dt.date) -> dict:
    home_en = (competitor_of(game, "home").get("name") or "").strip()
    away_en = (competitor_of(game, "away").get("name") or "").strip()
    start_raw = game.get("startTime")
    start = parse_iso(start_raw)
    home_ar = team_name_ar(home_en)
    away_ar = team_name_ar(away_en)
    competition = competition_of(game)
    return {
        "game_id": game.get("id"),
        "competition": competition or None,
        "competition_ar": competition_name_ar(game.get("competitionId"), competition),
        "country_ar": competition_country_ar(game.get("competitionId")),
        "home": home_en or None,
        "away": away_en or None,
        "home_ar": home_ar,
        "away_ar": away_ar,
        "kickoff": start_raw,
        "status": map_status(game),
        "home_score": score_value(game, "home"),
        "away_score": score_value(game, "away"),
        "channel": channel_for(index, home_ar, away_ar, start, tz, today),
    }


def sort_key(entry: dict) -> tuple[int, str]:
    start = parse_iso(entry.get("kickoff"))
    if start is None:
        return (1, "")
    return (0, start.isoformat())


def main() -> int:
    now = now_cairo()
    today = now.date()

    try:
        games = scores_around(today, DAYS_AHEAD)
    except Exception as error:  # noqa: BLE001
        print(f"365scores failed: {error}")
        print("مفيش كتابة — fixtures.json القديم بيفضل زي ما هو")
        return 1

    picked = [game for game in games if is_wanted(game)]
    print(f"fixtures: {len(picked)} games from the wanted competitions ({len(games)} in window)")
    per_competition: dict[tuple[object, str], int] = {}
    for game in picked:
        key = (game.get("competitionId"), base_competition(game))
        per_competition[key] = per_competition.get(key, 0) + 1
    for (competition_id, name), count in sorted(per_competition.items(), key=lambda item: -item[1]):
        print(f"  {competition_id} | {name} | {count}")

    blocks: list[dict] = []
    try:
        blocks = yallakora_matches()
    except Exception as error:  # noqa: BLE001 - القناة مش أساسية
        print(f"yallakora failed: {error} (channels stay null)")

    index = channel_index(blocks)
    entries = [fixture_entry(game, index, now.tzinfo, today) for game in picked]
    entries = [entry for entry in entries if entry["home"] and entry["away"]]
    entries.sort(key=sort_key)
    entries = entries[:MAX_FIXTURES]

    if not entries:
        print("مفيش مباريات في النافذة — مش هيتكتب ملف")
        return 1

    preserved = merge_by_game_id(entries, OUT_PATH)

    sources = [SOURCE_SCORES]
    if any(entry["channel"] for entry in entries):
        sources.append(SOURCE_YALLA)

    payload = {
        "updated_at": now.isoformat(),
        "window_days": DAYS_AHEAD,
        "source": " + ".join(sources),
        "count": len(entries),
        "competitions": list(COMPETITIONS_BY_ID_AR.values()),
        "matches": entries,
    }
    sanitize_fixture_doc(payload)
    write_json(OUT_PATH, payload)

    named = sum(1 for entry in entries if entry["home_ar"] and entry["away_ar"])
    channels = sum(1 for entry in entries if entry["channel"])
    print(
        f"fixtures: {len(entries)} matches out | arabic names {named}/{len(entries)} | "
        f"channels {channels}/{len(entries)} | preserved fields {preserved}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
