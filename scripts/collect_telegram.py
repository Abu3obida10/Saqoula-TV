#!/usr/bin/env python3
"""collect_telegram.py — سحب قنوات تيليجرام وربطها ببيانات سقولة.

ليه: صاحب المشروع عايز الهدف يظهر في مشغل جوه التطبيق أول ما ينزل على القناة،
والأهداف بتتنشر في كذا قناة بإعادة صياغة — فالملف لازم يوحّدهم في سجل واحد.

الطريق: https://t.me/s/<handle> — النسخة العامة (مفيش توكن، مفيش API). منها:
  - النص، التاريخ، رقم البوست (data-post) => رابط البوست + مفتاح منع التكرار
  - الفيديو (mp4 على cdn4.telesco.pe) لو ظاهر، وإلا نجرّب صفحة الـ embed
  - الصورة / صورة الغلاف (thumb)

فهرس القنوات: docs/data/telegram_sources.json — بيتقري كل رن، وبيتكتب أول مرة من
القائمة اللي تحت. أي قناة صاحب المشروع يبعتها بتتضاف هناك وتشتغل تلقائيًا.

الملفات اللي بيكتبها:
  docs/data/telegram_sources.json  — فهرس القنوات (ومجموعة خاصة مسجّلة private_skipped)
  docs/data/goal_clips.json        — الأهداف للمشغل (آخر 48 ساعة، موحّدة، بحد 2 ميجا)
  docs/data/goals_telegram.json    — بوستات الأهداف الخام لكل قناة
  docs/data/news_telegram.json     — الأخبار (المصدر الدائم) + دمج في news.json
  docs/data/lineups_telegram.json  — التشكيلات
  docs/data/channels_telegram.json — قنوات/ترددات اتشافت في البوستات
  docs/data/telegram_matches.json  — مباريات اكتشفناها من البوستات (مش في fixtures)
  docs/data/telegram_report.json   — التقرير بالأرقام

أوامر:
  python scripts/collect_telegram.py                 # كل القنوات + الأهداف + الأخبار + الصور
  python scripts/collect_telegram.py --goals-only    # الأهداف بس من كل القنوات (الطريق السريع)
  python scripts/collect_telegram.py --no-images     # من غير تنزيل صور الأخبار
  python scripts/collect_telegram.py --self-test     # فحص الـ parser على HTML تجريبي

قواعد صاحب المشروع اللي متطبقة هنا:
  - كل القنوات (مش قناة واحدة) + قنوات الفرق
  - توحيد الـ cross-channel: (الفريقين مطبّعين + الدقيقة + بصمة اللاعب)
    ونحتفظ بأفضل نسخة (اللي فيها فيديو + صانع هدف)
  - كل سجل: home_ar / away_ar / score_home / score_away / goal_no
  - الفيديو: 8 ميجا محلي كأقصى، أكبر من كده = رابط CDN بس
  - الصورة: 2 ميجا للأهداف، 6 ميجا للأخبار، 30 صورة أقصى لكل قناة
"""

from __future__ import annotations

import argparse
import concurrent.futures as futures
import datetime as dt
import hashlib
import html as html_lib
import json
import pathlib
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request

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
NEWS_DIR = ASSETS_DIR / "telegram"
SOURCES_PATH = DATA_DIR / "telegram_sources.json"

CAIRO = dt.timezone(dt.timedelta(hours=2))
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
)
TIMEOUT = 20

# حدود المساحة
MAX_VIDEO_BYTES = 8 * 1024 * 1024
MAX_GOAL_IMAGE_BYTES = 2 * 1024 * 1024
MAX_NEWS_IMAGE_BYTES = 6 * 1024 * 1024
MAX_NEWS_IMAGES_PER_CHANNEL = 30
GOAL_WINDOW_HOURS = 48
MAX_CLIPS_JSON_BYTES = 2_000_000
MAX_MEDIA_CLIPS = 120
MAX_NEWS_ITEMS = 400
MAX_DOWNLOADS_PER_RUN = 90
MAX_EMBED_LOOKUPS = 90
MAX_OCR_PER_RUN = 40
MIN_OCR_CHARS = 40
OCR_TIMEOUT = 30

# ------------------------------------------------------------------ القنوات

# seed: القائمة اللي بتتكتب في telegram_sources.json أول مرة (بعد كده الملف هو المرجع)
SEED_CHANNELS: list[dict] = [
    {"handle": "Koortk_Goals", "kind": "goals"},
    {"handle": "Offsideahdaff", "kind": "goals"},
    {"handle": "OffsideOffside1", "kind": "goals"},
    {"handle": "GOOL53", "kind": "goals"},
    {"handle": "FASTERGOALEGYY", "kind": "goals"},
    {"handle": "fastergoal30", "kind": "goals"},
    {"handle": "onsidear2", "kind": "goals"},
    {"handle": "magicoo3", "kind": "goals"},
    {"handle": "d_s29", "kind": "goals"},
    {"handle": "ZTT9I", "kind": "goals"},
    {"handle": "ml3bcom1", "kind": "goals"},
    {"handle": "MEDIAYSMSPORTS1", "kind": "goals"},
    {"handle": "matches_today2317260", "kind": "channels"},
    {"handle": "infosat44", "kind": "channels"},
    {"handle": "AlwanSports", "kind": "channels"},
    {"handle": "GoogleSatellite2024", "kind": "channels"},
    {"handle": "Satellite2024", "kind": "channels"},
    {"handle": "MTVLauncher", "kind": "channels"},
    {"handle": "sport_news_6", "kind": "news"},
    {"handle": "YSMSPRZ72", "kind": "news"},
    {"handle": "Europaking_md26", "kind": "news"},
    {"handle": "mercato077", "kind": "news"},
    {"handle": "Akhbar_Alkora", "kind": "news"},
    {"handle": "alnaassrr", "kind": "news"},
    {"handle": "RealMadrIdArabic18", "kind": "news"},
    {"handle": "RealMadridWorldHD", "kind": "news"},
    {"handle": "RealMadridNewsHD", "kind": "news"},
    {"handle": "ReallMadridNews", "kind": "news"},
    {"handle": "Madrid50k", "kind": "news"},
    {"handle": "Milan_Arabic", "kind": "news"},
    {"handle": "Arsenal_Arabic_Channel", "kind": "news"},
    {"handle": "Ahly_News72", "kind": "news"},
    {"handle": "PSG_Arabic_3", "kind": "news"},
    {"handle": "worldsport2", "kind": "goals"},
    {"handle": "vid0goal", "kind": "goals"},
    {"handle": "YSMSPRZ", "kind": "goals"},
    {"handle": "soccer_gooal", "kind": "goals"},
    {"handle": "efoot_vids", "kind": "goals"},
    {"handle": "fajersport", "kind": "goals"},
    {"handle": "mo_gool", "kind": "goals"},
    {"handle": "mulakhasatkora", "kind": "goals"},
    {"handle": "alfatihie", "kind": "goals"},
    {"handle": "koora4news", "kind": "goals"},
    {"handle": "eplzgoals", "kind": "goals"},
    {"handle": "TheGoalsZone", "kind": "goals"},
    {"handle": "thepremiersleague", "kind": "goals"},
    {"handle": "worldcupsgoalz", "kind": "goals"},
]

# روابط مجموعات خاصة (invite) — مش بتتقرا من الويب العام، بنسجّلها وخلاص
PRIVATE_LINKS: list[dict] = [
    {
        "url": "https://t.me/+HNR1NBB2Jjs5MzMy",
        "kind": "group",
        "status": "private_skipped",
        "note": "لينك دعوة لمجموعة خاصة — محتاج حساب منضم، مش بتتقرا من t.me/s",
    }
]

# ------------------------------------------------------------------- الـ regex

TG_MESSAGE_RE = re.compile(
    r'<div class="tgme_widget_message[ "][^>]*?data-post="([^"]+)"(.*?)'
    r'(?=<div class="tgme_widget_message[ "]|</section>|\Z)',
    re.S,
)
TG_TEXT_RE = re.compile(r'<div class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>', re.S | re.I)
TIME_RE = re.compile(r'<time[^>]+datetime="([^"]+)"')
VIDEO_RE = re.compile(r'<video[^>]+?src="([^"]+\.mp4[^"]*)"', re.I)
VIDEO_SRC_RE = re.compile(r'src="(https://[^"]+\.mp4[^"]*)"', re.I)
PHOTO_RE = re.compile(
    r"tgme_widget_message_photo_wrap[^>]*style=\"[^\"]*background-image:url\('([^']+)'\)",
    re.S,
)
THUMB_RE = re.compile(
    r"tgme_widget_message_video_thumb[^>]*style=\"[^\"]*background-image:url\('([^']+)'\)",
    re.S,
)
VIEWS_RE = re.compile(r'<span class="tgme_widget_message_views">([^<]+)</span>')
ROUND_VIDEO_RE = re.compile(r"tgme_widget_message_roundvideo", re.I)

SCRIPT_RE = re.compile(r"<script.*?</script>", re.S | re.I)
STYLE_RE = re.compile(r"<style.*?</style>", re.S | re.I)
BR_RE = re.compile(r"<br\s*/?>", re.I)
TAG_RE = re.compile(r"<[^>]+>")
SPACE_RE = re.compile(r"[ \t\r\f\v]+")

DIACRITICS_RE = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed]")
NON_WORD_RE = re.compile(r"[^\w\u0600-\u06ff ]+", re.U)

# الهدف
MINUTE_RE = re.compile(r"د\s*(\d{1,3})\s*(?:\+\s*(\d{1,2}))?\s*['’′]")
ORDINAL_RE = re.compile(r"هدف\s+([\u0621-\u064A\u064B-\u0652]+)")
# «لـ الأهلي ضد الاتفاق» — لازم اللام تبقى أول كلمة (مش لام جوه «أول»)
TEAMS_RE = re.compile(
    r"(?<![\u0621-\u064A\u064B-\u0652])ل\s*ـ?\s*(?P<one>[^.\n\[]{2,40}?)\s+ضد\s"
    r"(?P<two>[^.\n\[]{2,40}?)\s*(?=[.\[(\n]|$)"
)
SCORE_RE = re.compile(r"\[\s*(\d{1,2})\s*[-–—:]\s*(\d{1,2})\s*\]")
# «هدف أول ريال مدريد في مرمى أرسنال» — صياغة قنوات تانية (الرياضة عالمنا الأول)
TEAMS_IN_MARMA_RE = re.compile(
    r"هدف\s+(?:[\u0621-\u064A\u064B-\u0652]+\s+)?(?P<one>[^.\n\[\(]{2,40}?)\s+في\s+مرمى\s+"
    r"(?P<two>[^.\n\[\(]{2,40}?)\s*(?=[.\[(\n]|$)"
)
PLAYER_RE = re.compile(r"⚽\ufe0f?\s*([^.\n\[\(]+)")
ASSIST_RE = re.compile(r"(?:🎯|🅰)\ufe0f?\s*([^.\n\[\(]+)")
PENALTY_RE = re.compile(r"\[P\]|\(ج\)|ركلة\s*جزاء|من\s*ركلة\s*جزاء", re.I)
OWN_GOAL_RE = re.compile(r"هدف\s*عكسي|في\s*مرماه|خطأ\s*في\s*مرماه")
RESULT_HINT_RE = re.compile(r"نهاية\s*المباراة|انتهت\s*المباراة|النتيجة\s*النهائية")
RESULT_LINE_RE = re.compile(r"([^:\n\d]{2,32}?)\s*(\d{1,2})\s*[:：]\s*(\d{1,2})\s*([^:\n\d]{2,32})")

# التصنيفات
LINEUP_HINTS = ("تشكيل", "التشكيلة", "التشكيله", "تشكيلة", "الاساسي", "خطة")
TRANSFER_HINTS = ("انتقال", "تعاقد", "صفقة", "ينتقل", "رسميا", "هير و جو", "here we go", "اعارة")
CHANNEL_HINTS = (
    "تردد", "القناة الناقلة", "القنوات الناقلة", "نايل سات", "نيل سات", "عرب سات", "استرا",
    "قمر", "بث مباشر", "معلق", "المعلق", "bein", "ssc", "on sport", "دبي الرياضية",
    "الرياضية السعودية", "شاهد", "stc",
)
ORDINALS = {
    "اول": 1, "ثان": 2, "ثاني": 2, "ثالث": 3, "رابع": 4, "خامس": 5,
    "سادس": 6, "سابع": 7, "ثامن": 8, "تاسع": 9, "عاشر": 10,
}
COMPETITIONS = (
    ("دوري روشن", "دوري روشن السعودي"),
    ("الدوري السعودي", "دوري روشن السعودي"),
    ("كأس الملك", "كأس خادم الحرمين الشريفين"),
    ("كأس السوبر السعودي", "كأس السوبر السعودي"),
    ("كأس إسبانيا", "كأس ملك إسبانيا"),
    ("كوبا ديل ري", "كأس ملك إسبانيا"),
    ("الدوري الإسباني", "الدوري الإسباني"),
    ("الليجا", "الدوري الإسباني"),
    ("دوري أبطال أوروبا", "دوري أبطال أوروبا"),
    ("دوري أبطال آسيا", "دوري أبطال آسيا"),
    ("الدوري الإنجليزي", "الدوري الإنجليزي"),
    ("البريميرليج", "الدوري الإنجليزي"),
    ("الدوري المصري", "الدوري المصري"),
    ("كأس مصر", "كأس مصر"),
    ("الدوري الإيطالي", "الدوري الإيطالي"),
    ("الدوري الألماني", "الدوري الألماني"),
    ("الدوري الفرنسي", "الدوري الفرنسي"),
)

# ------------------------------------------------------------------ أدوات نصية


def norm_ar(value: str | None) -> str:
    """تطبيع عربي: نشيل التشكيل ونوحّد الألف/الياء/التاء المربوطة."""
    text = DIACRITICS_RE.sub("", value or "")
    text = text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    text = text.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    text = NON_WORD_RE.sub(" ", text)
    return re.sub(r"\s+", " ", text).strip().lower()


def has_arabic(value: str | None) -> bool:
    return bool(re.search("[\u0600-\u06ff]", value or ""))


def html_to_lines(fragment: str) -> str:
    """HTML البوست => نص بسطور (بنحوّل <br> لسطر عشان نفصل اللاعب عن صانع الهدف)."""
    text = SCRIPT_RE.sub(" ", fragment or "")
    text = STYLE_RE.sub(" ", text)
    text = BR_RE.sub("\n", text)
    text = TAG_RE.sub(" ", text)
    text = html_lib.unescape(text)
    text = SPACE_RE.sub(" ", text)
    lines = [line.strip(" \u200f\u200e") for line in text.split("\n")]
    return "\n".join(line for line in lines if line).strip()


def clean_excerpt(text: str, limit: int = 240) -> str:
    return re.sub(r"\s+", " ", text or "").strip()[:limit]


def player_signature(name: str | None) -> str:
    """بصمة تقريبية لاسم اللاعب: أول كلمة + آخر كلمة مطبّعة (تتحمل إعادة الصياغة)."""
    flat = norm_ar(name)
    tokens = [token for token in flat.split() if len(token) > 1]
    if not tokens:
        return ""
    if len(tokens) == 1:
        return tokens[0][:6]
    return f"{tokens[0][:6]} {tokens[-1][:6]}"


# ------------------------------------------------------------------- الـ HTTP


def fetch(url: str, timeout: int = TIMEOUT) -> tuple[int, str]:
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "ar,en-US;q=0.8,en;q=0.7",
        },
    )
    with urllib.request.urlopen(request, timeout=timeout) as response:
        raw = response.read()
        charset = response.headers.get_content_charset() or "utf-8"
        try:
            return response.status, raw.decode(charset, "replace")
        except LookupError:
            return response.status, raw.decode("utf-8", "replace")


def download(url: str, dest: pathlib.Path, max_bytes: int) -> tuple[bool, int, str | None]:
    """تنزيل ملف بحد أقصى للحجم. بيرجع (نجح؟, الحجم, سبب الفشل)."""
    request = urllib.request.Request(url, headers={"User-Agent": UA, "Referer": "https://t.me/"})
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            declared = int(response.headers.get("Content-Length") or 0)
            if declared and declared > max_bytes:
                return False, declared, "too_big"
            dest.parent.mkdir(parents=True, exist_ok=True)
            written = 0
            with dest.open("wb") as handle:
                while True:
                    chunk = response.read(262144)
                    if not chunk:
                        break
                    written += len(chunk)
                    if written > max_bytes:
                        handle.close()
                        dest.unlink(missing_ok=True)
                        return False, declared or written, "too_big"
                    handle.write(chunk)
    except (urllib.error.URLError, OSError, ValueError) as error:
        dest.unlink(missing_ok=True)
        return False, 0, f"{type(error).__name__}"
    if written < 2048:
        dest.unlink(missing_ok=True)
        return False, written, "empty"
    return True, written, None


# ------------------------------------------------------------------ قراءة/كتابة


def load_json(path: pathlib.Path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def save_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {path.relative_to(ROOT)} ({path.stat().st_size // 1024} كيلو)")


def iso(value: dt.datetime) -> str:
    return value.astimezone(CAIRO).isoformat(timespec="seconds")


def parse_iso(value) -> dt.datetime | None:
    if not isinstance(value, str) or not value:
        return None
    try:
        stamp = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None
    if stamp.tzinfo is None:
        stamp = stamp.replace(tzinfo=CAIRO)
    return stamp.astimezone(CAIRO)


# ------------------------------------------------------------------ فهرس القنوات


def load_sources(now: dt.datetime) -> tuple[list[dict], list[dict]]:
    """فهرس القنوات: الملف لو موجود، وإلا القائمة اللي تحت. القنوات الجديدة بتتضاف.

    بيرجع (قنوات شغالة, روابط خاصة مسجّلة).
    """
    payload = load_json(SOURCES_PATH, None)
    channels: list[dict] = []
    private: list[dict] = []
    if isinstance(payload, dict):
        for item in payload.get("channels") or []:
            if isinstance(item, dict) and item.get("handle") and item.get("kind") != "private":
                channels.append(item)
        for item in payload.get("private") or []:
            if isinstance(item, dict) and item.get("url"):
                private.append(item)

    known = {item["handle"].lower() for item in channels}
    for seed in SEED_CHANNELS:
        if seed["handle"].lower() not in known:
            channels.append({**seed, "seed": True, "added_at": iso(now)})
            known.add(seed["handle"].lower())
    private_urls = {item["url"] for item in private}
    for link in PRIVATE_LINKS:
        if link["url"] not in private_urls:
            private.append({**link, "added_at": iso(now)})

    save_json(
        SOURCES_PATH,
        {
            "updated_at": iso(now),
            "note": "قنوات تيليجرام اللي collector بيلف عليها كل رن. زوّد handle + kind "
                    "(goals/news/channels) وهو يشتغل تلقائي. الروابط الخاصة بتتسجل هنا كـprivate_skipped.",
            "channels_count": len(channels),
            "channels": channels,
            "private": private,
        },
    )
    return channels, private


# ------------------------------------------------------------------ التصنيف


def classify(text: str) -> str:
    low = (text or "").lower()
    flat = norm_ar(text)
    if MINUTE_RE.search(text) and ("هدف" in text or "goal" in low):
        return "goal"
    if RESULT_HINT_RE.search(text):
        return "result"
    if "هدف" in text and SCORE_RE.search(text):
        return "goal"
    if any(norm_ar(hint) in flat for hint in LINEUP_HINTS):
        return "lineup"
    if any(hint in low for hint in TRANSFER_HINTS) or any(
        norm_ar(hint) in flat for hint in TRANSFER_HINTS
    ):
        return "transfer"
    if any(hint in low for hint in CHANNEL_HINTS) or any(
        norm_ar(hint) in flat for hint in CHANNEL_HINTS
    ):
        return "channel"
    if len(flat) >= 25:
        return "news"
    return "other"


def parse_goal(text: str) -> dict | None:
    """«د19' | هدف أول لـ الأهلي ضد الاتفاق. [1-0] · ⚽ ماتيوس · 🎯 زكريا» => حقول."""
    if not text:
        return None
    minute = MINUTE_RE.search(text)
    teams = TEAMS_RE.search(text)
    in_marma = None if teams else TEAMS_IN_MARMA_RE.search(text)
    score = SCORE_RE.search(text)
    if not (minute and (teams or in_marma)):
        return None
    picked = teams or in_marma
    ordinal = ORDINAL_RE.search(text)
    goal_no = None
    if ordinal:
        goal_no = ORDINALS.get(norm_ar(ordinal.group(1)))
    player = PLAYER_RE.search(text)
    assist = ASSIST_RE.search(text)
    home = re.sub(r"^ل\s*ـ?\s*", "", picked.group("one").strip(" .،:|-"))
    away = re.sub(r"^ل\s*ـ?\s*", "", picked.group("two").strip(" .،:|-"))
    if not home or not away:
        return None
    extra = (minute.group(2) or "").strip()
    return {
        "minute": int(minute.group(1)),
        "minute_extra": int(extra) if extra.isdigit() else None,
        "minute_label": f"{minute.group(1)}+{extra}" if extra else minute.group(1),
        "scoring_team": home,
        "opponent": away,
        "goal_no": goal_no,
        "score_home": int(score.group(1)) if score else None,
        "score_away": int(score.group(2)) if score else None,
        "player_ar": player.group(1).strip(" .،:|-") if player else None,
        "assist_ar": assist.group(1).strip(" .،:|-") if assist else None,
        "penalty": bool(PENALTY_RE.search(text)),
        "own_goal": bool(OWN_GOAL_RE.search(text)),
    }


def parse_result(text: str) -> dict | None:
    """«نهاية المباراة ✅ / الأهلي 3 : 1 الاتفاق» => فريقين + نتيجة نهائية."""
    if not text or not RESULT_HINT_RE.search(text):
        return None
    body = RESULT_HINT_RE.sub(" ", text)
    match = RESULT_LINE_RE.search(body)
    if not match:
        return None
    home = match.group(1).strip(" .،:|-✅🏁\u200f")
    away = match.group(4).strip(" .،:|-✅🏁\u200f")
    if not home or not away:
        return None
    return {
        "home_ar": home,
        "away_ar": away,
        "score_home": int(match.group(2)),
        "score_away": int(match.group(3)),
    }


def competition_in(text: str) -> str | None:
    flat = norm_ar(text)
    for needle, label in COMPETITIONS:
        if norm_ar(needle) in flat:
            return label
    return None


def parse_lineup(text: str, names: set[str]) -> dict | None:
    """تشكيل: نجمع سطور الأسماء العربية ونرجّع اللي في فهرس الأسماء (لو موجود)."""
    if not text:
        return None
    team_guess = None
    head = TEAMS_RE.search(text)
    if head:
        team_guess = head.group("one").strip(" .،:|-")
    candidates: list[str] = []
    for line in re.split(r"\n|·|،|,", text):
        item = re.sub(r"^[\s\d.)\-•*]+", "", line).strip(" .،:|-")
        item = re.sub(r"\s*\(?\d+\)?$", "", item).strip()
        if not item or len(item) > 40 or len(item.split()) > 5:
            continue
        if not has_arabic(item):
            continue
        if any(norm_ar(hint) in norm_ar(item) for hint in LINEUP_HINTS):
            continue
        candidates.append(item)
    confirmed = [n for n in candidates if norm_ar(n) in names] if names else candidates
    chosen = confirmed or candidates
    if len(chosen) < 5:
        return None
    return {"team_ar": team_guess, "players": chosen[:14]}


def parse_channel_post(text: str) -> dict:
    """قنوات/ترددات من بوست."""
    flat = text or ""
    frequencies: list[str] = []
    sat = None
    for match in re.finditer(r"\b(\d{4,5})\s*(?:H|V|أفقي|رأسي|افقي|راسي)\b", flat, re.I):
        value = match.group(0).strip()
        if value not in frequencies:
            frequencies.append(value)
    for name in ("نايل سات", "نيل سات", "عرب سات", "استرا", "هوت بيرد", "Eutelsat", "Nilesat", "Arabsat"):
        if re.search(name, flat, re.I):
            sat = name
            break
    return {"satellite": sat, "frequencies": frequencies[:6], "excerpt": clean_excerpt(text, 300)}


# ------------------------------------------------------------------ قراءة القنوات


def parse_channel_page(handle: str, page: str) -> list[dict]:
    posts: list[dict] = []
    for data_post, block in TG_MESSAGE_RE.findall(page):
        number = data_post.split("/")[-1]
        text_match = TG_TEXT_RE.search(block)
        text = html_to_lines(text_match.group(1)) if text_match else ""
        time_match = TIME_RE.search(block)
        published = None
        if time_match:
            try:
                published = dt.datetime.fromisoformat(time_match.group(1).replace("Z", "+00:00"))
                if published.tzinfo is None:
                    published = published.replace(tzinfo=dt.timezone.utc)
                published = published.astimezone(CAIRO)
            except ValueError:
                published = None
        video = VIDEO_RE.search(block) or VIDEO_SRC_RE.search(block)
        photo = PHOTO_RE.search(block)
        thumb = THUMB_RE.search(block)
        views = VIEWS_RE.search(block)
        posts.append(
            {
                "post_id": f"{handle}/{number}",
                "number": number,
                "url": f"https://t.me/{handle}/{number}",
                "text": text,
                "published_at": iso(published) if published else None,
                "date": published.date().isoformat() if published else None,
                "video": html_lib.unescape(video.group(1)) if video else None,
                "photo": html_lib.unescape(photo.group(1)) if photo else None,
                "thumb": html_lib.unescape(thumb.group(1)) if thumb else None,
                "is_round": bool(ROUND_VIDEO_RE.search(block)),
                "views": views.group(1).strip() if views else None,
            }
        )
    return posts


def fetch_channel(handle: str) -> dict:
    url = f"https://t.me/s/{handle}"
    status = {"channel": handle, "url": url, "http_status": None, "posts": 0, "status": "error", "error": None}
    try:
        code, page = fetch(url)
    except urllib.error.HTTPError as error:
        status["http_status"] = error.code
        status["status"] = "blocked" if error.code in (401, 403, 404, 429) else "error"
        status["error"] = f"http_{error.code}"
        return {**status, "items": []}
    except Exception as error:  # noqa: BLE001 — أي فشل شبكة/تحليل
        status["error"] = f"{type(error).__name__}: {error}"[:160]
        return {**status, "items": []}
    status["http_status"] = code
    if code != 200:
        status["status"] = "blocked" if code in (401, 403, 404, 429) else "error"
        status["error"] = f"http_{code}"
        return {**status, "items": []}
    items = parse_channel_page(handle, page)
    status["posts"] = len(items)
    status["status"] = "ok" if items else "empty"
    return {**status, "items": items}


def resolve_video(handle: str, number: str) -> str | None:
    """لو الصفحة مخبية mp4 («Media is too big») نجرّب صفحة الـ embed."""
    for url in (
        f"https://t.me/{handle}/{number}?embed=1&mode=tme",
        f"https://t.me/{handle}/{number}?embed=1",
    ):
        try:
            code, page = fetch(url)
        except Exception:  # noqa: BLE001
            continue
        if code != 200:
            continue
        found = VIDEO_RE.search(page) or VIDEO_SRC_RE.search(page)
        if found:
            return html_lib.unescape(found.group(1))
    return None


# ------------------------------------------------------------------ الفهارس


class Fixtures:
    """فهرس المباريات الرسمية (fixtures.json) بالاسم المطبع."""

    def __init__(self, matches: list[dict]):
        self.matches = matches
        self.by_pair: dict[tuple[str, str], list[int]] = {}
        for index, match in enumerate(matches):
            home = self._key(match, "home")
            away = self._key(match, "away")
            if home and away:
                self.by_pair.setdefault((home, away), []).append(index)

    @staticmethod
    def _key(match: dict, side: str) -> str | None:
        for field in (f"{side}_ar", side):
            value = match.get(field)
            if isinstance(value, str) and has_arabic(value):
                return norm_ar(value)
        return None

    def find_by_team(self, team_ar: str | None, date: str | None) -> dict | None:
        """مباراة فيها الفريق ده في اليوم ده (للتشكيلات اللي بتذكر فريق واحد)."""
        token = norm_ar(team_ar)
        if not token:
            return None
        hits = []
        for match in self.matches:
            sides = {self._key(match, "home"), self._key(match, "away")}
            if token not in sides:
                continue
            if date:
                kickoff = parse_iso(match.get("kickoff"))
                if kickoff and kickoff.date().isoformat() != date:
                    continue
            hits.append(match)
        return hits[0] if len(hits) == 1 else None

    def link(self, home_ar: str, away_ar: str, date: str | None) -> dict | None:
        home, away = norm_ar(home_ar), norm_ar(away_ar)
        for pair in ((home, away), (away, home)):
            candidates = self.by_pair.get(pair) or []
            if not candidates:
                continue
            if len(candidates) == 1:
                return self.matches[candidates[0]]
            if date:
                for index in candidates:
                    kickoff = parse_iso(self.matches[index].get("kickoff"))
                    if kickoff and kickoff.date().isoformat() == date:
                        return self.matches[index]
            return self.matches[candidates[0]]
        return None


def match_key(home_ar: str, away_ar: str, date: str | None) -> str:
    raw = f"{norm_ar(home_ar)}|{norm_ar(away_ar)}|{date or ''}"
    return "tg-" + hashlib.sha1(raw.encode("utf-8")).hexdigest()[:10]


def clip_key(home_ar: str, away_ar: str, minute_label: str, player: str | None) -> tuple[str, str]:
    """مفتاح التوحيد: الفريقين مطبّعين + الدقيقة + بصمة اللاعب. وبيرجع (المفتاح, الأساس)."""
    base = f"{norm_ar(home_ar)}|{norm_ar(away_ar)}|{minute_label}"
    signature = player_signature(player)
    raw = f"{base}|{signature}" if signature else base
    return hashlib.sha1(raw.encode("utf-8")).hexdigest()[:12], base


def quality(clip: dict) -> tuple:
    """أفضل نسخة: فيها فيديو، وبعدها صانع هدف، وبعدها نص أطول."""
    media = 2 if clip.get("media_local") else 1 if (clip.get("media_cdn") or clip.get("media_url")) else 0
    return (media, 1 if clip.get("assist_ar") else 0, len(clip.get("raw_text") or ""))


def load_player_names() -> set[str]:
    payload = load_json(DATA_DIR / "player_names_ar.json", None)
    names: set[str] = set()

    def walk(node) -> None:
        if isinstance(node, dict):
            for value in node.values():
                walk(value)
        elif isinstance(node, list):
            for value in node:
                walk(value)
        elif isinstance(node, str) and has_arabic(node):
            names.add(norm_ar(node))

    walk(payload)
    return names


# ------------------------------------------------------------------ OCR للصور


def ocr_available() -> bool:
    return shutil.which("tesseract") is not None


def ocr_file(path: pathlib.Path) -> str:
    """يقرأ نص من صورة (بوست تيليجرام بصورة ونص قصير/فاضي)."""
    if not ocr_available() or not path.exists():
        return ""
    for lang in ("ara+eng", "ara", "eng"):
        try:
            proc = subprocess.run(
                ["tesseract", str(path), "stdout", "-l", lang, "--psm", "6"],
                capture_output=True, text=True, timeout=OCR_TIMEOUT,
            )
        except Exception:  # noqa: BLE001 — OCR يقع ما يوقفش التشغيلة
            continue
        if proc.returncode != 0:
            continue
        text = proc.stdout or ""
        lines = []
        for line in text.splitlines():
            cleaned = re.sub(r"\s+", " ", line).strip(" |_~-•")
            if len(cleaned) >= 2 and sum(1 for ch in cleaned if ch.isalnum() or has_arabic(ch)) >= 2:
                lines.append(cleaned)
        result = "\n".join(lines).strip()
        if len(norm_ar(result)) >= 10:
            return result
    return ""


# ------------------------------------------------------------------ التجميع



def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="سحب قنوات تيليجرام لسقولة")
    parser.add_argument("--goals-only", action="store_true", help="معالجة الأهداف بس (أسرع)")
    parser.add_argument("--no-images", action="store_true", help="من غير تنزيل صور الأخبار")
    parser.add_argument("--self-test", action="store_true", help="فحص الـ parser على HTML تجريبي")
    parser.add_argument("--max-age-hours", type=int, default=72, help="أخبار أحدث من كده بس")
    args = parser.parse_args(argv)

    if args.self_test:
        return run_self_test()

    now = dt.datetime.now(CAIRO)
    channel_entries, private_links = load_sources(now)
    handles = [entry["handle"] for entry in channel_entries]
    print(
        f"تيليجرام: {len(handles)} قناة ({'أهداف بس' if args.goals_only else 'كامل'}) | "
        f"{len(private_links)} رابط خاص مسجّل"
    )

    results: list[dict] = []
    with futures.ThreadPoolExecutor(max_workers=8) as pool:
        for result in pool.map(fetch_channel, handles):
            results.append(result)
            note = f" ({result['error']})" if result.get("error") else ""
            print(f"  {result['status']:7} {result['channel'][:34]:34} {result['posts']:3} بوست{note}")

    fixtures_payload = load_json(DATA_DIR / "fixtures.json", {})
    fixtures_matches = fixtures_payload.get("matches") if isinstance(fixtures_payload, dict) else None
    fixtures_index = Fixtures([m for m in (fixtures_matches or []) if isinstance(m, dict)])
    names = load_player_names()

    goal_posts = load_json(DATA_DIR / "goals_telegram.json", {}).get("items") or []
    clips_prev = load_json(DATA_DIR / "goal_clips.json", {})
    news_prev = load_json(DATA_DIR / "news_telegram.json", {})
    lineups_prev = load_json(DATA_DIR / "lineups_telegram.json", {})
    channels_prev = load_json(DATA_DIR / "channels_telegram.json", {})
    matches_prev = load_json(DATA_DIR / "telegram_matches.json", {})

    goal_posts = [p for p in goal_posts if isinstance(p, dict)]
    raw_news = [i for i in (news_prev.get("items") or []) if isinstance(i, dict)] if isinstance(news_prev, dict) else []
    news_items: list[dict] = []
    seen_news_fps: set[str] = set()
    news_before_cleanup = len(raw_news)
    news_dropped_prev = 0
    news_dupes_prev = 0
    for item in raw_news:
        title = item.get("title") or ""
        body = item.get("body") or item.get("summary") or ""
        if not (
            is_sports(title, item.get("summary") or body, item.get("full_text") or body,
                      item.get("source") or "", trusted_source=False)
            and looks_like_news(f"{title}\n{body}")
        ):
            news_dropped_prev += 1
            continue
        day = (item.get("published_at") or "")[:10]
        fp = item.get("fingerprint") or news_fingerprint(
            title, primary_team(f"{title} {body}"), day
        )
        if fp in seen_news_fps:
            news_dupes_prev += 1
            continue
        item["fingerprint"] = fp
        seen_news_fps.add(fp)
        news_items.append(item)
    lineups = [i for i in (lineups_prev.get("items") or []) if isinstance(i, dict)] if isinstance(lineups_prev, dict) else []
    channel_items = [i for i in (channels_prev.get("items") or []) if isinstance(i, dict)] if isinstance(channels_prev, dict) else []
    tg_matches: dict[str, dict] = {
        m["game_id"]: m
        for m in ((matches_prev.get("items") or []) if isinstance(matches_prev, dict) else [])
        if isinstance(m, dict) and m.get("game_id")
    }

    clips: dict[str, dict] = {}
    loose_index: dict[str, str] = {}
    for clip in (clips_prev.get("items") or []) if isinstance(clips_prev, dict) else []:
        if not isinstance(clip, dict) or not clip.get("id"):
            continue
        clips[clip["id"]] = clip
        base = clip.get("merge_base")
        if base:
            loose_index.setdefault(base, clip["id"])

    seen_goal_ids = {item.get("post_url") for item in goal_posts}
    seen_news_urls = {item.get("url") for item in news_items}
    seen_lineup_urls = {item.get("post_url") for item in lineups}
    seen_channel_urls = {item.get("post_url") for item in channel_items}

    cutoff = now - dt.timedelta(hours=args.max_age_hours)
    new_goals = 0
    new_clips = 0
    merged_duplicates = 0
    new_news = 0
    new_lineups = 0
    new_channels = 0
    downloaded_videos = 0
    downloaded_images = 0
    skipped_big = 0
    ocr_attempted = 0
    ocr_text_found = 0
    ocr_news_added = 0
    news_dropped = 0
    news_dupes = 0
    embed_lookups = 0
    downloads = 0
    per_channel: dict[str, dict] = {}

    def channel_stats(handle: str) -> dict:
        return per_channel.setdefault(
            handle,
            {"handle": handle, "posts": 0, "cats": {}, "added_news": 0, "added_goals": 0,
             "added_lineups": 0, "images": 0, "videos": 0, "status": "ok"},
        )

    for result in results:
        handle = result["channel"]
        stats = channel_stats(handle)
        stats["status"] = result["status"]
        if result.get("error"):
            stats["error"] = result["error"]
        for post in result.get("items") or []:
            stats["posts"] += 1
            text = post["text"]
            if not text and not (post.get("video") or post.get("photo")):
                continue
            category = classify(text) if text else "other"
            published = parse_iso(post.get("published_at"))

            if args.goals_only and category not in ("goal", "result"):
                continue

            # ---- OCR: صورة بس أو نص قصير جدًا → اقرأ الصورة واستخرج الخبر ----
            if (
                not args.goals_only
                and post.get("photo")
                and category not in ("goal", "result", "lineup", "channel")
                and len(clean_excerpt(text)) < 60
                and ocr_attempted < MAX_OCR_PER_RUN
            ):
                dest = NEWS_DIR / handle / f"{post['number']}.jpg"
                ok = dest.exists()
                if not ok and downloads < MAX_DOWNLOADS_PER_RUN:
                    ok, _size, _reason = download(post["photo"], dest, MAX_NEWS_IMAGE_BYTES)
                    downloads += 1
                    if ok:
                        downloaded_images += 1
                if ok:
                    ocr_attempted += 1
                    recognized = ocr_file(dest)
                    if recognized and len(norm_ar(recognized)) >= MIN_OCR_CHARS:
                        ocr_text_found += 1
                        text = recognized
                        category = classify(text)
                        if category not in ("news", "transfer", "lineup", "channel"):
                            category = "news"
                        post["ocr"] = True
            stats["cats"][category] = stats["cats"].get(category, 0) + 1

            # ---- أهداف ----
            if category == "goal":
                goal = parse_goal(text)
                if not goal:
                    continue
                if post["url"] not in seen_goal_ids:
                    goal_posts.append(
                        {
                            "post_url": post["url"],
                            "channel": handle,
                            "published_at": post.get("published_at"),
                            "raw_text": clean_excerpt(text, 400),
                            **goal,
                        }
                    )
                    seen_goal_ids.add(post["url"])
                    new_goals += 1
                    stats["added_goals"] += 1

                date = post.get("date") or (published.date().isoformat() if published else None)
                fixture = fixtures_index.link(goal["scoring_team"], goal["opponent"], date)
                if fixture and fixture.get("game_id"):
                    target_id = fixture["game_id"]
                    home_ar = fixture.get("home_ar") or goal["scoring_team"]
                    away_ar = fixture.get("away_ar") or goal["opponent"]
                    in_fixtures = True
                else:
                    target_id = match_key(goal["scoring_team"], goal["opponent"], date)
                    home_ar, away_ar = goal["scoring_team"], goal["opponent"]
                    in_fixtures = False

                key, base = clip_key(home_ar, away_ar, goal["minute_label"], goal.get("player_ar"))
                # التوحيد بيمشي على (الفريقين + الدقيقة) الأول: نفس الهدف من 4 قنوات
                # بصياغات مختلفة لازم يبقى سجل واحد، واللاعب بيكمّل مش بيقسّم.
                if base in loose_index:
                    key = loose_index[base]
                candidate = {
                    "id": key,
                    "merge_base": base,
                    "match_id": target_id,
                    "match_in_fixtures": in_fixtures,
                    "team": goal["scoring_team"],
                    "opponent": goal["opponent"],
                    "home_ar": home_ar,
                    "away_ar": away_ar,
                    "score_home": goal.get("score_home"),
                    "score_away": goal.get("score_away"),
                    "goal_no": goal.get("goal_no"),
                    "player_ar": goal.get("player_ar"),
                    "assist_ar": goal.get("assist_ar"),
                    "minute": goal["minute"],
                    "minute_label": goal["minute_label"],
                    "penalty": goal.get("penalty", False),
                    "own_goal": goal.get("own_goal", False),
                    "post_url": post["url"],
                    "telegram_link": post["url"],
                    "fingerprint": key,
                    "channel": handle,
                    "channels": [handle],
                    "sources": [post["url"]],
                    "sources_count": 1,
                    "alt_posts": [post["url"]],
                    "published_at": post.get("published_at"),
                    "date": date,
                    "media_url": None,
                    "media_local": None,
                    "media_cdn": post.get("video"),
                    "media_size": None,
                    "media_status": "pending",
                    "thumb": post.get("thumb") or post.get("photo"),
                    "thumb_local": None,
                    "raw_text": clean_excerpt(text, 400),
                }
                existing = clips.get(key)
                if existing is None:
                    clips[key] = candidate
                    loose_index.setdefault(base, key)
                    new_clips += 1
                else:
                    merged_duplicates += 1
                    channels = list(existing.get("channels") or [existing.get("channel")])
                    if handle not in channels:
                        channels.append(handle)
                    existing["channels"] = channels
                    sources = list(existing.get("sources") or existing.get("alt_posts") or [existing.get("post_url")])
                    if post["url"] and post["url"] not in sources:
                        sources.append(post["url"])
                    existing["sources"] = sources[:12]
                    existing["sources_count"] = len(existing["sources"])
                    alts = list(existing.get("alt_posts") or [existing.get("post_url")])
                    if post["url"] not in alts:
                        alts.append(post["url"])
                    existing["alt_posts"] = alts[:12]
                    for field in ("assist_ar", "player_ar", "score_home", "score_away", "goal_no", "published_at"):
                        if existing.get(field) in (None, "") and candidate.get(field) not in (None, ""):
                            existing[field] = candidate[field]
                    if not existing.get("media_cdn") and candidate.get("media_cdn"):
                        existing["media_cdn"] = candidate["media_cdn"]
                    if quality(candidate) > quality(existing):
                        for field, value in candidate.items():
                            if field in ("channels", "sources_count", "merge_base", "id", "media_local",
                                         "media_url", "media_status", "media_size", "alt_posts",
                                         "sources", "fingerprint", "telegram_link"):
                                continue
                            if value not in (None, ""):
                                existing[field] = value
                        existing["channels"] = channels
                        existing["sources"] = sources[:12]
                        existing["sources_count"] = len(existing["sources"])

                if not in_fixtures and target_id not in tg_matches:
                    tg_matches[target_id] = {
                        "game_id": target_id,
                        "home_ar": goal["scoring_team"],
                        "away_ar": goal["opponent"],
                        "kickoff": f"{date}T00:00:00+02:00" if date else None,
                        "time_known": False,
                        "competition": competition_in(text),
                        "score_home": goal.get("score_home"),
                        "score_away": goal.get("score_away"),
                        "in_fixtures": False,
                        "source": "telegram",
                        "channel": handle,
                        "post_url": post["url"],
                        "first_seen": post.get("published_at"),
                        "last_post_at": post.get("published_at"),
                        "goal_count": 0,
                    }
                match_entry = tg_matches.get(target_id)
                if match_entry and not in_fixtures:
                    match_entry["goal_count"] = match_entry.get("goal_count", 0) + 1
                    match_entry["last_post_at"] = post.get("published_at") or match_entry.get("last_post_at")
                    if match_entry.get("score_home") is None and goal.get("score_home") is not None:
                        match_entry["score_home"] = goal.get("score_home")
                        match_entry["score_away"] = goal.get("score_away")

            # ---- نتيجة نهائية ----
            elif category == "result":
                ended = parse_result(text)
                if not ended:
                    continue
                date = post.get("date")
                fixture = fixtures_index.link(ended["home_ar"], ended["away_ar"], date)
                if fixture and fixture.get("game_id"):
                    target_id = fixture["game_id"]
                    in_fixtures = True
                else:
                    target_id = match_key(ended["home_ar"], ended["away_ar"], date)
                    in_fixtures = False
                entry = tg_matches.get(target_id)
                if entry is None and not in_fixtures:
                    entry = {
                        "game_id": target_id,
                        "home_ar": ended["home_ar"],
                        "away_ar": ended["away_ar"],
                        "kickoff": f"{date}T00:00:00+02:00" if date else None,
                        "time_known": False,
                        "competition": competition_in(text),
                        "in_fixtures": False,
                        "source": "telegram",
                        "channel": handle,
                        "post_url": post["url"],
                        "first_seen": post.get("published_at"),
                        "last_post_at": post.get("published_at"),
                        "goal_count": 0,
                    }
                    tg_matches[target_id] = entry
                if entry:
                    entry["score_home"] = ended["score_home"]
                    entry["score_away"] = ended["score_away"]
                    entry["finished"] = True
                    entry["result_post"] = post["url"]
                    entry["last_post_at"] = post.get("published_at") or entry.get("last_post_at")

            # ---- تشكيل ----
            elif category == "lineup":
                parsed = parse_lineup(text, names)
                if parsed and post["url"] not in seen_lineup_urls:
                    fixture = fixtures_index.find_by_team(parsed.get("team_ar"), post.get("date"))
                    lineups.append(
                        {
                            "post_url": post["url"],
                            "channel": handle,
                            "published_at": post.get("published_at"),
                            "team_ar": parsed.get("team_ar"),
                            "players": parsed["players"],
                            "players_count": len(parsed["players"]),
                            "match_id": fixture.get("game_id") if fixture else None,
                            "raw_text": clean_excerpt(text, 400),
                        }
                    )
                    seen_lineup_urls.add(post["url"])
                    new_lineups += 1
                    stats["added_lineups"] += 1

            # ---- قنوات/ترددات ----
            elif category == "channel":
                if post["url"] not in seen_channel_urls:
                    channel_items.append(
                        {
                            "post_url": post["url"],
                            "channel": handle,
                            "published_at": post.get("published_at"),
                            **parse_channel_post(text),
                        }
                    )
                    seen_channel_urls.add(post["url"])
                    new_channels += 1

            # ---- أخبار/انتقالات ----
            elif category in ("news", "transfer") and text:
                if post["url"] not in seen_news_urls and looks_like_news(text):
                    if published and published < cutoff:
                        continue
                    title = re.split(r"\n|\.\s", text)[0].strip()
                    if not is_sports(title, clean_excerpt(text, 300), text[:800], handle, trusted_source=False):
                        news_dropped += 1
                        continue
                    day = (published or now).astimezone(CAIRO).date().isoformat()
                    fp = news_fingerprint(title, primary_team(f"{title} {text}"), day)
                    if fp in seen_news_fps:
                        news_dupes += 1
                        continue
                    item = {
                        "title": clean_excerpt(title, 140),
                        "summary": clean_excerpt(text, 300),
                        "body": clean_excerpt(text, 900),
                        "full_text": clean_excerpt(text, 900),
                        "image": None,
                        "source": handle,
                        "url": post["url"],
                        "published_at": post.get("published_at"),
                        "cat": category,
                        "fingerprint": fp,
                    }
                    if post.get("ocr"):
                        item["ocr"] = True
                        ocr_news_added += 1
                    news_items.append(item)
                    seen_news_urls.add(post["url"])
                    seen_news_fps.add(fp)
                    new_news += 1
                    stats["added_news"] += 1

            # ---- صور الأخبار ----
            if (
                not args.no_images
                and not args.goals_only
                and category in ("news", "transfer", "lineup", "result")
                and (post.get("photo") or post.get("thumb"))
                and downloads < MAX_DOWNLOADS_PER_RUN
            ):
                source_url = post.get("photo") or post.get("thumb")
                dest = NEWS_DIR / handle / f"{post['number']}.jpg"
                if not dest.exists():
                    ok, _size, reason = download(source_url, dest, MAX_NEWS_IMAGE_BYTES)
                    downloads += 1
                    if ok:
                        downloaded_images += 1
                        stats["images"] += 1
                        for item in news_items:
                            if item.get("url") == post["url"]:
                                item["image"] = str(dest.relative_to(ROOT))
                                break
                    elif reason == "too_big":
                        skipped_big += 1

    # ---------------------------------------------------------- ميديا الأهداف
    ordered = sorted(clips.values(), key=lambda c: c.get("published_at") or "", reverse=True)
    for index, clip in enumerate(ordered):
        if index >= MAX_MEDIA_CLIPS or downloads >= MAX_DOWNLOADS_PER_RUN:
            break
        if clip.get("media_local"):
            continue
        number = (clip.get("post_url") or "").rstrip("/").split("/")[-1]
        url = clip.get("media_cdn")
        if not url:
            # نفس الهدف ممكن يكون على قناة تانية بفيديو مكشوف — بنجرب نسخها
            candidates = [u for u in (clip.get("alt_posts") or []) if u]
            if clip.get("post_url") and clip["post_url"] not in candidates:
                candidates.insert(0, clip["post_url"])
            tries = 0
            for candidate_url in candidates:
                if tries >= 4 or embed_lookups >= MAX_EMBED_LOOKUPS:
                    break
                bits = candidate_url.rstrip("/").split("/")
                if len(bits) < 2:
                    continue
                url = resolve_video(bits[-2], bits[-1])
                embed_lookups += 1
                tries += 1
                if url:
                    clip["media_cdn"] = url
                    break
        if url:
            date_key = clip.get("match_id") or clip.get("date") or "unknown"
            dest = GOAL_DIR / str(date_key) / f"{number}.mp4"
            if dest.exists() and dest.stat().st_size > 2048:
                clip["media_local"] = str(dest.relative_to(ROOT))
                clip["media_url"] = clip["media_local"]
                clip["media_status"] = "local"
            else:
                ok, size, reason = download(url, dest, MAX_VIDEO_BYTES)
                downloads += 1
                clip["media_size"] = size or None
                if ok:
                    clip["media_local"] = str(dest.relative_to(ROOT))
                    clip["media_url"] = clip["media_local"]
                    clip["media_status"] = "local"
                    downloaded_videos += 1
                elif reason == "too_big":
                    clip["media_url"] = url
                    clip["media_status"] = "cdn_only"
                    clip["media_size"] = size or None
                    skipped_big += 1
                else:
                    clip["media_url"] = url
                    clip["media_status"] = f"cdn_{reason}"
        else:
            clip["media_status"] = "thumb_only" if clip.get("thumb") else "no_video"
        clip["media_kind"] = "video" if url else ("thumb" if clip.get("thumb_local") else "none")
        if clip.get("thumb") and not clip.get("thumb_local") and downloads < MAX_DOWNLOADS_PER_RUN:
            date_key = clip.get("match_id") or clip.get("date") or "unknown"
            thumb_dest = GOAL_DIR / str(date_key) / f"{number}.jpg"
            if thumb_dest.exists() and thumb_dest.stat().st_size > 1024:
                clip["thumb_local"] = str(thumb_dest.relative_to(ROOT))
            else:
                ok, _size, _reason = download(clip["thumb"], thumb_dest, MAX_GOAL_IMAGE_BYTES)
                downloads += 1
                if ok:
                    clip["thumb_local"] = str(thumb_dest.relative_to(ROOT))
                    downloaded_images += 1

    for clip in ordered:
        if clip.get("media_local") and not clip.get("media_url"):
            clip["media_url"] = clip["media_local"]
            clip["media_status"] = "local"
        if clip.get("media_url") and not clip.get("media_kind"):
            clip["media_kind"] = "video"
        # المتطلبات: sources[] بروابط بديلة + telegram_link + بصمة
        if not clip.get("telegram_link"):
            clip["telegram_link"] = clip.get("post_url")
        merged_sources: list[str] = []
        for u in [clip.get("post_url")] + list(clip.get("alt_posts") or []) + list(clip.get("sources") or []):
            if u and u not in merged_sources:
                merged_sources.append(u)
        clip["sources"] = merged_sources[:12]
        clip["sources_count"] = len(clip["sources"])
        if not clip.get("fingerprint"):
            clip["fingerprint"] = clip.get("id")

    # ---------------------------------------------------------- الاحتفاظ
    window_start = now - dt.timedelta(hours=GOAL_WINDOW_HOURS)
    kept: list[dict] = []
    for clip in ordered:
        stamp = parse_iso(clip.get("published_at")) or parse_iso(clip.get("date"))
        if stamp and stamp < window_start:
            continue
        kept.append(clip)
    dropped_old = len(ordered) - len(kept)

    def payload_for(items: list[dict]) -> dict:
        return {
            "updated_at": iso(now),
            "window_hours": GOAL_WINDOW_HOURS,
            "note": "أهداف تيليجرام موحّدة (مفتاح: الفريقين + الدقيقة + اللاعب) — الأحدث الأول",
            "count": len(items),
            "items": items,
        }

    trimmed_for_size = 0
    while len(json.dumps(payload_for(kept), ensure_ascii=False).encode("utf-8")) > MAX_CLIPS_JSON_BYTES and len(kept) > 50:
        kept = kept[:-25]
        trimmed_for_size += 25

    save_json(DATA_DIR / "goal_clips.json", payload_for(kept))
    save_json(
        DATA_DIR / "goals_telegram.json",
        {"updated_at": iso(now), "count": len(goal_posts), "items": goal_posts[-800:]},
    )
    news_items = news_items[-MAX_NEWS_ITEMS:]
    save_json(
        DATA_DIR / "news_telegram.json",
        {"updated_at": iso(now), "count": len(news_items), "items": news_items},
    )
    save_json(
        DATA_DIR / "lineups_telegram.json",
        {"updated_at": iso(now), "count": len(lineups), "items": lineups[-200:]},
    )
    save_json(
        DATA_DIR / "channels_telegram.json",
        {"updated_at": iso(now), "count": len(channel_items), "items": channel_items[-200:]},
    )
    matches_list = sorted(
        tg_matches.values(), key=lambda m: m.get("last_post_at") or "", reverse=True
    )
    save_json(
        DATA_DIR / "telegram_matches.json",
        {
            "updated_at": iso(now),
            "note": "مباريات اكتشفناها من بوستات تيليجرام ومش في fixtures.json "
                    "(نفس شكل match في fixtures عشان التطبيق يدمجها)",
            "count": len(matches_list),
            "items": matches_list[:400],
        },
    )

    merge_news_into_main(news_items)
    pruned = prune_media(kept)

    # ---------------------------------------------------------- التقرير
    channels_ok = [r for r in results if r["status"] == "ok"]
    failed = [
        {"channel": r["channel"], "status": r["status"], "http_status": r.get("http_status"),
         "error": r.get("error")}
        for r in results
        if r["status"] != "ok"
    ]
    goals_by_channel: dict[str, dict] = {}
    # كل قناة أهداف بتبان في التقرير حتى لو طلع منها صفر
    for entry in channel_entries:
        if entry.get("kind") == "goals":
            goals_by_channel[entry["handle"]] = {"channel": entry["handle"], "goals": 0, "with_video": 0}
    for clip in kept:
        for handle in clip.get("channels") or [clip.get("channel")]:
            if not handle:
                continue
            entry = goals_by_channel.setdefault(handle, {"channel": handle, "goals": 0, "with_video": 0})
            entry["goals"] += 1
            if clip.get("media_local") or clip.get("media_cdn"):
                entry["with_video"] += 1
    posts_by_channel: dict[str, int] = {}
    for item in goal_posts:
        if isinstance(item, dict) and item.get("channel"):
            posts_by_channel[item["channel"]] = posts_by_channel.get(item["channel"], 0) + 1

    report = {
        "updated_at": iso(now),
        "mode": "goals-only" if args.goals_only else "full",
        "channels_total": len(handles),
        "channels_ok": len(channels_ok),
        "channels_failed": failed,
        "private_skipped": [
            {"url": item.get("url"), "kind": item.get("kind"), "status": item.get("status"),
             "note": item.get("note")}
            for item in private_links
        ],
        "posts_read": sum(r["posts"] for r in results),
        "classified": {
            key: sum(s["cats"].get(key, 0) for s in per_channel.values())
            for key in ("goal", "result", "news", "lineup", "channel", "transfer", "other")
        },
        "news_cleanup": {
            "before": news_before_cleanup,
            "after": len(news_items),
            "non_sport_or_junk_removed": news_dropped_prev + news_dropped,
            "previous_removed": news_dropped_prev,
            "duplicates_merged_previous": news_dupes_prev,
            "duplicates_merged": news_dupes,
        },
        "ocr": {
            "available": ocr_available(),
            "attempted": ocr_attempted,
            "text_found": ocr_text_found,
            "news_added": ocr_news_added,
        },
        "new": {
            "goal_posts": new_goals,
            "goal_clips": new_clips,
            "merged_duplicates": merged_duplicates,
            "news": new_news,
            "news_dropped": news_dropped,
            "ocr_news": ocr_news_added,
            "lineups": new_lineups,
            "channels": new_channels,
            "telegram_matches": len(matches_list),
        },
        "totals": {
            "goal_posts_all_time": len(goal_posts),
            "goal_clips": len(kept),
            "dropped_older_than_window": dropped_old,
            "trimmed_for_size": trimmed_for_size,
            "news": len(news_items),
            "news_complete": sum(
                1 for i in news_items
                if i.get("title") and len(clean_excerpt(i.get("body") or "")) >= 40
            ),
            "lineups": len(lineups),
            "channels": len(channel_items),
            "telegram_matches": len(matches_list),
            "clips_linked_to_fixtures": sum(1 for c in kept if c.get("match_in_fixtures")),
            "clips_with_local_media": sum(1 for c in kept if c.get("media_local")),
            "clips_with_video_any": sum(1 for c in kept if c.get("media_local") or c.get("media_cdn")),
            "clips_cdn_only": sum(1 for c in kept if c.get("media_status") == "cdn_only"),
            "clips_without_video": sum(1 for c in kept if c.get("media_status") in ("no_video", "thumb_only")),
            "clips_multi_channel": sum(1 for c in kept if len(c.get("channels") or []) > 1),
        },
        "goals_by_channel": sorted(goals_by_channel.values(), key=lambda e: -e["goals"]),
        "goal_posts_by_channel": dict(sorted(posts_by_channel.items(), key=lambda kv: -kv[1])),
        "media": {
            "videos_downloaded": downloaded_videos,
            "images_downloaded": downloaded_images,
            "skipped_too_big": skipped_big,
            "embed_lookups": embed_lookups,
            "pruned_files": pruned,
            "max_video_mb": MAX_VIDEO_BYTES // (1024 * 1024),
            "max_news_image_mb": MAX_NEWS_IMAGE_BYTES // (1024 * 1024),
        },
        "per_channel": sorted(per_channel.values(), key=lambda s: -s["posts"]),
    }
    save_json(DATA_DIR / "telegram_report.json", report)

    print(
        f"RESULT: {len(channels_ok)}/{len(handles)} قناة | {report['posts_read']} بوست | "
        f"أهداف جديدة {new_goals} | اتوحّدت {merged_duplicates} | كليبات {len(kept)} | "
        f"فيديو {downloaded_videos} | CDN {report['totals']['clips_cdn_only']} | "
        f"صور {downloaded_images} | أخبار {new_news} | تشكيلات {new_lineups} | "
        f"OCR {ocr_attempted} صورة → {ocr_news_added} خبر"
    )
    broken = [f for f in failed if f["status"] in ("blocked", "error")]
    empty = [f for f in failed if f["status"] == "empty"]
    if broken:
        print("فشلت: " + ", ".join(f"{f['channel']}({f['status']})" for f in broken))
    if empty:
        print(f"فاضية (مفيش بوستات عامة): {len(empty)} قناة")
    return 0


def merge_news_into_main(news_items: list[dict]) -> None:
    """news.json بيتكتب من collect_news كل ساعة — فبندمج بوستات تيليجرام فيه كل مرة
    بعد فلتر الرياضة والتوحيد، ونشيل أي خبر مش رياضي كان قديم."""
    path = DATA_DIR / "news.json"
    payload = load_json(path, None)
    if not isinstance(payload, dict) or not isinstance(payload.get("items"), list):
        return
    existing: list[dict] = []
    seen_fps: set[str] = set()
    urls: set[str] = set()
    dropped = 0
    for item in payload["items"]:
        if not isinstance(item, dict):
            continue
        title = item.get("title") or ""
        body = item.get("summary") or item.get("full_text") or item.get("body") or ""
        if not is_sports(title, body, item.get("full_text") or body, item.get("source") or ""):
            dropped += 1
            continue
        day = (item.get("published_at") or "")[:10]
        fp = item.get("fingerprint") or news_fingerprint(
            title, primary_team(f"{title} {body}"), day
        )
        if fp in seen_fps:
            continue
        seen_fps.add(fp)
        urls.add(item.get("url") or item.get("link"))
        existing.append(item)
    added = 0
    for item in news_items:
        if item.get("url") in urls:
            continue
        day = (item.get("published_at") or "")[:10]
        fp = item.get("fingerprint") or news_fingerprint(
            item["title"], primary_team(item["title"] + " " + (item.get("body") or "")), day
        )
        if fp in seen_fps:
            continue
        seen_fps.add(fp)
        entry = {
            "title": item["title"],
            "summary": item.get("summary") or clean_excerpt(item.get("body") or "", 300),
            "body": item.get("body"),
            "full_text": item.get("full_text") or item.get("body"),
            "image": item.get("image"),
            "source": item["source"],
            "source_kind": "telegram",
            "link": item["url"],
            "url": item["url"],
            "published_at": item["published_at"],
            "cat": item.get("cat"),
            "fingerprint": fp,
        }
        if item.get("ocr"):
            entry["ocr"] = True
        existing.append(entry)
        urls.add(item["url"])
        added += 1
    existing.sort(key=lambda i: i.get("published_at") or "", reverse=True)
    payload["items"] = existing
    payload["count"] = len(existing)
    payload["updated_at"] = iso(dt.datetime.now(CAIRO))
    save_json(path, payload)


def prune_media(clips: list[dict]) -> int:
    """نمسح أي ملف مش مستخدم: ميديا الأهداف اللي خرجت من النافذة، وآخر 30 صورة لكل قناة."""
    removed = 0
    keep = {(ROOT / c["media_local"]).resolve() for c in clips if c.get("media_local")}
    keep |= {(ROOT / c["thumb_local"]).resolve() for c in clips if c.get("thumb_local")}
    if GOAL_DIR.exists():
        for path in GOAL_DIR.rglob("*"):
            if path.is_file() and path.resolve() not in keep:
                path.unlink(missing_ok=True)
                removed += 1
    if NEWS_DIR.exists():
        for channel_dir in NEWS_DIR.iterdir():
            if not channel_dir.is_dir():
                continue
            files = sorted(channel_dir.glob("*.jpg"), key=lambda p: p.stat().st_mtime, reverse=True)
            for extra in files[MAX_NEWS_IMAGES_PER_CHANNEL:]:
                extra.unlink(missing_ok=True)
                removed += 1
    return removed


# ------------------------------------------------------------------ self-test

SAMPLE_HTML = """
<section class="tgme_channel_info">...</section>
<div class="tgme_widget_message text_not_supported_wrap js-widget_message" data-post="Koortk_Goals/1234">
  <div class="tgme_widget_message_bubble">
    <a class="tgme_widget_message_photo_wrap tgme_widget_message_video_thumb" href="https://t.me/Koortk_Goals/1234" style="width:100%;background-image:url('https://cdn4.telesco.pe/file/thumbAAA.jpg')"></a>
    <div class="tgme_widget_message_text js-message_text" dir="auto">د19' | هدف أول لـ الأهلي ضد الاتفاق. [1-0]<br/>⚽️ ماتيوس غونسالفيس.<br/>🎯 زكريا هوساوي.</div>
    <div class="tgme_widget_message_footer"><span class="tgme_widget_message_views">514</span>
      <a class="tgme_widget_message_date" href="https://t.me/Koortk_Goals/1234"><time datetime="2026-12-15T12:58:00+00:00">12:58</time></a>
    </div>
  </div>
</div>
<div class="tgme_widget_message text_not_supported_wrap js-widget_message" data-post="Koortk_Goals/1235">
  <div class="tgme_widget_message_bubble">
    <a class="tgme_widget_message_video_player" href="https://t.me/Koortk_Goals/1235"><video src="https://cdn4.telesco.pe/file/goalBBBB.mp4?token=x&amp;y=1"></video></a>
    <div class="tgme_widget_message_text js-message_text" dir="auto">د45+1' | هدف أول لـ الاتفاق ضد الأهلي. [1-2]<br/>⚽️ جاك هيندري.</div>
    <div class="tgme_widget_message_footer"><time datetime="2026-12-15T12:59:00+00:00">12:59</time></div>
  </div>
</div>
<div class="tgme_widget_message text_not_supported_wrap js-widget_message" data-post="Koortk_Goals/1236">
  <div class="tgme_widget_message_bubble">
    <div class="tgme_widget_message_text js-message_text" dir="auto">نهاية المباراة ✅<br/>الأهلي 3 : 1 الاتفاق</div>
    <div class="tgme_widget_message_footer"><time datetime="2026-12-15T14:00:00+00:00">14:00</time></div>
  </div>
</div>
<div class="tgme_widget_message text_not_supported_wrap js-widget_message" data-post="X/9">
  <div class="tgme_widget_message_bubble">
    <div class="tgme_widget_message_text js-message_text" dir="auto">تشكيل الأهلي الرسمي أمام الاتفاق<br/>1. محمد العويس<br/>2. علي البليهي<br/>3. روجي إيبانيز<br/>4. سعد الناصر<br/>5. فرانك كيسييه<br/>6. رياض محرز</div>
    <div class="tgme_widget_message_footer"><time datetime="2026-12-15T16:00:00+00:00">16:00</time></div>
  </div>
</div>
<div class="tgme_widget_message text_not_supported_wrap js-widget_message" data-post="X/10">
  <div class="tgme_widget_message_bubble">
    <div class="tgme_widget_message_text js-message_text" dir="auto">القناة الناقلة: SSC 1 - نايل سات 12345 H</div>
    <div class="tgme_widget_message_footer"><time datetime="2026-12-15T16:05:00+00:00">16:05</time></div>
  </div>
</div>
"""


def run_self_test() -> int:
    posts = parse_channel_page("Koortk_Goals", SAMPLE_HTML)
    assert len(posts) == 5, f"عدد البوستات {len(posts)}"
    first = posts[0]
    assert first["video"] is None and first["thumb"], first
    goal = parse_goal(first["text"])
    assert goal, "الهدف الأول ما اتقراش"
    assert goal["minute"] == 19 and goal["minute_label"] == "19", goal
    assert goal["goal_no"] == 1, goal
    assert goal["scoring_team"] == "الأهلي" and goal["opponent"] == "الاتفاق", goal
    assert (goal["score_home"], goal["score_away"]) == (1, 0), goal
    assert goal["player_ar"] == "ماتيوس غونسالفيس", goal
    assert goal["assist_ar"] == "زكريا هوساوي", goal

    second = parse_goal(posts[1]["text"])
    assert second and second["minute_label"] == "45+1", second
    assert second["scoring_team"] == "الاتفاق" and second["score_away"] == 2, second
    assert posts[1]["video"].endswith("y=1"), posts[1]["video"]
    assert classify(posts[1]["text"]) == "goal"

    ended = parse_result(posts[2]["text"])
    assert ended == {"home_ar": "الأهلي", "away_ar": "الاتفاق", "score_home": 3, "score_away": 1}, ended
    assert classify(posts[2]["text"]) == "result"
    assert classify(posts[3]["text"]) == "lineup"
    assert classify(posts[4]["text"]) == "channel"

    lineup = parse_lineup(posts[3]["text"], set())
    assert lineup and len(lineup["players"]) >= 5, lineup
    chans = parse_channel_post(posts[4]["text"])
    assert chans["satellite"] and chans["frequencies"], chans

    key_a, base_a = clip_key("الأهلي", "الاتفاق", "19", "ماتيوس غونسالفيس")
    key_b, base_b = clip_key("الاهلي", "الاتفاق", "19", "ماتيوس غونسالفيس")
    assert key_a == key_b and base_a == base_b, (key_a, key_b)
    key_unknown, base_unknown = clip_key("الأهلي", "الاتفاق", "19", None)
    assert base_unknown == base_a, (key_unknown, base_unknown)  # الأساس هو اللي بيوحّد
    print("self-test: كله تمام — الهدف، النتيجة، التشكيل، القناة، ومفتاح التوحيد")
    return 0


if __name__ == "__main__":
    sys.exit(main())
