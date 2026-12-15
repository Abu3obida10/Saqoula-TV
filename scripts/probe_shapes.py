#!/usr/bin/env python3
"""مؤقت: بيطبع شكل ردود 365scores اللي محتاجينها للتعديلات (إحصائيات/أحداث/مجموعات/جداول الهدافين/الوقت)."""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import urllib.parse
import urllib.request

API = "https://webws.365scores.com/web"
BASE = {"appTypeId": 5, "langId": 1, "timezoneName": "Africa/Cairo", "userCountryId": 63}
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"


def get(path: str, **params):
    url = f"{API}{path}?{urllib.parse.urlencode({**BASE, **params})}"
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=45) as response:
        return json.loads(response.read().decode("utf-8", "replace"))


def short(value) -> str:
    text = json.dumps(value, ensure_ascii=True) if not isinstance(value, str) else value
    return text[:400]


def shape(obj, depth=0, name="root"):
    pad = "  " * depth
    if isinstance(obj, dict):
        print(f"{pad}{name}: dict[{len(obj)}] keys={list(obj.keys())[:30]}")
        if depth < 2:
            for key, value in list(obj.items())[:30]:
                shape(value, depth + 1, key)
    elif isinstance(obj, list):
        print(f"{pad}{name}: list[{len(obj)}]")
        if obj and depth < 3:
            shape(obj[0], depth + 1, name + "[0]")
    else:
        print(f"{pad}{name}: {type(obj).__name__} = {short(obj)}")


def finished_game_id():
    path = pathlib.Path("docs/data/game_details.json")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None
    games = data.get("games") or {}
    for key, value in games.items():
        if value.get("status") == "finished":
            return int(key)
    for key in games:
        return int(key)
    return None


print("=" * 70)
print("1) GAME PAYLOAD")
game_id = finished_game_id()
print("game id:", game_id)
if game_id:
    payload = get("/game/", gameId=game_id)
    game = payload.get("game") or payload
    print("root keys:", list(game.keys()))
    for key in ("events", "statistics", "officials", "venue", "stadium", "attendance", "gameInfo", "status", "hasLineups"):
        if key in game:
            value = game[key]
            if isinstance(value, list):
                print(f"-- {key}: list[{len(value)}] first={short(value[0]) if value else None}")
            elif isinstance(value, dict):
                print(f"-- {key}: dict keys={list(value.keys())} sample={short(value)}")
            else:
                print(f"-- {key}: {short(value)}")
        else:
            print(f"-- {key}: MISSING")
    print("keys containing stat/atten/spec/tv/lineup:",
          [k for k in game if any(word in k.lower() for word in ("stat", "atten", "spec", "tv", "lineup"))])
    members = game.get("members") or []
    print("members:", len(members), "first:", short(members[0]) if members else None)

print("=" * 70)
print("2) STANDINGS (groups?)")
for competition_id in (624, 7016, 6196, 552):
    try:
        payload = get("/standings/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    tables = payload.get("standings") or []
    print(f"competition {competition_id}: payload keys={list(payload.keys())} tables={len(tables)}")
    for index, table in enumerate(tables[:3]):
        rows = table.get("rows") or []
        print(f"   table[{index}] keys={list(table.keys())}")
        print(f"      displayName={short(table.get('displayName'))} seasonNum={table.get('seasonNum')} "
              f"isCurrentStage={table.get('isCurrentStage')} rows={len(rows)}")
        if rows:
            print(f"      row keys={list(rows[0].keys())}")
            print(f"      row[0]={short(rows[0])}")
            groupish = [k for k in rows[0] if "group" in k.lower() or "stage" in k.lower()]
            print(f"      group-ish row keys={groupish}")
            if groupish:
                print("      groups sample:", {k: rows[0].get(k) for k in groupish})
        extra = [k for k in table if "group" in k.lower() or "has" in k.lower()]
        print(f"      table group-ish keys={extra}")

print("=" * 70)
print("3) STATS TABLES (goals/assists)")
for competition_id in (552, 11):
    try:
        payload = get("/stats/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    stats = payload.get("stats") or {}
    tables = (stats.get("athletesStats") or {}).get("tables") or []
    print(f"competition {competition_id}: athletesStats keys={list(stats.get('athletesStats', {}).keys())}")
    for table in tables:
        rows = table.get("rows") or []
        print(f"   table name={short(str(table.get('name')))} keys={list(table.keys())} rows={len(rows)}")
        if rows:
            print(f"      row keys={list(rows[0].keys())} first={short(rows[0])}")

print("=" * 70)
print("4) KICKOFF TIMEZONE BEHAVIOUR")
today = dt.date.today()
window = {"sports": 1, "startDate": today.strftime("%d/%m/%Y"), "endDate": today.strftime("%d/%m/%Y")}
for zone in ("Africa/Cairo", "UTC", "America/New_York"):
    try:
        payload = get("/games/allscores/", timezoneName=zone, **window)
    except Exception as error:  # noqa: BLE001
        print(f"zone {zone}: FAILED {error}")
        continue
    games = payload.get("games") or []
    sample = [(g.get("startTime"), g.get("statusText")) for g in games[:4]]
    print(f"zone {zone}: games={len(games)} startTime samples={sample}")
    meta = payload.get("meta") or {}
    if meta:
        print(f"   meta={short(meta)}")
