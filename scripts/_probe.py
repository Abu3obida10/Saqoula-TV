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


def cards(page: str, width: int = 1400) -> list[str]:
    out = []
    for anchor in DETAIL.finditer(page):
        start = anchor.start()
        out.append(text_of(page[max(0, start - width):anchor.end()]))
    return out


home = fetch(BASE + "/matches")
print("=== tomorrow links")
for keyword in ("مباريات الغد", "مباريات الامس", "مباريات الأمس", "غدا", "الغد"):
    at = home.find(keyword)
    if at >= 0:
        print("K", keyword, "|", show(home[max(0, at - 400): at + 200])[:700])

print("=== candidate paths")
for path in (
    "/matches-tomorrow",
    "/matches/tomorrow",
    "/matches-next",
    "/matches-yesterday",
    "/matches-center",
    "/matchescenter",
    "/match-center",
):
    try:
        page = fetch(BASE + path)
        print("TRY", path, "len", len(page), "details", len(DETAIL.findall(page)), "|", text_of(page)[:120])
    except Exception as error:  # noqa: BLE001
        print("TRY", path, "failed", error)

print("=== raw card sample (today page)")
page = fetch(BASE + "/matches")
first = DETAIL.search(page)
if first:
    start = max(0, first.start() - 1800)
    print(show(page[start:first.end() + 400])[:2600])

print("=== round pages")
for tour_id in (70, 160, 93, 101, 105):
    try:
        page = fetch(f"{BASE}/tour-fixtures/{tour_id}")
    except Exception as error:  # noqa: BLE001
        print("TOUR", tour_id, "failed", error)
        continue
    rounds = []
    for match in re.finditer(r"""href=["']([^"']*roundid=[^"']+)["'][^>]*>(.*?)</a>""", page, re.S | re.I):
        href, label = match.group(1), text_of(match.group(2))
        if (href, label) not in rounds:
            rounds.append((href, label))
    print("TOUR", tour_id, "rounds", len(rounds), [label for _, label in rounds][:12])
    for href, label in rounds[:2]:
        target = href if href.startswith("http") else BASE + href
        try:
            sub = fetch(target.split("#")[0])
        except Exception as error:  # noqa: BLE001
            print("  ROUND", label, "failed", error)
            continue
        body = cards(sub, 1200)
        print("  ROUND", label, "cards", len(body))
        for item in body[:5]:
            print("   C", item[-240:])
    for item in cards(page, 1200)[:4]:
        print("  BASE_CARD", item[-240:])
