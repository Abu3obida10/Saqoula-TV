#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""enrich_match_channels.py — يربط القنوات بتردداتها وأقمارها ويعبّي الحقول العربية الناقصة.

بيشتغل بعد collect (fixtures/channels) وبعد enrich_commentators/fill_channels_from_cache،
وبيقرا من مصادر حقيقية بس — ممنوع تأليف أي قيمة:

  1) docs/data/channels.json — جدول القنوات الكامل (channel_id + اسم عربي/إنجليزي +
     بدائل + أقمار/ترددات). منه:
       • كل صف فيه قناة معروفة و channels[] فاضي → يتكتب channels[] كامل بتردداته وأقماره.
       • أي كائن قناة في channels[] ناقص channel_id/kind/platform أو أقماره فاضية
         (لقناة بث) → يتكمّل من نفس الجدول.
  2) docs/data/officials.json — commentator_ar / referee_ar / venue_ar من
     kooora / yallakora / telegram (بمصدر وإثبات مسجّلين).
  3) docs/data/commentators.json — كاش live-feed.net/tv-guide.
  4) docs/data/match_previews.json — channel_ar / venue_ar.
  5) وركر madrid-live (قراءة بس): match_center.json و match_channels.json —
     commentator_ar / referee_ar / stadium_ar / channel_ar ومعلقين القنوات.
     المطابقة بالتاريخ (القاهرة) + اسمي الفريقين بعد التطبيع؛ لو أكتر من صف
     مطابق بنرفض المطابقة (ممنوع التخمين).
  6) نفس القيمة العربية الموجودة في صف تاني بنفس اسم الاستاد بالظبط
     (venue_ar موجود من مصدر سابق) — من غير اختراع.

بيعدّل: fixtures.json · fixtures_upcoming.json · results_recent.json (لو موجودين)
بيكتب: docs/data/match_enrich_report.json
"""
import argparse
import json
import os
import re
import sys
import urllib.request
from collections import defaultdict
from datetime import datetime, timedelta, timezone

CAIRO = timezone(timedelta(hours=2))
WORKER = "https://madrid-live.mostafahassan1582000.workers.dev"
MC_URL = WORKER + "/v1/file/match_center.json"
MCH_URL = WORKER + "/v1/file/match_channels.json"
DATA = "docs/data"
FILES = ("fixtures.json", "fixtures_upcoming.json", "results_recent.json")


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


def fetch_json(url, timeout=90):
    req = urllib.request.Request(url, headers={
        "User-Agent": "SaqoulaTV-data/1.0 (+github actions)",
        "Accept": "application/json",
    })
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return json.loads(r.read().decode("utf-8", "replace"))


def fix_mojibake(s):
    if not isinstance(s, str) or not s:
        return s
    if not re.search(r"[\u00c3\u00d8\u00d9][\u0080-\u00bf\u2018-\u203a]", s):
        return s
    try:
        return s.encode("latin-1", "strict").decode("utf-8", "strict")
    except Exception:
        return s


def norm(s):
    s = fix_mojibake(s)
    if not isinstance(s, str):
        return ""
    s = s.strip()
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ٱ", "ا"),
                 ("ى", "ي"), ("ئ", "ي"), ("ؤ", "و"), ("ة", "ه")):
        s = s.replace(a, b)
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)
    s = re.sub(r"[^0-9A-Za-z\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip().lower()


def norm_chan(s):
    n = norm(s)
    n = re.sub(r"\bhd\b", "", n)
    return re.sub(r"\s+", " ", n).strip()


AR_RE = re.compile(r"[\u0600-\u06FF]")
BAD_VALUES = {"", "0", "90", "null", "none", "n/a", "—", "-", "لم يعلن", "لم يُعلن"}


def clean_val(v):
    if not isinstance(v, str):
        return ""
    v = fix_mojibake(v).strip()
    if v.lower() in BAD_VALUES:
        return ""
    return v


def is_arabic(s):
    return isinstance(s, str) and bool(AR_RE.search(s))


class ChannelIndex:
    def __init__(self, cod):
        self.by_id = {}
        self.by_name = defaultdict(list)
        for c in (cod or {}).get("channels") or []:
            if not isinstance(c, dict):
                continue
            cid = norm(c.get("channel_id") or "")
            if cid:
                self.by_id[cid] = c
            keys = set()
            for k in ([c.get("channel_id"), c.get("name_ar"), c.get("name_en"),
                       c.get("ledger_name")] +
                      list(c.get("aliases") or []) + list(c.get("aliases_ar") or []) +
                      list(c.get("search_names") or [])):
                if isinstance(k, str) and k.strip():
                    keys.add(norm_chan(k))
                    keys.add(norm(k))
            for k in keys:
                if k:
                    self.by_name[k].append(c)

    def lookup(self, name=None, cid=None):
        if cid:
            c = self.by_id.get(norm(cid))
            if c:
                return c
        if not name:
            return None
        for k in (norm_chan(name), norm(name)):
            if k and k in self.by_name:
                cs = sorted(self.by_name[k], key=lambda c: (
                    0 if not c.get("merged_into") else 1,
                    -len(c.get("satellites") or [])))
                return cs[0]
        return None

    @staticmethod
    def satellites_of(entry):
        if not isinstance(entry, dict):
            return []
        if entry.get("kind") == "app" or entry.get("app_only"):
            return []
        return [dict(s) for s in (entry.get("satellites") or []) if isinstance(s, dict)]

    def make_channel(self, name=None, cid=None, name_ar=None, name_en=None,
                     platform=None, commentator=None, sources=None):
        reg = self.lookup(name=name, cid=cid)
        ch = {
            "name": clean_val(name) or (reg or {}).get("name_ar") or (reg or {}).get("name_en"),
            "name_ar": clean_val(name_ar) or (reg or {}).get("name_ar"),
            "name_en": clean_val(name_en) or (reg or {}).get("name_en"),
            "channel_id": clean_val(cid) or (reg or {}).get("channel_id"),
            "platform": clean_val(platform) or (reg or {}).get("platform"),
            "commentator": clean_val(commentator) or None,
            "kind": (reg or {}).get("kind") or ("app" if platform else None),
            "satellites": self.satellites_of(reg),
            "sources": list(sources or (["channels.json"] if reg else [])),
        }
        return ch, reg


def cairo_date(utc_iso):
    try:
        t = datetime.fromisoformat((utc_iso or "").replace("Z", "+00:00"))
        if t.tzinfo is None:
            t = t.replace(tzinfo=timezone.utc)
        return t.astimezone(CAIRO).strftime("%Y-%m-%d")
    except Exception:
        return (utc_iso or "")[:10]


def index_center(mc):
    """home|away|date → [rows], من match_center.json."""
    out = defaultdict(list)
    for m in (mc or {}).get("matches") or []:
        if not isinstance(m, dict):
            continue
        d = cairo_date(m.get("kickoff_utc") or "")
        k = (norm(m.get("home_ar")), norm(m.get("away_ar")), d)
        if all(k):
            out[k].append(m)
    return out


def index_match_channels(mch):
    """نفس الشيء لصفوف match_channels.json (فيها pairs)."""
    out = defaultdict(list)
    for m in (mch or {}).get("matches") or []:
        if not isinstance(m, dict):
            continue
        d = (m.get("date") or "")[:10]
        hs = set(filter(None, [m.get("home"), m.get("home_name_ar"), m.get("home_en")] +
                        list(m.get("home_aliases") or [])))
        as_ = set(filter(None, [m.get("away"), m.get("away_name_ar"), m.get("away_en")] +
                         list(m.get("away_aliases") or [])))
        for h in hs:
            for a in as_:
                k = (norm(h), norm(a), d)
                if all(k):
                    out[k].append(m)
    return out


def pairs_of(rows):
    out = []
    for m in rows:
        for p in m.get("pairs") or []:
            if isinstance(p, dict) and (p.get("channel") or p.get("commentator")):
                out.append(p)
    return out


def coverage(rows):
    n = len(rows)

    def has(field):
        return sum(1 for r in rows if isinstance(r, dict)
                   and isinstance(r.get(field), str) and r.get(field).strip())

    with_ch = sum(1 for r in rows if isinstance(r, dict) and r.get("channels"))
    with_sat = 0
    for r in rows:
        if not isinstance(r, dict):
            continue
        if any(isinstance(c, dict) and (c.get("satellites") or [])
               for c in (r.get("channels") or [])):
            with_sat += 1

    def pct(x):
        return round(100.0 * x / n, 1) if n else 0.0
    return {
        "matches": n,
        "channels": {"count": with_ch, "pct": pct(with_ch)},
        "with_satellites": {"count": with_sat, "pct": pct(with_sat)},
        "commentator_ar": {"count": has("commentator_ar"), "pct": pct(has("commentator_ar"))},
        "referee_ar": {"count": has("referee_ar"), "pct": pct(has("referee_ar"))},
        "venue_ar": {"count": has("venue_ar"), "pct": pct(has("venue_ar"))},
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-dir", default=DATA)
    ap.add_argument("--worker-file", default="")
    ap.add_argument("--match-channels-file", default="")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    d = args.data_dir

    cod = read_json(os.path.join(d, "channels.json"), {}) or {}
    idx = ChannelIndex(cod)
    officials = (read_json(os.path.join(d, "officials.json"), {}) or {}).get("entries") or {}
    livefeed = (read_json(os.path.join(d, "commentators.json"), {}) or {}).get("entries") or {}
    previews = {}
    for m in (read_json(os.path.join(d, "match_previews.json"), {}) or {}).get("matches") or []:
        if isinstance(m, dict) and m.get("game_id") is not None:
            previews[m.get("game_id")] = m

    fetch_note = []
    mc = None
    if args.worker_file:
        mc = read_json(args.worker_file)
        fetch_note.append("match_center: local file")
    else:
        try:
            mc = fetch_json(MC_URL)
            fetch_note.append("match_center: fetched")
        except Exception as e:  # noqa
            fetch_note.append("match_center: fetch failed (%s)" % type(e).__name__)
    mch = None
    if args.match_channels_file:
        mch = read_json(args.match_channels_file)
        fetch_note.append("match_channels: local file")
    else:
        try:
            mch = fetch_json(MCH_URL)
            fetch_note.append("match_channels: fetched")
        except Exception as e:  # noqa
            fetch_note.append("match_channels: fetch failed (%s)" % type(e).__name__)

    mc_index = index_center(mc)
    mch_index = index_match_channels(mch)

    docs = {}
    rows_by_file = {}
    before = {}
    for name in FILES:
        path = os.path.join(d, name)
        obj = read_json(path)
        if not isinstance(obj, dict):
            continue
        docs[name] = obj
        rows_by_file[name] = [r for r in (obj.get("matches") or []) if isinstance(r, dict)]
        before[name] = coverage(rows_by_file[name])

    # قاموس أسماء الاستادات العربية من الصفوف نفسها (نفس الاسم بالظبط)
    venue_ar_by_name = {}
    for name, rows in rows_by_file.items():
        for r in rows:
            v, va = clean_val(r.get("venue")), clean_val(r.get("venue_ar"))
            if v and va:
                venue_ar_by_name.setdefault(v, (va, r.get("venue_ar_source") or "existing_row"))

    stats = {
        "channels_added": 0,
        "channel_objects_filled": 0,
        "satellites_added": 0,
        "fields": defaultdict(lambda: defaultdict(int)),
        "sources": defaultdict(int),
        "duplicate_center_keys": 0,
    }

    def find_center(row, date):
        for hn, an in ((row.get("home_ar"), row.get("away_ar")),
                       (row.get("home"), row.get("away")),
                       (row.get("away_ar"), row.get("home_ar"))):
            k = (norm(hn), norm(an), date)
            if all(k):
                c = mc_index.get(k)
                if c:
                    if len(c) == 1:
                        return c[0]
                    stats["duplicate_center_keys"] += 1
                    return None
        return None

    def find_mch(row, date):
        for hn, an in ((row.get("home_ar"), row.get("away_ar")),
                       (row.get("away_ar"), row.get("home_ar")),
                       (row.get("home"), row.get("away")),
                       (row.get("away"), row.get("home"))):
            k = (norm(hn), norm(an), date)
            if all(k):
                c = mch_index.get(k)
                if c:
                    if len(c) > 3:
                        stats["duplicate_center_keys"] += 1
                        return []
                    return c
        return []

    def fill_field(row, field, value, source, fname):
        v = clean_val(value)
        if not v or clean_val(row.get(field)):
            return False
        row[field] = v
        row[field + "_source"] = source
        stats["fields"][fname][field] += 1
        stats["sources"][source] += 1
        return True

    for fname, rows in rows_by_file.items():
        for row in rows:
            gid = row.get("game_id")
            date = (row.get("kickoff") or row.get("date") or "")[:10]
            oe = officials.get(str(gid)) if isinstance(officials, dict) else None
            lfe = livefeed.get(str(gid)) if isinstance(livefeed, dict) else None
            pv = previews.get(gid)
            center = find_center(row, date)
            mchs = find_mch(row, date)
            mpairs = pairs_of(mchs)

            # --- 1) قناة الصف من المصادر لو ناقصة
            if not clean_val(row.get("channel")) and not clean_val(row.get("channel_ar")):
                if center and clean_val(center.get("channel_ar")):
                    row["channel"] = clean_val(center.get("channel_ar"))
                    row["channel_source"] = "worker:match_center"
                    stats["sources"]["worker:match_center"] += 1
                elif lfe and clean_val(lfe.get("channel_ar") or lfe.get("channel_en")):
                    row["channel"] = clean_val(lfe.get("channel_ar") or lfe.get("channel_en"))
                    row["channel_source"] = "live-feed.net/tv-guide"
                    stats["sources"]["live-feed.net/tv-guide"] += 1
                elif mpairs:
                    p0 = next((p for p in mpairs if clean_val(p.get("channel"))), None)
                    if p0:
                        row["channel"] = clean_val(p0.get("channel"))
                        row["channel_source"] = "worker:match_channels"
                        stats["sources"]["worker:match_channels"] += 1
                if not clean_val(row.get("channel_ar")) and clean_val(row.get("channel")):
                    row["channel_ar"] = clean_val(row.get("channel"))

            # --- 2) channels[]: تعبئة/إنشاء من channels.json
            chans = row.get("channels") if isinstance(row.get("channels"), list) else []
            if chans:
                for c in chans:
                    if not isinstance(c, dict):
                        continue
                    reg = idx.lookup(c.get("name") or c.get("name_ar") or c.get("name_en"),
                                     c.get("channel_id"))
                    if not reg:
                        continue
                    changed = False
                    for rf, cf in (("channel_id", "channel_id"), ("name_ar", "name_ar"),
                                   ("name_en", "name_en"), ("kind", "kind"),
                                   ("platform", "platform")):
                        if not clean_val(c.get(cf)) and clean_val(reg.get(rf)):
                            c[cf] = clean_val(reg.get(rf))
                            changed = True
                    if not (c.get("satellites") or []):
                        sats = idx.satellites_of(reg)
                        if sats:
                            c["satellites"] = sats
                            c["satellites_source"] = "channels.json"
                            stats["satellites_added"] += len(sats)
                            changed = True
                    if changed:
                        stats["channel_objects_filled"] += 1
            else:
                existing_name = clean_val(row.get("channel")) or clean_val(row.get("channel_ar"))
                if existing_name:
                    reg_hit = idx.lookup(name=existing_name) is not None
                    ch, reg = idx.make_channel(
                        name=existing_name,
                        cid=row.get("channel_id"),
                        name_ar=row.get("channel_ar"),
                        name_en=row.get("channel_en"),
                        platform=row.get("platform") or row.get("platform_ar"),
                        commentator=row.get("commentator_ar") or row.get("commentator"),
                        sources=["channels.json"] if reg_hit else [])
                    row["channels"] = [ch]
                    stats["channels_added"] += 1
                    stats["satellites_added"] += len(ch["satellites"])
                    stats["sources"]["channels.json"] += 1
                elif mpairs:
                    chan_objs = []
                    seen = set()
                    for p in mpairs:
                        nm = clean_val(p.get("channel"))
                        cid = clean_val(p.get("channel_id"))
                        if not nm and not cid:
                            continue
                        key = norm(cid or nm)
                        if key in seen:
                            continue
                        seen.add(key)
                        ch, _ = idx.make_channel(
                            name=nm, cid=cid, platform=p.get("platform"),
                            commentator=p.get("commentator"),
                            sources=["worker:match_channels"])
                        chan_objs.append(ch)
                    if chan_objs:
                        row["channels"] = chan_objs
                        stats["channels_added"] += 1
                        stats["satellites_added"] += sum(len(c["satellites"]) for c in chan_objs)
                        stats["sources"]["worker:match_channels"] += 1

            # --- 3) commentator_ar
            if not clean_val(row.get("commentator_ar")):
                cur = clean_val(row.get("commentator"))
                if cur and is_arabic(cur):
                    fill_field(row, "commentator_ar", cur, "commentator", fname)
                elif oe and clean_val(oe.get("commentator_ar")):
                    fill_field(row, "commentator_ar", oe.get("commentator_ar"),
                               oe.get("commentator_ar_source") or "officials.json", fname)
                elif lfe and is_arabic(clean_val(lfe.get("commentator"))):
                    fill_field(row, "commentator_ar", lfe.get("commentator"),
                               "live-feed.net/tv-guide", fname)
                elif pv and clean_val(pv.get("commentator_ar")):
                    fill_field(row, "commentator_ar", pv.get("commentator_ar"),
                               "match_previews.json", fname)
                elif center and clean_val(center.get("commentator_ar")):
                    fill_field(row, "commentator_ar", center.get("commentator_ar"),
                               "worker:match_center", fname)
                elif mpairs:
                    c0 = next((clean_val(p.get("commentator")) for p in mpairs
                               if is_arabic(clean_val(p.get("commentator")))), "")
                    if c0:
                        fill_field(row, "commentator_ar", c0, "worker:match_channels", fname)
            for c in row.get("channels") or []:
                if isinstance(c, dict) and not clean_val(c.get("commentator")) and clean_val(row.get("commentator_ar")):
                    c["commentator"] = clean_val(row.get("commentator_ar"))

            # --- 4) referee_ar
            if not clean_val(row.get("referee_ar")):
                if oe and clean_val(oe.get("referee_ar")):
                    fill_field(row, "referee_ar", oe.get("referee_ar"),
                               oe.get("referee_ar_source") or "officials.json", fname)
                elif center and clean_val(center.get("referee_ar")):
                    fill_field(row, "referee_ar", center.get("referee_ar"),
                               "worker:match_center", fname)

            # --- 5) venue_ar
            if not clean_val(row.get("venue_ar")):
                if oe and clean_val(oe.get("venue_ar")):
                    fill_field(row, "venue_ar", oe.get("venue_ar"),
                               oe.get("venue_ar_source") or "officials.json", fname)
                elif pv and clean_val(pv.get("venue_ar")):
                    fill_field(row, "venue_ar", pv.get("venue_ar"), "match_previews.json", fname)
                elif center and clean_val(center.get("stadium_ar")):
                    fill_field(row, "venue_ar", center.get("stadium_ar"),
                               "worker:match_center", fname)
                elif clean_val(row.get("venue")) and row.get("venue") in venue_ar_by_name:
                    va, vsrc = venue_ar_by_name[row["venue"]]
                    fill_field(row, "venue_ar", va, "same_venue:" + str(vsrc), fname)
                elif lfe and clean_val(lfe.get("venue_ar")):
                    fill_field(row, "venue_ar", lfe.get("venue_ar"),
                               "live-feed.net/tv-guide", fname)

    after = {name: coverage(rows) for name, rows in rows_by_file.items()}
    report = {
        "updated_at": now_iso(),
        "rule": ("القناة بتتربط بتردداتها وأقمارها من docs/data/channels.json بس. "
                 "الحقول العربية بتتعبّى من مصدر حقيقي بس (officials / live-feed / "
                 "match_previews / worker match_center+match_channels / قيمة عربية "
                 "موجودة أصلاً في نفس الصف أو لنفس الاستاد). مفيش تأليف ولا تخمين."),
        "sources": {
            "channels.json": "docs/data/channels.json",
            "officials.json": "docs/data/officials.json (kooora/yallakora/telegram)",
            "live-feed.net/tv-guide": "docs/data/commentators.json",
            "match_previews.json": "docs/data/match_previews.json",
            "worker:match_center": MC_URL,
            "worker:match_channels": MCH_URL,
        },
        "fetch": fetch_note,
        "channels_catalog": {
            "channels": (cod.get("counts") or {}).get("channels"),
            "channels_with_frequency": (cod.get("counts") or {}).get("with_frequency"),
        },
        "duplicate_center_keys_skipped": stats["duplicate_center_keys"],
        "channels_added": stats["channels_added"],
        "channel_objects_filled": stats["channel_objects_filled"],
        "satellites_added": stats["satellites_added"],
        "fields_filled": {f: dict(v) for f, v in stats["fields"].items()},
        "filled_by_source": dict(stats["sources"]),
        "before": before,
        "after": after,
    }

    if args.dry_run:
        print(json.dumps({k: report[k] for k in (
            "channels_added", "channel_objects_filled", "satellites_added",
            "fields_filled", "filled_by_source", "before", "after")},
            ensure_ascii=False, indent=1))
        return 0

    for name, obj in docs.items():
        write_json(os.path.join(d, name), obj)
    write_json(os.path.join(d, "match_enrich_report.json"), report)
    print("match channels: +%d channels, +%d satellites, fields=%s"
          % (report["channels_added"], report["satellites_added"],
             json.dumps(report["fields_filled"], ensure_ascii=False)))
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as e:  # noqa
        print("enrich_match_channels failed: %s: %s" % (type(e).__name__, e), file=sys.stderr)
        sys.exit(0)
