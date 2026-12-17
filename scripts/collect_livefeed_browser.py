#!/usr/bin/env python3
"""collect_livefeed_browser.py — قنوات كل مباراة من live-feed.net بمتصفح حقيقي (Playwright).

- Chromium عادي (Playwright) بقياس موبايل 390×844، من غير هيدرز مخصوصة ولا طلبات API مباشرة.
- يفتح https://live-feed.net/tv-guide بهدوء، scroll عادي، ويستنى جافاسكريبت الموقع نفسه
  يكشف أسماء القنوات (بدل ••••••).
- جلسة واحدة لكل التشغيل: يبدأ بمباراة ريال أفيلا × ريال مدريد ويتأكد إنها 28،
  وبعدين يكمل باقي مباريات الصفحة بمهلات عشوائية قصيرة.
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

EXTRACT_JS = r"""
() => {
  const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
  const out = [];
  document.querySelectorAll('article.sch-match').forEach((art, idx) => {
    const teamEls = [...art.querySelectorAll('[data-i18n-en][data-i18n-ar]')].slice(0, 2);
    const teams = teamEls.map((el) => ({
      en: clean(el.getAttribute('data-i18n-en')),
      ar: clean(el.getAttribute('data-i18n-ar')),
    }));
    const attrs = {};
    for (const at of art.attributes) attrs[at.name] = at.value;
    const rows = [];
    art.querySelectorAll('.sch-ch-row').forEach((ch) => {
      const nmEl = ch.querySelector('.sch-chm')
        || ch.querySelector('.sch-ch-name strong')
        || ch.querySelector('.sch-ch-name');
      const name = clean(nmEl ? (nmEl.textContent || '') : '');
      const tokEl = ch.hasAttribute('data-chm') ? ch : ch.querySelector('[data-chm]');
      const token = tokEl ? tokEl.getAttribute('data-chm') : null;
      const commEl = ch.querySelector('.sch-ch-commentator');
      const commentator = clean(commEl ? commEl.textContent : '');
      const online = !!ch.querySelector('.sch-online-badge, .sch-channel-link-online, .sch-ch-online')
        || /sch-ch-online/.test(ch.className || '');
      const covs = [];
      ch.querySelectorAll('.sch-ch-coverage').forEach((cov) => {
        const sat = clean((cov.querySelector('.sch-ch-sat-name') || {}).textContent || '');
        const tp = clean((cov.querySelector('.sch-ch-tp') || {}).textContent || '');
        const modEl = cov.querySelector('.sch-ch-mod, .sch-ch-modulation, .sch-ch-standard');
        let mod = clean(modEl ? modEl.textContent : '');
        const txt = clean(cov.textContent || '');
        if (!mod) {
          const m = txt.match(/DVB-[A-Za-z0-9]+(?:\s*(?:8PSK|QPSK))?|(?:8PSK|QPSK)/i);
          if (m) mod = m[0];
        }
        if (sat || tp || mod) covs.push({ sat, tp, mod, text: txt });
      });
      if (!covs.length) {
        const sat = clean((ch.querySelector('.sch-ch-sat-name') || {}).textContent || '');
        const tp = clean((ch.querySelector('.sch-ch-tp') || {}).textContent || '');
        const tEl = ch.querySelector('.sch-ch-tp');
        let mod = '';
        if (tEl) {
          const m = clean(tEl.textContent || '').match(/DVB-[A-Za-z0-9]+(?:\s*(?:8PSK|QPSK))?|(?:8PSK|QPSK)/i);
          if (m) mod = m[0];
        }
        if (sat || tp || mod) covs.push({ sat, tp, mod, text: clean(ch.textContent || '') });
      }
      rows.push({ name, token, commentator, online, satellites: covs, text: clean(ch.textContent || '').slice(0, 500) });
    });
    out.push({
      index: idx,
      id: art.getAttribute('data-reveal-scope') || art.getAttribute('data-match-id') || String(idx),
      attrs, teams, rows,
      text: clean(art.textContent || '').slice(0, 6000),
    });
  });
  return out;
}
"""

NUDGE_JS = r"""
(idx) => {
  const art = document.querySelectorAll('article.sch-match')[idx];
  if (!art) return 'no-article';
  const clickable = [...art.querySelectorAll('button, [role="button"], a')];
  for (const el of clickable) {
    const t = (el.textContent || '').trim();
    const c = (el.className || '').toString();
    if (/قنوات|القنوات|قناة|channels?|show|more|toggle/i.test(t + ' ' + c) && !/يوتيوب|واتساب|تويتر|facebook|x\.com/i.test(c)) {
      try { el.click(); return 'clicked:' + t.slice(0, 30); } catch (e) {}
    }
  }
  return 'none';
}
"""


def log(*args):
    print(*args, flush=True)


def pause(a=1.0, b=2.5):
    time.sleep(random.uniform(a, b))


def is_masked(name):
    if not name:
        return True
    if "•" in name or "\u2022" in name:
        return True
    return bool(re.fullmatch(r"[.\s\u2022•]+", name))


def human_scroll(page, steps=4):
    for _ in range(steps):
        page.mouse.wheel(0, random.randint(180, 420))
        pause(0.4, 1.1)


def extract(page):
    return page.evaluate(EXTRACT_JS)


def masked_count(art):
    return sum(1 for r in art.get("rows", []) if is_masked(r.get("name")))


def all_names(art):
    return [r.get("name", "") for r in art.get("rows", [])]


def wait_reveal_page(page, timeout=110.0):
    start = time.time()
    nudged = set()
    last_count = -1
    while time.time() - start < timeout:
        data = extract(page)
        if not data:
            pause(1.5, 3.0)
            continue
        total_rows = sum(len(a.get("rows", [])) for a in data)
        masked = sum(masked_count(a) for a in data)
        if total_rows and masked == 0:
            return data
        if total_rows != last_count:
            log(f"reveal: rows={total_rows} masked={masked}")
            last_count = total_rows
        for a in data:
            idx = a["index"]
            if idx not in nudged and (not a.get("rows") or masked_count(a)):
                res = page.evaluate(NUDGE_JS, idx)
                if res.startswith("clicked"):
                    nudged.add(idx)
                    log("nudge", idx, res)
                    pause(2.0, 3.5)
        elapsed = time.time() - start
        if elapsed > 20 and not nudged:
            page.mouse.wheel(0, random.randint(200, 400))
        pause(2.0, 3.5)
        if int(elapsed) % 25 in range(0, 4):
            page.evaluate("() => window.scrollBy(0, -220)")
    return extract(page)


def wait_reveal_article(page, art_index, timeout=55.0):
    start = time.time()
    nudged = False
    while time.time() - start < timeout:
        data = extract(page)
        art = next((a for a in data if a["index"] == art_index), None)
        if art and art.get("rows") and masked_count(art) == 0:
            return art
        if not nudged and time.time() - start > 12:
            res = page.evaluate(NUDGE_JS, art_index)
            nudged = True
            if res.startswith("clicked"):
                log("nudge", art_index, res)
                pause(2.0, 3.5)
        pause(2.0, 3.2)
    data = extract(page)
    return next((a for a in data if a["index"] == art_index), None) or {"index": art_index, "rows": [], "teams": [], "attrs": {}, "text": ""}


def parse_tp(tp_text):
    out = {"frequency": None, "polarity": None, "symbol_rate": None}
    if not tp_text:
        return out
    m = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([VvHh])\s*(\d{4,5})", tp_text)
    if not m:
        m = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([VvHh])", tp_text)
        if not m:
            return out
        out["frequency"] = float(m.group(1)) if "." in m.group(1) else int(m.group(1))
        out["polarity"] = m.group(2).upper()
        return out
    out["frequency"] = float(m.group(1)) if "." in m.group(1) else int(m.group(1))
    out["polarity"] = m.group(2).upper()
    out["symbol_rate"] = int(m.group(3))
    return out


def norm_modulation(mod, tp_text=""):
    text = (mod or "") + " " + (tp_text or "")
    m = re.search(r"DVB-[A-Za-z0-9]+(?:\s*(?:8PSK|QPSK))?", text, re.I)
    if m:
        return m.group(0).strip().upper().replace("  ", " ")
    m2 = re.search(r"\b(8PSK|QPSK)\b", text, re.I)
    return m2.group(0).upper() if m2 else (mod.strip() or None)


def clean_text(value):
    return cl.clean_name(value) or ""


def build_match(art, offset, page_date):
    teams = art.get("teams") or []
    home_en = teams[0].get("en") if len(teams) > 0 else ""
    away_en = teams[1].get("en") if len(teams) > 1 else ""
    home_ar = teams[0].get("ar") if len(teams) > 0 else ""
    away_ar = teams[1].get("ar") if len(teams) > 1 else ""
    attrs = art.get("attrs", {})
    day = attrs.get("data-server-date", "")
    clock = attrs.get("data-server-time", "")
    kickoff = cl.kickoff_cairo(day, clock, offset) if (day and clock) else None
    channels = []
    for r in art.get("rows", []):
        name = clean_text(r.get("name"))
        if not name or is_masked(name):
            continue
        sats = []
        for cov in r.get("satellites") or []:
            sat = clean_text(cov.get("sat"))
            tp = clean_text(cov.get("tp"))
            mod = norm_modulation(cov.get("mod"), tp or cov.get("text"))
            parts = parse_tp(tp)
            if not (sat or tp or mod):
                continue
            sats.append({
                "sat": sat or None,
                "tp": tp or None,
                "frequency": parts["frequency"],
                "polarity": parts["polarity"],
                "symbol_rate": parts["symbol_rate"],
                "modulation": mod,
            })
        comm = clean_text(r.get("commentator"))
        online = bool(r.get("online"))
        first_sat = next((s for s in sats if s.get("sat") or s.get("tp")), None)
        channels.append({
            "name": name,
            "name_ar": cl.channel_ar_for(cl.bare_name(name)) or (name if cl.has_arabic(name) else None),
            "sat": (first_sat or {}).get("sat"),
            "freq": (first_sat or {}).get("tp"),
            "modulation": (first_sat or {}).get("modulation") or next((s.get("modulation") for s in sats if s.get("modulation")), None),
            "commentator": comm or None,
            "online": online,
            "satellites": sats,
        })
    return {
        "id": str(art.get("id")),
        "page_index": art.get("index"),
        "home": home_en,
        "away": away_en,
        "home_ar": home_ar,
        "away_ar": away_ar,
        "date": day or page_date or None,
        "kickoff": kickoff.isoformat() if kickoff else None,
        "channels_count": len(channels),
        "channels": channels,
        "masked_left": masked_count(art),
        "rows_in_dom": len(art.get("rows") or []),
    }


def slug_id(name):
    s = (name or "").lower().replace("+", "plus")
    s = re.sub(r"[^a-z0-9]+", "", s)
    return s or None


def fixture_channels_rows(lf_channels, match_commentator):
    """كل قناة على قمر = صف لوحده، من غير دمج."""
    rows = []
    for ch in lf_channels:
        name = ch.get("name") or ""
        bare = cl.bare_name(name) or name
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
        orientation = cl.row_matches_fixture(row, m)
        if orientation is None:
            continue
        gap = 9999
        try:
            if lf_dt is not None:
                mdt = dt.datetime.fromisoformat(m.get("kickoff"))
                gap = abs(int((mdt - lf_dt).total_seconds() / 60))
        except Exception:
            gap = 9999
        if gap > 300:
            continue
        cand = (gap, i, orientation)
        if best is None or cand < best:
            best = cand
    if best is None:
        return None, None
    return fixtures[best[1]], best[2]


def find_target(data, needle):
    needle_n = cl.norm_free(needle)
    for a in data:
        teams = a.get("teams") or []
        en = " ".join((t.get("en") or "") for t in teams)
        ar = " ".join((t.get("ar") or "") for t in teams)
        text = en + " " + ar
        if needle_n and needle_n in cl.norm_free(text):
            return a["index"]
        if needle.lower() in text.lower():
            return a["index"]
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--headed", action="store_true")
    ap.add_argument("--first", default=None)
    ap.add_argument("--expect", action="append", default=[])
    ap.add_argument("--reveal-timeout", type=float, default=110.0)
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
    all_arts = []

    with sync_playwright() as p:
        browser = p.chromium.launch(
            headless=not args.headed,
            args=["--disable-dev-shm-usage", "--no-sandbox"],
        )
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
        pause(3.0, 5.5)
        probe_js = """() => ({
          title: document.title, url: location.href,
          articles: document.querySelectorAll('article').length,
          sch: document.querySelectorAll('article.sch-match').length,
          chRows: document.querySelectorAll('.sch-ch-row').length,
          initial: (document.getElementById('initial') ? (document.getElementById('initial').textContent || '').length : 0),
          text: (document.body.innerText || '').replace(/\\s+/g, ' ').slice(0, 500),
          classes: [...new Set([...document.querySelectorAll('[class*="sch"]')].slice(0, 80).map(e => (e.className || '').toString()))].slice(0, 12)
        })"""
        loaded = False
        wstart = time.time()
        last_probe = 0
        while time.time() - wstart < 95:
            pr = page.evaluate(probe_js)
            if pr.get("sch", 0) > 0:
                loaded = True
                log("الصفحة فيها صفوف مباريات:", pr.get("sch"), "| chRows:", pr.get("chRows"), "| initial:", pr.get("initial"))
                break
            if time.time() - last_probe > 8:
                last_probe = time.time()
                log("probe:", json.dumps(pr, ensure_ascii=False)[:700])
            pause(1.8, 2.8)
        if not loaded:
            pr = page.evaluate(probe_js)
            log("الصفحة ما حمّلتش صفوف مباريات:", json.dumps(pr, ensure_ascii=False)[:1200])
            log("html_len", len(page.content()), "title", page.title())
            browser.close()
            return 1
        page_html = page.content()
        offset = cl.server_offset(page_html)
        page_date_m = re.search(r'data-server-date-value="([^"]+)"', page_html)
        page_date = page_date_m.group(1) if page_date_m else None
        log(f"الصفحة فتحت: offset=+{offset:g} page_date={page_date}")
        pause(1.5, 3.0)
        human_scroll(page, 3)
        page.evaluate("() => window.scrollTo(0, 0)")
        pause(1.0, 2.0)

        data = wait_reveal_page(page, timeout=args.reveal_timeout)
        log("مباريات في الصفحة:", len(data), "| rows:", sum(len(a.get("rows", [])) for a in data),
            "| masked:", sum(masked_count(a) for a in data))

        order = [a["index"] for a in data]
        first_idx = find_target(data, first_needle) if first_needle else find_target(data, "Real Ávila")
        if first_needle and first_idx is None:
            log("الأولى مش موجودة في الصفحة:", first_needle)
            log("الفرق:", [" x ".join((t.get("en") or "") for t in (a.get("teams") or [])) for a in data])
            browser.close()
            return 1
        if first_idx is not None and first_idx in order:
            order.remove(first_idx)
            order.insert(0, first_idx)

        for pos, idx in enumerate(order):
            art0 = next((a for a in data if a["index"] == idx), None)
            if art0 is None:
                continue
            page.evaluate("(idx) => { const a=document.querySelectorAll('article.sch-match')[idx]; if(a) a.scrollIntoView({block:'center'}); }", idx)
            pause(1.2, 2.4)
            if masked_count(art0) or not art0.get("rows"):
                art = wait_reveal_article(page, idx)
            else:
                art = art0
            lf = build_match(art, offset, page_date)
            lf["id"] = str(art.get("id"))
            fx_m, orient = match_fixture(lf, fixtures, used_fixtures)
            if fx_m is not None:
                used_fixtures.add(fixtures.index(fx_m))
                lf["game_id"] = fx_m.get("game_id")
                lf["fixture"] = f"{fx_m.get('home')} x {fx_m.get('away')}"
                lf["orientation"] = orient
            else:
                lf["game_id"] = None
                lf["fixture"] = None
            all_arts.append((art, lf))
            log(f"MATCH {pos + 1}/{len(order)}: {lf['home']} x {lf['away']} | channels={lf['channels_count']} "
                f"| rows={lf['rows_in_dom']} | masked={lf['masked_left']} | fixture={lf.get('fixture')} | id={lf['id']}")
            if idx == first_idx and first_expect is not None:
                ok = lf["channels_count"] == first_expect and lf["masked_left"] == 0
                log(f"VERIFY-FIRST {lf['home']} x {lf['away']}: channels={lf['channels_count']} "
                    f"expected={first_expect} masked={lf['masked_left']} -> {'OK' if ok else 'FAIL'}")
                if not ok:
                    log("أسماء القنوات:", all_names(art))
                    log("rows_in_dom:", lf["rows_in_dom"])
                    log("نص المباراة:", (art.get("text") or "")[:1500])
                    browser.close()
                    return 1
            pause(1.6, 3.8)

        try:
            browser.close()
        except Exception:
            pass

    verify_fail = False
    for needle, expected in expectations:
        hit = None
        for _, lf in all_arts:
            text = f"{lf['home']} {lf['away']} {lf.get('home_ar') or ''} {lf.get('away_ar') or ''}"
            if cl.norm_free(needle) in cl.norm_free(text) or needle.lower() in text.lower():
                hit = lf
                break
        if hit is None:
            log(f"VERIFY {needle}: NOT ON PAGE (expected {expected})")
            continue
        ok = hit["channels_count"] == expected and hit["masked_left"] == 0
        log(f"VERIFY {needle}: {hit['home']} x {hit['away']} channels={hit['channels_count']} "
            f"expected={expected} masked={hit['masked_left']} -> {'OK' if ok else 'FAIL'}")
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
    for art, lf in all_arts:
        out_matches.append({
            "id": lf["id"],
            "game_id": lf.get("game_id"),
            "home": lf["home"],
            "away": lf["away"],
            "home_ar": lf.get("home_ar"),
            "away_ar": lf.get("away_ar"),
            "teams": f"{lf['home']} x {lf['away']}",
            "date": lf.get("date"),
            "kickoff": lf.get("kickoff"),
            "channels_count": lf["channels_count"],
            "channels": lf["channels"],
        })
        report_rows.append({
            "match": f"{lf['home']} x {lf['away']}",
            "id": lf["id"],
            "channels": lf["channels_count"],
            "channel_rows": len(fixture_channels_rows(lf["channels"], None)),
            "masked_left": lf["masked_left"],
            "rows_in_dom": lf["rows_in_dom"],
            "matched": lf.get("fixture"),
            "game_id": lf.get("game_id"),
        })

    if not args.no_write:
        write_json(OUT, {
            "updated_at": now_iso,
            "source": URL,
            "page_date": page_date,
            "method": "playwright-chromium-mobile-single-session",
            "count": len(out_matches),
            "matches": out_matches,
        })

        merged = 0
        for art, lf in all_arts:
            fx_m = None
            if lf.get("game_id") is not None:
                fx_m = next((m for m in fixtures if m.get("game_id") == lf.get("game_id")), None)
            if fx_m is None:
                continue
            channels = lf.get("channels") or []
            if not channels:
                continue
            match_comm = fx_m.get("commentator") or fx_m.get("commentator_ar")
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
            fx_m.setdefault("livefeed", {})["source"] = SOURCE
            fx_m["livefeed"]["fetched_at"] = now_iso
            fx_m["livefeed"]["method"] = "browser-playwright"
            merged += 1
        fx_payload["channels_updated_at"] = now_z
        write_json(FIXTURES, fx_payload)

        write_json(REPORT, {
            "updated_at": now_iso,
            "source": URL,
            "page_date": page_date,
            "matches_on_page": len(out_matches),
            "merged_into_fixtures": merged,
            "rows": report_rows,
            "first_verified": ({"match": first_needle, "expected": first_expect} if first_expect is not None else None),
            "expectations": [{"needle": k, "expected": v} for k, v in expectations],
        })
        log("SUMMARY " + json.dumps({"matches": len(out_matches), "merged": merged,
                                      "first": (all_arts[0][1]["channels_count"] if all_arts else 0)}, ensure_ascii=False))
    else:
        log("SUMMARY " + json.dumps({"matches": len(out_matches), "merged": 0,
                                      "first": (all_arts[0][1]["channels_count"] if all_arts else 0)}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
