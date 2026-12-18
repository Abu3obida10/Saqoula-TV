#!/usr/bin/env python3
"""نتائج آخر 4 جولات + مباريات الـ7 أيام الجاية بكل التفاصيل.

ليه الملف ده: التطبيق محتاج شاشة «النتائج» (مباريات خلصت) وشاشة «المباريات الجاية»
بكل حاجة: النتيجة، الهدّافين بالدقيقة وصانع الهدف، البطاقات، التبديلات، الاستاد،
الحكم، القناة والقمر، وإحصائيات المباراة (استحواذ/تسديد/على المرمى/كورنر/أخطاء).

الملفات اللي بتتكتب:
  - docs/data/results_recent.json     مباريات خلصت في آخر 4 أيام (آخر 4 جولات)
  - docs/data/fixtures_upcoming.json  من بكرة لمدة 7 أيام + العدّاد + التشكيل المتوقع
  - docs/data/results_index.json      أرقام سريعة (كام مباراة وكام واحدة كاملة البيانات)
  - docs/data/fixtures.json           + مفتاح results ملخّص (من غير ما تتغير matches)
  - كاش docs/data/results_details.json (الاستاد/الحكم/الأحداث/الإحصائيات/القناة لكل مباراة)

المصادر: 365scores للمباريات والتفاصيل والإحصائيات، وملفات المشروع نفسها
(game_details.json وlineups.json وfixtures.json وclubs.json وchannels_cache.json)
للقنوات والأقمار والتشكيلات والشعارات — من غير أي طلب زيادة لو المعلومة موجودة.
وملفات الوركر (match_channels.json) للقناة والمعلق للمباريات اللي خلصت.

قواعد:
  - ممنوع اختراع أي قيمة: اللي المصدر ما بيرجعوش بيتكتب null ومش بيتخمّن.
  - مطابقة الوركر بأسماء الفريقين + نفس اليوم (± يوم)؛ أكتر من مرشح واحد = null.
  - مباراة خلصت تفاصيلها ثابتة، فبتتقرا من الكاش ومش بتتطلب تاني.
  - لو المصدر فشل تمامًا مفيش كتابة، والملف القديم بيفضل زي ما هو.
  - fixtures.json بياخد ملخّص النتائج بس (من غير الأحداث والإحصائيات) عشان حجم
    الملف اللي التطبيق بينزّله كل نص ساعة؛ التفاصيل الكاملة في results_recent.json.
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import sys

# المسار لازم يتظبط قبل الاستيراد عشان السكربتات التانية تلاقي بعضها سواء
# اتنفّذ من جذر الريبو (زي الـworkflow) أو من جوه scripts/.
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_game_details import fetch_game, referee_of, venue_of  # noqa: E402
from collect_match_stats import (  # noqa: E402
    STATS_URL,
    build_events,
    build_statistics,
    player_names,
    side_map,
)
from collect_matches import (  # noqa: E402
    DATA_DIR,
    SOURCE_SCORES,
    api_get,
    competitor_of,
    map_status,
    now_cairo,
    parse_iso,
    score_value,
    scores_window,
    write_json,
)
from collect_worker import FILE_BASE, channel_values, fetch, name_set  # noqa: E402
from preserve_fields import merge_by_game_id  # noqa: E402
from team_names import (  # noqa: E402
    COMPETITIONS_BY_ID_AR,
    competition_country_ar,
    competition_name_ar,
    team_name_ar,
)

RESULTS_PATH = DATA_DIR / "results_recent.json"
UPCOMING_PATH = DATA_DIR / "fixtures_upcoming.json"
INDEX_PATH = DATA_DIR / "results_index.json"
DETAILS_CACHE = DATA_DIR / "results_details.json"
FIXTURES_PATH = DATA_DIR / "fixtures.json"
GAME_DETAILS_PATH = DATA_DIR / "game_details.json"
LINEUPS_PATH = DATA_DIR / "lineups.json"
CLUBS_PATH = DATA_DIR / "clubs.json"
CHANNELS_CACHE = DATA_DIR / "channels_cache.json"

SOURCE_DETAILS = "madrid-live worker + 365scores (details)"
SOURCE_CHANNELS = "yallakora.com + live-feed.net + madrid-live worker (channels)"

PAST_DAYS = 4                  # آخر 4 أيام = آخر 4 جولات في أغلب البطولات
UPCOMING_DAYS = 7              # من بكرة لمدة 7 أيام
MAX_DETAIL_FETCH = 70          # حد أقصى للمباريات اللي بيتجاب تفاصيلها في التشغيل الواحد
MAX_ATTEMPTS = 2               # مباراة خلصت وبرضه مفيش إحصائيات: محاولة تانية وبعدها خلاص
WINDOW_CHUNK = 2               # المصدر بيرجّع نافذة أيام محدودة
WORKER_MATCH_WINDOW_DAYS = 1   # فرق اليوم المسموح في مطابقة الوركر

COMPETITION_IDS = frozenset(COMPETITIONS_BY_ID_AR)

CARD_TYPES = {"yellow_card": "yellow", "red_card": "red", "second_yellow": "second_yellow"}
GOAL_TYPES = {"goal", "penalty", "own_goal"}


# ---------------------------------------------------------------- helpers


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def text(value: object) -> str | None:
    if not isinstance(value, str):
        return None
    clean = " ".join(value.split())
    return clean or None


def is_arabic(value: str | None) -> bool:
    return bool(value) and any("\u0600" <= char <= "\u06ff" for char in value)


def arabic_ok(value: object) -> str | None:
    """الاسم العربي من المصدر لو عربي فعلاً — المصدر بيرجّع «0» أو إنجليزي أحيانًا."""
    clean = text(value)
    if clean is None:
        return None
    if clean.replace(".", "").replace("-", "").isdigit():
        return None
    return clean if is_arabic(clean) else None


def positive_int(value: object) -> int | None:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return None
    return int(value) if value > 0 else None


def wanted(game: dict) -> bool:
    competition_id = game.get("competitionId")
    return isinstance(competition_id, int) and competition_id in COMPETITION_IDS


def game_key(game: dict) -> str | None:
    value = game.get("id")
    if isinstance(value, int) and not isinstance(value, bool) and value > 0:
        return str(value)
    return None


# ---------------------------------------------------------------- ملفات المشروع


def club_logos() -> dict[str, str]:
    """اسم النادي (إنجليزي، lower) → رابط الشعار المتأكد في clubs.json."""
    raw = load_json(CLUBS_PATH, None)
    items = raw.get("clubs") if isinstance(raw, dict) else raw
    index: dict[str, str] = {}
    for item in items or []:
        if not isinstance(item, dict):
            continue
        name = text(item.get("name"))
        logo = text(item.get("logo_url"))
        if name and logo:
            index.setdefault(name.lower(), logo)
    return index


def fixtures_index() -> dict[str, dict]:
    """مباريات fixtures.json مفهرسة برقم المباراة (القناة/المعلق/الأقمار/الحكم)."""
    payload = load_json(FIXTURES_PATH, None)
    if not isinstance(payload, dict):
        return {}
    index: dict[str, dict] = {}
    for bucket in ("matches", "results"):
        rows = payload.get(bucket)
        if not isinstance(rows, list):
            continue
        for entry in rows:
            if not isinstance(entry, dict):
                continue
            key = entry.get("game_id")
            if isinstance(key, int) and not isinstance(key, bool):
                index[str(key)] = entry
    return index


def channels_index() -> dict[str, dict]:
    """كاش يلا كورة: رقم المباراة → {channel, href, source}."""
    raw = load_json(CHANNELS_CACHE, {})
    return raw if isinstance(raw, dict) else {}


def lineups_games() -> dict[str, dict]:
    raw = load_json(LINEUPS_PATH, None)
    games = raw.get("games") if isinstance(raw, dict) else None
    return games if isinstance(games, dict) else {}


def game_details_games() -> dict[str, dict]:
    raw = load_json(GAME_DETAILS_PATH, None)
    games = raw.get("games") if isinstance(raw, dict) else None
    return games if isinstance(games, dict) else {}


def starter_names(record: dict | None) -> dict[str, set[str]]:
    """أسماء الأساسيين في كل ناحية من كاش التشكيلات — لمعرفة اتجاه التبديل."""
    names = {"home": set(), "away": set()}
    if not isinstance(record, dict):
        return names
    for side in ("home", "away"):
        block = record.get(side) or {}
        for player in block.get("starters") or []:
            if isinstance(player, dict) and text(player.get("name")):
                names[side].add(text(player.get("name")).lower())
    return names


# ---------------------------------------------------------------- قنوات الوركر


def worker_channel_rows() -> list[dict]:
    """صفوف match_channels من الوركر: اليوم + أسماء الفريقين (عربي/إنجليزي) + الصف."""
    payload, error, size = fetch(FILE_BASE + "match_channels.json")
    if not isinstance(payload, dict):
        print(f"worker match_channels فشل: {error or 'unknown'} — القنوات هتفضل ناقصة")
        return []
    rows: list[dict] = []
    for row in payload.get("matches") or []:
        if not isinstance(row, dict):
            continue
        kickoff = text(row.get("kickoff_utc"))
        if not kickoff:
            continue
        moment = parse_iso(date_safe(kickoff))
        if moment is not None and moment.tzinfo is None:
            moment = moment.replace(tzinfo=dt.timezone.utc)
        rows.append(
            {
                "day": kickoff[:10],
                "kickoff": moment,
                "home": name_set(row.get("home"), row.get("home_name_ar"), row.get("home_en")),
                "away": name_set(row.get("away"), row.get("away_name_ar"), row.get("away_en")),
                "row": row,
            }
        )
    print(f"worker match_channels: {len(rows)} صف ({size} بايت)")
    return rows


def date_safe(value: str) -> str:
    """'2026-12-15 19:30' → ISO، لو الوركر كتب التاريخ بمسافة بدل T."""
    return value.replace(" ", "T", 1) if " " in value[:11] else value


def worker_channel_for(rows: list[dict], game: dict, logos: dict[str, str]) -> dict | None:
    """قناة/معلق/أقمار المباراة من الوركر — بأسماء الفريقين ونفس اليوم، من غير تخمين."""
    if not rows:
        return None
    home_en = text(competitor_of(game, "home").get("name"))
    away_en = text(competitor_of(game, "away").get("name"))
    home = name_set(home_en, team_name_ar(home_en))
    away = name_set(away_en, team_name_ar(away_en))
    if not home or not away:
        return None
    kickoff = parse_iso(game.get("startTime"))
    if kickoff is None:
        return None
    found = [
        row
        for row in rows
        if (home & row["home"])
        and (away & row["away"])
        and row["kickoff"] is not None
        and abs((row["kickoff"] - kickoff).total_seconds()) <= WORKER_MATCH_WINDOW_DAYS * 86400
    ]
    if len(found) != 1:
        return None
    channel, commentator, satellites = channel_values(found[0]["row"])
    if not channel and not commentator:
        return None
    return {"channel": channel, "commentator": commentator, "satellites": satellites}


# ---------------------------------------------------------------- المصدر


def past_games(start: dt.date, end: dt.date) -> list[dict]:
    """مباريات نافذة الماضي من 365scores على دفعات (المصدر محدود بالأيام)."""
    seen: dict[object, dict] = {}
    ok_windows = 0
    day = start
    while day <= end:
        stop = min(day + dt.timedelta(days=WINDOW_CHUNK - 1), end)
        try:
            for game in scores_window(day, stop):
                key = game.get("id") or (
                    (competitor_of(game, "home").get("name") or ""),
                    (competitor_of(game, "away").get("name") or ""),
                    game.get("startTime"),
                )
                seen[key] = game
            ok_windows += 1
        except Exception as error:  # noqa: BLE001 - دفعة فشلت مش بتوقف الباقي
            print(f"365scores window {day}..{stop} failed: {error}")
        day = stop + dt.timedelta(days=1)
    print(f"365scores: {len(seen)} games in {start}..{end}, {ok_windows} windows ok")
    if ok_windows == 0:
        raise RuntimeError("كل نوافذ 365scores فشلت")
    return list(seen.values())


def record_from_game(game: dict, now: dt.datetime) -> dict:
    """تفاصيل مباراة واحدة من رد /web/game/ — استاد وحكم وأحداث وحضور."""
    sides = side_map(game)
    names = player_names(game)
    venue, venue_ar = venue_of(game)
    referee, referee_ar = referee_of(game)
    venue_block = game.get("venue") if isinstance(game.get("venue"), dict) else {}
    return {
        "venue": text(venue),
        "venue_ar": arabic_ok(venue_ar) or text(venue_ar),
        "referee": text(referee),
        "referee_ar": arabic_ok(referee_ar),
        "attendance": positive_int(venue_block.get("attendance")),
        "events": build_events(game, sides, names),
        "statistics": None,
        "checked_at": now.isoformat(),
        "attempts": 1,
    }


def fetch_record(game_id: str, now: dt.datetime) -> dict | None:
    """تفاصيل + إحصائيات مباراة من المصدر. فشل الإحصائيات مش بيضيّع الأحداث."""
    game = fetch_game(game_id)
    if game is None:
        return None
    record = record_from_game(game, now)
    try:
        payload = api_get(STATS_URL, {"games": game_id})
        record["statistics"] = build_statistics(payload, side_map(game))
    except Exception as error:  # noqa: BLE001 - الأحداث أهم من الإحصائيات
        print(f"{game_id}: stats failed — {error}")
    return record


def record_from_project(game_id: str, details: dict[str, dict]) -> dict | None:
    """تفاصيل من game_details.json (ملف المشروع) لو المباراة موجودة فيه."""
    entry = details.get(game_id)
    if not isinstance(entry, dict):
        return None
    record = {
        "venue": text(entry.get("venue")),
        "venue_ar": arabic_ok(entry.get("venue_ar")) or text(entry.get("venue_ar")),
        "referee": text(entry.get("referee")),
        "referee_ar": arabic_ok(entry.get("referee_ar")),
        "attendance": positive_int(entry.get("attendance")),
        "events": entry.get("events") or [],
        "statistics": entry.get("statistics"),
        "checked_at": entry.get("checked_at"),
        # 0 محاولات من عندنا: لو الإحصائيات ناقصة، التشغيلات الجاية بتحاول تجيبها
        "attempts": 0,
        "legacy_goals": entry.get("goals") or [],
    }
    if record["venue"] or record["events"] or record["statistics"] or record["legacy_goals"]:
        return record
    return None


def record_final(record: dict | None) -> bool:
    """مباراة خلصت وتفاصيلها جاية خلاص — مش بنعيد الطلب عليها."""
    if not isinstance(record, dict):
        return False
    if record.get("statistics"):
        return True
    return int(record.get("attempts") or 0) >= MAX_ATTEMPTS


# ---------------------------------------------------------------- تحويل الأحداث


def split_events(record: dict | None, starters: dict[str, set[str]]) -> tuple[list, list, list]:
    """أحداث المباراة → (أهداف، بطاقات، تبديلات) بكل التفاصيل المتاحة."""
    if not isinstance(record, dict):
        return [], [], []
    goals: list[dict] = []
    cards: list[dict] = []
    subs: list[dict] = []
    for event in record.get("events") or []:
        if not isinstance(event, dict):
            continue
        kind = event.get("type")
        side = event.get("side")
        if side not in ("home", "away"):
            continue
        minute = event.get("minute")
        related = [text(name) for name in event.get("related") or [] if text(name)]
        player = text(event.get("player"))
        if kind in GOAL_TYPES:
            goals.append(
                {
                    "minute": minute,
                    "added_time": event.get("added_time"),
                    "team": side,
                    "player": player,
                    "player_ar": text(event.get("player_ar")),
                    "assist": related[0] if related else None,
                    "penalty": kind == "penalty",
                    "own_goal": kind == "own_goal",
                }
            )
        elif kind in CARD_TYPES:
            cards.append(
                {
                    "minute": minute,
                    "added_time": event.get("added_time"),
                    "team": side,
                    "player": player,
                    "player_ar": text(event.get("player_ar")),
                    "card": CARD_TYPES[kind],
                }
            )
        elif kind == "substitution":
            other = related[0] if related else None
            direction = None
            if player and other:
                on_field = starters.get(side) or set()
                if player.lower() in on_field and other.lower() not in on_field:
                    direction = "out"
                elif other.lower() in on_field and player.lower() not in on_field:
                    direction = "in"
            subs.append(
                {
                    "minute": minute,
                    "added_time": event.get("added_time"),
                    "team": side,
                    "player": player,
                    "player_ar": text(event.get("player_ar")),
                    "with": other,
                    "direction": direction,
                }
            )
    if not goals:
        for goal in record.get("legacy_goals") or []:
            if not isinstance(goal, dict):
                continue
            side = goal.get("team")
            if side not in ("home", "away"):
                continue
            goals.append(
                {
                    "minute": goal.get("minute"),
                    "added_time": None,
                    "team": side,
                    "player": text(goal.get("player")),
                    "player_ar": text(goal.get("player_ar")),
                    "assist": text(goal.get("assist")),
                    "penalty": bool(goal.get("penalty")),
                    "own_goal": bool(goal.get("own_goal")),
                }
            )
    goals.sort(key=lambda item: (item.get("minute") or 0, item.get("added_time") or 0))
    cards.sort(key=lambda item: (item.get("minute") or 0, item.get("added_time") or 0))
    subs.sort(key=lambda item: (item.get("minute") or 0, item.get("added_time") or 0))
    return goals, cards, subs


def channel_fields(entry: dict | None, cached: dict | None) -> dict:
    """القناة والمنصة والمعلق والأقمار من fixtures.json، وإلا من كاش يلا كورة."""
    entry = entry if isinstance(entry, dict) else {}
    cached = cached if isinstance(cached, dict) else {}
    channel = text(entry.get("channel"))
    channel_ar = arabic_ok(entry.get("channel_ar"))
    channel_en = text(entry.get("channel_en"))
    platform = text(entry.get("platform"))
    platform_ar = arabic_ok(entry.get("platform_ar"))
    commentator = text(entry.get("commentator"))
    commentator_ar = arabic_ok(entry.get("commentator_ar"))
    satellites = entry.get("satellites") if isinstance(entry.get("satellites"), list) else []

    if channel is None:
        fallback = text(cached.get("channel"))
        if fallback:
            channel = fallback
            if is_arabic(fallback):
                channel_ar = channel_ar or fallback
            else:
                channel_en = channel_en or fallback

    return {
        "channel": channel,
        "channel_ar": channel_ar,
        "channel_en": channel_en,
        "platform": platform,
        "platform_ar": platform_ar,
        "commentator": commentator,
        "commentator_ar": commentator_ar,
        "satellites": satellites,
    }


def merge_channel(base: dict, extra: dict | None) -> dict:
    """القناة من الوركر بتكمّل الناقص بس — مش بتغطي على قيمة موجودة."""
    if not isinstance(extra, dict):
        return base
    out = dict(base)
    channel = text(extra.get("channel"))
    if channel and not out.get("channel"):
        out["channel"] = channel
        if is_arabic(channel):
            out["channel_ar"] = out.get("channel_ar") or channel
        else:
            out["channel_en"] = out.get("channel_en") or channel
    commentator = text(extra.get("commentator"))
    if commentator and not out.get("commentator"):
        out["commentator"] = commentator
        if is_arabic(commentator):
            out["commentator_ar"] = out.get("commentator_ar") or commentator
    satellites = extra.get("satellites")
    if isinstance(satellites, list) and satellites and not out.get("satellites"):
        out["satellites"] = satellites
    return out


def identity(game: dict, logos: dict[str, str]) -> dict:
    home = competitor_of(game, "home")
    away = competitor_of(game, "away")
    home_en = text(home.get("name"))
    away_en = text(away.get("name"))
    return {
        "home": home_en,
        "away": away_en,
        "home_ar": team_name_ar(home_en),
        "away_ar": team_name_ar(away_en),
        "home_logo": logos.get(home_en.lower()) if home_en else None,
        "away_logo": logos.get(away_en.lower()) if away_en else None,
    }


# ---------------------------------------------------------------- النتائج


def result_entry(
    game: dict,
    record: dict | None,
    lineups: dict[str, dict],
    fixtures: dict[str, dict],
    channels: dict[str, dict],
    logos: dict[str, str],
    worker_rows: list[dict],
) -> dict:
    key = game_key(game) or ""
    fx = fixtures.get(key)
    names = identity(game, logos)
    competition = text(game.get("competitionDisplayName"))
    starters = starter_names(lineups.get(key))
    goals, cards, subs = split_events(record, starters)

    channel = channel_fields(fx, channels.get(key))
    if isinstance(record, dict) and isinstance(record.get("channel_info"), dict):
        channel = merge_channel(channel, record["channel_info"])
    if not channel.get("channel"):
        channel = merge_channel(channel, worker_channel_for(worker_rows, game, logos))

    lineup_record = lineups.get(key) if isinstance(lineups.get(key), dict) else None
    summary = None
    if lineup_record:
        home_block = lineup_record.get("home") or {}
        away_block = lineup_record.get("away") or {}
        summary = {
            "home_formation": text(home_block.get("formation")),
            "away_formation": text(away_block.get("formation")),
            "home_starters": len(home_block.get("starters") or []),
            "away_starters": len(away_block.get("starters") or []),
            "status": text(home_block.get("status")) or text(away_block.get("status")),
        }

    return {
        "game_id": game.get("id"),
        "competition": competition,
        "competition_ar": competition_name_ar(game.get("competitionId"), competition),
        "country_ar": competition_country_ar(game.get("competitionId")),
        "round": game.get("roundNum"),
        "stage": text(game.get("stageName")),
        **names,
        "kickoff": game.get("startTime"),
        "status": map_status(game),
        "home_score": score_value(game, "home"),
        "away_score": score_value(game, "away"),
        "venue": (record or {}).get("venue") if isinstance(record, dict) else None,
        "venue_ar": (record or {}).get("venue_ar") if isinstance(record, dict) else None,
        "referee": (record or {}).get("referee") if isinstance(record, dict) else None,
        "referee_ar": (record or {}).get("referee_ar") if isinstance(record, dict) else None,
        "attendance": (record or {}).get("attendance") if isinstance(record, dict) else None,
        **channel,
        "goals": goals,
        "cards": cards,
        "substitutions": subs,
        "statistics": (record or {}).get("statistics") if isinstance(record, dict) else None,
        "lineup": summary,
        "source": SOURCE_SCORES,
        "details_source": (record or {}).get("details_source"),
        "details_checked_at": (record or {}).get("checked_at"),
    }


def collect_results(now: dt.datetime) -> int:
    today = now.date()
    start = today - dt.timedelta(days=PAST_DAYS)
    try:
        games = past_games(start, today)
    except Exception as error:  # noqa: BLE001
        print(f"365scores failed: {error}")
        print("مفيش كتابة — results_recent.json القديم بيفضل زي ما هو")
        return 1

    finished = [game for game in games if wanted(game) and map_status(game) == "finished"]
    finished = [game for game in finished if game_key(game)]
    finished.sort(key=lambda game: parse_iso(game.get("startTime")) or now, reverse=True)
    print(f"results: {len(finished)} finished games in {start}..{today}")

    logos = club_logos()
    fixtures = fixtures_index()
    channels = channels_index()
    lineups = lineups_games()
    project_details = game_details_games()
    try:
        worker_rows = worker_channel_rows()
    except Exception as error:  # noqa: BLE001 - القناة مش أساسية
        print(f"worker match_channels فشل: {error}")
        worker_rows = []

    cache = load_json(DETAILS_CACHE, {})
    cache_entries = cache.get("entries") if isinstance(cache.get("entries"), dict) else {}

    records: dict[str, dict] = {}
    reused = from_project = fetched = failed = 0
    budget = MAX_DETAIL_FETCH
    for game in finished:
        key = game_key(game)
        cached = cache_entries.get(key)
        if record_final(cached):
            records[key] = cached
            reused += 1
            continue
        borrowed = record_from_project(key, project_details)
        if borrowed is not None:
            borrowed["details_source"] = "game_details.json"
            records[key] = borrowed
            cache_entries[key] = borrowed
            from_project += 1
            continue
        if budget <= 0:
            if isinstance(cached, dict):
                records[key] = cached
                reused += 1
            continue
        budget -= 1
        fresh = fetch_record(key, now)
        if fresh is None:
            failed += 1
            if isinstance(cached, dict):
                records[key] = cached
            continue
        fresh["details_source"] = SOURCE_DETAILS
        records[key] = fresh
        cache_entries[key] = fresh
        fetched += 1
    print(
        f"details: اتجاب {fetched} • من الكاش {reused} • من game_details.json {from_project} • "
        f"فشلت {failed} • فاضل للتشغيل الجاي {max(0, len(finished) - fetched - reused - from_project)}"
    )

    entries = [
        result_entry(game, records.get(game_key(game)), lineups, fixtures, channels, logos, worker_rows)
        for game in finished
    ]

    # القناة بتتحفظ في الكاش: لو الوركر شال الصف بعدين، القناة تفضل معروفة
    for entry in entries:
        key = str(entry.get("game_id") or "")
        record = records.get(key)
        if not isinstance(record, dict) or not entry.get("channel"):
            continue
        record["channel_info"] = {
            "channel": entry.get("channel"),
            "commentator": entry.get("commentator"),
            "satellites": entry.get("satellites") or [],
        }

    # الكاش: بنسيب مباريات النافذة بس (القديم بيتشال عشان الملف ما يكبرش)
    keep = {game_key(game) for game in finished}
    cache_entries = {key: value for key, value in cache_entries.items() if key in keep}
    write_json(
        DETAILS_CACHE,
        {"updated_at": now.isoformat(), "count": len(cache_entries), "entries": cache_entries},
    )

    if not entries:
        print("مفيش مباريات خلصت في النافذة — مش هيتكتب ملف")
        return 1

    by_competition: dict[str, dict] = {}
    for entry in entries:
        label = entry.get("competition_ar") or entry.get("competition") or "غير معروف"
        slot = by_competition.setdefault(label, {"competition_ar": label, "count": 0, "rounds": []})
        slot["count"] += 1
        round_number = entry.get("round")
        if isinstance(round_number, int) and round_number not in slot["rounds"]:
            slot["rounds"].append(round_number)
    for slot in by_competition.values():
        slot["rounds"] = sorted(slot["rounds"])

    preserved = merge_by_game_id(entries, RESULTS_PATH)
    payload = {
        "updated_at": now.isoformat(),
        "window_days": PAST_DAYS,
        "window_from": start.isoformat(),
        "window_to": today.isoformat(),
        "source": f"{SOURCE_SCORES} + {SOURCE_DETAILS} + {SOURCE_CHANNELS}",
        "count": len(entries),
        "competitions": [slot["competition_ar"] for slot in by_competition.values()],
        "by_competition": sorted(by_competition.values(), key=lambda slot: -slot["count"]),
        "matches": entries,
    }
    write_json(RESULTS_PATH, payload)
    if preserved:
        print(f"results: محفوظ {preserved} حقل (قنوات/أقمار/معلق/حكم)")

    def counted(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))

    goals_games = sum(1 for entry in entries if entry.get("goals"))
    goals_total = sum(len(entry.get("goals") or []) for entry in entries)
    print(
        f"results: {len(entries)} مباراة • أهداف {goals_games} مباراة ({goals_total} هدف) • "
        f"بطاقات {sum(1 for entry in entries if entry.get('cards'))} • "
        f"تبديلات {sum(1 for entry in entries if entry.get('substitutions'))} • "
        f"إحصائيات {sum(1 for entry in entries if entry.get('statistics'))} • "
        f"قناة {counted('channel')} • معلق {counted('commentator')} • "
        f"حكم {counted('referee')} • استاد {counted('venue')} • تشكيل {counted('lineup')}"
    )
    return 0


# ---------------------------------------------------------------- المباريات الجاية


def upcoming_lineups(entry: dict, lineups: dict[str, dict]) -> dict | None:
    """التشكيل المتوقع/المعلن لمباراة قادمة: الخطة وأسماء الأساسيين."""
    key = entry.get("game_id")
    record = lineups.get(str(key)) if isinstance(key, int) else None
    out: dict[str, dict] = {}
    if isinstance(record, dict):
        for side in ("home", "away"):
            block = record.get(side) or {}
            starters = [
                text(player.get("name"))
                for player in block.get("starters") or []
                if isinstance(player, dict)
            ]
            starters = [name for name in starters if name]
            formation = text(block.get("formation"))
            if not starters and not formation:
                continue
            out[side] = {
                "formation": formation,
                "status": text(block.get("status")),
                "starters": starters,
            }
        if out:
            return out

    block = entry.get("lineups") if isinstance(entry.get("lineups"), dict) else None
    if block:
        for side in ("home", "away"):
            players = block.get(side) or []
            names = [text(player.get("name")) for player in players if isinstance(player, dict)]
            names = [name for name in names if name]
            formation = text(block.get(f"formation_{side}"))
            if names or formation:
                out[side] = {"formation": formation, "status": None, "starters": names}
        if out:
            return out

    summary = entry.get("lineups_365") if isinstance(entry.get("lineups_365"), dict) else None
    if summary:
        for side in ("home", "away"):
            formation = text(summary.get(f"{side}_formation"))
            if formation:
                out[side] = {"formation": formation, "status": None, "starters": []}
    return out or None


def upcoming_entry(source: dict, lineups: dict[str, dict], logos: dict[str, str], now: dt.datetime) -> dict:
    home_en = text(source.get("home"))
    away_en = text(source.get("away"))
    kickoff = text(source.get("kickoff"))
    start = parse_iso(kickoff)
    countdown = None
    if start is not None:
        countdown = max(0, int((start - now).total_seconds()))
    channels = source.get("channels") if isinstance(source.get("channels"), list) else []
    return {
        "game_id": source.get("game_id"),
        "competition": text(source.get("competition")),
        "competition_ar": text(source.get("competition_ar")),
        "country_ar": text(source.get("country_ar")),
        "home": home_en,
        "away": away_en,
        "home_ar": text(source.get("home_ar")) or team_name_ar(home_en),
        "away_ar": text(source.get("away_ar")) or team_name_ar(away_en),
        "home_logo": logos.get(home_en.lower()) if home_en else None,
        "away_logo": logos.get(away_en.lower()) if away_en else None,
        "kickoff": kickoff,
        "status": text(source.get("status")),
        "countdown_seconds": countdown,
        "channel": text(source.get("channel")),
        "channel_ar": arabic_ok(source.get("channel_ar")) or text(source.get("channel_ar")),
        "channel_en": text(source.get("channel_en")),
        "platform": text(source.get("platform")),
        "platform_ar": arabic_ok(source.get("platform_ar")),
        "commentator": text(source.get("commentator")),
        "commentator_ar": arabic_ok(source.get("commentator_ar")),
        "satellites": source.get("satellites") if isinstance(source.get("satellites"), list) else [],
        "channels": channels,
        "venue": text(source.get("venue")),
        "venue_ar": arabic_ok(source.get("venue_ar")) or text(source.get("venue_ar")),
        "referee": text(source.get("referee")),
        "referee_ar": arabic_ok(source.get("referee_ar")),
        "lineups_available": source.get("lineups_available"),
        "expected_lineups": upcoming_lineups(source, lineups),
        "source": text(source.get("source")) or SOURCE_SCORES,
    }


def collect_upcoming(now: dt.datetime) -> int:
    payload = load_json(FIXTURES_PATH, None)
    matches = payload.get("matches") if isinstance(payload, dict) else None
    if not isinstance(matches, list) or not matches:
        print("fixtures.json مش موجود أو فاضي — مفيش حاجة تتعمل")
        return 1

    today = now.date()
    first = today + dt.timedelta(days=1)
    last = today + dt.timedelta(days=UPCOMING_DAYS)

    picked: list[dict] = []
    for entry in matches:
        if not isinstance(entry, dict):
            continue
        start = parse_iso(entry.get("kickoff"))
        if start is None:
            continue
        local_date = start.astimezone(now.tzinfo).date() if now.tzinfo else start.date()
        if first <= local_date <= last:
            picked.append(entry)
    picked.sort(key=lambda entry: parse_iso(entry.get("kickoff")) or now)
    print(f"upcoming: {len(picked)} مباراة من {first} لـ{last} (من {len(matches)} في fixtures.json)")

    if not picked:
        print("مفيش مباريات في النافذة — مش هيتكتب ملف")
        return 1

    logos = club_logos()
    lineups = lineups_games()
    entries = [upcoming_entry(entry, lineups, logos, now) for entry in picked]
    preserved = merge_by_game_id(entries, UPCOMING_PATH)

    by_competition: dict[str, int] = {}
    for entry in entries:
        label = entry.get("competition_ar") or entry.get("competition") or "غير معروف"
        by_competition[label] = by_competition.get(label, 0) + 1

    out = {
        "updated_at": now.isoformat(),
        "window_days": UPCOMING_DAYS,
        "window_from": first.isoformat(),
        "window_to": last.isoformat(),
        "source": f"{SOURCE_SCORES} + {SOURCE_CHANNELS}",
        "count": len(entries),
        "competitions": sorted(by_competition, key=lambda name: -by_competition[name]),
        "by_competition": [
            {"competition_ar": name, "count": count}
            for name, count in sorted(by_competition.items(), key=lambda item: -item[1])
        ],
        "note_ar": "countdown_seconds محسوب وقت بناء الملف — التطبيق يحسبه من kickoff عشان يفضل صح.",
        "matches": entries,
    }
    write_json(UPCOMING_PATH, out)

    def counted(field: str) -> int:
        return sum(1 for entry in entries if entry.get(field))

    satellites_count = sum(
        1
        for entry in entries
        if entry.get("satellites")
        or any((channel or {}).get("satellites") for channel in entry.get("channels") or [])
    )
    print(
        f"upcoming: {len(entries)} مباراة • قناة {counted('channel')} • معلق {counted('commentator')} • "
        f"أقمار {satellites_count} • محفوظ {preserved} • تشكيل {counted('expected_lineups')} • "
        f"شعارات {sum(1 for entry in entries if entry.get('home_logo') and entry.get('away_logo'))}"
    )
    return 0


# ---------------------------------------------------------------- الدمج والأرقام


def slim_result(entry: dict) -> dict:
    """ملخّص المباراة لـfixtures.json — من غير الأحداث والإحصائيات (حجم الملف)."""
    goals = [
        {
            "minute": goal.get("minute"),
            "team": goal.get("team"),
            "player": goal.get("player"),
            "player_ar": goal.get("player_ar"),
        }
        for goal in entry.get("goals") or []
        if isinstance(goal, dict)
    ]
    return {
        "game_id": entry.get("game_id"),
        "competition_ar": entry.get("competition_ar"),
        "round": entry.get("round"),
        "home": entry.get("home"),
        "away": entry.get("away"),
        "home_ar": entry.get("home_ar"),
        "away_ar": entry.get("away_ar"),
        "home_logo": entry.get("home_logo"),
        "away_logo": entry.get("away_logo"),
        "kickoff": entry.get("kickoff"),
        "status": entry.get("status"),
        "home_score": entry.get("home_score"),
        "away_score": entry.get("away_score"),
        "channel": entry.get("channel"),
        "channel_ar": entry.get("channel_ar"),
        "channel_en": entry.get("channel_en"),
        "platform": entry.get("platform"),
        "platform_ar": entry.get("platform_ar"),
        "commentator": entry.get("commentator"),
        "commentator_ar": entry.get("commentator_ar"),
        "satellites": entry.get("satellites") if isinstance(entry.get("satellites"), list) else [],
        "channels": entry.get("channels") if isinstance(entry.get("channels"), list) else [],
        "channel_source": entry.get("channel_source"),
        "venue_ar": entry.get("venue_ar"),
        "referee_ar": entry.get("referee_ar"),
        "goals": goals,
        "cards_count": len(entry.get("cards") or []),
        "substitutions_count": len(entry.get("substitutions") or []),
        "has_statistics": bool(entry.get("statistics")),
        "venue": entry.get("venue"),
        "referee": entry.get("referee"),
        "details_file": "docs/data/results_recent.json",
    }


def build_index(now: dt.datetime) -> int:
    results = load_json(RESULTS_PATH, None)
    upcoming = load_json(UPCOMING_PATH, None)
    result_matches = results.get("matches") if isinstance(results, dict) else None
    upcoming_matches = upcoming.get("matches") if isinstance(upcoming, dict) else None
    if not isinstance(result_matches, list) and not isinstance(upcoming_matches, list):
        print("مفيش ملفات نتايج ولا مباريات جاية — مفيش حاجة تتعمل")
        return 1
    result_matches = result_matches or []
    upcoming_matches = upcoming_matches or []

    def has(entry: dict, field: str) -> bool:
        return bool(entry.get(field))

    def full(entry: dict) -> bool:
        """كاملة البيانات = نتيجة + (أهداف أو 0-0) + إحصائيات + حكم + استاد + قناة."""
        score = isinstance(entry.get("home_score"), int) and isinstance(entry.get("away_score"), int)
        goals = bool(entry.get("goals")) or (
            entry.get("home_score") == 0 and entry.get("away_score") == 0
        )
        return bool(
            score
            and goals
            and entry.get("statistics")
            and entry.get("referee")
            and entry.get("venue")
            and entry.get("channel")
        )

    results_stats = {
        "window_days": PAST_DAYS,
        "window_from": (results or {}).get("window_from"),
        "window_to": (results or {}).get("window_to"),
        "matches": len(result_matches),
        "competitions": len({entry.get("competition_ar") or entry.get("competition") for entry in result_matches}),
        "with_score": sum(
            1
            for entry in result_matches
            if isinstance(entry.get("home_score"), int) and isinstance(entry.get("away_score"), int)
        ),
        "with_goals": sum(1 for entry in result_matches if has(entry, "goals")),
        "goals_total": sum(len(entry.get("goals") or []) for entry in result_matches),
        "with_assist": sum(
            1 for entry in result_matches for goal in entry.get("goals") or [] if goal.get("assist")
        ),
        "with_penalty": sum(
            1 for entry in result_matches for goal in entry.get("goals") or [] if goal.get("penalty")
        ),
        "with_cards": sum(1 for entry in result_matches if has(entry, "cards")),
        "cards_total": sum(len(entry.get("cards") or []) for entry in result_matches),
        "with_substitutions": sum(1 for entry in result_matches if has(entry, "substitutions")),
        "substitutions_total": sum(len(entry.get("substitutions") or []) for entry in result_matches),
        "with_statistics": sum(1 for entry in result_matches if has(entry, "statistics")),
        "with_possession": sum(
            1
            for entry in result_matches
            if isinstance(entry.get("statistics"), dict)
            and (entry["statistics"].get("home") or {}).get("possession") is not None
        ),
        "with_channel": sum(1 for entry in result_matches if has(entry, "channel")),
        "with_commentator": sum(1 for entry in result_matches if has(entry, "commentator")),
        "with_satellites": sum(1 for entry in result_matches if has(entry, "satellites")),
        "with_referee": sum(1 for entry in result_matches if has(entry, "referee")),
        "with_referee_ar": sum(1 for entry in result_matches if has(entry, "referee_ar")),
        "with_venue": sum(1 for entry in result_matches if has(entry, "venue")),
        "with_attendance": sum(1 for entry in result_matches if has(entry, "attendance")),
        "with_lineup": sum(1 for entry in result_matches if has(entry, "lineup")),
        "with_logos": sum(1 for entry in result_matches if entry.get("home_logo") and entry.get("away_logo")),
        "complete": sum(1 for entry in result_matches if full(entry)),
        "by_competition": (results or {}).get("by_competition") or [],
    }
    upcoming_stats = {
        "window_days": UPCOMING_DAYS,
        "window_from": (upcoming or {}).get("window_from"),
        "window_to": (upcoming or {}).get("window_to"),
        "matches": len(upcoming_matches),
        "competitions": len({entry.get("competition_ar") or entry.get("competition") for entry in upcoming_matches}),
        "with_channel": sum(1 for entry in upcoming_matches if has(entry, "channel")),
        "with_commentator": sum(1 for entry in upcoming_matches if has(entry, "commentator")),
        "with_satellites": sum(
            1
            for entry in upcoming_matches
            if has(entry, "satellites")
            or any((channel or {}).get("satellites") for channel in entry.get("channels") or [])
        ),
        "with_expected_lineups": sum(1 for entry in upcoming_matches if has(entry, "expected_lineups")),
        "with_starters": sum(
            1
            for entry in upcoming_matches
            if isinstance(entry.get("expected_lineups"), dict)
            and any((block or {}).get("starters") for block in entry["expected_lineups"].values())
        ),
        "with_venue": sum(1 for entry in upcoming_matches if has(entry, "venue")),
        "with_referee": sum(1 for entry in upcoming_matches if has(entry, "referee")),
        "with_logos": sum(1 for entry in upcoming_matches if entry.get("home_logo") and entry.get("away_logo")),
        "first_kickoff": upcoming_matches[0].get("kickoff") if upcoming_matches else None,
        "last_kickoff": upcoming_matches[-1].get("kickoff") if upcoming_matches else None,
        "by_competition": (upcoming or {}).get("by_competition") or [],
    }

    index = {
        "updated_at": now.isoformat(),
        "results": results_stats,
        "upcoming": upcoming_stats,
        "files": {
            "results_recent": "docs/data/results_recent.json (كل التفاصيل)",
            "fixtures_upcoming": "docs/data/fixtures_upcoming.json",
            "fixtures": "docs/data/fixtures.json (مفتاح results = ملخّص)",
            "details_cache": "docs/data/results_details.json",
        },
        "notes_ar": [
            "النتايج آخر 4 أيام = آخر جولة كاملة في كل بطولة (round في كل مباراة).",
            "«complete» = نتيجة + أهداف + إحصائيات + حكم + استاد + قناة.",
            "fixtures.json بياخد ملخّص النتائج بس (من غير الأحداث والإحصائيات) عشان حجم الملف؛ التفاصيل الكاملة في results_recent.json.",
            "القناة والمعلق للمباريات اللي خلصت من ملفات الوركر ويلا كورة — اللي مش متأكد منه بيتكتب null.",
            "التفاصيل بتتجاب على دفعات (حد أقصى لكل تشغيل) والباقي بيكمّل في التشغيل اللي بعده.",
        ],
    }
    write_json(INDEX_PATH, index)

    # دمج ملخّص النتائج في fixtures.json من غير ما تتغير matches
    fixtures = load_json(FIXTURES_PATH, None)
    if isinstance(fixtures, dict):
        fixtures["count"] = len(fixtures.get("matches") or [])
        fixtures["results"] = [slim_result(entry) for entry in result_matches]
        fixtures["results_count"] = len(result_matches)
        fixtures["results_window_days"] = PAST_DAYS
        fixtures["results_updated_at"] = now.isoformat()
        fixtures["results_full_file"] = "docs/data/results_recent.json"
        fixtures["upcoming_7d_count"] = len(upcoming_matches)
        fixtures["upcoming_7d_from"] = upcoming_stats["window_from"]
        fixtures["upcoming_7d_to"] = upcoming_stats["window_to"]
        write_json(FIXTURES_PATH, fixtures)
    else:
        print("fixtures.json مش موجود — الدمج اتخطى")

    print(
        f"index: نتايج {results_stats['matches']} مباراة • كاملة {results_stats['complete']} • "
        f"قناة {results_stats['with_channel']} • جاية {upcoming_stats['matches']} مباراة • "
        f"قناة {upcoming_stats['with_channel']} • تشكيل {upcoming_stats['with_expected_lineups']}"
    )
    return 0


# ---------------------------------------------------------------- main


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV — نتايج آخر 4 جولات والمباريات الجاية")
    parser.add_argument(
        "--only",
        choices=("results", "upcoming", "index", "all"),
        default="all",
        help="ينفّذ جزء واحد بس (الافتراضي: كله)",
    )
    args = parser.parse_args()

    now = now_cairo()
    status = 0
    if args.only in ("results", "all"):
        status = max(status, collect_results(now))
    if args.only in ("upcoming", "all"):
        status = max(status, collect_upcoming(now))
    if args.only in ("index", "all"):
        status = max(status, build_index(now))
    return status


if __name__ == "__main__":
    sys.exit(main())
