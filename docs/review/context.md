# context dump
- versionName: 0.90.50 code: 174
- files: 142

## B first/single/last
### MainActivity.kt:400
```
   390:         else -> null
   391:     }
   392: }
   393: 
   394: /** 0.90.16: شريط الرجوع بيتحفظ كامل — كل شاشة في سطر لوحدها عشان يرجع بنفس الترتيب. */
   395: private val screenStackSaver = listSaver<List<Screen>, String>(
   396:     save = { stack -> stack.map { encodeScreen(it) } },
   397:     restore = { saved ->
   398:         saved.mapNotNull { decodeScreen(it) }
   399:             .ifEmpty { listOf(Screen.Home) }
>> 400:             .let { if (it.first() is Screen.Home) it else listOf(Screen.Home) + it }
   401:     },
   402: )
   403: 
   404: /** 0.90.16: مدخل في شريط الرجوع — مكان الشاشة + الشاشة نفسها. */
   405: private data class NavEntry(val index: Int, val screen: Screen)
   406: 
   407: /** 0.89.1: مفتاح ثابت لكل شاشة عشان SaveableStateProvider يحفظ السكرول والفلتر ويرجعهم. */
   408: private fun screenStateKey(screen: Screen): String = when (screen) {
   409:     is Screen.Home -> "home"
   410:     is Screen.Matches -> "matches"
```
### data/ChannelIptvBridge.kt:169
```
   159:                     }
   160:                     if (seeds >= 2) break
   161:                 }
   162:             }
   163: 
   164:             if (scores.isEmpty()) {
   165:                 return@withContext ChannelMatch.Missing(emptyList())
   166:             }
   167: 
   168:             val ordered = scores.entries.sortedByDescending { it.value }
>> 169:             val best = ordered.first()
   170:             val collected = LinkedHashMap<String, ChannelHit>()
   171:             var used = 0
   172:             for (entry in ordered) {
   173:                 if (used >= 3) break
   174:                 index[entry.key].orEmpty().forEach { hit ->
   175:                     if (!collected.containsKey(hit.url)) collected[hit.url] = hit
   176:                 }
   177:                 used += 1
   178:             }
   179:             val hits = ranked(collected.values)
```
### data/GoalClips.kt:369
```
   359:         }
   360:         val pool = if (sameTeamClips.isNotEmpty()) sameTeamClips else sameMinute
   361:         val byName = pool
   362:             .map { clip -> clip to playerSimilarity(clip, playerName) }
   363:             .filter { (_, score) -> score >= PLAYER_MATCH }
   364:             .maxByOrNull { (_, score) -> score }
   365:         if (byName != null) return byName.first
   366:         // 0.90.20: الأسماء في التايملاين إنجليزي والأهداف من تيليجرام عربي —
   367:         // لو فيه هدف واحد بس في نفس الدقيقة لنفس الفريق نربطه حتى لو الاسمين بلغتين.
   368:         val exactMinute = if (minute != null) pool.filter { it.minute == minute } else emptyList()
>> 369:         if (exactMinute.size == 1) return exactMinute.first()
   370:         if (pool.size == 1) return pool.first()
   371:         val nearName = pool
   372:             .map { clip -> clip to playerSimilarity(clip, playerName) }
   373:             .filter { (_, score) -> score >= 0.55 }
   374:             .maxByOrNull { (_, score) -> score }
   375:         return nearName?.first
   376:     }
   377: 
   378:     /** خبر فيه نفس لينك بوست الهدف. */
   379:     fun clipForLink(clips: List<GoalClip>, link: String?): GoalClip? {
```
### data/GoalClips.kt:370
```
   360:         val pool = if (sameTeamClips.isNotEmpty()) sameTeamClips else sameMinute
   361:         val byName = pool
   362:             .map { clip -> clip to playerSimilarity(clip, playerName) }
   363:             .filter { (_, score) -> score >= PLAYER_MATCH }
   364:             .maxByOrNull { (_, score) -> score }
   365:         if (byName != null) return byName.first
   366:         // 0.90.20: الأسماء في التايملاين إنجليزي والأهداف من تيليجرام عربي —
   367:         // لو فيه هدف واحد بس في نفس الدقيقة لنفس الفريق نربطه حتى لو الاسمين بلغتين.
   368:         val exactMinute = if (minute != null) pool.filter { it.minute == minute } else emptyList()
   369:         if (exactMinute.size == 1) return exactMinute.first()
>> 370:         if (pool.size == 1) return pool.first()
   371:         val nearName = pool
   372:             .map { clip -> clip to playerSimilarity(clip, playerName) }
   373:             .filter { (_, score) -> score >= 0.55 }
   374:             .maxByOrNull { (_, score) -> score }
   375:         return nearName?.first
   376:     }
   377: 
   378:     /** خبر فيه نفس لينك بوست الهدف. */
   379:     fun clipForLink(clips: List<GoalClip>, link: String?): GoalClip? {
   380:         val target = normalizeLink(link) ?: return null
```
### data/IptvXtream.kt:582
```
   572: 
   573:     private fun extFor(formats: Any?): String {
   574:         val values = when (formats) {
   575:             is JSONArray -> (0 until formats.length()).mapNotNull { formats.optString(it) }
   576:             is String -> listOf(formats)
   577:             else -> emptyList()
   578:         }.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
   579:         return when {
   580:             values.contains("m3u8") -> "m3u8"
   581:             values.contains("ts") -> "ts"
>> 582:             values.isNotEmpty() -> values.first()
   583:             else -> "m3u8"
   584:         }
   585:     }
   586: 
   587:     private fun pathEncode(value: String): String =
   588:         runCatching { URLEncoder.encode(value, "UTF-8").replace("+", "%20") }.getOrDefault(value)
   589: 
   590:     private class CountingInputStream(private val source: InputStream) : InputStream() {
   591:         var count: Long = 0L
   592:             private set
```
### data/IslandCore.kt:204
```
   194:         favorites: List<String>,
   195:     ): String? {
   196:         val live = ticks.filter { it.isLive }
   197:         if (live.isEmpty()) return null
   198:         val favoriteLive = live.firstOrNull { tick ->
   199:             fixtures.any { fixture ->
   200:                 fixture.gameId == tick.gameId.toString() &&
   201:                     favorites.any { team -> favoriteInFixture(team, fixture) }
   202:             }
   203:         }
>> 204:         return (favoriteLive ?: live.first()).gameId.toString()
   205:     }
   206: 
   207:     /** 0.90.29: gameId لمباراة لايف لفريق مفضل بس (الجزيرة ما بتعرضش غير المفضلة). */
   208:     fun favoriteLiveGameId(
   209:         fixtures: List<IslandFixture>,
   210:         ticks: List<LiveTick>,
   211:         favorites: List<String>,
   212:     ): String? {
   213:         val live = ticks.filter { it.isLive }
   214:         if (live.isEmpty()) return null
```
### data/IslandCore.kt:585
```
   575: 
   576:     private fun prayerAlert(
   577:         prayer: PrayerTimes?,
   578:         now: LocalDateTime,
   579:         prayerEnabled: (String) -> Boolean,
   580:     ): IslandAlert? {
   581:         val times = prayer?.times?.filterKeys { it != SUNRISE }.orEmpty()
   582:         if (times.isEmpty()) return null
   583:         val sorted = times.entries.sortedBy { it.value }
   584:         val nowTime = now.toLocalTime()
>> 585:         val next = sorted.firstOrNull { it.value.isAfter(nowTime) } ?: sorted.first()
   586:         if (!prayerEnabled(next.key)) return null
   587:         val seconds = forwardSeconds(nowTime, next.value)
   588:         val minutes = ceil(seconds / 60.0).toLong()
   589:         return when {
   590:             seconds <= 90L -> IslandAlert(
   591:                 id = "prayer_${next.key}_now",
   592:                 kind = IslandKind.PRAYER,
   593:                 priority = 8,
   594:                 title = "حان وقت ${next.key} الآن",
   595:                 detail = "الأذان · ${next.value.format(clock)}",
```
### diagnostics/Diagnostics.kt:231
```
   221:         val warn = items.count { it.state == State.WARN }
   222:         val fail = items.count { it.state == State.FAIL }
   223:         val pending = items.count { it.state == State.PENDING }
   224:         val seconds = String.format(Locale.US, "%.1f", (end - start) / 1000.0)
   225: 
   226:         return buildString {
   227:             appendLine("تقرير فحص النظام — Espi TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
   228:             appendLine("${stamp(start)} • استغرق $seconds ثانية")
   229:             appendLine("النتيجة: $ok ✅ • $warn ⚠️ • $fail ❌" + if (pending > 0) " • $pending لسه" else "")
   230:             if (slowScreens.isNotEmpty()) {
>> 231:                 val top = slowScreens.first()
   232:                 appendLine("⚠️ تنبيه أداء: أبطأ شاشة ${top.screen} وقفت ${PerfWatchdog.formatMs(top.maxMs)}")
   233:             }
   234:             appendLine()
   235:             var group = ""
   236:             items.forEach { item ->
   237:                 if (item.group != group) {
   238:                     group = item.group
   239:                     appendLine("[$group]")
   240:                 }
   241:                 appendLine("${icon(item.state)} ${item.title}: ${item.detail.ifBlank { "مش متاح" }}")
```
### ui/ChannelWatchRow.kt:190
```
   180:         if (!busy) {
   181:             busy = true
   182:             scope.launch {
   183:                 val found = runCatching {
   184:                     ChannelIptvBridge.lookup(context, name, nameEn)
   185:                 }.getOrDefault(ChannelMatch.NoSources)
   186:                 busy = false
   187:                 state = when (found) {
   188:                     is ChannelMatch.Found ->
   189:                         if (found.hits.size == 1) {
>> 190:                             WatchState.Playing(found.hits.first(), found.hits)
   191:                         } else {
   192:                             WatchState.Picker(label, found.hits)
   193:                         }
   194: 
   195:                     is ChannelMatch.Missing -> WatchState.Missing(label, found.suggestions)
   196:                     ChannelMatch.NoSources -> WatchState.Missing(label, emptyList())
   197:                 }
   198:             }
   199:         }
   200:     }
```
### ui/ChannelsScreen.kt:174
```
   164:         if (busyId == null) {
   165:             busyId = channel.id
   166:             scope.launch {
   167:                 val result = runCatching {
   168:                     ChannelIptvBridge.lookup(context, channel.name, channel.nameEn)
   169:                 }.getOrDefault(ChannelMatch.NoSources)
   170:                 busyId = null
   171:                 panel = when (result) {
   172:                     is ChannelMatch.Found -> when (result.hits.size) {
   173:                         0 -> WatchPanel.Picker(channel.name, emptyList(), true)
>> 174:                         1 -> WatchPanel.Playing(result.hits.first(), result.hits)
   175:                         else -> WatchPanel.Picker(channel.name, result.hits, false)
   176:                     }
   177: 
   178:                     is ChannelMatch.Missing ->
   179:                         WatchPanel.Picker(channel.name, result.suggestions, true)
   180: 
   181:                     ChannelMatch.NoSources ->
   182:                         WatchPanel.Picker(channel.name, emptyList(), true)
   183:                 }
   184:             }
```
### ui/HdmiSettings.kt:344
```
   334:                     columns = GridCells.Fixed(8),
   335:                     modifier = Modifier.fillMaxWidth().weight(1f),
   336:                     contentPadding = PaddingValues(bottom = 4.dp),
   337:                     horizontalArrangement = Arrangement.spacedBy(8.dp),
   338:                     verticalArrangement = Arrangement.spacedBy(8.dp),
   339:                 ) {
   340:                     gridItems(items = filtered, key = { app -> app.packageName }) { app ->
   341:                         HdmiAppTile(
   342:                             app = app,
   343:                             selected = app.packageName == current,
>> 344:                             modifier = if (app.packageName == filtered.first().packageName) {
   345:                                 Modifier.focusRequester(firstFocus)
   346:                             } else {
   347:                                 Modifier
   348:                             },
   349:                             onClick = {
   350:                                 HdmiAppsStore.set(context, input, app.packageName)
   351:                                 onPicked(app.label)
   352:                             },
   353:                         )
   354:                     }
```
### ui/HomeAppsRow.kt:512
```
   502:                     columns = GridCells.Fixed(8),
   503:                     modifier = Modifier.fillMaxWidth().weight(1f),
   504:                     contentPadding = PaddingValues(bottom = 4.dp),
   505:                     horizontalArrangement = Arrangement.spacedBy(8.dp),
   506:                     verticalArrangement = Arrangement.spacedBy(8.dp),
   507:                 ) {
   508:                     gridItems(items = filtered, key = { app -> app.packageName }) { app ->
   509:                         PickerTile(
   510:                             app = app,
   511:                             added = saved.contains(app.packageName),
>> 512:                             modifier = if (app.packageName == filtered.first().packageName) {
   513:                                 Modifier.focusRequester(firstFocus)
   514:                             } else {
   515:                                 Modifier
   516:                             },
   517:                             onClick = {
   518:                                 if (saved.contains(app.packageName)) {
   519:                                     HomeAppsStore.remove(context, app.packageName)
   520:                                 } else {
   521:                                     HomeAppsStore.add(context, app.packageName)
   522:                                 }
```
### ui/HomeScreen.kt:1226
```
   1216:             )
   1217:             LazyColumn(
   1218:                 state = listState,
   1219:                 modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
   1220:                 contentPadding = PaddingValues(bottom = 12.dp),
   1221:                 verticalArrangement = Arrangement.spacedBy(2.dp),
   1222:             ) {
   1223:                 items(items = menuItems) { item ->
   1224:                     MenuRow(
   1225:                         item = item,
>> 1226:                         modifier = if (item === menuItems.first()) {
   1227:                             Modifier.focusRequester(focusRequester)
   1228:                         } else {
   1229:                             Modifier
   1230:                         },
   1231:                         onOpen = {
   1232:                             onClose()
   1233:                             item.route?.let(onOpenRoute)
   1234:                         },
   1235:                     )
   1236:                 }
```
### ui/IptvPlaylistsScreen.kt:296
```
   286:                             onTest = { onTest(source) },
   287:                             onDelete = { onDelete(source) },
   288:                         )
   289:                     }
   290:                 }
   291:                 if (lists.isNotEmpty()) {
   292:                     item(key = "lists-title") {
   293:                         SectionTitle("قوايم M3U — ${lists.size}")
   294:                     }
   295:                     val chunks = lists.chunked(2)
>> 296:                     items(items = chunks, key = { chunk -> "m3u:" + chunk.first().id }) { chunk ->
   297:                         Row(
   298:                             modifier = Modifier.fillMaxWidth(),
   299:                             horizontalArrangement = Arrangement.spacedBy(6.dp),
   300:                         ) {
   301:                             chunk.forEach { source ->
   302:                                 SourceCard(
   303:                                     source = source,
   304:                                     busy = busyId == source.id,
   305:                                     modifier = Modifier.weight(1f),
   306:                                     onOpen = { onOpen(source) },
```
### ui/MatchDetailsScreen.kt:106
```
   96:         val loadedScorers = mutableMapOf<String, ScorersTable>()
   97:         for (clubId in clubIds) {
   98:             RemoteData.teamProfile(clubId)?.let { loadedProfiles[clubId] = it }
   99:             RemoteData.scorers(clubId)?.let { loadedScorers[clubId] = it }
   100:         }
   101:         profiles = loadedProfiles
   102:         scorers = loadedScorers
   103:     }
   104: 
   105:     val arabicNames = remember(matches) {
>> 106:         matches.groupBy { it.clubId }.mapValues { entry -> entry.value.first().clubName }
   107:     }
   108:     val homeClubId = remember(match.home, match.homeNameAr, profiles, arabicNames) {
   109:         clubIdOf(match.home, match.homeNameAr, profiles, arabicNames)
   110:     }
   111:     val awayClubId = remember(match.away, match.awayNameAr, profiles, arabicNames) {
   112:         clubIdOf(match.away, match.awayNameAr, profiles, arabicNames)
   113:     }
   114:     val homeProfile = homeClubId?.let { profiles[it] }
   115:     val awayProfile = awayClubId?.let { profiles[it] }
   116:     val scorersTable = scorers[match.clubId] ?: scorers.values.firstOrNull()
```
### ui/PitchLineup.kt:412
```
   402: 
   403: /**
   404:  * صفوف الخطة من أول حارس المرمى لآخر خط هجوم + اسم الخطة المعروض.
   405:  * الترتيب بيعتمد على الخطة (4-3-3 …) ومركز كل لاعب ودوره/خطه من المصدر،
   406:  * ولو الخطة ناقصة بتتستنتج من عدد المدافعين والوسط والمهاجمين (GK=1, DEF, MID, FWD).
   407:  */
   408: private fun buildPitchPlan(players: List<LineupPlayer>, formation: String?): PitchPlan {
   409:     val starters = players.take(11)
   410:     if (starters.isEmpty()) return PitchPlan(null, emptyList())
   411:     val keeperIndex = starters.indexOfFirst { zoneOf(it) == 0 }
>> 412:     val keeper = starters.getOrNull(keeperIndex) ?: starters.first()
   413:     val keeperPos = if (keeperIndex >= 0) keeperIndex else 0
   414:     val outfield = starters.filterIndexed { index, _ -> index != keeperPos }
   415:     if (outfield.isEmpty()) return PitchPlan("1", listOf(listOf(keeper)))
   416: 
   417:     val zones = outfield.map { zoneOf(it) }
   418:     val defs = outfield.filterIndexed { index, _ -> zones[index] == 1 }.sortedBy { sideOf(it) }
   419:     val fwds = outfield.filterIndexed { index, _ -> zones[index] == 3 }.sortedBy { sideOf(it) }
   420:     val mids = outfield.filterIndexed { index, _ -> zones[index] != 1 && zones[index] != 3 }
   421:         .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
   422:     val allUnknown = defs.isEmpty() && fwds.isEmpty()
```
### ui/PitchLineup.kt:446
```
   436:     }
   437:     val planLabel = counts.joinToString("-")
   438: 
   439:     if (counts.size <= 1) {
   440:         val row = (defs + mids + fwds).sortedBy { sideOf(it) }
   441:         return PitchPlan(planLabel, listOf(listOf(keeper), row))
   442:     }
   443: 
   444:     val rows = MutableList(counts.size) { mutableListOf<LineupPlayer>() }
   445:     val defsLeft = defs.toMutableList()
>> 446:     val defNeed = counts.first()
   447:     while (rows[0].size < defNeed && defsLeft.isNotEmpty()) rows[0] += defsLeft.removeAt(0)
   448: 
   449:     val last = counts.size - 1
   450:     val fwdsLeft = fwds.toMutableList()
   451:     val fwdNeed = counts.last()
   452:     while (rows[last].size < fwdNeed && fwdsLeft.isNotEmpty()) rows[last] += fwdsLeft.removeAt(0)
   453: 
   454:     val middle = (mids + defsLeft + fwdsLeft)
   455:         .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
   456:     var cursor = 0
```
### ui/PitchLineup.kt:451
```
   441:         return PitchPlan(planLabel, listOf(listOf(keeper), row))
   442:     }
   443: 
   444:     val rows = MutableList(counts.size) { mutableListOf<LineupPlayer>() }
   445:     val defsLeft = defs.toMutableList()
   446:     val defNeed = counts.first()
   447:     while (rows[0].size < defNeed && defsLeft.isNotEmpty()) rows[0] += defsLeft.removeAt(0)
   448: 
   449:     val last = counts.size - 1
   450:     val fwdsLeft = fwds.toMutableList()
>> 451:     val fwdNeed = counts.last()
   452:     while (rows[last].size < fwdNeed && fwdsLeft.isNotEmpty()) rows[last] += fwdsLeft.removeAt(0)
   453: 
   454:     val middle = (mids + defsLeft + fwdsLeft)
   455:         .sortedWith(compareBy({ midDepthRank(it) }, { sideOf(it) }))
   456:     var cursor = 0
   457:     for (rowIndex in 1 until last) {
   458:         val need = counts[rowIndex]
   459:         while (rows[rowIndex].size < need && cursor < middle.size) {
   460:             rows[rowIndex] += middle[cursor]
   461:             cursor++
```
### ui/PitchLineup.kt:577
```
   567:     }
   568: }
   569: 
   570: private fun shortPlayerName(raw: String, maxChars: Int = 20): String {
   571:     val text = raw.trim().replace(Regex("\\s+"), " ")
   572:     if (text.length <= maxChars) return text
   573:     val parts = text.split(' ').filter { it.isNotBlank() }
   574:     if (parts.size >= 2) {
   575:         val lastTwo = parts.takeLast(2).joinToString(" ")
   576:         if (lastTwo.length <= maxChars) return lastTwo
>> 577:         val last = parts.last()
   578:         if (last.length <= maxChars) return last
   579:     }
   580:     return text
   581: }
   582: 
   583: private fun playerNameSize(name: String): Int = when {
   584:     name.length <= 12 -> 12
   585:     name.length <= 15 -> 11
   586:     name.length <= 18 -> 10
   587:     else -> 9
```
### ui/PitchLineup.kt:594
```
   584:     name.length <= 12 -> 12
   585:     name.length <= 15 -> 11
   586:     name.length <= 18 -> 10
   587:     else -> 9
   588: }
   589: 
   590: private fun initials(name: String): String {
   591:     val parts = name.trim().split(' ').filter { it.isNotBlank() }
   592:     return when {
   593:         parts.isEmpty() -> "؟"
>> 594:         parts.size >= 2 -> parts.first().take(1) + parts.last().take(1)
   595:         else -> parts.first().take(2)
   596:     }
   597: }
```
### ui/PitchLineup.kt:595
```
   585:     name.length <= 15 -> 11
   586:     name.length <= 18 -> 10
   587:     else -> 9
   588: }
   589: 
   590: private fun initials(name: String): String {
   591:     val parts = name.trim().split(' ').filter { it.isNotBlank() }
   592:     return when {
   593:         parts.isEmpty() -> "؟"
   594:         parts.size >= 2 -> parts.first().take(1) + parts.last().take(1)
>> 595:         else -> parts.first().take(2)
   596:     }
   597: }
```
### ui/QuranScreen.kt:105
```
   95:     val suwar: List<Surah> = remember {
   96:         runCatching { QuranRepository.suwar(context) }.getOrDefault(emptyList())
   97:     }
   98:     var lastPickedSurah by remember { mutableStateOf(prefs?.getInt(KEY_LAST_SURAH, -1) ?: -1) }
   99:     var loading by remember { mutableStateOf(reciters.isEmpty()) }
   100:     var reciterIndex by remember { mutableStateOf(0) }
   101:     var moshafIndex by remember { mutableStateOf(0) }
   102:     var surahQuery by remember { mutableStateOf("") }
   103: 
   104:     LaunchedEffect(Unit) {
>> 105:         if (reciters.isNotEmpty() && reciters.first().name.isNotEmpty()) {
   106:             loading = false
   107:             return@LaunchedEffect
   108:         }
   109:         val fresh = runCatching { RemoteData.reciters() }.getOrNull()
   110:         if (!fresh.isNullOrEmpty()) reciters = fresh
   111:         loading = false
   112:     }
   113: 
   114:     val reciter: Reciter? = reciters.getOrNull(reciterIndex) ?: reciters.firstOrNull()
   115:     val moshaf: Moshaf? = reciter?.moshafs?.getOrNull(moshafIndex) ?: reciter?.firstMoshaf
```
### ui/TvPlayerScreen.kt:351
```
   341:         kotlin.math.min(plan.size, MAX_ATTEMPTS).coerceAtLeast(1)
   342:     }
   343:     var sourceIndex by remember(url) { mutableStateOf(0) }
   344:     var tried by remember(url) { mutableStateOf<List<SourceAttempt>>(emptyList()) }
   345:     var activeUrl by remember(url) { mutableStateOf(url.trim()) }
   346:     var firstFrameMs by remember(url) { mutableStateOf(0L) }
   347:     val openedAt = remember(url) { System.currentTimeMillis() }
   348:     // 0.63.0: عدّاد التحميل بالثواني (15 ثانية رسالة، 30 ثانية رجوع تلقائي).
   349:     var loadSeconds by remember(url) { mutableStateOf(0) }
   350:     // 0.60.0: خطوة التقديم، مؤقت النوم، وقايمة/سؤال «تكمل من مكانك؟».
>> 351:     var seekStepSeconds by remember { mutableStateOf(PLAYER_SEEK_STEPS.first()) }
   352:     var seekMenuOpen by remember { mutableStateOf(false) }
   353:     var timerMenuOpen by remember { mutableStateOf(false) }
   354:     var sleepEndsAt by remember { mutableStateOf(0L) }
   355:     var sleepRemainingMs by remember { mutableStateOf(0L) }
   356:     var resumeAskMs by remember { mutableStateOf(0L) }
   357:     var resumeAsked by remember(url) { mutableStateOf(false) }
   358:     // 0.58.3: الترجمة الخارجية من وركر صاحب المشروع (بحث ← تنزيل SRT ← ربط بالميديا).
   359:     var subsOpen by remember { mutableStateOf(false) }
   360:     var subsLoading by remember { mutableStateOf(false) }
   361:     var subsMessage by remember { mutableStateOf<String?>(null) }
```
### ui/theme/Theme.kt:193
```
   183:     // 0.59.1: الافتراضي بقى IBM Plex Sans Arabic (نسخة static).
   184:     // Cairo اتشال من الاختيارات لأن الملف المتغيّر بتاعه كان بيطلّع حرف الواو «g».
   185:     const val DEFAULT_ID = "plex"
   186: 
   187:     val options: List<SaqoulaFontOption> = listOf(
   188:         SaqoulaFontOption("plex", "IBM Plex Sans Arabic", "plex_regular", "plex_bold"),
   189:         SaqoulaFontOption("amiri", "Amiri", "amiri_regular", "amiri_bold"),
   190:     )
   191: 
   192:     fun byId(id: String?): SaqoulaFontOption =
>> 193:         options.firstOrNull { it.id == id } ?: options.first()
   194: 
   195:     /**
   196:      * بيرجع رقم المورد من غير ما نكتب R.font.* — كده لو الخط مش موجود
   197:      * (البناء ما قدرش يحمّله) التطبيق يبني عادي والخيار يبقى معطّل بدل كراش.
   198:      */
   199:     fun resourceId(context: Context, name: String): Int =
   200:         runCatching { context.resources.getIdentifier(name, "font", context.packageName) }
   201:             .getOrDefault(0)
   202: 
   203:     fun isAvailable(context: Context, id: String): Boolean =
```

## A bangbang
### island/IslandOverlay.kt:111
```
   103:     /** خدمة «إمكانية الدخول» بتبني النافذة من غير إذن الرسم فوق التطبيقات. */
   104:     fun attachAsAccessibility(service: AccessibilityService) {
   105:         runCatching { service.stopService(Intent(service, IslandOverlayService::class.java)) }
   106:         attach(service, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, TAG_ACCESSIBILITY)
   107:     }
   108: 
   109:     fun attach(context: Context, type: Int, tag: String): Boolean {
   110:         if (ownerTag == tag && attached && ownerContext === context) return true
>> 111:         if (ownerTag != null) shutdown(ownerTag!!)
   112:         val app = context.applicationContext
   113:         if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
   114:             val allowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
   115:             if (!allowed) return false
   116:         }
   117:         val wm = runCatching { context.getSystemService(WindowManager::class.java) }.getOrNull()
   118:             ?: return false
   119:         ownerTag = tag
```

## M startForeground
### audio/AudioPlaybackService.kt:52
```
   40:             .build()
   41:     }
   42: 
   43:     override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
   44:         // لو حصل startForegroundService تاني والخدمة لسه مش foreground، نضمنها فورًا.
   45:         ensureForeground()
   46:         return super.onStartCommand(intent, flags, startId)
   47:     }
   48: 
   49:     private fun ensureForeground() {
   50:         if (foregroundStarted) return
   51:         ensureNotificationChannel()
>> 52:         startForeground(NOTIFICATION_ID, placeholderNotification())
   53:         foregroundStarted = true
   54:     }
   55: 
   56:     private fun ensureNotificationChannel() {
   57:         if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
   58:         val manager = getSystemService(NotificationManager::class.java) ?: return
   59:         if (manager.getNotificationChannel(CHANNEL_ID) != null) return
   60:         val channel = NotificationChannel(
   61:             CHANNEL_ID,
   62:             "تشغيل الصوت",
   63:             NotificationManager.IMPORTANCE_LOW,
   64:         ).apply {
```
### data/AudioPlayback.kt:279
```
   267:             media.setMediaItems(items, indexTarget, 0L)
   268:             media.setPlaybackParameters(PlaybackParameters(speed))
   269:             media.prepare()
   270:             media.play()
   271:         }
   272:         if (started.isFailure) fail()
   273:         ensureService(context)
   274:         tick()
   275:     }
   276: 
   277:     private fun ensureService(context: Context) {
   278:         runCatching {
>> 279:             context.startForegroundService(Intent(context, AudioPlaybackService::class.java))
   280:         }
   281:     }
   282: 
   283:     private fun ensurePlayer(context: Context): ExoPlayer {
   284:         player?.let { return it }
   285:         val media = ExoPlayer.Builder(context).build()
   286:         media.addListener(object : Player.Listener {
   287:             override fun onPlaybackStateChanged(playbackState: Int) {
   288:                 val current = state ?: return
   289:                 when (playbackState) {
   290:                     Player.STATE_BUFFERING -> state = current.copy(loading = true)
   291:                     Player.STATE_READY -> {
```
### island/IslandOverlay.kt:95
```
   83: 
   84:     /** من MainActivity/Settings: بتشغّل النافذة المناسبة للحالة الحالية. */
   85:     fun sync(context: Context) {
   86:         val app = context.applicationContext
   87:         val accessibility = runCatching { HomeLauncher.accessibilityEnabled(app) }.getOrDefault(false)
   88:         val overlay = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
   89:         if (accessibility) {
   90:             runCatching { app.stopService(Intent(app, IslandOverlayService::class.java)) }
   91:             return
   92:         }
   93:         if (overlay) {
   94:             runCatching {
>> 95:                 ContextCompat.startForegroundService(app, Intent(app, IslandOverlayService::class.java))
   96:             }
   97:         } else {
   98:             runCatching { app.stopService(Intent(app, IslandOverlayService::class.java)) }
   99:             shutdown(TAG_SERVICE)
   100:         }
   101:     }
   102: 
   103:     /** خدمة «إمكانية الدخول» بتبني النافذة من غير إذن الرسم فوق التطبيقات. */
   104:     fun attachAsAccessibility(service: AccessibilityService) {
   105:         runCatching { service.stopService(Intent(service, IslandOverlayService::class.java)) }
   106:         attach(service, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, TAG_ACCESSIBILITY)
   107:     }
```
### island/IslandOverlayService.kt:30
```
   18: 
   19: /**
   20:  * 0.90.x: خدمة أمامية صغيرة بتفتح نافذة TYPE_APPLICATION_OVERLAY
   21:  * (لما صلاحية الرسم فوق التطبيقات متاحة وخدمة إمكانية الدخول مقفولة).
   22:  */
   23: class IslandOverlayService : Service() {
   24: 
   25:     override fun onBind(intent: Intent?): IBinder? = null
   26: 
   27:     override fun onCreate() {
   28:         super.onCreate()
   29:         ensureChannel()
>> 30:         startForegroundCompat()
   31:     }
   32: 
   33:     override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
   34:         ensureChannel()
   35:         startForegroundCompat()
   36:         val app = applicationContext
   37:         val accessibility = runCatching { HomeLauncher.accessibilityEnabled(app) }.getOrDefault(false)
   38:         val allowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
   39:         if (accessibility || !allowed) {
   40:             stopSelf()
   41:             return START_NOT_STICKY
   42:         }
```
### island/IslandOverlayService.kt:35
```
   23: class IslandOverlayService : Service() {
   24: 
   25:     override fun onBind(intent: Intent?): IBinder? = null
   26: 
   27:     override fun onCreate() {
   28:         super.onCreate()
   29:         ensureChannel()
   30:         startForegroundCompat()
   31:     }
   32: 
   33:     override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
   34:         ensureChannel()
>> 35:         startForegroundCompat()
   36:         val app = applicationContext
   37:         val accessibility = runCatching { HomeLauncher.accessibilityEnabled(app) }.getOrDefault(false)
   38:         val allowed = runCatching { Settings.canDrawOverlays(app) }.getOrDefault(false)
   39:         if (accessibility || !allowed) {
   40:             stopSelf()
   41:             return START_NOT_STICKY
   42:         }
   43:         val ok = IslandOverlay.attach(
   44:             this,
   45:             WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
   46:             IslandOverlay.TAG_SERVICE,
   47:         )
```
### island/IslandOverlayService.kt:71
```
   59:         val manager = getSystemService(NotificationManager::class.java) ?: return
   60:         if (manager.getNotificationChannel(CHANNEL_ID) != null) return
   61:         val channel = NotificationChannel(
   62:             CHANNEL_ID,
   63:             "الجزيرة فوق التطبيقات",
   64:             NotificationManager.IMPORTANCE_LOW,
   65:         )
   66:         channel.description = "بتخلي الجزيرة الديناميكية تظهر فوق كل التطبيقات"
   67:         channel.setShowBadge(false)
   68:         manager.createNotificationChannel(channel)
   69:     }
   70: 
>> 71:     private fun startForegroundCompat() {
   72:         val open = PendingIntent.getActivity(
   73:             this,
   74:             0,
   75:             Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
   76:             PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
   77:         )
   78:         val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
   79:             .setSmallIcon(R.drawable.logo_mark)
   80:             .setContentTitle("Espi TV")
   81:             .setContentText("الجزيرة الديناميكية فوق التطبيقات شغالة")
   82:             .setOngoing(true)
   83:             .setPriority(NotificationCompat.PRIORITY_LOW)
```
### island/IslandOverlayService.kt:87
```
   75:             Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
   76:             PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
   77:         )
   78:         val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
   79:             .setSmallIcon(R.drawable.logo_mark)
   80:             .setContentTitle("Espi TV")
   81:             .setContentText("الجزيرة الديناميكية فوق التطبيقات شغالة")
   82:             .setOngoing(true)
   83:             .setPriority(NotificationCompat.PRIORITY_LOW)
   84:             .setContentIntent(open)
   85:             .build()
   86:         if (Build.VERSION.SDK_INT >= 34) {
>> 87:             startForeground(
   88:                 NOTIFICATION_ID,
   89:                 notification,
   90:                 ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
   91:             )
   92:         } else {
   93:             startForeground(NOTIFICATION_ID, notification)
   94:         }
   95:     }
   96: 
   97:     private companion object {
   98:         const val CHANNEL_ID = "saqoula_island_overlay"
   99:         const val NOTIFICATION_ID = 2901
```
### island/IslandOverlayService.kt:93
```
   81:             .setContentText("الجزيرة الديناميكية فوق التطبيقات شغالة")
   82:             .setOngoing(true)
   83:             .setPriority(NotificationCompat.PRIORITY_LOW)
   84:             .setContentIntent(open)
   85:             .build()
   86:         if (Build.VERSION.SDK_INT >= 34) {
   87:             startForeground(
   88:                 NOTIFICATION_ID,
   89:                 notification,
   90:                 ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
   91:             )
   92:         } else {
>> 93:             startForeground(NOTIFICATION_ID, notification)
   94:         }
   95:     }
   96: 
   97:     private companion object {
   98:         const val CHANNEL_ID = "saqoula_island_overlay"
   99:         const val NOTIFICATION_ID = 2901
   100:     }
   101: }
```

## R ellipsis
### ui/QuranRadioBar.kt:500
```
   492:         }
   493:         Text(
   494:             text = title,
   495:             color = if (focused || active) Gold else SoftWhite,
   496:             fontSize = 15.sp,
   497:             fontWeight = FontWeight.SemiBold,
   498:             maxLines = 1,
   499:             softWrap = false,
>> 500:             overflow = TextOverflow.Ellipsis,
   501:             modifier = Modifier.weight(1f),
   502:         )
   503:         if (active) {
   504:             Text(
   505:                 text = "✓",
   506:                 color = Gold,
   507:                 fontSize = 16.sp,
   508:                 fontWeight = FontWeight.Bold,
```

## X throws

## P getString(
### alerts/AlertStore.kt:64
```
   61:     }
   62: 
   63:     fun savedState(context: Context): String =
>> 64:         prefs(context).getString(KEY_PERMISSION_STATE, "").orEmpty()
   65: 
   66:     fun lastChecked(context: Context): String =
   67:         prefs(context).getString(KEY_PERMISSION_CHECKED_AT, "").orEmpty()
```
### alerts/AlertStore.kt:67
```
   64:         prefs(context).getString(KEY_PERMISSION_STATE, "").orEmpty()
   65: 
   66:     fun lastChecked(context: Context): String =
>> 67:         prefs(context).getString(KEY_PERMISSION_CHECKED_AT, "").orEmpty()
   68: }
```
### alerts/MatchAlerts.kt:77
```
   74:     }
   75: 
   76:     fun all(context: Context): List<MatchAlert> {
>> 77:         val raw = AlertStore.prefs(context).getString(KEY_LIST, null) ?: return emptyList()
   78:         val result = mutableListOf<MatchAlert>()
   79:         try {
   80:             val array = JSONArray(raw)
```
### alerts/PrayerAlerts.kt:63
```
   60:         SaqoulaNotifications.prayerNotificationId(PRAYERS.indexOf(name).coerceAtLeast(0))
   61: 
   62:     fun slots(context: Context): List<PrayerSlot> {
>> 63:         val raw = AlertStore.prefs(context).getString(KEY_SLOTS, null) ?: return emptyList()
   64:         val result = mutableListOf<PrayerSlot>()
   65:         try {
   66:             val array = JSONArray(raw)
```
### alerts/PrayerAlerts.kt:99
```
   96:     }
   97: 
   98:     fun lastSync(context: Context): String =
>> 99:         AlertStore.prefs(context).getString(KEY_LAST_SYNC, "").orEmpty()
   100: 
   101:     private fun pendingIntent(context: Context, slot: PrayerSlot) = Alarms.broadcast(
   102:         context = context,
```
### data/AppPrefs.kt:110
```
   107:             liveEnabled = prefs.getBoolean(KEY_LIVE, defaults.liveEnabled),
   108:             liveSeconds = prefs.getInt(KEY_LIVE_SECONDS, defaults.liveSeconds)
   109:                 .let { if (it in LIVE_OPTIONS) it else defaults.liveSeconds },
>> 110:             favoriteTeam = prefs.getString(KEY_FAV_TEAM, "").orEmpty(),
   111:             favoriteCompetitions = readList(prefs.getString(KEY_FAV_COMPS, null)),
   112:             matchLeadMinutes = prefs.getInt(KEY_MATCH_LEAD, defaults.matchLeadMinutes)
   113:                 .let { if (it in LEAD_OPTIONS) it else defaults.matchLeadMinutes },
```
### data/AppPrefs.kt:111
```
   108:             liveSeconds = prefs.getInt(KEY_LIVE_SECONDS, defaults.liveSeconds)
   109:                 .let { if (it in LIVE_OPTIONS) it else defaults.liveSeconds },
   110:             favoriteTeam = prefs.getString(KEY_FAV_TEAM, "").orEmpty(),
>> 111:             favoriteCompetitions = readList(prefs.getString(KEY_FAV_COMPS, null)),
   112:             matchLeadMinutes = prefs.getInt(KEY_MATCH_LEAD, defaults.matchLeadMinutes)
   113:                 .let { if (it in LEAD_OPTIONS) it else defaults.matchLeadMinutes },
   114:             newsAlerts = prefs.getBoolean(KEY_NEWS_ALERTS, defaults.newsAlerts),
```
### data/AppPrefs.kt:116
```
   113:                 .let { if (it in LEAD_OPTIONS) it else defaults.matchLeadMinutes },
   114:             newsAlerts = prefs.getBoolean(KEY_NEWS_ALERTS, defaults.newsAlerts),
   115:             alertSound = prefs.getBoolean(KEY_ALERT_SOUND, defaults.alertSound),
>> 116:             matchesFilter = prefs.getString(KEY_MATCHES_FILTER, defaults.matchesFilter)
   117:                 ?.takeIf { it in MATCHES_FILTERS } ?: defaults.matchesFilter,
   118:         )
   119:     }
```
### data/FavoritesRepository.kt:96
```
   93: 
   94:     private fun read(context: Context): List<String> {
   95:         val raw = try {
>> 96:             prefs(context).getString(KEY_TEAMS, null)
   97:         } catch (error: Exception) {
   98:             null
   99:         } ?: return DEFAULT_TEAMS
```
### data/HdmiAppsStore.kt:84
```
   81:     }
   82: 
   83:     private fun read(context: Context, key: String): String = try {
>> 84:         prefs(context).getString(key, "").orEmpty().trim()
   85:     } catch (error: Exception) {
   86:         ""
   87:     }
```
### data/HomeAppsStore.kt:65
```
   62: 
   63:     private fun read(context: Context): List<String> {
   64:         val raw = try {
>> 65:             prefs(context).getString(KEY_PACKAGES, null)
   66:         } catch (error: Exception) {
   67:             null
   68:         } ?: return emptyList()
```
### data/IptvAccounts.kt:507
```
   504:     }
   505: 
   506:     fun get(context: Context, key: String): String? = runCatching {
>> 507:         val encoded = prefs(context).getString(key, null) ?: return@runCatching null
   508:         val text = when {
   509:             encoded.startsWith(PREFIX_KS) -> decryptKeystore(encoded.removePrefix(PREFIX_KS))
   510:             encoded.startsWith(PREFIX_SW) -> decryptSoftware(context, encoded.removePrefix(PREFIX_SW))
```
### data/IptvAccounts.kt:529
```
   526:         if (!ok) {
   527:             // محاولة تانية بـapply لو commit رجّع false
   528:             runCatching { prefs(context).edit().putString(key, value).apply() }
>> 529:             return prefs(context).getString(key, null) == value
   530:         }
   531:         return true
   532:     }
```
### data/IptvAccounts.kt:555
```
   552: 
   553:     private fun softwareKey(context: Context): SecretKey {
   554:         val prefs = prefs(context)
>> 555:         val saved = prefs.getString(SW_KEY, null)
   556:         if (!saved.isNullOrBlank()) {
   557:             val bytes = Base64.decode(saved, Base64.NO_WRAP)
   558:             if (bytes.size == 32) return javax.crypto.spec.SecretKeySpec(bytes, "AES")
```
### data/IptvImport.kt:76
```
   73:             context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
   74:                 if (!cursor.moveToFirst()) return@use null
   75:                 val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
>> 76:                 if (index < 0) null else cursor.getString(index)
   77:             }
   78:         }.getOrNull()
   79:         return name?.ifBlank { null } ?: (uri.lastPathSegment ?: "ملف")
```
### data/IptvRepository.kt:602
```
   599:      */
   600:     private fun migrateLegacy(context: Context, sourceId: String): IptvSummary? {
   601:         val store = prefs(context)
>> 602:         val raw = store.getString(LEGACY_CHANNELS, null)
   603:         if (raw.isNullOrBlank()) return null
   604:         val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
   605:         if (array.length() == 0) return null
```
### data/IptvRepository.kt:677
```
   674:                 groupsArray.put(JSONObject().put("n", name).put("c", groupCounts.getOrElse(id) { 0 }))
   675:             }
   676:             val meta = JSONObject()
>> 677:                 .put("source_url", store.getString(LEGACY_URL, "").orEmpty())
   678:                 .put("total", recordCount)
   679:                 .put("capped", store.getBoolean(LEGACY_TRUNCATED, false))
   680:                 .put("built_at_ms", legacyTimeMs(context))
```
### data/IslandEngine.kt:216
```
   213:         }
   214: 
   215:         override fun weatherShownOn(date: LocalDate): Boolean =
>> 216:             prefs.getString(KEY_WEATHER_DAY, null) == date.toString()
   217: 
   218:         override fun markWeatherShown(date: LocalDate) {
   219:             prefs.edit().putString(KEY_WEATHER_DAY, date.toString()).apply()
```
### data/IslandEngine.kt:226
```
   223:     /** 0.90.15: الطقس بيظهر مرة واحدة في اليوم — بنحفظ تاريخ آخر ظهور. */
   224:     fun weatherShownOn(context: Context, date: LocalDate): Boolean =
   225:         context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
>> 226:             .getString(KEY_WEATHER_DAY, null) == date.toString()
   227: 
   228:     fun markWeatherShown(context: Context, date: LocalDate) {
   229:         context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
```
### data/MediaLibrary.kt:48
```
   45:     )
   46: 
   47:     fun savedFolder(context: Context): Uri? {
>> 48:         val raw = prefs(context).getString(KEY_FOLDER, null) ?: return null
   49:         return runCatching { Uri.parse(raw) }.getOrNull()
   50:     }
   51: 
```
### data/MediaLibrary.kt:52
```
   49:         return runCatching { Uri.parse(raw) }.getOrNull()
   50:     }
   51: 
>> 52:     fun savedName(context: Context): String? = prefs(context).getString(KEY_NAME, null)
   53: 
   54:     /**
   55:      * بياخد الإذن الدائم على المجلد ويحفظه.
```
### data/MediaLibrary.kt:119
```
   116:                 while (idColumn >= 0 && cursor.moveToNext()) {
   117:                     batch.add(
   118:                         MediaEntry(
>> 119:                             id = cursor.getString(idColumn) ?: "",
   120:                             name = if (nameColumn >= 0) cursor.getString(nameColumn) ?: "" else "",
   121:                             mime = if (mimeColumn >= 0) cursor.getString(mimeColumn) ?: "" else "",
   122:                             size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L,
```
### data/MediaLibrary.kt:120
```
   117:                     batch.add(
   118:                         MediaEntry(
   119:                             id = cursor.getString(idColumn) ?: "",
>> 120:                             name = if (nameColumn >= 0) cursor.getString(nameColumn) ?: "" else "",
   121:                             mime = if (mimeColumn >= 0) cursor.getString(mimeColumn) ?: "" else "",
   122:                             size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L,
   123:                         ),
```
### data/MediaLibrary.kt:121
```
   118:                         MediaEntry(
   119:                             id = cursor.getString(idColumn) ?: "",
   120:                             name = if (nameColumn >= 0) cursor.getString(nameColumn) ?: "" else "",
>> 121:                             mime = if (mimeColumn >= 0) cursor.getString(mimeColumn) ?: "" else "",
   122:                             size = if (sizeColumn >= 0) cursor.getLong(sizeColumn) else 0L,
   123:                         ),
   124:                     )
```
### data/MediaLibrary.kt:201
```
   198:             null
   199:         } ?: return "المجلد المختار"
   200:         return try {
>> 201:             if (cursor.moveToFirst()) cursor.getString(0) ?: "المجلد المختار" else "المجلد المختار"
   202:         } catch (error: Exception) {
   203:             "المجلد المختار"
   204:         } finally {
```
### data/PrayerSettings.kt:69
```
   66:         private set
   67: 
   68:     fun load(context: Context) {
>> 69:         val raw = prefs(context).getString(KEY_JSON, null)
   70:         if (raw.isNullOrBlank()) {
   71:             state = PrayerSettingsState()
   72:             return
```
### data/SaqoulaSettings.kt:100
```
   97:         val prefs = prefs(context)
   98:         val defaults = AppSettings()
   99:         state = AppSettings(
>> 100:             userName = prefs.getString(KEY_USER_NAME, null)?.trim()?.takeIf { it.isNotEmpty() }
   101:                 ?: defaults.userName,
   102:             cityIndex = prefs.getInt(KEY_CITY, defaults.cityIndex).coerceIn(0, PrayerCities.list.lastIndex),
   103:             motionEnabled = prefs.getBoolean(KEY_MOTION, true),
```
### data/SeedRepository.kt:132
```
   129:         val root = JSONObject(text)
   130:         val timesJson = root.getJSONObject("times")
   131:         val times = timesJson.keys().asSequence().associateWith { key ->
>> 132:             LocalTime.parse(timesJson.getString(key))
   133:         }
   134:         return PrayerTimes(city = root.optString("city"), times = times)
   135:     }
```
### data/XtreamSeed.kt:89
```
   86:         if (at <= 0L) return null
   87:         val outcomes = ArrayList<AccountOutcome>()
   88:         runCatching {
>> 89:             val array = JSONArray(prefs.getString(KEY_RESULTS, "[]") ?: "[]")
   90:             for (index in 0 until array.length()) {
   91:                 val item = array.optJSONObject(index) ?: continue
   92:                 outcomes.add(
```
### diagnostics/Diagnostics.kt:585
```
   582:         val items = mutableListOf<Item>()
   583:         val fingerprint = signatureFingerprint(context)
   584:         val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
>> 585:         val stored = prefs.getString(KEY_SIGNATURE, null)
   586:         val debug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
   587:         when {
   588:             fingerprint == null -> {
```
### ui/HomeSetupScreen.kt:127
```
   124: 
   125:     /** هل خدمة الدخول بتاعتنا مفعّلة. */
   126:     fun accessibilityEnabled(context: Context): Boolean = runCatching {
>> 127:         val enabled = Settings.Secure.getString(
   128:             context.contentResolver,
   129:             Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
   130:         ).orEmpty()
```
### ui/MushafScreen.kt:407
```
   404:     val prefs = remember { context.getSharedPreferences(MUSHAF_PREFS, Context.MODE_PRIVATE) }
   405:     val surahs = remember { runCatching { QuranRepository.mushaf(context) }.getOrDefault(emptyList()) }
   406: 
>> 407:     var fontId by remember { mutableStateOf(prefs.getString("font", "amiri_quran") ?: "amiri_quran") }
   408:     var night by remember { mutableStateOf(prefs.getBoolean("night", false)) }
   409:     var fontSize by remember { mutableIntStateOf(prefs.getInt("font_size", 30).coerceIn(18, 60)) }
   410: 
```
### ui/QuranRadioBar.kt:95
```
   92: 
   93:     fun selected(context: Context, stations: List<LiveRadioStation>): LiveRadioStation {
   94:         val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
>> 95:         val url = prefs.getString(KEY_URL, "").orEmpty()
   96:         val name = prefs.getString(KEY_NAME, "").orEmpty()
   97:         if (url.isNotBlank()) {
   98:             val live = stations.firstOrNull { it.url == url }
```
### ui/QuranRadioBar.kt:96
```
   93:     fun selected(context: Context, stations: List<LiveRadioStation>): LiveRadioStation {
   94:         val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
   95:         val url = prefs.getString(KEY_URL, "").orEmpty()
>> 96:         val name = prefs.getString(KEY_NAME, "").orEmpty()
   97:         if (url.isNotBlank()) {
   98:             val live = stations.firstOrNull { it.url == url }
   99:             if (live != null) return live
```
### ui/theme/Theme.kt:135
```
   132: 
   133:     fun load(context: Context) {
   134:         val prefs = prefs(context)
>> 135:         themeId = SaqoulaPalettes.byId(prefs.getString(KEY_THEME, null)).id
   136:         // 0.37.0: Cairo افتراضي لكل النصوص — مرة واحدة بنصفّر أي Amiri قديم.
   137:         if (!prefs.getBoolean(KEY_FONT_RESET_037, false)) {
   138:             prefs.edit()
```
### ui/theme/Theme.kt:151
```
   148:                 .putBoolean(KEY_FONT_RESET_059, true)
   149:                 .apply()
   150:         }
>> 151:         fontId = SaqoulaFonts.byId(prefs.getString(KEY_FONT, null)).id
   152:     }
   153: 
   154:     fun setTheme(context: Context, id: String) {
```

