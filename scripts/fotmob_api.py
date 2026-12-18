#!/usr/bin/env python3
"""FotMob Public API — المسارات المباشرة (مش صفحة HTML) للصور/الشعارات/التشكيلات/القنوات.

من دليل football_live_apis_and_egypt_sources.txt:
  https://www.fotmob.com/api/matches?date=YYYYMMDD&timezone=Africa/Cairo
  https://www.fotmob.com/api/leagues?id=51
  https://www.fotmob.com/api/matchDetails?matchId=MATCH_ID
  https://www.fotmob.com/api/teams?id=TEAM_ID
  https://images.fotmob.com/image_resources/playerimages/PLAYER_ID.png
  https://images.fotmob.com/image_resources/logo/teamlogo/TEAM_ID.png
  https://images.fotmob.com/image_resources/logo/leaguelogo/LEAGUE_ID.png

كل مسار يتجرّب بالمسار القديم (/api/...) ولو مش موجود بالمسار الحالي (/api/data/...)
وكل محاولة تتسجل بالـHTTP status في docs/data/fotmob_api_report.json. لو رجع 200
بيتم الدمج: النتيجة/الحالة/الشعارات في fixtures.json، والتشكيلات/التقييمات/القنوات
من matchDetails، وروابط images.fotmob.com المتأكدة (200 image) في fotmob_images.json.
بدون مسح أي قنوات موجودة — preserve_fields.
"""
from __future__ import annotations
import argparse, datetime as dt, json, pathlib, sys, urllib.error, urllib.parse, urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from preserve_fields import merge_by_game_id  # noqa: E402
from team_match import find_match, same_team  # noqa: E402
from team_names import team_name_ar  # noqa: E402
try:
    from zoneinfo import ZoneInfo
except ImportError:  # pragma: no cover
    ZoneInfo = None

DATA_DIR = pathlib.Path("docs/data")
FIXTURES = DATA_DIR / "fixtures.json"
CLUBS = DATA_DIR / "clubs.json"
IMAGES = DATA_DIR / "fotmob_images.json"
REPORT = DATA_DIR / "fotmob_api_report.json"
ETAGS = DATA_DIR / ".fotmob_etags.json"
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
BASE = "https://www.fotmob.com"
IMG = "https://images.fotmob.com/image_resources"
EGYPT_LEAGUE_ID = 51
AL_AHLY_TEAM_ID = 10260
IMAGE_PROBES = [
    ("leaguelogo", EGYPT_LEAGUE_ID, f"{IMG}/logo/leaguelogo/{EGYPT_LEAGUE_ID}.png"),
    ("teamlogo", AL_AHLY_TEAM_ID, f"{IMG}/logo/teamlogo/{AL_AHLY_TEAM_ID}.png"),
]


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


def http_get(url: str, timeout: int = 18, headers: dict | None = None) -> dict:
    h = {"User-Agent": UA, "Accept": "application/json, text/plain, */*", "Accept-Language": "en-US,en;q=0.9", "Referer": "https://www.fotmob.com/"}
    if headers:
        h.update(headers)
    req = urllib.request.Request(url, headers=h)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as res:
            return {"status": res.status, "body": res.read(), "headers": dict(res.headers), "url": url}
    except urllib.error.HTTPError as err:
        try:
            body = err.read() or b""
        except Exception:  # noqa: BLE001
            body = b""
        return {"status": err.code, "body": body, "headers": dict(err.headers or {}), "url": url}
    except Exception as err:  # noqa: BLE001
        return {"status": 0, "body": b"", "headers": {}, "url": url, "error": str(err)}


def get_json(url: str, log: list[dict], label: str, etags: dict) -> object:
    headers = {"If-None-Match": etags[url]} if etags.get(url) else {}
    res = http_get(url, headers=headers)
    hs = {str(k).lower(): v for k, v in (res.get("headers") or {}).items()}
    if hs.get("etag"):
        etags[url] = hs["etag"]
    raw = res.get("body") or b""
    payload = None
    if res["status"] == 200 and raw:
        try:
            payload = json.loads(raw.decode("utf-8", "replace"))
        except Exception:  # noqa: BLE001
            payload = None
    log.append({"endpoint": label, "url": url, "status": res["status"], "json": payload is not None, "bytes": len(raw), "etag": bool(hs.get("etag")), "body_head": " ".join(raw[:200].decode("utf-8", "replace").split()), **({"error": res["error"]} if res.get("error") else {})})
    return payload if res["status"] == 200 else None


def try_paths(path: str, params: dict, log: list[dict], label: str, etags: dict) -> object:
    q = urllib.parse.urlencode(params)
    for i, p in enumerate((path, path.replace("/api/", "/api/data/", 1))):
        if i == 1 and not path.startswith("/api/"):
            break
        payload = get_json(f"{BASE}{p}?{q}", log, f"{label}:{'legacy' if i == 0 else 'data'}", etags)
        if payload is not None:
            return payload
    return None


def status_from(st: dict) -> str:
    reason = st.get("reason") if isinstance(st.get("reason"), dict) else {}
    short = (clean(reason.get("short")) or "").upper()
    if st.get("cancelled"):
        return "delayed"
    if short in ("FT", "AET", "PEN", "AP", "FT-PENS"):
        return "finished"
    if st.get("started") is True:
        return "halftime" if short in ("HT",) else "live"
    if short in ("POSTP", "CANC", "ABD", "SUSP", "DELAYED"):
        return "delayed"
    return "scheduled"


def parse_matches(payload: object, tz) -> list[dict]:
    data = payload if isinstance(payload, dict) else {}
    leagues = data.get("leagues") if isinstance(data.get("leagues"), list) else ([{"name": None, "matches": data["matches"]}] if isinstance(data.get("matches"), list) else [])
    events = []
    for lg in leagues:
        if not isinstance(lg, dict):
            continue
        for m in lg.get("matches") or []:
            if not isinstance(m, dict):
                continue
            home = m.get("home") if isinstance(m.get("home"), dict) else {}
            away = m.get("away") if isinstance(m.get("away"), dict) else {}
            hn, an = clean(home.get("name")), clean(away.get("name"))
            if not hn or not an:
                continue
            st = m.get("status") if isinstance(m.get("status"), dict) else {}
            ko = parse_iso(st.get("utcTime"))
            if ko is None and isinstance(m.get("time"), (int, float)):
                ko = dt.datetime.fromtimestamp(m["time"] / 1000, tz=dt.timezone.utc)
            hs, as_ = home.get("score"), away.get("score")
            events.append({"fotmob_id": str(m.get("id")) if m.get("id") is not None else None, "league": clean(lg.get("name")), "home": hn, "away": an, "home_id": str(home.get("id")) if home.get("id") is not None else None, "away_id": str(away.get("id")) if away.get("id") is not None else None, "home_score": int(hs) if isinstance(hs, (int, float)) else None, "away_score": int(as_) if isinstance(as_, (int, float)) else None, "kickoff": ko.isoformat() if ko else None, "status": status_from(st)})
    return events


def find_fixture(ev: dict, entries: list[dict], tz) -> dict | None:
    for e in entries:
        if isinstance(e, dict) and ev.get("fotmob_id") and str(e.get("fotmob_id") or "") == ev["fotmob_id"]:
            return e
    ko = parse_iso(ev.get("kickoff"))
    if ko is None:
        return None
    day = (in_cairo(ko, tz) or ko).date()
    cands = [e for e in entries if isinstance(e, dict) and parse_iso(e.get("kickoff")) is not None and (in_cairo(parse_iso(e.get("kickoff")), tz)).date() == day]
    hit, _ = find_match(ev, cands, "home", "away", "home", "away")
    return hit


def parse_details(payload: object) -> dict:
    data = payload if isinstance(payload, dict) else {}
    content = data.get("content") if isinstance(data.get("content"), dict) else {}
    lineup = content.get("lineup") if isinstance(content.get("lineup"), dict) else {}
    out = {"lineups": None, "ratings": {}, "channels": []}

    def side(block: object):
        b = block if isinstance(block, dict) else {}
        starters, subs = [], []
        for it in b.get("starters") or []:
            if isinstance(it, dict):
                nm = clean(it.get("name")) or clean((it.get("player") or {}).get("name") if isinstance(it.get("player"), dict) else None)
                if nm:
                    starters.append({"player_id": str(it.get("id")) if it.get("id") is not None else None, "name": nm, "name_ar": None, "image": f"{IMG}/playerimages/{it.get('id')}.png" if it.get("id") is not None else None, "number": it.get("shirtNumber"), "position": it.get("positionId"), "grid": it.get("position")})
        for it in b.get("subs") or []:
            if isinstance(it, dict) and clean(it.get("name")):
                subs.append({"name": clean(it.get("name")), "number": it.get("shirtNumber"), "position": it.get("positionId")})
        return starters, subs, clean(b.get("formation"))

    hs, hsub, hf = side(lineup.get("homeTeam"))
    as_, asub, af = side(lineup.get("awayTeam"))
    if hs or as_:
        out["lineups"] = {"home": hs, "away": as_, "formation_home": hf, "formation_away": af, "subs_home": hsub, "subs_away": asub}
    for key in ("homeTeam", "awayTeam"):
        b = lineup.get(key)
        if isinstance(b, dict):
            for p in b.get("players") or []:
                if isinstance(p, dict) and p.get("id") is not None and p.get("rating") is not None:
                    out["ratings"][str(p["id"])] = p["rating"]
    for tv in data.get("tvListings") or content.get("tvListings") or []:
        if isinstance(tv, dict):
            ch = tv.get("channel") if isinstance(tv.get("channel"), dict) else {}
            nm = clean(ch.get("name")) or clean(tv.get("channelName"))
            if nm:
                out["channels"].append({"name": nm, "name_ar": None, "name_en": nm, "channel_id": None, "platform": None, "commentator": None, "kind": "tv", "satellites": [], "sources": ["fotmob.com"]})
    return out


def merge_matches(events: list[dict], details: dict[str, dict], doc: object, tz, now: dt.datetime) -> dict:
    counts = {"updated": 0, "lineups": 0, "channels": 0, "ratings": 0}
    if not isinstance(doc, dict) or not isinstance(doc.get("matches"), list):
        return counts
    entries = [e for e in doc["matches"] if isinstance(e, dict)]
    changed = False
    for ev in events:
        m = find_fixture(ev, entries, tz)
        if m is None:
            continue
        touched = False
        if ev.get("fotmob_id") and not m.get("fotmob_id"):
            m["fotmob_id"] = ev["fotmob_id"]
            touched = True
        if ev.get("status") in ("live", "halftime", "finished"):
            for k, v in (("status", ev.get("status")), ("home_score", ev.get("home_score")), ("away_score", ev.get("away_score"))):
                if v is not None and m.get(k) != v:
                    m[k] = v
                    touched = True
        if ev.get("home_id") and not m.get("home_logo"):
            m["home_logo"] = f"{IMG}/logo/teamlogo/{ev['home_id']}.png"
            touched = True
        if ev.get("away_id") and not m.get("away_logo"):
            m["away_logo"] = f"{IMG}/logo/teamlogo/{ev['away_id']}.png"
            touched = True
        for side_key in ("home", "away"):
            if not m.get(f"{side_key}_ar") and team_name_ar(ev.get(side_key)):
                m[f"{side_key}_ar"] = team_name_ar(ev.get(side_key))
                touched = True
        d = details.get(str(ev.get("fotmob_id"))) if ev.get("fotmob_id") else None
        if d:
            if d.get("lineups") and not m.get("lineups_available"):
                m.update({"lineups_available": True, "lineups": d["lineups"], "lineup_source": "fotmob.com"})
                counts["lineups"] += 1
                touched = True
            if d.get("channels") and not m.get("channel") and not m.get("channels"):
                m["channels"] = d["channels"]
                m["channel"] = d["channels"][0]["name"]
                m["channel_ar"] = d["channels"][0]["name"]
                counts["channels"] += 1
                touched = True
            if d.get("ratings"):
                m["fotmob_ratings"] = d["ratings"]
                counts["ratings"] += len(d["ratings"])
                touched = True
        if touched:
            counts["updated"] += 1
            changed = True
    if changed:
        doc["matches"] = entries
        doc["updated_at"] = now.isoformat()
        merge_by_game_id(entries, FIXTURES)
        write_json(FIXTURES, doc)
    return counts


def verify_images(log: list[dict]) -> list[dict]:
    verified = []
    for kind, ref_id, url in IMAGE_PROBES:
        res = http_get(url, timeout=12, headers={"Accept": "image/png,image/*;q=0.8"})
        hs = {str(k).lower(): v for k, v in (res.get("headers") or {}).items()}
        ctype = hs.get("content-type", "")
        body = res.get("body") or b""
        ok = res["status"] == 200 and "image" in ctype and len(body) > 200
        log.append({"endpoint": f"image:{kind}:{ref_id}", "url": url, "status": res["status"], "json": False, "bytes": len(body), "content_type": ctype, "body_head": f"{ctype} ({len(body)} bytes)", **({"error": res["error"]} if res.get("error") else {})})
        if ok:
            verified.append({"kind": kind, "id": ref_id, "url": url, "content_type": ctype, "bytes": len(body)})
    return verified


def merge_images(verified: list[dict], fx_doc: object, clubs: object, now: dt.datetime) -> int:
    merged = 0
    for it in verified:
        if it["kind"] != "teamlogo" or str(it["id"]) != str(AL_AHLY_TEAM_ID):
            continue
        if isinstance(clubs, list):
            for c in clubs:
                if isinstance(c, dict) and same_team(c.get("name"), "Al Ahly SC") and not c.get("logo_url"):
                    c["logo_url"] = it["url"]
                    merged += 1
        if isinstance(fx_doc, dict) and isinstance(fx_doc.get("matches"), list):
            changed = False
            for e in fx_doc["matches"]:
                if not isinstance(e, dict):
                    continue
                for sk in ("home", "away"):
                    if same_team(e.get(sk), "Al Ahly SC") and not e.get(f"{sk}_logo"):
                        e[f"{sk}_logo"] = it["url"]
                        merged += 1
                        changed = True
            if changed:
                fx_doc["updated_at"] = now.isoformat()
                write_json(FIXTURES, fx_doc)
    return merged


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--full", action="store_true")
    ap.parse_args()
    now = now_cairo()
    tz, today = now.tzinfo, now.date()
    log: list[dict] = []
    etags = load_json(ETAGS, {})
    if not isinstance(etags, dict):
        etags = {}
    dates = [(today + dt.timedelta(days=o)).strftime("%Y%m%d") for o in range(-1, 4)]
    events, days_ok = [], 0
    for day in dates:
        p = try_paths("/api/matches", {"date": day, "timezone": "Africa/Cairo"}, log, f"matches:{day}", etags)
        if p is not None:
            days_ok += 1
            events.extend(parse_matches(p, tz))
    league_ok = try_paths("/api/leagues", {"id": EGYPT_LEAGUE_ID}, log, "league:51", etags) is not None
    team_ok = try_paths("/api/teams", {"id": AL_AHLY_TEAM_ID}, log, "team:10260", etags) is not None

    fx_doc = load_json(FIXTURES, None)
    details, details_ok = {}, 0
    if events and isinstance(fx_doc, dict) and isinstance(fx_doc.get("matches"), list):
        entries = [e for e in fx_doc["matches"] if isinstance(e, dict)]
        seen = set()
        for ev in events:
            key = str(ev.get("fotmob_id") or "")
            if not key or key in seen:
                continue
            seen.add(key)
            if len(details) >= 12:
                break
            if find_fixture(ev, entries, tz) is None:
                continue
            p = try_paths("/api/matchDetails", {"matchId": key}, log, f"matchDetails:{key}", etags)
            if p is not None:
                details_ok += 1
                details[key] = parse_details(p)
    merged = merge_matches(events, details, fx_doc, tz, now) if events else {"updated": 0, "lineups": 0, "channels": 0, "ratings": 0}

    verified = verify_images(log)
    images_merged = 0
    if verified:
        write_json(IMAGES, {"updated_at": now.isoformat(), "source": "images.fotmob.com", "verified": verified})
        clubs = load_json(CLUBS, None)
        images_merged = merge_images(verified, fx_doc, clubs, now)
        if images_merged and isinstance(clubs, list):
            write_json(CLUBS, clubs)
    if etags:
        write_json(ETAGS, etags)

    fams: dict[str, dict] = {}
    for r in log:
        fam = str(r["endpoint"]).split(":")[0]
        b = fams.setdefault(fam, {"calls": 0, "statuses": {}, "refused_sample": []})
        b["calls"] += 1
        b["statuses"][str(r["status"])] = b["statuses"].get(str(r["status"]), 0) + 1
        if r["status"] != 200 and len(b["refused_sample"]) < 5:
            b["refused_sample"].append({"endpoint": r["endpoint"], "status": r["status"], "body_head": r.get("body_head", "")[:140]})
    report = {
        "updated_at": now.isoformat(), "source": "fotmob", "dates": dates,
        "http_statuses": sorted({r["status"] for r in log}), "matches_days_ok": days_ok,
        "league_51": league_ok, "team_10260": team_ok, "events_seen": len(events),
        "details_ok": details_ok, "merged": merged, "images_verified": len(verified),
        "images_merged": images_merged, "endpoint_families": fams, "endpoints": log,
    }
    write_json(REPORT, report)
    print(f"FotMob API: أيام {days_ok}/{len(dates)} • أحداث {len(events)} • تفاصيل {details_ok} • دمج {merged} • صور متأكدة {len(verified)} • HTTP {report['http_statuses']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
