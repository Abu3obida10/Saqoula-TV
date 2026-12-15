#!/usr/bin/env python3
"""Ø¥Ø­ØµØ§Ø¦ÙØ§Øª Ø§ÙÙØ§Ø¹Ø¨ÙÙ Ø§ÙÙØ§ÙØ© ÙÙ ÙÙÙØ§Øª Ø§ÙÙØ¯Ø§ÙÙÙ (scorers_*.json).

Ø¨ÙØ´ØªØºÙ Ø¨Ø¹Ø¯ Ø§ÙØªØ¬ÙÙØ¹ ÙØ§ÙØªØ¹Ø±ÙØ¨Ø ÙØ¨ÙÙÙÙ ÙÙÙ ÙØ§Ø¹Ø¨ ÙÙ ÙÙ ÙÙÙ ÙØ¯Ø§ÙÙÙ:
    penalty_goals, penalty_missed, rating, yellow_cards, red_cards, assists, matches_played

Ø§ÙÙ¯Ø±: ÙÙØ³ stats endpoint Ø¨ØªØ§Ø¹ 365scores Ø§ÙÙÙ collect_matches.py Ø¨ÙØ³ØªØ®Ø¯ÙÙ
(webws.365scores.com/web/stats/) â Ø¨Ø³ Ø¨ÙÙØªØ± Ø§ÙÙØ±ÙÙ (competitors=<id>) Ø¹Ø´Ø§Ù
Ø§ÙØ¬Ø¯Ø§ÙÙ ØªØ±Ø¬Ø¹ ÙÙÙ Ø§ÙÙØ±ÙÙ Ù Ø£ÙÙ 20 ÙÙ Ø§ÙØ¨Ø·ÙÙØ© ÙÙÙØ§.

Ø£Ø³Ù¡ Ø§ÙØ­ÙÙÙ Ø§ÙÙØ¹ÙÙØ© Ø§ÙÙÙ Ø§ØªØ£ÙØ¯ÙØ§ ÙÙÙØ§ Ø¹ÙÙ ÙÙØ³Ù ÙØ§ÙÙ (Ø£Ø±ÙØ§ typeId):
    Goals            â 1 = Ø£ÙØ¯Ø§ÙØ 10 = Ø£ÙØ¯Ø§Ù ÙÙ Ø¶Ø±Ø¨Ø§Øª Ø§ÙØ¬Ø²Ø§Ø¡ (Ø¹Ø¯Ø¯)
    Assists          â 2 = ØªÙÙØ±Ø§Øª Ø­Ø§Ø³Ùn    365 Ratings      â 36 = ØªÙÙÙÙcores (ÙÙØ³Ø· ÙÙØ³Ø Ù 0 ÙÙ10)
    Yellow Cards     â 3 = Ø¥ÙØ°Ø§Ø±Ø§Øª
    Red Cards        â 4 = Ø·Ø±Ø¯
    Penalties Scored â 10 = "Ø³Ø¬ÙÙ/Ø³Ø¯ÙØ¯" (ÙØ§Ù "4/6" = Ø³Ø¬Ù 4Ù 6)

ÙÙØ§Ø¹Ø¯:
  - ÙÙØ¹ Ø§Ø®ØªØ±Ø§Ø¹ ÙÙÙ: Ø§ÙÙÙ Ø§ÙÙØ¯Ø± Ù¨ÙØ¨Ø¹ØªÙ ÙÙØ§Ø¹Ø¨ = null´ ØµÙØ±.
  - Ø¹Ø¯Ø¯ Ø§ÙÙØ§Ø±ÙØ§Øª (matches_played)Ø´ ÙÙØ¬ÙØ¯ ÙÙ Ø¥Ø­ØµØ§Ø¦ÙØ§Øª Ø§ÙØ¨Ø·ÙÙØ© Ù Ø§ÙÙØ¯Ø± Ø¯Ù
    (ÙØ¬ÙØ¯ ÙÙ ØµÙØ­Ø© Ø§ÙÙØ§Ø¹Ø¨ Ø¹ÙÙ Ø§ÙÙÙÙØ¹ Ø¨Ø³) â null Ø¯Ø§ÙÙÙØ§ ÙØ­Ø¯Ø§ ÙØ¨ÙÙ ÙÙ Ù¯Ø±.
  - ÙØ§Ø´ docs/data/player_stats.json: Ø¥Ø­ØµØ§Ø¦ÙØ§Øª ÙÙ ÙØ±ÙÙ Ø¨ØªØªØ¬Ø§Ø¨ Ù© ÙÙ 24 Ø³Ø§Ø¹Ø©
    Ø¨Ø­Ø¯ Ø£ÙØµÙ 40 ÙØ±ÙÙ ÙÙ Ø§ÙØªØ´ØºÙÙØ©Ø ÙØ§ÙØªØ´ØºÙÙ ÙÙ ÙØµ Ø³Ø§Ø¹Ø© Ù Ø¨ÙØ¶Ø±Ø¨ Ø§ÙÙØ¯Ø±.
  - Ø§ÙÙ¯Ø± Ø¨ÙØ±Ø¬Ø¹ Ø£Ø­ÙØ§ÙÙØ§ [] Ø¨Ø¯Ù Ø§ÙØ£ÙØ¨Ø¬ÙØª (Ø¨ÙØ¨ÙÙ ÙºÙÙ) â Ø¨ÙØ¹ØªØ¨Ø±ÙØ§ ÙØ´Ù ÙØ¨ÙØ¹ÙØ¯.
  - ÙÙ Ø¬Ø¯Ø§ÙÙ ÙØ±ÙÙ Ù±Ø¬Ø¹ØªØ´Ø Ø¨ÙÙÙÙ Ù Ø¬Ø¯Ø§ÙÙ Ø§ÙØ¨Ø·ÙÙØ© (Ø£ÙÙ 20 ÙÙ ÙÙ Ø¥Ø­ØµØ§Ø¦ÙØ©).
  - ÙÙÙ Ø§ÙØªØ¬Ø§ÙØ²Ø§Øª docs/data/scorer_stats_overrides.json Ø¨ÙÙÙØ§ Ø§ÙÙØ§ÙØµ Ø¨Ø³
    (ÙÙØ§Ø¹ÙØ¨Ø© ÙØ±ÙÙ Ø§ÙÙ¯Ø± Ø¨ÙØ±Ø¬Ø¹ ÙÙØ§ [] Ù GitHub Actions)Ø ÙØ£Ù Ø±ÙÙ Ø§ÙØµØ¯Ø±
    Ø¨ÙØºÙØ¨ÙØ§ Ø¯Ø§ÙÙÙØ§.
  - Ø£Ù ÙØ´Ù ÙÙØ§Ø¦Ù ÙÙ ÙØ±ÙÙ ÙØ§Ø­Ø¯ ÙÙÙÙÙØ´ Ø§ÙØ³ÙØ±Ø¨Øª: Ø¨ÙØ³ÙØ¨ ÙÙÙ Ø§ÙÙØ¯ÙÙ/null ÙÙÙÙ.
"""

from __future__ import annotations

import json
import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_matches as cm  # noqa: E402  â ÙÙØ³ ÙÙØ¯ scripts/

DATA_DIR = pathlib.Path("docs/data")
CACHE_PATH = DATA_DIR / "player_stats.json"
OVERRIDES_PATH = DATA_DIR / "scorer_stats_overrides.json"
CACHE_TTL_HOURS = 24
MAX_TEAMS_PER_RUN = 40
FETCH_PAUSE_SEC = 1.2
FETCH_TRIES = 3

TYPE_GOALS = 1
TYPE_ASSISTS = 2
TYPE_YELLOW = 3
TYPE_RED = 4
TYPE_PENALTIES = 10
TYPE_RATING = 36

FIELD_NOTES = {
    "penalty_goals": "Ø¶Ø±Ø¨Ø§Øª Ø§ÙØ¬Ø²Ø§Ø¡ Ø§ÙÙÙ Ø³Ø¬ÙÙØ§ (Ø¬Ø¯ÙÙ Penalties Scored)",
    "penalty_missed": "Ø§ÙÙÙ Ø¶ÙÙØ¹ÙØ§ = Ø³Ø¯Ø¯ ÙØ§ÙØµ Ø³Ø¬Ù (Ø¬Ø¯ÙÙ Penalties Scored)Ø null ÙÙ Ø§ÙÙØ§Ø¹Ø¨´ ÙÙ Ø§ÙØ¬Ø¯ÙÙ",
    "rating": "ÙÙØ³Ø· ØªÙÙÙÙ365scores ÙÙÙÙØ³Ù 0 ÙÙ10 (Ø¬Ø¯ÙÙ 365 Ratings)",
    "yellow_cards": "Ø¥ÙØ°Ø§Ø±Ø§Øª (Ø¬Ø¯ÙÙ Yellow Cards)",
    "red_cards": "Ø·Ø±Ø¯ (Ø¬Ø¯ÙÙ Red Cards)",
    "assists": "ØªÙÙØ±Ø§Øª Ø­Ø§Ø³ÙØ¬Ø¯ÙÙ Assists)",
    "matches_played": "Ø§ÙÙ¯Ø±Ø´ Ø¨ÙØ¨Ø¹Øª Ø¹Ø¯Ø¯ Ø§ÙÙØ§Ø±ÙØ§Øª ÙÙ stats endpoint â null",
}


# ---------------------------------------------------------------- Ø£Ø¯ÙØ§Øª


def read_json(path: pathlib.Path) -> object:
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


def as_int(value: object) -> int | None:
    if isinstance(value, bool) or value is None:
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
    if isinstance(value, bool) or value is None:
        return None
    try:
        return round(float(str(value).strip()), 1)
    except ValueError:
        return None


def penalty_pair(value: object) -> tuple[int | None, int | None]:
    """من "4/6" → (4 سجل، 2 ضيّع). لو الشكل مش كده → (None, None)."""
    text = str(value or "").strip()
    if "/" not in text:
        return None, None
    scored_text, taken_text = text.split("/", 1)
    scored, taken = as_int(scored_text), as_int(taken_text)
    if scored is None or taken is None:
        return None, None
    missed = taken - scored
    return scored, (missed if missed >= 0 else None)


def tables_of(competition_id: int, competitor_id: int | None = None) -> dict[str, list]:
    """جداول إحصائيات البطولة (أو الفريق لو competitor_id اتحدد) بالاسم الصغير."""
    params: dict[str, object] = {"competitions": competition_id}
    if competitor_id is not None:
        params["competitors"] = competitor_id
    payload = cm.api_get(cm.STATS_URL, params)
    # المصدر بيرجع [] ساعات (بدل الأوبجكت) لما يبقى مشغول أو بيعمل rate limit
    if not isinstance(payload, dict):
        raise ValueError("رد المصدر مالوش stats (list) — بنعيد المحاولة")
    tables = ((payload.get("stats") or {}).get("athletesStats") or {}).get("tables") or []
    return {
        (table.get("name") or "").strip().lower(): table.get("rows") or []
        for table in tables
        if isinstance(table, dict)
    }


def stat_of(row: dict, type_id: int) -> object:
    for stat in row.get("stats") or []:
        if isinstance(stat, dict) and stat.get("typeId") == type_id:
            return stat.get("value")
    return None


# ---------------------------------------------------------------- كاش


def load_cache() -> dict:
    if not CACHE_PATH.exists():
        return {"version": 1, "teams": {}}
    try:
        payload = read_json(CACHE_PATH)
    except Exception as error:  # noqa: BLE001
        print(f"كاش إحصائيات اللاعبين مش مقروء ({error}) — هنبدأ من الأول")
        return {"version": 1, "teams": {}}
    if not isinstance(payload, dict) or not isinstance(payload.get("teams"), dict):
        return {"version": 1, "teams": {}}
    return payload


def load_overrides() -> dict[int, dict]:
    """أرقام يدوية للاعيبة اللي فرقهم المصدر بيرجّع لها [] من GitHub Actions.

    بتتكتب بس لو الحقل ناقص (null) — أي رقم من المصدر بيغلبها دايمًا.
    """
    if not OVERRIDES_PATH.exists():
        return {}
    try:
        payload = read_json(OVERRIDES_PATH)
    except Exception as error:  # noqa: BLE001
        print(f"ملف التجاوزات مش مقروء ({error}) — بنكمل من غيرها")
        return {}
    players = (payload or {}).get("players") if isinstance(payload, dict) else None
    if not isinstance(players, dict):
        return {}
    out: dict[int, dict] = {}
    for key, value in players.items():
        try:
            out[int(key)] = value if isinstance(value, dict) else {}
        except (TypeError, ValueError):
            continue
    return out


def is_fresh(entry: dict, now_iso: str) -> bool:
    stamp = (entry.get("fetched_at") or "")[:19]
    if not stamp:
        return False
    try:
        age = cm.parse_iso(now_iso) - cm.parse_iso(stamp)
    except Exception:  # noqa: BLE001
        return False
    return age.total_seconds() < CACHE_TTL_HOURS * 3600


# ---------------------------------------------------------------- استخراج


def players_from_tables(tables: dict[str, list]) -> dict[int, dict]:
    """{player_id: {الحقول اللي المصدر بيبعتها بجد}} من جداول فريق واحد."""
    players: dict[int, dict] = {}

    def slot(row: dict) -> dict | None:
        entity = row.get("entity") or {}
        player_id = entity.get("id")
        if not isinstance(player_id, int) or isinstance(player_id, bool):
            return None
        entry = players.setdefault(player_id, {})
        entry["name"] = (entity.get("name") or "").strip() or entry.get("name")
        return entry

    for row in tables.get("goals") or []:
        entry = slot(row)
        if entry is None:
            continue
        goals = as_int(stat_of(row, TYPE_GOALS))
        if goals is not None:
            entry["goals"] = goals
        penalties = as_int(stat_of(row, TYPE_PENALTIES))
        if penalties is not None:
            entry["penalty_goals"] = penalties

    for row in tables.get("assists") or []:
        entry = slot(row)
        if entry is None:
            continue
        assists = as_int(stat_of(row, TYPE_ASSISTS))
        if assists is not None:
            entry["assists"] = assists

    for row in tables.get("365 ratings") or []:
        entry = slot(row)
        if entry is None:
            continue
        rating = as_float(stat_of(row, TYPE_RATING))
        if rating is not None:
            entry["rating"] = rating

    for row in tables.get("yellow cards") or []:
        entry = slot(row)
        if entry is None:
            continue
        cards = as_int(stat_of(row, TYPE_YELLOW))
        if cards is not None:
            entry["yellow_cards"] = cards

    for row in tables.get("red cards") or []:
        entry = slot(row)
        if entry is None:
            continue
        cards = as_int(stat_of(row, TYPE_RED))
        if cards is not None:
            entry["red_cards"] = cards

    for row in tables.get("penalties scored") or []:
        entry = slot(row)
        if entry is None:
            continue
        scored, missed = penalty_pair(stat_of(row, TYPE_PENALTIES))
        if scored is not None:
            entry["penalty_goals"] = scored
        if missed is not None:
            entry["penalty_missed"] = missed

    return players


def team_stats(cache: dict, competition_id: int, competitor_id: int, now_iso: str, budget: list[int]) -> dict[int, dict]:
    """إحصائيات لاعيبة فريق واحد: من الكاش لو طازة، وإلا من المصدر (بحد أقصى)."""
    key = f"{competition_id}:{competitor_id}"
    entry = cache["teams"].get(key)
    if isinstance(entry, dict) and is_fresh(entry, now_iso):
        players = entry.get("players") or {}
        return {int(pid): value for pid, value in players.items() if isinstance(value, dict)}

    if budget[0] <= 0:
        if isinstance(entry, dict):
            players = entry.get("players") or {}
            return {int(pid): value for pid, value in players.items() if isinstance(value, dict)}
        return {}

    budget[0] -= 1
    tables: dict[str, list] | None = None
    for attempt in range(1, FETCH_TRIES + 1):
        # فاصل صغير بين الطلبات: 35 فريق ورا بعض بيرفع احتمال إن المصدر يرد []
        time.sleep(FETCH_PAUSE_SEC)
        try:
            tables = tables_of(competition_id, competitor_id)
            break
        except Exception as error:  # noqa: BLE001
            print(
                f"إحصائيات فريق {competitor_id} في {competition_id} فشلت "
                f"(محاولة {attempt}/{FETCH_TRIES}): {error}"
            )
            time.sleep(3 * attempt)

    if tables is None:
        # فشل كامل: بنسيب القيم القديمة من الكاش لو موجودة، وما بنكتبش كاش جديد
        if isinstance(entry, dict):
            players = entry.get("players") or {}
            return {int(pid): value for pid, value in players.items() if isinstance(value, dict)}
        return {}

    players = players_from_tables(tables)
    cache["teams"][key] = {
        "fetched_at": now_iso,
        "players": {str(pid): value for pid, value in players.items()},
    }
    print(f"إحصائيات فريق {competitor_id} في {competition_id}: {len(players)} لاعب")
    return players


# ---------------------------------------------------------------- الملفات


def scorer_files() -> list[pathlib.Path]:
    """كل ملف هدافين موجود — أي بطولة جديدة بتتاخد لوحدها."""
    return sorted(DATA_DIR.glob("scorers_*.json"))


def enrich_file(path: pathlib.Path, cache: dict, now_iso: str, budget: list[int], overrides: dict[int, dict]) -> dict:
    payload = read_json(path)
    if not isinstance(payload, dict):
        return {"players": 0}

    # ملفات البطولات اللي بيعملها collect_scorers_all.py بتيجي مُثرّاة أصلًا من جداول
    # البطولة نفسها (أهداف/تمريرات/تقييم/كروت/جزاءات) — إثراؤها هنا تاني بيضيع الطلب
    # وبيحوّل قيم صحيحة لـnull لو المصدر رد [] في اللحظة دي، فبنعدّيها.
    if payload.get("enriched_by") == "collect_scorers_all":
        count = len([e for e in payload.get("scorers") or [] if isinstance(e, dict)])
        print(f"{path.name}: ملف بطولة مُثرّى من collect_scorers_all — تخطي ({count} لاعب)")
        return {"players": count}

    competition = payload.get("competition") or {}
    competition_id = competition.get("id")
    scorers = [entry for entry in payload.get("scorers") or [] if isinstance(entry, dict)]
    if not isinstance(competition_id, int) or not scorers:
        print(f"{path.name}: مفيش بطولة أو مفيش هدافين — تخطي")
        return {"players": 0}

    # اسم اللاعب → id ورقم فريقه، من جدول هدافين البطولة نفسه (نفس المصدر).
    # نفس الجداول بتستخدم كخطة بديلة لو جدول فريق معيّن ما رجعش.
    by_name: dict[str, tuple[int, int | None]] = {}
    league_players: dict[int, dict] = {}
    try:
        league_tables = tables_of(competition_id)
        league_players = players_from_tables(league_tables)
        for row in league_tables.get("goals") or []:
            entity = row.get("entity") or {}
            name = (entity.get("name") or "").strip()
            player_id = entity.get("id")
            if name and isinstance(player_id, int):
                competitor = entity.get("competitorId")
                by_name[name] = (player_id, competitor if isinstance(competitor, int) else None)
    except Exception as error:  # noqa: BLE001
        print(f"{path.name}: جدول هدافين البطولة مش متاح ({error}) — بنكمل بالكاش")

    team_players: dict[int, dict[int, dict]] = {}
    coverage = {
        "players": len(scorers),
        "with_rating": 0,
        "with_penalties": 0,
        "with_cards": 0,
        "with_assists": 0,
    }
    for scorer in scorers:
        name = (scorer.get("name") or "").strip()
        player_id, competitor_id = by_name.get(name, (None, None))
        if player_id is None:
            player_id = scorer.get("player_id") if isinstance(scorer.get("player_id"), int) else None

        # الأول من جداول البطولة (أول 20 في كل إحصائية)، وبعدين جداول الفريق
        # بتغلب لو موجودة — عشان تغطي اللي بره قايمة البطولة (كروت مثلًا).
        stats: dict = dict(league_players.get(player_id) or {}) if player_id is not None else {}
        if player_id is not None and competitor_id is not None:
            if competitor_id not in team_players:
                team_players[competitor_id] = team_stats(cache, competition_id, competitor_id, now_iso, budget)
            stats.update({k: v for k, v in (team_players[competitor_id].get(player_id) or {}).items() if v is not None})

        # تجاوزات يدوية (من نفس المصدر) بتملا الناقص بس، وما تغلبش رقم من المصدر
        if player_id is not None:
            for key, value in (overrides.get(player_id) or {}).items():
                if stats.get(key) is None and value is not None:
                    stats[key] = value

        # القيم اللي المصدر مش بعتها للاعب ده بتتكتب null مش صفر
        scorer["player_id"] = player_id
        for field in ("penalty_goals", "penalty_missed", "rating", "yellow_cards", "red_cards", "assists"):
            value = stats.get(field)
            scorer[field] = value if value is not None else None
        scorer["matches_played"] = None

        if scorer["rating"] is not None:
            coverage["with_rating"] += 1
        if scorer["penalty_goals"] is not None or scorer["penalty_missed"] is not None:
            coverage["with_penalties"] += 1
        if scorer["yellow_cards"] is not None or scorer["red_cards"] is not None:
            coverage["with_cards"] += 1
        if scorer["assists"] is not None:
            coverage["with_assists"] += 1

    payload["stats_fields"] = FIELD_NOTES
    payload["stats_coverage"] = coverage
    payload["stats_updated_at"] = now_iso
    write_json(path, payload)
    return coverage


def apply_player_names() -> None:
    """v0.33.0: player_ar / channel_ar / competition_ar على ملفات docs/data المنشورة."""
    try:
        import player_names  # noqa: PLC0415 - scripts/player_names.py
        player_names.apply_all()
    except Exception as error:  # noqa: BLE001 - خطوة الأسماء مايوقفش عشانها الـrun
        print(f"player_names skipped: {error}")


def main() -> int:
    now_iso = cm.now_cairo().isoformat()
    cache = load_cache()
    overrides = load_overrides()
    budget = [MAX_TEAMS_PER_RUN]
    total = {"players": 0, "with_rating": 0, "with_penalties": 0, "with_cards": 0, "with_assists": 0}
    files = scorer_files()
    if not files:
        print("مفيش ملفات هدافين — مفيش حاجة تتعمل")
        return 0
    for path in files:
        coverage = enrich_file(path, cache, now_iso, budget, overrides)
        for key in total:
            total[key] += coverage.get(key, 0)
    write_json(CACHE_PATH, cache)
    print(
        "إحصائيات الهدافين: {players} لاعب | تقييم {rating} | جزاءات {penalties} | كروت {cards} | تمريرات {assists}".format(
            players=total["players"],
            rating=total["with_rating"],
            penalties=total["with_penalties"],
            cards=total["with_cards"],
            assists=total["with_assists"],
        )
    )
    apply_player_names()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
