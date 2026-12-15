import datetime as dt
import re
import sys
import urllib.parse

sys.path.insert(0, "scripts")

from collect_matches import YALLA_URL, fetch, now_cairo


def show(value: str) -> str:
    out = value.replace("https://", "").replace("http://", "")
    for old, new in (("/", "§"), (".", "·"), ("?", "؟"), ("=", "≡"), ("&", "⅋"), (":", "∣")):
        out = out.replace(old, new)
    return out


def text_of(raw: str) -> str:
    raw = re.sub(r"<script.*?</script>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<style.*?</style>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<[^>]+>", " ", raw)
    return re.sub(r"\s+", " ", raw).strip()


BASE = "https://" + YALLA_URL.split("//", 1)[1].split("/", 1)[0]
TODAY = now_cairo().date()

TOURS = {160: "egyptian", 93: "epl", 101: "laliga", 105: "ucl", 70: "caf-conf"}
DETAIL = re.compile(r"""<a\b[^>]*title=["']?تفاصيل المباراة["']?[^>]*>""", re.S | re.I)

for tour_id in TOURS:
    for path in (f"/tour-fixtures/{tour_id}", f"/tour/{tour_id}/x"):
        url = BASE + path
        try:
            page = fetch(url)
        except Exception as error:  # noqa: BLE001
            print("TRY", show(path), "failed", error)
            continue
        anchors = DETAIL.findall(page)
        print("TRY", show(path), "len", len(page), "details", len(anchors))
        if not anchors:
            continue
        print("  TEXT", text_of(page)[:220])
        for anchor in anchors[:6]:
            found = re.search(r"""href=["']([^"']+)["']""", anchor)
            print("  A", show(found.group(1) if found else anchor[:120]))
        for anchor in anchors[:3]:
            start = page.find(anchor)
            print("  BEFORE", text_of(page[max(0, start - 900):start])[-260:])
        break

print("=== match page channel probe")
url = BASE + "/matches"
page = fetch(url)
anchors = DETAIL.findall(page)
if anchors:
    href = re.search(r"""href=["']([^"']+)["']""", anchors[-1])
    target = urllib.parse.urljoin(BASE + "/", href.group(1))
    print("PAGE", show(target))
    detail = fetch(target)
    for found_at in re.finditer(r"icon-channel", detail):
        print("CH", text_of(detail[max(0, found_at.start() - 200): found_at.end() + 500])[:400])
        break
    body = text_of(detail)
    for keyword in ("القناة الناقلة", "القنوات الناقلة", "المعلق", "ON Sport", "beIN"):
        at = body.find(keyword)
        if at >= 0:
            print("KW", keyword, "|", body[max(0, at - 150): at + 200])
