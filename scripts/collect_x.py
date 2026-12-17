#!/usr/bin/env python3
"""collect_x.py — سحب أهداف وملخصات وأخبار حسابات X الرياضية لـ Espi TV.

الطريق الأساسي: متصفح بشري حقيقي (Playwright/Chromium موبايل 390×844) —
جلسة واحدة لكل حساب، مهلات عشوائية 2–5 ثواني، سكرول تدريجي، ومن غير أي
طلبات API مباشرة. اللي بيتقرا هو الصفحة نفسها والردود اللي الصفحة بتحمّلها
طبيعي وهي بتفتح.

لو X حجب الطرف (login wall / 0 تغريدات / تحدي): الحالة تتسجل في التقرير
وبنكمّل ببدائل راقية بسلوك بشري:
  1) syndication timeline-profile (cdn.syndication.twimg.com / syndication.twitter.com)
  2) nitter instances (RSS ثم HTML) بواحد ورا التاني بمهلات
  3) public embed (publish.twitter.com/oembed) للـtweet ids المعروفة

اللي بيتكتب:
  docs/data/goals_x.json            — بوستات الأهداف الخام من X (مصدر دائم)
  docs/data/goal_clips.json         — دمج الأهداف في مشغل التطبيق (نفس شكل تيليجرام)
  docs/data/goal_clips_by_match.json — إعادة تجميع الأهداف على المباريات
  docs/data/news_x.json             — أخبار X الخام
  docs/data/news.json               — دمج أخبار X (source_kind=x) من غير تكرار
  docs/data/x_summaries.json        — الملخصات (فيديو + وصف + ربط بالمباراة)
  docs/data/x_report.json           — الأرقام والحالات وطريقة كل حساب
  docs/assets/x/<handle>/<id>.jpg   — صور الأخبار
  docs/assets/goals/x-<id>.jpg      — صور مصغّرة للأهداف

أوامر:
  python scripts/collect_x.py
  python scripts/collect_x.py --self-test
  python scripts/collect_x.py --max-age-hours 72 --time-budget-minutes 30
"""

from __future__ import annotations

import argparse
import datetime as dt
import difflib
import hashlib
import html as html_lib
import json
import pathlib
import random
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from sport_filter import (  # noqa: E402
    fingerprint as news_fingerprint,
    is_sports,
    looks_like_news,
    primary_team,
)

DATA_DIR = ROOT / "docs" / "data"
ASSETS_DIR = ROOT / "docs" / "assets"
GOAL_DIR = ASSETS_DIR / "goals"
X_DIR = ASSETS_DIR / "x"
SOURCES_PATH = DATA_DIR / "twitter_sources.json"

CAIRO = dt.timezone(dt.timedelta(hours=2))
UA_MOBILE = (
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36"
)
UA_DESKTOP = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
)
GOAL_WINDOW_HOURS = 72
MAX_GOAL_IMAGE_BYTES = 2 * 1024 * 1024
MAX_NEWS_IMAGE_BYTES = 4 * 1024 * 1024
MAX_DOWNLOADS_PER_ACCOUNT = 8
MAX_DOWNLOADS_PER_RUN = 70
BROWSER_ACCOUNT_BUDGET_S = 55

NITTER_INSTANCES = [
    "https://xcancel.com",
    "https://nitter.net",
    "https://nitter.poast.org",
    "https://nitter.privacyredirect.com",
    "https://nitter.tiekoetter.com",
    "https://lightbrd.com",
]

# ------------------------------------------------------------------ helpers


def now_cairo() -> dt.datetime:
    return dt.datetime.now(CAIRO)


def iso(value: dt.datetime) -> str:
    return value.astimezone(CAIRO).isoformat(timespec="seconds")


def parse_iso(value) -> dt.datetime | None:
    if not value:
        return None
    try:
        raw = str(value).strip()
        if raw.endswith("Z"):
            raw = raw[:-1] + "+00:00"
        parsed = dt.datetime.fromisoformat(raw)
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=dt.timezone.utc)
        return parsed.astimezone(CAIRO)
    except Exception:  # noqa: BLE001
        return None


def tweet_time_from_id(tweet_id: str) -> dt.datetime | None:
    try:
        ms = (int(tweet_id) >> 22) + 1288834974657
        return dt.datetime.fromtimestamp(ms / 1000, tz=dt.timezone.utc).astimezone(CAIRO)
    except Exception:  # noqa: BLE001
        return None


def parse_twitter_date(raw: str | None) -> dt.datetime | None:
    if not raw:
        return None
    for fmt in ("%a %b %d %H:%M:%S %z %Y", "%a %b %d %H:%M:%S +0000 %Y"):
        try:
            return dt.datetime.strptime(raw, fmt).astimezone(CAIRO)
        except Exception:  # noqa: BLE001
            continue
    try:
        from email.utils import parsedate_to_datetime

        return parsedate_to_datetime(raw).astimezone(CAIRO)
    except Exception:  # noqa: BLE001
        return None


def load_json(path: pathlib.Path, default):
    try:
        with path.open(encoding="utf-8") as fh:
            return json.load(fh)
    except Exception:  # noqa: BLE001
        return default


def save_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    with tmp.open("w", encoding="utf-8") as fh:
        json.dump(payload, fh, ensure_ascii=False, indent=1)
    tmp.replace(path)


def pause(a: float = 2.0, b: float = 5.0) -> None:
    time.sleep(random.uniform(a, b))


def clean_text(raw: str | None) -> str:
    text = html_lib.unescape(raw or "")
    text = text.replace("\u200f", "").replace("\u200e", "").replace("\ufeff", "")
    text = re.sub(r"https?://t\.co/\S+", "", text)
    text = re.sub(r"https?://twitter\.com/[^\s]+", "", text)
    text = re.sub(r"pic\.twitter\.com/\S+", "", text)
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def strip_html(fragment: str) -> str:
    fragment = re.sub(r"<br\s*/?>", "\n", fragment or "", flags=re.I)
    fragment = re.sub(r"</p>", "\n", fragment, flags=re.I)
    text = re.sub(r"<[^>]+>", " ", fragment)
    return clean_text(text)


EMOJI_RE = re.compile("[\U0001F000-\U0001FAFF\u2600-\u27BF\uFE0F\u200d\u2B50\u2B55]+")
HASHTAG_RE = re.compile(r"#[^\s#]+")
TCO_RE = re.compile(r"https?://\S+")


def strip_noise(text: str) -> str:
    out = EMOJI_RE.sub(" ", text or "")
    out = TCO_RE.sub(" ", out)
    out = HASHTAG_RE.sub(" ", out)
    return re.sub(r"\s+", " ", out).strip()


def norm_ar(value: str | None) -> str:
    if not value:
        return ""
    s = str(value)
    for a, b in [("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه"), ("ـ", ""),
                 ("ليفربول", "يفربول"), ("ضن داونز", "صن داونز")]:
        s = s.replace(a, b)
    s = re.sub(r"[^\w\u0600-\u06FF ]", " ", s)
    toks = [t[2:] if t.startswith("ال") and len(t) > 3 else t for t in s.split()]
    return " ".join(toks).strip().lower()


def sim(a: str | None, b: str | None) -> float:
    na, nb = norm_ar(a), norm_ar(b)
    if not na or not nb:
        return 0.0
    if na == nb:
        return 1.0
    if na in nb or nb in na:
        return 0.92
    return difflib.SequenceMatcher(None, na, nb).ratio()


def day_idx(d: str) -> int:
    try:
        return int(d[:4]) * 372 + int(d[5:7]) * 31 + int(d[8:10])
    except Exception:  # noqa: BLE001
        return 0


# ------------------------------------------------------------------ HTTP (fallbacks)


def http_get(url: str, timeout: int = 25, accept_json: bool = False) -> tuple[int, str]:
    import subprocess
    accept = "application/json,text/html;q=0.9,*/*;q=0.8" if accept_json else "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    ua = random.choice([UA_DESKTOP, UA_MOBILE])
    cmd = ["curl","-sS","-L","--max-time",str(timeout),"--compressed","-A",ua,
           "-H",f"Accept: {accept}","-H","Accept-Language: ar,en-US;q=0.8,en;q=0.6",
           "-H","Cache-Control: no-cache","-w","\n__HTTP_STATUS__%{http_code}",url]
    try:
        proc = subprocess.run(cmd, capture_output=True, timeout=timeout + 10)
        out = proc.stdout.decode("utf-8", errors="replace")
        mm = re.search(r"__HTTP_STATUS__(\d{3})$", out.strip())
        if mm:
            code = int(mm.group(1))
            body = out[: mm.start()].rstrip("\n")
            if code:
                return code, body
    except Exception:
        pass
    req = urllib.request.Request(url, headers={"User-Agent": UA_DESKTOP, "Accept": accept, "Accept-Language": "ar,en-US;q=0.8,en;q=0.6"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read()
            charset = resp.headers.get_content_charset() or "utf-8"
            return resp.status, raw.decode(charset, errors="replace")
    except urllib.error.HTTPError as exc:
        try:
            body = exc.read().decode("utf-8", errors="replace")
        except Exception:
            body = ""
        return exc.code, body
    except Exception as exc:
        return 0, f"ERR {exc}"


def download(url: str, dest: pathlib.Path, max_bytes: int) -> tuple[bool, int, str | None]:
    if not url or not url.startswith("http"):
        return False, 0, "bad_url"
    try:
        req = urllib.request.Request(url, headers={"User-Agent": UA_DESKTOP, "Referer": "https://x.com/"})
        with urllib.request.urlopen(req, timeout=25) as resp:
            data = resp.read(max_bytes + 1)
            if len(data) > max_bytes:
                return False, len(data), "too_big"
            if len(data) < 512:
                return False, len(data), "too_small"
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)
            return True, len(data), None
    except Exception as exc:  # noqa: BLE001
        return False, 0, str(exc)[:120]


# ------------------------------------------------------------------ tweet extraction


def media_from_legacy(legacy: dict) -> dict:
    photos: list[str] = []
    video_url: str | None = None
    thumb: str | None = None
    entities = legacy.get("extended_entities") or legacy.get("entities") or {}
    media = entities.get("media") if isinstance(entities, dict) else None
    if not isinstance(media, list):
        media = []
    for entry in media:
        if not isinstance(entry, dict):
            continue
        mtype = entry.get("type")
        murl = entry.get("media_url_https") or entry.get("media_url")
        if mtype == "photo" and murl:
            photos.append(murl + ("?name=large" if "?" not in murl else ""))
            thumb = thumb or murl
        elif mtype in ("video", "animated_gif"):
            thumb = thumb or murl
            info = entry.get("video_info") or {}
            variants = info.get("variants") or []
            best = None
            for var in variants:
                if not isinstance(var, dict):
                    continue
                vurl = var.get("url")
                ctype = var.get("content_type") or ""
                if vurl and ("mp4" in ctype or ".mp4" in vurl):
                    bitrate = var.get("bitrate") or 0
                    if best is None or bitrate > best[0]:
                        best = (bitrate, vurl)
            if best:
                video_url = best[1]
    return {"photos": photos, "video_url": video_url, "thumb": thumb}


def _screen_name_of(node: dict) -> str | None:
    try:
        core = node.get("core") or {}
        res = (core.get("user_results") or {}).get("result") or {}
        return ((res.get("legacy") or {}).get("screen_name")
                or (res.get("core") or {}).get("screen_name"))
    except Exception:  # noqa: BLE001
        return None


def extract_tweets_from_json(payload, handle: str, method: str, out: dict[str, dict]) -> None:
    """بيلف على أي رد JSON خاص بـX ويطلّع منه التغريدات (Tweet legacy)."""
    stack = [payload]
    guard = 0
    while stack and guard < 4000:
        guard += 1
        node = stack.pop()
        if isinstance(node, dict):
            legacy = node.get("legacy") if isinstance(node.get("legacy"), dict) else (node if ("full_text" in node or "id_str" in node) else None)
            if isinstance(legacy, dict) and ("full_text" in legacy or "id_str" in legacy):
                tid = str(node.get("rest_id") or legacy.get("id_str") or "")
                text = clean_text(legacy.get("full_text") or "")
                if tid and text and not text.startswith("RT @"):
                    created = parse_twitter_date(legacy.get("created_at")) or tweet_time_from_id(tid)
                    med = media_from_legacy(legacy)
                    screen = _screen_name_of(node) or handle
                    url = f"https://x.com/{handle}/status/{tid}"
                    if tid not in out or (out[tid].get("method") == "dom" and method != "dom"):
                        out[tid] = {
                            "id": tid,
                            "url": url,
                            "handle": handle,
                            "author": screen,
                            "text": text,
                            "created_at": iso(created) if created else None,
                            "date": created.astimezone(CAIRO).date().isoformat() if created else None,
                            "photos": med["photos"],
                            "video_url": med["video_url"],
                            "thumb": med["thumb"],
                            "is_video": bool(med["video_url"]),
                            "method": method,
                        }
            for value in node.values():
                if isinstance(value, (dict, list)):
                    stack.append(value)
        elif isinstance(node, list):
            for item in node:
                if isinstance(item, (dict, list)):
                    stack.append(item)


# ------------------------------------------------------------------ browser (human)


DOM_SCRIPT = """
() => {
  const out = [];
  document.querySelectorAll('article[data-testid="tweet"], article[role="article"], article').forEach(a => {
    const links = Array.from(a.querySelectorAll('a[href*="/status/"]'))
      .map(x => x.getAttribute('href'))
      .filter(h => h && /^\\/[^/]+\\/status\\/\\d+/.test(h));
    const timeEl = a.querySelector('time');
    const textEl = a.querySelector('div[data-testid="tweetText"]') || a.querySelector('[lang]');
    const imgs = Array.from(a.querySelectorAll('img[src*="pbs.twimg.com/media"]')).map(i => i.src);
    const videos = Array.from(a.querySelectorAll('video')).map(v => v.poster || null).filter(Boolean);
    const hasVideo = !!a.querySelector('video')
      || !!a.querySelector('div[data-testid="videoPlayer"]')
      || !!a.querySelector('[data-testid="playButton"]');
    out.push({
      links: links,
      time: timeEl ? timeEl.getAttribute('datetime') : null,
      text: textEl ? textEl.innerText : '',
      imgs: imgs,
      posters: videos,
      hasVideo: hasVideo,
    });
  });
  return out;
}
"""


def browser_fetch_account(handle: str, reports: dict) -> tuple[list[dict], str | None]:
    """فتح بروفايل الحساب بمتصفح بشري حقيقي. بيرجع (تغريدات، حالة)."""
    try:
        from playwright.sync_api import sync_playwright
    except Exception as exc:  # noqa: BLE001
        return [], "error", f"playwright_missing:{exc}"

    tweets: dict[str, dict] = {}
    network_payloads: list = []
    status = "ok"
    blocked_reason = None
    pw = br = None
    try:
        pw = sync_playwright().start()
        br = pw.chromium.launch(
            headless=True,
            args=[
                "--disable-dev-shm-usage",
                "--no-sandbox",
                "--disable-blink-features=AutomationControlled",
            ],
        )
        ctx = br.new_context(
            viewport={"width": 390, "height": 844},
            device_scale_factor=2,
            is_mobile=True,
            has_touch=True,
            locale="ar-EG",
            timezone_id="Africa/Cairo",
            user_agent=UA_MOBILE,
            extra_http_headers={"Accept-Language": "ar,en;q=0.85"},
        )
        page = ctx.new_page()

        def on_response(resp):
            try:
                url = resp.url
                if len(network_payloads) >= 40:
                    return
                if any(k in url for k in ("TweetResultByRestId", "UserTweets", "UserByScreenName", "TweetDetail")) and "json" in (resp.headers.get("content-type") or ""):
                    network_payloads.append(resp.json())
            except Exception:  # noqa: BLE001
                pass

        page.on("response", on_response)
        page.goto(f"https://x.com/{handle}", wait_until="domcontentloaded", timeout=45000)
        try:
            page.wait_for_selector("article", timeout=12000)
        except Exception:
            pass
        pause(3.0, 6.0)
        blocked_markers = ("Log in to X", "Sign in to X", "تسجيل الدخول إلى X", "انضم إلى X",
                           "Something went wrong", "Rate limit exceeded", "Try again")
        html = page.content()
        url_now = page.url or ""
        if "/i/flow/login" in url_now or "/login" in url_now:
            status, blocked_reason = "login_wall", "redirect_login"
        elif "Rate limit exceeded" in html:
            status, blocked_reason = "blocked", "rate_limit"
        elif any(m in html for m in blocked_markers[:4]) and page.locator('article[data-testid="tweet"]').count() == 0:
            status, blocked_reason = "login_wall", "login_text"

        # تصفّح بشري: سكرول تدريجي مع وقفات
        dom_rows: list[dict] = []
        for step in range(4):
            try:
                dom_rows.extend(page.evaluate(DOM_SCRIPT) or [])
            except Exception:  # noqa: BLE001
                pass
            if step < 3:
                page.mouse.wheel(0, random.randint(650, 1150))
                pause(2.0, 5.0)
        try:
            dom_rows.extend(page.evaluate(DOM_SCRIPT) or [])
        except Exception:  # noqa: BLE001
            pass

        for row in dom_rows:
            links = row.get("links") or []
            chosen = None
            for href in links:
                if href.lower().startswith(f"/{handle.lower()}/status/"):
                    chosen = href
                    break
            chosen = chosen or (links[0] if links else None)
            if not chosen:
                continue
            m = re.search(r"/status/(\d+)", chosen)
            if not m:
                continue
            tid = m.group(1)
            text = clean_text(row.get("text") or "")
            created = parse_iso(row.get("time")) or tweet_time_from_id(tid)
            posters = row.get("posters") or []
            imgs = row.get("imgs") or []
            if tid in tweets:
                # DOM مالوش رابط الفيديو الحقيقي؛ الأفضل من ردود الشبكة لو موجودة
                if row.get("hasVideo"):
                    tweets[tid]["is_video"] = True
                continue
            tweets[tid] = {
                "id": tid,
                "url": f"https://x.com/{handle}/status/{tid}",
                "handle": handle,
                "author": handle,
                "text": text,
                "created_at": iso(created) if created else None,
                "date": created.astimezone(CAIRO).date().isoformat() if created else None,
                "photos": imgs,
                "video_url": None,
                "thumb": (posters[0] if posters else (imgs[0] if imgs else None)),
                "is_video": bool(row.get("hasVideo")),
                "method": "dom",
            }

        # ردود الشبكة اللي الصفحة حمّلتها طبيعي (فيها لينكات الفيديو)
        for payload in network_payloads:
            extract_tweets_from_json(payload, handle, "browser-net", tweets)
        # لو الصفحة رجعت 0 مقالة بعد الانتظار والسكرول = حجب
        if not tweets and status == "ok":
            status, blocked_reason = ("login_wall" if "Log in" in html or "Sign in" in html else "empty"), "no_tweets_dom"
        if status == "login_wall" and not tweets:
            reports.setdefault("notes", []).append(f"{handle}: login wall")
        ctx.close()
        br.close()
        pw.stop()
        br = pw = None
        return list(tweets.values()), status if not tweets else "ok", blocked_reason
    except Exception as exc:  # noqa: BLE001
        try:
            if br:
                br.close()
            if pw:
                pw.stop()
        except Exception:  # noqa: BLE001
            pass
        return list(tweets.values()), "error", str(exc)[:160]


# ------------------------------------------------------------------ syndication fallback


def syndication_fetch(handle: str, reports: dict) -> tuple[list[dict], str | None]:
    tweets: dict[str, dict] = {}
    errors: list[str] = []
    urls = [
        f"https://syndication.twitter.com/srv/timeline-profile/screen-name/{handle}",
        f"https://cdn.syndication.twimg.com/timeline/profile?screen_name={handle}&dnt=false&with_replies=false",
    ]
    for url in urls:
        pause(1.8, 4.0)
        code, body = http_get(url)
        if code != 200 or not body:
            errors.append(f"{url.split('/')[2]}:{code}")
            continue
        if "__NEXT_DATA__" in body:
            m = re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', body, re.S)
            if m:
                try:
                    payload = json.loads(m.group(1))
                    extract_tweets_from_json(payload, handle, "syndication", tweets)
                except Exception as exc:  # noqa: BLE001
                    errors.append(f"next_data:{str(exc)[:60]}")
        if not tweets and body.lstrip().startswith(("{", "[")):
            try:
                extract_tweets_from_json(json.loads(body), handle, "syndication", tweets)
            except Exception as exc:  # noqa: BLE001
                errors.append(f"json:{str(exc)[:60]}")
        if not tweets:
            # بعض الردود بترجع HTML/JSON جواه سكربت فيه التغريدات
            try:
                extract_tweets_from_json(body, handle, "syndication", tweets)
            except Exception:  # noqa: BLE001
                pass
        if tweets:
            return list(tweets.values()), None
    return [], ("syndication_failed:" + ",".join(errors[-2:])) if errors else "syndication_empty"


# ------------------------------------------------------------------ nitter fallback


def parse_nitter_rss(handle: str, xml_text: str) -> list[dict]:
    out: dict[str, dict] = {}
    try:
        root = ET.fromstring(xml_text.strip())
    except Exception:  # noqa: BLE001
        return []
    for item in root.iter("item"):
        title = (item.findtext("title") or "").strip()
        link = (item.findtext("link") or "").strip()
        pub = (item.findtext("pubDate") or "").strip()
        desc = item.findtext("description") or ""
        m = re.search(r"/status/(\d+)", link)
        if not m:
            continue
        tid = m.group(1)
        text = strip_html(desc)
        if title and title not in text:
            text = f"{title}\n{text}".strip()
        imgs = re.findall(r'https://[^"\'\s>]+pbs\.twimg\.com/media/[^"\'\s>]+', desc)
        photos = [u for u in imgs if not re.search(r"\.(mp4|m3u8)", u)]
        vids = re.findall(r'https://[^"\'\s>]+video\.twimg\.com/[^"\'\s>]+', desc)
        created = parse_twitter_date(pub) or tweet_time_from_id(tid)
        thumb = photos[0].replace("&amp;", "&") if photos else None
        if thumb and "?" not in thumb:
            thumb += "?name=large"
        out[tid] = {
            "id": tid,
            "url": f"https://x.com/{handle}/status/{tid}",
            "handle": handle,
            "author": handle,
            "text": clean_text(text),
            "created_at": iso(created) if created else None,
            "date": created.astimezone(CAIRO).date().isoformat() if created else None,
            "photos": [p.replace("&amp;", "&") for p in photos],
            "video_url": vids[0].replace("&amp;", "&") if vids else None,
            "thumb": thumb,
            "is_video": bool(vids) or "video" in desc.lower(),
            "method": "nitter-rss",
        }
    return list(out.values())


def nitter_fetch(handle: str, reports: dict) -> tuple[list[dict], str | None]:
    errors: list[str] = []
    for base in NITTER_INSTANCES:
        pause(2.0, 4.5)
        code, body = http_get(f"{base}/{handle}/rss")
        if code == 200 and "<rss" in body:
            tweets = parse_nitter_rss(handle, body)
            if tweets:
                return tweets, None
            errors.append(f"{base}:empty_rss")
        else:
            errors.append(f"{base}:{code}")
    return [], "nitter_failed:" + ",".join(errors[-3:])


# ------------------------------------------------------------------ embed fallback


def embed_fetch(handle: str, known_ids: list[str], reports: dict) -> tuple[list[dict], str | None]:
    tweets: list[dict] = []
    tried = 0
    for tid in known_ids[:4]:
        pause(1.5, 3.0)
        tried += 1
        url = "https://publish.twitter.com/oembed?" + urllib.parse.urlencode(
            {"url": f"https://twitter.com/{handle}/status/{tid}", "omit_script": "1", "dnt": "true"}
        )
        code, body = http_get(url, accept_json=True)
        if code != 200 or not body:
            continue
        try:
            payload = json.loads(body)
        except Exception:  # noqa: BLE001
            continue
        html = payload.get("html") or ""
        text = strip_html(html)
        created = tweet_time_from_id(tid)
        if text:
            tweets.append({
                "id": tid,
                "url": f"https://x.com/{handle}/status/{tid}",
                "handle": handle,
                "author": payload.get("author_name") or handle,
                "text": clean_text(text),
                "created_at": iso(created) if created else None,
                "date": created.astimezone(CAIRO).date().isoformat() if created else None,
                "photos": [],
                "video_url": None,
                "thumb": None,
                "is_video": False,
                "method": "embed",
            })
    if tweets:
        return tweets, None
    return [], "embed_empty" if tried else "embed_no_ids"


# ------------------------------------------------------------------ goal parsing


MINUTE_PATTERNS = [
    re.compile(r"(?:الدقيقة|الدقيقه|دقيقة|د)\s*[.:]?\s*(\d{1,3})(?:\s*\+\s*(\d{1,2}))?", re.I),
    re.compile(r"(?:^|[\s|(\-–—·•])\(?(\d{1,3})(?:\s*\+\s*(\d{1,2}))?\s*['’′‘]", re.I),
    re.compile(r"\b(?:min(?:ute)?|mins?)\s*[.:]?\s*(\d{1,3})(?:\s*\+\s*(\d{1,2}))?", re.I),
    re.compile(r"(\d{1,3})(?:\s*\+\s*(\d{1,2}))?\s*(?:دقيقة|د\b)", re.I),
]
GOAL_CUES = (
    "هدف", "أهداف", "اهداف", "جووول", "جوول", "جول", "يسجل", "سجل", "احرز", "أحرز",
    "goal", "goals", "scorer", "scored", "scores",
)
SUMMARY_CUES = ("ملخص", "ملخصات", "هايلايت", "أبرز لقطات", "highlights", "summary", "full highlights")
PENALTY_RE = re.compile(r"(?:ركلة جزاء|ضربة جزاء|ض\.ج|penalty|pen\.?)", re.I)
OWN_GOAL_RE = re.compile(r"(?:هدف عكسي|هدف في مرماه|own goal)", re.I)
ASSIST_RE = re.compile(r"(?:بصناعة|بتمريرة|صناعة|assist(?:\s+by)?|assisted by)\s*[:\-]?\s*([^\n|•·,،]{2,35})", re.I)

BAD_TEAM_TOKENS = {
    "هدف", "هدف اول", "هدف ثاني", "هدف ثالث", "اول", "تاني", "ثاني", "ثالث", "رابع",
    "الدقيقة", "دقيقة", "ملخص", "ملخصات", "مباراة", "المباراة", "لقاء", "اللقاء",
    "فيديو", "رابط", "goal", "goals", "match", "video", "penalty", "live", "full",
    "highlights", "summary", "الهدف", "الاهداف", "اهداف", "أهداف", "score", "نتيجة",
    "الدوري", "كاس", "كأس", "بطولة", "شاهد", "الان", "الآن", "عاجل", "breaking",
}


def clean_team_candidate(raw: str) -> str:
    s = strip_noise(raw or "")
    s = re.sub(r"^[\s\-–—:|\]\[()»«\"'.,،]+", "", s)
    s = re.sub(r"[\s\-–—:|\]\[()»«\"'.,،]+$", "", s)
    for _ in range(3):
        s2 = re.sub(
            r"^(?:هدف|أهداف|اهداف|الهدف|goal|goals|ملخص|summary|مباراة|لقاء|الدقيقة|دقيقة)\s*"
            r"(?:أول|اول|ثاني|تاني|ثالث|تالت|رابع|رابعة)?\s*(?:ل\s*[ـ\-]?\s*|لـ\s*|في\s+|من\s+|على\s+|ضد\s+)?",
            "", s, flags=re.I,
        ).strip()
        s2 = re.sub(r"^(?:ل\s*[ـ\-]?\s*|لـ\s*|ضد\s+)\s*", "", s2)
        if s2 == s:
            break
        s = s2
    s = re.sub(r"\s+(?:ضد|vs\.?|v)\s*$", "", s, flags=re.I)
    s = re.sub(r"\s*\(?(?:\d{1,2})?\s*[-–:]\s*(?:\d{1,2})\)?\s*$", "", s)
    s = re.sub(r"^\s*\(?(?:\d{1,2})\s*[-–:]\s*(?:\d{1,2})\)?\s+", "", s)
    s = re.sub(r"\s*\((?:\d{1,2}[-–:]\d{1,2})\)\s*", " ", s)
    s = re.sub(r"\s+", " ", s).strip(" .،:|-–—()")
    return s


def valid_team(name: str) -> bool:
    if not name or len(name) < 2 or len(name) > 32:
        return False
    flat = re.sub(r"\s+", " ", name).strip().lower()
    if flat in BAD_TEAM_TOKENS:
        return False
    if re.fullmatch(r"[\d\s\-–:]+", name):
        return False
    if re.fullmatch(r"(?:هدف|goal|goals?|ملخص|summary|فيديو|video)\b.*", flat):
        return False
    if any(w in flat for w in ("الدقيقة", "دقيقة", "minute", "رابط", "تابع", "اشترك")):
        return False
    return bool(re.search(r"[A-Za-z\u0621-\u064A]", name))


VS_RE = re.compile(
    r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A0-9 .'’&\-]{1,30}?)\s*"
    r"(?:\bvs\.?\b|\bv\b|×|\bضد\b|\bضدّ\b|\bيلاقي\b|\bيواجه\b|\bagainst\b)\s*"
    r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A0-9 .'’&\-]{2,30})",
    re.I,
)
SCORE_TEAMS_RE = re.compile(
    r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A0-9 .'’&\-]{1,28}?)\s*"
    r"\(?(\d{1,2})\)?\s*[-–—:]\s*\(?(\d{1,2})\)?\s*"
    r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A0-9 .'’&\-]{2,28})"
)


class KnownTeams:
    """أسماء الفرق من fixtures/results عشان استخراج الفريقين يبقى أدق."""

    def __init__(self, matches: list[dict]):
        self.by_norm: dict[str, str] = {}
        for m in matches:
            for ar_field, en_field in (("home_ar", "home"), ("away_ar", "away")):
                ar_name = m.get(ar_field)
                en_name = m.get(en_field)
                if isinstance(ar_name, str) and len(ar_name.strip()) >= 3:
                    key = norm_ar(ar_name)
                    if key and key not in self.by_norm:
                        self.by_norm[key] = ar_name.strip()
                    if isinstance(en_name, str) and len(en_name.strip()) >= 3:
                        ekey = norm_ar(en_name)
                        if ekey and ekey not in self.by_norm:
                            self.by_norm[ekey] = ar_name.strip()
                elif isinstance(en_name, str) and len(en_name.strip()) >= 3:
                    key = norm_ar(en_name)
                    if key and key not in self.by_norm:
                        self.by_norm[key] = en_name.strip()

    def find(self, text: str) -> list[tuple[int, str]]:
        flat = " " + norm_ar(text) + " "
        found: list[tuple[int, str]] = []
        for key, display in self.by_norm.items():
            if len(key) < 3:
                continue
            idx = flat.find(" " + key + " ")
            if idx < 0:
                idx = flat.find(" " + key)
            if idx >= 0:
                found.append((idx, display))
        found.sort(key=lambda x: (x[0], -len(x[1])))
        # شيل أي اسم فريق جزء من اسم أطول اتلقى في نفس المكان
        result: list[tuple[int, str]] = []
        for idx, display in found:
            if any(abs(idx - i) <= 1 and len(d) > len(display) for i, d in result):
                continue
            if any(norm_ar(d) == norm_ar(display) for _, d in result):
                continue
            result.append((idx, display))
        return result

    def pair(self, text: str) -> tuple[str, str] | None:
        hits = self.find(text)
        if len(hits) >= 2:
            return hits[0][1], hits[1][1]
        return None


def parse_minute(text: str) -> tuple[int, int | None, str] | None:
    cleaned = EMOJI_RE.sub(" ", text or "")
    for pat in MINUTE_PATTERNS:
        m = pat.search(cleaned)
        if m:
            minute = int(m.group(1))
            if minute > 130:
                continue
            extra = m.group(2)
            extra_i = int(extra) if extra and extra.isdigit() else None
            label = f"{minute}+{extra_i}" if extra_i else str(minute)
            return minute, extra_i, label
    return None


def extract_teams(text: str, known: KnownTeams) -> tuple[str, str] | None:
    known_pair = known.pair(text)
    if known_pair:
        return known_pair
    cleaned = strip_noise(text)
    segments = re.split(r"[\n|•·]|(?:\s[-–—]\s)", cleaned)
    candidates = [cleaned] + segments
    for seg in candidates:
        seg = seg.strip()
        if len(seg) < 5:
            continue
        m = SCORE_TEAMS_RE.search(seg)
        if m:
            a, b = clean_team_candidate(m.group(1)), clean_team_candidate(m.group(4))
            if valid_team(a) and valid_team(b) and sim(a, b) < 0.9:
                return a, b
        m = VS_RE.search(seg)
        if m:
            a, b = clean_team_candidate(m.group(1)), clean_team_candidate(m.group(2))
            if valid_team(a) and valid_team(b) and sim(a, b) < 0.9:
                return a, b
    return None


def extract_player(text: str, teams: tuple[str, str] | None, minute_label: str | None = None) -> str | None:
    raw = EMOJI_RE.sub(" ", text or "")
    candidates: list[str] = []
    m = re.search(
        r"(?:اللاعب|باسم اللاعب|باسم|سجل|يسجل|أحرز|احرز|player|scorer)\s*[:\-–]?\s*"
        r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A .'’\-]{2,36})",
        raw, re.I,
    )
    if m:
        candidates.append(m.group(1))
    m = re.search(r"⚽\s*([^\n|•·,،]{2,40})", text or "")
    if m:
        candidates.append(m.group(1))
    for m in re.finditer(
        r"(?:^|\s)هدف\s+(?:أول|اول|ثاني|تاني|ثالث|تالت|رابع)?\s*(?:ل\s*[ـ\-]?\s*|لـ\s*|من\s+)?\s*"
        r"([A-Za-z\u0621-\u064A][A-Za-z\u0621-\u064A .'’\-]{2,34})",
        raw, re.I,
    ):
        candidates.append(m.group(1))
    # سطر لوحده شكلُه اسم لاعب
    for seg in re.split(r"[\n|•·]", raw):
        seg = re.sub(r"(?:الدقيقة|الدقيقه|دقيقة|د)\s*\.?\s*\d{1,3}(?:\s*\+\s*\d{1,2})?", " ", seg, flags=re.I)
        seg = re.sub(r"\d{1,3}\s*(?:'|’|′)", " ", seg)
        seg = seg.strip(" .،:-–—()")
        words = seg.split()
        if 1 <= len(words) <= 5 and 3 <= len(seg) <= 34:
            candidates.append(seg)

    stop = {
        "هدف", "أول", "اول", "ثاني", "تاني", "ثالث", "تالت", "رابع", "الدقيقة", "دقيقة",
        "ضربة جزاء", "ركلة جزاء", "هدف عكسي", "في مرماه", "goal", "goals", "penalty",
        "هدف اول", "هدف ثاني", "هدف ثالث", "الهدف", "أهداف", "اهداف", "ملخص", "مباراة",
        "الشوط الاول", "الشوط الثاني", "ضد", "لـ", "في", "من", "على", "vs", "match",
    }
    team_norms = [norm_ar(t) for t in (teams or ("", "")) if t]
    for cand in candidates:
        s = clean_text(cand)
        s = re.split(r"\s*(?:\||•|·|—|–|\s-\s)\s*", s)[0]
        s = re.sub(r"\((?:[^)]*)\)", " ", s)
        s = re.sub(r"(?:من ركلة جزاء|بركلة جزاء|ركلة جزاء|ضربة جزاء|ض\.ج|penalty|من ضربة جزاء)", " ", s, flags=re.I)
        s = re.sub(r"(?:ضد|في مرمى|في مرماه|امام|أمام|ضد فريق)\s+.*$", " ", s)
        s = re.sub(r"(?:الدقيقة|الدقيقه|دقيقة|د)\s*\.?\s*\d{1,3}(?:\s*\+\s*\d{1,2})?", " ", s, flags=re.I)
        s = re.sub(r"\b(?:الدقيقة|دقيقة|هدف|أول|اول|ثاني|تاني|ثالث|تالت|سجل|يسجل|باسم|اللاعب)\b", " ", s)
        if minute_label:
            s = s.replace(minute_label, " ")
        s = re.sub(r"[\d'’′]+", " ", s)
        s = re.sub(r"\s+", " ", s).strip(" .،:|-–—()\"'")
        if not s or s.lower() in stop:
            continue
        if team_norms and any(sim(s, t) > 0.86 or norm_ar(t) in norm_ar(s) for t in team_norms):
            continue
        if len(s) < 3 or len(s) > 34:
            continue
        if len(s.split()) > 5:
            s = " ".join(s.split()[:4])
        return s
    return None


def parse_goal_post(text: str, known: KnownTeams) -> dict | None:
    if not text:
        return None
    low = text.lower()
    has_cue = any(cue in low for cue in GOAL_CUES)
    is_summary_only = any(cue in low for cue in SUMMARY_CUES) and not any(
        cue in low for cue in ("هدف", "أهداف", "goal")
    )
    if not has_cue or is_summary_only:
        return None
    teams = extract_teams(text, known)
    minute_info = parse_minute(text)
    # محتاج دقيقة أو على الأقل فريقين + كلمة هدف
    if not teams or not minute_info:
        return None
    minute, extra, label = minute_info
    home_ar, away_ar = teams
    score_m = re.search(
        rf"{re.escape(home_ar)}[^\d]{{0,6}}(\d{{1,2}})\s*[-–:]\s*(\d{{1,2}})[^\d]{{0,6}}{re.escape(away_ar)}",
        text,
    )
    score_home = int(score_m.group(1)) if score_m else None
    score_away = int(score_m.group(2)) if score_m else None
    if score_home is None:
        loose = SCORE_TEAMS_RE.search(text)
        if loose:
            score_home, score_away = int(loose.group(2)), int(loose.group(3))
        else:
            all_scores = re.findall(r"(?<![\d'])(\d{1,2})\s*[-–:]\s*(\d{1,2})(?![\d'])", text)
            valid_scores = [(int(a), int(b)) for a, b in all_scores if int(a) <= 12 and int(b) <= 12]
            if len(valid_scores) == 1:
                score_home, score_away = valid_scores[0]
    player = extract_player(text, teams, label)
    assist_m = ASSIST_RE.search(text)
    assist = clean_text(assist_m.group(1)).strip(" .،:|-–—") if assist_m else None
    if assist and len(assist) > 34:
        assist = None
    scoring_team = home_ar
    # لو الفريق صاحب الهدف مكتوب «هدف لـ X» والفريقين معروفين
    lead = re.search(r"هدف\s+(?:أول|اول|ثاني|تاني|ثالث|تالت)?\s*ل\s*[ـ\-]?\s*(.{2,28})", text)
    if lead:
        cand = clean_team_candidate(lead.group(1))
        if sim(cand, home_ar) >= 0.75:
            scoring_team = home_ar
        elif sim(cand, away_ar) >= 0.75:
            scoring_team = away_ar
    opponent = away_ar if scoring_team == home_ar else home_ar
    return {
        "home_ar": home_ar,
        "away_ar": away_ar,
        "team": scoring_team,
        "opponent": opponent,
        "score_home": score_home,
        "score_away": score_away,
        "goal_no": None,
        "player_ar": player,
        "assist_ar": assist,
        "minute": minute,
        "minute_extra": extra,
        "minute_label": label,
        "penalty": bool(PENALTY_RE.search(text)),
        "own_goal": bool(OWN_GOAL_RE.search(text)),
    }


def parse_summary_post(text: str, known: KnownTeams) -> dict | None:
    low = (text or "").lower()
    if not any(cue in low for cue in SUMMARY_CUES):
        return None
    teams = extract_teams(text, known)
    if not teams:
        return None
    return {"home_ar": teams[0], "away_ar": teams[1]}


# ------------------------------------------------------------------ match linking


class Fixtures:
    def __init__(self, matches: list[dict]):
        self.matches: dict = {}
        for m in matches:
            if isinstance(m, dict) and m.get("game_id") is not None:
                self.matches[m["game_id"]] = m

    def link(self, home_ar: str, away_ar: str, date: str | None, minute: int | None = None,
             player: str | None = None) -> tuple[dict | None, float]:
        best = None
        for mid, m in self.matches.items():
            mh = m.get("home_ar") or m.get("home")
            ma = m.get("away_ar") or m.get("away")
            s = max(
                min(sim(home_ar, mh), sim(away_ar, ma)),
                min(sim(home_ar, ma), sim(away_ar, mh)),
            )
            if s < 0.75:
                continue
            kickoff = (m.get("kickoff") or m.get("date") or "")[:10]
            if date and kickoff and abs(day_idx(kickoff) - day_idx(date)) > 1:
                continue
            bonus = 0.0
            for g in (m.get("goals") or []):
                if not isinstance(g, dict):
                    continue
                gm = g.get("minute")
                gp = g.get("player") or g.get("player_ar")
                if gm is not None and minute is not None and abs(gm - minute) <= 2:
                    bonus = 0.03
                    if player and gp and sim(player, gp) >= 0.65:
                        bonus = 0.05
                    break
            # ترتيب مباراة فيها نفس الفريقين بالضبط
            s = min(1.0, s + bonus)
            if best is None or s > best[0]:
                best = (s, mid, m)
        if not best:
            return None, 0.0
        return best[2], round(best[0], 2)


# ------------------------------------------------------------------ translation (optional)


class LazyTranslator:
    def __init__(self):
        self.engine = None
        self.failed = False

    def arabic(self, text: str) -> str | None:
        if not text or self.failed:
            return None
        try:
            if self.engine is None:
                from translate import Engine, is_foreign
                if not is_foreign(text):
                    return None
                self.engine = Engine(max_requests=120, verbose=False)
            res = self.engine.translate(text)
            if res and res.get("ar"):
                return res["ar"]
        except Exception as exc:  # noqa: BLE001
            self.failed = True
            print(f"  translate skipped: {exc}")
        return None

    def save(self):
        try:
            if self.engine is not None:
                self.engine.save_cache()
        except Exception:  # noqa: BLE001
            pass


# ------------------------------------------------------------------ main pipeline


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="سحب حسابات X الرياضية لـ Espi TV")
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--max-age-hours", type=int, default=72)
    parser.add_argument("--time-budget-minutes", type=int, default=30)
    parser.add_argument("--max-accounts", type=int, default=0)
    parser.add_argument("--no-browser", action="store_true")
    args = parser.parse_args(argv)

    if args.self_test:
        return self_test()

    started = time.time()
    budget_s = max(120, args.time_budget_minutes * 60)
    now = now_cairo()
    sources_payload = load_json(SOURCES_PATH, {})
    accounts = [a for a in (sources_payload.get("accounts") or []) if isinstance(a, dict) and a.get("handle")]
    if not accounts:
        print("no X accounts in twitter_sources.json")
        return 1
    # الأولوية للحسابات الجديدة (priority=true) وبعدها الباقي
    accounts.sort(key=lambda a: (0 if a.get("priority") else 1, accounts.index(a)))
    if args.max_accounts > 0:
        accounts = accounts[: args.max_accounts]

    fixtures_payload = load_json(DATA_DIR / "fixtures.json", {})
    results_payload = load_json(DATA_DIR / "results_recent.json", {})
    all_matches = []
    for m in (fixtures_payload.get("matches") or []) + (fixtures_payload.get("results") or []) + (results_payload.get("matches") or []):
        if isinstance(m, dict) and m.get("game_id") is not None:
            all_matches.append(m)
    fx = Fixtures(all_matches)
    known = KnownTeams(all_matches)

    prev_goals_x = load_json(DATA_DIR / "goals_x.json", {})
    raw_goal_posts: list[dict] = [p for p in (prev_goals_x.get("items") or []) if isinstance(p, dict)]
    seen_goal_urls = {p.get("post_url") for p in raw_goal_posts}
    prev_news_x = load_json(DATA_DIR / "news_x.json", {})
    raw_news_x: list[dict] = [n for n in (prev_news_x.get("items") or []) if isinstance(n, dict)]
    prev_summaries = load_json(DATA_DIR / "x_summaries.json", {})
    summaries: list[dict] = [s for s in (prev_summaries.get("items") or []) if isinstance(s, dict)]
    seen_summary_urls = {s.get("url") for s in summaries}

    report = {
        "updated_at": iso(now),
        "accounts_before": len(accounts),
        "accounts": [],
        "notes": [],
        "methods": {"browser": 0, "dom": 0, "browser-net": 0, "syndication": 0, "nitter": 0, "embed": 0},
    }
    tweets_by_account: dict[str, dict] = {}
    downloads = 0
    translator = LazyTranslator()
    goal_posts_new = 0
    news_new_raw = 0
    summaries_new = 0

    for idx, entry in enumerate(accounts):
        handle = str(entry["handle"]).strip()
        kind = entry.get("kind") or "news"
        acc_rep = {
            "handle": handle, "kind": kind, "priority": bool(entry.get("priority")),
            "tweets": 0, "goals": 0, "news": 0, "summaries": 0,
            "method": None, "status": "pending",
        }
        tweets: dict[str, dict] = {}
        elapsed = time.time() - started
        use_browser = (not args.no_browser) and bool(entry.get("priority")) and elapsed < budget_s * 0.8
        statuses = []
        if use_browser:
            dom_tweets, st, reason = browser_fetch_account(handle, report)
            statuses.append(st or "ok")
            if reason:
                acc_rep["browser_note"] = reason
            for tw in dom_tweets:
                tweets[tw["id"]] = tw
            if st == "login_wall":
                acc_rep["login_wall"] = True
            if not tweets:
                acc_rep["status"] = st or "empty"
        if not tweets:
            pause(2.0, 4.5)
            syn_tweets, syn_err = syndication_fetch(handle, report)
            if syn_tweets:
                for tw in syn_tweets:
                    tweets[tw["id"]] = tw
                acc_rep["fallback"] = "syndication"
            elif syn_err:
                statuses.append(syn_err)
        if not tweets:
            pause(2.0, 4.5)
            nit_tweets, nit_err = nitter_fetch(handle, report)
            if nit_tweets:
                for tw in nit_tweets:
                    tweets[tw["id"]] = tw
                acc_rep["fallback"] = "nitter"
            elif nit_err:
                statuses.append(nit_err)
        if not tweets:
            # embed بمحاولة على ids معروفة من runs قديمة لنفس الحساب
            known_ids = [p.get("tweet_id") for p in raw_goal_posts if p.get("account") == handle and p.get("tweet_id")]
            known_ids += [n.get("tweet_id") for n in raw_news_x if n.get("account") == handle and n.get("tweet_id")]
            if known_ids:
                emb_tweets, emb_err = embed_fetch(handle, known_ids, report)
                for tw in emb_tweets:
                    tweets[tw["id"]] = tw
                if emb_tweets:
                    acc_rep["fallback"] = "embed"
                elif emb_err:
                    statuses.append(emb_err)
        if not tweets:
            acc_rep["status"] = "blocked" if (acc_rep.get("login_wall") or any("wall" in s or "blocked" in s for s in statuses)) else "empty"
            acc_rep["notes"] = statuses[-3:]
            report["accounts"].append(acc_rep)
            print(f"  X {handle:18} {acc_rep['status']:8} 0 tweets ({'; '.join(acc_rep.get('notes') or [])})")
            continue

        # فلترة العمر
        cutoff = now - dt.timedelta(hours=args.max_age_hours)
        kept_tweets: list[dict] = []
        for tw in tweets.values():
            stamp = parse_iso(tw.get("created_at"))
            if stamp and stamp < cutoff:
                continue
            med = None
            texts = tw.get("text") or ""
            if not texts.strip():
                continue
            tw["text"] = texts.strip()
            kept_tweets.append(tw)
        kept_tweets.sort(key=lambda t: t.get("created_at") or "", reverse=True)
        acc_rep["tweets"] = len(kept_tweets)
        methods = [t.get("method") for t in kept_tweets]
        if methods:
            m0 = methods[0]
            acc_rep["method"] = "browser" if m0 in ("dom", "browser-net") else m0
            report["methods"][m0] = report["methods"].get(m0, 0) + 1
        acc_rep["status"] = "ok" if kept_tweets else "empty_after_filter"
        tweets_by_account[handle] = {"kind": kind, "tweets": kept_tweets, "rep": acc_rep}

        # ---- استخراج الأهداف والملخصات والأخبار
        acc_downloads = 0
        for tw in kept_tweets:
            text = tw["text"]
            goal = parse_goal_post(text, known)
            if goal:
                # تنزيل صورة مصغرة للهدف
                thumb_local = None
                thumb_src = tw.get("thumb") or (tw.get("photos") or [None])[0]
                if thumb_src and downloads < MAX_DOWNLOADS_PER_RUN and acc_downloads < MAX_DOWNLOADS_PER_ACCOUNT:
                    dest = GOAL_DIR / f"x-{tw['id']}.jpg"
                    if dest.exists() and dest.stat().st_size > 1024:
                        thumb_local = str(dest.relative_to(ROOT))
                    else:
                        ok, _size, _reason = download(thumb_src, dest, MAX_GOAL_IMAGE_BYTES)
                        downloads += 1
                        acc_downloads += 1
                        if ok:
                            thumb_local = str(dest.relative_to(ROOT))
                if tw["url"] not in seen_goal_urls:
                    raw_goal_posts.append({
                        "post_url": tw["url"],
                        "tweet_id": tw["id"],
                        "account": handle,
                        "source_kind": "x",
                        "published_at": tw.get("created_at"),
                        "raw_text": clean_text(text)[:400],
                        "video_url": tw.get("video_url"),
                        "thumb": thumb_src,
                        "thumb_local": thumb_local,
                        **goal,
                    })
                    seen_goal_urls.add(tw["url"])
                    goal_posts_new += 1
                acc_rep["goals"] += 1
                continue

            summary = parse_summary_post(text, known)
            if summary and (tw.get("is_video") or tw.get("video_url")):
                if tw["url"] not in seen_summary_urls:
                    fix, conf = fx.link(summary["home_ar"], summary["away_ar"], tw.get("date"))
                    summaries.append({
                        "url": tw["url"], "tweet_id": tw["id"], "account": handle,
                        "text": clean_text(text)[:400],
                        "home_ar": summary["home_ar"], "away_ar": summary["away_ar"],
                        "match_id": fix.get("game_id") if fix else None,
                        "match_confidence": conf if fix else 0.0,
                        "video_url": tw.get("video_url"), "thumb": tw.get("thumb"),
                        "published_at": tw.get("created_at"),
                    })
                    seen_summary_urls.add(tw["url"])
                    summaries_new += 1
                acc_rep["summaries"] += 1
                continue

            # ---- أخبار: رياضية بس، ومن غير أي حاجة مش رياضية
            body = clean_text(text)
            if len(body) < 45:
                continue
            title = body.split("\n")[0].strip()
            if len(title) < 25 and "\n" in body:
                title = body[:120]
            if len(title) > 160:
                cut = title[:160]
                if " " in cut:
                    cut = cut.rsplit(" ", 1)[0]
                title = cut
            if not looks_like_news(title):
                # جرّب أول جملتين كعنوان
                alt_title = " ".join(body.split()[:16])
                if not looks_like_news(alt_title):
                    continue
                title = alt_title
            if not is_sports(title, body[:400], body[:800], handle, trusted_source=True):
                continue
            day = (tw.get("date") or (tw.get("created_at") or "")[:10])
            fp = news_fingerprint(title, primary_team(f"{title} {body}"), day)
            url = tw["url"]
            if any(n.get("url") == url or n.get("fingerprint") == fp for n in raw_news_x):
                acc_rep["news"] += 1
                continue
            image = None
            img_src = (tw.get("photos") or [None])[0] or tw.get("thumb")
            if img_src and downloads < MAX_DOWNLOADS_PER_RUN and acc_downloads < MAX_DOWNLOADS_PER_ACCOUNT:
                dest = X_DIR / handle / f"{tw['id']}.jpg"
                if dest.exists() and dest.stat().st_size > 1024:
                    image = str(dest.relative_to(ROOT))
                else:
                    ok, _size, _reason = download(img_src, dest, MAX_NEWS_IMAGE_BYTES)
                    downloads += 1
                    acc_downloads += 1
                    if ok:
                        image = str(dest.relative_to(ROOT))
            item = {
                "title": title,
                "summary": body[:320],
                "body": body[:1200],
                "full_text": body[:4000],
                "image": image,
                "source": handle,
                "source_kind": "x",
                "account": handle,
                "tweet_id": tw["id"],
                "link": url,
                "url": url,
                "published_at": tw.get("created_at") or iso(now),
                "cat": "news",
                "fingerprint": fp,
                "lang": "ar" if re.search(r"[\u0621-\u064A]", body) else "en",
            }
            if item["lang"] == "en":
                title_ar = translator.arabic(title)
                body_ar = translator.arabic(body[:800])
                if title_ar:
                    item["title_ar"] = title_ar
                if body_ar:
                    item["body_ar"] = body_ar
                    item["summary_ar"] = body_ar[:320]
            raw_news_x.append(item)
            news_new_raw += 1
            acc_rep["news"] += 1
        report["accounts"].append(acc_rep)
        print(
            f"  X {handle:18} {acc_rep['status']:8} tweets={acc_rep['tweets']:3} "
            f"goals={acc_rep['goals']:2} news={acc_rep['news']:2} "
            f"method={acc_rep.get('method') or acc_rep.get('fallback') or '-'}"
            + (f" [{','.join(acc_rep.get('notes') or [])}]" if acc_rep.get("notes") else "")
        )
        # مهلة بين الحسابات
        if idx < len(accounts) - 1:
            pause(2.0, 5.0)

    translator.save()

    # ------------------------------------------------------------------ merge goals into goal_clips.json
    gc = load_json(DATA_DIR / "goal_clips.json", {})
    clips: list[dict] = [c for c in (gc.get("items") or []) if isinstance(c, dict)]
    goals_new = 0
    goals_merged = 0

    def find_existing(goal_post: dict, match: dict | None) -> dict | None:
        date = (goal_post.get("published_at") or "")[:10]
        minute = goal_post.get("minute")
        player = goal_post.get("player_ar")
        for clip in clips:
            if clip.get("source_kind") != "x" and clip.get("date") and date:
                if abs(day_idx(clip["date"][:10]) - day_idx(date)) > 1:
                    # ممكن يكون نفس الهدف بعد منتصف الليل؟ سيب ±1 يوم
                    continue
            if clip.get("minute") is not None and minute is not None and abs(clip["minute"] - minute) > 1:
                continue
            if match and clip.get("match_id") is not None and str(clip.get("match_id")) == str(match.get("game_id")):
                pass
            else:
                h, a = clip.get("home_ar") or clip.get("team"), clip.get("away_ar") or clip.get("opponent")
                s = max(
                    min(sim(goal_post.get("home_ar"), h), sim(goal_post.get("away_ar"), a)),
                    min(sim(goal_post.get("home_ar"), a), sim(goal_post.get("away_ar"), h)),
                )
                if s < 0.78:
                    continue
            cp = clip.get("player_ar")
            if player and cp and sim(player, cp) < 0.6:
                continue
            return clip
        return None

    def merge_source(existing: dict, post: dict, match: dict | None, conf: float) -> None:
        url = post["post_url"]
        sources = list(existing.get("sources") or [])
        for u in [existing.get("post_url")] + list(existing.get("alt_posts") or []):
            if u and u not in sources:
                sources.append(u)
        if url not in sources:
            sources.append(url)
        existing["sources"] = sources[:12]
        existing["sources_count"] = len(existing["sources"])
        alts = list(existing.get("alt_posts") or [])
        for u in sources:
            if u and u not in alts and not str(u).startswith("https://t.me/"):
                alts.append(u)
        if url not in alts:
            alts.append(url)
        existing["alt_posts"] = alts[:12]
        xa = list(existing.get("x_accounts") or [])
        if post.get("account") and post["account"] not in xa:
            xa.append(post["account"])
        existing["x_accounts"] = xa
        existing["has_x"] = True
        if not existing.get("player_ar") and post.get("player_ar"):
            existing["player_ar"] = post["player_ar"]
        if existing.get("score_home") is None and post.get("score_home") is not None:
            existing["score_home"] = post["score_home"]
            existing["score_away"] = post.get("score_away")
        if not existing.get("thumb") and (post.get("thumb") or post.get("thumb_local")):
            existing["thumb"] = post.get("thumb")
        if not existing.get("thumb_local") and post.get("thumb_local"):
            existing["thumb_local"] = post["thumb_local"]
        if not existing.get("media_cdn") and post.get("video_url"):
            existing["media_cdn"] = post.get("video_url")
            existing["media_url"] = post.get("video_url")
            existing["media_kind"] = "video"
            existing["media_status"] = "x_video"
        if match and not existing.get("match_in_fixtures"):
            existing["match_id"] = match.get("game_id")
            existing["match_key"] = f"365-{match.get('game_id')}"
            existing["match_in_fixtures"] = True
            existing["match_confidence"] = conf
            existing["confidence"] = conf
            existing["match_home_ar"] = match.get("home_ar")
            existing["match_away_ar"] = match.get("away_ar")
            existing["match_kickoff"] = match.get("kickoff")

    # نعالج الأهداف الجديدة/المحدّثة من X (اللي في raw_goal_posts ومسجّلة بحسابات X)
    x_posts_sorted = sorted(
        [p for p in raw_goal_posts if p.get("source_kind") == "x" and p.get("post_url")],
        key=lambda p: p.get("published_at") or "", reverse=True,
    )
    cutoff48 = now - dt.timedelta(hours=48)
    for post in x_posts_sorted:
        stamp = parse_iso(post.get("published_at")) or now
        if stamp < cutoff48:
            continue
        date = (post.get("published_at") or "")[:10]
        match, conf = fx.link(post.get("home_ar"), post.get("away_ar"), date,
                              post.get("minute"), post.get("player_ar"))
        existing = find_existing(post, match)
        if existing:
            before = set(existing.get("sources") or [])
            merge_source(existing, post, match, conf)
            if post["post_url"] not in before or not existing.get("has_x") or True:
                goals_merged += 0  # نحسب تحت مرة واحدة
            continue
        match_id = match.get("game_id") if match else None
        home_ar = match.get("home_ar") if match else post.get("home_ar")
        away_ar = match.get("away_ar") if match else post.get("away_ar")
        team = post.get("team") or home_ar
        opponent = post.get("opponent") or away_ar
        # لو المطابقة عكست الاتجاه، خلي الفريقين زي الـfixture
        if match:
            if sim(team, away_ar) >= 0.85 and not (sim(team, home_ar) >= 0.85):
                pass
        base = f"{norm_ar(team)}|{norm_ar(opponent)}|{post.get('minute_label')}"
        clip_id = hashlib.sha1(base.encode("utf-8")).hexdigest()[:12]
        while any(c.get("id") == clip_id for c in clips):
            clip_id = hashlib.sha1((base + str(random.random())).encode()).hexdigest()[:12]
        media_url = post.get("video_url")
        thumb = post.get("thumb")
        thumb_local = post.get("thumb_local")
        clip = {
            "id": clip_id,
            "merge_base": base,
            "match_id": match_id if match_id is not None else f"x-{clip_id}",
            "match_in_fixtures": bool(match),
            "match_key": f"365-{match_id}" if match_id is not None else f"x-{clip_id}",
            "match_confidence": conf if match else 0.0,
            "confidence": conf if match else 0.0,
            "team": team,
            "opponent": opponent,
            "home_ar": home_ar,
            "away_ar": away_ar,
            "score_home": post.get("score_home"),
            "score_away": post.get("score_away"),
            "goal_no": post.get("goal_no"),
            "player_ar": post.get("player_ar"),
            "assist_ar": post.get("assist_ar"),
            "minute": post.get("minute"),
            "minute_label": post.get("minute_label"),
            "penalty": post.get("penalty", False),
            "own_goal": post.get("own_goal", False),
            "post_url": post["post_url"],
            "channel": post.get("account"),
            "channels": [],
            "x_accounts": [post.get("account")],
            "source_kind": "x",
            "source": "x",
            "sources": [post["post_url"]],
            "sources_count": 1,
            "alt_posts": [post["post_url"]],
            "published_at": post.get("published_at"),
            "date": date,
            "media_url": media_url,
            "media_local": None,
            "media_cdn": media_url,
            "media_size": None,
            "media_status": "x_video" if media_url else ("thumb_only" if (thumb_local or thumb) else "no_video"),
            "thumb": thumb,
            "thumb_local": thumb_local,
            "raw_text": post.get("raw_text"),
            "match_home_ar": match.get("home_ar") if match else None,
            "match_away_ar": match.get("away_ar") if match else None,
            "match_kickoff": match.get("kickoff") if match else None,
            "fingerprint": clip_id,
            "has_x": True,
        }
        clips.append(clip)
        goals_new += 1

    # عدد الأهداف اللي اتضاف ليها مصدر X (في وجودها أصلًا)
    merged_count = sum(
        1 for c in clips
        if c.get("has_x") and c.get("source_kind") != "x"
    )
    gc_items = clips
    gc_items.sort(key=lambda c: c.get("published_at") or "", reverse=True)
    gc.update({
        "updated_at": iso(now_cairo()),
        "count": len(gc_items),
        "items": gc_items,
        "x_count": sum(1 for c in gc_items if c.get("has_x")),
        "x_origin_count": sum(1 for c in gc_items if c.get("source_kind") == "x"),
    })
    gc.setdefault("note", "أهداف موحّدة (مفتاح: الفريقين + الدقيقة + اللاعب) — الأحدث الأول")
    save_json(DATA_DIR / "goal_clips.json", gc)

    # إعادة تجميع الأهداف على المباريات
    by_match: dict[str, list[dict]] = {}
    for clip in gc_items:
        by_match.setdefault(str(clip.get("match_key") or clip.get("match_id") or clip["id"]), []).append(clip)
    save_json(DATA_DIR / "goal_clips_by_match.json", {
        "updated_at": iso(now_cairo()),
        "matches_count": len(by_match),
        "clips_count": len(gc_items),
        "by_match": by_match,
    })

    # ------------------------------------------------------------------ summaries -> attach to match
    if not summaries:
        save_json(DATA_DIR / "x_summaries.json", {"updated_at": iso(now_cairo()), "count": 0, "items": []})
    if summaries:
        summary_by_match: dict = {}
        for s in summaries:
            if s.get("match_id") is not None and s.get("video_url") and s.get("match_id") not in summary_by_match:
                summary_by_match[s["match_id"]] = s
        if summary_by_match:
            changed_fx = False
            for m in (results_payload.get("matches") or []):
                if isinstance(m, dict) and m.get("game_id") in summary_by_match:
                    s = summary_by_match[m["game_id"]]
                    if not m.get("summary_url"):
                        m["summary_url"] = s.get("video_url") or s["url"]
                        m["summary_source"] = "x"
                        m["summary_post_url"] = s["url"]
                        changed_fx = True
            if changed_fx:
                save_json(DATA_DIR / "results_recent.json", results_payload)
            changed_fix = False
            for m in (fixtures_payload.get("results") or []):
                if isinstance(m, dict) and m.get("game_id") in summary_by_match:
                    s = summary_by_match[m["game_id"]]
                    if not m.get("summary_url"):
                        m["summary_url"] = s.get("video_url") or s["url"]
                        m["summary_source"] = "x"
                        m["summary_post_url"] = s["url"]
                        changed_fix = True
            if changed_fix:
                save_json(DATA_DIR / "fixtures.json", fixtures_payload)
        save_json(DATA_DIR / "x_summaries.json", {
            "updated_at": iso(now_cairo()), "count": len(summaries), "items": summaries[-300:],
        })

    # ------------------------------------------------------------------ news merge into news.json
    raw_news_x = raw_news_x[-600:]
    save_json(DATA_DIR / "news_x.json", {
        "updated_at": iso(now_cairo()), "count": len(raw_news_x),
        "note": "أخبار X الرياضية الخام (source_kind=x) — بتتدمج في news.json",
        "items": raw_news_x,
    })
    news_payload = load_json(DATA_DIR / "news.json", None)
    news_added = 0
    if isinstance(news_payload, dict) and isinstance(news_payload.get("items"), list):
        existing_items = news_payload["items"]
        urls = set()
        fps = set()
        for it in existing_items:
            if not isinstance(it, dict):
                continue
            for u in (it.get("url"), it.get("link")):
                if u:
                    urls.add(u)
            if it.get("fingerprint"):
                fps.add(it["fingerprint"])
        cutoff_news = now - dt.timedelta(hours=args.max_age_hours)
        for item in raw_news_x:
            stamp = parse_iso(item.get("published_at"))
            if stamp and stamp < cutoff_news:
                continue
            if item.get("url") in urls or item.get("fingerprint") in fps:
                continue
            entry = {
                "title": item["title"],
                "summary": item.get("summary") or item.get("body", "")[:300],
                "body": item.get("body"),
                "full_text": item.get("full_text") or item.get("body"),
                "image": item.get("image"),
                "source": item["source"],
                "source_kind": "x",
                "link": item["link"],
                "url": item["url"],
                "published_at": item["published_at"],
                "cat": item.get("cat") or "news",
                "fingerprint": item["fingerprint"],
                "lang": item.get("lang"),
            }
            if item.get("title_ar"):
                entry["title_ar"] = item["title_ar"]
            if item.get("summary_ar"):
                entry["summary_ar"] = item["summary_ar"]
            if item.get("body_ar"):
                entry["body_ar"] = item["body_ar"]
            existing_items.append(entry)
            urls.add(item.get("url"))
            if item.get("link"):
                urls.add(item["link"])
            fps.add(item["fingerprint"])
            news_added += 1
        existing_items.sort(key=lambda i: (i.get("published_at") or "") if isinstance(i, dict) else "", reverse=True)
        # حد أقصى معقول للحجم
        if len(existing_items) > 700:
            existing_items = existing_items[:700]
        news_payload["items"] = existing_items
        news_payload["count"] = len(existing_items)
        news_payload["updated_at"] = iso(now_cairo())
        save_json(DATA_DIR / "news.json", news_payload)

    # ------------------------------------------------------------------ raw goals_x + report
    raw_goal_posts = raw_goal_posts[-800:]
    save_json(DATA_DIR / "goals_x.json", {
        "updated_at": iso(now_cairo()), "count": len(raw_goal_posts),
        "note": "بوستات أهداف X الخام (source_kind=x) — الأحدث الأول",
        "items": raw_goal_posts,
    })

    report["accounts_after"] = len(accounts)
    report["summary"] = {
        "accounts_total": len(accounts),
        "accounts_ok": sum(1 for a in report["accounts"] if a.get("status") == "ok"),
        "accounts_login_wall": sum(1 for a in report["accounts"] if a.get("login_wall")),
        "accounts_empty_or_blocked": sum(1 for a in report["accounts"] if a.get("status") not in ("ok",)),
        "tweets": sum(a.get("tweets", 0) for a in report["accounts"]),
        "goals_posts_total": len(raw_goal_posts),
        "goals_new_clips": goals_new,
        "goals_merged_into_existing": merged_count,
        "goal_clips_total": len(gc_items),
        "goal_clips_linked": sum(1 for c in gc_items if c.get("match_in_fixtures")),
        "goal_clips_from_x": sum(1 for c in gc_items if c.get("source_kind") == "x"),
        "goal_clips_with_x_source": sum(1 for c in gc_items if c.get("has_x")),
        "news_new_raw": news_new_raw,
        "news_added_to_main": news_added,
        "news_x_total": len(raw_news_x),
        "summaries_new": summaries_new,
        "downloads": downloads,
    }
    report["duration_seconds"] = round(time.time() - started, 1)
    report["updated_at"] = iso(now_cairo())
    save_json(DATA_DIR / "x_report.json", report)
    print("X_REPORT " + json.dumps(report["summary"], ensure_ascii=False))
    return 0


# ------------------------------------------------------------------ self-test


def self_test() -> int:
    matches = [
        {"game_id": 100, "home_ar": "ليفربول", "away_ar": "أرسنال", "home": "Liverpool", "away": "Arsenal", "kickoff": "2026-12-17T20:00:00+02:00"},
        {"game_id": 101, "home_ar": "ريال مدريد", "away_ar": "برشلونة", "home": "Real Madrid", "away": "Barcelona", "kickoff": "2026-12-17T22:00:00+02:00"},
    ]
    known = KnownTeams(matches)
    fx = Fixtures(matches)
    samples = [
        ("هدف ليفربول ضد أرسنال | محمد صلاح الدقيقة 23 | ليفربول 1-0 أرسنال", "ليفربول", "أرسنال", 23, "محمد صلاح", 100),
        ("د34' | هدف أول لـ ريال مدريد ضد برشلونة. [1-0] ⚽️ فينيسيوس جونيور", "ريال مدريد", "برشلونة", 34, "فينيسيوس جونيور", 101),
        ("⚽ GOAL! Liverpool vs Arsenal 1-0 | Mohamed Salah 23'", "ليفربول", "أرسنال", 23, "Mohamed Salah", 100),
    ]
    for text, h, a, minute, player, expected in samples:
        parsed = parse_goal_post(text, known)
        assert parsed, f"failed to parse goal: {text}"
        assert parsed["minute"] == minute, (text, parsed["minute"])
        assert sim(parsed["home_ar"], h) >= 0.75 and sim(parsed["away_ar"], a) >= 0.75, (text, parsed)
        assert parsed["player_ar"], f"no player: {text}"
        fix, conf = fx.link(parsed["home_ar"], parsed["away_ar"], "2026-12-17", parsed["minute"], parsed["player_ar"])
        assert fix and fix["game_id"] == expected, (text, fix, conf)
    assert parse_goal_post("خبر عادي عن الانتقالات في الدوري", known) is None
    # اختبار استخراج من JSON
    payload = {"data": {"tweetResult": {"result": {
        "rest_id": "1234567890123456789",
        "core": {"user_results": {"result": {"legacy": {"screen_name": "KoraPlusEG"}}}},
        "legacy": {
            "full_text": "⚽️ هدف | ليفربول 1-0 أرسنال — محمد صلاح (23')",
            "created_at": "Thu Dec 17 14:00:00 +0000 2026",
            "extended_entities": {"media": [{"type": "video", "media_url_https": "https://pbs.twimg.com/thumb.jpg",
                                              "video_info": {"variants": [{"content_type": "video/mp4", "url": "https://video.twimg.com/a.mp4", "bitrate": 800000}]}}]},
        },
    }}}}
    out: dict[str, dict] = {}
    extract_tweets_from_json(payload, "KoraPlusEG", "test", out)
    assert len(out) == 1
    tw = next(iter(out.values()))
    assert tw["video_url"] == "https://video.twimg.com/a.mp4"
    assert tw["date"] == "2026-12-17"
    print("self-test ok")
    return 0


if __name__ == "__main__":
    sys.exit(main())
