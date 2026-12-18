#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تعبئة معلقي مباريات 19–25 ديسمبر 2026 من مصادر علنية (تغريدات إخبارية موثّقة).

كل معلق مكتوب بمصدره (commentator_source + commentator_sources + field_sources.commentator).
القاعدة: يكمّل الفاضي فقط ولا يكتب فوق معلق موجود، والكتابة idempotent (إعادة التشغيل آمنة).
المصادر التي اتفحصت ولسه مفيش معلق معلن فيها وقت التشغيل (14:53–15:10 القاهرة 18 ديسمبر):
  elgoal.net (صفحة معلقي الغد: «لم يُعلن بعد» للسبت والأحد)، kooora.com (مقال الزمالك × يانج أفريكانز
  «لم تختر بي إن سبورت معلقًا بعد»)، ysscores.com (صفحات المباريات: المعلق «غير مدرج/Unknown»)،
  livefootballtv.info (قنوات فقط بدون معلقين)، worker match_center.json (صفر معلقين لـ19–25).
"""
import json, os, re

NOW = "2026-12-18T15:10:00+02:00"

MAP = {
 4741949: ("عصام الشوالي", "x:@mi2040mim (post 2133906320545685590)", ["x:@mi2040mim", "x:@1SlM2"]),
 4741944: ("حسن العيدروس", "x:@mi2040mim (post 2133906320545685590)", ["x:@mi2040mim", "x:@1SlM2"]),
 4741945: ("حفيظ دراجي", "x:@mi2040mim (post 2133906320545685590)", ["x:@mi2040mim", "x:@1SlM2"]),
 4750747: ("علي سعيد الكعبي", "x:@mi2040mim (post 2133906836818370597)", ["x:@mi2040mim", "x:@ballNewsHD"]),
 4755306: ("محمد الخامسي", "x:@Tv74194108 (post 2133649579446841681)", ["x:@Tv74194108"]),
 4876356: ("فهد العتيبي", "x:@mnbrQadsiah (post 2133640792430232049)", ["x:@mnbrQadsiah", "x:@mr_revok", "x:@Studio_Rosha7", "x:@MnbrAlahlisa", "x:mcwh71"]),
 4741950: ("علي سعيد الكعبي", "x:@TrendEPL (post 2133908457132609683)", ["x:@TrendEPL", "x:@ballNewsHD", "x:@mi2040mim", "x:@1SlM2"]),
 4750749: ("نوفل باشي", "x:@mi2040mim (post 2133906836818370597)", ["x:@mi2040mim", "x:@ballNewsHD"]),
 4750748: ("حسن العيدروس", "x:@mi2040mim (post 2133906836818370597)", ["x:@mi2040mim", "x:@ballNewsHD"]),
 4876357: ("مشاري القرني", "x:@mr_revok (post 2133895967690592756)", ["x:@mr_revok", "x:@foryou12316", "x:@Studio_Rosha7"]),
 4755305: ("أحمد النفيسة", "x:@Tv74194108 (post 2133650350867673105)", ["x:@Tv74194108"]),
 4741947: ("حفيظ دراجي", "x:@mi2040mim (post 2133907119531508092)", ["x:@mi2040mim"]),
}

def norm(s):
    s = str(s or "")
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    for a, b in (("أ","ا"),("إ","ا"),("آ","ا"),("ٱ","ا"),("ى","ي"),("ئ","ي"),("ؤ","و"),("ة","ه")):
        s = s.replace(a, b)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()

def has_comm(r):
    if (r.get("commentator") or r.get("commentator_ar") or "").strip():
        return True
    for c in r.get("channels") or []:
        if isinstance(c, dict) and (c.get("commentator") or "").strip():
            return True
    return False

def coverage(rows):
    out = {}
    for d in ("2026-12-19","2026-12-20","2026-12-21","2026-12-22","2026-12-23","2026-12-24","2026-12-25"):
        day = [r for r in rows if isinstance(r, dict) and (r.get("kickoff") or "")[:10] == d]
        out[d] = {"matches": len(day), "with": sum(1 for r in day if has_comm(r))}
    win = [r for r in rows if isinstance(r, dict) and "2026-12-19" <= (r.get("kickoff") or "")[:10] <= "2026-12-25"]
    out["total_19_25"] = {"matches": len(win), "with": sum(1 for r in win if has_comm(r))}
    return out

def apply(rows, stats):
    for r in rows:
        if not isinstance(r, dict):
            continue
        gid = r.get("game_id")
        if gid not in MAP:
            continue
        name, primary, sources = MAP[gid]
        if (r.get("commentator") or r.get("commentator_ar") or "").strip():
            stats["already"] += 1
            continue
        r["commentator"] = name
        r["commentator_ar"] = name
        r["commentator_source"] = primary
        r["commentator_ar_source"] = primary
        r["commentator_sources"] = sources
        r["commentator_updated_at"] = NOW
        fs = r.get("field_sources") if isinstance(r.get("field_sources"), dict) else {}
        fs["commentator"] = primary
        r["field_sources"] = fs
        chan_name = norm(r.get("channel_ar") or r.get("channel") or "")
        done = False
        for c in r.get("channels") or []:
            if not isinstance(c, dict):
                continue
            names = [norm(c.get("name")), norm(c.get("name_ar")), norm(c.get("name_en"))]
            if chan_name and chan_name in names:
                if not (c.get("commentator") or "").strip():
                    c["commentator"] = name
                    c["commentator_source"] = primary
                done = True
        if not done and isinstance(r.get("channels"), list) and r["channels"]:
            c0 = r["channels"][0]
            if isinstance(c0, dict) and not (c0.get("commentator") or "").strip():
                c0["commentator"] = name
                c0["commentator_source"] = primary
        stats["added"] += 1
        stats["matches"].append({
            "game_id": gid, "match": "%s × %s" % (r.get("home_ar"), r.get("away_ar")),
            "kickoff": r.get("kickoff"), "commentator": name, "source": primary})

def read(p, default):
    try:
        with open(p, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return default

def write(p, obj):
    with open(p + ".tmp", "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, indent=1)
    os.replace(p + ".tmp", p)

def main():
    d = "docs/data"
    fx = read(os.path.join(d, "fixtures.json"), {})
    up = read(os.path.join(d, "fixtures_upcoming.json"), {})
    frows = fx.get("matches") or []
    urows = up.get("matches") or []
    before = coverage(frows)
    st = {"added": 0, "already": 0, "matches": []}
    apply(frows, st)
    apply(urows, st)
    after = coverage(frows)

    cache_path = os.path.join(d, "commentators_cache.json")
    cache_doc = read(cache_path, {})
    entries = cache_doc.get("entries") if isinstance(cache_doc.get("entries"), dict) else {}
    added_cache = 0
    for rows in (frows, urows):
        for r in rows:
            if not isinstance(r, dict) or r.get("game_id") not in MAP:
                continue
            key = "%s|%s|%s" % (norm(r.get("home_ar")), norm(r.get("away_ar")), (r.get("kickoff") or "")[:10])
            cur = entries.get(key) or {}
            if cur.get("commentator"):
                continue
            name, primary, sources = MAP[r["game_id"]]
            entries[key] = {
                "home_ar": r.get("home_ar"), "away_ar": r.get("away_ar"),
                "date": (r.get("kickoff") or "")[:10], "channel": r.get("channel_ar") or r.get("channel"),
                "channel_id": None, "commentator": name, "source": primary,
                "sources": sources, "feed": "x", "seen_at": NOW,
            }
            added_cache += 1
    if added_cache:
        cache_doc["updated_at"] = NOW
        cache_doc["entries_count"] = len(entries)
        cache_doc["entries"] = entries
        write(cache_path, cache_doc)

    report_path = os.path.join(d, "commentators_report.json")
    rep = read(report_path, {})
    rep["updated_at"] = NOW
    rep["x_sources_pass"] = {
        "rule": "معلقين 19–25 ديسمبر من تغريدات إخبارية علنية موثّقة (حساب + رقم البوست)، والكتابة للفاضي فقط.",
        "sources_checked": {
            "x_search": "mi2040mim · TrendEPL · ballNewsHD · Tv74194108 · mnbrQadsiah · mr_revok · Studio_Rosha7 · MnbrAlahlisa · mcwh71 · 1SlM2 · foryou12316",
            "elgoal.net": "معلقين مباريات الغد: «لم يُعلن بعد» لكل مباريات 19 و20 وقت الفحص (14:20 القاهرة)",
            "kooora.com": "مقال الزمالك × يانج أفريكانز: «لم تختر بي إن سبورت معلقًا بعد»",
            "ysscores.com": "صفحات المباريات: المعلق «غير مدرج/Unknown» لمباريات 19–20",
            "livefootballtv.info": "قنوات فقط، بدون معلقين",
            "worker:match_center.json": "صفر معلقين لمباريات 19–25 (المصادر match_channels كذلك)",
        },
        "before": before, "after": after,
        "added_rows_total": st["added"],
        "added_cache": added_cache,
        "matches": st["matches"][:24],
    }
    write(report_path, rep)

    write(os.path.join(d, "fixtures.json"), fx)
    write(os.path.join(d, "fixtures_upcoming.json"), up)
    summary = {
        "added_rows_total": st["added"], "already": st["already"],
        "before": before, "after": after, "added_cache": added_cache,
    }
    print(json.dumps(summary, ensure_ascii=False, indent=1))
    sfile = os.environ.get("GITHUB_STEP_SUMMARY")
    if sfile:
        with open(sfile, "a", encoding="utf-8") as f:
            f.write("### Commentators 19–25 Dec\n\n```json\n" + json.dumps(summary, ensure_ascii=False, indent=1) + "\n```\n")

if __name__ == "__main__":
    main()
