#!/usr/bin/env python3
"""FotMob: التشكيلات والحكم والملعب والقنوات لكل مباراة في fixtures.json.

المصادر (نفس اللي بعتها صاحب المشروع):
  /api/matches?date=YYYYMMDD       مباريات اليوم كاملة
  /api/matchDetails?matchId=XXX    التشكيل + الحكم + الملعب + الحضور + القنوات + VAR
  /api/tvlistings?countryCode=EG   قنوات مصر

من ديسمبر 2026 فوتموب بقت ترفض مسارات /api/data/* من غير توقيع: الـJS بتاعها
بيحسب هيدر x-mas من (url + code + foo) + سر، والتوقيع ده بنعمله هنا بنفس الطريقة
اللي في الـbundle (بنقرا الـfoo والسر من _app-*.js). ولو التوقيع فشل بنبعت
الطلب من غير توقيع كمان، وكل محاولة بتتسجل في التقرير بالحرف: HTTP status وأول
300 حرف من الرد — عشان يبان إيه اللي رجّع بالظبط لو رفض (401/403/429).

قواعد:
  - ممنوع التخمين: المطابقة بالتاريخ (بتوقيت القاهرة) + اسمي الفريقين، ومش
    بتتقبل غير لما يكون فيه مرشح واحد بس. كل زوج مطابق بيتكتب في التقرير.
  - ممنوع اختراع حقل: اللي فوتموب مش بيرجعه بيتكتب null.
  - تعريب أسماء اللاعبين من قاموس scripts/player_names.py، والملاعب من
    scripts/venue_names.py، والحكام بس من أسماء عربية شافها المشروع قبل كده في
    docs/data/officials.json.
  - لو المصدر فشل تمامًا: مفيش كتابة على fixtures.json — البيانات القديمة تفضل
    زي ما هي، والتقرير بيقول اللي حصل.
"""

from __future__ import annotations

import base64
import datetime as dt
import hashlib
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, now_cairo, parse_iso, write_json  # noqa: E402
from team_match import find_match  # noqa: E402
from venue_names import venue_name_ar  # noqa: E402

try:  # قاموس أسماء اللاعبين العربي — لو شكله اتغير بنكمل من غيره
    from player_names import player_name_ar as _player_name_ar  # noqa: E402
except Exception:  # noqa: BLE001
    def _player_name_ar(_name):  # type: ignore[no-redef]
        return None


FIXTURES_PATH = DATA_DIR / "fixtures.json"
DETAILS_PATH = DATA_DIR / "fotmob_details.json"
REPORT_PATH = DATA_DIR / "fotmob_report.json"
GAME_DETAILS_PATH = DATA_DIR / "game_details.json"
CHANNELS_PATH = DATA_DIR / "channels.json"
OFFICIALS_PATH = DATA_DIR / "officials.json"

HOME = "https://www.fotmob.com"
UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

DAYS_BACK = 1
DAYS_AHEAD = 7
MAX_DETAILS = 60                 # أقصى عدد matchDetails في التشغيلة
LIVE_REFRESH = dt.timedelta(minutes=40)
FAR_REFRESH = dt.timedelta(hours=3)


# ---------------------------------------------------------------- HTTP


def http_get(url: str, headers: dict | None = None, timeout: int = 30) -> dict:
    """GET خام: بيرجع status + body + headers، ومش بيرمي استثناء."""
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "application/json, text/plain, */*",
            "Accept-Language": "en-US,en;q=0.9,ar;q=0.8",
            "Referer": HOME + "/",
            **(headers or {}),
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            body = response.read()
            return {"status": response.status, "body": body, "url": url, "headers": dict(response.headers)}
    except urllib.error.HTTPError as error:
        try:
            body = error.read() or b""
        except Exception:  # noqa: BLE001
            body = b""
        return {"status": error.code, "body": body, "url": url, "headers": dict(error.headers or {})}
    except Exception as error:  # noqa: BLE001 - مهلة/شبكة
        return {"status": 0, "body": b"", "url": url, "error": str(error), "headers": {}}


def body_head(result: dict, limit: int = 300) -> str:
    raw = result.get("body") or b""
    text = raw[:limit].decode("utf-8", "replace")
    return re.sub(r"\s+", " ", text).strip()


def as_json(result: dict) -> object:
    try:
        return json.loads((result.get("body") or b"").decode("utf-8", "replace"))
    except Exception:  # noqa: BLE001
        return None


# ---------------------------------------------------------------- التوقيع (x-mas)


class Signer:
    """بيبني هيدر x-mas من نفس المادة اللي في _app-*.js — ولو فشل بنكمل من غيره."""

    def __init__(self) -> None:
        self.ready = False
        self.foo: str | None = None
        self.secret: str | None = None
        self.client_suffix: str | None = None
        self.problem: str | None = None
        self.chunk_url: str | None = None

    def load(self) -> None:
        page = http_get(HOME + "/")
        if page["status"] != 200:
            self.problem = f"homepage HTTP {page['status']}"
            return
        html = (page.get("body") or b"").decode("utf-8", "replace")
        chunk = re.search(r'src="([^"]*_next/static/chunks/pages/_app-[^"]+\.js)"', html)
        if not chunk:
            self.problem = f"app chunk مش موجود في الصفحة (طول {len(html)})"
            return
        url = chunk.group(1)
        if url.startswith("/"):
            url = HOME + url
        self.chunk_url = url
        js_result = http_get(url)
        if js_result["status"] != 200:
            self.problem = f"app chunk HTTP {js_result['status']}"
            return
        js = (js_result.get("body") or b"").decode("utf-8", "replace")

        foo = re.search(r'foo:"(production:[^"]+)"', js) or re.search(r'foo:"([^"]{6,})"', js)
        if foo:
            self.foo = foo.group(1)

        backticks = re.findall(r"`((?:[^`\\]|\\.){64,})`", js)
        if backticks:
            self.secret = max(backticks, key=len)

        client = re.search(r'\["fotmob-client"\][^`]*`[^`$]*\$\{[^}]+\}([^`$]+)`', js)
        if client:
            self.client_suffix = client.group(1)

        self.ready = bool(self.foo and self.secret)
        if not self.ready:
            self.problem = f"مادة التوقيع ناقصة (foo={bool(self.foo)} secret={bool(self.secret)})"

    def headers(self, path: str) -> dict:
        if not self.ready:
            return {}
        body = {"url": path, "code": int(time.time() * 1000), "foo": self.foo}
        body_json = json.dumps(body, separators=(",", ":"), ensure_ascii=False)
        signature = hashlib.md5((body_json + self.secret).encode("utf-8")).hexdigest().upper()
        token = json.dumps({"body": body, "signature": signature}, separators=(",", ":"))
        headers = {"x-mas": base64.b64encode(token.encode("utf-8")).decode()}
        if self.client_suffix:
            day = dt.datetime.now(dt.timezone.utc).strftime("%Y%m%d")
            headers["fotmob-client"] = hashlib.md5(
                (day + self.client_suffix).encode("utf-8")
            ).hexdigest().upper()
        return headers


def api_call(signer: Signer, path: str, params: dict, log: list[dict], label: str) -> object:
    """نداء API: موقّع الأول، وبعدين عادي — والمحاولتين بيتسجلوا في التقرير."""
    query = urllib.parse.urlencode(params)
    url = f"{HOME}{path}?{query}"

    if signer.ready:
        signed = http_get(url, signer.headers(f"{path}?{query}"))
        payload = as_json(signed)
        log.append(
            {
                "endpoint": label,
                "attempt": "signed",
                "path": path,
                "params": params,
                "status": signed["status"],
                "json": payload is not None,
                "body_head": body_head(signed, 300 if signed["status"] >= 400 else 120),
            }
        )
        if payload is not None and signed["status"] < 400:
            return payload
        if signed["status"] in (401, 403, 429):
            time.sleep(1.5)

    plain = http_get(url)
    payload = as_json(plain)
    log.append(
        {
            "endpoint": label,
            "attempt": "plain",
            "path": path,
            "params": params,
            "status": plain["status"],
            "json": payload is not None,
            "body_head": body_head(plain),
        }
    )
    if payload is not None and plain["status"] < 400:
        return payload

    # آخر محاولة: المسار القديم من غير /data (اللي بعته صاحب المشروع)
    if path.startswith("/api/data/"):
        legacy = path.replace("/api/data/", "/api/", 1)
        result = http_get(f"{HOME}{legacy}?{query}")
        payload = as_json(result)
        log.append(
            {
                "endpoint": label,
                "attempt": "legacy-path",
                "path": legacy,
                "params": params,
                "status": result["status"],
                "json": payload is not None,
                "body_head": body_head(result),
            }
        )
        if payload is not None and result["status"] < 400:
            return payload
    return None


# ---------------------------------------------------------------- قراءة الملفات


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def walk_matches(node: object, out: list[dict]) -> None:
    """كل عنصر مباراة في رد فوتموب: عنده id وhome/away فيهما name."""
    if isinstance(node, dict):
        home, away = node.get("home"), node.get("away")
        if isinstance(home, dict) and isinstance(away, dict) and home.get("name") and away.get("name"):
            if isinstance(node.get("id"), (int, str)):
                out.append(node)
                return
        for value in node.values():
            walk_matches(value, out)
    elif isinstance(node, list):
        for value in node:
            walk_matches(value, out)


def match_name(side: dict | None) -> str | None:
    if not isinstance(side, dict):
        return None
    for field in ("name", "longName", "shortName"):
        value = side.get(field)
        if isinstance(value, str) and value.strip():
            return value.strip()
    return None


def in_cairo(value: dt.datetime | None, tz) -> dt.datetime | None:
    """الميعاد بتوقيت القاهرة — القيم من غير منطقة بتتحسب القاهرة مش UTC."""
    if value is None:
        return None
    if value.tzinfo is None:
        return value.replace(tzinfo=tz)
    return value.astimezone(tz)


def match_kickoff(node: dict) -> dt.datetime | None:
    status = node.get("status") if isinstance(node.get("status"), dict) else {}
    for raw in (status.get("utcTime"), node.get("utcTime"), node.get("time")):
        parsed = parse_iso(raw) if isinstance(raw, str) else None
        if parsed is not None:
            return parsed
    return None


# ---------------------------------------------------------------- التفاصيل


def first_dict(*values):
    for value in values:
        if isinstance(value, dict):
            return value
    return {}


def clean(value: object) -> str | None:
    if isinstance(value, str) and value.strip():
        return " ".join(value.split())
    return None


def player_entry(item: object) -> dict | None:
    """لاعب واحد من تشكيلة فوتموب — الشكل اتحرك أكتر من مرة فبنقبل الصورتين."""
    if not isinstance(item, dict):
        return None
    person = item.get("player") if isinstance(item.get("player"), dict) else item
    raw_id = person.get("id") or item.get("playerId") or person.get("playerId")
    name = clean(person.get("name")) or clean(person.get("fullName")) or clean(item.get("name"))
    if not name:
        return None
    number = person.get("shirtNumber") or person.get("number") or item.get("shirtNumber")
    position = (
        person.get("position")
        or person.get("positionId")
        or item.get("position")
        or item.get("positionId")
        or item.get("usualPosition")
    )
    grid = item.get("grid") or person.get("grid") or item.get("verticalLayout")
    image = person.get("imageUrl") or person.get("image") or item.get("imageUrl")
    arabic = None
    try:
        arabic = _player_name_ar(name)
    except Exception:  # noqa: BLE001
        arabic = None
    return {
        "player_id": raw_id if isinstance(raw_id, (int, str)) and str(raw_id).isdigit() else None,
        "name": name,
        "name_ar": arabic if isinstance(arabic, str) and arabic.strip() else None,
        "image": image if isinstance(image, str) and image.startswith("http") else None,
        "number": number if isinstance(number, (int, str)) else None,
        "position": position if isinstance(position, (int, str)) else None,
        "grid": clean(grid) if isinstance(grid, str) else grid if isinstance(grid, int) else None,
    }


def side_lineup(side: object) -> tuple[list[dict], list[dict], str | None]:
    """(الأساسي، البدلاء، الخطة) من جهة واحدة في رد فوتموب."""
    if not isinstance(side, dict):
        return [], [], None
    starters: list[dict] = []
    for item in side.get("startXI") or side.get("starters") or []:
        parsed = player_entry(item)
        if parsed:
            starters.append(parsed)
    subs: list[dict] = []
    for item in side.get("subs") or side.get("substitutes") or []:
        parsed = player_entry(item)
        if parsed:
            subs.append(parsed)
    formation = clean(side.get("formation"))
    return starters, subs, formation


def find_var_names(node: object, found: list[str]) -> None:
    """أسماء حكام الفيديو لو المصدر رجعها بأي شكل."""
    if isinstance(node, dict):
        for name, value in node.items():
            lowered = str(name).lower()
            if lowered in ("var", "varreferee", "videoassistantreferee", "var_referee"):
                if isinstance(value, str) and value.strip():
                    found.append(" ".join(value.split()))
                elif isinstance(value, dict):
                    text = clean(value.get("name")) or clean(value.get("text"))
                    if text:
                        found.append(text)
                elif isinstance(value, list):
                    for item in value:
                        if isinstance(item, dict):
                            text = clean(item.get("name"))
                            if text:
                                found.append(text)
                        elif isinstance(item, str) and item.strip():
                            found.append(" ".join(item.split()))
            else:
                find_var_names(value, found)
    elif isinstance(node, list):
        for value in node:
            find_var_names(value, found)


def extract_details(payload: object, referee_ar_lookup) -> dict:
    """كل اللي بناخده من matchDetails — أي حقل مش موجود بيفضل None."""
    data = payload if isinstance(payload, dict) else {}
    content = first_dict(data.get("content"))
    general = first_dict(data.get("general"))
    lineups = first_dict(content.get("lineups"), data.get("lineups"))

    home_side = first_dict(lineups.get("homeTeam"), lineups.get("home"))
    away_side = first_dict(lineups.get("awayTeam"), lineups.get("away"))
    home_start, home_subs, home_formation = side_lineup(home_side)
    away_start, away_subs, away_formation = side_lineup(away_side)

    referee_block = content.get("referee") or data.get("referee")
    referee = None
    if isinstance(referee_block, dict):
        referee = clean(referee_block.get("name")) or clean(referee_block.get("text"))
    elif isinstance(referee_block, str):
        referee = clean(referee_block)

    venue_block = first_dict(content.get("venue"), data.get("venue"), general.get("venue"))
    venue = clean(venue_block.get("name")) or clean(venue_block.get("fullName"))
    attendance = content.get("attendance") or data.get("attendance")
    if not isinstance(attendance, int):
        info_box = first_dict(content.get("infoBox"))
        stadium = first_dict(info_box.get("Stadium"), info_box.get("stadium"))
        raw = stadium.get("Attendance") or stadium.get("attendance")
        attendance = int(raw) if isinstance(raw, int) else int(raw) if isinstance(raw, str) and raw.isdigit() else None

    channels = tv_channels_of(content.get("tvListings")) or tv_channels_of(data.get("tvListings"))

    var_names: list[str] = []
    find_var_names(content, var_names)

    return {
        "home": match_name(first_dict(general.get("homeTeam"))) or match_name(first_dict(home_side.get("team"))),
        "away": match_name(first_dict(general.get("awayTeam"))) or match_name(first_dict(away_side.get("team"))),
        "lineups_available": bool(home_start or away_start),
        "lineups": {
            "home": home_start,
            "away": away_start,
            "formation_home": home_formation,
            "formation_away": away_formation,
            "subs_home": home_subs,
            "subs_away": away_subs,
        },
        "referee": referee,
        "referee_ar": referee_ar_lookup(referee) if referee else None,
        "venue": venue,
        "venue_ar": venue_name_ar(venue) if venue else None,
        "attendance": attendance if isinstance(attendance, int) else None,
        "channels": channels,
        "var": var_names or None,
        "shape": {
            "top": sorted(k for k in data.keys() if isinstance(k, str))[:20],
            "content": sorted(k for k in content.keys() if isinstance(k, str))[:30],
            "lineups": sorted(k for k in lineups.keys() if isinstance(k, str))[:10],
        },
    }


def tv_channels_of(block: object) -> list[str]:
    """أسماء القنوات من أي شكل لـtvListings (قائمة دول → قنوات، أو قاموس)."""
    names: list[str] = []

    def add(name: object) -> None:
        text = clean(name)
        if text and text not in names:
            names.append(text)

    def walk(node: object, depth: int = 0) -> None:
        if depth > 6:
            return
        if isinstance(node, dict):
            for key, value in node.items():
                if str(key).lower() in ("name", "channel", "channelname"):
                    continue
                walk(value, depth + 1)
            if "channels" in node and isinstance(node.get("channels"), list):
                for channel in node["channels"]:
                    if isinstance(channel, dict):
                        add(channel.get("name"))
                        if channel.get("matches"):
                            add(node.get("name"))
        elif isinstance(node, list):
            for value in node:
                walk(value, depth + 1)

    if isinstance(block, list):
        for country in block:
            if isinstance(country, dict) and isinstance(country.get("channels"), list):
                for channel in country["channels"]:
                    if isinstance(channel, dict):
                        add(channel.get("name"))
            elif isinstance(country, dict):
                add(country.get("name"))
    elif isinstance(block, dict):
        for value in block.values():
            if isinstance(value, list):
                for channel in value:
                    if isinstance(channel, dict):
                        add(channel.get("name"))
            else:
                walk(value)
    return names


def tv_listing_index(payload: object) -> dict[str, list[str]]:
    """matchId → أسماء القنوات من رد /tvlistings (أي شكل)."""
    index: dict[str, list[str]] = {}

    def channel_name(node: dict) -> str | None:
        return clean(node.get("name")) or clean(node.get("channelName")) or clean(node.get("title"))

    def visit(node: object, current: str | None, depth: int = 0) -> None:
        if depth > 7:
            return
        if isinstance(node, dict):
            name = channel_name(node) if ("matches" in node or "matchIds" in node) else None
            holder = name or current
            looks_like_match = any(field in node for field in ("home", "away", "homeTeam", "start"))
            for key in ("matchId", "id"):
                value = node.get(key)
                if not isinstance(value, (int, str)) or not str(value).isdigit():
                    continue
                if key == "id" and not looks_like_match:
                    continue
                if holder and holder not in index.setdefault(str(value), []):
                    index[str(value)].append(holder)
            for value in node.values():
                visit(value, holder, depth + 1)
        elif isinstance(node, list):
            for value in node:
                visit(value, current, depth + 1)

    visit(payload, None)
    return index


# ---------------------------------------------------------------- الحكام بالعربي


def referee_arabic_lookup(officials: object) -> object:
    """قاموس إنجليزي → عربي من الأسماء اللي المشروع شافها قبل كده (مفيش تخمين)."""
    pairs: dict[str, str] = {}

    def walk(node: object) -> None:
        if isinstance(node, dict):
            english = node.get("referee") or node.get("name") or node.get("referee_en")
            arabic = node.get("referee_ar") or node.get("name_ar")
            if isinstance(english, str) and isinstance(arabic, str) and arabic.strip():
                pairs[" ".join(english.split()).lower()] = " ".join(arabic.split())
            for value in node.values():
                walk(value)
        elif isinstance(node, list):
            for value in node:
                walk(value)

    walk(officials)

    def lookup(name: str | None) -> str | None:
        if not name:
            return None
        return pairs.get(" ".join(name.split()).lower())

    return lookup


# ---------------------------------------------------------------- التطبيق


def apply_detail(entry: dict, detail: dict) -> None:
    """حقول فوتموب على عنصر مباراة — من غير ما نكتب فوق بيانات موجودة بالغلط."""
    if detail.get("lineups_available"):
        entry["lineups_available"] = True
        entry["lineups"] = detail.get("lineups")
        entry["lineup_source"] = "fotmob"
    elif entry.get("lineups_available") is None:
        entry["lineups_available"] = False
    entry["fotmob_id"] = detail.get("fotmob_id")
    if detail.get("attendance") is not None:
        entry["attendance"] = detail.get("attendance")
    if detail.get("channels"):
        entry["channels"] = detail["channels"]
        entry["tv_country"] = "EG"
    if detail.get("var"):
        entry["var_referees"] = detail["var"]
    if not entry.get("referee") and detail.get("referee"):
        entry["referee"] = detail["referee"]
    if not entry.get("referee_ar") and detail.get("referee_ar"):
        entry["referee_ar"] = detail["referee_ar"]
    if not entry.get("venue") and detail.get("venue"):
        entry["venue"] = detail["venue"]
    if not entry.get("venue_ar") and detail.get("venue_ar"):
        entry["venue_ar"] = detail["venue_ar"]
    if not entry.get("channel") and detail.get("channels"):
        entry["channel"] = detail["channels"][0]


def merge_game_details(games: dict, game_id: object, detail: dict) -> bool:
    """نفس الحقول في كاش game_details.json (لو للمباراة مدخل موجود)."""
    key = str(game_id) if isinstance(game_id, (int, str)) else ""
    if not key or key not in games:
        return False
    card = games[key]
    if not isinstance(card, dict):
        return False
    if detail.get("lineups_available"):
        card["lineups"] = detail.get("lineups")
        card["lineups_available"] = True
        card["lineup_source"] = "fotmob"
    for field in ("attendance", "channels", "var_referees"):
        value = detail.get(field)
        if value is not None:
            card[field] = value
    card["fotmob_id"] = detail.get("fotmob_id")
    if not card.get("referee") and detail.get("referee"):
        card["referee"] = detail["referee"]
    if not card.get("referee_ar") and detail.get("referee_ar"):
        card["referee_ar"] = detail["referee_ar"]
    if not card.get("venue") and detail.get("venue"):
        card["venue"] = detail["venue"]
    if not card.get("venue_ar") and detail.get("venue_ar"):
        card["venue_ar"] = detail["venue_ar"]
    return True


def complete_lineup(detail: dict) -> bool:
    lineups = detail.get("lineups") if isinstance(detail.get("lineups"), dict) else {}
    home = len(lineups.get("home") or [])
    away = len(lineups.get("away") or [])
    return home >= 11 and away >= 11


def needs_refresh(cached: object, kickoff: dt.datetime | None, now: dt.datetime) -> bool:
    if not isinstance(cached, dict) or not cached.get("checked_at"):
        return True
    checked = parse_iso(cached.get("checked_at"))
    if checked is None:
        return True
    if cached.get("lineups_available") and kickoff is not None and kickoff < now - dt.timedelta(hours=4):
        return False
    if kickoff is not None and abs(kickoff - now) < dt.timedelta(hours=6):
        return now - checked > LIVE_REFRESH
    return now - checked > FAR_REFRESH


# ---------------------------------------------------------------- main


def main() -> int:
    now = now_cairo()
    tz = now.tzinfo
    today = now.date()

    fixtures = load_json(FIXTURES_PATH, None)
    if not isinstance(fixtures, dict) or not isinstance(fixtures.get("matches"), list):
        print("fixtures.json مش موجود أو شكله غلط — مفيش حاجة تتعمل")
        return 1
    entries: list[dict] = [entry for entry in fixtures["matches"] if isinstance(entry, dict)]
    print(f"fixtures: {len(entries)} مباراة")

    log: list[dict] = []
    signer = Signer()
    signer.load()
    print(f"التوقيع: {signer.foo} • السر {len(signer.secret or '')} حرف • مشكلة: {signer.problem}")

    # 1) مباريات كل يوم في النافذة
    fotmob_by_day: dict[str, list[dict]] = {}
    days_ok = 0
    days: list[dt.date] = [today - dt.timedelta(days=DAYS_BACK)] + [
        today + dt.timedelta(days=offset) for offset in range(1, DAYS_AHEAD + 1)
    ]
    for day in days:
        stamp = day.strftime("%Y%m%d")
        payload = api_call(
            signer,
            "/api/data/matches",
            {"date": stamp, "timezone": "Africa/Cairo", "ccode3": "EGY"},
            log,
            f"matches:{stamp}",
        )
        found: list[dict] = []
        if payload is not None:
            walk_matches(payload, found)
        if found:
            days_ok += 1
        fotmob_by_day[day.isoformat()] = found
        print(f"  {day.isoformat()}: {len(found)} مباراة من فوتموب")

    seen_ids: set[str] = set()
    for found in fotmob_by_day.values():
        for node in found:
            seen_ids.add(str(node.get("id")))

    # 2) المطابقة: نفس اليوم (القاهرة) + اسمي الفريقين + مرشح واحد
    by_day: dict[str, list[dict]] = {}
    for day, found in fotmob_by_day.items():
        prepared = []
        for node in found:
            kickoff = match_kickoff(node)
            if kickoff is None:
                continue
            prepared.append(
                {
                    "id": str(node.get("id")),
                    "home": match_name(node.get("home")),
                    "away": match_name(node.get("away")),
                    "kickoff": kickoff,
                }
            )
        by_day[day] = prepared

    pairs: list[dict] = []
    unmatched: list[dict] = []
    matched_entries: dict[int, dict] = {}
    for index, entry in enumerate(entries):
        kickoff = parse_iso(entry.get("kickoff"))
        if kickoff is None:
            unmatched.append({"home": entry.get("home"), "away": entry.get("away"), "reason": "مفيش ميعاد"})
            continue
        day = (in_cairo(kickoff, tz) or kickoff).date().isoformat()
        candidates = by_day.get(day, [])
        hit, reason = find_match(entry, candidates, "home", "away", "home", "away")
        if hit is None and not candidates:
            reason = "اليوم مش في نافذة فوتموب"
        if hit is None:
            unmatched.append(
                {
                    "home": entry.get("home"),
                    "away": entry.get("away"),
                    "kickoff": entry.get("kickoff"),
                    "competition": entry.get("competition"),
                    "reason": reason,
                }
            )
            continue
        matched_entries[index] = hit
        pairs.append(
            {
                "fixture": f"{entry.get('home')} × {entry.get('away')}",
                "fotmob": f"{hit.get('home')} × {hit.get('away')}",
                "fotmob_id": hit.get("id"),
                "kickoff": entry.get("kickoff"),
            }
        )

    print(f"المطابقة: {len(pairs)} من {len(entries)} ({round(len(pairs) / max(len(entries), 1) * 100)}%)")

    # 3) تفاصيل المباريات المطابقة
    cache = load_json(DETAILS_PATH, {})
    cache = cache if isinstance(cache, dict) else {}
    cached_matches = cache.get("matches") if isinstance(cache.get("matches"), dict) else {}
    officials = load_json(OFFICIALS_PATH, {})
    referee_ar = referee_arabic_lookup(officials)

    details: dict[str, dict] = {}
    fetched = reused = failed = 0
    ordered = sorted(
        matched_entries.items(),
        key=lambda item: parse_iso(entries[item[0]].get("kickoff")) or now,
    )
    for index, hit in ordered:
        fotmob_id = str(hit.get("id"))
        entry = entries[index]
        kickoff = parse_iso(entry.get("kickoff"))
        cached = cached_matches.get(fotmob_id)
        if not needs_refresh(cached, kickoff, now):
            details[fotmob_id] = cached
            reused += 1
            continue
        if fetched >= MAX_DETAILS:
            if isinstance(cached, dict):
                details[fotmob_id] = cached
                reused += 1
            continue
        payload = api_call(signer, "/api/data/matchDetails", {"matchId": fotmob_id}, log, "matchDetails")
        if payload is None:
            failed += 1
            if isinstance(cached, dict):
                details[fotmob_id] = cached
            continue
        detail = extract_details(payload, referee_ar)
        detail["fotmob_id"] = fotmob_id
        detail["checked_at"] = now.isoformat()
        detail["kickoff"] = entry.get("kickoff")
        detail["fixture_game_id"] = entry.get("game_id")
        cached_matches[fotmob_id] = detail
        details[fotmob_id] = detail
        fetched += 1

    # 4) تخطيط مباريات فوتموب على مبارياتنا (للكاش وللقنوات)
    for index, hit in matched_entries.items():
        fotmob_id = str(hit.get("id"))
        detail = details.get(fotmob_id)
        if not isinstance(detail, dict):
            continue
        detail["fixture_game_id"] = entries[index].get("game_id")
        apply_detail(entries[index], detail)

    # 5) قنوات مصر: /tvlistings?countryCode=EG
    tv_index: dict[str, list[str]] = {}
    tv_payload = api_call(signer, "/api/data/tvlistings", {"countryCode": "EG"}, log, "tvlistings:EG")
    if tv_payload is not None:
        tv_index = tv_listing_index(tv_payload)
        for index, hit in matched_entries.items():
            names = tv_index.get(str(hit.get("id")))
            if not names:
                continue
            entry = entries[index]
            entry["channels"] = names
            entry["tv_country"] = "EG"
            if not entry.get("channel"):
                entry["channel"] = names[0]
            detail = details.get(str(hit.get("id")))
            if isinstance(detail, dict):
                detail["channels"] = names
        print(f"قنوات مصر: {len(tv_index)} مباراة ليها قناة في رد tvlistings")

    # 6) الكتابة — بس لو فيه بيانات حقيقية
    if matched_entries:
        write_json(FIXTURES_PATH, fixtures)
        print(f"اتكتب fixtures.json بـ{len(matched_entries)} مباراة فيها حقول فوتموب")

        game_details = load_json(GAME_DETAILS_PATH, None)
        if isinstance(game_details, dict) and isinstance(game_details.get("games"), dict):
            merged = 0
            for index, hit in matched_entries.items():
                detail = details.get(str(hit.get("id")))
                if isinstance(detail, dict) and merge_game_details(
                    game_details["games"], entries[index].get("game_id"), detail
                ):
                    merged += 1
            if merged:
                write_json(GAME_DETAILS_PATH, game_details)
                print(f"game_details.json: اتحدّث {merged} مباراة")

        channels_cache = load_json(CHANNELS_PATH, {})
        if isinstance(channels_cache, dict):
            added = 0
            for index, hit in matched_entries.items():
                names = tv_index.get(str(hit.get("id")))
                game_id = str(entries[index].get("game_id") or "")
                if not names or not game_id:
                    continue
                row = channels_cache.get(game_id)
                if not isinstance(row, dict):
                    continue  # مش بننشئ صفوف جديدة عشان collect_channels مش بيمسحها
                if row.get("tv_eg") != names:
                    row["tv_eg"] = names
                    added += 1
            if added:
                write_json(CHANNELS_PATH, channels_cache)
                print(f"channels.json: قنوات مصر في {added} مباراة")

        cache_payload = {
            "updated_at": now.isoformat(),
            "source": "fotmob",
            "signing": {
                "ready": signer.ready,
                "foo": signer.foo,
                "chunk": signer.chunk_url,
                "problem": signer.problem,
            },
            "matches": cached_matches,
        }
        write_json(DETAILS_PATH, cache_payload)
    else:
        print("مفيش مطابقة خالص — مفيش كتابة على fixtures.json")

    # 7) التقرير
    def count(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))

    lineup_complete = sum(1 for detail in details.values() if complete_lineup(detail))
    lineup_any = sum(1 for detail in details.values() if detail.get("lineups_available"))
    statuses = sorted({row["status"] for row in log})
    refused = [row for row in log if row["status"] in (401, 403, 429)]

    report = {
        "updated_at": now.isoformat(),
        "source": "fotmob",
        "window_days": {"back": DAYS_BACK, "ahead": DAYS_AHEAD},
        "signing": {
            "ready": signer.ready,
            "foo": signer.foo,
            "secret_chars": len(signer.secret or ""),
            "chunk": signer.chunk_url,
            "problem": signer.problem,
        },
        "endpoints": log,
        "http_statuses": statuses,
        "refused_attempts": len(refused),
        "days_ok": days_ok,
        "days_asked": len(days),
        "fotmob_matches_seen": len(seen_ids),
        "fixtures_total": len(entries),
        "matched": len(pairs),
        "match_rate_pct": round(len(pairs) / max(len(entries), 1) * 100, 1),
        "details_fetched": fetched,
        "details_reused": reused,
        "details_failed": failed,
        "lineups_any": lineup_any,
        "lineups_complete": lineup_complete,
        "referees": count("referee"),
        "venues": count("venue"),
        "venues_ar": count("venue_ar"),
        "channels": count("channels"),
        "attendance": count("attendance"),
        "var": count("var_referees"),
        "tv_eg_matches": len(tv_index),
        "shape_sample": next(
            (detail.get("shape") for detail in details.values() if detail.get("shape")), None
        ),
        "pairs": pairs,
        "unmatched": unmatched[:80],
        "unmatched_count": len(unmatched),
    }
    write_json(REPORT_PATH, report)

    print(
        f"النتيجة: مطابقة {len(pairs)}/{len(entries)} ({report['match_rate_pct']}%) • "
        f"تفاصيل {fetched} جديدة و{reused} من الكاش و{failed} فشلت • "
        f"تشكيل كامل {lineup_complete} • تشكيل أي {lineup_any} • "
        f"حكم {report['referees']} • ملعب {report['venues']} • قناة {report['channels']}"
    )
    print(f"HTTP: {statuses} • محاولات مرفوضة {len(refused)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
