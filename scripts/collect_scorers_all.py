#!/usr/bin/env python3
"""ملف هدافين لكل بطولة في standings.json — docs/data/scorers_<competition_id>.json.

المشكلة اللي بيحلها: قبل كده كان فيه 3 ملفات هدافين بس (الأهلي وريال ويونايتد)،
وشاشة «الأهداف والاسيست» محتاجة ملف لكل بطولة. السكربت ده بيلف على كل بطولة في
standings.json وبيسأل نفس stats endpoint بتاع 365scores:

    https://webws.365scores.com/web/stats/?competitions=<competition_id>

وبياخد منه كل الجداول اللي بيرجعها مرة واحدة (أهداف، تمريرات حاسمة، تقييم 365،
إنذارات، طرد، جزاءات مسجلة) ويعمل ملف واحد لكل بطولة بنفس عقد ملفات الهدافين
القديمة + الحقول الزيادة:

    rank, name, player_ar, player_id, team, team_ar, goals, assists,
    penalty_goals, penalty_missed, rating, yellow_cards, red_cards, player_image

قواعد:
  - ممنوع اختراع رقم: أي حقل المصدر مش بيبعته للاعب = null مش صفر.
  - البطولة اللي الـendpoint بيرجع لها [] أو مفيش جدول أهداف = «مفيش stats endpoint»
    وبتتسجل في التقرير، والملف القديم بتاعها (لو موجود) بيفضل زي ما هو.
  - لو طلب البطولة فشل (شبكة/rate limit) بنحاول تاني مرة واحدة، وبعدها بنسيب
    الملف القديم ونكمل — فشل بطولة واحدة مش بيوقف التشغيلة.
  - صور اللاعبين من CDN المصدر (Athletes/<id>) وبتتحقق HTTP 200 + content-type صورة،
    وبتتكاش في docs/data/player_images.json عشان التشغيل الجاي ما يضربش الـCDN تاني.
  - الوقت: السكربت عنده سقف زمني (افتراضي 8 دقايق). لو التشغيلة اللي فاتت خدت أكتر
    من 5 دقايق، بيشتغل على مجموعتين بالتناوب (كل تشغيلة نص البطولات + أي ملف ناقص)
    عشان ما يعديش حد الـ10 دقايق في collect.yml.

المخرجات:
  - docs/data/scorers_<competition_id>.json
  - docs/data/scorers_report.json   — تقرير آخر تشغيلة (لكل بطولة: عدد اللاعبين والحالة)
  - docs/data/scorers_index.json    — فهرس البطولات اللي ليها ملف (للتطبيق)
  - docs/data/scorers_rotation.json — حالة التناوب بين المجموعتين
  - docs/data/player_images.json    — كاش صور اللاعبين
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import sys
import time
import urllib.error
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_matches as cm  # noqa: E402
import team_names as tn  # noqa: E402

DATA_DIR = pathlib.Path("docs/data")
STANDINGS_PATH = DATA_DIR / "standings.json"
IMAGES_PATH = DATA_DIR / "player_images.json"
ROTATION_PATH = DATA_DIR / "scorers_rotation.json"
REPORT_PATH = DATA_DIR / "scorers_report.json"
INDEX_PATH = DATA_DIR / "scorers_index.json"

SOURCE = "365scores.com"
IMAGE_ROOT = "https://imagecache.365scores.com/image/upload/v8"
MAX_PLAYERS = 15
FETCH_PAUSE_SEC = 0.6
FETCH_TRIES = 2
IMAGE_TIMEOUT_SEC = 10
IMAGE_OK_DAYS = 60
IMAGE_MISSING_DAYS = 7
DEFAULT_MAX_SECONDS = 480
ROTATE_AFTER_SECONDS = 300

TYPE_GOALS = 1
TYPE_ASSISTS = 2
TYPE_YELLOW = 3
TYPE_RED = 4
TYPE_PENALTIES = 10
TYPE_RATING = 36

STATS_FIELDS = {
    "penalty_goals": "ضربات الجزاء اللي سجلها (جدول Penalties Scored)",
    "penalty_missed": "اللي ضيّعها = سدد ناقص سجل؛ null لو اللاعب مش في الجدول",
    "rating": "متوسط تقييم 365scores للموسم من 0 لـ10 (جدول 365 Ratings)",
    "yellow_cards": "إنذارات (جدول Yellow Cards)",
    "red_cards": "طرد (جدول Red Cards)",
    "assists": "تمريرات حاسمة (جدول Assists)",
    "matches_played": "المصدر مش بيبعت عدد المشاركات في stats endpoint — null",
}


# ---------------------------------------------------------------- أدوات


def read_json(path: pathlib.Path, default: object = None) -> object:
    if not path.exists():
        return default
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception as error:  # noqa: BLE001
        print(f"{path.name} مش مقروء ({error}) — بنتجاهله")
        return default


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


def as_int(value: object) -> int | None:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, int):
        return value
    text = str(value).strip()
    if not text:
        return None
    try:
        return int(float(text))
    except ValueError:
        return None


def as_float(value: object) -> float | None:
    if value is None or isinstance(value, bool):
        return None
    try:
        return round(float(str(value).strip()), 1)
    except ValueError:
        return None


def penalty_pair(value: object) -> tuple[int | None, int | None]:
    """من "4/6" ← (4 سجل، 2 ضيّع). لو الشكل مش كده ← (None, None)."""
    text = str(value or "").strip()
    if "/" not in text:
        return None, None
    scored_text, taken_text = text.split("/", 1)
    scored, taken = as_int(scored_text), as_int(taken_text)
    if scored is None or taken is None:
        return None, None
    missed = taken - scored
    return scored, (missed if missed >= 0 else None)


def stat_of(row: dict, type_id: int) -> object:
    for stat in row.get("stats") or []:
        if isinstance(stat, dict) and stat.get("typeId") == type_id:
            return stat.get("value")
    return None


# ---------------------------------------------------------------- المصدر


def stats_payload(competition_id: int) -> dict:
    """stats endpoint للبطولة — بيرمي exception لو الرد مش أوبجكت (المصدر بيرجع [] لو مشغول)."""
    payload = cm.api_get(cm.STATS_URL, {"competitions": competition_id})
    if not isinstance(payload, dict):
        raise ValueError("رد المصدر مالوش stats (list) — مشغول أو rate limit")
    return payload


def named_tables(payload: dict) -> dict[str, list]:
    """جداول athletesStats بالاسم الصغير.

    المصدر بيرجع أحيانًا "stats": [] أو athletesStats مش أوبجكت، فبنفحص كل مستوى
    قبل ما نقرأ منه — أي شكل غريب = مفيش جداول (مش كراش).
    """
    stats = payload.get("stats")
    if not isinstance(stats, dict):
        return {}
    athletes = stats.get("athletesStats")
    if not isinstance(athletes, dict):
        return {}
    tables = athletes.get("tables")
    if not isinstance(tables, list):
        return {}
    out: dict[str, list] = {}
    for table in tables:
        if not isinstance(table, dict):
            continue
        name = (table.get("name") or "").strip().lower()
        rows = table.get("rows")
        if name and isinstance(rows, list):
            out[name] = rows
    return out


def competitors_of(payload: dict) -> dict[int, str]:
    out: dict[int, str] = {}
    for competitor in payload.get("competitors") or []:
        if not isinstance(competitor, dict):
            continue
        competitor_id = competitor.get("id")
        name = (competitor.get("name") or "").strip()
        if isinstance(competitor_id, int) and not isinstance(competitor_id, bool) and name:
            out[competitor_id] = name
    return out


def merge_stats(tables: dict[str, list]) -> dict[int, dict]:
    """{player_id: {الحقول اللي المصدر بيبعتها بجد}} من كل جداول البطولة."""
    players: dict[int, dict] = {}

    def slot(row: dict) -> dict | None:
        entity = row.get("entity") or {}
        player_id = entity.get("id")
        if not isinstance(player_id, int) or isinstance(player_id, bool):
            return None
        entry = players.setdefault(player_id, {})
        name = (entity.get("name") or "").strip()
        if name:
            entry["name"] = name
        competitor_id = entity.get("competitorId")
        if isinstance(competitor_id, int) and not isinstance(competitor_id, bool):
            entry["competitor_id"] = competitor_id
        return entry

    for table_name, rows in tables.items():
        normalised = table_name.replace(" ", "")
        for row in rows:
            if not isinstance(row, dict):
                continue
            entry = slot(row)
            if entry is None:
                continue
            if normalised == "goals":
                goals = as_int(stat_of(row, TYPE_GOALS))
                if goals is not None:
                    entry["goals"] = goals
                penalties = as_int(stat_of(row, TYPE_PENALTIES))
                if penalties is not None:
                    entry["penalty_goals"] = penalties
            elif normalised == "assists":
                assists = as_int(stat_of(row, TYPE_ASSISTS))
                if assists is not None:
                    entry["assists"] = assists
            elif normalised in ("365ratings", "ratings"):
                rating = as_float(stat_of(row, TYPE_RATING))
                if rating is not None:
                    entry["rating"] = rating
            elif normalised == "yellowcards":
                cards = as_int(stat_of(row, TYPE_YELLOW))
                if cards is not None:
                    entry["yellow_cards"] = cards
            elif normalised == "redcards":
                cards = as_int(stat_of(row, TYPE_RED))
                if cards is not None:
                    entry["red_cards"] = cards
            elif normalised in ("penaltiesscored", "penalties"):
                scored, missed = penalty_pair(stat_of(row, TYPE_PENALTIES))
                if scored is not None:
                    entry["penalty_goals"] = scored
                if missed is not None:
                    entry["penalty_missed"] = missed
    return players


# ---------------------------------------------------------------- صور اللاعبين


def load_image_cache() -> dict:
    payload = read_json(IMAGES_PATH, {}) or {}
    athletes = payload.get("athletes") if isinstance(payload, dict) else None
    if not isinstance(athletes, dict):
        return {"version": 1, "athletes": {}}
    return {"version": 1, "athletes": athletes}


def image_is_live(url: str) -> bool:
    """HTTP 200 + content-type صورة. HEAD الأول، وGET لو HEAD اترفض."""
    headers = {"User-Agent": cm.UA, "Accept": "image/*,*/*;q=0.8"}
    for method in ("HEAD", "GET"):
        try:
            request = urllib.request.Request(url, method=method, headers=headers)
            with urllib.request.urlopen(request, timeout=IMAGE_TIMEOUT_SEC) as response:
                status = getattr(response, "status", None) or response.getcode()
                content_type = (response.headers.get("Content-Type") or "").lower()
                if status == 200 and content_type.startswith("image/"):
                    return True
                return False
        except urllib.error.HTTPError as error:
            if method == "HEAD":
                continue
            print(f"image check failed {url}: HTTP {error.code}")
            return False
        except Exception as error:  # noqa: BLE001
            if method == "HEAD":
                continue
            print(f"image check error {url}: {error}")
            return False
    return False


def cached_image(cache: dict, athlete_id: object) -> str | None:
    """رابط صورة اللاعب من الكاش (أو بيفحصه مرة واحدة ويحفظه)."""
    if not isinstance(athlete_id, int) or isinstance(athlete_id, bool) or athlete_id <= 0:
        return None
    key = str(athlete_id)
    url = f"{IMAGE_ROOT}/Athletes/{athlete_id}"
    entry = cache["athletes"].get(key)
    if isinstance(entry, dict):
        stamp = cm.parse_iso(entry.get("checked_at"))
        if stamp is not None:
            age_days = (cm.now_cairo() - stamp).total_seconds() / 86400
            limit = IMAGE_OK_DAYS if entry.get("ok") else IMAGE_MISSING_DAYS
            if age_days < limit:
                return url if entry.get("ok") else None
    ok = image_is_live(url)
    cache["athletes"][key] = {"ok": ok, "checked_at": cm.now_cairo().isoformat()}
    return url if ok else None


# ---------------------------------------------------------------- بناء الملف


def build_scorers(competition: dict, payload: dict, images: dict) -> list[dict]:
    tables = named_tables(payload)
    source_teams = competitors_of(payload)
    merged = merge_stats(tables)

    team_names: dict[int, tuple[str | None, str | None]] = {}
    for row in competition.get("rows") or []:
        if not isinstance(row, dict):
            continue
        competitor_id = row.get("competitor_id")
        if not isinstance(competitor_id, int) or isinstance(competitor_id, bool):
            continue
        team = (row.get("team") or "").strip() or None
        team_ar = (row.get("team_ar") or "").strip() or None
        team_names[competitor_id] = (team, team_ar)

    def team_for(competitor_id: object) -> tuple[str | None, str | None]:
        if not isinstance(competitor_id, int) or isinstance(competitor_id, bool):
            return None, None
        name, arabic = team_names.get(competitor_id, (None, None))
        if not name:
            name = source_teams.get(competitor_id)
        if name and not arabic:
            arabic = tn.team_name_ar(name)
        return name, arabic

    scorers: list[dict] = []
    for index, row in enumerate(tables.get("goals") or [], start=1):
        if not isinstance(row, dict):
            continue
        entity = row.get("entity") or {}
        name = (entity.get("name") or "").strip()
        if not name:
            continue
        player_id = entity.get("id") if isinstance(entity.get("id"), int) else None
        competitor_id = entity.get("competitorId")
        stats = merged.get(player_id, {}) if player_id is not None else {}
        if not stats:
            stats = {
                "goals": as_int(stat_of(row, TYPE_GOALS)),
                "penalty_goals": as_int(stat_of(row, TYPE_PENALTIES)),
            }
        team, team_ar = team_for(competitor_id if competitor_id is not None else stats.get("competitor_id"))
        scorers.append(
            {
                "rank": index,
                "name": name,
                "player_ar": arabic_player(name),
                "player_id": player_id,
                "team": team,
                "team_ar": team_ar,
                "goals": stats.get("goals"),
                "assists": stats.get("assists"),
                "penalty_goals": stats.get("penalty_goals"),
                "penalty_missed": stats.get("penalty_missed"),
                "rating": stats.get("rating"),
                "yellow_cards": stats.get("yellow_cards"),
                "red_cards": stats.get("red_cards"),
                "player_image": cached_image(images, player_id),
                "matches_played": None,
            }
        )
        if len(scorers) >= MAX_PLAYERS:
            break
    return scorers


def arabic_player(name: str) -> str | None:
    """الاسم العربي من scripts/player_names.py — ولو مش موجود null (مفيش تخمين)."""
    try:
        import player_names  # noqa: PLC0415 - scripts/player_names.py

        return player_names.player_name_ar(name)
    except Exception as error:  # noqa: BLE001
        print(f"player_names مش متاح ({error}) — player_ar هيفضل null")
        return None


def coverage_of(scorers: list[dict]) -> dict:
    coverage = {
        "players": len(scorers),
        "with_rating": 0,
        "with_penalties": 0,
        "with_cards": 0,
        "with_assists": 0,
        "with_image": 0,
        "with_name_ar": 0,
    }
    for scorer in scorers:
        if scorer.get("rating") is not None:
            coverage["with_rating"] += 1
        if scorer.get("penalty_goals") is not None or scorer.get("penalty_missed") is not None:
            coverage["with_penalties"] += 1
        if scorer.get("yellow_cards") is not None or scorer.get("red_cards") is not None:
            coverage["with_cards"] += 1
        if scorer.get("assists") is not None:
            coverage["with_assists"] += 1
        if scorer.get("player_image"):
            coverage["with_image"] += 1
        if scorer.get("player_ar"):
            coverage["with_name_ar"] += 1
    return coverage


def build_file(competition: dict, scorers: list[dict], now: dt.datetime) -> dict:
    competition_id = competition.get("competition_id")
    name = (competition.get("competition") or "").strip()
    arabic = (competition.get("competition_ar") or "").strip() or tn.competition_name_ar(competition_id, name)
    return {
        "scope": "competition",
        "competition_id": competition_id,
        "competition": {
            "id": competition_id,
            "name": name,
            "name_ar": arabic,
            "country_ar": competition.get("competition_country_ar"),
            "season": competition.get("season"),
            "is_current_season": competition.get("is_current_season"),
            "season_note_ar": competition.get("season_note_ar"),
        },
        "ranked_by": "goals",
        "scorers": scorers,
        "stats_fields": STATS_FIELDS,
        "stats_coverage": coverage_of(scorers),
        "source": SOURCE if scorers else "",
        "enriched_by": "collect_scorers_all",
        "fetched_at": now.isoformat(),
    }


# ---------------------------------------------------------------- التناوب


def load_rotation() -> dict:
    payload = read_json(ROTATION_PATH, {}) or {}
    if not isinstance(payload, dict):
        return {}
    return payload


def choose_targets(competitions: list[dict], mode: str, rotation: dict) -> tuple[list[dict], int]:
    """المجموعة اللي هتشتغل في التشغيلة دي + رقمها (0 أو 1)."""
    last_group = rotation.get("last_group")
    last_group = last_group if last_group in (0, 1) else 0
    last_duration = rotation.get("last_duration_sec") or 0
    next_group = 1 - last_group

    if mode == "all":
        return competitions, next_group
    if mode == "groups":
        return [c for index, c in enumerate(competitions) if index % 2 == next_group], next_group

    # auto: تناوب لو التشغيلة اللي فاتت خدت وقت طويل، وإلا كل البطولات
    if last_duration and last_duration > ROTATE_AFTER_SECONDS:
        print(f"آخر تشغيلة خدت {int(last_duration)} ثانية — بنشتغل على مجموعة واحدة ({next_group})")
        return [c for index, c in enumerate(competitions) if index % 2 == next_group], next_group
    return competitions, next_group


# ---------------------------------------------------------------- التشغيل


def main() -> int:
    parser = argparse.ArgumentParser(description="ملفات هدافين لكل بطولة في standings.json")
    parser.add_argument("--mode", choices=("auto", "all", "groups"), default="auto")
    parser.add_argument("--group", type=int, choices=(0, 1), default=None)
    parser.add_argument("--max-seconds", type=int, default=DEFAULT_MAX_SECONDS)
    parser.add_argument("--only", type=int, default=None, help="بطولة واحدة بالـid للتجربة")
    args = parser.parse_args()

    started = time.monotonic()
    now = cm.now_cairo()

    standings = read_json(STANDINGS_PATH, []) or []
    if not isinstance(standings, list) or not standings:
        print("standings.json فاضي أو مش موجود — مفيش بطولات نعمل لها ملفات")
        return 0

    competitions = [c for c in standings if isinstance(c, dict) and isinstance(c.get("competition_id"), int)]
    competitions.sort(key=lambda c: c["competition_id"])
    if args.only is not None:
        competitions = [c for c in competitions if c["competition_id"] == args.only]
        mode = "all"
    else:
        mode = args.mode

    images = load_image_cache()
    rotation = load_rotation()

    if args.group is not None and mode != "all":
        targets = [c for index, c in enumerate(competitions) if index % 2 == args.group]
        group_no = args.group
    else:
        targets, group_no = choose_targets(competitions, mode, rotation)

    # أي ملف ناقص بيتعمل مهما كان دوره في التناوب (أول تشغيل = كل البطولات)
    chosen_ids = {c["competition_id"] for c in targets}
    for competition in competitions:
        competition_id = competition["competition_id"]
        if competition_id in chosen_ids:
            continue
        if not (DATA_DIR / f"scorers_{competition_id}.json").exists():
            targets.append(competition)
            chosen_ids.add(competition_id)
    targets.sort(key=lambda c: c["competition_id"])

    entries: list[dict] = []
    written = 0
    stopped_early = False

    for position, competition in enumerate(targets, start=1):
        competition_id = competition["competition_id"]
        name = (competition.get("competition") or "").strip()
        name_ar = (competition.get("competition_ar") or "").strip() or None
        elapsed = time.monotonic() - started
        if elapsed > args.max_seconds:
            print(f"خلص الوقت المسموح ({int(elapsed)} ثانية) — باقي {len(targets) - position + 1} بطولة للتشغيلة الجاية")
            stopped_early = True
            break

        payload: dict | None = None
        error_text: str | None = None
        for attempt in range(1, FETCH_TRIES + 1):
            time.sleep(FETCH_PAUSE_SEC)
            try:
                payload = stats_payload(competition_id)
                break
            except Exception as error:  # noqa: BLE001
                error_text = f"{type(error).__name__}: {error}"
                print(f"{competition_id} {name}: المحاولة {attempt}/{FETCH_TRIES} فشلت — {error_text}")
                if attempt < FETCH_TRIES:
                    time.sleep(3 * attempt)

        entry = {
            "competition_id": competition_id,
            "competition": name,
            "name_ar": name_ar,
            "season": competition.get("season"),
            "is_current_season": competition.get("is_current_season"),
            "status": "error",
            "players": 0,
            "file": f"scorers_{competition_id}.json",
        }

        if payload is None:
            entry["error"] = error_text
            entries.append(entry)
            print(f"{competition_id} {name}: فشل — الملف القديم بيفضل زي ما هو (لو موجود)")
            continue

        try:
            tables = named_tables(payload)
            if "goals" not in tables or not tables["goals"]:
                entry["status"] = "no_stats"
                entry["tables"] = sorted(tables.keys())
                entries.append(entry)
                print(f"{competition_id} {name}: مفيش جدول أهداف في stats endpoint (جداول: {sorted(tables.keys()) or 'مفيش'})")
                continue

            scorers = build_scorers(competition, payload, images)
        except Exception as error:  # noqa: BLE001 - شكل رد غريب من بطولة واحدة مايوقفش الباقي
            entry["status"] = "error"
            entry["error"] = f"{type(error).__name__}: {error}"
            entries.append(entry)
            print(f"{competition_id} {name}: رد المصدر مش متوقع — {entry['error']}")
            continue

        if not scorers:
            entry["status"] = "no_stats"
            entry["tables"] = sorted(tables.keys())
            entries.append(entry)
            print(f"{competition_id} {name}: جدول الأهداف فاضي")
            continue

        file_payload = build_file(competition, scorers, now)
        write_json(DATA_DIR / entry["file"], file_payload)
        entry["status"] = "ok"
        entry["players"] = len(scorers)
        entry["coverage"] = coverage_of(scorers)
        entries.append(entry)
        written += 1
        print(
            f"{competition_id} {name}: {len(scorers)} لاعب | "
            f"تقييم {entry['coverage']['with_rating']} | جزاءات {entry['coverage']['with_penalties']} | "
            f"كروت {entry['coverage']['with_cards']} | تمريرات {entry['coverage']['with_assists']} | "
            f"صور {entry['coverage']['with_image']} | عربي {entry['coverage']['with_name_ar']}"
        )

    write_json(IMAGES_PATH, images)

    duration = round(time.monotonic() - started, 1)
    ok = [e for e in entries if e["status"] == "ok"]
    no_stats = [e for e in entries if e["status"] == "no_stats"]
    failed = [e for e in entries if e["status"] == "error"]

    report = {
        "generated_at": now.isoformat(),
        "duration_sec": duration,
        "mode": mode,
        "group": group_no,
        "stopped_early": stopped_early,
        "competitions_total": len(competitions),
        "processed": len(entries),
        "written": len(ok),
        "players_total": sum(e["players"] for e in ok),
        "no_stats_count": len(no_stats),
        "failed_count": len(failed),
        "competitions": entries,
    }
    write_json(REPORT_PATH, report)

    index = [
        {
            "competition_id": entry["competition_id"],
            "competition": entry["competition"],
            "name_ar": entry["name_ar"],
            "season": entry.get("season"),
            "is_current_season": entry.get("is_current_season"),
            "file": entry["file"],
            "players": entry["players"],
            "updated_at": now.isoformat(),
        }
        for entry in ok
    ]
    write_json(INDEX_PATH, {"generated_at": now.isoformat(), "competitions": index})

    rotation_out = {
        "last_group": group_no,
        "last_duration_sec": duration,
        "last_run": now.isoformat(),
        "last_mode": mode,
        "last_written": len(ok),
    }
    write_json(ROTATION_PATH, rotation_out)

    print(
        "خلصت: {ok} بطولة بملف ({players} لاعب) | مفيش stats: {no_stats} | فشل: {failed} | "
        "{seconds} ثانية".format(
            ok=len(ok),
            players=report["players_total"],
            no_stats=len(no_stats),
            failed=len(failed),
            seconds=duration,
        )
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
