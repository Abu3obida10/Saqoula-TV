import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
DATA = "app/src/main/java/com/saqoula/tv/data"
UI = "app/src/main/java/com/saqoula/tv/ui"


def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


def save(rel, text):
    (ROOT / rel).write_text(text, encoding="utf-8")


def fail(label):
    print("PATCH FAILED: " + label)
    sys.exit(1)


def sub_once(text, old, new, label):
    count = text.count(old)
    if count != 1:
        fail(label + " (found " + str(count) + ")")
    return text.replace(old, new)


# 1) النسخة: فوق أي رقم على main وقت التشغيل + مكتبة zxing
rel = "app/build.gradle.kts"
gradle = read(rel)
code_match = re.search(r"versionCode\s*=\s*(\d+)", gradle)
name_match = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)"', gradle)
if not code_match or not name_match:
    fail("version anchors")
next_code = int(code_match.group(1)) + 1
next_name = str(int(name_match.group(1))) + "." + str(int(name_match.group(2)) + 1) + ".0"
gradle, hits = re.subn(r"(versionCode\s*=\s*)(\d+)", r"\g<1>" + str(next_code), gradle, count=1)
if hits != 1:
    fail("versionCode bump")
gradle, hits = re.subn(
    r'(versionName\s*=\s*")(\d+\.\d+\.\d+)(")',
    lambda m: m.group(1) + next_name + m.group(3),
    gradle,
    count=1,
)
if hits != 1:
    fail("versionName bump")
if "com.google.zxing" not in gradle:
    gradle, hits = re.subn(
        r'(    implementation\("androidx\.media3:media3-ui:[^"]+"\)\n)\}',
        r'\1\n    // 0.82.0: zxing لتوليد كود QR لاستيراد القوايم من الموبايل.\n'
        r'    implementation("com.google.zxing:core:3.5.3")\n}',
        gradle,
        count=1,
    )
    if hits != 1:
        fail("zxing dependency anchor")
save(rel, gradle)

# 2) سقوف الفهرس: مليون قناة وأكتر
rel = DATA + "/IptvRepository.kt"
repo = read(rel)
repo, c1 = re.subn(r"const val MAX_CHANNELS = [0-9_]+", "const val MAX_CHANNELS = 1_500_000", repo, count=1)
repo, c2 = re.subn(r"private const val MAX_GROUPS = [0-9_]+", "private const val MAX_GROUPS = 60_000", repo, count=1)
repo, c3 = re.subn(r"const val MAX_SEARCH_HITS = [0-9_]+", "const val MAX_SEARCH_HITS = 60_000", repo, count=1)
if min(c1, c2, c3) != 1:
    fail("index caps")
save(rel, repo)

# 3) شاشة القوايم: زرار QR + بحث في الحسابات
rel = UI + "/IptvPlaylistsScreen.kt"
panel = read(rel)
panel = sub_once(
    panel,
    "    onImport: () -> Unit,\n) {",
    "    onImport: () -> Unit,\n    onQr: () -> Unit,\n) {",
    "panel onQr param",
)
panel = sub_once(
    panel,
    '                SmallButton(label = "استيراد من ملف", enabled = idle, onAction = onImport)',
    '                SmallButton(label = "استيراد من ملف", enabled = idle, onAction = onImport)\n'
    '                SmallButton(label = "استيراد من الموبايل (QR)", enabled = idle, onAction = onQr)',
    "qr button",
)
panel = sub_once(
    panel,
    "    val idle = busyId == null",
    "    val idle = busyId == null\n\n"
    "    // 0.82.0: بحث في الحسابات لما يعدوا 8 (القايمة نفسها بتتمرر عادي).\n"
    '    var accountQuery by remember { mutableStateOf("") }\n'
    "    val shownAccounts = if (accountQuery.isBlank()) {\n"
    "        accounts\n"
    "    } else {\n"
    "        val needle = accountQuery.trim().lowercase()\n"
    "        accounts.filter { source ->\n"
    "            source.name.lowercase().contains(needle) ||\n"
    "                source.endpoint.lowercase().contains(needle) ||\n"
    "                source.user.orEmpty().lowercase().contains(needle)\n"
    "        }\n"
    "    }",
    "accounts search state",
)
panel = sub_once(
    panel,
    '                    items(items = accounts, key = { source -> "acc:" + source.id }) { source ->',
    '                    if (accounts.size > 8) {\n'
    '                        item(key = "acc-search") {\n'
    "                            FormField(\n"
    '                                label = "بحث في الحسابات (${shownAccounts.size} من ${accounts.size})",\n'
    "                                value = accountQuery,\n"
    '                                hint = "اسم الحساب أو السيرفر",\n'
    "                                onChange = { accountQuery = it },\n"
    "                            )\n"
    "                        }\n"
    "                    }\n"
    '                    items(items = shownAccounts, key = { source -> "acc:" + source.id }) { source ->',
    "accounts search ui",
)
save(rel, panel)

# 4) شاشة IPTV: مود QR + تمرير الأزرار
rel = UI + "/IptvScreen.kt"
screen = read(rel)
screen = sub_once(
    screen,
    "private enum class IptvMode { Playlists, Browser, AddM3u, AddXtream, Import }",
    "private enum class IptvMode { Playlists, Browser, AddM3u, AddXtream, Import, Qr }",
    "mode enum",
)
screen = sub_once(
    screen,
    "                            mode = IptvMode.Import\n                        },\n                    )",
    "                            mode = IptvMode.Import\n"
    "                        },\n"
    "                        onQr = {\n"
    "                            note = null\n"
    "                            mode = IptvMode.Qr\n"
    "                        },\n"
    "                    )",
    "panel onQr wiring",
)
screen = sub_once(
    screen,
    "                    IptvMode.Browser -> {",
    "                    IptvMode.Qr -> IptvQrImportPanel(\n"
    "                        onClose = {\n"
    "                            note = null\n"
    "                            mode = IptvMode.Playlists\n"
    "                        },\n"
    "                        onImported = {\n"
    "                            scope.launch {\n"
    "                                sources = withContext(Dispatchers.IO) { IptvSources.list(context) }\n"
    "                                reloadToken += 1\n"
    "                            }\n"
    "                        },\n"
    "                    )\n\n"
    "                    IptvMode.Browser -> {",
    "qr branch",
)
save(rel, screen)

print("PATCH OK: versionCode=" + str(next_code) + " versionName=" + next_name)
