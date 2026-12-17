from playwright.sync_api import sync_playwright
import json, time, re
UA = ("Mozilla/5.0 (Linux; Android 11; SM-A515F) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
with sync_playwright() as p:
    b = p.chromium.launch(headless=False, args=["--disable-dev-shm-usage", "--no-sandbox"])
    ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2,
                        is_mobile=True, has_touch=True, locale="ar-EG",
                        timezone_id="Africa/Cairo", user_agent=UA)
    page = ctx.new_page()
    cap = []
    def on_resp(r):
        try:
            ct = r.headers.get("content-type", "")
            if "json" in ct or "/api/" in r.url:
                t = r.text()
                if len(t) > 20:
                    cap.append((r.url, r.status, len(t), t[:1600]))
        except Exception:
            pass
    page.on("response", on_resp)
    page.goto("https://live-feed.net/tv-guide", wait_until="domcontentloaded", timeout=90000)
    time.sleep(5)
    txt = ""
    for i in range(30):
        txt = page.evaluate("() => document.body.innerText || ''")
        if re.search(r"\d+\s*channels", txt):
            break
        time.sleep(2)
    print("TEXT_START")
    print(txt[:2500])
    print("TEXT_END")
    info = page.evaluate("""() => {
      const out = [];
      const all = [...document.querySelectorAll('button,a,[role=button],div,span')];
      for (const el of all) {
        const t = (el.innerText || '').trim();
        if (/^\\d+\\s+channels?$/i.test(t) && el.children.length <= 2) {
          out.push({tag: el.tagName, cls: (el.className || '').toString().slice(0, 200), html: el.outerHTML.slice(0, 500)});
        }
      }
      const buttons = [...document.querySelectorAll('button')].slice(0, 40).map(b => ({t: (b.innerText || '').trim().slice(0, 60), cls: (b.className || '').toString().slice(0, 160)}));
      return {matches: out.slice(0, 4), count: out.length, buttons};
    }""")
    print("INFO", json.dumps(info, ensure_ascii=False)[:5000])
    for i in range(12):
        page.mouse.wheel(0, 400)
        time.sleep(0.8)
    page.evaluate("() => window.scrollTo(0, 0)")
    time.sleep(1)
    av = page.evaluate("""() => {
      const els = [...document.querySelectorAll('*')].filter(e => {
        const t = e.innerText || '';
        return /vila/i.test(t) && /channels/i.test(t) && e.children.length <= 8;
      }).sort((a, b) => (a.innerText || '').length - (b.innerText || '').length);
      const best = els[0];
      if (!best) {
        const btn = [...document.querySelectorAll('button,a,[role=button]')].find(e => /^\\d+\\s+channels?$/i.test((e.innerText || '').trim()));
        return {found: false, btn: btn ? btn.outerHTML.slice(0, 500) : null};
      }
      const btns = [...best.querySelectorAll('button,a,[role=button],div,span')].filter(e => /^\\d+\\s+channels?$/i.test((e.innerText || '').trim()));
      const html = best.outerHTML.slice(0, 3500);
      const t = best.innerText;
      if (btns.length) btns[btns.length - 1].click();
      return {found: true, text: t.slice(0, 1500), html, clicked: btns.length > 0, btns: btns.length};
    }""")
    print("AVILA", json.dumps(av, ensure_ascii=False)[:6000])
    time.sleep(4)
    after = page.evaluate("() => document.body.innerText")
    print("AFTER_TEXT_LEN", len(after))
    idx = after.find("vila")
    print("AFTER_AVILA_TEXT")
    print(after[max(0, idx - 300):idx + 4000])
    dial = page.evaluate("""() => {
      const cands = [...document.querySelectorAll('dialog,[role=dialog],[class*=drawer],[class*=sheet],[class*=modal],[class*=panel]')];
      return cands.slice(0, 5).map(e => ({tag: e.tagName, cls: (e.className || '').toString().slice(0, 200), text: (e.innerText || '').slice(0, 3000)}));
    }""")
    print("DIALOG", json.dumps(dial, ensure_ascii=False)[:7000])
    chcont = page.evaluate("""() => {
      const all = [...document.querySelectorAll('*')].filter(e => /channels?/i.test(e.innerText || '') && (e.innerText || '').length > 400 && e.children.length < 40);
      const best = all.sort((a, b) => (a.innerText || '').length - (b.innerText || '').length)[0];
      return best ? {tag: best.tagName, cls: (best.className || '').toString().slice(0, 200), html: best.outerHTML.slice(0, 6000), text: best.innerText.slice(0, 3500)} : null;
    }""")
    print("CHCONT", json.dumps(chcont, ensure_ascii=False)[:8000])
    print("CAP_COUNT", len(cap))
    for u, st, ln, body in cap[:15]:
        print("CAP", u, st, ln, body[:1000].replace("\n", " "))
    b.close()
