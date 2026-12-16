#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""enrich_commentators.py — يدمج المعلق/القناة في fixtures من مصادر حقيقية بس.

المصادر (بالترتيب):
  1) madrid-live worker: /v1/file/match_channels.json
     (pairs: channel + commentator + وسوم مصدر، ومنها قنوات تيليجرام)
  2) docs/data/commentators.json — كاش live-feed.net/tv-guide اللي collect_livefeed بيكتبه

قاعدة صارمة: أي معلق مش موجود في مصدر = يفضل فاضي. مفيش تخمين ولا تأليف،
ومفيش كتابة فوق معلق موجود بقيمة مخالفة (بتتسجل conflict وتتساب زي ما هي).

بيعدّل: docs/data/fixtures.json · docs/data/fixtures_upcoming.json
بيكتب: docs/data/commentators_cache.json · docs/data/commentators_report.json
"""
import argparse
import json
import os
import re
import sys
import urllib.request
from datetime import datetime, timedelta, timezone

CAIRO = timezone(timedelta(hours=2))
WORKER = "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_channels.json"
DATA = "docs/data"

AR_RE = re.compile(r"[\u0600-\u06FF]")


def now_iso():
    return datetime.now(CAIRO).replace(microsecond=0).isoformat()


def repair_mojibake(s):
    """يرجّع النص لو اتقرا بترميز غلط؛ غير كده يسيبه زي ما هو."""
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
    s = str(s)
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ٱ", "ا"),
                 ("ى", "ي"), ("ئ", "ي"), ("ؤ", "و"), ("ة", "ه")):
        s = s.replace(a, b)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()


def key_of(home, away, date):
    if not (home and away and date):
        return None
    return "%s|%s|%s" % (norm(home), norm(away), date)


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


def fetch_json(url, timeout=90):
    req = urllib.request.Request(url, headers={
        "User-Agent": "SaqoulaTV-data/1.0 (+github actions)",
        "Accept": "application/json",
    })
    with urllib.request.urlopen(req, timeout=timeout) as r:
        raw = r.read()
    return json.loads(raw.decode("utf-8", "replace"))


def pick_pair(pairs):
    """أفضل زوج: بمعلق أولاً، وبعده اللي عنده قناة + channel_id."""
    if not pairs:
        return None
    scored = []
    for p in pairs:
        if not isinstance(p, dict):
            continue
        comm = repair_mojibake(p.get("commentator") or p.get("commentator_ar") or "")
        chan = repair_mojibake(p.get("channel") or "")
        s = 0
        if comm:
            s += 10
        if chan:
            s += 3
        if p.get("channel_id"):
            s += 2
        if "telegram" in (p.get("origin_set") or []):
            s += 1
        scored.append((s, p, comm, chan))
    if not scored:
        return None
    scored.sort(key=lambda x: -x[0])
    s, p, comm, chan = scored[0]
    return {"channel": chan or None, "channel_id": p.get("channel_id"),
            "commentator": comm or None, "pair": p}


def pair_sources(p):
    tags = p.get("tags") or []
    out = []
    for t in tags:
        if not isinstance(t, dict):
            continue
        src = repair_mojibake(t.get("source") or "")
        origin = t.get("origin") or ""
        if not src:
            continue
        if origin == "telegram":
            out.append("telegram:" + src)
        elif origin:
            out.append("%s:%s" % (origin, src))
    for s in p.get("sources") or []:
        if isinstance(s, str) and s and s not in out:
            out.append(s)
    tg = [x for x in out if x.startswith("telegram:")]
    return (tg + [x for x in out if not x.startswith("telegram:")]) or ["worker:match_channels"]


def entries_from_worker(w):
    out = {}
    rows = w.get("matches") if isinstance(w, dict) else None
    if not isinstance(rows, list):
        return out
    for m in rows:
        if not isinstance(m, dict):
            continue
        date = (m.get("date") or (m.get("kickoff_utc") or "")[:10] or "").strip()[:10]
        home = repair_mojibake(m.get("home_name_ar") or m.get("home") or "")
        away = repair_mojibake(m.get("away_name_ar") or m.get("away") or "")
        pick = pick_pair(m.get("pairs"))
        if not pick or not (pick["commentator"] or pick["channel"]):
            continue
        k = key_of(home, away, date)
        if not k:
            continue
        srcs = pair_sources(pick["pair"])
        out[k] = {
            "home_ar": home, "away_ar": away, "date": date,
            "channel": pick["channel"], "channel_id": pick["channel_id"],
            "commentator": pick["commentator"],
            "source": srcs[0], "sources": srcs,
            "feed": "worker:match_channels",
            "competition_ar": repair_mojibake(m.get("competition_ar") or m.get("competition") or ""),
        }
        hen, aen = m.get("home_en"), m.get("away_en")
        if hen and aen:
            ke = key_of(hen, aen, date)
            if ke and ke not in out:
                out[ke] = dict(out[k], home_ar=hen, away_ar=aen)
    return out


def entries_from_livefeed(lf):
    out = {}
    ents = (lf or {}).get("entries") or {}
    if not isinstance(ents, dict):
        return out
    for _id, e in ents.items():
        if not isinstance(e, dict):
            continue
        date = (e.get("kickoff") or "")[:10]
        k = key_of(e.get("home"), e.get("away"), date)
        if not k:
            continue
        comm = repair_mojibake(e.get("commentator") or "") or None
        chan = repair_mojibake(e.get("channel_ar") or e.get("channel_en") or "") or None
        if not (comm or chan):
            continue
        out[k] = {
            "home_ar": e.get("home"), "away_ar": e.get("away"), "date": date,
            "channel": chan, "channel_id": None, "commentator": comm,
            "source": "live-feed.net/tv-guide",
            "sources": ["live-feed.net/tv-guide"],
            "feed": "live-feed.net/tv-guide",
            "competition_ar": repair_mojibake(e.get("league_ar") or ""),
        }
    return out


def has_commentator(row):
    if (row.get("commentator") or row.get("commentator_ar") or "").strip():
        return True
    for c in row.get("channels") or []:
        if isinstance(c, dict) and (c.get("commentator") or "").strip():
            return True
    return False


def attach_to_channel(row, ent):
    """يحط المعلق جوه كائن القناة المطابق بس؛ ميعملش قناة جديدة."""
    cid = (ent.get("channel_id") or "").strip()
    cname = norm(ent.get("channel") or "")
    chans = row.get("channels") or []
    for c in chans:
        if not isinstance(c, dict):
            continue
        if cid and str(c.get("channel_id") or "").strip() == cid:
            if not (c.get("commentator") or "").strip():
                c["commentator"] = ent["commentator"]
                c["commentator_source"] = ent["source"]
            return True
    for c in chans:
        if not isinstance(c, dict):
            continue
        names = [norm(c.get("name")), norm(c.get("name_ar")), norm(c.get("name_en"))]
        if cname and cname in names:
            if not (c.get("commentator") or "").strip():
                c["commentator"] = ent["commentator"]
                c["commentator_source"] = ent["source"]
            return True
    return False


def apply_rows(rows, cache, stats, label):
    for row in rows:
        if not isinstance(row, dict):
            continue
        date = (row.get("kickoff") or row.get("date") or "")[:10]
        keys = [
            key_of(row.get("home_ar"), row.get("away_ar"), date),
            key_of(row.get("home"), row.get("away"), date),
            key_of(row.get("away_ar"), row.get("home_ar"), date),
            key_of(row.get("away"), row.get("home"), date),
        ]
        ent = None
        for k in keys:
            if k and k in cache:
                ent = cache[k]
                break
        if not ent:
            stats[label]["unmatched"] += 1
            continue
        stats[label]["matched"] += 1
        if not ent.get("commentator"):
            continue
        current = (row.get("commentator") or row.get("commentator_ar") or "").strip()
        if current:
            if norm(current) != norm(ent["commentator"]):
                stats[label]["conflicts"].append({
                    "match": "%s × %s" % (row.get("home_ar") or row.get("home"),
                                          row.get("away_ar") or row.get("away")),
                    "date": date, "kept": current,
                    "skipped": ent["commentator"], "source": ent["source"]})
            else:
                stats[label]["already"] += 1
            attach_to_channel(row, ent)
            continue
        row["commentator"] = ent["commentator"]
        if AR_RE.search(ent["commentator"]):
            row["commentator_ar"] = ent["commentator"]
        row["commentator_source"] = ent["source"]
        if ent.get("channel") and not (row.get("channel") or "").strip():
            row["channel"] = ent["channel"]
            row["channel_source"] = ent["source"]
        attach_to_channel(row, ent)
        stats[label]["added"] += 1
        stats[label]["added_by_source"][ent["source"]] = \
            stats[label]["added_by_source"].get(ent["source"], 0) + 1


def coverage(rows, today, days=8):
    end = (today + timedelta(days=days - 1)).isoformat()
    win = [r for r in rows
           if isinstance(r, dict) and today.isoformat() <= (r.get("kickoff") or "")[:10] <= end]
    with_c = [r for r in win if has_commentator(r)]
    by_day = {}
    for r in win:
        d = (r.get("kickoff") or "")[:10]
        slot = by_day.setdefault(d, {"matches": 0, "with": 0})
        slot["matches"] += 1
        if has_commentator(r):
            slot["with"] += 1
    return {
        "window_from": today.isoformat(), "window_to": end,
        "matches": len(win), "with_commentator": len(with_c),
        "percent": round(100.0 * len(with_c) / len(win), 1) if win else 0.0,
        "by_day": by_day,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-dir", default=DATA)
    ap.add_argument("--worker-file", default="", help="ملف worker محلي بدل الجلب")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    d = args.data_dir
    today = datetime.now(CAIRO).date()
    stats = {k: {"added": 0, "already": 0, "matched": 0, "unmatched": 0,
                 "conflicts": [], "added_by_source": {}} for k in ("fixtures", "upcoming")}

    fixtures_path = os.path.join(d, "fixtures.json")
    upcoming_path = os.path.join(d, "fixtures_upcoming.json")
    cache_path = os.path.join(d, "commentators_cache.json")
    report_path = os.path.join(d, "commentators_report.json")

    fixtures = read_json(fixtures_path) or {}
    upcoming = read_json(upcoming_path) or {}
    fc_rows = fixtures.get("matches") or []
    up_rows = upcoming.get("matches") or []
    before = coverage(fc_rows, today)

    old_cache = read_json(cache_path) or {}
    cache = dict(old_cache.get("entries") or {})

    fetch_note = []
    worker = None
    if args.worker_file:
        worker = read_json(args.worker_file)
        fetch_note.append("worker: local file")
    else:
        try:
            worker = fetch_json(WORKER)
            fetch_note.append("worker: fetched")
        except Exception as e:  # noqa
            worker = None
            fetch_note.append("worker: fetch failed (%s)" % type(e).__name__)
    if worker:
        new = entries_from_worker(worker)
        for k, v in new.items():
            old = cache.get(k) or {}
            if old.get("commentator") and not v.get("commentator"):
                continue
            cache[k] = v
    lf = read_json(os.path.join(d, "commentators.json")) or {}
    new_lf = entries_from_livefeed(lf)
    for k, v in new_lf.items():
        if k not in cache or (not cache[k].get("commentator") and v.get("commentator")):
            cache[k] = v

    for v in cache.values():
        v["seen_at"] = now_iso()

    apply_rows(fc_rows, cache, stats, "fixtures")
    apply_rows(up_rows, cache, stats, "upcoming")
    after = coverage(fc_rows, today)

    report = {
        "updated_at": now_iso(),
        "rule": ("المعلق بيتكتب بس لو موجود في مصدر حقيقي (worker match_channels أو live-feed). "
                 "مفيش تأليف، ومفيش كتابة فوق قيمة موجودة مخالفة — التضارب بيتسجل هنا وبس."),
        "sources": {"worker:match_channels": WORKER,
                    "live-feed.net/tv-guide": "https://live-feed.net/tv-guide"},
        "fetch": fetch_note,
        "cache_entries": len(cache),
        "cache": {"worker_entries": len(entries_from_worker(worker or {})),
                  "livefeed_entries": len(new_lf)},
        "fixtures_rows": len(fc_rows),
        "upcoming_rows": len(up_rows),
        "coverage_week": {"before": before, "after": after},
        "added": stats["fixtures"]["added"] + stats["upcoming"]["added"],
        "already_had": stats["fixtures"]["already"] + stats["upcoming"]["already"],
        "matched_rows": stats["fixtures"]["matched"] + stats["upcoming"]["matched"],
        "conflicts": (stats["fixtures"]["conflicts"] + stats["upcoming"]["conflicts"])[:40],
        "added_by_source": {},
        "per_file": {k: {kk: vv for kk, vv in v.items() if kk != "conflicts"}
                     for k, v in stats.items()},
    }
    for v in stats.values():
        for src, n in v["added_by_source"].items():
            report["added_by_source"][src] = report["added_by_source"].get(src, 0) + n

    if args.dry_run:
        print(json.dumps({k: report[k] for k in
                          ("added", "already_had", "matched_rows", "coverage_week",
                           "added_by_source", "cache_entries")},
                         ensure_ascii=False, indent=1))
        return 0

    write_json(cache_path, {"updated_at": now_iso(), "note": report["rule"],
                            "entries_count": len(cache), "entries": cache})
    if fixtures:
        write_json(fixtures_path, fixtures)
    if upcoming:
        write_json(upcoming_path, upcoming)
    write_json(report_path, report)
    print("commentators: added=%d (week %.1f%% -> %.1f%%)"
          % (report["added"], before["percent"], after["percent"]))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa
        print("enrich_commentators failed: %s: %s" % (type(e).__name__, e), file=sys.stderr)
        sys.exit(0)
