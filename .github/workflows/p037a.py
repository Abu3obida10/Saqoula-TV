# -*- coding: utf-8 -*-
import io, os, re

UI = 'app/src/main/java/com/saqoula/tv/ui/'
p = UI + 'HomeScreen.kt'


def r(x):
    return io.open(x, encoding='utf-8').read()


def w(x, t):
    io.open(x, 'w', encoding='utf-8').write(t)


def sub(f, old, new, tag=''):
    s = r(f)
    n = s.count(old)
    if n != 1:
        raise SystemExit('ANCHOR MISS %s %s (%d)' % (f, tag, n))
    w(f, s.replace(old, new))


def drop(f, sig, new):
    s = r(f)
    i = s.index(sig)
    j = s.index('\n}\n', i) + 3
    w(f, s[:i] + new + s[j:])

sub(p, '''private val arabicLocale = Locale("ar", "EG")

// 0.21.0: الفورماتير بتتعمل مرة واحدة مع تحميل الكلاس، مش عند كل إعادة رسم.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", arabicLocale)
private val time12Format = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L
''', '''private val arabicLocale = Locale("ar", "EG")

// أرقام لاتينية متسقة ومعزولة عن العربي بـLRI/PDI.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val prayerTimeFormat = DateTimeFormatter.ofPattern("h:mm", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val dateFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val hijriFormat = DateTimeFormatter.ofPattern("d MMMM", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private val time12Format = DateTimeFormatter.ofPattern("h:mm a", arabicLocale)
    .withDecimalStyle(DecimalStyle.STANDARD)
private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

private val digitRun = Regex("[0-9]+")

/** أرقام لاتينية معزولة (U+2066 … U+2069) عشان ترتيبها مايتلخبطش وهيه جنب العربي. */
internal fun String.isolated(): String = digitRun.replace(this) { "\\u2066${it.value}\\u2069" }

/** 0.37.0: بدل القص بنصغّر الخط: 18 / 16 / 14 / 13sp. */
internal fun compactFont(text: String): TextUnit {
    val length = text.trim().length
    return when {
        length <= 16 -> 18.sp
        length <= 28 -> 16.sp
        length <= 42 -> 14.sp
        else -> 13.sp
    }
}

/** سطر واحد دايمًا: بدون ellipsis وبخط بيتصغر لوحده. */
@Composable
private fun OneLineText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Normal,
    size: TextUnit? = null,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        color = color,
        fontSize = size ?: compactFont(text),
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        textAlign = textAlign,
        modifier = modifier,
    )
}
''', 'fmt')

sub(p, 'import androidx.compose.ui.unit.IntOffset\n',
    'import androidx.compose.ui.unit.IntOffset\nimport androidx.compose.ui.unit.TextUnit\n', 'i1')
sub(p, 'import java.time.format.DateTimeFormatter\n',
    'import java.time.format.DateTimeFormatter\nimport java.time.format.DecimalStyle\n', 'i2')

sub(p, '''private const val HOME_HEADER_DP = 60
private const val HOME_PRAYER_STRIP_DP = 52
private const val HOME_NEWS_DP = 36
private const val HOME_GAPS_DP = 40
private const val HOME_CARD_ROW_DP = 330
private const val HOME_CARD_ROW_LARGE_DP = 360
private const val HOME_APPS_ROW_DP = 72
private const val HOME_MIN_PRAYER_ROW_DP = 140
''', '''// 0.37.0: أوزان من ارتفاع الشاشة. 923 − 24 = 899dp:
// هيدر 64 + شريط صلاة 48 + كروت 360 + مواقيت/طقس 251 + تطبيقات 136 + أخبار 40 = 899.
private const val HOME_HEADER_WEIGHT = 64f
private const val HOME_PRAYER_STRIP_WEIGHT = 48f
private const val HOME_CARDS_WEIGHT = 360f
private const val HOME_PRAYER_ROW_WEIGHT = 251f
private const val HOME_APPS_WEIGHT = 136f
private const val HOME_NEWS_WEIGHT = 40f
''', 'c1')

sub(p, '''    // 0.34.0: الارتفاعات محسوبة من أرقام الشاشة الحقيقية (TvSafe).
    val largeFont = SaqoulaSettings.state.largeFont
    val cardRowDp = if (largeFont) HOME_CARD_ROW_LARGE_DP else HOME_CARD_ROW_DP
    val availableDp = TvSafe.TV_SAFE_HEIGHT_DP - TvSafe.SCREEN_PADDING_DP
    val fixedDp = HOME_HEADER_DP + HOME_PRAYER_STRIP_DP + HOME_NEWS_DP + HOME_GAPS_DP + cardRowDp
    val prayerRowDp = (availableDp - fixedDp - HOME_APPS_ROW_DP).coerceAtLeast(HOME_MIN_PRAYER_ROW_DP)
''', '    // 0.37.0: مفيش أرقام ارتفاع ثابتة — الأوزان تحت هي اللي بتقسم المساحة.\n', 'c2')

sub(p, '''                HeaderBar(
                    name = SaqoulaSettings.state.userName,
                    refreshing = RefreshBus.working,
                    onRefresh = refresh,
                    onMenu = { menuOpen = true },
                )

                Spacer(Modifier.height(8.dp))

                PrayerStrip(prayer = prayer, index = 0)

                Spacer(Modifier.height(8.dp))

                // 0.34.0: ارتفاع ثابت محسوب — مش weight. ولو مفيش بيانات: 3 كروت تحميل.
                Row(
                    modifier = Modifier.fillMaxWidth().height(cardRowDp.dp),
''', '''                Box(modifier = Modifier.fillMaxWidth().weight(HOME_HEADER_WEIGHT)) {
                    HeaderBar(
                        name = SaqoulaSettings.state.userName,
                        refreshing = RefreshBus.working,
                        onRefresh = refresh,
                        onMenu = { menuOpen = true },
                    )
                }

                Box(modifier = Modifier.fillMaxWidth().weight(HOME_PRAYER_STRIP_WEIGHT)) {
                    PrayerStrip(prayer = prayer, index = 0)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().weight(HOME_CARDS_WEIGHT),
''', 'l1')

sub(p, '''                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth().height(prayerRowDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {''', '''                Row(
                    modifier = Modifier.fillMaxWidth().weight(HOME_PRAYER_ROW_WEIGHT),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {''', 'l2')

sub(p, '''                Spacer(Modifier.height(8.dp))

                Box(modifier = Modifier.fillMaxWidth().height(HOME_APPS_ROW_DP.dp)) {
                    AppsRow(apps = apps, context = context)
                }

                Spacer(Modifier.height(8.dp))

                NewsTicker(news, onClick = onOpenNews)''', '''                Box(modifier = Modifier.fillMaxWidth().weight(HOME_APPS_WEIGHT)) {
                    AppsRow(apps = apps, context = context)
                }

                Box(modifier = Modifier.fillMaxWidth().weight(HOME_NEWS_WEIGHT)) {
                    NewsTicker(news, onClick = onOpenNews)
                }''', 'l3')

sub(p, '''    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        "$gregorian  •  $hijri هـ"
    }''', '''    // 0.37.0: الميلادي والهجري في سطر واحد مختصر.
    val dateLine = remember(today) {
        val gregorian = dateFormat.format(today)
        val hijri = hijriFormat.format(HijrahDate.from(today))
        "$gregorian • $hijri".isolated()
    }''', 'h0')

sub(p, '        modifier = Modifier.fillMaxWidth().height(HOME_HEADER_DP.dp),',
    '        modifier = Modifier.fillMaxWidth(),', 'h1')

sub(p, '''            Text(
                text = name,
                color = Gold,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = dateLine,
                color = Muted,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )''', '''            OneLineText(
                text = name,
                color = Gold,
                fontWeight = FontWeight.Bold,
                size = 24.sp,
                modifier = Modifier.fillMaxWidth(),
            )
            OneLineText(
                text = dateLine,
                color = Muted,
                size = 14.sp,
                modifier = Modifier.fillMaxWidth(),
            )''', 'h2')

sub(p, '''            Text(
                text = clockFormat.format(now),
                color = SoftWhite,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
            )
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            MenuButton(onMenu)''', '''            MenuButton(onMenu)
            RefreshButton(refreshing = refreshing, onRefresh = onRefresh)
            OneLineText(
                text = clockFormat.format(now),
                color = SoftWhite,
                fontWeight = FontWeight.Bold,
                size = 32.sp,
            )''', 'h3')

sub(p, '''            Text(
                text = if (progress == null) {
                    "مواقيت الصلاة لسه مش متاحة"
                } else {
                    "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}"
                },
                color = SoftWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = prayer.city,
                color = Muted,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )''', '''            OneLineText(
                text = if (progress == null) {
                    "مواقيت الصلاة لسه مش متاحة"
                } else {
                    "${progress.nextName} بعد ${minutesLeftText(progress.minutesLeft)}".isolated()
                },
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            OneLineText(text = prayer.city, color = Muted, size = 14.sp)''', 's1')

drop(p, '@Composable\nprivate fun MatchCard(', '''@Composable
private fun MatchCard(
    match: ClubMatch,
    photos: Map<String, String>,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.Card)
    val homeName = matchTeamName(match.home, match.homeNameAr)
    val awayName = matchTeamName(match.away, match.awayNameAr)
    val homeLogo = ClubDirectory.logoFor(match.homeNameAr, match.home)
    val awayLogo = ClubDirectory.logoFor(match.awayNameAr, match.away)
    val channel = match.channels.firstOrNull()

    val homeGoals = match.goals.filter { it.home == true }
    val awayGoals = match.goals.filter { it.home == false }
    val noGoals = match.goals.isEmpty() && match.scorersHome.isEmpty() && match.scorersAway.isEmpty()
    val score = scoreText(match).isolated()

    Column(
        modifier = modifier
            .entranceStagger(index)
            .focusLift(focused, cornerRadius = SaqoulaRadius.Card)
            .pressBounce()
            .background(
                brush = Brush.verticalGradient(listOf(CardNavy, DeepNavy)),
                shape = shape,
            )
            .border(if (focused) 2.dp else 1.dp, if (focused) Gold else Line, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OneLineText(
            text = (match.competition ?: match.clubName).isolated(),
            color = GoldSoft.copy(alpha = 0.9f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RemoteImage(url = homeLogo, size = 24.dp, letter = homeName)
            OneLineText(
                text = homeName,
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = score,
                color = Gold,
                fontSize = if (score == "×") 18.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
            OneLineText(
                text = awayName,
                color = SoftWhite,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
            RemoteImage(url = awayLogo, size = 24.dp, letter = awayName)
        }

        OneLineText(
            text = cardStatusText(match).isolated(),
            color = matchStatusColor(match),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )

        if (noGoals) {
            OneLineText(
                text = "مفيش أهداف",
                color = Muted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        } else {
            TeamGoalsLine(goals = homeGoals, names = match.scorersHome, photos = photos)
            TeamGoalsLine(goals = awayGoals, names = match.scorersAway, photos = photos)
        }

        OneLineText(
            text = (channel?.name ?: "لم يُعلن").isolated(),
            color = Muted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = (channel?.commentator ?: "لم يُعلن").isolated(),
            color = Muted.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = "🏟 ${match.venue ?: "لم يُعلن"}",
            color = Muted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        OneLineText(
            text = "⚖ ${match.referee ?: "لم يُعلن"}",
            color = Muted.copy(alpha = 0.85f),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}
''')

drop(p, '@Composable\nprivate fun TeamBadge(', '''@Composable
private fun TeamBadge(name: String, logo: String?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RemoteImage(url = logo, size = 24.dp, letter = name)
        OneLineText(
            text = name,
            color = SoftWhite,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
    }
}
''')

drop(p, '@Composable\nprivate fun TeamGoalsLine(', '''@Composable
private fun TeamGoalsLine(
    goals: List<MatchGoal>,
    names: List<String>,
    photos: Map<String, String>,
) {
    if (goals.isEmpty() && names.isEmpty()) return
    val text = if (goals.isNotEmpty()) {
        goals.joinToString(" • ") { goal ->
            if (goal.minute == null) goal.player else "${goal.player} ${goal.minute}’"
        }
    } else {
        names.joinToString(" • ")
    }
    val first = goals.firstOrNull()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (first != null) {
            RemoteImage(
                url = first.image ?: photos[scorerKey(first.player)],
                size = 20.dp,
                letter = first.player,
            )
        } else {
            Text(text = "⚽", color = Gold, fontSize = 16.sp, maxLines = 1, softWrap = false)
        }
        OneLineText(text = text.isolated(), color = SoftWhite, modifier = Modifier.weight(1f))
    }
}
''')

sub(p, '''        Text(
            text = "بيتم التحميل…",
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
        )''', '''        OneLineText(text = "بيتم التحميل…", color = Muted)''', 'ph')

sub(p, '''        Text(
            text = "مواقيت الصلاة • ${prayer.city}",
            color = Gold,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )''', '''        OneLineText(
            text = "مواقيت الصلاة • ${prayer.city}",
            color = Gold,
            fontWeight = FontWeight.Bold,
        )''', 'pch')

sub(p, '''                    Text(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontSize = 16.sp,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        text = prayerTimeFormat.format(time),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )''', '''                    OneLineText(
                        text = name,
                        color = if (name == nextName) Gold else Muted,
                        fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
                    )
                    OneLineText(
                        text = prayerTimeFormat.format(time).isolated(),
                        color = if (name == nextName) Gold else SoftWhite,
                        fontWeight = FontWeight.SemiBold,
                    )''', 'pt')

sub(p, '''            Column {
                Text(text = weather.now.condition, color = SoftWhite, fontSize = 16.sp)
                Text(
                    text = weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city,
                    color = Muted,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }''', '''            Column {
                OneLineText(text = weather.now.condition, color = SoftWhite)
                OneLineText(
                    text = (weather.now.feelsLikeC?.let { "بيحس زي $it°" } ?: weather.city).isolated(),
                    color = Muted,
                )
            }''', 'wx')

sub(p, '''                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = day.day, color = Muted, fontSize = 16.sp)
                    Text(text = "${day.high}°", color = SoftWhite, fontSize = 16.sp)
                }''', '''                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    OneLineText(text = day.day, color = Muted)
                    OneLineText(text = "${day.high}°".isolated(), color = SoftWhite)
                }''', 'wf')

drop(p, '@Composable\nprivate fun AppsRow(', '''@Composable
private fun AppsRow(apps: List<DeviceApp>, context: Context) {
    if (apps.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items = apps, key = { app -> app.packageName }) { app ->
            var focused by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(SaqoulaRadius.S)
            Column(
                modifier = Modifier
                    .focusLift(focused, cornerRadius = SaqoulaRadius.S)
                    .pressBounce()
                    .width(96.dp)
                    .fillMaxHeight()
                    .background(CardNavy, shape)
                    .border(1.dp, if (focused) Gold else Line, shape)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable { AppsRepository.launch(context, app.packageName) }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val icon = app.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(56.dp),
                    )
                } else {
                    Box(modifier = Modifier.size(56.dp).background(Gold.copy(alpha = 0.2f), CircleShape))
                }
                OneLineText(
                    text = app.label,
                    color = SoftWhite,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
''')

sub(p, '            .height(HOME_NEWS_DP.dp)', '            .fillMaxHeight()', 'nh')

sub(p, '''        Text(
            text = text,
            color = Muted,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )''', '''        OneLineText(text = text.isolated(), color = Muted)''', 'cb')

sub(p, '''    "live" -> if (match.minute != null) "الدقيقة ${match.minute}" else "مباشر"''',
    '''    "live" -> if (match.minute != null) "${match.minute}’" else "مباشر"''', 'mn')

drop(p, 'private fun SideMenu(', '''private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xB3000000))
                .clickable { onClose() },
        )

        // 0.37.0: 260dp، صف 36dp و2dp بينهم: 13×36 + 12×2 + عنوان 38 + حشو 24 = 554dp.
        Column(
            modifier = Modifier
                .width(260.dp)
                .fillMaxHeight()
                .background(DeepNavy)
                .border(1.dp, Line)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "الأقسام",
                color = Gold,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(items = menuItems) { item ->
                    MenuRow(
                        item = item,
                        modifier = if (item === menuItems.first()) {
                            Modifier.focusRequester(focusRequester)
                        } else {
                            Modifier
                        },
                        onOpen = {
                            onClose()
                            item.route?.let(onOpenRoute)
                        },
                    )
                }
            }
        }
    }
}
''')

drop(p, 'private fun MenuRow(', '''private fun MenuRow(item: MenuItem, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(SaqoulaRadius.S)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(if (focused) Gold.copy(alpha = 0.16f) else Color.Transparent, shape)
            .border(2.dp, if (focused) Gold else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable { onOpen() }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneLineText(
            text = item.title,
            color = if (focused) Gold else SoftWhite,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (!item.ready) {
            OneLineText(text = "قريباً", color = Muted.copy(alpha = 0.7f))
        }
    }
}
''')

s = r(p)
s, n1 = re.subn(r'^[ \t]*overflow = TextOverflow\.Ellipsis,\n', '', s, flags=re.M)
s, n2 = re.subn(r'^([ \t]*)(maxLines = )2,\n', r'\1\2 1,\n\1softWrap = false,\n', s, flags=re.M)
w(p, s)
print('HomeScreen ok: ellipsis removed', n1, 'maxLines2->1', n2)

print('A DONE')
