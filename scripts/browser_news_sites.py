#!/usr/bin/env python3
"""وكيل متصفح «الأخبار والفرق واللاعبين» لتطبيق Espi TV / Saqoula-TV.

بيفتح المواقع الرياضية بمتصفح حقيقي (Playwright + Chromium)، جلسة واحدة لكل
موقع، فتح بطيء وسكرول ومهلات، ويستخرج الأخبار الجديدة بس (عنوان + ملخص + رابط
+ صورة + فريق). المصادر: Marca · AS · Sky Sports · Fabrizio Romano ·
الجزيرة نت (قسم الرياضة) · مواقع الأندية الرسمية (realmadrid.com · manutd.com ·
alahly.com).

القواعد:
  - ممنوع أي خبر مش رياضي: كل خبر يعدّي على scripts/sport_filter.py.
  - الأخبار الجديدة فقط: dedupe بالمحتوى (رابط + عنوان مطبّع + بصمة + تشابه كلمات)
    ضد اللي موجود في docs/data/news.json وضد بعضه.
  - أي خبر أجنبي يتترجم بمحرك الترجمة الموجود scripts/translate.py نفسه
    (title_ar / summary_ar) والكاش docs/data/.translate_cache.json، والنص الأصلي
    في مكانه زي ما هو.
  - بيكتب docs/data/news.json و news_by_team.json و news_report.json، ومش بيلمس app/.

التشغيل:
  python scripts/browser_news_sites.py [--headed] [--max-per-site 15] [--max-translate 300]
"""

from __future__ import annotations

import argparse
import datetime as dt
import email.utils
import hashlib
import html as html_mod
import json
import pathlib
import random
import re
import sys
import time
import unicodedata
import urllib.parse

ROOT = pathlib.Path(__file__).resolve().parents[1]
SCRIPTS_DIR = pathlib.Path(__file__).resolve().parent
DATA_DIR = ROOT / "docs" / "data"
NEWS_FILE = DATA_DIR / "news.json"
BY_TEAM_FILE = DATA_DIR / "news_by_team.json"
REPORT_FILE = DATA_DIR / "news_report.json"

sys.path.insert(0, str(SCRIPTS_DIR))
from sport_filter import (  # noqa: E402
    fingerprint as news_fingerprint,
    is_sports,
    primary_team,
)
from translate import (  # noqa: E402
    Engine,
    clean_text as tr_clean,
    detect_lang,
    is_foreign,
)

TZ = dt.timezone(dt.timedelta(hours=2))
WINDOW_HOURS = 72
FULLTEXT_MAX_CHARS = 4000
PER_TEAM = 10
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

# ------------------------------------------------------------------ المواقع
# link_re: شكل رابط الخبر في الموقع. لو ضيّق زيادة، السكربت بيرجع لوضع مرن
# (نفس الدومين + شيل صفحات الأقسام/الفروع) عشان الموقع ما يغيبش.

BAD_PATHS = re.compile(
    r"/(?:tag|tags|author|authors|category|categories|search|login|signin|sign-in|"
    r"register|signup|privacy|cookies|terms|contact|about|rss|feed|newsletter|"
    r"subscribe|advertise|shop|store|tickets|hospitality|podcast|videos|video|"
    r"photos|gallery|live-scores|scores|results|fixtures|tables?|standings|"
    r"schedule|calendar|calendario|calendarios|clasificacion|clasificaciones|"
    r"horarios|plantillas|estadisticas|membership|members|socios|stadium|tour|museum|foundation|"
    r"academy|apps?|faq|help|careers|legal)(?:[-_/]|\.|$)",
    re.I,
)

SITES: tuple[dict, ...] = (
    {
        "name": "Marca",
        "domain": "marca.com",
        "locale": "es-ES",
        "accept_lang": "es-ES,es;q=0.9,en;q=0.5",
        "urls": ("https://www.marca.com/futbol.html", "https://www.marca.com/"),
        "link_re": r"marca\.com/(?:futbol|real-madrid|futbol-internacional|seleccion|baloncesto|polideportivo)/[^?#]+\.html",
        "trusted": None,
        "team_hint": "",
    },
    {
        "name": "AS",
        "domain": "as.com",
        "locale": "es-ES",
        "accept_lang": "es-ES,es;q=0.9,en;q=0.5",
        "urls": ("https://as.com/futbol/", "https://as.com/"),
        "link_re": r"as\.com/(?:futbol|real_madrid|noticias)/[^?#]+",
        "trusted": None,
        "team_hint": "",
    },
    {
        "name": "Sky Sports",
        "domain": "skysports.com",
        "locale": "en-GB",
        "accept_lang": "en-GB,en;q=0.9",
        "urls": (
            "https://www.skysports.com/football/news",
            "https://www.skysports.com/football",
        ),
        "link_re": r"skysports\.com/(?:football|premier-league|champions-league|la-liga|bundesliga|serie-a)/news/\d+/\d+",
        "trusted": None,
        "team_hint": "",
    },
    {
        "name": "Fabrizio Romano",
        "domain": "thedailybriefing.io",
        "locale": "en-GB",
        "accept_lang": "en-GB,en;q=0.9",
        "urls": (
            "https://thedailybriefing.io/archive",
            "https://www.thedailybriefing.io/archive",
            "https://thedailybriefing.io/",
        ),
        "link_re": r"thedailybriefing\.io/p/[^?#]+",
        "trusted": False,
        "team_hint": "",
    },
    {
        "name": "الجزيرة نت",
        "domain": "aljazeera.net",
        "locale": "ar-EG",
        "accept_lang": "ar-EG,ar;q=0.9,en;q=0.5",
        "urls": ("https://www.aljazeera.net/sport", "https://www.aljazeera.net/sport/"),
        "link_re": r"aljazeera\.net/(?:sport|sports|رياضة)/",
        "trusted": None,
        "team_hint": "",
    },
    {
        "name": "ريال مدريد الرسمي",
        "domain": "realmadrid.com",
        "locale": "en-US",
        "accept_lang": "en-US,en;q=0.9,es;q=0.6",
        "urls": (
            "https://www.realmadrid.com/en-US/news",
            "https://www.realmadrid.com/en-US/football/first-team/news",
            "https://www.realmadrid.com/en-US",
        ),
        "link_re": r"realmadrid\.com/[^?#]+/(?:news|noticias|actualidad)/[^?#]+",
        "trusted": True,
        "team_hint": "ريال مدريد",
    },
    {
        "name": "مانشستر يونايتد الرسمي",
        "domain": "manutd.com",
        "locale": "en-GB",
        "accept_lang": "en-GB,en;q=0.9",
        "urls": (
            "https://www.manutd.com/en/news",
            "https://www.manutd.com/en-US/news",
            "https://www.manutd.com/",
        ),
        "link_re": r"manutd\.com/[^?#]*/news/[^?#]+",
        "trusted": True,
        "team_hint": "مانشستر يونايتد",
    },
    {
        "name": "الأهلي الرسمي",
        "domain": "alahly.com",
        "locale": "ar-EG",
        "accept_lang": "ar-EG,ar;q=0.9,en;q=0.5",
        "urls": (
            "https://www.alahly.com/",
            "https://www.alahly.com/ar/news",
            "https://www.alahly.com/en/news",
        ),
        "link_re": r"alahly\.com/(?!.*(?:shop|tickets|login|register|contact|privacy|terms|about))[^?#]+/[^?#]+",
        "trusted": True,
        "team_hint": "الأهلي",
    },
)

# ------------------------------------------------------------------ نصوص

TITLE_SUFFIX = re.compile(r"\s+[-–—|]\s+[^-–—|]{2,40}$")
DIACRITICS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed]")
STOPWORDS = {
    "the", "and", "for", "with", "from", "that", "this", "have", "will", "into",
    "over", "after", "before", "about", "more", "news", "says", "said", "his",
    "her", "their", "are", "was", "were", "has", "been", "but", "not", "you",
    "في", "من", "على", "عن", "إلى", "الى", "مع", "هذا", "هذه", "التي", "الذي",
    "بعد", "قبل", "خلال", "حتى", "كما", "انه", "أنه", "بين", "عبر", "ضد", "دون",
}


def clean_text(raw: object) -> str:
    if not isinstance(raw, str):
        return ""
    text = re.sub(r"(?is)<(script|style)[^>]*>.*?</\1>", " ", raw)
    text = re.sub(r"<[^>]+>", " ", text)
    text = html_mod.unescape(text)
    text = text.replace("\u200f", " ").replace("\u200e", " ").replace("\xa0", " ")
    return re.sub(r"\s+", " ", text).strip()


def norm_key(text: str) -> str:
    text = DIACRITICS.sub("", text or "")
    text = unicodedata.normalize("NFKD", text)
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = (
        text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
        .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    )
    text = re.sub(r"[^\w\s]", " ", text, flags=re.UNICODE)
    return re.sub(r"\s+", " ", text).strip().lower()


def title_hash(title: str) -> str:
    return hashlib.sha1(norm_key(title).encode("utf-8")).hexdigest()[:16]


def tidy_title(title: str) -> str:
    cleaned = re.sub(r"\s+", " ", title or "").strip()
    trimmed = TITLE_SUFFIX.sub("", cleaned)
    return trimmed if len(trimmed) >= 18 else cleaned


def token_set(text: str) -> set[str]:
    return {w for w in norm_key(text).split() if len(w) >= 4 and w not in STOPWORDS}


def base_link(url: str) -> str:
    raw = clean_text(url or "")
    if not raw:
        return ""
    try:
        parsed = urllib.parse.urlsplit(raw)
    except ValueError:
        return raw
    host = parsed.netloc.lower()
    if host.startswith("www."):
        host = host[4:]
    path = parsed.path.rstrip("/")
    return f"{host}{path}"


def clean_url(value: object) -> str:
    raw = clean_text(value or "")
    if not raw:
        return ""
    if raw.startswith("//"):
        raw = "https:" + raw
    if not raw.lower().startswith(("http://", "https://")):
        return ""
    if raw.lower().endswith((".svg", ".ico")):
        return ""
    return raw.split("#")[0].strip()


def parse_date(raw: object) -> dt.datetime | None:
    if raw is None:
        return None
    if isinstance(raw, (int, float)):
        seconds = float(raw)
        if seconds > 10_000_000_000:
            seconds /= 1000
        try:
            return dt.datetime.fromtimestamp(seconds, tz=dt.timezone.utc)
        except (OverflowError, OSError, ValueError):
            return None
    value = str(raw).strip()
    if not value:
        return None
    try:
        parsed = email.utils.parsedate_to_datetime(value)
        if parsed is not None:
            return parsed if parsed.tzinfo else parsed.replace(tzinfo=dt.timezone.utc)
    except (TypeError, ValueError, IndexError):
        pass
    try:
        parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
        return parsed if parsed.tzinfo else parsed.replace(tzinfo=dt.timezone.utc)
    except ValueError:
        pass
    match = re.search(r"\b(\d{10,13})\b", value)
    if match:
        seconds = int(match.group(1))
        if seconds > 10_000_000_000:
            seconds //= 1000
        try:
            return dt.datetime.fromtimestamp(seconds, tz=dt.timezone.utc)
        except (OverflowError, OSError, ValueError):
            return None
    return None


CATEGORY_RULES: tuple[tuple[str, tuple[str, ...]], ...] = (
    ("ميركاتو", ("انتقال", "ميركاتو", "صفقة", "تعاقد", "يتعاقد", "يوقّع", "يوقع",
                 "ضمّ", "ضم ", "استعارة", "رحيل", "بيع", "شراء", "إنهاء عقد",
                 "تجديد عقد", "عرض رسمي", "شرط جزائي", "transfer", "signing",
                 "signs", "deal", "loan", "contract", "bid", "move to",
                 "fichaje", "ficha", "traspaso", "renovación", "cesión")),
    ("إصابة", ("إصابة", "مصاب", "يغيب", "غياب", "إيقاف", "موقوف", "عملية جراحية",
               "تأهيل", "الرباط الصليبي", "العضلة", "كسر", "التواء", "شرخ",
               "injur", "suspension", "suspended", "out for", "ruled out",
               "fitness", "surgery", "lesión", "lesionado", "baja médica")),
    ("تصريح", ("صرّح", "صرح", "تصريح", "أكد", "أكّد", "كشف", "هاجم", "أشاد",
               "قال ", "يرى أن", "وجه رسالة", "ردّ على", "رد على",
               "said", "says", "claims", "admits", "insists", "slams", "hits back",
               "dijo", "asegura", "aseguró", "declara")),
    ("تحليل", ("تحليل", "لماذا", "كيف ", "أسباب", "تقرير", "دراسة", "مقارنة",
               "رأي", "توقعات", "مستقبل", "analysis", "why ", "how ", "explained",
               "preview", "prediction", "tactical", "análisis", "claves")),
    ("مباراة", ("مباراة", "يلتقي", "يواجه", "فوز", "خسارة", "تعادل", "هدف",
                "أهداف", "نتيجة", "دوري", "كأس", "نهائي", "تأهل", "تشكيل",
                "ملعب", "الشوط", "match", "game", "win", "beat", "draw",
                "goal", "league", "cup", "final", "lineup", "kick-off",
                "partido", "jornada", "liga", "copa", "gol", "alineación")),
)


def classify(title: str, summary: str) -> str:
    haystack = f"{title} {summary}".lower()
    for name, words in CATEGORY_RULES:
        if any(word.lower() in haystack for word in words):
            return name
    return "خبر"


class TeamIndex:
    """فهرس أسماء الفرق من بيانات المشروع (عربي + إنجليزي) — نفس منطق collect_news."""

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
        except Exception:  # noqa: BLE001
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


# ------------------------------------------------------------------ المتصفح

EXTRACT_JS = r"""
() => {
  const norm = (s) => (s || '').replace(/\s+/g, ' ').trim();
  const abs = (u) => {
    if (!u) return '';
    try { return new URL(String(u), location.href).href; } catch (e) { return ''; }
  };
  const pickImage = (scope) => {
    if (!scope) return '';
    const imgs = scope.querySelectorAll ? scope.querySelectorAll('img') : [];
    for (const img of imgs) {
      let src = img.currentSrc || img.src || img.getAttribute('data-src') ||
        img.getAttribute('data-lazy-src') || img.getAttribute('data-original') || '';
      if (!src && img.getAttribute('srcset')) {
        const first = img.getAttribute('srcset').split(',')[0].trim().split(/\s+/)[0];
        src = first || '';
      }
      if (!src) continue;
      if (src.startsWith('data:')) continue;
      const low = src.toLowerCase();
      if (low.indexOf('.svg') >= 0 || low.indexOf('.ico') >= 0) continue;
      if (/(logo|icon|avatar|sprite|placeholder|blank|pixel|1x1|brandmark)/i.test(low)) continue;
      const url = abs(src);
      if (url && url.startsWith('http')) return url;
    }
    return '';
  };
  const seen = new Set();
  const rows = [];
  const push = (row) => {
    if (!row || !row.link || !row.title) return;
    const link = row.link.split('#')[0];
    if (!link || !link.startsWith('http')) return;
    if (seen.has(link)) return;
    seen.add(link);
    row.link = link;
    rows.push(row);
  };

  // 1) روابط فيها عناوين (h1..h4) أو نص طويل
  const anchors = document.querySelectorAll('a[href]');
  for (const a of anchors) {
    const href = abs(a.getAttribute('href'));
    if (!href || !href.startsWith('http')) continue;
    const heading = a.querySelector('h1,h2,h3,h4');
    let title = heading ? norm(heading.innerText) : '';
    if (!title) {
      const full = norm(a.innerText);
      title = full ? full.split('\n')[0] : '';
    }
    if (!title) title = norm(a.getAttribute('aria-label') || a.getAttribute('title') || '');
    if (title.length < 20 || title.length > 300) continue;
    let scope = a.closest('article, li, [class*="card"], [class*="item"], [class*="story"], [class*="news"], [class*="article"], [class*="post"]');
    if (!scope) {
      let parent = a.parentElement;
      for (let i = 0; i < 3 && parent; i++) {
        if (parent.querySelector && parent.querySelector('img, p')) { scope = parent; break; }
        parent = parent.parentElement;
      }
    }
    scope = scope || a;
    let summary = '';
    for (const p of scope.querySelectorAll('p')) {
      const text = norm(p.innerText);
      if (text.length >= 40 && text.toLowerCase() !== title.toLowerCase()) { summary = text; break; }
    }
    let published = '';
    const timeEl = scope.querySelector('time');
    if (timeEl) published = timeEl.getAttribute('datetime') || norm(timeEl.innerText);
    if (!published) {
      for (const el of [scope, a]) {
        if (!el || !el.getAttribute) continue;
        const attr = el.getAttribute('data-date') || el.getAttribute('data-published') ||
          el.getAttribute('data-timestamp') || el.getAttribute('data-time');
        if (attr) { published = attr; break; }
      }
    }
    const image = pickImage(scope) || pickImage(a);
    push({ title, summary, link: href, image, published, via: 'anchor' });
  }

  // 2) JSON-LD (NewsArticle / Article)
  const blocks = document.querySelectorAll('script[type="application/ld+json"]');
  for (const el of blocks) {
    let data;
    try { data = JSON.parse(el.textContent || ''); } catch (e) { continue; }
    const stack = [{ node: data, depth: 0 }];
    let steps = 0;
    while (stack.length && steps < 400) {
      steps++;
      const cur = stack.pop();
      const node = cur.node;
      if (!node || typeof node !== 'object' || cur.depth > 7) continue;
      if (Array.isArray(node)) {
        for (const item of node) stack.push({ node: item, depth: cur.depth + 1 });
        continue;
      }
      const rawType = node['@type'];
      const types = Array.isArray(rawType) ? rawType : [rawType];
      const headline = norm(node.headline || node.name || '');
      let url = node.url || '';
      if (!url && node.mainEntityOfPage) {
        url = typeof node.mainEntityOfPage === 'string'
          ? node.mainEntityOfPage
          : (node.mainEntityOfPage['@id'] || '');
      }
      if (headline.length >= 20 && url && types.some(t => /article|news/i.test(String(t || '')))) {
        let image = '';
        const im = node.image;
        if (typeof im === 'string') image = im;
        else if (Array.isArray(im) && im.length) {
          image = typeof im[0] === 'string' ? im[0] : (im[0].url || '');
        } else if (im && typeof im === 'object') image = im.url || '';
        push({
          title: headline,
          summary: norm(node.description || ''),
          link: abs(url),
          image: abs(image),
          published: node.datePublished || node.dateModified || '',
          via: 'jsonld'
        });
      }
      for (const key of Object.keys(node)) {
        const value = node[key];
        if (value && typeof value === 'object') stack.push({ node: value, depth: cur.depth + 1 });
      }
    }
  }
  return rows.slice(0, 220);
}
"""


def pause(low: float, high: float) -> None:
    time.sleep(random.uniform(low, high))


def host_matches(link: str, domain: str) -> bool:
    try:
        host = urllib.parse.urlsplit(link).netloc.lower()
    except ValueError:
        return False
    if host.startswith("www."):
        host = host[4:]
    return host == domain or host.endswith("." + domain)


SECTION_ROOTS = {
    "", "/", "/futbol", "/deportes", "/news", "/en-us/news", "/en/news", "/ar/news",
    "/sport", "/sports", "/football", "/football/news", "/en-us", "/en", "/ar",
}


def row_matches(site: dict, row: dict, strict: bool) -> bool:
    link = clean_url(row.get("link"))
    if not link or not host_matches(link, site["domain"]):
        return False
    path = urllib.parse.urlsplit(link).path or "/"
    if path.lower().rstrip("/") in SECTION_ROOTS:
        return False
    if BAD_PATHS.search(path):
        return False
    if strict:
        return bool(re.search(site["link_re"], link, re.I))
    last = path.rstrip("/").rsplit("/", 1)[-1]
    return bool(re.search(r"\d", path) or len(last) >= 18)


def build_candidates(site: dict, rows: list[dict], teams: "TeamIndex",
                     now: dt.datetime, strict: bool) -> tuple[list[dict], dict]:
    stats = {"kept": 0, "skipped_old": 0, "skipped_short": 0, "skipped_non_sport": 0}
    out: list[dict] = []
    seen_keys: set[str] = set()
    for row in rows:
        if not row_matches(site, row, strict):
            continue
        title = tidy_title(clean_text(row.get("title")))
        if len(title) < 25:
            stats["skipped_short"] += 1
            continue
        summary = clean_text(row.get("summary") or "")
        if len(summary) > 400:
            summary = summary[:400].rstrip()
        if len(summary) < 30:
            summary = ""
        published = parse_date(row.get("published")) or now
        if published > now + dt.timedelta(hours=6):
            published = now
        if published < now - dt.timedelta(hours=WINDOW_HOURS):
            stats["skipped_old"] += 1
            continue
        check_summary = summary or title
        if not is_sports(title, check_summary, "", site["name"],
                         trusted_source=site.get("trusted")):
            stats["skipped_non_sport"] += 1
            continue
        key = title_hash(title)
        if key in seen_keys:
            continue
        seen_keys.add(key)
        image = clean_url(row.get("image"))
        teams_found = teams.find(f"{title} {check_summary}")
        hint = site.get("team_hint") or ""
        if hint and hint not in teams_found:
            teams_found.insert(0, hint)
        teams_found = teams_found[:4]
        out.append({
            "title": title,
            "summary": summary or title[:400],
            "link": clean_url(row.get("link")),
            "image": image,
            "published": published,
            "source": site["name"],
            "category": classify(title, summary or title),
            "teams": teams_found,
            "hash": key,
        })
        stats["kept"] += 1
    return out, stats


def crawl_site(playwright, site: dict, teams: "TeamIndex", now: dt.datetime,
               args) -> tuple[list[dict], dict]:
    status: dict = {
        "source": site["name"],
        "status": "failed",
        "url": None,
        "rows": 0,
        "kept": 0,
        "tried": [],
        "errors": [],
        "via": "",
    }
    started = time.time()
    browser = None
    try:
        browser = playwright.chromium.launch(
            headless=not args.headed,
            args=[
                "--disable-dev-shm-usage",
                "--no-sandbox",
                "--disable-blink-features=AutomationControlled",
            ],
        )
    except Exception as error:  # noqa: BLE001
        status["errors"].append(f"launch: {type(error).__name__}: {error}"[:200])
        return [], status
    try:
        context = browser.new_context(
            viewport={"width": 1440, "height": 900},
            device_scale_factor=2,
            locale=site["locale"],
            timezone_id="Africa/Cairo",
            user_agent=UA,
            extra_http_headers={"Accept-Language": site["accept_lang"]},
        )
        context.set_default_timeout(30000)
        context.add_init_script(
            "Object.defineProperty(navigator, 'webdriver', {get: () => undefined});"
        )
        page = context.new_page()
        best: list[dict] = []
        for url in site["urls"]:
            if time.time() - started > args.site_budget:
                status["errors"].append("site budget reached")
                break
            status["tried"].append(url)
            try:
                page.goto(url, wait_until="domcontentloaded", timeout=45000)
                pause(2.0, 3.2)
                for _ in range(3):
                    page.mouse.wheel(0, random.randint(700, 1100))
                    pause(0.8, 1.5)
                try:
                    page.wait_for_load_state("networkidle", timeout=6000)
                except Exception:  # noqa: BLE001
                    pass
                rows = page.evaluate(EXTRACT_JS)
            except Exception as error:  # noqa: BLE001
                status["errors"].append(f"{type(error).__name__}: {error}"[:200])
                continue
            rows = rows if isinstance(rows, list) else []
            strict_items, stats = build_candidates(site, rows, teams, now, strict=True)
            relaxed_items: list[dict] = []
            if len(strict_items) < 5:
                relaxed_items, _ = build_candidates(site, rows, teams, now, strict=False)
            if len(relaxed_items) > len(strict_items):
                best = relaxed_items[:84]
                status["via"] = "relaxed"
            else:
                best = strict_items[:84]
                status["via"] = "strict"
            status["rows"] = len(rows)
            status["url"] = url
            status["kept"] = len(best)
            if len(best) >= min(args.max_per_site * 2, 20):
                break
            pause(1.0, 2.0)
        if best:
            status["status"] = "ok"
        else:
            status["errors"].append("no article rows matched")
        return best, status
    except Exception as error:  # noqa: BLE001
        status["errors"].append(f"crawl: {type(error).__name__}: {error}"[:200])
        return [], status
    finally:
        try:
            browser.close()
        except Exception:  # noqa: BLE001
            pass


# ------------------------------------------------------------------ الدمج

def read_json(path: pathlib.Path, default):
    if not path.exists():
        return default
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return default


def write_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


def count_by(items: list[dict], field: str) -> dict[str, int]:
    counts: dict[str, int] = {}
    for item in items:
        key = item.get(field) or "?"
        counts[key] = counts.get(key, 0) + 1
    return dict(sorted(counts.items(), key=lambda pair: -pair[1]))


class DedupeIndex:
    def __init__(self, existing: list[dict]) -> None:
        self.links: set[str] = set()
        self.titles: set[str] = set()
        self.fps: set[str] = set()
        self.tokens: list[set[str]] = []
        for item in existing:
            if not isinstance(item, dict):
                continue
            link = clean_url(item.get("link") or item.get("url") or "")
            if link:
                self.links.add(base_link(link))
            title = tidy_title(clean_text(item.get("title") or ""))
            if title:
                self.titles.add(norm_key(title))
                toks = token_set(title)
                if len(toks) >= 3:
                    self.tokens.append(toks)
            fp = item.get("fingerprint")
            if isinstance(fp, str) and fp:
                self.fps.add(fp)
        if len(self.tokens) > 1500:
            self.tokens = self.tokens[:1500]

    def matches(self, item: dict) -> str:
        link_key = base_link(item.get("link") or "")
        if link_key and link_key in self.links:
            return "link"
        norm = norm_key(item.get("title") or "")
        if norm and norm in self.titles:
            return "title"
        day = item["published"].astimezone(TZ).date().isoformat()
        team = item["teams"][0] if item.get("teams") else primary_team(item["title"])
        fp = news_fingerprint(item["title"], team, day)
        if fp in self.fps:
            return "fingerprint"
        item["fingerprint"] = fp
        toks = token_set(item["title"])
        if len(toks) >= 4:
            for other in self.tokens:
                if len(other) < 4:
                    continue
                inter = len(toks & other)
                if inter and inter / min(len(toks), len(other)) >= 0.72:
                    return "similar"
        return ""

    def add(self, item: dict) -> None:
        link_key = base_link(item.get("link") or "")
        if link_key:
            self.links.add(link_key)
        self.titles.add(norm_key(item["title"]))
        fp = item.get("fingerprint")
        if fp:
            self.fps.add(fp)
        toks = token_set(item["title"])
        if len(toks) >= 3:
            self.tokens.append(toks)


KNOWN_DOMAINS = tuple(site["domain"] for site in SITES)


def browser_item_is_junk(item: dict) -> bool:
    if item.get("source_kind") != "browser":
        return False
    link = clean_url(item.get("link") or "")
    if not link:
        return True
    host = urllib.parse.urlsplit(link).netloc.lower()
    if host.startswith("www."):
        host = host[4:]
    if not any(host == domain or host.endswith("." + domain) for domain in KNOWN_DOMAINS):
        return True
    path = urllib.parse.urlsplit(link).path or "/"
    if BAD_PATHS.search(path):
        return True
    segments = [part for part in path.split("/") if part]
    if len(segments) < 2:
        return True
    return False


def cleanup_browser_items(existing: list[dict]) -> tuple[list[dict], list[dict]]:
    kept: list[dict] = []
    removed: list[dict] = []
    for item in existing:
        if isinstance(item, dict) and browser_item_is_junk(item):
            removed.append(item)
        else:
            kept.append(item)
    return kept, removed


def merge_into_news(new_items: list[dict], now: dt.datetime,
                    statuses: list[dict]) -> tuple[int, int, int]:
    payload = read_json(NEWS_FILE, {})
    if not isinstance(payload, dict):
        payload = {}
    existing = payload.get("items") if isinstance(payload.get("items"), list) else []
    before_count = len(existing)
    before_sources = count_by(existing, "source")
    existing, removed_items = cleanup_browser_items(existing)
    removed_links = {base_link(i.get("link") or "") for i in removed_items}
    removed_titles = {norm_key(i.get("title") or "") for i in removed_items}
    merged = list(existing) + list(new_items)
    merged.sort(key=lambda row: str(row.get("published_at") or ""), reverse=True)
    payload.update({
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "max_items": payload.get("max_items", 400),
        "count": len(merged),
        "with_full_text": sum(1 for item in merged if item.get("full_text")),
        "categories": count_by(merged, "category"),
        "items": merged,
    })
    payload.setdefault("sources", [])
    write_json(NEWS_FILE, payload)

    by_payload = read_json(BY_TEAM_FILE, {})
    if not isinstance(by_payload, dict):
        by_payload = {}
    per_team = int(by_payload.get("per_team") or PER_TEAM)
    teams_map = by_payload.get("teams") if isinstance(by_payload.get("teams"), dict) else {}
    if removed_links or removed_titles:
        for team in list(teams_map.keys()):
            bucket = teams_map.get(team)
            if isinstance(bucket, list):
                teams_map[team] = [
                    row for row in bucket
                    if base_link(row.get("link") or "") not in removed_links
                    and norm_key(row.get("title") or "") not in removed_titles
                ]
    added_team_entries = 0
    for item in sorted(new_items, key=lambda row: row["published_at"], reverse=True):
        for team in item.get("teams") or []:
            bucket = teams_map.setdefault(team, [])
            if not isinstance(bucket, list):
                bucket = []
                teams_map[team] = bucket
            link_key = base_link(item.get("link") or "")
            title_key = norm_key(item.get("title") or "")
            if any(base_link(row.get("link") or "") == link_key or
                   norm_key(row.get("title") or "") == title_key for row in bucket):
                continue
            entry = {
                "title": item["title"],
                "summary": item["summary"][:220],
                "source": item["source"],
                "link": item["link"],
                "image": item["image"],
                "published_at": item["published_at"],
                "category": item["category"],
                "has_full_text": bool(item["full_text"]),
            }
            for key in ("title_ar", "summary_ar"):
                if item.get(key):
                    entry[key] = item[key]
            bucket.append(entry)
            added_team_entries += 1
    for team in list(teams_map.keys()):
        bucket = teams_map[team]
        if isinstance(bucket, list):
            bucket.sort(key=lambda row: str(row.get("published_at") or ""), reverse=True)
            teams_map[team] = bucket[:per_team]
    by_payload.update({
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": WINDOW_HOURS,
        "per_team": per_team,
        "count": len(teams_map),
        "teams": dict(sorted(teams_map.items(), key=lambda pair: len(pair[1]), reverse=True)),
    })
    write_json(BY_TEAM_FILE, by_payload)

    report = read_json(REPORT_FILE, {})
    if not isinstance(report, dict):
        report = {}
    if statuses:
        report["browser_sites"] = statuses
    report["browser_last_run"] = now.astimezone(TZ).isoformat(timespec="seconds")
    if new_items:
        report["browser_added_items"] = len(new_items)
        report["browser_added_team_entries"] = added_team_entries
    report["browser_removed_items"] = int(report.get("browser_removed_items") or 0) + len(removed_items)
    report["browser_before_count"] = before_count
    report["browser_after_count"] = len(merged)
    report["browser_before_sources"] = before_sources
    report["browser_after_sources"] = count_by(merged, "source")
    write_json(REPORT_FILE, report)

    after_with_full = sum(1 for item in merged if item.get("full_text"))
    return before_count, len(merged), after_with_full - before_count


def translate_and_build(item: dict, engine: Engine, args, lang_hint: str = ""):
    title = item["title"]
    summary = item["summary"]
    title_ar = title
    summary_ar = summary
    lang = detect_lang(title)
    translated = False
    if is_foreign(title) or is_foreign(summary):
        if engine.requests < args.max_translate:
            if is_foreign(title):
                result = engine.translate(title)
                if result and result.get("ar"):
                    title_ar = result["ar"]
                    translated = True
                    lang = result.get("lang") or lang
            if is_foreign(summary) and summary != title:
                if engine.requests < args.max_translate:
                    result = engine.translate(summary)
                    if result and result.get("ar"):
                        summary_ar = result["ar"]
                        translated = True
    elif lang_hint:
        lang = lang_hint
    item["title_ar"] = title_ar
    item["summary_ar"] = summary_ar
    item["body_ar"] = summary_ar
    item["lang"] = lang or "ar"
    day = item["published"].astimezone(TZ).date().isoformat()
    team = item["teams"][0] if item.get("teams") else ""
    item["fingerprint"] = news_fingerprint(title, team, day)
    built = {
        "title": item["title"],
        "summary": item["summary"],
        "full_text": "",
        "full_text_chars": 0,
        "image": item.get("image") or "",
        "source": item["source"],
        "link": item["link"],
        "published_at": item["published"].astimezone(TZ).isoformat(timespec="seconds"),
        "category": item["category"],
        "teams": item.get("teams") or [],
        "hash": item["hash"],
        "fingerprint": item["fingerprint"],
        "title_ar": item["title_ar"],
        "summary_ar": item["summary_ar"],
        "body_ar": item["body_ar"],
        "lang": item["lang"],
        "source_kind": "browser",
    }
    return built, translated


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV browser news sites collector")
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--max-per-site", type=int, default=15)
    parser.add_argument("--max-translate", type=int, default=300)
    parser.add_argument("--site-budget", type=float, default=75.0)
    parser.add_argument("--sites", default="", help="comma separated site names (debug)")
    parser.add_argument("--cleanup-only", action="store_true")
    args = parser.parse_args()

    now = dt.datetime.now(dt.timezone.utc)
    teams = TeamIndex()
    payload = read_json(NEWS_FILE, {})
    existing = payload.get("items") if isinstance(payload, dict) and isinstance(payload.get("items"), list) else []
    existing_clean, removed_preview = cleanup_browser_items(existing)
    dedupe = DedupeIndex(existing_clean)
    before_count = len(existing)

    if args.cleanup_only:
        _, after_count, _ = merge_into_news([], now, [])
        print(
            f"browser news cleanup: قبل {before_count} → بعد {after_count} | "
            f"اتشال {len(removed_preview)}"
        )
        for item in removed_preview:
            print(f"  - {item.get('source')}: {str(item.get('title'))[:90]}")
        return 0

    wanted = [name.strip() for name in args.sites.split(",") if name.strip()]
    sites = [site for site in SITES if not wanted or site["name"] in wanted]

    try:
        from playwright.sync_api import sync_playwright
    except Exception as error:  # noqa: BLE001
        print(f"playwright مش متثبت: {error}")
        return 2

    engine = Engine()
    statuses: list[dict] = []
    new_items: list[dict] = []
    skipped_dupes: dict[str, int] = {}
    per_site_new: dict[str, int] = {}
    translated_count = 0

    with sync_playwright() as playwright:
        for site in sites:
            candidates, status = crawl_site(playwright, site, teams, now, args)
            kept_new = 0
            for candidate in candidates:
                if kept_new >= args.max_per_site:
                    break
                day = candidate["published"].astimezone(TZ).date().isoformat()
                team = candidate["teams"][0] if candidate.get("teams") else primary_team(candidate["title"])
                candidate["fingerprint"] = news_fingerprint(candidate["title"], team, day)
                reason = dedupe.matches(candidate)
                if reason:
                    skipped_dupes[reason] = skipped_dupes.get(reason, 0) + 1
                    continue
                built, translated = translate_and_build(candidate, engine, args)
                dedupe.add(candidate)
                new_items.append(built)
                kept_new += 1
                if translated:
                    translated_count += 1
            per_site_new[site["name"]] = kept_new
            status["new"] = kept_new
            statuses.append(status)
            print(
                f"  {site['name']}: {status['status']} — صفوف {status['rows']} → "
                f"مرشحين {status['kept']} → جدد {kept_new} ({status['via'] or '-'})"
            )

    engine.save_cache()

    _, after_count, _ = merge_into_news(new_items, now, statuses)

    print(
        f"browser news: قبل {before_count} → بعد {after_count} | "
        f"جديد {len(new_items)} | مترجم {translated_count} | "
        f"مكرر متشال {sum(skipped_dupes.values())} {skipped_dupes} | "
        f"مواقع نجحت {sum(1 for s in statuses if s['status'] == 'ok')}/{len(statuses)}"
    )
    for status in statuses:
        if status["errors"]:
            print(f"  ! {status['source']}: {'; '.join(status['errors'])[:220]}")
    return 0 if any(s["status"] == "ok" for s in statuses) else 1


if __name__ == "__main__":
    sys.exit(main())
