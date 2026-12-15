import datetime as dt
import re
import sys
import urllib.parse

sys.path.insert(0, "scripts")

from collect_matches import UA, YALLA_URL, fetch, now_cairo


def show(value: str) -> str:
    """Break URLs so a redacting reader still sees the shape."""
    out = value.replace("https://", "").replace("http://", "")
    for old, new in (("/", "§"), (".", "·"), ("?", "؟"), ("=", "≡"), ("&", "⅋"), (":", "∣")):
        out = out.replace(old, new)
    return out


def text_of(raw: str) -> str:
    raw = re.sub(r"<script.*?</script>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<[^>]+>", " ", raw)
    return re.sub(r"\s+", " ", raw).strip()


BASE = "https://" + YALLA_URL.split("//", 1)[1].split("/", 1)[0]
print("BASE", show(BASE))
print("TODAY", show(YALLA_URL))

html = fetch(YALLA_URL)
print("today_len", len(html))

hrefs = []
for match in re.finditer(r"""href=["']([^"']+)["']""", html):
    item = match.group(1)
    if item not in hrefs:
        hrefs.append(item)
print("hrefs", len(hrefs))
for item in hrefs[:250]:
    print("H", show(item))

detail = re.findall(r"""<a\b[^>]*title=["']?تفاصيل المباراة["']?[^>]*>""", html)
print("detail_anchors", len(detail))
for anchor in detail[:4]:
    print("A", show(anchor))

print("date_like_hrefs")
for item in hrefs:
    if re.search(r"20\d\d|\d{1,2}[-/]\d{1,2}[-/]20", item):
        print("D", show(item))

if detail:
    found = re.search(r"""href=["']([^"']+)["']""", detail[0])
    if found:
        target = urllib.parse.urljoin(BASE + "/", found.group(1))
        print("MATCHPAGE", show(target))
        try:
            page = fetch(target)
            print("match_len", len(page))
            for keyword in ("القناة", "القنوات الناقلة", "المعلق", "beIN", "ON Sport", "Shahid"):
                for found_at in re.finditer(keyword, page):
                    snippet = page[max(0, found_at.start() - 400): found_at.end() + 400]
                    print("CTX", keyword, "|", text_of(snippet)[:600])
                    break
            for cls in sorted(set(re.findall(r"""class=["']([^"']{0,60})["']""", page))):
                if any(word in cls.lower() for word in ("channel", "tv", "broadcast", "match", "team")):
                    print("CLS", show(cls))
        except Exception as error:  # noqa: BLE001
            print("matchpage_failed", error)

today = now_cairo().date()
probes = []
for offset in (1, 2):
    day = today + dt.timedelta(days=offset)
    probes.extend(
        [
            f"/matches/{day.strftime('%Y-%m-%d')}",
            f"/matches?date={day.strftime('%d-%m-%Y')}",
            f"/matches?date={day.strftime('%d/%m/%Y')}",
            f"/matches/?date={day.strftime('%d-%m-%Y')}",
            f"/matches?date={day.strftime('%Y-%m-%d')}",
            f"/matches/date/{day.strftime('%d-%m-%Y')}",
            f"/matches?day={day.day}&month={day.month}&year={day.year}",
        ]
    )
for path in probes:
    url = BASE + path
    try:
        page = fetch(url)
        hits = len(re.findall(r"""title=["']?تفاصيل المباراة""", page))
        print("TRY", show(path), "len", len(page), "details", hits)
        if hits:
            print("TRY_TEXT", text_of(page)[:400])
    except Exception as error:  # noqa: BLE001
        print("TRY", show(path), "failed", error)
