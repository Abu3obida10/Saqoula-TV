# review scan

- versionName: 0.90.50
- versionCode: 174
- kotlin files: 142
- total lines: 54446

## A. non-null assert !!  (1)
- island/IslandOverlay.kt:111  if (ownerTag != null) shutdown(ownerTag!!)

## B. first()/single()/last()  (24)
- MainActivity.kt:400  .let { if (it.first() is Screen.Home) it else listOf(Screen.Home) + it }
- data/ChannelIptvBridge.kt:169  val best = ordered.first()
- data/GoalClips.kt:369  if (exactMinute.size == 1) return exactMinute.first()
- data/GoalClips.kt:370  if (pool.size == 1) return pool.first()
- data/IptvXtream.kt:582  values.isNotEmpty() -> values.first()
- data/IslandCore.kt:204  return (favoriteLive ?: live.first()).gameId.toString()
- data/IslandCore.kt:585  val next = sorted.firstOrNull { it.value.isAfter(nowTime) } ?: sorted.first()
- diagnostics/Diagnostics.kt:231  val top = slowScreens.first()
- ui/ChannelWatchRow.kt:190  WatchState.Playing(found.hits.first(), found.hits)
- ui/ChannelsScreen.kt:174  1 -> WatchPanel.Playing(result.hits.first(), result.hits)
- ui/HdmiSettings.kt:344  modifier = if (app.packageName == filtered.first().packageName) {
- ui/HomeAppsRow.kt:512  modifier = if (app.packageName == filtered.first().packageName) {
- ui/HomeScreen.kt:1226  modifier = if (item === menuItems.first()) {
- ui/IptvPlaylistsScreen.kt:296  items(items = chunks, key = { chunk -> "m3u:" + chunk.first().id }) { chunk ->
- ui/MatchDetailsScreen.kt:106  matches.groupBy { it.clubId }.mapValues { entry -> entry.value.first().clubName }
- ui/PitchLineup.kt:412  val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
- ui/PitchLineup.kt:446  val defNeed = counts.first()
- ui/PitchLineup.kt:451  val fwdNeed = counts.last()
- ui/PitchLineup.kt:577  val last = parts.last()
- ui/PitchLineup.kt:594  parts.size >= 2 -> parts.first().take(1) + parts.last().take(1)
- ui/PitchLineup.kt:595  else -> parts.first().take(2)
- ui/QuranScreen.kt:105  if (reciters.isNotEmpty() && reciters.first().name.isNotEmpty()) {
- ui/TvPlayerScreen.kt:351  var seekStepSeconds by remember { mutableStateOf(PLAYER_SEEK_STEPS.first()) }
- ui/theme/Theme.kt:193  options.firstOrNull { it.id == id } ?: options.first()

## C. unsafe cast "as X"  (26)
- data/ChannelsCatalog.kt:255  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/GameDetails.kt:455  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/GoalClips.kt:253  connection = (URL(BASE_URL + FILE).openConnection() as HttpURLConnection).apply {
- data/HomeFixtureDetails.kt:134  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/IptvProbe.kt:145  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvRepository.kt:174  val opened = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvXtream.kt:480  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvXtream.kt:526  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IslandEngine.kt:126  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/LiveTicks.kt:371  connection = (URL(URL_FEED).openConnection() as HttpURLConnection).apply {
- data/MatchExtras.kt:466  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/ResultsDetails.kt:243  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/ScorerStats.kt:202  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/SelfCheck.kt:854  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/TeamProfiles.kt:137  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- diagnostics/Diagnostics.kt:654  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- image/RemoteImage.kt:300  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- island/IslandPillView.kt:225  val conn = URL(url).openConnection() as HttpURLConnection
- net/PrayerScheduleApi.kt:42  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- net/RemoteData.kt:366  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/ArticleScreen.kt:433  connection = (URL(clean).openConnection() as HttpURLConnection).apply {
- ui/ArticleScreen.kt:464  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/HomeScreen.kt:2105  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/PlayerSubtitles.kt:132  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- update/Updater.kt:219  val connection = URL(info.downloadUrl).openConnection() as HttpURLConnection
- update/Updater.kt:255  val connection = URL(url).openConnection() as HttpURLConnection

## D. AutoSizeText(  (245)
- ui/AboutScreen.kt:106  AutoSizeText(
- ui/AboutScreen.kt:138  AutoSizeText(
- ui/AboutScreen.kt:156  AutoSizeText(
- ui/AboutScreen.kt:175  AutoSizeText(
- ui/AllAppsScreen.kt:170  AutoSizeText(
- ui/ArticleScreen.kt:180  AutoSizeText(
- ui/ArticleScreen.kt:186  AutoSizeText(
- ui/ArticleScreen.kt:272  AutoSizeText(
- ui/AthkarScreen.kt:110  AutoSizeText(
- ui/AthkarScreen.kt:288  AutoSizeText(
- ui/AudioBar.kt:88  AutoSizeText(
- ui/AudioBar.kt:94  AutoSizeText(
- ui/AudioPlayerScreen.kt:241  AutoSizeText(
- ui/AudioPlayerScreen.kt:545  AutoSizeText(
- ui/AudioPlayerScreen.kt:553  AutoSizeText(
- ui/AudioPlayerScreen.kt:568  AutoSizeText(
- ui/AudioPlayerScreen.kt:575  AutoSizeText(
- ui/AudioPlayerScreen.kt:629  AutoSizeText(
- ui/AudioPlayerScreen.kt:637  AutoSizeText(
- ui/AudioPlayerScreen.kt:646  AutoSizeText(
- ui/AudioPlayerScreen.kt:884  AutoSizeText(
- ui/AudioPlayerScreen.kt:1040  AutoSizeText(
- ui/AudioPlayerScreen.kt:1047  AutoSizeText(
- ui/AutoSizeText.kt:35  fun AutoSizeText(
- ui/ChannelWatchRow.kt:110  AutoSizeText(
- ui/ChannelWatchRow.kt:144  AutoSizeText(
- ui/ChannelWatchRow.kt:304  AutoSizeText(
- ui/ChannelWatchRow.kt:416  AutoSizeText(
- ui/ChannelWatchRow.kt:459  AutoSizeText(
- ui/ChannelWatchRow.kt:467  AutoSizeText(
- ui/ChannelsScreen.kt:274  AutoSizeText(
- ui/ChannelsScreen.kt:381  AutoSizeText(
- ui/ChannelsScreen.kt:654  AutoSizeText(
- ui/ChannelsScreen.kt:734  AutoSizeText(
- ui/ChannelsScreen.kt:742  AutoSizeText(
- ui/Controls.kt:71  AutoSizeText(
- ui/DiagnosticsScreen.kt:201  AutoSizeText(
- ui/DiagnosticsScreen.kt:222  AutoSizeText(
- ui/DiagnosticsScreen.kt:379  AutoSizeText(
- ui/DiagnosticsScreen.kt:408  AutoSizeText(
- ui/DiagnosticsScreen.kt:415  AutoSizeText(
- ui/DiagnosticsScreen.kt:429  AutoSizeText(
- ui/FaithShell.kt:122  AutoSizeText(
- ui/FaithShell.kt:129  AutoSizeText(
- ui/FaithShell.kt:284  AutoSizeText(
- ui/FaithShell.kt:332  AutoSizeText(
- ui/FaithShell.kt:344  AutoSizeText(
- ui/FaithShell.kt:393  AutoSizeText(
- ui/FaithShell.kt:423  AutoSizeText(
- ui/FavoritesScreen.kt:125  AutoSizeText(
- ui/FavoritesScreen.kt:236  AutoSizeText(
- ui/FavoritesScreen.kt:244  AutoSizeText(
- ui/FavoritesScreen.kt:296  AutoSizeText(
- ui/FavoritesScreen.kt:306  AutoSizeText(
- ui/FavoritesScreen.kt:364  AutoSizeText(
- ui/FavoritesScreen.kt:398  AutoSizeText(
- ui/FavoritesScreen.kt:412  AutoSizeText(
- ui/FavoritesScreen.kt:442  AutoSizeText(
- ui/FavoritesScreen.kt:448  AutoSizeText(
- ui/FavoritesScreen.kt:461  AutoSizeText(
- ui/FavoritesScreen.kt:490  AutoSizeText(
- ui/FavoritesScreen.kt:519  AutoSizeText(
- ui/FavoritesScreen.kt:547  AutoSizeText(
- ui/FavoritesScreen.kt:554  AutoSizeText(
- ui/FixtureDetailsScreen.kt:354  AutoSizeText(
- ui/FixtureDetailsScreen.kt:713  AutoSizeText(
- ui/FixtureDetailsScreen.kt:736  AutoSizeText(
- ui/FixtureDetailsScreen.kt:849  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1135  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1145  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1199  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1206  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1252  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1315  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1322  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1520  AutoSizeText(
- ui/FixtureDetailsScreen.kt:1629  AutoSizeText(
- ui/FixtureDetailsScreen.kt:2046  AutoSizeText(
- ui/FixtureDetailsScreen.kt:2053  AutoSizeText(
- ui/FixtureDetailsScreen.kt:2063  AutoSizeText(
- ui/FixtureDetailsScreen.kt:2331  AutoSizeText(
- ui/FixtureDetailsScreen.kt:2348  AutoSizeText(
- ui/GoalClipPlayer.kt:520  AutoSizeText(
- ui/GoalsAssistsScreen.kt:268  AutoSizeText(
- ui/GoalsAssistsScreen.kt:354  AutoSizeText(
- ui/GoalsAssistsScreen.kt:460  AutoSizeText(
- ui/GoalsAssistsScreen.kt:466  AutoSizeText(
- ui/HdmiSettings.kt:78  AutoSizeText(
- ui/HdmiSettings.kt:100  AutoSizeText(
- ui/HdmiSettings.kt:147  AutoSizeText(
- ui/HdmiSettings.kt:192  AutoSizeText(
- ui/HdmiSettings.kt:262  AutoSizeText(
- ui/HdmiSettings.kt:312  AutoSizeText(
- ui/HdmiSettings.kt:402  AutoSizeText(
- ui/HomeAliasPanel.kt:61  AutoSizeText(
- ui/HomeAliasPanel.kt:67  AutoSizeText(
- ui/HomeAliasPanel.kt:72  AutoSizeText(
- ui/HomeAliasPanel.kt:84  AutoSizeText(
- ui/HomeAppsRow.kt:327  AutoSizeText(
- ui/HomeAppsRow.kt:379  AutoSizeText(
- ui/HomeAppsRow.kt:445  AutoSizeText(
- ui/HomeAppsRow.kt:481  AutoSizeText(
- ui/HomeAppsRow.kt:573  AutoSizeText(
- ui/HomeScreen.kt:194  AutoSizeText(
- ui/HomeScreen.kt:244  AutoSizeText(
- ui/HomeScreen.kt:916  AutoSizeText(
- ui/HomeSetupScreen.kt:239  AutoSizeText(
- ui/HomeSetupScreen.kt:245  AutoSizeText(
- ui/HomeSetupScreen.kt:354  AutoSizeText(
- ui/HomeSetupScreen.kt:370  AutoSizeText(
- ui/IbtihalatScreen.kt:231  AutoSizeText(
- ui/IbtihalatScreen.kt:241  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:169  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:204  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:226  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:247  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:317  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:347  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:383  AutoSizeText(
- ui/IptvPlaylistsScreen.kt:389  AutoSizeText(
- ... 125 more

## E. IntrinsicSize  (2)
- ui/FixtureDetailsScreen.kt:924  // 0.90.37: ممنوع IntrinsicSize هنا — جواه AutoSizeText/BoxWithConstraints (SubcomposeLayout)
- ui/FixtureDetailsScreen.kt:1055  // 0.90.37: Text عادي بدل AutoSizeText — الـSubcomposeLayout مش متوافق مع IntrinsicSize

## F. runBlocking  (4)
- ui/IptvQrImportScreen.kt:63  import kotlinx.coroutines.runBlocking
- ui/IptvQrImportScreen.kt:389  private fun savePlaylistUrl(url: String, label: String): String = runBlocking {
- ui/IptvQrImportScreen.kt:404  private fun savePlaylist(bytes: ByteArray, label: String): String = runBlocking {
- ui/IptvQrImportScreen.kt:412  private fun saveXtream(candidate: XtreamCandidate): String = runBlocking {

## G. Thread.sleep / SystemClock.sleep  (0)

## H. while(true)  (36)
- MainActivity.kt:658  while (true) {
- MainActivity.kt:760  while (true) {
- data/IptvAccounts.kt:438  while (true) {
- data/IptvImport.kt:60  while (true) {
- data/IptvProbe.kt:172  while (true) {
- data/IptvRepository.kt:219  while (true) {
- data/IptvRepository.kt:420  while (true) {
- data/IptvRepository.kt:462  while (true) {
- data/IptvRepository.kt:740  while (true) {
- data/IptvXtream.kt:390  while (true) {
- data/IptvXtream.kt:412  while (true) {
- data/IptvXtream.kt:553  while (true) {
- data/LiveTicks.kt:226  while (true) {
- data/LiveTicks.kt:409  while (true) {
- ui/AudioPlayerScreen.kt:158  while (true) {
- ui/DynamicIsland.kt:140  while (true) {
- ui/DynamicIsland.kt:231  while (true) {
- ui/DynamicIsland.kt:240  while (true) {
- ui/DynamicIsland.kt:248  while (true) {
- ui/DynamicIsland.kt:264  while (true) {
- ui/FixtureDetailsScreen.kt:487  while (true) {
- ui/FixtureDetailsScreen.kt:778  while (true) {
- ui/GoalClipPlayer.kt:262  while (true) {
- ui/HomeScreen.kt:460  while (true) {
- ui/HomeScreen.kt:474  while (true) {
- ui/HomeScreen.kt:547  while (true) {
- ui/HomeScreen.kt:556  while (true) {
- ui/HomeScreen.kt:1512  while (true) {
- ui/IslandTestScreen.kt:75  while (true) {
- ui/LiveTickState.kt:44  while (true) {
- ui/MatchRefCard.kt:471  while (true) {
- ui/MatchesScreen.kt:283  while (true) {
- ui/MatchesScreen.kt:317  while (true) {
- ui/TvPlayerScreen.kt:813  while (true) {
- ui/TvPlayerScreen.kt:929  while (true) {
- update/Updater.kt:232  while (true) {

## I. requestFocus()  (31)
- MainActivity.kt:554  compose.requestFocus()
- MainActivity.kt:593  if (!compose.isFocused) runCatching { compose.requestFocus() }
- MainActivity.kt:903  runCatching { rootFocus.requestFocus() }
- ui/AudioPlayerScreen.kt:164  LaunchedEffect(Unit) { runCatching { seekFocus.requestFocus() } }
- ui/FaithSearch.kt:117  .clickable { runCatching { focusRequester.requestFocus() } }
- ui/FixtureDetailsScreen.kt:320  runCatching { firstFocus.requestFocus() }
- ui/GoalClipPlayer.kt:294  runCatching { rootFocus.requestFocus() }
- ui/GoalClipPlayer.kt:410  runCatching { padFocus.requestFocus() }
- ui/GoalClipPlayer.kt:419  runCatching { seekFocus.requestFocus() }
- ui/GoalClipPlayer.kt:558  runCatching { rootFocus.requestFocus() }
- ui/GoalClipPlayer.kt:671  runCatching { rootFocus.requestFocus() }
- ui/HdmiSettings.kt:233  runCatching { firstFocus.requestFocus() }
- ui/HdmiSettings.kt:238  if (installed.isEmpty()) runCatching { defaultFocus.requestFocus() }
- ui/HomeAppsRow.kt:101  runCatching { addFocus.requestFocus() }
- ui/HomeAppsRow.kt:420  runCatching { firstFocus.requestFocus() }
- ui/HomeScreen.kt:1042  LaunchedEffect(Unit) { focusRequester.requestFocus() }
- ui/HomeScreen.kt:1179  runCatching { focusRequester.requestFocus() }
- ui/IptvPlaylistsScreen.kt:675  LaunchedEffect(Unit) { runCatching { submitFocus.requestFocus() } }
- ui/IptvPlaylistsScreen.kt:755  LaunchedEffect(Unit) { runCatching { submitFocus.requestFocus() } }
- ui/IptvScreen.kt:640  runCatching { firstChannelFocus.requestFocus() }
- ui/IptvScreen.kt:1154  LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
- ui/MatchesScreen.kt:228  runCatching { initialFocus.requestFocus() }
- ui/MushafScreen.kt:718  runCatching { focusRequester.requestFocus() }
- ui/NotificationPermissionGate.kt:75  if (visible) runCatching { focusRequester.requestFocus() }
- ui/QuranRadioBar.kt:338  runCatching { firstFocus.requestFocus() }
- ui/SettingsScreen.kt:267  runCatching { requester.requestFocus() }
- ui/SettingsScreen.kt:269  runCatching { requester.requestFocus() }
- ui/TvNavigation.kt:85  runCatching { requester.requestFocus() }
- ui/TvPlayerScreen.kt:968  runCatching { menuFocus.requestFocus() }
- ui/TvPlayerScreen.kt:995  runCatching { rootFocus.requestFocus() }
- ui/TvPlayerScreen.kt:1001  runCatching { listFocus.requestFocus() }

## J. FocusRequester  (55)
- MainActivity.kt:50  import androidx.compose.ui.focus.FocusRequester
- MainActivity.kt:900  val rootFocus = remember { FocusRequester() }
- ui/AudioPlayerScreen.kt:43  import androidx.compose.ui.focus.FocusRequester
- ui/AudioPlayerScreen.kt:146  val seekFocus = remember { FocusRequester() }
- ui/AudioPlayerScreen.kt:663  focusRequester: FocusRequester,
- ui/AudioPlayerScreen.kt:780  focusRequester: FocusRequester,
- ui/ChannelsScreen.kt:45  import androidx.compose.ui.focus.FocusRequester
- ui/ChannelsScreen.kt:564  val requester = remember { FocusRequester() }
- ui/FaithSearch.kt:19  import androidx.compose.ui.focus.FocusRequester
- ui/FaithSearch.kt:109  val focusRequester = remember { FocusRequester() }
- ui/FixtureDetailsScreen.kt:43  import androidx.compose.ui.focus.FocusRequester
- ui/FixtureDetailsScreen.kt:316  val firstFocus = remember { FocusRequester() }
- ui/FixtureDetailsScreen.kt:439  firstFocus: FocusRequester? = null,
- ui/FixtureDetailsScreen.kt:884  firstFocus: FocusRequester? = null,
- ui/GoalClipPlayer.kt:37  import androidx.compose.ui.focus.FocusRequester
- ui/GoalClipPlayer.kt:188  val rootFocus = remember { FocusRequester() }
- ui/GoalClipPlayer.kt:189  val padFocus = remember { FocusRequester() }
- ui/GoalClipPlayer.kt:190  val seekFocus = remember { FocusRequester() }
- ui/HdmiSettings.kt:38  import androidx.compose.ui.focus.FocusRequester
- ui/HdmiSettings.kt:228  val firstFocus = remember { FocusRequester() }
- ui/HdmiSettings.kt:229  val defaultFocus = remember { FocusRequester() }
- ui/HomeAppsRow.kt:43  import androidx.compose.ui.focus.FocusRequester
- ui/HomeAppsRow.kt:92  val addFocus = remember { FocusRequester() }
- ui/HomeAppsRow.kt:416  val firstFocus = remember { FocusRequester() }
- ui/HomeScreen.kt:63  import androidx.compose.ui.focus.FocusRequester
- ui/HomeScreen.kt:1041  val focusRequester = remember { FocusRequester() }
- ui/HomeScreen.kt:1173  val focusRequester = remember { FocusRequester() }
- ui/IptvPlaylistsScreen.kt:38  import androidx.compose.ui.focus.FocusRequester
- ui/IptvPlaylistsScreen.kt:674  val submitFocus = remember { FocusRequester() }
- ui/IptvPlaylistsScreen.kt:754  val submitFocus = remember { FocusRequester() }
- ui/IptvScreen.kt:46  import androidx.compose.ui.focus.FocusRequester
- ui/IptvScreen.kt:155  val firstChannelFocus = remember { FocusRequester() }
- ui/IptvScreen.kt:1153  val focus = remember { FocusRequester() }
- ui/MatchesScreen.kt:36  import androidx.compose.ui.focus.FocusRequester
- ui/MatchesScreen.kt:224  val initialFocus = remember { FocusRequester() }
- ui/MushafScreen.kt:37  import androidx.compose.ui.focus.FocusRequester
- ui/MushafScreen.kt:691  val focusRequester = remember { FocusRequester() }
- ui/NotificationPermissionGate.kt:25  import androidx.compose.ui.focus.FocusRequester
- ui/NotificationPermissionGate.kt:53  val focusRequester = remember { FocusRequester() }
- ui/QuranRadioBar.kt:33  import androidx.compose.ui.focus.FocusRequester
- ui/QuranRadioBar.kt:335  val firstFocus = remember { FocusRequester() }
- ui/RecitersScreen.kt:33  import androidx.compose.ui.focus.FocusRequester
- ui/SettingsScreen.kt:42  import androidx.compose.ui.focus.FocusRequester
- ui/SettingsScreen.kt:111  *  - أول عنصر بياخد الفوكس فورًا بـFocusRequester مرة واحدة، والفوكس واضح (إطار ذهبي).
- ui/SettingsScreen.kt:264  private fun rememberInitialFocus(): FocusRequester {
- ui/SettingsScreen.kt:265  val requester = remember { FocusRequester() }
- ui/TvNavigation.kt:15  import androidx.compose.ui.focus.FocusRequester
- ui/TvNavigation.kt:73  ): FocusRequester {
- ui/TvNavigation.kt:78  val requester = remember { FocusRequester() }
- ui/TvNavigation.kt:98  rootRequester: FocusRequester,
- ui/TvPlayerScreen.kt:48  import androidx.compose.ui.focus.FocusRequester
- ui/TvPlayerScreen.kt:366  val rootFocus = remember { FocusRequester() }
- ui/TvPlayerScreen.kt:367  val listFocus = remember { FocusRequester() }
- ui/TvPlayerScreen.kt:368  val menuFocus = remember { FocusRequester() }
- ui/TvPlayerScreen.kt:1645  firstFocus: FocusRequester,

## K. onKeyEvent  (36)
- home/TvHomeOverrideService.kt:60  override fun onKeyEvent(event: KeyEvent): Boolean {
- home/TvHomeOverrideService.kt:61  if (event.keyCode != KeyEvent.KEYCODE_HOME) return super.onKeyEvent(event)
- home/TvHomeOverrideService.kt:62  if (!enforceHome()) return super.onKeyEvent(event)
- home/TvHomeOverrideService.kt:64  if (isEspiInForeground()) return super.onKeyEvent(event)
- ui/AudioPlayerScreen.kt:56  import androidx.compose.ui.input.key.onKeyEvent
- ui/AudioPlayerScreen.kt:680  .onKeyEvent { event ->
- ui/AudioPlayerScreen.kt:800  .onKeyEvent { event ->
- ui/GoalClipPlayer.kt:44  import androidx.compose.ui.input.key.onPreviewKeyEvent
- ui/GoalClipPlayer.kt:379  .onPreviewKeyEvent { event ->
- ui/GoalClipPlayer.kt:380  if (!rootFocused) return@onPreviewKeyEvent false
- ui/GoalClipPlayer.kt:387  if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent handledKey
- ui/GoalClipPlayer.kt:553  .onPreviewKeyEvent { event ->
- ui/GoalClipPlayer.kt:643  .onPreviewKeyEvent { event ->
- ui/GoalClipPlayer.kt:651  return@onPreviewKeyEvent handled
- ui/Motion.kt:39  import androidx.compose.ui.input.key.onKeyEvent
- ui/Motion.kt:196  .onKeyEvent { event ->
- ui/MushafScreen.kt:45  import androidx.compose.ui.input.key.onPreviewKeyEvent
- ui/MushafScreen.kt:733  .onPreviewKeyEvent { event ->
- ui/MushafScreen.kt:734  if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
- ui/TvNavigation.kt:20  import androidx.compose.ui.input.key.onPreviewKeyEvent
- ui/TvNavigation.kt:102  .onPreviewKeyEvent { event ->
- ui/TvNavigation.kt:103  if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
- ui/TvNavigation.kt:114  if (!entered) return@onPreviewKeyEvent false
- ui/TvNavigation.kt:128  if (!entered) return@onPreviewKeyEvent false
- ui/TvPlayerScreen.kt:61  import androidx.compose.ui.input.key.onPreviewKeyEvent
- ui/TvPlayerScreen.kt:1033  .onPreviewKeyEvent { event ->
- ui/TvPlayerScreen.kt:1034  if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
- ui/TvPlayerScreen.kt:1035  if (errorText != null) return@onPreviewKeyEvent false
- ui/TvPlayerScreen.kt:1052  return@onPreviewKeyEvent true
- ui/TvPlayerScreen.kt:1057  return@onPreviewKeyEvent false
- ui/TvPlayerScreen.kt:1065  else -> return@onPreviewKeyEvent false
- ui/TvPlayerScreen.kt:1067  return@onPreviewKeyEvent true
- ui/TvPlayerScreen.kt:1072  return@onPreviewKeyEvent true
- ui/TvSafe.kt:22  import androidx.compose.ui.input.key.onKeyEvent
- ui/TvSafe.kt:113  .onKeyEvent { event ->
- ui/TvSafe.kt:114  if (!selfFocused || event.type != KeyEventType.KeyDown) return@onKeyEvent false

## L. BackHandler / KEYCODE_BACK  (87)
- MainActivity.kt:14  import androidx.activity.compose.BackHandler
- MainActivity.kt:539  * على أجهزة Android TV ومع الشاشة الكاملة (immersive) حدث KEYCODE_BACK
- MainActivity.kt:542  * (BackHandler) بترد عليه زي ما هو مكتوب لها بالظبط.
- MainActivity.kt:583  if (event.keyCode == KeyEvent.KEYCODE_BACK) {
- MainActivity.kt:858  // واحدة منها (والشاشات اللي عندها BackHandler خاص بيها بتاخد الأولوية وبتشتغل
- MainActivity.kt:892  BackHandler { goBack() }
- ui/AboutScreen.kt:12  import androidx.activity.compose.BackHandler
- ui/AboutScreen.kt:66  BackHandler { onBack() }
- ui/AllAppsScreen.kt:11  import androidx.activity.compose.BackHandler
- ui/AllAppsScreen.kt:65  BackHandler { onBack() }
- ui/ArticleScreen.kt:14  import androidx.activity.compose.BackHandler
- ui/ArticleScreen.kt:117  BackHandler {
- ui/AthkarScreen.kt:4  import androidx.activity.compose.BackHandler
- ui/AthkarScreen.kt:72  BackHandler {
- ui/AudioPlayerScreen.kt:4  import androidx.activity.compose.BackHandler
- ui/AudioPlayerScreen.kt:142  BackHandler { onBack() }
- ui/ChannelsScreen.kt:11  import androidx.activity.compose.BackHandler
- ui/ChannelsScreen.kt:126  BackHandler { onBack() }
- ui/DiagnosticsScreen.kt:12  import androidx.activity.compose.BackHandler
- ui/DiagnosticsScreen.kt:79  BackHandler { onBack() }
- ui/EbtihalatScreen.kt:6  import androidx.activity.compose.BackHandler
- ui/EbtihalatScreen.kt:41  BackHandler { onBack() }
- ui/FavoritesScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/FavoritesScreen.kt:72  BackHandler { onBack() }
- ui/FixtureDetailsScreen.kt:7  import androidx.activity.compose.BackHandler
- ui/FixtureDetailsScreen.kt:200  BackHandler { onBack() }
- ui/GoalClipPlayer.kt:5  import androidx.activity.compose.BackHandler
- ui/GoalClipPlayer.kt:121  BackHandler { onBack() }
- ui/GoalsAssistsScreen.kt:7  import androidx.activity.compose.BackHandler
- ui/GoalsAssistsScreen.kt:132  BackHandler { onBack() }
- ui/HdmiSettings.kt:5  import androidx.activity.compose.BackHandler
- ui/HdmiSettings.kt:212  BackHandler { onClose() }
- ui/HomeAppsRow.kt:8  import androidx.activity.compose.BackHandler
- ui/HomeAppsRow.kt:400  BackHandler { onClose() }
- ui/HomeScreen.kt:11  import androidx.activity.compose.BackHandler
- ui/HomeScreen.kt:527  BackHandler(enabled = menuOpen) { menuOpen = false }
- ui/HomeScreen.kt:528  BackHandler(enabled = searchOpen) { searchOpen = false }
- ui/HomeScreen.kt:529  BackHandler(enabled = appsPickerOpen) { appsPickerOpen = false }
- ui/HomeScreen.kt:530  BackHandler(enabled = radioChooserOpen) { RadioHub.chooserOpen.value = false }
- ui/HomeSetupScreen.kt:18  import androidx.activity.compose.BackHandler
- ui/HomeSetupScreen.kt:201  BackHandler { onBack() }
- ui/IbtihalatScreen.kt:4  import androidx.activity.compose.BackHandler
- ui/IbtihalatScreen.kt:57  BackHandler { onBack() }
- ui/IptvScreen.kt:12  import androidx.activity.compose.BackHandler
- ui/IptvScreen.kt:648  BackHandler(enabled = playing == null && busyId == null && !importBusy && !testing) {
- ui/IslandTestScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/IslandTestScreen.kt:55  BackHandler { onBack() }
- ui/MatchChannelsScreen.kt:11  import androidx.activity.compose.BackHandler
- ui/MatchChannelsScreen.kt:175  BackHandler { onBack() }
- ui/MatchDetailsScreen.kt:7  import androidx.activity.compose.BackHandler
- ui/MatchDetailsScreen.kt:88  BackHandler { onBack() }
- ui/MatchesScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/MatchesScreen.kt:185  BackHandler { onBack() }
- ui/MediaScreen.kt:14  import androidx.activity.compose.BackHandler
- ui/MediaScreen.kt:88  BackHandler(enabled = playing == null) { onBack() }
- ui/MushafScreen.kt:4  import androidx.activity.compose.BackHandler
- ui/MushafScreen.kt:437  BackHandler {
- ui/NewsScreen.kt:9  import androidx.activity.compose.BackHandler
- ui/NewsScreen.kt:74  BackHandler {
- ui/PlatformsScreen.kt:17  import androidx.activity.compose.BackHandler
- ui/PlatformsScreen.kt:71  BackHandler { onBack() }
- ui/PrayerSettingsScreen.kt:12  import androidx.activity.compose.BackHandler
- ui/PrayerSettingsScreen.kt:61  BackHandler { onBack() }
- ui/QuranRadioBar.kt:4  import androidx.activity.compose.BackHandler
- ui/QuranRadioBar.kt:319  BackHandler { onClose() }
- ui/QuranScreen.kt:4  import androidx.activity.compose.BackHandler
- ui/QuranScreen.kt:75  BackHandler(enabled = mode == "listen") { mode = "mushaf" }
- ui/RadioScreen.kt:6  import androidx.activity.compose.BackHandler
- ui/RadioScreen.kt:45  BackHandler { onBack() }
- ui/RecitersScreen.kt:5  import androidx.activity.compose.BackHandler
- ui/RecitersScreen.kt:93  BackHandler {
- ui/SelfCheckScreen.kt:8  import androidx.activity.compose.BackHandler
- ui/SelfCheckScreen.kt:63  BackHandler { onBack() }
- ui/SettingsScreen.kt:8  import androidx.activity.compose.BackHandler
- ui/SettingsScreen.kt:141  BackHandler {
- ui/StandingsScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/StandingsScreen.kt:125  BackHandler { onBack() }
- ui/TeamScreen.kt:13  import androidx.activity.compose.BackHandler
- ui/TeamScreen.kt:81  BackHandler { onBack() }
- ui/TopScorersScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/TopScorersScreen.kt:122  BackHandler {
- ui/TvPlayerScreen.kt:8  import androidx.activity.compose.BackHandler
- ui/TvPlayerScreen.kt:1005  BackHandler {
- ui/WaazScreen.kt:6  import androidx.activity.compose.BackHandler
- ui/WaazScreen.kt:48  BackHandler { onBack() }
- ui/WeatherDetailScreen.kt:3  import androidx.activity.compose.BackHandler
- ui/WeatherDetailScreen.kt:65  BackHandler { onBack() }

## M. startForeground  (10)
- audio/AudioPlaybackService.kt:23  * startForeground() بيتنادى فورًا في أول onCreate (بعد إنشاء قناة الإشعار)
- audio/AudioPlaybackService.kt:44  // لو حصل startForegroundService تاني والخدمة لسه مش foreground، نضمنها فورًا.
- audio/AudioPlaybackService.kt:52  startForeground(NOTIFICATION_ID, placeholderNotification())
- data/AudioPlayback.kt:279  context.startForegroundService(Intent(context, AudioPlaybackService::class.java))
- island/IslandOverlay.kt:95  ContextCompat.startForegroundService(app, Intent(app, IslandOverlayService::class.java))
- island/IslandOverlayService.kt:30  startForegroundCompat()
- island/IslandOverlayService.kt:35  startForegroundCompat()
- island/IslandOverlayService.kt:71  private fun startForegroundCompat() {
- island/IslandOverlayService.kt:87  startForeground(
- island/IslandOverlayService.kt:93  startForeground(NOTIFICATION_ID, notification)

## N. main-thread file IO  (166)
- data/ChannelIptvBridge.kt:351  val file = File(IptvSources.dir(context, source.id), DATA)
- data/ChannelsCatalog.kt:265  connection.inputStream.bufferedReader().use { it.readText() }
- data/DataCache.kt:36  val dir = File(context.filesDir, FOLDER)
- data/DataCache.kt:43  val target = File(dir, file)
- data/DataCache.kt:45  if (target.isFile && target.length() > 0L) target.readText() else null
- data/DataCache.kt:53  val target = File(dir, file)
- data/DataCache.kt:55  target.writeText(text)
- data/EbtihalatRepository.kt:115  context.assets.open(name).bufferedReader().use { it.readText() }
- data/GameDetails.kt:425  val body = readText(LINK)
- data/GameDetails.kt:451  private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
- data/GameDetails.kt:465  connection.inputStream.bufferedReader().use { it.readText() }
- data/GoalClips.kt:261  val body = connection.inputStream.bufferedReader().use { it.readText() }
- data/HomeFixtureDetails.kt:67  runCatching { NetGate.limit { readText(BASE_URL + FILE) } }.getOrNull()
- data/HomeFixtureDetails.kt:131  private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
- data/HomeFixtureDetails.kt:144  connection.inputStream.bufferedReader().use { it.readText() }
- data/Ibtihalat.kt:74  context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
- data/IptvAccounts.kt:94  File(File(context.filesDir, ROOT), id).apply { if (!isDirectory) mkdirs() }
- data/IptvAccounts.kt:211  runCatching { File(File(context.filesDir, ROOT), id).deleteRecursively() }
- data/IptvAccounts.kt:338  val meta = File(dir(context, id), META)
- data/IptvAccounts.kt:340  val json = JSONObject(meta.readText())
- data/IptvAccounts.kt:347  val root = File(context.filesDir, ROOT)
- data/IptvAccounts.kt:348  val data = File(root, "channels.dat")
- data/IptvAccounts.kt:350  val target = File(root, LEGACY_ID)
- data/IptvAccounts.kt:351  if (File(target, "channels.dat").isFile) return
- data/IptvAccounts.kt:354  val from = File(root, name)
- data/IptvAccounts.kt:356  if (!from.renameTo(File(target, name))) {
- data/IptvAccounts.kt:358  from.copyTo(File(target, name), overwrite = true)
- data/IptvAccounts.kt:365  JSONObject(File(target, META).readText()).optString("source_url")
- data/IptvAccounts.kt:380  val file = File(context.filesDir, FILE)
- data/IptvAccounts.kt:382  val json = JSONObject(file.readText())
- data/IptvAccounts.kt:422  val target = File(context.filesDir, FILE)
- data/IptvAccounts.kt:423  val tmp = File(context.filesDir, "$FILE.tmp")
- data/IptvAccounts.kt:424  tmp.writeText(text)
- data/IptvAccounts.kt:429  target.writeText(text)
- data/IptvImport.kt:55  fun readText(context: Context, uri: Uri): String? = runCatching {
- data/IptvIndex.kt:32  val dir = File(File(context.filesDir, DIR), sourceId)
- data/IptvIndex.kt:33  val data = File(dir, DATA)
- data/IptvIndex.kt:34  val meta = File(dir, META)
- data/IptvIndex.kt:37  File(dir, OFFSETS).isFile &&
- data/IptvIndex.kt:38  File(dir, GROUP_IDS).isFile
- data/IptvRepository.kt:115  val data = File(IptvSources.dir(context, sourceId), DATA)
- data/IptvRepository.kt:167  val dataTmp = File(dir, "$DATA.tmp")
- data/IptvRepository.kt:168  val offsetsTmp = File(dir, "$OFFSETS.tmp")
- data/IptvRepository.kt:169  val groupsTmp = File(dir, "$GROUP_IDS.tmp")
- data/IptvRepository.kt:170  val metaTmp = File(dir, "$META.tmp")
- data/IptvRepository.kt:313  val metaFile = File(dir, META)
- data/IptvRepository.kt:314  val dataFile = File(dir, DATA)
- data/IptvRepository.kt:315  val offsetsFile = File(dir, OFFSETS)
- data/IptvRepository.kt:316  val groupsFile = File(dir, GROUP_IDS)
- data/IptvRepository.kt:329  metaTmp.writeText(meta.toString())
- data/IptvRepository.kt:382  if (!File(dir, DATA).isFile || !File(dir, OFFSETS).isFile || !File(dir, GROUP_IDS).isFile) {
- data/IptvRepository.kt:413  val gids = DataInputStream(BufferedInputStream(FileInputStream(File(dir, GROUP_IDS)), 1 shl 16))
- data/IptvRepository.kt:414  val offsets = DataInputStream(BufferedInputStream(FileInputStream(File(dir, OFFSETS)), 1 shl 16))
- data/IptvRepository.kt:415  val data = RandomAccessFile(File(dir, DATA), "r")
- data/IptvRepository.kt:454  val gids = DataInputStream(BufferedInputStream(FileInputStream(File(dir, GROUP_IDS)), 1 shl 16))
- data/IptvRepository.kt:455  val lines = LineStream(BufferedInputStream(FileInputStream(File(dir, DATA)), 1 shl 16))
- data/IptvRepository.kt:564  val meta = File(dir, META)
- data/IptvRepository.kt:566  val data = File(dir, DATA)
- data/IptvRepository.kt:567  val offsets = File(dir, OFFSETS)
- data/IptvRepository.kt:568  val gids = File(dir, GROUP_IDS)
- data/IptvRepository.kt:570  val json = JSONObject(meta.readText())
- data/IptvRepository.kt:608  val dataTmp = File(dir, "$DATA.mig")
- data/IptvRepository.kt:609  val offsetsTmp = File(dir, "$OFFSETS.mig")
- data/IptvRepository.kt:610  val groupsTmp = File(dir, "$GROUP_IDS.mig")
- data/IptvRepository.kt:611  val metaTmp = File(dir, "$META.tmp")
- data/IptvRepository.kt:683  val metaFile = File(dir, META)
- data/IptvRepository.kt:684  val dataFile = File(dir, DATA)
- data/IptvRepository.kt:685  val offsetsFile = File(dir, OFFSETS)
- data/IptvRepository.kt:686  val groupsFile = File(dir, GROUP_IDS)
- data/IptvRepository.kt:701  metaTmp.writeText(meta.toString())
- data/IptvRepository.kt:721  val file = File(context.applicationInfo.dataDir, "shared_prefs/$PREFS.xml")
- data/IptvXtream.kt:39  private val dataTmp = File(dir, "$DATA.tmp")
- data/IptvXtream.kt:40  private val offsetsTmp = File(dir, "$OFFSETS.tmp")
- data/IptvXtream.kt:41  private val groupsTmp = File(dir, "$GROUP_IDS.tmp")
- data/IptvXtream.kt:99  val dataFile = File(dir, DATA)
- data/IptvXtream.kt:100  val offsetsFile = File(dir, OFFSETS)
- data/IptvXtream.kt:101  val groupsFile = File(dir, GROUP_IDS)
- data/IptvXtream.kt:102  val metaFile = File(dir, META)
- data/IptvXtream.kt:111  val metaTmp = File(dir, "$META.tmp")
- data/IptvXtream.kt:113  metaTmp.writeText(meta.toString())
- data/IslandEngine.kt:71  runCatching { NetGate.limit { readText(BASE_URL + FILE) } }.getOrNull()
- data/IslandEngine.kt:123  private fun readText(link: String): String? {
- data/IslandEngine.kt:134  connection.inputStream.bufferedReader().use { it.readText() }
- data/MatchExtras.kt:454  val body = readText(BASE_URL + file)
- data/MatchExtras.kt:462  private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
- data/MatchExtras.kt:476  connection.inputStream.bufferedReader().use { it.readText() }
- data/PlatformCatalog.kt:42  context.assets.open(ASSET).bufferedReader().use { it.readText() }
- data/PrayerSettings.kt:229  context.assets.open(INDEX_ASSET).bufferedReader().use { it.readText() }
- data/QuranRepository.kt:226  context.assets.open(name).bufferedReader().use { it.readText() }
- data/ResultsDetails.kt:213  val body = readText(LINK)
- data/ResultsDetails.kt:239  private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
- data/ResultsDetails.kt:253  connection.inputStream.bufferedReader().use { it.readText() }
- data/ScorerStats.kt:195  context.assets.open(fileName).bufferedReader().use { it.readText() }
- data/ScorerStats.kt:212  connection.inputStream.bufferedReader().use { it.readText() }
- data/SeedRepository.kt:73  matchesFrom(context.assets.open("matches.json").bufferedReader().use { it.readText() })
- data/SeedRepository.kt:76  prayerFrom(context.assets.open("prayer_times.json").bufferedReader().use { it.readText() })
- data/SeedRepository.kt:79  newsFrom(context.assets.open("news.json").bufferedReader().use { it.readText() })
- data/SelfCheck.kt:864  connection.inputStream.bufferedReader().use { it.readText() }
- data/SelfCheck.kt:998  val dir = java.io.File(context.filesDir, "reports")
- data/SelfCheck.kt:1000  val target = java.io.File(dir, name)
- data/SelfCheck.kt:1001  target.writeText(text)
- data/SettingsBackup.kt:56  File(context.getExternalFilesDir(null) ?: context.filesDir, "exports")
- data/SettingsBackup.kt:61  val file = File(dir, FILE_NAME)
- data/SettingsBackup.kt:64  file.writeText(buildJson(context).toString(2), Charsets.UTF_8)
- data/Standings.kt:75  private fun readText(item: JSONObject, key: String): String? =
- data/Standings.kt:100  teamAr = readText(row, "team_ar"),
- data/Standings.kt:109  logoUrl = readText(row, "logo_url"),
- data/Standings.kt:110  form = readText(row, "form"),
- data/Standings.kt:116  competition = readText(item, "competition"),
- data/Standings.kt:117  competitionAr = readText(item, "competition_ar"),
- data/Standings.kt:119  updatedAt = readText(item, "updated_at"),
- data/Standings.kt:122  seasonNoteAr = readText(item, "season_note_ar"),
- data/TeamProfiles.kt:125  runCatching { NetGate.limit { readText(BASE_URL + file) } }.getOrNull()
- data/TeamProfiles.kt:134  private suspend fun readText(link: String): String? = withContext(Dispatchers.IO) {
- data/TeamProfiles.kt:147  connection.inputStream.bufferedReader().use { it.readText() }
- data/Verses.kt:29  val raw = context.assets.open(ASSET).bufferedReader().use { it.readText() }
- data/WeatherRepository.kt:72  parse(context.assets.open("weather.json").bufferedReader().use { it.readText() })
- data/XtreamSeed.kt:345  val text = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
- diagnostics/Diagnostics.kt:265  val dir = File(context.filesDir, REPORT_DIR)
- diagnostics/Diagnostics.kt:268  val target = File(dir, name)
- ... 46 more

## O. HttpURLConnection/URL(  (77)
- data/ChannelsCatalog.kt:5  import java.net.HttpURLConnection
- data/ChannelsCatalog.kt:253  var connection: HttpURLConnection? = null
- data/ChannelsCatalog.kt:255  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/GameDetails.kt:4  import java.net.HttpURLConnection
- data/GameDetails.kt:453  var connection: HttpURLConnection? = null
- data/GameDetails.kt:455  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/GoalClips.kt:3  import java.net.HttpURLConnection
- data/GoalClips.kt:28  * - مفيش أي مكتبة جديدة: HttpURLConnection + org.json بس.
- data/GoalClips.kt:251  var connection: HttpURLConnection? = null
- data/GoalClips.kt:253  connection = (URL(BASE_URL + FILE).openConnection() as HttpURLConnection).apply {
- data/HomeFixtureDetails.kt:7  import java.net.HttpURLConnection
- data/HomeFixtureDetails.kt:132  var connection: HttpURLConnection? = null
- data/HomeFixtureDetails.kt:134  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/IptvProbe.kt:5  import java.net.HttpURLConnection
- data/IptvProbe.kt:143  var connection: HttpURLConnection? = null
- data/IptvProbe.kt:145  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvRepository.kt:16  import java.net.HttpURLConnection
- data/IptvRepository.kt:171  var connection: HttpURLConnection? = null
- data/IptvRepository.kt:174  val opened = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvXtream.kt:13  import java.net.HttpURLConnection
- data/IptvXtream.kt:478  var connection: HttpURLConnection? = null
- data/IptvXtream.kt:480  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IptvXtream.kt:524  var connection: HttpURLConnection? = null
- data/IptvXtream.kt:526  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/IslandEngine.kt:9  import java.net.HttpURLConnection
- data/IslandEngine.kt:124  var connection: HttpURLConnection? = null
- data/IslandEngine.kt:126  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/LiveTicks.kt:13  import java.net.HttpURLConnection
- data/LiveTicks.kt:369  var connection: HttpURLConnection? = null
- data/LiveTicks.kt:371  connection = (URL(URL_FEED).openConnection() as HttpURLConnection).apply {
- data/LiveTicks.kt:384  if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
- data/MatchExtras.kt:4  import java.net.HttpURLConnection
- data/MatchExtras.kt:464  var connection: HttpURLConnection? = null
- data/MatchExtras.kt:466  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/ResultsDetails.kt:4  import java.net.HttpURLConnection
- data/ResultsDetails.kt:241  var connection: HttpURLConnection? = null
- data/ResultsDetails.kt:243  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/ScorerStats.kt:11  import java.net.HttpURLConnection
- data/ScorerStats.kt:200  var connection: HttpURLConnection? = null
- data/ScorerStats.kt:202  connection = (URL(url).openConnection() as HttpURLConnection).apply {
- data/SelfCheck.kt:4  import java.net.HttpURLConnection
- data/SelfCheck.kt:24  * مفيش مكتبات جديدة: org.json + HttpURLConnection + DataCache.
- data/SelfCheck.kt:852  var connection: HttpURLConnection? = null
- data/SelfCheck.kt:854  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- data/TeamProfiles.kt:7  import java.net.HttpURLConnection
- data/TeamProfiles.kt:135  var connection: HttpURLConnection? = null
- data/TeamProfiles.kt:137  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- diagnostics/Diagnostics.kt:20  import java.net.HttpURLConnection
- diagnostics/Diagnostics.kt:652  var connection: HttpURLConnection? = null
- diagnostics/Diagnostics.kt:654  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- image/RemoteImage.kt:35  import java.net.HttpURLConnection
- image/RemoteImage.kt:45  * مفيش مكتبات جديدة: HttpURLConnection + BitmapFactory بس. كل تحميل بيحصل على
- image/RemoteImage.kt:298  var connection: HttpURLConnection? = null
- image/RemoteImage.kt:300  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- island/IslandPillView.kt:19  import java.net.HttpURLConnection
- island/IslandPillView.kt:225  val conn = URL(url).openConnection() as HttpURLConnection
- net/PrayerScheduleApi.kt:8  import java.net.HttpURLConnection
- net/PrayerScheduleApi.kt:38  var connection: HttpURLConnection? = null
- net/PrayerScheduleApi.kt:42  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- net/RemoteData.kt:30  import java.net.HttpURLConnection
- net/RemoteData.kt:364  var connection: HttpURLConnection? = null
- net/RemoteData.kt:366  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/ArticleScreen.kt:62  import java.net.HttpURLConnection
- ui/ArticleScreen.kt:99  * 2) لو اللينك بس: التطبيق بيجيب الصفحة بنفسه (HttpURLConnection) ويستخرج
- ui/ArticleScreen.kt:431  var connection: HttpURLConnection? = null
- ui/ArticleScreen.kt:433  connection = (URL(clean).openConnection() as HttpURLConnection).apply {
- ui/ArticleScreen.kt:462  var connection: HttpURLConnection? = null
- ui/ArticleScreen.kt:464  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/HomeScreen.kt:121  import java.net.HttpURLConnection
- ui/HomeScreen.kt:2103  var connection: HttpURLConnection? = null
- ui/HomeScreen.kt:2105  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- ui/PlayerSubtitles.kt:27  import java.net.HttpURLConnection
- ui/PlayerSubtitles.kt:130  var connection: HttpURLConnection? = null
- ui/PlayerSubtitles.kt:132  connection = (URL(link).openConnection() as HttpURLConnection).apply {
- update/Updater.kt:14  import java.net.HttpURLConnection
- update/Updater.kt:219  val connection = URL(info.downloadUrl).openConnection() as HttpURLConnection
- update/Updater.kt:255  val connection = URL(url).openConnection() as HttpURLConnection

## P. JSON read getString(  (36)
- alerts/AlertStore.kt:64  prefs(context).getString(KEY_PERMISSION_STATE, "").orEmpty()
- alerts/AlertStore.kt:67  prefs(context).getString(KEY_PERMISSION_CHECKED_AT, "").orEmpty()
- alerts/MatchAlerts.kt:77  val raw = AlertStore.prefs(context).getString(KEY_LIST, null) ?: return emptyList()
- alerts/PrayerAlerts.kt:63  val raw = AlertStore.prefs(context).getString(KEY_SLOTS, null) ?: return emptyList()
- alerts/PrayerAlerts.kt:99  AlertStore.prefs(context).getString(KEY_LAST_SYNC, "").orEmpty()
- data/AppPrefs.kt:110  favoriteTeam = prefs.getString(KEY_FAV_TEAM, "").orEmpty(),
- data/AppPrefs.kt:111  favoriteCompetitions = readList(prefs.getString(KEY_FAV_COMPS, null)),
- data/AppPrefs.kt:116  matchesFilter = prefs.getString(KEY_MATCHES_FILTER, defaults.matchesFilter)
- data/FavoritesRepository.kt:96  prefs(context).getString(KEY_TEAMS, null)
- data/HdmiAppsStore.kt:84  prefs(context).getString(key, "").orEmpty().trim()
- data/HomeAppsStore.kt:65  prefs(context).getString(KEY_PACKAGES, null)
- data/IptvAccounts.kt:507  val encoded = prefs(context).getString(key, null) ?: return@runCatching null
- data/IptvAccounts.kt:529  return prefs(context).getString(key, null) == value
- data/IptvAccounts.kt:555  val saved = prefs.getString(SW_KEY, null)
- data/IptvImport.kt:76  if (index < 0) null else cursor.getString(index)
- data/IptvRepository.kt:602  val raw = store.getString(LEGACY_CHANNELS, null)
- data/IptvRepository.kt:677  .put("source_url", store.getString(LEGACY_URL, "").orEmpty())
- data/IslandEngine.kt:216  prefs.getString(KEY_WEATHER_DAY, null) == date.toString()
- data/IslandEngine.kt:226  .getString(KEY_WEATHER_DAY, null) == date.toString()
- data/MediaLibrary.kt:48  val raw = prefs(context).getString(KEY_FOLDER, null) ?: return null
- data/MediaLibrary.kt:52  fun savedName(context: Context): String? = prefs(context).getString(KEY_NAME, null)
- data/MediaLibrary.kt:119  id = cursor.getString(idColumn) ?: "",
- data/MediaLibrary.kt:120  name = if (nameColumn >= 0) cursor.getString(nameColumn) ?: "" else "",
- data/MediaLibrary.kt:121  mime = if (mimeColumn >= 0) cursor.getString(mimeColumn) ?: "" else "",
- data/MediaLibrary.kt:201  if (cursor.moveToFirst()) cursor.getString(0) ?: "المجلد المختار" else "المجلد المختار"
- data/PrayerSettings.kt:69  val raw = prefs(context).getString(KEY_JSON, null)
- data/SaqoulaSettings.kt:100  userName = prefs.getString(KEY_USER_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
- data/SeedRepository.kt:132  LocalTime.parse(timesJson.getString(key))
- data/XtreamSeed.kt:89  val array = JSONArray(prefs.getString(KEY_RESULTS, "[]") ?: "[]")
- diagnostics/Diagnostics.kt:585  val stored = prefs.getString(KEY_SIGNATURE, null)
- ui/HomeSetupScreen.kt:127  val enabled = Settings.Secure.getString(
- ui/MushafScreen.kt:407  var fontId by remember { mutableStateOf(prefs.getString("font", "amiri_quran") ?: "amiri_quran") }
- ui/QuranRadioBar.kt:95  val url = prefs.getString(KEY_URL, "").orEmpty()
- ui/QuranRadioBar.kt:96  val name = prefs.getString(KEY_NAME, "").orEmpty()
- ui/theme/Theme.kt:135  themeId = SaqoulaPalettes.byId(prefs.getString(KEY_THEME, null)).id
- ui/theme/Theme.kt:151  fontId = SaqoulaFonts.byId(prefs.getString(KEY_FONT, null)).id

## Q. empty onClick {}  (0)

## R. TextOverflow.Ellipsis  (1)
- ui/QuranRadioBar.kt:500  overflow = TextOverflow.Ellipsis,

## S. placeholder words  (20)
- data/GameDetails.kt:18  "null", "nil", "undefined", "none", "n/a", "na", "nan", "-", "—", "--", "0", "٠",
- data/GoalClips.kt:177  if (value.isNotEmpty() && value != "null") return value
- data/HomeFixtureDetails.kt:113  if (!value.isNullOrEmpty() && value != "0" && value != "null" && value != "—") {
- data/IslandCore.kt:318  val score = scoreText ?: "-"
- data/IslandEngine.kt:107  if (value.isNotEmpty() && value != "0" && value != "null") return value
- data/MatchExtras.kt:271  score = textOrNull(row, "score")?.replace(":", "-")?.trim(),
- data/MatchExtras.kt:319  score = score?.replace(":", "-")?.trim(),
- data/MatchExtras.kt:409  if (text.isEmpty() || text == "null" || text == "0" || text == "—") return null
- data/NewsFeed.kt:141  if (value.isNotEmpty() && value != "null") return value
- data/SeedRepository.kt:147  .mapNotNull { key -> item.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" } }
- data/SelfCheck.kt:804  if (raw.isEmpty() || raw == "null" || raw == "—" || raw == "-") continue
- ui/ArticleScreen.kt:515  .replace("&ndash;", "–")
- ui/HomeScreen.kt:1919  val parts = score?.split("-")?.map { it.trim() } ?: emptyList()
- ui/HomeScreen.kt:1932  text = "-",
- ui/MatchChannelsScreen.kt:90  "مغلق", "محذوف", "لا يعمل", "not available", "unknown", "undefined",
- ui/MatchRefCard.kt:844  .filter { it.name.isNotBlank() && it.name != "—" }
- ui/MatchRefCard.kt:860  .filter { it.name.isNotBlank() && it.name != "—" }
- ui/PitchLineup.kt:437  val planLabel = counts.joinToString("-")
- ui/PlayerNames.kt:244  if (value.isNotEmpty() && value != "null") return value
- ui/PlayerSubtitles.kt:154  if (text.isEmpty() || text == "null") return null

## T. delay(1000) tickers  (2)
- ui/TvPlayerScreen.kt:814  delay(1_000)
- ui/TvPlayerScreen.kt:953  delay(1_000)

## U. AutoSizeText inside lazy containers (freeze risk)
- ui/AllAppsScreen.kt  lazy=2 autosize=1
    170: AutoSizeText(
- ui/ArticleScreen.kt  lazy=2 autosize=3
    180: AutoSizeText(
    186: AutoSizeText(
    272: AutoSizeText(
- ui/AthkarScreen.kt  lazy=3 autosize=2
    110: AutoSizeText(
    288: AutoSizeText(
- ui/AudioPlayerScreen.kt  lazy=2 autosize=11
    241: AutoSizeText(
    545: AutoSizeText(
    553: AutoSizeText(
    568: AutoSizeText(
    575: AutoSizeText(
    629: AutoSizeText(
    637: AutoSizeText(
    646: AutoSizeText(
    884: AutoSizeText(
    1040: AutoSizeText(
    1047: AutoSizeText(
- ui/ChannelWatchRow.kt  lazy=3 autosize=6
    110: AutoSizeText(
    144: AutoSizeText(
    304: AutoSizeText(
    416: AutoSizeText(
    459: AutoSizeText(
    467: AutoSizeText(
- ui/ChannelsScreen.kt  lazy=5 autosize=5
    274: AutoSizeText(
    381: AutoSizeText(
    654: AutoSizeText(
    734: AutoSizeText(
    742: AutoSizeText(
- ui/DiagnosticsScreen.kt  lazy=2 autosize=6
    201: AutoSizeText(
    222: AutoSizeText(
    379: AutoSizeText(
    408: AutoSizeText(
    415: AutoSizeText(
    429: AutoSizeText(
- ui/FaithShell.kt  lazy=4 autosize=7
    122: AutoSizeText(
    129: AutoSizeText(
    284: AutoSizeText(
    332: AutoSizeText(
    344: AutoSizeText(
    393: AutoSizeText(
    423: AutoSizeText(
- ui/FavoritesScreen.kt  lazy=2 autosize=15
    125: AutoSizeText(
    236: AutoSizeText(
    244: AutoSizeText(
    296: AutoSizeText(
    306: AutoSizeText(
    364: AutoSizeText(
    398: AutoSizeText(
    412: AutoSizeText(
    442: AutoSizeText(
    448: AutoSizeText(
    461: AutoSizeText(
    490: AutoSizeText(
    519: AutoSizeText(
    547: AutoSizeText(
    554: AutoSizeText(
- ui/FixtureDetailsScreen.kt  lazy=2 autosize=18
    354: AutoSizeText(
    713: AutoSizeText(
    736: AutoSizeText(
    849: AutoSizeText(
    1135: AutoSizeText(
    1145: AutoSizeText(
    1199: AutoSizeText(
    1206: AutoSizeText(
    1252: AutoSizeText(
    1315: AutoSizeText(
    1322: AutoSizeText(
    1520: AutoSizeText(
    1629: AutoSizeText(
    2046: AutoSizeText(
    2053: AutoSizeText(
    2063: AutoSizeText(
    2331: AutoSizeText(
    2348: AutoSizeText(
- ui/GoalClipPlayer.kt  lazy=2 autosize=1
    520: AutoSizeText(
- ui/GoalsAssistsScreen.kt  lazy=6 autosize=4
    268: AutoSizeText(
    354: AutoSizeText(
    460: AutoSizeText(
    466: AutoSizeText(
- ui/HdmiSettings.kt  lazy=2 autosize=7
    78: AutoSizeText(
    100: AutoSizeText(
    147: AutoSizeText(
    192: AutoSizeText(
    262: AutoSizeText(
    312: AutoSizeText(
    402: AutoSizeText(
- ui/HomeAppsRow.kt  lazy=4 autosize=5
    327: AutoSizeText(
    379: AutoSizeText(
    445: AutoSizeText(
    481: AutoSizeText(
    573: AutoSizeText(
- ui/HomeScreen.kt  lazy=3 autosize=3
    194: AutoSizeText(
    244: AutoSizeText(
    916: AutoSizeText(
- ui/HomeSetupScreen.kt  lazy=2 autosize=4
    239: AutoSizeText(
    245: AutoSizeText(
    354: AutoSizeText(
    370: AutoSizeText(
- ui/IbtihalatScreen.kt  lazy=4 autosize=2
    231: AutoSizeText(
    241: AutoSizeText(
- ui/IptvPlaylistsScreen.kt  lazy=3 autosize=23
    169: AutoSizeText(
    204: AutoSizeText(
    226: AutoSizeText(
    247: AutoSizeText(
    317: AutoSizeText(
    347: AutoSizeText(
    383: AutoSizeText(
    389: AutoSizeText(
    395: AutoSizeText(
    439: AutoSizeText(
    449: AutoSizeText(
    455: AutoSizeText(
    691: AutoSizeText(
    706: AutoSizeText(
    723: AutoSizeText(
    771: AutoSizeText(
    789: AutoSizeText(
    809: AutoSizeText(
    848: AutoSizeText(
    863: AutoSizeText(
    885: AutoSizeText(
    906: AutoSizeText(
    923: AutoSizeText(
- ui/IptvScreen.kt  lazy=3 autosize=7
    806: AutoSizeText(
    816: AutoSizeText(
    866: AutoSizeText(
    967: AutoSizeText(
    1037: AutoSizeText(
    1225: AutoSizeText(
    1263: AutoSizeText(
- ui/IslandTestScreen.kt  lazy=2 autosize=5
    99: AutoSizeText(
    105: AutoSizeText(
    141: AutoSizeText(
    170: AutoSizeText(
    192: AutoSizeText(
- ui/MatchChannelsScreen.kt  lazy=2 autosize=6
    223: AutoSizeText(
    229: AutoSizeText(
    334: AutoSizeText(
    348: AutoSizeText(
    359: AutoSizeText(
    373: AutoSizeText(
- ui/MatchExtras.kt  lazy=1 autosize=9
    253: AutoSizeText(
    308: AutoSizeText(
    324: AutoSizeText(
    333: AutoSizeText(
    342: AutoSizeText(
    381: AutoSizeText(
    410: AutoSizeText(
    417: AutoSizeText(
    445: AutoSizeText(
- ui/MatchTabsBar.kt  lazy=3 autosize=1
    142: AutoSizeText(
- ui/MatchesScreen.kt  lazy=2 autosize=6
    435: AutoSizeText(
    562: AutoSizeText(
    583: AutoSizeText(
    681: AutoSizeText(
    768: AutoSizeText(
    794: AutoSizeText(
- ui/MediaScreen.kt  lazy=2 autosize=3
    170: AutoSizeText(
    204: AutoSizeText(
    352: AutoSizeText(
- ui/MushafScreen.kt  lazy=2 autosize=3
    320: AutoSizeText(
    374: AutoSizeText(
    574: AutoSizeText(
- ui/NewsScreen.kt  lazy=2 autosize=2
    115: AutoSizeText(
    229: AutoSizeText(
- ui/PlatformsScreen.kt  lazy=3 autosize=8
    105: AutoSizeText(
    140: AutoSizeText(
    176: AutoSizeText(
    184: AutoSizeText(
    193: AutoSizeText(
    201: AutoSizeText(
    228: AutoSizeText(
    239: AutoSizeText(
- ui/PlayerSubtitles.kt  lazy=2 autosize=2
    254: AutoSizeText(
    264: AutoSizeText(
- ui/PrayerSettingsScreen.kt  lazy=2 autosize=2
    96: AutoSizeText(
    213: AutoSizeText(
- ui/QuranRadioBar.kt  lazy=3 autosize=1
    242: AutoSizeText(
- ui/QuranScreen.kt  lazy=5 autosize=4
    188: AutoSizeText(
    229: AutoSizeText(
    410: AutoSizeText(
    471: AutoSizeText(
- ui/SelfCheckScreen.kt  lazy=2 autosize=11
    173: AutoSizeText(
    190: AutoSizeText(
    263: AutoSizeText(
    277: AutoSizeText(
    316: AutoSizeText(
    324: AutoSizeText(
    333: AutoSizeText(
    342: AutoSizeText(
    367: AutoSizeText(
    374: AutoSizeText(
    381: AutoSizeText(
- ui/StandingsScreen.kt  lazy=5 autosize=3
    313: AutoSizeText(
    407: AutoSizeText(
    480: AutoSizeText(
- ui/TeamScreen.kt  lazy=2 autosize=5
    174: AutoSizeText(
    180: AutoSizeText(
    313: AutoSizeText(
    335: AutoSizeText(
    352: AutoSizeText(
- ui/TopScorersScreen.kt  lazy=2 autosize=4
    282: AutoSizeText(
    368: AutoSizeText(
    472: AutoSizeText(
    480: AutoSizeText(

## V. composable screens inventory
- ui/AllAppsScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/ArticleScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/AthkarScreen.kt  lazy=3 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/AudioPlayerScreen.kt  lazy=2 focusable=2 requester=1 requestFocus=1 key=3 back=2
- ui/ChannelWatchRow.kt  lazy=3 focusable=0 requester=0 requestFocus=0 key=0 back=0
- ui/ChannelsScreen.kt  lazy=5 focusable=5 requester=1 requestFocus=0 key=0 back=2
- ui/DiagnosticsScreen.kt  lazy=2 focusable=2 requester=0 requestFocus=0 key=0 back=2
- ui/EbtihalatScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/FaithShell.kt  lazy=4 focusable=0 requester=0 requestFocus=0 key=0 back=0
- ui/FavoritesScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/FixtureDetailsScreen.kt  lazy=2 focusable=3 requester=1 requestFocus=1 key=0 back=2
- ui/GoalClipPlayer.kt  lazy=2 focusable=4 requester=3 requestFocus=5 key=7 back=2
- ui/GoalsAssistsScreen.kt  lazy=6 focusable=1 requester=0 requestFocus=0 key=0 back=2
- ui/HdmiSettings.kt  lazy=2 focusable=0 requester=2 requestFocus=2 key=0 back=2
- ui/HomeAppsRow.kt  lazy=4 focusable=0 requester=2 requestFocus=2 key=0 back=2
- ui/HomeScreen.kt  lazy=3 focusable=0 requester=2 requestFocus=2 key=0 back=5
- ui/HomeSetupScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/IbtihalatScreen.kt  lazy=4 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/IptvPlaylistsScreen.kt  lazy=3 focusable=0 requester=2 requestFocus=2 key=0 back=0
- ui/IptvScreen.kt  lazy=3 focusable=0 requester=2 requestFocus=2 key=0 back=2
- ui/IslandTestScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/MatchChannelsScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/MatchExtras.kt  lazy=1 focusable=1 requester=0 requestFocus=0 key=0 back=0
- ui/MatchTabsBar.kt  lazy=3 focusable=0 requester=0 requestFocus=0 key=0 back=0
- ui/MatchesScreen.kt  lazy=2 focusable=0 requester=1 requestFocus=1 key=0 back=2
- ui/MediaScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/MushafScreen.kt  lazy=2 focusable=1 requester=1 requestFocus=1 key=3 back=2
- ui/NewsScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/PlatformsScreen.kt  lazy=3 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/PlayerSubtitles.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=0
- ui/PrayerSettingsScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/QuranRadioBar.kt  lazy=3 focusable=0 requester=1 requestFocus=1 key=0 back=2
- ui/QuranScreen.kt  lazy=5 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/RadioScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/RecitersScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/SelfCheckScreen.kt  lazy=2 focusable=2 requester=0 requestFocus=0 key=0 back=2
- ui/SettingsScreen.kt  lazy=9 focusable=3 requester=1 requestFocus=2 key=0 back=2
- ui/StandingsScreen.kt  lazy=5 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/TeamScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/TopScorersScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2
- ui/TvNavigation.kt  lazy=0 focusable=1 requester=1 requestFocus=1 key=5 back=0
- ui/TvPlayerScreen.kt  lazy=0 focusable=1 requester=3 requestFocus=3 key=9 back=2
- ui/TvSafe.kt  lazy=2 focusable=1 requester=0 requestFocus=0 key=3 back=0
- ui/WaazScreen.kt  lazy=2 focusable=0 requester=0 requestFocus=0 key=0 back=2

## W. drawer / side menu occurrences
### ui/HomeScreen.kt  (2 hits)
```
729:                         weight = HomeBands.NEWS,
730:                         refDp = HomeBands.NEWS_REF_DP,
731:                         screenHeightDp = screenHeightDp,
732:                     ) {
733:                         NewsTicker(
734:                             news = news,
735:                             onClick = onOpenNews,
736:                             modifier = Modifier.fillMaxSize(),
737:                         )
738:                     }
739:                 }
740:             }
741: 
742:             if (menuOpen) {
743:                 SideMenu(
744:                     onClose = { menuOpen = false },
745:                     onOpenRoute = onOpenRoute,
746:                 )
747:             }
748: 
749:             if (searchOpen) {
750:                 SearchOverlay(
751:                     onClose = { searchOpen = false },
752:                     onOpenRoute = onOpenRoute,
753:                 )
754:             }
755: 
756:             // 0.90.x: شاشة إضافة تطبيقات الرئيسية — فوق الرئيسية وشغالة بالريموت.
757:             if (appsPickerOpen) {
```
```
1158:             text = "≡",
1159:             color = SoftWhite,
1160:             fontSize = 16.sp,
1161:             fontWeight = FontWeight.Bold,
1162:         )
1163:     }
1164: }
1165: 
1166: /**
1167:  * الدرج: عرض 240dp، صف 32dp، خط 13sp (0.38.0).
1168:  * 0.90.44: الدرج كله جوه حدود الشاشة بهوامش أمان، والقايمة مسجّلة لسكرول الريموت
1169:  * (آخر عنصر «عن التطبيق» بيبان وياخد فوكس)، ومفيش محتوى بيخرج برة.
1170:  */
1171: @Composable
1172: private fun SideMenu(onClose: () -> Unit, onOpenRoute: (String) -> Unit) {
1173:     val focusRequester = remember { FocusRequester() }
1174:     val listState = rememberLazyListState()
1175:     rememberTvListFocus(listState)
1176:     LaunchedEffect(Unit) {
1177:         runCatching { listState.scrollToItem(0) }
1178:         delay(60)
1179:         runCatching { focusRequester.requestFocus() }
1180:     }
1181:     val safe = HomeMetrics.SAFE_INSET_DP.dp
1182: 
1183:     Box(
1184:         modifier = Modifier
1185:             .fillMaxSize()
1186:             .clipToBounds(),
```

## X. back / key handling in navigation files
### MainActivity.kt (1237 lines)
```
8: import android.view.ViewGroup
9: import android.widget.Toast
10: import android.view.WindowManager
11: import android.content.Intent
12: import android.os.Bundle
13: import androidx.activity.ComponentActivity
14: import androidx.activity.compose.BackHandler
15: import androidx.activity.compose.setContent
16: import androidx.compose.animation.AnimatedContent
17: import androidx.compose.animation.core.tween
18: import androidx.core.view.WindowCompat
19: import androidx.core.view.WindowInsetsCompat
20: import androidx.core.view.WindowInsetsControllerCompat
21: import androidx.compose.animation.fadeIn
22: import androidx.compose.animation.fadeOut
23: import androidx.compose.animation.slideInHorizontally
24: import androidx.compose.animation.slideOutHorizontally
25: import androidx.compose.animation.togetherWith
26: import androidx.compose.foundation.background
```
```
533:             }
534:         }
535:     }
536: 
537:     /**
538:      * 0.58.0: زرار الرجوع على ريموت التلفزيون.
539:      * على أجهزة Android TV ومع الشاشة الكاملة (immersive) حدث KEYCODE_BACK
540:      * كان بيتبلع أو بيقفل التطبيق على طول. هنا بنمسك الحدث بنفسنا (down وup)
541:      * قبل أي حاجة تانية وبنوديه لـOnBackPressedDispatcher، فالشاشة اللي فوق
542:      * (BackHandler) بترد عليه زي ما هو مكتوب لها بالظبط.
543:      */
544:     private var composeRoot: View? = null
545: 
546:     /** 0.90.24: بعض أجهزة التلفزيون بتشتغل في touch mode فالفوكس على Compose كان بيضيع. */
547:     private fun attachComposeFocus() {
548:         window.decorView.post {
549:             val compose = findComposeView(window.decorView) ?: return@post
550:             composeRoot = compose
551:             runCatching {
```
```
536: 
537:     /**
538:      * 0.58.0: زرار الرجوع على ريموت التلفزيون.
539:      * على أجهزة Android TV ومع الشاشة الكاملة (immersive) حدث KEYCODE_BACK
540:      * كان بيتبلع أو بيقفل التطبيق على طول. هنا بنمسك الحدث بنفسنا (down وup)
541:      * قبل أي حاجة تانية وبنوديه لـOnBackPressedDispatcher، فالشاشة اللي فوق
542:      * (BackHandler) بترد عليه زي ما هو مكتوب لها بالظبط.
543:      */
544:     private var composeRoot: View? = null
545: 
546:     /** 0.90.24: بعض أجهزة التلفزيون بتشتغل في touch mode فالفوكس على Compose كان بيضيع. */
547:     private fun attachComposeFocus() {
548:         window.decorView.post {
549:             val compose = findComposeView(window.decorView) ?: return@post
550:             composeRoot = compose
551:             runCatching {
552:                 compose.isFocusable = true
553:                 compose.isFocusableInTouchMode = true
554:                 compose.requestFocus()
```
```
576:         KeyEvent.KEYCODE_NUMPAD_ENTER,
577:         KeyEvent.KEYCODE_PAGE_UP,
578:         KeyEvent.KEYCODE_PAGE_DOWN -> true
579:         else -> false
580:     }
581: 
582:     override fun dispatchKeyEvent(event: KeyEvent): Boolean {
583:         if (event.keyCode == KeyEvent.KEYCODE_BACK) {
584:             if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
585:                 onBackPressedDispatcher.onBackPressed()
586:             }
587:             return true
588:         }
589:         // 0.90.24: أسهم الريموت تتوصّل مباشرة لـCompose حتى لو الفوكس على الـDecorView.
590:         if (isRemoteNavKey(event.keyCode)) {
591:             val compose = composeRoot ?: findComposeView(window.decorView)?.also { composeRoot = it }
592:             if (compose != null) {
593:                 if (!compose.isFocused) runCatching { compose.requestFocus() }
594:                 runCatching { compose.dispatchKeyEvent(event) }
```
```
577:         KeyEvent.KEYCODE_PAGE_UP,
578:         KeyEvent.KEYCODE_PAGE_DOWN -> true
579:         else -> false
580:     }
581: 
582:     override fun dispatchKeyEvent(event: KeyEvent): Boolean {
583:         if (event.keyCode == KeyEvent.KEYCODE_BACK) {
584:             if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
585:                 onBackPressedDispatcher.onBackPressed()
586:             }
587:             return true
588:         }
589:         // 0.90.24: أسهم الريموت تتوصّل مباشرة لـCompose حتى لو الفوكس على الـDecorView.
590:         if (isRemoteNavKey(event.keyCode)) {
591:             val compose = composeRoot ?: findComposeView(window.decorView)?.also { composeRoot = it }
592:             if (compose != null) {
593:                 if (!compose.isFocused) runCatching { compose.requestFocus() }
594:                 runCatching { compose.dispatchKeyEvent(event) }
595:                 return true
```
```
579:         else -> false
580:     }
581: 
582:     override fun dispatchKeyEvent(event: KeyEvent): Boolean {
583:         if (event.keyCode == KeyEvent.KEYCODE_BACK) {
584:             if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
585:                 onBackPressedDispatcher.onBackPressed()
586:             }
587:             return true
588:         }
589:         // 0.90.24: أسهم الريموت تتوصّل مباشرة لـCompose حتى لو الفوكس على الـDecorView.
590:         if (isRemoteNavKey(event.keyCode)) {
591:             val compose = composeRoot ?: findComposeView(window.decorView)?.also { composeRoot = it }
592:             if (compose != null) {
593:                 if (!compose.isFocused) runCatching { compose.requestFocus() }
594:                 runCatching { compose.dispatchKeyEvent(event) }
595:                 return true
596:             }
597:         }
```
```
588:         }
589:         // 0.90.24: أسهم الريموت تتوصّل مباشرة لـCompose حتى لو الفوكس على الـDecorView.
590:         if (isRemoteNavKey(event.keyCode)) {
591:             val compose = composeRoot ?: findComposeView(window.decorView)?.also { composeRoot = it }
592:             if (compose != null) {
593:                 if (!compose.isFocused) runCatching { compose.requestFocus() }
594:                 runCatching { compose.dispatchKeyEvent(event) }
595:                 return true
596:             }
597:         }
598:         return super.dispatchKeyEvent(event)
599:     }
600: 
601:     override fun onNewIntent(intent: Intent) {
602:         super.onNewIntent(intent)
603:         setIntent(intent)
604:         readNotificationIntent(intent)
605:     }
606: 
```
```
592:             if (compose != null) {
593:                 if (!compose.isFocused) runCatching { compose.requestFocus() }
594:                 runCatching { compose.dispatchKeyEvent(event) }
595:                 return true
596:             }
597:         }
598:         return super.dispatchKeyEvent(event)
599:     }
600: 
601:     override fun onNewIntent(intent: Intent) {
602:         super.onNewIntent(intent)
603:         setIntent(intent)
604:         readNotificationIntent(intent)
605:     }
606: 
607:     /** لو التطبيق اتفتح من إشعار مباراة، بنسجّل مفتاحها وبنتنقل لصفحة التفاصيل. */
608:     private fun readNotificationIntent(intent: Intent?) {
609:         val key = intent?.getStringExtra(SaqoulaNotifications.EXTRA_MATCH_KEY)
610:         if (!key.isNullOrBlank()) PendingNavigation.matchKey = key
```
```
852:             pushScreen(target)
853:         }
854:     }
855: 
856:     // انتقال ناعم بين الشاشات: fade + slide 220ms (صفر لما الحركة متقفلة من الإعدادات أو النظام).
857:     // 0.58.0: زرار الرجوع — مسار واحد بيغطي كل الشاشات بنفس هدف onBack بتاع كل
858:     // واحدة منها (والشاشات اللي عندها BackHandler خاص بيها بتاخد الأولوية وبتشتغل
859:     // زي ما هي). على الرئيسية مفيش خروج فجائي: رسالة «اضغط رجوع تاني للخروج»،
860:     // والخروج بضغطة تانية خلال ثانيتين.
861:     val backStamp = remember { longArrayOf(0L) }
862:     // 0.90.16: رجوع واحد = خطوة واحدة بس في شريط الرجوع. مفيش قفز للرئيسية.
863:     val goBack: () -> Unit = {
864:         if (screenStack.size > 1) {
865:             backStamp[0] = 0L
866:             val leaving = screenStack.lastOrNull()
867:             if (leaving is Screen.Player) PlayerLaunch.active = null
868:             screenStack = screenStack.dropLast(1)
869:         } else {
870:             val now = System.currentTimeMillis()
```
```
886:     val closePlayer: () -> Unit = {
887:         PlayerLaunch.active = null
888:         if (screenStack.lastOrNull() is Screen.Player) {
889:             screenStack = screenStack.dropLast(1)
890:         }
891:     }
892:     BackHandler { goBack() }
893: 
894:     val navEntry = NavEntry(
895:         index = screenStack.lastIndex,
896:         screen = screenStack.lastOrNull() ?: Screen.Home,
897:     )
898:     // 0.90.24: أول فوكس في كل شاشة + أسهم فوق/تحت تحرّك الفوكس أو تسكرول القايمة.
899:     val focusManager = LocalFocusManager.current
900:     val rootFocus = remember { FocusRequester() }
901:     LaunchedEffect(navEntry) {
902:         delay(90L)
903:         runCatching { rootFocus.requestFocus() }
904:         delay(40L)
```

### ui/TvNavigation.kt (143 lines)

### ui/ScrollHideHeader.kt (146 lines)

### ui/Controls.kt (78 lines)

