# Peek A1
version: 126, 0.90.2

## ChannelsScreen.kt (832 lines, 29545 bytes)
  5: import androidx.compose.ui.draw.clipToBounds
  7: import androidx.compose.ui.zIndex
  99: private val ChannelsHeaderHeight = 46.dp
  196: .zIndex(1f)
  197: .clipToBounds()
  227: .zIndex(1f)
  228: .clipToBounds()
  284: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  285: contentPadding = PaddingValues(top = 0.dp),
  655: modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clipToBounds(),
## FavoritesScreen.kt (634 lines, 23568 bytes)
  27: import androidx.compose.ui.draw.clipToBounds
  34: import androidx.compose.ui.zIndex
  103: .zIndex(1f)
  104: .clipToBounds()
  144: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  145: contentPadding = PaddingValues(bottom = SaqoulaSpace.S8),
## SettingsScreen.kt (1300 lines, 50205 bytes)
  7: import androidx.compose.ui.draw.clipToBounds
  9: import androidx.compose.ui.zIndex
  145: .zIndex(1f)
  146: .clipToBounds()
  174: modifier = Modifier.weight(0.62f).fillMaxHeight().clipToBounds(),
  175: contentPadding = PaddingValues(top = 0.dp),
  191: modifier = Modifier.weight(1.45f).fillMaxHeight().clipToBounds(),
  192: contentPadding = PaddingValues(top = 0.dp),
## MatchDetailsScreen.kt (749 lines, 27956 bytes)
  3: import androidx.compose.ui.draw.clipToBounds
  5: import androidx.compose.ui.zIndex
  137: .zIndex(1f)
  138: .clipToBounds()
## MatchesScreen.kt (1325 lines, 50463 bytes)
  33: import androidx.compose.ui.zIndex
  35: import androidx.compose.ui.draw.clipToBounds
  82: private val MatchHeaderHeight = 40.dp
  83: private val HeaderBackSize = 28.dp
  84: private val HeaderDateSize = 10.sp
  85: private val HeaderCountSize = 10.sp
  300: // والتبويبات باند صلب فوق القايمة (zIndex 1f) والقايمة نفسها مقصوصة
  301: // (clipToBounds)، فمفيش كارت بيعدي من تحتهم.
  306: .zIndex(1f)
  431: .clipToBounds()
  490: modifier = Modifier.fillMaxSize().clipToBounds(),
  493: contentPadding = PaddingValues(top = 0.dp, bottom = SaqoulaSpace.S4),
  500: is MatchListRow.Day -> DayHeader(row.title, row.count)
  502: is MatchListRow.Group -> GroupHeader(row.title, row.count)
  ... +2
## TopScorersScreen.kt (506 lines, 18853 bytes)
  32: import androidx.compose.ui.draw.clipToBounds
  45: import androidx.compose.ui.zIndex
  72: *  2) الهيدر والتبويبات فوق خالص بـ zIndex(1f) وخلفية صلبة (DeepNavy)، والقايمة
  73: *     تحتها بـ clipToBounds و contentPadding top = ارتفاع الهيدر + التبويبات +
  88: private val HeaderHeight = 46.dp
  89: private val ColumnHeaderHeight = 22.dp
  166: .clipToBounds(),
  167: contentPadding = PaddingValues(top = TopInset, bottom = SaqoulaSpace.S4),
  199: // ------------- الهيدر فوق خالص: خلفية صلبة و zIndex(1f) -------------
  203: .zIndex(1f)
  206: ScorersHeader(
  257: private fun ScorersHeader(
## GoalsAssistsScreen.kt (486 lines, 18085 bytes)
  5: import androidx.compose.ui.zIndex
  36: import androidx.compose.ui.draw.clipToBounds
  72: * - منطقة الجدول في Box بـclipToBounds وخلفية معتمة، والجدول LazyColumn بـweight(1f).
  172: ScreenHeader(
  209: .clipToBounds()
  220: TableHeader(columns = columns)
  225: .clipToBounds(),
  226: contentPadding = PaddingValues(top = 0.dp),
  243: private fun ScreenHeader(onBack: () -> Unit, onRefresh: () -> Unit) {
  248: .zIndex(1f)
  249: .clipToBounds()
  307: .zIndex(1f)
  308: .clipToBounds()
  354: private fun TableHeader(columns: List<StatColumn>) {
## TeamScreen.kt (433 lines, 16422 bytes)
  7: import androidx.compose.ui.draw.clipToBounds
  9: import androidx.compose.ui.zIndex
  161: .zIndex(1f)
  162: .clipToBounds()
  220: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  221: contentPadding = PaddingValues(top = 0.dp),
## IptvScreen.kt (1273 lines, 54098 bytes)
  5: import androidx.compose.ui.draw.clipToBounds
  7: import androidx.compose.ui.zIndex
  772: .zIndex(1f)
  773: .clipToBounds()
  857: LazyColumn(modifier = Modifier.fillMaxSize().clipToBounds()) {
  927: modifier = Modifier.fillMaxWidth().fillMaxHeight().clipToBounds(),
## IptvPlaylistsScreen.kt (971 lines, 34796 bytes)
  7: import androidx.compose.ui.draw.clipToBounds
  9: import androidx.compose.ui.zIndex
  152: .zIndex(1f)
  153: .clipToBounds()
  262: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  263: contentPadding = PaddingValues(top = 0.dp),
  935: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  936: contentPadding = PaddingValues(top = 0.dp),
## PlatformsScreen.kt (299 lines, 11116 bytes)
  7: import androidx.compose.ui.draw.clipToBounds
  9: import androidx.compose.ui.zIndex
  86: .zIndex(1f)
  87: .clipToBounds()
  118: modifier = Modifier.fillMaxWidth().weight(1f).clipToBounds(),
  119: contentPadding = PaddingValues(top = 0.dp),

## RecitersScreen.kt: lines=341 bangs=0 jsonreads=1
  j 82: prefs.getInt(KEY_LAST_SURAH, -1)
## QuranScreen.kt: lines=501 bangs=0 jsonreads=1
  j 99: var lastPickedSurah by remember { mutableStateOf(prefs?.getInt(KEY_LAST_SURAH, -1) ?: -1) }
## MushafScreen.kt: lines=989 bangs=0 jsonreads=5
  j 412: var fontId by remember { mutableStateOf(prefs.getString("font", "amiri_quran") ?: "amiri_quran") }
  j 414: var fontSize by remember { mutableIntStateOf(prefs.getInt("font_size", 30).coerceIn(18, 60)) }
  j 417: val saved = prefs.getInt(KEY_LAST_SURAH, -1)
  j 420: val savedAyah = remember(surahs) { prefs.getInt(KEY_LAST_AYAH, 1).coerceAtLeast(1) }
  j 537: val saved = prefs.getInt("ayah_$id", 1).coerceAtLeast(1)
## MainActivity.kt: lines=938 bangs=0 jsonreads=0
## TvPlayerScreen.kt: lines=1766 bangs=0 jsonreads=0

routes: AboutScreen AllAppsScreen ArticleScreen AthkarScreen AudioPlayerScreen ChannelsScreen DiagnosticsScreen FavoritesScreen FixtureDetailsScreen GoalsAssistsScreen HomeScreen HomeSetupScreen IbtihalatScreen IptvScreen MatchChannelsScreen MatchDetailsScreen MatchesScreen MediaScreen NewsScreen PlatformsScreen QuranScreen RadioScreen RecitersScreen SettingsScreen StandingsScreen TeamScreen TopScorersScreen TvPlayerScreen WaazScreen WeatherDetailScreen
has IptvQr: False

ui counts: {"TextOverflow.Ellipsis": 245, "لم يُعلن": 6, "ShrinkText": 12}

## data files
- docs/data/.translate_cache.json (578768 bytes)
- docs/data/arab_sites_proof.json (5512 bytes)
- docs/data/assists_cache.json (69394 bytes)
- docs/data/assists_report.json (5918 bytes)
- docs/data/audio_health.json (2547 bytes)
- docs/data/browser_detail_sites_cache.json (63752 bytes)
- docs/data/browser_detail_sites_report.json (42043 bytes)
- docs/data/browser_sports_cache.json (34284 bytes)
- docs/data/browser_sports_details_report.json (13303 bytes)
- docs/data/browser_sports_sites.json (3354 bytes)
- docs/data/browser_sports_ticks_report.json (1692 bytes)
- docs/data/channels.json (753872 bytes)
- docs/data/channels_cache.json (19597 bytes)
- docs/data/channels_catalog_report.json (16238 bytes)
- docs/data/channels_fill_report.json (464 bytes)
- docs/data/channels_from_sources.json (72 bytes)
- docs/data/channels_index.json (602331 bytes)
- docs/data/channels_merge_report.json (35955 bytes)
- docs/data/channels_report.json (334 bytes)
- docs/data/channels_telegram.json (49334 bytes)
- docs/data/channels_ui.json (108301 bytes)
- docs/data/cleanup_report.json (2350 bytes)
- docs/data/clubs.json (76664 bytes)
- docs/data/commentators.json (29638 bytes)
- docs/data/commentators_cache.json (373573 bytes)
- docs/data/commentators_report.json (2333 bytes)
- docs/data/crests_worker.json (59843 bytes)
- docs/data/espn.json (645 bytes)
- docs/data/espn_lineups_report.json (243 bytes)
- docs/data/espn_report.json (11225 bytes)
- docs/data/espn_standings.json (60045 bytes)
- docs/data/fixtures.json (314334 bytes)
- docs/data/fixtures_report.json (1897 bytes)
- docs/data/fixtures_upcoming.json (201966 bytes)
- docs/data/football_sources.json (725547 bytes)
- docs/data/football_sources_extracted.json (510833 bytes)
- docs/data/football_sources_report.json (2218 bytes)
- docs/data/fotmob_report.json (25845 bytes)
- docs/data/game_details.json (644862 bytes)
- docs/data/game_details_report.json (32976 bytes)
- docs/data/gaps_report.json (4276 bytes)
- docs/data/goal_alternatives_report.json (970 bytes)
- docs/data/goal_clips.json (447318 bytes)
- docs/data/goal_clips_by_match.json (385919 bytes)
- docs/data/goals_telegram.json (149407 bytes)
- docs/data/goals_x.json (166 bytes)
- docs/data/h2h.json (127274 bytes)
- docs/data/lineups.json (801263 bytes)
- docs/data/lineups_report.json (1526 bytes)
- docs/data/lineups_telegram.json (5473 bytes)
- docs/data/live_ticks.json (146 bytes)
- docs/data/livefeed_channels.json (14588 bytes)
- docs/data/livefeed_channels_report.json (4623 bytes)
- docs/data/livefeed_report.json (1198 bytes)
- docs/data/match_center.json (1230726 bytes)
- docs/data/match_details.json (106 bytes)
- docs/data/match_enrich_report.json (3336 bytes)
- docs/data/match_previews.json (96033 bytes)
- docs/data/match_previews_report.json (358 bytes)
- docs/data/match_stats.json (97851 bytes)
- docs/data/match_stats_report.json (629 bytes)
- docs/data/matches.json (1988 bytes)
- docs/data/meta.json (89 bytes)
- docs/data/names_report.json (7033 bytes)
- docs/data/news.json (1454655 bytes)
- docs/data/news_by_team.json (321102 bytes)
- docs/data/news_report.json (5322 bytes)
- docs/data/news_telegram.json (419540 bytes)
- docs/data/news_x.json (37577 bytes)
- docs/data/officials.json (52422 bytes)
- docs/data/officials_report.json (4136 bytes)
- docs/data/player_images.json (28140 bytes)
- docs/data/player_names_ar.json (333899 bytes)
- docs/data/player_stats.json (112865 bytes)
- docs/data/players_rich.json (775597 bytes)
- docs/data/prayer_times.json (432 bytes)
- docs/data/prayer_times_backup.json (21590 bytes)
- docs/data/radios.json (18634 bytes)
- docs/data/reciters.json (61557 bytes)
- docs/data/religious_filter_report.json (1183 bytes)
- docs/data/restore_1218_report.json (1920 bytes)
- docs/data/results_details.json (415323 bytes)
- docs/data/results_index.json (4472 bytes)
- docs/data/results_recent.json (366270 bytes)
- docs/data/scorer_stats_overrides.json (1003 bytes)
- docs/data/scorers_11.json (8653 bytes)
- docs/data/scorers_17.json (9002 bytes)
- docs/data/scorers_25.json (9271 bytes)
- docs/data/scorers_35.json (9081 bytes)
- docs/data/scorers_5096.json (9161 bytes)
- docs/data/scorers_5452.json (8438 bytes)
- docs/data/scorers_552.json (8553 bytes)
- docs/data/scorers_565.json (8245 bytes)
- docs/data/scorers_568.json (8557 bytes)
- docs/data/scorers_572.json (8967 bytes)
- docs/data/scorers_573.json (8980 bytes)
- docs/data/scorers_588.json (8721 bytes)
- docs/data/scorers_5930.json (8870 bytes)
- docs/data/scorers_6196.json (8441 bytes)
- docs/data/scorers_623.json (9196 bytes)
- docs/data/scorers_624.json (9412 bytes)
- docs/data/scorers_627.json (9243 bytes)
- docs/data/scorers_649.json (9288 bytes)
- docs/data/scorers_7.json (8671 bytes)
- docs/data/scorers_7016.json (8959 bytes)
- docs/data/scorers_7685.json (8724 bytes)
- docs/data/scorers_7808.json (8952 bytes)
- docs/data/scorers_ahly.json (8143 bytes)
- docs/data/scorers_index.json (6663 bytes)
- docs/data/scorers_madrid.json (8199 bytes)
- docs/data/scorers_report.json (11084 bytes)
- docs/data/scorers_rotation.json (146 bytes)
- docs/data/scorers_united.json (8245 bytes)
- docs/data/sources.json (38397 bytes)
- docs/data/squads.json (537030 bytes)
- docs/data/standings.json (646353 bytes)
- docs/data/standings_enrich_report.json (596 bytes)
- docs/data/standings_groups.json (16587 bytes)
- docs/data/standings_groups_report.json (458 bytes)
- docs/data/standings_report.json (15228 bytes)
- docs/data/stats_report.json (2085 bytes)
- docs/data/team_ahly.json (12300 bytes)
- docs/data/team_blocks.json (102 bytes)
- docs/data/team_form.json (2420782 bytes)
- docs/data/team_history_cache.json (227429 bytes)
- docs/data/team_madrid.json (14482 bytes)
- docs/data/team_names_extra.json (158 bytes)
- docs/data/team_rich_cache.json (5069287 bytes)
- docs/data/team_united.json (12730 bytes)
- docs/data/teams_rich.json (1066906 bytes)
- docs/data/teams_rich_report.json (4899 bytes)
- docs/data/telegram_goal_folder.json (3516 bytes)
- docs/data/telegram_matches.json (28383 bytes)
- docs/data/telegram_report.json (14625 bytes)
- docs/data/telegram_sources.json (6521 bytes)
- docs/data/telegram_userbot_goals.json (514820 bytes)
- docs/data/translation_report.json (2481 bytes)
- docs/data/twitter_sources.json (2180 bytes)
- docs/data/waaz.json (275119 bytes)
- docs/data/weather.json (651 bytes)
- docs/data/worker_report.json (11223 bytes)
- docs/data/worker_standings_cache.json (1173165 bytes)
- docs/data/x_report.json (10190 bytes)
- docs/data/x_summaries.json (73 bytes)
- app/src/main/assets/athkar.json (143740 bytes)
- app/src/main/assets/ebtihalat.json (3716 bytes)
- app/src/main/assets/ibtihalat.json (7333 bytes)
- app/src/main/assets/matches.json (1025 bytes)
- app/src/main/assets/news.json (167 bytes)
- app/src/main/assets/platforms.json (4198 bytes)
- app/src/main/assets/player_names_ar.json (3641266 bytes)
- app/src/main/assets/prayer_times.json (380 bytes)
- app/src/main/assets/suwar.json (8751 bytes)
- app/src/main/assets/verses.json (1370434 bytes)
- app/src/main/assets/weather.json (464 bytes)
- app/src/main/assets/xtream_seed.json (687 bytes)

fixtures=75 {"channels": 75, "commentator": 5, "stadium": 0, "referee": 29, "summary_url": 0, "goals": 0}
fixture keys: game_id, competition, competition_ar, country_ar, home, away, home_ar, away_ar, kickoff, status, home_score, away_score, channel, venue, venue_ar, referee, referee_ar, lineups_available, goals, lineups_365, lineup_source, channel_ar, satellites_worker, channels, satellites, channels_updated_at

docs/data/goal_clips.json: dict 5 keys ['updated_at', 'window_hours', 'note', 'count', 'items']
docs/data/match_center.json: dict 8 keys ['schema', 'generated_utc', 'note', 'updated_at', 'matches', 'last_read_at', 'built_at', 'overlay']
docs/data/channels.json: dict 7 keys ['schema', 'generated_at_utc', 'source', 'note', 'counts', 'satellites', 'channels']

tv FullScreen: 0
tv fullscreen: 3
tv setDecorFitsSystemWindows: 1
tv FLAG_FULLSCREEN: 0
tv pointerInput: 2
tv clickable: 3
tv controlsVisible: 0
tv showControls: 0
