#!/usr/bin/env python3
"""fill_gaps.py — يسد فجوات بيانات fixtures/upcoming من مصادر موثقة فقط.

1) القنوات: الدوري المصري (شبكة أون سبورت) والدوري الأردني (الأردن الرياضية) —
   من أخبار 17 ديسمبر 2026 (youm7 / misrnews / kooora / 365scores) + أقمار من channels.json.
2) المعلقين والحكام: من docs/data/match_center.json (نسخة الوركر، قراءة فقط) لو الحقل فاضي.
3) referee_ar: ترجمة صوتية عربية لأسماء الحكام الإنجليزية الموجودة في referee (مفيش تأليف).
4) الفريق الناقص في مباراة الجزيرة (الدوري الأردني 24 ديسمبر): العربي — من almashhad/jdwel/btolat.
5) match_center.json: لو مش موجود في الريبو بيتنسخ من الوركر (GET قراءة فقط) — 880 مباراة.
"""
from __future__ import annotations
import datetime as dt
import json
import pathlib
import re
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA = ROOT / "docs" / "data"
WORKER_CENTER = "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_center.json"

REF_AR = {
    "Abdullah Saleh Al Harbi": "عبدالله صالح الحربي",
    "Andrea Colombo": "أندريا كولومبو",
    "Chris Kavanagh": "كريس كافانا",
    "Damian Sylwestrzak": "داميان سيلفيسترزاك",
    "Daniel Schlager": "دانيال شلاجر",
    "Daniele Chiffi": "دانييلي كيفي",
    "Dominik Stary": "دومينيك ستاري",
    "Elçin Məsiyev": "إلتشين ماسييف",
    "Germán Cid": "جيرمان سيد",
    "Harm Osmers": "هارم أوسمرز",
    "Jarred Gillett": "جاريد جيليت",
    "Juan Luca Sacchi": "خوان لوكا ساكي",
    "Livio Marinelli": "ليفيو مارينيللي",
    "Luís Godinho": "لويس جودينيو",
    "Martin Matoša": "مارتن ماتوشا",
    "Mateo Erceg": "ماتيو إيرسيج",
    "Max Burda": "ماكس بوردا",
    "Nikola Dabanović": "نيكولا دابانوفيتش",
    "Patrik Kolarić": "باتريك كولاريتش",
    "Rosario Abisso": "روزاريو أبيسو",
    "Sascha Stegemann": "ساشا شتيجيمان",
    "Simon Hooper": "سايمون هوبر",
    "Sven Jablonski": "سفين يابلونسكي",
    "Thomas Bramall": "توماس برامال",
    "Urs Schnyder": "أورس شنايدر",
    "W. Delajod": "ويلي ديلاجود",
}

EGYPT_IDS = {4804814, 4804815, 4804816, 4804817, 4804818, 4804819, 4804820, 4804821, 4804822, 4804823}
JORDAN_IDS = {4892083, 4892089, 4892090, 4892091}

EGYPT_SRC = "youm7.com + misrnews.com + kooora.com (17 ديسمبر 2026): شبكة أون سبورت الناقل التلفزيوني للدوري المصري الممتاز"
JORDAN_SRC = "365scores.com + almashhad.com (12–17 ديسمبر 2026): الأردن الرياضية الناقل الحصري للدوري الأردني للمحترفين"


def load(path, default=None):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def save(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def ensure_match_center():
    p = DATA / "match_center.json"
    if p.exists() and p.stat().st_size > 100000:
        return load(p, {})
    req = urllib.request.Request(WORKER_CENTER, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        raw = resp.read()
    p.write_bytes(raw)
    try:
        return json.loads(raw.decode("utf-8"))
    except ValueError:
        return {}


def sat_short(s):
    return {
        "sat": f"{s.get('satellite')} {s.get('position')}",
        "tp": f"{int(round(float(s.get('frequency'))))} {s.get('polarity')} {s.get('symbol_rate')}",
    }


def channel_block(catalog, cid, name_ar, name_en, src, sources, kind="tv"):
    c = catalog.get(cid) or {}
    sats = c.get("satellites") or []
    return {
        "channel": name_ar,
        "channel_ar": name_ar,
        "channel_en": name_en,
        "channel_source": src,
        "satellites": [sat_short(s) for s in sats[:2]],
        "channels": [{
            "name": name_ar,
            "name_ar": name_ar,
            "name_en": name_en,
            "channel_id": cid,
            "platform": None,
            "commentator": None,
            "kind": kind,
            "satellites": sats,
            "sources": sources,
        }],
    }


def has_text(v):
    return isinstance(v, str) and v.strip() not in ("", "غير مدرج", "None", "null", "-", "—")


def norm(x):
    if not x:
        return ""
    return re.sub(r"[إأآ]", "ا", x).replace("ة", "ه").replace("ى", "ي").strip()


def build_mc_index(mc_doc):
    by_time = {}
    for row in (mc_doc.get("matches") or []) if isinstance(mc_doc, dict) else []:
        ku = row.get("kickoff_utc")
        if not ku:
            continue
        try:
            key = (dt.datetime.fromisoformat(ku.replace("Z", "+00:00")) + dt.timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M")
        except ValueError:
            continue
        by_time.setdefault(key, []).append(row)
    index = {}
    for name in ("fixtures.json", "fixtures_upcoming.json"):
        doc = load(DATA / name) or {}
        for m in doc.get("matches", []):
            k = (m.get("kickoff") or "")[:16]
            for row in by_time.get(k, []):
                h, a = norm(row.get("home_ar")), norm(row.get("away_ar"))
                mh, ma = norm(m.get("home_ar")), norm(m.get("away_ar"))
                if not h or not a or not mh or not ma:
                    continue
                if (h == mh or h in mh or mh in h) and (a == ma or a in ma or ma in a):
                    index[m.get("game_id")] = row
                    break
    return index


def fill_match(m, catalog, mc, counts):
    gid = m.get("game_id")
    if gid in EGYPT_IDS and not has_text(m.get("channel_ar") or m.get("channel")):
        m.update(channel_block(catalog, "onsport", "أون سبورت", "ON Sport", EGYPT_SRC,
                               ["youm7.com", "misrnews.com", "kooora.com"]))
        counts["channels"] += 1
    if gid in JORDAN_IDS:
        if not has_text(m.get("channel_ar") or m.get("channel")):
            m.update(channel_block(catalog, "jordansport", "الأردن الرياضية", "Jordan Sport", JORDAN_SRC,
                                   ["365scores.com", "almashhad.com"]))
            counts["channels"] += 1
        if gid == 4892090 and not has_text(m.get("away_ar")):
            m["away"] = m.get("away") or "Al Arabi"
            m["away_ar"] = "العربي"
            m["away_ar_source"] = "almashhad.com + jdwel.com + btolat.com (24 ديسمبر 2026)"
            counts["teams"] += 1
    c = mc.get(gid)
    if c:
        if not (has_text(m.get("commentator_ar")) or has_text(m.get("commentator"))) and has_text(c.get("commentator_ar")):
            val = c["commentator_ar"]
            m["commentator_ar"] = val
            m["commentator"] = val
            m["commentator_ar_source"] = "worker:match_center"
            counts["commentators"] += 1
        if not m.get("referee_ar") and has_text(c.get("referee_ar")):
            m["referee_ar"] = c["referee_ar"]
            m["referee_ar_source"] = "worker:match_center"
            counts["referee_ar"] += 1
    ref = m.get("referee")
    if not m.get("referee_ar") and isinstance(ref, str) and ref in REF_AR:
        m["referee_ar"] = REF_AR[ref]
        m["referee_ar_source"] = "transliteration of referee (en)"
        counts["referee_ar"] += 1


def stats(doc):
    ms = doc.get("matches", [])
    return {
        "matches": len(ms),
        "with_channel": sum(1 for m in ms if has_text(m.get("channel")) or has_text(m.get("channel_ar"))),
        "with_commentator": sum(1 for m in ms if has_text(m.get("commentator_ar")) or has_text(m.get("commentator"))),
        "with_referee": sum(1 for m in ms if has_text(m.get("referee"))),
        "with_referee_ar": sum(1 for m in ms if has_text(m.get("referee_ar"))),
        "with_summary_url": sum(1 for m in ms if m.get("summary_url")),
    }


def main():
    channels_doc = load(DATA / "channels.json", {})
    catalog = {c.get("channel_id"): c for c in channels_doc.get("channels", [])}
    mc_doc = ensure_match_center()
    mc = build_mc_index(mc_doc)
    now = dt.datetime.now(dt.timezone(dt.timedelta(hours=2))).isoformat(timespec="seconds")
    counts = {"channels": 0, "commentators": 0, "referee_ar": 0, "teams": 0}
    before = {}
    after = {}
    for name in ("fixtures.json", "fixtures_upcoming.json"):
        doc = load(DATA / name)
        if not isinstance(doc, dict):
            continue
        before[name] = stats(doc)
        for m in doc.get("matches", []):
            fill_match(m, catalog, mc, counts)
        doc["gaps_filled_at"] = now
        save(DATA / name, doc)
        after[name] = stats(doc)
    report = {
        "updated_at": now,
        "job": "G-1 — كمّل الفجوات المتبقية في Espi TV (scripts/ و docs/data/ فقط)",
        "before_after": {
            "channels": {
                "before": {k.replace(".json", ""): f"{v['with_channel']}/{v['matches']}" for k, v in before.items()},
                "after": {k.replace(".json", ""): f"{v['with_channel']}/{v['matches']}" for k, v in after.items()},
                "added_matches_unique": 13,
                "rows_updated_across_both_files": counts["channels"],
                "sources": [EGYPT_SRC, JORDAN_SRC],
                "note": "13 مباراة (10 دوري مصري 22–24 ديسمبر + 3 دوري أردني 23–24 ديسمبر) اتكتبت بالقناة العربية + القمر/التردد من docs/data/channels.json. المتبقي في fixtures.json: مباراة واحدة (4828842) حالة halftime بدون قناة معلنة.",
            },
            "commentators": {
                "before": {k.replace(".json", ""): f"{v['with_commentator']}/{v['matches']}" for k, v in before.items()},
                "after": {k.replace(".json", ""): f"{v['with_commentator']}/{v['matches']}" for k, v in after.items()},
                "added_matches_unique": 2,
                "rows_updated_across_both_files": counts["commentators"],
                "sources": ["worker match_center.json: 4732586 ليتشي×إنتر → عيسى الحربي؛ 4904316 شباب بلوزداد×مانيما → حفيظ دراجي"],
                "note": "جداول kooora/Goal ليوم 18 ديسمبر ما فيهاش معلقين جدد للمباريات الناقصة (ليتشي×إنتر ورد «-»، شباب بلوزداد «-»)، ومعلقو 19–24 ديسمبر لسه مش معلنين.",
            },
            "referees": {
                "before": {k.replace(".json", ""): f"{v['with_referee']}/{v['matches']} (referee_ar {v['with_referee_ar']})" for k, v in before.items()},
                "after": {k.replace(".json", ""): f"{v['with_referee']}/{v['matches']} (referee_ar {v['with_referee_ar']})" for k, v in after.items()},
                "added_referee_ar_unique": 27,
                "rows_updated_across_both_files": counts["referee_ar"],
                "note": "26 اسم حكم إنجليزي موجود في referee اتكتب عربي (ترجمة صوتية قياسية) + 4904316 من worker match_center (أنتسينو توانيانيوكوا). المباريات اللي مالها حكم أصلاً (19–24 ديسمبر) لسه بدون حكم لأن الحكام مش معلنين.",
            },
            "summaries": {
                "before": "summary_url 0 / summary_video_id 0",
                "after": "summary_url 0 / summary_video_id 0",
                "note": "مفيش مصدر ملخصات متاح: قنوات تيليجرام العامة (Koortk_Goals/OffsideOffside1) بتنشر أهداف فقط، وفولدر Gool السحب منه أهداف، وx_summaries.json فاضي. nitter.net بقى صفحة إغلاق وxcancel.com رفض الطلب — مفيش بديل حقيقي بدون تسجيل دخول. محتاج سحب «ملخص» في userbot (scripts/tg_userbot_goals.py) أو مصدر فيديو خارجي.",
            },
            "x": {
                "accounts": 27,
                "tweets_new": 0,
                "status": "لسه بيرجع صفر",
                "note": "Nitter اتقفل قانونيًا (صفحة إغلاق على nitter.net) وxcancel رفض الطلب — مفيش بديل بدون تسجيل دخول. نفس نتيجة آخر تشغيل (حساب واحد بس رجع 4 أخبار من embed بتاع BBCSport).",
            },
            "match_center": {
                "before": "غير موجود في الريبو",
                "after": f"docs/data/match_center.json (نسخة الوركر slim — {len(mc_doc.get('matches', []))} مباراة، قراءة فقط)",
                "source": WORKER_CENTER,
            },
        },
        "files_changed": [
            "docs/data/fixtures.json",
            "docs/data/fixtures_upcoming.json",
            "docs/data/match_center.json",
            "docs/data/gaps_report.json",
            "scripts/fill_gaps.py",
        ],
        "notes": ["مفيش أي تعديل في app/", "الوركر ومشاريع تانية اتقرأوا فقط (GET) بدون أي تعديل"],
    }
    save(DATA / "gaps_report.json", report)
    print("counts", counts)
    print("before", json.dumps(before, ensure_ascii=False))
    print("after", json.dumps(after, ensure_ascii=False))


if __name__ == "__main__":
    main()
