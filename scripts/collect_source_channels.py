#!/usr/bin/env python3
"""collect_source_channels.py — استخراج القنوات الناقلة وأسماء الأندية العربية من المصادر.

بيقرا docs/data/sources.json (اللي كتبه scripts/probe_sources.py)، وبيروح للمصادر اللي
حالتها ok بس، ويستخرج منها:

  1) القنوات الناقلة: كل بوست/صف بيذكر مباراة (فريقين) + قناة، بيتحوّل لترشيح
     channel لمباراة في docs/data/fixtures.json — بشرط إن الفريقين يطابقوا مباراة
     واحدة بس، ولو البوست فيه تاريخ يطابق تاريخ المباراة. غير كده سيبها null.
  2) أسماء أندية عربية إضافية من btolat و7arif (عبر لينكات الأندية اللي فيها الاسم
     اللاتيني في الـslug والعربي في النص) → docs/data/team_names_extra.json.

مفيش أي اختراع: كل ترشيح بيتسجل في docs/data/channels_from_sources.json مع نص البوست
أو الصف اللي جاي منه، وكل اللي مش متأكد منه بيفضل null.

المخرجات:
  docs/data/channels_from_sources.json  — الأدلة (كل ترشيح + مكانه)
  docs/data/team_names_extra.json       — الاسم الإنجليزي → العربي اللي اتأكد من المصدر
  docs/data/channels_report.json        — الأرقام النهائية
  docs/data/fixtures.json               — يتعدّل: channel / home_ar / away_ar الناقصة بس
"""

from __future__ import annotations

import datetime as dt
import html as html_lib
import json
import pathlib
import re
import sys
import unicodedata
import urllib.error

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from probe_sources import (  # noqa: E402
    TG_MESSAGE_RE,
    TG_TEXT_RE,
    fetch,
    plain_text,
    sample_items,
)

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA_DIR = ROOT / "docs" / "data"
FIXTURES_PATH = DATA_DIR / "fixtures.json"
SOURCES_PATH = DATA_DIR / "sources.json"
EVIDENCE_PATH = DATA_DIR / "channels_from_sources.json"
NAMES_PATH = DATA_DIR / "team_names_extra.json"
REPORT_PATH = DATA_DIR / "channels_report.json"

CAIRO = dt.timezone(dt.timedelta(hours=2))
MAX_POSTS_PER_CHANNEL = 80

# ------------------------------------------------------------------ القنوات

# (نمط، الاسم المتعارف عليه). بناخد آخر رقم في المطابقة لو موجود (beIN 1، SSC 2…)
BROADCASTERS: list[tuple[str, str]] = [
    (r"be\s*-?\s*in\s*sports?|beinsports|بى\s*ان\s*سبورت|بي\s*ان\s*سبورت|بين\s*سبورت|بينسبورت", "beIN SPORTS"),
    (r"\bssc(?:\s*\d)?\b|اس\s*اس\s*سي|إس\s*إس\s*سي", "SSC"),
    (r"\bon\s*sport\b|اون\s*سبورت|أون\s*سبورت|\bontv\b", "ON Sport"),
    (r"\bmbc\s*(?:action|max|2|3|5)?\b|إم\s*بي\s*سي", "MBC"),
    (r"دبي\s*الرياضية|dubai\s*sports?", "Dubai Sports"),
    (r"أبو\s*ظبي\s*الرياضية|ابو\s*ظبي\s*الرياضية|ad\s*sports?", "Abu Dhabi Sports"),
    (r"الكأس|alkass", "Alkass"),
    (r"النيل\s*للرياضة|nile\s*sport", "Nile Sport"),
    (r"القناة\s*الأولى|الأولى\s*المصرية|قناة\s*الأولى", "القناة الأولى"),
    (r"\bdmc\s*sport|دي\s*ام\s*سي\s*سبورت", "DMC Sport"),
    (r"الرياضية\s*السعودية|\bssc\s*extra|السعودية\s*الرياضية", "SSC"),
    (r"\balkass\s*(?:one|two|1|2)\b", "Alkass"),
]

BROADCASTER_RES = [(re.compile(pattern, re.I), name) for pattern, name in BROADCASTERS]

# ------------------------------------------------------------------ نصوص

DIACRITICS_RE = re.compile(r"[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
NON_WORD_RE = re.compile(r"[^\w\u0600-\u06FF ]+", re.U)
SPACE_RE = re.compile(r"\s+")

DATE_DMY_RE = re.compile(r"(\d{1,2})\s*[/\-.]\s*(\d{1,2})(?:\s*[/\-.]\s*\d{2,4})?")
TIME_RE = re.compile(r"\b([0-2]?\d):([0-5]\d)\b")
MONTHS = {
    "يناير": 1, "فبراير": 2, "مارس": 3, "أبريل": 4, "ابريل": 4, "مايو": 5, "يونيو": 6,
    "يوليو": 7, "أغسطس": 8, "اغسطس": 8, "سبتمبر": 9, "أكتوبر": 10, "اكتوبر": 10,
    "نوفمبر": 11, "ديسمبر": 12,
}
AR_MONTH_RE = re.compile("|".join(MONTHS), re.I)
AR_DATE_RE = re.compile(r"(\d{1,2})\s*(" + "|".join(MONTHS) + ")")


def norm_ar(value: str | None) -> str:
    """تطبيع عربي: شيل التشكيل، وحد الألف/الياء/التاء المربوطة، شيل الرموز."""
    text = DIACRITICS_RE.sub("", value or "")
    text = text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    text = text.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    text = NON_WORD_RE.sub(" ", text)
    return SPACE_RE.sub(" ", text).strip().lower()


def norm_la(value: str | None) -> str:
    text = unicodedata.normalize("NFKD", value or "")
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = re.sub(r"[^A-Za-z0-9 ]+", " ", text)
    return SPACE_RE.sub(" ", text).strip().lower()


def has_arabic(value: str | None) -> bool:
    return bool(re.search(r"[\u0600-\u06FF]", value or ""))


def dates_in(text: str) -> set[tuple[int, int]]:
    """كل (يوم، شهر) مذكورة في النص — بالعربي أو بالصيغة الرقمية."""
    found: set[tuple[int, int]] = set()
    for day, month in DATE_DMY_RE.findall(text):
        day_i, month_i = int(day), int(month)
        if 1 <= day_i <= 31 and 1 <= month_i <= 12:
            found.add((day_i, month_i))
        if 1 <= month_i <= 31 and 1 <= day_i <= 12:
            found.add((month_i, day_i))
    for day, month in AR_DATE_RE.findall(text):
        day_i = int(day)
        month_i = MONTHS.get(month) or MONTHS.get(month.replace("أ", "ا"))
        if month_i and 1 <= day_i <= 31:
            found.add((day_i, month_i))
    return found


def times_in(text: str) -> set[int]:
    minutes: set[int] = set()
    for hour, minute in TIME_RE.findall(text):
        hour_i = int(hour)
        if 0 <= hour_i <= 23:
            minutes.add(hour_i * 60 + int(minute))
    return minutes


def broadcasters_in(text: str) -> list[str]:
    found: list[str] = []
    for pattern, name in BROADCASTER_RES:
        for match in pattern.finditer(text):
            window = text[max(0, match.start()):match.end() + 6]
            number = re.search(r"\d", window)
            label = f"{name} {number.group(0)}" if number else name
            if label not in found:
                found.append(label)
    return found


# ------------------------------------------------------------------ الفيكستشر

def load_json(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def save_json(path: pathlib.Path, payload: object) -> None:
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"كتب {path.relative_to(ROOT)}")


def local_kickoff(match: dict) -> dt.datetime | None:
    raw = match.get("kickoff")
    if not isinstance(raw, str):
        return None
    try:
        stamp = dt.datetime.fromisoformat(raw.replace("Z", "+00:00"))
    except ValueError:
        return None
    if stamp.tzinfo is None:
        stamp = stamp.replace(tzinfo=CAIRO)
    return stamp.astimezone(CAIRO)


class FixtureIndex:
    """فهرس الفرق: اسم مطبَّع → أرقام المباريات اللي فيها الاسم ده."""

    def __init__(self, matches: list[dict]) -> None:
        self.matches = matches
        self.by_token: dict[str, set[int]] = {}
        for index, match in enumerate(matches):
            for field in ("home_ar", "away_ar", "home", "away"):
                token = self._token(match.get(field))
                if token:
                    self.by_token.setdefault(token, set()).add(index)

    @staticmethod
    def _token(value: str | None) -> str | None:
        if not value:
            return None
        token = norm_ar(value) if has_arabic(value) else norm_la(value)
        return token if len(token) >= 4 else None

    def votes(self, text_ar: str, text_la: str) -> set[int]:
        """المباريات اللي الفريقين بتوعها الاتنين مذكورين في نفس النص (عربي أو لاتيني)."""
        hits: set[int] = set()
        for index, match in enumerate(self.matches):
            sides = []
            for name_ar, name_la in (("home_ar", "home"), ("away_ar", "away")):
                tokens = {
                    token
                    for token in (self._token(match.get(name_ar)), self._token(match.get(name_la)))
                    if token
                }
                sides.append(tokens)
            if not sides[0] or not sides[1] or sides[0] == sides[1]:
                continue
            if any(token in text_ar or token in text_la for token in sides[0]) and any(
                token in text_ar or token in text_la for token in sides[1]
            ):
                hits.add(index)
        return hits


def date_agrees(match: dict, mentioned: set[tuple[int, int]]) -> bool:
    if not mentioned:
        return True
    kickoff = local_kickoff(match)
    if kickoff is None:
        return True
    return (kickoff.day, kickoff.month) in mentioned


def time_agrees(match: dict, mentioned: set[int]) -> bool:
    if not mentioned:
        return True
    kickoff = local_kickoff(match)
    if kickoff is None:
        return True
    return (kickoff.hour * 60 + kickoff.minute) in mentioned


# ------------------------------------------------------------------ تيليجرام

def telegram_posts(handle: str) -> list[str]:
    try:
        status, page, _ = fetch(f"https://t.me/s/{handle}")
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {handle}: الصفحة مش راجعة ({error})")
        return []
    if status != 200:
        return []
    posts: list[str] = []
    for _, body in TG_MESSAGE_RE.findall(page):
        text_match = TG_TEXT_RE.search(body)
        if not text_match:
            continue
        text = re.sub(r"[ \t\u200f\u200e]+", " ", plain_text(text_match.group(1))).strip()
        if text:
            posts.append(text)
    return posts[-MAX_POSTS_PER_CHANNEL:]


def claim_from_text(index: FixtureIndex, text: str) -> tuple[int, str] | None:
    """سطر واحد: فريقين + قناة + تاريخ/وقت يطابق → ترشيح واحد، وإلا None."""
    channels = broadcasters_in(text)
    if not channels:
        return None
    hits = index.votes(norm_ar(text), norm_la(text))
    if len(hits) != 1:
        return None
    target = next(iter(hits))
    match = index.matches[target]
    if not date_agrees(match, dates_in(text)) or not time_agrees(match, times_in(text)):
        return None
    return target, channels[0]


def scan_telegram(index: FixtureIndex, source: dict) -> tuple[list[tuple[int, str, str]], int]:
    """يرجّع (ترشيحات، عدد البوستات المقروءة). الترشيح = (رقم المباراة، القناة، الدليل)."""
    handle = source["handle"]
    posts = telegram_posts(handle)
    guesses: list[tuple[int, str, str]] = []
    for post in posts:
        claims: list[tuple[int, str]] = []
        lines = [line.strip() for line in re.split(r"\n+", post) if line.strip()]
        for line in lines:
            claim = claim_from_text(index, line)
            if claim and claim not in claims:
                claims.append(claim)
        if not claims:
            claim = claim_from_text(index, post)
            if claim:
                claims.append(claim)
        for target, channel in claims:
            guesses.append((target, channel, f"{handle}: {post[:220]}"))
    return guesses, len(posts)


# ------------------------------------------------------------------ المواقع

def site_rows(url: str) -> list[str]:
    try:
        status, page, _ = fetch(url)
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {url}: مش راجعة ({error})")
        return []
    if status != 200:
        return []
    text = plain_text(page)
    rows: list[str] = []
    for line in text.splitlines():
        line = line.strip()
        if len(line) < 12:
            continue
        if re.search(r"\d", line) and (re.search(r"[A-Za-z]{3}", line) or has_arabic(line)):
            rows.append(line)
    return rows


def scan_site_table(index: FixtureIndex, source: dict) -> list[tuple[int, str, str]]:
    """صفوف liveonsat / live-feed: وقت + فريقين + قناة، لو الصفحة نصية."""
    guesses: list[tuple[int, str, str]] = []
    rows = site_rows(source["url"])
    for row in rows:
        text_ar = norm_ar(row)
        text_la = norm_la(row)
        hits = index.votes(text_ar, text_la)
        if len(hits) != 1:
            continue
        target = next(iter(hits))
        match = index.matches[target]
        if not time_agrees(match, times_in(row)) or not date_agrees(match, dates_in(row)):
            continue
        channels = broadcasters_in(row) or [
            name for pattern, name in BROADCASTER_RES if pattern.search(row)
        ]
        if not channels:
            continue
        guesses.append((target, channels[0], f"{source['handle']}: {row[:220]}"))
    print(f"  {source['handle']}: {len(rows)} صف مقروء، {len(guesses)} ترشيح")
    return guesses


# ------------------------------------------------------------------ أسماء عربية

TEAM_LINK_RE = re.compile(
    r'<a[^>]+href="([^"]{2,160})"[^>]*>\s*([^<]{2,48}?)\s*</a>', re.S
)
SLUG_TEAM_HINT = re.compile(r"team|club|فريق|نادي", re.I)


def harvest_names(source: dict, matches: list[dict], known: dict[str, str]) -> dict[str, str]:
    """الاسم الإنجليزي → العربي من لينكات الأندية: العربي في النص واللاتيني في الـslug.

    بنقبل الخريطة بس لو في كلمة مشتركة (٣ حروف أو أكتر) بين الـslug واسم الفريق
    الإنجليزي اللي عندУا، ودي وسيل٩ تحق�", مش تلمين.
    """
    try:
        status, page, _ = fetch(source["url"])
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {source['handle']}: الصفحة مش راجعة ({error})")
        return {}
    if status != 200:
        return {}

    pairs: dict[str, str] = {}
    for href, label in TEAM_LINK_RE.findall(page):
        arabic = html_lib.unescape(re.sub(r"\s+", " ", label)).strip()
        if not has_arabic(arabic) or len(arabic) > 40:
            continue
        if not SLUG_TEAM_HINT.search(href):
            continue
        slug_tokens = {token for token in norm_la(href.replace("-", " ").replace("/", " ")).split() if len(token) >= 4}
        if not slug_tokens:
            continue
        pairs.setdefault(norm_ar(arabic), arabic)
        pairs[f"slug:{' '.join(sorted(slug_tokens))}"] = arabic

    found: dict[str, str] = {}
    english_names: dict[str, None] = {}
    for match in matches:
        for field in ("home", "away"):
            name = match.get(field)
            if isinstance(name, str) and name.strip():
                english_names.setdefault(name.strip(), None)

    for name in english_names:
        if name in known:
            continue
        tokens = {token for token in norm_la(name).split() if len(token) >= 4}
        if not tokens:
            continue
        for key, arabic in list(pairs.items()):
            if not key.startswith("slug:"):
                continue
            slug_tokens = set(key[5:].split())
            if tokens & slug_tokens:
                found.setdefault(name, arabic)
                break
    if found:
        print(f"  {source['handle']}: {len(found)} اسم إنجليزي اتقري له مقابل عربي")
    return found


def fill_fixture_names(matches: list[dict], names: dict[str, str]) -> int:
    by_english = {norm_la(name): arabic for name, arabic in names.items()}
    filled = 0
    for match in matches:
        for field_en, field_ar in (("home", "home_ar"), ("away", "away_ar")):
            if match.get(field_ar):
                continue
            english = match.get(field_en)
            if not isinstance(english, str):
                continue
            arabic = by_english.get(norm_la(english))
            if arabic:
                match[field_ar] = arabic
                filled += 1
    return filled


# ------------------------------------------------------------------ main

def main() -> int:
    payload = load_json(FIXTURES_PATH)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json مش موجود أو شكله غلط — مفيش حاجة تتعمل")
        return 1
    matches: list[dict] = payload["matches"]

    sources_payload = load_json(SOURCES_PATH)
    sources = []
    if isinstance(sources_payload, dict):
        sources = [entry for entry in sources_payload.get("sources", []) if isinstance(entry, dict)]
    ok_sources = [entry for entry in sources if entry.get("status") == "ok"]
    print(f"مصادر شغالة: {len(ok_sources)} من {len(sources)}")

    index = FixtureIndex(matches)
    channel_before = sum(1 for match in matches if match.get("channel"))
    names_before = sum(1 for match in matches if match.get("home_ar") and match.get("away_ar"))

    try:
        from team_names import TEAM_NAMES_AR  # noqa: PLC0415
        known_names = dict(TEAM_NAMES_AR)
    except Exception:  # noqa: BLE001
        known_names = {}

    evidence: list[dict] = []
    claims: dict[int, list[tuple[str, str, str]]] = {}

    print("— قنوات تيليجرام")
    for source in ok_sources:
        if source.get("kind") != "telegram":
            continue
        guesses, post_count = scan_telegram(index, source)
        print(f"  {source['handle']}: {post_count} بوست، {len(guesses)} ترشيح")
        for target, channel, proof in guesses:
            claims.setdefault(target, []).append((channel, source["handle"], proof))

    print("— مواقع الجداول")
    for source in ok_sources:
        if source.get("kind") != "site":
            continue
        if "liveon" not in source["url"] and "live-feed" not in source["url"]:
            continue
        for target, channel, proof in scan_site_table(index, source):
            claims.setdefault(target, []).append((channel, source["handle"], proof))

    applied = 0
    conflicts = 0
    for target, entries in claims.items():
        match = matches[target]
        votes: dict[str, list[tuple[str, str]]] = {}
        for channel, handle, proof in entries:
            votes.setdefault(channel, []).append((handle, proof))
        winner = sorted(votes.items(), key=lambda item: -len(item[1]))
        if len(winner) > 1 and len(winner[0][1]) == len(winner[1][1]):
            conflicts += 1
            evidence.append(
                {
                    "game_id": match.get("game_id"),
                    "match": f"{match.get('home')} × {match.get('away')}",
                    "channel": None,
                    "reason": "تعادل أصوات بين أكتر من قناة",
                    "candidates": {name: [proof for _, proof in proofs] for name, proofs in votes.items()},
                }
            )
            continue
        channel, proofs = winner[0]
        previous = match.get("channel")
        if not previous:
            match["channel"] = channel
            applied += 1
        evidence.append(
            {
                "game_id": match.get("game_id"),
                "match": f"{match.get('home')} × {match.get('away')}",
                "kickoff": match.get("kickoff"),
                "channel": channel,
                "already_set": previous or None,
                "votes": len(proofs),
                "sources": sorted({handle for handle, _ in proofs}),
                "proof": proofs[0][1],
            }
        )

    print("— أسماء عربية")
    harvested: dict[str, str] = {}
    for source in ok_sources:
        if source.get("kind") != "site" or "btolat" not in source["url"] and "7arif" not in source["url"]:
            continue
        for name, arabic in harvest_names(source, matches, known_names).items():
            harvested.setdefault(name, arabic)
    names_added_to_map = 0
    for name, arabic in harvested.items():
        if name in known_names:
            continue
        known_names[name] = arabic
        names_added_to_map += 1
    filled_ar = fill_fixture_names(matches, known_names)

    names_payload = {
        "updated_at": dt.datetime.now(CAIRO).isoformat(),
        "note": "أسماء أندية إنجليزية → عربية اتأكدت من مصادر عربية (btolat / 7arif)، ومفاتيحها زي ما المصدر الإنجليزي بيكتبها.",
        "names": dict(sorted(harvested.items())),
    }
    save_json(NAMES_PATH, names_payload)
    save_json(EVIDENCE_PATH, {"updated_at": dt.datetime.now(CAIRO).isoformat(), "entries": evidence})

    payload["matches"] = matches
    save_json(FIXTURES_PATH, payload)

    channel_after = sum(1 for match in matches if match.get("channel"))
    names_after = sum(1 for match in matches if match.get("home_ar") and match.get("away_ar"))
    report = {
        "updated_at": dt.datetime.now(CAIRO).isoformat(),
        "sources_total": len(sources),
        "sources_ok": len(ok_sources),
        "matches_total": len(matches),
        "channels_before": channel_before,
        "channels_after": channel_after,
        "channels_added": applied,
        "claims_seen": len(claims),
        "conflicts_skipped": conflicts,
        "names_before": names_before,
        "names_after": names_after,
        "names_map_added": names_added_to_map,
        "names_fields_filled": filled_ar,
    }
    save_json(REPORT_PATH, report)

    print(
        "النتيجة: "
        f"قنوات {channel_before}/{len(matches)} → {channel_after}/{len(matches)} | "
        f"أسماء مضافة للخريطة {names_added_to_map} | حقول عربية اتكملت {filled_ar} | "
        f"تعارضات اتسابت null {conflicts}"
    )
    for entry in evidence[:40]:
        state = entry.get("channel") or "null"
        print(f"  {entry['game_id']} {entry['match'][:44]:44} → {state}  ({entry.get('votes')})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
