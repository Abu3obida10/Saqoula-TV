#!/usr/bin/env python3
"""أسماء الملاعب الشهيرة بالعربي — قاموس منفصل عن أسماء الفرق.

القاعدة: اللي اسمه مش في القاموس بيفضل زي ما المصدر كتبه (إنجليزي)، ومفيش ترجمة
حرفية ولا تخمين. المفاتيح هي نفس سلسلة venue.name اللي بترجع من 365scores.

مصدر الأسماء: الأسماء اللي وسايل الإعلام والاتحادات بتستخدمها بالعربي، مش ترجمة
كلمة بكلمة (يعني «Old Trafford» = أولد ترافورد، مش «الملعب القديم»).
"""

from __future__ import annotations

VENUES_AR: dict[str, str] = {
    # مصر
    "Al Salam Stadium": "استاد السلام",
    "Cairo International Stadium": "استاد القاهرة الدولي",
    "30 June Air Defence Stadium": "استاد 30 يونيو",
    "Arab Contractors Stadium (Osman Ahmed Osman Stadium)": "استاد المقاولون العرب",
    "El Mahalla Stadium": "استاد المحلة",
    "Suez Stadium": "استاد السويس",
    "Suez Canal Stadium": "استاد قناة السويس",
    "Khaled Bichara Stadium": "استاد خالد بشارة",
    "Borg El Arab Stadium": "استاد برج العرب",
    "Petro Sport Stadium": "استاد بترو سبورت",
    "Ismailia Stadium": "استاد الإسماعيلية",
    "Alexandria Stadium": "استاد الإسكندرية",
    # إنجلترا
    "Old Trafford": "أولد ترافورد",
    "Emirates Stadium": "ملعب الإمارات",
    "Etihad Stadium": "ملعب الاتحاد",
    "Anfield": "أنفيلد",
    "Selhurst Park": "سيلهرست بارك",
    "St. James' Park": "سانت جيمس بارك",
    "Stamford Bridge": "ستامفورد بريدج",
    "Tottenham Hotspur Stadium": "ملعب توتنهام هوتسبير",
    "Villa Park": "فيلا بارك",
    "Goodison Park": "جوديسون بارك",
    "Molineux": "مولينو",
    "Molineux Stadium": "مولينو",
    "Elland Road": "إيلاند رود",
    "Craven Cottage": "كرافن كوتيدج",
    "London Stadium": "ملعب لندن",
    "Wembley Stadium": "ملعب ويمبلي",
    "Celtic Park": "سلتيك بارك",
    "Ibrox Stadium": "ملعب آيبروكس",
    # إسبانيا
    "Santiago Bernabéu": "سانتياغو برنابيو",
    "Estadio Bernabéu": "سانتياغو برنابيو",
    "Camp Nou": "كامب نو",
    "Spotify Camp Nou": "كامب نو",
    "Estadio de San Mamés": "ملعب سان ماميس",
    "Estadio Municipal de Anoeta": "ملعب أنويتا",
    "Ramón Sánchez-Pizjuán": "ملعب رامون سانشيز بيزخوان",
    "Estadio Benito Villamarín": "ملعب بينيتو فيامارين",
    "Mestalla": "ملعب ميستايا",
    "Estadio Metropolitano": "ملعب متروبوليتانو",
    "Riyadh Air Metropolitano": "ملعب متروبوليتانو",
    "Coliseum Alfonso Pérez": "ملعب كوليسيوم ألفونسو بيريز",
    "Estadio de La Cartuja": "ملعب لا كارتوخا",
    "Estadio Nuevo Los Cármenes": "ملعب لوس كارمينيس",
    "Estadio Nuevo Mirandilla": "ملعب نويفو ميرانديا",
    "Estadi Municipal de Montilivi": "ملعب مونتيليفي",
    "Estadio Abanca-Riazor": "ملعب ريازور",
    "Estadio Municipal de Anduva": "ملعب أندوفا",
    "Nou Estadi Castalia": "ملعب كاستاليا",
    # إيطاليا
    "Allianz Stadium": "ملعب أليانز (يوفنتوس)",
    "San Siro": "سان سيرو",
    "Stadio Giuseppe Meazza": "سان سيرو",
    "Stadio Olimpico": "الملعب الأولمبي",
    "Stadio Diego Armando Maradona": "ملعب دييغو أرماندو مارادونا",
    "Stadio Renato Dall'Ara": "ملعب ريناتو دالارا",
    "Stadio Benito Stirpe": "ملعب بينيتو ستيربي",
    # ألمانيا / فرنسا / هولندا / البرتغال
    "Allianz Arena": "أليانز أرينا",
    "Signal Iduna Park": "سيغنال إيدونا بارك",
    "Olympiastadion": "الملعب الأولمبي",
    "Stade de France": "ملعب فرنسا",
    "Parc des Princes": "حديقة الأمراء",
    "Stade Vélodrome": "ملعب فيلودروم",
    "Stade Louis II": "ملعب لويس الثاني",
    "Stade Geoffroy-Guichard": "ملعب جوفروا غيشار",
    "Groupama Stadium": "ملعب غروباما",
    "Stade Pierre-Mauroy": "ملعب بيير موروا",
    "Johan Cruijff Arena": "يوهان كرويف أرينا",
    "De Kuip": "دي كويب",
    "Philips Stadion": "ملعب فيليبس",
    "De Grolsch Veste": "دي غرولش فيسته",
    "Estádio da Luz": "ملعب النور",
    "Estádio do Dragão": "ملعب التنين",
    "Estádio José Alvalade": "ملعب خوسيه ألفالادي",
    "Estádio Municipal de Braga": "ملعب براغا البلدي",
    # السعودية والخليج وأفريقيا
    "King Abdullah Sports City": "مدينة الملك عبدالله الرياضية",
    "King Fahd International Stadium": "استاد الملك فهد الدولي",
    "Prince Faisal bin Fahd Stadium": "استاد الأمير فيصل بن فهد",
    "Prince Mohammed Bin Fahd Stadium": "استاد الأمير محمد بن فهد",
    "Kingdom Arena": "كينغدم أرينا",
    "Stade Olympique Hammadi Agrebi": "استاد حمادي العقربي",
    "Stade Mohammed V": "ملعب محمد الخامس",
    "Stade de Kégué": "استاد كيغي",
}

_INDEX: dict[str, str] = {}


def _key(name: str) -> str:
    return " ".join((name or "").split()).casefold()


def venue_name_ar(name: object) -> str | None:
    """الاسم العربي لو الملعب في القاموس، وإلا None (يعني يفضل إنجليزي)."""
    if not isinstance(name, str) or not name.strip():
        return None
    if not _INDEX:
        for english, arabic in VENUES_AR.items():
            _INDEX.setdefault(_key(english), arabic)
    return _INDEX.get(_key(name))
