#!/usr/bin/env python3
"""
تحليلات المباريات الجاية — ملف match_previews.json.

لكل مباراة جاية في الـ٤٨ ساعة الجاية:
  - فورمة الفريقين (من عمود form في standings.json، ولو مش موجود من آخر نتايجهم)
  - آخر ٥ مواجهات مباشرة بينهم (من h2h.json ونتايج الفريقين)
  - الغيابات (إصابات/إيقاف من الأخبار المرتبطة بكل فريق)
  - توقع بسيط بنِسَب فوز/تعادل/خسارة من الفورمة + نقاط الترتيب

التوقع موسوم بوضوح إنه **تقدير آلي مش حقيقة** ولا نصيحة مراهنات، وطريقة
حسبته مكتوبة مع كل مباراة.

التشغيل: python scripts/build_match_previews.py [--hours 48]
"""

from __future__ import annotations

import argparse
import datetime as dt
import json
import pathlib
import re
import sys
import unicodedata

DATA_DIR = pathlib.Path("docs/data")
OUT_FILE = DATA_DIR / "match_previews.json"
REPORT_FILE = DATA_DIR / "match_previews_report.json"
TZ = dt.timezone(dt.timedelta(hours=2))     # توقيت القاهرة
DEFAULT_HOURS = 48
MAX_H2H = 5
ABSENCE_LIMIT = 3

PREDICTION_NOTE_AR = (
    "تقدير آلي مبني على فورمة آخر ٥ مباريات ونقاط كل فريق في جدول بطولته، "
    "مش حقيقة ولا نتيجة مؤكدة ولا نصيحة مراهنات — بيتغير مع كل تحديث بيانات."
)


# ------------------------------------------------------------------ أدوات عامة

def norm(text: str | None) -> str:
    text = unicodedata.normalize("NFKD", text or "")
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = (text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
                .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و")
                .replace("ئ", "ي"))
    text = re.sub(r"[^\w\s]", " ", text, flags=re.UNICODE)
    return re.sub(r"\s+", " ", text).strip().lower()


def load(name: str):
    path = DATA_DIR / name
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError, UnicodeDecodeError):
        return None


def parse_iso(value: str | None) -> dt.datetime | None:
    if not value:
        return None
    try:
        parsed = dt.datetime.fromisoformat(str(value).replace("Z", "+00:00"))
    except ValueError:
        return None
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=TZ)
    return parsed


def write_json(path: pathlib.Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")


# ------------------------------------------------------------------ التحميلات

def load_fixtures() -> tuple[list[dict], str]:
    fixtures: dict[str, dict] = {}
    for name in ("fixtures_upcoming.json", "fixtures.json"):
        payload = load(name)
        if not isinstance(payload, dict):
            continue
        for match in payload.get("matches") or []:
            if not isinstance(match, dict):
                continue
            key = str(match.get("game_id") or f"{match.get('home')}|{match.get('away')}|{match.get('kickoff')}")
            fixtures.setdefault(key, match)
    return list(fixtures.values()), ("fixtures_upcoming.json + fixtures.json" if fixtures else "none")


def load_standings() -> dict[str, dict]:
    """competition_ar -> {norm(team) : row}"""
    payload = load("standings.json") or {}
    competitions = payload.get("competitions") if isinstance(payload, dict) else payload
    index: dict[str, dict] = {}
    for competition in competitions or []:
        if not isinstance(competition, dict):
            continue
        if not competition.get("is_current_season", True):
            continue
        table: dict[str, dict] = {}
        for row in competition.get("rows") or []:
            for key in (row.get("team_ar"), row.get("team")):
                if key:
                    table[norm(key)] = row
        if table:
            index[norm(competition.get("competition_ar")) or norm(competition.get("competition"))] = table
            index.setdefault(norm(competition.get("competition")), table)
    return index


def load_history() -> list[dict]:
    """كل النتايج المتاحة (نتايج قريبة/تفاصيل/مواجهات) موحّدة في شكل واحد."""
    rows: list[dict] = []
    seen: set[str] = set()

    def add(match: dict) -> None:
        if not isinstance(match, dict):
            return
        home = match.get("home_ar") or match.get("home")
        away = match.get("away_ar") or match.get("away")
        home_score = match.get("home_score")
        away_score = match.get("away_score")
        if not home or not away or home_score is None or away_score is None:
            return
        key = str(match.get("game_id") or f"{home}|{away}|{match.get('kickoff')}")
        if key in seen:
            return
        seen.add(key)
        rows.append(
            {
                "game_id": match.get("game_id"),
                "home": home,
                "away": away,
                "home_norm": norm(home),
                "away_norm": norm(away),
                "home_score": int(home_score),
                "away_score": int(away_score),
                "kickoff": match.get("kickoff") or match.get("date") or "",
                "competition_ar": match.get("competition_ar") or match.get("competition"),
                "round": match.get("round") or match.get("stage"),
            }
        )

    for name in ("h2h.json", "results_recent.json", "results_details.json"):
        payload = load(name)
        if payload is None:
            continue
        candidates: list = []
        if isinstance(payload, list):
            candidates = payload
        elif isinstance(payload, dict):
            for field in ("matches", "results", "items", "h2h"):
                value = payload.get(field)
                if isinstance(value, list):
                    candidates.extend(value)
            if not candidates:      # ملف مفهرس بمفتاح المباراة
                for value in payload.values():
                    if isinstance(value, list):
                        candidates.extend(value)
                    elif isinstance(value, dict):
                        for inner in value.values():
                            if isinstance(inner, list):
                                candidates.extend(inner)
                            elif isinstance(inner, dict) and inner.get("home_score") is not None:
                                candidates.append(inner)
        for match in candidates:
            add(match)
    return rows


def news_by_team() -> dict[str, list[dict]]:
    payload = load("news_by_team.json") or {}
    teams = payload.get("teams") if isinstance(payload, dict) else None
    if not isinstance(teams, dict):
        return {}
    return {norm(team): items for team, items in teams.items() if isinstance(items, list)}


# ------------------------------------------------------------------ الحسابات

def form_from_text(rows: list[dict]) -> str:
    """آخر فورمة كسلسلة WWDLW (الأقدم أولًا زي ما المصدر بيديها)."""
    for row in rows:
        form = (row.get("form") or "").strip().upper()
        if form:
            return form[-5:]
    return ""


def form_from_results(team_norm: str, history: list[dict], limit: int = 5) -> str:
    played = [row for row in history if team_norm in (row["home_norm"], row["away_norm"])]
    played.sort(key=lambda row: row["kickoff"], reverse=True)
    letters: list[str] = []
    for row in played[:limit]:
        if row["home_norm"] == team_norm:
            mine, theirs = row["home_score"], row["away_score"]
        else:
            mine, theirs = row["away_score"], row["home_score"]
        letters.append("W" if mine > theirs else "D" if mine == theirs else "L")
    return "".join(reversed(letters))


def form_points(form: str) -> int:
    return sum(3 if ch == "W" else 1 if ch == "D" else 0 for ch in form)


def team_strength(rows: list[dict], history: list[dict], team_norm: str) -> dict:
    form = form_from_text(rows) or form_from_results(team_norm, history)
    row = rows[0] if rows else {}
    played = row.get("played") or 0
    points = row.get("points")
    ppg = (points / played) if (points is not None and played) else None
    return {
        "team": row.get("team_ar") or row.get("team"),
        "team_en": row.get("team"),
        "position": row.get("position"),
        "played": played or None,
        "points": points,
        "points_per_game": round(ppg, 2) if ppg is not None else None,
        "form": form or None,
        "form_points": form_points(form) if form else None,
        "logo": row.get("logo_url"),
        "source": "standings.json" if row else "results",
    }


def predict(home: dict, away: dict, has_standings: bool) -> dict:
    """توقع بسيط: مزيج من متوسط النقاط/مباراة وقوة الفورمة + ميزة أرض الملعب."""
    def base(side: dict) -> float:
        ppg = side.get("points_per_game")
        form = side.get("form_points")
        score = 0.0
        if ppg is not None:
            score += min(ppg, 3.0) * 0.6
        if form is not None:
            score += (form / 15.0) * 3.0 * 0.4
        if ppg is None and form is None:
            score = 1.2
        return score

    home_score = base(home) + 0.25          # ميزة أرض الملعب
    away_score = base(away)
    draw_share = 0.26 if abs(home_score - away_score) < 0.5 else 0.18
    total = home_score + away_score
    if total <= 0:
        home_share, away_share = 0.4, 0.4
    else:
        home_share = home_score / total * (1 - draw_share)
        away_share = away_score / total * (1 - draw_share)
    total_pct = home_share + draw_share + away_share
    result = {
        "home_win_pct": round(home_share / total_pct * 100),
        "draw_pct": round(draw_share / total_pct * 100),
        "away_win_pct": round(away_share / total_pct * 100),
        "basis": (
            "متوسط النقاط لكل مباراة + نقاط الفورمة (آخر ٥) + ميزة أرض الملعب"
            if has_standings
            else "الفورمة من آخر النتايج بس (مفيش جدول للبطولة دي)"
        ),
    }
    result["label_ar"] = "تقدير آلي — مش حقيقة"
    result["note_ar"] = PREDICTION_NOTE_AR
    favourite = max(
        (("home", result["home_win_pct"]), ("draw", result["draw_pct"]), ("away", result["away_win_pct"])),
        key=lambda pair: pair[1],
    )[0]
    result["favourite"] = favourite
    return result


def head_to_head(history: list[dict], home_norm: str, away_norm: str) -> list[dict]:
    meetings = [
        row for row in history
        if {row["home_norm"], row["away_norm"]} == {home_norm, away_norm}
    ]
    meetings.sort(key=lambda row: row["kickoff"], reverse=True)
    return [
        {
            "date": row["kickoff"][:10] if row["kickoff"] else None,
            "home": row["home"],
            "away": row["away"],
            "score": f"{row['home_score']}-{row['away_score']}",
            "competition": row["competition_ar"],
            "round": row["round"],
        }
        for row in meetings[:MAX_H2H]
    ]


def absences(team_norm: str, news: dict[str, list[dict]]) -> list[dict]:
    found: list[dict] = []
    for key, items in news.items():
        if key != team_norm and key not in team_norm and team_norm not in key:
            continue
        for item in items:
            if item.get("category") != "إصابة":
                continue
            found.append(
                {
                    "title": (item.get("title") or "")[:160],
                    "source": item.get("source"),
                    "link": item.get("link"),
                    "published_at": item.get("published_at"),
                }
            )
            if len(found) >= ABSENCE_LIMIT:
                return found
    return found


def main() -> int:
    parser = argparse.ArgumentParser(description="Saqoula TV match previews")
    parser.add_argument("--hours", type=int, default=DEFAULT_HOURS)
    args = parser.parse_args()

    now = dt.datetime.now(dt.timezone.utc)
    horizon = now + dt.timedelta(hours=args.hours)
    fixtures, fixtures_source = load_fixtures()
    standings = load_standings()
    history = load_history()
    news = news_by_team()

    previews: list[dict] = []
    skipped_no_time = 0
    for match in fixtures:
        kickoff = parse_iso(match.get("kickoff"))
        if kickoff is None:
            skipped_no_time += 1
            continue
        if not (now - dt.timedelta(minutes=30) <= kickoff <= horizon):
            continue
        status = (match.get("status") or "").lower()
        if status and status not in {"scheduled", "notstarted", "not_started", "upcoming", ""}:
            continue
        home_name = match.get("home_ar") or match.get("home") or ""
        away_name = match.get("away_ar") or match.get("away") or ""
        if not home_name or not away_name:
            continue
        competition_key = norm(match.get("competition_ar")) or norm(match.get("competition"))
        table = standings.get(competition_key) or {}
        home_rows = [table[norm(home_name)]] if norm(home_name) in table else []
        away_rows = [table[norm(away_name)]] if norm(away_name) in table else []
        if not home_rows:
            home_rows = [row for key, row in table.items() if key and key in norm(home_name)]
        if not away_rows:
            away_rows = [row for key, row in table.items() if key and key in norm(away_name)]

        home = team_strength(home_rows, history, norm(home_name))
        away = team_strength(away_rows, history, norm(away_name))
        home["logo"] = home.get("logo") or match.get("home_logo")
        away["logo"] = away.get("logo") or match.get("away_logo")

        previews.append(
            {
                "game_id": match.get("game_id"),
                "competition": match.get("competition"),
                "competition_ar": match.get("competition_ar"),
                "kickoff": kickoff.astimezone(TZ).isoformat(timespec="seconds"),
                "status": match.get("status"),
                "home": home_name,
                "away": away_name,
                "home_logo": home.get("logo"),
                "away_logo": away.get("logo"),
                "channel": match.get("channel") or match.get("channel_ar"),
                "venue_ar": match.get("venue_ar") or match.get("venue"),
                "form_home": home.get("form"),
                "form_away": away.get("form"),
                "table": {"home": {k: home.get(k) for k in ("position", "points", "played", "points_per_game")},
                          "away": {k: away.get(k) for k in ("position", "points", "played", "points_per_game")}},
                "head_to_head": head_to_head(history, norm(home_name), norm(away_name)),
                "absences": {"home": absences(norm(home_name), news),
                             "away": absences(norm(away_name), news)},
                "prediction": predict(home, away, has_standings=bool(home_rows or away_rows)),
            }
        )

    previews.sort(key=lambda row: row["kickoff"])
    payload = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": args.hours,
        "fixtures_source": fixtures_source,
        "count": len(previews),
        "note_ar": PREDICTION_NOTE_AR,
        "matches": previews,
    }
    write_json(OUT_FILE, payload)

    with_form = sum(1 for row in previews if row["form_home"] and row["form_away"])
    with_h2h = sum(1 for row in previews if row["head_to_head"])
    with_absences = sum(1 for row in previews if row["absences"]["home"] or row["absences"]["away"])
    with_table = sum(1 for row in previews if row["table"]["home"]["points"] is not None
                     and row["table"]["away"]["points"] is not None)
    report = {
        "updated_at": now.astimezone(TZ).isoformat(timespec="seconds"),
        "window_hours": args.hours,
        "fixtures_read": len(fixtures),
        "fixtures_without_time": skipped_no_time,
        "previews": len(previews),
        "with_both_forms": with_form,
        "with_both_tables": with_table,
        "with_head_to_head": with_h2h,
        "with_absences": with_absences,
        "history_matches_available": len(history),
        "news_teams_available": len(news),
        "fixtures_source": fixtures_source,
    }
    write_json(REPORT_FILE, report)
    print(
        f"previews: {len(previews)} مباراة في {args.hours} ساعة — "
        f"فورمة {with_form} · جدول {with_table} · مواجهات {with_h2h} · غيابات {with_absences}"
    )
    if previews:
        sample = previews[0]
        print(
            f"  مثال: {sample['home']} × {sample['away']} — "
            f"{sample['prediction']['home_win_pct']}%/{sample['prediction']['draw_pct']}%/"
            f"{sample['prediction']['away_win_pct']}%"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
