#!/usr/bin/env python3
"""مؤقت 2: إحصائيات المباراة + مجموعات الترتيب + بطولات بلا هدافين."""

from __future__ import annotations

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


def short(value, limit=900):
    return (value if isinstance(value, str) else json.dumps(value, ensure_ascii=True))[:limit]


def finished_game_ids():
    try:
        data = json.loads(pathlib.Path("docs/data/game_details.json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    games = data.get("games") or {}
    return [int(k) for k, v in games.items() if v.get("status") == "finished"][:2]


print("=" * 70)
print("1) GAME STATS ENDPOINT")
for game_id in finished_game_ids():
    for path in ("/game/stats/", "/game/statistics/"):
        try:
            payload = get(path, gameId=game_id)
        except Exception as error:  # noqa: BLE001
            print(f"{path} game {game_id}: FAILED {error}")
            continue
        keys = list(payload.keys()) if isinstance(payload, dict) else type(payload).__name__
        print(f"{path} game {game_id}: keys={keys}")
        stats = payload.get("statistics") if isinstance(payload, dict) else None
        if isinstance(stats, list):
            print(f"   statistics list[{len(stats)}]")
            for entry in stats[:2]:
                print("   entry keys:", list(entry.keys()))
                print("   entry:", short(entry, 1400))
        elif stats:
            print("   statistics:", short(stats, 1400))
        break

print("=" * 70)
print("2) STANDINGS GROUPS FIELD")
for competition_id in (624, 7016, 6196):
    try:
        payload = get("/standings/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    table = (payload.get("standings") or [{}])[0]
    print(f"competition {competition_id}: currentGroupCategory={short(table.get('currentGroupCategory'), 300)}")
    print(f"   groups={short(table.get('groups'), 900)}")
    print(f"   filterTypes={short(table.get('filterTypes'), 500)}")
    rows = table.get("rows") or []
    print(f"   rows={len(rows)} groupNum samples={[r.get('groupNum') for r in rows[:8]]}")

print("=" * 70)
print("3) COMPETITIONS WITHOUT SCORERS")
for competition_id in (7, 5452, 5582):
    try:
        payload = get("/stats/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    athletes = (payload.get("stats") or {}).get("athletesStats") or {}
    tables = athletes.get("tables") or []
    names = [t.get("name") for t in tables]
    print(f"competition {competition_id}: tables={len(tables)} names={names}")
    goals = next((t for t in tables if (t.get("name") or "").lower() == "goals"), None)
    if goals:
        rows = goals.get("rows") or []
        print(f"   goals rows={len(rows)} first={short(rows[0], 400) if rows else None}")
    print(f"   filters={short(athletes.get('filters'), 400)}")
