#!/usr/bin/env python3
# 0.79.0: الرئيسية — صف التطبيقات = تطبيقات الجهاز بس وملء الفراغ، خطوط أكبر، سطر
# تفاصيل واحد في كارت المباراة، درج أقصر، وشريط أخبار أصفر 52dp بأخبار التيليجرام.
import io
import re
import sys

HOME = "app/src/main/java/com/saqoula/tv/ui/HomeScreen.kt"
ISLAND = "app/src/main/java/com/saqoula/tv/ui/DynamicIsland.kt"
REMOTE = "app/src/main/java/com/saqoula/tv/net/RemoteData.kt"
GRADLE = "app/build.gradle.kts"


def read(path):
    return io.open(path, encoding="utf-8").read()


def write(path, text):
    io.open(path, "w", encoding="utf-8", newline="\n").write(text)


def sub1(text, pattern, repl, label):
    out, hits = re.subn(pattern, repl, text)
    if hits != 1:
        sys.exit("PATCH FAILED [%s]: expected 1 match, found %d" % (label, hits))
    return out


def bump(text, marker, old, new, label, window=220, key="size"):
    pattern = "(" + re.escape(marker) + (r"[\s\S]{0,%d}?%s = )" % (window, key)) + "(" + old + r")(\.sp)"
    out, hits = re.subn(pattern, r"\g<1>" + new + r"\g<3>", text)
    if hits != 1:
        sys.exit("PATCH FAILED [%s]: expected 1 match, found %d" % (label, hits))
    return out


s = read(HOME)

# 1) الدرج الجانبي: 13 مدخل بس، والمدخلات المكررة مع تبويبات الشاشات التانية اتشالت.
NEW_MENU = '''// 0.79.0: الدرج قصير وواضح — 13 مدخل بس. الترتيب والهدافين والأهداف والاسيست
// موجودين في تبويبات «كل المباريات»، وفحص النظام جوه الإعدادات، والمنصات وIPTV
// والأذكار ليها مداخل جوه شاشاتها. «الرئيسية» من غير مسار: بتقفل الدرج وبترجع للرئيسية.
private val menuItems = listOf(
    MenuItem("الرئيسية", ready = true),
    MenuItem("المفضلة", ready = true, route = "favorites"),
    MenuItem("كل المباريات", ready = true, route = "matches"),
    MenuItem("القنوات", ready = true, route = "channels"),
    MenuItem("الأخبار", ready = true, route = "news"),
    MenuItem("القرآن", ready = true, route = "quran"),
    MenuItem("الابتهالات", ready = true, route = "ibtihalat"),
    MenuItem("الإذاعات", ready = true, route = "radio"),
    MenuItem("الإنشاء والابتهالات", ready = true, route = "waaz"),
    MenuItem("الوسائط", ready = true, route = "media"),
    MenuItem("التطبيقات", ready = true, route = "apps"),
    MenuItem("الإعدادات", ready = true, route = "settings"),
    MenuItem("عن التطبيق", ready = true, route = "about"),
)
'''
s = sub1(s, r"private val menuItems = listOf\(\n(?:    MenuItem\([^\n]*\n)+\)\n", NEW_MENU, "menu")

# 2) مقاسات الكارت: خطوط أكبر وصفوف/فواصل مضبوطة عشان الباند ما يفيضش.
for name, value in [
    ("CARD_PAD_TOP_DP", "12"),
    ("CARD_COMP_DP", "16"),
    ("CARD_COMP_TO_STATUS_DP", "4"),
    ("CARD_STATUS_ROW_DP", "22"),
    ("CARD_STATUS_TO_LOGOS_DP", "3"),
    ("CARD_LOGOS_TO_NAMES_DP", "3"),
    ("CARD_NAMES_ROW_DP", "30"),
    ("CARD_NAMES_TO_SCORE_DP", "4"),
    ("CARD_SCORE_TO_GOALS_DP", "4"),
    ("PRAYER_TIMES_DP", "58"),
]:
    s = sub1(s, r"const val %s = \d+" % name, "const val %s = %s" % (name, value), name)

# 3) باند الأخبار: 52dp بدل 40، والفرق متاخد من باند الكروت اللي فاضي شوية.
s = sub1(s, r"const val NEWS_DP = 40", "const val NEWS_DP = 52", "NEWS_DP")
s = sub1(s, r"const val CARDS = 0\.45f", "const val CARDS = 0.435f", "CARDS band")
s = sub1(s, r"const val NEWS = 0\.04f", "const val NEWS = 0.055f", "NEWS band")
s = sub1(s, r"const val NEWS_REF_DP = 33f", "const val NEWS_REF_DP = 52f", "NEWS ref")

# 4) مقاسات الخط في الكارت والرئيسية.
s = bump(s, "text = data.homeName,", "18", "22", "home name")
s = bump(s, "text = data.awayName,", "18", "22", "away name")
s = bump(s, "text = data.stateLabel.orEmpty(),", "15", "16", "state label")
s = bump(s, "text = data.clockLine.orEmpty(),", "15", "16", "clock line")
s = bump(s, "private fun MatchDetailLine(parts: List<String>) {", "12", "13", "detail line", window=260)
s = bump(s, 'text = "\\uFD3F " + verse.text', "12", "13", "verse")
s = bump(s, "text = prayerTimeFormat.format(time).isolated(),", "20", "22", "prayer time")
s = bump(s, 'text = "${weather.now.tempC}\u00b0",', "40", "26", "weather temp", key="fontSize")
s = sub1(s, r"(OneLineText\(text = day\.day, color = Muted, size = )13(\.sp)",
         r"\g<1>14\g<2>", "weather day")

# 5) أي نص في الرئيسية سطر واحد، ولو طال بيتقصّ بـellipsis.
s = sub1(s, r"(        softWrap = false,\n)        textAlign = textAlign,",
         "\\g<1>        overflow = TextOverflow.Ellipsis,\n        textAlign = textAlign,",
         "OneLineText ellipsis")

# 6) تفاصيل المباراة كلها في سطر واحد: القناة ثم المعلق ثم الحكم ثم الاستاد.
s = sub1(s, r"if \(topLine\.isNotEmpty\(\)\) MatchDetailLine\(parts = topLine\)",
         "if (topLine.isNotEmpty()) MatchDetailLine(parts = topLine + bottomLine)", "details merge")
s = sub1(s, r"\n        if \(bottomLine\.isNotEmpty\(\)\) MatchDetailLine\(parts = bottomLine\)", "",
         "details drop second line")

# 7) صف التطبيقات: الكود بقى في HomeAppsRow.kt، والنداء هنا بس.
start = s.find("/** \u0628\u0627\u0628 \u062f\u064a\u0646 \u0641\u064a \u0635\u0641 \u0627\u0644\u062a\u0637\u0628\u064a\u0642\u0627\u062a")
end = s.find("/**\n * \u0634\u0631\u064a\u0637 \u0627\u0644\u0623\u062e\u0628\u0627\u0631 \u0627\u0644\u0639\u0627\u062c\u0644\u0629")
if start < 0 or end < 0 or end <= start:
    sys.exit("PATCH FAILED [apps row region]: markers not found")
s = s[:start] + "/** 0.79.0: صف تطبيقات الرئيسية — الكود كله في HomeAppsRow.kt (تطبيقات الجهاز بس). */\n\n" + s[end:]
s = sub1(s, r"FaithAppsRow\(\n\s*apps = apps,\n\s*context = context,\n\s*onOpenRoute = onOpenRoute,\n\s*\)",
         "HomeAppsRow(\n                            apps = apps,\n                            context = context,\n                        )",
         "apps row call")
s = sub1(s, r"// 4\) صف التطبيقات — 15%: 4 أبواب دين \+ 9 تطبيقات، 13 خانة في صف واحد\.",
         "// 4) صف التطبيقات — 15%: تطبيقات الجهاز بس، والخانات على عرض الباند كله.", "apps comment")

# 8) شريط الأخبار: أصفر #F5C542، نص أسود 16sp، «عاجل» أحمر، وأخبار التيليجرام.
s = sub1(s, r"(private val digitRun = Regex\(\"\[0-9\]\+\"\))",
         "\\g<1>\n\n// 0.79.0: ألوان شريط الأخبار — خلفية صفراء زي شرايط الأخبار العاجلة، ونص أسود.\n"
         "private val NewsYellow = Color(0xFFF5C542)\n"
         "private val NewsInk = Color(0xFF141414)\n"
         "private val NewsInkSoft = Color(0xFF3A3A3A)", "news colors")
s = sub1(s,
         r"\.background\(CardNavy, RoundedCornerShape\(SaqoulaRadius\.S\)\)\n            \.border\(\n"
         r"                width = 1\.dp,\n                color = if \(focused\) Gold else Color\.Transparent,",
         ".background(NewsYellow, RoundedCornerShape(SaqoulaRadius.S))\n            .border(\n"
         "                width = if (focused) 2.dp else 0.dp,\n"
         "                color = if (focused) DeepNavy else Color.Transparent,",
         "ticker background")
s = bump(s, 'text = "\u0639\u0627\u062c\u0644",', "12", "16", "urgent badge", key="fontSize")
s = sub1(s, r'(text = if \(empty\) text else "• \$text",\s*\n\s*color = if \(empty\) )Muted( else )SoftWhite(,\s*\n\s*fontSize = )12(\.sp)',
         r"\g<1>NewsInkSoft\g<2>NewsInk\g<3>16\g<4>", "static news line")
s = sub1(s, r"baseStyle\.copy\(fontSize = 12\.sp", "baseStyle.copy(fontSize = 16.sp", "marquee style")
s = sub1(s, r"(text = line,\s*\n\s*color = )SoftWhite(,\s*\n\s*fontSize = )12(\.sp)",
         r"\g<1>NewsInk\g<2>16\g<3>", "marquee text")
s = sub1(s, r"val freshNews = RemoteData\.news\(\)", "val freshNews = RemoteData.tickerNews()",
         "ticker source")

write(HOME, s)

# ------------------------------------------------------------------ DynamicIsland
d = read(ISLAND)
d = sub1(d, r"(text = line,\s*\n\s*color = IslandInk,\s*\n\s*fontSize = )14(\.sp)",
         r"\g<1>15\g<2>", "island text")
write(ISLAND, d)

# ------------------------------------------------------------------ RemoteData: أخبار الشريط
r = read(REMOTE)
r = sub1(r,
         r'(    suspend fun news\(\): List<String>\? = fetch\("news\.json"\) \{ SeedRepository\.newsFrom\(it\) \})',
         r'''\g<1>

    /**
     * 0.79.0: أخبار شريط الرئيسية — news.json + news_telegram.json (اللي وكيل البيانات
     * بيملاهم)، أحدث 30 خبر من غير تكرار. التيليجرام الأول لأنه الأحدث، ولو ملفه لسه
     * فاضي أو مش موجود بنعرض news.json زي ما هو.
     */
    suspend fun tickerNews(): List<String>? {
        val telegram = fetch("news_telegram.json") { SeedRepository.newsFrom(it) }.orEmpty()
        val published = fetch("news.json") { SeedRepository.newsFrom(it) }.orEmpty()
        val merged = (telegram + published)
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .distinct()
        return if (merged.isEmpty()) null else merged.take(TICKER_NEWS_LIMIT)
    }''', "tickerNews")
r = sub1(r, r"    private const val TIMEOUT_MS = 8_000",
         "    private const val TIMEOUT_MS = 8_000\n\n"
         "    /** 0.79.0: أقصى عدد أخبار في شريط الرئيسية. */\n"
         "    private const val TICKER_NEWS_LIMIT = 30", "ticker limit")
r = sub1(r, r'        "news\.json",\n        "clubs\.json",',
         '        "news.json",\n        "news_telegram.json",\n        "clubs.json",', "prefetch telegram")
write(REMOTE, r)

# ------------------------------------------------------------------ version bump
g = read(GRADLE)
code_match = re.search(r"versionCode = (\d+)", g)
name_match = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', g)
if not code_match or not name_match:
    sys.exit("PATCH FAILED [version]: مش قادر أقرا versionCode/versionName")
new_code = int(code_match.group(1)) + 1
new_name = "%s.%d.0" % (name_match.group(1), int(name_match.group(2)) + 1)
g = g.replace(code_match.group(0), "versionCode = %d" % new_code, 1)
g = g.replace(name_match.group(0), 'versionName = "%s"' % new_name, 1)
write(GRADLE, g)

print("PATCH OK: HomeScreen + DynamicIsland + RemoteData -> version %s (%d)" % (new_name, new_code))
