#!/usr/bin/env python3
"""collect_livefeed.py - القناة والمنصة والمعلّق والأقمار لكل مباراة من live-feed.net.

المصدر: https://live-feed.net/tv-guide (وصفحته العربية https://live-feed.net/tv-guide?lang=ar)
كل صف في الجدول فيه: البطولة (إنجليزي وعربي)، الفريقين (إنجليزي وعربي)، الميعاد،
القناة الناقلة، المنصة اللي بتبث أونلاين، المعلّق بالعربي، والأقمار والترددات.

قواعد ثابتة:
- الميعاد في الصفحة بيتعرض بتوقيت السيرفر (serverOffset اللي في الجافاسكريبت، +3)،
  فبنتحوّل منه لتوقيت القاهرة دايماً، مش بناخد النص المعروض.
- المطابقة بتاريخ القاهرة + الفريقين (عربي وإنجليزي)، والتخمين ممنوع: صفر مطابقة
  أو أكتر من مطابقة = null والسبب بيتسجّل في التقرير.
- كل قيمة بتتكتب بس لو الحقل فاضي، عشان ما نضيّعش قيمة عربية جاية من يلا كورة/كووورة.

المخرجات: channel / channel_en / channel_ar / platform / platform_ar /
commentator / commentator_ar / satellites[] في fixtures.json وmatches.json،
كاش docs/data/commentators.json، وتقرير docs/data/livefeed_report.json.

مفيش أي كتابة على app/ — الشغل هنا على scripts/ وdocs/data/ بس.
"""

from __future__ import annotations

import argparse
import datetime as dt
import html as html_lib
import json
import pathlib
import re
import sys
import urllib.error

try:  # Python 3.9+
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None  # type: ignore[assignment]

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, fetch, now_cairo, parse_iso, write_json  # noqa: E402
from collect_source_channels import has_arabic, local_kickoff, norm_ar, norm_la  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
MATCHES_PATH = DATA_DIR / "matches.json"
CACHE_PATH = DATA_DIR / "commentators.json"
REPORT_PATH = DATA_DIR / "livefeed_report.json"

PAGE_URL = "https://live-feed.net/tv-guide"
PAGE_URL_AR = "https://live-feed.net/tv-guide?lang=ar"
YSSCORE_URLS = ("https://ysscore.com", "https://ysscore.com/matches")

CAIRO_NAME = "Africa/Cairo"
CAIRO_FALLBACK = dt.timezone(dt.timedelta(hours=2))

DEFAULT_SERVER_OFFSET = 3.0        # اللي الصفحة نفسها بتقوله؛ لو ما اتقريش بنفترضه
DATE_TOLERANCE = dt.timedelta(hours=3)   # الفرق المسموح بين ميعاد الصف والمباراة

# أسماء قنوات ومنصات: الإنجليزي اللي الموقع بيكتبه -> الاسم اللي التطبيق بيعرضه
CHANNEL_AR = {
    "thmanyah 1": "ثمانية 1",
    "thmanyah 2": "ثمانية 2",
    "thmanyah 3": "ثمانية 3",
    "mbc shahid": "شاهد",
    "mbc action": "MBC Action",
    "bein sport 1": "beIN SPORTS 1",
    "bein sport 2": "beIN SPORTS 2",
    "bein sport 3": "beIN SPORTS 3",
    "bein sport 4": "beIN SPORTS 4",
    "bein sport 5": "beIN SPORTS 5",
    "bein sport 6": "beIN SPORTS 6",
    "bein sport 7": "beIN SPORTS 7",
    "bein sport 8": "beIN SPORTS 8",
    "bein sport 9": "beIN SPORTS 9",
    "bein sport premium 1": "beIN SPORTS Premium 1",
    "bein sport premium 2": "beIN SPORTS Premium 2",
    "bein sport premium 3": "beIN SPORTS Premium 3",
    "on sport 1": "ON Sport",
    "on sport 2": "ON Sport 2",
    "on sport max": "ON Sport MAX",
    "ssc 1": "SSC 1",
    "ssc 2": "SSC 2",
    "ssc 3": "SSC 3",
    "ssc 4": "SSC 4",
    "ssc 5": "SSC 5",
    "ssc extra 1": "SSC Extra 1",
    "ssc extra 2": "SSC Extra 2",
    "ssc extra 3": "SSC Extra 3",
    "ad sport 1": "أبوظبي الرياضية 1",
    "ad sport 2": "أبوظبي الرياضية 2",
    "dubai sport 1": "دبي الرياضية 1",
    "dubai sport 2": "دبي الرياضية 2",
    "sharjah sport": "الشارقة الرياضية",
    "alkass one": "الكأس One",
    "alkass two": "الكأس Two",
}

# المنصات (البث الأونلاين) -> العربي
PLATFORM_AR = {
    "thmanyah app": "منصة ثمانية",
    "thmanyah": "منصة ثمانية",
    "mbc shahid": "منصة شاهد",
    "shahid": "منصة شاهد",
    "tod": "منصة TOD",
    "tod tv": "منصة TOD",
    "stc": "منصة stc",
    "starzplay": "منصة ستارز بلاي",
    "ssc": "منصة SSC",
    "beIN connect": "beIN CONNECT",
}

# أسماء فرق الموقع مختلفة عن 365scores: بنوحّدها قبل المقارنة (نص مفرد، مفيش تخمين)
TEAM_ALIASES = {
    "el gounah": "el gouna",
    "abo qir semad": "abu qir fertilizers",
    "abo qir": "abu qir fertilizers",
    "abu qir": "abu qir fertilizers",
    "canal": "el qanah",
    "el canal": "el qanah",
    "man city": "manchester city",
    "man utd": "manchester united",
    "man united": "manchester united",
    "inter": "inter milan",
    "bayern": "bayern munich",
    "psg": "paris saint germain",
    "spurs": "tottenham",
    "wolves": "wolverhampton",
    "brighton": "brighton hove albion",
    "west ham": "west ham united",
    "newcastle": "newcastle united",
    "leicester": "leicester city",
    "nottm forest": "nottingham forest",
    "sheffield utd": "sheffield united",
    "real madrid cf": "real madrid",
    "barca": "barcelona",
    "atletico": "atletico madrid",
    "atleti": "atletico madrid",
}

STOP_TOKENS = {
    "al", "el", "the", "fc", "cf", "sc", "ac", "as", "ca", "cd", "club", "sport",
    "sports", "sporting", "team", "de", "of", "and",
}

ARTICLE_RE = re.compile(r'<article class="sch-match[^"]*"(.*?)</article>', re.S)
ARTICLE_ATTR_RE = re.compile(r'data-(server-date|server-time|server-next-day|league-title|'
                             r'league-title-ar|sats|full-channels)="([^"]*)"', re.S)
TEAM_RE = re.compile(r'<span class="sch-i18n-name" data-i18n-en="([^"]*)" data-i18n-ar="([^"]*)">')

CH_NAME_RE = re.compile(r'<div class="sch-ch-name"><strong>(.*?)</strong>', re.S)
CH_COMMENT_RE = re.compile(r'<div class="sch-ch-commentator">(.*?)</div>', re.S)
CH_SAT_RE = re.compile(r'<div class="sch-ch-sat-name">(.*?)</div>', re.S)
CH_TP_RE = re.compile(r'<span class="sch-ch-tp">(.*?)</span>', re.S)
CH_ONLINE_RE = re.compile(r'class="sch-ch-online"', re.S)
SERVER_OFFSET_RE = re.compile(r"const\s+serverOffset\s*=\s*(-?\d+(?:\.\d+)?)\s*;")
PAGE_DATE_RE = re.compile(r'data-server-date-value="([^"]+)"')
EMOJI_RE = re.compile("[\U0001F300-\U0001FAFF\u2600-\u27bf]+")


# ---------------------------------------------------------------- helpers


def text_of(raw: str | None) -> str:
    if not raw:
        return ""
    text = html_lib.unescape(raw)
    text = re.sub(r"<[^>]+>", " ", text)
    text = text.replace("\u200f", "").replace("\u200e", "")
    text = re.sub(r"[ \t\u00a0]+", " ", text)
    return text.strip()


def clean_name(raw: str | None) -> str | None:
    """اسم قناة/منصة/معلق من غير الإيموجي والمسافات الزيادة."""
    text = EMOJI_RE.sub(" ", text_of(raw))
    text = re.sub(r"\s+", " ", text).strip(" -|")
    return text or None


def is_nav_label(value) -> bool:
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


def cairo_zone():
    if ZoneInfo is None:
        return CAIRO_FALLBACK
    try:
        return ZoneInfo(CAIRO_NAME)
    except Exception:  # pragma: no cover - tzdata ناقصة
        return CAIRO_FALLBACK


CAIRO = cairo_zone()


def server_offset(page: str) -> float:
    found = SERVER_OFFSET_RE.search(page)
    if not found:
        return DEFAULT_SERVER_OFFSET
    try:
        return float(found.group(1))
    except ValueError:
        return DEFAULT_SERVER_OFFSET


def kickoff_cairo(day: str, clock: str, offset: float) -> dt.datetime | None:
    """وقت السيرفر (بإزاحة offset) -> توقيت القاهرة."""
    try:
        wall = dt.datetime.fromisoformat(f"{day}T{clock}")
    except ValueError:
        return None
    return (wall - dt.timedelta(hours=offset)).replace(tzinfo=dt.timezone.utc).astimezone(CAIRO)


def norm_free(value: str | None, arabic: bool | None = None) -> str:
    if not value:
        return ""
    is_ar = has_arabic(value) if arabic is None else arabic
    return norm_ar(value) if is_ar else norm_la(value)


def name_key(value: str | None) -> str:
    """اسم موحّد بعد الاختصارات (Manchester City = Man City) — على النص كله."""
    if not value:
        return ""
    key = norm_free(value, has_arabic(value))
    return TEAM_ALIASES.get(key, key)


def tokens_of(value: str | None, aliased: bool = False) -> set[str]:
    if not value:
        return set()
    is_ar = has_arabic(value)
    words = (name_key(value) if aliased else norm_free(value, is_ar)).split()
    keep = set()
    for word in words:
        if not is_ar and word in STOP_TOKENS:
            continue
        if is_ar and word in {"فريق", "نادي"}:
            continue
        keep.add(word)
    return keep


def team_tokens(value: str | None) -> set[str]:
    """توكنز اسم فريق بعد توحيد الاختصارات (Manchester City = Man City)."""
    if not value:
        return set()
    return tokens_of(value, aliased=True)


def one_name_matches(guide_name: str | None, fixture_name: str | None) -> bool:
    """اسم واحد من الصف والاسم المقابل في المباراة — من غير تخمين."""
    if not guide_name or not fixture_name:
        return False
    if has_arabic(guide_name) != has_arabic(fixture_name):
        return False  # العربي بيتقارن بالعربي والإنجليزي بالإنجليزي
    left, right = team_tokens(guide_name), team_tokens(fixture_name)
    if not left or not right:
        return False
    if left == right:
        return True
    if left <= right or right <= left:
        shared = left & right
        if shared and sum(len(word) for word in shared) >= 4:
            return True
    return False


def side_matches(row: dict, match: dict, row_side: str, match_side: str) -> bool:
    """الفريق بيتطابق بالعربي أو بالإنجليزي — واحد منهم كفاية."""
    return one_name_matches(row.get(row_side), match.get(match_side)) or one_name_matches(
        row.get(f"{row_side}_ar"), match.get(f"{match_side}_ar")
    )


def row_matches_fixture(row: dict, match: dict) -> str | None:
    """'same' أو 'swapped' أو None — الفريقين لازم يتطابقوا، وممنوع التخمين."""
    home_hit = side_matches(row, match, "home", "home") and side_matches(row, match, "away", "away")
    swapped_hit = side_matches(row, match, "home", "away") and side_matches(row, match, "away", "home")
    if home_hit and not swapped_hit:
        return "same"
    if swapped_hit and not home_hit:
        return "swapped"
    if home_hit and swapped_hit:
        return "same"  # نفس الاسمين على الجهتين (نادر جدًا) — الميعاد اللي بيحسم
    return None


# ---------------------------------------------------------------- parsing


def parse_rows(page: str) -> tuple[list[dict], float]:
    """كل صفوف جدول اليوم من HTML الصفحة."""
    offset = server_offset(page)
    rows: list[dict] = []
    for body in ARTICLE_RE.findall(page):
        attrs = {key: html_lib.unescape(value) for key, value in ARTICLE_ATTR_RE.findall(body)}
        teams = TEAM_RE.findall(body)
        if len(teams) < 2:
            continue
        day = attrs.get("server-date")
        clock = attrs.get("server-time")
        if not day or not clock:
            continue
        kickoff = kickoff_cairo(day, clock, offset)
        if kickoff is None:
            continue
        channels: list[dict] = []
        for chunk in body.split('<div class="sch-ch-row">')[1:]:
            name = clean_name(CH_NAME_RE.search(chunk).group(1)) if CH_NAME_RE.search(chunk) else None
            if not name or is_nav_label(name):
                continue
            online = bool(CH_ONLINE_RE.search(chunk))
            sats = [clean_name(item) for item in CH_SAT_RE.findall(chunk)]
            tps = [clean_name(item) for item in CH_TP_RE.findall(chunk)]
            satellites = [
                {"sat": sats[index] if index < len(sats) else None,
                 "tp": tps[index] if index < len(tps) else None}
                for index in range(max(len(sats), len(tps)))
            ]
            comment = CH_COMMENT_RE.search(chunk)
            channels.append(
                {
                    "name": name,
                    "online": online,
                    "satellites": [item for item in satellites if item.get("sat") or item.get("tp")],
                    "commentator": clean_name(comment.group(1)) if comment else None,
                }
            )
        full = parse_full_channels(attrs.get("full-channels"))
        if len(full) > len(channels):
            channels = full
        rows.append(
            {
                "home": text_of(teams[0][0]),
                "home_ar": text_of(teams[0][1]),
                "away": text_of(teams[1][0]),
                "away_ar": text_of(teams[1][1]),
                "league": attrs.get("league-title"),
                "league_ar": attrs.get("league-title-ar"),
                "kickoff": kickoff.isoformat(),
                "kickoff_cairo": kickoff.strftime("%Y-%m-%d %H:%M"),
                "server_date": day,
                "server_time": clock,
                "next_day": attrs.get("server-next-day") == "1",
                "sats": [item for item in (attrs.get("sats") or "").split() if item],
                "channels": channels,
            }
        )
    return rows, offset


def parse_full_channels(raw):
    if not raw:
        return []
    text = html_lib.unescape(raw).strip()
    if not text:
        return []
    try:
        data = json.loads(text)
    except Exception:
        data = None
    if isinstance(data, dict):
        data = data.get("channels") or data.get("items") or None
    out = []
    if isinstance(data, list):
        for entry in data:
            if isinstance(entry, str):
                name = clean_name(entry)
                if name and not is_nav_label(name):
                    out.append({"name": name, "online": False, "satellites": [], "commentator": None})
                continue
            if not isinstance(entry, dict):
                continue
            name = clean_name(text_of(entry.get("name") or entry.get("channel") or entry.get("channel_name") or ""))
            if not name or is_nav_label(name):
                continue
            sats = []
            raw_sats = entry.get("satellites") or []
            if isinstance(raw_sats, list):
                for sat in raw_sats:
                    if isinstance(sat, dict):
                        sname = clean_name(sat.get("sat") or sat.get("satellite") or sat.get("name"))
                        tp = clean_name(sat.get("tp") or sat.get("transponder") or sat.get("frequency_text"))
                        if not tp and sat.get("frequency"):
                            tp = " ".join(str(x) for x in [sat.get("frequency"), sat.get("polarity"), sat.get("symbol_rate")] if x)
                        sats.append({"sat": sname, "tp": tp})
                    elif isinstance(sat, str):
                        sats.append({"sat": clean_name(sat), "tp": None})
            if not sats:
                sat = clean_name(entry.get("sat") or entry.get("satellite"))
                tp = clean_name(entry.get("tp") or entry.get("transponder"))
                if sat or tp:
                    sats.append({"sat": sat, "tp": tp})
            out.append({"name": name, "online": bool(entry.get("online")) or bool(entry.get("is_online")) or is_platform({"name": name, "online": bool(entry.get("online"))}), "satellites": [x for x in sats if x.get("sat") or x.get("tp")], "commentator": clean_name(entry.get("commentator") or entry.get("commentator_ar"))})
        return out
    if chr(10) in text:
        for line in text.splitlines():
            name = clean_name(line)
            if name:
                out.append({"name": name, "online": False, "satellites": [], "commentator": None})
    return out


def is_platform(channel: dict) -> bool:
    name = norm_la(channel.get("name"))
    if channel.get("online"):
        return True
    return "app" in name or "منصه" in norm_ar(channel.get("name")) or "online" in name


def bare_name(name: str | None) -> str | None:
    """MBC Shahid منصة شاهد -> MBC Shahid (الاسم اللاتيني بس)."""
    if not name:
        return None
    latin = re.split(r"\s+منصة\s+", name)[0].strip()
    return latin or name


def channel_ar_for(name: str | None) -> str | None:
    if not name:
        return None
    key = norm_la(name)
    if key in CHANNEL_AR:
        return CHANNEL_AR[key]
    if has_arabic(name):
        return name
    return None


def platform_ar_for(name: str | None) -> str | None:
    if not name:
        return None
    key = norm_la(name)
    if key in PLATFORM_AR:
        return PLATFORM_AR[key]
    if has_arabic(name):
        # "Thmanyah App منصة ثمانية" -> "منصة ثمانية"
        ar = norm_ar(name)
        if "منصه" in ar:
            return name[name.find("منصة"):].strip() if "منصة" in name else name
        return name
    return None


def fields_from_row(row: dict) -> dict:
    """القناة والمنصة والمعلق والأقمار من صف واحد."""
    channels = row.get("channels") or []
    telly = [item for item in channels if not is_platform(item)]
    apps = [item for item in channels if is_platform(item)]
    primary = telly[0] if telly else (apps[0] if apps else None)
    app = apps[0] if apps else None

    satellites: list[dict] = []
    for item in channels:
        for sat in item.get("satellites") or []:
            if sat not in satellites:
                satellites.append(sat)

    names: list[str] = []
    for item in channels:
        name = item.get("commentator")
        if name and name not in names:
            names.append(name)

    channel_name = bare_name(primary.get("name")) if primary else None
    platform_name = bare_name(app.get("name")) if app else None
    platform_ar = platform_ar_for(app.get("name")) if app else None
    channel_ar = channel_ar_for(channel_name)
    if not channel_ar and not telly and platform_ar:
        channel_ar = platform_ar  # المباراة على منصة بس: اللي يتعرض هو المنصة
    full_channels = []
    for item in channels:
        name = item.get("name")
        if not name:
            continue
        bare = bare_name(name)
        online = bool(item.get("online")) or is_platform(item)
        full_channels.append({
            "name": bare or name,
            "name_raw": name,
            "name_ar": channel_ar_for(bare) or (platform_ar_for(name) if online else None),
            "name_en": bare,
            "online": online,
            "commentator": item.get("commentator"),
            "satellites": item.get("satellites") or [],
        })
    return {
        "channel_en": channel_name,
        "channel_ar": channel_ar,
        "platform": platform_name,
        "platform_ar": platform_ar,
        "commentator": names[0] if names else None,
        "commentators": names,
        "satellites": satellites,
        "livefeed_channels": full_channels,
    }


# ---------------------------------------------------------------- probes


def probe_ysscore() -> dict:
    """ysscore.com: هل بيقرا ولا 403/حجب؟ بيتسجّل في التقرير ومش بيعطّل التشغيل."""
    last: dict = {"url": YSSCORE_URLS[0], "status": "error", "http": None, "note": "مفيش رد"}
    for url in YSSCORE_URLS:
        try:
            page = fetch(url, timeout=20)
        except urllib.error.HTTPError as error:
            return {"url": url, "status": "blocked", "http": error.code,
                    "note": f"رد {error.code} — مفيش قراءة"}
        except (urllib.error.URLError, OSError, ValueError) as error:
            last = {"url": url, "status": "error", "http": None, "note": str(error)[:200]}
            continue
        hints = any(word in page.lower() for word in ("معلق", "commentator", "مباريات", "matches"))
        return {"url": url, "status": "ok" if hints else "ok_no_hints", "http": 200,
                "note": f"{len(page)} بايت" + ("" if hints else " — مفيش أثر لصفحة معلقين")}
    return last


# ---------------------------------------------------------------- matching


def match_rows(rows: list[dict], fixtures: list[dict]) -> tuple[list[dict], list[dict]]:
    """يرجّع (المطابقات، المرفوضات) — كل مباراة على الأكثر مرة واحدة."""
    accepted: list[dict] = []
    rejected: list[dict] = []
    used: set[int] = set()

    for row in rows:
        stamp = parse_iso(row["kickoff"])
        if stamp is None:
            rejected.append({"row": row, "reason": "bad_time"})
            continue
        row_date = stamp.astimezone(CAIRO).date()
        candidates: list[tuple[int, str, int]] = []
        for index, match in enumerate(fixtures):
            kickoff = local_kickoff(match)
            if kickoff is None:
                continue
            if abs(kickoff.date() - row_date).days > 1:
                continue
            orientation = row_matches_fixture(row, match)
            if orientation is None:
                continue
            gap = abs(int((kickoff - stamp.astimezone(CAIRO)).total_seconds() / 60))
            candidates.append((index, orientation, gap))

        # الميعاد بيحسم بين مرشحين بنفس اليوم: الفرق لازم يكون في حدود التسامح
        near = [item for item in candidates if item[2] <= int(DATE_TOLERANCE.total_seconds() / 60)]
        pool = near or candidates

        if not pool:
            rejected.append({"row": row, "reason": "no_team_match"})
            continue
        open_pool = [item for item in pool if item[0] not in used]
        if not open_pool:
            rejected.append({"row": row, "reason": "already_matched_other_row",
                             "candidates": [fixtures[item[0]].get("game_id") for item in pool]})
            continue
        if len(open_pool) > 1:
            rejected.append(
                {
                    "row": row,
                    "reason": "ambiguous",
                    "candidates": [
                        {
                            "game_id": fixtures[index].get("game_id"),
                            "match": f"{fixtures[index].get('home')} x {fixtures[index].get('away')}",
                            "kickoff": fixtures[index].get("kickoff"),
                            "minute_gap": gap,
                        }
                        for index, _, gap in open_pool
                    ],
                }
            )
            continue
        index, orientation, gap = open_pool[0]
        if near:
            used.add(index)
        accepted.append({"row": row, "index": index, "orientation": orientation,
                         "minute_gap": gap, "fields": fields_from_row(row)})
    return accepted, rejected


def future_rows(rows: list[dict], fixtures: list[dict]) -> list[dict]:
    """صفوف الموقع اللي بتخص أيام تانية — للتقارير بس (الصفحة بتنشر اليوم بس)."""
    dates: dict[str, int] = {}
    for row in rows:
        dates[row.get("server_date") or "?"] = dates.get(row.get("server_date") or "?", 0) + 1
    return [{"server_date": day, "rows": count} for day, count in sorted(dates.items())]


# ---------------------------------------------------------------- writing


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def apply_fields(entry: dict, fields: dict, source: str, proof: str, fetched_at: str) -> list[str]:
    """يكتب الحقول الفاضية بس (مفيش استبدال لقيمة موجودة) ويرجّع اللي اتكتب."""
    written: list[str] = []
    channel_en = fields.get("channel_en")
    channel_ar = fields.get("channel_ar")
    platform = fields.get("platform")
    platform_ar = fields.get("platform_ar")
    commentator = fields.get("commentator")

    if not entry.get("channel"):
        value = channel_ar or channel_en
        if value:
            entry["channel"] = value
            written.append("channel")
    if not entry.get("channel_ar") and channel_ar:
        entry["channel_ar"] = channel_ar
        written.append("channel_ar")
    if not entry.get("channel_en") and channel_en:
        entry["channel_en"] = channel_en
        written.append("channel_en")
    if not entry.get("platform") and platform:
        entry["platform"] = platform
        written.append("platform")
    if not entry.get("platform_ar") and platform_ar:
        entry["platform_ar"] = platform_ar
        written.append("platform_ar")
    if not entry.get("commentator") and commentator:
        entry["commentator"] = commentator
        written.append("commentator")
    if not entry.get("commentator_ar") and commentator:
        entry["commentator_ar"] = commentator
        written.append("commentator_ar")
    if fields.get("satellites") and not entry.get("satellites"):
        entry["satellites"] = fields["satellites"]
        written.append("satellites")
    live_channels = fields.get("livefeed_channels")
    if isinstance(live_channels, list) and live_channels:
        entry["livefeed_channels"] = live_channels
        entry["livefeed_channels_count"] = len(live_channels)
        written.append("livefeed_channels")
    if written:
        entry.setdefault("livefeed", {})["source"] = source
        if proof:
            entry["livefeed"]["proof"] = proof
        entry["livefeed"]["fetched_at"] = fetched_at
    return written


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--html", help="HTML محفوظ للاختبار بدل الشبكة")
    parser.add_argument("--url", default=PAGE_URL)
    args = parser.parse_args()

    now = now_cairo()
    fixtures_payload = load_json(FIXTURES_PATH, None)
    if not isinstance(fixtures_payload, dict) or not isinstance(fixtures_payload.get("matches"), list):
        print("fixtures.json مش موجود أو شكله غلط — مفيش حاجة تتكتب")
        return 1
    fixtures: list[dict] = fixtures_payload["matches"]
    total = len(fixtures)
    before = {
        "channel": sum(1 for match in fixtures if match.get("channel")),
        "commentator": sum(1 for match in fixtures if match.get("commentator") or match.get("commentator_ar")),
        "platform": sum(1 for match in fixtures if match.get("platform")),
        "satellites": sum(1 for match in fixtures if match.get("satellites")),
    }

    # 1) الصفحة: الأساسية، وبعدها العربي لو الأساسية ما جابتش صفوف
    page = ""
    page_used = args.url
    if args.html:
        page = pathlib.Path(args.html).read_text(encoding="utf-8", errors="replace")
        page_used = f"file:{args.html}"
    else:
        for url in (args.url, PAGE_URL_AR):
            try:
                page = fetch(url, timeout=45)
            except (urllib.error.URLError, OSError, ValueError) as error:
                print(f"  {url}: مفيش رد ({error})")
                continue
            if ARTICLE_RE.search(page):
                page_used = url
                break
            print(f"  {url}: الصفحة رجعت من غير صفوف مباريات")
    if not page:
        print("الصفحة ما اتقريتش — مفيش كتابة")
        return 1

    rows, offset = parse_rows(page)
    page_date = PAGE_DATE_RE.search(page)
    print(f"live-feed: {len(rows)} صف، إزاحة السيرفر +{offset:g}، تاريخ الصفحة {page_date.group(1) if page_date else '?'}")

    # 2) الكاش: قيم اتجمعت في تشغيلات سابقة (المباريات اللي مش في جدول النهاردة)
    cache = load_json(CACHE_PATH, None)
    entries = cache.get("entries") if isinstance(cache, dict) else None
    if not isinstance(entries, dict):
        entries = {}
    cached_written = 0
    for match in fixtures:
        key = str(match.get("game_id")) if match.get("game_id") else None
        if not key or key not in entries:
            continue
        saved = entries[key]
        written = apply_fields(
            match,
            {
                "channel_en": saved.get("channel_en"),
                "channel_ar": saved.get("channel_ar"),
                "platform": saved.get("platform"),
                "platform_ar": saved.get("platform_ar"),
                "commentator": saved.get("commentator"),
                "satellites": saved.get("satellites"),
                "livefeed_channels": saved.get("livefeed_channels"),
            },
            "live-feed.net/tv-guide",
            saved.get("proof"),
            saved.get("fetched_at") or "",
        )
        if written:
            cached_written += 1

    # 3) مطابقة صفوف النهاردة
    accepted, rejected = match_rows(rows, fixtures)
    added = {"channel": 0, "commentator": 0, "platform": 0, "satellites": 0, "channel_ar": 0,
             "channel_en": 0, "platform_ar": 0, "commentator_ar": 0}
    matched_entries: list[dict] = []
    for item in accepted:
        row = item["row"]
        match = fixtures[item["index"]]
        fields = item["fields"]
        proof = f"{row.get('home')} x {row.get('away')} — {row.get('kickoff_cairo')} القاهرة"
        written = apply_fields(match, fields, "live-feed.net/tv-guide", proof, now.isoformat())
        for field in written:
            added[field] = added.get(field, 0) + 1
        key = str(match.get("game_id")) if match.get("game_id") else (
            f"{row.get('kickoff_cairo')}|{norm_free(row.get('home'))}|{norm_free(row.get('away'))}"
        )
        entries[key] = {
            "channel_en": fields.get("channel_en"),
            "channel_ar": fields.get("channel_ar"),
            "platform": fields.get("platform"),
            "platform_ar": fields.get("platform_ar"),
            "commentator": fields.get("commentator"),
            "satellites": fields.get("satellites"),
            "livefeed_channels": fields.get("livefeed_channels"),
            "league": row.get("league"),
            "league_ar": row.get("league_ar"),
            "kickoff": row.get("kickoff"),
            "home": row.get("home"),
            "away": row.get("away"),
            "orientation": item["orientation"],
            "minute_gap": item["minute_gap"],
            "proof": proof,
            "fetched_at": now.isoformat(),
        }
        matched_entries.append(
            {
                "game_id": match.get("game_id"),
                "match": f"{match.get('home')} x {match.get('away')}",
                "kickoff": match.get("kickoff"),
                "livefeed_row": f"{row.get('home')} x {row.get('away')} {row.get('kickoff_cairo')}",
                "orientation": item["orientation"],
                "minute_gap": item["minute_gap"],
                "channel": fields.get("channel_en"),
                "channel_ar": fields.get("channel_ar"),
                "platform": fields.get("platform"),
                "platform_ar": fields.get("platform_ar"),
                "commentator": fields.get("commentator"),
                "satellites": fields.get("satellites"),
                "channels_count": len(fields.get("livefeed_channels") or []),
                "written": written,
            }
        )

    for match in fixtures:
        if not match.get("commentator") and match.get("commentator_ar"):
            match["commentator"] = match["commentator_ar"]

    write_json(FIXTURES_PATH, fixtures_payload)

    # 4) matches.json: الكروت المتابعة (بالميعاد + الأسماء)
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
            wrote = False
            for field in ("channel", "channel_ar", "platform", "platform_ar", "commentator",
                          "commentator_ar", "satellites"):
                if source.get(field) and not card.get(field):
                    card[field] = source[field]
                    wrote = True
            if wrote:
                card_hits += 1
        write_json(MATCHES_PATH, cards)
    else:
        print("matches.json مش موجود — تخطي")

    # 5) الكاش والتقرير
    write_json(
        CACHE_PATH,
        {
            "updated_at": now.isoformat(),
            "note": "قنوات ومنصات ومعلقي live-feed.net لكل مباراة اتطابقت — الكاش بيفضل بعد ما fixtures.json يتبني من جديد",
            "source": PAGE_URL,
            "entries": entries,
        },
    )

    after = {
        "channel": sum(1 for match in fixtures if match.get("channel")),
        "commentator": sum(1 for match in fixtures if match.get("commentator") or match.get("commentator_ar")),
        "platform": sum(1 for match in fixtures if match.get("platform")),
        "satellites": sum(1 for match in fixtures if match.get("satellites")),
        "channel_ar": sum(1 for match in fixtures if match.get("channel_ar")),
        "platform_ar": sum(1 for match in fixtures if match.get("platform_ar")),
        "commentator_ar": sum(1 for match in fixtures if match.get("commentator_ar")),
    }
    reasons: dict[str, int] = {}
    for item in rejected:
        reasons[item["reason"]] = reasons.get(item["reason"], 0) + 1
    ysscore = probe_ysscore()
    report = {
        "updated_at": now.isoformat(),
        "page": page_used,
        "page_date": page_date.group(1) if page_date else None,
        "server_offset_hours": offset,
        "rows_today": len(rows),
        "rows_by_date": future_rows(rows, fixtures),
        "matched_rows": len(accepted),
        "rejected_rows": len(rejected),
        "rejected_by_reason": reasons,
        "matches_total": total,
        "with_commentator_before": before["commentator"],
        "with_commentator_after": after["commentator"],
        "with_channel_before": before["channel"],
        "with_channel_after": after["channel"],
        "with_channel_ar": after["channel_ar"],
        "with_platform_after": after["platform"],
        "with_platform_ar": after["platform_ar"],
        "with_satellites_after": after["satellites"],
        "with_commentator_ar": after["commentator_ar"],
        "added_this_run": added,
        "cache_entries": len(entries),
        "fixtures_filled_from_cache": cached_written,
        "matches_json_cards_linked": card_hits,
        "ysscore": ysscore,
        "matched": matched_entries,
        "rejected": [
            {
                "row": f"{item['row'].get('home')} x {item['row'].get('away')}",
                "league": item["row"].get("league"),
                "kickoff_cairo": item["row"].get("kickoff_cairo"),
                "reason": item["reason"],
                "candidates": item.get("candidates"),
            }
            for item in rejected
        ],
        "note": "الصفحة بتنشر جدول اليوم بس — أي مباراة بتاخد بياناتها يومها والكاش بيحفظها بعد كده",
    }
    write_json(REPORT_PATH, report)

    print(
        f"معلق: {before['commentator']} -> {after['commentator']}/{total} | "
        f"قناة: {before['channel']} -> {after['channel']} | "
        f"منصة: {after['platform']} | أقمار: {after['satellites']} | "
        f"صفوف مطابقة {len(accepted)}/{len(rows)} | ysscore: {ysscore.get('status')}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
