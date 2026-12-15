#!/usr/bin/env python3
"""0.63.0: يصلّح صف التطبيقات في HomeScreen.kt ويرفع رقم النسخة، وبعدها بيشيل ملفاته هو."""
import re
from pathlib import Path

HOME = Path("app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt")
GRADLE = Path("app/build.gradle.kts")
NEW_BLOCK = Path("scripts/apps_row_new.kt")

src = HOME.read_text(encoding="utf-8")
start = src.index("/** تطبيق معروف بيظهر في صف الرئيسية")
end = src.index("/**\n * شريط الأخبار العاجلة — 0.38.0")
assert start < end, "anchors"
block = NEW_BLOCK.read_text(encoding="utf-8").rstrip("\n")
src = src[:start] + block + "\n\n" + src[end:]

imp = "import androidx.compose.ui.text.style.TextAlign\n"
assert src.count(imp) == 1, "import anchor"
if "import androidx.compose.ui.text.style.TextOverflow" not in src:
    src = src.replace(imp, imp + "import androidx.compose.ui.text.style.TextOverflow\n", 1)

old_comment = "// 4) صف التطبيقات — 13%: 4 أبواب دين + 9 تطبيقات في صف واحد."
assert src.count(old_comment) == 1, "band comment anchor"
src = src.replace(
    old_comment,
    "// 4) صف التطبيقات — 15%: 4 أبواب دين + 9 تطبيقات، 13 خانة في صف واحد.",
    1,
)

HOME.write_text(src, encoding="utf-8")

g = GRADLE.read_text(encoding="utf-8")
code = int(re.search(r"versionCode\s*=\s*(\d+)", g).group(1))
name = re.search(r'versionName\s*=\s*"([^"]+)"', g).group(1)
parts = name.split(".")
new_name = f"{parts[0]}.{int(parts[1]) + 1}.0"
g = g.replace(f"versionCode = {code}", f"versionCode = {code + 1}", 1)
g = g.replace(f'versionName = "{name}"', f'versionName = "{new_name}"', 1)
GRADLE.write_text(g, encoding="utf-8")
print(f"versionCode {code} -> {code + 1} | versionName {name} -> {new_name}")

for path in (NEW_BLOCK, Path("scripts/patch_apps_row.py"), Path(".github/workflows/patch-apps-row.yml")):
    if path.exists():
        path.unlink()
print("scaffolding removed")
