#!/usr/bin/env python3
"""collect_livefeed_browser.py — قنوات كل مباراة من live-feed.net بمتصفح حقيقي (Playwright).

- Chromium عادي (Playwright) بقياس موبايل 390×844، من غير هيدرز مخصوصة ولا طلبات API مباشرة.
- يفتح https://live-feed.net/tv-guide بهدوء، scroll عادي، ويضغط زرار «N channels» لكل مباراة
  عشان يفتح نافذة التفاصيل اللي جافاسكريبت الموقع نفسه كشف فيها أسماء القنوات والأقمار والترددات.
- جلسة واحدة لكل التشغيل، مهلات عشوائية قصيرة بين المباريات، وبيجمع النهاردة وبكرة (يومين).
- يبدأ بمباراة ريال أفيلا × ريال مدريد ويتأكد إنها 28 قبل ما يكمل.
- يحفظ docs/data/livefeed_channels.json ويدمج في docs/data/fixtures.json → channels[]
  من غير دمج: نفس القناة على قمرين = صفين.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import random
import re
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import collect_livefeed as cl  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA = ROOT / "docs" / "data"
FIXTURES = DATA / "fixtures.json"
OUT = DATA / "livefeed_channels.json"
REPORT = DATA / "livefeed_channels_report.json"
URL = "https://live-feed.net/tv-guide"
UA = ("Mozilla/5.0 (Linux; Android 11; SM-A515F) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
SOURCE = "live-feed.net/tv-guide"

SAT_RE = re.compile(r"^.+?\s+\d{1,2}\.\d[EW]$")
TP_RE = re.compile(r"^\d{4,5}(?:\.\d+)?\s+[VH]\s+\d{4,5}$")
ONLINE_WORDS = {"Online", "online", "أونلاين", "اونلاين", "منصة"}
MONTHS = {"Jan": 1, "Feb": 2, "Mar": 3, "Apr": 4, "May": 5, "Jun": 6,
          "Jul": 7, "Aug": 8, "Sep": 9, "Oct": 10, "Nov": 11, "Dec": 12}

LIST_JS = r"""
() => {
  const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
  const out = [];
  document.querySelectorAll('button.fixture-button').forEach((b, idx) => {
    const teams = [...b.querySelectorAll('.match-pair .club bdi')].map(e => clean(e.textContent));
    const tm = b.querySelector('time');
    const st = b.querySelector('.station bdi');
    const vo = b.querySelector('.voice bdi');
    out.push({
      idx,
      id: b.getAttribute('data-select-match') || String(idx),
      count: parseInt(b.getAttribute('data-channel-count') || '0', 10),
      teams,
      time: clean(tm ? tm.textContent : ''),
      station: clean(st ? st.textContent : ''),
      voice: clean(vo ? vo.textContent : ''),
      total_text: clean((b.querySelector('.channel-total') || {}).textContent || ''),
    });
  });
  return out;
}
"""


def log(*args):
    print(*args, flush=True)


def pause(a=1.0, b=2.5):
    time.sleep(random.uniform(a, b))


def parse_tp(tp_text):
    out = {"frequency": None, "polarity": None, "symbol_rate": None}
    if not tp_text:
        return out
    m = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([VvHh])\s*(\d{4,5})", tp_text)
    if not m:
        return out
    out["frequency"] = float(m.group(1)) if "." in m.group(1) else int(m.group(1))
    out["polarity"] = m.group(2).upper()
    out["symbol_rate"] = int(m.group(3))
    return out


def clean_text(value):
    return cl.clean_name(value) or ""


NAV_LABELS = ['Discover more', 'Do Not Sell or Share My Personal Information', 'More', 'Settings', 'settings', 'آخر 5 مباريات لكل فريق', 'آخر لقاءات جمعت الفريقين', 'أخبار', 'اتصل بنا', 'استكشف المدن', 'اشتر خرائط', 'اقرأ أخبار الرياضة', 'اقرأ أدلة السفر', 'اكتشاف المزيد', 'اكتشف الثقافة', 'الأخبار', 'الأندية', 'الأهداف', 'الإعدادات', 'الانتقالات', 'البث المباشر', 'الترتيب', 'الرئيسية', 'الفيديوهات', 'المباريات', 'النقاط', 'انتقالات', 'ترتيب', 'تعادل', 'فاز', 'فيديوهات', 'مباريات', 'من اليمين: آخر مباراة · اضغط على الحرف لعرض التفاصيل', 'من نحن']

def is_nav_label(value):
    text = (value or "").strip()
    if not text:
        return True
    if text in NAV_LABELS or text.lower() in {x.lower() for x in NAV_LABELS}:
        return True
    if len(text) <= 1:
        return True
    if all(ch.isdigit() or ch in " .-/" for ch in text):
        return True
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        return True
    if "·" in text or len(text) > 60:
        return True
    if text.startswith("تقام مباراة"):
        return True
    return False

def parse_dialog(text, expected_total=None):
    """يستخرج القنوات من نص نافذة التفاصيل (dialog.guide-detail) اللي الموقع كشف أسماءها."""
    lines = [l.strip() for l in (text or "").splitlines() if l.strip()]
    start = None
    total = None
    for i, line in enumerate(lines):
        m = re.match(r"^(?:TV channels|القنوات)\s*[·:]\s*(\d+)", line, re.I)
        if m:
            start = i + 1
            total = int(m.group(1))
            break
    if start is None:
        return [], None
    channels = []
    cur = None
    coverage_seen = False
    i = start
    while i < len(lines):
        line = lines[i]
        if re.match(r"^(Close|إغلاق)$", line, re.I):
            break
        if TP_RE.match(line):
            if cur is not None and cur["satellites"] and cur["satellites"][-1].get("tp") is None:
                sat = cur["satellites"][-1]
                sat["tp"] = line
                parts = parse_tp(line)
                sat["frequency"] = parts["frequency"]
                sat["polarity"] = parts["polarity"]
                sat["symbol_rate"] = parts["symbol_rate"]
                sat["modulation"] = None
            coverage_seen = True
            i += 1
            continue
        if SAT_RE.match(line):
            if cur is not None:
                cur["satellites"].append({
                    "sat": clean_text(line), "tp": None, "frequency": None,
                    "polarity": None, "symbol_rate": None, "modulation": None,
                })
            coverage_seen = True
            i += 1
            continue
        if line in ONLINE_WORDS:
            if cur is not None:
                cur["online"] = True
            coverage_seen = True
            i += 1
            continue
        if cur is None:
            cur = {"name": clean_text(line), "commentator": None, "online": False, "satellites": []}
            channels.append(cur)
            coverage_seen = False
        else:
            nxt = lines[i + 1] if i + 1 < len(lines) else ""
            if (not coverage_seen and cur.get("commentator") is None
                    and (SAT_RE.match(nxt) or TP_RE.match(nxt) or nxt in ONLINE_WORDS)):
                cur["commentator"] = clean_text(line) or None
            else:
                cur = {"name": clean_text(line), "commentator": None, "online": False, "satellites": []}
                channels.append(cur)
                coverage_seen = False
        i += 1
    out = []
    for c in channels:
        if not c.get("name") or c["name"] in ONLINE_WORDS or "Loading channels" in c["name"]:
            continue
        if is_nav_label(c["name"]) or is_nav_label(c.get("commentator")):
            continue
        sats = []
        for s in c.get("satellites") or []:
            if not (s.get("sat") or s.get("tp")):
                continue
            sats.append(s)
        first = next((s for s in sats if s.get("sat") or s.get("tp")), None)
        out.append({
            "name": c["name"],
            "name_ar": cl.channel_ar_for(cl.bare_name(c["name"])) or (c["name"] if cl.has_arabic(c["name"]) else None),
            "sat": (first or {}).get("sat"),
            "freq": (first or {}).get("tp"),
            "modulation": None,
            "commentator": c.get("commentator"),
            "online": bool(c.get("online")) or (not sats),
            "satellites": sats,
        })
    return out, total


def parse_dialog_meta(text):
    flat = re.sub(r"\s+", " ", text or "")
    m = re.search(r"Kickoff\s+(\d{1,2}:\d{2})\s*·\s*\w+\s+(\d{1,2})\s+(\w{3})", flat)
    if not m:
        return None, None
    clock = m.group(1)
    day = int(m.group(2))
    mon = MONTHS.get(m.group(3)[:3].title())
    if not mon:
        return None, None
    now = dt.datetime.now(dt.timezone.utc)
    year = now.year
    if mon < now.month - 6:
        year += 1
    date_iso = f"{year:04d}-{mon:02d}-{day:02d}"
    kick = cl.kickoff_cairo(date_iso, clock, 3.0)
    return date_iso, (kick.isoformat() if kick else None)


def norm_side(value):
    if not value:
        return ""
    return cl.norm_free(value)


def side_ok(site_name, fx_name):
    a, b = norm_side(site_name), norm_side(fx_name)
    if not a or not b:
        return False
    if a == b:
        return True
    if len(a) >= 3 and len(b) >= 3 and (a in b or b in a):
        return True
    ta = [t for t in a.split() if t not in {"fc", "cf", "sc", "cd", "club", "the", "of"}]
    tb = [t for t in b.split() if t not in {"fc", "cf", "sc", "cd", "club", "the", "of"}]
    if ta and tb and set(ta) & set(tb):
        return True
    return False


def match_fixture(lf, fixtures, used):
    row = {"home": lf["home"], "away": lf["away"], "home_ar": lf.get("home_ar"), "away_ar": lf.get("away_ar")}
    lf_dt = None
    try:
        lf_dt = dt.datetime.fromisoformat(lf["kickoff"]) if lf.get("kickoff") else None
    except Exception:
        lf_dt = None
    best = None
    for i, m in enumerate(fixtures):
        if i in used:
            continue
        orient = cl.row_matches_fixture(row, m)
        if orient is None:
            same = side_ok(lf["home"], m.get("home")) and side_ok(lf["away"], m.get("away"))
            swap = side_ok(lf["home"], m.get("away")) and side_ok(lf["away"], m.get("home"))
            if not same and not swap:
                same = side_ok(lf.get("home_ar"), m.get("home_ar")) and side_ok(lf.get("away_ar"), m.get("away_ar"))
                if not same:
                    continue
            orient = "same" if same else "swapped"
        gap = 9999
        try:
            if lf_dt is not None:
                mdt = dt.datetime.fromisoformat(m.get("kickoff"))
                gap = abs(int((mdt - lf_dt).total_seconds() / 60))
        except Exception:
            gap = 9999
        if gap > 300:
            continue
        cand = (gap, i, orient)
        if best is None or cand < best:
            best = cand
    if best is None:
        return None, None
    return fixtures[best[1]], best[2]


def slug_id(name):
    s = (name or "").lower().replace("+", "plus")
    s = re.sub(r"[^a-z0-9]+", "", s)
    return s or None


def fixture_channels_rows(lf_channels, match_commentator):
    rows = []
    for ch in lf_channels:
        name = ch.get("name") or ""
        bare = cl.bare_name(name) or name
        if is_nav_label(bare) or is_nav_label(name):
            continue
        online = bool(ch.get("online")) or cl.is_platform({"name": name, "online": bool(ch.get("online"))})
        name_ar = cl.channel_ar_for(bare) or (cl.platform_ar_for(name) if online else None) or (bare if cl.has_arabic(bare) else None)
        comm = ch.get("commentator") or match_commentator
        sats = ch.get("satellites") or []
        base = {
            "name": bare,
            "name_ar": name_ar,
            "name_en": bare,
            "channel_id": slug_id(bare),
            "platform": None,
            "commentator": comm,
            "kind": "app" if online else "tv",
            "online": online,
            "sources": [SOURCE],
        }
        if not sats:
            row = dict(base)
            row["satellites"] = []
            rows.append(row)
            continue
        for sat in sats:
            entry = {
                "sat": sat.get("sat"),
                "tp": sat.get("tp"),
                "satellite": sat.get("sat"),
                "frequency": sat.get("frequency"),
                "polarity": sat.get("polarity"),
                "symbol_rate": sat.get("symbol_rate"),
                "modulation": sat.get("modulation"),
            }
            row = dict(base)
            row["satellites"] = [entry]
            rows.append(row)
    return rows


def write_json(path, payload):
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")


def read_dialog(page):
    try:
        page.wait_for_selector("dialog.guide-detail", state="visible", timeout=12000)
    except Exception:
        return ""
    start = time.time()
    text = ""
    while time.time() - start < 30:
        try:
            text = page.locator("dialog.guide-detail").inner_text()
        except Exception:
            text = ""
        if "Loading channels" not in text:
            chans, total = parse_dialog(text, 0)
            if total is not None and (total == 0 or len(chans) == total):
                break
        pause(0.8, 1.5)
    return text


def close_dialog(page):
    try:
        page.keyboard.press("Escape")
        pause(0.4, 0.8)
        dlg = page.locator("dialog.guide-detail")
        if dlg.count() and dlg.first.is_visible():
            page.locator("dialog.guide-detail .close, dialog.guide-detail button:has-text('Close')").first.click()
            pause(0.4, 0.8)
    except Exception:
        pass


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--headed", action="store_true")
    ap.add_argument("--first", default=None)
    ap.add_argument("--expect", action="append", default=[])
    ap.add_argument("--no-write", action="store_true")
    args = ap.parse_args()

    first_needle, first_expect = None, None
    if args.first:
        if "=" in args.first:
            first_needle, n = args.first.rsplit("=", 1)
            first_expect = int(n.strip())
        else:
            first_needle = args.first
    expectations = []
    for item in args.expect:
        if "=" not in item:
            continue
        k, v = item.rsplit("=", 1)
        try:
            expectations.append((k.strip(), int(v.strip())))
        except ValueError:
            pass

    try:
        from playwright.sync_api import sync_playwright
    except Exception as err:
        log("playwright مش متثبت:", err)
        return 2

    fx_payload = json.loads(FIXTURES.read_text(encoding="utf-8"))
    fixtures = fx_payload.get("matches") or []
    used_fixtures = set()
    collected = []

    with sync_playwright() as p:
        browser = p.chromium.launch(headless=not args.headed, args=["--disable-dev-shm-usage", "--no-sandbox"])
        context = browser.new_context(
            viewport={"width": 390, "height": 844},
            device_scale_factor=2,
            is_mobile=True,
            has_touch=True,
            locale="ar-EG",
            timezone_id="Africa/Cairo",
            user_agent=UA,
        )
        context.set_default_timeout(45000)
        page = context.new_page()
        log("فتح الصفحة:", URL)
        page.goto(URL, wait_until="domcontentloaded", timeout=90000)
        pause(3.0, 5.0)
        try:
            page.wait_for_selector("button.fixture-button", state="attached", timeout=60000)
        except Exception as err:
            log("الصفحة ما حمّلتش زراير المباريات:", err)
            browser.close()
            return 1
        log("الصفحة فتحت")
        pause(1.0, 2.0)
        page.mouse.wheel(0, 420)
        pause(1.0, 1.8)
        page.evaluate("() => window.scrollTo(0, 0)")
        pause(0.8, 1.4)

        day_labels = page.evaluate("""() => {
          const btns = [...document.querySelectorAll('button')];
          return btns.map(b => (b.innerText || '').trim())
            .filter(t => /^(Mon|Tue|Wed|Thu|Fri|Sat|Sun)\\s+\\d{1,2}\\s+\\w{3}$/.test(t));
        }""")
        log("الأيام في الصفحة:", day_labels)
        if not day_labels:
            day_labels = ["Thu 17 Dec"]
        days = day_labels[:2]

        first_done = False
        for day_label in days:
            if first_done:
                res = page.evaluate("""(label) => {
                  const b = [...document.querySelectorAll('button')].find(x => (x.innerText || '').trim() === label);
                  if (b) { b.click(); return true; }
                  return false;
                }""", day_label)
                log("تبويب اليوم:", day_label, res)
                pause(2.0, 3.0)
                try:
                    page.wait_for_selector("button.fixture-button", state="attached", timeout=20000)
                except Exception:
                    pass
                pause(1.0, 2.0)
            for _ in range(3):
                page.mouse.wheel(0, random.randint(250, 420))
                pause(0.4, 1.0)
            page.evaluate("() => window.scrollTo(0, 0)")
            pause(0.8, 1.5)

            items = page.evaluate(LIST_JS)
            log(f"يوم {day_label}: {len(items)} مباراة")
            if not items:
                continue

            order = [it["idx"] for it in items]
            target_idx = None
            if not first_done:
                needle = first_needle or "Real Ávila"
                nn = cl.norm_free(needle)
                for it in items:
                    joined = " ".join(it.get("teams") or [])
                    if (nn and nn in cl.norm_free(joined)) or needle.lower() in joined.lower():
                        target_idx = it["idx"]
                        break
                if first_needle and target_idx is None:
                    log("الأولى مش موجودة:", first_needle, "| الفرق:", [" / ".join(x["teams"]) for x in items])
                    browser.close()
                    return 1
                if target_idx is not None:
                    order.remove(target_idx)
                    order.insert(0, target_idx)

            for pos, idx in enumerate(order):
                it = next((x for x in items if x["idx"] == idx), None)
                if it is None:
                    continue
                match_id = it["id"]
                sel = f'button.fixture-button[data-select-match="{match_id}"]'
                loc = page.locator(sel).first
                try:
                    loc.scroll_into_view_if_needed(timeout=8000)
                except Exception:
                    page.evaluate("(mid) => { const b=document.querySelector(`button.fixture-button[data-select-match=\"${mid}\"]`); if(b) b.scrollIntoView({block:'center'}); }", match_id)
                pause(1.2, 2.4)
                try:
                    loc.click(timeout=8000)
                except Exception:
                    page.evaluate("(mid) => { const b=document.querySelector(`button.fixture-button[data-select-match=\"${mid}\"]`); if(b) b.click(); }", match_id)
                text = read_dialog(page)
                close_dialog(page)
                channels, detail_count = parse_dialog(text, it["count"])
                date_iso, kickoff = parse_dialog_meta(text)
                teams = it.get("teams") or ["", ""]
                home = teams[0] if len(teams) > 0 else ""
                away = teams[1] if len(teams) > 1 else ""
                lf = {
                    "id": f"{date_iso or day_label}:{match_id}",
                    "match_id": match_id,
                    "home": home,
                    "away": away,
                    "home_ar": None,
                    "away_ar": None,
                    "date": date_iso,
                    "time_riyadh": it.get("time"),
                    "kickoff": kickoff,
                    "primary_channel": it.get("station"),
                    "primary_commentator": it.get("voice"),
                    "list_count": it.get("count"),
                    "detail_count": detail_count,
                    "channels_count": len(channels),
                    "channels": channels,
                }
                fx_m, orient = match_fixture(lf, fixtures, used_fixtures)
                if fx_m is not None:
                    used_fixtures.add(fixtures.index(fx_m))
                    lf["game_id"] = fx_m.get("game_id")
                    lf["fixture"] = f"{fx_m.get('home')} x {fx_m.get('away')}"
                    lf["orientation"] = orient
                else:
                    lf["game_id"] = None
                    lf["fixture"] = None
                lf["day_label"] = day_label
                collected.append(lf)
                log(f"MATCH {day_label} {pos + 1}/{len(order)}: {home} x {away} | channels={len(channels)} "
                    f"| list={it.get('count')} detail={detail_count} | fixture={lf.get('fixture')} | id={lf['id']}")

                if not first_done and idx == target_idx:
                    exp = first_expect if first_expect is not None else it.get("count")
                    ok = len(channels) == exp and (detail_count in (None, exp))
                    log(f"VERIFY-FIRST {home} x {away}: channels={len(channels)} expected={exp} "
                        f"list={it.get('count')} detail={detail_count} -> {'OK' if ok else 'FAIL'}")
                    if not ok:
                        log("أسماء القنوات:", [c["name"] for c in channels])
                        log("DIALOG_TEXT:", (text or "")[:1800])
                        browser.close()
                        return 1
                    first_done = True
                pause(1.4, 3.2)
            first_done = True

        try:
            browser.close()
        except Exception:
            pass

    verify_fail = False
    for needle, expected in expectations:
        hit = None
        nn = cl.norm_free(needle)
        for lf in collected:
            text = f"{lf['home']} {lf['away']} {lf.get('home_ar') or ''} {lf.get('away_ar') or ''}"
            if (nn and nn in cl.norm_free(text)) or needle.lower() in text.lower():
                hit = lf
                break
        if hit is None:
            log(f"VERIFY {needle}: NOT ON PAGE (expected {expected})")
            continue
        ok = hit["channels_count"] == expected
        log(f"VERIFY {needle}: {hit['home']} x {hit['away']} channels={hit['channels_count']} "
            f"expected={expected} list={hit.get('list_count')} -> {'OK' if ok else 'FAIL'}")
        if not ok:
            verify_fail = True
    if verify_fail:
        log("في عدد مش مطابق — مش هيتكتب حاجة")
        return 1

    now = dt.datetime.now(dt.timezone.utc)
    now_iso = now.isoformat()
    now_z = now.strftime("%Y-%m-%dT%H:%M:%SZ")

    out_matches = []
    report_rows = []
    for lf in collected:
        out_matches.append({
            "id": lf["id"],
            "game_id": lf.get("game_id"),
            "home": lf["home"],
            "away": lf["away"],
            "teams": f"{lf['home']} x {lf['away']}",
            "date": lf.get("date"),
            "day_label": lf.get("day_label"),
            "kickoff": lf.get("kickoff"),
            "primary_channel": lf.get("primary_channel"),
            "primary_commentator": lf.get("primary_commentator"),
            "channels_count": lf["channels_count"],
            "channels": lf["channels"],
        })
        report_rows.append({
            "match": f"{lf['home']} x {lf['away']}",
            "day": lf.get("day_label"),
            "id": lf["id"],
            "channels": lf["channels_count"],
            "channel_rows": len(fixture_channels_rows(lf["channels"], None)),
            "list_count": lf.get("list_count"),
            "detail_count": lf.get("detail_count"),
            "matched": lf.get("fixture"),
            "game_id": lf.get("game_id"),
        })

    merged = 0
    if not args.no_write:
        write_json(OUT, {
            "updated_at": now_iso,
            "source": URL,
            "method": "playwright-chromium-mobile-single-session",
            "days": days,
            "count": len(out_matches),
            "matches": out_matches,
        })

        for lf in collected:
            fx_m = None
            if lf.get("game_id") is not None:
                fx_m = next((m for m in fixtures if m.get("game_id") == lf.get("game_id")), None)
            if fx_m is None:
                continue
            channels = lf.get("channels") or []
            if not channels:
                continue
            match_comm = lf.get("primary_commentator") or fx_m.get("commentator") or fx_m.get("commentator_ar")
            comm_names = []
            for c in channels:
                c_comm = c.get("commentator")
                if c_comm and c_comm not in comm_names:
                    comm_names.append(c_comm)
            if match_comm and match_comm not in comm_names:
                comm_names.insert(0, match_comm)
            fx_m["channels"] = fixture_channels_rows(channels, match_comm)
            fx_m["livefeed_channels"] = [{
                "name": c.get("name"),
                "name_ar": c.get("name_ar"),
                "name_en": cl.bare_name(c.get("name")) or c.get("name"),
                "online": bool(c.get("online")),
                "commentator": c.get("commentator"),
                "satellites": [{"sat": s.get("sat"), "tp": s.get("tp")} for s in (c.get("satellites") or [])],
            } for c in channels]
            fx_m["livefeed_channels_count"] = len(channels)
            fx_m["channels_updated_at"] = now_z
            if comm_names:
                fx_m["commentators"] = comm_names
                if not fx_m.get("commentator"):
                    fx_m["commentator"] = comm_names[0]
                if not fx_m.get("commentator_ar"):
                    fx_m["commentator_ar"] = comm_names[0]
            if not fx_m.get("channel") and lf.get("primary_channel"):
                fx_m["channel"] = lf.get("primary_channel")
            fx_m.setdefault("livefeed", {})["source"] = SOURCE
            fx_m["livefeed"]["fetched_at"] = now_iso
            fx_m["livefeed"]["method"] = "browser-playwright"
            merged += 1
        fx_payload["channels_updated_at"] = now_z
        write_json(FIXTURES, fx_payload)

        write_json(REPORT, {
            "updated_at": now_iso,
            "source": URL,
            "days": days,
            "matches_on_page": len(out_matches),
            "merged_into_fixtures": merged,
            "rows": report_rows,
        })

    log("SUMMARY " + json.dumps({
        "matches": len(out_matches),
        "merged": merged if not args.no_write else 0,
        "days": days,
        "first": (collected[0]["channels_count"] if collected else 0),
    }, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
