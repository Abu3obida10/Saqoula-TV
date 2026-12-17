import json, os, re, sys, time, datetime as dt, pathlib, unicodedata
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path.cwd()
DATA = ROOT / "docs" / "data"
URL = "https://live-feed.net/tv-guide"
UA = ("Mozilla/5.0 (Linux; Android 11; SM-A515F) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
CAIRO = dt.timezone(dt.timedelta(hours=2))
SOURCE = "live-feed.net/tv-guide"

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
    });
  });
  return out;
}
"""

SAT_RE = re.compile(r"^.+\s+\d{1,2}\.\d[EW]$")
TP_RE = re.compile(r"^\d{4,5}(?:\.\d+)?\s+[VH]\s+\d{4,5}$")
ONLINE_WORDS = {"Online", "online", "أونلاين", "اونلاين", "منصة"}
MONTHS = {"Jan":1,"Feb":2,"Mar":3,"Apr":4,"May":5,"Jun":6,"Jul":7,"Aug":8,"Sep":9,"Oct":10,"Nov":11,"Dec":12}
NAV = {'Close','إغلاق','More','المزيد'}

def nclean(s):
    return re.sub(r"\s+", " ", (s or "").replace("\u200f","").replace("\u200e","")).strip()

def norm(s):
    s = unicodedata.normalize("NFKD", s or "")
    s = "".join(ch for ch in s if not unicodedata.combining(ch))
    s = re.sub(r"[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]", "", s).lower()
    s = s.replace("أ","ا").replace("إ","ا").replace("آ","ا").replace("ى","ي").replace("ة","ه")
    s = re.sub(r"[^a-z0-9\u0600-\u06ff]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()

STOP = {"fc","cf","sc","cd","club","the","of","ال","نادي","فريق"}

def toks(v):
    return {w for w in norm(v).split() if w and w not in STOP and len(w) > 1}

def side_ok(a, b):
    aa, bb = norm(a), norm(b)
    if not aa or not bb: return False
    if aa == bb: return True
    ta, tb = toks(a), toks(b)
    if ta and tb:
        inter = ta & tb
        if inter and (len(inter)/min(len(ta), len(tb)) >= 0.6 or any(len(w) >= 5 for w in inter)):
            return True
    if len(aa) >= 4 and len(bb) >= 4 and (aa in bb or bb in aa): return True
    return False

def parse_tp(tp):
    out = {"frequency": None, "polarity": None, "symbol_rate": None}
    m = re.search(r"(\d{4,5}(?:\.\d+)?)\s*([VvHh])\s*(\d{4,5})", tp or "")
    if m:
        f = float(m.group(1)); out["frequency"] = int(f) if f.is_integer() else f
        out["polarity"] = m.group(2).upper(); out["symbol_rate"] = int(m.group(3))
    return out

def is_nav(s):
    t = (s or "").strip()
    if not t or t in NAV or len(t) <= 1: return True
    if all(ch.isdigit() or ch in " .-/" for ch in t): return True
    if "تقام مباريات" in t: return True
    return False

def parse_dialog(text):
    lines = [l.strip() for l in (text or "").splitlines() if l.strip()]
    start = None
    for i, line in enumerate(lines):
        if re.match(r"^(?:TV channels|القنوات)\s*[·:]?\s*(\d+)", line, re.I):
            start = i + 1; break
    if start is None:
        return []
    channels = []
    cur = None
    i = start
    while i < len(lines):
        line = lines[i]
        if line in ("Close", "إغلاق") or re.match(r"^(Close|إغلاق)$", line, re.I):
            break
        if TP_RE.match(line):
            if cur is not None and cur["satellites"] and cur["satellites"][-1].get("tp") is None:
                sat = cur["satellites"][-1]
                sat["tp"] = line; sat.update(parse_tp(line))
            i += 1; continue
        if SAT_RE.match(line):
            if cur is not None:
                cur["satellites"].append({"sat": nclean(line), "tp": None, "frequency": None, "polarity": None, "symbol_rate": None, "modulation": None})
            i += 1; continue
        if line in ONLINE_WORDS:
            if cur is not None: cur["online"] = True
            i += 1; continue
        if cur is None:
            cur = {"name": nclean(line), "commentator": None, "online": False, "satellites": []}
            channels.append(cur)
        else:
            nxt = lines[i+1] if i+1 < len(lines) else ""
            if cur.get("commentator") is None and not cur["satellites"] and (SAT_RE.match(nxt) or TP_RE.match(nxt) or nxt in ONLINE_WORDS):
                cur["commentator"] = nclean(line) or None
            else:
                cur = {"name": nclean(line), "commentator": None, "online": False, "satellites": []}
                channels.append(cur)
        i += 1
    out = []
    for c in channels:
        if not c["name"] or is_nav(c["name"]): continue
        if c["commentator"] and is_nav(c["commentator"]): c["commentator"] = None
        sats = [s for s in c["satellites"] if s.get("sat") or s.get("tp")]
        out.append({"name": c["name"], "commentator": c["commentator"], "online": c["online"], "satellites": sats})
    return out

def read_dialog(page):
    try:
        page.wait_for_selector("dialog.guide-detail", state="visible", timeout=12000)
    except Exception:
        return ""
    start = time.time(); text = ""
    while time.time() - start < 25:
        try: text = page.locator("dialog.guide-detail").inner_text()
        except Exception: text = ""
        if "Loading channels" not in text:
            lines = [l.strip() for l in text.splitlines() if l.strip()]
            tv = None
            for l in lines:
                m = re.match(r"^(?:TV channels|القنوات)\s*[·:]?\s*(\d+)", l, re.I)
                if m: tv = int(m.group(1)); break
            if tv is not None:
                chans = parse_dialog(text)
                if len(chans) == tv or tv == 0 or len(chans) >= tv:
                    break
            elif time.time() - start > 6 and parse_dialog(text):
                break
        time.sleep(0.6)
    return text

def close_dialog(page):
    try:
        page.keyboard.press("Escape"); time.sleep(0.4)
        dlg = page.locator("dialog.guide-detail")
        if dlg.count() and dlg.first.is_visible():
            btn = page.locator("dialog.guide-detail .close, dialog.guide-detail button:has-text('Close')").first
            if btn.count(): btn.click()
            time.sleep(0.4)
    except Exception:
        pass

CHANNEL_AR = {
    "thmanyah 1": "ثمنية 1", "thmanyah 2": "ثمنية 2", "thmanyah 3": "ثمنية 3",
    "thmanyah app": "تطبيق ثمانية", "thmanyah": "ثمانية",
    "mbc shahid": "شاهد", "mbc action": "MBC Action",
    "bein sport 1": "beIN SPORTS 1", "bein sport 2": "beIN SPORTS 2", "bein sport 3": "beIN SPORTS 3",
    "bein sport 4": "beIN SPORTS 4", "bein sport 5": "beIN SPORTS 5", "bein sport 6": "beIN SPORTS 6",
    "bein sport 7": "beIN SPORTS 7", "bein sport 8": "beIN SPORTS 8", "bein sport 9": "beIN SPORTS 9",
    "bein sports 1": "beIN SPORTS 1", "bein sports 2": "beIN SPORTS 2", "bein sports 3": "beIN SPORTS 3",
    "bein sports 4": "beIN SPORTS 4", "bein sports 5": "beIN SPORTS 5", "bein sports 6": "beIN SPORTS 6",
    "bein sports 7": "beIN SPORTS 7", "bein sports 8": "beIN SPORTS 8", "bein sports 9": "beIN SPORTS 9",
    "bein sport premium 1": "beIN SPORTS Premium 1", "bein sport premium 2": "beIN SPORTS Premium 2",
    "bein sport premium 3": "beIN SPORTS Premium 3",
    "on sport 1": "ON Sport", "on sport 2": "ON Sport 2", "on sport max": "ON Sport MAX",
    "ssc 1": "SSC 1", "ssc 2": "SSC 2", "ssc 3": "SSC 3", "ssc 4": "SSC 4", "ssc 5": "SSC 5",
    "ssc extra 1": "SSC Extra 1", "ssc extra 2": "SSC Extra 2", "ssc extra 3": "SSC Extra 3",
    "ad sport 1": "أبوظبي الرياضية 1", "ad sport 2": "أبوظبي الرياضية 2",
    "dubai sport 1": "دبي الرياضية 1", "dubai sport 2": "دبي الرياضية 2",
    "sharjah sport": "الشارقة الرياضية", "alkass one": "الكأس One", "alkass two": "الكأس Two",
}
def channel_ar_for(name):
    k = norm(name)
    if k in CHANNEL_AR: return CHANNEL_AR[k]
    if has_ar(name): return nclean(name)
    return None
def canon(name):
    s = norm(channel_ar_for(name) or name).replace(" ", "")
    s = s.replace("سبورتس", "سبورت").replace("bein sports", "bein sport")
    return s

def slug(name):
    s = norm(name).replace(" ", "")
    return s or None

def has_ar(s):
    return bool(re.search(r"[\u0600-\u06ff]", s or ""))

def parse_day_label(lbl):
    m = re.match(r"^(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun)\s+(\d{1,2})\s+([A-Za-z]{3})$", lbl.strip())
    if not m: return None
    mon = MONTHS.get(m.group(2)[:3].title())
    if not mon: return None
    return dt.date(2026, mon, int(m.group(1)))

def main():
    up_path = DATA / "fixtures_upcoming.json"
    fx_path = DATA / "fixtures.json"
    out_path = DATA / "livefeed_channels.json"
    rep_path = DATA / "livefeed_channels_report.json"
    up = json.loads(up_path.read_text(encoding="utf-8"))
    fx = json.loads(fx_path.read_text(encoding="utf-8"))
    up_rows = up.get("matches") or []
    fx_rows = fx.get("matches") or []
    rows = [r for r in up_rows if "2026-12-18" <= (r.get("kickoff") or "")[:10] <= "2026-12-24"]
    used = set()
    collected = []

    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True, args=["--disable-dev-shm-usage","--no-sandbox"])
        ctx = browser.new_context(viewport={"width":390,"height":844}, device_scale_factor=2, is_mobile=True, has_touch=True, locale="en-US", timezone_id="Asia/Riyadh", user_agent=UA)
        ctx.set_default_timeout(45000)
        page = ctx.new_page()
        print("open", URL, flush=True)
        page.goto(URL, wait_until="domcontentloaded", timeout=90000)
        time.sleep(4)
        page.wait_for_selector("button.fixture-button", state="attached", timeout=60000)
        day_labels = page.evaluate("""() => [...document.querySelectorAll('button')].map(b => (b.innerText||'').trim())
            .filter(t => /^(Mon|Tue|Wed|Thu|Fri|Sat|Sun)\\s+\\d{1,2}\\s+\\w{3}$/.test(t))""")
        print("days on page:", day_labels, flush=True)
        first = True
        for day_label in day_labels:
            if not first:
                ok = page.evaluate("""(label) => { const b=[...document.querySelectorAll('button')].find(x => (x.innerText||'').trim() === label); if (b) { b.click(); return true; } return false; }""", day_label)
                print("click day", day_label, ok, flush=True)
                time.sleep(2.5)
                page.wait_for_selector("button.fixture-button", state="attached", timeout=30000)
                time.sleep(1.0)
            first = False
            for _ in range(3):
                page.mouse.wheel(0, 400); time.sleep(0.5)
            page.evaluate("() => window.scrollTo(0,0)"); time.sleep(0.7)
            items = page.evaluate(LIST_JS)
            print(f"day {day_label}: {len(items)} items", flush=True)
            day_date = parse_day_label(day_label)
            for it in items:
                teams = it.get("teams") or []
                if len(teams) < 2: continue
                home, away = teams[0], teams[1]
                cand = []
                for ri, r in enumerate(rows):
                    if ri in used: continue
                    kd = (r.get("kickoff") or "")[:10]
                    if day_date:
                        kd_date = dt.date.fromisoformat(kd)
                        if abs((kd_date - day_date).days) > 1: continue
                    same = side_ok(home, r.get("home")) and side_ok(away, r.get("away"))
                    swap = side_ok(home, r.get("away")) and side_ok(away, r.get("home"))
                    if not (same or swap): continue
                    gap = 9999
                    try:
                        hh, mm = [int(x) for x in it["time"].split(":")[:2]]
                        fk = r.get("kickoff") or ""
                        fhh, fmm = [int(x) for x in fk[11:16].split(":")]
                        item_min = hh*60+mm; fx_min = (fhh*60+fmm+60) % 1440
                        gap = abs(item_min - fx_min)
                        gap = min(gap, 1440-gap)
                    except Exception:
                        pass
                    cand.append((gap, ri, "same" if same else "swapped", r))
                if not cand: continue
                cand.sort(key=lambda x: x[0])
                gap, ri, orient, r = cand[0]
                if gap > 300: continue
                used.add(ri)
                match_id = it.get("id")
                sel = f'button.fixture-button[data-select-match="{match_id}"]'
                chans = []
                try:
                    loc = page.locator(sel).first
                    try: loc.scroll_into_view_if_needed(timeout=8000)
                    except Exception: pass
                    time.sleep(0.8)
                    try: loc.click(timeout=8000)
                    except Exception:
                        page.evaluate("""(mid) => { const b=document.querySelector(`button.fixture-button[data-select-match="${mid}"]`); if (b) b.click(); }""", match_id)
                    text = read_dialog(page)
                    chans = parse_dialog(text)
                    close_dialog(page)
                    time.sleep(0.8)
                except Exception as e:
                    print("dialog fail", day_label, home, away, type(e).__name__, str(e)[:120], flush=True)
                prim_ch = chans[0] if chans else None
                primary_channel = it.get("station") or (prim_ch or {}).get("name")
                primary_commentator = it.get("voice") or (prim_ch or {}).get("commentator")
                if primary_commentator in ("-", "—", ""): primary_commentator = None
                if primary_channel in ("-", "—", ""): primary_channel = None
                lf = {
                    "id": f"{day_date}:{match_id}" if day_date else str(match_id),
                    "game_id": r.get("game_id"),
                    "home": home, "away": away,
                    "home_ar": r.get("home_ar"), "away_ar": r.get("away_ar"),
                    "date": r.get("kickoff", "")[:10],
                    "day_label": day_label,
                    "kickoff": r.get("kickoff"),
                    "primary_channel": primary_channel,
                    "primary_commentator": primary_commentator,
                    "channels_count": len(chans),
                    "channels": [],
                }
                for c in chans:
                    nm = nclean(c["name"])
                    if not nm or is_nav(nm): continue
                    online = bool(c.get("online")) or ("app" in norm(nm)) or ("منصه" in norm(nm))
                    nar = channel_ar_for(nm)
                    lf["channels"].append({
                        "name": nar or nm,
                        "name_ar": nar,
                        "name_en": nm if not has_ar(nm) else None,
                        "channel_id": slug(nm),
                        "platform": None,
                        "commentator": c.get("commentator") or None,
                        "online": online,
                        "satellites": c.get("satellites") or [],
                    })
                if not lf["channels"] and primary_channel:
                    nm = nclean(primary_channel); nar = channel_ar_for(nm)
                    lf["channels"].append({
                        "name": nar or nm, "name_ar": nar,
                        "name_en": nm if not has_ar(nm) else None,
                        "channel_id": slug(nm), "platform": None,
                        "commentator": primary_commentator,
                        "online": False, "satellites": [],
                    })
                collected.append(lf)
                print(f"MATCH {day_label} {home} x {away} -> {r.get('game_id')} | ch={primary_channel} | comm={primary_commentator} | n={len(lf['channels'])}", flush=True)
        browser.close()

    now = dt.datetime.now(CAIRO).replace(microsecond=0).isoformat()
    days = []
    for c in collected:
        if c["day_label"] not in days: days.append(c["day_label"])
    payload = {
        "updated_at": now,
        "source": URL,
        "method": "playwright-chromium-mobile-single-session",
        "days": days,
        "count": len(collected),
        "matches": collected,
    }
    out_path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    by_gid = {str(c.get("game_id")): c for c in collected if c.get("game_id") is not None}
    def find_lf(r):
        c = by_gid.get(str(r.get("game_id"))) if r.get("game_id") is not None else None
        if c: return c
        for c in collected:
            kd = (r.get("kickoff") or "")[:10]
            if (c.get("date") or "")[:10] != kd: continue
            if (side_ok(c["home"], r.get("home")) and side_ok(c["away"], r.get("away"))) or (side_ok(c["home"], r.get("away")) and side_ok(c["away"], r.get("home"))):
                return c
        return None

    def apply_rows(rows_list):
        stats = {"channel":0,"commentator":0,"satellites":0,"channels":0,"matched":0}
        conflicts = []
        for r in rows_list:
            c = find_lf(r)
            if not c: continue
            stats["matched"] += 1
            kd = (r.get("kickoff") or "")[:10]
            if not ("2026-12-18" <= kd <= "2026-12-24"): continue
            if not (r.get("channel") or "").strip() and c.get("primary_channel"):
                r["channel"] = channel_ar_for(c["primary_channel"]) or c["primary_channel"]
                r["channel_source"] = SOURCE
                stats["channel"] += 1
            elif (r.get("channel") or "").strip() and c.get("primary_channel") and canon(r.get("channel")) != canon(c.get("primary_channel")):
                conflicts.append({"game_id": r.get("game_id"), "field": "channel", "kept": r.get("channel"), "source": c.get("primary_channel")})
            cur_c = (r.get("commentator") or r.get("commentator_ar") or "").strip()
            if not cur_c and c.get("primary_commentator"):
                r["commentator"] = c["primary_commentator"]
                if has_ar(c["primary_commentator"]): r["commentator_ar"] = c["primary_commentator"]
                r["commentator_source"] = SOURCE
                stats["commentator"] += 1
            elif cur_c and c.get("primary_commentator") and norm(cur_c) != norm(c.get("primary_commentator")):
                conflicts.append({"game_id": r.get("game_id"), "field": "commentator", "kept": cur_c, "source": c.get("primary_commentator")})
            lf_ch = c.get("channels") or []
            sats = []
            for ch in (lf_ch[:1] or lf_ch):
                for s in ch.get("satellites") or []:
                    if s not in sats: sats.append(s)
            if not (r.get("satellites") or []) and sats:
                r["satellites"] = sats
                stats["satellites"] += 1
            objs = []
            for ch in lf_ch:
                nm = ch.get("name") or ""
                if not nm: continue
                sats_ch = ch.get("satellites") or []
                objs.append({
                    "name": nm,
                    "name_ar": ch.get("name_ar"),
                    "name_en": ch.get("name_en"),
                    "channel_id": ch.get("channel_id"),
                    "platform": ch.get("platform"),
                    "commentator": ch.get("commentator"),
                    "kind": "app" if ch.get("online") else "tv",
                    "online": bool(ch.get("online")),
                    "satellites": sats_ch,
                    "sources": [SOURCE],
                })
            existing = r.get("channels") if isinstance(r.get("channels"), list) else []
            if not existing and objs:
                r["channels"] = objs
                r["channels_updated_at"] = now
                stats["channels"] += 1
            elif existing and objs:
                changed = False
                for ex in existing:
                    if not isinstance(ex, dict): continue
                    match = None
                    for ob in objs:
                        if (ex.get("channel_id") and ob.get("channel_id") and ex.get("channel_id") == ob.get("channel_id")) or (ex.get("name") and ob.get("name") and norm(ex.get("name")) == norm(ob.get("name"))):
                            match = ob; break
                    if not match: continue
                    for k in ("name_ar","name_en","channel_id","platform","commentator"):
                        curv = ex.get(k)
                        empty = (not (curv or "").strip()) if isinstance(curv, str) else not curv
                        if empty and match.get(k):
                            ex[k] = match[k]; changed = True
                    if not (ex.get("satellites") or []) and match.get("satellites"):
                        ex["satellites"] = match["satellites"]; changed = True
                if changed:
                    r["channels_updated_at"] = now
                    stats["channels"] += 1
            r.setdefault("livefeed", {})
            if not r["livefeed"].get("source"):
                r["livefeed"]["source"] = SOURCE
            r["livefeed"]["fetched_at"] = now
        return stats, conflicts

    su = apply_rows(up_rows)
    sf = apply_rows(fx_rows)
    up_path.write_text(json.dumps(up, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    fx_path.write_text(json.dumps(fx, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    rep = {
        "updated_at": now,
        "source": URL,
        "days": days,
        "collected": len(collected),
        "upcoming": su[0],
        "fixtures": sf[0],
        "conflicts": (su[1] + sf[1])[:50],
    }
    rep_path.write_text(json.dumps(rep, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("SUMMARY", json.dumps({"upcoming": su[0], "fixtures": sf[0], "conflicts": len(su[1]+sf[1])}, ensure_ascii=False), flush=True)

if __name__ == "__main__":
    main()
