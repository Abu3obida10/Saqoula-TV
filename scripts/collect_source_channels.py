#!/usr/bin/env python3
"""collect_source_channels.py - broadcast channels and Arabic club Names from sources.

Reads docs/data/sources.json (written by scripts/probe_sources.py) and only uses
sources whose status is "ok".

1) One channel per match: any post/row that names both teams plus a broadcaster
   (beIN / SSC / ON Sport ...) becomes a claim for one fixture in
   docs/data/fixtures.json - only when the two teams point at exactly one match
   and the mentioned date/time (when present) agrees. A tie between channels
   leaves the channel null.
2) Extra Arabic club names from btolat / 7arif (latin slug in the club link,
   Arabic text in the link) -> docs/data/team_names_extra.json.

Every claim is written with its evidence to docs/data/channels_from_sources.json.
Nothing is invented: unclear cases stay null.

Outputs: fixtures.json (missing channel/home_ar/away_ar only),
channels_from_sources.json, team_names_extra.json, channels_report.json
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

# Broadcasters: (pattern, canonical name). A digit right after the match (beIN 1,
# SSC 2, ON Sport 1) is appended to the name.
BROADCASTERS: list[tuple[str, str]] = [
    (r"be\s*-?\s*in\s*sports?|beinsports|\u0628\u0649\s*\u0627\u0646\s*\u0633\u0628\u0648\u0631\u062a|\u0628\u064a\s*\u0627\u0646\s*\u0633\u0628\u0648\u0631\u062a|\u0628\u064a\u0646\s*\u0633\u0628\u0648\u0631\u062a|\u0628\u064a\u0646\u0633\u0628\u0648\u0631\u062a", "beIN SPORTS"),
    (r"\bssc(?:\s*\d)?\b|\u0627\u0633\s*\u0627\u0633\s*\u0633\u064a|\u0625\u0633\s*\u0625\u0633\s*\u0633\u064a", "SSC"),
    (r"\bon\s*sport\b|\u0627\u0648\u0646\s*\u0633\u0628\u0648\u0631\u062a|\u0623\u0648\u0646\s*\u0633\u0628\u0648\u0631\u062a|\bontv\b", "ON Sport"),
    (r"\bmbc\s*(?:action|max|2|3|5)?\b|\u0625\u0645\s*\u0628\u064a\s*\u0633\u064a", "MBC"),
    (r"\u062f\u0628\u064a\s*\u0627\u0644\u0631\u064a\u0627\u0636\u064a\u0629|dubai\s*sports?", "Dubai Sports"),
    (r"\u0623\u0628\u0648\s*\u0638\u0628\u064a\s*\u0627\u0644\u0631\u064a\u0627\u0636\u064a\u0629|\u0627\u0628\u0648\s*\u0638\u0628\u064a\s*\u0627\u0644\u0631\u064a\u0627\u0636\u064a\u0629|ad\s*sports?", "Abu Dhabi Sports"),
    (r"\u0627\u0644\u0643\u0623\u0633|alkass", "Alkass"),
    (r"\u0627\u0644\u0646\u064a\u0644\s*\u0644\u0644\u0631\u064a\u0627\u0636\u0629|nile\s*sport", "Nile Sport"),
    (r"\u0627\u0644\u0642\u0646\u0627\u0629\s*\u0627\u0644\u0623\u0648\u0644\u0649|\u0627\u0644\u0623\u0648\u0644\u0649\s*\u0627\u0644\u0645\u0635\u0631\u064a\u0629|\u0642\u0646\u0627\u0629\s*\u0627\u0644\u0623\u0648\u0644\u0649", "Al Awwla"),
    (r"\bdmc\s*sport|\u062f\u064a\s*\u0627\u0645\s*\u0633\u064a\s*\u0633\u0628\u0648\u0631\u062a", "DMC Sport"),
    (r"\u0627\u0644\u0631\u064a\u0627\u0636\u064a\u0629\s*\u0627\u0644\u0633\u0639\u0648\u062f\u064a\u0629|\bssc\s*extra", "SSC"),
]

BROADCASTER_RES = [(re.compile(pattern, re.I), name) for pattern, name in BROADCASTERS]

# Arabic text normalisation: drop diacritics, unify alef/ya/ta-marbuta, strip symbols.
DIACRITICS_RE = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
NON_WORD_RE = re.compile("[^\\w\u0600-\u06ff ]+", re.U)
SPACE_RE = re.compile(r"\s+")

DATE_DMY_RE = re.compile(r"(\d{1,2})\s*[/\-.]\s*(\d{1,2})(?:\s*[/\-.]\s*\d{2,4})?")
TIME_RE = re.compile(r"\b([0-2]?\d):([0-5]\d)\b")
MONTHS = {
    "\u064a\u0646\u0627\u064a\u0631": 1, "\u0641\u0628\u0631\u0627\u064a\u0631": 2,
    "\u0645\u0627\u0631\u0633": 3, "\u0623\u0628\u0631\u064a\u0644": 4, "\u0627\u0628\u0631\u064a\u0644": 4,
    "\u0645\u0627\u064a\u0648": 5, "\u064a\u0648\u0646\u064a\u0648": 6, "\u064a\u0648\u0644\u064a\u0648": 7,
    "\u0623\u063a\u0633\u0637\u0633": 8, "\u0627\u063a\u0633\u0637\u0633": 8, "\u0633\u0628\u062a\u0645\u0628\u0631": 9,
    "\u0623\u0643\u062a\u0648\u0628\u0631": 10, "\u0627\u0643\u062a\u0648\u0628\u0631": 10,
    "\u0646\u0648\u0641\u0645\u0628\u0631": 11, "\u062f\u064a\u0633\u0645\u0628\u0631": 12,
}
AR_DATE_RE = re.compile(r"(\d{1,2})\s*(" + "|".join(MONTHS) + ")")


def norm_ar(value: str | None) -> str:
    text = DIACRITICS_RE.sub("", value or "")
    text = text.replace("\u0623", "\u0627").replace("\u0625", "\u0627").replace("\u0622", "\u0627")
    text = text.replace("\u0649", "\u064a").replace("\u0629", "\u0647")
    text = text.replace("\u0624", "\u0648").replace("\u0626", "\u064a")
    text = NON_WORD_RE.sub(" ", text)
    return SPACE_RE.sub(" ", text).strip().lower()


def norm_la(value: str | None) -> str:
    text = unicodedata.normalize("NFKD", value or "")
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = re.sub(r"[^A-Za-z0-9 ]+", " ", text)
    return SPACE_RE.sub(" ", text).strip().lower()


def has_arabic(value: str | None) -> bool:
    return bool(re.search("[\u0600-\u06ff]", value or ""))


def dates_in(text: str) -> set[tuple[int, int]]:
    """Every (day, month) mentioned in the text, Arabic or numeric."""
    found: set[tuple[int, int]] = set()
    for day, month in DATE_DMY_RE.findall(text):
        day_i, month_i = int(day), int(month)
        if 1 <= day_i <= 31 and 1 <= month_i <= 12:
            found.add((day_i, month_i))
        if 1 <= month_i <= 31 and 1 <= day_i <= 12:
            found.add((month_i, day_i))
    for day, month in AR_DATE_RE.findall(text):
        day_i = int(day)
        month_i = MONTHS.get(month) or MONTHS.get(month.replace("\u0623", "\u0627"))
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


def load_json(path: pathlib.Path) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def save_json(path: pathlib.Path, payload: object) -> None:
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {path.relative_to(ROOT)}")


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
    """Team name index: normalised name -> fixture indexes that carry it."""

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
        """Fixtures whose two sides are both mentioned in the text."""
        hits: set[int] = set()
        for index, match in enumerate(self.matches):
            sides: list[set[str]] = []
            for name_ar, name_la in (("home_ar", "home"), ("away_ar", "away")):
                tokens = {
                    token
                    for token in (self._token(match.get(name_ar)), self._token(match.get(name_la)))
                    if token
                }
                sides.append(tokens)
            if not sides[0] or not sides[1] or sides[0] == sides[1]:
                continue
            first = any(token in text_ar or token in text_la for token in sides[0])
            second = any(token in text_ar or token in text_la for token in sides[1])
            if first and second:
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


def telegram_posts(handle: str) -> list[str]:
    try:
        status, page, _ = fetch(f"https://t.me/s/{handle}")
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {handle}: page not returned ({error})")
        return []
    if status != 200:
        return []
    posts: list[str] = []
    for _, body in TG_MESSAGE_RE.findall(page):
        text_match = TG_TEXT_RE.search(body)
        if not text_match:
            continue
        text = re.sub("[ \t\u200f\u200e]+", " ", plain_text(text_match.group(1))).strip()
        if text:
            posts.append(text)
    return posts[-MAX_POSTS_PER_CHANNEL:]


def claim_from_text(index: FixtureIndex, text: str) -> tuple[int, str] | None:
    """One line: two teams + one broadcaster + matching date/time -> a claim."""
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
    """Returns (claims, posts read); a claim is (fixture index, channel, evidence)."""
    handle = source["handle"]
    posts = telegram_posts(handle)
    guesses: list[tuple[int, str, str]] = []
    for post in posts:
        claims: list[tuple[int, str]] = []
        for line in [line.strip() for line in re.split(r"\n+", post) if line.strip()]:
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


def site_rows(url: str) -> list[str]:
    try:
        status, page, _ = fetch(url)
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {url}: page not returned ({error})")
        return []
    if status != 200:
        return []
    rows: list[str] = []
    for line in plain_text(page).splitlines():
        line = line.strip()
        if len(line) < 12:
            continue
        if re.search(r"\d", line) and (re.search(r"[A-Za-z]{3}", line) or has_arabic(line)):
            rows.append(line)
    return rows


def scan_site_table(index: FixtureIndex, source: dict) -> list[tuple[int, str, str]]:
    """liveonsat / live-feed rows: time + two teams + channel, when readable."""
    guesses: list[tuple[int, str, str]] = []
    rows = site_rows(source["url"])
    for row in rows:
        hits = index.votes(norm_ar(row), norm_la(row))
        if len(hits) != 1:
            continue
        target = next(iter(hits))
        match = index.matches[target]
        if not time_agrees(match, times_in(row)) or not date_agrees(match, dates_in(row)):
            continue
        channels = broadcasters_in(row)
        if not channels:
            continue
        guesses.append((target, channels[0], f"{source['handle']}: {row[:220]}"))
    print(f"  {source['handle']}: {len(rows)} readable rows, {len(guesses)} claims")
    return guesses


TEAM_LINK_RE = re.compile(r'<a[^>]+href="([^"]{2,160})"[^>]*>\s*([^<]{2,48}?)\s*</a>', re.S)
SLUG_TEAM_HINT = re.compile("team|club|\u0641\u0631\u064a\u0642|\u0646\u0627\u062f\u064a", re.I)


def harvest_names(source: dict, matches: list[dict], known: dict[str, str]) -> dict[str, str]:
    """English name -> Arabic, from club links: Arabic in the text, latin in the slug.

    A mapping is accepted only when the slug shares a word (4+ letters) with the
    English name we already have - that is a check, not a guess.
    """
    try:
        status, page, _ = fetch(source["url"])
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {source['handle']}: page not returned ({error})")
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
        slug_tokens = {
            token
            for token in norm_la(href.replace("-", " ").replace("/", " ")).split()
            if len(token) >= 4
        }
        if not slug_tokens:
            continue
        pairs[f"slug:{' '.join(sorted(slug_tokens))}"] = arabic

    english_names: dict[str, None] = {}
    for match in matches:
        for field in ("home", "away"):
            name = match.get(field)
            if isinstance(name, str) and name.strip():
                english_names.setdefault(name.strip(), None)

    found: dict[str, str] = {}
    for name in english_names:
        if name in known:
            continue
        tokens = {token for token in norm_la(name).split() if len(token) >= 4}
        if not tokens:
            continue
        for key, arabic in pairs.items():
            if tokens & set(key[5:].split()):
                found.setdefault(name, arabic)
                break
    if found:
        print(f"  {source['handle']}: {len(found)} english names mapped to arabic")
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


def main() -> int:
    payload = load_json(FIXTURES_PATH)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json missing or malformed - nothing to do")
        return 1
    matches: list[dict] = payload["matches"]

    sources_payload = load_json(SOURCES_PATH)
    sources: list[dict] = []
    if isinstance(sources_payload, dict):
        sources = [entry for entry in sources_payload.get("sources", []) if isinstance(entry, dict)]
    ok_sources = [entry for entry in sources if entry.get("status") == "ok"]
    print(f"working sources: {len(ok_sources)} of {len(sources)}")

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

    print("- telegram channels")
    for source in ok_sources:
        if source.get("kind") != "telegram":
            continue
        guesses, post_count = scan_telegram(index, source)
        print(f"  {source['handle']}: {post_count} posts, {len(guesses)} claims")
        for target, channel, proof in guesses:
            claims.setdefault(target, []).append((channel, source["handle"], proof))

    print("- tv guide sites")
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
                    "match": f"{match.get('home')} x {match.get('away')}",
                    "channel": None,
                    "reason": "tie between channels",
                    "candidates": {name: [p for _, p in proofs] for name, proofs in votes.items()},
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
                "match": f"{match.get('home')} x {match.get('away')}",
                "kickoff": match.get("kickoff"),
                "channel": channel,
                "already_set": previous or None,
                "votes": len(proofs),
                "sources": sorted({handle for handle, _ in proofs}),
                "proof": proofs[0][1],
            }
        )

    print("- arabic names")
    harvested: dict[str, str] = {}
    for source in ok_sources:
        if source.get("kind") != "site":
            continue
        if "btolat" not in source["url"] and "7arif" not in source["url"]:
            continue
        for name, arabic in harvest_names(source, matches, known_names).items():
            harvested.setdefault(name, arabic)
    names_added = 0
    for name, arabic in harvested.items():
        if name in known_names:
            continue
        known_names[name] = arabic
        names_added += 1
    filled_ar = fill_fixture_names(matches, known_names)

    save_json(
        NAMES_PATH,
        {
            "updated_at": dt.datetime.now(CAIRO).isoformat(),
            "note": "english club name -> arabic, verified from arabic sources (btolat / 7arif)",
            "names": dict(sorted(harvested.items())),
        },
    )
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
        "names_map_added": names_added,
        "names_fields_filled": filled_ar,
    }
    save_json(REPORT_PATH, report)

    print(
        f"RESULT: channels {channel_before}/{len(matches)} -> {channel_after}/{len(matches)} | "
        f"names added to map {names_added} | arabic fields filled {filled_ar} | "
        f"tied and left null {conflicts}"
    )
    for entry in evidence[:40]:
        print(f"  {entry['game_id']} {entry['match'][:44]:44} -> {entry.get('channel') or 'null'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
