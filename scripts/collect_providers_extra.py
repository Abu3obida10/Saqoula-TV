#!/usr/bin/env python3
"""
مزودين إضافيين لتطبيق Espi TV:
  1) Google News RSS + Bing News RSS (عربي/إنجليزي) → docs/data/news.json
  2) TheSportsDB (مفتاح تجريبي 123) → شعارات الفرق وصور اللاعبين الناقصة
  3) Wikipedia (AR/EN) → docs/data/competitions_info.json
  4) YouTube (بحث HTML عادي) → summary_url / summary_video_id للمباريات الكبيرة

بتشتغل من غير مكتبات خارجية: urllib + xml.etree + json + re بس.
بتكتب كل الأرقام في docs/data/providers_report.json
"""

from __future__ import annotations

import collections
import datetime as dt
import difflib
import json
import pathlib
import random
import re
import sys
import time
import urllib.parse
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from collect_news import (  # noqa: E402
    ATOM, RSS1, DC, clean_text, classify, fetch, item_image,
    item_link, parse_date, parse_feed, title_hash, tidy_title, TeamIndex, child_text,
)
from sport_filter import fingerprint as news_fingerprint, is_sports, primary_team  # noqa: E402
from translate import Engine, is_arabic  # noqa: E402

DATA = pathlib.Path("docs/data")
NEWS = DATA / "news.json"
TEAMS = DATA / "teams_rich.json"
TEAMS_REPORT = DATA / "teams_rich_report.json"
PLAYERS = DATA / "players_rich.json"
SQUADS = DATA / "squads.json"
NAMES_AR = DATA / "player_names_ar.json"
RESULTS = DATA / "results_recent.json"
FIXTURES = DATA / "fixtures.json"
COMP_INFO = DATA / "competitions_info.json"
REPORT = DATA / "providers_report.json"

TZ = dt.timezone(dt.timedelta(hours=2))
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

AR_QUERIES = [
    "ريال مدريد", "الأهلي", "مانشستر يونايتد", "دوري أبطال إفريقيا",
    "الدوري الإنجليزي", "الدوري المصري", "كرة القدم",
]
EN_QUERIES = [
    "Real Madrid", "Al Ahly", "Manchester United", "Champions League",
    "Premier League", "Egyptian Premier League", "football",
]

TSDB = "https://www.thesportsdb.com/api/v1/json/123"
BIG_TEAMS = {
    "real madrid", "barcelona", "atletico madrid", "manchester united", "manchester city",
    "liverpool", "arsenal", "chelsea", "tottenham", "bayern munich", "borussia dortmund",
    "psg", "paris saint-germain", "inter", "ac milan", "juventus", "napoli",
    "al ahly", "zamalek", "pyramids", "al hilal", "al nassr", "al ittihad", "al ahli",
}
BIG_COMPS = (
    "دوري أبطال", "الدوري الإنجليزي", "الدوري الإسباني", "الدوري الإيطالي",
    "الدوري الألماني", "الدوري الفرنسي", "الدوري المصري", "الدوري السعودي",
    "كأس الملك", "كأس ملك", "كأس الرابطة", "كأس إيطاليا", "كأس العالم",
)


def read_json(path: pathlib.Path, default=None):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return default


def write_json(path: pathlib.Path, payload) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


def http_json(url: str, timeout: int = 25):
    raw = fetch(url, timeout=timeout)
    return json.loads(raw)


# ------------------------------------------------------------------ 1) الأخبار

def gnews_url(query: str, lang: str) -> str:
    country = "EG" if lang == "ar" else "US"
    return ("https://news.google.com/rss/search?q=" + urllib.parse.quote_plus(query)
            + f"&hl={lang}&gl={country}&ceid={country}:{lang}")


def bing_url(query: str, lang: str) -> str:
    mkt = "ar-EG" if lang == "ar" else "en-US"
    return "https://www.bing.com/news/search?q=" + urllib.parse.quote_plus(query) + f"&format=RSS&mkt={mkt}"


def rss_nodes(root):
    return (root.findall("./channel/item")
            or root.findall(f".//{ATOM}entry")
            or root.findall(f".//{RSS1}item") or [])


def feed_items(url: str, label: str, now: dt.datetime, cutoff: dt.datetime, lang: str = "ar"):
    root = parse_feed(fetch(url))
    out = []
    for node in rss_nodes(root):
        title = tidy_title(clean_text(child_text(node, "title", f"{ATOM}title", f"{RSS1}title")))
        link = clean_text(item_link(node))
        if not title or len(title) < 10 or not link:
            continue
        published = parse_date(child_text(node, "pubDate", f"{ATOM}published", f"{ATOM}updated", f"{DC}date"))
        if published is None or published < cutoff or published > now + dt.timedelta(hours=2):
            continue
        body = child_text(node, f"{ATOM}summary", "description", f"{ATOM}content") or ""
        summary = clean_text(body)
        publisher = clean_text(child_text(node, "source", f"{DC}creator")) or label
        out.append({
            "title": title[:220], "summary": summary[:400], "link": link,
            "published": published, "image": item_image(node),
            "publisher": publisher, "source": label, "lang": lang,
        })
    return out, None


def collect_news(now: dt.datetime, report: dict) -> None:
    payload = read_json(NEWS, {}) or {}
    items = payload.get("items") if isinstance(payload.get("items"), list) else []
    cutoff = now - dt.timedelta(hours=48)
    existing_links = {(it.get("link") or it.get("url") or "").strip() for it in items}
    existing_fps = {it.get("fingerprint") for it in items if it.get("fingerprint")}
    existing_hashes = {it.get("hash") for it in items if it.get("hash")}
    existing_titles = {title_hash(it.get("title") or "") for it in items if it.get("title")}
    teams = TeamIndex()

    fetched: list[dict] = []
    nstats = {"google": {"queries": 0, "raw_in_48h": 0, "status": {}},
              "bing": {"queries": 0, "raw_in_48h": 0, "status": {}}}

    for label, urls_fn in (("Google News", gnews_url), ("Bing News", bing_url)):
        key = "google" if label == "Google News" else "bing"
        for lang, queries in (("ar", AR_QUERIES), ("en", EN_QUERIES)):
            for query in queries:
                url = urls_fn(query, lang)
                nstats[key]["queries"] += 1
                try:
                    got, _ = feed_items(url, label, now, cutoff, lang)
                    nstats[key]["raw_in_48h"] += len(got)
                    nstats[key]["status"][f"{lang}:{query}"] = len(got)
                    fetched.extend(got)
                except Exception as error:  # noqa: BLE001
                    nstats[key]["status"][f"{lang}:{query}"] = f"failed: {type(error).__name__}"
                time.sleep(random.uniform(0.5, 1.2))

    fetched.sort(key=lambda row: row["published"], reverse=True)
    added: list[dict] = []
    skipped_non_sport = skipped_dup = 0
    quotas = {("Google News", "ar"): 70, ("Google News", "en"): 55,
              ("Bing News", "ar"): 30, ("Bing News", "en"): 25}
    used = {key: 0 for key in quotas}
    for row in fetched:
        if not is_sports(row["title"], row["summary"], "", row["source"]):
            skipped_non_sport += 1
            continue
        quota_key = (row["source"], row.get("lang") or "ar")
        if used.get(quota_key, 0) >= quotas.get(quota_key, 30):
            continue
        link = row["link"]
        day = row["published"].astimezone(TZ).date().isoformat()
        fp = news_fingerprint(row["title"], primary_team(f"{row['title']} {row['summary']}"), day)
        h = title_hash(row["title"])
        if link in existing_links or fp in existing_fps or h in existing_titles or h in existing_hashes:
            skipped_dup += 1
            continue
        teams_found = teams.find(f"{row['title']} {row['summary']}")
        summary_text = row["summary"] or row["title"]
        lang = "ar" if is_arabic(row["title"] + " " + summary_text) else (row.get("lang") or "en")
        entry = {
            "title": row["title"],
            "summary": summary_text,
            "full_text": row["summary"] or "",
            "full_text_chars": len(row["summary"] or ""),
            "image": row.get("image") or "",
            "source": row["source"],
            "source_kind": "rss",
            "publisher": row.get("publisher") or row["source"],
            "link": link,
            "url": link,
            "published_at": row["published"].astimezone(TZ).isoformat(timespec="seconds"),
            "category": classify(row["title"], row["summary"]),
            "cat": "news",
            "teams": teams_found,
            "hash": h,
            "fingerprint": fp,
            "lang": lang,
            "title_ar": row["title"],
            "summary_ar": summary_text,
            "body_ar": summary_text,
        }
        added.append(entry)
        used[quota_key] = used.get(quota_key, 0) + 1
        existing_links.add(link)
        existing_fps.add(fp)
        existing_hashes.add(h)
        if len(added) >= 180:
            break

    items = added + items
    items.sort(key=lambda it: it.get("published_at") or "", reverse=True)

    # تعبئة/ترجمة title_ar و summary_ar لكل اللي ناقص (عربي: نسخ فوري، أجنبي: محرك translate)
    tr_stats = {"arabic_copied": 0, "translated": 0, "failed": 0}
    engine = None
    for it in items:
        title = it.get("title") or ""
        summary = it.get("summary") or title
        if not title:
            continue
        if is_arabic(title) or is_arabic(summary):
            if not it.get("title_ar"):
                it["title_ar"] = title
            if not it.get("summary_ar"):
                it["summary_ar"] = summary[:400]
            if not it.get("body_ar"):
                it["body_ar"] = it.get("summary_ar") or title
            it.setdefault("lang", "ar")
            it.setdefault("title", title)
            tr_stats["arabic_copied"] += 1
        elif not it.get("title_ar") or not it.get("summary_ar"):
            if engine is None:
                engine = Engine(cache_path=DATA / ".translate_cache.json", delay=0.1,
                                max_retries=1, timeout=6, max_requests=80)
            if not it.get("title_ar"):
                res = engine.translate(title)
                if res and res.get("ar"):
                    it["title_ar"] = res["ar"][:300]
                    tr_stats["translated"] += 1
                else:
                    it["title_ar"] = title
                    tr_stats["failed"] += 1
            if not it.get("summary_ar"):
                res = engine.translate(summary[:400]) if summary else None
                if res and res.get("ar"):
                    it["summary_ar"] = res["ar"][:400]
                else:
                    it["summary_ar"] = it.get("title_ar") or summary[:400]
            if not it.get("body_ar"):
                it["body_ar"] = it.get("summary_ar") or it.get("title_ar") or title
            it.setdefault("lang", "en")
    if engine is not None:
        engine.save_cache()
    report["translation"] = tr_stats
    cats: dict[str, int] = {}
    per_source: dict[str, int] = {}
    for it in items:
        cats[it.get("category") or "?"] = cats.get(it.get("category") or "?", 0) + 1
        per_source[it.get("source") or "?"] = per_source.get(it.get("source") or "?", 0) + 1
    payload.update({
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "count": len(items),
        "with_full_text": sum(1 for it in items if it.get("full_text")),
        "categories": cats,
        "items": items,
    })
    src_status = payload.get("sources") if isinstance(payload.get("sources"), list) else []
    src_status = [s for s in src_status if s.get("source") not in ("Google News", "Bing News")]
    for label, key in (("Google News", "google"), ("Bing News", "bing")):
        src_status.append({
            "source": label, "status": "ok",
            "items": sum(1 for it in added if it.get("source") == label),
            "url": "news.google.com/rss" if key == "google" else "bing.com/news/search?format=RSS",
            "error": None, "queries": nstats[key]["queries"],
            "raw_in_48h": nstats[key]["raw_in_48h"],
        })
    payload["sources"] = src_status
    write_json(NEWS, payload)
    report["news"] = {
        "google": {k: v for k, v in nstats["google"].items() if k != "status"},
        "bing": {k: v for k, v in nstats["bing"].items() if k != "status"},
        "added_google": sum(1 for it in added if it.get("source") == "Google News"),
        "added_bing": sum(1 for it in added if it.get("source") == "Bing News"),
        "added_total": len(added),
        "skipped_non_sport": skipped_non_sport,
        "skipped_duplicate": skipped_dup,
        "per_source_now": per_source,
    }


# ------------------------------------------------------------------ 2) TheSportsDB

def norm_name(value: str) -> str:
    value = (value or "").lower()
    value = re.sub(r"[^a-z0-9\u0600-\u06ff ]+", " ", value)
    drop = {"fc", "sc", "cf", "ac", "cd", "sv", "afc", "club", "the", "team", "sport", "sports", "07", "04", "1999", "1993"}
    words = [w for w in value.split() if w not in drop]
    return " ".join(words).strip()


def tsdb_search_team(name: str):
    try:
        data = http_json(f"{TSDB}/searchteams.php?t={urllib.parse.quote(name)}")
    except Exception:  # noqa: BLE001
        return None
    teams = (data or {}).get("teams") or []
    if not teams:
        return None
    target = norm_name(name)
    best, best_score = None, 0.0
    for cand in teams:
        if not isinstance(cand, dict):
            continue
        names = [cand.get("strTeam"), cand.get("strTeamAlternate"), cand.get("strTeamShort")]
        for alt in (cand.get("strAlternate") or "").split(","):
            names.append(alt)
        for cand_name in names:
            if not cand_name:
                continue
            score = difflib.SequenceMatcher(None, target, norm_name(cand_name)).ratio()
            if norm_name(cand_name) == target:
                score = 1.0
            if score > best_score:
                best_score, best = score, cand
    if best and best_score >= 0.62:
        return best
    return None


ARAB_WORDS = (
    "مصر", "السعود", "الإمارات", "الامارات", "قطر", "الكويت", "البحرين", "عمان", "عُمان",
    "الأردن", "الاردن", "العراق", "المغرب", "الجزائر", "تونس", "ليبيا", "السودان",
    "سوريا", "لبنان", "فلسطين", "اليمن", "موريتانيا", "إفريقيا", "افريقيا", "آسيا", "اسيا",
)


def collect_thesportsdb(report: dict) -> None:
    teams = read_json(TEAMS, {}) or {}
    players_payload = read_json(PLAYERS, {}) or {}
    players = players_payload.get("players") or {}
    squads = read_json(SQUADS, {}) or {}
    names_ar = (read_json(NAMES_AR, {}) or {}).get("names") or {}
    ar_to_en = {}
    for en, ar in names_ar.items():
        if ar and en:
            ar_to_en.setdefault(ar, en)

    stats = {
        "requests": 0, "teams_missing_before": 0, "team_crests_added": 0,
        "players_missing_before": 0, "player_images_added": 0,
        "teams_checked": 0, "players_checked": 0, "errors": [], "blocked": False,
    }
    stats["teams_missing_before"] = sum(1 for t in teams.values() if not t.get("crest"))
    stats["players_missing_before"] = sum(1 for p in players.values() if not p.get("image"))

    team_cache: dict = {}
    missing_teams = [t for t in teams.values() if not t.get("crest") and t.get("name")]
    for team in missing_teams[:70]:
        if stats["blocked"]:
            break
        stats["teams_checked"] += 1
        stats["requests"] += 1
        cand = tsdb_search_team(team["name"])
        time.sleep(random.uniform(0.8, 1.5))
        if not cand:
            continue
        team_cache[str(team.get("team_id"))] = cand
        badge = cand.get("strBadge") or cand.get("strTeamBadge") or cand.get("strLogo") or cand.get("strTeamLogo")
        if not badge:
            continue
        team["crest"] = badge
        team["crest_source"] = "thesportsdb.com"
        stats["team_crests_added"] += 1

    if stats["team_crests_added"]:
        write_json(TEAMS, teams)
        trpt = read_json(TEAMS_REPORT, {}) or {}
        trpt.setdefault("totals", {})["teams_with_crest"] = sum(1 for t in teams.values() if t.get("crest"))
        trpt["crests_from_thesportsdb"] = stats["team_crests_added"]
        write_json(TEAMS_REPORT, trpt)

    team_comp = {str(tid): (t.get("competition_ar") or t.get("competition") or "") for tid, t in teams.items()}
    team_name = {str(tid): (t.get("name") or "") for tid, t in teams.items()}

    def is_arab(pid_team_id) -> bool:
        comp = team_comp.get(str(pid_team_id), "")
        return any(w in comp for w in ARAB_WORDS)

    def set_image(player: dict, image: str) -> None:
        player["image"] = image
        player["image_source"] = "thesportsdb"
        stats["player_images_added"] += 1
        squad_list = squads.get(str(player.get("team_id")))
        if isinstance(squad_list, list):
            for sp in squad_list:
                if sp.get("player_id") == player.get("player_id"):
                    sp["image"] = image
                    sp["image_source"] = "thesportsdb"

    pos_group = {"GK": "goal", "DF": "def", "DEF": "def", "MF": "mid", "MID": "mid", "FW": "for", "ST": "for"}

    def tsdb_pos_group(value: str) -> str:
        v = (value or "").lower()
        if "goal" in v or v == "gk":
            return "goal"
        if "def" in v or v in ("df", "cb", "lb", "rb"):
            return "def"
        if "mid" in v or v in ("mf", "cm", "dm", "am"):
            return "mid"
        if "for" in v or "striker" in v or v in ("fw", "st", "cf", "lw", "rw"):
            return "for"
        return ""

    missing_players = [p for p in players.values() if not p.get("image")]
    groups: dict = collections.defaultdict(list)
    for p in missing_players:
        groups[p.get("team_id")].append(p)
    ordered = sorted(groups.items(), key=lambda kv: (0 if is_arab(kv[0]) else 1, -len(kv[1])))
    for tid, plist in ordered[:40]:
        if stats["blocked"]:
            break
        tname = team_name.get(str(tid))
        if not tname:
            continue
        cand = team_cache.get(str(tid))
        if cand is None:
            stats["requests"] += 1
            cand = tsdb_search_team(tname)
            time.sleep(random.uniform(0.8, 1.5))
            if cand:
                team_cache[str(tid)] = cand
        if not cand or not cand.get("idTeam"):
            continue
        stats["requests"] += 1
        try:
            roster_data = http_json(f"{TSDB}/lookup_all_players.php?id={cand['idTeam']}")
        except Exception:  # noqa: BLE001
            roster_data = None
        time.sleep(random.uniform(0.8, 1.5))
        roster = (roster_data or {}).get("player") or []
        if not isinstance(roster, list) or not roster:
            continue
        for player in plist:
            name_en = ar_to_en.get(player.get("name_ar") or "")
            pnum = str(player.get("number")) if player.get("number") is not None else ""
            pgrp = pos_group.get((player.get("position") or "").upper(), "")
            match = None
            if name_en:
                best, score = None, 0.0
                for cand_p in roster:
                    if not isinstance(cand_p, dict):
                        continue
                    sc = difflib.SequenceMatcher(None, norm_name(name_en), norm_name(cand_p.get("strPlayer") or "")).ratio()
                    if sc > score:
                        best, score = cand_p, sc
                if best and score >= 0.78:
                    match = best
            if match is None and pnum:
                same = [cp for cp in roster if isinstance(cp, dict) and str(cp.get("strNumber") or "") == pnum
                        and (not pgrp or tsdb_pos_group(cp.get("strPosition") or "") == pgrp)]
                if len(same) == 1:
                    match = same[0]
            if match is None:
                continue
            image = match.get("strCutout") or match.get("strThumb") or match.get("strRender")
            if image:
                stats["players_checked"] += 1
                set_image(player, image)

    if stats["player_images_added"]:
        players_payload["players"] = players
        players_payload["count"] = len(players)
        players_payload["updated_at"] = dt.datetime.now(TZ).isoformat(timespec="seconds")
        players_payload["image_source"] = "thesportsdb"
        write_json(PLAYERS, players_payload)
        if squads:
            write_json(SQUADS, squads)
    report["thesportsdb"] = stats


# ------------------------------------------------------------------ 3) Wikipedia

def wiki_summary(lang: str, query: str):
    url = (
        f"https://{lang}.wikipedia.org/w/api.php?action=query&generator=search"
        f"&gsrsearch={urllib.parse.quote(query)}&gsrlimit=1&prop=extracts|info"
        "&inprop=url&exintro=1&explaintext=1&exlimit=1&redirects=1&format=json"
    )
    data = http_json(url)
    pages = (data or {}).get("query", {}).get("pages", {})
    if not pages:
        return None
    page = list(pages.values())[0]
    text = (page.get("extract") or "").strip()
    if not text:
        return None
    return {"title": page.get("title"), "extract": text, "url": page.get("fullurl"), "lang": lang}


def guess_season(text: str, now: dt.datetime) -> str:
    years = re.findall(r"(20\d{2})", text or "")
    recent = sorted({int(y) for y in years if 2020 <= int(y) <= 2030})
    if recent:
        match = re.search(r"(20\d{2})\s*[–\-/]\s*((?:20)?\d{2})", text or "")
        if match:
            start, end = match.group(1), match.group(2)
            if len(end) == 2:
                end = start[:2] + end
            return f"{start}-{end}"
        return str(recent[-1])
    year = now.year
    if now.month >= 7:
        return f"{year}-{str(year + 1)[-2:]}"
    return f"{year - 1}-{str(year)[-2:]}"


def collect_wikipedia(now: dt.datetime, report: dict) -> None:
    comps: dict[str, dict] = {}
    fixtures = read_json(FIXTURES, {}) or {}
    results = read_json(RESULTS, {}) or {}
    teams = read_json(TEAMS, {}) or {}

    def add(ar, en, country=""):
        ar = (ar or "").strip()
        en = (en or "").strip()
        key = ar or en
        if not key:
            return
        row = comps.setdefault(key, {"name": en or ar, "name_ar": ar or en, "country_ar": country})
        if en and (not row.get("name") or row["name"] == row["name_ar"]):
            row["name"] = en
        if country and not row.get("country_ar"):
            row["country_ar"] = country

    for match in fixtures.get("matches", []) + fixtures.get("results", []) + results.get("matches", []):
        add(match.get("competition_ar"), match.get("competition"), match.get("country_ar") or "")
    for team in teams.values():
        add(team.get("competition_ar"), team.get("competition"), "")

    stats = {"competitions": 0, "with_description": 0, "with_season": 0, "requests": 0, "items": {}}
    out: list[dict] = []
    for key, row in sorted(comps.items()):
        stats["competitions"] += 1
        found = None
        for lang, query in (("ar", row.get("name_ar")), ("en", row.get("name"))):
            if not query:
                continue
            stats["requests"] += 1
            try:
                found = wiki_summary(lang, query)
            except Exception:  # noqa: BLE001
                found = None
            time.sleep(random.uniform(0.4, 0.9))
            if found and len(found.get("extract") or "") >= 60:
                break
        desc_ar = desc_en = ""
        wiki_url = ""
        desc_source = ""
        if found:
            text = re.sub(r"\s+", " ", found["extract"]).strip()
            if found["lang"] == "ar":
                desc_ar = text[:600]
                desc_source = "ar.wikipedia.org"
            else:
                desc_en = text[:600]
                desc_source = "en.wikipedia.org"
            wiki_url = found.get("url") or ""
        season = guess_season(f"{desc_ar} {desc_en} {row.get('name') or ''}", now)
        item = {
            "key": key,
            "name": row.get("name") or key,
            "name_ar": row.get("name_ar") or key,
            "country_ar": row.get("country_ar") or "",
            "season": season,
            "description_ar": desc_ar,
            "description_en": desc_en,
            "wiki_url": wiki_url,
            "description_source": desc_source or None,
        }
        out.append(item)
        if desc_ar or desc_en:
            stats["with_description"] += 1
        if season:
            stats["with_season"] += 1
        stats["items"][key] = {"description": bool(desc_ar or desc_en), "source": desc_source or None}

    payload = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "source": "ar.wikipedia.org + en.wikipedia.org",
        "count": len(out),
        "with_description": stats["with_description"],
        "items": out,
        "competitions": {it["key"]: it for it in out},
    }
    write_json(COMP_INFO, payload)
    stats["items"] = {k: v for k, v in stats["items"].items() if v.get("description")}
    report["wikipedia"] = stats


# ------------------------------------------------------------------ 4) YouTube

def youtube_search(query: str) -> list[dict]:
    url = "https://www.youtube.com/results?search_query=" + urllib.parse.quote_plus(query)
    req = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept-Language": "ar,en;q=0.8",
        "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    })
    with urllib.request.urlopen(req, timeout=25) as resp:
        html = resp.read().decode("utf-8", errors="replace")
    marker = re.search(r"ytInitialData\s*=\s*", html)
    if not marker:
        return []
    start = marker.end()
    if start >= len(html) or html[start] != "{":
        return []
    depth, in_str, esc = 0, False, False
    blob = None
    for i in range(start, len(html)):
        ch = html[i]
        if in_str:
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
        else:
            if ch == '"':
                in_str = True
            elif ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
                if depth == 0:
                    blob = html[start:i + 1]
                    break
    if not blob:
        return []
    try:
        data = json.loads(blob)
    except json.JSONDecodeError:
        return []
    videos: list[dict] = []

    def walk(node):
        if isinstance(node, dict):
            if "videoRenderer" in node:
                vr = node["videoRenderer"]
                vid = vr.get("videoId")
                title_runs = (vr.get("title") or {}).get("runs") or []
                title = "".join(r.get("text", "") for r in title_runs)
                channel = ((vr.get("ownerText") or {}).get("runs") or [{}])[0].get("text", "")
                length = (vr.get("lengthText") or {}).get("simpleText", "")
                if vid:
                    videos.append({"video_id": vid, "title": title, "channel": channel, "length": length})
            for value in node.values():
                walk(value)
        elif isinstance(node, list):
            for value in node:
                walk(value)

    walk(data)
    return videos


def collect_youtube(now: dt.datetime, report: dict) -> None:
    results = read_json(RESULTS, {}) or {}
    fixtures = read_json(FIXTURES, {}) or {}
    matches = results.get("matches") or []

    def score_match(m: dict) -> int:
        score = 0
        home = (m.get("home") or "").lower()
        away = (m.get("away") or "").lower()
        if home in BIG_TEAMS or away in BIG_TEAMS:
            score += 3
        comp = m.get("competition_ar") or m.get("competition") or ""
        if any(c in comp for c in BIG_COMPS):
            score += 2
        if (m.get("home_score") or 0) + (m.get("away_score") or 0) >= 4:
            score += 1
        return score

    finished = [m for m in matches if m.get("status") == "finished"]
    finished.sort(key=lambda m: (score_match(m), m.get("kickoff") or ""), reverse=True)
    targets = [m for m in finished if score_match(m) >= 2][:18]

    stats = {"matches_selected": len(targets), "searches": 0, "videos_found": 0,
             "matches_updated": 0, "matches": {}}
    results_by_id = {}
    for m in targets:
        gid = m.get("game_id")
        result = {"summary_url": None, "summary_video_id": None, "summary_title": None,
                  "summary_source": "youtube.com"}
        query = f"{m.get('home')} vs {m.get('away')} highlights {str(m.get('kickoff') or '')[:10]}"
        stats["searches"] += 1
        try:
            vids = youtube_search(query)
        except Exception as error:  # noqa: BLE001
            stats["matches"][str(gid)] = f"failed: {type(error).__name__}"
            time.sleep(random.uniform(1.0, 2.0))
            continue
        time.sleep(random.uniform(1.2, 2.5))
        pick = None
        for v in vids[:8]:
            t = (v.get("title") or "").lower()
            if any(w in t for w in ("highlight", "ملخص", "أهداف", "اهداف", "extended", "vs")):
                pick = v
                break
        if not pick and vids:
            pick = vids[0]
        if pick:
            result["summary_url"] = f"https://www.youtube.com/watch?v={pick['video_id']}"
            result["summary_video_id"] = pick["video_id"]
            result["summary_title"] = pick.get("title")
            result["summary_channel"] = pick.get("channel")
            stats["videos_found"] += 1
            for match in matches:
                if match.get("game_id") == gid:
                    match.update(result)
                    stats["matches_updated"] += 1
                    break
            results_by_id[gid] = result
            stats["matches"][str(gid)] = pick["video_id"]
        else:
            stats["matches"][str(gid)] = None

    if stats["matches_updated"]:
        results["updated_at"] = results.get("updated_at") or now.astimezone(TZ).isoformat(timespec="seconds")
        results["summary_source"] = "youtube.com"
        write_json(RESULTS, results)
        fx_updated = 0
        for bucket in ("results", "matches"):
            for entry in (fixtures.get(bucket) or []):
                gid = entry.get("game_id")
                if gid in results_by_id:
                    entry.update(results_by_id[gid])
                    fx_updated += 1
        if fx_updated:
            write_json(FIXTURES, fixtures)
        stats["fixtures_fields_updated"] = fx_updated
    report["youtube"] = stats


def main() -> int:
    now = dt.datetime.now(dt.timezone.utc)
    report: dict = {"updated_at": now.astimezone(TZ).isoformat(timespec="seconds")}
    for name, fn in (
        ("news", lambda: collect_news(now, report)),
        ("thesportsdb", lambda: collect_thesportsdb(report)),
        ("wikipedia", lambda: collect_wikipedia(now, report)),
        ("youtube", lambda: collect_youtube(now, report)),
    ):
        try:
            fn()
        except Exception as error:  # noqa: BLE001
            report[name] = {"error": f"{type(error).__name__}: {error}"[:300]}
        print(f"[{name}] done")
    write_json(REPORT, report)
    print(json.dumps(report, ensure_ascii=False)[:3000])
    return 0


if __name__ == "__main__":
    sys.exit(main())
