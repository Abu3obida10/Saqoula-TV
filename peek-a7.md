# Peek A7
## HomeScreen refs
  376: private val menuItems = listOf(
  386: MenuItem("الإنشاء والابتهالات", ready = true, route = "waaz"),
  387: MenuItem("المشغل الصوتي", ready = true, route = "audioplayer"),
  454: var menuOpen by remember { mutableStateOf(false) }
  459: BackHandler(enabled = menuOpen) { menuOpen = false }
  560: onMenu = { menuOpen = true },
  655: if (menuOpen) {
  656: SideMenu(
  657: onClose = { menuOpen = false },
  887: if (words.isBlank()) menuItems else menuItems.filter { it.title.contains(words) }
  1010: private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
  1047: items(items = menuItems) { item ->
  1050: modifier = if (item === menuItems.first()) {

## other files refs
  MainActivity.kt:247: is Screen.Radio -> listOf("radio")
  MainActivity.kt:249: is Screen.Ibtihalat -> listOf("ibtihalat")
  MainActivity.kt:250: is Screen.Reciters -> listOf("reciters")
  MainActivity.kt:251: is Screen.Waaz -> listOf("waaz")
  MainActivity.kt:262: is Screen.AudioPlayer -> listOf("audioplayer")
  MainActivity.kt:286: "radio" -> Screen.Radio
  MainActivity.kt:288: "ibtihalat" -> Screen.Ibtihalat
  MainActivity.kt:289: "reciters" -> Screen.Reciters
  MainActivity.kt:290: "waaz" -> Screen.Waaz
  MainActivity.kt:301: "audioplayer" -> Screen.AudioPlayer
  MainActivity.kt:323: is Screen.Radio -> "radio"
  MainActivity.kt:325: is Screen.Ibtihalat -> "ibtihalat"
  MainActivity.kt:326: is Screen.Reciters -> "reciters"
  MainActivity.kt:327: is Screen.Waaz -> "waaz"
  MainActivity.kt:338: is Screen.AudioPlayer -> "audioplayer"
  MainActivity.kt:590: if (audioOpenRequest > 0 && screen != Screen.AudioPlayer) {
  MainActivity.kt:592: screen = Screen.AudioPlayer
  MainActivity.kt:619: "radio" -> Screen.Radio
  MainActivity.kt:621: "ibtihalat" -> Screen.Ibtihalat
  MainActivity.kt:623: "reciters" -> Screen.Reciters
  MainActivity.kt:624: "waaz" -> Screen.Waaz
  MainActivity.kt:626: "audioplayer" -> {
  MainActivity.kt:627: if (screen != Screen.AudioPlayer) audioReturn = screen
  MainActivity.kt:628: Screen.AudioPlayer
  MainActivity.kt:670: is Screen.Waaz -> Screen.Home
  MainActivity.kt:681: is Screen.AudioPlayer -> audioReturn
  MainActivity.kt:854: is Screen.Waaz -> WaazScreen(
  MainActivity.kt:880: is Screen.AudioPlayer -> AudioPlayerScreen(
  MainActivity.kt:932: screen is Screen.Radio || screen is Screen.Ibtihalat || screen is Screen.Waaz ||
  MainActivity.kt:934: if (screen !is Screen.Player && screen !is Screen.AudioPlayer && !readingScreen) {
  FaithShell.kt:514: "radio" to "الإذاعات",
  FaithShell.kt:516: "reciters" to "القرّاء",
  FaithShell.kt:517: "waaz" to "الإنشاء والابتهالات",
  RadioScreen.kt:54: "radio" -> section = null
  RadioScreen.kt:55: "ebtihalat", "reciters", "waaz" -> section = route
  RadioScreen.kt:64: "reciters" -> RecitersScreen(onBack = { section = null }, onOpenRoute = navigate)
  RadioScreen.kt:123: current = "radio",
  WaazScreen.kt:105: current = "waaz",
  RecitersScreen.kt:173: current = "reciters",
  AudioPlayerScreen.kt:175: FaithChip(label = "القرّاء", selected = false, onAction = { onOpenRoute("reciters") })
  AudioPlayerScreen.kt:176: FaithChip(label = "الابتهالات", selected = false, onAction = { onOpenRoute("ibtihalat") })
  AudioPlayerScreen.kt:177: FaithChip(label = "الإذاعات", selected = false, onAction = { onOpenRoute("radio") })
  QuranRepository.kt:86: val array = root.optJSONArray("reciters") ?: return emptyList()

## HomeScreen 476-560
476:     LaunchedEffect(city.name, RefreshBus.tick) {
477:         while (true) {
478:             val fresh = RemoteData.prayerAt(city)
479:             if (fresh != null) prayer = fresh
480:             delay(REFRESH_INTERVAL_MS)
481:         }
482:     }
483: 
484:     LaunchedEffect(RefreshBus.tick) {
485:         var firstPass = true
486:         while (true) {
487:             val freshWeather = RemoteData.weather(city)
488:             val freshNews = RemoteData.tickerNews()
489: 
490:             if (freshWeather != null) weather = freshWeather
491:             if (freshNews != null && freshNews.isNotEmpty()) news = freshNews
492: 
493:             val networkUp = isOnline(context)
494:             val anyFresh = freshWeather != null || freshNews != null
495:             cacheAge = when {
496:                 !networkUp -> "مفيش نت — بيعرض آخر بيانات محفوظة"
497:                 !anyFresh -> cacheAgeText()
498:                 else -> null
499:             }
500:             if (firstPass) {
501:                 firstPass = false
502:                 RefreshBus.done()
503:             }
504:             delay(REFRESH_INTERVAL_MS)
505:         }
506:     }
507: 
508:     // صور الهدافين: بتتجاب مرة واحدة من جدول هدافي كل نادي، والربط بالاسم.
509:     LaunchedEffect(latestMatches) {
510:         if (scorerPhotos.isNotEmpty()) return@LaunchedEffect
511:         val photos = mutableMapOf<String, String>()
512:         val clubIds = latestMatches.map { it.clubId }.filter { it.isNotBlank() }.distinct()
513:         for (clubId in clubIds) {
514:             val table = RemoteData.scorers(clubId) ?: continue
515:             table.rows.forEach { row ->
516:                 val url = row.image
517:                 if (url != null) photos[scorerKey(row.name)] = url
518:             }
519:         }
520:         if (photos.isNotEmpty()) scorerPhotos = photos
521:     }
522: 
523:     // 0.59.0: ساعة اليوم — الآية بتتغيّر كل ساعة بالظبط.
524:     val now = rememberMinuteClock()
525:     val hourStamp = now.toLocalDate().toEpochDay() * 24L + now.hour.toLong()
526:     val verse = remember(hourStamp) { Verses.forHour(context, hourStamp) }
527: 
528:     GradientBackdrop {
529:         Box(modifier = Modifier.fillMaxSize()) {
530:             BackdropWatermark()
531: 
532:             BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
533:                 // 0.60.1: كل حاجة بتتحسب من مقاس الشاشة — مفيش رقم ثابت على العمود.
534:                 val screenHeightDp = maxHeight.value
535:                 val screenWidthDp = maxWidth.value
536:                 // الهامش الأفقي: 8dp أو 0.5% من العرض، الأصغر (كان 46dp).
537:                 val sidePadDp = minOf(8f, screenWidthDp * 0.005f)
538: 
539:                 Column(modifier = Modifier.fillMaxSize()) {
540:                     // 0.62.0: الباندات جوه عمود داخلي (0.96 من الارتفاع)، وشريط الأخبار
541:                     // برّه الهامش عشان ياخد العرض الكامل من حافة لحافة.
542:                     Column(
543:                         modifier = Modifier
544:                             .fillMaxWidth()
545:                             .weight(0.96f)
546:                             .padding(horizontal = sidePadDp.dp),
547:                     ) {
548:                     // 1) الهيدر — 10% من الشاشة، من أول بكسل فوق.
549:                     HomeBand(
550:                         weight = HomeBands.HEADER,
551:                         refDp = HomeBands.HEADER_REF_DP,
552:                         screenHeightDp = screenHeightDp,
553:                     ) {
554:                         HeaderBar(
555:                             name = SaqoulaSettings.state.userName,
556:                             prayer = prayer,
557:                             notice = cacheAge,
558:                             refreshing = RefreshBus.working,
559:                             onRefresh = refresh,
560:                             onMenu = { menuOpen = true },