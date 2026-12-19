#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""fill_channels_from_cache.py — يكمّل القناة (من غير معلق) من كاش المعلقين.

الكاش docs/data/commentators_cache.json بيتكتب من enrich_commentators.py (مصادره:
worker match_channels + live-feed). هنا بنستخدم اللي فيه قناة بس ومفيش معلق،
عشان مباريات الأسبوع تبقى عارفين قناتها بدل ما تفضل فاضية — ومفيش اختراع:
لو الكاش مالوش قناة، الصف يفضل زي ما هو.

تحديث: fixtures.json و fixtures_upcoming.json · تقرير: docs/data/channels_fill_report.json
"""
import json
import os
import re
import sys
from datetime import datetime, timedelta, timezone

CAIRO = timezone(timedelta(hours=2))
DATA = "docs/data"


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
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", str(repair_mojibake(s) or ""))
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ئ", "ي"), ("ة", "ه")):
        s = s.replace(a, b)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()


def key_of(h, a, d):
    return "%s|%s|%s" % (norm(h), norm(a), d) if (h and a and d) else None


def read_json(p, default=None):
    try:
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default


def write_json(p, obj):
    tmp = p + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(tmp, p)


def main():
    d = DATA
    cache = (read_json(os.path.join(d, "commentators_cache.json")) or {}).get("entries") or {}
    if not cache:
        print("مفيش كاش معلقين — مفيش تغيير")
        return 0
    today = datetime.now(CAIRO).date()
    report = {"updated_at": datetime.now(CAIRO).replace(microsecond=0).isoformat(),
              "rule": "قناة من كاش مصدر حقيقي بس. مفيش قناة = الصف يفضل فاضي. مفيش تأليف.",
              "added": 0, "by_source": {}, "per_file": {}}

    for name in ("fixtures.json", "fixtures_upcoming.json"):
        path = os.path.join(d, name)
        obj = read_json(path) or {}
        rows = obj.get("matches") or []
        added = 0
        for row in rows:
            if not isinstance(row, dict):
                continue
            if (row.get("channel") or "").strip():
                continue
            date = (row.get("kickoff") or "")[:10]
            ent = None
            for k in (key_of(row.get("home_ar"), row.get("away_ar"), date),
                      key_of(row.get("home"), row.get("away"), date),
                      key_of(row.get("away_ar"), row.get("home_ar"), date),
                      key_of(row.get("away"), row.get("home"), date)):
                if k and k in cache:
                    ent = cache[k]
                    break
            if not ent or not ent.get("channel"):
                continue
            row["channel"] = ent["channel"]
            row["channel_source"] = ent["source"]
            added += 1
            report["by_source"][ent["source"]] = report["by_source"].get(ent["source"], 0) + 1
        if added:
            obj["matches"] = rows
            write_json(path, obj)
        report["per_file"][name] = {"added": added, "rows": len(rows)}
        report["added"] += added

    # تغطية الأسبوع (17–23) بالأرقام
    fx = (read_json(os.path.join(d, "fixtures.json")) or {}).get("matches") or []
    lo, hi = (today + timedelta(days=1)).isoformat(), (today + timedelta(days=7)).isoformat()
    win = [r for r in fx if lo <= (r.get("kickoff") or "")[:10] <= hi]
    report["week_channel_coverage"] = {
        "window": [lo, hi], "matches": len(win),
        "with_channel": sum(1 for r in win if (r.get("channel") or "").strip()),
    }
    write_json(os.path.join(d, "channels_fill_report.json"), report)
    print("channels fill: +%d" % report["added"])
    # حارس last5 بعد أي كتابة جديدة: شيل المستقبلي واللي من غير نتيجة، وارجّع اللي ضاع
    try:
        from last5_guard import run as _last5_run
        _last5_run(d)
    except Exception as e:  # noqa - الحارس مبيوقفش خط البيانات
        print("last5_guard failed: %s: %s" % (type(e).__name__, e))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa
        print("fill_channels failed: %s: %s" % (type(e).__name__, e), file=sys.stderr)
        sys.exit(0)
