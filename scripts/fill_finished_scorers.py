#!/usr/bin/env python3
"""fill_finished_scorers.py — إظهار لاعيبة (هدافين) كل مباراة منتهية في كل الملفات.

1) results_details.json: أي مدخل مفيهوش أحداث أهداف (events) — يحوّل legacy_goals
   (نفس بيانات 365scores) لأحداث goal/penalty/own_goal حقيقية ويحطّ events_source.
2) fixtures.json (matches + results): أي مباراة منتهية أهدافها فاضية — تتملى من
   game_details.json ثم results_details.json ثم 365scores (web/game) بمصدر لكل حقل.
3) game_details.json: أي مباراة منتهية goals فاضية — تتملى بنفس الترتيب.
4) تقرير docs/data/finished_scorers_report.json بأرقام قبل/بعد.
"""
from __future__ import annotations
import datetime as dt
import json
import pathlib
import time
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA = ROOT / "docs" / "data"

FX_PATH = DATA / "fixtures.json"
GD_PATH = DATA / "game_details.json"
RD_PATH = DATA / "results_details.json"
REPORT_PATH = DATA / "finished_scorers_report.json"

API = "https://webws.365scores.com/web/game/?gameId={gid}&langId=27"


def clean(value):
    if value is None:
        return None
    text = str(value).strip()
    if not text or text.lower() in {"null", "nil", "undefined", "none", "n/a", "-", "—"}:
        return None
    return text


def named_goals(goals):
    out = []
    for g in goals or []:
        if not isinstance(g, dict):
            continue
        if clean(g.get("player")) or clean(g.get("player_ar")) or clean(g.get("name")):
            out.append(g)
    return out


def now_iso():
    return dt.datetime.now(dt.timezone(dt.timedelta(hours=2))).isoformat()


def http_json(url, timeout=12):
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            "(KHTML, like Gecko) Chrome/124.0 Safari/537.36",
            "Accept": "application/json",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8", "replace"))


def goals_from_365(game_id, attempts=2):
    """أهداف المباراة من 365scores web/game (نفس المصدر اللي التطبيق بيقرا منه)."""
    for attempt in range(attempts):
        try:
            body = http_json(API.format(gid=game_id))
            break
        except Exception as error:  # noqa: BLE001
            if attempt == attempts - 1:
                return [], f"365scores fetch failed: {error}"
            time.sleep(2)
    else:
        return [], "365scores fetch failed"

    game = body.get("game") if isinstance(body, dict) else None
    if not isinstance(game, dict):
        return [], "365scores: no game object"
    by_id, by_athlete = {}, {}
    for member in game.get("members") or []:
        if not isinstance(member, dict):
            continue
        if isinstance(member.get("id"), int):
            by_id[member["id"]] = member
        if isinstance(member.get("athleteId"), int):
            by_athlete.setdefault(member["athleteId"], member)

    home_id = (game.get("homeCompetitor") or {}).get("id")
    away_id = (game.get("awayCompetitor") or {}).get("id")
    goals = []
    for event in game.get("events") or []:
        if not isinstance(event, dict):
            continue
        kind = event.get("eventType") or {}
        if (kind.get("name") or "") != "Goal":
            continue
        competitor = event.get("competitorId")
        side = "home" if competitor == home_id else "away" if competitor == away_id else None
        if side is None:
            continue
        pid = event.get("playerId")
        member = by_id.get(pid) or by_athlete.get(pid) or {}
        minute = event.get("gameTime")
        assist = None
        for extra in event.get("extraPlayers") or []:
            helper = by_id.get(extra) or by_athlete.get(extra) or {}
            name = clean(helper.get("name"))
            if name:
                assist = name
                break
        sub_type = (kind.get("subTypeName") or "").lower()
        athlete_id = member.get("athleteId")
        image = clean(member.get("imageUrl"))
        if isinstance(athlete_id, int):
            image = (
                "https://imagecache.365scores.com/image/upload/f_png,w_100,h_100,c_fill,"
                "q_auto:eco,dpr_2/v1/Athletes/%d.png" % athlete_id
            )
        name = clean(member.get("name")) or clean(event.get("playerName"))
        if not name:
            continue
        goals.append(
            {
                "minute": int(minute) if isinstance(minute, (int, float)) and minute > 0 else None,
                "team": side,
                "player": name,
                "player_id": pid if isinstance(pid, int) else None,
                "player_image": image,
                "assist": assist,
                "own_goal": "own" in sub_type,
                "penalty": "penalty" in sub_type,
            }
        )
    goals.sort(key=lambda g: (g.get("minute") is None, g.get("minute") or 0))
    return goals, None


def fixture_goal(entry, team):
    return {
        "minute": entry.get("minute"),
        "team": team if team in ("home", "away") else ("away" if entry.get("own_goal") else "home"),
        "player": clean(entry.get("player")),
        "player_ar": clean(entry.get("player_ar")),
        "player_id": entry.get("player_id"),
        "player_image": clean(entry.get("player_image")),
        "assist": clean(entry.get("assist")),
        "assist_ar": clean(entry.get("assist_ar")),
        "own_goal": bool(entry.get("own_goal")),
        "penalty": bool(entry.get("penalty")),
    }


def legacy_to_events(goals):
    events = []
    for g in goals or []:
        if not isinstance(g, dict):
            continue
        player = clean(g.get("player")) or clean(g.get("player_ar")) or clean(g.get("name"))
        if not player:
            continue
        side = clean(g.get("team")) or clean(g.get("side"))
        if side not in ("home", "away"):
            side = "away" if g.get("own_goal") else "home"
        if g.get("own_goal"):
            kind, detail = "own_goal", "Own Goal"
        elif g.get("penalty"):
            kind, detail = "penalty", "Penalty"
        else:
            kind, detail = "goal", "Field Goal"
        related = []
        assist = clean(g.get("assist"))
        if assist:
            related.append(assist)
        events.append(
            {
                "minute": g.get("minute"),
                "added_time": int(g.get("added_time") or 0),
                "side": side,
                "type": kind,
                "detail": detail,
                "player": clean(g.get("player")),
                "player_ar": clean(g.get("player_ar")),
                "player_id": g.get("player_id"),
                "related": related or None,
            }
        )
    events.sort(key=lambda e: (e.get("minute") is None, e.get("minute") or 0))
    return events


def main():
    fixtures = json.loads(FX_PATH.read_text(encoding="utf-8"))
    game_details = json.loads(GD_PATH.read_text(encoding="utf-8"))
    results_details = json.loads(RD_PATH.read_text(encoding="utf-8"))

    games = game_details.setdefault("games", {})
    entries = results_details.setdefault("entries", {})

    changed_fixtures = False
    changed_details = False
    changed_results = False

    all_matches = {}
    for bucket in ("matches", "results"):
        for m in fixtures.get(bucket) or []:
            gid = m.get("game_id")
            if isinstance(gid, int):
                all_matches[gid] = m
    finished = [m for m in all_matches.values() if m.get("status") == "finished"]
    fixtures_empty_before = [
        m["game_id"]
        for m in finished
        if ((m.get("home_score") or 0) + (m.get("away_score") or 0)) > 0
        and not named_goals(m.get("goals"))
    ]
    gd_finished_before = [
        gid for gid, g in games.items() if g.get("status") == "finished" and not named_goals(g.get("goals"))
    ]
    rd_missing_before = [
        gid
        for gid in entries
        if not [e for e in (entries[gid].get("events") or []) if e.get("type") in ("goal", "penalty", "own_goal")]
    ]

    filled_records = []

    # 1) results_details: legacy_goals -> events
    for gid, entry in entries.items():
        goal_events = [
            e
            for e in (entry.get("events") or [])
            if isinstance(e, dict) and e.get("type") in ("goal", "penalty", "own_goal")
        ]
        if goal_events:
            continue
        legacy = named_goals(entry.get("legacy_goals"))
        source = "365scores.com (legacy_goals)"
        if not legacy:
            match = all_matches.get(int(gid)) if str(gid).isdigit() else None
            if match and named_goals(match.get("goals")):
                legacy = [
                    fixture_goal(g, g.get("team") or ("away" if g.get("own_goal") else "home"))
                    for g in named_goals(match.get("goals"))
                ]
                source = "fixtures.json (365scores.com)"
            else:
                gd = games.get(gid)
                if gd and named_goals(gd.get("goals")):
                    legacy = named_goals(gd.get("goals"))
                    source = "game_details.json (365scores.com)"
        if not legacy and str(gid).isdigit():
            fetched, _error = goals_from_365(int(gid))
            if fetched:
                legacy = fetched
                source = "365scores.com (web/game)"
        if not legacy:
            continue
        new_events = legacy_to_events(legacy)
        if not new_events:
            continue
        existing = [e for e in (entry.get("events") or []) if isinstance(e, dict)]
        merged = sorted(
            existing + new_events,
            key=lambda e: (
                e.get("minute") is None,
                e.get("minute") or 0,
                e.get("added_time") or 0,
            ),
        )
        entry["events"] = merged
        entry["events_source"] = source
        entry["goals_source"] = source
        filled_records.append(
            {"game_id": gid, "where": "results_details.events", "goals": len(new_events), "source": source}
        )
        changed_results = True

    # 2) fixtures.json: finished matches with empty goals
    for m in finished:
        gid = m["game_id"]
        score = (m.get("home_score") or 0) + (m.get("away_score") or 0)
        if score <= 0 or named_goals(m.get("goals")):
            continue
        source = None
        candidate = named_goals((games.get(str(gid)) or {}).get("goals"))
        if candidate:
            source = "game_details.json (365scores.com)"
        else:
            entry = entries.get(str(gid)) or {}
            legacy = named_goals(entry.get("legacy_goals"))
            if legacy:
                candidate = legacy
                source = "results_details.json (365scores.com)"
            else:
                goal_events = [
                    e
                    for e in (entry.get("events") or [])
                    if e.get("type") in ("goal", "penalty", "own_goal")
                ]
                if goal_events:
                    candidate = [fixture_goal(e, e.get("side") or "home") for e in goal_events]
                    source = "results_details.json (365scores.com)"
        if not candidate:
            fetched, _error = goals_from_365(gid)
            if fetched:
                candidate = fetched
                source = "365scores.com (web/game)"
        if not candidate or not source:
            continue
        m["goals"] = [
            {
                "minute": g.get("minute"),
                "team": g.get("team") or g.get("side") or "home",
                "player": clean(g.get("player")),
                "player_id": g.get("player_id"),
                "player_image": clean(g.get("player_image")),
                "assist": clean(g.get("assist")),
                "own_goal": bool(g.get("own_goal")),
                "penalty": bool(g.get("penalty")),
            }
            for g in candidate
        ]
        fs = m.get("field_sources") if isinstance(m.get("field_sources"), dict) else {}
        fs["goals"] = source
        m["field_sources"] = fs
        m["goals_source"] = source
        filled_records.append(
            {"game_id": gid, "where": "fixtures.goals", "goals": len(m["goals"]), "source": source}
        )
        changed_fixtures = True

    # 3) game_details.json: finished matches with empty goals
    for gid, g in games.items():
        if g.get("status") != "finished" or named_goals(g.get("goals")):
            continue
        source = None
        candidate = []
        entry = entries.get(str(gid)) or {}
        legacy = named_goals(entry.get("legacy_goals"))
        if legacy:
            candidate = [fixture_goal(x, x.get("team") or "home") for x in legacy]
            source = "results_details.json (365scores.com)"
        else:
            goal_events = [
                e for e in (entry.get("events") or []) if e.get("type") in ("goal", "penalty", "own_goal")
            ]
            if goal_events:
                candidate = [fixture_goal(e, e.get("side") or "home") for e in goal_events]
                source = "results_details.json (365scores.com)"
        if not candidate:
            match = all_matches.get(int(gid)) if str(gid).isdigit() else None
            if match and named_goals(match.get("goals")):
                candidate = [
                    fixture_goal(x, x.get("team") or ("away" if x.get("own_goal") else "home"))
                    for x in named_goals(match.get("goals"))
                ]
                source = "fixtures.json (365scores.com)"
        if not candidate and str(gid).isdigit():
            fetched, _error = goals_from_365(int(gid))
            if fetched:
                candidate = fetched
                source = "365scores.com (web/game)"
        if not candidate or not source:
            continue
        g["goals"] = candidate
        fs = g.get("field_sources") if isinstance(g.get("field_sources"), dict) else {}
        fs["goals"] = source
        g["field_sources"] = fs
        g["goals_source"] = source
        filled_records.append(
            {"game_id": gid, "where": "game_details.goals", "goals": len(candidate), "source": source}
        )
        changed_details = True

    fixtures_empty_after = [
        m["game_id"]
        for m in finished
        if ((m.get("home_score") or 0) + (m.get("away_score") or 0)) > 0
        and not named_goals(m.get("goals"))
    ]
    gd_finished_after = [
        gid for gid, g in games.items() if g.get("status") == "finished" and not named_goals(g.get("goals"))
    ]
    rd_missing_after = [
        gid
        for gid in entries
        if not [e for e in (entries[gid].get("events") or []) if e.get("type") in ("goal", "penalty", "own_goal")]
    ]

    stamp = now_iso()
    if changed_fixtures:
        fixtures["scorers_checked_at"] = stamp
        FX_PATH.write_text(json.dumps(fixtures, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    if changed_details:
        game_details["updated_at"] = stamp
        GD_PATH.write_text(json.dumps(game_details, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    if changed_results:
        results_details["updated_at"] = stamp
        RD_PATH.write_text(
            json.dumps(results_details, ensure_ascii=False, separators=(",", ":")), encoding="utf-8"
        )

    report = {
        "updated_at": stamp,
        "finished_matches": len(finished),
        "fixtures_empty_before": len(fixtures_empty_before),
        "fixtures_empty_after": len(fixtures_empty_after),
        "game_details_finished_empty_before": len(gd_finished_before),
        "game_details_finished_empty_after": len(gd_finished_after),
        "results_details_missing_goal_events_before": len(rd_missing_before),
        "results_details_missing_goal_events_after": len(rd_missing_after),
        "filled": len(filled_records),
        "filled_records": filled_records,
        "empty_fixture_ids_before": fixtures_empty_before,
        "empty_fixture_ids_after": fixtures_empty_after,
        "empty_results_details_ids_before": rd_missing_before,
        "empty_results_details_ids_after": rd_missing_after,
    }
    REPORT_PATH.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if not isinstance(v, list)}, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
