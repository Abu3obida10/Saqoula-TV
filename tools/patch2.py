"""تصحيحات صغيرة بعد الباتش الأساسي: import ناقص + نوع في الطقس."""
import os

UI = "app/src/main/java/com/saqoula/tv/ui"


def patch(rel, old, new, count=1):
    path = os.path.join(UI, rel)
    with open(path, encoding="utf-8") as handle:
        text = handle.read()
    got = text.count(old)
    if got != count:
        raise SystemExit("FAIL2 %s: expected %d, found %d for <<%s>>" % (rel, count, got, old[:90]))
    with open(path, "w", encoding="utf-8") as handle:
        handle.write(text.replace(old, new))


# FaithShell: الهيدر بقى بيستعمل clipToBounds ومحتاج الـimport.
patch(
    "FaithShell.kt",
    "import androidx.compose.ui.focus.onFocusChanged",
    "import androidx.compose.ui.draw.clipToBounds\nimport androidx.compose.ui.focus.onFocusChanged",
)

# الطقس: isNullOrBlank مش بيعمل smart-cast لـString، فاللي بيتعرض هو shown.
patch(
    "WeatherDetailScreen.kt",
    "    // الحقل الناقص سطره يختفي — مش «—» على الشاشة.\n    if (value.isNullOrBlank()) return",
    "    // الحقل الناقص سطره يختفي — مش «—» على الشاشة.\n    val shown: String = value?.takeIf { it.isNotBlank() } ?: return",
)

patch(
    "WeatherDetailScreen.kt",
    "            text = value,",
    "            text = shown,",
)

print("PATCH2 DONE")
