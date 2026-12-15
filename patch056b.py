#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""0.56.0 patch part b: new compact match card + matches screen."""
import io
import os
import sys

ROOT = os.path.abspath(os.path.dirname(__file__) or ".")
if len(sys.argv) > 1:
    ROOT = os.path.abspath(sys.argv[1])

UI = "app/src/main/java/com/saqoula/tv/ui/"
changed = []


def read(rel):
    with io.open(os.path.join(ROOT, rel), encoding="utf-8") as fh:
        return fh.read()


def write(rel, text):
    with io.open(os.path.join(ROOT, rel), "w", encoding="utf-8", newline="\n") as fh:
        fh.write(text)
    if rel not in changed:
        changed.append(rel)


def sub(rel, old, new, count=1):
    text = read(rel)
    found = text.count(old)
    if found != count:
        raise SystemExit(
            "PATCH FAILED in %s: expected %d match, found %d for:\n%s"
            % (rel, count, found, old[:300])
        )
    write(rel, text.replace(old, new, count))


def add_import(rel, line):
    text = read(rel)
    if line in text:
        return
    anchor = "import androidx.compose.ui.Modifier\n"
    if anchor not in text:
        raise SystemExit("PATCH FAILED: no import anchor in " + rel)
    write(rel, text.replace(anchor, anchor + line + "\n", 1))


def splice(rel, start_marker, end_marker, new_text):
    text = read(rel)
    a = text.find(start_marker)
    if a < 0:
        raise SystemExit("PATCH FAILED: start marker missing in " + rel)
    b = text.find(end_marker, a)
    if b < 0:
        raise SystemExit("PATCH FAILED: end marker missing in " + rel)
    write(rel, text[:a] + new_text + text[b:])


NEW_CARD = '''@Composable
internal fun RefMatchCard(
    data: RefCardData,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(RefCorner)
    Column(
        modifier = modifier
            .heightIn(max = RefCardHeight)
            .clip(shape)
            .focusLift(focused, cornerRadius = RefCorner)
            .pressBounce()
            .background(RefBackground, shape)
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else RefBorder, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // 1) الدوري في اليمين، وبعده الحالة والعداد. 24dp فاضية في الآخر
        //    مكان جرس التنبيه اللي بيترسم جوه الكارت.
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RefLine(
                text = data.competition,
                color = Muted.copy(alpha = 0.9f),
                size = RefDetailSize,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            RefLine(
                text = data.stateLabel,
                color = data.stateColor,
                size = RefDetailSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
            )
            RefLine(
                text = data.clockLine,
                color = data.stateColor.copy(alpha = 0.85f),
                size = RefDetailSize,
                textAlign = TextAlign.End,
            )
        }

        // 2) الشعارات والأسماء والنتيجة.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RefTeamBlock(
                name = data.homeName,
                logo = data.homeLogo,
                modifier = Modifier.weight(1f),
            )
            RefLine(
                text = data.score?.let { refLtr(it) },
                color = SoftWhite,
                size = RefScoreSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 56.dp),
            )
            RefTeamBlock(
                name = data.awayName,
                logo = data.awayLogo,
                modifier = Modifier.weight(1f),
            )
        }

        // 3) أهداف كل فريق في سطر: الأرض يمين والضيف شمال.
        if (data.homeGoals.isNotEmpty()) {
            RefGoalLine(goals = data.homeGoals, onStart = true)
        }
        if (data.awayGoals.isNotEmpty()) {
            RefGoalLine(goals = data.awayGoals, onStart = false)
        }

        // 4) سطر تفصيلي واحد: الحكم والاستاد.
        val detailLine = listOfNotNull(
            data.referee?.let { "⚖ " + refLtr(it) },
            data.stadium?.let { "🏟 " + refLtr(it) },
        ).joinToString("  ·  ")
        RefLine(
            text = detailLine,
            color = Muted.copy(alpha = 0.85f),
            size = RefDetailSize,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        // 5) آخر سطر: المعلق يمين والقناة شمال.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RefLine(
                text = data.commentator?.let { "🎙 " + refLtr(it) },
                color = RefCommentatorColor,
                size = RefDetailSize,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            RefLine(
                text = data.channel?.let { refLtr(it) },
                color = RefChannelColor,
                size = RefDetailSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
            )
        }
    }
}

/** شعار 28dp والاسم 14sp تحته. */
@Composable
private fun RefTeamBlock(name: String, logo: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RemoteImage(url = logo, size = RefLogoSize, letter = name.take(1))
        RefLine(
            text = refLtr(name),
            color = SoftWhite,
            size = RefNameSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** الاسم عربي؟ لو لأ بيتكتب 9sp مع isolate LTR. */
private fun refArabicName(raw: String): Boolean =
    raw.any { character -> character in '\u0600'..'\u06FF' }

/** سطر أهداف فريق: صورة 14dp + الاسم + الدقيقة. */
@Composable
private fun RefGoalLine(goals: List<RefGoalChip>, onStart: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().height(RefGoalRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
    ) {
        goals.forEachIndexed { index, chip ->
            if (index > 0) {
                Text(
                    text = "،",
                    color = Muted,
                    fontSize = RefGoalSize,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            RemoteImage(url = chip.image, size = RefGoalPhotoSize, letter = chip.name.take(1))
            val arabic = refArabicName(chip.name)
            Text(
                text = " " + refGoalLabel(chip) + " ",
                color = SoftWhite,
                fontSize = if (arabic) RefGoalSize else RefGoalLatinSize,
                lineHeight = 13.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun refGoalLabel(chip: RefGoalChip): String =
    if (chip.minute != null) {
        refLtr(chip.name) + " (" + chip.minute + ")"
    } else {
        refLtr(chip.name)
    }

/** سطر واحد دائمًا؛ الحقل الفاضي مش بيتحسب. */
@Composable
private fun RefLine(
    text: String?,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign? = null,
) {
    val shown = text?.trim().orEmpty()
    if (shown.isBlank()) return
    Text(
        text = shown,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 3).sp,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier,
    )
}

'''

splice(
    UI + "MatchRefCard.kt",
    "@Composable\ninternal fun RefMatchCard(",
    "// ------------------------------------------------------------------\n"
    "// \u0623\u062f\u0648\u0627\u062a \u0646\u0635\u064a\u0629",
    NEW_CARD,
)

# matches screen: header on top, clipped content, bell inside the card
add_import(UI + "MatchesScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
add_import(UI + "MatchesScreen.kt", "import androidx.compose.ui.zIndex")
add_import(UI + "MatchesScreen.kt", "import androidx.compose.ui.graphics.Color")
add_import(UI + "MatchesScreen.kt", "import androidx.compose.foundation.layout.size")

sub(
    UI + "MatchesScreen.kt",
    "            Column(\n"
    "                modifier = Modifier\n"
    "                    .fillMaxWidth()\n"
    "                    .background(DeepNavy),\n"
    "                verticalArrangement = Arrangement.spacedBy(2.dp),\n"
    "            ) {\n",
    "            // 0.56.0: \u0627\u0644\u0647\u064a\u062f\u0631 \u0648\u0627\u0644\u062a\u0628\u0648\u064a\u0628\u0627\u062a \u0641\u0648\u0642 \u0627\u0644\u0645\u062d\u062a\u0648\u0649\n"
    "            Column(\n"
    "                modifier = Modifier\n"
    "                    .fillMaxWidth()\n"
    "                    .zIndex(1f)\n"
    "                    .background(DeepNavy),\n"
    "                verticalArrangement = Arrangement.spacedBy(2.dp),\n"
    "            ) {\n",
)

sub(
    UI + "MatchesScreen.kt",
    "            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {",
    "            Box(\n"
    "                modifier = Modifier\n"
    "                    .fillMaxWidth()\n"
    "                    .weight(1f)\n"
    "                    .clipToBounds()\n"
    "                    .background(DeepNavy),\n"
    "            ) {",
)

sub(
    UI + "MatchesScreen.kt",
    "                    else -> LazyColumn(\n"
    "                        modifier = Modifier.fillMaxSize(),\n"
    "                        verticalArrangement = Arrangement.spacedBy(4.dp),\n"
    "                        contentPadding = PaddingValues(bottom = SaqoulaSpace.S4),\n"
    "                    ) {",
    "                    else -> LazyColumn(\n"
    "                        modifier = Modifier.fillMaxSize().clipToBounds(),\n"
    "                        verticalArrangement = Arrangement.spacedBy(4.dp),\n"
    "                        contentPadding = PaddingValues(top = 8.dp, bottom = SaqoulaSpace.S4),\n"
    "                    ) {",
)

sub(
    UI + "MatchesScreen.kt",
    "        Row(\n"
    "            modifier = Modifier.fillMaxWidth(),\n"
    "            verticalAlignment = Alignment.CenterVertically,\n"
    "            horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),\n"
    "        ) {\n"
    "            Column(modifier = Modifier.weight(1f)) {\n"
    "                RefMatchCard(\n"
    "                    data = refCardForFixture(fixture, details),\n"
    "                    modifier = Modifier.fillMaxWidth(),\n"
    "                    onClick = onOpen,\n"
    "                )\n"
    "            }\n"
    "            BellChip(\n"
    "                active = alert != null,\n"
    "                modifier = Modifier.focusRequester(chipFocus),\n"
    "                onAction = onTogglePicker,\n"
    "            )\n"
    "        }\n",
    "        Box(modifier = Modifier.fillMaxWidth()) {\n"
    "            RefMatchCard(\n"
    "                data = refCardForFixture(fixture, details),\n"
    "                modifier = Modifier.fillMaxWidth(),\n"
    "                onClick = onOpen,\n"
    "            )\n"
    "            BellBadge(\n"
    "                active = alert != null,\n"
    "                modifier = Modifier\n"
    "                    .align(Alignment.TopEnd)\n"
    "                    .padding(top = 4.dp, end = 4.dp)\n"
    "                    .focusRequester(chipFocus),\n"
    "                onAction = onTogglePicker,\n"
    "            )\n"
    "        }\n",
)

sub(
    UI + "MatchesScreen.kt",
    "private fun BellChip(\n"
    "    active: Boolean,\n"
    "    modifier: Modifier = Modifier,\n"
    "    onAction: () -> Unit,\n"
    ") {\n"
    "    var focused by remember { mutableStateOf(false) }\n"
    "    val shape = RoundedCornerShape(SaqoulaRadius.Xs)\n"
    "    Box(\n"
    "        modifier = modifier\n"
    "            .width(BellWidth)\n"
    "            .height(MatchRowHeight)\n"
    "            .focusLift(focused, cornerRadius = SaqoulaRadius.Xs)\n"
    "            .pressBounce()\n"
    "            .background(if (focused) CardNavyHigh else CardNavy, shape)\n"
    "            .border(1.dp, if (active || focused) Gold else Line, shape)\n"
    "            .onFocusChanged { focused = it.isFocused }\n"
    "            .clickable { onAction() },\n"
    "        contentAlignment = Alignment.Center,\n"
    "    ) {\n"
    "        Text(\n"
    "            text = \"🔔\",\n"
    "            fontSize = MetaSize,\n"
    "            color = if (active) Gold else Muted,\n"
    "            maxLines = 1,\n"
    "        )\n"
    "    }\n"
    "}\n",
    "private fun BellBadge(\n"
    "    active: Boolean,\n"
    "    modifier: Modifier = Modifier,\n"
    "    onAction: () -> Unit,\n"
    ") {\n"
    "    var focused by remember { mutableStateOf(false) }\n"
    "    val shape = RoundedCornerShape(SaqoulaRadius.Xs)\n"
    "    Box(\n"
    "        modifier = modifier\n"
    "            .size(BellBadgeSize)\n"
    "            .background(\n"
    "                if (active) Gold.copy(alpha = 0.18f) else Color.Transparent,\n"
    "                shape,\n"
    "            )\n"
    "            .border(1.dp, if (active || focused) Gold else Color.Transparent, shape)\n"
    "            .onFocusChanged { focused = it.isFocused }\n"
    "            .clickable { onAction() },\n"
    "        contentAlignment = Alignment.Center,\n"
    "    ) {\n"
    "        Text(\n"
    "            text = \"🔔\",\n"
    "            fontSize = BellIconSize,\n"
    "            color = if (active) Gold else Muted,\n"
    "            maxLines = 1,\n"
    "        )\n"
    "    }\n"
    "}\n",
)

sub(
    UI + "MatchesScreen.kt",
    "private val BellWidth = 44.dp\n",
    "private val BellBadgeSize = 20.dp\n"
    "private val BellIconSize = 12.sp\n",
)

sub(
    UI + "MatchesScreen.kt",
    "    if (kickoff != null) return matchClockFormat.format(kickoff)",
    "    if (kickoff != null) return matchClockFormat.format(kickoff.inCairo())",
)
sub(
    UI + "MatchesScreen.kt",
    "    val time = matchClockFormat.format(kickoff)",
    "    val time = matchClockFormat.format(kickoff.inCairo())",
)

print("part b patched: " + ", ".join(changed))
