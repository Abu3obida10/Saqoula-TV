"""الحفاظ على الحقول المحسّنة (قنوات/أقمار/معلقين/حكام/أسماء) بالـgame_id بعد أي refresh."""
from __future__ import annotations
import json
from pathlib import Path
FIELDS = ("channel","channel_ar","channel_en","platform","platform_ar","channel_source","satellites","satellites_worker","channels","channels_updated_at","commentator","commentator_ar","commentator_ar_source","commentators","referee","referee_ar","referee_ar_source","venue","venue_ar","venue_ar_source","lineups_available","lineups_365","lineups_worker","lineup_source","last5_home","last5_away","standings_home","standings_away","field_sources","field_proofs","home_ar","away_ar","home_logo","away_logo","sportmonks","lineups_sportmonks")
def _filled(v): return not (v is None or v == "" or v == [] or v == {})
def _mangled(v): return isinstance(v, str) and (" · " in v or v.strip() in ("تطبيق","معلق","قناة"))
def merge_by_game_id(entries, previous_path, section="matches"):
    try: doc = json.loads(Path(previous_path).read_text(encoding="utf-8"))
    except (OSError, ValueError): return 0
    rows = doc.get(section) if isinstance(doc, dict) else None
    if not isinstance(rows, list): return 0
    prev = {str(r.get("game_id")): r for r in rows if isinstance(r, dict) and r.get("game_id") is not None}
    kept = 0
    for e in entries:
        if not isinstance(e, dict): continue
        old = prev.get(str(e.get("game_id")))
        if not isinstance(old, dict): continue
        for f in FIELDS:
            v = old.get(f)
            if not _filled(v): continue
            if f in ("channel","channel_ar") and _mangled(v): continue
            cur = e.get(f)
            if not _filled(cur) or (f in ("channel","channel_ar") and _mangled(cur)):
                e[f] = v; kept += 1
    # حارس last5: حتى المحفوظ من نسخة قديمة يتنضف (ممنوع مستقبلي/من غير نتيجة/مكرر)
    try:
        from last5_guard import clean_last5
    except ImportError:
        clean_last5 = None
    if clean_last5:
        for e in entries:
            if isinstance(e, dict): clean_last5(e)
    return kept
