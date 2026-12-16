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

# ---------- 1) GameDetails.kt ----------
p = "app/src/main/java/com/saqoula/tv/data/GameDetails.kt"
t = read(p)

t = rep(
    t,
    '''data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
) {''',
    '''data class LineupPlayer(
    val name: String?,
    val nameAr: String?,
    val number: Int?,
    val position: String?,
    val rating: Double?,
    val image: String? = null,
) {''',
    "LineupPlayer image",
)

t = rep(
    t,
    '''    val homeBench: List<LineupPlayer> = emptyList(),
    val awayBench: List<LineupPlayer> = emptyList(),
) {
    val isComplete: Boolean get() = home.size >= 11 && away.size >= 11
}''',
    '''    val homeBench: List<LineupPlayer> = emptyList(),
    val awayBench: List<LineupPlayer> = emptyList(),
    val homeFormation: String? = null,
    val awayFormation: String? = null,
) {
    val isComplete: Boolean get() = home.size >= 11 && away.size >= 11
}''',
    "GameLineup formations",
)

t = rep(
    t,
    '''        return GameLineup(
            formation = formation,
            home = home,
            away = away,
            homeBench = homeBench,
            awayBench = awayBench,
        )''',
    '''        return GameLineup(
            formation = formation,
            home = home,
            away = away,
            homeBench = homeBench,
            awayBench = awayBench,
            homeFormation = cleanName(raw?.optString("home_formation"))
                ?: cleanName(item.optString("home_formation"))
                ?: formation,
            awayFormation = cleanName(raw?.optString("away_formation"))
                ?: cleanName(item.optString("away_formation"))
                ?: formation,
        )''',
    "readLineup formations",
)

t = rep(
    t,
    '''            players += LineupPlayer(
                name = cleanName(item.optString("name")),
                nameAr = cleanName(item.optString("name_ar")),
                number = readInt(item, "number"),
                position = cleanName(item.optString("position")),
                rating = readDouble(item, "rating"),
            )''',
    '''            players += LineupPlayer(
                name = cleanName(item.optString("name")),
                nameAr = cleanName(item.optString("name_ar")),
                number = readInt(item, "number"),
                position = cleanName(item.optString("position")),
                rating = readDouble(item, "rating"),
                image = cleanName(item.optString("image"))
                    ?: cleanName(item.optString("photo"))
                    ?: cleanName(item.optString("photo_url")),
            )''',
    "readPlayers image",
)
write(p, t)

# ---------- 2) build.gradle.kts (Coil + version bump) ----------
p = "app/build.gradle.kts"
t = read(p)

t = rep(
    t,
    '''    implementation("com.google.zxing:core:3.5.3")''',
    '''    implementation("com.google.zxing:core:3.5.3")

    // صور اللاعبين في ملعب التشكيل — Coil.
    implementation("io.coil-kt:coil-compose:2.7.0")''',
    "coil dependency",
)

m_code = re.search(r'(versionCode\s*=\s*)(\d+)', t)
m_name = re.search(r'(versionName\s*=\s*")([0-9]+)\.([0-9]+)\.([0-9]+)(")', t)
if not m_code or not m_name:
    sys.exit("VERSION FAIL")
new_code = int(m_code.group(2)) + 1
major, minor, patch = int(m_name.group(2)), int(m_name.group(3)), int(m_name.group(4))
new_name = f"{major}.{minor}.{patch + 1}"
t = t[:m_code.start(2)] + str(new_code) + t[m_code.end(2):]
t = re.sub(r'(versionName\s*=\s*")[0-9]+\.[0-9]+\.[0-9]+(")', r'\g<1>' + new_name + r'\g<2>', t, count=1)
write(p, t)
print("version", new_name, new_code)

# ---------- 3) FixtureDetailsScreen.kt ----------
p = "app/src/main/java/com/saqoula/tv/ui/FixtureDetailsScreen.kt"
t = read(p)

t = rep(
    t,
    '''        item(key = "reminder") { FixtureReminderCard(fixture, homeName, awayName) }''',
    '''        if (lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())) {
            item(key = "lineupPitch") {
                LineupPitchCard(
                    lineup = lineup,
                    homeName = homeName,
                    awayName = awayName,
                )
            }
        }

        item(key = "reminder") { FixtureReminderCard(fixture, homeName, awayName) }''',
    "lineup item",
)

t = rep(
    t,
    '''        if (lineup != null && (lineup.homeBench.isNotEmpty() || lineup.awayBench.isNotEmpty())) {
            item(key = "bench") {
                DetailSection(title = "البدلاء") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
                    ) {
                        BenchColumn(
                            title = "بدلاء " + refLtr(homeName),
                            players = lineup.homeBench,
                            modifier = Modifier.weight(1f),
                        )
                        BenchColumn(
                            title = "بدلاء " + refLtr(awayName),
                            players = lineup.awayBench,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

''',
    "",
    "remove old bench item",
)

t = rep(
    t,
    '''                homeName = homeName,
                awayName = awayName,
                lineup = lineup,
                homeProfile = homeProfile,''',
    '''                homeName = homeName,
                awayName = awayName,
                homeProfile = homeProfile,''',
    "grid call lineup arg",
)

t = rep(
    t,
    '''    homeName: String,
    awayName: String,
    lineup: GameLineup?,
    homeProfile: TeamProfile?,''',
    '''    homeName: String,
    awayName: String,
    homeProfile: TeamProfile?,''',
    "grid signature lineup",
)

t = rep(
    t,
    '''    val hasLineup = lineup != null && (lineup.home.isNotEmpty() || lineup.away.isNotEmpty())
    val homeLast = homeProfile?.lastMatches.orEmpty()''',
    '''    val homeLast = homeProfile?.lastMatches.orEmpty()''',
    "hasLineup val",
)

old_lineup_block = '''        if (hasLineup && lineup != null) {
            DetailSection(
                title = "التشكيل" + (lineup.formation?.let { " • $it" } ?: ""),
                modifier = Modifier.weight(1.3f).fillMaxHeight(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
                ) {
                    LineupTeamColumn(
                        teamName = homeName,
                        players = lineup.home,
                        accent = Gold,
                        modifier = Modifier.weight(1f),
                    )
                    LineupTeamColumn(
                        teamName = awayName,
                        players = lineup.away,
                        accent = SoftWhite,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else if (homeLast.isNotEmpty() || awayLast.isNotEmpty()) {'''
new_lineup_block = '''        if (homeLast.isNotEmpty() || awayLast.isNotEmpty()) {'''
t = rep(t, old_lineup_block, new_lineup_block, "grid lineup column")

# remove LineupTeamColumn + BenchColumn composables
start = t.find("@Composable\nprivate fun LineupTeamColumn(")
end_marker = "// ------------------------------------------------------------------\n// الأهداف والبطاقات والأحداث"
end = t.find(end_marker)
if start < 0 or end < 0 or end <= start:
    sys.exit(f"REMOVE FAIL start={start} end={end}")
t = t[:start] + t[end:]

# remove imports now unused
for imp in [
    "import com.saqoula.tv.data.GameLineup\n",
    "import com.saqoula.tv.data.LineupPlayer\n",
]:
    if imp in t:
        t = t.replace(imp, "", 1)

if "LineupTeamColumn" in t or "BenchColumn" in t or "GameLineup" in t or "LineupPlayer" in t:
    sys.exit("LEFTOVER old lineup refs")

write(p, t)

# ---------- 4) PitchLineup.kt (جاي من فرع pitch-src) ----------
if not (ROOT / "app/src/main/java/com/saqoula/tv/ui/PitchLineup.kt").is_file():
    sys.exit("PitchLineup.kt missing")
print("patched ok")
