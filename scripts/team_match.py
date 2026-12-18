#!/usr/bin/env python3
"""مطابقة أسماء الفرق بين المصادر (365scores / FotMob / ESPN).

الهدف: نعرف إن «Al Ahly» عند فوتموب هي «Al Ahly» عند 365scores، من غير تخمين.
القواعد:
  - التطبيع بيشيل التشكيل والتطويل وحروف الجر الزايدة (fc / cf / sc / club …)،
    وبيوحّد الألف والهمزات في العربي والاكسنت في اللاتيني.
  - alias صريح لأشهر الأندية بس (اللي أسماؤها مختلفة فعلاً: Man Utd / Manchester
    United)، ومفيش alias للأسماء الملتبسة (Al Ahli السعودي مش Al Ahly المصري).
  - المطابقة النهائية بتحصل في find_match: نفس اليوم + الفريقين + مرشح واحد بس.
    لو أكتر من مرشح → مفيش مطابقة (الغلط أسوأ من مفيش بيانات).
"""

from __future__ import annotations

import difflib
import re
import unicodedata

DIACRITICS_RE = re.compile(r"[\u064B-\u0652\u0670]")

# كلمات مش بتفرّق فريق عن فريق
STOPWORDS = {
    "fc",
    "cf",
    "sc",
    "ac",
    "afc",
    "ssc",
    "cd",
    "ca",
    "cs",
    "sk",
    "fk",
    "if",
    "bk",
    "club",
    "football",
    "futbol",
    "calcio",
    "the",
    "deportivo",
}

# أشهر الأندية اللي اسمها مختلف بين المصادر — مفتاح = الشكل المطبَّع، قيمة = الاسم القانوني
ALIASES = {
    "al ahly": "ahly",
    "al-ahly": "ahly",
    "ahly": "ahly",
    "al ahly cairo": "ahly",
    "ahly cairo": "ahly",
    "zamalek": "zamalek",
    "zamalek sc": "zamalek",
    "pyramids": "pyramids",
    "pyramids fc": "pyramids",
    "real madrid": "real madrid",
    "real madrid cf": "real madrid",
    "barcelona": "barcelona",
    "barca": "barcelona",
    "atletico madrid": "atletico madrid",
    "atletico de madrid": "atletico madrid",
    "atl madrid": "atletico madrid",
    "manchester united": "man united",
    "manchester utd": "man united",
    "man united": "man united",
    "man utd": "man united",
    "manchester city": "man city",
    "man city": "man city",
    "tottenham hotspur": "tottenham",
    "tottenham": "tottenham",
    "spurs": "tottenham",
    "nottingham forest": "nottm forest",
    "nottm forest": "nottm forest",
    "brighton and hove albion": "brighton",
    "brighton & hove albion": "brighton",
    "brighton": "brighton",
    "wolverhampton wanderers": "wolves",
    "wolves": "wolves",
    "newcastle united": "newcastle",
    "newcastle": "newcastle",
    "west ham united": "west ham",
    "west ham": "west ham",
    "leeds united": "leeds",
    "leeds": "leeds",
    "paris saint germain": "psg",
    "paris saint-germain": "psg",
    "psg": "psg",
    "bayern munich": "bayern",
    "bayern munchen": "bayern",
    "bayern": "bayern",
    "borussia dortmund": "dortmund",
    "dortmund": "dortmund",
    "internazionale": "inter",
    "inter milan": "inter",
    "inter": "inter",
    "juventus": "juventus",
    "juve": "juventus",
    "ac milan": "milan",
    "milan": "milan",
    "as roma": "roma",
    "roma": "roma",
    "ssc napoli": "napoli",
    "napoli": "napoli",
    "real betis": "betis",
    "betis": "betis",
    "athletic bilbao": "athletic club",
    "athletic club": "athletic club",
    "celta vigo": "celta vigo",
    "celta": "celta vigo",
    "al hilal": "hilal",
    "al-hilal": "hilal",
    "hilal": "hilal",
    "al nassr": "nassr",
    "al-nassr": "nassr",
    "nassr": "nassr",
    "al ittihad": "ittihad",
    "al-ittihad": "ittihad",
    "ittihad": "ittihad",
    "estrella roja": "crvena zvezda",
    "crvena zvezda": "crvena zvezda",
}


def norm(value: str | None) -> str:
    """تطبيع الاسم: حروف صغيرة، من غير تشكيل/اكسنت، ومسافات واحدة."""
    text = (value or "").strip()
    if not text:
        return ""
    text = re.sub(r"\u0640+", "", text)
    text = DIACRITICS_RE.sub("", text)
    for old, new in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ى", "ي"), ("ة", "ه")):
        text = text.replace(old, new)
    text = unicodedata.normalize("NFKD", text)
    text = "".join(ch for ch in text if not unicodedata.combining(ch))
    text = text.lower().replace("&", " and ")
    text = re.sub(r"[^\w\u0600-\u06ff]+", " ", text)
    return re.sub(r"\s+", " ", text).strip()


def tokens(name: str) -> list[str]:
    return [tok for tok in norm(name).split() if tok and tok not in STOPWORDS]


def key(name: str | None) -> str:
    """المفتاح القانوني للاسم: alias لو موجود، وإلا الكلمات المهمة مرتبة."""
    flat = norm(name)
    if not flat:
        return ""
    if flat in ALIASES:
        return ALIASES[flat]
    parts = tokens(flat)
    if not parts:
        return flat
    joined = " ".join(parts)
    if joined in ALIASES:
        return ALIASES[joined]
    # «Al X» و«El X» شكلين لنفس الاسم (بس من غير ما نلمس الاسم الأصلي)
    if len(parts) > 1 and parts[0] in ("al", "el"):
        without = " ".join(parts[1:])
        if without in ALIASES:
            return ALIASES[without]
        return without
    return joined


def similar(a: str, b: str) -> bool:
    """تشابه قوي للأسماء اللي فيها اختلاف إملائي بسيط — مش بديل عن المطابقة."""
    if not a or not b:
        return False
    if a == b:
        return True
    if len(a) < 5 or len(b) < 5:
        return False
    return difflib.SequenceMatcher(None, a, b).ratio() >= 0.9


def same_team(left: str | None, right: str | None) -> bool:
    """هل الاسمان لنفس الفريق؟ (مفتاح متساوي أو تشابه قوي جدًا)"""
    a, b = key(left), key(right)
    if not a or not b:
        return False
    if a == b:
        return True
    return similar(a, b)


def find_match(entry: dict, candidates: list[dict], home_field: str, away_field: str,
               candidate_home: str, candidate_away: str) -> tuple[dict | None, str]:
    """المباراة المطابقة من قائمة مرشحين (نفس اليوم).

    بترجع (المرشح أو None، سبب) — والسبب بيتكتب في التقرير عشان يتراجع.
    ممنوع التخمين: لو أكتر من مرشح مطابق بنرجع None.
    """
    home = entry.get(home_field) or entry.get("home")
    away = entry.get(away_field) or entry.get("away")
    hits = []
    for candidate in candidates:
        c_home = candidate.get(candidate_home)
        c_away = candidate.get(candidate_away)
        if same_team(home, c_home) and same_team(away, c_away):
            hits.append(candidate)
        elif same_team(home, c_away) and same_team(away, c_home):
            # المصدرين مش متفقين مين صاحب الأرض — بنسجلها بس مش بنطابقها
            return None, "اهدا-وضيوف متعاكسين"
    if not hits:
        return None, "مفيش اسم مطابق"
    if len(hits) > 1:
        return None, f"{len(hits)} مرشحين مطابقين"
    return hits[0], "ok"


# ---------------------------------------------------------------- مطابقة مرنة للمباريات (ESPN ↔ الباقي)
CLUB_STOP = {
    "fc", "cf", "sc", "ac", "afc", "ssc", "cd", "ca", "cs", "sk", "fk", "if", "bk",
    "club", "football", "futbol", "calcio", "the", "de", "du", "et",
}

CLUB_ALIASES = {
    "al faysaly": "faisaly", "faysaly": "faisaly", "al faisaly": "faisaly", "faisaly": "faisaly",
    "al taawoun": "taawoun", "taawoun": "taawoun",
    "sv elversberg": "elversberg", "sv 07 elversberg": "elversberg", "elversberg": "elversberg",
    "hamburg sv": "hamburg", "hamburger sv": "hamburg", "hamburg": "hamburg",
    "afc bournemouth": "bournemouth", "bournemouth": "bournemouth",
    "coventry city": "coventry", "coventry": "coventry",
    "club africain": "club africain", "club africain tunis": "club africain",
    "maghreb as de fes": "maghreb fes", "maghreb fes": "maghreb fes",
    "horoya": "horoya", "horoya ac": "horoya",
    "as far": "as far rabat", "as far rabat": "as far rabat",
    "azam fc": "azam", "azam": "azam",
    "brighton and hove albion": "brighton", "brighton": "brighton",
    "ipswich town": "ipswich", "ipswich": "ipswich",
    "sc freiburg": "freiburg", "freiburg": "freiburg",
    "vfb stuttgart": "stuttgart", "stuttgart": "stuttgart",
    "colombe sportiv du dja et lobo": "colombe", "colombe": "colombe",
    "orlando pirates": "orlando pirates",
    "1 fc union berlin": "union berlin", "union berlin": "union berlin",
    "tsg hoffenheim": "hoffenheim", "hoffenheim": "hoffenheim",
    "usm alger": "usm alger",
    "club sportif sfaxien": "sfaxien", "cs sfaxien": "sfaxien",
    "al riyadh": "riyadh", "al riyadh sc": "riyadh",
    "al hilal": "hilal", "al hilal riyadh": "hilal",
    "al ittihad": "ittihad", "ittihad jeddah": "ittihad", "al ittihad jeddah": "ittihad",
    "al shabab": "shabab", "al shabab riyadh": "shabab",
    "esperance sportive de tunis": "esperance", "esperance st": "esperance",
    "petro de luanda": "petro luanda", "petro luanda": "petro luanda",
    "mainz": "mainz", "mainz 05": "mainz", "1 fsv mainz 05": "mainz",
    "fc cologne": "koln", "cologne": "koln", "1 fc koln": "koln",
    "real bamako": "real bamako", "as real bamako": "real bamako",
    "associacao black bulls": "black bulls", "black bulls maputo": "black bulls", "black bulls": "black bulls",
    "deportivo": "deportivo", "deportivo a coruna": "deportivo",
    "real madrid": "real madrid",
    "ajax amsterdam": "ajax", "ajax": "ajax",
    "as monaco": "monaco", "monaco": "monaco",
    "braga": "braga", "sc braga": "braga",
    "egnatia": "egnatia", "kf egnatia": "egnatia",
    "fc lugano": "lugano", "lugano": "lugano",
    "sint truidense": "sint truidense", "stvv": "sint truidense",
    "fc midtjylland": "midtjylland", "midtjylland": "midtjylland",
    "hnk hajduk split": "hajduk split", "hajduk split": "hajduk split",
    "fc nordsjælland": "nordsjaelland", "fc nordsjaelland": "nordsjaelland", "nordsjaelland": "nordsjaelland", "nordsjælland": "nordsjaelland",
    "kups kuopio": "kups", "kups": "kups",
    "inter d escaldes": "inter escaldes", "inter escaldes": "inter escaldes",
    "agf": "aarhus", "aarhus": "aarhus",
    "pafos": "pafos", "pafos fc": "pafos",
    "heart of midlothian": "hearts", "hearts": "hearts",
    "red star belgrade": "crvena zvezda", "fk crvena zvezda": "crvena zvezda", "crvena zvezda": "crvena zvezda",
    "universitatea craiova": "universitatea craiova", "cs universitatea craiova": "universitatea craiova",
    "f c københavn": "copenhagen", "fc københavn": "copenhagen", "fc copenhagen": "copenhagen", "copenhagen": "copenhagen",
    "abha": "abha", "abha club": "abha",
    "al ahli": "ahli", "al ahli jeddah": "ahli", "ahli jeddah": "ahli",
    "al ettifaq": "ettifaq",
    "al fayha": "fayha", "al feiha": "fayha",
    "al nassr": "nassr", "al nassr fc riyadh": "nassr", "al nassr riyadh": "nassr",
    "al hazem": "hazm", "al hazm": "hazm",
    "al qadsiah": "qadisiya", "al qadisiya": "qadisiya", "qadisiya": "qadisiya",
    "neom sc": "neom", "neom": "neom",
    "vancouver whitecaps": "vancouver whitecaps",
    "new england revolution": "new england revolution",
}


def club_key(name: str | None) -> str:
    flat = norm(name)
    if not flat:
        return ""
    if flat in CLUB_ALIASES:
        return CLUB_ALIASES[flat]
    parts = [tok for tok in flat.split() if tok not in CLUB_STOP]
    joined = " ".join(parts)
    if joined in CLUB_ALIASES:
        return CLUB_ALIASES[joined]
    if len(parts) > 1 and parts[0] in ("al", "el"):
        without = " ".join(parts[1:])
        if without in CLUB_ALIASES:
            return CLUB_ALIASES[without]
        return without
    return joined


def clubs_match(left: str | None, right: str | None) -> bool:
    a, b = club_key(left), club_key(right)
    if not a or not b:
        return same_team(left, right)
    if a == b:
        return True
    if len(a) >= 5 and len(b) >= 5 and difflib.SequenceMatcher(None, a, b).ratio() >= 0.88:
        return True
    return False
