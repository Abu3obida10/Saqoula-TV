"""باتش مؤقت: حالات فاضية/تحميل/خطأ + هوامش 8dp + هيدر 46dp في 14 شاشة."""
import os
import re

UI = "app/src/main/java/com/saqoula/tv/ui"
GRADLE = "app/build.gradle.kts"
changed = {}


def read(rel):
    with open(os.path.join(UI, rel), encoding="utf-8") as handle:
        return handle.read()


def write(rel, text):
    with open(os.path.join(UI, rel), "w", encoding="utf-8") as handle:
        handle.write(text)


def patch(rel, old, new, count=1):
    text = read(rel)
    got = text.count(old)
    if got != count:
        raise SystemExit("FAIL %s: expected %d, found %d for <<%s>>" % (rel, count, got, old[:90]))
    write(rel, text.replace(old, new))
    changed[rel] = changed.get(rel, 0) + got


def sub(rel, old, new, count=None):
    text = read(rel)
    got = text.count(old)
    if count is not None and got != count:
        raise SystemExit("FAIL %s: expected %d, found %d for <<%s>>" % (rel, count, got, old[:90]))
    if got:
        write(rel, text.replace(old, new))
        changed[rel] = changed.get(rel, 0) + got


# ---------- 1) FaithShell: هيدر 46dp بخلفية صلبة + خطوط أكبر ----------
patch("FaithShell.kt", "const val FAITH_HEADER_DP = 44", "const val FAITH_HEADER_DP = 46")

patch(
    "FaithShell.kt",
    """            .height(FAITH_HEADER_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.End,""",
    """            .height(FAITH_HEADER_DP.dp)
            .clipToBounds()
            .background(Color(0xF20B1220)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.End,""",
)

patch(
    "FaithShell.kt",
    """                    color = Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra?.let { it() }""",
    """                    color = Muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        extra?.let { it() }""",
)

patch(
    "FaithShell.kt",
    """                fontSize = 15.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,""",
    """                fontSize = 16.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Normal,""",
)

sub(
    "FaithShell.kt",
    "import androidx.compose.foundation.layout.weight",
    "import androidx.compose.foundation.layout.weight",
)

# ---------- 2) الأخبار ----------
patch(
    "NewsScreen.kt",
    """    var loaded by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf<GoalClip?>(null) }""",
    """    var loaded by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<GoalClip?>(null) }""",
)

patch(
    "NewsScreen.kt",
    """    LaunchedEffect(Unit) {
        items = RemoteData.newsItems().orEmpty()""",
    """    LaunchedEffect(attempt) {
        loaded = false
        items = RemoteData.newsItems().orEmpty()""",
)

patch(
    "NewsScreen.kt",
    """                    loaded -> Text(
                        text = "مفيش أخبار متاحة دلوقتي — جرّب تاني بعد شوية",
                        color = SoftWhite,
                        fontSize = 15.sp,
                    )

                    else -> Text(
                        text = "بنجهّز الأخبار…",
                        color = Muted,
                        fontSize = 15.sp,
                    )""",
    """                    loaded -> TvEmptyState(
                        icon = "🗞",
                        title = "مفيش أخبار واصلة لسه",
                        hint = "الأخبار بتتبنى كل نص ساعة من كووورة والجزيرة — لو النت فاصل هتظهر آخر نسخة محفوظة",
                        actionLabel = "حدّث البيانات",
                        onAction = { attempt += 1 },
                        tech = "news.json • ${items.size} خبر",
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )

                    else -> TvLoadingState(
                        label = "بنجيب الأخبار…",
                        rows = 7,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    )""",
)

# ---------- 3) الإذاعات ----------
patch(
    "RadioScreen.kt",
    """                loading && radios.isEmpty() -> Text(
                    text = "بنجيب الإذاعات…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )""",
    """                loading && radios.isEmpty() -> TvLoadingState(
                    label = "بنجيب الإذاعات…",
                    rows = 7,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )""",
)

patch(
    "RadioScreen.kt",
    """                shown.isEmpty() -> ErrorPanelState(
                    title = "قايمة الإذاعات مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )""",
    """                shown.isEmpty() -> TvErrorState(
                    title = "قايمة الإذاعات مش واصلة",
                    message = FriendlyError.noConnection(),
                    tech = "radios.json • محاولة $attempt",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )""",
)

# ---------- 4) القرّاء ----------
patch(
    "RecitersScreen.kt",
    """                loading && shown.isEmpty() -> Text(
                    text = "بنجيب قايمة القرّاء…",
                    color = Muted,
                    fontSize = SaqoulaType.body,
                )""",
    """                loading && shown.isEmpty() -> TvLoadingState(
                    label = "بنجيب قايمة القرّاء…",
                    rows = 8,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )""",
)

patch(
    "RecitersScreen.kt",
    """                shown.isEmpty() -> ErrorPanelState(
                    title = "قايمة القرّاء مش واصلة",
                    message = FriendlyError.noConnection(),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )""",
    """                shown.isEmpty() -> TvErrorState(
                    title = "قايمة القرّاء مش واصلة",
                    message = FriendlyError.noConnection(),
                    tech = "reciters.json • محاولة $attempt",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )""",
)

# ---------- 5) الابتهالات ----------
patch(
    "EbtihalatScreen.kt",
    "    val tracks = remember { EbtihalatRepository.fromAsset(context) }",
    "    var attempt by remember { mutableStateOf(0) }\n    val tracks = remember(attempt) { EbtihalatRepository.fromAsset(context) }",
)

patch(
    "EbtihalatScreen.kt",
    """                ErrorPanelState(
                    title = "الابتهالات مش موجودة",
                    message = "ملف الابتهالات مش مقروء في النسخة دي — جرّب تحديث التطبيق.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )""",
    """                TvEmptyState(
                    icon = "🎧",
                    title = "مفيش ابتهالات لسه",
                    hint = "ملف الابتهالات مش مقروء في النسخة دي — حاول تاني، ولو فضل فاضي حمّل النسخة من جديد.",
                    actionLabel = "حاول تاني",
                    onAction = { attempt += 1 },
                    tech = "assets/ebtihalat • 0 ابتهال",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )""",
)

# ---------- 6) الأذكار ----------
patch(
    "AthkarScreen.kt",
    """                ErrorPanelState(
                    title = "ملف الأذكار مش موجود في التطبيق",
                    message = "الملف اللي فيه الأذكار مش مقروء دلوقتي. جرّب تحمّل النسخة من الأول، أو افتح الشاشة تاني.",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onRetry = { attempt += 1 },
                )""",
    """                TvEmptyState(
                    icon = "📿",
                    title = "مفيش أذكار لسه",
                    hint = "ملف الأذكار مش مقروء دلوقتي — جرّب تحدّث أو حاول تاني.",
                    actionLabel = "حاول تاني",
                    onAction = { attempt += 1 },
                    tech = "assets/athkar • 0 ذكر",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )""",
)

# ---------- 7) كل التطبيقات ----------
patch(
    "AllAppsScreen.kt",
    "    val apps = remember { AppsRepository.launchableApps(context) }",
    "    var attempt by remember { mutableStateOf(0) }\n    val apps = remember(attempt) { AppsRepository.launchableApps(context) }",
)

patch(
    "AllAppsScreen.kt",
    """            if (apps.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "مفيش تطبيقات ظاهرة على الجهاز دلوقتي",
                        color = Muted,
                        fontSize = 15.sp,
                    )
                }
            } else {""",
    """            if (apps.isEmpty()) {
                TvEmptyState(
                    icon = "▦",
                    title = "مفيش تطبيقات ظاهرة لسه",
                    hint = "الجهاز مش معلن عن تطبيقات بتفتح من هنا — جرّب تحديث القايمة.",
                    actionLabel = "حدّث القايمة",
                    onAction = { attempt += 1 },
                    tech = "launchableApps • 0 تطبيق",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {""",
)

# ---------- 8) القرآن ----------
patch(
    "QuranScreen.kt",
    "    var loading by remember { mutableStateOf(reciters.isEmpty()) }",
    "    var loading by remember { mutableStateOf(reciters.isEmpty()) }\n    var attempt by remember { mutableStateOf(0) }",
)

patch(
    "QuranScreen.kt",
    """    LaunchedEffect(Unit) {
        if (reciters.isNotEmpty()) return@LaunchedEffect""",
    """    LaunchedEffect(attempt) {
        if (reciters.isNotEmpty() && attempt == 0) return@LaunchedEffect""",
)

patch("QuranScreen.kt", """            Spacer(Modifier.height(6.dp))

            Row(""", """            Row(""")

patch(
    "QuranScreen.kt",
    """                        loading -> Text(
                            text = "بنجيب قايمة القرّاء…",
                            color = Muted,
                            fontSize = 13.sp,
                        )

                        reciter == null -> Text(
                            text = "قايمة القرّاء محتاجة إنترنت أول مرة، جرّب تاني بعد شوية",
                            color = Muted,
                            fontSize = 13.sp,
                        )

                        surahs.isEmpty() -> Text(
                            text = "القارئ ده لسه مفيش له سور متاحة",
                            color = Muted,
                            fontSize = 13.sp,
                        )""",
    """                        loading -> TvLoadingState(
                            label = "بنجيب قايمة القرّاء…",
                            rows = 6,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )

                        reciter == null -> TvEmptyState(
                            icon = "📖",
                            title = "مفيش قرّاء متاحين لسه",
                            hint = "قايمة القرّاء محتاجة إنترنت أول مرة — حاول تاني بعد شوية.",
                            actionLabel = "حاول تاني",
                            onAction = { attempt += 1 },
                            tech = "reciters.json • 0 قارئ",
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )

                        surahs.isEmpty() -> TvEmptyState(
                            icon = "📖",
                            title = "مفيش سور لسه للقارئ ده",
                            hint = "ملف الرواية ممكن يكون ناقص — جرّب رواية تانية من فوق.",
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )""",
)

# ---------- 9) الوسائط ----------
sub(
    "MediaScreen.kt",
    "import androidx.compose.foundation.layout.padding\n",
    "import androidx.compose.foundation.layout.padding\nimport androidx.compose.foundation.layout.size\n",
)
sub(
    "MediaScreen.kt",
    "import androidx.compose.ui.unit.dp\n",
    "import androidx.compose.ui.unit.dp\nimport androidx.compose.ui.unit.sp\n",
)

patch(
    "MediaScreen.kt",
    """                        folder == null -> EmptyMediaCard(
                            title = "مفيش مجلد مختار",""",
    """                        folder == null -> EmptyMediaCard(
                            icon = "📁",
                            title = "مفيش مجلد مختار",""",
)

patch(
    "MediaScreen.kt",
    """                        files.isEmpty() -> EmptyMediaCard(
                            title = "المجلد فاضي",""",
    """                        files.isEmpty() -> EmptyMediaCard(
                            icon = "🎬",
                            title = "المجلد فاضي",""",
)

patch(
    "MediaScreen.kt",
    """                        scanning -> Text(
                            text = "بنقرا المجلد وبنلمّ الفيديو والصوت…",
                            color = Muted,
                            fontSize = SaqoulaType.body,
                        )""",
    """                        scanning -> TvLoadingState(
                            label = "بنقرا المجلد وبنلمّ الفيديو والصوت…",
                            rows = 7,
                            modifier = Modifier.fillMaxWidth(),
                        )""",
)

patch(
    "MediaScreen.kt",
    """private fun EmptyMediaCard(
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
) {""",
    """private fun EmptyMediaCard(
    title: String,
    text: String,
    primary: String,
    onPrimary: () -> Unit,
    icon: String = "🎬",
) {""",
)

patch(
    "MediaScreen.kt",
    """        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )""",
    """        Box(
            modifier = Modifier
                .size(76.dp)
                .background(Gold.copy(alpha = 0.12f), RoundedCornerShape(SaqoulaRadius.M))
                .border(1.dp, Gold.copy(alpha = 0.45f), RoundedCornerShape(SaqoulaRadius.M)),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = icon, fontSize = 34.sp, maxLines = 1)
        }
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = title,
            color = Gold,
            fontSize = SaqoulaType.title,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(SaqoulaSpace.S8))
        Text(
            text = text,
            color = Muted,
            fontSize = SaqoulaType.body,
            textAlign = TextAlign.Center,
        )""",
)

# ---------- 10) فحص النظام ----------
patch(
    "DiagnosticsScreen.kt",
    """            Row(
                modifier = Modifier.fillMaxWidth().height(HEADER_HEIGHT_DP.dp),""",
    """            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(CardNavyHigh, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),""",
)

sub(
    "DiagnosticsScreen.kt",
    "import androidx.compose.ui.Modifier\n",
    "import androidx.compose.ui.Modifier\nimport androidx.compose.ui.draw.clipToBounds\n",
)

patch(
    "DiagnosticsScreen.kt",
    "                modifier = Modifier.fillMaxWidth().weight(1f).padding(top = SaqoulaSpace.S8),",
    "                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds().padding(top = SaqoulaSpace.S8),",
)

# ---------- 11) المفضلة ----------
patch(
    "FavoritesScreen.kt",
    """            if (favorites.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                    ) {
                        Text(
                            text = "★",
                            color = Gold,
                            fontSize = SaqoulaType.score,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "افتح أي مباراة من «كل المباريات» واضغط «★» جنب اسم الفريق",
                            color = SoftWhite,
                            fontSize = SaqoulaType.body,
                        )
                        Text(
                            text = "الفرق المفضلة بتظهر هنا بمبارياتها الجاية",
                            color = Muted,
                            fontSize = SaqoulaType.caption,
                        )
                    }
                }
            } else {""",
    """            if (favorites.isEmpty()) {
                TvEmptyState(
                    icon = "★",
                    title = "مفيش فرق في المفضلة لسه",
                    hint = "افتح أي مباراة من «كل المباريات» واضغط «★» جنب اسم الفريق — الفرق هتظهر هنا بمبارياتها الجاية.",
                    actionLabel = "رجوع للمباريات",
                    onAction = onBack,
                    tech = "saqoula_favorites • 0 فريق",
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {""",
)

# ---------- 12) عن التطبيق ----------
patch(
    "AboutScreen.kt",
    """            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)""",
    """            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                ChipButton(label = "رجوع", onAction = onBack)""",
)

patch(
    "AboutScreen.kt",
    'private val changelog: List<Pair<String, String>> = listOf(\n    "0.60.0" to',
    'private val changelog: List<Pair<String, String>> = listOf(\n    "0.82.0" to "مراجعة شاملة: حالة فاضية وحالة تحميل وحالة خطأ في كل الشاشات، وهيدر 46dp ثابت، وهامش 8dp بس على كل حاجة",\n    "0.60.0" to',
)

# ---------- 13) الطقس ----------
patch(
    "WeatherDetailScreen.kt",
    """            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                WeatherChip(label = "رجوع", bold = true, onAction = onBack)""",
    """            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HEADER_HEIGHT_DP.dp)
                    .background(CardNavy, RoundedCornerShape(SaqoulaRadius.S))
                    .padding(horizontal = SaqoulaSpace.S8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
            ) {
                WeatherChip(label = "رجوع", bold = true, onAction = onBack)""",
)

patch(
    "WeatherDetailScreen.kt",
    """private fun DetailTile(label: String, value: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)""",
    """private fun DetailTile(label: String, value: String?, modifier: Modifier = Modifier) {
    // الحقل الناقص سطره يختفي — مش «—» على الشاشة.
    if (value.isNullOrBlank()) return
    val shape = RoundedCornerShape(SaqoulaRadius.S)""",
)

patch(
    "WeatherDetailScreen.kt",
    "            text = value ?: \"—\",",
    "            text = value,",
)

patch(
    "WeatherDetailScreen.kt",
    "            text = day.condition ?: \"—\",",
    "            text = day.condition.orEmpty(),",
)

patch(
    "WeatherDetailScreen.kt",
    "                text = \"مفيش توقعات محفوظة لسه — جرّب «تحديث» لما النت يرجع.\",",
    "                text = \"مفيش توقعات محفوظة لسه — دوس «تحديث» فوق لما النت يرجع، وهنعرض 5 أيام.\",",
)

# ---------- 14) قاعدة الهوامش والخطوط على كل الشاشات ----------
FILES = [
    "NewsScreen.kt", "ArticleScreen.kt", "MediaScreen.kt", "AllAppsScreen.kt",
    "AboutScreen.kt", "WeatherDetailScreen.kt", "QuranScreen.kt", "RecitersScreen.kt",
    "RadioScreen.kt", "EbtihalatScreen.kt", "AthkarScreen.kt", "FavoritesScreen.kt",
    "SettingsScreen.kt", "DiagnosticsScreen.kt",
]

PAD_BOTH = ".padding(horizontal = SaqoulaSpace.S24, vertical = SaqoulaSpace.S12)"
PAD_ONLY = ".padding(horizontal = SaqoulaSpace.S24)"
for name in FILES:
    sub(name, PAD_BOTH, ".padding(horizontal = 8.dp)", count=None)
    sub(name, PAD_ONLY, ".padding(horizontal = 8.dp)", count=None)
    # مفيش نص أصغر من 12sp
    sub(name, "fontSize = 11.sp", "fontSize = 12.sp", count=None)
    sub(name, "fontSize = 11.sp)", "fontSize = 12.sp)", count=None)

# ---------- 15) رفع النسخة ----------
with open(GRADLE, encoding="utf-8") as handle:
    gradle = handle.read()
code_match = re.search(r"versionCode = (\d+)", gradle)
name_match = re.search(r'versionName = "([0-9.]+)"', gradle)
if not code_match or not name_match:
    raise SystemExit("FAIL: version not found in build.gradle.kts")
new_code = int(code_match.group(1)) + 1
parts = name_match.group(1).split(".")
new_name = "%s.%d.0" % (parts[0], int(parts[1]) + 1)
gradle = re.sub(r"versionCode = \d+", "versionCode = %d" % new_code, gradle, count=1)
gradle = re.sub(r'versionName = "[0-9.]+"', 'versionName = "%s"' % new_name, gradle, count=1)
with open(GRADLE, "w", encoding="utf-8") as handle:
    handle.write(gradle)

# ---------- تقرير ----------
print("version:", new_name, new_code)
for name in sorted(changed):
    print("%-28s %d patch" % (name, changed[name]))
for name in FILES:
    if name not in changed:
        print("%-28s 0 patch <<< راجع" % name)
print("DONE")
