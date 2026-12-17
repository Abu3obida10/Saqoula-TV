#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""وكيل متصفح #1 — مواقع المباريات العربية (كووورة · يلا كورة · في الجول · بطولات).

متصفح حقيقي (Chromium/Playwright، موبايل 390×844، جلسة واحدة لكل موقع، فتح بطيء،
سكرول عادي، مهلات عشوائية 1–3 ثواني، من غير هيدرز غريبة ولا ضغط).

الاستخدام:
    python scripts/browser_arab_sites.py scrape --out /tmp/arab_results.json
    python scripts/browser_arab_sites.py merge /tmp/arab_results.json

 scrape: يقرا docs/data/fixtures.json (matchers + results في نافذة 4 أيام فاتوا
         و7 أيام جايين) ويزور المواقع ويكتب النتايج في ملف JSON مؤقت.
 merge:  يقرا أحدث docs/data/fixtures.json ويكتب الحقول الناقصة بس
         (channels[] / commentator_ar / referee_ar / venue_ar) مع source لكل حقل،
         من غير ما يمسح أو يغيّر أي حقل موجود من مصدر تاني.
"""
from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import random
import re
import sys
import time
import unicodedata

try:
    from zoneinfo import ZoneInfo
except Exception:  # pragma: no cover
    ZoneInfo = None

ROOT = pathlib.Path(__file__).resolve().parent.parent
FIXTURES = ROOT / "docs" / "data" / "fixtures.json"
PROOF = ROOT / "docs" / "data" / "arab_sites_proof.json"
TIMEZONE = "Africa/Cairo"

WINDOW_PAST_DAYS = 4
WINDOW_FUTURE_DAYS = 7
SITE_BUDGET_SEC = 420          # 7 دقايق لكل موقع
TOTAL_BUDGET_SEC = 1500        # 25 دقيقة للكل
MAX_PAGES_PER_SITE = 45

SITES = ["kooora.com", "yallakora.com", "filgoal.com", "btolat.com"]

EMPTY_VALUES = {
    "", "-", "--", "—", "–", "؟", "?", ".", "null", "none", "n/a",
    "لم يحدد", "لم يُحدد", "لم يعلن", "لم يُعلن", "غير معروف", "غير محدد",
    "غير معلن", "لا يوجد", "لا شيء", "لم يتحدد", "يعلن لاحقا", "يعلن لاحقاً",
}

STOP_TOKENS = {
    "نادي", "نادى", "فريق", "إف", "اف", "سي", "اس", "club", "fc", "sc", "cd", "ac", "cf", "afc",
}

BAD_PAGE_PATH = re.compile(r"/(news|team|teams|player|players|article|articles|author|tag|tags|video|videos)/", re.I)


# ------------------------------------------------------------------ helpers

def now_cairo() -> dt.datetime:
    if ZoneInfo is not None:
        return dt.datetime.now(ZoneInfo(TIMEZONE))
    return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))


def parse_iso(value: object) -> dt.datetime | None:
    if not isinstance(value, str) or not value:
        return None
    try:
        parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=dt.timezone(dt.timedelta(hours=2)))
    return parsed


def norm_ar(text: object) -> str:
    s = unicodedata.normalize("NFKC", str(text or ""))
    s = re.sub(r"[\u064B-\u0652\u0670\u0640]", "", s)  # تشكيل وتطويل
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
    s = s.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    s = s.lower()
    s = re.sub(r"[^\w\u0600-\u06FF]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def team_tokens(name: object) -> list[str]:
    out: list[str] = []
    for tok in norm_ar(name).split():
        if tok in STOP_TOKENS:
            continue
        if tok.startswith("ال") and len(tok) > 3:
            tok = tok[2:]
        if len(tok) >= 2 and tok not in out:
            out.append(tok)
    return out


def text_has_team(text_norm: str, name: object) -> bool:
    tokens = team_tokens(name)
    if not tokens:
        return False
    words = set(text_norm.split())
    for tok in tokens:
        if tok in words:
            continue
        if len(tok) >= 4 and tok in text_norm:
            continue
        return False
    return True


def match_in_text(text: str, target: dict) -> bool:
    t = norm_ar(text)
    if not t:
        return False
    home_ok = text_has_team(t, target.get("home")) or (
        target.get("home_en") and text_has_team(t, target["home_en"])
    )
    away_ok = text_has_team(t, target.get("away")) or (
        target.get("away_en") and text_has_team(t, target["away_en"])
    )
    return bool(home_ok and away_ok)


def clean_text(value: object) -> str:
    s = re.sub(r"\s+", " ", str(value or "")).strip(" \t\r\n:-–—|•·")
    return s


def is_placeholder(value: str) -> bool:
    return clean_text(value).lower() in EMPTY_VALUES


def is_person_name(value: str) -> bool:
    v = clean_text(value)
    if not v or is_placeholder(v) or len(v) > 60:
        return False
    if re.search(r"[0-9٠-٩]", v):
        return False
    bad = ("القناة", "القنوات", "الملعب", "الاستاد", "الستاد", "بتوقيت", "اليوم", "غدا", "غداً",
           "معلق", "حكم", "دوري", "كاس", "كأس", "مباراه", "مباراة", "بتاريخ", "المعلق", "الحكم")
    if any(word in norm_ar(v) for word in [norm_ar(b) for b in bad]):
        return False
    words = v.split()
    if not (2 <= len(words) <= 5):
        return False
    if re.search(r"[\u0600-\u06FF]", v):
        return len(v) >= 6
    return 2 <= len(words) <= 4 and all(re.match(r"^[A-Za-z][A-Za-z.'\-]*$", w) for w in words)


def valid_field_value(field: str, value: str) -> bool:
    v = clean_text(value)
    if not v or is_placeholder(v) or len(v) > 80:
        return False
    if field in ("commentator_ar", "referee_ar"):
        return is_person_name(v)
    if field == "venue_ar":
        if not re.search(r"ملعب|استاد|ستاد|أرينا|ارينا|arena|stadium|stadion|ground", v, re.I):
            return False
        if any(w in norm_ar(v) for w in ("دوري", "كاس", "بطوله", "مباراه")):
            return False
        return True
    if field == "channels":
        if re.search(r"\d{1,2}\s*:\s*\d{2}", v):
            return False
        if any(w in v for w in ("بتوقيت", "اليوم", "غدا", "غداً", "معلق", "الحكم", "الملعب")):
            return False
        if re.search(r"[\u0600-\u06FF]", v) or len(v.split()) <= 8:
            return True
        return False
    return False


def split_channels(value: str) -> list[str]:
    parts = re.split(r"\s*(?:،|,|؛|;|\||/|\s\+\s|\sو\s(?=[A-Za-z\u0600-\u06FF]{3}))", value)
    out: list[str] = []
    for part in parts:
        c = clean_text(part)
        if c and valid_field_value("channels", c) and c not in out:
            out.append(c)
    return out


# ------------------------------------------------------- field extraction

LABEL_PATTERNS = {
    "channels": [r"القنوات\s+الناقلة", r"القناة\s+الناقلة", r"القنوات\s+الناقله", r"القناه\s+الناقله",
                 r"القنوات", r"القناة", r"قنوات\s+النقل", r"channel", r"channels"],
    "commentator_ar": [r"معلق\s+المباراة", r"معلق\s+المباراه", r"المعلق", r"التعليق", r"commentator"],
    "referee_ar": [r"حكم\s+المباراة", r"حكم\s+المباراه", r"الحكم", r"طاقم\s+التحكيم", r"referee"],
    "venue_ar": [r"الملعب", r"الاستاد", r"الستاد", r"ملعب\s+المباراة", r"ملعب\s+المباراه",
                 r"venue", r"stadium"],
}

CLASS_HINTS = {
    "venue_ar": ("stadium", "venue", "stad", "estad", "arena", "ground"),
    "referee_ar": ("referee", "refree", "ref_name", "match-referee"),
    "commentator_ar": ("comment", "commentator"),
    "channels": ("channel", "tv"),
}
CLASS_SKIP = {
    "referee_ar": ("channel", "date", "time", "venue", "stadium"),
    "commentator_ar": ("channel", "date", "time", "venue", "stadium"),
    "venue_ar": ("channel", "date", "time"),
    "channels": ("date", "time", "referee", "comment", "venue", "stadium"),
}


def parse_label_lines(text: str) -> dict:
    lines = [clean_text(line) for line in re.split(r"[\r\n]+", text or "")]
    lines = [line for line in lines if line]
    found: dict = {}
    label_re = re.compile(
        r"^\s*(" + "|".join(p for pats in LABEL_PATTERNS.values() for p in pats) + r")\s*[:：\-–—]?\s*(.*)$",
        re.I,
    )
    for index, line in enumerate(lines):
        if len(found) == len(LABEL_PATTERNS):
            break
        match = label_re.match(line)
        if not match:
            continue
        label, value = match.group(1), match.group(2)
        field = None
        for name, pats in LABEL_PATTERNS.items():
            if any(re.fullmatch(pat, label.strip(), re.I) for pat in pats):
                field = name
                break
        if not field or field in found:
            continue
        value = clean_text(value)
        if not value and index + 1 < len(lines):
            nxt = lines[index + 1]
            if not label_re.match(nxt) and len(nxt) <= 90:
                value = nxt
        if not value:
            continue
        if field == "channels":
            channels = split_channels(value)
            if channels:
                found[field] = channels
        elif valid_field_value(field, value):
            found[field] = value
    return found


def extract_class_fields(page) -> dict:
    """مسح العناصر اللي كلاساتها/آي دي بتاعتها بتقول نوع الحقل (زي yallakora)."""
    try:
        items = page.evaluate(
            """() => {
              const out = [];
              const nodes = document.querySelectorAll('[class], [id]');
              let n = 0;
              for (const el of nodes) {
                if (n++ > 4000) break;
                const cls = typeof el.className === 'string' ? el.className : '';
                const id = el.id || '';
                const key = (cls + ' ' + id).toLowerCase();
                if (!key.trim()) continue;
                const txt = (el.innerText || '').trim();
                if (!txt || txt.length > 160) continue;
                out.push([key, txt]);
              }
              return out;
            }"""
        )
    except Exception:
        items = []
    found: dict = {}
    for field, hints in CLASS_HINTS.items():
        best = None
        for key, text in items:
            if not any(hint in key for hint in hints):
                continue
            if any(skip in key for skip in CLASS_SKIP[field]):
                continue
            text = clean_text(text)
            if not text or len(text) > 90:
                continue
            if field == "channels":
                if not valid_field_value("channels", text):
                    continue
            elif not valid_field_value(field, text):
                continue
            if best is None or len(text) > len(best):
                best = text
        if best:
            if field == "channels":
                channels = split_channels(best)
                if channels:
                    found[field] = channels
            else:
                found[field] = best
    return found


def extract_from_page(page) -> dict:
    try:
        text = page.inner_text("body", timeout=15000)
    except Exception:
        text = ""
    by_label = parse_label_lines(text)
    by_class = extract_class_fields(page)
    merged: dict = {}
    for field in ("channels", "commentator_ar", "referee_ar", "venue_ar"):
        if field in by_label:
            merged[field] = by_label[field]
        elif field in by_class:
            merged[field] = by_class[field]
    return merged, text


def extract_time_cairo(text: str) -> str | None:
    m = re.search(r"(?:بتوقيت\s+)?(?:القاهرة|مصر)\D{0,12}(\d{1,2}:\d{2})", text)
    if m:
        return m.group(1)
    return None


# ----------------------------------------------------------- target loading

def load_targets() -> list[dict]:
    data = json.loads(FIXTURES.read_text(encoding="utf-8"))
    now = now_cairo()
    lo = now - dt.timedelta(days=WINDOW_PAST_DAYS)
    hi = now + dt.timedelta(days=WINDOW_FUTURE_DAYS)
    targets: list[dict] = []
    for scope in ("matches", "results"):
        for entry in data.get(scope) or []:
            kickoff = parse_iso(entry.get("kickoff"))
            if kickoff is None or not (lo <= kickoff <= hi):
                continue
            targets.append(
                {
                    "scope": scope,
                    "game_id": entry.get("game_id"),
                    "home": entry.get("home_ar") or entry.get("home"),
                    "away": entry.get("away_ar") or entry.get("away"),
                    "home_en": entry.get("home"),
                    "away_en": entry.get("away"),
                    "kickoff": kickoff,
                    "date": kickoff.astimezone(now.tzinfo).date() if now.tzinfo else kickoff.date(),
                }
            )
    return targets


def record(results: dict, target: dict, fields: dict, site: str, url: str, page_text: str | None = None) -> None:
    if not fields:
        return
    key = f"{target['scope']}:{target['game_id']}"
    rec = results.setdefault(
        key, {"game_id": target["game_id"], "scope": target["scope"], "fields": {}, "proof": []}
    )
    proof = {"site": site, "url": url, "fields": {}}
    for field, value in fields.items():
        proof["fields"][field] = value
        if field == "channels":
            cur = rec["fields"].setdefault("channels", [])
            for channel in value:
                if channel not in cur:
                    cur.append(channel)
        elif not rec["fields"].get(field):
            rec["fields"][field] = value
    if page_text:
        time_text = extract_time_cairo(page_text)
        if time_text:
            proof["time_cairo_on_page"] = time_text
    rec["proof"].append(proof)


# ------------------------------------------------------------ browser glue

def human_pause(page, low: float = 1.0, high: float = 3.0) -> None:
    time.sleep(random.uniform(low, high))


def slow_scroll(page, steps: int = 5) -> None:
    try:
        height = page.evaluate("() => Math.max(document.body.scrollHeight, document.documentElement.scrollHeight)")
        for step in range(1, steps + 1):
            y = int(height * step / steps)
            page.evaluate("(y) => window.scrollTo(0, y)", y)
            time.sleep(random.uniform(0.4, 0.9))
        page.evaluate("() => window.scrollTo(0, 0)")
    except Exception:
        pass


def open_page(page, url: str) -> bool:
    try:
        page.goto(url, wait_until="domcontentloaded", timeout=45000)
    except Exception:
        return False
    try:
        page.wait_for_load_state("networkidle", timeout=8000)
    except Exception:
        pass
    human_pause(page)
    slow_scroll(page)
    return True


def collect_anchors(page) -> list[dict]:
    try:
        return page.evaluate(
            """() => {
              const out = [];
              const links = document.querySelectorAll('a[href]');
              let n = 0;
              for (const a of links) {
                if (n++ > 2500) break;
                const href = a.href || '';
                if (!href || href.startsWith('javascript:') || href.startsWith('#')) continue;
                const own = (a.innerText || '').trim();
                let around = '';
                let el = a.parentElement;
                for (let i = 0; i < 3 && el; i++, el = el.parentElement) {
                  const t = (el.innerText || '').trim();
                  if (t.length > 1) { around = t.slice(0, 180); if (t.length >= own.length && t.length <= 180) break; }
                }
                out.push({href: href.split('#')[0], text: own.slice(0, 160), around: around});
              }
              return out;
            }"""
        )
    except Exception:
        return []


def new_context(browser):
    ua = (
        "Mozilla/5.0 (Linux; Android 13; Pixel 6 Build/TQ3A.230805.001; wv) "
        "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/120.0.6099.230 "
        "Mobile Safari/537.36"
    )
    return browser.new_context(
        viewport={"width": 390, "height": 844},
        screen={"width": 390, "height": 844},
        user_agent=ua,
        locale="ar-EG",
        timezone_id=TIMEZONE,
        device_scale_factor=3,
        is_mobile=True,
        has_touch=True,
    )


def site_stats(stats: dict) -> dict:
    return stats.setdefault("sites", {}).setdefault(
        stats.get("_current_site", "unknown"), {"pages": 0, "ok": 0, "links": 0, "hits": 0, "errors": []}
    )


# ------------------------------------------------------------ site adapters

def pick_candidates(anchors: list[dict], targets: list[dict], href_filter, used_urls: set) -> list[tuple[str, dict]]:
    """يرجّع (url, target) لكل مباراة في النتايج: أحسن لينك مشترك."""
    best: dict[int, tuple[int, str, dict]] = {}
    for anchor in anchors:
        href = anchor.get("href") or ""
        if href in used_urls or not href_filter(href):
            continue
        own = anchor.get("text") or ""
        around = anchor.get("around") or ""
        if len(own) < 2 and len(around) < 2:
            continue
        for target in targets:
            if not match_in_text(own, target) and not match_in_text(around, target):
                continue
            score = len(own) if match_in_text(own, target) else len(around) + 50
            current = best.get(target["game_id"])
            if current is None or score < current[0]:
                best[target["game_id"]] = (score, href, target)
    picked = []
    seen_targets = set()
    for _, href, target in sorted(best.values(), key=lambda item: item[0]):
        if href in used_urls or target["game_id"] in seen_targets:
            continue
        seen_targets.add(target["game_id"])
        picked.append((href, target))
    return picked


def is_match_url(href: str) -> bool:
    path = re.sub(r"^https?://[^/]+", "", href or "")
    if BAD_PAGE_PATH.search(path):
        return False
    return bool(re.search(r"/(match|matches|match-center)(/|$)", path, re.I))


def scrape_match_pages(page, site: str, start_urls: list[str], href_filter, targets: list[dict],
                       results: dict, stats: dict, deadline: float, used_urls: set,
                       max_pages: int = MAX_PAGES_PER_SITE) -> None:
    anchors: list[dict] = []
    for start in start_urls:
        if time.time() > deadline:
            return
        if not open_page(page, start):
            continue
        site_stats(stats)["pages"] += 1
        slow_scroll(page, 7)
        anchors.extend(collect_anchors(page))
        human_pause(page)
        if anchors:
            break
    site_stats(stats)["links"] += len(anchors)
    candidates = pick_candidates(anchors, targets, href_filter, used_urls)
    opened = 0
    for href, target in candidates:
        if opened >= max_pages or time.time() > deadline:
            break
        used_urls.add(href)
        opened += 1
        st = site_stats(stats)
        if not open_page(page, href):
            st["errors"].append(f"open_failed:{href[:80]}")
            continue
        st["pages"] += 1
        if not is_match_url(page.url or href):
            # اتوجّهت لصفحة فريق/خبر مش صفحة مباراة
            continue
        page_text = ""
        try:
            page_text = page.inner_text("body", timeout=15000)
        except Exception:
            pass
        if not match_in_text(page_text, target):
            # الصفحة مش بتاعة الماتش ده (أو لسه محتاجة تحميل) — مش بنخترع
            continue
        fields, page_text = extract_from_page(page)
        if fields:
            record(results, target, fields, site, href, page_text)
            st["hits"] += 1
            st["ok"] += 1
        human_pause(page)


def scrape_kooora(page, targets: list[dict], results: dict, stats: dict, deadline: float, used_urls: set) -> None:
    site = "kooora.com"
    home = "https://www.kooora.com/"
    if time.time() > deadline or not open_page(page, home):
        site_stats(stats)["errors"].append("home_failed")
        return
    site_stats(stats)["pages"] += 1
    slow_scroll(page, 6)
    anchors = collect_anchors(page)
    site_stats(stats)["links"] += len(anchors)

    article_urls: list[str] = []
    for anchor in anchors:
        text = anchor.get("text") or ""
        href = anchor.get("href") or ""
        if not href or href in used_urls:
            continue
        if ("جدول مباريات" in text or "مباريات اليوم" in text or "مباريات الغد" in text) and (
            "kooora.com" in href and ("/news/" in href or "/article" in href or "?goal" in href or "/show/" in href)
        ):
            if href not in article_urls:
                article_urls.append(href)
    # لو مفيش لينكات مقالات بالنص، خد أي لينكات فيها «مباريات» بشرط تكون من كووورة
    if not article_urls:
        for anchor in anchors:
            text = anchor.get("text") or ""
            href = anchor.get("href") or ""
            if "مباريات" in text and "kooora.com" in href and href not in used_urls and href not in article_urls:
                article_urls.append(href)

    for url in article_urls[:6]:
        if time.time() > deadline:
            break
        used_urls.add(url)
        if not open_page(page, url):
            site_stats(stats)["errors"].append(f"article_failed:{url[:80]}")
            continue
        site_stats(stats)["pages"] += 1
        human_pause(page)
        try:
            tables = page.evaluate(
                """() => Array.from(document.querySelectorAll('table')).map(t =>
                  Array.from(t.querySelectorAll('tr')).map(r =>
                    Array.from(r.querySelectorAll('td,th')).map(c => (c.innerText || '').trim()))) """
            )
        except Exception:
            tables = []
        try:
            title = page.title()
            page_text = page.inner_text("body", timeout=15000)
        except Exception:
            title, page_text = "", ""
        article_norms = norm_ar(title + " " + page_text[:4000])
        for table in tables:
            columns: dict[str, int] | None = None
            for row in table:
                cells = [clean_text(c) for c in row]
                if not cells:
                    continue
                joined = " ".join(cells)
                if "المعلق" in joined and ("المباراة" in joined or "المباراه" in joined or "الفريق" in joined):
                    columns = {}
                    for index, cell in enumerate(cells):
                        if "المعلق" in cell:
                            columns["commentator_ar"] = index
                        elif "المباراة" in cell or "المباراه" in cell or "الفريق" in cell:
                            columns["match"] = index
                        elif "القناة" in cell or "القنوات" in cell or "الناقلة" in cell:
                            columns["channels"] = index
                    if "match" not in columns or "commentator_ar" not in columns:
                        columns = None
                    continue
                if columns is None:
                    continue
                if len(cells) <= max(columns.values()):
                    continue
                match_text = cells[columns["match"]]
                parts = [p.strip() for p in re.split(r"\s+(?:-|–|—|×|vs\.?|ضد)\s+", match_text) if p.strip()]
                if len(parts) != 2:
                    continue
                matched_target = None
                for target in targets:
                    if not match_in_text(" ".join(parts), target):
                        continue
                    if not (text_has_team(article_norms, target["home"]) or text_has_team(article_norms, target["away"])):
                        continue
                    matched_target = target
                    break
                if matched_target is None:
                    continue
                fields: dict = {}
                raw_commentator = cells[columns["commentator_ar"]]
                if valid_field_value("commentator_ar", raw_commentator):
                    fields["commentator_ar"] = clean_text(raw_commentator)
                if "channels" in columns:
                    raw_channel = cells[columns["channels"]]
                    channels = split_channels(raw_channel) if not is_placeholder(raw_channel) else []
                    if channels:
                        fields["channels"] = channels
                if fields:
                    record(results, matched_target, fields, site, url, page_text)
                    site_stats(stats)["hits"] += 1
                    site_stats(stats)["ok"] += 1
        human_pause(page)

    # لينكات صفحات الماتشات من كووورة لو موجودة
    match_anchors = [a for a in anchors if "kooora.com" in (a.get("href") or "") and ("/match" in (a.get("href") or "") or "?m=" in (a.get("href") or "")) and not BAD_PAGE_PATH.search(a.get("href") or "")]
    candidates = pick_candidates(match_anchors, targets, lambda h: "kooora.com" in h, used_urls)
    opened = 0
    for href, target in candidates:
        if opened >= 15 or time.time() > deadline:
            break
        used_urls.add(href)
        opened += 1
        if not open_page(page, href):
            continue
        site_stats(stats)["pages"] += 1
        try:
            page_text = page.inner_text("body", timeout=15000)
        except Exception:
            page_text = ""
        if not match_in_text(page_text, target):
            continue
        fields, page_text = extract_from_page(page)
        if fields:
            record(results, target, fields, site, href, page_text)
            site_stats(stats)["hits"] += 1
            site_stats(stats)["ok"] += 1
        human_pause(page)


def scrape_yallakora(page, targets: list[dict], results: dict, stats: dict, deadline: float, used_urls: set) -> None:
    starts = ["https://www.yallakora.com/matches", "https://www.yallakora.com/match-center"]
    href_filter = lambda h: ("yallakora.com" in h) and is_match_url(h)
    scrape_match_pages(page, "yallakora.com", starts, href_filter, targets, results, stats, deadline, used_urls)


def scrape_filgoal(page, targets: list[dict], results: dict, stats: dict, deadline: float, used_urls: set) -> None:
    starts = ["https://www.filgoal.com/matches", "https://www.filgoal.com/"]
    href_filter = lambda h: ("filgoal.com" in h) and is_match_url(h)
    scrape_match_pages(page, "filgoal.com", starts, href_filter, targets, results, stats, deadline, used_urls)


def scrape_btolat(page, targets: list[dict], results: dict, stats: dict, deadline: float, used_urls: set) -> None:
    starts = ["https://www.btolat.com/matches", "https://www.btolat.com/"]
    href_filter = lambda h: ("btolat.com" in h) and is_match_url(h)
    scrape_match_pages(page, "btolat.com", starts, href_filter, targets, results, stats, deadline, used_urls)


# ------------------------------------------------------------------ scrape

def scrape(out_path: str) -> int:
    from playwright.sync_api import sync_playwright

    targets = load_targets()
    print(f"[scrape] targets in window: {len(targets)}")
    results: dict = {}
    stats: dict = {"sites": {}}
    used_urls: set = set()
    started = time.time()
    total_deadline = started + TOTAL_BUDGET_SEC
    adapters = [
        ("kooora.com", scrape_kooora),
        ("yallakora.com", scrape_yallakora),
        ("filgoal.com", scrape_filgoal),
        ("btolat.com", scrape_btolat),
    ]
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True, args=["--no-sandbox", "--disable-dev-shm-usage"])
        for site, adapter in adapters:
            if time.time() > total_deadline:
                stats["sites"][site] = {"pages": 0, "ok": 0, "links": 0, "hits": 0, "errors": ["total_budget_exhausted"]}
                continue
            stats["_current_site"] = site
            stats["sites"].setdefault(site, {"pages": 0, "ok": 0, "links": 0, "hits": 0, "errors": []})
            context = new_context(browser)
            page = context.new_page()
            page.set_default_timeout(30000)
            deadline = min(time.time() + SITE_BUDGET_SEC, total_deadline)
            try:
                adapter(page, targets, results, stats, deadline, used_urls)
            except Exception as error:  # noqa: BLE001 - موقع واقع مش يوقف الباقي
                stats["sites"][site]["errors"].append(f"{type(error).__name__}: {str(error)[:160]}")
            finally:
                try:
                    context.close()
                except Exception:
                    pass
            print(f"[scrape] {site}: {json.dumps(stats['sites'][site], ensure_ascii=False)}")
        browser.close()
    stats.pop("_current_site", None)
    payload = {
        "generated_at": now_cairo().isoformat(),
        "sites": SITES,
        "stats": stats,
        "elapsed_sec": round(time.time() - started, 1),
        "results": list(results.values()),
    }
    pathlib.Path(out_path).write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")
    total_hits = sum(len(v.get("fields", {})) for v in results.values())
    print(f"[scrape] done in {payload['elapsed_sec']}s: {len(results)} matches, {total_hits} field values -> {out_path}")
    return 0


# ------------------------------------------------------------------- merge

def non_empty_counts(data: dict) -> dict:
    counts = {"commentator_ar": 0, "referee_ar": 0, "venue_ar": 0,
              "channels_with_data": 0, "channels_matches_with_any": 0}
    for scope in ("matches", "results"):
        for entry in data.get(scope) or []:
            for field in ("commentator_ar", "referee_ar", "venue_ar"):
                if entry.get(field):
                    counts[field] += 1
            channels = entry.get("channels") or []
            if channels:
                counts["channels_matches_with_any"] += 1
                counts["channels_with_data"] += len([c for c in channels if isinstance(c, dict) and c.get("name")])
    return counts


def merge(results_path: str) -> int:
    payload = json.loads(pathlib.Path(results_path).read_text(encoding="utf-8"))
    data = json.loads(FIXTURES.read_text(encoding="utf-8"))
    before = non_empty_counts(data)
    now = now_cairo()
    by_key: dict = {}
    for scope in ("matches", "results"):
        for entry in data.get(scope) or []:
            by_key[f"{scope}:{entry.get('game_id')}"] = entry

    added = {"commentator_ar": 0, "referee_ar": 0, "venue_ar": 0, "channels": 0}
    same = {"commentator_ar": 0, "referee_ar": 0, "venue_ar": 0, "channels": 0}
    conflicts: list[dict] = []
    applied_proof: list[dict] = []

    for item in payload.get("results", []):
        scope = item.get("scope")
        entry = by_key.get(f"{scope}:{item.get('game_id')}")
        if entry is None:
            continue
        fields = item.get("fields") or {}
        source_info = (item.get("proof") or [{}])[0]
        site = source_info.get("site") or "arab_sites"
        url = source_info.get("url") or ""
        touched = False
        for field in ("commentator_ar", "referee_ar", "venue_ar"):
            value = clean_text(fields.get(field) or "")
            if not value or not valid_field_value(field, value):
                continue
            current = entry.get(field)
            source_key = f"{field}_source"
            if not current:
                entry[field] = value
                entry[source_key] = f"{site}:{url}" if url else site
                added[field] += 1
                touched = True
            elif norm_ar(current) == norm_ar(value):
                same[field] += 1
                if not entry.get(source_key):
                    entry[source_key] = site
            else:
                conflicts.append({"game_id": item.get("game_id"), "field": field,
                                  "kept": current, "ignored": value, "site": site})
        new_channels = [clean_text(c) for c in (fields.get("channels") or []) if clean_text(c)]
        new_channels = [c for c in new_channels if valid_field_value("channels", c)]
        if new_channels:
            existing = entry.get("channels")
            if not isinstance(existing, list):
                existing = []
            existing_norms = set()
            for ch in existing:
                if isinstance(ch, dict):
                    for key in ("name", "name_ar", "name_en", "channel_id"):
                        if ch.get(key):
                            existing_norms.add(norm_ar(ch.get(key)))
            channel_added = 0
            for name in new_channels:
                if norm_ar(name) in existing_norms:
                    same["channels"] += 1
                    continue
                existing.append(
                    {
                        "name": name,
                        "name_ar": name,
                        "name_en": None,
                        "channel_id": None,
                        "platform": None,
                        "commentator": fields.get("commentator_ar"),
                        "kind": "tv",
                        "satellites": [],
                        "sources": [site],
                    }
                )
                existing_norms.add(norm_ar(name))
                channel_added += 1
                added["channels"] += 1
            if channel_added:
                entry["channels"] = existing
                entry["channels_source"] = site
                entry["channels_updated_at"] = now.astimezone(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
                if not entry.get("channel"):
                    entry["channel"] = new_channels[0]
                touched = True
        if touched:
            applied_proof.append(
                {
                    "game_id": item.get("game_id"),
                    "scope": scope,
                    "site": site,
                    "url": url,
                    "fields": {k: v for k, v in fields.items() if v},
                    "proof": item.get("proof") or [],
                }
            )

    after = non_empty_counts(data)
    if added["commentator_ar"] or added["referee_ar"] or added["venue_ar"] or added["channels"]:
        data["arab_sites_updated_at"] = now.isoformat()
        data["arab_sites_sources"] = SITES
        FIXTURES.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    proof_payload = {
        "generated_at": now.isoformat(),
        "stats": payload.get("stats"),
        "elapsed_sec": payload.get("elapsed_sec"),
        "before": before,
        "after": after,
        "added": added,
        "same": same,
        "conflicts": conflicts,
        "matches_updated": applied_proof,
    }
    PROOF.write_text(json.dumps(proof_payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    summary = {"before": before, "after": after, "added": added, "same": same,
               "conflicts": len(conflicts), "matches": len(applied_proof)}
    print("[merge] " + json.dumps(summary, ensure_ascii=False))
    return 0


def main() -> int:
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="cmd", required=True)
    p_scrape = sub.add_parser("scrape")
    p_scrape.add_argument("--out", default="/tmp/arab_results.json")
    p_merge = sub.add_parser("merge")
    p_merge.add_argument("results")
    args = parser.parse_args()
    if args.cmd == "scrape":
        return scrape(args.out)
    if args.cmd == "merge":
        return merge(args.results)
    return 1


if __name__ == "__main__":
    sys.exit(main())
