#!/usr/bin/env python3
"""خطوة التعريب: أسماء الفرق بالعربي + شعارات الأندية + صور الهدافين.

بتشتغل بعد التجميع (scripts/collect_matches.py) وبتزوّد على الملفات اللي اتكتبت:

  - docs/data/matches.json       → home_name_ar و away_name_ar لكل كارت.
  - docs/data/team_<club>.json   → home_name_ar و away_name_ar لكل مباراة.
  - docs/data/scorers_<club>.json → player_image لكل هداف (أو null).
  - docs/data/clubs.json         → [{name, name_ar, logo_url, competition}].

قواعد:
  - أي اسم مش في scripts/team_names.py بيتكتب null — ممنوع التخمين أو الترجمة الحرفية.
  - أي شعار أو صورة مش راجعة HTTP 200 و content-type صورة بيتكتب null.
  - الروابط بتتبني من الـid بس (CDN بتاع 365scores)، ومفيش أي رابط مخترع.
  - clubs.json فيه فرق البطولات التلاتة (جداول الترتيب) + أي منافس ظاهر فعلاً
    في matches.json أو team_<club>.json — من غير حشو مباريات ودية أو بطولات تانية.
"""

from __future__ import annotations

import json
import pathlib
import sys
import urllib.error
import urllib.request

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_matches as cm  # noqa: E402  — نفس مجلد scripts/
from team_names import competition_name_ar, team_name_ar  # noqa: E402

DATA_DIR = pathlib.Path("docs/data")
IMAGE_ROOT = "https://imagecache.365scores.com/image/upload/v8"
IMAGE_TIMEOUT = 20

# ---------------------------------------------------------------- ملفات


def read_json(path: pathlib.Path) -> object:
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


# ---------------------------------------------------------------- صور


def competitor_logo_url(competitor_id: object) -> str | None:
    """رابط شعار النادي من CDN المصدر — بالـid اللي المصدر بيرجعه بس."""
    if not isinstance(competitor_id, int) or isinstance(competitor_id, bool) or competitor_id <= 0:
        return None
    return f"{IMAGE_ROOT}/Competitors/{competitor_id}"


def athlete_photo_url(athlete_id: object) -> str | None:
    if not isinstance(athlete_id, int) or isinstance(athlete_id, bool) or athlete_id <= 0:
        return None
    return f"{IMAGE_ROOT}/Athletes/{athlete_id}"


def image_is_live(url: str, timeout: int = IMAGE_TIMEOUT) -> bool:
    """HTTP 200 + content-type صورة. HEAD الأول، وGET لو HEAD اترفض."""
    headers = {"User-Agent": cm.UA, "Accept": "image/*,*/*;q=0.8"}
    for method in ("HEAD", "GET"):
        try:
            request = urllib.request.Request(url, method=method, headers=headers)
            with urllib.request.urlopen(request, timeout=timeout) as response:
                status = getattr(response, "status", None) or response.getcode()
                content_type = (response.headers.get("Content-Type") or "").lower()
                if status == 200 and content_type.startswith("image/"):
                    return True
                print(f"image rejected {url}: {status} {content_type or 'no content-type'}")
                return False
        except urllib.error.HTTPError as error:
            if method == "HEAD":
                print(f"HEAD {error.code} on {url} — بنجرب GET")
                continue
            print(f"image check failed {url}: HTTP {error.code}")
            return False
        except Exception as error:  # noqa: BLE001
            print(f"image check error {url}: {error}")
            if method == "HEAD":
                continue
            return False
    return False


_VERIFIED: dict[str, bool] = {}


def verified(url: str | None) -> str | None:
    """بيرجع الرابط لو شغال فعلاً (200 + صورة)، وإلا None."""
    if not url:
        return None
    if url not in _VERIFIED:
        _VERIFIED[url] = image_is_live(url)
    return url if _VERIFIED[url] else None


# ---------------------------------------------------------------- أسماء المباريات


def add_name_ar(entry: object) -> tuple[int, int]:
    """بيضيف home_name_ar/away_name_ar لعنصر مباراة. بيرجع (اللي اتعرّب، الإجمالي)."""
    if not isinstance(entry, dict) or "home" not in entry or "away" not in entry:
        return 0, 0
    entry["home_name_ar"] = team_name_ar(entry.get("home"))
    entry["away_name_ar"] = team_name_ar(entry.get("away"))
    done = sum(1 for key in ("home_name_ar", "away_name_ar") if entry.get(key))
    return done, 2


def match_entries(payload: object) -> list[dict]:
    """كل عناصر المباريات في كارت matches.json أو في ملف team_<club>.json."""
    entries: list[dict] = []
    items = payload if isinstance(payload, list) else [payload]
    for item in items:
        if not isinstance(item, dict):
            continue
        if "home" in item and "away" in item:
            entries.append(item)
        if isinstance(item.get("current_or_next"), dict):
            entries.append(item["current_or_next"])
        for key in ("next_matches", "last_matches"):
            entries.extend(entry for entry in item.get(key) or [] if isinstance(entry, dict))
    return entries


def displayed_names() -> set[str]:
    """أسماء الفرق اللي بتظهر فعلاً في الملفات اللي التطبيق بيقراها."""
    names: set[str] = set()
    paths = [DATA_DIR / "matches.json"] + [
        DATA_DIR / f"team_{club['club_id']}.json" for club in cm.CLUBS
    ]
    for path in paths:
        if not path.exists():
            continue
        for entry in match_entries(read_json(path)):
            for key in ("home", "away"):
                name = (entry.get(key) or "").strip()
                if name:
                    names.add(name)
    return names


def enrich_matches() -> tuple[int, int]:
    path = DATA_DIR / "matches.json"
    if not path.exists():
        print("matches.json مش موجود — تخطي")
        return 0, 0
    cards = read_json(path)
    done = total = 0
    for card in cards if isinstance(cards, list) else []:
        added, counted = add_name_ar(card)
        done += added
        total += counted
    write_json(path, cards)
    return done, total


def enrich_teams() -> tuple[int, int]:
    done = total = 0
    for club in cm.CLUBS:
        path = DATA_DIR / f"team_{club['club_id']}.json"
        if not path.exists():
            print(f"{path.name} مش موجود — تخطي")
            continue
        team = read_json(path)
        if isinstance(team, dict):
            entries: list[object] = []
            if isinstance(team.get("current_or_next"), dict):
                entries.append(team["current_or_next"])
            for key in ("next_matches", "last_matches"):
                entries.extend(team.get(key) or [])
            for entry in entries:
                added, counted = add_name_ar(entry)
                done += added
                total += counted
        write_json(path, team)
    return done, total


# ---------------------------------------------------------------- الهدافين


def athlete_ids(competition_id: int) -> dict[str, int]:
    """اسم الهداف → رقم اللاعب في المصدر (نفس جدول الهدافين اللي التجميع بيقراه)."""
    try:
        payload = cm.api_get(cm.STATS_URL, {"competitions": competition_id})
    except Exception as error:  # noqa: BLE001
        print(f"365scores stats failed for competition {competition_id}: {error}")
        return {}
    stats = payload.get("stats") or {}
    tables = (stats.get("athletesStats") or {}).get("tables") or []
    goals = next(
        (table for table in tables if (table.get("name") or "").strip().lower() == "goals"),
        None,
    )
    index: dict[str, int] = {}
    for row in (goals or {}).get("rows") or []:
        entity = row.get("entity") or {}
        name = (entity.get("name") or "").strip()
        athlete_id = entity.get("id")
        if name and isinstance(athlete_id, int):
            index[name] = athlete_id
    return index


def enrich_scorers() -> tuple[int, int]:
    images = total = 0
    for club in cm.CLUBS:
        path = DATA_DIR / f"scorers_{club['club_id']}.json"
        if not path.exists():
            print(f"{path.name} مش موجود — تخطي")
            continue
        payload = read_json(path)
        if not isinstance(payload, dict):
            continue
        index = athlete_ids(club["competition_id"])
        for scorer in payload.get("scorers") or []:
            if not isinstance(scorer, dict):
                continue
            total += 1
            name = (scorer.get("name") or "").strip()
            scorer["player_image"] = verified(athlete_photo_url(index.get(name)))
            if scorer["player_image"]:
                images += 1
        write_json(path, payload)
    return images, total


# ---------------------------------------------------------------- شعارات الأندية


def league_clubs(seen: dict[int, dict]) -> None:
    """كل فرق البطولات التلاتة من جداول الترتيب: id + اسم + بطولة."""
    for club in cm.CLUBS:
        table = cm.competition_standings(club["competition_id"])
        if not table:
            print(f"جدول {club['competition_id']} مش متاح — بنكمل بغيره")
            continue
        competition = competition_name_ar(club["competition_id"], table.get("displayName"))
        for row in table.get("rows") or []:
            competitor = row.get("competitor") or {}
            competitor_id = competitor.get("id")
            name = (competitor.get("name") or "").strip()
            if not name or not isinstance(competitor_id, int):
                continue
            seen.setdefault(
                competitor_id, {"name": name, "competition": competition, "from_league": True}
            )


def opponent_clubs(seen: dict[int, dict]) -> None:
    """منافسين ظاهرين في مباريات التلاتة (زي أندية الكأس الأفريقية أو الكأس المحلية)."""
    for club in cm.CLUBS:
        for path, label in ((cm.RESULTS_URL, "results"), (cm.FIXTURES_URL, "fixtures")):
            for game in cm.club_games(path, club["competitor_id"], label):
                competition = competition_name_ar(
                    game.get("competitionId"), game.get("competitionDisplayName")
                )
                for side in ("home", "away"):
                    competitor = cm.competitor_of(game, side)
                    competitor_id = competitor.get("id")
                    name = (competitor.get("name") or "").strip()
                    if not name or not isinstance(competitor_id, int):
                        continue
                    seen.setdefault(
                        competitor_id,
                        {"name": name, "competition": competition, "from_league": False},
                    )


def build_clubs() -> tuple[int, int]:
    seen: dict[int, dict] = {}
    league_clubs(seen)
    opponent_clubs(seen)

    order = [club["competitor_id"] for club in cm.CLUBS]
    for club in cm.CLUBS:
        seen.setdefault(
            club["competitor_id"],
            {
                "name": club["en_name"],
                "competition": competition_name_ar(club["competition_id"]),
                "from_league": True,
            },
        )

    # فرق الجداول كلها مفيدة، لكن منافسين من بره الجدول بندخلهم بس لو ظاهرين فعلاً
    # في البيانات المنشورة — من غير حشو ودّي أو بطولات مش بتتعراض.
    shown = displayed_names()
    rivals = sorted(
        (
            cid
            for cid, info in seen.items()
            if cid not in order and (info.get("from_league") or info["name"] in shown)
        ),
        key=lambda cid: ((seen[cid]["competition"] or ""), seen[cid]["name"]),
    )
    dropped = len(seen) - len(order) - len(rivals)
    if dropped:
        print(f"clubs: {dropped} نادي من بره الجدول مش ظاهر في البيانات — اتشال")

    clubs: list[dict] = []
    logos = 0
    for competitor_id in order + rivals:
        info = seen[competitor_id]
        logo = verified(competitor_logo_url(competitor_id))
        if logo:
            logos += 1
        clubs.append(
            {
                "name": info["name"],
                "name_ar": team_name_ar(info["name"]),
                "logo_url": logo,
                "competition": info["competition"],
            }
        )
    write_json(DATA_DIR / "clubs.json", clubs)
    return logos, len(clubs)


# ---------------------------------------------------------------- main


def main() -> int:
    print(f"تعريب: {cm.now_cairo().isoformat()}")
    matches_done, matches_total = enrich_matches()
    teams_done, teams_total = enrich_teams()
    images, scorers_total = enrich_scorers()
    logos, clubs_total = build_clubs()
    print(
        f"أسماء اتعرّبت: {matches_done + teams_done} من {matches_total + teams_total} "
        f"(matches {matches_done}/{matches_total}، teams {teams_done}/{teams_total})"
    )
    print(f"صور لاعبين: {images} من {scorers_total}")
    print(f"شعارات: {logos} من {clubs_total}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
