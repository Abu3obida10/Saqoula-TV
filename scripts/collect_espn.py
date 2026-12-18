#!/usr/bin/env python3
"""ESPN احتياطي: scoreboard + standings + تشكيلات للبطولات اللي فوتموب مش مغطيها.

المصادر:
  https://site.api.espn.com/apis/site/v2/sports/soccer/{league}/scoreboard?dates=YYYYMMDD
  https://site.api.espn.com/apis/v2/sports/soccer/{league}/standings
  https://site.api.espn.com/apis/site/v2/sports/soccer/{league}/summary?event={id}

الشغل هنا:
  1) بنجيب المباريات اللي لسه مفيهاش تشكيل من fixtures.json وليها بطولة ESPN
     بيغطيها، ونسأل scoreboard عن يومها هي بس (ESPN بيرفض النطاق
     "dates=YYYYMMDD-YYYYMMDD" بـ400، ويوم واحد هو اللي بيشتغل).
  2) summary للأحداث المطابقة → التشكيل (الأساسي والبدلاء والخطة) والملعب والحضور.
  3) standings لكل بطولة في LEAGUES → docs/data/espn_standings.json.
  4) بيكمّل الناقص في fixtures.json (بس اللي فاضي — فوتموب الأولوية) وبيحدّث
     game_details.json لو فيه مدخل للمباراة.

قواعد:
  - ممنوع التخمين: المطابقة بالتاريخ (القاهرة) + اسمي الفريقين + مرشح واحد بس.
  - ESPN بيرجّع 400 للأيام اللي مفيهاش مباريات في البطولة — ده بيتسجل، مش خطأ.
  - اللي ESPN مش بيرجعه بيتكتب null، ومفيش كتابة على fixtures.json لو مفيش
    مطابقة خالص.
  - كل نداء بيتسجل في docs/data/espn_report.json بالـHTTP status وأول 300 حرف.
"""

from __future__ import annotations

import datetime as dt
import gzip
import json
import pathlib
import sys
import urllib.error
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from collect_matches import DATA_DIR, now_cairo, parse_iso, write_json  # noqa: E402
from preserve_fields import merge_by_game_id  # noqa: E402
from team_match import find_match  # noqa: E402
from venue_names import venue_name_ar  # noqa: E402

FIXTURES_PATH = DATA_DIR / "fixtures.json"
GAME_DETAILS_PATH = DATA_DIR / "game_details.json"
OUT_PATH = DATA_DIR / "espn.json"
STANDINGS_PATH = DATA_DIR / "espn_standings.json"
REPORT_PATH = DATA_DIR / "espn_report.json"

UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)

BASE = "https://site.api.espn.com/apis"
SITE = f"{BASE}/site/v2/sports/soccer"
CORE = f"{BASE}/v2/sports/soccer"

# البطولات اللي بنجيب ترتيبها
LEAGUES = {
    "eng.1": "الدوري الإنجليزي",
    "esp.1": "الدوري الإسباني",
    "ita.1": "الدوري الإيطالي",
    "ger.1": "الدوري الألماني",
    "fra.1": "الدوري الفرنسي",
    "uefa.champions": "دوري أبطال أوروبا",
    "uefa.europa": "الدوري الأوروبي",
    "uefa.europa.conf": "دوري المؤتمر الأوروبي",
}

# بطولة fixtures.json → slug ESPN. الدوري المصري مش عند ESPN (بيتحاول وبيرجع 404).
COMPETITION_SLUGS = {
    "الدوري الإنجليزي": "eng.1",
    "الدوري الإسباني": "esp.1",
    "الدوري الإيطالي": "ita.1",
    "الدوري الألماني": "ger.1",
    "الدوري الفرنسي": "fra.1",
    "دوري أبطال أوروبا": "uefa.champions",
    "الدوري الأوروبي": "uefa.europa",
    "دوري المؤتمر الأوروبي": "uefa.europa.conf",
    "الدوري السعودي": "ksa.1",
    "الدوري الأرجنتيني": "arg.1",
    "الدوري الأمريكي": "usa.1",
    "الدوري المصري": "egy.1",
}

# المسمّى الإنجليزي للبطولة لو العربي مش موجود (الكؤوس بتتكتب بالمرحلة)
COMPETITION_WORDS = (
    ("copa del rey", "esp.copa_del_rey"),
    ("coppa italia", "ita.coppa_italia"),
    ("efl cup", "eng.league_cup"),
    ("carabao", "eng.league_cup"),
    ("fa cup", "eng.fa"),
    ("champions league", "uefa.champions"),
    ("europa league", "uefa.europa"),
    ("conference league", "uefa.europa.conf"),
    ("copa libertadores", "conmebol.libertadores"),
)

DAYS_BACK = 1
DAYS_AHEAD = 7
MAX_SUMMARIES = 40


def http_get(url: str, timeout: int = 30) -> dict:
    request = urllib.request.Request(
        url,
        headers={
            "User-Agent": UA,
            "Accept": "application/json, text/plain, */*",
            "Accept-Language": "en-US,en;q=0.9",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return {"status": response.status, "body": response.read(), "url": url}
    except urllib.error.HTTPError as error:
        try:
            body = error.read() or b""
        except Exception:  # noqa: BLE001
            body = b""
        return {"status": error.code, "body": body, "url": url}
    except Exception as error:  # noqa: BLE001
        return {"status": 0, "body": b"", "url": url, "error": str(error)}


def body_head(result: dict, limit: int = 300) -> str:
    raw = result.get("body") or b""
    if raw[:2] == b"\x1f\x8b":  # ESPN بيرد مضغوط gzip حتى لو مش طلبناه
        try:
            raw = gzip.decompress(raw)
        except Exception:  # noqa: BLE001
            return f"gzip body ({len(raw)} bytes)"
    text = raw[:limit].decode("utf-8", "replace")
    return " ".join(text.split())


def get_json(url: str, log: list[dict], label: str) -> object:
    result = http_get(url)
    raw = result.get("body") or b""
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
    log.append(
        {
            "endpoint": label,
            "url": url,
            "status": result["status"],
            "json": payload is not None,
            "body_head": body_head(result),
            **({"error": result["error"]} if result.get("error") else {}),
        }
    )
    return payload if result["status"] < 400 else None


def load_json(path: pathlib.Path, default: object) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def in_cairo(value: dt.datetime | None, tz) -> dt.datetime | None:
    """الميعاد بتوقيت القاهرة — القيم من غير منطقة بتتحسب القاهرة مش UTC."""
    if value is None:
        return None
    if value.tzinfo is None:
        return value.replace(tzinfo=tz)
    return value.astimezone(tz)


def clean(value: object) -> str | None:
    if isinstance(value, str) and value.strip():
        return " ".join(value.split())
    return None


def slug_for(entry: dict) -> str | None:
    """بطولة ESPN المطابقة لمباراة في fixtures.json (أو None)."""
    arabic = (entry.get("competition_ar") or "").strip()
    if arabic in COMPETITION_SLUGS:
        return COMPETITION_SLUGS[arabic]
    english = (entry.get("competition") or "").lower()
    for word, slug in COMPETITION_WORDS:
        if word in english:
            return slug
    return None


# ---------------------------------------------------------------- scoreboard


def scoreboard_events(payload: object) -> list[dict]:
    """كل الأحداث في رد scoreboard بشكل موحد."""
    events: list[dict] = []
    data = payload if isinstance(payload, dict) else {}
    for event in data.get("events") or []:
        if not isinstance(event, dict):
            continue
        competition = {}
        competitions = event.get("competitions")
        if isinstance(competitions, list) and competitions and isinstance(competitions[0], dict):
            competition = competitions[0]
        home = away = None
        for side in competition.get("competitors") or []:
            if not isinstance(side, dict):
                continue
            team = side.get("team") if isinstance(side.get("team"), dict) else {}
            name = clean(team.get("displayName")) or clean(team.get("name"))
            if side.get("homeAway") == "home":
                home = name
            elif side.get("homeAway") == "away":
                away = name
        if not home or not away:
            continue
        kickoff = parse_iso(event.get("date")) or parse_iso(competition.get("date"))
        status = competition.get("status") if isinstance(competition.get("status"), dict) else {}
        events.append(
            {
                "id": str(event.get("id")),
                "home": home,
                "away": away,
                "kickoff": kickoff.isoformat() if kickoff else None,
                "status": (status.get("type") or {}).get("name") if isinstance(status.get("type"), dict) else None,
                "venue": clean((competition.get("venue") or {}).get("fullName"))
                if isinstance(competition.get("venue"), dict)
                else None,
                "attendance": competition.get("attendance")
                if isinstance(competition.get("attendance"), int)
                else None,
            }
        )
    return events


# ---------------------------------------------------------------- summary


def roster_entries(side: dict) -> list[dict]:
    """مصطفى اللاعبين — ESPN بيرجع "roster" قائمة أحيانًا وقاموس entries أحيانًا."""
    roster = side.get("roster")
    if isinstance(roster, list):
        return [entry for entry in roster if isinstance(entry, dict)]
    if isinstance(roster, dict):
        return [entry for entry in roster.get("entries") or [] if isinstance(entry, dict)]
    return []


def roster_side(node: object) -> tuple[list[dict], list[dict], str | None]:
    side = node if isinstance(node, dict) else {}
    starters: list[dict] = []
    subs: list[dict] = []
    for entry in roster_entries(side):
        athlete = entry.get("athlete") if isinstance(entry.get("athlete"), dict) else {}
        name = clean(athlete.get("displayName")) or clean(athlete.get("fullName"))
        if not name:
            continue
        position = entry.get("position") if isinstance(entry.get("position"), dict) else {}
        headshot = athlete.get("headshot") if isinstance(athlete.get("headshot"), dict) else {}
        player = {
            "player_id": athlete.get("id") if isinstance(athlete.get("id"), str) else None,
            "name": name,
            "name_ar": None,
            "image": clean(headshot.get("href")),
            "number": entry.get("jersey") if isinstance(entry.get("jersey"), (int, str)) else None,
            "position": clean(position.get("abbreviation")) or clean(position.get("name")),
            "grid": clean(entry.get("formationPlace"))
            if isinstance(entry.get("formationPlace"), str)
            else None,
        }
        if entry.get("starter") is True:
            starters.append(player)
        else:
            subs.append(player)
    formation = clean(side.get("formation"))
    return starters, subs, formation


def summary_detail(payload: object, event: dict) -> dict:
    data = payload if isinstance(payload, dict) else {}
    rosters = data.get("rosters") if isinstance(data.get("rosters"), list) else []
    home = away = None
    for block in rosters:
        if not isinstance(block, dict):
            continue
        if block.get("homeAway") == "home":
            home = block
        elif block.get("homeAway") == "away":
            away = block

    home_start, home_subs, home_formation = roster_side(home)
    away_start, away_subs, away_formation = roster_side(away)

    game_info = data.get("gameInfo") if isinstance(data.get("gameInfo"), dict) else {}
    venue_block = game_info.get("venue") if isinstance(game_info.get("venue"), dict) else {}
    venue = clean(venue_block.get("fullName")) or clean(venue_block.get("name")) or event.get("venue")

    referee = None
    officials = game_info.get("officials")
    if isinstance(officials, list):
        for official in officials:
            if not isinstance(official, dict):
                continue
            role = official.get("position") if isinstance(official.get("position"), dict) else {}
            role_name = (clean(role.get("name")) or clean(role.get("abbreviation")) or "").lower()
            if "referee" in role_name and "assistant" not in role_name and "var" not in role_name:
                referee = clean(official.get("displayName")) or clean(official.get("fullName"))
                break

    attendance = game_info.get("attendance")
    if not isinstance(attendance, int):
        attendance = event.get("attendance")

    return {
        "lineups_available": bool(home_start or away_start),
        "lineups": {
            "home": home_start,
            "away": away_start,
            "formation_home": home_formation,
            "formation_away": away_formation,
            "subs_home": home_subs,
            "subs_away": away_subs,
        },
        "referee": referee,
        "venue": venue,
        "venue_ar": venue_name_ar(venue) if venue else None,
        "attendance": attendance if isinstance(attendance, int) else None,
        "shape": {
            "top": sorted(k for k in data.keys() if isinstance(k, str))[:20],
            "gameInfo": sorted(k for k in game_info.keys() if isinstance(k, str))[:20],
            "home_roster_first": sorted(
                (roster_entries(home)[0].keys() if roster_entries(home) else [])
            )[:12],
        },
    }


# ---------------------------------------------------------------- standings


def standings_rows(payload: object) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    rows: list[dict] = []
    for child in data.get("children") or []:
        if not isinstance(child, dict):
            continue
        standings = child.get("standings") if isinstance(child.get("standings"), dict) else {}
        for entry in standings.get("entries") or []:
            if not isinstance(entry, dict):
                continue
            team = entry.get("team") if isinstance(entry.get("team"), dict) else {}
            stats = {
                (stat.get("name") or ""): stat.get("value")
                for stat in entry.get("stats") or []
                if isinstance(stat, dict)
            }
            rows.append(
                {
                    "team": clean(team.get("displayName")),
                    "logo": clean(team.get("logo")),
                    "position": stats.get("rank"),
                    "played": stats.get("gamesPlayed"),
                    "wins": stats.get("wins"),
                    "draws": stats.get("ties"),
                    "losses": stats.get("losses"),
                    "goals_for": stats.get("pointsFor"),
                    "goals_against": stats.get("pointsAgainst"),
                    "points": stats.get("points"),
                }
            )
    return rows


# ---------------------------------------------------------------- التطبيق


def apply_detail(entry: dict, detail: dict, event: dict) -> bool:
    """بيكمّل الناقص بس — فوتموب بيشتغل قبل ESPN فحقوله بتفضل."""
    changed = False
    if not entry.get("lineups_available") and detail.get("lineups_available"):
        entry["lineups_available"] = True
        entry["lineups"] = detail["lineups"]
        entry["lineup_source"] = "espn"
        entry["espn_id"] = event.get("id")
        changed = True
    if not entry.get("referee") and detail.get("referee"):
        entry["referee"] = detail["referee"]
        changed = True
    if not entry.get("venue") and detail.get("venue"):
        entry["venue"] = detail["venue"]
        changed = True
    if not entry.get("venue_ar") and detail.get("venue_ar"):
        entry["venue_ar"] = detail["venue_ar"]
        changed = True
    if entry.get("attendance") is None and detail.get("attendance") is not None:
        entry["attendance"] = detail["attendance"]
        changed = True
    return changed


def merge_game_details(games: dict, game_id: object, detail: dict, event: dict) -> bool:
    key = str(game_id) if isinstance(game_id, (int, str)) else ""
    if not key or not isinstance(games.get(key), dict):
        return False
    card = games[key]
    changed = False
    if not card.get("lineups_available") and detail.get("lineups_available"):
        card["lineups_available"] = True
        card["lineups"] = detail["lineups"]
        card["lineup_source"] = "espn"
        card["espn_id"] = event.get("id")
        changed = True
    for field in ("referee", "venue", "venue_ar"):
        if not card.get(field) and detail.get(field):
            card[field] = detail[field]
            changed = True
    if card.get("attendance") is None and detail.get("attendance") is not None:
        card["attendance"] = detail["attendance"]
        changed = True
    return changed


# ---------------------------------------------------------------- main


def main() -> int:
    now = now_cairo()
    tz = now.tzinfo

    fixtures = load_json(FIXTURES_PATH, None)
    if not isinstance(fixtures, dict) or not isinstance(fixtures.get("matches"), list):
        print("fixtures.json مش موجود — مفيش حاجة تتعمل")
        return 1
    entries: list[dict] = [entry for entry in fixtures["matches"] if isinstance(entry, dict)]

    # 1) اللي محتاج تشكيل وليه بطولة عند ESPN
    targets: list[tuple[int, dict, str, str]] = []
    for index, entry in enumerate(entries):
        if entry.get("lineups_available"):
            continue
        slug = slug_for(entry)
        kickoff = parse_iso(entry.get("kickoff"))
        if slug is None or kickoff is None:
            continue
        day = (in_cairo(kickoff, tz) or kickoff).date().strftime("%Y%m%d")
        targets.append((index, entry, slug, day))
    print(f"هدف ESPN: {len(targets)} مباراة من {len(entries)} (الباقي مفيهاش ESPN أو عندها تشكيل)")

    log: list[dict] = []
    groups: dict[tuple[str, str], list[tuple[int, dict]]] = {}
    for index, entry, slug, day in targets:
        groups.setdefault((slug, day), []).append((index, entry))
    print(f"نداءات scoreboard: {len(groups)} (بطولة × يوم)")

    matched: list[tuple[int, dict]] = []
    unmatched: list[dict] = []
    day_status: dict[str, int | None] = {}
    events_total = 0
    for (slug, day), wanted in sorted(groups.items()):
        url = f"{SITE}/{slug}/scoreboard?dates={day}"
        payload = get_json(url, log, f"scoreboard:{slug}:{day}")
        status = log[-1]["status"]
        day_status[f"{slug}:{day}"] = status
        events = scoreboard_events(payload) if payload is not None else []
        events_total += len(events)
        if not events:
            for _, entry in wanted:
                unmatched.append(
                    {
                        "home": entry.get("home"),
                        "away": entry.get("away"),
                        "competition": entry.get("competition"),
                        "reason": f"مفيش أحداث من ESPN في اليوم ده (HTTP {status})",
                    }
                )
            continue
        for index, entry in wanted:
            hit, reason = find_match(entry, events, "home", "away", "home", "away")
            if hit is None:
                unmatched.append(
                    {
                        "home": entry.get("home"),
                        "away": entry.get("away"),
                        "competition": entry.get("competition"),
                        "reason": reason,
                    }
                )
                continue
            hit["league"] = slug
            matched.append((index, hit))

    print(f"المطابقة: {len(matched)} مباراة من ESPN")

    # 2) summary للأحداث المطابقة (بحد أقصى)
    details: dict[str, dict] = {}
    summaries = 0
    ordered = sorted(matched, key=lambda item: parse_iso(entries[item[0]].get("kickoff")) or now)
    for index, event in ordered:
        if summaries >= MAX_SUMMARIES:
            break
        slug = event.get("league")
        url = f"{SITE}/{slug}/summary?event={event.get('id')}"
        payload = get_json(url, log, f"summary:{slug}:{event.get('id')}")
        summaries += 1
        if payload is None:
            continue
        details[str(event.get("id"))] = summary_detail(payload, event)

    applied = 0
    game_details = load_json(GAME_DETAILS_PATH, None)
    for index, event in matched:
        detail = details.get(str(event.get("id")))
        if not isinstance(detail, dict):
            continue
        if apply_detail(entries[index], detail, event):
            applied += 1
        if isinstance(game_details, dict) and isinstance(game_details.get("games"), dict):
            merge_game_details(game_details["games"], entries[index].get("game_id"), detail, event)

    if applied:
        preserved = merge_by_game_id(entries, FIXTURES_PATH)
        write_json(FIXTURES_PATH, fixtures)
        if preserved:
            print(f"fixtures.json: محفوظ {preserved} حقل من النسخة السابقة")
        if isinstance(game_details, dict) and isinstance(game_details.get("games"), dict):
            write_json(GAME_DETAILS_PATH, game_details)
        print(f"fixtures.json: اتكمّل {applied} مباراة من ESPN")

    # 3) standings
    standings: dict[str, dict] = {}
    for slug, name_ar in LEAGUES.items():
        payload = get_json(f"{CORE}/{slug}/standings", log, f"standings:{slug}")
        if payload is None:
            continue
        rows = standings_rows(payload)
        if not rows:
            continue
        standings[slug] = {
            "name_ar": name_ar,
            "season": (payload.get("season") or {}).get("year")
            if isinstance(payload.get("season"), dict)
            else None,
            "rows": rows,
        }
        print(f"  standings {slug}: {len(rows)} صف")
    if standings:
        write_json(
            STANDINGS_PATH,
            {"updated_at": now.isoformat(), "source": "espn.com", "competitions": standings},
        )

    # 4) الملفات والتقرير
    scoreboard_payload = {
        "updated_at": now.isoformat(),
        "source": "espn.com",
        "leagues": {
            slug: {
                "name_ar": LEAGUES.get(slug, slug),
                "fixtures_matched": [
                    {
                        "event": event.get("id"),
                        "home": event.get("home"),
                        "away": event.get("away"),
                        "fixture": f"{entries[index].get('home')} × {entries[index].get('away')}",
                    }
                    for index, event in matched
                    if event.get("league") == slug
                ],
            }
            for slug in sorted({slug for _, _, slug, _ in targets})
        },
    }
    write_json(OUT_PATH, scoreboard_payload)

    complete = sum(
        1
        for detail in details.values()
        if len((detail.get("lineups") or {}).get("home") or []) >= 11
        and len((detail.get("lineups") or {}).get("away") or []) >= 11
    )
    report = {
        "updated_at": now.isoformat(),
        "source": "espn.com",
        "targets": len(targets),
        "groups": len(groups),
        "http_statuses": sorted({row["status"] for row in log}),
        "events_total": events_total,
        "fixtures_total": len(entries),
        "matched": len(matched),
        "match_rate_pct": round(len(matched) / max(len(entries), 1) * 100, 1),
        "summaries": summaries,
        "lineups_any": sum(1 for detail in details.values() if detail.get("lineups_available")),
        "lineups_complete": complete,
        "fixtures_completed": applied,
        "standings": {slug: len(value["rows"]) for slug, value in standings.items()},
        "day_status": day_status,
        "shape_sample": next(
            (detail.get("shape") for detail in details.values() if detail.get("shape")), None
        ),
        "endpoints": log,
        "unmatched": unmatched[:40],
        "unmatched_count": len(unmatched),
    }
    write_json(REPORT_PATH, report)

    print(
        f"ESPN: أحداث {events_total} • مطابقة {len(matched)}/{len(entries)} • "
        f"ملخصات {summaries} • تشكيل كامل {complete} • اتحقن {applied} • "
        f"ترتيب {len(standings)} بطولة"
    )
    print(f"HTTP: {report['http_statuses']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
