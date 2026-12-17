#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import re

files = [
    "app/src/main/java/com/saqoula/tv/ui/QuranScreen.kt",
    "app/src/main/java/com/saqoula/tv/ui/AthkarScreen.kt",
]
for p in files:
    s = open(p, encoding="utf-8").read()
    s2 = re.sub(
        r"[ \t]*if \(SaqoulaAudio\.state != null\) \{\s*\n[ \t]*Spacer\(Modifier\.height\(SaqoulaSpace\.S8\)\)\s*\n[ \t]*NowPlayingBar\(\)\s*\n[ \t]*\}\s*\n",
        "",
        s,
    )
    s2 = s2.replace("NowPlayingBar()", "")
    assert "NowPlayingBar" not in s2, p
    open(p, "w", encoding="utf-8").write(s2)
    print("fixed", p, len(s2))
