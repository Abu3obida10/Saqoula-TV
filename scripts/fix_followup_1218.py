#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تنظيف متبقي: قوائم المعلقين اللي فيها «غير مدرج» + أسماء ماينز/كولن العربية."""
import datetime as dt
import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from team_names import team_name_ar  # noqa: E402

D = pathlib.Path("docs/data")
CAIRO = dt.timezone(dt.timedelta(hours=2))
CAIRO = dt.timezone(dt.timedelta(hours=2))
now = dt.datetime.now(CAIRO).replace(microsecond=0).isoformat()


def load(name):
    p = D / name
    try:
        return json.loads(p.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def write(name, doc):
    (D / name).write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def clean_ghm(node) -> int:
    fixed = 0
    if isinstance(node, dict):
        for key, value in list(node.items()):
            if "commentator" in str(key).lower():
                if isinstance(value, str) and "غير مدرج" in value:
                    node[key] = None
                    fixed += 1
                elif isinstance(value, list):
                    kept = [x for x in value if not (isinstance(x, str) and "غير مدرج" in x)]
                    if len(kept) != len(value):
                        fixed += len(value) - len(kept)
                        node[key] = kept if kept else None
            elif isinstance(value, (dict, list)):
                fixed += clean_ghm(value)
    elif isinstance(node, list):
        for item in node:
            fixed += clean_ghm(item)
    return fixed


files = ("fixtures.json", "fixtures_upcoming.json", "results_recent.json")
summary = {}
for name in files:
    doc = load(name)
    if not isinstance(doc, dict):
        continue
    rows = doc.get("matches") if isinstance(doc.get("matches"), list) else []
    ghm = 0
    ar_filled = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        ghm += clean_ghm(row)
        if row.get("espn_id") or row.get("source") == "espn":
            for side in ("home", "away"):
                if not row.get(f"{side}_ar"):
                    ar = team_name_ar(row.get(side))
                    if ar:
                        row[f"{side}_ar"] = ar
                        ar_filled.append({"game_id": row.get("game_id"), "side": side, "name": row.get(side), "ar": ar})
    if ghm or ar_filled:
        doc["updated_at"] = now
        write(name, doc)
    summary[name] = {
        "ghm": ghm,
        "ar_filled": ar_filled,
        "rows": len(rows),
        "rows_without_ar_espn": sum(1 for r in rows if isinstance(r, dict) and (r.get("espn_id") or r.get("source") == "espn") and (not r.get("home_ar") or not r.get("away_ar"))),
        "rows_without_ar_total": sum(1 for r in rows if isinstance(r, dict) and (not r.get("home_ar") or not r.get("away_ar"))),
        "rows_without_channels_espn": sum(1 for r in rows if isinstance(r, dict) and (r.get("espn_id") or r.get("source") == "espn") and not (r.get("channels") or r.get("channel") or r.get("channel_ar"))),
        "rows_without_channels_total": sum(1 for r in rows if isinstance(r, dict) and not (r.get("channels") or r.get("channel") or r.get("channel_ar"))),
    }

# game_details commentators too
gd = load("game_details.json")
if isinstance(gd, dict) and isinstance(gd.get("games"), dict):
    gd_fixed = clean_ghm(gd["games"])
    if gd_fixed:
        gd["updated_at"] = now
        write("game_details.json", gd)
else:
    gd_fixed = 0

rep = load("dedupe_report.json")
if isinstance(rep, dict):
    totals = rep.setdefault("totals", {})
    for name, info in summary.items():
        f = rep.get("files", {}).get(name)
        if isinstance(f, dict):
            if info["ar_filled"]:
                f.setdefault("ar_filled", []).extend(info["ar_filled"])
            f["commentator_ghm_nulled"] = f.get("commentator_ghm_nulled", 0) + info["ghm"]
            f["rows_without_ar_espn"] = info["rows_without_ar_espn"]
            f["rows_without_ar_total"] = info["rows_without_ar_total"]
            f["rows_without_channels_espn"] = info["rows_without_channels_espn"]
            f["rows_without_channels_total"] = info["rows_without_channels_total"]
            f["rows_after"] = info["rows"]
    totals["ar_filled"] = totals.get("ar_filled", 0) + sum(len(v["ar_filled"]) for v in summary.values())
    totals["commentator_ghm_nulled"] = totals.get("commentator_ghm_nulled", 0) + sum(v["ghm"] for v in summary.values()) + gd_fixed
    totals["rows_without_ar_espn"] = sum(v["rows_without_ar_espn"] for v in summary.values())
    totals["rows_without_ar_total"] = sum(v["rows_without_ar_total"] for v in summary.values())
    totals["rows_without_channels_espn"] = sum(v["rows_without_channels_espn"] for v in summary.values())
    totals["rows_without_channels_total"] = sum(v["rows_without_channels_total"] for v in summary.values())
    rep["updated_at"] = now
    write("dedupe_report.json", rep)

    er = load("espn_api_report.json")
    if isinstance(er, dict) and isinstance(er.get("dedupe"), dict):
        er["dedupe"]["updated_at"] = now
        er["dedupe"]["ar_filled"] = totals["ar_filled"]
        er["dedupe"]["commentator_ghm_nulled"] = totals["commentator_ghm_nulled"]
        write("espn_api_report.json", er)
    cr = load("cleanup_report.json")
    if isinstance(cr, dict) and isinstance(cr.get("espn_dedupe"), dict):
        cr["espn_dedupe"].update({"updated_at": now, **totals})
        write("cleanup_report.json", cr)

print("followup:", json.dumps(summary, ensure_ascii=False))
