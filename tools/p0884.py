import re, pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "app" / "src" / "main" / "java" / "com" / "saqoula" / "tv"

def patch(rel, pairs):
    p = APP / rel
    s = p.read_text(encoding="utf-8")
    for old, new in pairs:
        if new in s and old not in s:
            continue
        assert old in s, f"missing in {rel}: {old[:60]}"
        s = s.replace(old, new, 1)
    p.write_text(s, encoding="utf-8")

# 1) TvPlayerScreen: touch tap shows/hides chrome without touching the player.
patch("ui/TvPlayerScreen.kt", [
    ("import androidx.compose.foundation.clickable\n",
     "import androidx.compose.foundation.clickable\nimport androidx.compose.foundation.gestures.detectTapGestures\n"),
    ("import androidx.compose.ui.input.key.type\n",
     "import androidx.compose.ui.input.key.type\nimport androidx.compose.ui.input.pointer.pointerInput\n"),
    ("""            modifier = Modifier.fillMaxSize(),
            update = {},
        )

        // 0.81.0: ربط المشغل بالعرض مرة واحدة لكل مشغل — من غير update.""",
     """            modifier = Modifier.fillMaxSize(),
            update = {},
        )

        // 0.88.4: الضغط باللمس على الشاشة يظهر/يخفي الشرايط بس — المشغل ما يتلمسش.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (errorText == null && !timerMenuOpen && !seekMenuOpen && !subsOpen && resumeAskMs <= 0L) {
                                if (chromeVisible) {
                                    chromeVisible = false
                                    selectedBar = -1
                                } else {
                                    chromeKey += 1
                                }
                            }
                        },
                    )
                },
        )

        // 0.81.0: ربط المشغل بالعرض مرة واحدة لكل مشغل — من غير update."""),
])

# 2) QuranScreen: no empty onAction on the selected tab.
patch("ui/QuranScreen.kt", [
    ('ChipButton(label = "التلاوة", selected = true, onAction = {})',
     'ChipButton(label = "التلاوة", selected = true, onAction = { mode = "listen" })'),
])

# 3) IbtihalatScreen: no dash placeholder in status line.
patch("ui/IbtihalatScreen.kt", [
    ('FaithStatus(text = "${active?.name ?: "—"} • ${active?.tracks?.size ?: 0} ابتهال")',
     'FaithStatus(text = active?.name?.let { "$it • ${active.tracks.size} ابتهال" } ?: "اختار ابتهال من القايمة")'),
])

# 4) ChannelWatchRow: blank badge label stays empty instead of a dash.
patch("ui/ChannelWatchRow.kt", [
    ('text = label.ifBlank { "—" },', 'text = label,'),
])

# 5) IptvScreen: no dash in loading progress line.
patch("ui/IptvScreen.kt", [
    ('"بيتم تحميل القنوات… ${if (percent >= 0) "$percent%" else "—"}"',
     '"بيتم تحميل القنوات…" + if (percent >= 0) " $percent%" else ""'),
])

# 6) version bump (above whatever is on main now).
g = ROOT / "app" / "build.gradle.kts"
s = g.read_text(encoding="utf-8")
m = re.search(r"versionCode\s*=\s*(\d+)", s)
assert m, "versionCode not found"
s = s[:m.start(1)] + str(int(m.group(1)) + 1) + s[m.end(1):]
m = re.search(r'versionName\s*=\s*"([^"]+)"', s)
assert m, "versionName not found"
name = m.group(1)
parts = name.rsplit(".", 1)
new_name = parts[0] + "." + str(int(parts[1]) + 1) if len(parts) == 2 and parts[1].isdigit() else name + ".1"
s = s[:m.start(1)] + new_name + s[m.end(1):]
g.write_text(s, encoding="utf-8")
print("patched, version", new_name)
