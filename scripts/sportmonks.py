#!/usr/bin/env python3
"""SportMonks data collector + merger for Espi TV (entry point).

التفاصيل في scripts/sportmonks_api.py — ده نقطه التشغيل:
  python scripts/sportmonks.py               # سحب + دمج
  python scripts/sportmonks.py --merge-only  # دمج من الكاش من غير طلبات API
"""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from preserve_fields import merge_by_game_id  # noqa: E402
from sportmonks_api import *  # noqa: E402,F401,F403

# ------------------------------------------------------------------ merge phase


def team_same(a, b) -> bool:
    if not a or not b:
        return False
    if team_match is not None:
        try:
            return team_match.same_team(str(a), str(b))
        except Exception:  # noqa: BLE001
            pass
    return str(a).strip().lower() == str(b).strip().lower()


def team_key(name) -> str:
    if not name:
        return ""
    if team_match is not None:
        try:
            return team_match.key(str(name))
        except Exception:  # noqa: BLE001
            pass
    return re.sub(r"\s+", " ", str(name).strip().lower())


def match_fixture_entry(entry: dict, sm: dict, swapped: bool):
    h = (sm.get("away") if swapped else sm.get("home")) or {}
    a = (sm.get("home") if swapped else sm.get("away")) or {}
    return team_same(entry.get("home"), h.get("name")) and team_same(entry.get("away"), a.get("name"))


def find_fixture_for(pool: list, sm: dict):
    if not (sm.get("home") or {}).get("name") or not (sm.get("away") or {}).get("name"):
        return None, "no_names"
    ko = parse_any_iso(sm.get("kickoff") or sm.get("starting_at"))
    if ko is None:
        return None, "no_time"
    sm_day = ko.astimezone(CAIRO).date()
    hits = []
    for entry, day in pool:
        if abs((day - sm_day).days) > 1:
            continue
        if match_fixture_entry(entry, sm, False):
            hits.append((entry, False))
        elif match_fixture_entry(entry, sm, True):
            hits.append((entry, True))
    if len(hits) == 1:
        return hits[0], "ok"
    if not hits:
        return None, "no_team_match"
    return None, "ambiguous_%d" % len(hits)


def build_goals(sm: dict, swapped: bool):
    goals = []
    seen = set()
    for ev in sm.get("events") or []:
        tname = (ev.get("type") or "").strip().lower()
        if tname not in ("goal", "own goal", "penalty", "penalty goal"):
            continue
        if ev.get("player") is None:
            continue
        minute = ev.get("minute")
        team = ev.get("team")
        if swapped and team in ("home", "away"):
            team = "away" if team == "home" else "home"
        if team not in ("home", "away"):
            continue
        key = (int_or_none(minute), team, str(ev.get("player")))
        if key in seen:
            continue
        seen.add(key)
        goals.append({
            "minute": int_or_none(minute),
            "team": team,
            "player": ev.get("player"),
            "player_ar": None,
            "source": SOURCE,
        })
    goals.sort(key=lambda g: (g.get("minute") if g.get("minute") is not None else 999))
    return goals


def merge_fixture_entry(entry: dict, sm: dict, swapped: bool, stats: dict):
    fs = entry.get("field_sources") if isinstance(entry.get("field_sources"), dict) else {}
    entry["field_sources"] = fs

    def can_set(field):
        cur = entry.get(field)
        return (not filled(cur)) or fs.get(field) == SOURCE

    if can_set("kickoff") and sm.get("kickoff"):
        entry["kickoff"] = sm["kickoff"]
        fs["kickoff"] = SOURCE
        stats["kickoff"] += 1

    venue = sm.get("venue") or {}
    if venue.get("name") and can_set("venue"):
        entry["venue"] = venue["name"]
        fs["venue"] = SOURCE
        stats["venue"] += 1

    refs = sm.get("referees") or []
    if refs and can_set("referee"):
        entry["referee"] = refs[0]
        fs["referee"] = SOURCE
        stats["referee"] += 1

    sm_home_score = sm.get("home_score") if not swapped else sm.get("away_score")
    sm_away_score = sm.get("away_score") if not swapped else sm.get("home_score")
    if sm_home_score is not None and sm_away_score is not None and entry.get("home_score") is None and entry.get("away_score") is None:
        entry["home_score"] = int_or_none(sm_home_score)
        entry["away_score"] = int_or_none(sm_away_score)
        fs["home_score"] = SOURCE
        fs["away_score"] = SOURCE
        stats["scores"] += 1

    goals = build_goals(sm, swapped)
    if goals and not filled(entry.get("goals")):
        entry["goals"] = goals
        fs["goals"] = SOURCE
        stats["goals"] += 1

    lineups = sm.get("lineups") or {}
    lh, la = lineups.get("home") or [], lineups.get("away") or []
    if swapped:
        lh, la = la, lh
    if lh or la:
        entry["lineups_sportmonks"] = {"home": len(lh), "away": len(la), "source": SOURCE}
        fs["lineups_sportmonks"] = SOURCE
        stats["lineups"] += 1

    block = entry.get("sportmonks") if isinstance(entry.get("sportmonks"), dict) else {}
    block.update({
        "fixture_id": sm.get("id"),
        "league_id": sm.get("league_id"),
        "season_id": sm.get("season_id"),
        "starting_at": sm.get("starting_at"),
        "state": sm.get("state"),
        "source": SOURCE,
        "updated_at": sm.get("fetched_at"),
    })
    if venue.get("name"):
        block["venue"] = venue
    if refs:
        block["referees"] = refs
    if sm.get("home_score") is not None or sm.get("away_score") is not None:
        block["scores"] = {"home": sm.get("home_score"), "away": sm.get("away_score")}
    if sm.get("events"):
        block["events"] = sm["events"]
        stats["events"] += 1
    if lh or la:
        block["lineups"] = {"home": lh, "away": la}
        stats["lineups_detail"] += 1
    if sm.get("statistics"):
        block["statistics"] = sm["statistics"]
        stats["statistics"] += 1
    entry["sportmonks"] = block
    fs["sportmonks"] = SOURCE
    return True


def build_entry_pool(entries: list):
    pool = []
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        ko = parse_any_iso(entry.get("kickoff"))
        if ko is None:
            continue
        pool.append((entry, ko.astimezone(CAIRO).date()))
    return pool


def merge_fixtures_file(path: pathlib.Path, sm_items: list, stats: dict, keys=("matches",)):
    doc, original = load_json(path, None)
    if not isinstance(doc, dict):
        return
    pools = []
    targets = []
    for key in keys:
        rows = doc.get(key)
        if isinstance(rows, list):
            targets.append((key, rows))
            pools.append(build_entry_pool(rows))
    if not targets:
        return
    for sm in sm_items:
        matched = False
        for (key, rows), pool in zip(targets, pools):
            hit, why = find_fixture_for(pool, sm)
            if hit is None:
                if why.startswith("ambiguous"):
                    stats["ambiguous"] += 1
                continue
            entry, swapped = hit
            merge_fixture_entry(entry, sm, swapped, stats)
            stats["matched"] += 1
            stats["matched_" + key] = stats.get("matched_" + key, 0) + 1
            matched = True
        if not matched:
            stats["unmatched"] += 1
    for key, rows in targets:
        preserved = merge_by_game_id(rows, path, section=key)
        if preserved:
            stats["fields_preserved"] = stats.get("fields_preserved", 0) + preserved
    if write_json_like(path, doc, original):
        stats["files_written"].append(path.name)


def merge_standings(dataset: dict, stats: dict, season_to_competition: dict):
    path = DATA_DIR / "standings.json"
    doc, original = load_json(path, None)
    if not isinstance(doc, list):
        return
    for sid, blob in dataset.get("standings", {}).items():
        rows = blob.get("rows") or []
        if len(rows) < 4:
            continue
        names = [r.get("participant_name") for r in rows if r.get("participant_name")]
        if len(names) < 4:
            continue
        best = None
        for table in doc:
            if not isinstance(table, dict):
                continue
            trows = table.get("rows") or []
            team_names = [r.get("team") for r in trows if isinstance(r, dict) and r.get("team")]
            if len(team_names) < 4:
                continue
            hits = sum(1 for n in names if any(team_same(n, t) for t in team_names))
            score = hits / max(1, len(names))
            if score >= 0.6 and hits >= 4:
                if best is None or score > best[0]:
                    best = (score, table)
        if best is None:
            stats["seasons_unmatched"] += 1
            continue
        table = best[1]
        trows = table.get("rows") or []
        fetched_at = blob.get("fetched_at")
        table_updated = False
        mapping = (
            ("position", "position"), ("played", "played"), ("wins", "wins"), ("draws", "draws"),
            ("losses", "losses"), ("goals_for", "goals_for"), ("goals_against", "goals_against"),
            ("goal_diff", "goal_diff"), ("points", "points"), ("form", "form"),
        )
        for srow in rows:
            name = srow.get("participant_name")
            if not name:
                continue
            hit_row = None
            for trow in trows:
                if isinstance(trow, dict) and team_same(name, trow.get("team")):
                    hit_row = trow
                    break
            if hit_row is None:
                continue
            row_fs = hit_row.get("field_sources") if isinstance(hit_row.get("field_sources"), dict) else {}
            hit_row["field_sources"] = row_fs
            for sm_field, target_field in mapping:
                val = srow.get(sm_field)
                if val is None:
                    continue
                cur = hit_row.get(target_field)
                if cur is None or cur == "" or row_fs.get(target_field) == SOURCE:
                    if cur != val:
                        hit_row[target_field] = val
                        row_fs[target_field] = SOURCE
                        stats["fields_" + target_field] = stats.get("fields_" + target_field, 0) + 1
            hit_row["sportmonks"] = {
                "season_id": blob.get("season_id"),
                "league_id": blob.get("league_id"),
                "participant_id": srow.get("participant_id"),
                "position": srow.get("position"),
                "updated_at": fetched_at,
            }
            stats["rows_updated"] += 1
            table_updated = True
        if table_updated:
            table["sportmonks"] = {
                "season_id": blob.get("season_id"),
                "league_id": blob.get("league_id"),
                "updated_at": fetched_at,
            }
            stats["tables_matched"] += 1
            if table.get("competition_id") is not None and blob.get("season_id") is not None:
                season_to_competition[str(blob["season_id"])] = table.get("competition_id")
    if write_json_like(path, doc, original):
        stats["files_written"].append(path.name)


def player_names_match(a, b) -> bool:
    if not a or not b:
        return False
    if team_match is not None:
        na, nb = team_match.norm(str(a)), team_match.norm(str(b))
    else:
        na, nb = str(a).strip().lower(), str(b).strip().lower()
    return bool(na and nb and na == nb)


def merge_scorers(dataset: dict, stats: dict, season_to_competition: dict):
    for sid, blob in dataset.get("topscorers", {}).items():
        cid = season_to_competition.get(str(sid))
        if cid is None:
            stats["seasons_unmapped"] += 1
            continue
        path = DATA_DIR / ("scorers_%s.json" % cid)
        doc, original = load_json(path, None)
        if not isinstance(doc, dict) or not isinstance(doc.get("scorers"), list):
            stats["files_missing"] += 1
            continue
        rows = doc["scorers"]
        changed_any = False
        for item in blob.get("items") or []:
            pname = item.get("player_name")
            tname = item.get("team_name")
            if not pname:
                continue
            hit = None
            hits = 0
            for row in rows:
                if not isinstance(row, dict):
                    continue
                if not player_names_match(pname, row.get("name")):
                    continue
                if tname and row.get("team") and not team_same(tname, row.get("team")):
                    continue
                hit = row
                hits += 1
            if hits != 1:
                stats["players_unmatched"] += 1
                continue
            row_fs = hit.get("field_sources") if isinstance(hit.get("field_sources"), dict) else {}
            hit["field_sources"] = row_fs
            total = item.get("total")
            tname_sm = (item.get("type_name") or "").lower()
            if total is not None and hit.get("goals") is None and tname_sm in ("", "goal", "goals"):
                hit["goals"] = total
                row_fs["goals"] = SOURCE
                stats["fields_goals"] += 1
            hit["sportmonks"] = {
                "player_id": item.get("player_id"),
                "season_id": blob.get("season_id"),
                "position": item.get("position"),
                "total": total,
                "type": item.get("type_name"),
                "updated_at": blob.get("fetched_at"),
            }
            stats["rows_updated"] += 1
            changed_any = True
        if changed_any:
            doc["sportmonks"] = {
                "season_id": blob.get("season_id"),
                "league_id": blob.get("league_id"),
                "updated_at": blob.get("fetched_at"),
                "source": SOURCE,
            }
            if write_json_like(path, doc, original):
                stats["files_updated"] += 1


def merge_teams(dataset: dict, stats: dict):
    path = DATA_DIR / "teams_rich.json"
    doc, original = load_json(path, None)
    if not isinstance(doc, dict):
        return
    index: dict = {}
    for tid, val in doc.items():
        if not isinstance(val, dict):
            continue
        k = team_key(val.get("name"))
        if k:
            index.setdefault(k, []).append(tid)
    changed_any = False
    for sm_id, team in dataset.get("teams", {}).items():
        name = team.get("name")
        k = team_key(name)
        if not k:
            continue
        hits = index.get(k) or []
        if len(hits) != 1:
            stats["unmatched"] += 1
            continue
        val = doc.get(hits[0])
        if not isinstance(val, dict):
            continue
        val_fs = val.get("field_sources") if isinstance(val.get("field_sources"), dict) else {}
        if team.get("image_path") and (not filled(val.get("crest")) or val_fs.get("crest") == SOURCE):
            if val.get("crest") != team["image_path"]:
                val["crest"] = team["image_path"]
                stats["crests_filled"] += 1
            val_fs["crest"] = SOURCE
        if val_fs:
            val["field_sources"] = val_fs
        val["sportmonks"] = {
            "team_id": team.get("id"),
            "image_path": team.get("image_path"),
            "updated_at": team.get("fetched_at"),
        }
        stats["matched"] += 1
        changed_any = True
    if changed_any and write_json_like(path, doc, original):
        stats["files_written"].append(path.name)


def merge_players(dataset: dict, stats: dict):
    path = DATA_DIR / "players_rich.json"
    doc, original = load_json(path, None)
    if not isinstance(doc, dict) or not isinstance(doc.get("players"), dict):
        return
    players = doc["players"]
    by_name: dict = {}
    for pid, p in players.items():
        if not isinstance(p, dict):
            continue
        nm = p.get("name") or p.get("name_ar")
        if nm and team_match is not None:
            n = team_match.norm(str(nm))
        else:
            n = str(nm or "").strip().lower()
        if n:
            by_name.setdefault(n, []).append(pid)

    candidates = []
    for blob in dataset.get("topscorers", {}).values():
        for row in blob.get("items") or []:
            if row.get("player_name"):
                candidates.append({
                    "name": row.get("player_name"),
                    "team": row.get("team_name"),
                    "image": row.get("player_image"),
                    "player_id": row.get("player_id"),
                    "fetched_at": blob.get("fetched_at"),
                })
    for fx in dataset.get("fixtures", {}).values():
        lineups = fx.get("lineups") or {}
        for side in ("home", "away"):
            team_name = (fx.get(side) or {}).get("name")
            for p in lineups.get(side) or []:
                if p.get("name"):
                    candidates.append({
                        "name": p.get("name"),
                        "team": team_name,
                        "image": p.get("image"),
                        "player_id": p.get("player_id"),
                        "fetched_at": fx.get("fetched_at"),
                    })
    seen = set()
    changed_any = False
    for cand in candidates:
        if cand["name"] and team_match is not None:
            nm = team_match.norm(str(cand["name"]))
        else:
            nm = str(cand["name"]).strip().lower()
        hits = by_name.get(nm) or []
        if not hits:
            stats["unmatched"] += 1
            continue
        valid = []
        for pid in hits:
            p = players.get(pid)
            if not isinstance(p, dict):
                continue
            team = cand.get("team")
            if team and p.get("team") and not team_same(team, p.get("team")):
                continue
            valid.append(pid)
        if len(valid) != 1:
            stats["unmatched"] += 1
            continue
        pid = valid[0]
        key = (pid, cand.get("player_id"))
        if key in seen:
            continue
        seen.add(key)
        p = players[pid]
        p_fs = p.get("field_sources") if isinstance(p.get("field_sources"), dict) else {}
        if cand.get("image") and (not filled(p.get("image")) or p_fs.get("image") == SOURCE):
            if p.get("image") != cand["image"]:
                p["image"] = cand["image"]
                stats["images_filled"] += 1
            p_fs["image"] = SOURCE
        if p_fs:
            p["field_sources"] = p_fs
        p["sportmonks"] = {
            "player_id": cand.get("player_id"),
            "image_path": cand.get("image"),
            "updated_at": cand.get("fetched_at"),
        }
        stats["matched"] += 1
        changed_any = True
    if changed_any and write_json_like(path, doc, original):
        stats["files_written"].append(path.name)


def new_fixture_stats():
    return {
        "matched": 0, "unmatched": 0, "ambiguous": 0,
        "kickoff": 0, "venue": 0, "referee": 0, "scores": 0, "goals": 0,
        "lineups": 0, "lineups_detail": 0, "events": 0, "statistics": 0,
        "files_written": [],
    }


def run_merge(dataset: dict) -> dict:
    summary = {"files_written": []}
    fixtures = list((dataset.get("fixtures") or {}).values())
    smain = new_fixture_stats()
    merge_fixtures_file(DATA_DIR / "fixtures.json", fixtures, smain, keys=("matches", "results"))
    sup = new_fixture_stats()
    merge_fixtures_file(DATA_DIR / "fixtures_upcoming.json", fixtures, sup, keys=("matches",))
    summary["fixtures"] = smain
    summary["fixtures_upcoming"] = sup
    summary["files_written"] += smain["files_written"] + sup["files_written"]

    season_to_competition: dict = {}
    standings_stats = {
        "rows_updated": 0, "tables_matched": 0, "seasons_unmatched": 0,
        "fields_position": 0, "fields_played": 0, "fields_wins": 0, "fields_draws": 0,
        "fields_losses": 0, "fields_goals_for": 0, "fields_goals_against": 0,
        "fields_goal_diff": 0, "fields_points": 0, "fields_form": 0, "files_written": [],
    }
    merge_standings(dataset, standings_stats, season_to_competition)
    summary["standings"] = standings_stats
    summary["files_written"] += standings_stats["files_written"]

    scorers_stats = {
        "rows_updated": 0, "seasons_unmapped": 0, "files_missing": 0,
        "players_unmatched": 0, "fields_goals": 0, "files_updated": 0,
    }
    merge_scorers(dataset, scorers_stats, season_to_competition)
    summary["scorers"] = scorers_stats

    teams_stats = {"matched": 0, "unmatched": 0, "crests_filled": 0, "files_written": []}
    merge_teams(dataset, teams_stats)
    summary["teams"] = teams_stats
    summary["files_written"] += teams_stats["files_written"]

    players_stats = {"matched": 0, "unmatched": 0, "images_filled": 0, "files_written": []}
    merge_players(dataset, players_stats)
    summary["players"] = players_stats
    summary["files_written"] += players_stats["files_written"]
    summary["files_written"] = sorted(set(summary["files_written"]))
    return summary


def blank_report(now: datetime) -> dict:
    return {
        "updated_at": now.isoformat(timespec="seconds"),
        "source": SOURCE,
        "requests_sent": 0,
        "cache_hits": 0,
        "request_log": [],
        "errors": [],
        "rejected": [],
        "skipped_cached_errors": [],
        "rate_limit": {},
        "fixtures": {"endpoint": None, "fetch_include": None, "fetched": 0},
        "standings": {"seasons_fetched": 0},
        "scorers": {"seasons_fetched": 0},
        "leagues": {"fetched": 0},
        "teams": {"fetched": 0},
        "players": {"fetched": 0},
    }


def main(argv=None) -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--merge-only", action="store_true", help="ادمج من الكاش من غير أي طلبات API")
    args = parser.parse_args(argv)

    cache = load_cache()
    dataset = cache["dataset"]

    if args.merge_only:
        if not dataset.get("fixtures") and not dataset.get("standings"):
            print("sportmonks merge-only: مفيش داتا في الكاش")
            return 0
        summary = run_merge(dataset)
        print("sportmonks merge-only:", json.dumps(summary, ensure_ascii=False)[:1500])
        return 0

    token = (os.environ.get("SPORTMONKS_TOKEN") or "").strip()
    now = now_cairo()
    report = blank_report(now)
    if not token:
        report["errors"].append({"path": None, "status": None, "message": "SPORTMONKS_TOKEN missing"})
        write_json_like(REPORT_PATH, report, None)
        print("sportmonks: SPORTMONKS_TOKEN مش موجود — مش هيتعمل أي طلب")
        return 1

    client = Client(token, cache, report)
    try:
        fetch_fixtures(client, dataset, report, now)
        fetch_standings_and_scorers(client, dataset, report, now)
        fetch_teams_leagues(client, dataset, report, now)
    except BudgetExhausted as err:
        report["budget_note"] = str(err)
        print("sportmonks: وقفت السحب —", err)

    report["requests_in_last_hour"] = len([t for t in cache.get("request_times", []) if t > time.time() - 3600])
    report["budget"] = {"max_per_hour": MAX_PER_HOUR, "max_per_run": MAX_PER_RUN}
    report["dataset_sizes"] = {
        "fixtures": len(dataset.get("fixtures", {})),
        "standings_seasons": len(dataset.get("standings", {})),
        "topscorers_seasons": len(dataset.get("topscorers", {})),
        "teams": len(dataset.get("teams", {})),
        "leagues": len(dataset.get("leagues", {})),
    }
    lineup_players = 0
    for fx in dataset.get("fixtures", {}).values():
        for side in ("home", "away"):
            for p in ((fx.get("lineups") or {}).get(side) or []):
                if p.get("name"):
                    lineup_players += 1
    report["players"]["fetched"] = lineup_players
    save_cache(cache)

    summary = run_merge(dataset)
    report["merge"] = summary
    report["schema_probes"] = PROBES
    report["notes"] = []
    if not report["fixtures"].get("fetched"):
        report["notes"].append("مفيش مباريات راجعة من SportMonks في النافذة (±7 أيام)")
    write_json_like(REPORT_PATH, report, None)
    print("sportmonks:", json.dumps({k: report.get(k) for k in ("requests_sent", "cache_hits", "requests_in_last_hour")}, ensure_ascii=False))
    print("fixtures:", json.dumps(report["fixtures"], ensure_ascii=False))
    print("rejected:", json.dumps(report["rejected"][:6], ensure_ascii=False)[:1200])
    print("merge:", json.dumps(summary, ensure_ascii=False)[:1500])
    return 0


if __name__ == "__main__":
    sys.exit(main())
