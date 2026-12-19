#!/usr/bin/env python3
"""collect_officials.py - المعلق والحكم والملعب العربي لكل مباراة.

ثلاث مصادر، كلها على النص اللي المصدر كتبه — والتخمين ممنوع: اللي مش متأكدين
منه بيفضل null، والسبب بيتسجل في docs/data/officials_report.json.

1) كووورة: مقالة «جدول مباريات اليوم … القنوات الناقلة والمعلقين» (لينكها من
   الصفحة الرئيسية). الجدول فيه عمود «المعلق» وعمود «المباراة» — كل صف بيتربط
   بمباراة واحدة بس بتطابق الفريقين + تاريخ المقالة.
2) يلا كورة: صفحة المباراة (match_id أو href من كاش collect_channels) — بتدي
   الملعب والحكم بالعربي.
3) قنوات تيليجرام الشغالة من sources.json: أي بوست فيه «المعلق» أو «الحكم»
   وبيسمّي الفريقين، ولينك البوست بيتحفظ كأثر (proof).

المخرجات: commentator / commentator_ar / referee / referee_ar / venue / venue_ar
في fixtures.json وmatches.json وgame_details.json، وكاش docs/data/officials.json،
وتقرير docs/data/officials_report.json.

مفيش أي كتابة على app/ — الشغل هنا على scripts/ وdocs/data/ بس.
"""

from __future__ import annotations

import datetime as dt
import html as html_lib
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
from html.parser import HTMLParser

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, fetch, now_cairo, parse_iso, write_json  # noqa: E402
from collect_source_channels import MONTHS, has_arabic, local_kickoff, norm_ar, norm_la  # noqa: E402
from probe_sources import TG_MESSAGE_RE, TG_TEXT_RE, fetch as fetch_status, plain_text  # noqa: E402
from venue_names import venue_name_ar  # noqa: E402
from sanitize_fixtures import sanitize_fixture_doc, sanitize_officials_cache  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
MATCHES_PATH = DATA_DIR / "matches.json"
DETAILS_PATH = DATA_DIR / "game_details.json"
CHANNELS_CACHE_PATH = DATA_DIR / "channels.json"
SOURCES_PATH = DATA_DIR / "sources.json"
CACHE_PATH = DATA_DIR / "officials.json"
REPORT_PATH = DATA_DIR / "officials_report.json"

YALLA_BASE = "https://www.yallakora.com"
KOOORA_HOME = "https://www.kooora.com/"

OFFICIAL_FIELDS = ("commentator", "commentator_ar", "referee", "referee_ar", "venue", "venue_ar")

REFRESH = dt.timedelta(hours=12)            # مباراة بعيدة
REFRESH_NEAR = dt.timedelta(hours=3)        # اللي فاضلها أقل من 24 ساعة
NEAR = dt.timedelta(hours=24)
PAGE_WINDOW = dt.timedelta(hours=96)        # صفحات يلا كورة للمباريات القريبة بس
MAX_MATCH_PAGES = 60
PAGE_BUDGET = dt.timedelta(minutes=5)
PAGE_PAUSE = 0.2

MONTH_ALT = {k.replace("أ", "ا"): v for k, v in MONTHS.items()}
MONTH_ALT.update(MONTHS)

# أندية إسبانية صغيرة كووورة نفسها بتكتب اسمها بالعربي في جدولها — بنكمّل بيها
# home_ar/away_ar الناقصة عشان صف الجدول يتربط بالمباراة (مش ترجمة من عندنا)
AR_EXTRA = {
    "CE Europa": "أوروبا",
    "Zamora CF": "زامورا",
    "Cartagena": "قرطاجنة",
    "FC Cartagena": "قرطاجنة",
    "Antequera CF": "أنتقيرة",
    "Real Zaragoza FC": "ريال سرقسطة",
    "Real Zaragoza": "ريال سرقسطة",
    "Malaga": "مالقا",
    "Sevilla": "إشبيلية",
    "Villarreal": "فياريال",
    "Real Betis": "ريال بيتيس",
}


# ---------------------------------------------------------------- أدوات عامة


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def clean(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    text = re.sub(r"\s+", " ", value).strip(" \t\u200f\u200e-–—|:")
    return text or None


def text_of(raw: str) -> str:
    raw = re.sub(r"<script.*?</script>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<style.*?</style>", " ", raw, flags=re.S | re.I)
    raw = re.sub(r"<!--.*?-->", " ", raw, flags=re.S)
    raw = re.sub(r"<br\s*/?>", " ", raw, flags=re.I)
    raw = re.sub(r"<[^>]+>", " ", raw)
    return re.sub(r"\s+", " ", html_lib.unescape(raw)).strip()


def strip_diacritics(value: str) -> str:
    text = re.sub("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]", "", value or "")
    return re.sub(r"\s+", " ", text).strip()


PLACEHOLDER_VALUES = {
    "", "-", "--", "—", "–", "؟", "?", "null", "none", "n/a", "nan", "0",
    "لم يحدد", "لم يعلن", "لم تحدد", "لم يحدد", "لم يُحدد", "لم يُعلن",
    "غير معروف", "غير محدد", "غير معلن", "بدون", "لا يوجد",
}


def norm_label(value: object) -> str:
    """تطبيع للمقارنة فقط: همزات وألف مقصورة وتاء مربوطة وتشكيل وطول وحروف صغيرة."""
    text = strip_diacritics(str(value or ""))
    text = re.sub(r"[أإآٱ]", "ا", text)
    text = re.sub(r"[ىي]", "ي", text)
    text = re.sub(r"[ةه]", "ه", text)
    return re.sub(r"\s+", " ", text).strip().lower()


PLACEHOLDER_NORM = {norm_label(item) for item in PLACEHOLDER_VALUES}
VAR_LABEL_HINTS = ("var", "فار", "فيديو", "فديو", "تقني", "مساعد", "رابع")


def is_placeholder(value: object) -> bool:
    """أي نص بديل ممنوع يتكتب في الداتا: لم يحدد/لم يُعلن/—/-/null/0..."""
    if value is None:
        return True
    if not isinstance(value, str):
        return False
    text = strip_diacritics(value).strip(" \t\u200f\u200e-–—|:")
    if not text:
        return True
    if text.lower() in ("null", "none", "n/a", "nan"):
        return True
    if re.fullmatch(r"0+(?:[.,]0+)?", text):
        return True
    return norm_label(text) in PLACEHOLDER_NORM


def is_var_label(label: str) -> bool:
    """«حكم الـVAR» / «حكم الفار» / «حكم الفيديو» / مساعد / رابع — مش حكم المباراة."""
    normalized = norm_label(label)
    if "var" in normalized:
        return True
    return any(hint in normalized for hint in VAR_LABEL_HINTS if hint != "var")


def is_arabic_name(value: str | None) -> bool:
    """اسم شخص عربي معقول: عربي بالكامل، من كلمتين لأربع، ومش قيمة بديلة."""
    if is_placeholder(value) or not value or not has_arabic(value):
        return False
    if re.search(r"[A-Za-z]{3,}", value):
        return False
    words = value.split()
    return 1 < len(words) <= 4 and all(len(word) > 1 for word in words)


def date_from_title(title: str) -> tuple[int, int] | None:
    """تاريخ المقالة من عنوانها: «الثلاثاء 15 ديسمبر 2026»."""
    text = strip_diacritics(title)
    direct = re.search(r"(\d{1,2})\s+(" + "|".join(MONTH_ALT) + r")\s*(\d{4})?", text)
    if direct:
        month = MONTH_ALT.get(direct.group(2))
        day = int(direct.group(1))
        if month and 1 <= day <= 31:
            return day, month
    numeric = re.search(r"(\d{1,2})\s*[/\-.]\s*(\d{1,2})\s*[/\-.]\s*(\d{2,4})", text)
    if numeric:
        day, month = int(numeric.group(1)), int(numeric.group(2))
        if 1 <= day <= 31 and 1 <= month <= 12:
            return day, month
    return None


# ---------------------------------------------------------------- كووورة


TR_RE = re.compile(r"<tr\b[^>]*>(.*?)</tr>", re.S | re.I)
CELL_RE = re.compile(r"<t[dh]\b[^>]*>(.*?)</t[dh]>", re.S | re.I)
BLOCK_RE = re.compile(r"<(h[1-4]|table)\b[^>]*>(.*?)</\1>", re.S | re.I)
ANCHOR_RE = re.compile(r"<a\b[^>]*href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", re.S | re.I)
TEAMS_SPLIT_RE = re.compile(r"\s+(?:-|–|—|×|vs\.?|ضد)\s+", re.I)
EMPTY_VALUES = {"", "-", "--", "—", "؟", "لم يعلن", "لم يُعلن", "لم تحدد", "لم يُحدد", "غير معروف"}


def kooora_rows(page: str, url: str, date: tuple[int, int] | None) -> list[dict]:
    """صفوف جداول المقالة: البطولة، الفريقين، المعلق، القناة، تاريخ المقالة."""
    rows: list[dict] = []
    heading = None
    columns: dict[str, int] | None = None
    for kind, block in BLOCK_RE.findall(page):
        if kind.lower().startswith("h"):
            label = text_of(block)
            if label and len(label) < 80:
                heading = label
                columns = None
            continue
        for tr in TR_RE.findall(block):
            cells = [text_of(cell) for cell in CELL_RE.findall(tr)]
            if not cells:
                continue
            joined = " ".join(cells)
            if "المعلق" in joined and len(cells) >= 3:
                found: dict[str, int] = {}
                for index, cell in enumerate(cells):
                    if "المعلق" in cell:
                        found["commentator"] = index
                    elif "المباراة" in cell or "المباراه" in cell:
                        found["match"] = index
                    elif "القناة" in cell or "القنوات" in cell:
                        found["channel"] = index
                columns = found if len(found) >= 2 else None
                continue
            if columns is None or "commentator" not in columns or "match" not in columns:
                continue
            if len(cells) <= max(columns.values()):
                continue
            match_text = cells[columns["match"]]
            raw_name = cells[columns["commentator"]]
            channel = cells[columns["channel"]] if "channel" in columns and len(cells) > columns["channel"] else None
            parts = [part.strip() for part in TEAMS_SPLIT_RE.split(match_text) if part.strip()]
            if len(parts) != 2:
                continue
            name = None
            if (raw_name or "").strip() not in EMPTY_VALUES and not is_placeholder(raw_name):
                candidate = strip_diacritics(clean(raw_name) or "")
                name = candidate if is_arabic_name(candidate) else None
            rows.append(
                {
                    "competition": heading,
                    "home": parts[0],
                    "away": parts[1],
                    "commentator": name,
                    "channel": None if (channel or "").strip() in EMPTY_VALUES or is_placeholder(channel) else clean(channel),
                    "date": date,
                    "url": url,
                }
            )
    return rows


def kooora_articles() -> tuple[list[dict], list[dict]]:
    """مقالات «جدول مباريات اليوم … والمعلقين» من الصفحة الرئيسية لكووورة."""
    sources: list[dict] = []
    rows: list[dict] = []
    try:
        status, page, _ = fetch_status(KOOORA_HOME)
    except (urllib.error.URLError, OSError, ValueError) as error:
        sources.append({"name": "kooora.com", "kind": "site", "status": "error", "note": str(error)[:120]})
        return rows, sources
    if status != 200:
        sources.append({"name": "kooora.com", "kind": "site", "status": f"http_{status}"})
        return rows, sources

    links: list[tuple[str, str]] = []
    for href, label_html in ANCHOR_RE.findall(page):
        label = text_of(label_html)
        if "جدول مباريات" not in label or "المعلق" not in label:
            continue
        url = urllib.parse.urljoin(KOOORA_HOME, html_lib.unescape(href))
        if (url, label) not in links:
            links.append((url, label))
    sources.append(
        {
            "name": "kooora.com (جدول مباريات اليوم والمعلقين)",
            "kind": "site",
            "status": "ok" if links else "empty",
            "note": f"{len(links)} مقالة",
        }
    )

    for url, label in links[:4]:
        date = date_from_title(label)
        try:
            status, page_html, _ = fetch_status(url)
        except (urllib.error.URLError, OSError, ValueError) as error:
            sources.append({"name": "kooora.com", "kind": "site", "status": "error", "note": str(error)[:120], "url": url})
            continue
        if status != 200:
            sources.append({"name": "kooora.com", "kind": "site", "status": f"http_{status}", "url": url})
            continue
        found = kooora_rows(page_html, url, date)
        named = sum(1 for row in found if row["commentator"])
        sources.append(
            {
                "name": f"kooora.com: {label[:80]}",
                "kind": "site",
                "status": "ok" if found else "empty",
                "url": url,
                "note": f"{len(found)} مباراة في الجدول، {named} بمعلق، تاريخ {date}" if found else "مفيش جدول مقروء",
            }
        )
        rows.extend(found)
    return rows, sources


# ---------------------------------------------------------------- يلا كورة


SCAN_TAGS = {"div", "span", "p", "li", "td", "th", "b", "strong", "h3", "h4"}


class ElementScanner(HTMLParser):
    """كل عنصر له class: «tag|class» + النص اللي جواه (مع نص ولاده)."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.stack: list[dict] = []
        self.found: list[tuple[str, str]] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        tag = tag.lower()
        if tag not in SCAN_TAGS:
            return
        classes = ""
        for name, value in attrs:
            if name.lower() == "class" and value:
                classes = value
        self.stack.append({"key": f"{tag}|{classes}", "parts": []})

    def handle_data(self, data: str) -> None:
        if not data.strip():
            return
        for frame in self.stack:
            frame["parts"].append(data)

    def handle_endtag(self, tag: str) -> None:
        tag = tag.lower()
        if tag not in SCAN_TAGS:
            return
        if not self.stack:
            return
        frame = self.stack.pop()
        text = re.sub(r"\s+", " ", " ".join(frame["parts"])).strip()
        if text and len(text) <= 200:
            self.found.append((frame["key"], text))


VENUE_HINTS = ("stadium", "stad", "venue", "estad", "arena", "ملعب", "استاد", "ستاد")
REFEREE_HINTS = ("refree", "referee", "حكم", "تحكيم")
COMMENTATOR_HINTS = ("comment", "معلق")
BAD_TEXT = ("المواجهات", "أخبار الفريقين", "فيديوهات", "logo", ".png", "http")


def pick(scanner: ElementScanner, hints: tuple[str, ...], skip: tuple[str, ...]) -> str | None:
    best: str | None = None
    for key, text in scanner.found:
        lowered = key.lower()
        if not any(hint in lowered for hint in hints):
            continue
        if any(hint in lowered for hint in skip):
            continue
        if any(token in text for token in BAD_TEXT):
            continue
        if len(text.split()) > 8:
            continue
        if best is None or len(text) > len(best):
            best = text
    return clean(best)


LINE_BREAK_RE = re.compile(r"<(?:br|/p|/div|/li|/h[1-6]|/tr|/td)\b[^>]*>", re.I)


def page_lines(page: str) -> list[str]:
    """سطور الصفحة بالترتيب — للاحتياطي لما الكلاسات تتغيّر."""
    text = re.sub(r"<script.*?</script>", " ", page, flags=re.S | re.I)
    text = re.sub(r"<style.*?</style>", " ", text, flags=re.S | re.I)
    text = re.sub(r"<!--.*?-->", " ", text, flags=re.S)
    text = LINE_BREAK_RE.sub("\n", text)
    text = re.sub(r"<[^>]+>", "\n", text)
    text = html_lib.unescape(text)
    return [re.sub(r"\s+", " ", line).strip() for line in text.splitlines()]


def channel_from_page(scanner: ElementScanner) -> str | None:
    for key, text in scanner.found:
        if "channel" in key.lower() and len(text.split()) <= 5:
            return clean(text)
    return None


def yalla_officials(url: str) -> tuple[dict, str | None]:
    """الملعب والحكم والمعلق من صفحة المباراة في يلا كورة."""
    result: dict[str, str | None] = {"venue_ar": None, "referee_ar": None, "commentator_ar": None}
    try:
        page = fetch(url)
    except (urllib.error.URLError, OSError, ValueError) as error:
        return result, f"fetch_failed:{type(error).__name__}"
    if not page:
        return result, "empty_page"
    scanner = ElementScanner()
    try:
        scanner.feed(page)
    except Exception:  # noqa: BLE001 - صفحات فيها HTML مش نظيف
        pass
    result["venue_ar"] = pick(scanner, VENUE_HINTS, ("channel", "date", "time"))
    result["referee_ar"] = pick(scanner, REFEREE_HINTS, ("channel", "date", "time"))
    result["commentator_ar"] = pick(scanner, COMMENTATOR_HINTS, ("channel", "date", "time"))

    # احتياطي: على صفحة المباراة الترتيب هو القناة ثم الملعب ثم الحكم، والملعب
    # بيبدأ بـ«ستاد/ملعب/استاد» فمش تخمين. الحكم اللي بعده لازم يبقى اسم شخص.
    if not result["venue_ar"]:
        lines = page_lines(page)
        channel = channel_from_page(scanner)
        start = 0
        if channel:
            for index, line in enumerate(lines):
                if line == channel:
                    start = index + 1
                    break
        window = [line for line in lines[start:start + 8] if line]
        for index, line in enumerate(window):
            if line.startswith(("ستاد", "استاد", "ملعب", "ملعب ")) and len(line) <= 60:
                result["venue_ar"] = line
                for follow in window[index + 1:index + 3]:
                    if is_arabic_name(follow) and not conjure(follow):
                        result["referee_ar"] = result["referee_ar"] or follow
                        break
                break

    if not any(result.values()):
        keys = sorted({key for key, _ in scanner.found if key.split("|", 1)[1]})[:40]
        samples = [f"{key}={text[:40]}" for key, text in scanner.found if key.split("|", 1)[1]][:6]
        note = "no_fields:" + "|".join(keys)[:600] + " ## " + " ;; ".join(samples)[:600]
        return result, note
    return result, None


def conjure(name: str) -> bool:
    """الاسم مش اسم ملعب أو فريق أو دوري."""
    return any(word in name for word in ("ملعب", "ستاد", "استاد", "دوري", "كأس", "مباراة", "جولة"))


# ---------------------------------------------------------------- تيليجرام


COMMENTATOR_RES = [
    re.compile(r"تعيين\s+(?:ال)?معلق\s+([^|\n•]{3,40})"),
    re.compile(r"(?:ال)?معلق\s*(?:المباراه|المباراة|اللقاء)\s*[:\-–]?\s*([^|\n•]{3,40})"),
    re.compile(r"يتولى\s+(?:ال)?معلق\s+([^|\n•]{3,40})"),
    re.compile(r"(?:ال)?معلق\s*[:\-–]\s*([^|\n•]{3,40})"),
    re.compile(r"(?:ال)?معلق\s+([^|\n•]{3,40})"),
    re.compile(r"([\w\u0600-\u06ff]+(?:\s+[\w\u0600-\u06ff]+){0,2})\s+معلقا?\s+على\s+(?:مباراه|مباراة|لقاء)"),
]

REFEREE_RES = [
    re.compile(r"([\w\u0600-\u06ff]+(?:\s+[\w\u0600-\u06ff]+){1,3})\s+(?:ال)?حكم\s*(?:ال)?(?:مباراه|مباراة|لقاء)"),
    re.compile(r"يدير\s+(?:المباراه|المباراة|اللقاء)\s+(?:ال)?حكم\s+([^|\n•]{3,40})"),
    re.compile(r"اداره\s+(?:المباراه|المباراة|اللقاء)\s+(?:لل)?حكم\s+([^|\n•]{3,40})"),
    re.compile(r"تعيين\s+(?:ال)?حكم\s+([^|\n•]{3,40})"),
    re.compile(r"(?:ال)?حكم\s*(?:المباراه|المباراة|اللقاء)?\s*[:\-–]\s*([^|\n•]{3,40})"),
]

NAME_STOPS = {
    "معلق", "المعلق", "معلقا", "معلقين", "على", "لمباراه", "لمباراة", "مباراه", "مباراة",
    "لقاء", "اللقاء", "ضد", "امام", "اليوم", "غدا", "يوم", "في", "مع", "عبر", "من", "الى",
    "قناه", "قناة", "شاهد", "ثمانيه", "ثمانية", "بث", "مباشر", "و", "او", "ثم",
}
REFEREE_STOPS = NAME_STOPS | {"مساعد", "المساعد", "رابع", "الرابع", "الفار", "فار", "var", "فيديو", "تقنيه", "تقنية"}
LEAD_DROP = {"تعيين", "تم", "قد", "كما", "و", "ال", "يتولى", "اداره", "إدارة"}
EMOJI_RE = re.compile("[\U0001F000-\U0001FAFF\u2600-\u27bf\ufe0f\u200d]+")
WORD_RE = re.compile(r"[\w\u0600-\u06ff']+")


def name_from_words(raw: str, stops: set[str]) -> str | None:
    """كلمة بكلمة: بنقص عند أول كلمة وقف، وبعدين بنشيل الأفعال اللي في الأول."""
    words = WORD_RE.findall(raw or "")
    cut: list[str] = []
    for word in words:
        norm = norm_label(word)
        if norm in stops or norm.startswith("معلق") or norm.startswith("حكم") or "http" in norm:
            break
        cut.append(word)
    while cut and norm_label(cut[0]) in LEAD_DROP:
        cut.pop(0)
    candidate = " ".join(cut).strip()
    return candidate if is_arabic_name(candidate) and not is_placeholder(candidate) else None


def extract_name(text: str, patterns: list[re.Pattern], stops: set[str]) -> str | None:
    """الاسم اللي بعد «المعلق/الحكم» — من بند فيه نقطتين، وإلا من التعابير."""
    plain = strip_diacritics(EMOJI_RE.sub(" ", text or ""))
    keyword = "حكم" if "مساعد" in stops else "معلق"
    for clause in re.split(r"[|\n•]+", plain):
        if ":" not in clause:
            continue
        left, right = clause.split(":", 1)
        left_norm = norm_label(left)
        if norm_label(keyword) not in left_norm:
            continue
        if keyword == "حكم" and is_var_label(left):
            continue
        found = name_from_words(right, stops)
        if found:
            return found
    for pattern in patterns:
        for match in pattern.finditer(plain):
            if keyword == "حكم":
                label_context = plain[max(0, match.start() - 20):match.start(1)]
                if is_var_label(label_context):
                    continue
            found = name_from_words(match.group(1), stops)
            if is_placeholder(found):
                continue
            if found:
                return found
    return None


def telegram_posts(handle: str) -> list[tuple[str, str]]:
    """آخر بوستات القناة العامة: (النص، لينك البوست)."""
    try:
        status, page, _ = fetch_status(f"https://t.me/s/{handle}")
    except (urllib.error.URLError, OSError, ValueError) as error:
        print(f"  {handle}: {error}")
        return []
    if status != 200:
        return []
    posts: list[tuple[str, str]] = []
    for post_id, body in TG_MESSAGE_RE.findall(page):
        text_match = TG_TEXT_RE.search(body)
        if not text_match:
            continue
        text = re.sub(r"[ \t\u200f\u200e]+", " ", plain_text(text_match.group(1))).strip()
        if text:
            posts.append((text, f"https://t.me/{post_id}"))
    return posts[-80:]


# ---------------------------------------------------------------- التطبيق


def refresh_needed(cached: object, kickoff: dt.datetime | None, now: dt.datetime) -> bool:
    if not isinstance(cached, dict) or not cached.get("checked_at"):
        return True
    checked = parse_iso(cached.get("checked_at"))
    if checked is None:
        return True
    limit = REFRESH_NEAR if (kickoff is not None and kickoff - now <= NEAR) else REFRESH
    return now - checked > limit


STOP_NAME_WORDS = {
    "نادي", "كلوب", "فريق", "fc", "sc", "cf", "ac", "afc", "club", "football", "sport", "sports", "the",
}
SIDE_MATCH = 0.6


def key_words(value: object) -> set[str]:
    if not isinstance(value, str) or not value.strip():
        return set()
    norm = norm_ar(value) if has_arabic(value) else norm_la(value)
    return {word for word in norm.split() if len(word) >= 3 and word not in STOP_NAME_WORDS}


class Matcher:
    """بيربط نص حر (بوست أو صف جدول) بمباراة واحدة بس: الفريقين مع بعض."""

    def __init__(self, matches: list[dict]) -> None:
        self.matches = matches
        # كل جهة: كلمات الاسم العربي لوحدها والإنجليزي لوحده، عشان اسمين ما
        # يخففوش نسبة التطابق لبعض
        self.sides: list[tuple[list[set[str]], list[set[str]]]] = []
        for match in matches:
            home = [key_words(match.get("home_ar")), key_words(match.get("home"))]
            away = [key_words(match.get("away_ar")), key_words(match.get("away"))]
            self.sides.append((home, away))
        # كلمة موجودة في اسم فريق واحد بس (زي «سيراميكا») تكفي لوحدها، والكلمة
        # المشتركة (زي «ريال» أو «الأهلي») لازم معاها نص الاسم
        self.frequency: dict[str, int] = {}
        for home, away in self.sides:
            for side in (home, away):
                seen: set[str] = set()
                for words in side:
                    seen |= words
                for word in seen:
                    self.frequency[word] = self.frequency.get(word, 0) + 1

    def score(self, sets: list[set[str]], row: set[str]) -> float:
        best = 0.0
        for words in sets:
            if not words:
                continue
            hit = words & row
            if not hit:
                continue
            if any(self.frequency.get(word, 0) <= 1 for word in hit):
                return 1.0
            best = max(best, len(hit) / len(words))
        return best

    def find(self, text: str, date: tuple[int, int] | None) -> tuple[int | None, str]:
        row = set(norm_ar(text).split())
        # «وأبو» = «أبو»، و«الأهلي» = «أهلي» — بنقارن بالشكلين
        row |= {word[1:] for word in row if word.startswith("و") and len(word) > 3}
        row |= {word[2:] for word in row if word.startswith("ال") and len(word) > 5}
        hits: list[int] = []
        for index, (home, away) in enumerate(self.sides):
            if self.score(home, row) < SIDE_MATCH or self.score(away, row) < SIDE_MATCH:
                continue
            if date is not None:
                kickoff = local_kickoff(self.matches[index])
                if kickoff is not None and (kickoff.day, kickoff.month) != date:
                    continue
            hits.append(index)
        if len(hits) == 1:
            return hits[0], "ok"
        if not hits:
            return None, "مفيش مباراة مطابقة"
        return None, f"أكتر من مباراة ({len(hits)})"


def main() -> int:
    now = now_cairo()
    payload = load_json(FIXTURES_PATH, None)
    if not isinstance(payload, dict) or not isinstance(payload.get("matches"), list):
        print("fixtures.json مش موجود — مفيش شغل")
        return 1
    fixtures: list[dict] = payload["matches"]

    # أسماء عربية من عند كووورة نفسها لأندية ناقصة، عشان الربط والتطبيق يشتغلوا
    extra_names = 0
    for entry in fixtures:
        for field_en, field_ar in (("home", "home_ar"), ("away", "away_ar")):
            if entry.get(field_ar):
                continue
            english = entry.get(field_en)
            arabic = AR_EXTRA.get(english) if isinstance(english, str) else None
            if arabic:
                entry[field_ar] = arabic
                extra_names += 1

    matcher = Matcher(fixtures)

    cached_payload = load_json(CACHE_PATH, {})
    cache: dict[str, dict] = {}
    if isinstance(cached_payload, dict) and isinstance(cached_payload.get("entries"), dict):
        cache = {str(k): v for k, v in cached_payload["entries"].items() if isinstance(v, dict)}

    channels_cache = load_json(CHANNELS_CACHE_PATH, {})
    channels_cache = channels_cache if isinstance(channels_cache, dict) else {}

    sources_payload = load_json(SOURCES_PATH, {})
    all_sources = sources_payload.get("sources", []) if isinstance(sources_payload, dict) else []
    all_sources = [entry for entry in all_sources if isinstance(entry, dict)]

    tracked = ("commentator", "referee", "referee_ar", "venue", "venue_ar")
    before = {field: sum(1 for match in fixtures if match.get(field)) for field in tracked}
    total = len(fixtures)

    claims: dict[int, dict[str, list[tuple[str, str, str]]]] = {}
    source_log: list[dict] = []
    skipped: list[dict] = []

    def add(target: int, field: str, value: str | None, source: str, proof: str | None) -> None:
        if not value or is_placeholder(value):
            return
        bucket = claims.setdefault(target, {}).setdefault(field, [])
        item = (value, source, proof or "")
        if item not in bucket:
            bucket.append(item)

    # 1) كووورة — المعلق
    print("- kooora commentator tables")
    try:
        rows, rows_sources = kooora_articles()
    except Exception as error:  # noqa: BLE001
        rows, rows_sources = [], [{"name": "kooora.com", "kind": "site", "status": "error", "note": repr(error)[:120]}]
    source_log.extend(rows_sources)
    kooora_hits = kooora_missed = 0
    for row in rows:
        if not row["commentator"]:
            continue
        target, why = matcher.find(f"{row['home']} {row['away']}", row["date"])
        if target is None:
            kooora_missed += 1
            skipped.append({"source": "kooora.com", "match": f"{row['home']} - {row['away']}", "reason": why})
            continue
        add(target, "commentator_ar", row["commentator"], "kooora.com", row["url"])
        kooora_hits += 1
    print(f"  {len(rows)} صف، {kooora_hits} اتطبقوا، {kooora_missed} مش متأكدين")

    # 2) تيليجرام — المعلق والحكم
    print("- telegram channels")
    tg_posts = tg_flag = tg_named = tg_hits = tg_ok = 0
    tg_samples: list[dict] = []
    for source in all_sources:
        if source.get("kind") != "telegram" or source.get("status") != "ok":
            continue
        handle = source.get("handle")
        if not handle:
            continue
        posts = telegram_posts(handle)
        tg_ok += 1
        tg_posts += len(posts)
        hits_here = 0
        for text, proof in posts:
            low = strip_diacritics(text)
            if "معلق" not in low and "حكم" not in low:
                continue
            tg_flag += 1
            target, _why = matcher.find(text, None)
            commentator = extract_name(text, COMMENTATOR_RES, NAME_STOPS)
            referee = extract_name(text, REFEREE_RES, REFEREE_STOPS)
            if commentator or referee:
                tg_named += 1
                if len(tg_samples) < 12:
                    tg_samples.append(
                        {
                            "channel": handle,
                            "post": proof,
                            "name": commentator or referee,
                            "field": "commentator" if commentator else "referee",
                            "matched": target is not None,
                            "text": text[:120],
                        }
                    )
            if target is None or (not commentator and not referee):
                continue
            if commentator:
                add(target, "commentator_ar", commentator, f"telegram:@{handle}", proof)
            if referee:
                add(target, "referee_ar", referee, f"telegram:@{handle}", proof)
            hits_here += 1
        tg_hits += hits_here
    source_log.append(
        {
            "name": "telegram (27 قناة شغالة)",
            "kind": "telegram",
            "status": "ok" if tg_ok else "empty",
            "note": f"{tg_ok} قناة، {tg_posts} بوست، {tg_flag} فيهم كلمة معلق/حكم، {tg_named} فيهم اسم، {tg_hits} اتطبقوا",
        }
    )
    print(f"  {tg_ok} قناة، {tg_posts} بوست، {tg_flag} باسم معلق/حكم، {tg_hits} اتطبقوا")

    # 3) يلا كورة — الملعب والحكم
    print("- yallakora match pages")
    page_checked = page_found = page_failed = 0
    budget = MAX_MATCH_PAGES
    started = now_cairo()
    order = sorted(range(total), key=lambda i: parse_iso(fixtures[i].get("kickoff")) or now)
    for index_i in order:
        if budget <= 0 or now_cairo() - started > PAGE_BUDGET:
            break
        entry = fixtures[index_i]
        kickoff = parse_iso(entry.get("kickoff"))
        if kickoff is not None and abs(kickoff - now) > PAGE_WINDOW:
            continue
        key = str(entry.get("game_id")) if entry.get("game_id") else None
        if not refresh_needed(cache.get(key or "", {}), kickoff, now):
            continue
        cached_channels = channels_cache.get(key or "", {}) if key else {}
        cached_channels = cached_channels if isinstance(cached_channels, dict) else {}
        url = None
        href = cached_channels.get("href")
        match_id = cached_channels.get("match_id")
        if isinstance(href, str) and href:
            url = (href if href.startswith("http") else YALLA_BASE + href).split("#")[0]
        elif isinstance(match_id, int):
            url = f"{YALLA_BASE}/football/match/{match_id}/"
        if not url:
            continue
        budget -= 1
        fields, failure = yalla_officials(url)
        page_checked += 1
        if failure:
            page_failed += 1
            source_log.append(
                {
                    "name": f"yallakora.com (صفحة المباراة {entry.get('game_id')})",
                    "kind": "site",
                    "status": "error",
                    "note": failure[:1200],
                    "url": url,
                }
            )
            time.sleep(PAGE_PAUSE)
            continue
        page_found += 1
        time.sleep(PAGE_PAUSE)
        if key:
            cache.setdefault(key, {}).update(
                {
                    "venue_ar": fields["venue_ar"],
                    "referee_ar": fields["referee_ar"],
                    "commentator_ar": fields["commentator_ar"],
                    "referee_source": "yallakora.com",
                    "venue_source": "yallakora.com",
                    "checked_at": now.isoformat(),
                    "page_url": url,
                }
            )
        for field, value in fields.items():
            if value:
                add(index_i, field, value, "yallakora.com", url)
    source_log.append(
        {
            "name": "yallakora.com (صفحة المباراة: الملعب والحكم)",
            "kind": "site",
            "status": "ok" if page_found else ("error" if page_checked else "skipped"),
            "note": f"{page_checked} صفحة، {page_found} فيها بيانات، {page_failed} فشلت",
        }
    )
    print(f"  {page_checked} صفحة، {page_found} فيها بيانات، {page_failed} فشلت")

    # 4) الحسم: أكتر الأصوات، والتعادل = null
    applied = {"commentator_ar": 0, "referee_ar": 0, "venue_ar": 0}
    evidence: list[dict] = []
    conflicts: list[dict] = []
    for target, fields in claims.items():
        entry = fixtures[target]
        key = str(entry.get("game_id")) if entry.get("game_id") else f"idx-{target}"
        cache_entry = cache.setdefault(key, {})
        for field, values in fields.items():
            votes: dict[str, list[tuple[str, str]]] = {}
            for value, source, proof in values:
                votes.setdefault(value, []).append((source, proof))
            ranked = sorted(votes.items(), key=lambda item: -len(item[1]))
            if len(ranked) > 1 and len(ranked[0][1]) == len(ranked[1][1]):
                conflicts.append(
                    {
                        "game_id": entry.get("game_id"),
                        "match": f"{entry.get('home')} x {entry.get('away')}",
                        "field": field,
                        "reason": "تعادل بين مصدرين",
                        "candidates": [value for value, _ in ranked],
                    }
                )
                continue
            value, proofs = ranked[0]
            if is_placeholder(value):
                continue
            if cache_entry.get(field) and not is_placeholder(cache_entry.get(field)) and cache_entry[field] != value:
                continue
            cache_entry[field] = value
            source_name, proof = proofs[0]
            cache_entry[f"{field}_source"] = source_name
            if proof:
                cache_entry[f"{field}_proof"] = proof
            applied[field] = applied.get(field, 0) + 1
            evidence.append(
                {
                    "game_id": entry.get("game_id"),
                    "match": f"{entry.get('home')} x {entry.get('away')}",
                    "kickoff": entry.get("kickoff"),
                    "field": field,
                    "value": value,
                    "source": source_name,
                    "proof": proof,
                }
            )

    # 5) الكتابة على الملفات التلاتة
    for entry in fixtures:
        key = str(entry.get("game_id")) if entry.get("game_id") else ""
        cached = cache.get(key, {})
        for field in ("commentator", "commentator_ar", "referee", "referee_ar", "venue_ar"):
            if is_placeholder(entry.get(field)):
                entry[field] = None
            if not entry.get(field) and cached.get(field) and not is_placeholder(cached.get(field)):
                entry[field] = cached[field]
        # المعلق العربي هو اللي عندنا، فبيظهر كمان في الحقل الأساسي عشان الشاشة تقراه
        if not entry.get("commentator") and entry.get("commentator_ar") and not is_placeholder(entry.get("commentator_ar")):
            entry["commentator"] = entry["commentator_ar"]
        # الحكم العربي لما مفيش حكم إنجليزي من 365scores
        if not entry.get("referee") and entry.get("referee_ar") and not is_placeholder(entry.get("referee_ar")):
            entry["referee"] = entry["referee_ar"]
        if not entry.get("venue_ar"):
            venue_ar = venue_name_ar(entry.get("venue"))
            entry["venue_ar"] = None if is_placeholder(venue_ar) else venue_ar
    # فحص أخير: أي اسم حكم/معلق مشبه للجملة أو رقم يتشال قبل الكتابة
    removed = sanitize_fixture_doc(payload)
    if removed:
        print(f"officials: شال {len(removed)} اسم مشوه من fixtures")
    write_json(FIXTURES_PATH, payload)

    # matches.json: الكروت بتتطابق مع fixtures بالميعاد والأسماء الإنجليزية
    cards = load_json(MATCHES_PATH, None)
    card_hits = 0
    if isinstance(cards, list):
        by_slot: dict[tuple, dict] = {}
        for entry in fixtures:
            slot = (parse_iso(entry.get("kickoff")), norm_la(entry.get("home")), norm_la(entry.get("away")))
            by_slot[slot] = entry
        for card in cards:
            if not isinstance(card, dict):
                continue
            slot = (parse_iso(card.get("kickoff")), norm_la(card.get("home")), norm_la(card.get("away")))
            source = by_slot.get(slot)
            if source is None:
                continue
            for field in OFFICIAL_FIELDS:
                if source.get(field) and not is_placeholder(source.get(field)):
                    card[field] = source[field]
            card_hits += 1
        write_json(MATCHES_PATH, cards)
    else:
        print("matches.json مش موجود — تخطي")

    # game_details.json
    details = load_json(DETAILS_PATH, None)
    detail_hits = 0
    if isinstance(details, dict) and isinstance(details.get("games"), dict):
        by_id = {str(entry.get("game_id")): entry for entry in fixtures if entry.get("game_id")}
        for game_id, detail in details["games"].items():
            source = by_id.get(str(game_id))
            if not isinstance(detail, dict) or source is None:
                continue
            for field in OFFICIAL_FIELDS:
                if is_placeholder(detail.get(field)):
                    detail[field] = None
                if source.get(field) and not is_placeholder(source.get(field)) and not detail.get(field):
                    detail[field] = source[field]
                    detail_hits += 1
        write_json(DETAILS_PATH, details)
    else:
        print("game_details.json مش موجود — تخطي")

    # 6) الكاش والتقرير
    sanitize_officials_cache(cache)
    write_json(
        CACHE_PATH,
        {
            "updated_at": now.isoformat(),
            "note": "أسماء المعلقين والحكام والملاعب من مصادر نصية — مفيش تخمين",
            "entries": cache,
        },
    )

    after = {field: sum(1 for match in fixtures if match.get(field)) for field in tracked}
    report = {
        "updated_at": now.isoformat(),
        "matches_total": total,
        "commentator_before": before["commentator"],
        "commentator_after": after["commentator"],
        "referee_before": before["referee"],
        "referee_after": after["referee"],
        "referee_arabic_before": before["referee_ar"],
        "referee_arabic_after": after["referee_ar"],
        "venue_before": before["venue"],
        "venue_after": after["venue"],
        "venue_arabic_before": before["venue_ar"],
        "venue_arabic_after": after["venue_ar"],
        "arabic_names_filled": extra_names,
        "matches_json_cards_linked": card_hits,
        "game_details_fields_filled": detail_hits,
        "added_this_run": applied,
        "conflicts_skipped": conflicts,
        "skipped_unmatched": skipped[:40],
        "telegram_samples": tg_samples,
        "sources": source_log,
        "evidence": evidence[:120],
        "blocked_sources": [
            {"name": entry.get("handle") or entry.get("url"), "kind": entry.get("kind"), "status": entry.get("status")}
            for entry in all_sources
            if entry.get("status") != "ok"
        ],
    }
    write_json(REPORT_PATH, report)

    print(
        f"RESULT: معلق {before['commentator']} -> {after['commentator']}/{total} | "
        f"حكم {before['referee']} -> {after['referee']}/{total} | "
        f"حكم عربي {before['referee_ar']} -> {after['referee_ar']} | "
        f"ملعب عربي {before['venue_ar']} -> {after['venue_ar']}/{after['venue']}"
    )
    for item in evidence[:25]:
        print(f"  {item['game_id']} {item['field']:14} {item['value'][:34]:34} {item['source']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
