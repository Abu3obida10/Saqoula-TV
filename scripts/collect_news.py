"""
أخبار الرياضة — طبقة بيانات شريط الأخبار.

بتجمع آخر الأخبار الرياضية من خلاصات RSS عربية حقيقية بس، من غير أي
مكتبة خارجية (urllib + xml.etree من المكتبة القياسية)، بتنضّف العناوين
من HTML، بتحتفظ بآخر 48 ساعة بس، وبتمنع تكرار نفس العنوان، وبتكتب
النتيجة في docs/data/news.json.

المصادر اللي اتراجعت فعليًا وبتشتغل: كووورة (خلاصة كووورة الرسمية اللي
بتنشرها منصتهم)، اليوم السابع (قسم أخبار الرياضة)، والجزيرة نت (بناخد
منها أخبار قسم رياضة بس). لو خلاصة وقعت في يوم، السكربت بيكمّل بالباقي
وبيسجّل حالة كل مصدر في الملف نفسه.
"""

from __future__ import annotations

import datetime as dt
import email.utils
import html
import json
import pathlib
import re
import urllib.request
from xml.etree import ElementTree

# كل مصدر: الاسم اللي هيظهر في الشريط، رابط الخلاصة، والتصنيف المطلوب (لو فيه)
SOURCES: tuple[tuple[str, str, str | None], ...] = (
    (
        "كووورة",
        "https://feeds.footballco.com/kooora/feed/6p5bsxot7te8yick",
        None,
    ),
    (
        "اليوم السابع",
        "https://youm7.com/rss/SectionRss?SectionID=298",
        None,
    ),
    (
        "الجزيرة نت",
        "https://www.aljazeera.net/rss",
        "رياضة",
    ),
)

WINDOW_HOURS = 48
OUT_DIR = pathlib.Path("docs/data")
OUT_FILE = "news.json"
TZ = dt.timezone(dt.timedelta(hours=2))  # توقيت القاهرة
USER_AGENT = "saqoula-tv-news/1.0 (+https://github.com/Abu3obida10/Saqoula-TV)"

ATOM = "{http://www.w3.org/2005/Atom}"
RSS1 = "{http://purl.org/rss/1.0/}"
DC = "{http://purl.org/dc/elements/1.1/}"


def clean_text(raw: str | None) -> str:
    """يشيل وسوم HTML ويفكّ الكيانات ويظبّط المسافات."""
    if not raw:
        return ""
    text = re.sub(r"<[^>]+>", " ", raw)
    text = html.unescape(text)
    return re.sub(r"\s+", " ", text).strip()


def parse_date(raw: str | None) -> dt.datetime | None:
    """يقرا التاريخ بأنواعه الشائعة في الخلاصات، ويرجّع None لو مش معروف."""
    value = (raw or "").strip()
    if not value:
        return None
    try:
        parsed = email.utils.parsedate_to_datetime(value)
    except (TypeError, ValueError):
        parsed = None
    if parsed is not None:
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=dt.timezone.utc)
        return parsed
    try:
        parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=dt.timezone.utc)
    return parsed


def child_text(node: ElementTree.Element, *names: str) -> str | None:
    """أول نص موجود من مجموعة أسماء وسوم محتملة."""
    for name in names:
        found = node.find(name)
        if found is not None and (found.text or "").strip():
            return found.text
    return None


def item_link(node: ElementTree.Element) -> str:
    """رابط الخبر، من <link> أو من href بتاع Atom."""
    text = child_text(node, "link", f"{ATOM}link", f"{RSS1}link")
    if text:
        return text.strip()
    for link in node.findall("link") + node.findall(f"{ATOM}link"):
        href = link.get("href")
        if href:
            return href.strip()
    guid = child_text(node, "guid")
    return guid.strip() if guid else ""


def item_categories(node: ElementTree.Element) -> list[str]:
    values: list[str] = []
    for tag in node.findall("category") + node.findall(f"{ATOM}category"):
        text = (tag.text or "").strip() or (tag.get("term") or "").strip()
        if text:
            values.append(text)
    return values


def fetch(url: str) -> str:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=30) as response:
        charset = None
        content_type = response.headers.get("Content-Type", "")
        match = re.search(r"charset=([\w-]+)", content_type, re.IGNORECASE)
        if match:
            charset = match.group(1)
        return response.read().decode(charset or "utf-8", errors="replace")


def parse_feed(raw: str) -> ElementTree.Element:
    return ElementTree.fromstring(raw.encode("utf-8"))


def collect_source(
    name: str,
    url: str,
    category: str | None,
    now: dt.datetime,
) -> tuple[list[dict], dict]:
    """يرجّع أخبار مصدر واحد + حالة المصدر."""
    status: dict = {
        "source": name,
        "url": url,
        "status": "ok",
        "items": 0,
        "error": None,
        "skipped_old": 0,
        "skipped_undated": 0,
    }
    try:
        root = parse_feed(fetch(url))
    except Exception as error:  # noqa: BLE001 - أي فشل في مصدر ميوقفش الباقي
        status["status"] = "failed"
        status["error"] = f"{type(error).__name__}: {error}"[:200]
        return [], status

    nodes = (
        root.findall("./channel/item")
        or root.findall(f".//{ATOM}entry")
        or root.findall(f".//{RSS1}item")
    )
    cutoff = now - dt.timedelta(hours=WINDOW_HOURS)
    items: list[dict] = []
    seen_titles: set[str] = set()

    for node in nodes:
        if category and category not in item_categories(node):
            continue
        title = clean_text(child_text(node, "title", f"{ATOM}title"))
        link = clean_text(item_link(node))
        published = parse_date(
            child_text(
                node,
                "pubDate",
                f"{ATOM}published",
                f"{ATOM}updated",
                f"{DC}date",
            )
        )
        if not title or not link:
            continue
        if published is None:
            status["skipped_undated"] += 1
            continue
        if published < cutoff:
            status["skipped_old"] += 1
            continue
        key = re.sub(r"\s+", " ", title).lower()
        if key in seen_titles:
            continue
        seen_titles.add(key)
        items.append(
            {
                "title": title,
                "source": name,
                "link": link,
                "published_at": published.astimezone(TZ).isoformat(timespec="seconds"),
            }
        )

    status["items"] = len(items)
    return items, status


def main() -> None:
    now = dt.datetime.now(dt.timezone.utc)
    all_items: list[dict] = []
    sources: list[dict] = []
    seen_titles: set[str] = set()

    for name, url, category in SOURCES:
        items, status = collect_source(name, url, category, now)
        kept = 0
        for item in items:
            key = re.sub(r"\s+", " ", item["title"]).lower()
            if key in seen_titles:
                continue
            seen_titles.add(key)
            all_items.append(item)
            kept += 1
        status["kept"] = kept
        sources.append(status)
        print(f"{name}: {status['status']} — {kept} خبر")

    all_items.sort(key=lambda item: item["published_at"], reverse=True)

    payload = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "count": len(all_items),
        "sources": sources,
        "items": all_items,
    }

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    path = OUT_DIR / OUT_FILE
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"wrote {path} — {len(all_items)} خبر من {sum(1 for s in sources if s['status'] == 'ok')} مصدر")


if __name__ == "__main__":
    main()
