#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""0.56.0 patch: compact match cards + clipped lists + Cairo times + Arabic players.

Works on repo paths from the repository root; any replacement that is not found
raises, so nothing is committed on a bad match.
"""
import io
import os
import sys

ROOT = os.path.abspath(os.path.dirname(__file__) or ".")
if len(sys.argv) > 1:
    ROOT = os.path.abspath(sys.argv[1])

UI = "app/src/main/java/com/saqoula/tv/ui/"
DATA = "app/src/main/java/com/saqoula/tv/data/"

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
            % (rel, count, found, old[:400])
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


# 1) version
sub("app/build.gradle.kts", "versionCode = 55", "versionCode = 56")
sub("app/build.gradle.kts", 'versionName = "0.55.0"', 'versionName = "0.56.0"')

# 2) shared Cairo time helpers
sub(
    UI + "MatchUiHelpers.kt",
    'internal val matchShortFormat: DateTimeFormatter =\n'
    '    DateTimeFormatter.ofPattern("d MMM", matchLocale)\n',
    'internal val matchShortFormat: DateTimeFormatter =\n'
    '    DateTimeFormatter.ofPattern("d MMM", matchLocale)\n'
    '\n'
    '/**\n'
    ' * 0.56.0 — \u0643\u0644 \u0648\u0642\u062a \u0628\u064a\u0637\u0644\u0639 \u0641\u064a \u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0628\u064a\u062a\u062d\u0648\u0644 \u0644\u0644\u0642\u0627\u0647\u0631\u0629 \u0642\u0628\u0644 \u0627\u0644\u062a\u0646\u0633\u064a\u0642.\n'
    ' */\n'
    'internal val cairoZone: java.time.ZoneId = java.time.ZoneId.of("Africa/Cairo")\n'
    '\n'
    'internal fun java.time.OffsetDateTime.inCairo(): java.time.ZonedDateTime =\n'
    '    atZoneSameInstant(cairoZone)\n',
)

sub(
    UI + "MatchUiHelpers.kt",
    "        matchFullFormat.format(OffsetDateTime.parse(kickoff))",
    "        matchFullFormat.format(OffsetDateTime.parse(kickoff).inCairo())",
)
sub(
    UI + "MatchUiHelpers.kt",
    "        matchShortFormat.format(OffsetDateTime.parse(kickoff))",
    "        matchShortFormat.format(OffsetDateTime.parse(kickoff).inCairo())",
)

# 3) match card: 150dp cap + requested sizes
sub(
    UI + "MatchRefCard.kt",
    "internal val RefCardHeight = 208.dp\n"
    "\n"
    "private val RefBackground = Color(0xFF0E1626)\n"
    "private val RefBorder = Color(0xFF39415A)\n"
    "private val RefChannelColor = Color(0xFFD9A54A)\n"
    "private val RefCommentatorColor = Color(0xFF8FE3A8)\n"
    "private val RefCorner = 10.dp\n",
    "internal val RefCardHeight = 150.dp\n"
    "\n"
    "private val RefBackground = Color(0xFF0E1626)\n"
    "private val RefBorder = Color(0xFF39415A)\n"
    "private val RefChannelColor = Color(0xFFD9A54A)\n"
    "private val RefCommentatorColor = Color(0xFF8FE3A8)\n"
    "private val RefCorner = 8.dp\n"
    "private val RefLogoSize = 28.dp\n"
    "private val RefNameSize = 14.sp\n"
    "private val RefScoreSize = 22.sp\n"
    "private val RefDetailSize = 10.sp\n"
    "private val RefGoalSize = 10.sp\n"
    "private val RefGoalLatinSize = 9.sp\n"
    "private val RefGoalPhotoSize = 14.dp\n"
    "private val RefGoalRowHeight = 16.dp\n",
)

add_import(UI + "MatchRefCard.kt", "import androidx.compose.foundation.layout.heightIn")
add_import(UI + "MatchRefCard.kt", "import androidx.compose.ui.draw.clip")
