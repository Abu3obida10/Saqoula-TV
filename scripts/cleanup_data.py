#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""cleanup_data.py — تنظيف docs/data: تكرار + حقول ميتة + روابط ميتة.

1) توحيد المباريات المكررة بمفتاح (الفريقين + التاريخ) في fixtures.json،
   fixtures_upcoming.json، results_recent.json — نسخة واحدة مدموجة (أغنى صف +
   اللي ناقص منه من التانيين).
2) شيل الحقول التزيينية الفاضية في كل الصفوف (SAFE_STRIP بس — زي referee_ar
   أو venue_ar). حقول الأبلكيشن الأساسية (النتيجة، الأهداف، القنوات، الدقيقة…)
   عمرها ما تتشال حتى لو فاضية، عشان ما نكسرش قراءة التطبيق.
3) فحص روابط الشعارات/الصور المتداخلة برضه: 404/410 بس هي اللي تتشال
   (أخطاء الشبكة أو timeouts ما بتشالّش حاجة). نفس الحكاية لمسارات أصول محلية.
4) يكتب docs/data/cleanup_report.json بالأرقام.

مفيش لمس لـ app/ ولا لأي ملف بره docs/data.
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from sanitize_fixtures import sanitize_fixture_doc  # noqa: E402

CAIRO = timezone(timedelta(hours=2))
DATA = "docs/data"

# الحقول التزيينية اللي يجوز تشيلها لو فاضية في كل الصفوف
SAFE_STRIP = {
    "referee_ar", "referee", "venue_ar", "venue", "commentator_ar", "attendance",
    "channel_en", "channel_ar", "platform", "platform_ar", "lineup_source",
    "season_label", "season_note_ar", "competition_country_ar", "group_ar",
    "referee_source", "venue_source", "form", "logo_url", "crest", "thumb",
}
# عمرهم ما يتشالوا مهما كان
NEVER_STRIP = {
    "game_id", "id", "match_id", "competition_id", "kickoff", "date", "status",
    "home", "away", "home_ar", "away_ar", "count", "source", "updated_at",
    "competition", "competition_ar", "position", "team", "team_ar", "points",
    "played", "matches", "results", "rows", "home_score", "away_score", "goals",
    "channels", "minute", "satellites", "channel", "commentator", "season",
}
URL_FIELDS = {"logo_url", "crest", "crest_url", "image", "image_url", "photo",
              "thumb", "thumb_url", "poster", "media_url", "avatar", "flag"}
LOCAL_PREFIXES = ("docs/assets/", "assets/", "./assets/")


def now_iso():
    return datetime.now(CAIRO).replace(microsecond=0).isoformat()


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


def norm(s):
    s = str(s or "")
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ئ", "ي"), ("ة", "ه")):
        s = s.replace(a, b)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()


def row_key(row):
    home = row.get("home_ar") or row.get("home")
    away = row.get("away_ar") or row.get("away")
    day = (row.get("kickoff") or row.get("date") or "")[:10]
    if not (home and away and day):
        return None
    return "%s|%s|%s" % (norm(home), norm(away), day)


def is_empty(v):
    return v is None or v == "" or v == [] or v == {}


def richness(row):
    return sum(1 for v in row.values() if not is_empty(v))


def merge_rows(keep, other):
    added = 0
    for k, v in other.items():
        if k in ("channels", "satellites"):
            continue
        if is_empty(keep.get(k)) and not is_empty(v):
            keep[k] = v
            added += 1
    for listkey in ("channels", "satellites"):
        a = keep.get(listkey) or []
        b = other.get(listkey) or []
        if not isinstance(a, list) or not isinstance(b, list) or not b:
            continue
        seen = set()
        for it in a:
            seen.add(str(it.get("channel_id") or it.get("name") or it.get("sat"))
                     if isinstance(it, dict) else str(it))
        for it in b:
            sig = (str(it.get("channel_id") or it.get("name") or it.get("sat"))
                   if isinstance(it, dict) else str(it))
            if sig not in seen:
                a.append(it)
                seen.add(sig)
                added += 1
        keep[listkey] = a
    return added


def dedupe(rows, label, report):
    groups, order = {}, []
    for r in rows:
        if not isinstance(r, dict):
            continue
        k = row_key(r)
        if not k:
            continue
        if k not in groups:
            groups[k] = [r]
            order.append(k)
        else:
            groups[k].append(r)
    keepers, merged_dups, merged_fields = [], 0, 0
    for k in order:
        g = groups[k]
        if len(g) > 1:
            g = sorted(g, key=richness, reverse=True)
            for other in g[1:]:
                merged_fields += merge_rows(g[0], other)
            merged_dups += len(g) - 1
            report["duplicates"].append({"file": label, "key": k, "rows": len(g),
                                         "kept_game_id": g[0].get("game_id")})
        keepers.append(g[0])
    keyed = {id(r) for r in keepers}
    out = [r for r in rows if not isinstance(r, dict) or id(r) in keyed or not row_key(r)]
    report["duplicates_merged"] += merged_dups
    report["fields_merged"] += merged_fields
    return out


def strip_always_empty(rows, label, report):
    dicts = [r for r in rows if isinstance(r, dict)]
    if not dicts:
        return rows
    removed = []
    for k in set(SAFE_STRIP) - NEVER_STRIP:
        if all(k in r and is_empty(r[k]) for r in dicts):
            for r in dicts:
                r.pop(k, None)
            removed.append(k)
    if removed:
        report["fields_removed"].append({"file": label, "fields": sorted(removed)})
        report["fields_removed_count"] += len(removed)
    return rows


def url_ok(url, timeout=8):
    """True لو شغال، False لو 404/410، None لو مش متأكد."""
    try:
        req = urllib.request.Request(url, method="HEAD", headers={
            "User-Agent": "Mozilla/5.0 SaqoulaTV-data-check"})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return 200 <= r.status < 400
    except urllib.error.HTTPError as e:
        if e.code in (404, 410):
            return False
        if e.code in (405, 501):
            return _get_ok(url, timeout)
        return None
    except Exception:
        return None


def _get_ok(url, timeout=8):
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 SaqoulaTV-data-check"})
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return 200 <= r.status < 400
    except urllib.error.HTTPError as e:
        return False if e.code in (404, 410) else None
    except Exception:
        return None


def walk_rows(node, out, depth=0):
    """كل dict جوه الملف، حتى المتداخل (rows جوه البطولات مثلًا)."""
    if depth > 6:
        return
    if isinstance(node, list):
        for it in node:
            walk_rows(it, out, depth + 1)
    elif isinstance(node, dict):
        out.append(node)
        for v in node.values():
            if isinstance(v, (list, dict)):
                walk_rows(v, out, depth + 1)


def check_links(objs, report, root_dir, cap=300):
    urls = {}
    for rows in objs:
        for r in rows:
            for k, v in r.items():
                if not isinstance(v, str):
                    continue
                if k in URL_FIELDS and v.startswith("http"):
                    urls.setdefault(v, set()).add(k)
                elif k in URL_FIELDS and v.startswith(LOCAL_PREFIXES):
                    if not os.path.exists(os.path.join(root_dir, v)):
                        report["assets_missing"].append({"field": k, "path": v})
    todo = list(urls)[:cap]
    report["links_checked"] = len(todo)
    if not todo:
        return
    dead = []
    with ThreadPoolExecutor(max_workers=8) as ex:
        for url, ok in zip(todo, ex.map(url_ok, todo)):
            if ok is False:
                dead.append(url)
    report["links_dead"] = dead[:80]
    deadset = set(dead)
    for rows in objs:
        for r in rows:
            for k, v in list(r.items()):
                if not isinstance(v, str):
                    continue
                if v in deadset:
                    r.pop(k, None)
                    report["links_removed"] += 1
                elif k in URL_FIELDS and v.startswith(LOCAL_PREFIXES) \
                        and not os.path.exists(os.path.join(root_dir, v)):
                    r.pop(k, None)
                    report["assets_removed"] += 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-dir", default=DATA)
    ap.add_argument("--root", default=".")
    ap.add_argument("--no-links", action="store_true")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    d = args.data_dir
    report = {
        "updated_at": now_iso(),
        "rule": ("التنظيف بيشيل اللي ميت بس: صف مكرر، حقل تزييني فاضي في كل الصفوف "
                 "(SAFE_STRIP)، ورابط بيرجع 404/410. حقول التطبيق الأساسية ما بتتشالش. "
                 "مفيش حقل بيتملى بقيمة مخترعة."),
        "files": {}, "duplicates": [], "duplicates_merged": 0, "fields_merged": 0,
        "fields_removed": [], "fields_removed_count": 0,
        "links_checked": 0, "links_dead": [], "links_removed": 0,
        "assets_missing": [], "assets_removed": 0, "errors": [],
        "bad_names_cleaned": [],
    }
    loaded, all_rows = [], []
    for name in ("fixtures.json", "fixtures_upcoming.json", "results_recent.json",
                 "matches.json", "standings.json"):
        path = os.path.join(d, name)
        obj = read_json(path)
        if obj is None:
            continue
        if name == "fixtures.json":
            cleaned_names = sanitize_fixture_doc(obj)
            if cleaned_names:
                report["bad_names_cleaned"] = cleaned_names
        lists = [("", obj)] if isinstance(obj, list) else \
            [(k, obj[k]) for k in ("matches", "results", "rows") if isinstance(obj.get(k), list)]
        for k, rows in lists:
            label = name + (("#" + k) if k else "")
            before = len(rows)
            rows = dedupe(rows, label, report)
            rows = strip_always_empty(rows, label, report)
            if k == "":
                obj = rows
            else:
                obj[k] = rows
                if isinstance(obj.get("count"), int):
                    obj["count"] = len(rows)
            report["files"][label] = {"rows_before": before, "rows_after": len(rows)}
            loaded.append((obj, name, k))
            all_rows.append(rows)

    if not args.no_links:
        try:
            flat = []
            for rows in all_rows:
                walk_rows(rows, flat)
            check_links([flat], report, args.root)
        except Exception as e:  # noqa
            report["errors"].append("links: %s: %s" % (type(e).__name__, e))

    report["totals"] = {
        "rows_before": sum(v["rows_before"] for v in report["files"].values()),
        "rows_after": sum(v["rows_after"] for v in report["files"].values()),
        "duplicates_merged": report["duplicates_merged"],
        "fields_merged": report["fields_merged"],
        "fields_removed": report["fields_removed_count"],
        "links_checked": report["links_checked"],
        "links_removed": report["links_removed"],
        "assets_removed": report["assets_removed"],
    }
    if args.dry_run:
        print(json.dumps(report["totals"], ensure_ascii=False, indent=1))
        return 0
    for obj, name, k in loaded:
        write_json(os.path.join(d, name), obj)
    write_json(os.path.join(d, "cleanup_report.json"), report)
    print("cleanup: " + json.dumps(report["totals"], ensure_ascii=False))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa
        print("cleanup_data failed: %s: %s" % (type(e).__name__, e), file=sys.stderr)
        sys.exit(0)
