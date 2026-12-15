# ---------- apps row fills band ----------
once('''    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.APPS_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(HomeLayout.TILE_GAP_DP.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {''',
     '''    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(HomeLayout.TILE_GAP_DP.dp, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {''', "apps row fill")

# ---------- goals: first two + N ----------
old_goals = '''    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_GOAL_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
    ) {
        goals.take(6).forEachIndexed { index, chip ->'''
new_goals = '''    // 0.60.1: أول هدفين وبعدهم «+N» — عشان السطر ما يطولش ويفضل في ارتفاعه.
    val shown = goals.take(2)
    val extra = goals.size - shown.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(HomeLayout.CARD_GOAL_ROW_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (onStart) Arrangement.Start else Arrangement.End,
    ) {
        shown.forEachIndexed { index, chip ->'''
once(old_goals, new_goals, "goals take 2")

old_tail = '''                lineHeight = 17.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun homeGoalLabel(chip: RefGoalChip): String ='''
new_tail = '''                lineHeight = 17.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (extra > 0) {
            Text(
                text = " +$extra ",
                color = Gold.copy(alpha = 0.9f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun homeGoalLabel(chip: RefGoalChip): String ='''
once(old_tail, new_tail, "goals +N")


# ---------- ColumnScope import ----------
once("import androidx.compose.foundation.layout.Column\n",
     "import androidx.compose.foundation.layout.Column\nimport androidx.compose.foundation.layout.ColumnScope\n", "import ColumnScope")

# ---------- stale duplicate KDoc above HeaderBar ----------
once('''/**
 * الهيدر 96dp (0.59.0): الاسم والتاريخ الهجري وشريط حالة الصلاة على اليمين،
 * والساعة وأزرار القائمة والتحديث على الشمال. شريط حالة الصلاة كان باند لوحده
 * (44dp) قبل 0.59.0 — دلوقتي جوه باند الهيدر عشان العمود يطلع 923dp بالظبط.
 */
/**''', '/**', 'stale kdoc')

# ---------- app tiles: weight instead of fixed width ----------
once('''        faithDoors.forEach { door ->
            FaithTile(door = door, onOpen = { onOpenRoute(door.route) })
        }
        apps.take(HomeLayout.DEVICE_TILES).forEach { app ->
            key(app.packageName) {
                AppTile(app = app, onOpen = { AppsRepository.launch(context, app.packageName) })
            }
        }''', '''        // 0.60.1: كل خانة وزن 1 — الصف بيملأ العرض بالظبط على أي مقاس شاشة.
        faithDoors.forEach { door ->
            FaithTile(
                door = door,
                onOpen = { onOpenRoute(door.route) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        apps.take(HomeLayout.DEVICE_TILES).forEach { app ->
            key(app.packageName) {
                AppTile(
                    app = app,
                    onOpen = { AppsRepository.launch(context, app.packageName) },
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }''', "tiles weight")

once('''private fun FaithTile(door: FaithDoor, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .width(HomeLayout.TILE_WIDTH_DP.dp)
            .fillMaxHeight()''', '''private fun FaithTile(door: FaithDoor, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()''', "faith tile sig")

once('''private fun AppTile(app: DeviceApp, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = Modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()
            .width(HomeLayout.TILE_WIDTH_DP.dp)
            .fillMaxHeight()''', '''private fun AppTile(app: DeviceApp, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Column(
        modifier = modifier
            .focusLift(focused, cornerRadius = SaqoulaRadius.S)
            .pressBounce()''', "app tile sig")

open(src_path, "w", encoding="utf-8").write(text)
print("HomeScreen.kt written:", len(text), "chars")

# ---------- version bump ----------
import re
gradle_path = REPO + "/app/build.gradle.kts"
gradle = open(gradle_path, encoding="utf-8").read()
found = re.search(r"versionCode = (\d+)", gradle)
if not found:
    raise SystemExit("FAIL versionCode not found")
current = int(found.group(1))
gradle = gradle.replace("versionCode = %d" % current, "versionCode = %d" % (current + 1), 1)
gradle = re.sub(r'versionName = "[^"]*"', 'versionName = "0.60.1"', gradle, count=1)
open(gradle_path, "w", encoding="utf-8").write(gradle)
print("build.gradle.kts versionCode", current, "->", current + 1)
