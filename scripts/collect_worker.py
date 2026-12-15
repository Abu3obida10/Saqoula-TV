#!/usr/bin/env python3
"""سحب بيانات وركر madrid-live وتحويلها لعقودنا في docs/data.

المصدر: https://madrid-live.mostafahassan1582000.workers.dev
  /v1/file/<name>.json                 ملفات الكتل (match_channels، expected_lineups، ...)
  /live_digest.json                    التيك اللحظي (في الجذر)
  /v1/file/match_details/<slug>.json   صفحة كل مباراة (venue/referee/coaches/form/h2h/teams/players)
  /v1/file/team_blocks/<id>.json       حالة الفريق (آخر مباريات/بطولة/قائمة)

قواعد:
  - ممنوع التخمين. المطابقة إما بمعرّف 365 اللي الوركر نفسه سجّله للمباراة (expected_lineups
    game_365_id، أو live_ticks seen_by "365/<id>" / pin_evidence.game)، أو بنفس الدقيقة UTC
    + نفس الفريقين بالأسماء. أكتر من مرشح واحد → null ومفيش كتابة.
  - ممنوع نمسح قيمة موجودة: بنكمّل الفاضي بس. الاستثناء التيك اللحظي (ملف جديد).
  - الشكل بيتاخد من الملفات المنشورة نفسها (قالب من صف موجود) — مفيش عقد جديد من دماغنا.
  - أي ملف الوركر بيرفضه أو بيرجّعه فاضي بيتسجل في التقرير، والملف القديم بتاعنا بيفضل زي ما هو.

المخرج: docs/data/worker_report.json فيه كل الأرقام، والمكاسب في الملفات المنشورة.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA_DIR = ROOT / "docs" / "data"
REPORT_PATH = DATA_DIR / "worker_report.json"

BASE = "https://madrid-live.mostafahassan1582000.workers.dev"
FILE_BASE = BASE + "/v1/file/"

CAIRO = dt.timezone(dt.timedelta(hours=2))

TIMEOUT = 45
RETRIES = 2
UA = "SaqoulaTV/worker-collector (+https://github.com/Abu3obida10/Saqoula-TV)"

MAX_MATCH_DETAILS = 120
MAX_TEAM_BLOCKS = 40
DETAIL_LIVE_REFRESH = dt.timedelta(minutes=30)
DETAIL_SOON_REFRESH = dt.timedelta(hours=3)
DETAIL_PAST_REFRESH = dt.timedelta(hours=24)
BLOCK_REFRESH = dt.timedelta(hours=24)

BLOCKS = [
    "match_center.json",
    "live_ticks.json",
    "lineups_index.json",
    "ys_lineups_history.json",
    "expected_lineups.json",
    "competition_standings.json",
    "competition_scorers.json",
    "league_scorers_ar.json",
    "match_channels.json",
    "channels_frequencies.json",
    "match_satellite.json",
    "team_crests.json",
    "team_name_map.json",
    "player_names_ar.json",
    "match_stats.json",
    "match_goals.json",
    "match_events.json",
    "news.json",
    "match_h2h.json",
    "team_blocks_index.json",
    "waaz.json",
    "prayer_times.json",
]
OPTIONAL_FILES = ["logos/provenance.json"]

ARABIC_RE = re.compile(r"[\u0600-\u06FF]")
DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670\u0640]")
SPACES_RE = re.compile(r"\s+")


def now() -> dt.datetime:
    return dt.datetime.now(tz=CAIRO)


def clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    value = unicodedata.normalize("NFC", DIACRITICS_RE.sub("", text))
    return SPACES_RE.sub(" ", value).strip()


def norm(text: object) -> str:
    """تطبيع للمقارنة بس: توحيد الهمزات والياء والتاء المربوطة وشيل علامات الترقيم."""
    value = clean(text).lower()
    value = value.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    value = value.replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
    value = re.sub(r"[^\w\u0600-\u06FF]+", " ", value)
    return SPACES_RE.sub(" ", value).strip()


def name_set(*values: object) -> set[str]:
    out = {norm(v) for v in values if isinstance(v, str)}
    return {v for v in out if len(v) > 1}


def load(path: pathlib.Path, default: object = None) -> object:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        return default


def write_json(path: pathlib.Path, payload: object, compact: bool = False) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    if compact:
        text = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    else:
        text = json.dumps(payload, ensure_ascii=False, indent=2)
    path.write_text(text + "\n", encoding="utf-8")


def fetch(url: str) -> tuple[object, str | None, int]:
    """(payload, error, bytes). payload None لو فشل."""
    last = "unknown"
    for attempt in range(RETRIES + 1):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
                raw = response.read()
                if not raw:
                    return None, "empty_body", 0
                return json.loads(raw.decode("utf-8")), None, len(raw)
        except urllib.error.HTTPError as error:
            last = f"http_{error.code}"
            if error.code in (403, 404, 410):
                return None, last, 0
        except json.JSONDecodeError:
            return None, "not_json", 0
        except Exception as error:  # noqa: BLE001
            last = type(error).__name__ + ": " + str(error)[:80]
        if attempt < RETRIES:
            time.sleep(1.5 * (attempt + 1))
    return None, last, 0


def fetch_block(name: str, report: dict) -> object:
    url = FILE_BASE + urllib.parse.quote(name)
    payload, error, size = fetch(url)
    entry = report["files"].setdefault(
        name, {"ok": False, "bytes": 0, "error": None, "items": None, "url": url}
    )
    entry["bytes"] = size
    entry["error"] = error
    entry["ok"] = payload is not None
    return payload


def slug_of(match_key: str) -> str:
    """'2026-12-16|19:30|ys:9826|ys:8472' → '2026_12_16_19_30_ys_9826_ys_8472'."""
    return re.sub(r"[|:]", "_", match_key.strip())


def rate(text: str) -> dt.datetime | None:
    if not isinstance(text, str) or not text:
        return None
    try:
        value = text.replace("Z", "+00:00")
        parsed = dt.datetime.fromisoformat(value)
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=dt.timezone.utc)
        return parsed
    except Exception:  # noqa: BLE001
        return None


def build_join(fixtures: dict, live_ticks: dict, channels: dict,
               expected: dict | None = None) -> tuple[dict, dict]:
    """يرجّع (game_id → match_key) و (buckets بالدقيقة)."""
    by_game: dict[str, str] = {}

    for row in (expected or {}).get("fixtures") or []:
        if not isinstance(row, dict):
            continue
        game_id = row.get("game_365_id")
        key = clean(row.get("match_key"))
        if isinstance(game_id, int) and key:
            by_game.setdefault(str(game_id), key)

    ticks = (live_ticks or {}).get("matches") if isinstance(live_ticks, dict) else None
    if isinstance(ticks, dict):
        for key, row in ticks.items():
            if not isinstance(row, dict):
                continue
            ids: set[str] = set()
            for seen in row.get("seen_by") or []:
                post = str((seen or {}).get("post") or "")
                if post.startswith("365/"):
                    ids.add(post[4:])
            pin = row.get("pin_evidence") or {}
            if isinstance(pin.get("game"), int):
                ids.add(str(pin["game"]))
            for game_id in ids:
                by_game.setdefault(game_id, key)

    rows = []
    for row in (channels or {}).get("matches") or []:
        if not isinstance(row, dict):
            continue
        kickoff = clean(row.get("kickoff_utc"))
        if not kickoff:
            continue
        rows.append(
            {
                "key": row.get("match_key"),
                "kickoff": kickoff[:16],
                "home": name_set(row.get("home"), row.get("home_name_ar"), row.get("home_en")),
                "away": name_set(row.get("away"), row.get("away_name_ar"), row.get("away_en")),
                "row": row,
            }
        )
    buckets: dict[str, list[dict]] = {}
    for item in rows:
        buckets.setdefault(item["kickoff"], []).append(item)

    return by_game, buckets


def match_fixture(entry: dict, by_game: dict, buckets: dict) -> dict | None:
    """صف match_channels للمباراة بتاعتنا، أو None لو مش متأكد."""
    game_id = str(entry.get("game_id") or "")
    if game_id and game_id in by_game:
        key = by_game[game_id]
        for bucket in buckets.values():
            for item in bucket:
                if item["key"] == key:
                    return item
        return {"key": key, "row": None, "kickoff": None, "home": set(), "away": set()}

    kickoff = clean(entry.get("kickoff"))[:16]
    if not kickoff:
        return None
    home = name_set(entry.get("home"), entry.get("home_ar"))
    away = name_set(entry.get("away"), entry.get("away_ar"))
    if not home or not away:
        return None
    found = [
        item
        for item in buckets.get(kickoff, [])
        if (home & item["home"]) and (away & item["away"])
    ]
    return found[0] if len(found) == 1 else None


def apply_live_digest(digest: object, fixtures: dict, by_game: dict, report: dict) -> None:
    if not isinstance(digest, dict):
        return
    rows = digest.get("matches") or []
    key_to_game: dict[str, str] = {}
    for entry in fixtures.get("matches") or []:
        game_id = str(entry.get("game_id") or "")
        key = by_game.get(game_id)
        if game_id and key:
            key_to_game[key] = game_id

    out: dict[str, dict] = {}
    for row in rows:
        if not isinstance(row, dict):
            continue
        key = clean(row.get("key"))
        game_id = key_to_game.get(key)
        record = {
            "key": key,
            "status": row.get("status"),
            "score_home": row.get("score_home"),
            "score_away": row.get("score_away"),
            "minute": row.get("minute"),
            "stale": bool(row.get("stale")),
            "last_event": row.get("last_event"),
        }
        if game_id:
            out[game_id] = record
    payload = {
        "updated_at": clean(digest.get("served_at_utc")),
        "source_read_utc": clean(digest.get("source_read_utc")),
        "source": "worker:/live_digest.json",
        "count": len(out),
        "matches": out,
    }
    write_json(DATA_DIR / "live_ticks.json", payload, compact=True)
    report["live"] = {
        "rows": len(rows),
        "matched_to_our_game_id": len(out),
        "served_at_utc": payload["updated_at"],
    }

    filled = 0
    for entry in fixtures.get("matches") or []:
        game_id = str(entry.get("game_id") or "")
        record = out.get(game_id)
        if not record:
            continue
        if record["status"] == "live" or record["minute"]:
            entry["worker_minute"] = record["minute"]
            if record["last_event"]:
                entry["worker_last_event"] = record["last_event"]
            filled += 1
    report["live"]["fixtures_touched"] = filled


def channel_values(row: dict) -> tuple[str | None, str | None, list[dict]]:
    """(القناة، المعلق، الأقمار) من صف match_channels — من غير تخمين."""
    if not isinstance(row, dict):
        return None, None, []
    channel = None
    commentator = None
    for pair in row.get("pairs") or []:
        if not isinstance(pair, dict):
            continue
        name = clean(pair.get("channel"))
        voice = clean(pair.get("commentator"))
        if not name and not voice:
            continue
        if channel is None and name:
            channel = name
        if commentator is None and voice:
            commentator = voice
    if channel is None:
        channel = clean(row.get("channel")) or None
    if commentator is None:
        commentator = clean(row.get("commentator")) or clean(row.get("commentator_ar")) or None
    sats = []
    for sat in row.get("satellites") or []:
        if not isinstance(sat, dict):
            continue
        name = clean(sat.get("satellite"))
        if not name:
            continue
        sats.append(
            {
                "satellite": name,
                "position": sat.get("position"),
                "frequency": sat.get("frequency_tune") or sat.get("frequency"),
                "polarity": sat.get("polarity"),
                "symbol_rate": sat.get("symbol_rate"),
                "fec": sat.get("fec"),
                "encryption": sat.get("encryption"),
            }
        )
    return channel or None, commentator or None, sats


def sat_template(fixtures: dict) -> dict | None:
    """قالب سطر أقمار موجود في الملف — عشان نكتب بنفس العقد بالحرف."""
    for entry in fixtures.get("matches") or []:
        sats = entry.get("satellites")
        if isinstance(sats, list) and sats and isinstance(sats[0], dict):
            return sats[0]
    return None


def apply_channels(fixtures: dict, channels: dict, satellite: dict, by_game: dict, buckets: dict,
                   report: dict) -> None:
    template = sat_template(fixtures)
    gap_index: dict[str, object] = {}
    for gap in (satellite or {}).get("matches") or []:
        if isinstance(gap, dict) and gap.get("match_key"):
            gap_index[gap["match_key"]] = gap

    stat = {
        "fixtures": len(fixtures.get("matches") or []),
        "matched": 0,
        "channel_filled": 0,
        "commentator_filled": 0,
        "venue_filled": 0,
        "satellites_filled": 0,
        "satellites_kept_separate": 0,
        "unmatched": 0,
    }
    for entry in fixtures.get("matches") or []:
        item = match_fixture(entry, by_game, buckets)
        if item is None:
            stat["unmatched"] += 1
            continue
        stat["matched"] += 1
        row = item["row"]
        if not isinstance(row, dict):
            continue
        channel, commentator, sats = channel_values(row)
        if channel and not clean(entry.get("channel")):
            entry["channel"] = channel
            stat["channel_filled"] += 1
        if commentator and not clean(entry.get("commentator")):
            entry["commentator"] = commentator
            stat["commentator_filled"] += 1
        venue = clean(row.get("venue_ar")) or clean(row.get("stadium"))
        if not venue:
            gap = gap_index.get(item["key"])
            if isinstance(gap, dict):
                venue = clean((gap.get("ysscores") or {}).get("stadium"))
        if venue and not clean(entry.get("venue_ar")):
            entry["venue_ar"] = venue
            stat["venue_filled"] += 1
        if sats:
            gap = gap_index.get(item["key"]) or {}
            confirmed = []
            for candidate in gap.get("confirmed") or []:
                if isinstance(candidate, dict):
                    confirmed.append(candidate)
            if template is not None and not entry.get("satellites"):
                shaped = []
                for sat in sats:
                    line = dict(template)
                    for key in list(line):
                        if key not in sat and not isinstance(line[key], (str, int, float, bool, type(None))):
                            line.pop(key, None)
                    line.update({k: v for k, v in sat.items() if v is not None})
                    shaped.append(line)
                entry["satellites"] = shaped
                stat["satellites_filled"] += 1
            elif not entry.get("satellites_worker"):
                entry["satellites_worker"] = sats
                stat["satellites_kept_separate"] += 1
            if confirmed and not entry.get("broadcasts_confirmed"):
                entry["broadcasts_confirmed"] = [
                    {
                        "channel": clean(c.get("channel_display") or c.get("channel")),
                        "commentator": clean(c.get("commentator_livefeed")) or None,
                        "sources": c.get("sources"),
                    }
                    for c in confirmed
                    if clean(c.get("channel_display") or c.get("channel"))
                ]
    report["fixtures_channels"] = stat


def apply_standings(standings: object, worker: object, report: dict) -> None:
    if not isinstance(standings, list) or not isinstance(worker, dict):
        return
    comps = worker.get("competitions") or {}
    by_name: dict[str, dict] = {}
    for name, comp in comps.items():
        if not isinstance(comp, dict):
            continue
        keys = {norm(name)}
        for alias in comp.get("keys") or []:
            keys.add(norm(alias))
        if comp.get("display_ar"):
            keys.add(norm(comp["display_ar"]))
        for key in keys:
            by_name.setdefault(key, comp)

    stat = {"tables": len(standings), "tables_matched": 0, "rows": 0,
            "logo_filled": 0, "form_filled": 0, "worker_only_competitions": 0}
    for table in standings:
        if not isinstance(table, dict):
            continue
        keys = [norm(table.get("competition_ar")), norm(table.get("competition"))]
        comp = next((by_name[k] for k in keys if k and k in by_name), None)
        if comp is None:
            continue
        stat["tables_matched"] += 1
        rows = {}
        for chunk in comp.get("tables") or []:
            for row in chunk.get("rows") or []:
                if isinstance(row, dict) and clean(row.get("name_ar")):
                    rows.setdefault(norm(row["name_ar"]), row)
        for row in table.get("rows") or []:
            if not isinstance(row, dict):
                continue
            stat["rows"] += 1
            mirror = rows.get(norm(row.get("team_ar")) or "")
            if mirror is None:
                continue
            if not row.get("logo_url") and mirror.get("crest"):
                row["logo_url"] = mirror["crest"]
                row["logo_source"] = "worker:competition_standings"
                stat["logo_filled"] += 1
            form = mirror.get("form")
            if not row.get("form") and isinstance(form, list) and form:
                row["form"] = "".join(str(x) for x in form[:5])
                stat["form_filled"] += 1
    stat["worker_only_competitions"] = max(0, len(comps) - stat["tables_matched"])
    report["standings"] = stat


def apply_scorers(worker: object, league_ar: object, names_map: dict, report: dict) -> None:
    """بينكّم الاسم العربي والأرقام في scorers_<id>.json — مفيش صفوف جديدة."""
    pools: dict[str, dict] = {}
    for comp_name, comp in ((worker or {}).get("competitions") or {}).items():
        if not isinstance(comp, dict):
            continue
        pool: dict[str, dict] = {}
        for row in (comp.get("scorers") or []) + (comp.get("assists") or []):
            if not isinstance(row, dict):
                continue
            key = norm(row.get("player_ar")) or norm(row.get("player_en"))
            if key:
                pool.setdefault(key, row)
        pools[norm(comp_name)] = pool
    for comp in (league_ar or {}).get("competitions") or []:
        if not isinstance(comp, dict):
            continue
        pool = {}
        for row in comp.get("scorers") or []:
            if not isinstance(row, dict):
                continue
            key = norm(row.get("player_ar"))
            if key:
                pool.setdefault(key, row)
        for key in (norm(comp.get("competition_ar")), norm(comp.get("competition_ar_ys"))):
            if key:
                pools.setdefault(key, pool)

    stat = {"files": 0, "rows": 0, "name_filled": 0, "value_filled": 0, "files_matched": 0}
    for path in sorted(DATA_DIR.glob("scorers_*.json")):
        payload = load(path)
        if not isinstance(payload, dict):
            continue
        stat["files"] += 1
        competition = payload.get("competition") or {}
        keys = [norm(competition.get("name_ar")), norm(competition.get("name"))]
        pool = next((pools[k] for k in keys if k and k in pools), None)
        if pool is not None:
            stat["files_matched"] += 1
        changed = False
        for row in payload.get("scorers") or []:
            if not isinstance(row, dict):
                continue
            stat["rows"] += 1
            if not clean(row.get("player_ar")):
                name = clean(row.get("name"))
                arabic = names_map.get(name) or names_map.get(name.lower())
                if arabic:
                    row["player_ar"] = arabic
                    row["player_ar_source"] = "worker:player_names_ar"
                    stat["name_filled"] += 1
                    changed = True
            if pool is None:
                continue
            key = norm(row.get("player_ar")) or norm(row.get("name"))
            mirror = pool.get(key)
            if not mirror:
                continue
            for field, source in (
                ("goals", "value"),
                ("assists", None),
                ("penalty_goals", "penalties"),
                ("player_image", "photo"),
            ):
                if row.get(field) in (None, "") and source:
                    if mirror.get(source) not in (None, ""):
                        row[field] = mirror[source]
                        stat["value_filled"] += 1
                        changed = True
        if changed:
            write_json(path, payload)
    report["scorers"] = stat


def player_row(player: dict, names_map: dict) -> dict:
    latin = clean(player.get("name_latin") or player.get("name"))
    arabic = clean(player.get("name_ar")) or names_map.get(latin) or None
    position = clean(player.get("position")) or None
    return {
        "id": player.get("player_id") or player.get("id"),
        "athlete_id": player.get("player_id") or player.get("athlete_id"),
        "name": latin or None,
        "name_ar": arabic,
        "number": player.get("shirt_number"),
        "position": position,
        "position_ar": clean(player.get("position_ar")) or None,
        "role": None,
        "line": player.get("line"),
        "field_position": {"x": player.get("x"), "y": player.get("y")}
        if player.get("x") is not None
        else None,
        "rating": player.get("rating"),
        "image": player.get("photo") or None,
    }


def apply_lineups(lineups: dict, details: dict, expected: object, by_game: dict,
                  buckets: dict, names_map: dict, fixtures: dict, report: dict) -> None:
    games = lineups.setdefault("games", {})
    players_cache = lineups.setdefault("players", {})
    cards = details.setdefault("games", {})
    allowed = {str(entry.get("game_id")) for entry in fixtures.get("matches") or []}
    allowed |= set(cards.keys())

    stat = {"candidates": 0, "with_xi": 0, "written": 0, "name_ar_added": 0,
            "unmapped": 0, "skipped_existing": 0, "not_ours": 0}
    for row in (expected or {}).get("fixtures") or []:
        if not isinstance(row, dict):
            continue
        stat["candidates"] += 1
        home = row.get("home") or {}
        away = row.get("away") or {}
        starters_home = (home or {}).get("starters") or []
        starters_away = (away or {}).get("starters") or []
        if not starters_home and not starters_away:
            continue
        stat["with_xi"] += 1
        game_id = str(row.get("game_365_id") or "")
        if not game_id:
            entry = {
                "kickoff": clean(row.get("kickoff_utc")),
                "home": home.get("team_name_ar"),
                "away": away.get("team_name_ar"),
            }
            found = match_fixture(entry, {}, buckets)
            game_id = str(found.get("game_id") or "") if found else ""
        if not game_id:
            stat["unmapped"] += 1
            continue
        if game_id not in allowed:
            stat["not_ours"] += 1
            continue

        existing = games.get(game_id)
        already = isinstance(existing, dict) and (existing.get("home") or {}).get("starters")
        if already and clean((existing or {}).get("source")) == "365scores.com":
            stat["skipped_existing"] += 1
            continue

        def side(block: dict) -> dict:
            starters = block.get("starters") or []
            rows = []
            for player in starters:
                shaped = player_row(player, names_map)
                if shaped["name_ar"] and not clean(player.get("name_ar")):
                    stat["name_ar_added"] += 1
                rows.append(shaped)
                if shaped["id"] is not None:
                    players_cache.setdefault(str(shaped["id"]), shaped.get("image"))
            bench = []
            for player in block.get("bench") or []:
                bench.append(player_row(player, names_map))
            return {
                "team": clean(block.get("team_name_ar")) or None,
                "formation": block.get("formation"),
                "status": block.get("status"),
                "starters": rows,
                "bench": bench,
            }

        games[game_id] = {
            "home": side(home),
            "away": side(away),
            "home_formation": home.get("formation"),
            "away_formation": away.get("formation"),
            "source": "worker:expected_lineups",
            "checked_at": clean(row.get("checked_at")),
        }
        stat["written"] += 1

        card = cards.setdefault(game_id, {})
        line = card.get("lineups") or {}
        if not (line.get("home") or line.get("away")):
            card["lineups"] = {
                "formation": home.get("formation") or away.get("formation"),
                "home": games[game_id]["home"]["starters"],
                "away": games[game_id]["away"]["starters"],
                "home_formation": home.get("formation"),
                "away_formation": away.get("formation"),
                "home_bench": games[game_id]["home"]["bench"],
                "away_bench": games[game_id]["away"]["bench"],
                "home_status": home.get("status"),
                "away_status": away.get("status"),
                "source": "worker:expected_lineups",
                "checked_at": clean(row.get("checked_at")),
            }
            card.setdefault("lineups_available", True)
            card["lineup_source"] = "worker:expected_lineups"

        for entry in fixtures.get("matches") or []:
            if str(entry.get("game_id")) == game_id and not entry.get("lineups_365"):
                entry["lineups_worker"] = {
                    "home": len(games[game_id]["home"]["starters"]),
                    "away": len(games[game_id]["away"]["starters"]),
                    "source": "worker:expected_lineups",
                }
    report["lineups"] = stat


def detail_due(cache: dict, game_id: str, kickoff: dt.datetime | None, moment: dt.datetime) -> bool:
    entry = cache.get(game_id)
    if not isinstance(entry, dict):
        return True
    read = rate(entry.get("fetched_at"))
    if read is None:
        return True
    age = moment - read
    if kickoff is None:
        return age > DETAIL_PAST_REFRESH
    delta = kickoff - moment
    if abs(delta) <= dt.timedelta(hours=3):
        return age > DETAIL_LIVE_REFRESH
    if delta > dt.timedelta(0):
        return age > DETAIL_SOON_REFRESH
    return age > DETAIL_PAST_REFRESH


def apply_details(fixtures: dict, details: dict, h2h: dict, cache_obj: dict, by_game: dict,
                  buckets: dict, report: dict, budget: int = MAX_MATCH_DETAILS) -> None:
    cache = cache_obj.setdefault("matches", {})
    cards = details.setdefault("games", {})
    moment = now()

    queue: list[tuple[float, dict]] = []
    for entry in fixtures.get("matches") or []:
        kickoff = rate(clean(entry.get("kickoff")))
        rank = abs((kickoff - moment).total_seconds()) if kickoff is not None else 0.0
        queue.append((rank, entry))
    queue.sort(key=lambda item: item[0])

    stat = {"queued": len(queue), "fetched": 0, "from_cache": 0, "failed": 0,
            "budget": budget, "venue": 0, "referee": 0, "coaches": 0,
            "form": 0, "h2h": 0, "table": 0, "fixture_venue": 0, "errors": {}}
    done = 0
    for _, entry in queue:
        game_id = str(entry.get("game_id") or "")
        if not game_id:
            continue
        kickoff = rate(clean(entry.get("kickoff")))
        if not detail_due(cache, game_id, kickoff, moment):
            stat["from_cache"] += 1
            page = None
        else:
            if done >= budget:
                continue
            item = match_fixture(entry, by_game, buckets)
            key = (item or {}).get("key")
            if not key:
                continue
            payload, error, size = fetch(
                FILE_BASE + "match_details/" + urllib.parse.quote(slug_of(key) + ".json")
            )
            done += 1
            if payload is None:
                stat["failed"] += 1
                stat["errors"][key] = error
                continue
            stat["fetched"] += 1
            page = payload
            cache[game_id] = {"fetched_at": moment.isoformat(), "key": key}
        if not isinstance(page, dict):
            continue

        card = cards.setdefault(game_id, {})
        venue = page.get("venue") or {}
        if clean(venue.get("name_ar")):
            if not card.get("venue"):
                card["venue"] = {
                    "name": clean(venue.get("name_latin")) or None,
                    "name_ar": clean(venue.get("name_ar")) or None,
                    "city": clean(venue.get("city")) or None,
                    "city_ar": clean(venue.get("city_ar")) or None,
                    "country": clean(venue.get("country")) or None,
                }
                stat["venue"] += 1
            if not clean(entry.get("venue_ar")):
                entry["venue_ar"] = clean(venue.get("name_ar"))
                stat["fixture_venue"] += 1
        referee = page.get("referee") or {}
        name_ar = clean(referee.get("name_ar"))
        name_latin = clean(referee.get("name_latin"))
        if name_ar or name_latin:
            if not card.get("referee"):
                card["referee"] = {
                    "name": name_latin or None,
                    "name_ar": name_ar or None,
                    "source": "worker:match_details",
                }
                stat["referee"] += 1
            if not clean(entry.get("referee")):
                entry["referee"] = name_latin or None
            if name_ar and not clean(entry.get("referee_ar")):
                entry["referee_ar"] = name_ar
        coaches = page.get("coaches") or {}
        if coaches and not card.get("coaches"):
            shaped = {}
            for side_key in ("home", "away"):
                block = coaches.get(side_key) or {}
                if clean(block.get("name_ar")) or clean(block.get("name_latin")):
                    shaped[side_key] = {
                        "name": clean(block.get("name_latin")) or None,
                        "name_ar": clean(block.get("name_ar")) or None,
                    }
            if shaped:
                card["coaches"] = shaped
                stat["coaches"] += 1
        form = page.get("form") or {}
        if form and not card.get("form"):
            shaped = {}
            for side_key in ("home", "away"):
                block = form.get(side_key) or {}
                rows = []
                for match in block.get("last5") or []:
                    if not isinstance(match, dict):
                        continue
                    rows.append(
                        {
                            "date": match.get("date"),
                            "result": match.get("result"),
                            "score": match.get("score"),
                            "opponent_ar": clean(match.get("opponent")) or None,
                            "venue": match.get("venue"),
                            "competition_ar": clean(match.get("competition")) or None,
                        }
                    )
                if rows:
                    shaped[side_key] = {"last5": rows, "count": block.get("count")}
            if shaped:
                card["form"] = shaped
                stat["form"] += 1
        teams = page.get("teams") or {}
        shaped_teams = {}
        for side_key in ("home", "away"):
            block = teams.get(side_key) or {}
            if not isinstance(block, dict):
                continue
            keep = {}
            for field in ("name_latin", "country_code", "city", "city_ar", "colour",
                          "season", "table", "season_stats", "squad", "crest"):
                if block.get(field) not in (None, "", {}):
                    keep[field] = block[field]
            if block.get("league"):
                league = block["league"]
                keep["league"] = {
                    "id": (league or {}).get("id"),
                    "name_latin": clean((league or {}).get("name_latin")) or None,
                }
            arabic = clean(entry.get("home_ar") if side_key == "home" else entry.get("away_ar"))
            if arabic:
                keep["name_ar"] = arabic
            if keep:
                shaped_teams[side_key] = keep
        if shaped_teams and not card.get("teams"):
            card["teams"] = shaped_teams
            stat["table"] += 1
        h2h_block = page.get("h2h")
        if isinstance(h2h_block, dict) and h2h_block.get("matches"):
            rows = []
            for match in h2h_block["matches"]:
                if not isinstance(match, dict):
                    continue
                rows.append(
                    {
                        "utc": match.get("utc"),
                        "competition_ar": clean(match.get("league_ar")) or None,
                        "home_ar": clean(match.get("home_ar")) or None,
                        "away_ar": clean(match.get("away_ar")) or None,
                        "score_home": match.get("score_home"),
                        "score_away": match.get("score_away"),
                    }
                )
            entry_h2h = {
                "total": h2h_block.get("matches_total"),
                "split": h2h_block.get("split"),
                "matches": rows,
                "source": "worker:match_details",
            }
            card["h2h"] = entry_h2h
            h2h.setdefault("matches", {})[game_id] = entry_h2h
            stat["h2h"] += 1
        if not clean(entry.get("competition_ar")) and clean(page.get("competition_ar")):
            entry["competition_ar"] = clean(page.get("competition_ar"))

    report["match_details"] = stat


def apply_crests(crests: object, name_map: object, details: dict, report: dict) -> None:
    teams = (crests or {}).get("teams") or []
    table: dict[str, str] = {}
    for team in teams:
        if not isinstance(team, dict):
            continue
        crest = clean(team.get("crest"))
        arabic = clean(team.get("name_ar"))
        if crest and arabic:
            table.setdefault(arabic, crest)
    write_json(
        DATA_DIR / "crests_worker.json",
        {
            "updated_at": now().isoformat(),
            "source": "worker:team_crests.json",
            "count": len(table),
            "by_team_ar": table,
        },
        compact=True,
    )
    filled = 0
    for card in ((details or {}).get("games") or {}).values():
        if not isinstance(card, dict):
            continue
        for side in ((card.get("teams") or {}).values()):
            if isinstance(side, dict) and not clean(side.get("crest")):
                arabic = clean(side.get("name_ar")) or ""
                if arabic in table:
                    side["crest"] = table[arabic]
                    filled += 1
    resolved = len(((name_map or {}).get("resolved") or {}))
    report["crests"] = {"teams": len(teams), "with_arabic_name": len(table),
                        "crest_filled_in_details": filled,
                        "name_map_resolved": resolved}


def publish_names(names: object, details: dict, lineups: dict, report: dict) -> dict:
    raw = (names or {}).get("names") or {}
    table: dict[str, str] = {}
    lower: dict[str, str] = {}
    for latin, row in raw.items():
        if not isinstance(row, dict):
            continue
        arabic = clean(row.get("ar"))
        if not arabic:
            continue
        table[latin] = arabic
        lower[latin.lower()] = arabic
    write_json(
        DATA_DIR / "player_names_ar.json",
        {
            "updated_at": now().isoformat(),
            "source": "worker:player_names_ar.json",
            "count": len(table),
            "names": table,
        },
        compact=True,
    )
    filled = 0
    for card in ((details or {}).get("games") or {}).values():
        if not isinstance(card, dict):
            continue
        for goal in card.get("goals") or []:
            if isinstance(goal, dict) and not clean(goal.get("player_ar")):
                name = clean(goal.get("player") or goal.get("player_name"))
                arabic = table.get(name) or lower.get(name.lower())
                if arabic:
                    goal["player_ar"] = arabic
                    filled += 1
    for game in ((lineups or {}).get("games") or {}).values():
        if not isinstance(game, dict):
            continue
        for side in ("home", "away"):
            block = game.get(side) or {}
            for key in ("starters", "bench"):
                for player in block.get(key) or []:
                    if isinstance(player, dict) and not clean(player.get("name_ar")):
                        name = clean(player.get("name"))
                        arabic = table.get(name) or lower.get(name.lower())
                        if arabic:
                            player["name_ar"] = arabic
                            filled += 1
    report["names"] = {"map": len(table), "applied": filled}
    return table


def apply_waaz(waaz: object, report: dict) -> None:
    if not isinstance(waaz, dict):
        return
    scholars = []
    total = 0
    for scholar in waaz.get("scholars") or []:
        if not isinstance(scholar, dict):
            continue
        lectures = []
        for lecture in scholar.get("lectures") or []:
            if not isinstance(lecture, dict):
                continue
            title = clean(lecture.get("t"))
            url = clean(lecture.get("u"))
            if not title or not url:
                continue
            lectures.append(
                {
                    "id": lecture.get("i"),
                    "title": title,
                    "url": url,
                    "duration_s": lecture.get("d"),
                    "size_b": lecture.get("s"),
                }
            )
        if not lectures:
            continue
        total += len(lectures)
        scholars.append(
            {
                "id": scholar.get("id"),
                "name": clean(scholar.get("name")),
                "archive": scholar.get("archive"),
                "count": len(lectures),
                "lectures": lectures,
            }
        )
    if not scholars:
        return
    write_json(
        DATA_DIR / "waaz.json",
        {
            "updated_at": now().isoformat(),
            "source": "worker:waaz.json",
            "scholars": scholars,
            "count": total,
        },
        compact=True,
    )
    report["waaz"] = {"scholars": len(scholars), "lectures": total}


def apply_prayer_times(times: object, report: dict) -> None:
    if not isinstance(times, dict):
        return
    days = [day for day in times.get("days") or [] if isinstance(day, dict) and day.get("date")]
    if not days:
        return
    payload = {
        "updated_at": now().isoformat(),
        "source": "worker:prayer_times.json",
        "note": "احتياطي لمواقيت الصلاة لو Aladhan وقع — نفس الحساب المصري (Fajr 19.5 / Isha 17.5)",
        "location": times.get("location") or {},
        "days": days,
    }
    write_json(DATA_DIR / "prayer_times_backup.json", payload, compact=True)
    report["prayer_times"] = {"days": len(days),
                              "from": days[0].get("date"),
                              "to": days[-1].get("date")}


def apply_team_blocks(index: object, cache_obj: dict, fixtures: dict, by_game: dict,
                      buckets: dict, report: dict) -> None:
    teams = (index or {}).get("teams") or {}
    if not teams:
        return
    moment = now()
    store = cache_obj.setdefault("teams", {})

    wanted: list[str] = []
    for entry in fixtures.get("matches") or []:
        item = match_fixture(entry, by_game, buckets)
        key = clean((item or {}).get("key"))
        for part in key.split("|")[2:]:
            team_id = part.split(":")[-1] if ":" in part else ""
            if team_id and team_id in teams and team_id not in wanted:
                wanted.append(team_id)

    stat = {"indexed": len(teams), "wanted": len(wanted), "fetched": 0,
            "cached": 0, "failed": 0, "budget": MAX_TEAM_BLOCKS}
    done = 0
    for team_id in wanted:
        entry = store.get(team_id)
        read = rate((entry or {}).get("fetched_at")) if isinstance(entry, dict) else None
        if read and moment - read <= BLOCK_REFRESH:
            stat["cached"] += 1
            continue
        if done >= MAX_TEAM_BLOCKS:
            continue
        payload, error, size = fetch(FILE_BASE + urllib.parse.quote(f"team_blocks/{team_id}.json"))
        done += 1
        if payload is None:
            stat["failed"] += 1
            continue
        stat["fetched"] += 1
        store[team_id] = {
            "fetched_at": moment.isoformat(),
            "name_latin": clean((teams.get(team_id) or {}).get("name_latin")),
            "block": payload,
        }
    write_json(
        DATA_DIR / "team_blocks.json",
        {
            "updated_at": moment.isoformat(),
            "source": "worker:team_blocks/",
            "count": len(store),
            "teams": store,
        },
        compact=True,
    )
    report["team_blocks"] = stat


def main() -> int:
    started = now()
    report: dict = {
        "started_at": started.isoformat(),
        "base": BASE,
        "files": {},
        "files_rejected": [],
        "files_empty": [],
    }

    fixtures_obj = load(DATA_DIR / "fixtures.json", {})
    fixtures = fixtures_obj if isinstance(fixtures_obj, dict) else {}
    if not fixtures.get("matches"):
        print("fixtures.json مش موجود أو فاضي — مش هنقدر نطابق، مفيش كتابة")
        report["error"] = "no_fixtures"
        write_json(REPORT_PATH, report)
        return 1

    blocks: dict[str, object] = {}
    for name in BLOCKS:
        payload = fetch_block(name, report)
        if payload is not None:
            blocks[name] = payload
        entry = report["files"].get(name) or {}
        if payload is None:
            report["files_rejected"].append({"file": name, "reason": entry.get("error")})
        else:
            count = None
            for key in ("matches", "fixtures", "teams", "items", "days", "scholars"):
                value = (payload or {}).get(key) if isinstance(payload, dict) else None
                if isinstance(value, (list, dict)) and value:
                    count = len(value)
                    break
            report["files"][name]["items"] = count
            if count in (0, None):
                report["files_empty"].append(name)

    for name in OPTIONAL_FILES:
        payload, error, size = fetch(FILE_BASE + urllib.parse.quote(name))
        report["files"][name] = {"ok": payload is not None, "error": error, "bytes": size}
        if payload is None:
            report["files_rejected"].append({"file": name, "reason": error})

    digest, digest_error, digest_size = fetch(BASE + "/live_digest.json")
    report["files"]["live_digest.json"] = {
        "ok": digest is not None,
        "error": digest_error,
        "bytes": digest_size,
        "items": len((digest or {}).get("matches") or []) if isinstance(digest, dict) else None,
    }
    if digest is None:
        report["files_rejected"].append({"file": "/live_digest.json", "reason": digest_error})

    by_game, buckets = build_join(
        fixtures,
        blocks.get("live_ticks.json"),
        blocks.get("match_channels.json"),
        blocks.get("expected_lineups.json"),
    )
    report["join"] = {
        "by_365_id": len(by_game),
        "channel_rows": len(blocks.get("match_channels.json") or {}),
        "fixtures": len(fixtures.get("matches") or []),
    }

    if digest is not None:
        apply_live_digest(digest, fixtures, by_game, report)

    apply_channels(
        fixtures,
        blocks.get("match_channels.json"),
        blocks.get("match_satellite.json"),
        by_game,
        buckets,
        report,
    )

    standings_obj = load(DATA_DIR / "standings.json", [])
    if isinstance(standings_obj, list):
        apply_standings(standings_obj, blocks.get("competition_standings.json"), report)
        write_json(DATA_DIR / "standings.json", standings_obj)

    names_table = publish_names(blocks.get("player_names_ar.json"), None, None, report)

    apply_scorers(
        blocks.get("competition_scorers.json"),
        blocks.get("league_scorers_ar.json"),
        names_table,
        report,
    )

    lineups_obj = load(DATA_DIR / "lineups.json", {})
    lineups = lineups_obj if isinstance(lineups_obj, dict) else {}
    details_obj = load(DATA_DIR / "game_details.json", {})
    details = details_obj if isinstance(details_obj, dict) else {}
    h2h_obj = load(DATA_DIR / "h2h.json", {})
    h2h = h2h_obj if isinstance(h2h_obj, dict) else {}

    apply_lineups(
        lineups,
        details,
        blocks.get("expected_lineups.json"),
        by_game,
        buckets,
        names_table,
        fixtures,
        report,
    )

    cache_details_obj = load(DATA_DIR / "match_details.json", {})
    cache_details = cache_details_obj if isinstance(cache_details_obj, dict) else {}
    apply_details(fixtures, details, h2h, cache_details, by_game, buckets, report)

    for row in (blocks.get("match_h2h.json") or {}).get("fixtures") or []:
        if not isinstance(row, dict) or not row.get("matches"):
            continue
        key = clean(row.get("match_key"))
        target = None
        for entry in fixtures.get("matches") or []:
            item = match_fixture(entry, by_game, buckets)
            if (item or {}).get("key") == key:
                target = str(entry.get("game_id"))
                break
        if not target or target in (h2h.get("matches") or {}):
            continue
        h2h.setdefault("matches", {})[target] = {
            "total": row.get("matches_total"),
            "split": row.get("split"),
            "matches": [
                {
                    "utc": match.get("utc"),
                    "competition_ar": clean(match.get("league_ar")) or None,
                    "home_ar": clean(match.get("home_ar")) or None,
                    "away_ar": clean(match.get("away_ar")) or None,
                    "score_home": match.get("score_home"),
                    "score_away": match.get("score_away"),
                }
                for match in row["matches"]
                if isinstance(match, dict)
            ],
            "source": "worker:match_h2h",
        }

    write_json(DATA_DIR / "lineups.json", lineups, compact=True)
    write_json(DATA_DIR / "game_details.json", details, compact=True)
    write_json(
        DATA_DIR / "h2h.json",
        {
            "updated_at": now().isoformat(),
            "source": "worker",
            "count": len(h2h.get("matches") or {}),
            "matches": h2h.get("matches") or {},
        },
        compact=True,
    )

    live_ids = {str(entry.get("game_id")) for entry in fixtures.get("matches") or []}
    cache_details["matches"] = {
        key: value for key, value in (cache_details.get("matches") or {}).items() if key in live_ids
    }
    cache_details["updated_at"] = now().isoformat()
    cache_details["source"] = "worker:match_details/"
    cache_details["count"] = len(cache_details["matches"])
    write_json(DATA_DIR / "match_details.json", cache_details, compact=True)

    apply_crests(blocks.get("team_crests.json"), blocks.get("team_name_map.json"), details, report)

    cache_blocks_obj = load(DATA_DIR / "team_blocks.json", {})
    cache_blocks = cache_blocks_obj if isinstance(cache_blocks_obj, dict) else {}
    apply_team_blocks(blocks.get("team_blocks_index.json"), cache_blocks, fixtures, by_game, buckets, report)

    apply_waaz(blocks.get("waaz.json"), report)
    apply_prayer_times(blocks.get("prayer_times.json"), report)

    factors = {
        "competition_standings.json": lambda p: len((p or {}).get("competitions") or {}),
        "competition_scorers.json": lambda p: len((p or {}).get("competitions") or {}),
        "league_scorers_ar.json": lambda p: len((p or {}).get("competitions") or []),
        "match_goals.json": lambda p: len((p or {}).get("goals") or {}),
        "match_events.json": lambda p: len((p or {}).get("matches") or []),
        "match_stats.json": lambda p: len((p or {}).get("matches") or []),
        "match_h2h.json": lambda p: len((p or {}).get("fixtures") or []),
        "player_names_ar.json": lambda p: len((p or {}).get("names") or {}),
        "team_crests.json": lambda p: len((p or {}).get("teams") or []),
        "team_name_map.json": lambda p: len((p or {}).get("resolved") or {}),
        "team_blocks_index.json": lambda p: len((p or {}).get("teams") or {}),
        "news.json": lambda p: len((p or {}).get("items") or []),
        "live_ticks.json": lambda p: len((p or {}).get("matches") or {}),
        "match_center.json": lambda p: len((p or {}).get("matches") or []),
        "expected_lineups.json": lambda p: len((p or {}).get("fixtures") or []),
        "channels_frequencies.json": lambda p: len((p or {}).get("channels") or []),
        "match_satellite.json": lambda p: len((p or {}).get("matches") or []),
        "waaz.json": lambda p: len((p or {}).get("scholars") or []),
        "prayer_times.json": lambda p: len((p or {}).get("days") or []),
        "lineups_index.json": lambda p: len((p or {}).get("matches") or {}),
    }
    for name, counter in factors.items():
        if name in blocks:
            try:
                report["files"][name]["items"] = counter(blocks[name])
            except Exception:  # noqa: BLE001
                pass

    rows = fixtures.get("matches") or []
    report["coverage_after"] = {
        "fixtures": len(rows),
        "channel": sum(1 for r in rows if clean(r.get("channel"))),
        "commentator": sum(1 for r in rows if clean(r.get("commentator"))),
        "venue_ar": sum(1 for r in rows if clean(r.get("venue_ar"))),
        "satellites": sum(1 for r in rows if r.get("satellites")),
        "lineups": sum(1 for r in rows if r.get("lineups_365") or r.get("lineups_worker")),
    }
    write_json(DATA_DIR / "fixtures.json", fixtures, compact=True)

    report["finished_at"] = now().isoformat()
    report["seconds"] = round((now() - started).total_seconds(), 1)
    write_json(REPORT_PATH, report)

    print(f"worker: {len(report['files'])} files | rejected {len(report['files_rejected'])} | "
          f"{report['seconds']}s")
    for key in ("fixtures_channels", "lineups", "match_details", "standings", "scorers",
                "crests", "names", "live", "team_blocks", "waaz", "prayer_times", "coverage_after"):
        value = report.get(key)
        if value:
            print(f"  {key}: {json.dumps(value, ensure_ascii=False)[:400]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
