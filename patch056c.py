#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""0.56.0 patch part c: Cairo times, goal assists, commentator, clipping."""
import io
import os
import sys

ROOT = os.path.abspath(os.path.dirname(__file__) or ".")
if len(sys.argv) > 1:
    ROOT = os.path.abspath(sys.argv[1])

UI = "app/src/main/java/com/saqoula/tv/ui/"
DATA = "app/src/main/java/com/saqoula/tv/data/"
ALERT = "app/src/main/java/com/saqoula/tv/alerts/MatchAlerts.kt"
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


# times
sub(
    UI + "MatchRowCard.kt",
    "    return rowClockFormat.format(kickoff)",
    "    return rowClockFormat.format(kickoff.inCairo())",
)
sub(
    UI + "MatchRowCard.kt",
    "    val clock = rowClockFormat.format(kickoff)",
    "    val clock = rowClockFormat.format(kickoff.inCairo())",
)
sub(
    UI + "FixtureDetailsScreen.kt",
    "    val clock = fixture.kickoffAt()?.let { detailsClock.format(it) }",
    "    val clock = fixture.kickoffAt()?.let { detailsClock.format(it.inCairo()) }",
)
sub(
    UI + "FixtureDetailsScreen.kt",
    "    return matchFullFormat.format(kickoff)",
    "    return matchFullFormat.format(kickoff.inCairo())",
)
sub(
    ALERT,
    'private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", Locale("ar", "EG"))',
    'private val clockFormat = DateTimeFormatter.ofPattern("h:mm a", Locale("ar", "EG"))',
)

# assists in the goal line + commentator from game_details
sub(
    UI + "FixtureDetailsScreen.kt",
    "                detail = goalTypeLabel(goal),",
    "                detail = goalDetailLabel(goal),",
)
sub(
    UI + "FixtureDetailsScreen.kt",
    "private fun goalTypeLabel(goal: GameGoal): String? {",
    "/** \u0633\u0637\u0631 \u0627\u0644\u0647\u062f\u0641: \u0646\u0648\u0639 \u0627\u0644\u0647\u062f\u0641 + \u0635\u0627\u062d\u0628 \u0627\u0644\u0623\u0633\u064a\u0633\u062a. */\n"
    "private fun goalDetailLabel(goal: GameGoal): String? =\n"
    "    listOfNotNull(\n"
    "        goalTypeLabel(goal),\n"
    "        goal.assistName?.let { \"\u0623\u0633\u064a\u0633\u062a: \" + refLtr(it) },\n"
    "    ).joinToString(\" \u2022 \").ifBlank { null }\n"
    "\n"
    "private fun goalTypeLabel(goal: GameGoal): String? {",
)
sub(
    UI + "FixtureDetailsScreen.kt",
    "    val commentator = cleanName(fixture.commentator)",
    "    val commentator = cleanName(fixture.commentator) ?: details?.commentatorLabel",
)
add_import(UI + "FixtureDetailsScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
sub(
    UI + "FixtureDetailsScreen.kt",
    "    LazyColumn(\n"
    "        modifier = modifier,\n"
    "        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n"
    "    ) {",
    "    LazyColumn(\n"
    "        modifier = modifier.clipToBounds(),\n"
    "        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n"
    "    ) {",
)

# game details model: commentator
sub(
    DATA + "GameDetails.kt",
    "    val attendance: Int? = null,\n",
    "    val attendance: Int? = null,\n"
    "    /** 0.56.0: \u0627\u0644\u0645\u0639\u0644\u0642 \u0645\u0646 game_details. */\n"
    "    val commentator: String? = null,\n"
    "    val commentatorAr: String? = null,\n",
)
sub(
    DATA + "GameDetails.kt",
    "    val attendanceLabel: Int?\n"
    "        get() = attendance?.takeIf { it > 0 }\n",
    "    val attendanceLabel: Int?\n"
    "        get() = attendance?.takeIf { it > 0 }\n"
    "\n"
    "    val commentatorLabel: String?\n"
    "        get() = cleanName(commentatorAr) ?: cleanName(commentator)\n",
)
sub(
    DATA + "GameDetails.kt",
    "            attendance = readInt(item, \"attendance\"),\n",
    "            attendance = readInt(item, \"attendance\"),\n"
    "            commentator = cleanName(item.optString(\"commentator\")),\n"
    "            commentatorAr = cleanName(item.optString(\"commentator_ar\")),\n",
)

print("part c patched: " + ", ".join(changed))
