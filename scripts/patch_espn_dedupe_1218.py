#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""باتش مؤقت: تقوية مطابقة ESPN + قواعد الحضور/المعلق."""
import pathlib

TEAM_MATCH_ADD = '''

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
'''

TEAM_NAMES_ADD = {
    "Esperance Sportive de Tunis": "الترجي التونسي",
    "Petro de Luanda": "بترو أتلتيكو",
    "Vancouver Whitecaps": "فانكوفر وايتكابس",
    "New England Revolution": "نيو إنجلاند ريفولوشن",
    "Mainz": "ماينز",
    "FC Cologne": "كولن",
    "Cologne": "كولن",
    "SV Elversberg": "إلفرسبيرج",
    "Hamburg SV": "هامبورج",
    "AFC Bournemouth": "بورنموث",
    "Coventry City": "كوفنتري",
    "Club Africain": "النادي الإفريقي",
    "Maghreb As De Fès": "المغرب الفاسي",
    "Horoya": "هورويا",
    "AS FAR": "الجيش الملكي",
    "Brighton & Hove Albion": "برايتون",
    "Ipswich Town": "إبسويتش",
    "SC Freiburg": "فرايبورج",
    "VfB Stuttgart": "شتوتغارت",
    "Colombe Sportiv Du Dja Et Lobo": "حمامة",
    "Réal Bamako": "ريال باماكو",
    "Associação Black Bulls": "بلاك بولز",
    "1. FC Union Berlin": "يونيون برلين",
    "TSG Hoffenheim": "هوفنهايم",
    "Club Sportif Sfaxien": "الصفاقسي",
    "Deportivo": "ديبورتيفو لاكورونيا",
    "Al Riyadh": "الرياض",
    "Al Hilal": "الهلال",
    "Al Ittihad": "الاتحاد",
    "Al Shabab": "الشباب",
    "Ajax Amsterdam": "أياكس",
    "AS Monaco": "موناكو",
    "Braga": "براغا",
    "Egnatia": "إغناتيا",
    "FC Lugano": "لوجانو",
    "Sint-Truidense": "سينت ترويدن",
    "FC Midtjylland": "ميتيولاند",
    "Hajduk Split": "هايدوك سبليت",
    "FC Nordsjælland": "نوردشيلاند",
    "KuPS Kuopio": "كوبس",
    "Inter D'Escaldes": "إنتر إسكالديس",
    "AGF": "آرهوس",
    "Pafos": "بافوس",
    "Heart of Midlothian": "هارتس",
    "Red Star Belgrade": "النجم الأحمر",
    "Trabzonspor": "طرابزون سبور",
    "Universitatea Craiova": "كرايوفا",
    "F.C. København": "كوبنهاجن",
    "Abha": "أبها",
    "Al Fayha": "الفيحاء",
    "Al Nassr": "النصر",
    "Neom SC": "نيوم",
    "Al Ahli": "أهلي جدة",
    "Al Ettifaq": "الاتفاق",
    "Al Hazem": "الحزم",
    "Al Qadsiah": "القادسية",
}

NEW_FIND_FIXTURE = '''def find_fixture(ev: dict, entries: list[dict], tz) -> dict | None:
    """المباراة الموجودة بنفس الفريقين ووقت الانطلاق (±20 دقيقة بتوقيت القاهرة)."""
    ev_id = str(ev.get("espn_id") or "")
    if ev_id:
        for e in entries:
            if isinstance(e, dict) and (clean(str(e.get("espn_id") or "")) == ev_id or str(e.get("game_id")) == f"espn-{ev_id}"):
                return e
    ko = parse_iso(ev.get("kickoff"))
    if ko is None:
        return None
    ko_c = in_cairo(ko, tz)
    hits = []
    for e in entries:
        if not isinstance(e, dict):
            continue
        ek = parse_iso(e.get("kickoff"))
        if ek is None:
            continue
        if abs((in_cairo(ek, tz) - ko_c).total_seconds()) > MATCH_WINDOW_MINUTES * 60:
            continue
        if clubs_match(ev.get("home"), e.get("home")) and clubs_match(ev.get("away"), e.get("away")):
            hits.append(e)
    if len(hits) == 1:
        return hits[0]
    if len(hits) > 1:
        non_espn = [h for h in hits if not (str(h.get("game_id") or "").startswith("espn-") or h.get("source") == "espn")]
        pool = non_espn or hits
        return max(pool, key=lambda h: sum(1 for v in h.values() if v not in (None, "", [], {})))
    return None


'''

SANITIZE_BLOCK = '''def _clean_attendance(node) -> bool:
    changed = False
    if isinstance(node, dict):
        for k, v in list(node.items()):
            if k == "attendance":
                if not (isinstance(v, (int, float)) and not isinstance(v, bool) and v > 0):
                    node.pop(k, None)
                    changed = True
            elif isinstance(v, (dict, list)):
                if _clean_attendance(v):
                    changed = True
    elif isinstance(node, list):
        for it in node:
            if _clean_attendance(it):
                changed = True
    return changed


def _clean_commentators(node) -> bool:
    changed = False
    if isinstance(node, dict):
        for k, v in list(node.items()):
            if isinstance(v, str) and "commentator" in str(k).lower():
                if "غير مدرج" in v:
                    node[k] = None
                    changed = True
            elif isinstance(v, (dict, list)):
                if _clean_commentators(v):
                    changed = True
    elif isinstance(node, list):
        for it in node:
            if _clean_commentators(it):
                changed = True
    return changed


def sanitize_doc(doc) -> bool:
    changed = _clean_attendance(doc)
    if _clean_commentators(doc):
        changed = True
    return changed


_espn_main_impl = main


def main() -> int:
    rc = _espn_main_impl()
    for path in (FIXTURES, UPCOMING, RESULTS):
        doc = load_json(path, None)
        if isinstance(doc, dict) and isinstance(doc.get("matches"), list) and sanitize_doc(doc):
            write_json(path, doc)
    gd = load_json(GAME_DETAILS, None)
    if isinstance(gd, dict) and isinstance(gd.get("games"), dict) and sanitize_doc(gd):
        write_json(GAME_DETAILS, gd)
    return rc


'''


def main() -> None:
    tm_path = pathlib.Path("scripts/team_match.py")
    tm = tm_path.read_text(encoding="utf-8")
    if "def clubs_match(" not in tm:
        tm_path.write_text(tm + TEAM_MATCH_ADD, encoding="utf-8")

    tn_path = pathlib.Path("scripts/team_names.py")
    tn = tn_path.read_text(encoding="utf-8")
    if '"Esperance Sportive de Tunis"' not in tn:
        marker = "_LOWER_TEAMS = {key.lower(): value for key, value in TEAM_NAMES_AR.items()}"
        assert marker in tn, "team_names marker missing"
        tn = tn.replace(marker, "TEAM_NAMES_AR.update(" + repr(TEAM_NAMES_ADD) + ")\n\n" + marker, 1)
        tn_path.write_text(tn, encoding="utf-8")

    ea_path = pathlib.Path("scripts/espn_api.py")
    ea = ea_path.read_text(encoding="utf-8")
    old_import = "from team_match import find_match, same_team  # noqa: E402"
    assert old_import in ea, "import line missing"
    ea = ea.replace(old_import, "from team_match import find_match, same_team, clubs_match  # noqa: E402", 1)
    report_line = 'REPORT = DATA_DIR / "espn_api_report.json"'
    assert report_line in ea, "REPORT line missing"
    if "MATCH_WINDOW_MINUTES" not in ea:
        ea = ea.replace(report_line, report_line + "\nMATCH_WINDOW_MINUTES = 20", 1)

    start = ea.index("def find_fixture(ev: dict, entries: list[dict], tz) -> dict | None:")
    end = ea.index("def apply_event(e: dict, ev: dict, detail: dict | None) -> bool:")
    ea = ea[:start] + NEW_FIND_FIXTURE + ea[end:]

    old_att1 = '"attendance": comp.get("attendance") if isinstance(comp.get("attendance"), int) else None,'
    new_att1 = '"attendance": comp.get("attendance") if isinstance(comp.get("attendance"), int) and comp.get("attendance") > 0 else None,'
    if old_att1 in ea:
        ea = ea.replace(old_att1, new_att1, 1)

    old_att2 = '"attendance": att if isinstance(att, int) else None,'
    new_att2 = '"attendance": att if isinstance(att, int) and att > 0 else None,'
    if old_att2 in ea:
        ea = ea.replace(old_att2, new_att2, 1)

    old_fill = '    fill("attendance", ev.get("attendance"))'
    new_fill = '    _att = ev.get("attendance")\n    if isinstance(_att, int) and _att > 0:\n        fill("attendance", _att)'
    if old_fill in ea:
        ea = ea.replace(old_fill, new_fill, 1)

    old_loop = '''        for k in ("referee", "venue", "venue_ar", "attendance"):
            if e.get(k) in (None, "") and detail.get(k) not in (None, ""):
                e[k] = detail[k]
                changed = True'''
    new_loop = '''        for k in ("referee", "venue", "venue_ar"):
            if e.get(k) in (None, "") and detail.get(k) not in (None, ""):
                e[k] = detail[k]
                changed = True
        _datt = detail.get("attendance")
        if e.get("attendance") in (None, "") and isinstance(_datt, int) and _datt > 0:
            e["attendance"] = _datt
            changed = True'''
    if old_loop in ea:
        ea = ea.replace(old_loop, new_loop, 1)

    old_res_att = '"attendance": (detail or {}).get("attendance") or ev.get("attendance"),'
    new_res_att = '"attendance": ((detail or {}).get("attendance") if isinstance((detail or {}).get("attendance"), int) and (detail or {}).get("attendance") > 0 else (ev.get("attendance") if isinstance(ev.get("attendance"), int) and ev.get("attendance") > 0 else None)),'
    if old_res_att in ea:
        ea = ea.replace(old_res_att, new_res_att, 1)

    marker = 'if __name__ == "__main__":'
    assert marker in ea, "main guard missing"
    if "_espn_main_impl" not in ea:
        ea = ea.replace(marker, SANITIZE_BLOCK + marker, 1)
    ea_path.write_text(ea, encoding="utf-8")
    print("patch applied")


if __name__ == "__main__":
    main()
