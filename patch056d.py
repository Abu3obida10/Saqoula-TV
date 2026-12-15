#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""0.56.0 patch part d: scorers tables, remaining clipping, changelog."""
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


# scorer row + table key
sub(
    DATA + "ScorerStats.kt",
    "    val image: String?,\n)",
    "    val image: String?,\n"
    "    /** \u0631\u0642\u0645 \u0627\u0644\u0642\u0645\u064a\u0635 \u0644\u0648 \u0645\u0648\u062c\u0648\u062f \u0641\u064a \u0627\u0644\u0645\u0644\u0641. */\n"
    "    val number: Int? = null,\n)",
)
sub(
    DATA + "ScorerStats.kt",
    "data class PlayerStatsTable(\n"
    "    val clubName: String,\n"
    "    val competition: String?,\n"
    "    val rows: List<PlayerStatRow>,\n"
    ")",
    "data class PlayerStatsTable(\n"
    "    val clubName: String,\n"
    "    val competition: String?,\n"
    "    val rows: List<PlayerStatRow>,\n"
    "    /**\n"
    "     * 0.56.0 \u2014 \u0645\u0641\u062a\u0627\u062d \u062b\u0627\u0628\u062a \u0644\u0644\u062c\u062f\u0648\u0644 (\u0631\u0642\u0645 \u0627\u0644\u0628\u0637\u0648\u0644\u0629 \u0623\u0648 \u0627\u0633\u0645 \u0627\u0644\u0646\u0627\u062f\u064a).\n"
    "     * \u0627\u0644\u062f\u0645\u062c \u0628\u0639\u062f \u0627\u0644\u062a\u062d\u062f\u064a\u062b \u0643\u0627\u0646 \u0628\u0640 clubName \u0627\u0644\u0644\u064a \u0641\u0627\u0636\u064a \u0641\u064a \u0643\u0644 \u0645\u0644\u0641\u0627\u062a \u0627\u0644\u0628\u0637\u0648\u0644\u0627\u062a.\n"
    "     */\n"
    "    val key: String = clubName,\n)",
)
sub(
    DATA + "ScorerStats.kt",
    "        return PlayerStatsTable(\n"
    "            clubName = root.optString(\"club_name\").trim(),\n"
    "            competition = competitionName,\n"
    "            rows = rows(root.optJSONArray(\"scorers\")),\n"
    "        )",
    "        return PlayerStatsTable(\n"
    "            clubName = root.optString(\"club_name\").trim(),\n"
    "            competition = competitionName,\n"
    "            rows = rows(root.optJSONArray(\"scorers\")),\n"
    "            key = competition?.optInt(\"id\", -1)?.takeIf { it > 0 }?.toString()\n"
    "                ?: root.optString(\"club_name\").trim().ifBlank {\n"
    "                    cleanName(competitionName) ?: \"table\"\n"
    "                },\n"
    "        )",
)
sub(
    DATA + "ScorerStats.kt",
    "            val name = item.optString(\"name\").trim()\n"
    "            if (name.isBlank()) continue\n"
    "            rows += PlayerStatRow(\n"
    "                rank = item.intOrNull(\"rank\"),\n"
    "                name = name,\n"
    "                team = item.optString(\"team\").trim().ifBlank { null },",
    "            // 0.56.0: \u0627\u0644\u0639\u0631\u0628\u064a \u0627\u0644\u0623\u0648\u0644 (player_ar / team_ar).\n"
    "            val name = item.optString(\"player_ar\").trim()\n"
    "                .ifBlank { item.optString(\"name\").trim() }\n"
    "            if (name.isBlank()) continue\n"
    "            rows += PlayerStatRow(\n"
    "                rank = item.intOrNull(\"rank\"),\n"
    "                name = name,\n"
    "                team = item.optString(\"team_ar\").trim().ifBlank {\n"
    "                    item.optString(\"team\").trim().ifBlank { null }\n"
    "                },",
)
sub(
    DATA + "ScorerStats.kt",
    "                image = item.optString(\"player_image\").trim().ifBlank { null },",
    "                image = item.optString(\"player_image\").trim().ifBlank { null },\n"
    "                number = item.intOrNull(\"number\"),",
)

# goals/assists screen: merge key + number column + clip
add_import(UI + "GoalsAssistsScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
sub(
    UI + "GoalsAssistsScreen.kt",
    "private val RankWidth = 34.dp\n",
    "private val RankWidth = 34.dp\n"
    "private val NumberWidth = 46.dp\n",
)
sub(
    UI + "GoalsAssistsScreen.kt",
    "                    val position = merged.indexOfFirst { it.clubName == table.clubName }",
    "                    val position = merged.indexOfFirst { it.key == table.key }",
)
sub(
    UI + "GoalsAssistsScreen.kt",
    "        HeadCell(text = \"#\", width = RankWidth)\n"
    "        Spacer(Modifier.size(PlayerPhotoSize))",
    "        HeadCell(text = \"#\", width = RankWidth)\n"
    "        Spacer(Modifier.size(PlayerPhotoSize))\n"
    "        HeadCell(text = \"\u0631\u0642\u0645\", width = NumberWidth)",
)
sub(
    UI + "GoalsAssistsScreen.kt",
    "        RemoteImage(\n"
    "            url = row.image,\n"
    "            size = PlayerPhotoSize,\n"
    "            letter = row.name.take(1),\n"
    "        )",
    "        RemoteImage(\n"
    "            url = row.image,\n"
    "            size = PlayerPhotoSize,\n"
    "            letter = row.name.take(1),\n"
    "        )\n"
    "        NumberCell(text = row.number?.toString(), width = NumberWidth)",
)
sub(
    UI + "GoalsAssistsScreen.kt",
    "                    LazyColumn(\n"
    "                        modifier = Modifier.fillMaxWidth().weight(1f),\n"
    "                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),\n"
    "                    ) {",
    "                    LazyColumn(\n"
    "                        modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),\n"
    "                        verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S4),\n"
    "                    ) {",
)

# remaining screens with a header
add_import(UI + "StandingsScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
sub(
    UI + "StandingsScreen.kt",
    "            LazyColumn(\n"
    "                modifier = Modifier.fillMaxWidth().weight(1f),",
    "            LazyColumn(\n"
    "                modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),",
)
sub(
    UI + "StandingsScreen.kt",
    "    LazyColumn(\n"
    "        modifier = modifier,",
    "    LazyColumn(\n"
    "        modifier = modifier.clipToBounds(),",
)
add_import(UI + "NewsScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
sub(
    UI + "NewsScreen.kt",
    "                items.isNotEmpty() -> LazyColumn(\n"
    "                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n"
    "                ) {",
    "                items.isNotEmpty() -> LazyColumn(\n"
    "                    modifier = Modifier.clipToBounds(),\n"
    "                    verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n"
    "                ) {",
)
add_import(UI + "FavoritesScreen.kt", "import androidx.compose.ui.draw.clipToBounds")
sub(
    UI + "FavoritesScreen.kt",
    "                    LazyColumn(\n"
    "                        modifier = Modifier.width(340.dp).fillMaxHeight(),",
    "                    LazyColumn(\n"
    "                        modifier = Modifier.width(340.dp).fillMaxHeight().clipToBounds(),",
)

# changelog
sub(
    UI + "AboutScreen.kt",
    '    "0.55.0" to ',
    '    "0.56.0" to "\u0643\u0631\u0648\u062a \u0643\u0644 \u0627\u0644\u0645\u0628\u0627\u0631\u064a\u0627\u062a 150dp \u0648\u0627\u0644\u062c\u0631\u0633 \u062c\u0648\u0647 \u0627\u0644\u0643\u0627\u0631\u062a\u060c \u0648\u0627\u0644\u0645\u062d\u062a\u0648\u0649 \u0628\u064a\u062a\u0642\u0635 \u062a\u062d\u062a \u0627\u0644\u0647\u064a\u062f\u0631\u060c \u0648\u0643\u0644 \u0627\u0644\u0623\u0648\u0642\u0627\u062a \u0628\u062a\u0648\u0642\u064a\u062a \u0627\u0644\u0642\u0627\u0647\u0631\u0629\u060c \u0648\u0623\u0633\u0645\u0627\u0621 \u0627\u0644\u0644\u0627\u0639\u0628\u064a\u0646 \u0628\u0627\u0644\u0639\u0631\u0628\u064a \u0648\u0639\u0645\u0648\u062f \u0631\u0642\u0645 \u0627\u0644\u0644\u0627\u0639\u0628 \u0641\u064a \u0627\u0644\u0647\u062f\u0627\u0641\u064a\u0646\u060c \u0648\u0623\u0633\u064a\u0633\u062a \u0643\u0644 \u0647\u062f\u0641 \u0641\u064a \u0627\u0644\u062a\u0641\u0627\u0635\u064a\u0644\",\n'
    '    "0.55.0" to ',
)

text = read(UI + "AboutScreen.kt")
marker = '    "0.27.0" to "'
a = text.find(marker)
if a < 0:
    raise SystemExit("PATCH FAILED: 0.27.0 changelog line missing")
b = text.find("\n", a)
write(UI + "AboutScreen.kt", text[:a] + text[b + 1:])

print("part d patched: " + ", ".join(changed))
