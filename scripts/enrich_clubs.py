#!/usr/bin/env python3
"""كمّل شعارات أندية كل البطولات اللي ليها جدول ترتيب في docs/data/clubs.json.

المشكلة: scripts/enrich_arabic.py بيكتب الشعارات من docs/data/clubs.json نفسه
(الأندية اللي ظهرت في بيانات التلات أندية المتابَعة). أندية البطولات الموسّعة
مش كلها ظاهرة هناك، فتفضل من غير شعار.

الحل: الشعار بيتجاب من نفس CDN بتاع 365scores برقم النادي (competitor_id) اللي
بيجي من جدول الترتيب (/standings) وبيتكتب في docs/data/standings.json،
و**مش بيتحفظ غير بعد HTTP 200 + content-type صورة**.

الخطوة دي لازم تجري بعد scripts/enrich_arabic.py (لأنه بيعيد كتابة clubs.json)
وبعد scripts/collect_standings.py (عشان تلاقي competitor_id).

كمان بيكمّل logo_url الناقص في صفوف standings.json من نفس الخريطة اللي اتأكدت.
"""

from __future__ import annotations

import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_standings  # noqa: E402
from collect_matches import (  # noqa: E402
    DATA_DIR,
    competition_standings,
    now_cairo,
)
from enrich_arabic import competitor_logo_url, image_is_live  # noqa: E402
from team_names import competition_name_ar, team_name_ar  # noqa: E402

CLUBS_PATH = DATA_DIR / "clubs.json"
STANDINGS_PATH = DATA_DIR / "standings.json"

# البطولات اللي بنكمّل شعاراتها: نفس قائمة جداول الترتيب (مصدر واحد للحقيقة).
TARGET_COMPETITIONS = tuple(competition_id for competition_id, _, _ in collect_standings.COMPETITIONS)

# حد أقصى لعدد الشعارات اللي بتتحقق في التشغيل الواحد — الباقي بيكمّل في
# التشغيل اللي بعده (السكربت بيشتغل كل نص ساعة)، عشان الخطوة ما تطولش.
MAX_LOGO_CHECKS = 300


def load_json(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def save_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


def load_clubs() -> tuple[list[dict], bool]:
    """قائمة الأندية زي ما هي في الملف، ومعاها إن كان الملف ملفوف في {"clubs": []}."""
    raw = load_json(CLUBS_PATH)
    if isinstance(raw, dict):
        items = raw.get("clubs")
        return (items if isinstance(items, list) else []), True
    return (raw if isinstance(raw, list) else []), False


def ids_from_standings() -> dict[str, tuple[int, object]]:
    """أرقام الأندية من standings.json + بطولتها (اللي collect_standings.py بيكتبه)."""
    raw = load_json(STANDINGS_PATH)
    found: dict[str, tuple[int, object]] = {}
    for table in raw if isinstance(raw, list) else []:
        if not isinstance(table, dict) or table.get("competition_id") not in TARGET_COMPETITIONS:
            continue
        for row in table.get("rows") or []:
            if not isinstance(row, dict):
                continue
            name = (row.get("team") or "").strip()
            competitor_id = row.get("competitor_id")
            if name and isinstance(competitor_id, int) and not isinstance(competitor_id, bool):
                found.setdefault(name, (competitor_id, table.get("competition_id")))
    return found


def ids_from_api() -> dict[str, tuple[int, object]]:
    """خطة بديلة: نفس الـAPI اللي بيبني الجدول، لو الملف قديم ومفيهوش competitor_id."""
    found: dict[str, tuple[int, object]] = {}
    for competition_id in TARGET_COMPETITIONS:
        table = competition_standings(competition_id) or {}
        for row in table.get("rows") or []:
            competitor = row.get("competitor") or {}
            name = (competitor.get("name") or "").strip()
            competitor_id = competitor.get("id")
            if name and isinstance(competitor_id, int) and not isinstance(competitor_id, bool):
                found.setdefault(name, (competitor_id, competition_id))
    return found


def main() -> int:
    now = now_cairo()
    clubs, wrapped = load_clubs()
    if not clubs:
        print("clubs.json مش موجود أو فاضي — مفيش حاجة تتعمل")
        return 1

    ids = ids_from_standings()
    source = "standings.json"
    if not ids:
        ids = ids_from_api()
        source = "365scores standings API"
    print(f"أرقام {len(ids)} نادي من {source}")

    index: dict[str, dict] = {}
    for item in clubs:
        if isinstance(item, dict) and (item.get("name") or "").strip():
            index.setdefault(item["name"].strip().lower(), item)

    added = updated = verified = missing = skipped = 0
    for name, (competitor_id, competition_id) in sorted(ids.items()):
        entry = index.get(name.lower())
        if entry is not None and entry.get("logo_url"):
            continue
        if verified + missing >= MAX_LOGO_CHECKS:
            skipped += 1
            continue
        url = competitor_logo_url(competitor_id)
        if not url or not image_is_live(url):
            print(f"شعار مش متأكد منه: {name} ({competitor_id}) — سايبينه null")
            missing += 1
            continue
        verified += 1
        if entry is None:
            entry = {
                "name": name,
                "name_ar": team_name_ar(name),
                "logo_url": url,
                "competition": competition_name_ar(competition_id),
            }
            clubs.append(entry)
            index[name.lower()] = entry
            added += 1
        else:
            entry["logo_url"] = url
            updated += 1

    if added or updated:
        save_json(CLUBS_PATH, {"clubs": clubs} if wrapped else clubs)
    print(
        f"clubs.json: شعارات متأكدة {verified} | نادي جديد {added} | تحديث {updated} | "
        f"من غير شعار {missing} | مؤجل للتشغيل الجاي {skipped}"
    )

    # standings.json: نكمّل logo_url الناقص من نفس الخريطة المتأكدة
    logos = {
        (item.get("name") or "").strip(): item.get("logo_url")
        for item in clubs
        if isinstance(item, dict) and item.get("name") and item.get("logo_url")
    }
    raw = load_json(STANDINGS_PATH)
    filled = 0
    for table in raw if isinstance(raw, list) else []:
        if not isinstance(table, dict):
            continue
        for row in table.get("rows") or []:
            if isinstance(row, dict) and not row.get("logo_url"):
                logo = logos.get((row.get("team") or "").strip())
                if logo:
                    row["logo_url"] = logo
                    filled += 1
    if filled:
        save_json(STANDINGS_PATH, raw)
    print(f"standings.json: اتكمّل {filled} شعار ناقص")

    total = len(clubs)
    with_logo = sum(1 for item in clubs if isinstance(item, dict) and item.get("logo_url"))
    print(f"clubs.json: {with_logo}/{total} نادي بشعار (تحديث {now.strftime('%H:%M')})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
