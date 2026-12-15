#!/usr/bin/env python3
"""تعريب أسماء اللاعبين والقنوات والبطولات في ملفات docs/data.

ليه الملف ده: صاحب المشروع طلب إن كروت المباريات والهدافين والاسيست تطلع عربي
بالكامل، من غير ترجمة حرفية لأسماء اللاعبين.

الملفات اللي بيلمسها (وبس):
  docs/data/scorers_*.json     → player_ar لكل هداف
  docs/data/matches.json       → player_ar جوه goals[] + channel_ar
  docs/data/game_details.json  → player_ar و assist_ar جوه goals[] لكل ماتش
  docs/data/fixtures.json      → player_ar جوه goals[] + channel_ar + مراجعة competition_ar
  docs/data/standings.json     → مراجعة competition_ar لكل جدول
  docs/data/names_report.json  → تقرير: كام اسم اتعرّب، وكام واحد فضل null وليه

قواعد:
  - الاسم العربي لازم يكون هو المتعارف عليه في المصادر العربية، مش نقل حرفي للحروف.
    المصادر اللي اتأكدت منها: filgoal، btolat، youm7، kooora، 365Scores العربي،
    koraplus، jadwallive، winwin، goal.com عربي، الموقع الرسمي للنادي الأهلي،
    fotmob عربي، elwatannews.
  - أي اسم مش متأكد منه → null. مفيش تخمين، زي scripts/team_names.py بالحرف.
  - القناة الأصلية (channel) بتفضل زي ما هي، وchannel_ar بيتضاف جنبها.
  - كل الدوال idempotent: تشغيلها تاني بنفس الملفات مش بيغيّر حاجة.
"""

from __future__ import annotations

import datetime as dt
import json
import pathlib
import re
import sys
import unicodedata

ROOT = pathlib.Path(__file__).resolve().parents[1]
DATA_DIR = ROOT / "docs" / "data"

CAIRO = dt.timezone(dt.timedelta(hours=2))

ARABIC_RE = re.compile(r"[\u0600-\u06FF]")
LATIN_RE = re.compile(r"[A-Za-z]")
INVISIBLE_RE = re.compile(r"[\u200b-\u200f\u202a-\u202e\u2066-\u2069\ufeff]")
SPACES_RE = re.compile(r"\s+")
NUMBER_RE = re.compile(r"\d+")
PLAYER_NAMES_AR: dict[str, str | None] = {
    # ---- الدوري المصري (filgoal / youm7 / 365Scores العربي / بطولات / الموقع الرسمي للأهلي)
    "Mahmoud Mamdouh": "محمود ممدوح",
    "Salah Mohsen": "صلاح محسن",
    "Hossam Hassan": "حسام حسن",
    "Idrissa Thiam": "إدريسا ثيام",
    "Mawuli Wayo": "ماولي وايو",
    "Mostafa Ziko": "مصطفى زيكو",
    "Ahmed Sayed Zizo": "أحمد سيد زيزو",
    "Ahmed Yasser Rayan": "أحمد ياسر ريان",
    "Achraf Bencharki": "أشرف بن شرقي",
    "Ahmed Atef": "أحمد عاطف",
    "Ahmed Bahbah": "أحمد بحبح",
    "Chico Banza": "شيكو بانزا",
    "Hossam Ghanem": "حسام غانم",
    "Islam Mohareb": "إسلام محارب",
    "Mohamed Reda Bobo": "محمد رضا بوبو",
    "Ali Mahmoud": "علي محمود",
    "Mohamed Eid": "محمد عيد",
    "Ahmed Hamed Shousha": "أحمد شوشة",
    "Karim Hafez": "كريم حافظ",
    "Mostafa Fathi": "مصطفى فتحي",
    "Emam Ashour": "إمام عاشور",
    "Mohamed Hany": "محمد هاني",
    "Yasser Ibrahim": "ياسر إبراهيم",
    "Taher Mohamed Taher": "طاهر محمد طاهر",
    "Mahmoud Salah": "محمود صلاح",
    "Aqtay Abdallah": "أقطاي عبد الله",
    "Ahmed Kouka": "أحمد نبيل كوكا",
    "Rached Arfaoui": "رشاد العرفاوي",
    "Fathy Gamal": None,
    # ---- الدوري الإسباني (365Scores العربي / Goal / كووورة / winwin)
    "Raphinha": "رافينيا",
    "Kylian Mbappe": "كيليان مبابي",
    "Yassir Zabiri": "ياسر الزبيري",
    "Lamine Yamal": "لامين يامال",
    "Fermín López": "فيرمين لوبيز",
    "Ante Budimir": "أنتي بوديمير",
    "Roberto Fernández": "روبرتو فيرنانديز",
    "Alex Grimaldo": "أليخاندرو جريمالدو",
    "Adrián Niño": "أدريان نينيو",
    "Álex Baena": "أليكس باينا",
    "Pierre Aubameyang": "بيير إيمريك أوباميانغ",
    "Sergio Camello": "سيرجيو كاميلو",
    "Lucas Boyé": "لوكاس بوييه",
    "Luka Sučić": "لوكا سوسيتش",
    "Fer Niño": "فيرناندو نينو",
    "Carlos Espí": "كارلوس إسبي",
    "Ángel Pérez": None,
    "Toni Martinez": "توني مارتينيز",
    "Mariano Díaz": "ماريانو دياز",
    "Álex Berenguer": "أليكس بيرنجير",
    "Vinicius Júnior": "فينيسيوس جونيور",
    "Arda Güler": "أردا جولر",
    "Jude Bellingham": "جود بيلينجهام",
    "Bernardo Silva": "برناردو سيلفا",
    "Eduardo Camavinga": "إدواردو كامافينجا",
    "Antonio Rüdiger": "أنطونيو روديجر",
    "Aymeric Laporte": "إيميريك لابورت",
    "Federico Valverde": "فيديريكو فالفيردي",
    "Dean Huijsen": "دين هايسن",
    "Darío Osorio": "داريو أوسوريو",
    # ---- الدوري الإنجليزي (365Scores العربي / مواقع إنجليزية عربية)
    "Erling Haaland": "إيرلينج هالاند",
    "Nicolas Jackson": "نيكولاس جاكسون",
    "Dominic Calvert-Lewin": "دومينيك كالفيرت لوين",
    "Alexander Isak": "ألكسندر إيزاك",
    "Thierno Barry": "تيرنو باري",
    "Oliver McBurnie": "أوليفر مكبورني",
    "Alysson": "أليسون",
    "Evanilson": "إيفانيلسون",
    "Marcus Tavernier": "ماركوس تافيرنييه",
    "Morgan Rogers": "مورجان روجرز",
    "Harvey Barnes": "هارفي بارنز",
    "Bryan Mbeumo": "بريان مبيومو",
    "Jean Philippe Mateta": "جان فيليب ماتيتا",
    "João Pedro": "جواو بيدرو",
    "Keane Lewis Potter": "كين لويس بوتر",
    "Matheus Cunha": "ماتيوس كونيا",
    "Callum Wilson": "كالوم ويلسون",
    "Bruno Fernandes": "برونو فيرنانديز",
    "Jack Rudoni": "جاك رودوني",
    "Luke Shaw": "لوك شو",
    "Kristoffer Ajer": "كريستوفر آير",
    "Kevin Schade": "كيفن شادي",
    "Mason Mount": "ماسون ماونت",
    "Marcus Rashford": "ماركوس راشفورد",
    "Diogo Dalot": "ديوغو دالوت",
    "Declan Rice": "ديكلان رايس",
    "Martin Odegaard": "مارتن أوديجارد",
    "Viktor Gyökeres": "فيكتور جيوكيريش",
    "Joshua Zirkzee": "جوشوا زيركزي",
    "Brajan Gruda": "برايان جرودا",
    "Ridle Baku": "ريدل باكو",
    "Malick Thiaw": "مالك ثياو",
    "Anthony Elanga": "أنتوني إيلانجا",
    "Michael Kayode": "مايكل كايودي",
    "Dango Ouattara": "دانجو واتارا",
    "Myles Lewis-Skelly": "مايلز لويس سكيلي",
    "Yan Diomande": "يان ديوماندي",
}


# ------------------------------------------------------------------ أدوات


def read_json(path: pathlib.Path) -> object:
    return json.loads(path.read_text(encoding="utf-8"))


def write_json(path: pathlib.Path, payload: object) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    print(f"wrote {path}")


def clean(text: object) -> str | None:
    """تنضيف النص: شيل العلامات الخفية (LRM/RLM) وبسّط المسافات."""
    if not isinstance(text, str):
        return None
    value = unicodedata.normalize("NFC", INVISIBLE_RE.sub("", text))
    value = SPACES_RE.sub(" ", value).strip()
    return value or None


_PLAYER_LOOKUP: dict[str, str] = {
    name.strip().lower(): arabic
    for name, arabic in PLAYER_NAMES_AR.items()
    if arabic
}
_PLAYER_NULLS = {name.strip().lower() for name, arabic in PLAYER_NAMES_AR.items() if not arabic}


def player_name_ar(name: object) -> str | None:
    """الاسم العربي المتعارف عليه، أو None لو مش متأكدين منه."""
    key = clean(name)
    if not key:
        return None
    return _PLAYER_LOOKUP.get(key.lower())


# ------------------------------------------------------------------ القنوات

# (نمط، الاسم العربي المتعارف عليه). الرقم وHD بيتمسكوا من النص الأصلي.
_BROADCASTERS: list[tuple[str, str]] = [
    (r"be\s*-?\s*in|beinsport|بى\s*ان\s*سبورت|بي\s*ان\s*سبورت|بين\s*سبورت|بينسبورت", "بي إن سبورت"),
    (r"\bon\s*sport|on\s*sports|ontv|اون\s*سبورت|أون\s*سبورت", "أون سبورت"),
    (r"\bmbc\b|إم\s*بي\s*سي|ام\s*بي\s*سي", "إم بي سي"),
    (r"\bssc\b|اس\s*اس\s*سي|إس\s*إس\s*سي", "إس إس سي"),
    (r"شاهد|shahid", "شاهد"),
    (r"ثمانية|ثامنية|thmanyah|thmanya", "ثمانية"),
    (r"دبي\s*الرياضية|dubai\s*sports?", "دبي الرياضية"),
    (r"أبو\s*ظبي\s*الرياضية|ابو\s*ظبي\s*الرياضية|ad\s*sports?", "أبو ظبي الرياضية"),
    (r"الكأس|alkass", "الكأس"),
    (r"النيل\s*للرياضة|nile\s*sport", "النيل للرياضة"),
    (r"القناة\s*الأولى|القناة\s*الاولى", "القناة الأولى"),
]
_BROADCASTER_RES = [(re.compile(pattern, re.I), name) for pattern, name in _BROADCASTERS]


def channel_name_ar(channel: object) -> str | None:
    """الاسم العربي للقناة. الرقم وHD بيفضلوا زي ما المصدر كتبهم، والاسم الأصلي مبيتغيّرش."""
    text = clean(channel)
    if not text:
        return None

    for pattern, name in _BROADCASTER_RES:
        if not pattern.search(text):
            continue
        # إم بي سي أكشن غير إم بي سي العادية، وأون سبورت ماكس غير أون سبورت
        if name == "إم بي سي" and re.search(r"action|أكشن|اكشن", text, re.I):
            name = "إم بي سي أكشن"
        if name == "أون سبورت" and re.search(r"max|ماكس", text, re.I):
            name = "أون سبورت ماكس"
        number = NUMBER_RE.search(text)
        parts = [name]
        if number:
            parts.append(number.group(0))
        # "1HD" و"H D" و"HD" كلهم يعني HD
        if "hd" in text.lower():
            parts.append("HD")
        return " ".join(parts)

    # عربي أصلاً ومفيهوش لاتيني: بنسيبه زي ما هو
    if ARABIC_RE.search(text) and not LATIN_RE.search(text):
        return text
    return None


# ------------------------------------------------------------------ اللاعبين


def _apply_goal(goal: object, stats: dict[str, int]) -> None:
    """player_ar (وassist_ar لو فيه اسيست) لجول واحد."""
    if not isinstance(goal, dict):
        return
    if goal.get("player"):
        stats["goal_entries"] += 1
        goal["player_ar"] = player_name_ar(goal.get("player"))
        stats["_names"].add(clean(goal.get("player")) or "")
    if goal.get("assist"):
        stats["assist_entries"] += 1
        goal["assist_ar"] = player_name_ar(goal.get("assist"))
        stats["_names"].add(clean(goal.get("assist")) or "")


def _apply_goals(goals: object, stats: dict[str, int]) -> None:
    for goal in goals or []:
        _apply_goal(goal, stats)


def apply_scorers(data_dir: pathlib.Path, stats: dict) -> None:
    for path in sorted(data_dir.glob("scorers_*.json")):
        payload = read_json(path)
        if not isinstance(payload, dict):
            continue
        changed = 0
        for scorer in payload.get("scorers") or []:
            if not isinstance(scorer, dict) or not scorer.get("name"):
                continue
            stats["scorer_rows"] += 1
            stats["_names"].add(clean(scorer.get("name")) or "")
            arabic = player_name_ar(scorer.get("name"))
            scorer["player_ar"] = arabic
            if arabic:
                changed += 1
        write_json(path, payload)
        print(f"scorers: {path.name} — {changed}/{len(payload.get('scorers') or [])} عربي")


def apply_matches(data_dir: pathlib.Path, stats: dict) -> None:
    path = data_dir / "matches.json"
    if not path.exists():
        print("matches.json مش موجود — تخطي")
        return
    cards = read_json(path)
    if not isinstance(cards, list):
        return
    for card in cards:
        if not isinstance(card, dict):
            continue
        _apply_goals(card.get("goals"), stats)
        channel = clean(card.get("channel"))
        if channel:
            stats["_channels"].add(channel)
            card["channel_ar"] = channel_name_ar(channel)
        channels = card.get("channels")
        if isinstance(channels, list) and channels:
            card["channels_ar"] = [channel_name_ar(entry) for entry in channels]
            for entry in channels:
                if clean(entry):
                    stats["_channels"].add(clean(entry))
    write_json(path, cards)


def apply_game_details(data_dir: pathlib.Path, stats: dict) -> None:
    path = data_dir / "game_details.json"
    if not path.exists():
        print("game_details.json مش موجود — تخطي")
        return
    payload = read_json(path)
    if not isinstance(payload, dict):
        return
    games = payload.get("games")
    entries = games.values() if isinstance(games, dict) else games or []
    for game in entries:
        if isinstance(game, dict):
            _apply_goals(game.get("goals"), stats)
    write_json(path, payload)


def _competition_ar(competition_id: object, name: object) -> str | None:
    try:
        from team_names import competition_name_ar  # noqa: PLC0415
    except Exception as error:  # noqa: BLE001
        print(f"team_names مش متاح: {error}")
        return None
    return competition_name_ar(competition_id, name if isinstance(name, str) else None)


def applies_to_competition(table: dict) -> bool:
    arabic = clean(table.get("competition_ar"))
    return bool(arabic and ARABIC_RE.search(arabic) and not LATIN_RE.search(arabic))


def apply_fixtures(data_dir: pathlib.Path, stats: dict) -> None:
    path = data_dir / "fixtures.json"
    if not path.exists():
        print("fixtures.json مش موجود — تخطي")
        return
    payload = read_json(path)
    if not isinstance(payload, dict):
        return
    for match in payload.get("matches") or []:
        if not isinstance(match, dict):
            continue
        _apply_goals(match.get("goals"), stats)
        channel = clean(match.get("channel"))
        if channel:
            stats["_channels"].add(channel)
            match["channel_ar"] = channel_name_ar(channel)
        elif "channel" in match:
            match["channel_ar"] = None
        stats["fixture_competitions"] += 1
        if applies_to_competition(match):
            continue
        filled = _competition_ar(match.get("competition_id"), match.get("competition"))
        if filled:
            match["competition_ar"] = filled
            stats["competitions_filled"] += 1
    write_json(path, payload)


def apply_standings(data_dir: pathlib.Path, stats: dict) -> None:
    path = data_dir / "standings.json"
    if not path.exists():
        print("standings.json مش موجود — تخطي")
        return
    tables = read_json(path)
    if not isinstance(tables, list):
        return
    changed = 0
    for table in tables:
        if not isinstance(table, dict):
            continue
        stats["tables"] += 1
        if applies_to_competition(table):
            continue
        filled = _competition_ar(table.get("competition_id"), table.get("competition"))
        if filled:
            table["competition_ar"] = filled
            changed += 1
    write_json(path, tables)
    print(f"standings: {changed} بطولة اتكمّل اسمها العربي")


# ------------------------------------------------------------------ main


def apply_all(data_dir: pathlib.Path | None = None) -> dict:
    """بيعرّب الملفات كلها ويرجع التقرير. مأمون على التشغيل المتكرر."""
    directory = pathlib.Path(data_dir) if data_dir else DATA_DIR
    stats: dict = {
        "scorer_rows": 0,
        "goal_entries": 0,
        "assist_entries": 0,
        "tables": 0,
        "fixture_competitions": 0,
        "competitions_filled": 0,
        "_names": set(),
        "_channels": set(),
    }

    apply_scorers(directory, stats)
    apply_matches(directory, stats)
    apply_game_details(directory, stats)
    apply_fixtures(directory, stats)
    apply_standings(directory, stats)

    names = {name for name in stats["_names"] if name}
    arabized = sorted(name for name in names if player_name_ar(name))
    unknown = sorted(name for name in names if not player_name_ar(name))
    channels = {channel for channel in stats["_channels"] if channel}
    channels_ar = {channel: channel_name_ar(channel) for channel in sorted(channels)}
    channels_missing = [channel for channel, arabic in channels_ar.items() if not arabic]

    report = {
        "updated_at": dt.datetime.now(CAIRO).isoformat(),
        "source": "scripts/player_names.py",
        "note": (
            "أسماء اللاعبين من مصادر عربية (filgoal / btolat / youm7 / kooora / "
            "365Scores العربي / koraplus / jadwallive / winwin / goal عربي / الموقع الرسمي للأهلي). "
            "أي اسم مش متأكدين منه = null، مفيش ترجمة حرفية."
        ),
        "players": {
            "distinct": len(names),
            "arabized": len(arabized),
            "unknown": unknown,
            "scorer_rows": stats["scorer_rows"],
            "goal_entries": stats["goal_entries"],
            "assist_entries": stats["assist_entries"],
        },
        "channels": {
            "distinct": len(channels_ar),
            "arabized": len(channels_ar) - len(channels_missing),
            "unknown": channels_missing,
            "map": {channel: arabic for channel, arabic in channels_ar.items() if arabic},
        },
        "competitions": {
            "standings_tables": stats["tables"],
            "filled_from_ids": stats["competitions_filled"],
        },
    }
    if directory.exists():
        write_json(directory / "names_report.json", report)

    print(
        f"لاعبين: {len(arabized)}/{len(names)} اتعرّبوا "
        f"(صفوف هدافين {stats['scorer_rows']}، أهداف {stats['goal_entries']}، "
        f"اسيست {stats['assist_entries']})"
    )
    print(f"قنوات: {len(channels_ar) - len(channels_missing)}/{len(channels_ar)} عربية")
    if unknown:
        print(f"أسماء فضلت null ({len(unknown)}): " + "، ".join(unknown[:12]))
    return report


def main() -> int:
    apply_all()
    return 0


if __name__ == "__main__":
    sys.exit(main())
