# -*- coding: utf-8 -*-
"""
0.73.0 — باتش شاشة «القنوات»:
  1) بيبني docs/data/channels_ui.json المختصر من docs/data/channels.json.
  2) بيوصّل شاشة ChannelsScreen في MainActivity (شاشة + مسار + رجوع + صفحة المباراة).
  3) بيحط زر «قنوات» الكبير في صفحة تفاصيل المباراة + سطر الحكم والاستاد والقناة والمعلق.
  4) بيرفع رقم النسخة.
كل خطوة بتفشل بصوت عالي لو الأنكور مش موجود بالظبط (مش بتعدي على الفاضي).
"""
import io
import json
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CATALOG = os.path.join(ROOT, 'docs/data/channels.json')
COMPACT = os.path.join(ROOT, 'docs/data/channels_ui.json')
MAIN = os.path.join(ROOT, 'app/src/main/java/com/saqoula/tv/MainActivity.kt')
FIXTURE = os.path.join(ROOT, 'app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt')
GRADLE = os.path.join(ROOT, 'app/build.gradle.kts')

SAT_NAMES = [
    ('nilesat', 'نايل سات'),
    ('badrsat', 'بدر سات'),
    ('badr', 'بدر سات'),
    ('arabsat', 'عرب سات'),
    ('es\'hail', 'سهيل'),
    ('eshail', 'سهيل'),
    ('hot bird', 'هوت بيرد'),
    ('hotbird', 'هوت بيرد'),
    ('eutelsat', 'يوتلسات'),
    ('hellassat', 'هيلاس سات'),
    ('hellas sat', 'هيلاس سات'),
    ('turksat', 'ترك سات'),
    ('türksat', 'ترك سات'),
    ('intelsat', 'إنتل سات'),
    ('yamal', 'يامال'),
    ('astra', 'أسترا'),
    ('express', 'إكسبريس'),
    ('amos', 'عاموس'),
    ('thor', 'ثور'),
    ('hispasat', 'هسباسات'),
    ('dror', 'درور'),
    ('al yah', 'الياه'),
    ('ses ', 'إس إي إس'),
    ('measat', 'مياسات'),
    ('apstar', 'أبستار'),
    ('jcsat', 'جي سي سات'),
    ('telstar', 'تلستار'),
    ('galaxy', 'جالكسي'),
    ('optus', 'أوبتوس'),
    ('eurobird', 'يورو بيرد'),
    ('eute', 'يوتلسات'),
]


def read(path):
    return io.open(path, encoding='utf-8').read()


def write(path, text):
    io.open(path, 'w', encoding='utf-8').write(text)


def sub(path, old, new, tag):
    text = read(path)
    count = text.count(old)
    if count != 1:
        raise SystemExit('ANCHOR %s: found %d (need 1)' % (tag, count))
    write(path, text.replace(old, new))


def number(value):
    if isinstance(value, bool) or value is None:
        return ''
    if isinstance(value, float):
        return str(int(value)) if float(value).is_integer() else ('%s' % value)
    if isinstance(value, int):
        return str(value)
    return str(value).strip()


def satellite_label(name, position):
    if not name:
        return ''
    key = str(name).lower()
    label = None
    for latin, arabic in SAT_NAMES:
        if latin in key:
            label = arabic
            break
    if label is None:
        label = str(name).strip()
    pos = (position or '').strip()
    pos = re.sub(r'\.0(?=[EW]{1}$)', '', pos)
    return (label + ' ' + pos).strip()


def build_catalog():
    data = json.loads(read(CATALOG))
    rows = []
    for channel in data.get('channels', []):
        name_ar = (channel.get('name_ar') or '').strip()
        name_en = (channel.get('name_en') or '').strip()
        if not name_ar and not name_en:
            continue
        row = {'i': channel.get('channel_id') or '', 'a': name_ar, 'e': name_en}
        lines = channel.get('satellites') or []
        pick = None
        for line in lines:
            if line.get('primary'):
                pick = line
                break
        if pick is None and lines:
            pick = lines[0]
        if pick:
            row['s'] = satellite_label(pick.get('satellite'), pick.get('position'))
            parts = [number(pick.get('frequency'))]
            polarity = (pick.get('polarity') or '').strip()
            if polarity:
                parts.append(polarity)
            symbols = number(pick.get('symbol_rate'))
            if symbols:
                parts.append(symbols)
            row['f'] = ' '.join([part for part in parts if part])
            row['st'] = (pick.get('standard') or '').strip()
            row['c'] = (pick.get('encryption') or '').strip()
        if channel.get('app_only'):
            row['x'] = True
        rows.append(row)
    body = {
        'schema': 'saqoula-channels-ui/1',
        'generated_from': 'channels.json',
        'count': len(rows),
        'channels': rows,
    }
    write(COMPACT, json.dumps(body, ensure_ascii=False, separators=(',', ':')))
    print('catalog: %d channels -> %s' % (len(rows), COMPACT))


def patch_main():
    sub(
        MAIN,
        "    data object Platforms : Screen()\n}",
        "    data object Platforms : Screen()\n\n"
        "    /** 0.73.0: «القنوات» — كل قنوات الأقمار بتردداتها + «شاهد الآن». */\n"
        "    data class Channels(val matchChannel: String) : Screen()\n}",
        'screen',
    )
    sub(
        MAIN,
        '            is Screen.Platforms -> listOf("platforms")\n',
        '            is Screen.Platforms -> listOf("platforms")\n'
        '            is Screen.Channels -> listOf("channels", screen.matchChannel)\n',
        'save',
    )
    sub(
        MAIN,
        '            "platforms" -> Screen.Platforms\n            else -> Screen.Home',
        '            "platforms" -> Screen.Platforms\n'
        '            "channels" -> Screen.Channels(saved.getOrElse(1) { "" })\n'
        '            else -> Screen.Home',
        'restore',
    )
    sub(
        MAIN,
        '            "platforms" -> Screen.Platforms\n            "quran" -> Screen.Quran',
        '            "platforms" -> Screen.Platforms\n'
        '            "channels" -> Screen.Channels("")\n'
        '            "quran" -> Screen.Quran',
        'route',
    )
    sub(
        MAIN,
        '            is Screen.Platforms -> Screen.Home\n        }',
        '            is Screen.Platforms -> Screen.Home\n'
        '            is Screen.Channels -> Screen.Home\n        }',
        'back',
    )
    sub(
        MAIN,
        '            is Screen.Platforms -> PlatformsScreen(\n'
        '                onBack = { screen = Screen.Home },\n'
        '            )',
        '            is Screen.Platforms -> PlatformsScreen(\n'
        '                onBack = { screen = Screen.Home },\n'
        '            )\n\n'
        '            is Screen.Channels -> ChannelsScreen(\n'
        '                initialFilter = current.matchChannel,\n'
        '                onBack = { screen = Screen.Home },\n'
        '            )',
        'when',
    )
    sub(
        MAIN,
        '            is Screen.FixtureDetails -> FixtureDetailsScreen(\n'
        '                fixtureKey = current.fixtureKey,\n'
        '                onBack = { screen = Screen.Matches },\n'
        '            )',
        '            is Screen.FixtureDetails -> FixtureDetailsScreen(\n'
        '                fixtureKey = current.fixtureKey,\n'
        '                onBack = { screen = Screen.Matches },\n'
        '                onOpenChannels = { name -> screen = Screen.Channels(name.orEmpty()) },\n'
        '            )',
        'fixture-call',
    )
    sub(
        MAIN,
        'import com.saqoula.tv.ui.ArticleScreen\n',
        'import com.saqoula.tv.ui.ArticleScreen\n'
        'import com.saqoula.tv.ui.ChannelsScreen\n',
        'import',
    )


def patch_fixture():
    sub(
        FIXTURE,
        'fun FixtureDetailsScreen(\n'
        '    fixtureKey: String,\n'
        '    onBack: () -> Unit,\n'
        ') {',
        'fun FixtureDetailsScreen(\n'
        '    fixtureKey: String,\n'
        '    onBack: () -> Unit,\n'
        '    onOpenChannels: (String?) -> Unit = {},\n'
        ') {',
        'fx-screen',
    )
    sub(
        FIXTURE,
        '                else -> FixtureDetailsBody(\n'
        '                    fixture = current,\n'
        '                    details = details,\n'
        '                    homeProfile = homeProfile,',
        '                else -> FixtureDetailsBody(\n'
        '                    fixture = current,\n'
        '                    details = details,\n'
        '                    onOpenChannels = onOpenChannels,\n'
        '                    homeProfile = homeProfile,',
        'fx-call',
    )
    sub(
        FIXTURE,
        '    homeStanding: StandingRow?,\n'
        '    awayStanding: StandingRow?,\n'
        '    modifier: Modifier = Modifier,\n'
        ') {',
        '    homeStanding: StandingRow?,\n'
        '    awayStanding: StandingRow?,\n'
        '    onOpenChannels: (String?) -> Unit = {},\n'
        '    modifier: Modifier = Modifier,\n'
        ') {',
        'fx-body',
    )
    sub(
        FIXTURE,
        '    val attendance = details?.attendanceLabel\n',
        '    val attendance = details?.attendanceLabel\n'
        '\n'
        '    // 0.73.0: الحكم والاستاد والقناة والمعلق في سطر واحد دايماً — الحقول\n'
        '    // الناقصة بتتخطى، والسطر كله بيتحذف لو مفيش ولا حقل.\n'
        '    val crewLine = listOfNotNull(\n'
        '        referee?.let { "الحكم: " + refLtr(it) },\n'
        '        venue?.let { "الاستاد: " + refLtr(it) },\n'
        '        channel?.let { "القناة: " + refLtr(it) },\n'
        '        commentator?.let { "المعلق: " + refLtr(it) },\n'
        '    ).joinToString("  •  ")\n',
        'fx-crew-var',
    )
    sub(
        FIXTURE,
        '    val metaRows = listOfNotNull(\n'
        '        platform?.let { "المنصة: " + refLtr(it) },\n'
        '        satellite?.let { "القمر والتردد: " + refLtr(it) },\n'
        '        commentator?.let { "المعلق: " + refLtr(it) },\n'
        '        referee?.let { "الحكم: " + refLtr(it) },\n'
        '        venue?.let { "الاستاد: " + refLtr(it) },\n'
        '        attendance?.let { "الحضور: " + refLtr(it.toString()) },\n'
        '    )',
        '    // 0.73.0: المعلق والحكم والاستاد والقناة اتشالوا من هنا وبيتعرضوا في سطر\n'
        '    // «الحكم والاستاد» تحت (سطر واحد واضح دايماً).\n'
        '    val metaRows = listOfNotNull(\n'
        '        platform?.let { "المنصة: " + refLtr(it) },\n'
        '        satellite?.let { "القمر والتردد: " + refLtr(it) },\n'
        '        attendance?.let { "الحضور: " + refLtr(it.toString()) },\n'
        '    )',
        'fx-meta',
    )
    sub(
        FIXTURE,
        '        item(key = "banner") {\n'
        '            BannerSection(fixture = fixture, homeName = homeName, awayName = awayName)\n'
        '        }',
        '        item(key = "banner") {\n'
        '            BannerSection(fixture = fixture, homeName = homeName, awayName = awayName)\n'
        '        }\n'
        '        // 0.73.0: زر «قنوات» الكبير — لوحة بعرض السطر، وتحتها «الترددات والأقمار».\n'
        '        item(key = "channelsPanel") {\n'
        '            ChannelsPanelButton(onOpen = { onOpenChannels(channel) })\n'
        '        }',
        'fx-panel',
    )
    sub(
        FIXTURE,
        '        if (channel != null || metaRows.isNotEmpty()) {\n'
        '            item(key = "meta") { MetaSection(channel = channel, rows = metaRows) }\n'
        '        }',
        '        if (channel != null || metaRows.isNotEmpty()) {\n'
        '            item(key = "meta") { MetaSection(channel = channel, rows = metaRows) }\n'
        '        }\n'
        '        if (crewLine.isNotBlank()) {\n'
        '            item(key = "crew") { CrewSection(crewLine) }\n'
        '        }',
        'fx-crew-item',
    )
    sub(
        FIXTURE,
        '@Composable\nprivate fun GoalsSection(',
        '/**\n'
        ' * 0.73.0: زر «قنوات» الكبير في صفحة المباراة — لوحة كاملة العرض، وخط واضح\n'
        ' * تحتها «الترددات والأقمار»، وبيفتح شاشة القنوات (مفلترة على قناة الماتش لو موجودة).\n'
        ' */\n'
        '@Composable\n'
        'private fun ChannelsPanelButton(onOpen: () -> Unit) {\n'
        '    var focused by remember { mutableStateOf(false) }\n'
        '    val shape = RoundedCornerShape(SaqoulaRadius.M)\n'
        '    Row(\n'
        '        modifier = Modifier\n'
        '            .fillMaxWidth()\n'
        '            .height(48.dp)\n'
        '            .background(if (focused) CardNavyHigh else CardNavy, shape)\n'
        '            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)\n'
        '            .onFocusChanged { focused = it.isFocused }\n'
        '            .focusable()\n'
        '            .clickable { onOpen() }\n'
        '            .padding(horizontal = SaqoulaSpace.S12),\n'
        '        verticalAlignment = Alignment.CenterVertically,\n'
        '    ) {\n'
        '        Column(modifier = Modifier.weight(1f)) {\n'
        '            Text(\n'
        '                text = "قنوات",\n'
        '                color = Gold,\n'
        '                fontSize = 15.sp,\n'
        '                lineHeight = 17.sp,\n'
        '                fontWeight = FontWeight.Bold,\n'
        '                maxLines = 1,\n'
        '            )\n'
        '            Text(\n'
        '                text = "الترددات والأقمار",\n'
        '                color = Muted,\n'
        '                fontSize = 10.sp,\n'
        '                lineHeight = 12.sp,\n'
        '                maxLines = 1,\n'
        '            )\n'
        '        }\n'
        '        Text(\n'
        '            text = "افتح",\n'
        '            color = if (focused) Gold else SoftWhite,\n'
        '            fontSize = 12.sp,\n'
        '            fontWeight = FontWeight.Bold,\n'
        '            maxLines = 1,\n'
        '        )\n'
        '    }\n'
        '}\n'
        '\n'
        '/** الحكم والاستاد والقناة والمعلق في سطر واحد. */\n'
        '@Composable\n'
        'private fun CrewSection(line: String) {\n'
        '    DetailSection(title = "الحكم والاستاد") {\n'
        '        Text(\n'
        '            text = line,\n'
        '            color = SoftWhite,\n'
        '            fontSize = 10.sp,\n'
        '            lineHeight = 12.sp,\n'
        '            maxLines = 1,\n'
        '            overflow = TextOverflow.Ellipsis,\n'
        '        )\n'
        '    }\n'
        '}\n'
        '\n'
        '@Composable\nprivate fun GoalsSection(',
        'fx-new',
    )


def bump_version():
    text = read(GRADLE)
    name_match = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    code_match = re.search(r'versionCode\s*=\s*(\d+)', text)
    if name_match is None or code_match is None:
        raise SystemExit('VERSION anchors missing')
    current_name = name_match.group(1)
    current_code = int(code_match.group(1))
    target = '0.73.0'

    def parts(value):
        return tuple(int(piece) for piece in re.findall(r'\d+', value))

    new_name = target if parts(current_name) < parts(target) else current_name
    new_code = current_code + 1
    text = re.sub(r'versionCode\s*=\s*\d+', 'versionCode = %d' % new_code, text, count=1)
    text = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "%s"' % new_name, text, count=1)
    write(GRADLE, text)
    print('version: %s (%d) -> %s (%d)' % (current_name, current_code, new_name, new_code))


def main():
    build_catalog()
    patch_main()
    patch_fixture()
    bump_version()
    print('patch ok')


if __name__ == '__main__':
    main()
