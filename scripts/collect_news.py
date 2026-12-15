#!/usr/bin/env python3
"""
أخبار غنية + تحليلات — طبقة أخبار Saqoula TV.

١) بيجمع آخر أخبار الرياضة من خلاصات RSS عربية وأوروبية (كووورة، يلا كورة،
   في الجول، اليوم السابع، الجزيرة، بي بي سي عربي، سكاي سبورت عربي، Marca،
   AS، ESPN، Sky Sports، وفابريزيو رومانو لو اتاح مصدر عام)، ومن غير أي
   مكتبة خارجية (urllib + xml.etree + html.parser من المكتبة القياسية).
٢) لكل خبر: عنوان، ملخص، نص كامل (استخراج من صفحة الخبر)، صورة، مصدر،
   تاريخ، تصنيف (ميركاتو / إصابة / مباراة / تصريح / تحليل / خبر)، وفرق مرتبطة.
٣) سقف ٤٠٠ خبر، آخر ٧٢ ساعة، ومن غير تكرار (بصمة على العنوان المتطبع).
٤) بيدمج كمان اللي وكيل تيليجرام بيسحبه من docs/data/news_telegram.json
   و goals_telegram.json لو موجودين.
٥) بيكتب:
   - docs/data/news.json          (كل الأخبار)
   - docs/data/news_by_team.json  (كل فريق → آخر ١٠ أخبار عنه)
   - docs/data/news_report.json   (تقرير الأرقام: كام خبر من كل مصدر، كام
     واحد بنص كامل، كام فريق ليه أخبار، وأخطاء المصادر)

التشغيل: python scripts/collect_news.py [--no-fulltext] [--max-fulltext 120]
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

DATA_DIR = pathlib.Path("docs/data")
NEWS_FILE = DATA_DIR / "news.json"
BY_TEAM_FILE = DATA_DIR / "news_by_team.json"
REPORT_FILE = DATA_DIR / "news_report.json"

WINDOW_HOURS = 72
MAX_ITEMS = 400
MAX_PER_SOURCE = 120          # ما يمنع مصدر واحد يبلع الملف كله
FULLTEXT_MAX_CHARS = 4000
FULLTEXT_TIMEOUT = 15
FETCH_TIMEOUT = 25
PER_TEAM = 10
TZ = dt.timezone(dt.timedelta(hours=2))     # توقيت القاهرة
UA = "Mozilla/5.0 (compatible; SaqoulaTV-News/1.0; +https://github.com/Abu3obida10/Saqoula-TV)"

ATOM = "{http://www.w3.org/2005/Atom}"
RSS1 = "{http://purl.org/rss/1.0/}"
DC = "{http://purl.org/dc/elements/1.1/}"
CONTENT_NS = "{http://purl.org/rss/1.0/modules/content/}"
MEDIA_NS = "{http://search.yahoo.com/mrss/}"

# اسم المصدر، رابط الخلاصة، فلتر تصنيف اختياري (لو الخلاصة فيها كل الأقسام)
SOURCES: tuple[tuple[str, str, str | None], ...] = (
    ("كووورة", "https://feeds.footballco.com/kooora/feed/6p5bsxot7te8yick", None),
    ("يلا كورة", "https://www.yallakora.com/rss/1.0/news.aspx", None),
    ("في الجول", "https://www.filgoal.com/rss/news", None),
    ("اليوم السابع", "https://youm7.com/rss/SectionRss?SectionID=298", None),
    ("الجزيرة نت", "https://www.aljazeera.net/rss", "رياضة"),
    ("بي بي سي عربي", "https://feeds.bbci.co.uk/arabic/sport/rss.xml", None),
    ("سكاي سبورت عربي", "https://www.skysportsarabic.com/feed/", None),
    ("Marca", "https://e00-marca.uecdn.es/rss/portada.xml", None),
    ("AS", "https://feeds.as.com/as/portada", None),
    ("ESPN", "https://www.espn.com/espn/rss/news", None),
    ("Sky Sports", "https://www.skysports.com/rss/12040", None),
    ("Fabrizio Romano", "https://nitter.net/FabrizioRomano/rss", None),
)

# تصنيفات الخبر بترتيب الأولوية: أول تصنيف يتحقق هو اللي بيتسجل
CATEGORY_RULES: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("ميركاتو", ("انتقال", "ميركاتو", "صفقة", "تعاقد", "يتعاقد", "يوقّع", "يوقع",
                 "ضمّ", "ضم ", "استعارة", "رحيل", "بيع", "شراء", "إنهاء عقد",
                 "تجديد عقد", "عرض رسمي", "شرط جزائي", "الميركاتو")),
    ("إصابة", ("إصابة", "مصاب", "يغيب", "غياب", "إيقاف", "موقوف", "عملية جراحية",
               "تأهيل", "الرباط الصليبي", "العضلة", "كسر", "التواء", "شرخ")),
    ("تصريح", ("صرّح", "صرح", "تصريح", "أكد", "أكّد", "كشف", "هاجم", "أشاد",
               "قال ", "يرى أن", "وجه رسالة", "ردّ على", "رد على")),
    ("تحليل", ("تحليل", "لماذا", "كيف ", "أسباب", "تقرير", "دراسة", "مقارنة",
               "رأي", "توقعات", "مستقبل")),
    ("مباراة", ("مباراة", "يلتقي", "يواجه", "يواجهة", "فوز", "خسارة", "تعادل",
                "هدف", "أهداف", "نتيجة", "دوري", "كأس", "نهائي", "تأهل",
                "تشكيل", "ملعب", "الشوط")),
)

IMAGE_HINTS = ("jpg", "jpeg", "png", "webp")


# ---------------------------------------------------------------- نصوص وتواريخ

def clean_text(raw: str | None) -> str:
    """يشيل وسوم HTML ويفكّ الكيانات ويظبط المسافات."""
    if not raw:
        return ""
    text = re.sub(r"(?is)<(script|style)[^>]*>.*?</\1>", " ", raw)
    text = re.sub(r"<[^>]+>", " ", text)
    text = html_mod.unescape(text)
    text = text.replace("\u200f", " ").replace("\u200e", " ").replace("\xa0", " ")
    return re.sub(r"\s+", " ", text).strip()


def norm_key(text: str) -> str:
    """تطبيع للعناوين: من غير تشكيل ولا فرق بين الألف والياء والتاء المربوطة."""
    text = unicodedata.normalize("NFKD", text or "")
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = (text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
                .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و")
                .replace("ئ", "ي"))
    text = re.sub(r"[^\w\s]", " ", text, flags=re.UNICODE)
    return re.sub(r"\s+", " ", text).strip().lower()


def title_hash(title: str) -> str:
    return hashlib.sha1(norm_key(title).encode("utf-8")).hexdigest()[:16]


def parse_date(raw: str | None) -> dt.datetime | None:
    """يقرا التاريخ بأنواعه الشائعة؛ يرجّع None لو مش معروف."""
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
    """بيجيب صفحة كنص، وبيحترم ترميز الرد لو مذكور."""
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "ar,en;q=0.8",
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        charset = None
        match = re.search(r"charset=([\w-]+)", response.headers.get("Content-Type", ""), re.I)
        if match:
            charset = match.group(1)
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
    """مستخرج نص مبسّط: بيجمع الفقرات الحقيقية ويرمي القوايم والهيدر والفوتر."""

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
    """صورة الخبر من وسوم og:image / twitter:image في الصفحة."""
    if not page:
        return ""
    match = re.search(r'(?is)<meta[^>]+property=["\']og:image["\'][^>]+content=["\']([^"\']+)', page)
    if not match:
        match = re.search(r'(?is)<meta[^>]+content=["\']([^"\']+)["\'][^>]+property=["\']og:image', page)
    if not match:
        match = re.search(r'(?is)<meta[^>]+name=["\']twitter:image["\'][^>]+content=["\']([^"\']+)', page)
    return html_mod.unescape(match.group(1)) if match else ""


def extract_article(url: str) -> tuple[str, str]:
    """(نص كامل، صورة og) من صفحة الخبر — بفتح الصفحة مرة واحدة بس."""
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
    text = "\n".join(kept)[:FULLTEXT_MAX_CHARS].strip()
    return text, og


def extract_full_text(url: str) -> str:
    """نص الخبر الكامل بس (للتوافق مع النداءات القديمة)."""
    return extract_article(url)[0]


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
    """صورة الخبر من الـfeed نفسه (والـog بتتجاب مع النص الكامل)."""
    for tag in node.findall("enclosure") + node.findall(f"{MEDIA_NS}content") + node.findall(f"{MEDIA_NS}thumbnail"):
        url = (tag.get("url") or "").strip()
        if url and any(hint in url.lower() for hint in IMAGE_HINTS):
            return url
    raw = (
        child_text(node, f"{CONTENT_NS}encoded", "description", f"{ATOM}summary", f"{ATOM}content") or ""
    )
    match = re.search(r'(?i)<img[^>]+src="([^"]+)"', raw)
    if match:
        return html_mod.unescape(match.group(1))
    return ""


def parse_feed(raw: str) -> ElementTree.Element:
    return ElementTree.fromstring(raw.encode("utf-8"))


# ------------------------------------------------------------------ التصنيف والفرق

def classify(title: str, summary: str) -> str:
    haystack = f"{title} {summary}"
    for name, words in CATEGORY_RULES:
        if any(word in haystack for word in words):
            return name
    return "خبر"


class TeamIndex:
    """فهرس أسماء الفرق (عربي وإنجليزي) من بيانات المشروع نفسه."""

    def __init__(self) -> None:
        self.arabic: dict[str, str] = {}
        self.english: dict[str, str] = {}
        self._load_clubs()
        self._load_from("standings.json", self._scan_standings)
        self._load_from("fixtures.json", self._scan_fixtures)
        self._load_from("fixtures_upcoming.json", self._scan_fixtures)

    def _load_from(self, name: str, scanner) -> None:
        path = DATA_DIR / name
        if not path.exists():
            return
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            return
        try:
            scanner(payload)
        except Exception:      # noqa: BLE001 — ملف بيانات مش متوقع ما يوقفش التشغيلة
            pass

    def _load_clubs(self) -> None:
        path = DATA_DIR / "clubs.json"
        if not path.exists():
            return
        try:
            clubs = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            return
        if not isinstance(clubs, list):
            return
        for club in clubs:
            if isinstance(club, dict):
                self.add(club.get("name"), club.get("name_ar"))

    def _scan_standings(self, payload) -> None:
        competitions = payload.get("competitions") if isinstance(payload, dict) else payload
        for competition in competitions or []:
            if not isinstance(competition, dict):
                continue
            for row in competition.get("rows") or []:
                self.add(row.get("team"), row.get("team_ar"))

    def _scan_fixtures(self, payload: dict) -> None:
        for match in payload.get("matches") or []:
            self.add(match.get("home"), match.get("home_ar"))
            self.add(match.get("away"), match.get("away_ar"))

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
        found.sort(key=len, reverse=True)      # الأطول الأول: «ريال مدريد» قبل «مدريد»
        return found[:limit]


# ------------------------------------------------------------------ تيليجرام

def load_telegram_items(now: dt.datetime) -> list[dict]:
    """يقرا اللي وكيل تيليجرام سحبه، بأي شكل من الأشكال المعقولة."""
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
            title = clean_text(row.get("title") or row.get("text") or row.get("caption") or "")
            if len(title) < 20:
                continue
            link = row.get("link") or row.get("url") or ""
            published = parse_date(row.get("date") or row.get("published_at") or row.get("time")) or now
            if published < now - dt.timedelta(hours=WINDOW_HOURS):
                continue
            items.append(
                {
                    "title": title[:220],
                    "label": "تيليجرام",
                    "summary": clean_text(row.get("summary") or "")[:400],
                    "full_text": clean_text(row.get("full_text") or "")[:FULLTEXT_MAX_CHARS],
                    "image": row.get("image") or "",
                    "link": link,
                    "published": published,
                    "categories": [],
                    "category": "مباراة" if name.startswith("goals") else None,
                }
            )
    return items


# ------------------------------------------------------------------ المجمّع

def collect_source(name: str, url: str, category: str | None, now: dt.datetime) -> tuple[list[dict], dict]:
    status: dict = {"source": name, "url": url, "status": "ok", "items": 0,
                    "error": None, "skipped_old": 0, "skipped_undated": 0}
    try:
        root = parse_feed(fetch(url))
    except Exception as error:      # noqa: BLE001 — مصدر واحد يقع ما يوقفش الباقي
        status["status"] = "failed"
        status["error"] = f"{type(error).__name__}: {error}"[:200]
        return [], status

    nodes = (
        root.findall("./channel/item")
        or root.findall(f".//{ATOM}entry")
        or root.findall(f".//{RSS1}item")
        or []
    )
    cutoff = now - dt.timedelta(hours=WINDOW_HOURS)
    items: list[dict] = []
    for node in nodes:
        if category and category not in item_categories(node):
            continue
        title = clean_text(child_text(node, "title", f"{ATOM}title", f"{RSS1}title"))
        link = clean_text(item_link(node))
        if not title or not link:
            continue
        published = parse_date(
            child_text(node, "pubDate", f"{ATOM}published", f"{ATOM}updated", f"{DC}date")
        )
        if published is None:
            status["skipped_undated"] += 1
            continue
        if published < cutoff:
            status["skipped_old"] += 1
            continue
        body_raw = (
            child_text(node, f"{CONTENT_NS}encoded", "description", f"{ATOM}summary", f"{ATOM}content")
            or ""
        )
        items.append(
            {
                "title": title[:220],
                "label": name,
                "link": link,
                "published": published,
                "summary": clean_text(body_raw)[:400],
                "image": item_image(node),
                "categories": item_categories(node),
                "category": None,
                "full_text": "",
            }
        )
    status["items"] = len(items)
    return items, status


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV news collector")
    parser.add_argument("--no-fulltext", action="store_true", help="اقفش من غير ما تفتح صفحات الأخبار")
    parser.add_argument("--max-fulltext", type=int, default=120, help="أقصى عدد صفحات يتفتح لكل تشغيلة")
    args = parser.parse_args()

    now = dt.datetime.now(dt.timezone.utc)
    teams = TeamIndex()
    print(f"news: فريق في الفهرس {len(teams.arabic)} عربي / {len(teams.english)} إنجليزي")

    raw_items: list[dict] = []
    statuses: list[dict] = []
    for name, url, category in SOURCES:
        items, status = collect_source(name, url, category, now)
        statuses.append(status)
        raw_items.extend(items)
        print(f"  {name}: {status['status']} — {len(items)} خبر في النافذة")

    raw_items.extend(load_telegram_items(now))

    # منع التكرار على مستوى كل المصادر (بصمة العنوان المتطبع)
    seen: dict[str, dict] = {}
    for item in sorted(raw_items, key=lambda row: row["published"], reverse=True):
        key = title_hash(item["title"])
        current = seen.get(key)
        if current is None or len(item.get("summary") or "") > len(current.get("summary") or ""):
            seen[key] = item
    unique_items = list(seen.values())

    # سقف لكل مصدر، وبعدها السقف العام
    per_source: dict[str, int] = {}
    bounded: list[dict] = []
    for item in unique_items:
        label = item.get("label") or "?"
        if per_source.get(label, 0) >= MAX_PER_SOURCE:
            continue
        per_source[label] = per_source.get(label, 0) + 1
        bounded.append(item)

    bounded.sort(key=lambda row: row["published"], reverse=True)
    selected = bounded[:MAX_ITEMS]

    # النص الكامل للأحدث الأول، بالتوازي، وبصفحة واحدة لكل خبر (نص + صورة)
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
        category = item.get("category") or classify(item["title"], f"{item.get('summary','')} {full_text[:600]}")
        enriched.append(
            {
                "title": item["title"],
                "summary": (item.get("summary") or "")[:400],
                "full_text": full_text,
                "full_text_chars": len(full_text),
                "image": item.get("image") or "",
                "source": item.get("label") or "",
                "link": item["link"],
                "published_at": item["published"].astimezone(TZ).isoformat(timespec="seconds"),
                "category": category,
                "teams": teams.find(f"{item['title']} {item.get('summary','')}"),
                "hash": title_hash(item["title"]),
            }
        )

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

    # news_by_team.json — آخر ١٠ أخبار لكل فريق
    by_team: dict[str, list[dict]] = {}
    for item in enriched:
        for team in item["teams"]:
            bucket = by_team.setdefault(team, [])
            if len(bucket) < PER_TEAM:
                bucket.append(
                    {
                        "title": item["title"],
                        "summary": item["summary"][:220],
                        "source": item["source"],
                        "link": item["link"],
                        "image": item["image"],
                        "published_at": item["published_at"],
                        "category": item["category"],
                        "has_full_text": bool(item["full_text"]),
                    }
                )
    write_json(
        BY_TEAM_FILE,
        {
            "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
            "window_hours": WINDOW_HOURS,
            "per_team": PER_TEAM,
            "count": len(by_team),
            "teams": dict(sorted(by_team.items(), key=lambda pair: len(pair[1]), reverse=True)),
        },
    )

    report = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "raw_in_window": len(raw_items),
        "after_dedupe": len(unique_items),
        "selected": len(enriched),
        "with_full_text": payload["with_full_text"],
        "teams_with_news": len(by_team),
        "per_source": _count_by(enriched, "source"),
        "per_category": _count_by(enriched, "category"),
        "source_status": statuses,
    }
    write_json(REPORT_FILE, report)

    print(
        f"news: {len(enriched)} خبر — {payload['with_full_text']} بنص كامل — "
        f"{len(by_team)} فريق ليه أخبار"
    )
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
