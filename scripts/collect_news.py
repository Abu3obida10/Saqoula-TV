#!/usr/bin/env python3
"""
أخبار Saqoula TV — جمع غني، ونص كامل، وتصنيف، وفرق.

بيجمع من ١٢ مصدر (كووورة، يلا كورة، في الجول، اليوم السابع، الجزيرة، بي بي سي
عربي، سكاي سبورت عربي، Marca، AS، ESPN، Sky Sports، فابريزيو رومانو). كل مصدر
ليه روابط بديلة: لو الخلاصة المباشرة اتدفعت بـ403 أو وقعت، بنجرّب خلاصة
Google News للموقع نفسه، فالمصدر ما يغيبش من الشريط.

لكل خبر: عنوان، ملخص، نص كامل من الصفحة، صورة، مصدر، تاريخ، تصنيف، وفرق.
سقف ٤٠٠ خبر، آخر ٧٢ ساعة، من غير تكرار (بصمة على العنوان المتطبع).
بيدمج كمان اللي وكيل تيليجرام سحبه (news_telegram.json / goals_telegram.json)
وبيعيد فلترة الأخبار الموجودة في news.json بالفلتر الرياضي الصارم.

بيكتب: docs/data/news.json · news_by_team.json · news_report.json
مكتبات: urllib + xml.etree + html.parser بس (مفيش تبعيات خارجية).

python scripts/collect_news.py [--no-fulltext] [--max-fulltext 120]
"""

from __future__ import annotations

import argparse
import concurrent.futures
import datetime as dt
import email.utils
import hashlib
import html as html_mod
import json
import pathlib
import re
import sys
import unicodedata
import urllib.request
from html.parser import HTMLParser
from xml.etree import ElementTree

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from sport_filter import (  # noqa: E402
    fingerprint as news_fingerprint,
    is_sports,
    primary_team,
)

DATA_DIR = pathlib.Path("docs/data")
NEWS_FILE = DATA_DIR / "news.json"
BY_TEAM_FILE = DATA_DIR / "news_by_team.json"
REPORT_FILE = DATA_DIR / "news_report.json"

WINDOW_HOURS = 72
MAX_ITEMS = 400
MAX_PER_SOURCE = 120
FULLTEXT_MAX_CHARS = 4000
FULLTEXT_TIMEOUT = 15
FETCH_TIMEOUT = 25
PER_TEAM = 10
TZ = dt.timezone(dt.timedelta(hours=2))
UA = "Mozilla/5.0 (compatible; SaqoulaTV-News/1.0; +https://github.com/Abu3obida10/Saqoula-TV)"

ATOM = "{http://www.w3.org/2005/Atom}"
RSS1 = "{http://purl.org/rss/1.0/}"
DC = "{http://purl.org/dc/elements/1.1/}"
CONTENT_NS = "{http://purl.org/rss/1.0/modules/content/}"
MEDIA_NS = "{http://search.yahoo.com/mrss/}"


def gnews(site: str, lang: str = "ar", country: str = "EG") -> str:
    """خلاصة Google News لمصدر واحد — بتشتغل لما الموقع نفسه يدفع القارئ."""
    return (
        f"https://news.google.com/rss/search?q=site:{site}"
        f"&hl={lang}&gl={country}&ceid={country}:{lang}"
    )


# (اسم المصدر، روابط الخلاصة بالترتيب، فلتر تصنيف اختياري)
SOURCES: tuple[tuple[str, tuple[str, ...], str | None], ...] = (
    ("كووورة", ("https://feeds.footballco.com/kooora/feed/6p5bsxot7te8yick",), None),
    ("يلا كورة", ("https://www.yallakora.com/rss/1.0/news.aspx", gnews("yallakora.com")), None),
    ("في الجول", ("https://www.filgoal.com/rss/news", gnews("filgoal.com")), None),
    ("اليوم السابع", ("https://youm7.com/rss/SectionRss?SectionID=298", gnews("youm7.com")), None),
    ("الجزيرة نت", ("https://www.aljazeera.net/rss", gnews("aljazeera.net")), "رياضة"),
    ("بي بي سي عربي", ("https://feeds.bbci.co.uk/arabic/sport/rss.xml",), None),
    ("سكاي سبورت عربي",
     ("https://www.skysportsarabic.com/feed/", gnews("skysportsarabic.com")), None),
    ("Marca", ("https://e00-marca.uecdn.es/rss/portada.xml",
               gnews("marca.com", "es", "ES")), None),
    ("AS", ("https://feeds.as.com/as/portada", gnews("as.com", "es", "ES")), None),
    ("ESPN", ("https://www.espn.com/espn/rss/news",), None),
    ("Sky Sports", ("https://www.skysports.com/rss/12040",), None),
    ("Fabrizio Romano",
     ("https://nitter.net/FabrizioRomano/rss",
      "https://news.google.com/rss/search?q=%22Fabrizio+Romano%22+transfer&hl=en&gl=US&ceid=US:en"), None),
)

# أول تصنيف يتحقق هو اللي بيتسجل (عربي + إنجليزي للمصادر الأجنبية)
CATEGORY_RULES: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("ميركاتو", ("انتقال", "ميركاتو", "صفقة", "تعاقد", "يتعاقد", "يوقّع", "يوقع",
                 "ضمّ", "ضم ", "استعارة", "رحيل", "بيع", "شراء", "إنهاء عقد",
                 "تجديد عقد", "عرض رسمي", "شرط جزائي", "transfer", "signing",
                 "signs", "deal", "loan", "contract", "bid", "move to")),
    ("إصابة", ("إصابة", "مصاب", "يغيب", "غياب", "إيقاف", "موقوف", "عملية جراحية",
               "تأهيل", "الرباط الصليبي", "العضلة", "كسر", "التواء", "شرخ",
               "injur", "suspension", "suspended", "out for", "ruled out",
               "fitness", "surgery")),
    ("تصريح", ("صرّح", "صرح", "تصريح", "أكد", "أكّد", "كشف", "هاجم", "أشاد",
               "قال ", "يرى أن", "وجه رسالة", "ردّ على", "رد على",
               "said", "says", "claims", "admits", "insists", "slams", "hits back")),
    ("تحليل", ("تحليل", "لماذا", "كيف ", "أسباب", "تقرير", "دراسة", "مقارنة",
               "رأي", "توقعات", "مستقبل", "analysis", "why ", "how ", "explained",
               "preview", "prediction", "tactical")),
    ("مباراة", ("مباراة", "يلتقي", "يواجه", "فوز", "خسارة", "تعادل", "هدف",
                "أهداف", "نتيجة", "دوري", "كأس", "نهائي", "تأهل", "تشكيل",
                "ملعب", "الشوط", "match", "game", "win", "beat", "draw",
                "goal", "league", "cup", "final", "lineup", "kick-off")),
)

IMAGE_HINTS = ("jpg", "jpeg", "png", "webp")
TITLE_SUFFIX = re.compile(r"\s+[-–—|]\s+[^-–—|]{2,40}$")


# ------------------------------------------------------------------ نصوص وتواريخ

def clean_text(raw: str | None) -> str:
    if not raw:
        return ""
    text = re.sub(r"(?is)<(script|style)[^>]*>.*?</\1>", " ", raw)
    text = re.sub(r"<[^>]+>", " ", text)
    text = html_mod.unescape(text)
    text = text.replace("\u200f", " ").replace("\u200e", " ").replace("\xa0", " ")
    return re.sub(r"\s+", " ", text).strip()


def norm_key(text: str) -> str:
    text = unicodedata.normalize("NFKD", text or "")
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = (text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
                .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و")
                .replace("ئ", "ي"))
    text = re.sub(r"[^\w\s]", " ", text, flags=re.UNICODE)
    return re.sub(r"\s+", " ", text).strip().lower()


def title_hash(title: str) -> str:
    return hashlib.sha1(norm_key(title).encode("utf-8")).hexdigest()[:16]


def tidy_title(title: str) -> str:
    """يشيل « - اسم الموقع» اللي Google News بيلزقه في آخر العنوان."""
    cleaned = re.sub(r"\s+", " ", title or "").strip()
    trimmed = TITLE_SUFFIX.sub("", cleaned)
    return trimmed if len(trimmed) >= 18 else cleaned


def parse_date(raw: str | None) -> dt.datetime | None:
    value = (raw or "").strip()
    if not value:
        return None
    try:
        parsed = email.utils.parsedate_to_datetime(value)
    except (TypeError, ValueError):
        parsed = None
    if parsed is None:
        try:
            parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
        except ValueError:
            parsed = None
    if parsed is None:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=dt.timezone.utc)
    return parsed


# ------------------------------------------------------------------ جلب الصفحات

def fetch(url: str, timeout: int = FETCH_TIMEOUT) -> str:
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "ar,en;q=0.8",
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        match = re.search(r"charset=([\w-]+)", response.headers.get("Content-Type", ""), re.I)
        charset = match.group(1) if match else None
        raw = response.read()
    for candidate in (charset, "utf-8", "cp1256", "latin-1"):
        if not candidate:
            continue
        try:
            return raw.decode(candidate)
        except (LookupError, UnicodeDecodeError):
            continue
    return raw.decode("utf-8", errors="replace")


class _Readable(HTMLParser):
    """مستخرج نص مبسّط: فقرات حقيقية بس، ويرمي الهيدر والفوتر والقوايم."""

    SKIP = {"script", "style", "nav", "footer", "header", "aside", "form", "noscript"}

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.paragraphs: list[str] = []
        self._buffer: list[str] = []
        self._in_p = 0
        self._skip = 0

    def handle_starttag(self, tag, attrs):
        if tag in self.SKIP:
            self._skip += 1
        elif tag == "p":
            self._in_p += 1
            self._buffer = []
        elif tag == "br" and self._in_p:
            self._buffer.append(" ")

    def handle_endtag(self, tag):
        if tag in self.SKIP and self._skip:
            self._skip -= 1
        elif tag == "p" and self._in_p:
            self._in_p -= 1
            text = clean_text(" ".join(self._buffer))
            if len(text) >= 60:
                self.paragraphs.append(text)
            self._buffer = []

    def handle_data(self, data):
        if self._in_p and not self._skip:
            self._buffer.append(data)


def _og_image(page: str) -> str:
    if not page:
        return ""
    patterns = (
        r'(?is)<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)',
        r'(?is)<meta[^>]+content=["\']([^"\']+)["\'][^>]+property=["\']og:image',
        r'(?is)<meta[^>]+name=["\']twitter:image["\'][^>]+content=["\']([^"\']+)',
    )
    for pattern in patterns:
        match = re.search(pattern, page)
        if match:
            return html_mod.unescape(match.group(1))
    return ""


def extract_article(url: str) -> tuple[str, str]:
    """(نص كامل، صورة og) — صفحة واحدة تفتح مرة واحدة بس."""
    if not url or not url.startswith("http"):
        return "", ""
    try:
        page = fetch(url, timeout=FULLTEXT_TIMEOUT)
    except Exception:      # noqa: BLE001 — صفحة واحدة تقع ما توقفش التشغيلة
        return "", ""
    if not page or len(page) < 500:
        return "", ""
    og = _og_image(page)
    parser = _Readable()
    try:
        parser.feed(page)
    except Exception:      # noqa: BLE001
        return "", og
    kept: list[str] = []
    seen: set[str] = set()
    for paragraph in parser.paragraphs:
        if paragraph in seen:
            continue
        seen.add(paragraph)
        kept.append(paragraph)
    return "\n".join(kept)[:FULLTEXT_MAX_CHARS].strip(), og


# ------------------------------------------------------------------ قراءة الخلاصة

def child_text(node: ElementTree.Element, *names: str) -> str | None:
    for name in names:
        found = node.find(name)
        if found is not None and (found.text or "").strip():
            return found.text
    return None


def item_link(node: ElementTree.Element) -> str:
    for tag in ("link", f"{ATOM}link", f"{RSS1}link"):
        found = node.find(tag)
        if found is not None:
            if (found.text or "").strip():
                return found.text.strip()
            if found.get("href"):
                return found.get("href", "").strip()
    return ""


def item_categories(node: ElementTree.Element) -> list[str]:
    values: list[str] = []
    for tag in node.findall("category") + node.findall(f"{ATOM}category"):
        text = (tag.text or "").strip() or (tag.get("term") or "").strip()
        if text:
            values.append(text)
    return values


def item_image(node: ElementTree.Element) -> str:
    for tag in (node.findall("enclosure")
                + node.findall(f"{MEDIA_NS}content")
                + node.findall(f"{MEDIA_NS}thumbnail")):
        url = (tag.get("url") or "").strip()
        if url and any(hint in url.lower() for hint in IMAGE_HINTS):
            return url
    raw = child_text(node, f"{CONTENT_NS}encoded", "description",
                     f"{ATOM}summary", f"{ATOM}content") or ""
    match = re.search(r'(?i)<img[^>]+src="([^"]+)"', raw)
    return html_mod.unescape(match.group(1)) if match else ""


def parse_feed(raw: str) -> ElementTree.Element:
    """XML بمسامحة: لو الموقع لزق حاجة بعد نهاية الوثيقة بنقطعها."""
    body = (raw or "").strip()
    if not body:
        raise ValueError("empty feed")
    try:
        return ElementTree.fromstring(body.encode("utf-8"))
    except ElementTree.ParseError:
        for closing in ("</rss>", "</feed>", "</RDF>"):
            index = body.rfind(closing)
            if index > 0:
                return ElementTree.fromstring(body[: index + len(closing)].encode("utf-8"))
        raise


def classify(title: str, summary: str) -> str:
    haystack = f"{title} {summary}".lower()
    for name, words in CATEGORY_RULES:
        if any(word.lower() in haystack for word in words):
            return name
    return "خبر"


class TeamIndex:
    """فهرس أسماء الفرق من بيانات المشروع نفسه (عربي وإنجليزي)."""

    def __init__(self) -> None:
        self.arabic: dict[str, str] = {}
        self.english: dict[str, str] = {}
        self._load_clubs()
        for name in ("standings.json", "fixtures.json", "fixtures_upcoming.json"):
            self._load_from(name)

    def _load_from(self, name: str) -> None:
        path = DATA_DIR / name
        if not path.exists():
            return
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            return
        try:
            if name == "standings.json":
                competitions = payload.get("competitions") if isinstance(payload, dict) else payload
                for competition in competitions or []:
                    if isinstance(competition, dict):
                        for row in competition.get("rows") or []:
                            self.add(row.get("team"), row.get("team_ar"))
            else:
                for match in payload.get("matches") or []:
                    self.add(match.get("home"), match.get("home_ar"))
                    self.add(match.get("away"), match.get("away_ar"))
        except Exception:      # noqa: BLE001
            pass

    def _load_clubs(self) -> None:
        path = DATA_DIR / "clubs.json"
        if not path.exists():
            return
        try:
            clubs = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            return
        for club in clubs if isinstance(clubs, list) else []:
            if isinstance(club, dict):
                self.add(club.get("name"), club.get("name_ar"))

    def add(self, english: str | None, arabic: str | None) -> None:
        english = (english or "").strip()
        arabic = (arabic or "").strip()
        key = norm_key(arabic) if arabic else ""
        if key and len(key) >= 3:
            self.arabic.setdefault(key, arabic)
        key_en = norm_key(english) if english else ""
        if key_en and len(key_en) >= 4:
            self.english.setdefault(key_en, arabic or english)

    def find(self, text: str, limit: int = 4) -> list[str]:
        key = f" {norm_key(text)} "
        found: list[str] = []
        for name_key, display in self.arabic.items():
            if f" {name_key} " in key and display not in found:
                found.append(display)
        for name_key, display in self.english.items():
            if f" {name_key} " in key and display not in found:
                found.append(display)
        found.sort(key=len, reverse=True)
        return found[:limit]


def load_telegram_items(now: dt.datetime) -> list[dict]:
    """اللي وكيل تيليجرام سحبه، بأي شكل معقول."""
    items: list[dict] = []
    for name in ("news_telegram.json", "goals_telegram.json"):
        path = DATA_DIR / name
        if not path.exists():
            continue
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            continue
        rows: list[dict] = []
        if isinstance(payload, dict):
            for key in ("items", "posts", "messages", "news", "goals"):
                value = payload.get(key)
                if isinstance(value, list):
                    rows.extend(row for row in value if isinstance(row, dict))
                elif isinstance(value, dict):
                    rows.extend(row for row in value.values() if isinstance(row, dict))
        elif isinstance(payload, list):
            rows = [row for row in payload if isinstance(row, dict)]
        for row in rows:
            title = tidy_title(clean_text(row.get("title") or row.get("text") or row.get("caption") or ""))
            if len(title) < 12:
                continue
            published = parse_date(row.get("date") or row.get("published_at") or row.get("time")) or now
            if published < now - dt.timedelta(hours=WINDOW_HOURS):
                continue
            telegram_body = clean_text(row.get("body") or row.get("summary") or row.get("full_text") or "")
            if not is_sports(title, telegram_body, telegram_body, "تيليجرام", trusted_source=False):
                continue
            items.append({
                "title": title[:220],
                "label": "تيليجرام",
                "link": row.get("link") or row.get("url") or "",
                "published": published,
                "summary": (clean_text(row.get("summary") or "") or telegram_body)[:400],
                "image": row.get("image") or "",
                "categories": [],
                "category": row.get("cat") if row.get("cat") in ("مباراة", "ميركاتو", "إصابة", "تصريح", "تحليل") else ("مباراة" if name.startswith("goals") else None),
                "full_text": clean_text(row.get("full_text") or row.get("body") or "")[:FULLTEXT_MAX_CHARS],
                "title_ar": row.get("title_ar") or "",
                "summary_ar": row.get("summary_ar") or "",
                "body_ar": row.get("body_ar") or "",
                "fingerprint": row.get("fingerprint") or "",
                "ocr": bool(row.get("ocr")),
                "source_kind": "telegram",
            })
    return items


def load_existing_items(now: dt.datetime) -> list[dict]:
    """الأخبار الموجودة في news.json (آخر 72 ساعة) — بتتعاد فلترتها بالفلتر الجديد."""
    path = NEWS_FILE
    if not path.exists():
        return []
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return []
    rows = payload.get("items") if isinstance(payload, dict) else payload
    if not isinstance(rows, list):
        return []
    cutoff = now - dt.timedelta(hours=WINDOW_HOURS)
    items: list[dict] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        title = tidy_title(clean_text(row.get("title") or ""))
        link = clean_text(row.get("link") or "")
        if not title:
            continue
        published = parse_date(row.get("published_at")) or now
        if published < cutoff:
            continue
        summary = clean_text(row.get("summary") or "")
        full_text = clean_text(row.get("full_text") or "")
        items.append({
            "title": title[:220],
            "label": clean_text(row.get("source") or "") or "?",
            "link": link,
            "published": published,
            "summary": summary[:400],
            "image": row.get("image") or "",
            "categories": [],
            "category": row.get("category"),
            "full_text": full_text[:FULLTEXT_MAX_CHARS],
            "title_ar": row.get("title_ar") or "",
            "summary_ar": row.get("summary_ar") or "",
            "body_ar": row.get("body_ar") or "",
            "fingerprint": row.get("fingerprint") or "",
            "ocr": bool(row.get("ocr")),
            "source_kind": row.get("source_kind") or "",
        })
    return items


def collect_source(name: str, urls: tuple[str, ...], category: str | None,
                   now: dt.datetime) -> tuple[list[dict], dict]:
    """بيجرّب روابط المصدر بالترتيب لحد ما واحد يرجّع أخبار."""
    status: dict = {"source": name, "status": "failed", "items": 0, "url": None,
                    "tried": [], "error": None, "skipped_old": 0, "skipped_undated": 0}
    cutoff = now - dt.timedelta(hours=WINDOW_HOURS)
    errors: list[str] = []
    for url in urls:
        status["tried"].append(url)
        try:
            root = parse_feed(fetch(url))
        except Exception as error:      # noqa: BLE001 — مصدر يقع ما يوقفش الباقي
            errors.append(f"{type(error).__name__}: {error}"[:160])
            continue
        nodes = (root.findall("./channel/item")
                 or root.findall(f".//{ATOM}entry")
                 or root.findall(f".//{RSS1}item") or [])
        items: list[dict] = []
        for node in nodes:
            if category and category not in item_categories(node):
                continue
            title = tidy_title(clean_text(child_text(node, "title", f"{ATOM}title", f"{RSS1}title")))
            link = clean_text(item_link(node))
            if not title or not link:
                continue
            published = parse_date(child_text(node, "pubDate", f"{ATOM}published",
                                              f"{ATOM}updated", f"{DC}date"))
            if published is None:
                status["skipped_undated"] += 1
                continue
            if published < cutoff:
                status["skipped_old"] += 1
                continue
            body = child_text(node, f"{CONTENT_NS}encoded", "description",
                              f"{ATOM}summary", f"{ATOM}content") or ""
            items.append({
                "title": title[:220],
                "label": name,
                "link": link,
                "published": published,
                "summary": clean_text(body)[:400],
                "image": item_image(node),
                "categories": item_categories(node),
                "category": None,
                "full_text": "",
            })
        if items:
            status.update({"status": "ok", "items": len(items), "url": url,
                           "error": "; ".join(errors) or None})
            return items, status
        status["url"] = url
    status["error"] = "; ".join(errors) or "no items in window"
    return [], status


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV news collector")
    parser.add_argument("--no-fulltext", action="store_true")
    parser.add_argument("--max-fulltext", type=int, default=120)
    args = parser.parse_args()

    now = dt.datetime.now(dt.timezone.utc)
    teams = TeamIndex()
    print(f"news: فريق في الفهرس {len(teams.arabic)} عربي / {len(teams.english)} إنجليزي")

    raw_items: list[dict] = []
    statuses: list[dict] = []
    for name, urls, category in SOURCES:
        items, status = collect_source(name, urls, category, now)
        statuses.append(status)
        raw_items.extend(items)
        print(f"  {name}: {status['status']} — {len(items)} خبر في النافذة")

    raw_items.extend(load_telegram_items(now))
    existing_items = load_existing_items(now)
    existing_before_filter = len(existing_items)
    raw_items.extend(existing_items)
    raw_before_filter = len(raw_items)
    telegram_before = sum(1 for item in raw_items if item.get("label") == "تيليجرام")
    removed_per_source: dict[str, int] = {}
    kept_raw: list[dict] = []
    for item in raw_items:
        if is_sports(item.get("title") or "", item.get("summary") or "",
                     item.get("full_text") or "", item.get("label") or ""):
            kept_raw.append(item)
        else:
            label = item.get("label") or "?"
            removed_per_source[label] = removed_per_source.get(label, 0) + 1
    raw_items = kept_raw
    non_sport_removed = raw_before_filter - len(raw_items)
    telegram_after = sum(1 for item in raw_items if item.get("label") == "تيليجرام")

    seen: dict[str, dict] = {}
    for item in sorted(raw_items, key=lambda row: row["published"], reverse=True):
        key = title_hash(item["title"])
        current = seen.get(key)
        if current is None or len(item.get("summary") or "") > len(current.get("summary") or ""):
            seen[key] = item
    unique_items = list(seen.values())
    seen_fps: set[str] = set()
    fp_unique: list[dict] = []
    for item in unique_items:
        day = item["published"].astimezone(TZ).date().isoformat()
        fp = item.get("fingerprint") or news_fingerprint(
            item["title"], primary_team(f"{item['title']} {item.get('summary', '')}"), day
        )
        if fp in seen_fps:
            continue
        seen_fps.add(fp)
        item["fingerprint"] = fp
        fp_unique.append(item)
    unique_items = fp_unique

    per_source: dict[str, int] = {}
    bounded: list[dict] = []
    for item in unique_items:
        label = item.get("label") or "?"
        if per_source.get(label, 0) >= MAX_PER_SOURCE and not item.get("ocr"):
            continue
        per_source[label] = per_source.get(label, 0) + 1
        bounded.append(item)

    bounded.sort(key=lambda row: row["published"], reverse=True)
    ocr_items = [item for item in bounded if item.get("ocr")]
    other_items = [item for item in bounded if not item.get("ocr")]
    selected = sorted(ocr_items + other_items[: max(0, MAX_ITEMS - len(ocr_items))],
                      key=lambda row: row["published"], reverse=True)

    if not args.no_fulltext:
        targets = [item for item in selected if item["link"].startswith("http")][: args.max_fulltext]
        if targets:
            with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
                results = list(pool.map(lambda row: extract_article(row["link"]), targets))
            for item, (text, og) in zip(targets, results):
                if text:
                    item["full_text"] = text
                if og and not item.get("image"):
                    item["image"] = og

    enriched: list[dict] = []
    for item in selected:
        full_text = (item.get("full_text") or "")[:FULLTEXT_MAX_CHARS]
        teams_found = teams.find(f"{item['title']} {item.get('summary','')}")
        day = item["published"].astimezone(TZ).date().isoformat()
        summary_text = (item.get("summary") or "").strip()
        if not summary_text:
            summary_text = (full_text[:240] if full_text else item["title"])[:400]
        if not (item.get("title") or "").strip():
            continue
        entry = {
            "title": item["title"],
            "summary": summary_text[:400],
            "full_text": full_text,
            "full_text_chars": len(full_text),
            "image": item.get("image") or "",
            "source": item.get("label") or "",
            "link": item["link"],
            "published_at": item["published"].astimezone(TZ).isoformat(timespec="seconds"),
            "category": item.get("category") or classify(
                item["title"], f"{item.get('summary','')} {full_text[:600]}"),
            "teams": teams_found,
            "hash": title_hash(item["title"]),
            "fingerprint": item.get("fingerprint") or news_fingerprint(
                item["title"], teams_found[0] if teams_found else "", day),
            "source_kind": item.get("source_kind") or "",
        }
        for key in ("title_ar", "summary_ar", "body_ar"):
            if item.get(key):
                entry[key] = item[key]
        for key in ("ocr",):
            if item.get(key):
                entry[key] = item[key]
        enriched.append(entry)

    payload = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "max_items": MAX_ITEMS,
        "count": len(enriched),
        "with_full_text": sum(1 for item in enriched if item["full_text"]),
        "sources": statuses,
        "categories": _count_by(enriched, "category"),
        "items": enriched,
    }
    write_json(NEWS_FILE, payload)

    by_team: dict[str, list[dict]] = {}
    for item in enriched:
        for team in item["teams"]:
            bucket = by_team.setdefault(team, [])
            if len(bucket) < PER_TEAM:
                bucket.append({
                    "title": item["title"],
                    "summary": item["summary"][:220],
                    "source": item["source"],
                    "link": item["link"],
                    "image": item["image"],
                    "published_at": item["published_at"],
                    "category": item["category"],
                    "has_full_text": bool(item["full_text"]),
                })
    write_json(BY_TEAM_FILE, {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "per_team": PER_TEAM,
        "count": len(by_team),
        "teams": dict(sorted(by_team.items(), key=lambda pair: len(pair[1]), reverse=True)),
    })

    report = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "raw_before_sport_filter": raw_before_filter,
        "non_sport_removed": non_sport_removed,
        "removed_per_source": dict(sorted(removed_per_source.items(), key=lambda pair: -pair[1])),
        "existing_reused": existing_before_filter,
        "raw_in_window": len(raw_items),
        "telegram_in_window": telegram_before,
        "telegram_after_filter": telegram_after,
        "telegram_removed": telegram_before - telegram_after,
        "telegram_complete": sum(
            1 for item in enriched
            if item["source"] == "تيليجرام"
            and item["title"] and len(item["summary"] or item["full_text"] or "") >= 40
        ),
        "after_dedupe": len(unique_items),
        "selected": len(enriched),
        "with_full_text": payload["with_full_text"],
        "teams_with_news": len(by_team),
        "per_source": _count_by(enriched, "source"),
        "per_category": _count_by(enriched, "category"),
        "source_status": statuses,
    }
    write_json(REPORT_FILE, report)

    print(f"news: {len(enriched)} خبر — {payload['with_full_text']} بنص كامل — "
          f"{len(by_team)} فريق ليه أخبار | فلتر رياضي شال {non_sport_removed} من {raw_before_filter} "
          f"| تيليجرام {telegram_before} → {telegram_after}")
    for label, count in sorted(report["per_source"].items(), key=lambda pair: -pair[1]):
        print(f"  {label}: {count}")
    return 0


def _count_by(items: list[dict], field: str) -> dict[str, int]:
    counts: dict[str, int] = {}
    for item in items:
        key = item.get(field) or "?"
        counts[key] = counts.get(key, 0) + 1
    return dict(sorted(counts.items(), key=lambda pair: -pair[1]))


def write_json(path: pathlib.Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


if __name__ == "__main__":
    sys.exit(main())
