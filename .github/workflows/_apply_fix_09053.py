# -*- coding: utf-8 -*-
import re, sys
from pathlib import Path
ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
def rep(path, old, new):
    p = ROOT / path
    t = p.read_text(encoding="utf-8")
    if old not in t: raise SystemExit("MISSING %s: %s" % (path, old[:120]))
    p.write_text(t.replace(old, new, 1), encoding="utf-8")

H="app/src/main/java/com/saqoula/tv/"
rep(H+"ui/HdmiSettings.kt", 'text = "اختار تطبيق HDMI $input"', 'text = "اختر تطبيق HDMI $input"')
rep(H+"MainActivity.kt", "import com.saqoula.tv.data.HomeAppsStore\n", "import com.saqoula.tv.data.HdmiAppsStore\nimport com.saqoula.tv.data.HomeAppsStore\n")
rep(H+"MainActivity.kt", "        HomeAppsStore.load(this)\n", "        HomeAppsStore.load(this)\n        HdmiAppsStore.load(this)\n")
(ROOT/(H+"ui/TvInputLauncher.kt")).write_text('''package com.saqoula.tv.ui

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager

/** 0.90.53: فتح مدخل HDMI رقم 1 أو 2 نفسه (مش شاشة المدخلات اللي بتقف على 1). */
internal object TvInputLauncher {
    fun openInput(context: Context, input: String): Boolean = try {
        val wanted = input.trim().takeIf { it == "1" || it == "2" } ?: return false
        val manager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
            ?: return false
        val info = manager.tvInputList.firstOrNull { item ->
            item.type == TvInputInfo.TYPE_TV_INPUT && matchesInput(item.id, wanted)
        } ?: return false
        val uri = TvContract.buildChannelUriForPassthroughInput(info.id)
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) == null) return false
        context.startActivity(intent)
        true
    } catch (error: Exception) { false }

    private fun matchesInput(id: String?, wanted: String): Boolean {
        val raw = id?.trim()?.lowercase() ?: return false
        val n = raw.replace("-", "").replace("_", "").replace(" ", "")
        return n.endsWith("hdmi$wanted") || n.endsWith(":$wanted") ||
            n.endsWith("/$wanted") || n.endsWith("in$wanted")
    }
}
''', encoding="utf-8")
rep(H+"ui/HomeScreen.kt",
    "    if (chosen.isNotBlank() && HdmiAppsStore.launchChosen(context, chosen)) return\n    val candidates = listOf(",
    "    if (chosen.isNotBlank() && HdmiAppsStore.launchChosen(context, chosen)) return\n    if (TvInputLauncher.openInput(context, input)) return\n    val candidates = listOf(")

rep(H+"data/MatchExtras.kt",
'''        Triple("shots_on_target", "على المرمى", false),
        Triple("corners", "الركنيات", false),''',
'''        Triple("shots_on_target", "على المرمى", false),
        Triple("shots_off_target", "خارج المرمى", false),
        Triple("corners", "الركنيات", false),''')
rep(H+"data/MatchExtras.kt",
'''        Triple("big_chances_created", "الفرص الكبيرة", false),
        Triple("passes_completed", "التمريرات", false),
    )''',
'''        Triple("big_chances_created", "الفرص الكبيرة", false),
        Triple("passes_completed", "التمريرات المكتملة", false),
        Triple("passes_accuracy", "دقة التمرير", true),
        Triple("saves", "التصديات", false),
    )''')
rep(H+"data/MatchExtras.kt",
    "                if (homeValue == null && awayValue == null) return@forEach\n                rows += StatPair",
    "                if (homeValue == null || awayValue == null) return@forEach\n                rows += StatPair")

rep(H+"ui/MatchExtras.kt",
'''    if (extras.stats.isNotEmpty()) {
        item(key = "extras_stats") { MatchStatsSection(extras.stats, homeName, awayName) }
    }''',
'''    val visibleStats = extras.stats.filter { it.home != null && it.away != null }
    if (visibleStats.isNotEmpty()) {
        item(key = "extras_stats") { MatchStatsSection(visibleStats, homeName, awayName) }
    }''')
rep(H+"ui/MatchExtras.kt",
'''        val results = status?.results.orEmpty()
        if (results.isEmpty()) {
            Text(
                text = "مفيش نتايج محفوظة للفريق",
                color = Muted,
                fontSize = ExtrasMetaSize,
                maxLines = 1,
            )
        } else {''',
'''        val results = status?.results.orEmpty()
        if (results.isNotEmpty()) {''')

rep(H+"ui/FixtureDetailsScreen.kt",
'''    val referee = details?.refereeLabel ?: results?.refereeLabel
    val attendance = details?.attendanceLabel ?: results?.attendanceLabel

    val venueRaw = details?.venueLabel ?: results?.venueLabel ?: cleanName(fixture.venue)
    val venueAr = venueArabicName(venueRaw)''',
'''    val referee = details?.refereeLabel ?: results?.refereeLabel ?: cleanName(fixture.referee)
    val attendance = details?.attendanceLabel ?: results?.attendanceLabel

    val venueRaw = details?.venueLabel ?: results?.venueLabel ?: cleanName(fixture.venue)
    val venueAr = cleanName(venueRaw)?.takeIf { hasArabicLetters(it) } ?: venueArabicName(venueRaw)''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''    var teamScorers by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    LaunchedEffect(fixture.gameId, homeName, awayName) {''',
'''    var teamScorers by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    var teamAssisters by remember(fixture.gameId) {
        mutableStateOf<Map<String, List<PlayerStatRow>>>(emptyMap())
    }
    LaunchedEffect(fixture.gameId, homeName, awayName) {''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''                if (homeRows.isNotEmpty() || awayRows.isNotEmpty()) {
                    mapOf("home" to homeRows, "away" to awayRows)
                } else {
                    emptyMap()
                }
            }.getOrNull()
        } ?: emptyMap()
        if (next != teamScorers) teamScorers = next
    }''',
'''                val homeAssists = topAssistersFor(table.rows, listOfNotNull(cleanName(fixture.homeAr), cleanName(fixture.home), cleanName(homeName)))
                val awayAssists = topAssistersFor(table.rows, listOfNotNull(cleanName(fixture.awayAr), cleanName(fixture.away), cleanName(awayName)))
                if (homeRows.isEmpty() && awayRows.isEmpty() && homeAssists.isEmpty() && awayAssists.isEmpty()) null
                else (mapOf("home" to homeRows, "away" to awayRows) to mapOf("home" to homeAssists, "away" to awayAssists))
            }.getOrNull()
        }
        if (next != null) {
            teamScorers = next.first
            teamAssisters = next.second
        }
    }''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''        if (teamScorers.isNotEmpty()) {
            item(key = "teamScorers") {
                TeamScorersCard(
                    homeName = homeName,
                    awayName = awayName,
                    homeRows = teamScorers["home"].orEmpty(),
                    awayRows = teamScorers["away"].orEmpty(),
                )
            }
        }''',
'''        if (teamScorers.isNotEmpty() || teamAssisters.isNotEmpty()) {
            item(key = "teamScorers") {
                TeamScorersCard(
                    homeName = homeName,
                    awayName = awayName,
                    homeScorers = teamScorers["home"].orEmpty(),
                    awayScorers = teamScorers["away"].orEmpty(),
                    homeAssisters = teamAssisters["home"].orEmpty(),
                    awayAssisters = teamAssisters["away"].orEmpty(),
                )
            }
        }''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''@Composable
private fun TeamScorersCard(
    homeName: String,
    awayName: String,
    homeRows: List<PlayerStatRow>,
    awayRows: List<PlayerStatRow>,
) {
    DetailSection(title = "هدافين الفريقين") {''',
'''@Composable
private fun TeamScorersCard(
    homeName: String,
    awayName: String,
    homeScorers: List<PlayerStatRow>,
    awayScorers: List<PlayerStatRow>,
    homeAssisters: List<PlayerStatRow> = emptyList(),
    awayAssisters: List<PlayerStatRow> = emptyList(),
) {
    val homeRows = mergeLeaders(homeScorers, homeAssisters)
    val awayRows = mergeLeaders(awayScorers, awayAssisters)
    DetailSection(title = "هدافين وصنّاع الأسيست") {''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''                row.goals?.let { goals ->
                    Text(
                        text = ltr("$goals") + " هدف",
                        color = Gold,
                        fontSize = MetaSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }''',
'''                val stat = listOfNotNull(
                    row.goals?.takeIf { it > 0 }?.let { ltr("$it") + " هدف" },
                    row.assists?.takeIf { it > 0 }?.let { ltr("$it") + " أسيست" },
                ).joinToString(" • ")
                if (stat.isNotBlank()) {
                    Text(
                        text = stat,
                        color = Gold,
                        fontSize = MetaSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }''')
rep(H+"ui/FixtureDetailsScreen.kt",
'''/** أول 3 هدافين لفريق واحد (بعدد الأهداف) من صفوف جدول الهدافين. */
private fun topScorersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys }
        .sortedByDescending { it.goals ?: 0 }
        .take(3)
}''',
'''private fun mergeLeaders(scorers: List<PlayerStatRow>, assisters: List<PlayerStatRow>): List<PlayerStatRow> {
    val byName = LinkedHashMap<String, PlayerStatRow>()
    scorers.forEach { byName[it.name] = it }
    assisters.forEach { row ->
        val old = byName[row.name]
        byName[row.name] = if (old == null) row else old.copy(assists = old.assists ?: row.assists)
    }
    return byName.values.take(5)
}

/** أول 3 هدافين لفريق واحد (بعدد الأهداف) من صفوف جدول الهدافين. */
private fun topScorersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys && (it.goals ?: 0) > 0 }
        .sortedByDescending { it.goals ?: 0 }
        .take(3)
}

/** أول صانعي أسيست لفريق واحد (بعدد الأسيست) من صفوف جدول الهدافين. */
private fun topAssistersFor(rows: List<PlayerStatRow>, teamNames: List<String>): List<PlayerStatRow> {
    val keys = teamNames.map { teamKey(it) }.filter { it.isNotBlank() }.toSet()
    if (keys.isEmpty()) return emptyList()
    return rows
        .filter { teamKey(it.team) in keys && (it.assists ?: 0) > 0 }
        .sortedByDescending { it.assists ?: 0 }
        .take(2)
}''')

rep(H+"data/NewsFeed.kt",
'''    val body: String? = null,
    val images: List<String> = emptyList(),
    val goal: NewsGoal? = null,
)''',
'''    val body: String? = null,
    val images: List<String> = emptyList(),
    val goal: NewsGoal? = null,
    val videoUrl: String? = null,
    val summaryUrl: String? = null,
    val videoId: String? = null,
)''')
rep(H+"data/NewsFeed.kt",
'''            val title = arabicTitle(item) ?: continue
            val publishedRaw = item.optString("published_at").trim().ifBlank { null }''',
'''            val title = arabicTitle(item) ?: continue
            val link = (item.optString("link").ifBlank { item.optString("url") }).trim().ifBlank { null }
            val imageUrls = imagesFrom(item)
            val image = imageUrls.firstOrNull()
            val videoUrl = textOf(item, "video_url", "video", "media_url")
            val summaryUrl = textOf(item, "summary_url", "summary_video_url")
            val videoId = textOf(item, "video_id")
            val goal = goalFrom(item.optJSONObject("goal"))
            val hasVideo = videoUrl != null || summaryUrl != null || videoId != null || goal?.mediaUrl != null
            if (link == null || image == null) continue
            if (!hasVideo && (title.contains("فيديو") || title.contains("بالفيديو"))) continue
            val publishedRaw = item.optString("published_at").trim().ifBlank { null }''')
rep(H+"data/NewsFeed.kt",
'''                link = (item.optString("link").ifBlank { item.optString("url") }).trim().ifBlank { null },
                publishedAt = publishedRaw,
                image = item.optString("image").trim().ifBlank { null },
                body = textOf(item, "body_ar", "body", "content", "full_text", "article_text", "text")
                    ?: textOf(item, "summary_ar", "summary"),
                images = imagesFrom(item),
                goal = goalFrom(item.optJSONObject("goal")),''',
'''                link = link,
                publishedAt = publishedRaw,
                image = image,
                body = textOf(item, "body_ar", "body", "content", "full_text", "article_text", "text")
                    ?: textOf(item, "summary_ar", "summary"),
                images = imageUrls,
                goal = goal,
                videoUrl = videoUrl,
                summaryUrl = summaryUrl,
                videoId = videoId,''')
rep(H+"data/NewsFeed.kt",
'''                val title = arabicTitle(item) ?: continue
                list += NewsItem(''',
'''                val title = arabicTitle(item) ?: continue
                val link = item.optString("link").trim().ifBlank { null }
                val imageUrls = imagesFrom(item)
                val image = imageUrls.firstOrNull()
                if (link == null || image == null) continue
                val videoUrl = textOf(item, "video_url", "video", "media_url")
                val summaryUrl = textOf(item, "summary_url", "summary_video_url")
                val videoId = textOf(item, "video_id")
                if (videoUrl == null && summaryUrl == null && videoId == null &&
                    (title.contains("فيديو") || title.contains("بالفيديو"))) continue
                list += NewsItem(''')
rep(H+"data/NewsFeed.kt",
'''                    link = item.optString("link").trim().ifBlank { null },
                    publishedAt = item.optString("published_at").trim().ifBlank { null },
                    image = item.optString("image").trim().ifBlank { null },
                    body = textOf(item, "summary", "body", "content"),
                    images = imagesFrom(item),
                )''',
'''                    link = link,
                    publishedAt = item.optString("published_at").trim().ifBlank { null },
                    image = image,
                    body = textOf(item, "summary", "body", "content"),
                    images = imageUrls,
                    videoUrl = videoUrl,
                    summaryUrl = summaryUrl,
                    videoId = videoId,
                )''')

rep(H+"ui/NewsScreen.kt",
'''import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color''',
'''import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale''')
rep(H+"ui/NewsScreen.kt",
'''fun NewsScreen(onBack: () -> Unit, onOpenArticle: (NewsItem) -> Unit) {
    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }''',
'''fun NewsScreen(onBack: () -> Unit, onOpenArticle: (NewsItem) -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<NewsItem>>(emptyList()) }''')
rep(H+"ui/NewsScreen.kt",
'''                                onWatch = { clip -> playing = clip },
                                onOpen = { onOpenArticle(item) },''',
'''                                onWatch = { clip -> playing = clip },
                                onWatchExternal = { url -> openVideoLink(context, url) },
                                onOpen = { onOpenArticle(item) },''')
rep(H+"ui/NewsScreen.kt",
'''    item.goal?.asClip(item.title, item.link)?.let { return it }
    return GoalLink.clipForLink(clips, item.link)
}''',
'''    item.goal?.asClip(item.title, item.link)?.let { return it }
    item.directVideoUrl()?.let { url ->
        return GoalClip(
            id = "news-" + kotlin.math.abs((item.link ?: item.title).hashCode()),
            playerAr = item.title,
            postUrl = item.link,
            mediaUrl = url,
            thumb = item.image,
            channel = item.source,
        )
    }
    return GoalLink.clipForLink(clips, item.link)
}

private fun NewsItem.directVideoUrl(): String? =
    listOfNotNull(videoUrl, summaryUrl).firstOrNull { url ->
        val c = url.trim().lowercase(Locale.ROOT)
        c.startsWith("http") && (c.contains(".mp4") || c.contains(".m3u8") || c.contains(".webm") || c.contains(".mkv") || c.contains(".mov"))
    }

private fun NewsItem.externalVideoUrl(): String? {
    val id = videoId?.trim().orEmpty()
    if (id.isNotEmpty()) return "https://www.youtube.com/watch?v=" + id
    val urls = listOfNotNull(videoUrl, summaryUrl).map { it.trim() }.filter { it.isNotEmpty() }
    return urls.firstOrNull { u -> val c = u.lowercase(Locale.ROOT); c.startsWith("http") && (c.contains("youtube.com") || c.contains("youtu.be")) }
        ?: urls.firstOrNull { u -> u.lowercase(Locale.ROOT).startsWith("http") && directVideoUrl() == null }
}

private fun openVideoLink(context: Context, url: String) {
    val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(httpUrl(url))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
    if (!opened) openInBrowser(context, url)
}''')
rep(H+"ui/NewsScreen.kt",
'''    clip: GoalClip?,
    onWatch: (GoalClip) -> Unit,
    onOpen: () -> Unit,''',
'''    clip: GoalClip?,
    onWatch: (GoalClip) -> Unit,
    onWatchExternal: (String) -> Unit,
    onOpen: () -> Unit,''')
rep(H+"ui/NewsScreen.kt",
'''    val hasVideo = clip != null && clip.playable
    val playedClip = clip''',
'''    val hasVideo = clip != null && clip.playable
    val playedClip = clip
    val externalVideo = remember(item) { item.externalVideoUrl() }''')
rep(H+"ui/NewsScreen.kt",
'''        if (hasVideo && playedClip != null) {
            WatchNowButton(
                compact = true,
                onClick = { onWatch(playedClip) },
            )
        }''',
'''        if (hasVideo && playedClip != null) {
            WatchNowButton(compact = true, onClick = { onWatch(playedClip) })
        } else if (externalVideo != null) {
            WatchNowButton(compact = true, onClick = { onWatchExternal(externalVideo) })
        }''')

bp = ROOT / "app/build.gradle.kts"
bt = bp.read_text(encoding="utf-8")
mc = re.search(r"versionCode = (\d+)", bt); mn = re.search(r'versionName = "(\d+)\.(\d+)\.(\d+)"', bt)
if not mc or not mn: raise SystemExit("version fields not found")
new_name = "%s.%s.%d" % (mn.group(1), mn.group(2), int(mn.group(3)) + 1)
bt = re.sub(r"versionCode = \d+", "versionCode = %d" % (int(mc.group(1)) + 1), bt, count=1)
bt = re.sub(r'versionName = "[^"]+"', 'versionName = "%s"' % new_name, bt, count=1)
bp.write_text(bt, encoding="utf-8")
for rel in (".github/workflows/_apply_fix_09053.py", ".github/workflows/_apply_fix_09053.yml"):
    w = ROOT / rel
    if w.exists(): w.unlink()
print("APPLIED", new_name)
