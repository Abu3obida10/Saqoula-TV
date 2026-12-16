#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""enrich_standings.py — يوسّع docs/data/standings.json ببطولات الوركر اللي فيها جدول.

المصدر: madrid-live worker /v1/file/competition_standings.json
        (365scores web/standings، أسماء عربية حرفية + كريست + فورم)

بيضيف البطولات الناقصة بس؛ أي بطولة موجودة عندنا ما بتتلمسش (collect_standings
هو صاحبها). الصفوف بتتحول لنفس شكل standings.json، والمجموعات بتتحفظ في group_ar
بدل ما تتفرطح. مفيش صف بيتألف: أي رقم مش في المصدر بيفضل null.

بيكتب: docs/data/standings.json + docs/data/standings_enrich_report.json
        + كاش docs/data/worker_standings_cache.json
"""
import argparse
import json
import os
import re
import sys
import urllib.request
from datetime import datetime, timedelta, timezone

CAIRO = timezone(timedelta(hours=2))
WORKER = "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/competition_standings.json"
DATA = "docs/data"


def now_iso():
    return datetime.now(CAIRO).replace(microsecond=0).isoformat()


def repair_mojibake(s):
    if not isinstance(s, str) or not s:
        return s
    if not re.search(r"[ÃØÙ][\u0080-\u00BF\u2018-\u203A]", s):
        return s
    try:
        return s.encode("latin-1", "strict").decode("utf-8", "strict")
    except (UnicodeEncodeError, UnicodeDecodeError):
        return s


def norm(s):
    s = repair_mojibake(s or "")
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", str(s))
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ئ", "ي"), ("ة", "ه")):
        s = s.replace(a, b)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()


def read_json(path, default=None):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def write_json(path, obj):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, path)


def fetch_json(url, timeout=120):
    req = urllib.request.Request(url, headers={
        "User-Agent": "SaqoulaTV-data/1.0 (+github actions)", "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


def to_int(v):
    try:
        return int(str(v).strip())
    except Exception:
        return None


def row_from_worker(r, group_ar):
    gf, ga = to_int(r.get("goals_for")), to_int(r.get("goals_against"))
    form = r.get("form")
    if isinstance(form, list):
        form = "".join(str(x) for x in form) or None
    row = {
        "position": to_int(r.get("rank")),
        "team": repair_mojibake(r.get("name_ar")),
        "team_ar": repair_mojibake(r.get("name_ar")),
        "competitor_id": to_int(r.get("source_competitor_id")),
        "played": to_int(r.get("played")),
        "wins": to_int(r.get("won")),
        "draws": to_int(r.get("drawn")),
        "losses": to_int(r.get("lost")),
        "goals_for": gf,
        "goals_against": ga,
        "goal_diff": (gf - ga) if (gf is not None and ga is not None) else None,
        "points": to_int(r.get("points")),
        "logo_url": r.get("crest"),
        "form": form,
        "source": "worker:competition_standings (365scores)",
    }
    if group_ar:
        row["group_ar"] = repair_mojibake(group_ar)
    return row


def comp_from_worker(name, entry):
    tables = entry.get("tables") or []
    rows, groups, season = [], 0, None
    for t in tables:
        if not isinstance(t, dict):
            continue
        if t.get("season") and not season:
            season = t["season"]
        gname = t.get("name_ar") or (("مجموعة %s" % t.get("group_num")) if t.get("group_num") else None)
        if gname:
            groups += 1
        for r in t.get("rows") or []:
            if isinstance(r, dict):
                rows.append(row_from_worker(r, gname))
    if not rows:
        return None
    cid = to_int(entry.get("competition_id"))
    return {
        "competition_id": cid,
        "competition": repair_mojibake(entry.get("display_ar") or name),
        "competition_ar": repair_mojibake(entry.get("display_ar") or name),
        "competition_country_ar": None,
        "season": None,
        "season_note_ar": "الموسم الحالي" if season else "من الوركر (365scores)",
        "season_label": season,
        "is_current_season": True,
        "updated_at": now_iso(),
        "source": "worker:competition_standings (365scores)",
        "groups": groups or None,
        "rows": rows,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-dir", default=DATA)
    ap.add_argument("--worker-file", default="")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    d = args.data_dir
    path = os.path.join(d, "standings.json")
    ours = read_json(path)
    if not isinstance(ours, list):
        print("standings.json شكل غير متوقع — مفيش تغيير")
        return 0

    cache_path = os.path.join(d, "worker_standings_cache.json")
    w, note = None, []
    if args.worker_file:
        w = read_json(args.worker_file)
        note.append("worker: local file")
    else:
        try:
            w = fetch_json(WORKER)
            note.append("worker: fetched")
        except Exception as e:  # noqa
            w = (read_json(cache_path) or {}).get("payload")
            note.append("worker: fetch failed (%s), used cache" % type(e).__name__)
    if not isinstance(w, dict):
        w = (read_json(cache_path) or {}).get("payload")
    comps = (w or {}).get("competitions") or {}
    if not comps:
        print("مفيش بيانات ترتيب من الوركر — مفيش تغيير")
        return 0

    have = set()
    for c in ours:
        if not isinstance(c, dict):
            continue
        for v in (c.get("competition"), c.get("competition_ar"), c.get("competition_full_ar")):
            if v:
                have.add(norm(v))
        if c.get("competition_id") is not None:
            have.add("c365:%s" % c.get("competition_id"))

    added, skipped, rows_added = [], 0, 0
    for name, entry in comps.items():
        if not isinstance(entry, dict):
            continue
        if not (entry.get("table_in_source") and entry.get("row_count")):
            skipped += 1
            continue
        keys = {norm(name), norm(entry.get("display_ar")), norm(entry.get("source_name"))}
        for al in entry.get("aliases") or []:
            keys.add(norm(al))
        keys.add(norm(entry.get("his_list_name")))
        keys = {k for k in keys if k}
        cid = entry.get("competition_id")
        cid_key = "c365:%s" % cid if cid not in (None, "") else None
        if keys & have or (cid_key and cid_key in have):
            skipped += 1
            continue
        comp = comp_from_worker(name, entry)
        if not comp:
            skipped += 1
            continue
        ours.append(comp)
        added.append({"competition_ar": comp["competition_ar"],
                      "competition_id": comp["competition_id"],
                      "rows": len(comp["rows"]), "groups": comp["groups"]})
        rows_added += len(comp["rows"])
        have |= keys
        if cid_key:
            have.add(cid_key)

    report = {
        "updated_at": now_iso(),
        "source": WORKER,
        "note": note,
        "rule": ("زيادة بس: البطولات اللي عندنا ما بتتلمسش (collect_standings صاحبها)، "
                 "والمجموعات بتتحفظ في group_ar بدل ما تتفرطح. مفيش رقم بيتألف."),
        "worker_competitions": len(comps),
        "worker_with_table": sum(1 for e in comps.values()
                                 if isinstance(e, dict) and e.get("table_in_source") and e.get("row_count")),
        "already_present_or_no_table": skipped,
        "added": len(added),
        "rows_added": rows_added,
        "total_competitions": len(ours),
        "total_rows": sum(len(c.get("rows") or []) for c in ours if isinstance(c, dict)),
        "added_list": added[:80],
    }
    if args.dry_run:
        print(json.dumps({k: report[k] for k in
                          ("worker_with_table", "added", "rows_added",
                           "total_competitions", "total_rows")}, ensure_ascii=False, indent=1))
        return 0
    write_json(path, ours)
    write_json(os.path.join(d, "standings_enrich_report.json"), report)
    if isinstance(w, dict) and w.get("competitions"):
        write_json(cache_path, {"updated_at": now_iso(), "payload": w})
    print("standings: +%d competitions, +%d rows (total %d comps / %d rows)"
          % (report["added"], rows_added, report["total_competitions"], report["total_rows"]))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa
        print("enrich_standings failed: %s: %s" % (type(e).__name__, e), file=sys.stderr)
        sys.exit(0)
