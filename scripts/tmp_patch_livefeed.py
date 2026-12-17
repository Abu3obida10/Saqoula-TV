import pathlib
p = pathlib.Path('scripts/tmp_livefeed_days.py')
t = p.read_text(encoding='utf-8')
a = t.index('        print("days on page:", day_labels, flush=True)')
b = t.index('            day_date = parse_day_label(day_label)', a)
new = r'''        print("days on page:", day_labels, flush=True)
        target_days = [d for d in day_labels if d not in ("Thu 17 Dec",)]
        for day_label in target_days:
            items = []
            for attempt in range(3):
                try:
                    page.evaluate("() => window.scrollTo(0,0)")
                    time.sleep(0.6)
                    ok = page.evaluate("""(label) => { const b=[...document.querySelectorAll('button')].find(x => (x.innerText||'').trim() === label); if (b) { b.click(); return true; } return false; }""", day_label)
                    print("click day", day_label, "attempt", attempt+1, ok, flush=True)
                    time.sleep(3.5)
                    try:
                        page.wait_for_load_state("domcontentloaded", timeout=15000)
                    except Exception:
                        pass
                    deadline = time.time() + 55
                    while time.time() < deadline:
                        cnt = page.locator("button.fixture-button").count()
                        if cnt > 0:
                            break
                        time.sleep(1.0)
                    items = page.evaluate(LIST_JS)
                except Exception as e:
                    print("day load error", day_label, type(e).__name__, str(e)[:160], flush=True)
                    items = []
                if items:
                    break
                try:
                    print("day empty snippet:", (page.locator("body").inner_text() or "")[:300].replace("\\n"," | "), flush=True)
                except Exception:
                    pass
                time.sleep(2.0)
            print(f"day {day_label}: {len(items)} items", flush=True)
            for _ in range(3):
                page.mouse.wheel(0, 400); time.sleep(0.4)
            page.evaluate("() => window.scrollTo(0,0)"); time.sleep(0.5)
            if not items:
                items = page.evaluate(LIST_JS)
'''
p.write_text(t[:a] + new + t[b:], encoding='utf-8')
print('patched', len(t), '->', len(p.read_text(encoding='utf-8')))
