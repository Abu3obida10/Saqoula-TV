#!/usr/bin/env python3
"""SportMonks (football API v3) → docs/data/*.json — مصدر بيانات إضافي لتطبيق Espi TV.

مرحلتين:
  1) السحب (الافتراضي): طلبات API v3 في حدود الخطة المجانية:
     - /fixtures/between/{from}/{to} (ولو اترفض: /fixtures/date/{date}) بكل الـincludes:
       participants;league;venue;scores;events;lineups;statistics;referees;coaches (+state)
     - /standings/seasons/{season_id}?include=participant
     - /topscorers/seasons/{season_id}?include=participant;player
     - /teams/seasons/{season_id} و /leagues
     الكاش في docs/data/sportmonks_cache.json: سجل أوقات الطلبات (ساعة متحركة) عشان
     ما نعديش 180 طلب/ساعة، و TTL لكل نوع بيانات، والأخطاء الدائمة (403 من الخطة) تتسجل
     عشان ما تتطلبش تاني كل شوية. التوكن من SPORTMONKS_TOKEN وعمره ما يتطبع في اللوج.
  2) الدمج في: fixtures.json · fixtures_upcoming.json · standings.json · scorers_*.json
     · teams_rich.json · players_rich.json
     - كل حقل اتكتب من sportmonks بيتسجل في field_sources["..."] = "sportmonks"
     - ممنوع تغيير حقل موجود من مصدر تاني: بنكمّل الفاضي بس (أو نحدّث لو الحقل نفسه
       مصدره sportmonks). القنوات والأقمار والمعلقين ما بتتلمسش خالص.
     - مفيش اختراع: أي قيمة مش راجعة من الـAPI بتفضل زي ما هي.
     - --merge-only: دمج من الكاش من غير أي طلب API (يتشغل آخر collect.yml).
"""
from __future__ import annotations

import argparse
import json
import os
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
try:
    import team_match  # noqa: E402
except Exception:  # noqa: BLE001
    team_match = None

DATA_DIR = pathlib.Path(os.environ.get("SAQOULA_DATA_DIR") or (HERE.parent / "docs" / "data"))
API_BASE = "https://api.sportmonks.com/v3/football"
CAIRO = ZoneInfo("Africa/Cairo")
SOURCE = "sportmonks"
CACHE_PATH = DATA_DIR / "sportmonks_cache.json"
REPORT_PATH = DATA_DIR / "sportmonks_report.json"

MAX_PER_HOUR = int(os.environ.get("SPORTMONKS_MAX_PER_HOUR", "170") or "170")
MAX_PER_RUN = int(os.environ.get("SPORTMONKS_MAX_REQUESTS", "120") or "120")
BASE_GAP = float(os.environ.get("SPORTMONKS_GAP", "0.6") or "0.6")

FIXTURE_INCLUDE = "participants;league;venue;scores;events;lineups;statistics;referees;coaches;state"
INCLUDE_VARIANTS = [
    "participants;league;venue;scores;events;events.type;lineups;lineups.player;statistics;statistics.type;referees;coaches;state",
    "participants;league;venue;scores;events;events.type;lineups;statistics;statistics.type;referees;coaches;state",
    FIXTURE_INCLUDE,
    "participants;league;venue;scores;referees",
]
MAX_PAGES = int(os.environ.get("SPORTMONKS_MAX_PAGES", "8") or "8")
MAX_SEASONS = int(os.environ.get("SPORTMONKS_MAX_SEASONS", "28") or "28")
FIXTURES_TTL = 1800
STANDINGS_TTL = 6 * 3600
SCORERS_TTL = 6 * 3600
TEAMS_TTL = 7 * 86400
LEAGUES_TTL = 7 * 86400
PERM_ERROR_TTL = 12 * 3600

PROBES: dict = {}


def now_cairo() -> datetime:
    return datetime.now(timezone.utc).astimezone(CAIRO)


def redact(text: str, token: str | None) -> str:
    out = str(text or "")
    if token:
        out = out.replace(token, "***")
    out = re.sub(r"(api_token=)[^&\s]+", r"\1***", out)
    return out[:500]


def filled(v) -> bool:
    return not (v is None or v == "" or v == [] or v == {})


def first_val(obj: dict, keys):
    for k in keys:
        if isinstance(obj, dict) and k in obj and obj.get(k) is not None:
            return obj.get(k)
    return None


def int_or_none(v):
    if isinstance(v, bool) or v is None:
        return None
    if isinstance(v, int):
        return v
    if isinstance(v, float) and float(v).is_integer():
        return int(v)
    if isinstance(v, str) and re.fullmatch(r"-?\d+", v.strip()):
        return int(v.strip())
    return None


def parse_utc(value):
    """starting_at من SportMonks: 'YYYY-MM-DD HH:MM:SS' (UTC) أو ISO."""
    if not value:
        return None
    text = str(value).strip().replace("Z", "")
    for fmt in ("%Y-%m-%d %H:%M:%S", "%Y-%m-%dT%H:%M:%S", "%Y-%m-%d %H:%M", "%Y-%m-%d"):
        try:
            dt = datetime.strptime(text[:19], fmt)
            return dt.replace(tzinfo=timezone.utc)
        except ValueError:
            continue
    try:
        dt = datetime.fromisoformat(text)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(timezone.utc)
    except ValueError:
        return None


def parse_any_iso(value):
    if not value:
        return None
    try:
        dt = datetime.fromisoformat(str(value).replace("Z", "+00:00"))
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=CAIRO)
        return dt
    except ValueError:
        return parse_utc(value)


def cairo_iso(dt_utc) -> str | None:
    if dt_utc is None:
        return None
    return dt_utc.astimezone(CAIRO).isoformat(timespec="seconds")


def load_json(path: pathlib.Path, default=None):
    try:
        text = path.read_text(encoding="utf-8")
        return json.loads(text), text
    except (OSError, ValueError):
        return default, None


def write_json_like(path: pathlib.Path, data, original_text: str | None) -> bool:
    """يكتب بنفس تنسيق الملف الأصلي (indent + سطر أخير) ويسيب الملف زي ما هو لو مفيش تغيير."""
    indent = 1
    trailing = "\n"
    if original_text:
        m = re.search(r"\n( +)\"", original_text)
        if m:
            indent = min(len(m.group(1)), 4)
        trailing = "\n" if original_text.endswith("\n") else ""
    text = json.dumps(data, ensure_ascii=False, indent=indent)
    if trailing:
        text += trailing
    if original_text is not None and text == original_text:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")
    return True


class BudgetExhausted(Exception):
    pass


class Client:
    def __init__(self, token: str, cache: dict, report: dict):
        self.token = token
        self.cache = cache
        self.report = report
        self.run_sent = 0

    def _times(self) -> list:
        return self.cache.setdefault("request_times", [])

    def _prune_times(self, now_ts: float):
        cutoff = now_ts - 3600
        self.cache["request_times"] = [t for t in self._times() if isinstance(t, (int, float)) and t > cutoff]

    def get(self, path: str, params: dict | None = None, ttl: int = 3600, transform=None, label: str | None = None):
        params = {k: v for k, v in (params or {}).items() if v is not None}
        label = label or path
        key = path + ("?" + urllib.parse.urlencode(sorted(params.items())) if params else "")
        entries = self.cache.setdefault("entries", {})
        now_ts = time.time()
        ent = entries.get(key)
        if isinstance(ent, dict) and now_ts - ent.get("ts", 0) < ent.get("ttl", 0):
            self.report["cache_hits"] += 1
            return ent.get("data")
        errors = self.cache.setdefault("errors", {})
        cerr = errors.get(key)
        if isinstance(cerr, dict) and now_ts - cerr.get("ts", 0) < cerr.get("ttl", 0):
            self.report["skipped_cached_errors"].append(
                {"path": path, "label": label, "status": cerr.get("status"), "message": cerr.get("message")}
            )
            return None

        self._prune_times(now_ts)
        if len(self._times()) >= MAX_PER_HOUR:
            raise BudgetExhausted("hourly budget (%d/hour) reached" % MAX_PER_HOUR)
        if self.run_sent >= MAX_PER_RUN:
            raise BudgetExhausted("run budget (%d) reached" % MAX_PER_RUN)

        last = self.cache.get("last_request_at", 0) or 0
        recent = [t for t in self._times() if t > now_ts - 60]
        gap = BASE_GAP * (4 if len(recent) > 40 else 1)
        wait = gap - (now_ts - last)
        if wait > 0:
            time.sleep(min(wait, 30))

        query = dict(params)
        query["api_token"] = self.token
        url = API_BASE + path + "?" + urllib.parse.urlencode(query)
        safe_params = urllib.parse.urlencode(sorted(params.items())) if params else ""
        stamp = time.time()
        self._times().append(stamp)
        self.cache["last_request_at"] = stamp
        self.run_sent += 1
        self.report["requests_sent"] += 1
        if len(self.report["request_log"]) < 300:
            self.report["request_log"].append(label)

        status = None
        body = ""
        try:
            req = urllib.request.Request(url, headers={"Accept": "application/json", "User-Agent": "EspiTV-data/1.0"})
            with urllib.request.urlopen(req, timeout=40) as resp:
                status = resp.status
                body = resp.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as err:
            status = err.code
            try:
                body = err.read().decode("utf-8", "replace")
            except Exception:  # noqa: BLE001
                body = ""
            if status == 429:
                retry_after = 60
                try:
                    retry_after = int(err.headers.get("Retry-After") or 60)
                except (TypeError, ValueError):
                    retry_after = 60
                msg = redact(body, self.token)
                rec = {"path": path, "label": label, "status": status, "message": msg[:300]}
                self.report["errors"].append(rec)
                errors[key] = {"ts": time.time(), "ttl": min(max(retry_after, 120), 3600), "status": status, "message": msg[:200]}
                raise BudgetExhausted("rate limited (429), resets in %ss" % retry_after)
        except Exception as err:  # noqa: BLE001
            msg = redact(str(err), self.token)
            self.report["errors"].append({"path": path, "label": label, "status": status, "message": msg[:300]})
            return None

        if status == 200:
            try:
                doc = json.loads(body)
            except ValueError:
                self.report["errors"].append({"path": path, "label": label, "status": 200, "message": "invalid json"})
                return None
            if isinstance(doc, dict) and "data" not in doc and (doc.get("message") or doc.get("error")):
                status = 403 if any(k in str(doc).lower() for k in ("subscription", "plan", "access")) else 400
                msg = redact(doc.get("message") or doc.get("error") or "", self.token)
            else:
                rate_limit = doc.get("rate_limit") if isinstance(doc, dict) else None
                if isinstance(rate_limit, dict):
                    self.report["rate_limit"] = {k: rate_limit.get(k) for k in ("remaining", "resets_in_seconds", "requested_entity") if k in rate_limit}
                    rem = rate_limit.get("remaining")
                    if isinstance(rem, int):
                        self.cache["last_remaining"] = rem
                        if rem <= 1:
                            data = transform(doc) if transform else doc
                            entries[key] = {"ts": time.time(), "ttl": ttl, "data": data}
                            raise BudgetExhausted("SportMonks rate_limit.remaining=%s" % rem)
                data = transform(doc) if transform else doc
                entries[key] = {"ts": time.time(), "ttl": ttl, "data": data}
                return data

        msg = ""
        try:
            errdoc = json.loads(body) if body else {}
            if isinstance(errdoc, dict):
                msg = str(errdoc.get("message") or errdoc.get("error") or "")
        except ValueError:
            msg = body or ""
        if not msg:
            msg = body or ""
        msg = redact(msg, self.token)
        rec = {"path": path, "label": label, "status": status, "message": msg[:300], "query": safe_params[:200]}
        self.report["errors"].append(rec)
        low = msg.lower()
        plan_like = status == 403 or status == 401 or any(k in low for k in ("subscription", "not included", "your plan", "upgrade", "access"))
        if plan_like:
            self.report["rejected"].append(rec)
            errors[key] = {"ts": time.time(), "ttl": PERM_ERROR_TTL, "status": status, "message": msg[:200]}
        elif status in (404, 422):
            errors[key] = {"ts": time.time(), "ttl": 3600, "status": status, "message": msg[:200]}
        return None


# ------------------------------------------------------------------ transforms (compact)


def participant_side(p: dict):
    side = p.get("type") or p.get("location")
    if side in ("home", "away"):
        return side
    meta = p.get("meta")
    if isinstance(meta, dict) and meta.get("location") in ("home", "away"):
        return meta.get("location")
    return None


def compact_event(ev: dict, id_to_side: dict):
    type_obj = ev.get("type") if isinstance(ev.get("type"), dict) else None
    type_name = None
    if type_obj:
        type_name = type_obj.get("name") or type_obj.get("developer_name")
    part_id = ev.get("participant_id")
    item = {
        "id": ev.get("id"),
        "minute": ev.get("minute"),
        "extra_minute": ev.get("extra_minute"),
        "type_id": ev.get("type_id"),
        "type": type_name,
        "player_id": ev.get("player_id"),
        "player": ev.get("player_name"),
        "related_player": ev.get("related_player_name"),
        "team": id_to_side.get(part_id),
        "result": ev.get("result"),
        "sort": ev.get("sort_order") or ev.get("ordering"),
    }
    return {k: v for k, v in item.items() if v is not None}


def compact_fixture(fx: dict) -> dict:
    parts = [p for p in (fx.get("participants") or []) if isinstance(p, dict)]
    home = next((p for p in parts if participant_side(p) == "home"), None)
    away = next((p for p in parts if participant_side(p) == "away"), None)
    if home is None and len(parts) == 2:
        home, away = parts[0], parts[1]
    PROBES.setdefault("fixture_keys", sorted(fx.keys())[:70])
    if parts:
        PROBES.setdefault("participant_keys", sorted(parts[0].keys())[:40])
    id_to_side = {}
    if home and home.get("id") is not None:
        id_to_side[home.get("id")] = "home"
    if away and away.get("id") is not None:
        id_to_side[away.get("id")] = "away"

    scores = fx.get("scores") or []
    if scores and isinstance(scores[0], dict):
        PROBES.setdefault("score_keys", sorted(scores[0].keys())[:30])

    def pick_score(side: str):
        pid = (home if side == "home" else away or {}).get("id")
        candidates = [s for s in scores if isinstance(s, dict) and s.get("participant_id") == pid and isinstance(s.get("score"), dict)]
        if not candidates:
            return None
        current = [s for s in candidates if str(s.get("description") or "").upper() == "CURRENT"]
        chosen = current[0] if current else candidates[-1]
        return int_or_none(chosen["score"].get("goals"))

    lineups_raw = [l for l in (fx.get("lineups") or []) if isinstance(l, dict)]
    if lineups_raw:
        PROBES.setdefault("lineup_keys", sorted(lineups_raw[0].keys())[:40])
    lineups = {"home": [], "away": []}
    for item in lineups_raw:
        team_id = item.get("team_id") if item.get("team_id") is not None else item.get("participant_id")
        side = id_to_side.get(team_id)
        if side is None:
            continue
        player_obj = item.get("player") if isinstance(item.get("player"), dict) else None
        lineups[side].append({
            "player_id": item.get("player_id"),
            "name": item.get("player_name") or (player_obj or {}).get("name") or (player_obj or {}).get("display_name"),
            "number": item.get("jersey_number"),
            "position_id": item.get("position_id"),
            "formation_field": item.get("formation_field"),
            "formation_position": item.get("formation_position"),
            "type_id": item.get("type_id"),
            "image": (player_obj or {}).get("image_path") if player_obj else None,
        })

    events_raw = [e for e in (fx.get("events") or []) if isinstance(e, dict)]
    if events_raw:
        PROBES.setdefault("event_keys", sorted(events_raw[0].keys())[:40])
    events = [compact_event(e, id_to_side) for e in events_raw]

    stats_raw = [s for s in (fx.get("statistics") or []) if isinstance(s, dict)]
    if stats_raw:
        PROBES.setdefault("statistic_keys", sorted(stats_raw[0].keys())[:30])
    stats: dict = {}
    for st in stats_raw:
        pid = st.get("participant_id") if st.get("participant_id") is not None else st.get("team_id")
        side = id_to_side.get(pid)
        if side is None:
            continue
        type_obj = st.get("type") if isinstance(st.get("type"), dict) else None
        key = (type_obj or {}).get("name") or (type_obj or {}).get("developer_name") or ("type_%s" % st.get("type_id"))
        data = st.get("data")
        val = data.get("value") if isinstance(data, dict) else data
        stats.setdefault(key, {})[side] = val

    referees = [r.get("name") for r in (fx.get("referees") or []) if isinstance(r, dict) and r.get("name")]
    venue = fx.get("venue") if isinstance(fx.get("venue"), dict) else None
    league = fx.get("league") if isinstance(fx.get("league"), dict) else None
    state = fx.get("state") if isinstance(fx.get("state"), dict) else None
    start_utc = parse_utc(fx.get("starting_at"))
    return {
        "id": fx.get("id"),
        "league_id": fx.get("league_id") or (league or {}).get("id"),
        "season_id": fx.get("season_id"),
        "starting_at": fx.get("starting_at"),
        "kickoff": cairo_iso(start_utc),
        "state_id": fx.get("state_id"),
        "state": (state or {}).get("name") or (state or {}).get("short_name") or fx.get("state_name"),
        "league_name": (league or {}).get("name"),
        "home": {"id": (home or {}).get("id"), "name": (home or {}).get("name"), "image_path": (home or {}).get("image_path")},
        "away": {"id": (away or {}).get("id"), "name": (away or {}).get("name"), "image_path": (away or {}).get("image_path")},
        "home_score": pick_score("home"),
        "away_score": pick_score("away"),
        "venue": {k: venue.get(k) for k in ("id", "name", "city_name", "capacity", "surface", "image_path") if venue.get(k) is not None} if venue else None,
        "referees": referees,
        "lineups": lineups if (lineups["home"] or lineups["away"]) else None,
        "events": events,
        "statistics": stats,
    }


def fixture_page_transform(doc: dict) -> dict:
    data = doc.get("data") if isinstance(doc, dict) else None
    rows = data if isinstance(data, list) else []
    return {"items": [compact_fixture(fx) for fx in rows if isinstance(fx, dict)], "pagination": doc.get("pagination") or {}, "count": len(rows)}


def standings_transform(doc: dict) -> list:
    data = doc.get("data") if isinstance(doc, dict) else None
    rows = data if isinstance(data, list) else []
    out = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        PROBES.setdefault("standings_row_keys", sorted(row.keys())[:60])
        participant = row.get("participant") if isinstance(row.get("participant"), dict) else {}
        out.append({
            "position": int_or_none(first_val(row, ("position",))),
            "participant_id": row.get("participant_id") or participant.get("id"),
            "participant_name": participant.get("name") or row.get("participant_name"),
            "participant_image": participant.get("image_path"),
            "points": first_val(row, ("points",)),
            "played": first_val(row, ("played", "games_played", "matches_played", "gamePlayed")),
            "wins": first_val(row, ("won", "wins", "games_won", "gamesWon")),
            "draws": first_val(row, ("draw", "draws", "games_drawn", "gamesEven")),
            "losses": first_val(row, ("lost", "losses", "games_lost", "gamesLost")),
            "goals_for": first_val(row, ("goals_for", "for", "scored")),
            "goals_against": first_val(row, ("goals_against", "against", "conceded")),
            "goal_diff": first_val(row, ("goal_difference", "goal_diff", "gd")),
            "form": first_val(row, ("form",)),
        })
    return out


def topscorers_transform(doc: dict) -> list:
    data = doc.get("data") if isinstance(doc, dict) else None
    rows = data if isinstance(data, list) else []
    out = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        PROBES.setdefault("topscorer_row_keys", sorted(row.keys())[:50])
        player = row.get("player") if isinstance(row.get("player"), dict) else {}
        participant = row.get("participant") if isinstance(row.get("participant"), dict) else {}
        type_obj = row.get("type") if isinstance(row.get("type"), dict) else {}
        out.append({
            "position": int_or_none(first_val(row, ("position", "rank"))),
            "total": int_or_none(first_val(row, ("total", "goals", "value"))),
            "type_id": row.get("type_id"),
            "type_name": type_obj.get("name") or row.get("type_name"),
            "player_id": row.get("player_id") or player.get("id"),
            "player_name": player.get("name") or player.get("display_name") or row.get("player_name"),
            "player_image": player.get("image_path"),
            "team_id": row.get("participant_id") or row.get("team_id") or participant.get("id"),
            "team_name": participant.get("name") or row.get("participant_name"),
            "team_image": participant.get("image_path"),
        })
    return out


def teams_transform(doc: dict) -> list:
    data = doc.get("data") if isinstance(doc, dict) else None
    rows = data if isinstance(data, list) else []
    out = []
    for t in rows:
        if not isinstance(t, dict):
            continue
        PROBES.setdefault("team_keys", sorted(t.keys())[:40])
        out.append({"id": t.get("id"), "name": t.get("name"), "image_path": t.get("image_path")})
    return out


def leagues_transform(doc: dict) -> list:
    data = doc.get("data") if isinstance(doc, dict) else None
    rows = data if isinstance(data, list) else []
    out = []
    for lg in rows:
        if not isinstance(lg, dict):
            continue
        country = lg.get("country") if isinstance(lg.get("country"), dict) else {}
        out.append({"id": lg.get("id"), "name": lg.get("name"), "country": country.get("name") or lg.get("country_name"), "image_path": lg.get("image_path")})
    return out


# ------------------------------------------------------------------ cache dataset


def load_cache() -> dict:
    doc, _ = load_json(CACHE_PATH, None)
    if not isinstance(doc, dict):
        doc = {}
    doc.setdefault("version", 1)
    doc.setdefault("entries", {})
    doc.setdefault("errors", {})
    doc.setdefault("request_times", [])
    dataset = doc.setdefault("dataset", {})
    dataset.setdefault("fixtures", {})
    dataset.setdefault("standings", {})
    dataset.setdefault("topscorers", {})
    dataset.setdefault("teams", {})
    dataset.setdefault("leagues", {})
    return doc


def save_cache(cache: dict):
    today = now_cairo().date()
    fixtures = cache.get("dataset", {}).get("fixtures", {})
    drop = []
    for fid, item in fixtures.items():
        ko = parse_any_iso(item.get("kickoff") or item.get("starting_at"))
        if ko is None:
            continue
        day = ko.astimezone(CAIRO).date()
        if day < today - timedelta(days=8) or day > today + timedelta(days=8):
            drop.append(fid)
    for fid in drop:
        fixtures.pop(fid, None)
    text = json.dumps(cache, ensure_ascii=False, separators=(",", ":"))
    if len(text) > 4_500_000:
        entries = cache.get("entries", {})
        for key in sorted(entries, key=lambda k: entries[k].get("ts", 0))[:40]:
            if "/fixtures/" in key:
                entries.pop(key, None)
        text = json.dumps(cache, ensure_ascii=False, separators=(",", ":"))
    CACHE_PATH.parent.mkdir(parents=True, exist_ok=True)
    CACHE_PATH.write_text(text, encoding="utf-8")


# ------------------------------------------------------------------ fetch phase


def pagination_more(pag: dict, page: int, count: int) -> bool:
    if not isinstance(pag, dict):
        return False
    if isinstance(pag.get("has_more"), bool):
        return pag["has_more"]
    if pag.get("next_page"):
        return True
    per_page = int_or_none(pag.get("per_page"))
    total = int_or_none(pag.get("count"))
    if per_page and total:
        return page * per_page < total
    return False


def fetch_fixtures(client: Client, dataset: dict, report: dict, now: datetime):
    today = now.date()
    d_from = (today - timedelta(days=7)).isoformat()
    d_to = (today + timedelta(days=7)).isoformat()
    fetched_at = now.isoformat(timespec="seconds")
    got_any = False
    endpoint_used = None

    for include in INCLUDE_VARIANTS:
        page = 1
        page_items = []
        variant_failed = False
        while page <= MAX_PAGES:
            res = client.get(
                "/fixtures/between/%s/%s" % (d_from, d_to),
                {"include": include, "per_page": 50, "page": page},
                ttl=FIXTURES_TTL,
                transform=fixture_page_transform,
                label="fixtures_between_p%d" % page,
            )
            if res is None:
                if page == 1:
                    variant_failed = True
                break
            items = res.get("items") or []
            page_items.extend(items)
            if not pagination_more(res.get("pagination") or {}, page, res.get("count") or 0) or not items:
                break
            page += 1
        if variant_failed:
            continue
        endpoint_used = "fixtures/between"
        got_any = True
        for item in page_items:
            if item.get("id") is not None:
                item["fetched_at"] = fetched_at
                dataset["fixtures"][str(item["id"])] = item
        report["fixtures"]["fetch_include"] = include
        break

    if not got_any:
        for offset in range(-7, 8):
            day = (today + timedelta(days=offset)).isoformat()
            res = client.get(
                "/fixtures/date/%s" % day,
                {"include": INCLUDE_VARIANTS[-1], "per_page": 50, "page": 1},
                ttl=FIXTURES_TTL,
                transform=fixture_page_transform,
                label="fixtures_date_%s" % day,
            )
            if res and res.get("items"):
                got_any = True
                endpoint_used = "fixtures/date"
                for item in res["items"]:
                    if item.get("id") is not None:
                        item["fetched_at"] = fetched_at
                        dataset["fixtures"][str(item["id"])] = item
            if client.run_sent >= MAX_PER_RUN:
                break

    report["fixtures"]["endpoint"] = endpoint_used
    report["fixtures"]["fetched"] = len(dataset["fixtures"])
    return got_any


def seasons_from_fixtures(dataset: dict):
    counts: dict = {}
    for item in dataset.get("fixtures", {}).values():
        sid = item.get("season_id")
        lid = item.get("league_id")
        if sid is None:
            continue
        key = (int_or_none(sid), int_or_none(lid))
        counts[key] = counts.get(key, 0) + 1
    ordered = sorted(counts.items(), key=lambda kv: -kv[1])
    return ordered[:MAX_SEASONS]


def fetch_standings_and_scorers(client: Client, dataset: dict, report: dict, now: datetime):
    seasons = seasons_from_fixtures(dataset)
    fetched_at = now.isoformat(timespec="seconds")
    for (sid, lid), _count in seasons:
        if sid is None:
            continue
        res = client.get(
            "/standings/seasons/%s" % sid,
            {"include": "participant"},
            ttl=STANDINGS_TTL,
            transform=standings_transform,
            label="standings_s%s" % sid,
        )
        if isinstance(res, list) and res:
            dataset["standings"][str(sid)] = {"season_id": sid, "league_id": lid, "rows": res, "fetched_at": fetched_at}
        if client.run_sent >= MAX_PER_RUN:
            break

    for (sid, lid), _count in seasons:
        if sid is None:
            continue
        res = client.get(
            "/topscorers/seasons/%s" % sid,
            {"include": "participant;player"},
            ttl=SCORERS_TTL,
            transform=topscorers_transform,
            label="topscorers_s%s" % sid,
        )
        if isinstance(res, list) and res:
            dataset["topscorers"][str(sid)] = {"season_id": sid, "league_id": lid, "items": res, "fetched_at": fetched_at}
        if client.run_sent >= MAX_PER_RUN:
            break

    report["standings"]["seasons_fetched"] = len(dataset["standings"])
    report["scorers"]["seasons_fetched"] = len(dataset["topscorers"])


def fetch_teams_leagues(client: Client, dataset: dict, report: dict, now: datetime):
    fetched_at = now.isoformat(timespec="seconds")
    res = client.get("/leagues", {"per_page": 50, "page": 1, "include": "country"}, ttl=LEAGUES_TTL, transform=leagues_transform, label="leagues_p1")
    for lg in res or []:
        if lg.get("id") is not None:
            lg["fetched_at"] = fetched_at
            dataset["leagues"][str(lg["id"])] = lg

    seasons = seasons_from_fixtures(dataset)
    for (sid, lid), _count in seasons[:3]:
        if sid is None:
            continue
        teams = client.get("/teams/seasons/%s" % sid, {}, ttl=TEAMS_TTL, transform=teams_transform, label="teams_s%s" % sid)
        for tm in teams or []:
            if tm.get("id") is not None and tm.get("name"):
                tm["fetched_at"] = fetched_at
                dataset["teams"][str(tm["id"])] = tm
        if client.run_sent >= MAX_PER_RUN:
            break

    for item in dataset.get("fixtures", {}).values():
        for side in ("home", "away"):
            team = item.get(side) or {}
            if team.get("id") is not None and team.get("name"):
                cur = dataset["teams"].get(str(team["id"])) or {"id": team["id"], "name": team["name"]}
                if team.get("image_path"):
                    cur["image_path"] = team["image_path"]
                cur["fetched_at"] = item.get("fetched_at") or fetched_at
                dataset["teams"][str(team["id"])] = cur
    for st in dataset.get("standings", {}).values():
        for row in st.get("rows") or []:
            if row.get("participant_id") is not None and row.get("participant_name"):
                cur = dataset["teams"].get(str(row["participant_id"])) or {"id": row["participant_id"], "name": row["participant_name"]}
                if row.get("participant_image"):
                    cur["image_path"] = row["participant_image"]
                cur["fetched_at"] = cur.get("fetched_at") or st.get("fetched_at") or fetched_at
                dataset["teams"][str(row["participant_id"])] = cur
    for sc in dataset.get("topscorers", {}).values():
        for row in sc.get("items") or []:
            if row.get("team_id") is not None and row.get("team_name"):
                cur = dataset["teams"].get(str(row["team_id"])) or {"id": row["team_id"], "name": row["team_name"]}
                if row.get("team_image"):
                    cur["image_path"] = row["team_image"]
                cur["fetched_at"] = cur.get("fetched_at") or sc.get("fetched_at") or fetched_at
                dataset["teams"][str(row["team_id"])] = cur
    report["leagues"]["fetched"] = len(dataset["leagues"])
    report["teams"]["fetched"] = len(dataset["teams"])
