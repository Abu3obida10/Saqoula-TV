import pathlib, re, sys

ROOT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")

def read(p): return (ROOT / p).read_text(encoding="utf-8")
def write(p, t):
    target = ROOT / p
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(t, encoding="utf-8")

def rep(text, old, new, label, count=1):
    c = text.count(old)
    if c != count:
        sys.exit(f"ANCHOR FAIL {label} count={c} expected={count}")
    return text.replace(old, new, count)

# 1) MatchDetailsScreen.kt
p = "app/src/main/java/com/saqoula/tv/ui/MatchDetailsScreen.kt"
t = read(p)

t = rep(
    t,
    '''            BroadcastBar(
                channel = channelName(match),
                commentator = commentatorName(match),
            )''',
    '''            val channelLine = channelName(match)
            val commentatorLine = commentatorName(match)
            if (channelLine != null || commentatorLine != null) {
                BroadcastBar(channel = channelLine, commentator = commentatorLine)
            }''',
    "broadcast call",
)

t = rep(
    t,
    '''private fun FieldLine(label: String, value: String?) {
    Text(
        text = "$label: ${value ?: "لم يُعلن"}",
        color = if (value == null) Muted else SoftWhite,
        fontSize = SaqoulaType.caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}''',
    '''private fun FieldLine(label: String, value: String?) {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return
    Text(
        text = "$label: $text",
        color = SoftWhite,
        fontSize = SaqoulaType.caption,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}''',
    "FieldLine body",
)

t = rep(
    t,
    '''private fun scorerLine(row: ScorerRow): String {
    val rank = row.rank?.let { "$it • " }.orEmpty()
    val goals = row.goals?.let { "$it هدف" } ?: "—"
    return "$rank${row.name}  $goals"
}''',
    '''private fun scorerLine(row: ScorerRow): String {
    val rank = row.rank?.let { "$it • " }.orEmpty()
    val goals = row.goals?.let { "  $it هدف" }.orEmpty()
    return "$rank${row.name}$goals"
}''',
    "scorerLine",
)

t = rep(
    t,
    '''private fun channelName(match: ClubMatch): String {
    val names = match.channels.mapNotNull { it.name?.trim()?.ifBlank { null } }.distinct()
    return if (names.isEmpty()) "لم يُعلن بعد" else names.joinToString(" • ")
}

private fun commentatorName(match: ClubMatch): String {
    val names = match.channels.mapNotNull { it.commentator?.trim()?.ifBlank { null } }.distinct()
    return if (names.isEmpty()) "لم يُعلن بعد" else names.joinToString(" • ")
}''',
    '''private fun channelName(match: ClubMatch): String? {
    val names = match.channels.mapNotNull { it.name?.trim()?.ifBlank { null } }.distinct()
    return names.joinToString(" • ").ifBlank { null }
}

private fun commentatorName(match: ClubMatch): String? {
    val names = match.channels.mapNotNull { it.commentator?.trim()?.ifBlank { null } }.distinct()
    return names.joinToString(" • ").ifBlank { null }
}''',
    "channel/commentator helpers",
)

start = t.find("private fun BroadcastBar(channel: String, commentator: String)")
if start < 0: sys.exit("BroadcastBar def not found")
end = t.find("\n}\n", start) + 3
old_bar = t[start:end]
new_bar = '''private fun BroadcastBar(channel: String?, commentator: String?) {
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardNavy, shape)
            .border(1.dp, Gold.copy(alpha = 0.35f), shape)
            .padding(horizontal = SaqoulaSpace.S16, vertical = SaqoulaSpace.S8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
    ) {
        if (channel != null) {
            Text(
                text = "القناة",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = channel,
                color = Gold,
                fontSize = SaqoulaType.body,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (commentator != null) {
            Text(
                text = "المعلق",
                color = Muted,
                fontSize = SaqoulaType.caption,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = commentator,
                color = SoftWhite,
                fontSize = SaqoulaType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
'''
t = rep(t, old_bar, new_bar, "BroadcastBar def")
write(p, t)
print("ok MatchDetailsScreen.kt")

# 2) FixtureDetailsScreen.kt
p = "app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt"
t = read(p)

t = rep(
    t,
    '''    val big = when {
        score != null -> refLtr(score)
        counting -> refLtr(countdownLabel(remaining ?: 0L))
        clock != null -> refLtr(clock)
        else -> "—"
    }''',
    '''    val big = when {
        score != null -> refLtr(score)
        counting -> refLtr(countdownLabel(remaining ?: 0L))
        clock != null -> refLtr(clock)
        else -> null
    }''',
    "score fallback",
)
t = rep(
    t,
    '''        Text(
            text = big,
            color = Gold,
            fontSize = CountdownSize,
            lineHeight = 38.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )''',
    '''        if (big != null) {
            Text(
                text = big,
                color = Gold,
                fontSize = CountdownSize,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }''',
    "score text",
)

t = rep(
    t,
    '''        stats.forEach { stat -> StatRow(stat) }''',
    '''        stats.filter { it.home != null && it.away != null }.forEach { stat -> StatRow(stat) }''',
    "stats filter",
)
t = rep(
    t,
    '''            Text(
                text = home?.let { refLtr(it.toString() + percentSuffix(stat)) } ?: "—",''',
    '''            Text(
                text = home?.let { refLtr(it.toString() + percentSuffix(stat)) }.orEmpty(),''',
    "stat home",
)
t = rep(
    t,
    '''            Text(
                text = away?.let { refLtr(it.toString() + percentSuffix(stat)) } ?: "—",''',
    '''            Text(
                text = away?.let { refLtr(it.toString() + percentSuffix(stat)) }.orEmpty(),''',
    "stat away",
)

t = rep(
    t,
    '''            text = "قنوات · الترددات والأقمار",''',
    '''            text = "قنوات المباراة",''',
    "channels button label",
)
write(p, t)
print("ok FixtureDetailsScreen.kt")

# 3) ChannelsScreen.kt
p = "app/src/main/java/com/saqoula/tv/ui/ChannelsScreen.kt"
t = read(p)
t = rep(
    t,
    '''            Text(
                text = hit.quality.label.ifBlank { "—" },
                color = Gold,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )''',
    '''            val qualityLabel = hit.quality.label
            if (qualityLabel.isNotBlank()) {
                Text(
                    text = qualityLabel,
                    color = Gold,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                )
            }''',
    "quality chip",
)
write(p, t)
print("ok ChannelsScreen.kt")

# 4) AboutScreen.kt changelog
p = "app/src/main/java/com/saqoula/tv/ui/AboutScreen.kt"
t = read(p)
if '"0.84.1" to' not in t:
    t = rep(
        t,
        '''private val changelog: List<Pair<String, String>> = listOf(
    "0.84.0" to''',
        '''private val changelog: List<Pair<String, String>> = listOf(
    "0.84.1" to "إزالة كل «لم يُعلن» و«—» من شاشات المباريات، وقنوات المباراة بقت زرار واحد في صفحة المباراة",
    "0.84.0" to''',
        "changelog",
    )
    write(p, t)
print("ok AboutScreen.kt")

# 5) version bump
p = "app/build.gradle.kts"
t = read(p)
m = re.search(r'versionCode\s*=\s*(\d+)', t)
if not m: sys.exit("no versionCode")
code = int(m.group(1)) + 1
t = re.sub(r'versionCode\s*=\s*\d+', f'versionCode = {code}', t, count=1)
m2 = re.search(r'versionName\s*=\s*"([^"]*)"', t)
if not m2: sys.exit("no versionName")
name = m2.group(1)
if name == "0.84.0":
    name = "0.84.1"
t = re.sub(r'versionName\s*=\s*"[^"]*"', f'versionName = "{name}"', t, count=1)
write(p, t)
print(f"ok version {name}/{code}")
print("ALL PATCHES OK")
