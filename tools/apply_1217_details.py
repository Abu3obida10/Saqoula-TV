#!/usr/bin/env python3
"""0.88.6 — مشغل الأهداف ملء الشاشة + تنضيف قنوات المباراة + آخر 5 مباريات وقص تلقائي."""
from __future__ import annotations
import json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
GRID = '''@Composable
private fun DetailsGrid(
    competition: String,
    venueLine: String?,
    venueEn: String?,
    referee: String?,
    attendance: Int?,
    clock: String?,
    channel: String?,
    channelEn: String?,
    satLines: List<String>,
    commentator: String?,
    platform: String?,
    channels: List<MatchChannel> = emptyList(),
    homeName: String,
    awayName: String,
    homeProfile: TeamProfile?,
    awayProfile: TeamProfile?,
    onOpenChannels: (String?) -> Unit,
) {
    val infoRows = listOfNotNull(
        clock?.let { "الموعد" to it },
        venueLine?.let { "الملعب" to it },
        referee?.let { "الحكم" to refLtr(it) },
        attendance?.let { "الحضور" to refLtr(it.toString()) },
        platform?.let { "المنصة" to refLtr(it) },
    )
    val homeLast = homeProfile?.lastMatches.orEmpty()
    val awayLast = awayProfile?.lastMatches.orEmpty()
    val showLast = homeLast.isNotEmpty() || awayLast.isNotEmpty()
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val gridHeight = (screenHeight * 0.60f).let { if (it < 340.dp) 340.dp else it }
    val channelRows = channels.ifEmpty {
        if (channel != null) {
            listOf(
                MatchChannel(
                    name = channel,
                    nameAr = channel,
                    nameEn = channelEn,
                    commentator = commentator,
                    satellites = satLines.map { FixtureSatellite(sat = it, tp = null) },
                ),
            )
        } else {
            emptyList()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth().height(gridHeight),
        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
    ) {
        // الكارت الجانبي على اليمين: معلومات المباراة + قنوات الماتش + زر «قنوات المباراة».
        DetailSection(
            title = "معلومات المباراة",
            modifier = Modifier.weight(if (showLast) 1.2f else 1f).fillMaxHeight(),
        ) {
            infoRows.forEach { row -> InfoRow(row.first, row.second) }
            if (venueEn != null) {
                ShrinkText(
                    text = refLtr(venueEn),
                    color = Muted,
                    maxFontSize = 8.sp,
                    minFontSize = 7.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 62.dp),
                )
            }
            Spacer(Modifier.height(3.dp))
            if (channelRows.isEmpty()) {
                ShrinkText(
                    text = "القناة لسه مش معلنة",
                    color = Muted,
                    maxFontSize = MetaSize,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                channelRows.forEach { row -> ChannelInfoBlock(row) }
            }
            Spacer(Modifier.height(3.dp))
            OpenChannelsRow(onOpen = { onOpenChannels(channel) })
        }

        if (showLast) {
            DetailSection(
                title = "آخر 5 مباريات",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                LastFiveColumn(
                    teamName = homeName,
                    matches = homeLast,
                    modifier = Modifier.fillMaxWidth(),
                )
                LastFiveColumn(
                    teamName = awayName,
                    matches = awayLast,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** قناة واحدة في الكارت الجانبي: الاسم + المعلق/المنصة + كل قمر وتردد. */
@Composable
private fun ChannelInfoBlock(channel: MatchChannel) {
    val label = channel.nameAr ?: cleanName(channel.name) ?: cleanName(channel.nameEn)
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        if (!label.isNullOrBlank()) {
            ShrinkText(
                text = refLtr(label),
                color = SoftWhite,
                maxFontSize = MetaSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val detail = cleanName(channel.commentator)?.let { "المعلق: $it" }
            ?: cleanName(channel.platform)
        if (!detail.isNullOrBlank()) {
            ShrinkText(
                text = refLtr(detail),
                color = SoftWhite,
                maxFontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        channel.satellites.forEach { satellite ->
            val line = listOfNotNull(satellite.sat, satellite.tp)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (line.isNotBlank()) {
                ShrinkText(
                    text = refLtr(line),
                    color = Muted,
                    maxFontSize = 11.sp,
                    minFontSize = 8.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

'''

INFO = '''@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ShrinkText(
            text = label,
            color = Muted,
            maxFontSize = LabelSize,
            minFontSize = 8.sp,
            modifier = Modifier.width(58.dp),
        )
        ShrinkText(
            text = value,
            color = SoftWhite,
            maxFontSize = MetaSize,
            minFontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
    }
}

/** سطر واحد بيصغر خطه لوحده بدل «...» — مفيش نص مقطوع في صفحة التفاصيل. */
@Composable
private fun ShrinkText(
    text: String,
    color: Color,
    maxFontSize: androidx.compose.ui.unit.TextUnit,
    minFontSize: androidx.compose.ui.unit.TextUnit = 8.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    textAlign: TextAlign? = null,
    modifier: Modifier = Modifier,
) {
    val length = text.length
    val factor = when {
        length <= 16 -> 1f
        length <= 22 -> 0.90f
        length <= 30 -> 0.80f
        length <= 40 -> 0.72f
        length <= 52 -> 0.64f
        else -> 0.56f
    }
    val size = (maxFontSize.value * factor).coerceAtLeast(minFontSize.value).sp
    Text(
        text = text,
        color = color,
        fontSize = size,
        lineHeight = (size.value + 2f).sp,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        textAlign = textAlign,
        modifier = modifier,
    )
}

'''

LAST5 = '''@Composable
private fun LastFiveColumn(teamName: String, matches: List<TeamMatch>, modifier: Modifier = Modifier) {
    if (matches.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        ShrinkText(
            text = refLtr(teamName),
            color = Gold,
            maxFontSize = MetaSize,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(),
        )
        matches.take(5).forEach { match ->
            val line = teamMatchLine(match, teamName)
            Row(
                modifier = Modifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ShrinkText(
                    text = refLtr(line.date),
                    color = Muted,
                    maxFontSize = LabelSize,
                    minFontSize = 7.sp,
                    modifier = Modifier.width(50.dp),
                )
                ShrinkText(
                    text = line.text,
                    color = SoftWhite,
                    maxFontSize = MetaSize,
                    minFontSize = 8.sp,
                    modifier = Modifier.weight(1f),
                )
                ShrinkText(
                    text = line.result,
                    color = line.color,
                    maxFontSize = MetaSize,
                    minFontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

'''

HELPERS = '''/** آخر 5 مباريات بديلة من team_form.json أو results_recent.json لو ملف الفريق فاضي. */
private fun withFallbackMatches(
    profile: TeamProfile?,
    names: List<String>,
    form: Map<String, List<TeamMatch>>,
    recent: List<TeamMatch>,
): TeamProfile? {
    if (profile != null && profile.lastMatches.isNotEmpty()) return profile
    val wanted = names.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct()
    if (wanted.isEmpty()) return profile
    val fromForm = form.entries
        .firstOrNull { wanted.any { name -> name == it.key.trim().lowercase() } }
        ?.value
        .orEmpty()
        .sortedByDescending { it.kickoff ?: "" }
    val extras = fromForm.ifEmpty {
        recent.filter { match ->
            val pool = listOfNotNull(match.home, match.away, match.homeNameAr, match.awayNameAr)
                .map { it.trim().lowercase() }
            wanted.any { it in pool }
        }.sortedByDescending { it.kickoff ?: "" }
    }.take(5)
    if (extras.isEmpty()) return profile
    return if (profile != null) {
        profile.copy(lastMatches = extras)
    } else {
        TeamProfile(
            clubName = names.firstOrNull().orEmpty(),
            competition = null,
            standing = null,
            lastMatches = extras,
            nextMatches = emptyList(),
        )
    }
}

'''

NAV_LABELS = {
    "المباريات", "مباريات", "الفيديوهات", "فيديوهات", "الأخبار", "أخبار",
    "الترتيب", "ترتيب", "الانتقالات", "انتقالات", "البث المباشر", "من نحن",
    "اتصل بنا", "الرئيسية", "الإعدادات", "الأندية", "الأهداف", "النقاط",
    "فاز", "تعادل", "اكتشاف المزيد", "اشتر خرائط", "اقرأ أخبار الرياضة",
    "استكشف المدن", "اقرأ أدلة السفر", "اكتشف الثقافة", "آخر لقاءات جمعت الفريقين",
    "آخر 5 مباريات لكل فريق",
    "من اليمين: آخر مباراة · اضغط على الحرف لعرض التفاصيل",
    "Do Not Sell or Share My Personal Information", "Discover more", "More",
    "settings", "Settings",
}
NAV_LOWER = {x.lower() for x in NAV_LABELS}


def is_junk_label(value):
    if not isinstance(value, str):
        return False
    text = value.strip()
    if not text:
        return False
    if text in NAV_LABELS or text.lower() in NAV_LOWER:
        return True
    if len(text) <= 1:
        return True
    if all(ch.isdigit() or ch in " .-/" for ch in text):
        return True
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        return True
    if "·" in text or len(text) > 60:
        return True
    if text.startswith("تقام مباراة"):
        return True
    return False


def patch_text(path, pairs):
    src = path.read_text(encoding="utf-8")
    for old, new, label in pairs:
        if src.count(old) != 1:
            raise SystemExit(f"FAIL {path.name} {label}: count={src.count(old)}")
        src = src.replace(old, new)
    path.write_text(src, encoding="utf-8")
    print("patched", path.name)


def patch_fixture_details(root):
    path = root / "app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt"
    src = path.read_text(encoding="utf-8")

    def rep(old, new, label):
        nonlocal src
        n = src.count(old)
        if n != 1:
            raise SystemExit(f"FAIL details {label}: count={n}")
        src = src.replace(old, new)

    rep("import androidx.compose.ui.platform.LocalContext\n",
        "import androidx.compose.ui.platform.LocalConfiguration\nimport androidx.compose.ui.platform.LocalContext\n", "imp1")
    rep("import com.saqoula.tv.data.FixtureSatellite\n",
        "import com.saqoula.tv.data.FixtureSatellite\nimport com.saqoula.tv.data.MatchChannel\n", "imp2")
    rep("import com.saqoula.tv.data.TeamProfile\n",
        "import com.saqoula.tv.data.TeamProfile\nimport com.saqoula.tv.data.TeamProfiles\n", "imp3")
    rep("            homeProfile = profileFor(followed, found.home, found.homeAr)\n            awayProfile = profileFor(followed, found.away, found.awayAr)\n",
        "            val formTable = runCatching { TeamProfiles.teamForm() }.getOrNull().orEmpty()\n"
        "            val recentResults = runCatching { TeamProfiles.recentResults() }.getOrNull().orEmpty()\n"
        "            homeProfile = withFallbackMatches(\n"
        "                profileFor(followed, found.home, found.homeAr),\n"
        "                listOfNotNull(found.home, found.homeAr),\n"
        "                formTable,\n"
        "                recentResults,\n"
        "            )\n"
        "            awayProfile = withFallbackMatches(\n"
        "                profileFor(followed, found.away, found.awayAr),\n"
        "                listOfNotNull(found.away, found.awayAr),\n"
        "                formTable,\n"
        "                recentResults,\n"
        "            )\n", "profiles")
    rep("                homeProfile = homeProfile,\n                awayProfile = awayProfile,\n                onOpenChannels = onOpenChannels,\n            )\n",
        "                channels = cleanMatchChannels(fixture),\n                homeProfile = homeProfile,\n                awayProfile = awayProfile,\n                onOpenChannels = onOpenChannels,\n            )\n", "call")
    start = src.index("@Composable\nprivate fun DetailsGrid(")
    end = src.index("@Composable\nprivate fun InfoRow(")
    src = src[:start] + GRID + src[end:]
    start = src.index("@Composable\nprivate fun InfoRow(")
    end = src.index("/** زر «قنوات»")
    src = src[:start] + INFO + src[end:]
    start = src.index("@Composable\nprivate fun LastFiveColumn(")
    end = src.index("@Composable\nprivate fun StandingDetailLine(")
    src = src[:start] + LAST5 + src[end:]
    marker = "private suspend fun profileFor("
    if src.count(marker) != 1:
        raise SystemExit("FAIL profileFor marker")
    src = src.replace(marker, HELPERS + marker)
    path.write_text(src, encoding="utf-8")
    print("patched FixtureDetailsScreen.kt")


def patch_scripts():
    labels = repr(sorted(NAV_LABELS))
    p = ROOT / "scripts/browser_detail_sites.py"
    helper = (
        "def is_junk_channel(value) -> bool:\n"
        "    if not isinstance(value, str):\n"
        "        return False\n"
        "    text = value.strip()\n"
        "    if not text:\n"
        "        return False\n"
        "    if text in " + labels + " or text.lower() in {x.lower() for x in " + labels + "}:\n"
        "        return True\n"
        "    if len(text) <= 1:\n"
        "        return True\n"
        "    if all(ch.isdigit() or ch in \" .-/\" for ch in text):\n"
        "        return True\n"
        "    if re.fullmatch(r\"\\d{4}-\\d{2}-\\d{2}\", text):\n"
        "        return True\n"
        "    if \"·\" in text or len(text) > 60:\n"
        "        return True\n"
        "    if text.startswith(\"تقام مباراة\"):\n"
        "        return True\n"
        "    return False\n\n"
        "def make_channel_row(name, name_ar=None, commentator=None, satellites=None, online=False, source=\"\"):\n"
        "    name = clean(name)\n"
        "    if not name or is_junk_channel(name):\n"
        "        return None\n"
        "    if is_junk_channel(name_ar):\n"
        "        name_ar = None\n"
        "    if is_junk_channel(commentator):\n"
        "        commentator = None\n"
    )
    patch_text(p, [
        ("def make_channel_row(name, name_ar=None, commentator=None, satellites=None, online=False, source=\"\"):\n    name = clean(name)\n    if not name:\n        return None\n", helper, "yss-helper"),
        ("                        if ch and len(ch) < 60 and not ch.startswith((\"http\", \"More\")):",
         "                        if ch and len(ch) < 60 and not ch.startswith((\"http\", \"More\")) and not is_junk_channel(ch) and not is_junk_channel(cm):", "yss-loop"),
    ])

    p = ROOT / "scripts/collect_livefeed_browser.py"
    helper = (
        "NAV_LABELS = " + labels + "\n\n"
        "def is_nav_label(value):\n"
        "    text = (value or \"\").strip()\n"
        "    if not text:\n"
        "        return True\n"
        "    if text in NAV_LABELS or text.lower() in {x.lower() for x in NAV_LABELS}:\n"
        "        return True\n"
        "    if len(text) <= 1:\n"
        "        return True\n"
        "    if all(ch.isdigit() or ch in \" .-/\" for ch in text):\n"
        "        return True\n"
        "    if re.fullmatch(r\"\\d{4}-\\d{2}-\\d{2}\", text):\n"
        "        return True\n"
        "    if \"·\" in text or len(text) > 60:\n"
        "        return True\n"
        "    if text.startswith(\"تقام مباراة\"):\n"
        "        return True\n"
        "    return False\n\n"
        "def parse_dialog(text, expected_total=None):"
    )
    patch_text(p, [
        ("def parse_dialog(text, expected_total=None):", helper, "lf-helper"),
        ("        if not c.get(\"name\") or c[\"name\"] in ONLINE_WORDS or \"Loading channels\" in c[\"name\"]:\n            continue",
         "        if not c.get(\"name\") or c[\"name\"] in ONLINE_WORDS or \"Loading channels\" in c[\"name\"]:\n            continue\n        if is_nav_label(c[\"name\"]) or is_nav_label(c.get(\"commentator\")):\n            continue", "lf-dialog"),
        ("        name = ch.get(\"name\") or \"\"\n        bare = cl.bare_name(name) or name\n",
         "        name = ch.get(\"name\") or \"\"\n        bare = cl.bare_name(name) or name\n        if is_nav_label(bare) or is_nav_label(name):\n            continue\n", "lf-rows"),
    ])

    p = ROOT / "scripts/collect_livefeed.py"
    helper = (
        "def is_nav_label(value) -> bool:\n"
        "    if not isinstance(value, str):\n"
        "        return False\n"
        "    text = value.strip()\n"
        "    if not text:\n"
        "        return False\n"
        "    if text in " + labels + " or text.lower() in {x.lower() for x in " + labels + "}:\n"
        "        return True\n"
        "    if len(text) <= 1:\n"
        "        return True\n"
        "    if all(ch.isdigit() or ch in \" .-/\" for ch in text):\n"
        "        return True\n"
        "    if re.fullmatch(r\"\\d{4}-\\d{2}-\\d{2}\", text):\n"
        "        return True\n"
        "    if \"·\" in text or len(text) > 60:\n"
        "        return True\n"
        "    if text.startswith(\"تقام مباراة\"):\n"
        "        return True\n"
        "    return False\n\n\n"
        "def cairo_zone():"
    )
    patch_text(p, [
        ("def cairo_zone():", helper, "cl-helper"),
        ("            name = clean_name(CH_NAME_RE.search(chunk).group(1)) if CH_NAME_RE.search(chunk) else None\n            if not name:\n                continue",
         "            name = clean_name(CH_NAME_RE.search(chunk).group(1)) if CH_NAME_RE.search(chunk) else None\n            if not name or is_nav_label(name):\n                continue", "cl-rows"),
        ("            name = clean_name(text_of(entry.get(\"name\") or entry.get(\"channel\") or entry.get(\"channel_name\") or \"\"))\n            if not name:\n                continue",
         "            name = clean_name(text_of(entry.get(\"name\") or entry.get(\"channel\") or entry.get(\"channel_name\") or \"\"))\n            if not name or is_nav_label(name):\n                continue", "cl-full"),
        ("                name = clean_name(entry)\n                if name:\n                    out.append({\"name\": name, \"online\": False, \"satellites\": [], \"commentator\": None})",
         "                name = clean_name(entry)\n                if name and not is_nav_label(name):\n                    out.append({\"name\": name, \"online\": False, \"satellites\": [], \"commentator\": None})", "cl-str"),
    ])


def clean_channels_list(rows):
    kept = []
    for row in rows or []:
        if not isinstance(row, dict):
            continue
        sources = row.get("sources") or []
        if any("browser-ysscores" in str(s) for s in sources):
            continue
        name = row.get("name")
        name_ar = row.get("name_ar")
        comm = row.get("commentator")
        if is_junk_label(name) or is_junk_label(name_ar) or is_junk_label(comm):
            continue
        if comm and re.fullmatch(r"[A-Za-z]+\s+\d+\.\d+\s*[EW]", str(comm).strip()):
            row = dict(row)
            row["commentator"] = None
        kept.append(row)
    return kept


def clean_data():
    fx_path = ROOT / "docs/data/fixtures.json"
    payload = json.loads(fx_path.read_text(encoding="utf-8"))
    removed = 0
    for fx in payload.get("matches") or []:
        if not isinstance(fx, dict):
            continue
        chs = fx.get("channels")
        if isinstance(chs, list):
            kept = clean_channels_list(chs)
            removed += len(chs) - len(kept)
            fx["channels"] = kept
        lf = fx.get("livefeed_channels")
        if isinstance(lf, list):
            kept = clean_channels_list(lf)
            if len(kept) != len(lf):
                fx["livefeed_channels"] = kept
                fx["livefeed_channels_count"] = len(kept)
        comms = fx.get("commentators")
        if isinstance(comms, list):
            cleaned = [c for c in comms if not is_junk_label(c)]
            if cleaned:
                fx["commentators"] = cleaned
            else:
                fx.pop("commentators", None)
        for field in ("commentator", "commentator_ar", "channel", "channel_ar"):
            if is_junk_label(fx.get(field)):
                fx[field] = None
    fx_path.write_text(json.dumps(payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("fixtures.json: removed", removed, "junk channel rows, matches=", len(payload.get("matches") or []))

    lf_path = ROOT / "docs/data/livefeed_channels.json"
    lf_payload = json.loads(lf_path.read_text(encoding="utf-8"))
    removed_lf = 0
    for match in lf_payload.get("matches") or []:
        if not isinstance(match, dict):
            continue
        chs = match.get("channels")
        if isinstance(chs, list):
            kept = clean_channels_list(chs)
            removed_lf += len(chs) - len(kept)
            match["channels"] = kept
            match["channels_count"] = len(kept)
    lf_path.write_text(json.dumps(lf_payload, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("livefeed_channels.json: removed", removed_lf, "junk rows, matches=", len(lf_payload.get("matches") or []))


def bump_version():
    path = ROOT / "app/build.gradle.kts"
    src = path.read_text(encoding="utf-8")
    code_m = re.search(r"versionCode\s*=\s*(\d+)", src)
    name_m = re.search(r'versionName\s*=\s*"([^"]+)"', src)
    if not code_m or not name_m:
        raise SystemExit("FAIL version not found")
    code = int(code_m.group(1)) + 1
    nums = [int(part) for part in name_m.group(1).split(".")]
    nums[-1] += 1
    name = ".".join(str(n) for n in nums)
    src = src[:code_m.start(1)] + str(code) + src[code_m.end(1):]
    src = src[:name_m.start(1)] + name + src[name_m.end(1):]
    path.write_text(src, encoding="utf-8")
    print("version ->", name, "(", code, ")")


def main():
    patch_fixture_details(ROOT)
    patch_scripts()
    clean_data()
    bump_version()
    for temp in (ROOT / "tools/apply_1217_details.py", ROOT / ".github/workflows/patch-1217-details.yml"):
        if temp.exists():
            temp.unlink()
            print("removed", temp.name)
    return 0


if __name__ == "__main__":
    sys.exit(main())
