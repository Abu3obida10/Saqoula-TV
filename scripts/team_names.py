#!/usr/bin/env python3
"""خرائط الأسماء: إنجليزي → عربي للأندية والبطولات.

القاموس مبني على الأسماء الإنجليزي اللي بتظهر فعلاً في ملفات docs/data/*.json
(زي ما 365scores بيكتبها بالحرف، بالتشكيل الإنجليزي بتاعها)، مش على تخمين.
أي اسم مش موجود هنا بيتكتب null في الملفات — ممنوع الترجمة الحرفية أو الاختراع.

المفاتيح حساسة لحالة الحروف في الأصل، والبحث بيتم كمان بـ lower() كاحتياط،
والمسافات الزيادة بتتشال قبل البحث.
"""

from __future__ import annotations

import re

__all__ = [
    "TEAM_NAMES_AR",
    "COMPETITION_NAMES_AR",
    "COMPETITIONS_BY_ID_AR",
    "team_name_ar",
    "competition_name_ar",
]

ARABIC_RE = re.compile(r"[\u0600-\u06FF]")

# ---------------------------------------------------------------- الأندية
# الاسم الإنجليزي زي ما المصدر بيكتبه → الاسم العربي المتعارف عليه.
TEAM_NAMES_AR: dict[str, str] = {
    # --- الدوري المصري (أسماء ظاهرة في matches.json و team_ahly.json و scorers_ahly.json)
    "Al Ahly SC": "الأهلي",
    "Zamalek SC": "الزمالك",
    "Pyramids": "بيراميدز",
    "Pyramids FC": "بيراميدز",
    "Petrol Asyut": "بترول أسيوط",
    "Ceramica Cleopatra": "سيراميكا كليوباترا",
    "Ghazl El-Mehalla": "غزل المحلة",
    "ENPPI": "إنبي",
    "Al Masry": "المصري",
    "Al Ittehad": "الاتحاد",
    "Al Mokawloon Al Arab": "المقاولون العرب",
    "El Qanah FC": "القناة",
    "El Geish": "طلائع الجيش",
    "National Bank Of Egypt": "البنك الأهلي",
    "Petrojet": "بتروجت",
    "Modern Sport FC": "مودرن سبورت",
    "El Sekka El Hadid": "السكة الحديد",
    # --- منافسين أفارقة (كأس الكونفدرالية)
    "ASKO Kara": "أسكو كارا",
    "Primeiro De Agosto": "بريميرو دي أغوستو",
    "Raja Casablanca": "الرجاء البيضاوي",
    # --- الدوري الإسباني
    "Real Madrid": "ريال مدريد",
    "FC Barcelona": "برشلونة",
    "Atletico Madrid": "أتلتيكو مدريد",
    "Real Ávila": "ريال أفيلا",
    "Deportivo A Coruña": "ديبورتيفو لاكورونيا",
    "Getafe": "خيتافي",
    "Osasuna": "أوساسونا",
    "Athletic Bilbao": "أتلتيك بلباو",
    "Real Sociedad": "ريال سوسيداد",
    "Alaves": "ألافيس",
    "Racing Santander": "راسينج سانتاندير",
    "Espanyol": "إسبانيول",
    "Malaga": "مالقا",
    "Rayo Vallecano": "رايو فاييكانو",
    "Elche": "إلتشي",
    # --- الدوري الإنجليزي
    "Manchester United": "مانشستر يونايتد",
    "Manchester City": "مانشستر سيتي",
    "Arsenal": "أرسنال",
    "Liverpool": "ليفربول",
    "Chelsea": "تشيلسي",
    "Newcastle United": "نيوكاسل يونايتد",
    "Brentford": "برينتفورد",
    "Nottingham Forest": "نوتنجهام فورست",
    "Sunderland": "سندرلاند",
    "Crystal Palace": "كريستال بالاس",
    "Coventry": "كوفنتري",
    "Aston Villa": "أستون فيلا",
    "Leeds United": "ليدز يونايتد",
    "Everton": "إيفرتون",
    "Bournemouth": "بورنموث",
    "Hull City": "هال سيتي",
    # --- دوري أبطال أوروبا
    "RB Leipzig": "لايبزيج",
    # --- أندية طلبها صاحب المشروع ومتوقعة في الجداول (مش ظاهرة في الملفات الحالية)
    "Smouha": "سموحة",
    "El Gouna": "الجونة",
    "Farco": "فاركو",
    "Pharco": "فاركو",
    "Tottenham Hotspur": "توتنهام",
    "Tottenham": "توتنهام",
}

# ---------------------------------------------------------------- البطولات
# بالـid الأول (أدق، لأن «Premier League» بتتكرر للدوري المصري والإنجليزي)،
# وبالاسم للبطولات اللي مش معانا id بتاعها.
COMPETITIONS_BY_ID_AR: dict[int, str] = {
    552: "الدوري المصري",
    11: "الدوري الإسباني",
    7: "الدوري الإنجليزي",
}

COMPETITION_NAMES_AR: dict[str, str] = {
    "LaLiga": "الدوري الإسباني",
    "Premier League": None,  # ملتبسة: بتتحدد بالـid بس
    "UEFA Champions League": "دوري أبطال أوروبا",
    "CAF Confederation Cup": "كأس الكونفدرالية الأفريقية",
    "CAF Champions League": "دوري أبطال أفريقيا",
    "Egypt Cup": "كأس مصر",
    "Copa del Rey": "كأس الملك",
}


def _normalize(name: str | None) -> str:
    return re.sub(r"\s+", " ", (name or "").strip())


_LOWER_TEAMS = {key.lower(): value for key, value in TEAM_NAMES_AR.items()}


def team_name_ar(name: str | None) -> str | None:
    """الاسم العربي للفريق، أو None لو الاسم مش في القاموس.

    الاسم اللي أصلاً عربي (زي ما بييجي من يلا كورة) بيرجع زي ما هو.
    """
    clean = _normalize(name)
    if not clean:
        return None
    if ARABIC_RE.search(clean):
        return clean
    if clean in TEAM_NAMES_AR:
        return TEAM_NAMES_AR[clean]
    return _LOWER_TEAMS.get(clean.lower())


def competition_name_ar(competition_id: object, name: str | None = None) -> str | None:
    """اسم البطولة بالعربي: بالـid الأول، وبعدها بالاسم، وإلا None."""
    if isinstance(competition_id, int) and competition_id in COMPETITIONS_BY_ID_AR:
        return COMPETITIONS_BY_ID_AR[competition_id]
    clean = _normalize(name)
    if not clean:
        return None
    if clean in COMPETITION_NAMES_AR:
        return COMPETITION_NAMES_AR[clean]
    # «Egypt Cup - Round of 32» → «كأس مصر»
    base = clean.split(" - ")[0].strip()
    return COMPETITION_NAMES_AR.get(base)
