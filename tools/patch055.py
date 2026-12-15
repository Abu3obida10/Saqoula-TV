#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Saqoula TV 0.55.0 — patch script.

Applies targeted, exact-match replacements to the source tree.
"""
import io
import os
import sys

UI = "app/src/main/java/com/saqoula/tv/ui/"

EDITS = [
    ("app/build.gradle.kts", [
        ('        versionCode = 54\n        versionName = "0.54.0"',
         '        versionCode = 55\n        versionName = "0.55.0"'),
    ]),

    (UI + "AboutScreen.kt", [
        ('private val changelog: List<Pair<String, String>> = listOf(\n    "0.30.0" to',
         'private val changelog: List<Pair<String, String>> = listOf(\n'
         '    "0.55.0" to "هيدر ثابت 46dp في كل الشاشات، وكارت المباراة من الرئيسية بيفتح صفحة المباراة الكاملة بالأهداف والتشكيل والإحصائيات، وسرعة شريط العاجل اتظبطت",\n'
         '    "0.30.0" to'),
        ('    "0.26.0" to "شاشة الهدافين وشاشة الطقس بالتفاصيل، وملخص الصباح في الإعدادات",\n',
         ''),
    ]),

    ("app/src/main/java/com/saqoula/tv/MainActivity.kt", [
        ('import com.saqoula.tv.data.FavoritesRepository\nimport com.saqoula.tv.data.RefreshBus',
         'import com.saqoula.tv.data.FavoritesRepository\nimport com.saqoula.tv.data.Fixture\nimport com.saqoula.tv.data.RefreshBus'),
        ('import com.saqoula.tv.update.Updater\n',
         'import com.saqoula.tv.update.Updater\nimport java.time.OffsetDateTime\n'),
        ('    var matches by remember { mutableStateOf(SeedRepository.matches(context)) }\n    val reducedMotion = LocalReducedMotion.current',
         '    var matches by remember { mutableStateOf(SeedRepository.matches(context)) }\n'
         '    // 0.55.0: قايمة «كل المباريات» — كارت الرئيسية بيفتح منها الصفحة الكاملة لو لقى مباراة مطابقة.\n'
         '    var fixtures by remember { mutableStateOf<List<Fixture>>(emptyList()) }\n'
         '    val reducedMotion = LocalReducedMotion.current'),
        ('        } else {\n            MatchAlerts.reconcile(context, null)\n        }\n    }\n',
         '        } else {\n            MatchAlerts.reconcile(context, null)\n        }\n    }\n'
         '\n'
         '    // 0.55.0: نفس قايمة fixtures.json اللي صفحة FixtureDetails بتقرا منها.\n'
         '    LaunchedEffect(RefreshBus.tick) {\n'
         '        val freshFixtures = RemoteData.fixtures()\n'
         '        if (!freshFixtures.isNullOrEmpty()) fixtures = freshFixtures\n'
         '    }\n'),
        ('    // مسارات القائمة الجانبية: مفتاح واحد لكل شاشة.',
         '    // 0.55.0: كارت المباراة من الرئيسية بيفتح الصفحة الغنية لو فيه مباراة مطابقة في «كل المباريات».\n'
         '    val openMatch: (ClubMatch) -> Unit = { match ->\n'
         '        val twin = matchingFixture(fixtures, match)\n'
         '        screen = if (twin != null) {\n'
         '            Screen.FixtureDetails(MatchAlerts.fixtureKey(twin))\n'
         '        } else {\n'
         '            Screen.MatchDetails(matchKeyOf(match))\n'
         '        }\n'
         '    }\n'
         '\n'
         '    // مسارات القائمة الجانبية: مفتاح واحد لكل شاشة.'),
        ('                onOpenMatch = { match -> screen = Screen.MatchDetails(matchKeyOf(match)) },\n                onOpenNews = { screen = Screen.News },',
         '                onOpenMatch = openMatch,\n                onOpenNews = { screen = Screen.News },'),
        ('internal fun matchKeyOf(match: ClubMatch): String = MatchAlerts.matchKey(match)\n',
         'internal fun matchKeyOf(match: ClubMatch): String = MatchAlerts.matchKey(match)\n'
         '\n'
         '/**\n'
         ' * 0.55.0: مطابقة كارت الرئيسية بمباراة من «كل المباريات»: نفس وقت الانطلاق\n'
         ' * واسمي الفريقين (عربي أو إنجليزي، واحد يكفي لكل جهة). مقارنة الوقت بالـinstant\n'
         ' * عشان لو الصيغة اختلفت بين matches.json وfixtures.json ما تفرقش.\n'
         ' */\n'
         'private fun matchingFixture(fixtures: List<Fixture>, match: ClubMatch): Fixture? {\n'
         '    val kickoff = match.kickoff?.trim().orEmpty()\n'
         '    if (kickoff.isEmpty() || fixtures.isEmpty()) return null\n'
         '    val instant = runCatching { OffsetDateTime.parse(kickoff).toInstant() }.getOrNull()\n'
         '    return fixtures.firstOrNull { fixture ->\n'
         '        val fixtureKickoff = fixture.kickoff?.trim().orEmpty()\n'
         '        val sameTime = if (instant != null) {\n'
         '            runCatching { OffsetDateTime.parse(fixtureKickoff).toInstant() }.getOrNull() == instant\n'
         '        } else {\n'
         '            fixtureKickoff == kickoff\n'
         '        }\n'
         '        sameTime &&\n'
         '            sameTeamName(fixture.home, fixture.homeAr, match.home, match.homeNameAr) &&\n'
         '            sameTeamName(fixture.away, fixture.awayAr, match.away, match.awayNameAr)\n'
         '    }\n'
         '}\n'
         '\n'
         'private fun sameTeamName(\n'
         '    firstEnglish: String?,\n'
         '    firstArabic: String?,\n'
         '    secondEnglish: String?,\n'
         '    secondArabic: String?,\n'
         '): Boolean = teamNameMatches(firstEnglish, secondEnglish) ||\n'
         '    teamNameMatches(firstEnglish, secondArabic) ||\n'
         '    teamNameMatches(firstArabic, secondEnglish) ||\n'
         '    teamNameMatches(firstArabic, secondArabic)\n'
         '\n'
         'private fun teamNameMatches(first: String?, second: String?): Boolean {\n'
         '    val left = first?.trim()?.lowercase().orEmpty()\n'
         '    val right = second?.trim()?.lowercase().orEmpty()\n'
         '    if (left.isEmpty() || right.isEmpty()) return false\n'
         '    return left == right || left.contains(right) || right.contains(left)\n'
         '}\n'),
    ]),

    (UI + "HomeScreen.kt", [
        ('            minutes >= 0L -> null\n',
         '            minutes <= 0L -> null\n'),
    ]),

    (UI + "MatchDetailsScreen.kt", [
        ('import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.padding',
         'import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.padding'),
        ('import com.saqoula.tv.ui.theme.CardNavy\nimport com.saqoula.tv.ui.theme.Gold',
         'import com.saqoula.tv.ui.theme.CardNavy\nimport com.saqoula.tv.ui.theme.DeepNavy\nimport com.saqoula.tv.ui.theme.Gold'),
        ('            Row(\n'
         '                modifier = Modifier.fillMaxWidth(),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                BackButton(onBack)',
         '            Row(\n'
         '                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).\n'
         '                modifier = Modifier\n'
         '                    .fillMaxWidth()\n'
         '                    .height(HEADER_HEIGHT_DP.dp)\n'
         '                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))\n'
         '                    .padding(horizontal = SaqoulaSpace.S8),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                BackButton(onBack)'),
    ]),

    (UI + "FixtureDetailsScreen.kt", [
        ('private val DetailsHeaderHeight = 48.dp',
         'private val DetailsHeaderHeight = HEADER_HEIGHT_DP.dp'),
    ]),

    (UI + "StandingsScreen.kt", [
        ('import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.Gold',
         'import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.DeepNavy\nimport com.saqoula.tv.ui.theme.Gold'),
        ('    Row(\n'
         '        modifier = Modifier.fillMaxWidth(),\n'
         '        verticalAlignment = Alignment.CenterVertically,\n'
         '        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n'
         '    ) {\n'
         '        Column(modifier = Modifier.weight(1f)) {\n'
         '            Text(\n'
         '                text = "الترتيب",',
         '    Row(\n'
         '        // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).\n'
         '        modifier = Modifier\n'
         '            .fillMaxWidth()\n'
         '            .height(HEADER_HEIGHT_DP.dp)\n'
         '            .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))\n'
         '            .padding(horizontal = SaqoulaSpace.S8),\n'
         '        verticalAlignment = Alignment.CenterVertically,\n'
         '        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),\n'
         '    ) {\n'
         '        Column(modifier = Modifier.weight(1f)) {\n'
         '            Text(\n'
         '                text = "الترتيب",'),
    ]),

    (UI + "GoalsAssistsScreen.kt", [
        ('import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.heightIn',
         'import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.heightIn'),
        ('import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.Gold',
         'import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.DeepNavy\nimport com.saqoula.tv.ui.theme.Gold'),
        ('            Row(\n'
         '                modifier = Modifier.fillMaxWidth(),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                TableChip(label = "رجوع", bold = true, onAction = onBack)',
         '            Row(\n'
         '                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).\n'
         '                modifier = Modifier\n'
         '                    .fillMaxWidth()\n'
         '                    .height(HEADER_HEIGHT_DP.dp)\n'
         '                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))\n'
         '                    .padding(horizontal = SaqoulaSpace.S8),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                TableChip(label = "رجوع", bold = true, onAction = onBack)'),
    ]),

    (UI + "NewsScreen.kt", [
        ('import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.Gold',
         'import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.DeepNavy\nimport com.saqoula.tv.ui.theme.Gold'),
        ('            Row(\n'
         '                modifier = Modifier.fillMaxWidth(),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.SpaceBetween,\n'
         '            ) {\n'
         '                Column {\n'
         '                    Text(\n'
         '                        text = "الأخبار",',
         '            Row(\n'
         '                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).\n'
         '                modifier = Modifier\n'
         '                    .fillMaxWidth()\n'
         '                    .height(HEADER_HEIGHT_DP.dp)\n'
         '                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))\n'
         '                    .padding(horizontal = SaqoulaSpace.S8),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.SpaceBetween,\n'
         '            ) {\n'
         '                Column {\n'
         '                    Text(\n'
         '                        text = "الأخبار",'),
    ]),

    (UI + "FavoritesScreen.kt", [
        ('import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.padding',
         'import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.height\nimport androidx.compose.foundation.layout.padding'),
        ('import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.Gold',
         'import com.saqoula.tv.ui.theme.CardNavyHigh\nimport com.saqoula.tv.ui.theme.DeepNavy\nimport com.saqoula.tv.ui.theme.Gold'),
        ('            Row(\n'
         '                modifier = Modifier.fillMaxWidth(),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                ChipButton(label = "رجوع", onAction = onBack)',
         '            Row(\n'
         '                // 0.55.0: هيدر ثابت 46dp بخلفية DeepNavy (بره أي سكرول).\n'
         '                modifier = Modifier\n'
         '                    .fillMaxWidth()\n'
         '                    .height(HEADER_HEIGHT_DP.dp)\n'
         '                    .background(DeepNavy, RoundedCornerShape(SaqoulaRadius.S))\n'
         '                    .padding(horizontal = SaqoulaSpace.S8),\n'
         '                verticalAlignment = Alignment.CenterVertically,\n'
         '                horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),\n'
         '            ) {\n'
         '                ChipButton(label = "رجوع", onAction = onBack)'),
    ]),
]


def main():
    root = os.environ.get("PATCH_ROOT", os.getcwd())
    pending = []
    problems = []
    applied = 0
    for path, pairs in EDITS:
        full = os.path.join(root, path)
        if not os.path.isfile(full):
            problems.append("missing file: " + path)
            continue
        with io.open(full, "r", encoding="utf-8") as handle:
            text = handle.read()
        updated = text
        for old, new in pairs:
            hits = updated.count(old)
            if hits == 0 and new and updated.count(new) == 1:
                continue
            if hits != 1:
                problems.append(path + ": anchor hits " + str(hits))
                continue
            updated = updated.replace(old, new, 1)
            applied += 1
        if updated != text:
            pending.append((path, text, updated))
    for path, before, after in pending:
        with io.open(os.path.join(root, path), "w", encoding="utf-8", newline="\n") as handle:
            handle.write(after)
        print("patched " + path + ": " + str(len(before)) + " -> " + str(len(after)))
    report = ["# 0.55.0 patch report", "", "applied: " + str(applied),
              "files written: " + str(len(pending)), "failures: " + str(len(problems)), ""]
    report += ["- " + problem for problem in problems]
    with io.open(os.path.join(root, "PATCH_REPORT.md"), "w", encoding="utf-8", newline="\n") as handle:
        handle.write("\n".join(report) + "\n")
    print("\n".join(report))
    if applied == 0:
        print("PATCH FAILED - nothing applied")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
