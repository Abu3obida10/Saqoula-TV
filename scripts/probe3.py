#!/usr/bin/env python3
"""مؤقت 3: إيجاد endpoint إحصائيات المباراة + شكل stats لبطولة من غير هدافين."""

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


def short(value, limit=800):
    return (value if isinstance(value, str) else json.dumps(value, ensure_ascii=True))[:limit]


def finished_game_ids():
    try:
        data = json.loads(pathlib.Path("docs/data/game_details.json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    games = data.get("games") or {}
    return [int(k) for k, v in games.items() if v.get("status") == "finished"][:1]


game_id = (finished_game_ids() or [4741958])[0]
print("game", game_id)

variants = [
    ("/game/stats/", {"games": game_id}),
    ("/game/stats/", {"games": game_id, "sports": 1}),
    ("/game/stats/", {"gameId": game_id, "sports": 1}),
    ("/game/statistics/", {"games": game_id}),
    ("/stats/", {"games": game_id}),
    ("/game/", {"gameId": game_id, "withStatistics": "true"}),
]
for path, params in variants:
    try:
        payload = get(path, **params)
    except Exception as error:  # noqa: BLE001
        print(f"{path} {params}: FAILED {error}")
        continue
    print(f"{path} {params}: keys={list(payload.keys()) if isinstance(payload, dict) else type(payload).__name__}")
    for key in ("statistics", "game", "stats"):
        if isinstance(payload, dict) and key in payload:
            value = payload[key]
            print(f"   {key}: {short(value, 1500)}")

print("=" * 70)
payload = get("/game/", gameId=game_id)
game = payload.get("game") or payload
print("widgets:", short(game.get("widgets"), 1500))
print("topPerformers:", short(game.get("topPerformers"), 800))
print("playByPlay keys:", short(list((game.get("playByPlay") or {}).keys()), 300))
print("chartEvents:", short(game.get("chartEvents"), 400))

print("=" * 70)
for competition_id in (7, 5452, 5582):
    try:
        payload = get("/stats/", competitions=competition_id)
    except Exception as error:  # noqa: BLE001
        print(f"competition {competition_id}: FAILED {error}")
        continue
    athletes = (payload.get("stats") or {}).get("athletesStats")
    print(f"competition {competition_id}: athletesStats type={type(athletes).__name__} value={short(athletes, 700)}")
    tables = athletes.get("tables") if isinstance(athletes, dict) else athletes
    if isinstance(tables, list):
        print("   table names:", [t.get("name") for t in tables if isinstance(t, dict)])
