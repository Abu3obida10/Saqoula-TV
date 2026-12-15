#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مجموعات جدول الترتيب + شيل الصفوف البديلة ← docs/data/standings.json.

المشكلة: بطولات بتتلعّب مجموعات (أبطال أفريقيا 66 صف، الكونفدرالية 57، أبطال آسيا،
أمم أوروبا، كأس العالم، كأس الخليج...) كانت بتتكتب جدول واحد مسطّح ومراكزها
بتتكرر (1، 1، 1، 2...) من غير ما تعرف المجموعة، وكأس آسيا كان فيها صف اسمه
"Winner Lebanon-Yemen" — صف بديل عند المصدر مش فريق.

الحل: نفس جدول 365scores فيه `groups` (رقم واسم كل مجموعة) و`groupNum` على الصف،
فبنكتب `group` لكل صف و`groups` على البطولة، وبنشيل صفوف المصدر المخفية
(hideOnSearch + hideOnCatalog). الكاش docs/data/standings_groups.json كل 6 ساعات
عشان ما نسألش المصدر كل نص ساعة، والتقرير standings_groups_report.json.
"""

from __future__ import annotations

import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, competition_standings, now_cairo, parse_iso, write_json  # noqa: E402

STANDINGS_PATH = DATA_DIR / "standings.json"
CACHE_PATH = DATA_DIR / "standings_groups.json"
REPORT_PATH = DATA_DIR / "standings_groups_report.json"

CACHE_HOURS = 6


def load(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def fresh(record: object) -> bool:
    if not isinstance(record, dict):
        return False
    stamp = parse_iso(record.get("checked_at")) if isinstance(record.get("checked_at"), str) else None
    if stamp is None:
        return False
    age = (now_cairo() - stamp.astimezone(now_cairo().tzinfo)).total_seconds() / 3600
    return age < CACHE_HOURS


def main() -> int:
    tables = load(STANDINGS_PATH, None)
    if not isinstance(tables, list) or not tables:
        print("standings.json مش موجود — مفيش كتابة")
        return 1
    cache = load(CACHE_PATH, {})
    if not isinstance(cache, dict):
        cache = {}

    groups_added = 0
    rows_dropped = 0
    competitions_with_groups = 0
    fetched = 0
    failures: list[str] = []

    for table in tables:
        if not isinstance(table, dict):
            continue
        competition_id = table.get("competition_id")
        if not isinstance(competition_id, int):
            continue
        key = str(competition_id)
        record = cache.get(key)
        if not fresh(record):
            try:
                source = competition_standings(competition_id)
            except Exception as error:  # noqa: BLE001
                print(f"{competition_id}: standings فشل — {error}")
                failures.append(f"{competition_id}: {error}")
                source = None
            if source:
                names: dict[str, str] = {}
                for group in source.get("groups") or []:
                    if not isinstance(group, dict):
                        continue
                    number = group.get("num")
                    name = (group.get("name") or "").strip()
                    if isinstance(number, int) and name:
                        names[str(number)] = name
                per_competitor: dict[str, str] = {}
                hidden: list[int] = []
                for row in source.get("rows") or []:
                    if not isinstance(row, dict):
                        continue
                    competitor = row.get("competitor") or {}
                    competitor_id = competitor.get("id")
                    if not isinstance(competitor_id, int):
                        continue
                    group_num = row.get("groupNum")
                    if isinstance(group_num, int) and str(group_num) in names:
                        per_competitor[str(competitor_id)] = names[str(group_num)]
                    if competitor.get("hideOnSearch") and competitor.get("hideOnCatalog"):
                        hidden.append(competitor_id)
                record = {
                    "checked_at": now_cairo().isoformat(),
                    "groups": names,
                    "per_competitor": per_competitor,
                    "hidden": hidden,
                }
                cache[key] = record
                fetched += 1

        if not isinstance(record, dict):
            continue
        groups = record.get("groups") or {}
        per_competitor = record.get("per_competitor") or {}
        hidden = set(record.get("hidden") or [])

        table["groups"] = [groups[str(num)] for num in sorted(groups, key=lambda value: int(value))]
        if table["groups"]:
            competitions_with_groups += 1

        rows: list[dict] = []
        for row in table.get("rows") or []:
            if not isinstance(row, dict):
                continue
            competitor_id = row.get("competitor_id")
            if competitor_id in hidden:
                rows_dropped += 1
                continue
            group = per_competitor.get(str(competitor_id))
            if group:
                if row.get("group") != group:
                    row["group"] = group
                    groups_added += 1
            elif row.get("group") and not groups:
                row["group"] = None
            rows.append(row)

        rows.sort(
            key=lambda row: (
                row.get("group") or "",
                row.get("position") is None,
                row.get("position") or 0,
            )
        )
        table["rows"] = rows

    write_json(STANDINGS_PATH, tables)
    write_json(CACHE_PATH, cache)
    report = {
        "updated_at": now_cairo().isoformat(),
        "source": "365scores.com",
        "competitions": len(tables),
        "competitions_with_groups": competitions_with_groups,
        "rows_with_group": sum(
            1 for table in tables for row in table.get("rows") or [] if isinstance(row, dict) and row.get("group")
        ),
        "rows_dropped_placeholders": rows_dropped,
        "groups_added_this_run": groups_added,
        "fetched_this_run": fetched,
        "failures": failures,
        "note_ar": "الصفوف اللي المصدر مخفيها (زي Winner Lebanon-Yemen) بتتشال، والمجموعات بتتكتب باسمها من المصدر نفسه.",
    }
    write_json(REPORT_PATH, report)
    print(
        f"standings groups: {competitions_with_groups} بطولة بمجموعات | "
        f"صفوف بمجموعة {report['rows_with_group']} | اتشال {rows_dropped} صف بديل | طلبات {fetched}"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
