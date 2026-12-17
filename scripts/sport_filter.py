#!/usr/bin/env python3
"""فلتر رياضي موحّد لكل أخبار Espi TV / سقولة.

الفكرة: الخبر يبقى رياضي لو فيه إشارة رياضية قوية:
  - كلمة مفتاحية رياضية قوية (عربي/إنجليزي)، أو
  - كلمتين خفيفتين على الأقل من قاموس الرياضة، أو
  - اسم فريق/بطولة معروف من بيانات المشروع، أو
  - مصدر رياضي متخصص موثوق ومفيش فيه مؤشر غير رياضي.

غير كده الخبر يتشال (سياسة/فن/مجتمع/إعلانات/بوستات فاضية).
"""

from __future__ import annotations

import hashlib
import json
import pathlib
import re
import unicodedata

DATA_DIR = pathlib.Path("docs/data")
DIACRITICS = re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed]")
WORD_RE = re.compile(r"[^\w\u0600-\u06ff ]+", re.U)

# كلمات رياضية قوية (مطبّعة: بدون همزات/تشكيل/تاء مربوطة)
STRONG_AR = (
    "مباراه", "مباريات", "دوري", "دورى", "كاس", "بطوله", "بطولات", "نهائي", "نهائى",
    "نصف نهائي", "ربع نهائي", "تصفيات", "منتخب", "منتخبات", "لاعب", "لاعبين", "لاعبه",
    "مدرب", "مدربين", "تشكيل", "تشكيله", "انتقال", "انتقالات", "ميركاتو", "صفقه",
    "صفقات", "تعاقد", "اعاره", "اصابه", "مصاب", "هداف", "هدافين", "كره القدم",
    "كوره القدم", "كره قدم", "مرمى", "حراسه", "ركله جزاء", "ضربه جزاء", "حكم",
    "ملعب", "استاد", "استاد", "نادي", "انديه", "فيفا", "يويفا", "كاف", "اولمبياد",
    "دوري ابطال", "كاس العالم", "يورو", "امم افريقيا", "سوبر", "كلاسيكو", "ديربي",
    "هاتريك", "صناعه اللعب", "رجل المباراه", "تشكيله اساسيه", "الاساسي", "بدلاء",
    "خطه", "خطه اللعب", "كرة السله", "كره السله", "كرة اليد", "كره اليد", "الكرة الطائرة",
    "المهنه", "اولمبي", "منتخب مصر", "المنتخب", "هدف عكسي", "في مرماه", "ركلات الترجيح",
    "راسيات", "صناعة الاهداف", "الهداف", "القمه", "قمة", "الحسم", "التتويج", "لقب",
    "درع", "شاره", "قميص", "اصابات", "التحكيم", "تقنيه الفار", "الفار",
    "لاعب الشهر", "مدربه", "المهاجم", "المهاجمين", "الجناح", "الظهير", "الوسط",
)

STRONG_EN = (
    "football", "soccer", "league", "cup", "tournament", "transfer", "signing",
    "signs", "loan", "coach", "player", "players", "club", "final", "semifinal",
    "penalty", "referee", "stadium", "injury", "injured", "derby", "lineup",
    "squad", "scorer", "assist", "kick-off", "kickoff", "match", "matches",
    "premier league", "la liga", "serie a", "bundesliga", "champions league",
    "world cup", "fifa", "uefa", "caf", "olympics", "basketball", "handball",
    "volleyball", "tennis", "boxing", "wwe", "ufc", "formula 1", "f1",
    "real madrid", "barcelona", "liverpool", "arsenal", "chelsea", "tottenham",
    "bayern", "juventus", "inter milan", "ac milan", "psg", "manchester united",
    "manchester city", "man utd", "man city", "atletico", "ahly", "zamalek",
)

WEAK_AR = (
    "هدف", "اهداف", "فوز", "خساره", "تعادل", "انتصار", "هزيمه", "نقطه", "نقاط",
    "جدول", "ترتيب", "اصابه", "ايقاف", "بطاقه", "خشنه", "انذار", "طرد", "استحواذ",
    "تسديد", "تسديدات", "تمريره", "تمريرات", "استاد", "جمهور", "مدرجات", "تذاكر",
    "قميص", "توقيع", "تجديد", "عرض", "مفاوضات", "شرط جزائي", "لقطه", "فيديو",
)
WEAK_EN = ("goal", "goals", "win", "wins", "draw", "draws", "score", "scores",
           "points", "table", "fixture", "fixtures", "round", "win", "beat")

NON_SPORT_AR = (
    "سياسه", "سياسي", "انتخابات", "رئيس", "رئيس الوزراء", "برلمان", "حكومه", "وزير",
    "قضاء", "محكمه", "جريمه", "قتل", "سرقه", "حادث", "وفاه", "جنازه", "اقتصاد",
    "اقتصادي", "تمويل", "بنك", "بورصه", "تداول", "اسعار", "تضخم", "عقار", "عقارات",
    "سينما", "فيلم", "مسلسل", "مسرحيه", "حفل", "مهرجان", "مطرب", "مغني", "مطربه",
    "فنانه", "ازياء", "موضه", "طقس", "الحراره", "الامطار", "فيروس", "صحه", "مستشفي",
    "تعليم", "مدرسه", "جامعه", "امتحان", "وظيفه", "توظيف", "هجره", "لاجئين", "حرب",
    "غزه", "اوكرانيا", "امريكا", "ترامب", "بوتين", "نتنياهو", "دبلوماسي", "سفاره",
    "مظاهره", "احتجاج", "ارهاب", "عسكري", "جيش", "شرطه", "نفط", "بترول", "غاز",
)
NON_SPORT_EN = ("election", "president", "parliament", "government", "minister",
                "war", "politics", "political", "economy", "stock", "stock market",
                "cinema", "movie", "film", "concert", "fashion", "weather", "health",
                "virus", "school", "university", "exam", "job", "crime", "murder",
                "accident", "refugee")

# مصادر متخصصة في الرياضة بس (تعتمد على المحتوى لو المصدر عام)
TRUSTED_SOURCES = (
    "كووورة", "يلا كورة", "في الجول", "سكاي سبورت عربي", "marca", "as",
    "espn", "sky sports", "fabrizio romano", "بي بي سي عربي", "الجزيرة نت",
)

# إشارات إعلانات/قنوات مش أخبار
AD_HINTS = (
    "اشترك", "اشتركوا", "تابعنا", "تابعونا", "تابعنا علي", "قناتنا", "رابط القناه",
    "للإعلانات", "للتوظيف", "انضم", "join", "subscribe", "follow us", "advert",
    "كود خصم", "خصم", "ربح", "مسابقه", "giveaway",
)

_INDEX_CACHE: dict | None = None


def _clean_arabic(text: str) -> str:
    text = DIACRITICS.sub("", text or "")
    return (text.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
                .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي"))


def norm(text: str | None) -> str:
    text = unicodedata.normalize("NFKD", _clean_arabic(text or ""))
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = WORD_RE.sub(" ", text)
    return re.sub(r"\s+", " ", text).strip().lower()


def _load_terms() -> tuple[set[str], set[str]]:
    """أسماء الفرق والبطولات من ملفات البيانات (لو موجودة)."""
    global _INDEX_CACHE
    if _INDEX_CACHE is not None:
        return _INDEX_CACHE["teams"], _INDEX_CACHE["comps"]
    teams: set[str] = set()
    comps: set[str] = set()

    def add(target: set[str], value: str | None, min_len: int = 4) -> None:
        key = norm(value)
        if key and len(key) >= min_len and key not in ("فريق", "الفريق", "المنتخب"):
            target.add(key)

    def scan_teams(node) -> None:
        if isinstance(node, dict):
            for key in ("team", "team_ar", "home", "home_ar", "away", "away_ar", "name", "name_ar", "team_name", "team_name_ar"):
                if isinstance(node.get(key), str):
                    add(teams, node[key], 4)
            for value in node.values():
                if isinstance(value, (dict, list)):
                    scan_teams(value)
        elif isinstance(node, list):
            for entry in node:
                if isinstance(entry, (dict, list)):
                    scan_teams(entry)

    def scan_comps(node) -> None:
        if isinstance(node, dict):
            if any(k in node for k in ("competition", "competition_ar", "league", "league_ar", "league_name", "competition_name")):
                for key in ("competition", "competition_ar", "league", "league_ar", "league_name", "league_name_ar", "competition_name", "name", "name_ar", "title", "title_ar"):
                    if isinstance(node.get(key), str):
                        add(comps, node[key], 5)
            for value in node.values():
                if isinstance(value, (dict, list)):
                    scan_comps(value)
        elif isinstance(node, list):
            for entry in node:
                if isinstance(entry, (dict, list)):
                    scan_comps(entry)

    for name, comp_mode in (("clubs.json", False), ("standings.json", True),
                            ("fixtures.json", True), ("fixtures_upcoming.json", True),
                            ("matches.json", True)):
        path = DATA_DIR / name
        if not path.exists():
            continue
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            continue
        if name == "clubs.json" and isinstance(payload, list):
            for club in payload:
                if isinstance(club, dict):
                    add(teams, club.get("name"), 4)
                    add(teams, club.get("name_ar"), 4)
        else:
            scan_teams(payload)
            if comp_mode:
                scan_comps(payload)
    _INDEX_CACHE = {"teams": teams, "comps": comps}
    return teams, comps


def _has_phrase(flat: str, phrase: str) -> bool:
    """العربي: substring على كلمة/عبارة مفصولة؛ الإنجليزي: حدود كلمة."""
    phrase = norm(phrase)
    if not phrase:
        return False
    if re.search(r"[a-z]", phrase):
        return re.search(rf"(?<![a-z]){re.escape(phrase)}(?![a-z])", flat) is not None
    return f" {phrase} " in f" {flat} " or phrase in flat


def _count_hits(flat: str, phrases) -> int:
    hits = 0
    for phrase in phrases:
        if phrase == "heart":
            continue
        if _has_phrase(flat, phrase):
            hits += 1
    return hits


def has_non_sport(flat: str) -> bool:
    return bool(_count_hits(flat, NON_SPORT_AR) or _count_hits(flat, NON_SPORT_EN))


def _team_hits(flat: str) -> int:
    teams, comps = _load_terms()
    padded = f" {flat} "
    count = 0
    for term in teams:
        if len(term) < 4:
            continue
        if f" {term} " in padded:
            count += 1
            if count >= 2:
                return count
    for term in comps:
        if len(term) < 5:
            continue
        if f" {term} " in padded:
            count += 1
            if count >= 2:
                return count
    return count


def is_trusted_source(source: str | None) -> bool:
    src = norm(source)
    if not src:
        return False
    return any(norm(name) in src for name in TRUSTED_SOURCES)


def sport_score(title: str = "", summary: str = "", full_text: str = "") -> int:
    flat = norm(f"{title} {summary} {(full_text or '')[:800]}")
    if not flat:
        return 0
    score = 0
    if _count_hits(flat, STRONG_AR) or _count_hits(flat, STRONG_EN):
        score += 3
    weak = _count_hits(flat, WEAK_AR) + _count_hits(flat, WEAK_EN)
    if weak >= 2:
        score += 2
    elif weak == 1:
        score += 1
    if _team_hits(flat) >= 1:
        score += 3
    if has_non_sport(flat):
        score -= 2
    return score


def is_sports(title: str = "", summary: str = "", full_text: str = "",
              source: str = "", trusted_source: bool | None = None) -> bool:
    flat = norm(f"{title} {summary} {(full_text or '')[:800]}")
    if not flat or len(flat) < 8:
        return False
    strong = bool(_count_hits(flat, STRONG_AR) or _count_hits(flat, STRONG_EN))
    weak = _count_hits(flat, WEAK_AR) + _count_hits(flat, WEAK_EN)
    team = _team_hits(flat) >= 1
    if strong or team:
        return True
    if weak >= 2:
        return True
    trusted = trusted_source if trusted_source is not None else is_trusted_source(source)
    if trusted and not has_non_sport(flat):
        return True
    return False


def primary_team(text: str = "") -> str:
    """أول اسم فريق/بطولة معروف في النص (للبصمة والتوحيد)."""
    flat = norm(text)
    if not flat:
        return ""
    teams, comps = _load_terms()
    padded = f" {flat} "
    matches = [term for term in teams if len(term) >= 4 and f" {term} " in padded]
    matches += [term for term in comps if len(term) >= 5 and f" {term} " in padded]
    if not matches:
        return ""
    matches.sort(key=len, reverse=True)
    return matches[0]


def fingerprint(title: str, team: str = "", day: str = "") -> str:
    """بصمة منع التكرار: العنوان المطبّع + الفريق + اليوم."""
    key_title = " ".join(norm(title).split()[:12])
    key_team = norm(team) if team else ""
    if not key_team and key_title:
        key_team = primary_team(key_title)
    raw = f"{key_title}|{key_team}|{(day or '')[:10]}"
    return hashlib.sha1(raw.encode("utf-8")).hexdigest()[:16]


def looks_like_news(text: str, min_chars: int = 40) -> bool:
    """هل النص ده خبر حقيقي ولا اسم/إعلان/رابط/تفاعل؟"""
    cleaned = re.sub(r"https?://\S+|t\.me/\S+|@\w+|#\S+", " ", text or "")
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    flat = norm(cleaned)
    if len(flat) < min_chars:
        return False
    words = [w for w in flat.split() if len(w) >= 2]
    if len(words) < 6:
        return False
    low = cleaned.lower()
    ad_hits = sum(1 for hint in AD_HINTS if hint in low or hint in flat)
    if ad_hits >= 1 and len(flat) < 120:
        return False
    alnum = sum(1 for ch in cleaned if ch.isalnum() or "\u0600" <= ch <= "\u06ff")
    if alnum < min_chars:
        return False
    return True


if __name__ == "__main__":
    import sys
    samples = sys.argv[1:]
    for sample in samples:
        print(is_sports(sample, source=""), "|", sample[:70])
