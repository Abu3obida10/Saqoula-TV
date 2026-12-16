#!/usr/bin/env python3
"""آخر 5 مواسم لكل فريق (مركز/نقاط/أهداف) — خطوة تانية على teams_rich.json.

ليه سكربت منفصل: 365scores بيرجّع في `/web/standings/?competitions=<id>` موسم
واحد بس (الحالي) وقائمة `seasons` جواها الموسم الحالي لوحده، فالسلبية الوحيدة
إننا ننقص رقم الموسم واحد واحد (current-1 .. current-5) ونتأكد إن الجدول
اللي رجع فعلاً بنفس الرقم المطلوب (ممنوع نكتب موسم غلط مكان موسم).

بيقرا: docs/data/teams_rich.json (اللي عمله collect_team_rich.py)
       docs/data/team_history_cache.json (كاش 12 ساعة)
وبيكتب: seasons_history جوه teams_rich.json + الكاش.

مفيش بيانات مخترعة: الموسم اللي المصدر ما بيرجّعوش = مش بيتكتب.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import sys
import time
import urllib.parse
import urllib.request

try:  # pragma: no cover
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None

TZ = "Africa/Cairo"
DATA_DIR = pathlib.Path("docs/data")
TEAMS_PATH = DATA_DIR / "teams_rich.json"
CACHE_PATH = DATA_DIR / "team_history_cache.json"

API_URL = "https://webws.365scores.com/web/standings/"
API_PARAMS = {
    "appTypeId": 5,
    "langId": 1,
    "timezoneName": TZ,
    "userCountryId": 63,
}
UA = (
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/122.0 Safari/537.36"
)
SOURCE = "365scores.com"
CACHE_TTL = dt.timedelta(hours=12)
SEASONS_BACK = 5


def now_cairo() -> dt.datetime:
    if ZoneInfo is not None:
        return dt.datetime.now(ZoneInfo(TZ))
    return dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))


def load(path: pathlib.Path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def dump(path: pathlib.Path, payload) -> None:
    path.write_text(
        json.dumps(payload, ensure_ascii=False, separators=(",", ":")) + "\n",
        encoding="utf-8",
    )
    print(f"wrote {path} ({path.stat().st_size / 1024:.0f} KB)")


def parse_iso(value):
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        return dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        return None


def int_value(value):
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, int):
        return value
    if isinstance(value, float):
        return int(value) if float(value).is_integer() else None
    if isinstance(value, str) and re.fullmatch(r"-?\d+", value.strip()):
        return int(value.strip())
    return None


def season_label(name, delta: int):
    """«2026/2027» − delta → «2025/2026» (نفس ترقيم المصدر، مش تخمين مركز)."""
    if not isinstance(name, str):
        return None
    years = [int(y) for y in re.findall(r"(?:19|20)\d{2}", name)]
    if len(years) == 2 and years[1] == years[0] + 1:
        return f"{years[0] - delta}/{years[1] - delta}"
    if len(years) == 1:
        return str(years[0] - delta)
    return None


def fetch_standings(competition_id: int, season_num: int):
    query = urllib.parse.urlencode(
        {**API_PARAMS, "competitions": competition_id, "seasonNum": season_num}
    )
    request = urllib.request.Request(
        f"{API_URL}?{query}",
        headers={
            "User-Agent": UA,
            "Accept": "application/json, text/plain, */*",
            "Accept-Language": "ar,en;q=0.8",
            "Referer": "https://www.365scores.com/",
        },
    )
    with urllib.request.urlopen(request, timeout=25) as response:
        return json.loads(response.read().decode("utf-8", errors="replace"))


def season_rows(payload, competition_id: int, season_num: int) -> list[dict]:
    rows = []
    for table in payload.get("standings") or []:
        if not isinstance(table, dict):
            continue
        if int_value(table.get("seasonNum")) not in (None, season_num):
            continue
        if int_value(table.get("competitionId")) not in (None, competition_id):
            continue
        for row in table.get("rows") or []:
            if not isinstance(row, dict):
                continue
            competitor = row.get("competitor") or {}
            team_id = int_value(competitor.get("id"))
            if team_id is None:
                continue
            entry = {
                "competition_id": competition_id,
                "season_num": season_num,
                "position": int_value(row.get("position")),
                "played": int_value(row.get("gamePlayed")),
                "wins": int_value(row.get("gamesWon")),
                "draws": int_value(row.get("gamesEven")),
                "losses": int_value(row.get("gamesLost")),
                "goals_for": int_value(row.get("for")),
                "goals_against": int_value(row.get("against")),
                "points": int_value(row.get("points")),
            }
            rows.append(
                {"team_id": team_id, "entry": {k: v for k, v in entry.items() if v is not None}}
            )
    return rows


def current_label(payload):
    for competition in payload.get("competitions") or []:
        if not isinstance(competition, dict):
            continue
        for season in competition.get("seasons") or []:
            if not isinstance(season, dict):
                continue
            if int_value(season.get("num")) == int_value(competition.get("currentSeasonNum")):
                return season.get("name")
    return None


def main() -> int:
    now = now_cairo()
    teams = load(TEAMS_PATH, None)
    if not isinstance(teams, dict) or not teams:
        print("مفيش teams_rich.json — شغّل collect_team_rich.py الأول")
        return 1
    cache = load(CACHE_PATH, {})
    cache = cache if isinstance(cache, dict) else {}
    stored = cache.get("teams") if isinstance(cache.get("teams"), dict) else {}
    meta = cache.get("competitions") if isinstance(cache.get("competitions"), dict) else {}

    # بطولة → الموسم الحالي (من الملفات نفسها)
    comps: dict[int, int] = {}
    names: dict[int, str] = {}
    for team in teams.values():
        if not isinstance(team, dict):
            continue
        comp_id = int_value(team.get("competition_id"))
        season = int_value(team.get("season"))
        if comp_id is None or season is None:
            continue
        comps.setdefault(comp_id, season)
        if team.get("competition"):
            names.setdefault(comp_id, team.get("competition"))

    fetched = 0
    for comp_id, season in sorted(comps.items()):
        info = meta.get(str(comp_id)) if isinstance(meta.get(str(comp_id)), dict) else {}
        stamped = parse_iso(info.get("fetched_at"))
        if stamped is not None and now - stamped <= CACHE_TTL:
            continue
        label = info.get("current_label")
        if not label:
            try:
                label = current_label(fetch_standings(comp_id, season))
            except Exception as error:  # noqa: BLE001
                print(f"  {comp_id}: season label failed ({error})")
                label = None
        done = []
        for step in range(1, SEASONS_BACK + 1):
            season_num = season - step
            try:
                payload = fetch_standings(comp_id, season_num)
            except Exception as error:  # noqa: BLE001
                print(f"  {names.get(comp_id, comp_id)} / {season_num}: failed ({error})")
                continue
            rows = season_rows(payload, comp_id, season_num)
            if not rows:
                continue
            season_name = season_label(label, step)
            for item in rows:
                entry = dict(item["entry"])
                if season_name:
                    entry["season"] = season_name
                history = stored.get(str(item["team_id"]))
                history = history if isinstance(history, list) else []
                history = [
                    old
                    for old in history
                    if not (
                        isinstance(old, dict)
                        and old.get("competition_id") == comp_id
                        and old.get("season_num") == season_num
                    )
                ]
                history.append(entry)
                history.sort(key=lambda old: (old.get("season_num") or 0), reverse=True)
                stored[str(item["team_id"])] = history
            done.append(season_num)
            time.sleep(0.1)
        meta[str(comp_id)] = {
            "fetched_at": now.isoformat(),
            "current_season": season,
            "current_label": label,
            "seasons_done": done,
        }
        fetched += 1
        print(f"  {names.get(comp_id, comp_id)} ({comp_id}): {len(done)} مواسم → {done}")
        time.sleep(0.12)

    cache.update(
        {
            "teams": stored,
            "competitions": meta,
            "updated_at": now.isoformat(),
            "source": SOURCE,
        }
    )
    dump(CACHE_PATH, cache)

    # دمج التاريخ جوه teams_rich.json (البطولة الأساسية لكل فريق بس)
    patched = 0
    for team_id, team in teams.items():
        if not isinstance(team, dict):
            continue
        comp_id = int_value(team.get("competition_id"))
        history = [
            item
            for item in (stored.get(str(team_id)) or [])
            if isinstance(item, dict) and item.get("competition_id") == comp_id
        ]
        history.sort(key=lambda item: item.get("season_num") or 0, reverse=True)
        if history:
            team["seasons_history"] = history[:SEASONS_BACK]
            patched += 1
        else:
            team.pop("seasons_history", None)
    dump(TEAMS_PATH, teams)

    print(
        f"history: {len(stored)} فرق ليها تاريخ · {patched}/{len(teams)} اتحدّثوا · بطولات {fetched} في التشغيلة"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
