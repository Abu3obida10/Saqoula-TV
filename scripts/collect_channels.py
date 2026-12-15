#!/usr/bin/env python3
"""القناة الناقلة لكل مباراة قادمة (مش النهاردة بس) + تكملة الأسماء العربية.

بيشتغل بعد scripts/collect_fixtures.py: بيقرا docs/data/fixtures.json وبيحاول
يكمّل حقل channel لكل مباراة لسه من غير قناة، والعربية الناقصة كمان.

المصدر الأساسي (يلا كورة):
  1) صفحة «مباريات اليوم» (/matches) — كل كارت فيه القناة في
     class="channel icon-channel".
  2) صفحات مباريات كل بطولة (/tour-fixtures/<id>?roundid=…) — الكارت فيها
     بيدي هوية صفحة المباراة، ومنها القناة في icon-channel.
     البطولات: الدوري المصري 160، الإسباني 101، الإنجليزي 93، أبطال أوروبا 105،
     الكونفدرالية الأفريقية 70.
  3) صفحة المباراة نفسها — بتتفحص لما الكارت ميلاقيش قناة (يلا كورة بتعلن
     القناة قبل المباراة بيوم أو يومين، مش من أول الموسم).

قواعد:
  - ممنوع اختراع قناة: أي حاجة مش متأكد منها بتفضل null.
  - المطابقة بالاسم العربي للفريقين (من قاموس team_names.py أو من كارت يلا كورة
    نفسه)، ومش بناخد كارت إلا لو المطابقة وحيدة؛ لو لقينا أكتر من كارت بنحاول
    بالوقت، ولو فضلوا أكتر من واحد بنتجاهله.
  - المباراة اللي الأسماء العربية بتاعتها ناقصة: بناخدها من الكارت بنفس اليوم
    ونفس الدقيقة **لو كان وحيد**، والكارت بيرتب الفريق صاحب الأرض الأول.
  - docs/data/channels.json كاش للفحص نفسه (مش للقناة بس): كل مباراة بتتسجل
    بتاريخ آخر فحص، والفحص بيتأجل 6 ساعات للمباراة البعيدة وساعتين للقريبة،
    والمباراة اللي بطولتها مش في يلا كورة ما بتتفحصش تاني خلال اليوم — كده
    السكربت ما بيضربش الموقع كل نص ساعة.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import (  # noqa: E402
    DATA_DIR,
    SOURCE_YALLA,
    YALLA_URL,
    fetch,
    now_cairo,
    parse_iso,
)

FIXTURES_PATH = DATA_DIR / "fixtures.json"
CACHE_PATH = DATA_DIR / "channels.json"

BASE = "https://" + YALLA_URL.split("//", 1)[1].split("/", 1)[0]

TOURS = {
    "الدوري المصري": 160,
    "الدوري الإسباني": 101,
    "الدوري الإنجليزي": 93,
    "دوري أبطال أوروبا": 105,
    "كأس الكونفدرالية الأفريقية": 70,
}

CACHE_DAYS = 3          # أقصى عمر للقناة اللي اتأكدت
RECHECK_HOURS = 24      # أي مباراة قربت على 24 ساعة بنتأكد منها تاني
RECHECK_NEAR_HOURS = 2  # كل كام ساعة نعيد فحص المباراة القريبة
RECHECK_FAR_HOURS = 6   # كل كام ساعة نعيد فحص المباراة البعيدة
MAX_ROUNDS = 26

MONTHS = {
    "يناير": 1,
    "فبراير": 2,
    "مارس": 3,
    "أبريل": 4,
    "ابريل": 4,
    "مايو": 5,
    "يونيو": 6,
    "يوليو": 7,
    "أغسطس": 8,
    "اغسطس": 8,
    "سبتمبر": 9,
    "أكتوبر": 10,
    "اكتوبر": 10,
    "نوفمبر": 11,
    "ديسمبر": 12,
}

TAG_RE = re.compile(r"""<a\b[^>]*title=["']?تفاصيل المباراة["']?[^>]*>""", re.I)
HREF_RE = re.compile(r"""href=["']([^"']+)["']""", re.I)
MATCH_ID_RE = re.compile(r"/match/(\d+)/")
CARD_CHANNEL_RE = re.compile(
    r"""class=["'][^"']*channel[^"']*icon-channel[^"']*["'][^>]*>(.*?)</div>""", re.S | re.I
)
PAGE_CHANNEL_RE = re.compile(
    r"""class=["'][^"']*icon-channel[^"']*["'][^>]*>(.*?)</div>""", re.S | re.I
)
ALT_RE = re.compile(r"""alt=["']([^"']*)["']""", re.I)
TIME_RE = re.compile(r"\b(\d{1,2}:\d{2})\b")
DATE_RE = re.compile(r"(\d{1,2})\s+(" + "|".join(MONTHS) + r")\s*(\d{4})?")
ROUND_LINK_RE = re.compile(
    r"""href=["']([^"']*roundid=[^"']+)["'][^>]*>(.*?)</a>""", re.S | re.I
)

DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670]")

BAD_NAME_WORDS = ("logo", ".png", ".jpg", ".jpeg", ".svg", "generic", "placeholder", "http")
CHANNEL_BAD_WORDS = ("2026", "2025", "لم تبدأ", "مباشر", "انتهت")


# ---------------------------------------------------------------- helpers


def text_of(raw: str) -> str:
    raw = re.sub(r"<script.*?</script>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<style.*?</style>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<!--.*?-->", " ", raw, flags=re.S)
    raw = re.sub(r"<[^>]+>", " ", raw)
    return re.sub(r"\s+", " ", raw).strip()


def clean_channel(value: str | None) -> str | None:
    text = re.sub(r"\s+", " ", (value or "")).strip(" -–|")
    if not text or len(text) > 40:
        return None
    if any(word in text for word in CHANNEL_BAD_WORDS):
        return None
    return text


def norm_key(value: str | None) -> str:
    """مفتاح مقارنة أسماء: من غير تشكيل ولا تطويل، والهمزات والألف والياء متوحدة."""
    text = re.sub(r"\u0640+", "", value or "")
    text = DIACRITICS_RE.sub("", text)
    for old, new in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه")):
        text = text.replace(old, new)
    return re.sub(r"\s+", " ", text).strip()


def clean_name(value: str | None) -> str | None:
    # التطويل اللي يلا كورة بتحشره في بعض الأسماء زي «الصفاقســـي» بيتشال
    text = re.sub(r"\u0640+", "", value or "")
    text = re.sub(r"\s+", " ", text).strip().strip("'\"")
    if not text or len(text) > 40:
        return None
    lowered = text.lower()
    if any(word in lowered for word in BAD_NAME_WORDS):
        return None
    return text


def parse_cards(page: str) -> list[dict]:
    """كل كارت مباراة في صفحة يلا كورة: الفريقين والقناة والميعاد وهوية المباراة."""
    tags = list(TAG_RE.finditer(page))
    cards: list[dict] = []
    for index, tag in enumerate(tags):
        end = tags[index + 1].start() if index + 1 < len(tags) else min(len(page), tag.end() + 6000)
        chunk = page[tag.end():end]
        href_match = HREF_RE.search(tag.group(0))
        href = href_match.group(1) if href_match else ""
        match_id = MATCH_ID_RE.search(href)
        names: list[str] = []
        for raw in ALT_RE.findall(chunk):
            name = clean_name(raw)
            if name and name not in names:
                names.append(name)
        plain = text_of(chunk)
        date_match = DATE_RE.search(plain)
        time_match = TIME_RE.search(plain)
        channel_match = CARD_CHANNEL_RE.search(chunk)
        cards.append(
            {
                "match_id": int(match_id.group(1)) if match_id else None,
                "href": href,
                "channel": clean_channel(text_of(channel_match.group(1))) if channel_match else None,
                "names": names,
                "home": names[0] if names else None,
                "away": names[1] if len(names) > 1 else None,
                "time": time_match.group(1) if time_match else None,
                "date": (
                    (int(date_match.group(1)), MONTHS[date_match.group(2)])
                    if date_match
                    else None
                ),
            }
        )
    return cards


def round_links(page: str) -> list[str]:
    found: list[str] = []
    for match in ROUND_LINK_RE.finditer(page):
        href = match.group(1)
        if href not in found:
            found.append(href)
    return found


def match_page_channel(href: str) -> str | None:
    if not href:
        return None
    url = href if href.startswith("http") else BASE + href
    url = url.split("#")[0]
    try:
        page = fetch(url)
    except Exception as error:  # noqa: BLE001 - القناة مش أساسية
        print(f"yallakora match page failed {url.split('/match/')[-1][:12]}: {error}")
        return None
    for match in PAGE_CHANNEL_RE.finditer(page):
        channel = clean_channel(text_of(match.group(1)))
        if channel:
            return channel
    return None


def fixture_time(entry: dict, tz) -> tuple[str | None, tuple[int, int] | None]:
    start = parse_iso(entry.get("kickoff"))
    if start is None:
        return None, None
    local = start.astimezone(tz) if tz is not None else start
    return local.strftime("%H:%M"), (local.day, local.month)


def pick_card(cards: list[dict], entry: dict, tz) -> dict | None:
    """الكارت اللي بيخص المباراة، أو None لو مش متأكد منها."""
    time_wanted, date_wanted = fixture_time(entry, tz)
    home = entry.get("home_ar")
    away = entry.get("away_ar")

    home_key = norm_key(home)
    away_key = norm_key(away)

    if home and away:
        exact = [
            card
            for card in cards
            if norm_key(card["home"]) == home_key and norm_key(card["away"]) == away_key
        ]
        if exact:
            same_time = [card for card in exact if time_wanted and card["time"] == time_wanted]
            if len(same_time) == 1:
                return same_time[0]
            if len(exact) == 1:
                return exact[0]
            return None

    if home or away:
        known = home_key if home else away_key
        side = "home" if home else "away"
        guess = [card for card in cards if norm_key(card[side]) == known]
        timed = [card for card in guess if time_wanted and card["time"] == time_wanted]
        if len(timed) == 1:
            return timed[0]
        if len(guess) == 1:
            return guess[0]
        return None

    # الفريقين مش معروفين بالعربي: نفس البطولة ونفس اليوم ونفس الدقيقة، وكارت واحد بس
    if time_wanted is None:
        return None
    same_slot = [
        card
        for card in cards
        if card["time"] == time_wanted and (date_wanted is None or card["date"] in (None, date_wanted))
    ]
    return same_slot[0] if len(same_slot) == 1 else None


def cache_state(entry: dict, kickoff: dt.datetime | None, now: dt.datetime) -> str:
    """حالة الكاش لمباراة: missing / stale / fresh."""
    checked = parse_iso(entry.get("checked_at"))
    if checked is None or now - checked > dt.timedelta(days=CACHE_DAYS):
        return "missing"
    near = kickoff is not None and kickoff - now < dt.timedelta(hours=RECHECK_HOURS)
    limit = RECHECK_NEAR_HOURS if near else RECHECK_FAR_HOURS
    return "fresh" if now - checked < dt.timedelta(hours=limit) else "stale"


def load_json(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def save_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


# ---------------------------------------------------------------- main


def main() -> int:
    now = now_cairo()
    tz = now.tzinfo
    payload = load_json(FIXTURES_PATH)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json مش موجود أو شكله غلط — مفيش حاجة تتعمل")
        return 1

    matches: list[dict] = payload["matches"]
    cache = load_json(CACHE_PATH)
    cache = cache if isinstance(cache, dict) else {}

    stats = {
        "total": len(matches),
        "named": 0,
        "channel_before": sum(1 for entry in matches if entry.get("channel")),
        "names_before": sum(1 for entry in matches if entry.get("home_ar") and entry.get("away_ar")),
        "from_cache": 0,
        "from_today": 0,
        "from_round": 0,
        "from_match_page": 0,
        "fresh_skipped": 0,
        "still_unknown": 0,
    }

    # 1) الكاش: القناة المعروفة بتتطبّق، والفحص بيتأجل لو اتفحص قريب
    pending: list[dict] = []
    for entry in matches:
        if entry.get("channel"):
            continue
        kickoff = parse_iso(entry.get("kickoff"))
        cached = cache.get(str(entry.get("game_id")))
        cached = cached if isinstance(cached, dict) else {}
        state = cache_state(cached, kickoff, now)
        if cached.get("channel"):
            entry["channel"] = cached["channel"]
            stats["from_cache"] += 1
            if state == "fresh":
                continue
        elif state == "fresh":
            stats["fresh_skipped"] += 1
            continue
        pending.append(entry)

    # 2) صفحة مباريات اليوم (بتغطي النهاردة وبيكون فيها القناة على الكارت)
    today_cards: list[dict] = []
    today_ids = {
        id(entry)
        for entry in pending
        if (parse_iso(entry.get("kickoff")) or now).astimezone(tz).date() == now.date()
    }
    if today_ids:
        try:
            today_cards = parse_cards(fetch(YALLA_URL))
            print(f"yallakora today: {len(today_cards)} كارت")
        except Exception as error:  # noqa: BLE001
            print(f"yallakora today page failed: {error}")

    still: list[dict] = []
    for entry in pending:
        card = pick_card(today_cards, entry, tz) if id(entry) in today_ids and today_cards else None
        if card is None:
            still.append(entry)
            continue
        if not entry.get("home_ar") and card["home"]:
            entry["home_ar"] = card["home"]
            stats["named"] += 1
        if not entry.get("away_ar") and card["away"]:
            entry["away_ar"] = card["away"]
            stats["named"] += 1
        cache[str(entry.get("game_id"))] = {
            "match_id": card["match_id"],
            "href": card["href"] or None,
            "channel": card["channel"],
            "source": "yallakora.com (صفحة مباريات اليوم)" if card["channel"] else None,
            "checked_at": now.isoformat(),
        }
        if card["channel"]:
            entry["channel"] = card["channel"]
            stats["from_today"] += 1
        else:
            stats["still_unknown"] += 1

    # 3) صفحات البطولات (الدورات) → كارت → صفحة المباراة → القناة
    by_competition: dict[str, list[dict]] = {}
    for entry in still:
        by_competition.setdefault(entry.get("competition_ar") or "", []).append(entry)

    for competition, entries in by_competition.items():
        tour_id = TOURS.get(competition)
        if tour_id is None:
            print(f"{competition}: مفيش بطولة مطابقة في يلا كورة — {len(entries)} مباراة هتفضل من غير قناة")
            for entry in entries:
                cache[str(entry.get("game_id"))] = {
                    "match_id": None,
                    "href": None,
                    "channel": None,
                    "source": None,
                    "checked_at": now.isoformat(),
                }
                stats["still_unknown"] += 1
            continue
        try:
            page = fetch(f"{BASE}/tour-fixtures/{tour_id}")
        except Exception as error:  # noqa: BLE001
            print(f"{competition}: صفحة البطولة فشلت — {error}")
            continue
        cards = parse_cards(page)
        rounds = round_links(page)
        print(f"{competition}: {len(cards)} كارت في الصفحة الأساسية، {len(rounds)} جولة")

        # اللي اتعرف رقم مباراته قبل كده: صفحة المباراة على طول بدل ما ندوّر تاني
        to_scan: list[dict] = []
        for entry in entries:
            cached = cache.get(str(entry.get("game_id")))
            cached = cached if isinstance(cached, dict) else {}
            if cached.get("href"):
                cards.append(
                    {
                        "match_id": cached.get("match_id"),
                        "href": cached["href"],
                        "channel": None,
                        "names": [],
                        "home": entry.get("home_ar"),
                        "away": entry.get("away_ar"),
                        "time": fixture_time(entry, tz)[0],
                        "date": None,
                    }
                )
            else:
                to_scan.append(entry)

        remaining = to_scan
        for href in rounds[:MAX_ROUNDS]:
            if not remaining:
                break
            url = href if href.startswith("http") else BASE + href
            try:
                cards.extend(parse_cards(fetch(url.split("#")[0])))
            except Exception as error:  # noqa: BLE001
                print(f"{competition}: جولة فشلت — {error}")
                continue
            remaining = [entry for entry in remaining if pick_card(cards, entry, tz) is None]
        print(f"{competition}: {len(remaining)} مباراة لسه مش ملاقية كارت")

        for entry in entries:
            card = pick_card(cards, entry, tz)
            if card is None:
                stats["still_unknown"] += 1
                continue
            if not entry.get("home_ar") and card["home"]:
                entry["home_ar"] = card["home"]
                stats["named"] += 1
            if not entry.get("away_ar") and card["away"]:
                entry["away_ar"] = card["away"]
                stats["named"] += 1

            channel = card["channel"]
            source = "yallakora.com (صفحة البطولة)"
            if not channel and card["match_id"]:
                channel = match_page_channel(card["href"])
                source = "yallakora.com (صفحة المباراة)"
                if channel:
                    stats["from_match_page"] += 1
                else:
                    print(f"  مفيش قناة على صفحة المباراة {card['match_id']} ({card['home']} × {card['away']})")
            elif channel:
                stats["from_round"] += 1

            cache[str(entry.get("game_id"))] = {
                "match_id": card["match_id"],
                "href": card["href"] or None,
                "channel": channel or None,
                "source": source if channel else None,
                "checked_at": now.isoformat(),
            }
            if channel:
                entry["channel"] = channel
            else:
                stats["still_unknown"] += 1

    # 4) الكاش: نشيل اللي مش في النافذة
    live_ids = {str(entry.get("game_id")) for entry in matches}
    cache = {key: value for key, value in cache.items() if key in live_ids}

    payload["matches"] = matches
    if any(entry.get("channel") for entry in matches):
        parts = [part for part in str(payload.get("source", "")).split(" + ") if part]
        payload["source"] = " + ".join(dict.fromkeys(parts + [SOURCE_YALLA]))
    save_json(FIXTURES_PATH, payload)
    save_json(CACHE_PATH, cache)

    channels_after = sum(1 for entry in matches if entry.get("channel"))
    named_after = sum(1 for entry in matches if entry.get("home_ar") and entry.get("away_ar"))
    print(
        f"القنوات: {stats['channel_before']}/{stats['total']} → {channels_after}/{stats['total']} | "
        f"كاش {stats['from_cache']} • مباريات اليوم {stats['from_today']} • كارت البطولة {stats['from_round']} • "
        f"صفحة المباراة {stats['from_match_page']} • فحصت ولسه مفيش قناة {stats['still_unknown']} • "
        f"اتأجل فحصها {stats['fresh_skipped']}"
    )
    print(f"الأسماء العربية: {stats['names_before']}/{stats['total']} → {named_after}/{stats['total']}")
    for entry in matches:
        if not entry.get("channel"):
            print(
                f"  من غير قناة: {entry.get('home_ar') or entry.get('home')} × "
                f"{entry.get('away_ar') or entry.get('away')} ({entry.get('competition_ar')})"
            )
    return 0


if __name__ == "__main__":
    sys.exit(main())
