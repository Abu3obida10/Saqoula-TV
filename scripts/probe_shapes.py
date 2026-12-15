#!/usr/bin/env python3
"""مؤقت: بيطبع شكل ردود 365scores اللي محتاجينها للتعديلات."""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import urllib.parse
import urllib.request
from collections import Counter

API = "https://webws.365scores.com/web"
BASE = {"appTypeId": 5, "langId": 1, "timezoneName": "Africa/Cairo", "userCountryId": 63}
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"


def get(path: str, **params):
    url = f"{API}{path}?{urllib.parse.urlencode({**BASE, **params})}"
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=45) as response:
        return json.loads(response.read().decode("utf-8", "replace"))


def short(value, limit=700) -> str:
    text = value if isinstance(value, str) else json.dumps(value, ensure_ascii=True)
    return text[:limit]


def finished_game_ids():
    path = pathlib.Path("docs/data/game_details.json")
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    games = data.get("games") or {}
    out = [int(k) for k, v in games.items() if v.get("status") == "finished"]
    if not out:
        out = [int(k) for k in games][:1]
    return out


ids = finished_game_ids()
print("finished game ids sample:", ids[:5])

for game_id in ids[:2]:
    print("=" * 70)
    print("GAME", game_id)
    payload = get("/game/", gameId=game_id)
    game = payload.get("game") or payload
    print("root keys:", list(game.keys()))
    for key in ("events", "statistics", "officials", "venue", "attendance", "hasLineups", "hasStats", "status"):
        if key not in game:
            print(f"-- {key}: MISSING")
            continue
        value = game[key]
        if isinstance(value, list):
            print(f"-- {key}: list[{len(value)}]")
        elif isinstance(value, dict):
            print(f"-- {key}: dict keys={list(value.keys())}")
        else:
            print(f"-- {key}: {short(value, 200)}")
    events = game.get("events") or []
    kinds = Counter(
        (event.get("typeId"), event.get("typeName"), event.get("subTypeName")) for event in events
    )
    print("event kinds:", kinds.most_common(20))
    for event in events[:3]:
        print("  event sample:", short(event, 900))
    stats = game.get("statistics")
    if isinstance(stats, list) and stats:
        print("statistics[0] keys:", list(stats[0].keys()))
        print("statistics[0]:", short(stats[0], 1200))
        print("statistics len:", len(stats))
    elif isinstance(stats, dict):
        print("statistics dict:", short(stats, 1200))
    print("keys with stat/atten/spec:", [k for k in game if any(w in k.lower() for w in ("stat", "atten", "spec"))])
    officials = game.get("officials") or []
    if officials:
        print("officials[0]:", short(officials[0], 400))
    print("venue:", short(game.get("venue"), 300))

print("=" * 70)
print("STANDINGS with groups")
for competition_id in (624, 7016, 6196, 552):
    try:
        payload = get("/standings/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    tables = payload.get("standings") or []
    print(f"competition {competition_id}: payload keys={list(payload.keys())} tables={len(tables)}")
    for index, table in enumerate(tables):
        rows = table.get("rows") or []
        print(f"   table[{index}] keys={list(table.keys())} rows={len(rows)} "
              f"name={short(str(table.get('displayName')), 120)} season={table.get('seasonNum')} "
              f"current={table.get('isCurrentStage')}")
        if rows:
            print(f"      row keys={list(rows[0].keys())}")
            print(f"      row[0]={short(rows[0], 500)}")
            groupish = [k for k in rows[0] if any(w in k.lower() for w in ("group", "stage", "sub"))]
            print(f"      group-ish row keys={groupish} sample={[rows[0].get(k) for k in groupish]}")
            if groupish and len(rows) > 8:
                print("      per-row groups:", [(r.get("position"), (r.get("competitor") or {}).get("name"),
                                                 [r.get(k) for k in groupish]) for r in rows[:12]])

print("=" * 70)
print("STATS TABLES")
for competition_id in (552, 11):
    try:
        payload = get("/stats/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    stats = payload.get("stats") or {}
    athletes = stats.get("athletesStats") or {}
    tables = athletes.get("tables") or []
    print(f"competition {competition_id}: athletesStats keys={list(athletes.keys())} tables={len(tables)}")
    for table in tables:
        rows = table.get("rows") or []
        print(f"   table name={short(str(table.get('name')), 60)} rows={len(rows)} keys={list(table.keys())}")
        if rows:
            print(f"      row keys={list(rows[0].keys())}")
            print(f"      first={short(rows[0], 500)}")

print("=" * 70)
print("KICKOFF TIMEZONE BEHAVIOUR")
today = dt.date.today()
window = {"sports": 1, "startDate": today.strftime("%d/%m/%Y"), "endDate": today.strftime("%d/%m/%Y")}
for zone in ("Africa/Cairo", "UTC"):
    try:
        payload = get("/games/allscores/", timezoneName=zone, **window)
    except Exception as error:  # noqa: BLE001
        print(f"zone {zone}: FAILED {error}")
        continue
    games = payload.get("games") or []
    sample = [(g.get("startTime"), g.get("statusText")) for g in games[:4]]
    print(f"zone {zone}: games={len(games)} startTime samples={sample}")
