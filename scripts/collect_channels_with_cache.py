#!/usr/bin/env python3
"""تشغيل scripts/collect_channels.py والكاش بتاعه في ملف مستقل.

0.61.0: docs/data/channels.json بقى جدول القنوات الكامل (قناة → أقمارها وتردداتها)
من builder_channels_catalog.py، فكاش يلا كورة (بمعرّف المباراة) اتنقل لـ
channels_cache.json. السكربت الأصلي ما اتلمسش: بنغيّر مسار الكاش قبل ما ننده main().
"""

import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import collect_channels  # noqa: E402

collect_channels.CACHE_PATH = collect_channels.DATA_DIR / "channels_cache.json"

if __name__ == "__main__":
    sys.exit(collect_channels.main())
