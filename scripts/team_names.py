#!/usr/bin/env python3
"""خرائط الأسماء: إنجليزي → عربي للأندية والبطولات.

القاموس مبني على الأسماء الإنجليزي اللي بتظهر فعلاً في ملفات docs/data/*.json
وفي جداول الترتيب بتاعة المصدر (زي ما 365scores بيكتبها بالحرف، بالتشكيل
الإنجليزي بتاعها)، مش على تخمين. أي اسم مش موجود هنا بيتكتب null في الملفات —
ممنوع الترجمة الحرفية أو الاختراع.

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
    # --- الدوري المصري (من matches.json و team_ahly.json و scorers_ahly.json وجدول الترتيب)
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
    "Smouha": "سموحة",
    "El Gounah": "الجونة",
    "El Gouna": "الجونة",
    "Wadi Degla": "وادي دجلة",
    "Zed FC": "زد",
    "Al Nasr Cairo": "النصر",
    "Abo Qir Semad": "أبو قير للأسمدة",
    "Farco": "فاركو",
    "Pharco": "فاركو",
    # --- منافسين أفارقة (كأس الكونفدرالية)
    "ASKO Kara": "أسكو كارا",
    "Primeiro De Agosto": "بريميرو دي أغوستو",
    "Raja Casablanca": "الرجاء البيضاوي",
    "Kitara Fc": "كيتارا",
    # --- أندية كأس الكونفدرالية اللي ظهرت في fixtures (0.29.0)
    # الأسماء من يلا كورة نفسها (كارت المباراة وصفحة البطولة)، مش ترجمة حرفية.
    "CR Belouizdad": "شباب بلوزداد",
    "As Maniema Union": "أس مانيما يونيون",
    "AS Maniema Union": "أس مانيما يونيون",
    "Red Arrows": "ريد أروس",
    "Singida Black Stars SC": "سينجيدا بلاك ستارز",
    "Singida Black Stars": "سينجيدا بلاك ستارز",
    "Durban City": "ديربان سيتي",
    "Al Ahli Tripoli": "أهلي طرابلس",
    "USM Alger": "اتحاد العاصمة",
    "CS Sfaxien": "الصفاقسي",
    "AS Real Bamako": "ريال باماكو",
    "Black Bulls Maputo": "بلاك بولز",
    "Black Bulls": "بلاك بولز",
    # --- الدوري الإسباني وجدوله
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
    "Levante": "ليفانتي",
    "Real Betis": "ريال بيتيس",
    "Sevilla": "إشبيلية",
    "Valencia": "فالنسيا",
    "Villarreal": "فياريال",
    "Celta Vigo": "سيلتا فيجو",
    "Alcorcon": "ألكوركون",
    "CD Leganés": "ليجانيس",
    "CE Europa": "أوروبا",
    "CF Badalona": "بادالونا",
    "La Viena Fc": "لا فيينا",
    # --- الدوري الإنجليزي وجدوله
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
    "Brighton": "برايتون",
    "Fulham": "فولهام",
    "Ipswich": "إبسويتش",
    "Tottenham Hotspur": "توتنهام",
    "Tottenham": "توتنهام",
    # --- منافسين أوروبيين (دوري أبطال أوروبا)
    "RB Leipzig": "لايبزيج",
    "AC Milan": "ميلان",
    "Inter Milan": "إنتر ميلان",
    "AS Roma": "روما",
    "Fiorentina": "فيورنتينا",
    "PSG": "باريس سان جيرمان",
    "Bayern Munich": "بايرن ميونخ",
    "Como": "كومو",
    "LASK Linz": "لاسك لينز",
    "PSV Eindhoven": "آيندهوفن",
    "Sabah": "صباح",
    "Shaktar Donetsk": "شاختار دونيتسك",
    "Sporting CP": "سبورتينج لشبونة",
    "AEK Athens": "أيك أثينا",
    "Rosenborg": "روزنبورج",
    "Schalke 04": "شالكه 04",
    "Wrexham": "ريكسهام",
    "Ferencvaros": "فرينتسفاروش",
    # --- اللي ظهر في جداول ترتيب دوري أبطال أوروبا (0.20.0)
    "Borussia Dortmund": "بوروسيا دورتموند",
    "Galatasaray": "جالطة سراي",
    "FC Porto": "بورتو",
    "Club Brugge": "كلوب بروج",
    "Fenerbahçe SK": "فنربخشة",
    "Shakhtar Donetsk": "شاختار دونيتسك",
    "Stuttgart": "شتوتغارت",
    "Viking": "فيكينغ",
    "Napoli": "نابولي",
    "Lille": "ليل",
    "Bodo Glimt": "بودو غليمت",
    "Lens": "لانس",
    "Slavia Praha": "سلافيا براغ",
    "Feyenoord": "فينورد",
    "Slovan Bratislava": "سلوفان براتيسلافا",
}

# ---------------------------------------------------------------- البطولات
# بالـid الأول (أدق، لأن «Premier League» بتتكرر للدوري المصري والإنجليزي)،
# وبالاسم للبطولات اللي مش معانا id بتاعها.
COMPETITIONS_BY_ID_AR: dict[int, str] = {
    552: "الدوري المصري",
    11: "الدوري الإسباني",
    7: "الدوري الإنجليزي",
    572: "دوري أبطال أوروبا",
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
