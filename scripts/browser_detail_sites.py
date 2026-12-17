                      
"""browser_detail_sites.py — وكيل متصفح #2: تفاصيل المباريات من مواقع البيانات.
مواقع: ysscores.com · fotmob.com · 365scores.com · live-feed.net/tv-guide ·
       elbotola.com · goal.com · flashscore.com
بيشتغل بمتصفح حقيقي (Playwright/Chromium موبايل 390×844، جلسة واحدة لكل موقع،
مهلات 1–3 ثواني، سكرول عادي). لو الموقع رد 403/Cloudflare/تحدي بيبدأ تاني
بمتصفح غير مُعنون (headless=False تحت xvfb) ونفس السلوك البشري ويستنى التحدي.
بياخد لكل مباراة في النافذة (4 أيام فاتت + 7 أيام جاية):
  القنوات (بالأقمار والترددات) · المعلق · الحكم · الملعب · التشكيل لو متاح ·
  آخر 5 نتائج · الترتيب.
قواعد:
  - ممنوع اختراع أي قيمة: اللي الموقع مش راجعه بيتكتب null / مش بيتكتبش.
  - كل حقل بيتسجل معاه مصدره المميز "browser-<site>" وأثر (proof) = لينك الصفحة.
  - الملفات: scripts/ بس + docs/data/ — ممنوع أي لمس لـ app/.
  - بنكتب docs/data/fixtures.json و docs/data/officials.json + كاش وتقرير.
  - الإدخال الموجود من مصادر تانية مش بيتمسح ومش بيتبدّل؛ بنملأ الناقص بس
    (أو نحدّث نفس المصدر لو هو اللي كتبه قبل كده).
"""
from __future__ import annotations
import argparse
import datetime as dt
import json
import os
import pathlib
import random
import re
import sys
import time
import traceback
ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA = ROOT / "docs" / "data"
FIXTURES = DATA / "fixtures.json"
OFFICIALS = DATA / "officials.json"
REPORT = DATA / "browser_detail_sites_report.json"
CACHE = DATA / "browser_detail_sites_cache.json"
SITE_NAMES = [
    "ysscores",
    "fotmob",
    "365scores",
    "livefeed",
    "elbotola",
    "goal",
    "flashscore",
]
SITE_LABEL = {
    "ysscores": "browser-ysscores",
    "fotmob": "browser-fotmob",
    "365scores": "browser-365scores",
    "livefeed": "browser-live-feed",
    "elbotola": "browser-elbotola",
    "goal": "browser-goal",
    "flashscore": "browser-flashscore",
}
SITE_URL = {
    "ysscores": "https://www.ysscores.com/ar/",
    "fotmob": "https://www.fotmob.com/",
    "365scores": "https://www.365scores.com/ar",
    "livefeed": "https://live-feed.net/tv-guide",
    "elbotola": "https://www.elbotola.com/",
    "goal": "https://www.goal.com/ar",
    "flashscore": "https://www.flashscore.com/",
}
UA_MOBILE = (
    "Mozilla/5.0 (Linux; Android 11; SM-A515F) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
)
BLOCK_MARKERS = (
    "just a moment", "checking your browser", "attention required", "access denied",
    "verify you are human", "cf-challenge", "cf_chl", "challenge-platform",
    "captcha", "cloudflare", "too many requests", "403 forbidden", "ddos-guard",
    "طلب غير مصرح", "تم حظر", "التحقق من المتصفح",
)
FIELD_GROUPS = {
    "channels": lambda m: bool(m.get("channels")),
    "satellites": lambda m: bool(m.get("satellites")),
    "commentator": lambda m: bool(m.get("commentator") or m.get("commentator_ar")),
    "referee": lambda m: bool(m.get("referee") or m.get("referee_ar")),
    "venue": lambda m: bool(m.get("venue") or m.get("venue_ar")),
    "lineups": lambda m: bool(m.get("lineups")) or bool(m.get("lineups_available")),
    "last5": lambda m: bool(m.get("last5_home") or m.get("last5_away")),
    "standings": lambda m: bool(m.get("standings_home") or m.get("standings_away")),
}
STOP_TOKENS = {
    "fc", "sc", "cf", "ac", "afc", "club", "the", "team", "de", "cd", "ca", "ud",
    "rcd", "sv", "tsg", "vfb", "as", "us", "ss", "cs", "al", "el", "نادي", "فريق",
    "ال", "و",
}
def log(*args):
    print(*args, flush=True)
def pause(a=2.0, b=5.0):
    time.sleep(random.uniform(a, b))
def now_cairo() -> dt.datetime:
    try:
        from zoneinfo import ZoneInfo
        return dt.datetime.now(ZoneInfo("Africa/Cairo"))
    except Exception:                
        return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))
def load_json(path: pathlib.Path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default
def write_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(payload, ensure_ascii=False, indent=1)
    path.write_text(text + "\n", encoding="utf-8")
    log(f"wrote {path} ({len(text)} bytes)")
def clean(value):
    if not isinstance(value, str):
        return None
    text = re.sub(r"\s+", " ", value).strip(" \t\r\n\u200f\u200e-–—|:•")
    if not text or text.lower() in ("unknown", "غير معروف", "n/a", "null", "-", "--", "؟", "لم يعلن"):
        return None
    return text
def parse_iso(value):
    if not isinstance(value, str) or not value:
        return None
    try:
        parsed = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None
    return parsed
def in_cairo(value: dt.datetime | None, tz) -> dt.datetime | None:
    if value is None:
        return None
    if value.tzinfo is None:
        return value.replace(tzinfo=tz)
    return value.astimezone(tz)
def has_arabic(text) -> bool:
    return isinstance(text, str) and bool(re.search(r"[\u0600-\u06ff]", text))
def strip_diacritics(value: str) -> str:
    return re.sub("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]", "", value or "")
def norm_name(value) -> str:
    if not isinstance(value, str):
        return ""
    text = strip_diacritics(value).lower()
    text = re.sub("[إأآا]", "ا", text)
    text = text.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    text = re.sub(r"[^\w\u0600-\u06ff]+", " ", text)
    return re.sub(r"\s+", " ", text).strip()
def name_tokens(value) -> set[str]:
    return {w for w in norm_name(value).split() if w and w not in STOP_TOKENS and len(w) > 1}
def side_ok(left_names, right_names) -> bool:
    for left in left_names:
        for right in right_names:
            nl, nr = norm_name(left), norm_name(right)
            if not nl or not nr:
                continue
            if nl == nr:
                return True
            tl, tr = set(nl.split()) - STOP_TOKENS, set(nr.split()) - STOP_TOKENS
            if tl and tr:
                inter = tl & tr
                if inter and (len(inter) / min(len(tl), len(tr)) >= 0.6 or any(len(w) >= 5 for w in inter)):
                    return True
            if len(nl) >= 4 and len(nr) >= 4 and (nl in nr or nr in nl):
                return True
    return False
def team_matches(entry: dict, home: str | None, away: str | None) -> bool:
    if not home or not away:
        return False
    home_names = [entry.get("home"), entry.get("home_ar")]
    away_names = [entry.get("away"), entry.get("away_ar")]
    return side_ok(home_names, [home]) and side_ok(away_names, [away])
def find_fixture(entries: list[dict], home, away, day: dt.date | None = None,
                 tz=None, window: set[int] | None = None):
    """أول مباراة مطابقة (فريقين مع بعض) — لو أكتر من واحدة بيرجع None."""
    hits = []
    for idx, entry in enumerate(entries):
        if window is not None and idx not in window:
            continue
        if not team_matches(entry, home, away):
            continue
        if day is not None:
            kickoff = parse_iso(entry.get("kickoff"))
            cairo = in_cairo(kickoff, tz) if (kickoff and tz) else kickoff
            if cairo is not None and cairo.date() != day:
                continue
        hits.append(idx)
    return hits[0] if len(hits) == 1 else None
def window_indices(entries: list[dict], now: dt.datetime, back=4, ahead=7) -> list[int]:
    today = now.date()
    start = today - dt.timedelta(days=back)
    end = today + dt.timedelta(days=ahead)
    out = []
    for idx, entry in enumerate(entries):
        kickoff = parse_iso(entry.get("kickoff"))
        if kickoff is None:
            continue
        cairo = in_cairo(kickoff, now.tzinfo)
        if start <= cairo.date() <= end:
            out.append(idx)
    return out
def counts(entries: list[dict], indices: list[int]) -> dict[str, int]:
    return {name: sum(1 for i in indices if fn(entries[i])) for name, fn in FIELD_GROUPS.items()}
def count_all(entries: list[dict]) -> dict[str, int]:
    keys = (
        "channel", "channels", "commentator", "commentator_ar", "referee", "referee_ar",
        "venue", "venue_ar", "lineups", "last5_home", "last5_away", "standings_home",
        "standings_away",
    )
    return {k: sum(1 for m in entries if m.get(k)) for k in keys}
class Browser:
    """جلسة Chromium موبايل + رجوع تلقائي لمتصفح غير مُعنون لو فيه تحدي."""
    def __init__(self, headed: bool = False):
        self.headed_pref = headed
        self.pw = None
        self.browser = None
        self.context = None
        self.page = None
        self.headed = headed
        self.events: list[dict] = []
    def _launch(self, headed: bool):
        self.close()
        from playwright.sync_api import sync_playwright
        if self.pw is None:
            self.pw = sync_playwright().start()
        self.headed = headed
        self.browser = self.pw.chromium.launch(
            headless=not headed,
            args=["--disable-dev-shm-usage", "--no-sandbox", "--disable-blink-features=AutomationControlled"],
        )
        self.context = self.browser.new_context(
            viewport={"width": 390, "height": 844},
            device_scale_factor=2,
            is_mobile=True,
            has_touch=True,
            locale="ar-EG",
            timezone_id="Africa/Cairo",
            user_agent=UA_MOBILE,
            extra_http_headers={"Accept-Language": "ar,en;q=0.8"},
        )
        self.context.set_default_timeout(45000)
        self.page = self.context.new_page()
    def ensure(self):
        if self.page is None:
            try:
                self._launch(self.headed_pref)
            except Exception as error:                
                log("تعذر فتح chromium:", error)
                raise
    def close(self):
        try:
            if self.context is not None:
                self.context.close()
        except Exception:                
            pass
        try:
            if self.browser is not None:
                self.browser.close()
        except Exception:                
            pass
        self.context = self.browser = self.page = None
    def quit(self):
        self.close()
        try:
            if self.pw is not None:
                self.pw.stop()
        except Exception:                
            pass
        self.pw = None
    def human(self, page=None, steps=2):
        page = page or self.page
        try:
            for _ in range(steps):
                page.mouse.move(random.randint(40, 340), random.randint(80, 760))
                page.mouse.wheel(0, random.randint(120, 420))
                pause(2.0, 4.0)
        except Exception:                
            pass
    def blocked(self, page=None) -> bool:
        page = page or self.page
        try:
            title = (page.title() or "").lower()
            body = (page.inner_text("body")[:4000] or "").lower()
            html = (page.content()[:6000] or "").lower()
        except Exception:                
            return True
        hay = title + " " + body + " " + html
        return any(marker in hay for marker in BLOCK_MARKERS)
    def wait_challenge(self, page=None, timeout=55.0):
        page = page or self.page
        start = time.time()
        while time.time() - start < timeout:
            if not self.blocked(page):
                return True
            self.human(page, 1)
            pause(2.0, 3.5)
        return not self.blocked(page)
    def goto(self, url: str, wait="domcontentloaded", timeout=60000) -> dict:
        """فتح صفحة: headless الأول، ولو تحدي/403 → غير مُعنون + انتظار التحدي."""
        self.ensure()
        result = {"url": url, "status": None, "blocked": False, "headed": self.headed, "error": None}
        try:
            response = self.page.goto(url, wait_until=wait, timeout=timeout)
            result["status"] = response.status if response else None
            pause(2.0, 4.5)
            self.human(self.page, 1)
            blocked = self.blocked(self.page) or (result["status"] in (403, 429, 503))
            if blocked:
                wait_after = False
                if self.wait_challenge(self.page, 45.0):
                    blocked = False
                    wait_after = True
                if blocked and not self.headed and os.environ.get("DISPLAY"):
                    log("  الموقع فيه تحدي/403 — إعادة الفتح بمتصفح غير مُعنون")
                    self._launch(True)
                    result["headed"] = True
                    response = self.page.goto(url, wait_until=wait, timeout=timeout)
                    result["status"] = response.status if response else None
                    pause(2.5, 5.0)
                    self.human(self.page, 2)
                    unblocked = self.wait_challenge(self.page, 90.0)
                    result["challenge_passed"] = bool(unblocked)
                    blocked = not unblocked and (self.blocked(self.page) or result["status"] in (403, 429, 503))
                elif wait_after:
                    result["challenge_passed"] = True
            result["blocked"] = bool(blocked)
            result["final_url"] = self.page.url
            try:
                result["title"] = self.page.title()
            except Exception:                
                result["title"] = None
        except Exception as error:                
            result["error"] = f"{type(error).__name__}: {str(error)[:200]}"
            result["blocked"] = True
        return result
    def request_text(self, url: str, headers: dict | None = None, timeout=45000) -> dict:
        self.ensure()
        try:
            resp = self.context.request.get(url, headers=headers or {}, timeout=timeout)
            return {"status": resp.status, "text": resp.text(), "url": url}
        except Exception as error:                
            return {"status": 0, "text": "", "url": url, "error": f"{type(error).__name__}: {str(error)[:160]}"}
    def request_json(self, url: str, headers: dict | None = None) -> dict:
        res = self.request_text(url, headers=headers)
        payload = None
        try:
            payload = json.loads(res.get("text") or "null")
        except Exception:                
            payload = None
        return {"status": res.get("status"), "json": payload, "url": url,
                "head": (res.get("text") or "")[:200], "error": res.get("error")}
def parse_sat_text(text: str) -> list[dict]:
    """قمر + تردد من نص: «Nilesat 7W 12245 V 27500» أو «12245 V 27500»."""
    if not text:
        return []
    sats = []
    known = [
        "Es'hail-2", "Es'hail", "Eutelsat 8 West B", "Eutelsat 7 West A", "Eutelsat",
        "Nilesat", "Badrsat", "Badr", "Astra", "Hot Bird", "Hotbird", "Thor",
        "Hispasat", "Amos", "Telstar", "Yahsat", "Hellas Sat", "Turksat", "Arabsat",
        "Intelsat", "ABS", "SES", "Express", "Dror",
    ]
    for segment in re.split(r"[\n;|]+", text):
        for match in re.finditer(r"(\d{4,5}(?:\.\d+)?)\s*([VvHh])\s*(\d{4,5})(?:\s*(\d/\d))?", segment):
            freq, pol, sr, fec = match.groups()
            sat = None
            for cand in known:
                if cand.lower() in segment.lower():
                    sat = cand
                    break
            entry = {
                "sat": sat,
                "tp": f"{freq} {pol.upper()} {sr}",
                "frequency": float(freq) if "." in freq else int(freq),
                "polarity": pol.upper(),
                "symbol_rate": int(sr),
            }
            if fec:
                entry["fec"] = fec
            if entry not in sats:
                sats.append(entry)
    return sats
def slug_id(name: str | None):
    if not isinstance(name, str):
        return None
    s = name.lower().replace("+", "plus")
    s = re.sub(r"[^a-z0-9]+", "", s)
    return s or None
PLATFORM_HINTS = ("app", "play", "shahid", "stc", "starz", "tod", "osn", "watch", "online", "web", "vip", "we", "youtube")
def is_junk_channel(value) -> bool:
    if not isinstance(value, str):
        return False
    text = value.strip()
    if not text:
        return False
    if text in ['Discover more', 'Do Not Sell or Share My Personal Information', 'More', 'Settings', 'settings', 'آخر 5 مباريات لكل فريق', 'آخر لقاءات جمعت الفريقين', 'أخبار', 'اتصل بنا', 'استكشف المدن', 'اشتر خرائط', 'اقرأ أخبار الرياضة', 'اقرأ أدلة السفر', 'اكتشاف المزيد', 'اكتشف الثقافة', 'الأخبار', 'الأندية', 'الأهداف', 'الإعدادات', 'الانتقالات', 'البث المباشر', 'الترتيب', 'الرئيسية', 'الفيديوهات', 'المباريات', 'النقاط', 'انتقالات', 'ترتيب', 'تعادل', 'فاز', 'فيديوهات', 'مباريات', 'من اليمين: آخر مباراة · اضغط على الحرف لعرض التفاصيل', 'من نحن'] or text.lower() in {x.lower() for x in ['Discover more', 'Do Not Sell or Share My Personal Information', 'More', 'Settings', 'settings', 'آخر 5 مباريات لكل فريق', 'آخر لقاءات جمعت الفريقين', 'أخبار', 'اتصل بنا', 'استكشف المدن', 'اشتر خرائط', 'اقرأ أخبار الرياضة', 'اقرأ أدلة السفر', 'اكتشاف المزيد', 'اكتشف الثقافة', 'الأخبار', 'الأندية', 'الأهداف', 'الإعدادات', 'الانتقالات', 'البث المباشر', 'الترتيب', 'الرئيسية', 'الفيديوهات', 'المباريات', 'النقاط', 'انتقالات', 'ترتيب', 'تعادل', 'فاز', 'فيديوهات', 'مباريات', 'من اليمين: آخر مباراة · اضغط على الحرف لعرض التفاصيل', 'من نحن']}:
        return True
    if len(text) <= 1:
        return True
    if all(ch.isdigit() or ch in " .-/" for ch in text):
        return True
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        return True
    if "·" in text or len(text) > 60:
        return True
    if text.startswith("تقام مباراة"):
        return True
    return False

def make_channel_row(name, name_ar=None, commentator=None, satellites=None, online=False, source=""):
    name = clean(name)
    if not name or is_junk_channel(name):
        return None
    if is_junk_channel(name_ar):
        name_ar = None
    if is_junk_channel(commentator):
        commentator = None
    sats = satellites or []
    bare = name
    en = bare if re.search(r"[A-Za-z]", bare) else None
    ar = clean(name_ar) or (bare if has_arabic(bare) else None)
    is_app = bool(online) or any(h in bare.lower() for h in PLATFORM_HINTS)
    row = {
        "name": bare,
        "name_ar": ar,
        "name_en": en,
        "channel_id": slug_id(en) if en else None,
        "platform": None,
        "commentator": clean(commentator),
        "kind": "app" if is_app else "tv",
        "online": bool(online),
        "satellites": sats,
        "sources": [source] if source else [],
    }
    return row
def channel_key(row: dict) -> str:
    name = norm_name(row.get("name_en") or row.get("name") or "")
    sats = row.get("satellites") or []
    tp = ""
    if sats:
        first = sats[0] or {}
        tp = first.get("tp") or ""
        if not tp and first.get("frequency"):
            tp = f"{first.get('frequency')} {first.get('polarity') or ''} {first.get('symbol_rate') or ''}".strip()
    return f"{name}|{re.sub(r'[^0-9a-z]', '', str(tp).lower())}"
def merge_channels(entry: dict, rows: list[dict], source: str) -> int:
    """إضافة صفوف قنوات جديدة على channels[] من غير ما نبطّل الموجود (تحديث المصدر لو نفسه)."""
    if not rows:
        return 0
    existing = entry.get("channels") if isinstance(entry.get("channels"), list) else []
    by_key = {channel_key(r): i for i, r in enumerate(existing) if isinstance(r, dict)}
    added = 0
    for row in rows:
        if not isinstance(row, dict):
            continue
        row = dict(row)
        row["sources"] = list(dict.fromkeys([source] + [s for s in (row.get("sources") or []) if s != source]))
        key = channel_key(row)
        if key in by_key:
            current = existing[by_key[key]]
            for field in ("name_ar", "name_en", "channel_id", "commentator", "online"):
                if not current.get(field) and row.get(field):
                    current[field] = row[field]
            if not current.get("satellites") and row.get("satellites"):
                current["satellites"] = row["satellites"]
            sources = current.get("sources") if isinstance(current.get("sources"), list) else []
            if source not in sources:
                sources.append(source)
            current["sources"] = sources
            continue
        existing.append(row)
        by_key[key] = len(existing) - 1
        added += 1
    if existing:
        entry["channels"] = existing
        if not entry.get("channel") and isinstance(existing[0], dict) and existing[0].get("name"):
            entry["channel"] = existing[0]["name"]
        if not entry.get("channel_ar") and isinstance(existing[0], dict) and existing[0].get("name_ar"):
            entry["channel_ar"] = existing[0]["name_ar"]
        comms = [c.get("commentator") for c in existing if isinstance(c, dict) and c.get("commentator")]
        if comms:
            entry.setdefault("commentators", [])
            for c in comms:
                if c not in entry["commentators"]:
                    entry["commentators"].append(c)
            if not entry.get("commentator"):
                entry["commentator"] = comms[0]
            if not entry.get("commentator_ar") and has_arabic(comms[0]):
                entry["commentator_ar"] = comms[0]
        if not entry.get("satellites"):
            sats = []
            for c in existing:
                if isinstance(c, dict):
                    for s in c.get("satellites") or []:
                        if isinstance(s, dict) and s not in sats:
                            sats.append(s)
            if sats:
                entry["satellites"] = sats
    return added
def merge_official(entry: dict, field: str, value, source: str, proof: str | None,
                   officials_entries: dict, game_id, allow_fill=True) -> bool:
    """كتابة حقل في fixtures (لو ناقص) + officials.json بمصدره وأثره."""
    value = clean(value) if isinstance(value, str) else value
    if not value:
        return False
    key = str(game_id) if game_id is not None else None
    changed = False
    if key is not None:
        card = officials_entries.setdefault(key, {})
        prev_source = card.get(f"{field}_source")
        if not card.get(field) or prev_source == source:
            if card.get(field) != value or prev_source != source:
                card[field] = value
                card[f"{field}_source"] = source
                if proof:
                    card[f"{field}_proof"] = proof
                card["checked_at"] = now_cairo().isoformat()
                changed = True
    current = entry.get(field)
    current_source = entry.get(f"{field}_source")
    if allow_fill and (not current or current_source == source):
        if current != value:
            entry[field] = value
            entry[f"{field}_source"] = source
            if proof:
                entry[f"{field}_proof"] = proof
            changed = True
        if field == "commentator_ar" and not entry.get("commentator"):
            entry["commentator"] = value
        if field == "referee_ar" and not entry.get("referee"):
            entry["referee"] = value
        if field == "venue_ar" and not entry.get("venue"):
            entry["venue"] = value
    return changed
def apply_lineups(entry: dict, lineups: dict | None, source: str, proof: str | None) -> bool:
    if not isinstance(lineups, dict):
        return False
    home = lineups.get("home") or []
    away = lineups.get("away") or []
    if len(home) < 11 or len(away) < 11:
        return False
    current = entry.get("lineups")
    current_source = entry.get("lineup_source")
    if current and current_source not in (source, None):
        return False
    entry["lineups"] = lineups
    entry["lineups_available"] = True
    entry["lineup_source"] = source
    if proof:
        entry["lineup_proof"] = proof
    return True
def apply_results(entry: dict, field: str, results: list[dict] | None, source: str, proof: str | None,
                  standings: dict | None = None) -> bool:
    """field: last5_home / last5_away. standings: dict للمباراة."""
    changed = False
    if isinstance(results, list) and results:
        items = []
        for r in results[:5]:
            if isinstance(r, dict) and (r.get("home") or r.get("raw")):
                items.append(r)
        if items:
            cur = entry.get(field)
            cur_source = entry.get(f"{field}_source")
            if not cur or cur_source == source:
                entry[field] = items
                entry[f"{field}_source"] = source
                if proof:
                    entry[f"{field}_proof"] = proof
                changed = True
    if isinstance(standings, dict):
        for side in ("home", "away"):
            row = standings.get(side)
            if not isinstance(row, dict) or not row:
                continue
            key = f"standings_{side}"
            cur_source = entry.get(f"{key}_source")
            if not entry.get(key) or cur_source == source:
                row = dict(row)
                row["source"] = source
                if proof:
                    row["proof"] = proof
                if entry.get(key) != row:
                    entry[key] = row
                    entry[f"{key}_source"] = source
                    if proof:
                        entry[f"{key}_proof"] = proof
                    changed = True
    return changed
YSS_SCAN_JS = r"""
() => {
  const clean = (s) => (s || '').replace(/\s+/g, ' ').trim();
  const lines = (document.body.innerText || '').split(/\n+/).map(clean).filter(Boolean);
  const tables = [...document.querySelectorAll('table')].map((t) => ({
    head: [...t.querySelectorAll('thead tr, tr:first-child')].slice(0, 1).map(tr =>
      [...tr.querySelectorAll('th,td')].map(c => clean(c.innerText))),
    rows: [...t.querySelectorAll('tr')].map(tr =>
      [...tr.querySelectorAll('th,td')].map(c => clean(c.innerText))),
  }));
  const links = [...document.querySelectorAll('a[href]')].map((a) => ({
    href: a.href, text: clean(a.innerText) || clean(a.getAttribute('title') || ''),
  })).filter(x => x.href && x.text);
  const channelBlocks = [];
  document.querySelectorAll('[class*="channel"], [class*="Channel"], [class*="tv"], [class*="Tv"]').forEach((el) => {
    const t = clean(el.innerText || '');
    if (t && t.length < 600) {
      const attrs = {};
      for (const at of el.attributes) if (at.name.startsWith('data-') || at.name === 'title') attrs[at.name] = at.value;
      channelBlocks.push({ text: t, attrs, html: (el.innerHTML || '').slice(0, 800) });
    }
  });
  const lineupBlocks = [];
  document.querySelectorAll('[class*="lineup"], [class*="Lineup"], [class*="formation"], [class*="Formation"]').forEach((el) => {
    const t = clean(el.innerText || '');
    if (t && t.length < 3000) lineupBlocks.push(t);
  });
  return {
    url: location.href, title: document.title,
    h1: clean((document.querySelector('h1') || {}).innerText || ''),
    lines, tables, links, channelBlocks: channelBlocks.slice(0, 40),
    lineupBlocks: [...new Set(lineupBlocks)].slice(0, 12),
    text: (document.body.innerText || '').slice(0, 15000),
  };
}
"""
YSS_NEXT_JS = r"""
(direction) => {
  const clean = (s) => (s || '').replace(/\s+/g, ' ').trim().toLowerCase();
  const words = direction > 0
    ? ['next', 'التالي', 'التالى', 'غدا', 'غداً', '›', '>', 'forward', 'chevron-right', 'arrow-right']
    : ['prev', 'previous', 'السابق', 'أمس', '‹', '<', 'back', 'chevron-left', 'arrow-left'];
  const els = [...document.querySelectorAll('button, a, [role="button"], span, i, svg, div')];
  const scored = [];
  for (const el of els) {
    const hay = (clean(el.innerText) + ' ' + clean(el.getAttribute('aria-label')) + ' ' +
      clean(el.getAttribute('title')) + ' ' + (el.className || '').toString()).toLowerCase();
    if (hay.length > 220) continue;
    let score = 0;
    for (const w of words) if (hay.includes(w)) score += (w.length > 2 ? 2 : 1);
    const rect = el.getBoundingClientRect();
    if (score > 0 && rect.width > 0 && rect.height > 0 && rect.width < 120 && rect.height < 120) {
      scored.push({ el, score, area: rect.width * rect.height });
    }
  }
  scored.sort((a, b) => b.score - a.score || a.area - b.area);
  for (const item of scored.slice(0, 6)) {
    try { item.el.click(); return { clicked: true, label: clean(item.el.innerText) || clean(item.el.getAttribute('aria-label')) || 'icon' }; } catch (e) {}
  }
  return { clicked: false };
}
"""
def parse_labeled_value(lines: list[str], labels: list[str], max_len=80) -> str | None:
    """القيمة اللي بعد سطر عنوان زي «Referee» أو «الحكم» في innerText."""
    label_norm = {norm_name(l) for l in labels}
    for idx, line in enumerate(lines):
        nl = norm_name(line)
        if nl in label_norm:
            for nxt in lines[idx + 1:idx + 4]:
                if not nxt:
                    continue
                if norm_name(nxt) in label_norm:
                    continue
                if nxt.lower() in ("more", "المزيد", "..."):
                    continue
                val = clean(nxt)
                if val and len(val) <= max_len:
                    return val
                break
    for line in lines:
        for label in labels:
            m = re.search(re.escape(label) + r"\s*[:：]\s*(.+)$", line, re.I)
            if m:
                val = clean(m.group(1))
                if val and len(val) <= max_len:
                    return val
    return None
def parse_channel_table(tables: list[dict]) -> list[dict]:
    out = []
    for table in tables or []:
        rows = table.get("rows") or []
        if not rows:
            continue
        head = " ".join(" ".join(r) for r in rows[:2]).lower()
        is_ch = ("channel" in head or "قناة" in head or "القنوات" in head) and (
            "commentator" in head or "المعلق" in head
        )
        if not is_ch:
            continue
        for row in rows:
            if len(row) < 2:
                continue
            cells = [clean(c) for c in row]
            if not cells[0] and not cells[1]:
                continue
            joined = " ".join(c for c in cells if c).lower()
            if "commentator" in joined or "المعلق" in joined or "channel" in joined or "القناة" in joined:
                continue
            name = cells[0]
            comm = cells[1] if len(cells) > 1 else None
            if not name or name.lower() in ("channel", "القناة"):
                continue
            out.append({"name": name, "commentator": comm})
    return out
def parse_yss_standings(tables: list[dict], home_names, away_names) -> dict | None:
    for table in tables or []:
        rows = table.get("rows") or []
        if len(rows) < 3:
            continue
        head = [norm_name(c) for c in rows[0]]
        hjoin = " ".join(head)
        if not ("points" in hjoin or "نقاط" in hjoin or "pts" in hjoin):
            continue
        if not any(x in hjoin for x in ("clubs", "club", "team", "الفريق", "الفرق", "rank", "ترتيب")):
            continue
        idx = {}
        for i, h in enumerate(head):
            if h in ("rank", "الترتيب", "ترتيب", "م", "#"):
                idx["rank"] = i
            elif h in ("clubs", "club", "team", "الفريق", "الفريق", "الفرق", "اسم الفريق"):
                idx["team"] = i
            elif h in ("p", "played", "لعب", "مباريات"):
                idx["played"] = i
            elif h in ("points", "pts", "نقاط", "النقاط"):
                idx["points"] = i
            elif h in ("gd", "فارق", "الفارق"):
                idx["gd"] = i
            elif h in ("win", "w", "فوز"):
                idx["wins"] = i
            elif h in ("draw", "d", "تعادل"):
                idx["draws"] = i
            elif h in ("lose", "loss", "l", "خسارة", "خسائر"):
                idx["losses"] = i
            elif h in ("goals", "أهداف", "الاهداف"):
                idx["goals_for"] = i
        if "team" not in idx:
            continue
        out = {"home": None, "away": None, "table_size": len(rows) - 1}
        for row in rows[1:]:
            if len(row) <= idx["team"]:
                continue
            team = row[idx["team"]]
            if not team:
                continue
            if not (side_ok(home_names, [team]) or side_ok(away_names, [team])):
                continue
            card = {"team": team, "competition_table_size": len(rows) - 1}
            for field, pos in idx.items():
                if field == "team" or pos >= len(row):
                    continue
                val = row[pos]
                if val is None or val == "":
                    continue
                num = re.search(r"-?\d+(?:\.\d+)?", val.replace("−", "-"))
                card[field] = int(float(num.group(0))) if num else val
            if side_ok(home_names, [team]) and out["home"] is None:
                out["home"] = card
            elif side_ok(away_names, [team]) and out["away"] is None:
                out["away"] = card
        if out["home"] or out["away"]:
            return out
    return None
def parse_yss_last5(lines: list[str], home_names, away_names) -> dict | None:
    """قسم «The last 5 matches of each team» / «آخر 5 مباريات لكل فريق» من نص الصفحة."""
    start = None
    for i, line in enumerate(lines):
        low = line.lower()
        if "last 5 matches" in low or "اخر 5 مباريات" in low or "آخر 5 مباريات" in low or "اخر خمس" in low:
            start = i
            break
    if start is None:
        return None
    block = lines[start + 1:start + 160]
    results = []
    for line in block:
        m = re.search(r"^(.{2,40}?)\s+(\d{1,2})\s*[-–:]\s*(\d{1,2})\s+(.{2,40})$", line)
        date = None
        if m:
            tail = m.group(4)
            dm = re.search(r"(\d{4}-\d{2}-\d{2}|\d{1,2}-\d{1,2}-\d{4}|\d{1,2}/\d{1,2}/\d{2,4})", tail)
            if dm:
                date = dm.group(1)
                tail = clean(tail.replace(date, ""))
            results.append({
                "home": clean(m.group(1)), "home_score": int(m.group(2)),
                "away_score": int(m.group(3)), "away": tail, "date": date, "raw": line,
            })
        if len(results) >= 20:
            break
    if not results:
        return None
    home_res = [r for r in results if side_ok(home_names, [r.get("home")]) or side_ok(home_names, [r.get("away")])]
    away_res = [r for r in results if side_ok(away_names, [r.get("home")]) or side_ok(away_names, [r.get("away")])]
    out = {}
    if home_res:
        out["home"] = home_res[:5]
    if away_res:
        out["away"] = away_res[:5]
    return out or None
def extract_yss_lineups(blocks: list[str]) -> dict | None:
    """يلا شوت بيعرض التشكيلة في بلوكات class فيها lineup — بناخد الأسماء بالزي الرسمي."""
    names = []
    for block in blocks or []:
        lines = [clean(x) for x in re.split(r"[\n|]+", block) if clean(x)]
        for line in lines:
            if len(line) > 45 or not re.search(r"[A-Za-z\u0600-\u06ff]{3,}", line):
                continue
            if any(skip in line.lower() for skip in ("coach", "مدرب", "formation", "خطة", "lineup", "تشكيل", "substitut", "بدل", "unavailable", "missing")):
                continue
            names.append(line)
    return None
def site_ysscores(b: Browser, entries: list[dict], indices: list[int], cache: dict, officials_entries: dict,
                  args) -> dict:
    source = SITE_LABEL["ysscores"]
    stats = {"status": "empty", "url": SITE_URL["ysscores"], "matched": 0, "pages_visited": 0,
             "channels_added": 0, "fields_added": 0, "links_by_day": {}, "notes": []}
    res = b.goto("https://www.ysscores.com/ar/")
    stats.update({"http_status": res.get("status"), "blocked": res.get("blocked"),
                  "headed": res.get("headed"), "challenge_passed": res.get("challenge_passed")})
    if res.get("blocked") or res.get("error"):
        stats["status"] = "blocked" if res.get("blocked") else "error"
        stats["notes"].append(res.get("error") or "الصفحة اتحجبت")
        return stats
    links_seen: list[tuple[str, str]] = []
    links_by_text: dict[str, str] = {}
    def harvest(page):
        try:
            hrefs = page.evaluate("""() => [...document.querySelectorAll('a[href]')].map(a => ({
                href: a.href,
                text: ((a.innerText || a.getAttribute('title') || '') + '').replace(/\\s+/g, ' ').trim()
            })).filter(x => x.href && x.href.startsWith('http') && x.text && x.text.length >= 4 && x.text.length < 160)""")
        except Exception:                
            hrefs = []
        added = 0
        for item in hrefs:
            href, text = item.get("href"), item.get("text")
            if not href or not text:
                continue
            pair = (text, href)
            if pair not in links_seen:
                links_seen.append(pair)
                added += 1
            links_by_text[text] = href
        return added
    harvest(b.page)
    for direction, times in ((1, 7), (-1, 4)):
        label = "ahead" if direction > 0 else "past"
        moves = 0
        for _ in range(times):
            before = b.page.url
            try:
                clicked = b.page.evaluate(YSS_NEXT_JS, direction)
            except Exception:                
                clicked = {"clicked": False}
            if not clicked.get("clicked"):
                break
            pause(1.6, 3.0)
            b.human(b.page, 1)
            after_texts = set(links_by_text.keys())
            harvest(b.page)
            moves += 1
            if len(links_by_text) == len(after_texts) and b.page.url == before:
                pass
            stats["links_by_day"][label] = moves
        pause(2.0, 4.0)
    stats["link_count"] = len(links_seen)
    stats["link_samples"] = [{"text": t[:90], "href": h[:160]} for t, h in links_seen[:25]]
    matched: dict[int, str] = {}
    missing_team_samples = []
    for idx in indices:
        entry = entries[idx]
        home_names = [n for n in (entry.get("home_ar"), entry.get("home")) if n]
        away_names = [n for n in (entry.get("away_ar"), entry.get("away")) if n]
        cands = []
        for text, href in links_seen:
            nt = norm_name(text)
            if not nt or href == b.page.url:
                continue
            home_ok = side_ok(home_names, [text]) or any(norm_name(n) and norm_name(n) in nt for n in home_names)
            away_ok = side_ok(away_names, [text]) or any(norm_name(n) and norm_name(n) in nt for n in away_names)
            if not (home_ok and away_ok):
                continue
            score = 0
            if "/match" in href:
                score += 3
            if any(k in href.lower() for k in ("game", "fixture", "live")):
                score += 2
            if re.search(r"\d{4,}", href):
                score += 1
            if len(text) < 90:
                score += 1
            cands.append((score, href, text))
        if cands:
            cands.sort(key=lambda x: -x[0])
            matched[idx] = cands[0][1]
        elif len(missing_team_samples) < 12:
            for text, href in links_seen:
                nt = norm_name(text)
                if any(norm_name(n) and norm_name(n) in nt for n in (home_names + away_names)):
                    missing_team_samples.append({"fixture": f"{entry.get('home')} x {entry.get('away')}",
                                                 "text": text[:90], "href": href[:160]})
                    break
    stats["matched_links"] = len(matched)
    if missing_team_samples:
        stats["unmatched_team_links"] = missing_team_samples
    if not matched:
        stats["notes"].append("مفيش لينكات مباريات مطابقة — الموقع غالبًا غيّر شكل اللينك")
        stats["status"] = "ok_no_match"
        return stats
    max_pages = args.max_matches
    for idx, href in list(matched.items())[:max_pages]:
        entry = entries[idx]
        home_names = [entry.get("home_ar"), entry.get("home")]
        away_names = [entry.get("away_ar"), entry.get("away")]
        if stats["pages_visited"] >= args.max_matches:
            stats["notes"].append("max_pages_reached")
            break
        page_res = b.goto(href)
        stats["pages_visited"] += 1
        if page_res.get("blocked") or page_res.get("error"):
            stats["notes"].append(f"blocked_or_error:{href}; stopping site run")
            break
        try:
            data = b.page.evaluate(YSS_SCAN_JS)
        except Exception as error:                
            stats["notes"].append(f"scan_failed:{type(error).__name__}")
            continue
        lines = data.get("lines") or []
        url = data.get("url") or href
        page_cache = {
            "url": url, "title": data.get("title"), "scanned_at": current_now.isoformat(),
        }
        added_here = 0
        ch_pairs = parse_channel_table(data.get("tables") or [])
        if not ch_pairs:
            in_sec = False
            for i, line in enumerate(lines):
                low = line.lower()
                if "channels and commentators" in low or "القنوات والمعلقين" in line or "القنوات الناقلة" in line or "القنوات" == line:
                    in_sec = True
                    continue
                if in_sec:
                    if any(stop in low for stop in ("match info", "the last 5", "head to head", "lineups", "fan poll", "معلومات المباراة")):
                        break
                    if line.lower() in ("channel", "commentator", "القناة", "المعلق"):
                        continue
                    if i + 1 < len(lines):
                        ch = clean(lines[i])
                        cm = clean(lines[i + 1]) if i + 1 < len(lines) else None
                        if ch and len(ch) < 60 and not ch.startswith(("http", "More")) and not is_junk_channel(ch) and not is_junk_channel(cm):
                            ch_pairs.append({"name": ch, "commentator": cm})
        seen_ch = set()
        rows = []
        for pair in ch_pairs:
            name = clean(pair.get("name"))
            if not name:
                continue
            comm = clean(pair.get("commentator"))
            key = (norm_name(name), norm_name(comm or ""))
            if key in seen_ch:
                continue
            seen_ch.add(key)
            sats = []
            for block in data.get("channelBlocks") or []:
                if norm_name(name) and norm_name(name) in norm_name(block.get("text")):
                    sats = parse_sat_text(block.get("text"))
                    if sats:
                        break
            row = make_channel_row(name, commentator=comm, satellites=sats, source=source)
            if row:
                rows.append(row)
        added_ch = merge_channels(entry, rows, source)
        stats["channels_added"] += added_ch
        added_here += added_ch
        page_cache["channels"] = [{"name": r.get("name"), "commentator": r.get("commentator"),
                                    "satellites": r.get("satellites")} for r in rows]
        referee = parse_labeled_value(lines, ["Referee", "الحكم", "حكم المباراة"], 60)
        venue = parse_labeled_value(lines, ["Match Stadium", "Stadium", "Venue", "الملعب", "الاستاد", "الملعب المستضيف"], 70)
        stats_line = None
        if referee:
            if merge_official(entry, "referee_ar" if has_arabic(referee) else "referee", referee, source, url,
                              officials_entries, entry.get("game_id")):
                added_here += 1
            if has_arabic(referee):
                merge_official(entry, "referee", referee, source, url, officials_entries, entry.get("game_id"))
            else:
                try:
                    from venue_names import venue_name_ar              
                except Exception:                
                    pass
        if venue:
            field = "venue_ar" if has_arabic(venue) else "venue"
            if merge_official(entry, field, venue, source, url, officials_entries, entry.get("game_id")):
                added_here += 1
            if not has_arabic(venue):
                try:
                    from venue_names import venue_name_ar
                    ar = venue_name_ar(venue)
                    if ar and merge_official(entry, "venue_ar", ar, source, url, officials_entries, entry.get("game_id")):
                        added_here += 1
                except Exception:                
                    pass
            else:
                merge_official(entry, "venue", venue, source, url, officials_entries, entry.get("game_id"))
        standings = parse_yss_standings(data.get("tables") or [], home_names, away_names)
        last5 = parse_yss_last5(lines, home_names, away_names)
        if last5:
            if apply_results(entry, "last5_home", last5.get("home"), source, url):
                added_here += 1
            if apply_results(entry, "last5_away", last5.get("away"), source, url):
                added_here += 1
        if standings:
            if apply_results(entry, "last5_home", None, source, url, standings=standings):
                added_here += 1
        page_cache.update({
            "referee": referee, "venue": venue, "last5": last5,
            "standings": {k: v for k, v in (standings or {}).items() if k in ("home", "away")},
        })
        cache.setdefault("matches", {}).setdefault(source, {})[str(entry.get("game_id"))] = page_cache
        stats["matched"] += 1
        stats["fields_added"] += added_here
        if stats["pages_visited"] % 5 == 0:
            log(f"  ysscores: {stats['pages_visited']} صفحة، {stats['matched']} مباراة، قنوات +{stats['channels_added']}")
        if stats["pages_visited"] % 10 == 0:
            pause(10.0, 20.0)
        pause(2.5, 5.5)
    stats["status"] = "ok" if stats["matched"] else "empty"
    return stats
def site_livefeed(b: Browser, entries: list[dict], indices: list[int], cache: dict, officials_entries: dict,
                  args) -> dict:
    source = SITE_LABEL["livefeed"]
    stats = {"status": "empty", "url": SITE_URL["livefeed"], "matched": 0, "channels_added": 0,
             "fields_added": 0, "notes": []}
    try:
        import collect_livefeed as cl
        import collect_livefeed_browser as lfb
    except Exception as error:                
        stats["status"] = "error"
        stats["notes"].append(f"import:{error}")
        return stats
    res = b.goto(SITE_URL["livefeed"])
    stats.update({"http_status": res.get("status"), "blocked": res.get("blocked"),
                  "headed": res.get("headed"), "challenge_passed": res.get("challenge_passed")})
    if res.get("blocked") or res.get("error"):
        stats["status"] = "blocked" if res.get("blocked") else "error"
        stats["notes"].append(res.get("error") or "الصفحة اتحجبت")
        return stats
    page = b.page
    start = time.time()
    loaded = False
    while time.time() - start < 90:
        try:
            count = page.evaluate("() => document.querySelectorAll('article.sch-match').length")
        except Exception:                
            count = 0
        if count:
            loaded = True
            stats["articles"] = count
            break
        b.human(page, 1)
        pause(1.8, 3.0)
    if not loaded:
        stats["status"] = "ok_no_match"
        stats["notes"].append("مفيش article.sch-match في الصفحة")
        return stats
    page_html = page.content()
    offset = cl.server_offset(page_html)
    page_date_m = re.search(r'data-server-date-value="([^"]+)"', page_html)
    page_date = page_date_m.group(1) if page_date_m else None
    b.human(page, 2)
    try:
        progress = page.evaluate("() => window.scrollTo(0, 0)")
    except Exception:                
        pass
    pause(2.0, 4.0)
    try:
        data = lfb.wait_reveal_page(page, timeout=min(110.0, args.max_wait))
    except Exception as error:                
        stats["notes"].append(f"reveal:{type(error).__name__}")
        data = []
    stats["articles_data"] = len(data)
    stats["rows_total"] = sum(len(a.get("rows", [])) for a in data)
    stats["rows_masked"] = sum(lfb.masked_count(a) for a in data)
    stats["team_samples"] = [" x ".join((t.get("en") or "") for t in (a.get("teams") or [])) for a in data[:8]]
    used = set()
    total_ch = 0
    for art in data:
        pos = art.get("index")
        if pos is None:
            continue
        try:
            page.evaluate("(idx) => { const a=document.querySelectorAll('article.sch-match')[idx]; if(a) a.scrollIntoView({block:'center'}); }", pos)
        except Exception:                
            pass
        pause(2.0, 4.0)
        if lfb.masked_count(art) or not art.get("rows"):
            art = lfb.wait_reveal_article(page, pos, timeout=min(45.0, args.max_wait))
        lf = lfb.build_match(art, offset, page_date)
        fx_m, orient = lfb.match_fixture(lf, entries, used)
        if fx_m is None:
            stats.setdefault("unmatched", [])
            if len(stats["unmatched"]) < 10:
                stats["unmatched"].append(f"{lf.get('home')} x {lf.get('away')} | {lf.get('kickoff')}")
            continue
        idx = entries.index(fx_m)
        if idx not in set(indices):
            continue
        used.add(idx)
        rows = lfb.fixture_channels_rows(lf.get("channels") or [], None)
        for row in rows:
            row["sources"] = [source]
        added = merge_channels(fx_m, rows, source)
        comms = [c.get("commentator") for c in (lf.get("channels") or []) if c.get("commentator")]
        if comms:
            if has_arabic(comms[0]):
                if merge_official(fx_m, "commentator_ar", comms[0], source, SITE_URL["livefeed"],
                                  officials_entries, fx_m.get("game_id")):
                    stats["fields_added"] += 1
            elif merge_official(fx_m, "commentator", comms[0], source, SITE_URL["livefeed"],
                                officials_entries, fx_m.get("game_id")):
                stats["fields_added"] += 1
        total_ch += added
        stats["matched"] += 1
        fx_m["livefeed_browser"] = {
            "source": source, "proof": f"{lf.get('home')} x {lf.get('away')}",
            "fetched_at": current_now.isoformat(), "channels": lf.get("channels_count"),
        }
        cache.setdefault("matches", {}).setdefault(source, {})[str(fx_m.get("game_id"))] = {
            "home": lf.get("home"), "away": lf.get("away"), "url": SITE_URL["livefeed"],
            "channels": [{"name": c.get("name"), "commentator": c.get("commentator"),
                          "satellites": c.get("satellites")} for c in (lf.get("channels") or [])],
            "scanned_at": current_now.isoformat(),
        }
        log(f"  livefeed: {lf.get('home')} x {lf.get('away')} | channels={lf.get('channels_count')} | new_rows={added}")
        stats["channels_added"] += added
        pause(2.5, 5.0)
    stats["fields_added"] += 0
    stats["status"] = "ok" if stats["matched"] else "empty"
    return stats
def site_fotmob(b: Browser, entries: list[dict], indices: list[int], cache: dict, officials_entries: dict,
                args) -> dict:
    source = SITE_LABEL["fotmob"]
    stats = {"status": "empty", "url": SITE_URL["fotmob"], "matched": 0, "details": 0,
             "fields_added": 0, "channels_added": 0, "notes": [], "captured": 0,
             "next_data": 0, "days_ok": 0}
    try:
        import collect_fotmob as cf
    except Exception as error:                
        stats["status"] = "error"
        stats["notes"].append(f"import:{error}")
        return stats
    captured = []
    def attach_capture():
        def on_response(resp):
            try:
                url = resp.url
                ct = (resp.headers or {}).get("content-type", "")
                if "json" in (ct or "").lower() or "/api/" in (url or ""):
                    body = resp.text()
                    if body and len(body) < 6000000:
                        captured.append((url, json.loads(body)))
            except Exception:                
                pass
        try:
            b.page.on("response", on_response)
        except Exception:                
            pass
    def page_next_data(page):
        try:
            return page.evaluate("""() => {
              const el = document.getElementById('__NEXT_DATA__');
              if (!el) return null;
              try { return JSON.parse(el.textContent || 'null'); } catch (e) { return null; }
            }""")
        except Exception:                
            return None
    def harvest_from(start_idx):
        found = []
        for url, payload in captured[start_idx:]:
            try:
                cf.walk_matches(payload, found)
            except Exception:                
                pass
        nd = page_next_data(b.page)
        if nd is not None:
            stats["next_data"] += 1
            try:
                cf.walk_matches(nd, found)
            except Exception:                
                pass
        return found
    res = b.goto("https://www.fotmob.com/")
    stats.update({"http_status": res.get("status"), "blocked": res.get("blocked"),
                  "headed": res.get("headed"), "challenge_passed": res.get("challenge_passed")})
    attach_capture()
    if res.get("blocked"):
        stats["notes"].append("home_page_blocked")
    now = current_now
    tz = now.tzinfo
    needed_days = sorted({in_cairo(parse_iso(entries[i].get("kickoff")), tz).date()
                          for i in indices if parse_iso(entries[i].get("kickoff"))})
    fm_nodes = {}
    dom_links = []
    for day in needed_days:
        mark = len(captured)
        day_url = f"https://www.fotmob.com/matches/{day.isoformat()}"
        r = b.goto(day_url)
        if r.get("blocked") or r.get("error"):
            stats["notes"].append(f"blocked_day:{day.isoformat()}:{r.get('status')}")
            continue
        pause(2.5, 5.0)
        b.human(b.page, 1)
        found = harvest_from(mark)
        if found:
            stats["days_ok"] += 1
        for node in found:
            nid = node.get("id")
            if nid is not None and str(nid) not in fm_nodes:
                fm_nodes[str(nid)] = node
        try:
            anchors = b.page.evaluate("""() => [...document.querySelectorAll('a[href*="/match/"]')].map(a => ({
                href: a.href, text: ((a.innerText || '') + '').replace(/\\s+/g, ' ').trim()
            })).filter(x => x.href && x.text)""")
        except Exception:                
            anchors = []
        for item in anchors:
            m = re.search(r"/match/(\d+)", item.get("href") or "")
            if m and item.get("text"):
                dom_links.append({"id": m.group(1), "day": day.isoformat(), "text": item["text"], "href": item["href"]})
        pause(2.0, 4.0)
    stats["captured"] = len(captured)
    stats["fotmob_matches_seen"] = len(fm_nodes)
    pairs = {}
    for idx in indices:
        entry = entries[idx]
        kickoff = parse_iso(entry.get("kickoff"))
        if not kickoff:
            continue
        day = in_cairo(kickoff, tz).date()
        for node in fm_nodes.values():
            nk = cf.match_kickoff(node)
            if nk is None or in_cairo(nk, tz).date() != day:
                continue
            home = cf.match_name(node.get("home"))
            away = cf.match_name(node.get("away"))
            if team_matches(entry, home, away):
                pairs[idx] = node
                break
    if not pairs and dom_links:
        stats["dom_links"] = len(dom_links)
        for idx in indices:
            entry = entries[idx]
            homes = [entry.get("home"), entry.get("home_ar")]
            aways = [entry.get("away"), entry.get("away_ar")]
            for item in dom_links:
                if side_ok(homes, [item["text"]]) and side_ok(aways, [item["text"]]):
                    pairs[idx] = {"id": item["id"], "dom": True}
                    break
    stats["matched"] = len(pairs)
    if not pairs:
        stats["status"] = "blocked" if (res.get("blocked") and not fm_nodes) else "ok_no_match"
        stats["match_samples"] = [
            {"home": cf.match_name(n.get("home")), "away": cf.match_name(n.get("away")),
             "id": str(n.get("id"))} for n in list(fm_nodes.values())[:12]
        ] + [{"dom": d["text"][:80], "id": d["id"]} for d in dom_links[:8]]
        return stats
    cached_matches = cache.setdefault("matches", {}).setdefault(source, {})
    referee_lookup = cf.referee_arabic_lookup(load_json(OFFICIALS, {}))
    fetched = 0
    for idx, node in list(pairs.items())[: args.max_matches]:
        entry = entries[idx]
        fm_id = str(node.get("id"))
        mark = len(captured)
        match_url = f"https://www.fotmob.com/match/{fm_id}"
        r = b.goto(match_url)
        if r.get("blocked") or r.get("error"):
            stats["notes"].append(f"blocked_match:{fm_id}")
            continue
        pause(2.5, 5.0)
        b.human(b.page, 1)
        payload = None
        for url, data in captured[mark:]:
            if isinstance(data, dict) and any(k in data for k in ("content", "general")):
                payload = data
                break
        if payload is None:
            nd = page_next_data(b.page)
            if isinstance(nd, dict):
                def find_detail(obj, depth=0):
                    if depth > 5:
                        return None
                    if isinstance(obj, dict):
                        if isinstance(obj.get("content"), dict) and len(obj.get("content") or {}) > 2:
                            return obj
                        for v in obj.values():
                            hit = find_detail(v, depth + 1)
                            if hit is not None:
                                return hit
                    elif isinstance(obj, list):
                        for v in obj[:30]:
                            hit = find_detail(v, depth + 1)
                            if hit is not None:
                                return hit
                    return None
                payload = find_detail(nd)
        if payload is None:
            try:
                signer = cf.Signer()
                signer.load()
                headers = signer.headers(f"/api/data/matchDetails?matchId={fm_id}") if signer.ready else {}
                out = b.request_json(f"https://www.fotmob.com/api/data/matchDetails?matchId={fm_id}", headers=headers)
                if isinstance(out.get("json"), dict):
                    payload = out.get("json")
            except Exception:                
                pass
        if payload is None:
            try:
                text = b.page.inner_text("body")
            except Exception:                
                text = ""
            lines = [clean(x) for x in re.split(r"\n+", text) if clean(x)]
            ref = parse_labeled_value(lines, ["Referee", "الحكم"], 60)
            ven = parse_labeled_value(lines, ["Venue", "Stadium", "الملعب", "الاستاد"], 70)
            added = 0
            if ref:
                if merge_official(entry, "referee_ar" if has_arabic(ref) else "referee", ref, source, match_url,
                                  officials_entries, entry.get("game_id")):
                    added += 1
            if ven:
                if merge_official(entry, "venue_ar" if has_arabic(ven) else "venue", ven, source, match_url,
                                  officials_entries, entry.get("game_id")):
                    added += 1
            stats["notes"].append(f"dom_only:{fm_id}:ref={bool(ref)},venue={bool(ven)}")
            if added:
                fetched += 1
                stats["details"] = fetched
                stats["fields_added"] += added
                cached_matches[fm_id] = {"fixture_game_id": entry.get("game_id"), "url": match_url,
                                         "referee": ref, "venue": ven, "dom": True,
                                         "scanned_at": now.isoformat()}
            pause(2.0, 4.5)
            continue
        try:
            detail = cf.extract_details(payload, referee_lookup)
        except Exception as error:                
            stats["notes"].append(f"extract:{type(error).__name__}")
            continue
        fetched += 1
        added = 0
        url = match_url
        if detail.get("referee"):
            merge_official(entry, "referee", detail["referee"], source, url, officials_entries, entry.get("game_id"))
            added += 1
        if detail.get("referee_ar"):
            if merge_official(entry, "referee_ar", detail["referee_ar"], source, url, officials_entries, entry.get("game_id")):
                added += 1
        if detail.get("venue"):
            if merge_official(entry, "venue", detail["venue"], source, url, officials_entries, entry.get("game_id")):
                added += 1
            if detail.get("venue_ar"):
                if merge_official(entry, "venue_ar", detail["venue_ar"], source, url, officials_entries, entry.get("game_id")):
                    added += 1
        elif detail.get("venue_ar"):
            if merge_official(entry, "venue_ar", detail["venue_ar"], source, url, officials_entries, entry.get("game_id")):
                added += 1
        if apply_lineups(entry, detail.get("lineups"), source, url):
            added += 1
        if detail.get("attendance") is not None and not entry.get("attendance"):
            entry["attendance"] = detail["attendance"]
            entry["attendance_source"] = source
            added += 1
        ch_names = detail.get("channels") or []
        rows = [make_channel_row(nm, source=source) for nm in ch_names]
        rows = [r for r in rows if r]
        added_ch = merge_channels(entry, rows, source)
        stats["channels_added"] += added_ch
        added += added_ch
        content = payload.get("content") if isinstance(payload, dict) else {}
        h2h = content.get("h2h") if isinstance(content, dict) else None
        if isinstance(h2h, dict):
            parsed = []
            for item in (h2h.get("matches") or [])[:20]:
                if not isinstance(item, dict):
                    continue
                st = item.get("status") if isinstance(item.get("status"), dict) else {}
                score = st.get("scoreStr") or item.get("scoreStr")
                hn = item.get("home") if isinstance(item.get("home"), dict) else {}
                an = item.get("away") if isinstance(item.get("away"), dict) else {}
                raw = clean(f"{hn.get('name', '')} {score or ''} {an.get('name', '')}")
                if raw:
                    parsed.append({"raw": raw, "date": st.get("utcTime") or item.get("utcTime")})
            if parsed:
                apply_results(entry, "last5_home", parsed[:5], source, url)
                apply_results(entry, "last5_away", parsed[:5], source, url)
                added += 1
        cached_matches[fm_id] = {
            "fixture_game_id": entry.get("game_id"), "url": url,
            "referee": detail.get("referee"), "referee_ar": detail.get("referee_ar"),
            "venue": detail.get("venue"), "venue_ar": detail.get("venue_ar"),
            "channels": ch_names, "lineups_available": bool(detail.get("lineups_available")),
            "lineups_counts": {
                "home": len((detail.get("lineups") or {}).get("home") or []),
                "away": len((detail.get("lineups") or {}).get("away") or []),
            },
            "formation_home": (detail.get("lineups") or {}).get("formation_home"),
            "formation_away": (detail.get("lineups") or {}).get("formation_away"),
            "scanned_at": now.isoformat(),
        }
        stats["details"] = fetched
        stats["fields_added"] += added
        pause(2.5, 5.0)
    stats["status"] = "ok" if fetched else "empty"
    return stats
def dig(obj, keys, depth=0):
    """أول قيمة موجودة تحت أي مفتاح من keys (بحث بالمعنى في JSON)."""
    if depth > 6:
        return None
    if isinstance(obj, dict):
        for k in keys:
            if k in obj and obj[k] not in (None, "", [], {}):
                return obj[k]
        for v in obj.values():
            found = dig(v, keys, depth + 1)
            if found not in (None, "", [], {}):
                return found
    elif isinstance(obj, list):
        for item in obj[:30]:
            found = dig(item, keys, depth + 1)
            if found not in (None, "", [], {}):
                return found
    return None
def name_from(value):
    if isinstance(value, str):
        return clean(value)
    if isinstance(value, dict):
        for k in ("name", "displayName", "longName", "shortName", "title"):
            if isinstance(value.get(k), str) and value[k].strip():
                return clean(value[k])
    return None
def site_365scores(b: Browser, entries: list[dict], indices: list[int], cache: dict, officials_entries: dict,
                   args) -> dict:
    source = SITE_LABEL["365scores"]
    stats = {"status": "empty", "url": SITE_URL["365scores"], "matched": 0, "games": 0,
             "fields_added": 0, "channels_added": 0, "notes": [], "http": []}
    res = b.goto("https://www.365scores.com/ar")
    stats.update({"http_status": res.get("status"), "blocked": res.get("blocked"),
                  "headed": res.get("headed"), "challenge_passed": res.get("challenge_passed")})
    base = "https://webws.365scores.com"
    params = "appTypeId=5&langId=1&timezoneName=Africa%2FCairo&userCountryId=63"
    def api(path: str, extra: str):
        url = f"{base}{path}?{params}&{extra}"
        out = b.request_json(url)
        stats["http"].append({"endpoint": path, "status": out.get("status"), "json": out.get("json") is not None})
        return out.get("json")
    standings_cache: dict = {}
    games_done = 0
    for idx in list(indices)[: args.max_matches]:
        entry = entries[idx]
        game_id = entry.get("game_id")
        if game_id is None:
            continue
        payload = api("/web/game/", f"gameId={game_id}")
        if not isinstance(payload, dict):
            continue
        game = payload.get("game") if isinstance(payload.get("game"), dict) else payload
        if not isinstance(game, dict):
            continue
        games_done += 1
        url = f"https://www.365scores.com/ar/football/game/{game_id}"
        added = 0
        referee = name_from(game.get("referee")) or name_from(dig(game, ["referee", "refereeName"]))
        venue = name_from(game.get("venue")) or name_from(dig(game, ["stadium", "venue", "stadiumName", "venueName"]))
        if referee:
            field = "referee_ar" if has_arabic(referee) else "referee"
            if merge_official(entry, field, referee, source, url, officials_entries, game_id):
                added += 1
        if venue:
            field = "venue_ar" if has_arabic(venue) else "venue"
            if merge_official(entry, field, venue, source, url, officials_entries, game_id):
                added += 1
            if not has_arabic(venue):
                try:
                    from venue_names import venue_name_ar
                    ar = venue_name_ar(venue)
                    if ar and merge_official(entry, "venue_ar", ar, source, url, officials_entries, game_id):
                        added += 1
                except Exception:                
                    pass
        lineup_block = dig(game, ["lineups", "lineup", "startingLineups", "formations"])
        if isinstance(lineup_block, dict):
            home_l = dig(lineup_block, ["home", "homeTeam"])
            away_l = dig(lineup_block, ["away", "awayTeam"])
            def players_of(block):
                if isinstance(block, list):
                    names = []
                    for item in block:
                        nm = name_from(item)
                        if nm:
                            names.append({"name": nm})
                    return names
                if isinstance(block, dict):
                    arr = block.get("players") or block.get("starters") or block.get("startXI") or block.get("lineup")
                    if isinstance(arr, list):
                        names = []
                        for item in arr:
                            nm = name_from(item)
                            if nm:
                                names.append({"name": nm, "number": item.get("number") or item.get("shirtNumber") if isinstance(item, dict) else None})
                        return names
                return []
            home_players = players_of(home_l)
            away_players = players_of(away_l)
            if len(home_players) >= 11 and len(away_players) >= 11:
                lineups = {
                    "home": home_players, "away": away_players,
                    "formation_home": (home_l.get("formation") if isinstance(home_l, dict) else None),
                    "formation_away": (away_l.get("formation") if isinstance(away_l, dict) else None),
                }
                if apply_lineups(entry, lineups, source, url):
                    added += 1
        ch_block = dig(game, ["channels", "tvChannels", "broadcasters"])
        ch_rows = []
        if isinstance(ch_block, list):
            for item in ch_block:
                nm = name_from(item)
                if nm:
                    comm = item.get("commentator") if isinstance(item, dict) else None
                    row = make_channel_row(nm, commentator=name_from(comm) or comm, source=source)
                    if row:
                        ch_rows.append(row)
        added_ch = merge_channels(entry, ch_rows, source)
        stats["channels_added"] += added_ch
        added += added_ch
        home_comp = game.get("homeCompetitor") if isinstance(game.get("homeCompetitor"), dict) else {}
        away_comp = game.get("awayCompetitor") if isinstance(game.get("awayCompetitor"), dict) else {}
        comp_id = game.get("competitionId")
        last_results_count = 0
        for side, comp in (("home", home_comp), ("away", away_comp)):
            comp_id_team = comp.get("id")
            if not comp_id_team:
                continue
            res_payload = api("/web/games/results/", f"competitors={comp_id_team}")
            results = []
            if isinstance(res_payload, dict):
                for g in res_payload.get("games") or []:
                    if not isinstance(g, dict):
                        continue
                    hc = g.get("homeCompetitor") or {}
                    ac = g.get("awayCompetitor") or {}
                    status = g.get("statusGroup")
                    if status != 4 and str(g.get("statusText") or "").lower() not in ("ended", "ft", "finished", "انتهت"):
                        if hc.get("score") is None or ac.get("score") is None:
                            continue
                    results.append({
                        "game_id": g.get("id"),
                        "home": clean(hc.get("name")),
                        "away": clean(ac.get("name")),
                        "home_score": hc.get("score"),
                        "away_score": ac.get("score"),
                        "kickoff": g.get("startTime"),
                        "competition": clean(g.get("competitionDisplayName")),
                        "raw": f"{hc.get('name')} {hc.get('score')} - {ac.get('score')} {ac.get('name')}",
                    })
            results.sort(key=lambda r: r.get("kickoff") or "", reverse=True)
            last_results_count = max(last_results_count, len(results))
            if results and apply_results(entry, f"last5_{side}", results[:5], source, url):
                added += 1
        if comp_id and comp_id not in standings_cache:
            standings_cache[comp_id] = api("/web/standings/", f"competitions={comp_id}")
        table_payload = standings_cache.get(comp_id)
        if isinstance(table_payload, dict):
            tables = table_payload.get("standings") or []
            table = None
            for t in tables:
                if isinstance(t, dict) and t.get("competitionId") == comp_id:
                    table = t
                    break
            if table is None and tables:
                table = tables[0]
            if isinstance(table, dict):
                by_team = {}
                for row in table.get("rows") or []:
                    comp = row.get("competitor") if isinstance(row.get("competitor"), dict) else {}
                    cid = comp.get("id")
                    if cid is None:
                        continue
                    by_team[cid] = {
                        "team": clean(comp.get("name")),
                        "position": row.get("position"),
                        "points": row.get("points"),
                        "played": row.get("gamePlayed"),
                        "wins": row.get("gamesWon"),
                        "draws": row.get("gamesEven"),
                        "losses": row.get("gamesLost"),
                        "goals_for": row.get("for"),
                        "goals_against": row.get("against"),
                        "competition": clean(table.get("displayName")),
                        "season": table.get("seasonNum"),
                        "rows_in_table": len(table.get("rows") or []),
                    }
                st = {
                    "home": by_team.get(home_comp.get("id")),
                    "away": by_team.get(away_comp.get("id")),
                }
                if st["home"] or st["away"]:
                    if apply_results(entry, "last5_home", None, source, url, standings=st):
                        added += 1
        stats["fields_added"] += added
        stats["matched"] += 1
        cache.setdefault("matches", {}).setdefault(source, {})[str(game_id)] = {
            "url": url, "referee": referee, "venue": venue, "scanned_at": current_now.isoformat(),
            "channels": len(ch_rows), "results_found": locals().get("last_results_count", 0),
        }
        if stats["matched"] % 8 == 0:
            log(f"  365scores: {stats['matched']} مباراة، حقول +{stats['fields_added']}")
        if stats["matched"] % 12 == 0:
            pause(8.0, 15.0)
        pause(2.0, 4.5)
    stats["games"] = games_done
    stats["status"] = "ok" if games_done else ("blocked" if not any(x.get("json") for x in stats["http"]) else "empty")
    return stats
def generic_anchors(page) -> list[dict]:
    try:
        return page.evaluate("""() => [...document.querySelectorAll('a[href]')].map(a => ({
            href: a.href,
            text: ((a.innerText || a.getAttribute('title') || '') + '').replace(/\\s+/g, ' ').trim()
        })).filter(x => x.href && x.text && x.text.length < 200)""")
    except Exception:                
        return []
def parse_text_details(text: str) -> dict:
    """استخراج حقول من نص صفحة مباراة عربية/إنجليزية — بالعناوين بس من غير تخمين."""
    lines = [clean(x) for x in re.split(r"\n+", text or "") if clean(x)]
    out = {}
    def after(labels, max_len=70):
        return parse_labeled_value(lines, labels, max_len)
    out["referee"] = after(["Referee", "الحكم", "حكم المباراة", "طاقم التحكيم"], 60)
    out["venue"] = after(["Stadium", "Venue", "الملعب", "الاستاد", "ستاد", "ملعب"], 70)
    out["commentator"] = after(["Commentator", "المعلق", "التعليق"], 60)
    channels = []
    for i, line in enumerate(lines):
        low = line.lower()
        if any(k in low for k in ("channel", "tv", "القناة", "القنوات", "الناقلة")):
            m = re.search(r"(?:channel|tv|القناة|القنوات|الناقلة)\s*[:：\-–]\s*(.+)$", line, re.I)
            if m:
                val = clean(m.group(1))
                if val and len(val) < 90:
                    channels.extend([clean(x) for x in re.split(r"[,/|،]+", val) if clean(x)])
            elif line in ("Channels", "القنوات الناقلة", "القنوات"):
                if i + 1 < len(lines):
                    val = clean(lines[i + 1])
                    if val and len(val) < 90:
                        channels.extend([clean(x) for x in re.split(r"[,/|،]+", val) if clean(x)])
    out["channels"] = list(dict.fromkeys([c for c in channels if c]))
    return out
def site_text_site(b: Browser, entries: list[dict], indices: list[int], cache: dict, officials_entries: dict,
                   args, site: str, extra_urls: list[str] | None = None) -> dict:
    source = SITE_LABEL[site]
    stats = {"status": "empty", "url": SITE_URL[site], "matched": 0, "pages_visited": 0,
             "fields_added": 0, "channels_added": 0, "notes": []}
    res = b.goto(SITE_URL[site])
    stats.update({"http_status": res.get("status"), "blocked": res.get("blocked"),
                  "headed": res.get("headed"), "challenge_passed": res.get("challenge_passed")})
    if res.get("blocked") or res.get("error"):
        stats["status"] = "blocked" if res.get("blocked") else "error"
        stats["notes"].append(res.get("error") or "الصفحة اتحجبت/فشلت")
        return stats
    urls = [SITE_URL[site]] + list(extra_urls or [])
    links: dict[str, str] = {}
    for url in urls:
        if url != SITE_URL[site]:
            r = b.goto(url)
            if r.get("blocked") or r.get("error"):
                continue
        b.human(b.page, 1)
        for item in generic_anchors(b.page):
            href, text = item.get("href"), item.get("text")
            if not href or not text:
                continue
            if href.startswith("http") and "#" not in href and text and len(text) < 140:
                links[href] = text
    matched: dict[int, str] = {}
    for idx in indices:
        entry = entries[idx]
        names = [entry.get("home"), entry.get("away"), entry.get("home_ar"), entry.get("away_ar")]
        home_names = names[:2] if entry.get("home") else names
        home_candidates = [entry.get("home"), entry.get("home_ar")]
        away_candidates = [entry.get("away"), entry.get("away_ar")]
        cands = []
        for href, text in links.items():
            if side_ok(home_candidates, [text]) and side_ok(away_candidates, [text]):
                sc = 2 if "match" in href.lower() or "game" in href.lower() else 0
                if re.search(r"\d{4,}", href):
                    sc += 1
                cands.append((sc, href))
        if cands:
            cands.sort(key=lambda x: -x[0])
            matched[idx] = cands[0][1]
    stats["link_count"] = len(links)
    stats["matched_links"] = len(matched)
    stats["link_samples"] = [{"href": h[:150], "text": t[:90]} for h, t in list(links.items())[:20]]
    if not matched:
        stats["status"] = "ok_no_match"
        return stats
    for idx, href in list(matched.items())[: args.max_matches]:
        entry = entries[idx]
        if stats["pages_visited"] >= args.max_matches:
            break
        page_res = b.goto(href)
        stats["pages_visited"] += 1
        if page_res.get("blocked") or page_res.get("error"):
            stats["notes"].append(f"blocked_or_error:{href[:80]}; stopping site run")
            break
        try:
            text = b.page.inner_text("body")
        except Exception:                
            continue
        if not (side_ok([entry.get("home"), entry.get("home_ar")], [text]) and
                side_ok([entry.get("away"), entry.get("away_ar")], [text])):
            stats["notes"].append(f"team_check_failed:{href[:80]}")
            continue
        details = parse_text_details(text[:30000])
        added = 0
        url = b.page.url or href
        for field, value in (("referee", details.get("referee")), ("venue", details.get("venue"))):
            if value:
                f = f"{field}_ar" if has_arabic(value) else field
                if merge_official(entry, f, value, source, url, officials_entries, entry.get("game_id")):
                    added += 1
        if details.get("commentator"):
            val = details["commentator"]
            f = "commentator_ar" if has_arabic(val) else "commentator"
            if merge_official(entry, f, val, source, url, officials_entries, entry.get("game_id")):
                added += 1
        ch_rows = []
        for name in details.get("channels") or []:
            nm = clean(name)
            if not nm or len(nm) > 60:
                continue
            if any(bad in nm.lower() for bad in ("قنوات", "channel", "القناة", "beIN", "http")):
                if nm.lower() in ("channel", "channels", "القنوات", "القنوات الناقلة"):
                    continue
            row = make_channel_row(nm, source=source)
            if row:
                ch_rows.append(row)
        added_ch = merge_channels(entry, ch_rows, source)
        stats["channels_added"] += added_ch
        added += added_ch
        stats["matched"] += 1
        stats["fields_added"] += added
        cache.setdefault("matches", {}).setdefault(source, {})[str(entry.get("game_id"))] = {
            "url": url, "details": details, "scanned_at": current_now.isoformat(),
        }
        pause(2.5, 5.0)
    stats["status"] = "ok" if stats["matched"] else "empty"
    return stats
current_now = None
def main() -> int:
    global current_now
    parser = argparse.ArgumentParser(description="وكيل متصفح #2 — تفاصيل المباريات")
    parser.add_argument("--site", default="all", choices=["all"] + SITE_NAMES)
    parser.add_argument("--max-matches", type=int, default=50)
    parser.add_argument("--max-wait", type=float, default=110.0)
    parser.add_argument("--headed", action="store_true")
    parser.add_argument("--no-write", action="store_true")
    args = parser.parse_args()
    current_now = now_cairo()
    fixtures_payload = load_json(FIXTURES, None)
    if not isinstance(fixtures_payload, dict) or not isinstance(fixtures_payload.get("matches"), list):
        log("fixtures.json مش موجود أو شكله غلط")
        return 1
    entries: list[dict] = fixtures_payload["matches"]
    officials_payload = load_json(OFFICIALS, {})
    if not isinstance(officials_payload, dict):
        officials_payload = {}
    officials_entries = officials_payload.get("entries")
    if not isinstance(officials_entries, dict):
        officials_entries = {}
        officials_payload["entries"] = officials_entries
    cache_payload = load_json(CACHE, {})
    if not isinstance(cache_payload, dict):
        cache_payload = {}
    cache_payload.setdefault("matches", {})
    report = load_json(REPORT, {})
    if not isinstance(report, dict):
        report = {}
    report.setdefault("sites", {})
    indices = window_indices(entries, current_now)
    log(f"fixtures: {len(entries)} مباراة | في النافذة (4 فاتت + 7 جاية): {len(indices)}")
    before_window = counts(entries, indices)
    before_all = count_all(entries)
    log("BEFORE " + json.dumps(before_window, ensure_ascii=False))
    sites = SITE_NAMES if args.site == "all" else [args.site]
    b = Browser(headed=args.headed)
    try:
        for site in sites:
            log(f"== {site} ==")
            t0 = time.time()
            try:
                if site == "ysscores":
                    stats = site_ysscores(b, entries, indices, cache_payload, officials_entries, args)
                elif site == "livefeed":
                    stats = site_livefeed(b, entries, indices, cache_payload, officials_entries, args)
                elif site == "fotmob":
                    stats = site_fotmob(b, entries, indices, cache_payload, officials_entries, args)
                elif site == "365scores":
                    stats = site_365scores(b, entries, indices, cache_payload, officials_entries, args)
                elif site == "elbotola":
                    stats = site_text_site(b, entries, indices, cache_payload, officials_entries, args, "elbotola",
                                           ["https://www.elbotola.com/ar/", "https://www.elbotola.com/matches/"])
                elif site == "goal":
                    stats = site_text_site(b, entries, indices, cache_payload, officials_entries, args, "goal",
                                           ["https://www.goal.com/ar/live-scores", "https://www.goal.com/en/live-scores", "https://www.goal.com/ar/%D9%86%D8%AA%D8%A7%D8%A6%D8%AC-%D9%88%D8%AA%D8%B1%D8%AA%D9%8A%D8%A8%D8%A7%D8%AA"])
                else:
                    stats = site_text_site(b, entries, indices, cache_payload, officials_entries, args, "flashscore",
                                           ["https://www.flashscore.com/football/", "https://m.flashscore.com/"])
            except Exception as error:                
                stats = {"status": "error", "error": f"{type(error).__name__}: {str(error)[:300]}",
                         "trace": traceback.format_exc()[-1200:]}
                log("  ERROR", stats["error"])
            stats["source"] = SITE_LABEL[site]
            stats["elapsed_s"] = round(time.time() - t0, 1)
            stats["finished_at"] = now_cairo().isoformat()
            report["sites"][site] = stats
            log(f"  RESULT {site}: {json.dumps({k: stats.get(k) for k in ('status', 'matched', 'pages_visited', 'channels_added', 'fields_added', 'http_status', 'blocked', 'headed')}, ensure_ascii=False)}")
            if not args.no_write:
                after_now = counts(entries, indices)
                stats["window_after"] = after_now
                report["updated_at"] = now_cairo().isoformat()
                report["window"] = {"back_days": 4, "ahead_days": 7, "fixtures_total": len(entries),
                                    "window_indices": len(indices)}
                report["before"] = {"window": before_window, "all": before_all}
                report["after"] = {"window": counts(entries, indices), "all": count_all(entries)}
                write_json(FIXTURES, fixtures_payload)
                officials_payload["updated_at"] = now_cairo().isoformat()
                officials_payload["note"] = officials_payload.get("note") or "أسماء المعلقين والحكام والملاعب من مصادر نصية — مفيش تخمين"
                write_json(OFFICIALS, officials_payload)
                cache_payload["updated_at"] = now_cairo().isoformat()
                cache_payload["note"] = "كاش وكيل المتصفح #2 (browser-*) — كل حقل معاه مصدره ولينكه"
                write_json(CACHE, cache_payload)
                write_json(REPORT, report)
    finally:
        b.quit()
    after_window = counts(entries, indices)
    after_all = count_all(entries)
    log("AFTER  " + json.dumps(after_window, ensure_ascii=False))
    log("RESULT " + json.dumps({
        "site": args.site,
        "fields": {k: f"{before_all.get(k, 0)}->{after_all.get(k, 0)}" for k in after_all},
        "window": {k: f"{before_window.get(k, 0)}->{after_window.get(k, 0)}" for k in before_window},
    }, ensure_ascii=False))
    return 0
if __name__ == "__main__":
    raise SystemExit(main())
