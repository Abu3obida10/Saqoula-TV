#!/usr/bin/env python3
"""ESPN Hidden API (بدون مفتاح) — مباريات ±7 أيام + ترتيب + فرق + أحداث/حكام.

المسارات (دليل football_live_apis_and_egypt_sources.txt):
  site.api.espn.com/apis/site/v2/sports/soccer/{slug}/scoreboard?dates=...
  site.api.espn.com/apis/site/v2/sports/soccer/{slug}/teams
  site.api.espn.com/apis/site/v2/sports/soccer/{slug}/summary?event=ID
  site.api.espn.com/apis/v2/sports/soccer/{slug}/standings
  sports.core.api.espn.com/v2/sports/soccer/leagues/{slug}/events/ID/competitions/ID/officials

--full: scoreboard من اليوم-7 لليوم+7 (مدى dates أول ولو اترفض يوم-بيوم)، summary
للمطابقات (أهداف/تشكيل/حكم/ملعب/حضور)، standings، teams، leaders، ثم دمج في
fixtures.json / fixtures_upcoming.json / results_recent.json / standings.json /
scorers_<comp>.json / clubs.json / game_details.json مع الحفاظ على القنوات
(preserve_fields.merge_by_game_id). --live: اليوم فقط وتحديث النتيجة/الحالة.
ممنوع التخمين: مطابقة بنفس اليوم (القاهرة) + اسمي الفريقين + مرشح واحد.
"""
from __future__ import annotations
import argparse, datetime as dt, gzip, json, pathlib, sys, urllib.error, urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from preserve_fields import merge_by_game_id  # noqa: E402
from team_match import find_match, same_team, clubs_match  # noqa: E402
from team_names import team_name_ar  # noqa: E402
from venue_names import venue_name_ar  # noqa: E402
try:
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None

DATA_DIR = pathlib.Path("docs/data")
FIXTURES = DATA_DIR / "fixtures.json"
UPCOMING = DATA_DIR / "fixtures_upcoming.json"
RESULTS = DATA_DIR / "results_recent.json"
STANDINGS = DATA_DIR / "standings.json"
CLUBS = DATA_DIR / "clubs.json"
GAME_DETAILS = DATA_DIR / "game_details.json"
ESPN_STANDINGS = DATA_DIR / "espn_standings.json"
ESPN_TEAMS = DATA_DIR / "espn_teams.json"
REPORT = DATA_DIR / "espn_api_report.json"
MATCH_WINDOW_MINUTES = 20
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
SITE = "https://site.api.espn.com/apis/site/v2/sports/soccer"
CORE = "https://site.api.espn.com/apis/v2/sports/soccer"
CORE2 = "https://sports.core.api.espn.com/v2/sports/soccer"

# slug: (competition EN, competition AR, country AR, 365scores competition_id)
LEAGUES = {
    "egy.1": ("Premier League", "الدوري المصري", "مصر", 552),
    "eng.1": ("Premier League", "الدوري الإنجليزي", "إنجلترا", 7),
    "esp.1": ("LaLiga", "الدوري الإسباني", "إسبانيا", 11),
    "ita.1": ("Serie A", "الدوري الإيطالي", "إيطاليا", 17),
    "ger.1": ("Bundesliga", "الدوري الألماني", "ألمانيا", 25),
    "fra.1": ("Ligue 1", "الدوري الفرنسي", "فرنسا", 35),
    "ksa.1": ("Saudi League", "الدوري السعودي", "السعودية", 649),
    "uefa.champions": ("UEFA Champions League", "دوري أبطال أوروبا", "أوروبا", 572),
    "uefa.europa": ("UEFA Europa League", "الدوري الأوروبي", "أوروبا", 573),
    "uefa.europa.conf": ("UEFA Conference League", "دوري المؤتمر الأوروبي", "أوروبا", 7685),
    "caf.champions": ("CAF Champions League", "دوري أبطال أفريقيا", "أفريقيا", 624),
    "caf.confed": ("CAF Confederation Cup", "كأس الكونفدرالية الأفريقية", "أفريقيا", 627),
    "fifa.world": ("FIFA World Cup", "كأس العالم", "دولي", 5930),
    "arg.1": ("Argentine Liga Profesional", "الدوري الأرجنتيني", "الأرجنتين", 5078),
    "usa.1": ("MLS", "الدوري الأمريكي لكرة القدم", "الولايات المتحدة", 104),
}


def now_cairo() -> dt.datetime:
    return dt.datetime.now(ZoneInfo("Africa/Cairo")) if ZoneInfo else dt.datetime.now(dt.timezone(dt.timedelta(hours=2)))


def parse_iso(v: object) -> dt.datetime | None:
    if not isinstance(v, str) or not v.strip():
        return None
    try:
        return dt.datetime.fromisoformat(v.strip().replace("Z", "+00:00"))
    except ValueError:
        return None


def in_cairo(v: dt.datetime | None, tz) -> dt.datetime | None:
    if v is None:
        return None
    return v.replace(tzinfo=tz) if v.tzinfo is None else v.astimezone(tz)


def clean(v: object) -> str | None:
    return " ".join(v.split()) if isinstance(v, str) and v.strip() else None


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {path}")


def http_get(url: str, timeout: int = 20) -> dict:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json, text/plain, */*", "Accept-Language": "en-US,en;q=0.9", "Accept-Encoding": "gzip, deflate"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as res:
            return {"status": res.status, "body": res.read(), "url": url}
    except urllib.error.HTTPError as err:
        try:
            raw = err.read() or b""
        except Exception:  # noqa: BLE001
            raw = b""
        return {"status": err.code, "body": raw, "url": url}
    except Exception as err:  # noqa: BLE001
        return {"status": 0, "body": b"", "url": url, "error": str(err)}


def get_json(url: str, log: list[dict], label: str, timeout: int = 20) -> object:
    res = http_get(url, timeout=timeout)
    status, raw = res["status"], res.get("body") or b""
    if res.get("error"):
        log.append({"endpoint": label, "url": url, "status": 0, "json": False, "error": res["error"], "body_head": ""})
        return None
    if raw[:2] == b"\x1f\x8b":
        try:
            raw = gzip.decompress(raw)
        except Exception:  # noqa: BLE001
            raw = b""
    payload = None
    try:
        payload = json.loads(raw.decode("utf-8", "replace")) if raw else None
    except Exception:  # noqa: BLE001
        payload = None
    log.append({"endpoint": label, "url": url, "status": status, "json": payload is not None, "bytes": len(raw), "body_head": " ".join(raw[:200].decode("utf-8", "replace").split())})
    return payload if status < 400 else None


def status_of(name: str | None, desc: str | None) -> str:
    n, d = (name or "").upper(), (desc or "").lower()
    if any(w in d for w in ("postpon", "cancel", "delay", "abandon", "suspend")) or n in {"STATUS_POSTPONED", "STATUS_CANCELED", "STATUS_CANCELLED", "STATUS_DELAYED", "STATUS_ABANDONED", "STATUS_SUSPENDED"}:
        return "delayed"
    if n in {"STATUS_HALFTIME", "STATUS_END_PERIOD"} or ("half" in d and "time" in d):
        return "halftime"
    if n in {"STATUS_IN_PROGRESS", "STATUS_FIRST_HALF", "STATUS_SECOND_HALF", "STATUS_EXTRA_TIME", "STATUS_SHOOTOUT"} or "in progress" in d:
        return "live"
    if n in {"STATUS_FULL_TIME", "STATUS_FINAL", "STATUS_FINAL_PEN", "STATUS_FINAL_AET", "STATUS_FULL_TIME_ET"} or "full time" in d or "final" in d:
        return "finished"
    return "scheduled"


def parse_scoreboard(payload: object, slug: str) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    name_en, name_ar, country_ar, comp_id = LEAGUES[slug]
    events = []
    for ev in data.get("events") or []:
        if not isinstance(ev, dict):
            continue
        comp = (ev.get("competitions") or [{}])[0] if isinstance(ev.get("competitions"), list) else {}
        sides = {}
        for side in comp.get("competitors") or []:
            if not isinstance(side, dict):
                continue
            team = side.get("team") if isinstance(side.get("team"), dict) else {}
            nm = clean(team.get("displayName")) or clean(team.get("name"))
            if not nm:
                continue
            logo = clean(team.get("logo"))
            if not logo and isinstance(team.get("logos"), list):
                for lg in team["logos"]:
                    if isinstance(lg, dict) and clean(lg.get("href")):
                        logo = clean(lg.get("href"))
                        break
            score = str(side.get("score") or "").strip()
            sides[side.get("homeAway")] = {"name": nm, "id": str(team.get("id")) if team.get("id") is not None else None, "logo": logo, "score": int(score) if score.isdigit() else None}
        if "home" not in sides or "away" not in sides:
            continue
        st = comp.get("status") if isinstance(comp.get("status"), dict) else {}
        if not st and isinstance(ev.get("status"), dict):
            st = ev["status"]
        tp = st.get("type") if isinstance(st.get("type"), dict) else {}
        status = status_of(clean(tp.get("name")), clean(tp.get("description")) or clean(st.get("displayClock")))
        minute = None
        clk = st.get("displayClock")
        if isinstance(clk, str) and clk.split(":")[0].strip("'").isdigit():
            minute = int(clk.split(":")[0].strip("'"))
        ko = parse_iso(ev.get("date")) or parse_iso(comp.get("date"))
        venue = comp.get("venue") if isinstance(comp.get("venue"), dict) else {}
        events.append({
            "espn_id": str(ev.get("id")), "slug": slug, "competition": name_en, "competition_ar": name_ar,
            "country_ar": country_ar, "competition_id": comp_id,
            "home": sides["home"]["name"], "away": sides["away"]["name"],
            "home_id": sides["home"]["id"], "away_id": sides["away"]["id"],
            "home_logo": sides["home"]["logo"], "away_logo": sides["away"]["logo"],
            "home_score": sides["home"]["score"], "away_score": sides["away"]["score"],
            "kickoff": ko.isoformat() if ko else None, "status": status, "minute": minute if status == "live" else None,
            "venue": clean(venue.get("fullName")),
            "attendance": comp.get("attendance") if isinstance(comp.get("attendance"), int) and comp.get("attendance") > 0 else None,
        })
    return events


def fetch_scoreboard(slug: str, days: list[str], mode: str, log: list[dict]) -> list[dict]:
    if not days:
        return []
    if mode == "live" or len(days) == 1:
        payload = get_json(f"{SITE}/{slug}/scoreboard?dates={days[0]}", log, f"scoreboard:{slug}:{days[0]}")
        return parse_scoreboard(payload, slug) if payload is not None else []
    first, last = days[0], days[-1]
    payload = get_json(f"{SITE}/{slug}/scoreboard?dates={first}-{last}", log, f"scoreboard:{slug}:{first}-{last}")
    if payload is not None:
        return parse_scoreboard(payload, slug)
    # المدى اترفض (400) → نجيب يوم بيوم
    events, seen = [], set()
    for day in days:
        p = get_json(f"{SITE}/{slug}/scoreboard?dates={day}", log, f"scoreboard:{slug}:{day}")
        if p is None:
            continue
        for item in parse_scoreboard(p, slug):
            if item["espn_id"] not in seen:
                seen.add(item["espn_id"])
                events.append(item)
    return events


def parse_summary(payload: object, ev: dict) -> dict:
    data = payload if isinstance(payload, dict) else {}
    gi = data.get("gameInfo") if isinstance(data.get("gameInfo"), dict) else {}
    vb = gi.get("venue") if isinstance(gi.get("venue"), dict) else {}
    venue = clean(vb.get("fullName")) or clean(vb.get("name")) or ev.get("venue")
    referee = None
    for off in gi.get("officials") or []:
        if isinstance(off, dict):
            pos = off.get("position") if isinstance(off.get("position"), dict) else {}
            role = (clean(pos.get("name")) or clean(pos.get("abbreviation")) or "").lower()
            if "referee" in role and "assistant" not in role and "var" not in role:
                referee = clean(off.get("displayName")) or clean(off.get("fullName"))
                break
    goals = []
    for item in data.get("keyEvents") or data.get("scoringPlays") or []:
        if not isinstance(item, dict):
            continue
        tp = item.get("type") if isinstance(item.get("type"), dict) else {}
        text = " ".join(str(x or "") for x in (tp.get("text"), tp.get("name"), item.get("text"))).lower()
        if not (item.get("scoringPlay") is True or ("goal" in text and "missed" not in text and "disallow" not in text)):
            continue
        clk = item.get("clock") if isinstance(item.get("clock"), dict) else {}
        minute = None
        disp = clean(clk.get("displayValue"))
        if disp and disp.replace("'", "").split(":")[0].strip().isdigit():
            minute = int(disp.replace("'", "").split(":")[0].strip())
        if minute is None and isinstance(clk.get("value"), (int, float)):
            minute = int(clk["value"] // 60)
        team = item.get("team") if isinstance(item.get("team"), dict) else {}
        tid = str(team.get("id")) if team.get("id") is not None else None
        side = "home" if tid and tid == ev.get("home_id") else ("away" if tid and tid == ev.get("away_id") else None)
        p_names = []
        for p in item.get("participants") or []:
            if isinstance(p, dict):
                ath = p.get("athlete") if isinstance(p.get("athlete"), dict) else {}
                nm = clean(ath.get("displayName")) or clean(ath.get("fullName")) or clean(p.get("displayName"))
                if nm:
                    p_names.append(nm)
        player = p_names[0] if p_names else clean(item.get("shortText")) or clean(item.get("text"))
        if player and side:
            goals.append({"minute": minute, "team": side, "player": player, "player_ar": None, "assist": p_names[1] if len(p_names) > 1 else None, "penalty": "penalty" in text and "missed" not in text, "own_goal": "own goal" in text})
    # rosters → lineups
    home = away = None
    for block in data.get("rosters") or []:
        if isinstance(block, dict):
            if block.get("homeAway") == "home":
                home = block
            elif block.get("homeAway") == "away":
                away = block

    def roster(node: object) -> tuple[list[dict], list[dict], str | None]:
        side = node if isinstance(node, dict) else {}
        roster_raw = side.get("roster")
        entries = roster_raw if isinstance(roster_raw, list) else ((roster_raw or {}).get("entries") or [] if isinstance(roster_raw, dict) else [])
        starters, subs = [], []
        for en in entries:
            if not isinstance(en, dict):
                continue
            ath = en.get("athlete") if isinstance(en.get("athlete"), dict) else {}
            nm = clean(ath.get("displayName")) or clean(ath.get("fullName"))
            if not nm:
                continue
            pos = en.get("position") if isinstance(en.get("position"), dict) else {}
            hs = ath.get("headshot") if isinstance(ath.get("headshot"), dict) else {}
            p = {"player_id": ath.get("id") if isinstance(ath.get("id"), str) else None, "name": nm, "name_ar": None, "image": clean(hs.get("href")), "number": en.get("jersey") if isinstance(en.get("jersey"), (int, str)) else None, "position": clean(pos.get("abbreviation")) or clean(pos.get("name")), "grid": clean(en.get("formationPlace")) if isinstance(en.get("formationPlace"), str) else None}
            (starters if en.get("starter") is True else subs).append(p)
        return starters, subs, clean(side.get("formation"))

    hs, hsub, hf = roster(home)
    as_, asub, af = roster(away)
    att = gi.get("attendance") if isinstance(gi.get("attendance"), int) else ev.get("attendance")
    return {
        "lineups_available": bool(hs or as_),
        "lineups": {"home": hs, "away": as_, "formation_home": hf, "formation_away": af, "subs_home": hsub, "subs_away": asub},
        "goals": goals, "referee": referee, "venue": venue,
        "venue_ar": venue_name_ar(venue) if venue else None,
        "attendance": att if isinstance(att, int) and att > 0 else None,
    }


def find_fixture(ev: dict, entries: list[dict], tz) -> dict | None:
    """المباراة الموجودة بنفس الفريقين ووقت الانطلاق (±20 دقيقة بتوقيت القاهرة)."""
    ev_id = str(ev.get("espn_id") or "")
    if ev_id:
        for e in entries:
            if isinstance(e, dict) and (clean(str(e.get("espn_id") or "")) == ev_id or str(e.get("game_id")) == f"espn-{ev_id}"):
                return e
    ko = parse_iso(ev.get("kickoff"))
    if ko is None:
        return None
    ko_c = in_cairo(ko, tz)
    hits = []
    for e in entries:
        if not isinstance(e, dict):
            continue
        ek = parse_iso(e.get("kickoff"))
        if ek is None:
            continue
        if abs((in_cairo(ek, tz) - ko_c).total_seconds()) > MATCH_WINDOW_MINUTES * 60:
            continue
        if clubs_match(ev.get("home"), e.get("home")) and clubs_match(ev.get("away"), e.get("away")):
            hits.append(e)
    if len(hits) == 1:
        return hits[0]
    if len(hits) > 1:
        non_espn = [h for h in hits if not (str(h.get("game_id") or "").startswith("espn-") or h.get("source") == "espn")]
        pool = non_espn or hits
        return max(pool, key=lambda h: sum(1 for v in h.values() if v not in (None, "", [], {})))
    return None


def apply_event(e: dict, ev: dict, detail: dict | None) -> bool:
    changed = False
    def fill(k, v):
        nonlocal changed
        if v not in (None, "", [], {}) and e.get(k) in (None, "", [], {}):
            e[k] = v
            changed = True
    fill("espn_id", ev["espn_id"])
    fill("home_logo", ev.get("home_logo"))
    fill("away_logo", ev.get("away_logo"))
    fill("home_ar", team_name_ar(e.get("home") or ev.get("home")))
    fill("away_ar", team_name_ar(e.get("away") or ev.get("away")))
    fill("competition_ar", ev.get("competition_ar"))
    fill("kickoff", ev.get("kickoff"))
    fill("venue", ev.get("venue"))
    fill("venue_ar", venue_name_ar(e.get("venue") or ev.get("venue")))
    _att = ev.get("attendance")
    if isinstance(_att, int) and _att > 0:
        fill("attendance", _att)
    st = ev.get("status")
    if st and st != "scheduled":
        for k, v in (("status", st), ("minute", ev.get("minute")), ("home_score", ev.get("home_score")), ("away_score", ev.get("away_score"))):
            if v is not None and e.get(k) != v:
                e[k] = v
                changed = True
    if detail:
        if detail.get("lineups_available") and not e.get("lineups_available"):
            e["lineups_available"], e["lineups"], e["lineup_source"] = True, detail["lineups"], "espn"
            changed = True
        for k in ("referee", "venue", "venue_ar"):
            if e.get(k) in (None, "") and detail.get(k) not in (None, ""):
                e[k] = detail[k]
                changed = True
        _datt = detail.get("attendance")
        if e.get("attendance") in (None, "") and isinstance(_datt, int) and _datt > 0:
            e["attendance"] = _datt
            changed = True
        if not e.get("goals") and detail.get("goals"):
            e["goals"] = detail["goals"]
            changed = True
    return changed


def base_entry(ev: dict) -> dict:
    ven = ev.get("venue")
    return {
        "game_id": f"espn-{ev['espn_id']}", "espn_id": ev["espn_id"], "competition": ev.get("competition"),
        "competition_ar": ev.get("competition_ar"), "country_ar": ev.get("country_ar"),
        "home": ev.get("home"), "away": ev.get("away"), "home_ar": team_name_ar(ev.get("home")), "away_ar": team_name_ar(ev.get("away")),
        "home_logo": ev.get("home_logo"), "away_logo": ev.get("away_logo"), "kickoff": ev.get("kickoff"),
        "status": ev.get("status") or "scheduled", "home_score": ev.get("home_score"), "away_score": ev.get("away_score"),
        "venue": ven, "venue_ar": venue_name_ar(ven) if ven else None, "channel": None, "source": "espn",
    }


def new_upcoming(ev: dict, now: dt.datetime) -> dict:
    b = base_entry(ev)
    ko = parse_iso(ev.get("kickoff"))
    return {**b, "countdown_seconds": max(0, int((ko - now).total_seconds())) if ko else None, "channel_ar": None, "channel_en": None, "commentator": None, "commentator_ar": None, "satellites": [], "channels": [], "referee": None, "lineups_available": False}


def new_result(ev: dict, detail: dict | None) -> dict:
    b = base_entry(ev)
    return {**b, "status": "finished", "venue": (detail or {}).get("venue") or b["venue"], "venue_ar": (detail or {}).get("venue_ar") or b["venue_ar"], "referee": (detail or {}).get("referee"), "attendance": ((detail or {}).get("attendance") if isinstance((detail or {}).get("attendance"), int) and (detail or {}).get("attendance") > 0 else (ev.get("attendance") if isinstance(ev.get("attendance"), int) and ev.get("attendance") > 0 else None)), "channel_ar": None, "goals": (detail or {}).get("goals") or []}


def refresh_counts(doc: dict) -> None:
    matches = doc.get("matches") if isinstance(doc.get("matches"), list) else []
    counts: dict[str, int] = {}
    for e in matches:
        if isinstance(e, dict):
            lbl = e.get("competition_ar") or e.get("competition") or "غير معروف"
            counts[lbl] = counts.get(lbl, 0) + 1
    doc["count"] = len(matches)
    doc["competitions"] = sorted(counts, key=lambda k: -counts[k])
    doc["by_competition"] = [{"competition_ar": k, "count": v} for k, v in sorted(counts.items(), key=lambda kv: -kv[1])]


def standings_rows(payload: object) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    rows = []
    for child in data.get("children") or []:
        if not isinstance(child, dict):
            continue
        st = child.get("standings") if isinstance(child.get("standings"), dict) else {}
        for en in st.get("entries") or []:
            if not isinstance(en, dict):
                continue
            team = en.get("team") if isinstance(en.get("team"), dict) else {}
            nm = clean(team.get("displayName")) or clean(team.get("name"))
            stats = {(x.get("name") or ""): x.get("value") for x in en.get("stats") or [] if isinstance(x, dict)}
            if not nm:
                continue
            gf, ga = stats.get("pointsFor"), stats.get("pointsAgainst")
            rows.append({"team": nm, "team_ar": team_name_ar(nm), "logo_url": clean(team.get("logo")),
                         "position": int(stats["rank"]) if isinstance(stats.get("rank"), (int, float)) else None,
                         "played": int(stats["gamesPlayed"]) if isinstance(stats.get("gamesPlayed"), (int, float)) else None,
                         "wins": int(stats["wins"]) if isinstance(stats.get("wins"), (int, float)) else None,
                         "draws": int(stats["ties"]) if isinstance(stats.get("ties"), (int, float)) else None,
                         "losses": int(stats["losses"]) if isinstance(stats.get("losses"), (int, float)) else None,
                         "goals_for": int(gf) if isinstance(gf, (int, float)) else None,
                         "goals_against": int(ga) if isinstance(ga, (int, float)) else None,
                         "goal_diff": int(gf - ga) if isinstance(gf, (int, float)) and isinstance(ga, (int, float)) else None,
                         "points": int(stats["points"]) if isinstance(stats.get("points"), (int, float)) else None})
    return rows


def merge_standings(doc: object, tables: dict, now: dt.datetime) -> tuple[int, int, int]:
    if not isinstance(doc, list):
        return 0, 0, 0
    comps_added = rows_added = rows_updated = 0
    fields = ("team_ar", "logo_url", "position", "played", "wins", "draws", "losses", "goals_for", "goals_against", "goal_diff", "points")
    for slug, table in tables.items():
        if slug not in LEAGUES or not table.get("rows"):
            continue
        _, name_ar, country_ar, comp_id = LEAGUES[slug]
        target = next((x for x in doc if isinstance(x, dict) and x.get("competition_id") == comp_id), None)
        if target is None:
            rows = [{"position": r.get("position"), "team": r.get("team"), "team_ar": r.get("team_ar"), "played": r.get("played"), "wins": r.get("wins"), "draws": r.get("draws"), "losses": r.get("losses"), "goals_for": r.get("goals_for"), "goals_against": r.get("goals_against"), "goal_diff": r.get("goal_diff"), "points": r.get("points"), "logo_url": r.get("logo_url"), "source": "espn.com"} for r in table["rows"]]
            doc.append({"competition_id": comp_id, "competition": table.get("name") or LEAGUES[slug][0], "competition_ar": name_ar, "competition_country_ar": country_ar, "season": table.get("season"), "is_current_season": True, "updated_at": now.isoformat(), "source": "espn.com", "rows": rows})
            comps_added += 1
            rows_added += len(rows)
            continue
        rows = target.setdefault("rows", [])
        changed = False
        for r in table["rows"]:
            m = next((x for x in rows if isinstance(x, dict) and same_team(x.get("team"), r.get("team"))), None)
            if m is None:
                rows.append({k: r.get(k) for k in ("position", "team", "team_ar", "played", "wins", "draws", "losses", "goals_for", "goals_against", "goal_diff", "points", "logo_url")} | {"source": "espn.com"})
                rows_added += 1
                changed = True
            else:
                for f in fields:
                    if m.get(f) in (None, "") and r.get(f) not in (None, ""):
                        m[f] = r.get(f)
                        rows_updated += 1
                        changed = True
        if changed:
            srcs = target.get("sources") if isinstance(target.get("sources"), list) else []
            if "espn.com" not in srcs:
                srcs.append("espn.com")
            target["sources"] = srcs
    return comps_added, rows_added, rows_updated


def parse_teams(payload: object) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    raw = data.get("teams") if isinstance(data.get("teams"), list) else []
    if not raw:
        for sport in data.get("sports") or []:
            if isinstance(sport, dict):
                for lg in sport.get("leagues") or []:
                    if isinstance(lg, dict):
                        raw.extend(lg.get("teams") or [])
    teams = []
    for item in raw:
        if not isinstance(item, dict):
            continue
        t = item.get("team") if isinstance(item.get("team"), dict) else item
        nm = clean(t.get("displayName")) or clean(t.get("name"))
        if not nm:
            continue
        logo = clean(t.get("logo"))
        if not logo and isinstance(t.get("logos"), list):
            for lg in t["logos"]:
                if isinstance(lg, dict) and clean(lg.get("href")):
                    logo = clean(lg.get("href"))
                    break
        athletes = []
        for a in t.get("athletes") or []:
            if isinstance(a, dict):
                an = clean(a.get("displayName")) or clean(a.get("fullName"))
                if an:
                    pos = a.get("position") if isinstance(a.get("position"), dict) else {}
                    athletes.append({"player_id": str(a.get("id")) if a.get("id") is not None else None, "name": an, "position": clean(pos.get("abbreviation"))})
        teams.append({"team_id": str(t.get("id")) if t.get("id") is not None else None, "name": nm, "name_ar": team_name_ar(nm), "logo": logo, "athletes": athletes})
    return teams


def merge_clubs(doc: object, teams_by_league: dict) -> tuple[int, int, int]:
    if not isinstance(doc, list):
        return 0, 0, 0
    logos_updated = clubs_added = players = 0
    for slug, block in teams_by_league.items():
        for t in block["teams"]:
            players += len(t.get("athletes") or [])
            m = next((c for c in doc if isinstance(c, dict) and same_team(c.get("name"), t.get("name"))), None)
            if m is None:
                doc.append({"name": t["name"], "name_ar": t.get("name_ar"), "logo_url": t.get("logo"), "competition": LEAGUES.get(slug, ("", slug))[1]})
                clubs_added += 1
                continue
            if not m.get("logo_url") and t.get("logo"):
                m["logo_url"] = t["logo"]
                logos_updated += 1
            if not m.get("name_ar") and t.get("name_ar"):
                m["name_ar"] = t["name_ar"]
                logos_updated += 1
    return logos_updated, clubs_added, players


def parse_leaders(payload: object) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    cands = data.get("leaders") or data.get("items") or data.get("categories") or []
    if isinstance(cands, dict):
        cands = list(cands.values())
    rows = []
    for grp in cands if isinstance(cands, list) else []:
        if not isinstance(grp, dict):
            continue
        gname = (clean(grp.get("name")) or clean(grp.get("displayName")) or "").lower()
        if gname and "goal" not in gname and "scorer" not in gname:
            continue
        for i, it in enumerate(grp.get("leaders") or grp.get("entries") or grp.get("items") or [], 1):
            if not isinstance(it, dict):
                continue
            ath = it.get("athlete") if isinstance(it.get("athlete"), dict) else {}
            nm = clean(ath.get("displayName")) or clean(ath.get("fullName")) or clean(it.get("displayName"))
            if nm:
                team = it.get("team") if isinstance(it.get("team"), dict) else {}
                val = it.get("value") if isinstance(it.get("value"), (int, float)) else None
                rows.append({"rank": i, "name": nm, "team": clean(team.get("displayName")), "goals": int(val) if val is not None else None})
    return rows


def merge_scorers(comp_id: int, rows: list[dict], now: dt.datetime) -> tuple[int, int]:
    path = DATA_DIR / f"scorers_{comp_id}.json"
    doc = load_json(path, None)
    added = updated = 0
    if not isinstance(doc, dict):
        doc = {"scope": "competition", "competition_id": comp_id, "competition": {"id": comp_id, "name": None, "name_ar": None}, "ranked_by": "goals", "scorers": [], "source": "espn.com", "fetched_at": now.isoformat()}
    scorers = doc.get("scorers") if isinstance(doc.get("scorers"), list) else []
    changed = False
    for r in rows:
        m = next((s for s in scorers if isinstance(s, dict) and same_team(s.get("name"), r.get("name")) and (not r.get("team") or same_team(s.get("team"), r.get("team")))), None)
        if m is None:
            scorers.append({"rank": r.get("rank"), "name": r.get("name"), "player_ar": None, "player_id": None, "team": r.get("team"), "team_ar": team_name_ar(r.get("team")), "goals": r.get("goals"), "assists": None, "penalty_goals": None, "penalty_missed": None, "rating": None, "yellow_cards": None, "red_cards": None, "player_image": None, "matches_played": None, "source": "espn.com"})
            added += 1
            changed = True
        else:
            if m.get("goals") is None and r.get("goals") is not None:
                m["goals"] = r["goals"]
                updated += 1
                changed = True
    if changed:
        doc["scorers"] = scorers
        srcs = doc.get("sources") if isinstance(doc.get("sources"), list) else []
        if "espn.com" not in srcs:
            srcs.append("espn.com")
        doc["sources"] = srcs
        doc["updated_at"] = now.isoformat()
        write_json(path, doc)
    return added, updated


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--live", action="store_true")
    ap.add_argument("--full", action="store_true")
    args = ap.parse_args()
    mode = "live" if args.live and not args.full else "full"
    now = now_cairo()
    tz, today = now.tzinfo, now.date()
    log: list[dict] = []
    days = [today.strftime("%Y%m%d")] if mode == "live" else [(today + dt.timedelta(days=o)).strftime("%Y%m%d") for o in range(-7, 8)]

    all_events, by_league = [], {}
    for slug in LEAGUES:
        evs = fetch_scoreboard(slug, days, mode, log)
        by_league[slug] = len(evs)
        all_events.extend(evs)
    print(f"ESPN scoreboard: {len(all_events)} حدث من {len(LEAGUES)} دورية ({len(days)} يوم)")

    # 1) fixtures.json
    fixtures = load_json(FIXTURES, None)
    updated_ids, added_ids = set(), set()
    entries: list[dict] = []
    changed_fx = False
    if isinstance(fixtures, dict) and isinstance(fixtures.get("matches"), list):
        entries = [e for e in fixtures["matches"] if isinstance(e, dict)]
        for ev in all_events:
            m = find_fixture(ev, entries, tz)
            if m is not None:
                if apply_event(m, ev, None):
                    updated_ids.add(ev["espn_id"])
                    changed_fx = True
            elif mode == "full":
                ko = parse_iso(ev.get("kickoff"))
                if ko is None or (in_cairo(ko, tz) or ko).date() < today:
                    continue
                entries.append(base_entry(ev))
                added_ids.add(ev["espn_id"])
                changed_fx = True
        if changed_fx:
            entries.sort(key=lambda e: e.get("kickoff") or "")
            fixtures["matches"], fixtures["count"], fixtures["updated_at"] = entries, len(entries), now.isoformat()
            if mode == "full":
                print(f"fixtures: حافظنا على {merge_by_game_id(entries, FIXTURES)} حقل")
            write_json(FIXTURES, fixtures)

    # 2) summary (أهداف/تشكيل/حكم/ملعب) — full
    details: dict[str, dict] = {}
    summaries = summaries_ok = 0
    if mode == "full" and all_events:
        def prio(ev):
            return (0 if ev.get("status") in ("live", "halftime") else 1 if ev.get("status") == "finished" else 2, ev.get("kickoff") or "")
        for ev in sorted(all_events, key=prio)[:80]:
            p = get_json(f"{SITE}/{ev['slug']}/summary?event={ev['espn_id']}", log, f"summary:{ev['slug']}:{ev['espn_id']}")
            summaries += 1
            if p is not None:
                summaries_ok += 1
                details[ev["espn_id"]] = parse_summary(p, ev)
        if isinstance(fixtures, dict) and isinstance(fixtures.get("matches"), list):
            entries = [e for e in fixtures["matches"] if isinstance(e, dict)]
            touched = 0
            for ev in all_events:
                d = details.get(ev["espn_id"])
                m = find_fixture(ev, entries, tz) if d else None
                if m is not None and apply_event(m, ev, d):
                    touched += 1
                    updated_ids.add(ev["espn_id"])
            if touched:
                fixtures["updated_at"] = now.isoformat()
                write_json(FIXTURES, fixtures)

    # 3) fixtures_upcoming.json (بكرة → +7)
    up_doc = load_json(UPCOMING, None)
    up_updated = up_added = 0
    up_changed = False
    if isinstance(up_doc, dict) and isinstance(up_doc.get("matches"), list):
        up = [e for e in up_doc["matches"] if isinstance(e, dict)]
        first, last = today + dt.timedelta(days=1), today + dt.timedelta(days=7)
        for ev in all_events:
            ko = parse_iso(ev.get("kickoff"))
            if ko is None:
                continue
            d = (in_cairo(ko, tz) or ko).date()
            if not (first <= d <= last) and ev.get("status") not in ("live", "halftime"):
                continue
            m = find_fixture(ev, up, tz)
            if m is not None:
                if apply_event(m, ev, details.get(ev["espn_id"])):
                    up_updated += 1
                    up_changed = True
            elif mode == "full":
                up.append(new_upcoming(ev, now))
                up_added += 1
                up_changed = True
        if up_changed:
            up.sort(key=lambda e: e.get("kickoff") or "")
            up_doc["matches"] = up
            refresh_counts(up_doc)
            up_doc["updated_at"] = now.isoformat()
            if mode == "full":
                print(f"upcoming: حافظنا على {merge_by_game_id(up, UPCOMING)} حقل")
            write_json(UPCOMING, up_doc)

    # 4) results_recent.json (آخر 4 أيام)
    res_doc = load_json(RESULTS, None)
    res_updated = res_added = 0
    res_changed = False
    if isinstance(res_doc, dict) and isinstance(res_doc.get("matches"), list):
        res = [e for e in res_doc["matches"] if isinstance(e, dict)]
        start_day = today - dt.timedelta(days=4)
        for ev in all_events:
            if ev.get("status") != "finished":
                continue
            ko = parse_iso(ev.get("kickoff"))
            if ko is None or (in_cairo(ko, tz) or ko).date() < start_day:
                continue
            m = find_fixture(ev, res, tz)
            if m is not None:
                if apply_event(m, ev, details.get(ev["espn_id"])):
                    res_updated += 1
                    res_changed = True
            elif mode == "full":
                res.append(new_result(ev, details.get(ev["espn_id"])))
                res_added += 1
                res_changed = True
        if res_changed:
            res.sort(key=lambda e: e.get("kickoff") or "", reverse=True)
            res_doc["matches"] = res
            refresh_counts(res_doc)
            res_doc["updated_at"] = now.isoformat()
            if mode == "full":
                print(f"results: حافظنا على {merge_by_game_id(res, RESULTS)} حقل")
            write_json(RESULTS, res_doc)

    # 5) game_details.json
    gd_updated = 0
    if mode == "full" and details:
        gd = load_json(GAME_DETAILS, None)
        if isinstance(gd, dict) and isinstance(gd.get("games"), dict):
            changed_gd = False
            for ev in all_events:
                d = details.get(ev["espn_id"])
                m = find_fixture(ev, entries, tz) if d and entries else None
                if m is None:
                    continue
                card = gd["games"].get(str(m.get("game_id")))
                if not isinstance(card, dict):
                    continue
                for k in ("referee", "venue", "venue_ar"):
                    if not card.get(k) and d.get(k):
                        card[k] = d[k]
                        gd_updated += 1
                        changed_gd = True
                if card.get("attendance") is None and d.get("attendance") is not None:
                    card["attendance"] = d["attendance"]
                    gd_updated += 1
                    changed_gd = True
                if not card.get("goals") and d.get("goals"):
                    card["goals"] = d["goals"]
                    changed_gd = True
                if not card.get("lineups_available") and d.get("lineups_available"):
                    card.update({"lineups_available": True, "lineups": d["lineups"], "lineup_source": "espn"})
                    changed_gd = True
            if changed_gd:
                gd["updated_at"] = now.isoformat()
                write_json(GAME_DETAILS, gd)

    # 6) standings + teams + leaders (full)
    st_meta = {"competitions": 0, "rows": 0, "rows_added": 0, "rows_updated": 0, "competitions_added": 0}
    tm_meta = {"leagues": 0, "teams": 0, "players": 0, "logos_updated": 0, "clubs_added": 0}
    sc_meta = {"competitions": 0, "players_added": 0, "players_updated": 0}
    if mode == "full":
        tables: dict[str, dict] = {}
        for slug, info in LEAGUES.items():
            p = get_json(f"{CORE}/{slug}/standings", log, f"standings:{slug}")
            if p is None:
                continue
            rows = standings_rows(p)
            if rows:
                season = p.get("season") if isinstance(p.get("season"), dict) else {}
                tables[slug] = {"name": clean(p.get("name")) or info[0], "name_ar": info[1], "season": season.get("year"), "rows": rows}
        if tables:
            write_json(ESPN_STANDINGS, {"updated_at": now.isoformat(), "source": "espn.com", "competitions": tables})
            st_doc = load_json(STANDINGS, None)
            ca, ra, ru = merge_standings(st_doc, tables, now)
            if ca or ra or ru:
                write_json(STANDINGS, st_doc)
            st_meta = {"competitions": len(tables), "rows": sum(len(t["rows"]) for t in tables.values()), "rows_added": ra, "rows_updated": ru, "competitions_added": ca}
            print(f"standings: {st_meta}")

        teams_by: dict[str, dict] = {}
        for slug, info in LEAGUES.items():
            p = get_json(f"{SITE}/{slug}/teams", log, f"teams:{slug}")
            if p is None:
                continue
            ts = parse_teams(p)
            if ts:
                teams_by[slug] = {"name_ar": info[1], "teams": ts}
        if teams_by:
            write_json(ESPN_TEAMS, {"updated_at": now.isoformat(), "source": "espn.com", "leagues": teams_by})
            clubs = load_json(CLUBS, None)
            if isinstance(clubs, list):
                lu, ca, pc = merge_clubs(clubs, teams_by)
                if lu or ca:
                    write_json(CLUBS, clubs)
                tm_meta = {"leagues": len(teams_by), "teams": sum(len(b["teams"]) for b in teams_by.values()), "players": pc, "logos_updated": lu, "clubs_added": ca}
            print(f"teams: {tm_meta}")

        for slug, info in LEAGUES.items():
            p = get_json(f"{CORE2}/leagues/{slug}/leaders?limit=50", log, f"leaders:{slug}")
            if p is None:
                continue
            rows = parse_leaders(p)
            if rows:
                a, u = merge_scorers(info[3], rows, now)
                sc_meta["competitions"] += 1
                sc_meta["players_added"] += a
                sc_meta["players_updated"] += u

    # 7) officials للأحداث اللي الحكم فيها فاضي (full, max 20)
    off_calls = off_ok = 0
    if mode == "full":
        fx_now = load_json(FIXTURES, None)
        now_entries = fx_now.get("matches") if isinstance(fx_now, dict) else []
        if isinstance(now_entries, list):
            for ev in all_events:
                if off_calls >= 12:
                    break
                m = find_fixture(ev, now_entries, tz)
                if m is None or m.get("referee"):
                    continue
                p = get_json(f"{CORE2}/leagues/{ev['slug']}/events/{ev['espn_id']}/competitions/{ev['espn_id']}/officials", log, f"officials:{ev['slug']}:{ev['espn_id']}")
                off_calls += 1
                if p is None:
                    continue
                ref = None
                items = p.get("items") if isinstance(p, dict) else None
                if isinstance(items, list):
                    followed = []
                    for it in items[:4]:
                        if isinstance(it, dict) and it.get("$ref"):
                            follow = get_json(it["$ref"], log, f"official_ref:{ev['espn_id']}", timeout=12)
                            if isinstance(follow, dict):
                                followed.append(follow)
                        elif isinstance(it, dict):
                            followed.append(it)
                    for it in followed:
                        pos = it.get("position") if isinstance(it.get("position"), dict) else {}
                        if isinstance(pos, dict) and pos.get("$ref"):
                            pp = get_json(pos["$ref"], log, f"official_pos:{ev['espn_id']}", timeout=12)
                            if isinstance(pp, dict):
                                pos = pp
                        role = (clean(pos.get("name")) or clean(pos.get("abbreviation")) or "").lower()
                        if "referee" in role and "assistant" not in role and "var" not in role:
                            ref = clean(it.get("displayName")) or clean(it.get("fullName"))
                            break
                    if ref is None and len(followed) == 1:
                        only = followed[0]
                        ref = clean(only.get("displayName")) or clean(only.get("fullName"))
                if ref:
                    m["referee"] = ref
                    off_ok += 1
                    fx_now["updated_at"] = now.isoformat()
            if off_ok:
                write_json(FIXTURES, fx_now)

    # 8) report
    statuses = sorted({r["status"] for r in log})
    fams: dict[str, dict] = {}
    for r in log:
        fam = str(r["endpoint"]).split(":")[0]
        b = fams.setdefault(fam, {"calls": 0, "statuses": {}, "refused_sample": []})
        b["calls"] += 1
        b["statuses"][str(r["status"])] = b["statuses"].get(str(r["status"]), 0) + 1
        if r["status"] >= 400 and len(b["refused_sample"]) < 5:
            b["refused_sample"].append({"endpoint": r["endpoint"], "status": r["status"], "body_head": r.get("body_head", "")[:140]})
    refused_families = [{"family": f, "statuses": b["statuses"], "calls": b["calls"]} for f, b in fams.items() if any(int(c) >= 400 or int(c) == 0 for c in b["statuses"])]
    refused_calls = sum(v for b in fams.values() for c, v in b["statuses"].items() if int(c) >= 400 or int(c) == 0)
    report = {
        "updated_at": now.isoformat(), "source": "espn.com", "mode": mode, "window_days": len(days),
        "leagues": list(LEAGUES), "events_total": len(all_events), "events_by_league": by_league,
        "http_statuses": statuses, "refused_families": refused_families, "refused_calls": refused_calls, "endpoint_families": fams,
        "fixtures": {"updated": len(updated_ids), "added": len(added_ids), "total": len(entries)},
        "upcoming": {"updated": up_updated, "added": up_added}, "results": {"updated": res_updated, "added": res_added},
        "summaries": {"requested": summaries, "ok": summaries_ok}, "game_details_updated": gd_updated,
        "standings": st_meta, "teams": tm_meta, "scorers": sc_meta, "officials": {"calls": off_calls, "ok": off_ok},
    }
    changed_any = any((len(updated_ids), len(added_ids), up_updated, up_added, res_updated, res_added, gd_updated, st_meta["rows_added"], st_meta["rows_updated"], st_meta["competitions_added"], tm_meta["logos_updated"], tm_meta["clubs_added"], sc_meta["players_added"], sc_meta["players_updated"], off_ok))
    if mode == "full" or changed_any:
        write_json(REPORT, report)
    print(f"ESPN API ({mode}): أحداث {len(all_events)} • fixtures +{len(added_ids)}/~{len(updated_ids)} • upcoming +{up_added}/~{up_updated} • results +{res_added}/~{res_updated} • ملخصات {summaries_ok}/{summaries} • ترتيب {st_meta['rows']} • فرق {tm_meta['teams']} • HTTP {statuses} • مرفوض {refused_calls}")
    return 0


def _clean_attendance(node) -> bool:
    changed = False
    if isinstance(node, dict):
        for k, v in list(node.items()):
            if k == "attendance":
                if not (isinstance(v, (int, float)) and not isinstance(v, bool) and v > 0):
                    node.pop(k, None)
                    changed = True
            elif isinstance(v, (dict, list)):
                if _clean_attendance(v):
                    changed = True
    elif isinstance(node, list):
        for it in node:
            if _clean_attendance(it):
                changed = True
    return changed


def _clean_commentators(node) -> bool:
    changed = False

    def ghm(value) -> bool:
        return isinstance(value, str) and "غير مدرج" in value

    if isinstance(node, dict):
        for k, v in list(node.items()):
            if "commentator" in str(k).lower():
                if isinstance(v, str):
                    if ghm(v):
                        node[k] = None
                        changed = True
                elif isinstance(v, list):
                    kept = [item for item in v if not ghm(item)]
                    if len(kept) != len(v):
                        node[k] = kept if kept else None
                        changed = True
                elif isinstance(v, dict):
                    if _clean_commentators(v):
                        changed = True
            elif isinstance(v, (dict, list)):
                if _clean_commentators(v):
                    changed = True
    elif isinstance(node, list):
        for it in node:
            if _clean_commentators(it):
                changed = True
    return changed


def sanitize_doc(doc) -> bool:
    changed = _clean_attendance(doc)
    if _clean_commentators(doc):
        changed = True
    return changed


_espn_main_impl = main


def main() -> int:
    rc = _espn_main_impl()
    for path in (FIXTURES, UPCOMING, RESULTS):
        doc = load_json(path, None)
        if isinstance(doc, dict) and isinstance(doc.get("matches"), list) and sanitize_doc(doc):
            write_json(path, doc)
    gd = load_json(GAME_DETAILS, None)
    if isinstance(gd, dict) and isinstance(gd.get("games"), dict) and sanitize_doc(gd):
        write_json(GAME_DETAILS, gd)
    return rc


if __name__ == "__main__":
    sys.exit(main())
