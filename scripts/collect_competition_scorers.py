#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""غلاف حوالين scripts/collect_scorers_all.py بيعالج شكل تاني لرد المصدر.

المصدر بيرجّع جداول athletesStats بشكلين: {"tables": [...]} في أغلب البطولات،
و[...] مباشرة في بطولات تانية (الدوري الإنجليزي 7 وكأس الخليج 5452). الشكل
التاني كان بيطلع «مفيش جداول»، والنتيجة إن البريميرليج (دوري مانشستر يونايتد)
ما كانش له ملف هدافين خالص. هنا بنكمّل الشكل التاني قبل ما ننده main() الأصلي،
فكل منطق الكتابة والصور والتدوير بيفضل في مكانه.
"""

from __future__ import annotations

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_scorers_all as base  # noqa: E402

_original_named_tables = base.named_tables


def named_tables(payload: dict) -> dict[str, list]:
    tables = _original_named_tables(payload)
    if tables:
        return tables
    stats = payload.get("stats")
    if not isinstance(stats, dict):
        return {}
    athletes = stats.get("athletesStats")
    if not isinstance(athletes, list):
        return {}
    out: dict[str, list] = {}
    for table in athletes:
        if not isinstance(table, dict):
            continue
        name = (table.get("name") or "").strip().lower()
        rows = table.get("rows")
        if name and isinstance(rows, list):
            out[name] = rows
    return out


base.named_tables = named_tables

if __name__ == "__main__":
    sys.exit(base.main())
