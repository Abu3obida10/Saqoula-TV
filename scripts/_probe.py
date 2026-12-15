import re
import sys

sys.path.insert(0, "scripts")

from collect_matches import YALLA_URL, fetch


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
DETAIL = re.compile(r"""<a\b[^>]*title=["']?تفاصيل المباراة["']?[^>]*>""", re.S | re.I)


def round_links(page: str) -> list[tuple[str, str]]:
    found: list[tuple[str, str]] = []
    for match in re.finditer(r"""href=["']([^"']*roundid=[^"']+)["'][^>]*>(.*?)</a>""", page, re.S | re.I):
        item = (match.group(1), text_of(match.group(2)))
        if item not in found:
            found.append(item)
    return found


for tour_id in (70, 160):
    page = fetch(f"{BASE}/tour-fixtures/{tour_id}")
    rounds = round_links(page)
    print("TOUR", tour_id, "rounds", len(rounds))
    for href, label in rounds:
        target = href if href.startswith("http") else BASE + href
        try:
            sub = fetch(target)
        except Exception as error:  # noqa: BLE001
            print("  R", label, "failed", error)
            continue
        anchors = list(DETAIL.finditer(sub))
        print("  R", label, "cards", len(anchors), "| dates", sorted(set(re.findall(r"\d{1,2} [\u0600-\u06FF]+ 2026", text_of(sub))))[:6])
        for anchor in anchors:
            start = max(0, anchor.start() - 1600)
            print("   T", text_of(sub[start:anchor.end()]))
        if tour_id == 160:
            break

print("=== raw round card markup (tour 160)")
page = fetch(f"{BASE}/tour-fixtures/160")
rounds = round_links(page)
if rounds:
    sub = fetch(rounds[-1][0] if rounds[-1][0].startswith("http") else BASE + rounds[-1][0])
    anchors = list(DETAIL.finditer(sub))
    if anchors:
        start = max(0, anchors[0].start() - 2200)
        print(show(sub[start:anchors[0].end() + 200])[:3000])
