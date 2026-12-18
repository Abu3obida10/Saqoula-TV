#!/usr/bin/env python3
"""تعبئة title_ar / summary_ar للأخبار الأجنبية (RSS: Google/Bing) عبر محرك translate."""
from __future__ import annotations

import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from translate import Engine, is_arabic  # noqa: E402

DATA = pathlib.Path("docs/data")
NEWS = DATA / "news.json"
REPORT = DATA / "providers_report.json"


def main() -> int:
    payload = json.loads(NEWS.read_text(encoding="utf-8"))
    items = payload.get("items") or []
    engine = Engine(cache_path=DATA / ".translate_cache.json", delay=0.05,
                    max_retries=1, timeout=8, max_requests=900)
    stats = {"items": len(items), "translated_titles": 0, "translated_summaries": 0,
             "failed_titles": 0, "failed_summaries": 0}
    for it in items:
        title = it.get("title") or ""
        summary = it.get("summary") or title
        if not title:
            continue
        if is_arabic(title) or is_arabic(summary):
            if not it.get("title_ar"):
                it["title_ar"] = title
            if not it.get("summary_ar"):
                it["summary_ar"] = summary[:400]
            if not it.get("body_ar"):
                it["body_ar"] = it.get("summary_ar") or title
            it.setdefault("lang", "ar")
            continue
        it["lang"] = "en"
        if not it.get("title_ar") or it.get("title_ar") == title:
            res = engine.translate(title)
            if res and res.get("ar"):
                it["title_ar"] = res["ar"][:300]
                stats["translated_titles"] += 1
            else:
                it["title_ar"] = title
                stats["failed_titles"] += 1
        if not it.get("summary_ar") or it.get("summary_ar") == summary:
            res = engine.translate(summary[:400]) if summary else None
            if res and res.get("ar"):
                it["summary_ar"] = res["ar"][:400]
                stats["translated_summaries"] += 1
            else:
                it["summary_ar"] = it.get("title_ar") or summary[:400]
                stats["failed_summaries"] += 1
        if not it.get("body_ar") or it.get("body_ar") == summary:
            it["body_ar"] = it.get("summary_ar") or it.get("title_ar") or title
    engine.save_cache()
    NEWS.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    try:
        rep = json.loads(REPORT.read_text(encoding="utf-8"))
    except Exception:  # noqa: BLE001
        rep = {}
    rep["translation_backfill"] = stats
    REPORT.write_text(json.dumps(rep, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(json.dumps(stats, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    sys.exit(main())
