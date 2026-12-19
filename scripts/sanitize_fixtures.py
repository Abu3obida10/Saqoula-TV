#!/usr/bin/env python3
"""sanitize_fixtures.py — تنظيف وفحص أسماء الحكام والمعلقين والقنوات في fixtures.json.

السبب: مصدر نصي سحب جملة عربية («بقدر ما كان محاولة لح») كاسم حكم، ورقم «90»
كحكم، واسم قمر «SES 108.3E» كمعلق، وأسماء فرق/تطبيق مكان المعلقين.

القواعد:
  - أي اسم حكم/معلق: لازم يكون 2–4 كلمات، فيه حروف بس (مع . ' - المسموحة)،
    من غير أرقام ولا رموز غريبة ولا طول غير طبيعي (أكتر من 45 حرف).
  - أي قيمة مشوهة تتحول null (أو تتصحح من docs/data/officials.json لو موجود
    فيها اسم صالح لنفس المباراة) — مفيش تخمين.
  - القنوات: بتسمح بالأرقام والرموز العادية (+, &, / ...) وطول معقول، وممنوع
    الجمل الطويلة أو الرموز الغريبة.

بيشتغل تلقائيًا مع scripts/collect_officials.py و scripts/collect_fixtures.py
و scripts/cleanup_data.py، ويمكن تشغيله لوحده:
  python scripts/sanitize_fixtures.py --data-dir docs/data
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEFAULT_DATA_DIR = ROOT / "docs" / "data"

PERSON_FIELDS = ("referee", "referee_ar", "commentator", "commentator_ar")
OFFICIAL_FIELDS = ("referee", "referee_ar", "commentator", "commentator_ar", "venue", "venue_ar", "coach")
CHANNEL_FIELDS = ("channel", "channel_ar")

PLACEHOLDER_VALUES = {
    "", "-", "--", "—", "–", "؟", "?", "null", "none", "n/a", "nan", "0",
    "لم يحدد", "لم يعلن", "لم تحدد", "لم يحدد", "لم يُحدد", "لم يُعلن",
    "غير معروف", "غير محدد", "غير معلن", "بدون", "لا يوجد",
}

# قيم اتأكدنا إنها مش أسماء أشخاص (ترجمة آلية غلط أو أسماء فرق/تطبيقات/أقمار)
BAD_PERSON_VALUES = {
    "روزاريو الهاوية",   # ترجمة حرفية غلط لـ Rosario Abisso
    "سيد الألماني",      # ترجمة غلط لـ Germán Cid
    "ضرر أوسمرز",        # ترجمة حرفية غلط لـ Harm Osmers
    "ماكس هنا",          # ترجمة غلط لـ Max Burda
    "تعليق انجليزي",     # وصف لغة التعليق مش اسم معلق
    "SES 108.3E",        # اسم قمر صناعي
    "تطبيق ثمانية",      # اسم تطبيق
    "ف.أ",               # حروف مبتورة
}
BAD_PERSON_SUBSTRINGS = (
    "تعليق", "معلق", "قناة", "القناة", "بث", "بث مباشر",
    "تطبيق", "مباراة", "الدوري", "كورة", "SES ", "http", "www.",
)

_PERSON_ALLOWED_EXTRA = set(" .'-’`")
_CHANNEL_ALLOWED_EXTRA = set(" .+-&/_,'()%–—")
_CHANNEL_FORBIDDEN = set('\n\r\t{}[]<>|\\"@#$%^*=;:~`')


def _clean(value: str) -> str:
    return re.sub(r"\s+", " ", (value or "").strip())


def _norm_label(value: str) -> str:
    text = re.sub("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]", "", value or "")
    text = re.sub(r"[أإآٱ]", "ا", text)
    text = re.sub(r"[ىي]", "ي", text)
    text = re.sub(r"[ةه]", "ه", text)
    return re.sub(r"\s+", " ", text).strip().lower()


PLACEHOLDER_NORM = {_norm_label(item) for item in PLACEHOLDER_VALUES}


def is_placeholder(value) -> bool:
    """أي قيمة بديلة ممنوعة في الداتا: لم يحدد/لم يُعلن/—/-/null/0..."""
    if value is None:
        return True
    if not isinstance(value, str):
        return False
    v = _clean(value).strip(" -–—|:")
    if not v:
        return True
    if v.lower() in ("null", "none", "n/a", "nan"):
        return True
    if re.fullmatch(r"0+(?:[.,]0+)?", v):
        return True
    return _norm_label(v) in PLACEHOLDER_NORM


def is_person_name(value) -> bool:
    """True لو النص شكله اسم شخص طبيعي (حكم/معلق) مش جملة ولا رقم ولا رمز."""
    if not isinstance(value, str):
        return False
    v = _clean(value)
    if not v or len(v) > 45:
        return False
    if is_placeholder(v):
        return False
    if v in BAD_PERSON_VALUES:
        return False
    if any(ch.isdigit() for ch in v):
        return False
    if any(token in v for token in BAD_PERSON_SUBSTRINGS):
        return False
    words = v.split()
    if not (2 <= len(words) <= 4):
        return False
    letters = 0
    for ch in v:
        if ch.isspace() or ch in _PERSON_ALLOWED_EXTRA:
            continue
        if not ch.isalpha():
            return False
        letters += 1
    if letters < 4:
        return False
    return all(any(c.isalpha() for c in w) for w in words)


def is_channel_name(value) -> bool:
    """True لو النص شكله اسم قناة معقول (بيسمح بأرقام زي «بي إن سبورت 1 HD»)."""
    if not isinstance(value, str):
        return False
    v = _clean(value)
    if not v or len(v) > 50:
        return False
    words = v.split()
    if not (1 <= len(words) <= 6):
        return False
    if any(ch in _CHANNEL_FORBIDDEN for ch in v):
        return False
    if not any(ch.isalpha() for ch in v):
        return False
    for ch in v:
        if ch.isspace() or ch.isalpha() or ch.isdigit() or ch in _CHANNEL_ALLOWED_EXTRA:
            continue
        return False
    return True


def _clean_entry(entry: dict, scope: str, officials_entry: dict | None, changes: list) -> None:
    if not isinstance(entry, dict):
        return
    game_id = entry.get("game_id")
    for field in PERSON_FIELDS:
        value = entry.get(field)
        if isinstance(value, str) and not is_person_name(value):
            replacement = None
            if field == "referee_ar" and isinstance(officials_entry, dict):
                candidate = officials_entry.get("referee_ar")
                if is_person_name(candidate):
                    replacement = candidate
            entry[field] = replacement
            changes.append({
                "scope": scope, "game_id": game_id, "field": field,
                "old": value, "new": replacement,
                "why": "اسم مشبه للجملة/رقم/رمز" if replacement is None else "تصحيح من officials.json",
            })
    for field in ("venue", "venue_ar", "coach"):
        value = entry.get(field)
        if isinstance(value, str) and is_placeholder(value):
            entry[field] = None
            changes.append({
                "scope": scope, "game_id": game_id, "field": field,
                "old": value, "new": None, "why": "قيمة placeholder",
            })
    for field in CHANNEL_FIELDS:
        value = entry.get(field)
        if isinstance(value, str) and not is_channel_name(value):
            entry[field] = None
            changes.append({
                "scope": scope, "game_id": game_id, "field": field,
                "old": value, "new": None, "why": "اسم قناة مشوه",
            })
    for key in ("channels", "livefeed_channels"):
        items = entry.get(key)
        if not isinstance(items, list):
            continue
        for item in items:
            if not isinstance(item, dict):
                continue
            value = item.get("commentator")
            if isinstance(value, str) and not is_person_name(value):
                item["commentator"] = None
                changes.append({
                    "scope": scope, "game_id": game_id, "field": f"{key}[].commentator",
                    "old": value, "new": None, "why": "اسم معلق مشوه",
                })
    commentators = entry.get("commentators")
    if isinstance(commentators, list):
        kept = []
        for value in commentators:
            if isinstance(value, str) and not is_person_name(value):
                changes.append({
                    "scope": scope, "game_id": game_id, "field": "commentators[]",
                    "old": value, "new": None, "why": "اسم معلق مشوه",
                })
                continue
            kept.append(value)
        entry["commentators"] = kept


def sanitize_fixture_doc(doc: dict, officials: dict | None = None) -> list[dict]:
    """ينضّف fixtures.json في مكانه ويرجّع قائمة بكل القيم اللي اتغيرت."""
    changes: list[dict] = []
    if not isinstance(doc, dict):
        return changes
    entries = officials.get("entries") if isinstance(officials, dict) else officials
    if not isinstance(entries, dict):
        entries = {}
    for key in ("matches", "results"):
        rows = doc.get(key)
        if not isinstance(rows, list):
            continue
        for row in rows:
            if not isinstance(row, dict):
                continue
            gid = str(row.get("game_id")) if row.get("game_id") is not None else None
            official = entries.get(gid) if gid else None
            _clean_entry(row, key, official if isinstance(official, dict) else None, changes)
    return changes


def sanitize_rows(rows: list) -> list[dict]:
    """نسخة مختصرة لمصفوفة matches قبل الكتابة مباشرة."""
    changes: list[dict] = []
    for row in rows or []:
        _clean_entry(row, "matches", None, changes)
    return changes


def sanitize_officials_cache(entries: dict) -> list[dict]:
    """يشيل القيم المشوهة من كاش docs/data/officials.json قبل ما ترجع للداتا."""
    changes: list[dict] = []
    if not isinstance(entries, dict):
        return changes
    for gid, entry in entries.items():
        if not isinstance(entry, dict):
            continue
        for field in OFFICIAL_FIELDS:
            value = entry.get(field)
            bad_person = field in PERSON_FIELDS and isinstance(value, str) and not is_person_name(value)
            bad_placeholder = field not in PERSON_FIELDS and isinstance(value, str) and is_placeholder(value)
            if isinstance(value, str) and (bad_person or bad_placeholder):
                entry.pop(field, None)
                entry.pop(f"{field}_source", None)
                entry.pop(f"{field}_proof", None)
                changes.append({
                    "scope": "officials.json", "game_id": gid, "field": field,
                    "old": value, "new": None, "why": "اسم مشوه في الكاش" if bad_person else "قيمة placeholder في الكاش",
                })
    return changes


def validate_fixture_doc(doc: dict) -> list[dict]:
    """يرجّع أي قيم لسه مشوهة (للاستخدام كفحص بعد التنضيف)."""
    bad: list[dict] = []
    if not isinstance(doc, dict):
        return bad
    for key in ("matches", "results"):
        for row in doc.get(key) or []:
            if not isinstance(row, dict):
                continue
            for field in PERSON_FIELDS:
                value = row.get(field)
                if isinstance(value, str) and not is_person_name(value):
                    bad.append({"scope": key, "game_id": row.get("game_id"), "field": field, "value": value})
            for field in ("venue", "venue_ar", "coach"):
                value = row.get(field)
                if isinstance(value, str) and is_placeholder(value):
                    bad.append({"scope": key, "game_id": row.get("game_id"), "field": field, "value": value})
            for field in CHANNEL_FIELDS:
                value = row.get(field)
                if isinstance(value, str) and not is_channel_name(value):
                    bad.append({"scope": key, "game_id": row.get("game_id"), "field": field, "value": value})
            for ckey in ("channels", "livefeed_channels"):
                for item in row.get(ckey) or []:
                    if isinstance(item, dict):
                        value = item.get("commentator")
                        if isinstance(value, str) and not is_person_name(value):
                            bad.append({"scope": key, "game_id": row.get("game_id"), "field": ckey, "value": value})
            for value in row.get("commentators") or []:
                if isinstance(value, str) and not is_person_name(value):
                    bad.append({"scope": key, "game_id": row.get("game_id"), "field": "commentators", "value": value})
    return bad


def _load_json(path: pathlib.Path, default=None):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except Exception:
        return default


def _write_json(path: pathlib.Path, obj) -> None:
    text = json.dumps(obj, ensure_ascii=False, indent=1)
    tmp = path.with_suffix(path.suffix + ".tmp")
    tmp.write_text(text, encoding="utf-8")
    tmp.replace(path)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="تنضيف أسماء الحكام/المعلقين/القنوات المشوهة في fixtures.json")
    parser.add_argument("--data-dir", default=str(DEFAULT_DATA_DIR))
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args(argv)
    data_dir = pathlib.Path(args.data_dir)
    fixtures_path = data_dir / "fixtures.json"
    officials_path = data_dir / "officials.json"
    doc = _load_json(fixtures_path)
    if not isinstance(doc, dict):
        print("sanitize_fixtures: fixtures.json مش موجود/مش صالح")
        return 1
    officials = _load_json(officials_path, {})
    changes = sanitize_fixture_doc(doc, officials)
    cache_changes: list[dict] = []
    if isinstance(officials, dict) and isinstance(officials.get("entries"), dict):
        cache_changes = sanitize_officials_cache(officials["entries"])
    remaining = validate_fixture_doc(doc)
    print(f"sanitize_fixtures: اتصلح {len(changes)} في fixtures.json · {len(cache_changes)} في officials.json · باقي {len(remaining)}")
    for item in changes:
        print(f"  {item['scope']} {item['game_id']} {item['field']}: {item['old']!r} -> {item['new']!r}")
    if not args.dry_run:
        if changes:
            _write_json(fixtures_path, doc)
        if cache_changes and isinstance(officials, dict):
            _write_json(officials_path, officials)
    if remaining:
        for item in remaining[:20]:
            print("  لسه مشوه:", item)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
