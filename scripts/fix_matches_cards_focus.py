#!/usr/bin/env python3
"""0.90.43: «كل المباريات» — كل كارت مباراة عنصر فوكس واحد واضح، من غير أي focusable جوه الكارت."""
import re
import sys
from pathlib import Path

ROOT = Path(".")
MATCHES = "app/src/main/java/com/saqoula/tv/ui/MatchesScreen.kt"
CARD = "app/src/main/java/com/saqoula/tv/ui/MatchRefCard.kt"
GRADLE = "app/build.gradle.kts"

changed = []


def replace_once(rel, old, new, label):
    p = ROOT / rel
    text = p.read_text(encoding="utf-8")
    if new and new in text and old not in text:
        print("already applied:", label)
        return
    count = text.count(old)
    if count != 1:
        print(f"ERROR: {label}: expected 1 match, found {count} in {rel}")
        sys.exit(1)
    p.write_text(text.replace(old, new, 1), encoding="utf-8")
    changed.append(label)
    print("patched:", label)


replace_once(
    CARD,
    "import androidx.compose.ui.draw.clip\n",
    "",
    "MatchRefCard: remove clip import",
)

replace_once(
    CARD,
    "import com.saqoula.tv.data.findTick\n",
    "import com.saqoula.tv.data.cleanName\nimport com.saqoula.tv.data.findTick\n",
    "MatchRefCard: import cleanName",
)

replace_once(
    CARD,
    "private val RefBackground = Color(0xFF0E1626)\n",
    "private val RefBackground = Color(0xFF0E1626)\nprivate val RefBackgroundFocused = Color(0xFF1D2C49)\n",
    "MatchRefCard: focused background color",
)

replace_once(
    CARD,
    """    Column(
        modifier = modifier
            .heightIn(max = RefCardHeight)
            .clip(shape)
            .focusLift(focused, cornerRadius = RefCorner)
            .pressBounce()
            .background(RefBackground, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else RefBorder, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),""",
    """    Column(
        modifier = modifier
            .heightIn(max = RefCardHeight)
            // 0.90.43: مفيش clip قبل focusLift عشان الإطار الذهبي الخارجي يبان كامل،
            // والفوكس بخلفية أفتح + إطار ذهبي 3dp + هالة وتكبير.
            .focusLift(focused, cornerRadius = RefCorner)
            .pressBounce()
            .background(if (focused) RefBackgroundFocused else RefBackground, shape)
            .border(if (focused) 3.dp else 1.dp, if (focused) Gold else RefBorder, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),""",
    "MatchRefCard: focus visuals + no clip",
)

replace_once(
    CARD,
    """            // 0.90.30: اسم القناة + زر «شاهد» بس — القمر/التردد في شاشة قنوات المباراة.
            ChannelCardWatch(
                name = data.channel,
                nameEn = data.channelEn,
                satellite = null,
            )""",
    """            // 0.90.43: القناة + كلمة «شاهد» رسمة بس جوه الكارت (مش clickable) —
            // أي عنصر focusable جوه الكارت بيرمي فوكس الكارت نفسه ويمنع الريموت
            // إنه ينزل على المباريات؛ زر «شاهد» الحقيقي في صفحة المباراة.
            CardChannelBadge(
                name = data.channel,
                nameEn = data.channelEn,
            )""",
    "MatchRefCard: non-focusable channel badge",
)

replace_once(
    CARD,
    """/** شعار 28dp والاسم 14sp تحته. */
@Composable
private fun RefTeamBlock(""",
    """/** 0.90.43: شارة القناة داخل الكارت — رسمة غير قابلة للفوكس عشان الكارت يفضل عنصر فوكس واحد. */
@Composable
private fun CardChannelBadge(name: String?, nameEn: String?) {
    val label = channelArabicLabel(name) ?: cleanName(nameEn) ?: return
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = Modifier
            .background(Gold.copy(alpha = 0.16f), shape)
            .border(1.dp, Gold.copy(alpha = 0.65f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AutoSizeText(
            text = refLtr(label),
            color = Color(0xFFD9A54A),
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            softWrap = false,
            modifier = Modifier.widthIn(max = 120.dp)
        )
        Text(
            text = "شاهد",
            color = Muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** شعار 28dp والاسم 14sp تحته. */
@Composable
private fun RefTeamBlock(""",
    "MatchRefCard: add CardChannelBadge",
)

replace_once(
    MATCHES,
    "    var pickerFor by remember { mutableStateOf<String?>(null) }\n",
    "",
    "MatchesScreen: remove pickerFor state",
)

replace_once(
    MATCHES,
    """                                    val fixture = row.fixture
                                    val key = MatchAlerts.fixtureKey(fixture)
                                    FixtureRow(
                                        fixture = fixture,
                                        zone = zone,
                                        today = today,
                                        details = fixture.gameId?.let { details[it] },
                                        resultDetails = fixture.gameId?.let { resultDetails[it] },
                                        meta = "",
                                        pickerOpen = pickerFor == key,
                                        onTogglePicker = {
                                            pickerFor = if (pickerFor == key) null else key
                                        },
                                        onOpen = { onOpenFixture(fixture) },
                                    )""",
    """                                    val fixture = row.fixture
                                    FixtureRow(
                                        fixture = fixture,
                                        zone = zone,
                                        today = today,
                                        details = fixture.gameId?.let { details[it] },
                                        resultDetails = fixture.gameId?.let { resultDetails[it] },
                                        meta = "",
                                        onOpen = { onOpenFixture(fixture) },
                                    )""",
    "MatchesScreen: FixtureRow call site",
)

matches_path = ROOT / MATCHES
text = matches_path.read_text(encoding="utf-8")
start_marker = "@Composable\nprivate fun FixtureRow("
end_marker = "\nprivate fun buildRows("
start = text.find(start_marker)
end = text.find(end_marker)
if start == -1 or end == -1 or end <= start:
    print("ERROR: FixtureRow block markers not found", start, end)
    sys.exit(1)
new_block = '''@Composable
private fun FixtureRow(
    fixture: Fixture,
    zone: ZoneId,
    today: LocalDate,
    details: GameDetails?,
    resultDetails: ResultDetails? = null,
    meta: String,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val alertKey = remember(fixture) { MatchAlerts.fixtureKey(fixture) }
    val hasAlert = remember(alertKey) { MatchAlerts.findByKey(context, alertKey) != null }
    // 0.90.43: الكارت نفسه هو عنصر الفوكس الوحيد — مفيش جواه ولا جنبه أي عنصر
    // focusable (الجرس بقى رسمة، وزر «شاهد» الحقيقي في صفحة المباراة) عشان أسهم
    // الريموت تنقل من كارت لكارت بالظبط والفوكس يبان بإطار ذهبي واضح.
    Box(modifier = Modifier.fillMaxWidth()) {
        RefMatchCard(
            data = withArabicGoals(
                refCardForFixture(fixture, details, resultDetails).let { card ->
                    card.copy(channel = channelArabicLabel(card.channel))
                },
            ),
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpen,
        )
        BellBadge(
            active = hasAlert,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun BellBadge(
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!active) return
    val shape = RoundedCornerShape(SaqoulaRadius.Xs)
    Box(
        modifier = modifier
            .size(BellBadgeSize)
            .background(Gold.copy(alpha = 0.18f), shape)
            .border(1.dp, Gold, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "🔔",
            fontSize = BellIconSize,
            color = Gold,
            maxLines = 1,
        )
    }
}
'''
old_block = text[start:end]
if "hasAlert" in old_block:
    print("already applied: FixtureRow block")
else:
    if "private fun FixtureRow(" not in old_block or "private fun BellBadge(" not in old_block:
        print("ERROR: unexpected FixtureRow block content")
        sys.exit(1)
    matches_path.write_text(text[:start] + new_block + text[end:], encoding="utf-8")
    changed.append("MatchesScreen: FixtureRow + BellBadge non-focusable")
    print("patched: MatchesScreen: FixtureRow + BellBadge non-focusable")

if not changed:
    print("ALREADY_APPLIED")
    sys.exit(0)

gradle_path = ROOT / GRADLE
text = gradle_path.read_text(encoding="utf-8")
m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
m_name = re.search(r'versionName\s*=\s*"([0-9]+)\.([0-9]+)\.([0-9]+)"', text)
if not m_code or not m_name:
    print("ERROR: version not found")
    sys.exit(1)
old_code = int(m_code.group(1))
major, minor, patch = int(m_name.group(1)), int(m_name.group(2)), int(m_name.group(3))
new_code = old_code + 1
new_name = f"{major}.{minor}.{patch + 1}"
text = text[:m_code.start(1)] + str(new_code) + text[m_code.end(1):]
text = re.sub(
    r'versionName\s*=\s*"[0-9]+\.[0-9]+\.[0-9]+"',
    f'versionName = "{new_name}"',
    text,
    count=1,
)
gradle_path.write_text(text, encoding="utf-8")
print(f"version: {old_code} -> {new_code}, {major}.{minor}.{patch} -> {new_name}")
print("STATS:", len(changed), "edits")
