#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""last5_guard.py — حارس «آخر 5 مباريات» في بيانات Espi TV / Saqoula-TV.

القاعدة (عيب 19 ديسمبر 2026):
  last5_home / last5_away — وكذلك team_form.json و team_rich_cache.json — ما فيهاش أبدًا:
   • ماتش كيك أوفه في المستقبل (kickoff > الآن)
   • ماتش finished من غير نتيجة حقيقية (سكور ناقص أو سالب زي ‎-1--1‎)
   • صف مكرر
  وبعد التنظيف: الأحدث أولًا، وآخر 5 (وآخر 10 في team_form).

اللي اترجّع (RESTORE) متنسوخ حرفيًا من نسخة الريبو قبل كوميت browser-collect بتاع
2026-12-19T08:10Z (كوميت e9f29a4) — مفيش اختراع.
يتشغّل من scripts/preserve_fields.py و scripts/fill_channels_from_cache.py و
scripts/browser_sports_runner.py. التقرير: docs/data/last5_fix_report.json.
"""
from __future__ import annotations

import datetime as dt
import json
import os
import re
import sys

CAIRO = dt.timezone(dt.timedelta(hours=2))
LIMIT, FORM_LIMIT = 5, 10
DONE = {"finished", "ft", "ended", "fulltime", "full-time", "full_time", "انتهت", "aet", "pen"}
FILES = ("fixtures.json", "fixtures_upcoming.json")
REPORT = "last5_fix_report.json"

# صفوف موجودة في fixtures.json قبل كوميت e9f29a4 وضاعت لما المتصفح كتب فوق last5
RESTORE = {
    ("4886719", "last5_home"): [
        {"game_id": 4886733, "home": "الجيش الملكي", "away": "ديربان سيتي", "home_score": 3, "away_score": 1,
         "kickoff": "2026-11-28T21:00:00+02:00", "status": "finished", "competition": "الكونفدرالية الافريقية", "round": 1},
        {"game_id": 4795384, "home": "ديربان سيتي", "away": "باي يونايتد", "home_score": 3, "away_score": 1,
         "kickoff": "2026-11-24T19:30:00+02:00", "status": "finished", "competition": "الدوري الممتاز الجنوب أفريقي", "round": 11},
    ],
}


def now_cairo():
    return dt.datetime.now(CAIRO)


def parse_dt(value):
    if not isinstance(value, str) or not value.strip():
        return None
    text = value.strip()
    try:
        parsed = dt.datetime.fromisoformat(text.replace("Z", "+00:00"))
    except ValueError:
        parsed = None
        for fmt in ("%Y-%m-%d", "%d-%m-%Y", "%d/%m/%Y", "%d/%m/%y", "%d-%m-%y"):
            try:
                parsed = dt.datetime.strptime(text[:10] if fmt == "%Y-%m-%d" else text, fmt)
                break
            except ValueError:
                continue
    if parsed is None:
        return None
    return parsed if parsed.tzinfo else parsed.replace(tzinfo=CAIRO)


def to_int(value):
    if isinstance(value, bool) or value is None:
        return None
    if isinstance(value, (int, float)):
        return int(value)
    if isinstance(value, str) and re.fullmatch(r"\s*-?\d+\s*", value):
        return int(value.strip())
    return None


def kickoff_of(row):
    return parse_dt(row.get("kickoff") or row.get("startTime") or row.get("date") or row.get("utc"))


def row_key(row):
    gid = row.get("game_id") if row.get("game_id") is not None else row.get("id")
    if gid is not None:
        return "gid:%s" % gid
    home, away = row.get("home") or row.get("home_name"), row.get("away") or row.get("away_name")
    ko = str(row.get("kickoff") or row.get("startTime") or row.get("date") or row.get("utc") or "")[:13]
    if home and away:
        return "m:%s|%s|%s" % (home, away, ko)
    return "raw:%s|%s" % (str(row.get("raw"))[:80], ko) if row.get("raw") else None


def bad_reason(row, now):
    """سبب رفض صف last5، أو None لو خلص فعلًا وله نتيجة حقيقية وفي الماضي."""
    if not isinstance(row, dict):
        return "not_object"
    status = row.get("status")
    if isinstance(status, str) and status.strip() and status.strip().lower() not in DONE:
        return "status=%s" % status.strip()
    ko = kickoff_of(row)
    if ko is not None and ko > now:
        return "future_kickoff"
    if "home_score" in row or "away_score" in row:
        hs, as_ = to_int(row.get("home_score")), to_int(row.get("away_score"))
        if hs is None or as_ is None:
            return "missing_score"
        return "negative_score" if (hs < 0 or as_ < 0) else None
    return None if re.search(r"\d+\s*[-–:]\s*\d+", str(row.get("raw") or "")) else "no_score"


def clean_rows(rows, now=None, limit=LIMIT):
    """(الصفوف الصالحة مرتّبة وبدون تكرار, اللي اتشالت بأسبابها)."""
    now = now or now_cairo()
    kept, dropped, seen = [], [], set()
    for row in rows or []:
        reason = bad_reason(row, now)
        if reason:
            dropped.append({"reason": reason, "game_id": row.get("game_id") if isinstance(row, dict) else None})
            continue
        key = row_key(row)
        if key is not None and key in seen:
            dropped.append({"reason": "duplicate", "game_id": row.get("game_id")})
            continue
        if key is not None:
            seen.add(key)
        kept.append(row)
    kept.sort(key=lambda r: (kickoff_of(r).timestamp() if kickoff_of(r) else float("-inf")), reverse=True)
    if limit is not None and len(kept) > limit:
        dropped.extend({"reason": "extra_over_%d" % limit, "game_id": r.get("game_id")} for r in kept[limit:])
        kept = kept[:limit]
    return kept, dropped


def clean_last5(entry, now=None):
    """تنظيف last5_home/last5_away لمباراة واحدة في مكانها. يرجّع قائمة التغييرات."""
    if not isinstance(entry, dict):
        return []
    now = now or now_cairo()
    changes = []
    for field in ("last5_home", "last5_away"):
        cur = entry.get(field)
        if not isinstance(cur, list) or not cur:
            continue
        kept, dropped = clean_rows(cur, now)
        restored = []
        for row in RESTORE.get((str(entry.get("game_id")), field)) or []:
            if len(kept) >= LIMIT:
                break
            if bad_reason(row, now) or any(row_key(k) == row_key(row) for k in kept):
                continue
            kept.append(dict(row))
            restored.append({"game_id": row["game_id"], "score": "%s-%s" % (row["home_score"], row["away_score"]),
                             "kickoff": row["kickoff"], "source": "git:e9f29a4 fixtures.json"})
        if restored:
            kept, _ = clean_rows(kept, now)
        if kept != cur:
            entry[field] = kept
            changes.append({"game_id": entry.get("game_id"), "field": field, "before": len(cur), "after": len(kept),
                            "dropped": dropped, "restored": restored})
    return changes


def _indent_for(path):
    try:
        with open(path, encoding="utf-8") as fh:
            return bool(re.search(r"\n\s+\"", fh.read(400)))
    except OSError:
        return True


def _write(path, obj, indent):
    text = json.dumps(obj, ensure_ascii=False, indent=1) if indent else json.dumps(obj, ensure_ascii=False, separators=(",", ":"))
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        fh.write(text + "\n")
    os.replace(tmp, path)


def _read(path):
    try:
        with open(path, encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, ValueError):
        return None


def _clean_fixtures(path, now, out):
    obj = _read(path)
    if not isinstance(obj, dict):
        return False
    changed = False
    for bucket in ("matches", "results"):
        for entry in obj.get(bucket) or []:
            for change in clean_last5(entry, now):
                changed = True
                out["changes"].append(_with_file(change, os.path.basename(path), entry))
                out["dropped"] += len(change["dropped"])
                out["restored"] += len(change["restored"])
    if changed:
        _write(path, obj, _indent_for(path))
    return changed


def _with_file(change, name, entry):
    change = dict(change)
    change["file"] = name
    change["match"] = "%s x %s" % (entry.get("home_ar") or entry.get("home"), entry.get("away_ar") or entry.get("away"))
    return change


def _clean_team_form(path, now, out):
    obj = _read(path)
    if not isinstance(obj, dict):
        return False
    changed, teams, dropped_total = False, 0, 0
    for team_id in list(obj):
        team = obj[team_id]
        if not isinstance(team, dict) or not isinstance(team.get("matches"), list):
            continue
        kept, reasons, seen = [], {}, set()
        for row in team["matches"]:
            ko = kickoff_of(row) if isinstance(row, dict) else None
            gf, ga = (to_int(row.get("goals_for")), to_int(row.get("goals_against"))) if isinstance(row, dict) else (None, None)
            score = str(row.get("score") or "") if isinstance(row, dict) else ""
            if not isinstance(row, dict):
                reason = "not_object"
            elif ko is not None and ko > now:
                reason = "future_kickoff"
            elif gf is None or ga is None or gf < 0 or ga < 0 or not re.fullmatch(r"\d+-\d+", score) or row.get("result") not in ("W", "D", "L"):
                reason = "no_result"
            else:
                reason = None
            key = row.get("game_id") if isinstance(row, dict) and row.get("game_id") is not None else row_key(row) if isinstance(row, dict) else None
            if reason is None and key in seen:
                reason = "duplicate"
            if reason:
                reasons[reason] = reasons.get(reason, 0) + 1
                dropped_total += 1
                continue
            seen.add(key)
            kept.append(row)
        kept.sort(key=lambda r: str(r.get("kickoff") or r.get("date") or ""), reverse=True)
        if len(kept) > FORM_LIMIT:
            reasons["extra_over_%d" % FORM_LIMIT] = len(kept) - FORM_LIMIT
            dropped_total += len(kept) - FORM_LIMIT
            kept = kept[:FORM_LIMIT]
        if kept == team["matches"]:
            continue
        changed = True
        teams += 1
        if not kept:
            del obj[team_id]
            continue
        w = sum(1 for r in kept if r["result"] == "W")
        d = sum(1 for r in kept if r["result"] == "D")
        l = sum(1 for r in kept if r["result"] == "L")
        gf = sum(int(r["goals_for"]) for r in kept)
        ga = sum(int(r["goals_against"]) for r in kept)
        n = len(kept)
        streak_letter, streak = kept[0]["result"], 0
        for row in kept:
            if row["result"] != streak_letter:
                break
            streak += 1
        team.update({
            "matches": kept, "wins": w, "draws": d, "losses": l, "points": 3 * w + d,
            "points_per_game": round((3 * w + d) / n, 2), "goals_for": gf, "goals_against": ga,
            "goals_for_per_game": round(gf / n, 2), "goals_against_per_game": round(ga / n, 2),
            "clean_sheets": sum(1 for r in kept if int(r["goals_against"]) == 0),
            "failed_to_score": sum(1 for r in kept if int(r["goals_for"]) == 0),
            "form": "".join(r["result"] for r in reversed(kept)),
            "streak": {"result": streak_letter, "count": streak},
            "last_match_date": kept[0].get("date") or str(kept[0].get("kickoff") or "")[:10],
        })
        if teams <= 30:
            out["changes"].append({"file": "team_form.json", "team_id": team_id,
                                   "team": team.get("name_ar") or team.get("name"), "after": n,
                                   "dropped": reasons, "form": team["form"], "points": team["points"]})
    if changed:
        _write(path, obj, _indent_for(path))
        out["team_form_teams"] = teams
        out["team_form_dropped"] = dropped_total
    return changed


def _clean_cache(path, now, out):
    obj = _read(path)
    teams = obj.get("teams") if isinstance(obj, dict) else None
    if not isinstance(teams, dict):
        return False
    changed, dropped = False, 0
    for entry in teams.values():
        games = entry.get("games") if isinstance(entry, dict) else None
        if not isinstance(games, list):
            continue
        kept = []
        for game in games:
            if not isinstance(game, dict):
                continue
            start = parse_dt(game.get("startTime"))
            home, away = game.get("home") or {}, game.get("away") or {}
            hs, as_ = to_int(home.get("score")), to_int(away.get("score"))
            if start is not None and start > now:
                dropped += 1
                continue
            if to_int(game.get("statusGroup")) == 4 and (hs is None or as_ is None or hs < 0 or as_ < 0):
                dropped += 1
                continue
            kept.append(game)
        if len(kept) != len(games):
            entry["games"] = kept
            changed = True
    if changed:
        _write(path, obj, _indent_for(path))
        out["cache_dropped"] = dropped
    return changed


def run(data_dir="docs/data", now=None, write_report=True, dry_run=False):
    """نظّف last5 في كل ملفات docs/data المتأثرة، واكتب التقرير لو فيه تغيير."""
    now = now or now_cairo()
    out = {"updated_at": now.replace(microsecond=0).isoformat(),
           "rule_ar": ("last5_home/last5_away (وteam_form وteam_rich_cache): ممنوع ماتش في المستقبل "
                       "أو finished من غير نتيجة حقيقية أو صف مكرر — الأحدث أولًا وآخر 5."),
           "restored_from": "docs/data/fixtures.json @ git e9f29a4 (قبل browser-collect 2026-12-19T08:10Z)",
           "files": {}, "changes": [], "dropped": 0, "restored": 0,
           "team_form_teams": 0, "team_form_dropped": 0, "cache_dropped": 0}
    changed = False
    for name in FILES:
        path = os.path.join(data_dir, name)
        if os.path.exists(path):
            hit = _clean_fixtures(path, now, out)
            out["files"][name] = {"changed": hit}
            changed = changed or hit
    for name, fn in (("team_form.json", _clean_team_form), ("team_rich_cache.json", _clean_cache)):
        path = os.path.join(data_dir, name)
        if os.path.exists(path):
            hit = fn(path, now, out)
            out["files"][name] = {"changed": hit}
            changed = changed or hit
    out["changed"] = changed
    if write_report and not dry_run and (changed or not os.path.exists(os.path.join(data_dir, REPORT))):
        try:
            with open(os.path.join(data_dir, REPORT), "w", encoding="utf-8") as fh:
                fh.write(json.dumps(out, ensure_ascii=False, indent=1) + "\n")
        except OSError as error:
            print("last5_guard: report failed: %s" % error)
    print("last5_guard: changed=%s dropped=%s restored=%s team_form=%s/%s cache=%s" % (
        changed, out["dropped"], out["restored"], out["team_form_dropped"], out["team_form_teams"], out["cache_dropped"]))
    return out


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    data_dir = args[args.index("--data-dir") + 1] if "--data-dir" in args else "docs/data"
    run(data_dir, dry_run="--dry-run" in args)
    return 0


if __name__ == "__main__":
    sys.exit(main())
