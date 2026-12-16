import pathlib, re, sys

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
def read(p): return (ROOT / p).read_text(encoding="utf-8")
def write(p, t):
    target = ROOT / p
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(t, encoding="utf-8")

def rep(text, old, new, label):
    c = text.count(old)
    if c != 1:
        sys.exit(f"ANCHOR FAIL {label} count={c}")
    return text.replace(old, new, 1)

# ---------- 1) strings.xml ----------
p = "app/src/main/res/values/strings.xml"
t = read(p)
t, n = re.subn(r'(<string name="app_name">).*?(</string>)', r'\1Espi TV\2', t)
if n != 1: sys.exit(f"strings app_name count={n}")
write(p, t)
print("ok strings.xml")

# ---------- 2) version bump (sed-style only) ----------
p = "app/build.gradle.kts"
t = read(p)
t, n1 = re.subn(r'versionCode\s*=\s*\d+', 'versionCode = 98', t, count=1)
t, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "0.84.0"', t, count=1)
if n1 != 1 or n2 != 1: sys.exit(f"version anchors {n1} {n2}")
write(p, t)
print("ok version 0.84.0/98")

# ---------- 3) AndroidManifest.xml ----------
p = "app/src/main/AndroidManifest.xml"
t = read(p)
t = rep(
    t,
    '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />',
    '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n\n'
    '    <!-- 0.84.0: الجزيرة الديناميكية فوق كل التطبيقات وفوق شاشة النظام -->\n'
    '    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />',
    "overlay permission",
)
t = rep(t, 'android:banner="@drawable/app_banner_v2"', 'android:banner="@drawable/app_banner_espi"', "banner")
t = rep(
    t,
    'android:icon="@drawable/ic_saqoula_icon"',
    'android:icon="@mipmap/ic_launcher"\n        android:roundIcon="@mipmap/ic_launcher_round"',
    "icon",
)
t = rep(t, 'android:launchMode="singleTop"', 'android:excludeFromRecents="true"\n            android:launchMode="singleTask"', "launchMode")
t = rep(
    t,
    '            android:screenOrientation="landscape">\n'
    '            <intent-filter>\n'
    '                <action android:name="android.intent.action.MAIN" />\n'
    '                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />\n'
    '            </intent-filter>',
    '            android:screenOrientation="landscape"\n'
    '            android:stateNotNeeded="true">\n'
    '            <!-- 0.84.0: HOME مع DEFAULT و LAUNCHER — Espi TV هو شاشة التلفزيون الأساسية -->\n'
    '            <intent-filter>\n'
    '                <action android:name="android.intent.action.MAIN" />\n'
    '                <category android:name="android.intent.category.HOME" />\n'
    '                <category android:name="android.intent.category.DEFAULT" />\n'
    '                <category android:name="android.intent.category.LAUNCHER" />\n'
    '            </intent-filter>\n'
    '            <intent-filter>\n'
    '                <action android:name="android.intent.action.MAIN" />\n'
    '                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />\n'
    '            </intent-filter>',
    "home intent-filter",
)
service_block = (
    '        <!-- 0.84.0: خدمة الدخول بتاعة شاشة «Espi TV شاشتك الرئيسية» -->\n'
    '        <service\n'
    '            android:name=".home.TvHomeOverrideService"\n'
    '            android:exported="true"\n'
    '            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">\n'
    '            <intent-filter>\n'
    '                <action android:name="android.accessibilityservice.AccessibilityService" />\n'
    '            </intent-filter>\n'
    '            <meta-data\n'
    '                android:name="android.accessibilityservice"\n'
    '                android:resource="@xml/accessibility_service_config" />\n'
    '        </service>\n\n'
)
t = rep(t, '        <provider\n', service_block + '        <provider\n', "provider anchor")
write(p, t)
print("ok AndroidManifest.xml")

# ---------- 4) FixturesRepository.kt ----------
p = "app/src/main/java/com/saqoula/tv/data/FixturesRepository.kt"
t = read(p)
t = rep(
    t,
    '    val satellites: List<FixtureSatellite> = emptyList(),\n    val commentator: String? = null,',
    '    val satellites: List<FixtureSatellite> = emptyList(),\n'
    '    /** 0.84.0: كل القنوات اللي بتنقل الماتش (channels في fixtures.json). */\n'
    '    val channels: List<MatchChannel> = emptyList(),\n'
    '    val commentator: String? = null,',
    "Fixture.channels field",
)
t = rep(
    t,
    '                satellites = satellitesFrom(item),\n                commentator = textOrNull(item,',
    '                satellites = satellitesFrom(item),\n'
    '                channels = channelsFrom(item),\n'
    '                commentator = textOrNull(item,',
    "Fixture.channels parse",
)
helper = '''/**
 * 0.84.0: قناة واحدة من قايمة channels بتاعة المباراة في fixtures.json:
 * {name, name_ar, name_en, platform, commentator, satellites}. 
 */
data class MatchChannel(
    val name: String? = null,
    val nameAr: String? = null,
    val nameEn: String? = null,
    val platform: String? = null,
    val commentator: String? = null,
    val satellites: List<FixtureSatellite> = emptyList(),
)

private fun channelsFrom(item: JSONObject): List<MatchChannel> {
    val array = runCatching { item.optJSONArray("channels") }.getOrNull() ?: return emptyList()
    val result = mutableListOf<MatchChannel>()
    for (index in 0 until array.length()) {
        val entry = runCatching { array.optJSONObject(index) }.getOrNull() ?: continue
        val nameEn = textOrNull(entry, "name_en")
        val nameAr = textOrNull(entry, "name_ar", "name")
        val name = textOrNull(entry, "name", "name_ar", "name_en") ?: continue
        val satellites = mutableListOf<FixtureSatellite>()
        val sats = runCatching { entry.optJSONArray("satellites") }.getOrNull()
        if (sats != null) {
            for (j in 0 until sats.length()) {
                val satEntry = runCatching { sats.optJSONObject(j) }.getOrNull() ?: continue
                val satName = textOrNull(satEntry, "sat", "satellite", "name")
                val position = textOrNull(satEntry, "position")
                val sat = listOfNotNull(satName, position).joinToString(" ").trim().ifEmpty { null }
                var tp = textOrNull(satEntry, "tp", "transponder", "freq", "frequency")
                if (tp == null) {
                    val frequency = satEntry.optString("frequency").trim()
                    if (frequency.isNotEmpty()) {
                        val polarity = satEntry.optString("polarity").trim()
                        val symbolRate = satEntry.optString("symbol_rate").trim()
                        tp = listOf(frequency, polarity, symbolRate)
                            .filter { it.isNotEmpty() }
                            .joinToString(" ")
                    }
                }
                if (sat != null || tp != null) {
                    satellites += FixtureSatellite(sat = sat, tp = tp)
                }
            }
        }
        result += MatchChannel(
            name = name,
            nameAr = nameAr ?: name,
            nameEn = nameEn,
            platform = textOrNull(entry, "platform"),
            commentator = textOrNull(entry, "commentator", "commentator_ar"),
            satellites = satellites,
        )
    }
    return result
}

'''
t = rep(t, 'private fun intOrNull(item: JSONObject, key: String): Int? =', helper + 'private fun intOrNull(item: JSONObject, key: String): Int? =', "intOrNull anchor")
write(p, t)
print("ok FixturesRepository.kt")

# ---------- 5) MainActivity.kt ----------
p = "app/src/main/java/com/saqoula/tv/MainActivity.kt"
t = read(p)
t = rep(
    t,
    'import com.saqoula.tv.ui.HomeScreen\n',
    'import com.saqoula.tv.ui.HomeLauncher\n'
    'import com.saqoula.tv.ui.HomeScreen\n'
    'import com.saqoula.tv.ui.HomeSetupScreen\n'
    'import com.saqoula.tv.ui.MatchChannelsScreen\n',
    "MainActivity imports",
)
t = rep(
    t,
    '    data object Settings : Screen()\n',
    '    data object Settings : Screen()\n\n'
    '    /** 0.84.0: «Espi TV شاشتك الرئيسية» — اللانشر وفوق التطبيقات وخدمة الدخول. */\n'
    '    data object HomeSetup : Screen()\n\n'
    '    /** 0.84.0: «قنوات المباراة» — قنوات الماتش ده بس بالقمر والتردد. */\n'
    '    data class MatchChannels(val fixtureKey: String) : Screen()\n',
    "Screen entries",
)
t = rep(
    t,
    '            is Screen.Settings -> listOf("settings")\n',
    '            is Screen.Settings -> listOf("settings")\n'
    '            is Screen.HomeSetup -> listOf("homesetup")\n'
    '            is Screen.MatchChannels -> listOf("matchchannels", screen.fixtureKey)\n',
    "saver save",
)
t = rep(
    t,
    '            "channels" -> Screen.Channels(saved.getOrElse(1) { "" })\n            "player" -> Screen.Player\n',
    '            "channels" -> Screen.Channels(saved.getOrElse(1) { "" })\n'
    '            "homesetup" -> Screen.HomeSetup\n'
    '            "matchchannels" -> Screen.MatchChannels(saved.getOrElse(1) { "" })\n'
    '            "player" -> Screen.Player\n',
    "saver restore",
)
t = rep(
    t,
    '        readNotificationIntent(intent)\n        setContent {',
    '        readNotificationIntent(intent)\n'
    '        // 0.84.0: فحص اللانشر الافتراضي وصلاحية «فوق التطبيقات».\n'
    '        HomeLauncher.refresh(this)\n'
    '        setContent {',
    "onCreate refresh",
)
t = rep(
    t,
    '    // الصوت بيتقفل لما التطبيق يخرج من الشاشة: مفيش تشغيل في الخلفية ولا Service.\n    override fun onStop() {',
    '    /** 0.84.0: كل رجوع للتطبيق بيعيد فحص اللانشر والصلاحية. */\n'
    '    override fun onResume() {\n'
    '        super.onResume()\n'
    '        HomeLauncher.refresh(this)\n'
    '    }\n'
    '\n'
    '    // الصوت بيتقفل لما التطبيق يخرج من الشاشة: مفيش تشغيل في الخلفية ولا Service.\n    override fun onStop() {',
    "onResume",
)
t = rep(
    t,
    '            is Screen.Settings -> Screen.Home\n',
    '            is Screen.Settings -> Screen.Home\n'
    '            is Screen.HomeSetup -> Screen.Settings\n'
    '            is Screen.MatchChannels ->\n'
    '                Screen.FixtureDetails((screen as Screen.MatchChannels).fixtureKey)\n',
    "back target",
)
t = rep(
    t,
    '            backStamp[0] = 0L\n            (context as? Activity)?.finish()\n        } else {',
    '            backStamp[0] = 0L\n'
    '            // 0.84.0: لو التطبيق هو لانشر التلفزيون، الرجوع على الرئيسية مبيخرجوش منه.\n'
    '            if (HomeLauncher.isDefaultHome) {\n'
    '                Toast.makeText(context, "Espi TV شاشتك الرئيسية — مفيش خروج بالرجوع", Toast.LENGTH_SHORT).show()\n'
    '            } else {\n'
    '                (context as? Activity)?.finish()\n'
    '            }\n'
    '        } else {',
    "home exit",
)
t = rep(
    t,
    '                onOpenChannels = { name -> screen = Screen.Channels(name.orEmpty()) },',
    '                onOpenChannels = { _ -> screen = Screen.MatchChannels(current.fixtureKey) },',
    "fixture channels open",
)
t = rep(
    t,
    '            is Screen.Settings -> SettingsScreen(\n'
    '                onBack = { screen = Screen.Home },\n'
    '                onOpenDiagnostics = { screen = Screen.Diagnostics },\n'
    '                onOpenIptv = { screen = Screen.Iptv },\n'
    '                onOpenAbout = { screen = Screen.About },\n'
    '            )\n',
    '            is Screen.Settings -> SettingsScreen(\n'
    '                onBack = { screen = Screen.Home },\n'
    '                onOpenDiagnostics = { screen = Screen.Diagnostics },\n'
    '                onOpenIptv = { screen = Screen.Iptv },\n'
    '                onOpenAbout = { screen = Screen.About },\n'
    '                onOpenHomeSetup = { screen = Screen.HomeSetup },\n'
    '            )\n'
    '\n'
    '            is Screen.HomeSetup -> HomeSetupScreen(\n'
    '                onBack = { screen = Screen.Settings },\n'
    '            )\n'
    '\n'
    '            is Screen.MatchChannels -> MatchChannelsScreen(\n'
    '                fixtureKey = current.fixtureKey,\n'
    '                onBack = { screen = Screen.FixtureDetails(current.fixtureKey) },\n'
    '            )\n',
    "render screens",
)
write(p, t)
print("ok MainActivity.kt")

# ---------- 6) SettingsScreen.kt ----------
p = "app/src/main/java/com/saqoula/tv/ui/SettingsScreen.kt"
t = read(p)
t = rep(
    t,
    '    onOpenAbout: () -> Unit = {},\n) {',
    '    onOpenAbout: () -> Unit = {},\n    onOpenHomeSetup: () -> Unit = {},\n) {',
    "SettingsScreen param",
)
t = rep(
    t,
    'else -> SystemSection(onOpenDiagnostics = onOpenDiagnostics, onOpenAbout = onOpenAbout)',
    'else -> SystemSection(\n'
    '                                onOpenDiagnostics = onOpenDiagnostics,\n'
    '                                onOpenAbout = onOpenAbout,\n'
    '                                onOpenHomeSetup = onOpenHomeSetup,\n'
    '                            )',
    "SystemSection call",
)
t = rep(
    t,
    'private fun SystemSection(onOpenDiagnostics: () -> Unit, onOpenAbout: () -> Unit) {\n    SettingsCard(title = "فحص النظام") {',
    'private fun SystemSection(\n'
    '    onOpenDiagnostics: () -> Unit,\n'
    '    onOpenAbout: () -> Unit,\n'
    '    onOpenHomeSetup: () -> Unit = {},\n'
    ') {\n'
    '    SettingsCard(title = "Espi TV شاشتك الرئيسية") {\n'
    '        Text(\n'
    '            text = "خلّي Espi TV لانشر التلفزيون: الشاشة الرئيسية، الرسم فوق التطبيقات، وخدمة الدخول.",\n'
    '            color = Muted,\n'
    '            fontSize = 10.sp,\n'
    '            maxLines = 2,\n'
    '            overflow = TextOverflow.Ellipsis,\n'
    '        )\n'
    '        ChipButton(label = "فعّل الشاشة الرئيسية", onAction = onOpenHomeSetup)\n'
    '    }\n'
    '\n'
    '    SettingsCard(title = "فحص النظام") {',
    "SystemSection body",
)
t = rep(t, '"Saqoula TV • النسخة "', '"Espi TV • النسخة "', "settings app name")
write(p, t)
print("ok SettingsScreen.kt")

# ---------- 7) اسم التطبيق في نصوص app/src/main ----------
renamed = 0
for path in (ROOT / "app/src/main").rglob("*.kt"):
    text = path.read_text(encoding="utf-8")
    if "ريال TV" in text:
        renamed += text.count("ريال TV")
        path.write_text(text.replace("ريال TV", "Espi TV"), encoding="utf-8")
        print("renamed in", path.relative_to(ROOT))
about = ROOT / "app/src/main/java/com/saqoula/tv/ui/AboutScreen.kt"
if about.exists():
    text = about.read_text(encoding="utf-8")
    text = text.replace('"Real TV"', '"Espi TV"')
    text = text.replace(
        'private val changelog: List<Pair<String, String>> = listOf(\n    "0.82.0" to',
        'private val changelog: List<Pair<String, String>> = listOf(\n'
        '    "0.84.0" to "اسم التطبيق Espi TV باللوجو الجديد + اللانشر الأساسي وشاشة التفعيل + شاشة قنوات المباراة",\n'
        '    "0.82.0" to',
    )
    about.write_text(text, encoding="utf-8")
print("renamed total:", renamed)
print("ALL PATCHES OK")
