#!/usr/bin/env python3
import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".").resolve()
TPL = Path(sys.argv[2] if len(sys.argv) > 2 else Path(__file__).parent).resolve()

APP = ROOT / "app" / "src" / "main" / "java" / "com" / "saqoula" / "tv"


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def write(path: Path, text: str) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8")


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"PATCH FAILED ({label}): expected 1 match, found {count}")
    return text.replace(old, new)


write(APP / "data" / "HomeAppsStore.kt", read(TPL / "HomeAppsStore.kt"))
write(APP / "data" / "AppsRepository.kt", read(TPL / "AppsRepository.kt"))
write(APP / "ui" / "HomeAppsRow.kt", read(TPL / "HomeAppsRow.kt"))

home_path = APP / "ui" / "HomeScreen.kt"
home = read(home_path)
home = replace_once(
    home,
    "    val apps = remember { AppsRepository.launchableApps(context) }\n",
    "",
    "home-remove-apps-val",
)
home = replace_once(
    home,
    "    var searchOpen by remember { mutableStateOf(false) }\n",
    "    var searchOpen by remember { mutableStateOf(false) }\n"
    "    // 0.90.x: شاشة «إضافة تطبيق» — المستخدم هو اللي بيختار تطبيقات الرئيسية.\n"
    "    var appsPickerOpen by remember { mutableStateOf(false) }\n",
    "home-apps-picker-state",
)
home = replace_once(
    home,
    "    BackHandler(enabled = searchOpen) { searchOpen = false }\n",
    "    BackHandler(enabled = searchOpen) { searchOpen = false }\n"
    "    BackHandler(enabled = appsPickerOpen) { appsPickerOpen = false }\n",
    "home-apps-picker-back",
)
home = replace_once(
    home,
    "                        HomeAppsRow(\n"
    "                            apps = apps,\n"
    "                            context = context,\n"
    "                        )\n",
    "                        HomeAppsRow(\n"
    "                            context = context,\n"
    "                            pickerOpen = appsPickerOpen,\n"
    "                            onOpenPicker = { appsPickerOpen = true },\n"
    "                        )\n",
    "home-apps-row-call",
)
home = replace_once(
    home,
    "            if (searchOpen) {\n"
    "                SearchOverlay(\n"
    "                    onClose = { searchOpen = false },\n"
    "                    onOpenRoute = onOpenRoute,\n"
    "                )\n"
    "            }\n",
    "            if (searchOpen) {\n"
    "                SearchOverlay(\n"
    "                    onClose = { searchOpen = false },\n"
    "                    onOpenRoute = onOpenRoute,\n"
    "                )\n"
    "            }\n\n"
    "            // 0.90.x: شاشة إضافة تطبيقات الرئيسية — فوق الرئيسية وشغالة بالريموت.\n"
    "            if (appsPickerOpen) {\n"
    "                HomeAppsPickerOverlay(\n"
    "                    onClose = { appsPickerOpen = false },\n"
    "                )\n"
    "            }\n",
    "home-apps-picker-overlay",
)
write(home_path, home)

main_path = APP / "MainActivity.kt"
main = read(main_path)
main = replace_once(
    main,
    "import com.saqoula.tv.data.FavoritesRepository\n",
    "import com.saqoula.tv.data.FavoritesRepository\n"
    "import com.saqoula.tv.data.HomeAppsStore\n",
    "main-import",
)
main = replace_once(
    main,
    "        FavoritesRepository.load(this)\n",
    "        FavoritesRepository.load(this)\n"
    "        // 0.90.x: تطبيقات الرئيسية اللي المستخدم ضافها بنفسه (SharedPreferences).\n"
    "        HomeAppsStore.load(this)\n",
    "main-load",
)
write(main_path, main)

gradle_path = ROOT / "app" / "build.gradle.kts"
gradle = read(gradle_path)
code_match = re.search(r"versionCode\s*=\s*(\d+)", gradle)
name_match = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', gradle)
if not code_match or not name_match:
    raise SystemExit("VERSION BUMP FAILED: versionCode/versionName not found")
old_code = int(code_match.group(1))
new_code = old_code + 1
major, minor, patch = (int(x) for x in name_match.groups())
old_name = f"{major}.{minor}.{patch}"
new_name = f"{major}.{minor}.{patch + 1}"
gradle = replace_once(
    gradle,
    f"versionCode = {old_code}",
    f"versionCode = {new_code}",
    "version-code",
)
gradle = replace_once(
    gradle,
    f'versionName = "{old_name}"',
    f'versionName = "{new_name}"',
    "version-name",
)
write(gradle_path, gradle)
print(f"OK version {old_name} ({old_code}) -> {new_name} ({new_code})")
