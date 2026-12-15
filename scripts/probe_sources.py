#!/usr/bin/env python3
"""probe_sources.py — يجرّب كل مصدر أخبار/قنوات بـGET عادي ويككتب docs/data/sources.json.

كل مصدر بياخد طلب واحد بـUser-Agent عادي ومهلة 15 ثانية، والنتيجة بتتصنّف:

  ok      : الصفحة رجعت محتوى فيه عناصر نصية اتقريت فعلاً
  empty   : الصفحة رجعت (200) بس مفيش أي عنصر نصي / القناة مش موجودة
  blocked : الموقع رفض الطلب (401/403/429/451) أو الصفحة محتاجة JavaScript أو تسجيل
  error   : مهلة، فشل شبكة، أو 5xx

قاعدة صارمة: ممنوع يتكتب في الملف أي حاجة مش راجعة في الرد نفسه. items_sample بتتاخد
من نص الصفحة بعد شيل وسوم HTML (أول 3 عناصر نصية بس لكل مصدر).

المخرجات: docs/data/sources.json
"""

from __future__ import annotations

import concurrent.futures as futures
import datetime as dt
import html as html_lib
import json
import pathlib
import re
import sys
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA_DIR = ROOT / "docs" / "data"
OUT_PATH = DATA_DIR / "sources.json"

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
)
TIMEOUT = 15
SAMPLE_ITEMS = 3
SAMPLE_CHARS = 240
WORKERS = 8

# ------------------------------------------------------------------ المصادر

TELEGRAM_CHANNELS = [
    "onsidear2", "magicoo3", "matches_today2317260", "infosat44", "AlwanSports",
    "sport_news_6", "Offsideahdaff", "Europaking_md26", "YSMSPRZ72", "Koortk_Goals",
    "FASTERGOALEGYY", "OffsideOffside1", "MEDIAYSMSPORTS1", "d_s29",
    "RealMadrIdArabic18", "RealMadridWorldHD", "GOOL53", "Satellite2024",
    "Milan_Arabic", "Akhbar_Alkora", "Madrid50k", "ReallMadridNews", "alnaassrr",
    "RealMadridNewsHD", "Arsenal_Arabic_Channel", "Ahly_News72", "PSG_Arabic_3",
    "mercato077", "ZTT9I", "ml3bcom1", "MTVLauncher",
]

SITES = [
    "https://liveonsat.com/quickindex.html",
    "https://live-feed.net/tv-guide",
    "https://mobile.btolat.com/match-score",
    "https://www.7arif.com",
    "https://alithamer900.github.io/-/shahid1.html",
]

X_HANDLES = [
    "mi2040mim", "mj_aldamkhi", "TOSPORTHD", "kuwaity__10", "euroAS2020",
    "Fotball_Today", "ASK_JEDDAH2018", "7ASRI_SPORTS", "MOCODE11", "eisa_news",
    "Saad_iQ7", "Siiros2", "SfrSport_", "Khzammm", "Goal_X2", "ml3b_football",
]

# ------------------------------------------------------------------ مساعدات

SCRIPT_RE = re.compile(r"<script.*?</script>", re.S | re.I)
STYLE_RE = re.compile(r"<style.*?</style>", re.S | re.I)
NOSCRIPT_RE = re.compile(r"<noscript.*?</noscript>", re.S | re.I)
COMMENT_RE = re.compile(r"<!--.*?-->", re.S)
TAG_RE = re.compile(r"<[^>]+>")
SPACE_RE = re.compile(r"[ \t\r\f\v]+")
BLANK_RE = re.compile(r"\n{2,}")

TG_TITLE_RE = re.compile(r'<meta[^>]+property="og:title"[^>]+content="([^"]*)"', re.I)
TG_DESC_RE = re.compile(r'<meta[^>]+property="og:description"[^>]+content="([^"]*)"', re.I)
TG_MESSAGE_RE = re.compile(
    r'<div class="tgme_widget_message[ "][^>]*?data-post="([^"]+)"(.*?)(?=<div class="tgme_widget_message[ "]|</section>|\Z)',
    re.S,
)
TG_TEXT_RE = re.compile(r'<div class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>', re.S | re.I)
LDJSON_RE = re.compile(r'<script[^>]+type="application/ld\+json"[^>]*>(.*?)</script>', re.S | re.I)
NEXT_DATA_RE = re.compile(r'<script[^>]+id="__NEXT_DATA__"[^>]*>(.*?)</script>', re.S | re.I)
X_SHELL_RE = re.compile(r"JavaScript is not available|Something went wrong|Enable JavaScript", re.I)


def fetch(url: str) -> tuple[int, str, str]:
    """GET بسيط: (كود الحالة، النص، المسار النهائي بعد التحويلات)."""
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "ar,en-US;q=0.8,en;q=0.7",
        },
    )
    with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
        raw = response.read()
        charset = response.headers.get_content_charset() or "utf-8"
        try:
            text = raw.decode(charset, "replace")
        except LookupError:
            text = raw.decode("utf-8", "replace")
        return response.status, text, response.geturl()


def plain_text(page: str) -> str:
    text = SCRIPT_RE.sub(" ", page)
    text = STYLE_RE.sub(" ", text)
    text = NOSCRIPT_RE.sub(" ", text)
    text = COMMENT_RE.sub(" ", text)
    text = TAG_RE.sub(" ", text)
    text = html_lib.unescape(text)
    text = SPACE_RE.sub(" ", text)
    text = "\n".join(line.strip() for line in text.splitlines())
    return BLANK_RE.sub("\n", text).strip()


def clean_item(value: str) -> str:
    text = re.sub(r"\s+", " ", value or "").strip()
    return text[:SAMPLE_CHARS].strip()


def sample_items(lines: list[str]) -> list[str]:
    seen: list[str] = []
    for line in lines:
        text = clean_item(line)
        if len(text) < 3:
            continue
        if text in seen:
            continue
        seen.append(text)
        if len(seen) >= SAMPLE_ITEMS:
            break
    return seen


def looks_js_shell(page: str, text: str) -> bool:
    lowered = page.lower()
    if len(text) < 400 and ("enable javascript" in lowered or "javascript is not available" in lowered):
        return True
    if len(text) < 200 and page.count("<script") >= 3:
        return True
    return False


# ------------------------------------------------------------- تيليجرام

def probe_telegram(handle: str) -> dict:
    url = f"https://t.me/s/{handle}"
    entry = {
        "kind": "telegram",
        "handle": handle,
        "url": url,
        "status": "error",
        "http_status": None,
        "items_sample": [],
        "title": None,
        "post_count": 0,
        "note": None,
    }
    try:
        status, page, final_url = fetch(url)
    except urllib.error.HTTPError as error:
        entry["http_status"] = error.code
        entry["status"] = "blocked" if error.code in (401, 403, 429, 451) else "empty"
        entry["note"] = f"http_{error.code}"
        return entry
    except Exception as error:  # noqa: BLE001 — مهلة/شبكة
        entry["note"] = f"{type(error).__name__}: {error}"[:160]
        entry["status"] = "error"
        return entry

    entry["http_status"] = status
    entry["note"] = None
    title = TG_TITLE_RE.search(page)
    if title:
        entry["title"] = html_lib.unescape(title.group(1)).strip()[:120]

    posts: list[str] = []
    for post_id, body in TG_MESSAGE_RE.findall(page):
        text_match = TG_TEXT_RE.search(body)
        text = plain_text(text_match.group(1)) if text_match else ""
        text = re.sub(r"\s+", " ", text).strip()
        if text:
            posts.append(text)
    entry["post_count"] = len(posts)
    entry["items_sample"] = sample_items(posts)

    if posts:
        entry["status"] = "ok"
    elif status == 200 and "tgme_page_title" in page:
        entry["status"] = "empty"
        entry["note"] = "channel_exists_no_public_posts"
    elif status == 200:
        entry["status"] = "empty"
        entry["note"] = "no_posts_found"
    elif status in (429, 403):
        entry["status"] = "blocked"
    if status >= 500:
        entry["status"] = "error"
    entry["final_url"] = final_url
    return entry


# ------------------------------------------------------------- المواقع

SITE_ITEM_SKIP = re.compile(
    r"^(home|menu|search|login|register|follow|share|advertisement|cookies?|privacy|"
    r"terms|contact|about|next|previous|more|read more|subscribe|download app)$",
    re.I,
)


def site_items(page: str) -> list[str]:
    """أول عناصر نصية معتبرة: سطور/خلايا الجدول اللي فيها وقت أو أسماء فرق."""
    text = plain_text(page)
    lines = [line for line in text.splitlines() if not SITE_ITEM_SKIP.match(line.strip())]
    rich = [line for line in lines if re.search(r"\d", line) or re.search(r"[\u0600-\u06FF]", line)]
    return sample_items(rich or lines)


def probe_site(url: str) -> dict:
    handle = re.sub(r"^https?://", "", url).split("/")[0]
    entry = {
        "kind": "site",
        "handle": handle,
        "url": url,
        "status": "error",
        "http_status": None,
        "items_sample": [],
        "title": None,
        "note": None,
    }
    try:
        status, page, final_url = fetch(url)
    except urllib.error.HTTPError as error:
        entry["http_status"] = error.code
        entry["status"] = "blocked" if error.code in (401, 403, 429, 451) else "error"
        entry["note"] = f"http_{error.code}"
        return entry
    except Exception as error:  # noqa: BLE001
        entry["note"] = f"{type(error).__name__}: {error}"[:160]
        return entry

    entry["http_status"] = status
    entry["final_url"] = final_url
    title = re.search(r"<title[^>]*>(.*?)</title>", page, re.S | re.I)
    if title:
        entry["title"] = html_lib.unescape(re.sub(r"\s+", " ", title.group(1))).strip()[:120]

    items = site_items(page)
    entry["items_sample"] = items

    if status >= 500:
        entry["status"] = "error"
        entry["note"] = f"http_{status}"
    elif looks_js_shell(page, plain_text(page)):
        entry["status"] = "blocked"
        entry["note"] = "needs_javascript"
    elif items:
        entry["status"] = "ok"
    elif status >= 400:
        entry["status"] = "blocked" if status in (401, 403, 429, 451) else "error"
        entry["note"] = f"http_{status}"
    else:
        entry["status"] = "empty"
        entry["note"] = "no_readable_items"
    return entry


# ------------------------------------------------------------- X (تويتر)

def probe_x(handle: str) -> dict:
    """x.com بيرجّع غلاف JavaScript؛ فبعد ما نفشل بنجرّب مسار الـsyndication اللي بيرجّع JSON."""
    url = f"https://x.com/{handle}"
    entry = {
        "kind": "x",
        "handle": handle,
        "url": url,
        "status": "error",
        "http_status": None,
        "items_sample": [],
        "note": None,
    }
    try:
        status, page, final_url = fetch(url)
        entry["http_status"] = status
        entry["final_url"] = final_url
        text = plain_text(page)
        if status == 200 and not looks_js_shell(page, text) and len(text) > 500:
            entry["status"] = "ok"
            entry["items_sample"] = sample_items(text.splitlines())
            return entry
        entry["note"] = "js_shell"
    except urllib.error.HTTPError as error:
        entry["http_status"] = error.code
        entry["note"] = f"http_{error.code}"
        if error.code not in (401, 403, 404, 429):
            return entry
    except Exception as error:  # noqa: BLE001
        entry["note"] = f"{type(error).__name__}: {error}"[:160]

    syndication = (
        "https://cdn.syndication.twimg.com/timeline/profile"
        f"?screen_name={handle}&suppress_response_codes=true&lang=ar&with_replies=false"
    )
    try:
        status, page, final_url = fetch(syndication)
    except urllib.error.HTTPError as error:
        entry["syndication_http_status"] = error.code
        entry["status"] = "blocked"
        entry["note"] = (entry["note"] or "js_shell") + f"; syndication_http_{error.code}"
        return entry
    except Exception as error:  # noqa: BLE001
        entry["status"] = "error"
        entry["note"] = (entry["note"] or "") + f"; syndication: {type(error).__name__}"[:120]
        return entry

    entry["syndication_http_status"] = status
    entry["syndication_url"] = syndication
    texts: list[str] = []
    try:
        payload = json.loads(page)
    except ValueError:
        payload = None
    if isinstance(payload, dict):
        for item in payload.get("tweets", []) or []:
            tweet = item.get("tweet") if isinstance(item, dict) else None
            if not isinstance(tweet, dict):
                continue
            body = tweet.get("full_text") or tweet.get("text") or ""
            if body:
                texts.append(re.sub(r"\s+", " ", body).strip())
    if texts:
        entry["status"] = "ok"
        entry["url"] = syndication
        entry["items_sample"] = sample_items(texts)
        entry["note"] = "via_syndication"
        return entry
    entry["status"] = "blocked"
    entry["note"] = (entry["note"] or "") + "; no_tweets_in_syndication"
    return entry


# ------------------------------------------------------------------ main

def main() -> int:
    now = dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))
    jobs = (
        [("telegram", handle, probe_telegram) for handle in TELEGRAM_CHANNELS]
        + [("site", url, probe_site) for url in SITES]
        + [("x", handle, probe_x) for handle in X_HANDLES]
    )
    print(f"فحص {len(jobs)} مصدر…")

    results: list[dict] = [{} for _ in jobs]
    with futures.ThreadPoolExecutor(max_workers=WORKERS) as pool:
        pending = {pool.submit(func, target): index for index, (_, target, func) in enumerate(jobs)}
        for future in futures.as_completed(pending):
            index = pending[future]
            kind, target, _ = jobs[index]
            try:
                results[index] = future.result()
            except Exception as error:  # noqa: BLE001
                results[index] = {
                    "kind": kind,
                    "handle": target,
                    "url": target,
                    "status": "error",
                    "http_status": None,
                    "items_sample": [],
                    "note": f"{type(error).__name__}: {error}"[:160],
                }

    for entry in results:
        entry["probed_at"] = now.isoformat()

    counts = {"ok": 0, "blocked": 0, "empty": 0, "error": 0}
    for entry in results:
        counts[entry["status"]] = counts.get(entry["status"], 0) + 1

    payload = {
        "probed_at": now.isoformat(),
        "total": len(results),
        "summary": counts,
        "sources": results,
    }
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"كتب {OUT_PATH}")
    print(f"إجمالي {len(results)} | شغال {counts['ok']} | مقفول {counts['blocked']} | فاضي {counts['empty']} | خطأ {counts['error']}")
    for entry in results:
        note = f" ({entry['note']})" if entry.get("note") else ""
        print(f"  {entry['status']:7} {entry['kind']:8} {entry['handle'][:34]:34} {entry.get('http_status')}{note}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
