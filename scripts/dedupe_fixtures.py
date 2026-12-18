#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تنظيف تكرارات ESPN من ملفات المباريات وتطبيق قواعد العرض.

- أي صف مصدره ESPN (game_id يبدأ بـ espn- أو source=espn) لو لقى صف تاني
  بنفس الفريقين ووقت الانطلاق (±20 دقيقة) — ندمج الحقول الناقصة في الصف
  الغني ونمسح صف ESPN. مفيش صف جديد بيتضاف.
- شيل attendance لو مش أكبر من 0.
- شيل أي معلق قيمته «غير مدرج» (تتحول null).
- أي صف ESPN باقي وفيه home_ar/away_ar فاضي → يتعبى من قاموس الأسماء العربية.
- يكتب dedupe_report.json ويحدّث fixtures_report.json و espn_api_report.json
  و cleanup_report.json بالأرقام الجديدة. بيرجع بكود 1 لو فضل أي تكرار.
"""
from __future__ import annotations

import datetime as dt
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from team_match import clubs_match  # noqa: E402
from team_names import team_name_ar  # noqa: E402

DATA = pathlib.Path("docs/data")
FILES = ("fixtures.json", "fixtures_upcoming.json", "results_recent.json")
WINDOW_MINUTES = 20
CAIRO = dt.timezone(dt.timedelta(hours=2))
SKIP_MERGE = {
    "game_id", "id", "channels", "satellites", "channel", "channel_ar", "channel_en",
    "platform", "platform_ar", "commentator", "commentator_ar", "commentator_ar_source",
    "commentators", "channel_source", "satellites_worker", "channels_updated_at",
    "source", "countdown_seconds", "field_sources", "field_proofs", "channels_365",
}


def now_iso() -> str:
    return dt.datetime.now(CAIRO).replace(microsecond=0).isoformat()


def load_json(path: pathlib.Path, default=None):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def write_json(path: pathlib.Path, doc) -> None:
    path.write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def parse_kickoff(value) -> dt.datetime | None:
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        moment = dt.datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
    except ValueError:
        return None
    if moment.tzinfo is None:
        moment = moment.replace(tzinfo=CAIRO)
    return moment


def is_espn(row: dict) -> bool:
    return str(row.get("game_id") or "").startswith("espn-") or row.get("source") == "espn"


def empty(value) -> bool:
    return value in (None, "", [], {})


def richness(row: dict) -> int:
    score = sum(1 for v in row.values() if not empty(v))
    for key in ("channels", "satellites"):
        value = row.get(key)
        if isinstance(value, list):
            score += 3 * len(value)
    return score


def same_fixture(a: dict, b: dict) -> bool:
    if not (clubs_match(a.get("home"), b.get("home")) and clubs_match(a.get("away"), b.get("away"))):
        return False
    ka, kb = parse_kickoff(a.get("kickoff")), parse_kickoff(b.get("kickoff"))
    if ka is None or kb is None:
        return False
    return abs((ka - kb).total_seconds()) <= WINDOW_MINUTES * 60


def find_duplicate_pairs(rows: list[dict]) -> list[dict]:
    pairs = []
    for i, a in enumerate(rows):
        ka = parse_kickoff(a.get("kickoff"))
        if ka is None:
            continue
        for b in rows[i + 1:]:
            kb = parse_kickoff(b.get("kickoff"))
            if kb is None or abs((ka - kb).total_seconds()) > WINDOW_MINUTES * 60:
                continue
            if clubs_match(a.get("home"), b.get("home")) and clubs_match(a.get("away"), b.get("away")):
                pairs.append({"a": a.get("game_id"), "b": b.get("game_id"),
                              "match": f"{a.get('home')} × {a.get('away')}"})
    return pairs


def clean_attendance(node) -> int:
    removed = 0
    if isinstance(node, dict):
        for key, value in list(node.items()):
            if key == "attendance":
                if not (isinstance(value, (int, float)) and not isinstance(value, bool) and value > 0):
                    node.pop(key, None)
                    removed += 1
            elif isinstance(value, (dict, list)):
                removed += clean_attendance(value)
    elif isinstance(node, list):
        for item in node:
            removed += clean_attendance(item)
    return removed


def _ghm_text(value) -> bool:
    return isinstance(value, str) and "غير مدرج" in value


def clean_commentators(node) -> int:
    fixed = 0
    if isinstance(node, dict):
        for key, value in list(node.items()):
            if "commentator" in str(key).lower():
                if isinstance(value, str):
                    if _ghm_text(value):
                        node[key] = None
                        fixed += 1
                elif isinstance(value, list):
                    kept = [item for item in value if not _ghm_text(item)]
                    if len(kept) != len(value):
                        fixed += len(value) - len(kept)
                        node[key] = kept if kept else None
                elif isinstance(value, dict):
                    fixed += clean_commentators(value)
            elif isinstance(value, (dict, list)):
                fixed += clean_commentators(value)
    elif isinstance(node, list):
        for item in node:
            fixed += clean_commentators(item)
    return fixed


def refresh_counts(doc: dict) -> None:
    matches = doc.get("matches") if isinstance(doc.get("matches"), list) else []
    counts: dict[str, int] = {}
    for row in matches:
        if isinstance(row, dict):
            label = row.get("competition_ar") or row.get("competition") or "غير معروف"
            counts[label] = counts.get(label, 0) + 1
    doc["count"] = len(matches)
    doc["competitions"] = sorted(counts, key=lambda k: -counts[k])
    doc["by_competition"] = [{"competition_ar": k, "count": v} for k, v in sorted(counts.items(), key=lambda kv: -kv[1])]


def process(name: str, report: dict) -> None:
    path = DATA / name
    doc = load_json(path, None)
    if not isinstance(doc, dict) or not isinstance(doc.get("matches"), list):
        report["files"][name] = {"missing": True}
        return
    rows = [r for r in doc["matches"] if isinstance(r, dict)]
    before = len(rows)
    size_before = path.stat().st_size
    espn_rows = [r for r in rows if is_espn(r)]
    other_rows = [r for r in rows if not is_espn(r)]
    removed_ids = set()
    removed = []
    merged_fields_total = 0
    for espn_row in espn_rows:
        hits = [r for r in other_rows if id(r) not in removed_ids and same_fixture(espn_row, r)]
        if not hits:
            continue
        keeper = max(hits, key=richness)
        merged_fields = []
        for key, value in espn_row.items():
            if key in SKIP_MERGE or empty(value):
                continue
            if key == "attendance" and not (isinstance(value, int) and value > 0):
                continue
            if empty(keeper.get(key)):
                keeper[key] = value
                merged_fields.append(key)
        removed_ids.add(id(espn_row))
        merged_fields_total += len(merged_fields)
        removed.append({
            "espn_game_id": espn_row.get("game_id"),
            "home": espn_row.get("home"), "away": espn_row.get("away"),
            "kickoff": espn_row.get("kickoff"),
            "merged_into": keeper.get("game_id"),
            "twin_home": keeper.get("home"), "twin_away": keeper.get("away"),
            "merged_fields": merged_fields,
        })
    kept_rows = [r for r in rows if id(r) not in removed_ids]
    ar_filled = []
    for row in kept_rows:
        if not is_espn(row):
            continue
        for side in ("home", "away"):
            if empty(row.get(f"{side}_ar")):
                ar = team_name_ar(row.get(side))
                if ar:
                    row[f"{side}_ar"] = ar
                    ar_filled.append({"game_id": row.get("game_id"), "side": side,
                                      "name": row.get(side), "ar": ar})
    att_removed = 0
    ghm_fixed = 0
    for row in kept_rows:
        att_removed += clean_attendance(row)
        ghm_fixed += clean_commentators(row)
    doc["matches"] = kept_rows
    if "by_competition" in doc:
        refresh_counts(doc)
    else:
        doc["count"] = len(kept_rows)
    doc["updated_at"] = now_iso()
    duplicates_left = find_duplicate_pairs(kept_rows)
    write_json(path, doc)
    size_after = path.stat().st_size
    if len(kept_rows) != before - len(removed):
        raise SystemExit(f"row count mismatch in {name}")
    if size_before > 0 and size_after < size_before * 0.5:
        raise SystemExit(f"file shrank suspiciously in {name}: {size_before} -> {size_after}")
    no_ar_espn = sum(1 for r in kept_rows if is_espn(r) and (empty(r.get("home_ar")) or empty(r.get("away_ar"))))
    no_ar_all = sum(1 for r in kept_rows if empty(r.get("home_ar")) or empty(r.get("away_ar")))
    no_ch_espn = sum(1 for r in kept_rows if is_espn(r) and not (r.get("channels") or r.get("channel") or r.get("channel_ar")))
    no_ch_all = sum(1 for r in kept_rows if not (r.get("channels") or r.get("channel") or r.get("channel_ar")))
    report["files"][name] = {
        "rows_before": before, "rows_after": len(kept_rows),
        "espn_rows_before": len(espn_rows), "espn_rows_after": sum(1 for r in kept_rows if is_espn(r)),
        "removed_duplicates": len(removed), "merged_fields_total": merged_fields_total,
        "duplicates_remaining": len(duplicates_left), "duplicate_pairs_remaining": duplicates_left[:20],
        "ar_filled": ar_filled,
        "rows_without_ar_espn": no_ar_espn, "rows_without_ar_total": no_ar_all,
        "rows_without_channels_espn": no_ch_espn, "rows_without_channels_total": no_ch_all,
        "attendance_removed": att_removed, "commentator_ghm_nulled": ghm_fixed,
        "size_before": size_before, "size_after": size_after,
        "pairs": removed,
    }


def main() -> int:
    report = {
        "updated_at": now_iso(),
        "rule": "دمج ESPN مع التوأم بالفريقين + وقت الانطلاق ±20 دقيقة (أسماء مرنة/aliases)، "
                "الصف الغني يفضل وصف ESPN المكرر يتمسح بعد نقل الحقول الناقصة (espn_id/شعارات).",
        "files": {},
    }
    for name in FILES:
        process(name, report)

    gd_path = DATA / "game_details.json"
    gd = load_json(gd_path, None)
    gd_att = gd_ghm = 0
    if isinstance(gd, dict) and isinstance(gd.get("games"), dict):
        gd_att = clean_attendance(gd["games"])
        gd_ghm = clean_commentators(gd["games"])
        if gd_att or gd_ghm:
            gd["updated_at"] = now_iso()
            write_json(gd_path, gd)

    files = report["files"]
    totals = {
        "rows_before": sum(v.get("rows_before", 0) for v in files.values()),
        "rows_after": sum(v.get("rows_after", 0) for v in files.values()),
        "removed_duplicates": sum(v.get("removed_duplicates", 0) for v in files.values()),
        "duplicates_remaining": sum(v.get("duplicates_remaining", 0) for v in files.values()),
        "ar_filled": sum(len(v.get("ar_filled", [])) for v in files.values()),
        "rows_without_ar_espn": sum(v.get("rows_without_ar_espn", 0) for v in files.values()),
        "rows_without_ar_total": sum(v.get("rows_without_ar_total", 0) for v in files.values()),
        "rows_without_channels_espn": sum(v.get("rows_without_channels_espn", 0) for v in files.values()),
        "rows_without_channels_total": sum(v.get("rows_without_channels_total", 0) for v in files.values()),
        "attendance_zero_removed": sum(v.get("attendance_removed", 0) for v in files.values()) + gd_att,
        "commentator_ghm_nulled": sum(v.get("commentator_ghm_nulled", 0) for v in files.values()) + gd_ghm,
        "game_details_attendance_removed": gd_att,
    }
    report["totals"] = totals
    now = report["updated_at"]

    fr_path = DATA / "fixtures_report.json"
    fr = load_json(fr_path, None)
    if isinstance(fr, dict):
        fx = files.get("fixtures.json", {})
        for entry in fr.get("files") or []:
            if isinstance(entry, dict) and entry.get("file") == "fixtures.json" and "rows_after" in fx:
                entry["entries"] = fx["rows_after"]
                entry["aware_iso"] = fx["rows_after"]
        if isinstance(fr.get("totals"), dict):
            fr["totals"]["entries"] = sum(e.get("entries", 0) for e in fr.get("files") or [] if isinstance(e, dict))
            fr["totals"]["aware_iso"] = sum(e.get("aware_iso", 0) for e in fr.get("files") or [] if isinstance(e, dict))
        fr["updated_at"] = now
        write_json(fr_path, fr)

    er_path = DATA / "espn_api_report.json"
    er = load_json(er_path, None)
    if isinstance(er, dict):
        if isinstance(er.get("fixtures"), dict) and "fixtures.json" in files:
            er["fixtures"]["total"] = files["fixtures.json"]["rows_after"]
        if isinstance(er.get("upcoming"), dict) and "fixtures_upcoming.json" in files:
            er["upcoming"]["total"] = files["fixtures_upcoming.json"]["rows_after"]
        if isinstance(er.get("results"), dict) and "results_recent.json" in files:
            er["results"]["total"] = files["results_recent.json"]["rows_after"]
        er["dedupe"] = {
            "updated_at": now,
            "removed_espn_duplicates": totals["removed_duplicates"],
            "duplicates_remaining": totals["duplicates_remaining"],
            "ar_filled": totals["ar_filled"],
            "attendance_zero_removed": totals["attendance_zero_removed"],
            "commentator_ghm_nulled": totals["commentator_ghm_nulled"],
        }
        write_json(er_path, er)

    cr_path = DATA / "cleanup_report.json"
    cr = load_json(cr_path, None)
    if isinstance(cr, dict):
        cr["espn_dedupe"] = {"updated_at": now, **totals}
        write_json(cr_path, cr)

    write_json(DATA / "dedupe_report.json", report)
    print("dedupe: " + json.dumps(totals, ensure_ascii=False))
    for name in FILES:
        f = files.get(name, {})
        print(f"  {name}: {f.get('rows_before')} -> {f.get('rows_after')} (removed {f.get('removed_duplicates')}, left {f.get('duplicates_remaining')}, ar_filled {len(f.get('ar_filled', []))}, no_channels_total {f.get('rows_without_channels_total')})")
    return 1 if totals["duplicates_remaining"] > 0 else 0


if __name__ == "__main__":
    sys.exit(main())
