#!/usr/bin/env python3
import subprocess, sys, os, json
from pathlib import Path
os.chdir(Path(__file__).resolve().parent.parent)

# 1) patch collect_team_rich.py
p = Path("scripts/collect_team_rich.py")
s = p.read_text()
old_lineups = s[s.index("def load_lineups("):s.index("# ------------------------------------------------------------------ التجميع")]
new_lineups = '''def load_fixture_teams(teams: dict[int, dict]) -> dict[str, dict]:
    raw = load_json(DATA_DIR / "fixtures.json", {})
    matches = raw.get("matches") if isinstance(raw, dict) else None
    matches = list(matches or []) + list((raw.get("results") if isinstance(raw, dict) else None) or [])
    cand_en: dict[str, set[int]] = {}
    cand_ar: dict[str, set[int]] = {}
    for team_id, team in teams.items():
        for key, bucket in ((team.get("name"), cand_en), (team.get("name_ar"), cand_ar)):
            clean = norm_name(key)
            if clean:
                bucket.setdefault(clean, set()).add(team_id)

    def resolve(name_en, name_ar):
        for bucket, key in ((cand_en, name_en), (cand_en, name_ar), (cand_ar, name_ar), (cand_ar, name_en)):
            clean = norm_name(key)
            if not clean:
                continue
            ids = bucket.get(clean) or set()
            if len(ids) == 1:
                return next(iter(ids))
        return None

    out: dict[str, dict] = {}
    for match in matches:
        if not isinstance(match, dict) or match.get("game_id") is None:
            continue
        out[str(match.get("game_id"))] = {
            "home": resolve(match.get("home"), match.get("home_ar")),
            "away": resolve(match.get("away"), match.get("away_ar")),
        }
    return out


def load_lineups(teams: dict[int, dict], by_ar: dict, by_en: dict):
    """lineups.json: أعضاء التشكيلات (رقم القميص/المركز/الصورة) لكل فريق."""
    raw = load_json(DATA_DIR / "lineups.json", {})
    games = raw.get("games") if isinstance(raw, dict) else None
    fixture_teams = load_fixture_teams(teams)
    name_candidates: dict[str, set[int]] = {}
    for team_id, team in teams.items():
        for key in (team.get("name"), team.get("name_ar")):
            clean = norm_name(key)
            if clean:
                name_candidates.setdefault(clean, set()).add(team_id)

    def team_for(game_id, side: str, block: dict):
        mapped = fixture_teams.get(str(game_id)) or {}
        team_id = mapped.get(side)
        if team_id in teams:
            return team_id
        # fallback للأسماء الفريدة فقط: ممنوع تخمين فريقين بنفس الاسم زي «الأهلي»
        ids = name_candidates.get(norm_name(block.get("team"))) or set()
        return next(iter(ids)) if len(ids) == 1 else None

    squads: dict[int, dict[int, dict]] = {}
    for game_id, game in (games or {}).items():
        if not isinstance(game, dict):
            continue
        for side in ("home", "away"):
            block = game.get(side)
            if not isinstance(block, dict):
                continue
            team_id = team_for(game_id, side, block)
            if team_id is None:
                continue
            bucket = squads.setdefault(team_id, {})
            for group in ("starters", "bench"):
                for player in block.get(group) or []:
                    if not isinstance(player, dict):
                        continue
                    # id هو معرّف 365scores المستخدم في player_stats/scorers؛ athlete_id في بيانات المتصفح معرّف داخلي مختلف
                    player_id = int_value(player.get("id")) or int_value(player.get("athlete_id"))
                    if player_id is None:
                        continue
                    current = bucket.setdefault(player_id, {})
                    current["number"] = current.get("number") or int_value(player.get("number"))
                    current["position"] = current.get("position") or player.get("position")
                    current["position_ar"] = current.get("position_ar") or player.get("position_ar")
                    current["name_ar"] = current.get("name_ar") or player.get("name_ar")
                    current["name"] = current.get("name") or player.get("name")
                    current["image"] = current.get("image") or player.get("image")
    return squads


'''
s = s.replace(old_lineups, new_lineups)
s = s.replace('''            "crest": team.get("crest"),
''', '''            "crest": team.get("crest"),
            "crest_source": team.get("crest_source"),
''')
old_players = '    players = build_players(teams, squads_raw, player_stats, scorers, names_ar, by_en)' + chr(10) + '    squads = build_squads(players, squads_raw)'
new_players = '''    players = build_players(teams, squads_raw, player_stats, scorers, names_ar, by_en)

    # استكمال الصور من آخر نسخة منشورة (إثراء مزوّدين) بدون تغطية أي بيانات جديدة
    prev_players = load_json(OUT_PLAYERS, {})
    prev_players = prev_players.get("players") if isinstance(prev_players, dict) else None
    prev_squads = load_json(OUT_SQUADS, {})
    prev_images = {}
    if isinstance(prev_players, dict):
        for pid, row in prev_players.items():
            if isinstance(row, dict) and row.get("image"):
                prev_images[str(pid)] = row
    if isinstance(prev_squads, dict):
        for rows in prev_squads.values():
            for row in rows if isinstance(rows, list) else []:
                if isinstance(row, dict) and row.get("image") and str(row.get("player_id")) not in prev_images:
                    prev_images[str(row.get("player_id"))] = row
    for player_id, entry in players.items():
        if not entry.get("image"):
            old = prev_images.get(str(player_id))
            if old:
                entry["image"] = old.get("image")
                if old.get("image_source"):
                    entry["image_source"] = old.get("image_source")

    prev_teams = load_json(OUT_TEAMS, {})
    if isinstance(prev_teams, dict):
        for team_id, team in teams.items():
            if not team.get("crest"):
                old_team = prev_teams.get(str(team_id))
                if isinstance(old_team, dict) and old_team.get("crest"):
                    team["crest"] = old_team.get("crest")
                    if old_team.get("crest_source"):
                        team["crest_source"] = old_team.get("crest_source")

    squads = build_squads(players, squads_raw)'''
assert old_players in s
s = s.replace(old_players, new_players)
old_rep = '''            "form_matches_total": sum(len(rows.get("matches") or []) for rows in team_form.values()),
        },'''
new_rep = '''            "form_matches_total": sum(len(rows.get("matches") or []) for rows in team_form.values()),
            "teams_with_crest": coverage(list(teams_rich.values()), "crest"),
        },
        "crests_from_thesportsdb": sum(
            1 for row in teams_rich.values() if row.get("crest_source") == "thesportsdb.com"
        ),'''
assert old_rep in s
s = s.replace(old_rep, new_rep)
p.write_text(s)

# 2) restore enrichment + merge old lineups + prevent recurrence
def git_file(ref, path):
    return subprocess.check_output(["git", "show", f"{ref}:{path}"]).decode("utf-8")
DATA = Path("docs/data")
A = "f34afd27d872451662a9ca2a7e03e36c9aefb53a"
B = "ad38140a169825cfc45ace50992d82e3d867e494"
ot, op, osq = (json.loads(git_file(A, "docs/data/" + n)) for n in ("teams_rich.json", "players_rich.json", "squads.json"))
teams = json.loads((DATA/"teams_rich.json").read_text())
ca = 0
for tid, row in teams.items():
    old = ot.get(tid)
    if isinstance(row, dict) and isinstance(old, dict) and not row.get("crest") and old.get("crest"):
        row["crest"] = old["crest"]
        if old.get("crest_source"):
            row["crest_source"] = old["crest_source"]
        ca += 1
(DATA/"teams_rich.json").write_text(json.dumps(teams, ensure_ascii=False, separators=(",", ":")) + chr(10))
pp = json.loads((DATA/"players_rich.json").read_text())
opm = op.get("players") or {}
ia = 0
for pid, row in (pp.get("players") or {}).items():
    old = opm.get(pid)
    if isinstance(row, dict) and isinstance(old, dict) and not row.get("image") and old.get("image"):
        row["image"] = old["image"]
        if old.get("image_source"):
            row["image_source"] = old["image_source"]
        ia += 1
(DATA/"players_rich.json").write_text(json.dumps(pp, ensure_ascii=False, separators=(",", ":")) + chr(10))
sq = json.loads((DATA/"squads.json").read_text())
oimg = {}
for rows in osq.values() if isinstance(osq, dict) else []:
    for r in rows if isinstance(rows, list) else []:
        if isinstance(r, dict) and r.get("image") and r.get("player_id") is not None:
            oimg[str(r["player_id"])] = (r.get("image"), r.get("image_source"))
for rows in sq.values() if isinstance(sq, dict) else []:
    for r in rows if isinstance(rows, list) else []:
        if isinstance(r, dict) and not r.get("image"):
            hit = oimg.get(str(r.get("player_id")))
            if hit:
                r["image"] = hit[0]
                if hit[1]:
                    r["image_source"] = hit[1]
(DATA/"squads.json").write_text(json.dumps(sq, ensure_ascii=False, separators=(",", ":")) + chr(10))
print("enrichment restored", ca, ia)

old_l = json.loads(git_file(B, "docs/data/lineups.json"))
lu = json.loads((DATA/"lineups.json").read_text())
og = old_l.get("games") or {}
ng = lu.get("games") or {}
oimgs = {}
for g in og.values():
    if not isinstance(g, dict):
        continue
    for side in ("home", "away"):
        b = g.get(side)
        if isinstance(b, dict):
            for grp in ("starters", "bench"):
                for x in b.get(grp) or []:
                    if isinstance(x, dict) and (x.get("id") or x.get("athlete_id")) is not None and x.get("image"):
                        oimgs.setdefault(str(x.get("id") or x.get("athlete_id")), x["image"])
merged = dict(ng)
for gid, g in og.items():
    if gid not in merged:
        merged[gid] = g
ib = 0
for g in merged.values():
    if not isinstance(g, dict):
        continue
    for side in ("home", "away"):
        b = g.get(side)
        if isinstance(b, dict):
            for grp in ("starters", "bench"):
                for x in b.get(grp) or []:
                    if not isinstance(x, dict):
                        continue
                    if x.get("id") is None and x.get("athlete_id") is not None:
                        x["id"] = x.get("athlete_id")
                    if not x.get("image"):
                        pid = x.get("id") or x.get("athlete_id")
                        img = oimgs.get(str(pid)) if pid is not None else None
                        if img:
                            x["image"] = img
                            ib += 1
lu["games"] = merged
(DATA/"lineups.json").write_text(json.dumps(lu, ensure_ascii=False, separators=(",", ":")) + chr(10))
print("lineups", len(ng), "->", len(merged), "images", ib)

p = Path("scripts/collect_lineups.py")
s = p.read_text()
needle = "    games = {key: value for key, value in games.items() if key in wanted}"
assert s.count(needle) == 1, s.count(needle)
s = s.replace(needle, '''    _cutoff = now - dt.timedelta(days=10)
    games = {
        key: value
        for key, value in games.items()
        if key in wanted
        or (
            isinstance(value, dict)
            and parse_iso(value.get("checked_at")) is not None
            and parse_iso(value.get("checked_at")) >= _cutoff
        )
    }''')
p.write_text(s)
p = Path("scripts/browser_sports_collect.py")
s = p.read_text()
start = s.index("def app_line(")
end = s.index(chr(10) + "    games[gid]=", start)
helper = '''
    def _keep_images(new_side, old_side):
        old_by = {}
        if isinstance(old_side, dict):
            for bk in ("starters", "bench"):
                for pl in old_side.get(bk) or []:
                    if isinstance(pl, dict) and (pl.get("id") or pl.get("athlete_id")):
                        old_by[str(pl.get("id") or pl.get("athlete_id"))] = pl
        if isinstance(new_side, dict):
            for bk in ("starters", "bench"):
                for pl in new_side.get(bk) or []:
                    if not isinstance(pl, dict):
                        continue
                    pid = str(pl.get("id") or pl.get("athlete_id") or "")
                    old_pl = old_by.get(pid) or {}
                    if not pl.get("image") and old_pl.get("image"):
                        pl["image"] = old_pl.get("image")
                    if not pl.get("name") and old_pl.get("name"):
                        pl["name"] = old_pl.get("name")
                    if not pl.get("number") and old_pl.get("number"):
                        pl["number"] = old_pl.get("number")
                    if not pl.get("position") and old_pl.get("position"):
                        pl["position"] = old_pl.get("position")
    _keep_images(home, cur.get("home"))
    _keep_images(away, cur.get("away"))'''
s = s[:end] + chr(10) + helper.lstrip(chr(10)) + s[end:]
p.write_text(s)

before_report = json.loads((DATA/"teams_rich_report.json").read_text())
before = {"report": before_report.get("totals", {}), "squad_sizes": before_report.get("squad_sizes", {}),
          "sizes": {n: (DATA/n).stat().st_size for n in ("lineups.json","teams_rich.json","team_form.json","squads.json","players_rich.json","teams_rich_report.json")}}
Path("/tmp/before_fix.json").write_text(json.dumps(before, ensure_ascii=False))

# 3) compile + regenerate
for f in ("scripts/collect_team_rich.py", "scripts/collect_lineups.py", "scripts/browser_sports_collect.py"):
    subprocess.run([sys.executable, "-m", "py_compile", f], check=True)
subprocess.run([sys.executable, "scripts/collect_team_rich.py", "--offline"], check=True)

# 4) validate + report
before = json.loads(Path("/tmp/before_fix.json").read_text())
files = ["lineups.json","teams_rich.json","team_form.json","squads.json","players_rich.json","teams_rich_report.json","team_rich_cache.json","team_history_cache.json"]
parsed = {f: json.loads((DATA/f).read_text()) for f in files}
report = parsed["teams_rich_report.json"]; totals = report["totals"]
target = {"teams":974,"teams_with_table_numbers":974,"teams_with_recent_10":963,"teams_with_seasons_history":187,"teams_with_top_scorer":155,"teams_with_top_assister":63,"teams_with_squad":188,"teams_with_match_stats":98,"players":2850,"players_with_number":1856,"players_with_position":1928,"players_with_image":2086,"players_with_goals":519,"players_with_assists":331,"players_with_rating":703,"players_with_arabic_name":2566,"players_with_cards":559,"teams_with_crest":922}
checks = {}
for k, want in target.items():
    got = totals.get(k, 0); checks[k] = {"target_0713": want, "now": got, "ok": got >= want}
    assert got >= want, f"{k}: {got} < {want}"
teams = parsed["teams_rich.json"]
ts = (teams.get("8200", {}).get("top_scorer") or {})
assert ts.get("name") != "Ivan Toney" and ts.get("player_id") != 38192, "Ahly still has Ivan Toney"
squads = parsed["squads.json"]; players = parsed["players_rich.json"]["players"]
wrong = []; dups = []
for tid, rows in squads.items():
    if not isinstance(rows, list):
        continue
    seen = set()
    for p in rows:
        pid = int(p.get("player_id") or 0)
        if p.get("team_id") != int(tid):
            wrong.append((tid, pid))
        if pid in seen:
            dups.append((tid, pid))
        seen.add(pid)
        pr = players.get(str(pid))
        if isinstance(pr, dict) and pr.get("team_id") != int(tid):
            wrong.append((tid, pid))
for tid, row in teams.items():
    ids = {int(p.get("player_id")) for p in (squads.get(tid) or []) if isinstance(p, dict)}
    for key in ("top_scorer","top_assister"):
        p = row.get(key) or {}
        if p.get("player_id") is not None and int(p["player_id"]) not in ids:
            wrong.append((tid, p["player_id"]))
print("wrong", len(wrong), wrong[:5], "dups", len(dups))
assert not wrong and not dups
old_ref = {f: int(subprocess.check_output(["git","cat-file","-s",f"{B}:docs/data/{f}"]).decode().strip()) for f in ("lineups.json","teams_rich.json","squads.json","players_rich.json")}
after_sizes = {f: (DATA/f).stat().st_size for f in before["sizes"]}
for f, ref in old_ref.items():
    assert after_sizes[f] >= ref, f"{f} smaller than 0713 {after_sizes[f]}<{ref}"
    assert after_sizes[f] >= int(before["sizes"][f]*0.95), f"{f} smaller than before"
    print("size", f, "before", before["sizes"][f], "after", after_sizes[f], "ref0713", ref)
repair = {"updated_at": report.get("updated_at"), "issue": "تراجُع تغطية teams_rich في 19:46 + إيفان توني منسوب للأهلي المصري",
 "cause": ["collect_team_rich.py كان يستخدم athlete_id قبل id في lineups.json", "load_lineups كان يطابق الأسماء العربية مباشرة فاختلط الأهلي المصري بأهلي جدة", "collect_lineups.py كان يقلم lineups.json لمباريات النافذة (70 إلى 52)", "teams_rich_report.json فقد teams_with_crest وحقول إثراء المزوّدين"],
 "fixes": ["id قبل athlete_id وربط الفريق من game_id عبر fixtures.json", "دمج lineups القديمة واسترجاع الصور والشعارات", "collect_lineups يحتفظ بالمباريات الحديثة 10 أيام وbrowser لا يمسح الصور", "إرجاع teams_with_crest و crests_from_thesportsdb"],
 "target_0713": target, "before_1946": before["report"], "after": totals, "squad_sizes_before": before["squad_sizes"], "squad_sizes_after": report.get("squad_sizes"),
 "checks": checks, "wrong_team_links": len(wrong), "duplicate_rosters": len(dups), "sizes_before_bytes": before["sizes"], "sizes_after_bytes": after_sizes, "sizes_0713_bytes": old_ref}
(DATA/"teams_rich_repair_report.json").write_text(json.dumps(repair, ensure_ascii=False, indent=2) + chr(10))
print("AFTER", json.dumps(totals, ensure_ascii=False))
print("FOCUS", json.dumps(report.get("focus"), ensure_ascii=False))
print("VALIDATION OK")

# 5) commit everything + delete temp files in same commit
subprocess.run(["git", "config", "user.name", "saqoula-data"], check=True)
subprocess.run(["git", "config", "user.email", "actions@users.noreply.github.com"], check=True)
subprocess.run(["git", "add", "docs/data", "scripts"], check=True)
for f in (".github/workflows/tmp-fix-rich.yml", "scripts/_tmp_fix_rich.py"):
    subprocess.run(["git", "rm", "-f", f], check=False)
if subprocess.run(["git", "diff", "--cached", "--quiet"]).returncode == 0:
    sys.exit(0)
msg = "data: استرجاع تغطية teams_rich بعد تراجُع 19:46 — إصلاح معرّف اللاعب وربط الفريق بالـfixture + دمج التشكيلات القديمة + تقرير إصلاح [skip ci]"
subprocess.run(["git", "commit", "-m", msg], check=True)
for attempt in range(1, 6):
    if subprocess.run(["git", "pull", "--rebase", "--autostash", "origin", "main"]).returncode == 0:
        if subprocess.run(["git", "push", "origin", "HEAD:main"]).returncode == 0:
            print("pushed", attempt); sys.exit(0)
    else:
        subprocess.run(["git", "rebase", "--abort"])
        subprocess.run(["git", "fetch", "origin", "main"])
        if subprocess.run(["git", "merge", "--no-edit", "-X", "ours", "origin/main"]).returncode == 0:
            if subprocess.run(["git", "push", "origin", "HEAD:main"]).returncode == 0:
                print("pushed", attempt); sys.exit(0)
        subprocess.run(["git", "merge", "--abort"])
    import time; time.sleep(8)
sys.exit(1)
