# Peek A6 - drawer detail
## HomeScreen 330-475
330:     refDp: Float,
331:     screenHeightDp: Float,
332:     content: @Composable () -> Unit,
333: ) {
334:     val scale = (weight * screenHeightDp / refDp).coerceIn(0.2f, 4f)
335:     Box(
336:         modifier = Modifier
337:             .fillMaxWidth()
338:             .weight(weight)
339:             .clipToBounds(),
340:     ) {
341:         ScaledDensity(scale = scale, content = content)
342:     }
343: }
344: 
345: /** فاصل بين باندين — وزنه من الشاشة زي الباندات، مش رقم ثابت. */
346: @Composable
347: private fun ColumnScope.BandGap(weight: Float) {
348:     Spacer(
349:         modifier = Modifier
350:             .fillMaxWidth()
351:             .weight(weight),
352:     )
353: }
354: 
355: /** بيعيد تعريف الكثافة، فكل dp وsp جوه الباند بيتحجّم بنفس النسبة. */
356: @Composable
357: private fun ScaledDensity(scale: Float, content: @Composable () -> Unit) {
358:     val base = LocalDensity.current
359:     CompositionLocalProvider(
360:         LocalDensity provides Density(base.density * scale, base.fontScale),
361:         content = content,
362:     )
363: }
364: 
365: /** سرعة تمرير شريط الأخبار العاجلة: 40dp في الثانية. */
366: private const val NEWS_SPEED_DP_PER_SECOND = 40f
367: 
368: private data class MenuItem(val title: String, val ready: Boolean, val route: String? = null)
369: 
370: // 0.21.0: كل الأقسام جاهزة (ready = true)، ومفيش «قريباً» في القائمة الجانبية.
371: // 0.23.0: «عن التطبيق» اتضافت آخر القايمة. 0.26.0: «الهدافين». 0.33.0: «المنصات».
372: // 0.60.0: «فحص النظام» بعد الإعدادات.
373: // 0.79.0: الدرج قصير وواضح — 13 مدخل بس. الترتيب والهدافين والأهداف والاسيست
374: // موجودين في تبويبات «كل المباريات»، وفحص النظام جوه الإعدادات، والمنصات وIPTV
375: // والأذكار ليها مداخل جوه شاشاتها. «الرئيسية» من غير مسار: بتقفل الدرج وبترجع للرئيسية.
376: private val menuItems = listOf(
377:     MenuItem("الرئيسية", ready = true),
378:     MenuItem("المفضلة", ready = true, route = "favorites"),
379:     MenuItem("كل المباريات", ready = true, route = "matches"),
380:     MenuItem("القنوات", ready = true, route = "channels"),
381:     MenuItem("الأخبار", ready = true, route = "news"),
382:     MenuItem("القرآن", ready = true, route = "quran"),
383:     MenuItem("القرّاء", ready = true, route = "reciters"),
384:     MenuItem("الابتهالات", ready = true, route = "ibtihalat"),
385:     MenuItem("الإذاعات", ready = true, route = "radio"),
386:     MenuItem("الإنشاء والابتهالات", ready = true, route = "waaz"),
387:     MenuItem("المشغل الصوتي", ready = true, route = "audioplayer"),
388:     MenuItem("الوسائط", ready = true, route = "media"),
389:     MenuItem("التطبيقات", ready = true, route = "apps"),
390:     MenuItem("الإعدادات", ready = true, route = "settings"),
391:     MenuItem("عن التطبيق", ready = true, route = "about"),
392: )
393: 
394: /** ساعة الدقيقة الواحدة — بتعيد رسم اللي بيقراها بس. */
395: @Composable
396: private fun rememberMinuteClock(): LocalDateTime {
397:     var now by remember { mutableStateOf(LocalDateTime.now()) }
398:     LaunchedEffect(Unit) {
399:         while (true) {
400:             now = LocalDateTime.now()
401:             val wait = 60_000L - (System.currentTimeMillis() % 60_000L)
402:             delay(if (wait < 250L) 250L else wait)
403:         }
404:     }
405:     return now
406: }
407: 
408: /** 0.62.0: ساعة الثانية — بتعيد رسم اللي بيقراها بس (ساعة الهيدر). */
409: @Composable
410: private fun rememberSecondClock(): LocalDateTime {
411:     var now by remember { mutableStateOf(LocalDateTime.now()) }
412:     LaunchedEffect(Unit) {
413:         while (true) {
414:             now = LocalDateTime.now()
415:             val wait = 1_000L - (System.currentTimeMillis() % 1_000L)
416:             delay(if (wait < 60L) 60L else wait)
417:         }
418:     }
419:     return now
420: }
421: 
422: /**
423:  * الرئيسية — 1641×923dp، والمقاسات من قياسات صاحب المشروع بالبكسل (0.59.0):
424:  *
425:  *  3 | هيدر 96 | كروت 394 | 11 | طقس+صلاة 158 | 1 | تطبيقات 124 | 28 |
426:  *  شريط آية 47 | 13 | أخبار 33 | 15  =  923dp
427:  *
428:  * مفيش فراغ تاني في العمود، وكل باند بارتفاعه بالظبط.
429:  */
430: @Composable
431: fun HomeScreen(
432:     matches: List<ClubMatch>,
433:     onOpenRoute: (String) -> Unit,
434:     onOpenMatch: (ClubMatch) -> Unit,
435:     onOpenNews: () -> Unit,
436:     onOpenWeather: () -> Unit = {},
437: ) {
438:     val context = LocalContext.current
439:     val latestMatches by rememberUpdatedState(matches)
440: 
441:     var prayer by remember { mutableStateOf(SeedRepository.prayerTimes(context)) }
442:     var news by remember { mutableStateOf(SeedRepository.news(context)) }
443:     var weather by remember { mutableStateOf(WeatherRepository.load(context)) }
444:     var scorerPhotos by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
445:     // 0.62.0: تفاصيل الكارت (القناة والمعلق والحكم والاستاد والأهداف) من fixtures.json،
446:     // بتتملى مرة واحدة وبتتدمج مع بيانات matches.json.
447:     var fixtureDetails by remember { mutableStateOf<Map<String, HomeFixtureDetail>>(emptyMap()) }
448:     LaunchedEffect(Unit) {
449:         fixtureDetails = HomeFixtureDetails.load()
450:     }
451:     val apps = remember { AppsRepository.launchableApps(context) }
452: 
453:     var cacheAge by remember { mutableStateOf<String?>(null) }
454:     var menuOpen by remember { mutableStateOf(false) }
455:     // 0.60.1: لوحة البحث من زرار البحث في الهيدر.
456:     var searchOpen by remember { mutableStateOf(false) }
457:     // 0.58.0: الرجوع الأول بيقفل الدرج الجانبي لو مفتوح، وبعد كده بيتعامل
458:     // معاه المسار العام في MainActivity (رسالة الخروج على الرئيسية).
459:     BackHandler(enabled = menuOpen) { menuOpen = false }
460:     BackHandler(enabled = searchOpen) { searchOpen = false }
461: 
462:     val city = SaqoulaSettings.state.city
463: 
464:     val refresh: () -> Unit = {
465:         RemoteData.forgetRecent()
466:         RefreshBus.request()
467:     }
468: 
469:     LaunchedEffect(RefreshBus.working) {
470:         if (RefreshBus.working) {
471:             delay(15_000L)
472:             RefreshBus.done()
473:         }
474:     }
475: 

## HomeScreen 960-1180
960:         0f
961:     }
962: 
963:     Box(
964:         modifier = Modifier
965:             .focusLift(focused, cornerRadius = SaqoulaRadius.S)
966:             .pressBounce()
967:             .size(36.dp)
968:             .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
969:             .border(1.dp, if (focused) Gold else Line, shape)
970:             .onFocusChanged { focused = it.isFocused }
971:             .clickable { onRefresh() },
972:         contentAlignment = Alignment.Center,
973:     ) {
974:         Text(
975:             text = "⟳",
976:             color = if (refreshing) Gold else SoftWhite,
977:             fontSize = 16.sp,
978:             fontWeight = FontWeight.Bold,
979:             modifier = Modifier.rotate(angle),
980:         )
981:     }
982: }
983: 
984: @Composable
985: private fun MenuButton(onMenu: () -> Unit) {
986:     var focused by remember { mutableStateOf(false) }
987:     val shape = RoundedCornerShape(SaqoulaRadius.S)
988:     Box(
989:         modifier = Modifier
990:             .focusLift(focused, cornerRadius = SaqoulaRadius.S)
991:             .pressBounce()
992:             .size(36.dp)
993:             .background(if (focused) Gold.copy(alpha = 0.25f) else CardNavy, shape)
994:             .border(1.dp, if (focused) Gold else Line, shape)
995:             .onFocusChanged { focused = it.isFocused }
996:             .clickable { onMenu() },
997:         contentAlignment = Alignment.Center,
998:     ) {
999:         Text(
1000:             text = "≡",
1001:             color = SoftWhite,
1002:             fontSize = 16.sp,
1003:             fontWeight = FontWeight.Bold,
1004:         )
1005:     }
1006: }
1007: 
1008: /** الدرج: عرض 240dp، صف 32dp، خط 13sp (0.38.0). */
1009: @Composable
1010: private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
1011:     val focusRequester = remember { FocusRequester() }
1012:     LaunchedEffect(Unit) { focusRequester.requestFocus() }
1013: 
1014:     Row(modifier = Modifier.fillMaxSize()) {
1015:         Box(
1016:             modifier = Modifier
1017:                 .weight(1f)
1018:                 .fillMaxHeight()
1019:                 .background(Color(0xB3000000))
1020:                 .clickable { onClose() },
1021:         )
1022: 
1023:         Column(
1024:             modifier = Modifier
1025:                 .width(HomeMetrics.MENU_WIDTH_DP.dp)
1026:                 .fillMaxHeight()
1027:                 .background(DeepNavy)
1028:                 .border(1.dp, Line)
1029:                 .padding(vertical = 10.dp),
1030:             verticalArrangement = Arrangement.spacedBy(2.dp),
1031:         ) {
1032:             Text(
1033:                 text = "الأقسام",
1034:                 color = Gold,
1035:                 fontSize = 16.sp,
1036:                 fontWeight = FontWeight.Bold,
1037:                 maxLines = 1,
1038:                 softWrap = false,
1039:                 modifier = Modifier
1040:                     .fillMaxWidth()
1041:                     .padding(horizontal = 8.dp, vertical = 3.dp),
1042:             )
1043:             LazyColumn(
1044:                 modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
1045:                 verticalArrangement = Arrangement.spacedBy(2.dp),
1046:             ) {
1047:                 items(items = menuItems) { item ->
1048:                     MenuRow(
1049:                         item = item,
1050:                         modifier = if (item === menuItems.first()) {
1051:                             Modifier.focusRequester(focusRequester)
1052:                         } else {
1053:                             Modifier
1054:                         },
1055:                         onOpen = {
1056:                             onClose()
1057:                             item.route?.let(onOpenRoute)
1058:                         },
1059:                     )
1060:                 }
1061:             }
1062:         }
1063:     }
1064: }
1065: 
1066: @Composable
1067: private fun MenuRow(item: MenuItem, modifier: Modifier = Modifier, onOpen: () -> Unit) {
1068:     var focused by remember { mutableStateOf(false) }
1069:     val shape = RoundedCornerShape(SaqoulaRadius.S)
1070:     Row(
1071:         modifier = modifier
1072:             .fillMaxWidth()
1073:             .height(HomeMetrics.MENU_ROW_DP.dp)
1074:             .background(if (focused) Gold.copy(alpha = 0.16f) else Color.Transparent, shape)
1075:             .border(1.dp, if (focused) Gold else Color.Transparent, shape)
1076:             .onFocusChanged { focused = it.isFocused }
1077:             .clickable { onOpen() }
1078:             .padding(horizontal = 8.dp),
1079:         horizontalArrangement = Arrangement.SpaceBetween,
1080:         verticalAlignment = Alignment.CenterVertically,
1081:     ) {
1082:         OneLineText(
1083:             text = item.title,
1084:             color = if (focused) Gold else SoftWhite,
1085:             fontWeight = FontWeight.SemiBold,
1086:             size = 13.sp,
1087:             modifier = Modifier.weight(1f),
1088:         )
1089:         if (!item.ready) {
1090:             OneLineText(text = "قريباً", color = Muted.copy(alpha = 0.7f), size = 11.sp)
1091:         }
1092:     }
1093: }
1094: 
1095: /** كارت تحميل بنفس مقاس كارت المباراة — بيظهر 3 مرات لو المباريات لسه مجاتش. */
1096: @Composable
1097: private fun MatchCardPlaceholder(index: Int, modifier: Modifier = Modifier) {
1098:     val shape = RoundedCornerShape(SaqoulaRadius.Card)
1099:     Column(
1100:         modifier = modifier
1101:             .entranceStagger(index)
1102:             .background(CardNavy.copy(alpha = 0.55f), shape)
1103:             .border(1.dp, Line, shape)
1104:             .padding(8.dp),
1105:         horizontalAlignment = Alignment.CenterHorizontally,
1106:         verticalArrangement = Arrangement.Center,
1107:     ) {
1108:         PulseDot(dotSize = 10.dp)
1109:         Spacer(Modifier.height(8.dp))
1110:         OneLineText(text = "بيتم التحميل…", color = Muted, size = 14.sp)
1111:     }
1112: }
1113: 
1114: /**
1115:  * كارت مواقيت الصلاة (158dp): عنوان صغير + صف الأوقات الخمسة بأسمائها وأوقاتها،
1116:  * والصلاة الجاية بلون ذهبي.
1117:  */
1118: @Composable
1119: private fun PrayerCard(prayer: PrayerTimes, verse: Verse?, modifier: Modifier = Modifier) {
1120:     val now = rememberMinuteClock()
1121:     val progress = prayerProgress(prayer.times, now.toLocalTime())
1122:     val nextName = progress?.nextName
1123:     Column(
1124:         modifier = modifier
1125:             .fillMaxHeight()
1126:             .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
1127:             .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
1128:             .padding(horizontal = 14.dp, vertical = 12.dp),
1129:         verticalArrangement = Arrangement.SpaceBetween,
1130:     ) {
1131:         Row(
1132:             modifier = Modifier.fillMaxWidth(),
1133:             verticalAlignment = Alignment.CenterVertically,
1134:             horizontalArrangement = Arrangement.SpaceBetween,
1135:         ) {
1136:             OneLineText(
1137:                 text = "مواقيت الصلاة • ${prayer.city}",
1138:                 color = Gold,
1139:                 fontWeight = FontWeight.Bold,
1140:                 size = 16.sp,
1141:                 modifier = Modifier.weight(1f),
1142:             )
1143:             if (progress != null) {
1144:                 OneLineText(
1145:                     text = "${progress.nextName} بعد ${ltrNumbersIn(minutesLeftText(progress.minutesLeft))}",
1146:                     color = Muted,
1147:                     size = 15.sp,
1148:                 )
1149:             }
1150:         }
1151:         Row(
1152:             modifier = Modifier
1153:                 .fillMaxWidth()
1154:                 .height(HomeMetrics.PRAYER_TIMES_DP.dp),
1155:             horizontalArrangement = Arrangement.SpaceBetween,
1156:             verticalAlignment = Alignment.CenterVertically,
1157:         ) {
1158:             prayer.times.forEach { (name, time) ->
1159:                 Column(
1160:                     horizontalAlignment = Alignment.CenterHorizontally,
1161:                     verticalArrangement = Arrangement.Center,
1162:                 ) {
1163:                     OneLineText(
1164:                         text = name,
1165:                         color = if (name == nextName) Gold else Muted,
1166:                         fontWeight = if (name == nextName) FontWeight.Bold else FontWeight.Normal,
1167:                         size = 16.sp,
1168:                     )
1169:                     OneLineText(
1170:                         text = ltr(prayerTimeFormat.format(time)),
1171:                         color = if (name == nextName) Gold else SoftWhite,
1172:                         fontWeight = FontWeight.SemiBold,
1173:                         size = 26.sp,
1174:                     )
1175:                 }
1176:             }
1177:         }
1178: 
1179:         // 0.62.0: الآية بقت سطر صغير جوه كارت الصلاة (كانت باند 5% لوحده)، وبتتغير كل ساعة.
1180:         if (verse != null) {

## MainActivity 560-665
560:             screen = Screen.MatchDetails(pendingMatch)
561:             PendingNavigation.matchKey = null
562:         } else if (MatchAlerts.isFixtureKey(pendingMatch)) {
563:             // 0.29.0: ضغطة على إشعار مباراة من «كل المباريات» بتفتح صفحتها هي.
564:             fixtureReturn = Screen.Home
565:             screen = Screen.FixtureDetails(pendingMatch)
566:             PendingNavigation.matchKey = null
567:         }
568:     }
569: 
570:     // 0.55.0: كارت المباراة من الرئيسية بيفتح الصفحة الغنية لو فيه مباراة مطابقة في «كل المباريات».
571:     val openMatch: (ClubMatch) -> Unit = { match ->
572:         val twin = matchingFixture(fixtures, match)
573:         screen = if (twin != null) {
574:             fixtureReturn = screen
575:             Screen.FixtureDetails(MatchAlerts.fixtureKey(twin))
576:         } else {
577:             matchReturn = screen
578:             Screen.MatchDetails(matchKeyOf(match))
579:         }
580:     }
581: 
582:     // مسارات القائمة الجانبية: مفتاح واحد لكل شاشة.
583:     // 0.81.0: المشغل شاشة route مستقلة. زر «شاهد» بيسيب طلب في PlayerLaunch،
584:     // وهنا بنفتح Screen.Player ونحفظ الشاشة اللي هنرجع لها لما نقفل.
585:     var playerReturn by remember { mutableStateOf<Screen>(Screen.Home) }
586:     // 0.88.0: المشغل الصوتي الموحّد — أي شاشة تطلب فتحه من AudioPlayback.requestOpenPlayer.
587:     var audioReturn by remember { mutableStateOf<Screen>(Screen.Home) }
588:     val audioOpenRequest = AudioPlayback.openRequest
589:     LaunchedEffect(audioOpenRequest) {
590:         if (audioOpenRequest > 0 && screen != Screen.AudioPlayer) {
591:             audioReturn = screen
592:             screen = Screen.AudioPlayer
593:         }
594:     }
595:     val playerRequest = PlayerLaunch.request
596:     LaunchedEffect(playerRequest) {
597:         if (playerRequest != null) {
598:             playerReturn = screen
599:             PlayerLaunch.active = playerRequest
600:             PlayerLaunch.request = null
601:             screen = Screen.Player
602:         }
603:     }
604: 
605:     val openRoute: (String) -> Unit = { route ->
606:         val target = when (route) {
607:             "apps" -> Screen.AllApps
608:             "favorites" -> Screen.Favorites
609:             "matches" -> Screen.Matches
610:             "standings" -> Screen.Standings
611:             "scorers" -> Screen.TopScorers
612:             "goals" -> Screen.GoalsAssists
613:             "news" -> Screen.News
614:             "media" -> Screen.Media
615:             "iptv" -> Screen.Iptv
616:             "platforms" -> Screen.Platforms
617:             "channels" -> Screen.Channels("")
618:             "quran" -> Screen.Quran
619:             "radio" -> Screen.Radio
620:             "athkar" -> Screen.Athkar
621:             "ibtihalat" -> Screen.Ibtihalat
622:             // 0.64.0: مسارات شاشات الصوت التانية — كانت بترجع null فالضغطة مالهاش أثر.
623:             "reciters" -> Screen.Reciters
624:             "waaz" -> Screen.Waaz
625:             // 0.88.7: مدخل «المشغل الصوتي» من الدرج — شاشة المشغل الموحّد مباشرة.
626:             "audioplayer" -> {
627:                 if (screen != Screen.AudioPlayer) audioReturn = screen
628:                 Screen.AudioPlayer
629:             }
630:             "settings" -> Screen.Settings
631:             "diagnostics" -> Screen.Diagnostics
632:             "about" -> Screen.About
633:             else -> null
634:         }
635:         if (target != null) {
636:             // 0.89.1: الترتيب/الهدافين/الأهداف بترجع للشاشة اللي فتحتهم (كل المباريات أو الرئيسية).
637:             if (target is Screen.Standings || target is Screen.TopScorers || target is Screen.GoalsAssists) {
638:                 subReturn = screen
639:             }
640:             screen = target
641:         }
642:     }
643: 
644:     // انتقال ناعم بين الشاشات: fade + slide 220ms (صفر لما الحركة متقفلة من الإعدادات أو النظام).
645:     // 0.58.0: زرار الرجوع — مسار واحد بيغطي كل الشاشات بنفس هدف onBack بتاع كل
646:     // واحدة منها (والشاشات اللي عندها BackHandler خاص بيها بتاخد الأولوية وبتشتغل
647:     // زي ما هي). على الرئيسية مفيش خروج فجائي: رسالة «اضغط رجوع تاني للخروج»،
648:     // والخروج بضغطة تانية خلال ثانيتين.
649:     val backStamp = remember { longArrayOf(0L) }
650:     BackHandler {
651:         val target: Screen? = when (screen) {
652:             is Screen.Home -> null
653:             is Screen.Matches -> Screen.Home
654:             is Screen.MatchDetails -> matchReturn
655:             is Screen.FixtureDetails -> fixtureReturn
656:             is Screen.Standings -> subReturn
657:             is Screen.TopScorers -> subReturn
658:             is Screen.GoalsAssists -> subReturn
659:             is Screen.Weather -> Screen.Home
660:             is Screen.TeamDetails -> teamReturn
661:             is Screen.Favorites -> Screen.Home
662:             is Screen.News -> Screen.Home
663:             is Screen.Article -> Screen.News
664:             is Screen.Media -> Screen.Home
665:             is Screen.Quran -> Screen.Home

## MainActivity 118-180
118:  * و0.22.0 زوّدت شاشة «عن التطبيق»،
119:  * و0.26.0 زوّدت شاشتي «الهدافين» و«الطقس»،
120:  * و0.27.0 شالت شاشة الترحيب خالص — التطبيق بيفتح على الرئيسية على طول،
121:  * و0.29.0 زوّدت صفحة تفاصيل لمباريات «كل المباريات» (FixtureDetails)،
122:  * و0.33.0 زوّدت شاشة «المنصات»،
123:  * و0.60.0 زوّدت شاشة «فحص النظام»،
124:  * و0.64.0 زوّدت «القرّاء» و«الإنشاء والابتهالات» كشاشتين مستقلتين من الدرج.
125:  * 0.65.0: الإعدادات بقت تسعة أقسام + جدولة الأذان (PrayerAdhan) + حجم خط بثلاث درجات.
126:  */
127: sealed class Screen {
128:     data object Home : Screen()
129:     data object Matches : Screen()
130:     data class MatchDetails(val matchKey: String) : Screen()
131:     /** مباراة من «كل المباريات» (fixtures.json) — مالهاش ملف team_*.json. */
132:     data class FixtureDetails(val fixtureKey: String) : Screen()
133:     data object Standings : Screen()
134:     data object TopScorers : Screen()
135:     /** 0.32.0: الأهداف والاسيست وضربات الجزاء والتقييم والكروت لكل بطولة. */
136:     data object GoalsAssists : Screen()
137:     data object Weather : Screen()
138:     data class TeamDetails(val name: String, val nameAr: String) : Screen()
139:     data object Favorites : Screen()
140:     data object News : Screen()
141:     data class Article(val title: String, val link: String) : Screen()
142:     data object Media : Screen()
143:     data object Quran : Screen()
144:     data object Radio : Screen()
145:     data object Athkar : Screen()
146:     /** 0.60.0: شاشة «الابتهالات» المستقلة (assets/ibtihalat.json). */
147:     data object Ibtihalat : Screen()
148:     /** 0.64.0: «القرّاء» — قايمة القرّاء والسورة، على نفس مشغّل الصوت المشترك. */
149:     data object Reciters : Screen()
150:     /** 0.64.0: «الإنشاء والابتهالات» — مدخل الدرج «الإنشاء والابتهالات» بقى بيفتح شاشة (كان بيرجع على الرئيسية). */
151:     data object Waaz : Screen()
152:     data object AllApps : Screen()
153:     data object Iptv : Screen()
154:     data object Settings : Screen()
155: 
156:     /** 0.84.0: «Espi TV شاشتك الرئيسية» — اللانشر وفوق التطبيقات وخدمة الدخول. */
157:     data object HomeSetup : Screen()
158: 
159:     /** 0.84.0: «قنوات المباراة» — قنوات الماتش ده بس بالقمر والتردد. */
160:     data class MatchChannels(val fixtureKey: String) : Screen()
161: 
162:     /** 0.60.0: شاشة «فحص النظام» — كل تشييكات التطبيق وسجل الأخطاء. */
163:     data object Diagnostics : Screen()
164:     data object About : Screen()
165:     /** 0.33.0: منصات البث الرياضي وروابطها الرسمية (assets/platforms.json). */
166:     data object Platforms : Screen()
167: 
168:     /** 0.73.0: «القنوات» — كل قنوات الأقمار بتردداتها + «شاهد الآن». */
169:     data class Channels(val matchChannel: String) : Screen()
170: 
171:     /** 0.81.0: المشغل — شاشة كاملة مستقلة (route) بدل Dialog، والطلب في PlayerLaunch. */
172:     data object Player : Screen()
173: 
174:     /** 0.88.0: المشغل الصوتي الموحّد (قرآن / ابتهالات / إذاعات). */
175:     data object AudioPlayer : Screen()
176: }
177: 
178: /** مفتاح مباراة جاي من ضغطة على إشعار — بيتفتح عليه أول ما المباراة تبقى معانا. */
179: object PendingNavigation {
180:     var matchKey by mutableStateOf<String?>(null)