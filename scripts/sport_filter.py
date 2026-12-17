#!/usr/bin/env python3
"""فلتر الرياضة لمحرّك أخبار Espi TV / سقولا تي في.

القاعدة: الخبر يبقى لو رياضي فعلًا؛ والعنوان لازم يكون جملة خبرية واضحة:
  - كلمات الحرب/السياسة/الحوادث/القضاء/الدين/الإعلانات تُرفض على طول حتى لو فيه اسم فريق.
  - أسماء الفرق لوحدها لا تكفي ولا تعدّي خبر عام (لازم معاها كلمة رياضية).
  - المصادر الموثوقة رياضية فعلًا فقط (مفيش مصادر عامة زي بي بي سي عربي).
  - البوستات القصيرة/النتيجة اللحظية/الإعلانات/الأدوات مرفوضة.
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
LETTER_RE = re.compile(r"[A-Za-z\u0621-\u064a\u0660-\u0669\u0671-\u06d3]")
LIVE_TICK_RE = re.compile("^(?:.{0,10}\\s)?(?:نهايه|بدايه)\\s+(?:المباراه|الشوط|الوقت|المباره)(?:\\s|$)|^(?:.{0,10}\\s)?(?:هدف|جو+ل|الاو+ول)\\s+|^(?:.{0,10}\\s)?(?:احصائيات|احصائيه)\\s+(?:المباراه|المباره|المباريات)|^(?:.{0,10}\\s)?ركلات الترجيح(?:\\s|$)|^(?:.{0,10}\\s)?(?:goal|goal by|missed|red card|yellow card|penalty|assist|substitution|full time|full-time|half time|half-time|kick off|kick-off)\\b|\\d+\\s*[-–]\\s*\\d+\\s+(?:ضد|vs|v)\\b|^(?:.{0,10}\\s)?[^ ]+\\s+(?:ضد|vs|v)\\s+[^ ]+$|(?:^|\\s)د\\s*\\d+\\s*['’]|بطاقه\\s+(?:صفراء|حمراء)|^.{0,10}(?:goal|missed|red card)\\s*[—–-]", re.I)

MIN_TITLE_CHARS = 25
MIN_TITLE_WORDS = 4

# كلمات رياضية قوية (عربي)
STRONG_AR = ('مباراه', 'مباريات', 'دوري', 'دورى', 'كاس', 'بطوله', 'بطولات', 'نهائي', 'نهائى', 'نصف نهائي', 'ربع نهائي', 'تصفيات', 'منتخب', 'منتخبات', 'لاعب', 'لاعبين', 'لاعبه', 'مدرب', 'مدربين', 'تشكيل', 'تشكيله', 'انتقال', 'انتقالات', 'ميركاتو', 'صفقه', 'صفقات', 'تعاقد', 'اعاره', 'اصابه', 'مصاب', 'هداف', 'هدافين', 'كره القدم', 'كوره القدم', 'كره قدم', 'مرمى', 'حراسه', 'ركله جزاء', 'ضربه جزاء', 'حكم', 'ملعب', 'استاد', 'استاد', 'نادي', 'انديه', 'فيفا', 'يويفا', 'كاف', 'اولمبياد', 'دوري ابطال', 'كاس العالم', 'يورو', 'امم افريقيا', 'سوبر', 'كلاسيكو', 'ديربي', 'هاتريك', 'صناعه اللعب', 'رجل المباراه', 'تشكيله اساسيه', 'الاساسي', 'بدلاء', 'خطه', 'خطه اللعب', 'كرة السله', 'كره السله', 'كرة اليد', 'كره اليد', 'الكرة الطائرة', 'المهنه', 'اولمبي', 'منتخب مصر', 'المنتخب', 'هدف عكسي', 'في مرماه', 'ركلات الترجيح', 'راسيات', 'صناعة الاهداف', 'الهداف', 'القمه', 'قمة', 'الحسم', 'التتويج', 'لقب', 'درع', 'شاره', 'قميص', 'اصابات', 'التحكيم', 'تقنيه الفار', 'الفار', 'لاعب الشهر', 'مدربه', 'المهاجم', 'المهاجمين', 'الجناح', 'الظهير', 'الوسط')

STRONG_EN = ('football', 'soccer', 'league', 'cup', 'tournament', 'transfer', 'signing', 'signs', 'loan', 'coach', 'player', 'players', 'club', 'final', 'semifinal', 'penalty', 'referee', 'stadium', 'injury', 'injured', 'derby', 'lineup', 'squad', 'scorer', 'assist', 'kick-off', 'kickoff', 'match', 'matches', 'premier league', 'la liga', 'serie a', 'bundesliga', 'champions league', 'world cup', 'fifa', 'uefa', 'caf', 'olympics', 'basketball', 'handball', 'volleyball', 'tennis', 'boxing', 'wwe', 'ufc', 'formula 1', 'f1', 'real madrid', 'barcelona', 'liverpool', 'arsenal', 'chelsea', 'tottenham', 'bayern', 'juventus', 'inter milan', 'ac milan', 'psg', 'manchester united', 'manchester city', 'man utd', 'man city', 'atletico', 'ahly', 'zamalek')

WEAK_AR = ('هدف', 'اهداف', 'فوز', 'خساره', 'تعادل', 'انتصار', 'هزيمه', 'نقطه', 'نقاط', 'جدول', 'ترتيب', 'اصابه', 'ايقاف', 'بطاقه', 'خشنه', 'انذار', 'طرد', 'استحواذ', 'تسديد', 'تسديدات', 'تمريره', 'تمريرات', 'استاد', 'جمهور', 'مدرجات', 'تذاكر', 'قميص', 'توقيع', 'تجديد', 'عرض', 'مفاوضات', 'شرط جزائي', 'لقطه', 'فيديو')
WEAK_EN = ('goal', 'goals', 'win', 'wins', 'draw', 'draws', 'score', 'scores', 'points', 'table', 'fixture', 'fixtures', 'round', 'win', 'beat')

# كلمات غير رياضية عامة (تساعد في رفض الخبر إلا لو فيه إشارة رياضية قوية)
NON_SPORT_AR = ('سياسه', 'سياسي', 'انتخابات', 'رئيس', 'رئيس الوزراء', 'برلمان', 'حكومه', 'وزير', 'قضاء', 'محكمه', 'جريمه', 'قتل', 'سرقه', 'حادث', 'وفاه', 'جنازه', 'اقتصاد', 'اقتصادي', 'تمويل', 'بنك', 'بورصه', 'تداول', 'اسعار', 'تضخم', 'عقار', 'عقارات', 'سينما', 'فيلم', 'مسلسل', 'مسرحيه', 'حفل', 'مهرجان', 'مطرب', 'مغني', 'مطربه', 'فنانه', 'ازياء', 'موضه', 'طقس', 'الحراره', 'الامطار', 'فيروس', 'صحه', 'مستشفي', 'تعليم', 'مدرسه', 'جامعه', 'امتحان', 'وظيفه', 'توظيف', 'هجره', 'لاجئين', 'حرب', 'غزه', 'اوكرانيا', 'امريكا', 'ترامب', 'بوتين', 'نتنياهو', 'دبلوماسي', 'سفاره', 'مظاهره', 'احتجاج', 'ارهاب', 'عسكري', 'جيش', 'شرطه', 'نفط', 'بترول', 'غاز')
NON_SPORT_EN = ('election', 'president', 'parliament', 'government', 'minister', 'war', 'politics', 'political', 'economy', 'stock', 'stock market', 'cinema', 'movie', 'film', 'concert', 'fashion', 'weather', 'health', 'virus', 'school', 'university', 'exam', 'job', 'crime', 'murder', 'accident', 'refugee')

# كلمات ممنوعة تمامًا (حرب/سياسة/حوادث/دين/إعلانات) — ترفض الخبر حتى لو رياضي
HARD_BLOCK_AR = ('حرب', 'قصف', 'صاروخ', 'صواريخ', 'مقذوف', 'غاره', 'غارات', 'اشتباك', 'اعتداء', 'عدوان', 'تفجير', 'انفجار', 'ارهابي', 'ارهاب', 'اسرى', 'طائره حربيه', 'طائره امريكيه', 'طائره تزويد', 'طائرات حربيه', 'سقوط طائره', 'حفظ السلام', 'الحشد الشعبي', 'كتائب', 'اعتصام', 'مظاهره', 'احتجاج', 'ضحايا', 'قتلى', 'قتيل', 'مقتل', 'جرائم قتل', 'الخارجيه', 'وزاره الخارجيه', 'رئيس الوزراء', 'رئاسه الوزراء', 'البرلمان', 'مجلس النواب', 'مجلس الوزراء', 'الحكومه', 'وزير', 'سياسه', 'سياسي', 'الحمايه المؤقته', 'اللجوء', 'اللاجئين', 'تاشيره', 'الجنسيه', 'مجلس التعاون', 'ترامب', 'بوتين', 'ماكرون', 'باشينيان', 'نتنياهو', 'واشنطن', 'مسؤول امريكي', 'حادث امني', 'انتشار امني', 'وضع امني', 'حريق', 'حرائق', 'كهرباء', 'فصل الكهرباء', 'طعنه', 'آله حاده', 'اله حاده', 'محكمه', 'النيابه', 'الداخليه', 'الشرطه', 'مصرع', 'تصادم', 'انقلاب سياره', 'حادث سير', 'حادث مروري', 'دهس', 'غرق', 'ناقله نفط', 'ناقله بحريه', 'انهيار عقار', 'عقار', 'القانون', 'تعويض العامل', 'التامينات', 'معاش', 'ابن عثيمين', 'فتوى', 'فتاوى', 'الافتاء', 'مفتي', 'رحمه الله عليه', 'اذكار', 'حصن المسلم', 'حديث نبوي', 'السنه النبويه', 'صلاه', 'دعاء', 'قرآن', 'قران', 'تلاوه', 'قناه خاصه', 'قناه رسميه', 'تم افتتاح قناه', 'افتتاح قناه', 'قناتنا', 'قناه التليجرام', 'قناه تلجرام', 'قناه واتساب', 'رابط القناه', 'اشترك', 'اشتركوا', 'تابعونا', 'تابعنا', 'انضم الي', 'انضم لقناه', 'للإعلانات', 'للإعلان', 'اعلان تجاري', 'اعلان مدفوع', 'مساحه اعلانيه', 'pinned a photo', 'pinned message', 'pin a photo', 'في اي عام شجعت', 'ماهي اجمل ذكري', 'ماهي اسوا ذكري', 'هل ترغب باللعب', 'ما رايك', 'شاركنا', 'جاوب', 'اختر الافضل')
HARD_BLOCK_EN = ('war', 'wars', 'airstrike', 'airstrikes', 'missile', 'missiles', 'shelling', 'artillery', 'ceasefire', 'cease-fire', 'troops', 'military', 'army', 'drone', 'drones', 'peacekeeper', 'peacekeepers', 'bombing', 'explosion', 'killed', 'death toll', 'casualties', 'foreign ministry', 'foreign affairs', 'parliament', 'government', 'minister', 'politics', 'political', 'house fire', 'car fire', 'wildfire', 'blaze', 'fire broke out', 'electricity', 'power cut', 'stabbing', 'stabbed', 'court ruling', 'court case', 'supreme court', 'family court', 'criminal court', 'judge', 'verdict', 'police', 'accident', 'car crash', 'plane crash', 'crash killed', 'murder', 'fatwa', 'sermon', 'preacher', 'pinned a photo', 'pinned message', 'subscribe', 'join our channel', 'our channel', 'advertisement', 'sponsored', 'promo', 'giveaway', 'discount code')

# مصادر متخصصة في الرياضة بس (تعتمد على المحتوى لو المصدر عام)
TRUSTED_SOURCES = (
    "كووورة", "يلا كورة", "في الجول", "سكاي سبورت عربي", "marca",
    "as", "espn", "sky sports", "fabrizio romano", "الجزيرة نت",
)

# إشارات إعلانات/قنوات مش أخبار
AD_HINTS = ('اشترك', 'اشتركوا', 'تابعنا', 'تابعونا', 'تابعنا علي', 'قناتنا', 'رابط القناه', 'للإعلانات', 'للتوظيف', 'انضم', 'join', 'subscribe', 'follow us', 'advert', 'كود خصم', 'خصم', 'ربح', 'مسابقه', 'giveaway') + (
    "pinned a photo", "pinned message", "pin a photo", "advent calendar", "تم افتتاح قناه",
    "قناه خاصه", "قناتنا", "رابط القناه", "انضم لقناه", "ادخل القناه",
    "من اجلكم", "تابعوا القناه",
)

_INDEX_CACHE: dict | None = None


def _clean_arabic(text: str) -> str:
    text = DIACRITICS.sub("", text or "")
    return (text.replace("\u0640", "")
                .replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
                .replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و")
                .replace("ئ", "ي"))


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


def has_hard_block(flat: str) -> bool:
    """كلمات حرب/سياسة/حوادث/دين/إعلانات — ترفض الخبر فورًا."""
    if _count_hits(flat, HARD_BLOCK_AR) or _count_hits(flat, HARD_BLOCK_EN):
        return True
    normed = _clean_arabic(flat or "")
    return bool(re.search(r"(?:ابن\s*عثيمين|رحمه\s*الله\s*عليه|حفظ\s*السلام|فصل\s*الكهرباء|الحمايه\s*المؤقته)", normed))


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
    return any(_has_phrase(src, name) for name in TRUSTED_SOURCES)


def looks_like_news(text: str, min_chars: int = MIN_TITLE_CHARS) -> bool:
    """هل العنوان جملة خبرية فعلًا (مش نتيجة لحظية/إعلان/بوست قصير)؟"""
    raw = text or ""
    stripped = raw.strip()
    if not stripped or stripped.endswith((":", "：", "…")):
        return False
    flat = norm(raw)
    if len(flat) < min_chars:
        return False
    if len(re.sub(r"[^\w\s]", "", raw).split()) < MIN_TITLE_WORDS:
        return False
    letters = len(LETTER_RE.findall(raw))
    if letters < max(18, min_chars - 5):
        return False
    if LIVE_TICK_RE.search(flat):
        return False
    low = raw.lower()
    if "pinned a photo" in low or "pinned message" in low:
        return False
    # إعلانات/دعوات قنوات/اشتراك
    ad_hits = sum(1 for hint in AD_HINTS if _has_phrase(flat, hint))
    if ad_hits >= 1:
        return False
    # كمية الرموز/الإيموجي أكبر من النص نفسه
    letters_all = len(LETTER_RE.findall(raw))
    if letters_all < 12:
        return False
    return True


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
    teams = _team_hits(flat)
    if teams >= 1:
        # الفريق لوحده ما يعديش؛ لازم معاه إشارة رياضية
        score += 3 if (weak >= 1 or _count_hits(flat, STRONG_AR) or _count_hits(flat, STRONG_EN)) else 0
    if has_non_sport(flat):
        score -= 2
    return score


def is_sports(title: str = "", summary: str = "", full_text: str = "",
              source: str = "", trusted_source: bool | None = None) -> bool:
    raw_title = (title or "").strip()
    if not looks_like_news(raw_title):
        return False
    flat = norm(f"{raw_title} {summary} {(full_text or '')[:800]}")
    if has_hard_block(flat):
        return False
    strong = bool(_count_hits(flat, STRONG_AR) or _count_hits(flat, STRONG_EN))
    weak = _count_hits(flat, WEAK_AR) + _count_hits(flat, WEAK_EN)
    team = _team_hits(flat) >= 1
    trusted = trusted_source if trusted_source is not None else is_trusted_source(source)
    if has_non_sport(flat):
        # كلمة غير رياضية: لازم إشارة رياضية قوية مع فريق أو مصدر رياضي متخصص
        if not (strong and (team or trusted)):
            return False
    if strong:
        return True
    if team and weak >= 1:
        return True
    if weak >= 2:
        return True
    if trusted:
        return True
    return False


def primary_team(text: str = "") -> str:
    """أول اسم فريق/بطولة معروف في النص (للبتصميم والتصنيف)."""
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
    """بصمة لمنع التكرار: العنوان المطبّع + الفريق + اليوم."""
    key_title = " ".join(norm(title).split()[:12])
    key_team = norm(team) if team else ""
    if not key_team and key_title:
        key_team = primary_team(key_title)
    raw = f"{key_title}|{key_team}|{(day or '')[:10]}"
    return hashlib.sha1(raw.encode("utf-8")).hexdigest()[:16]


if __name__ == "__main__":
    import sys
    samples = sys.argv[1:]
    for sample in samples:
        print(is_sports(sample, source=""), "|", sample[:70])
