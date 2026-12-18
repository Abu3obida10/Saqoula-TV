# Peek A3
## brand strings in ui
  MainActivity.kt:156: /** 0.84.0: «Espi TV شاشتك الرئيسية» — اللانشر وفوق التطبيقات وخدمة الدخول. */
  MainActivity.kt:697: Toast.makeText(context, "Espi TV شاشتك الرئيسية — مفيش خروج بالرجوع", Toast.LENGTH_SHORT).show()
  RemoteImage.kt:297: setRequestProperty("User-Agent", "SaqoulaTV")
  Diagnostics.kt:226: appendLine("تقرير فحص النظام — Espi TV ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
  Diagnostics.kt:642: setRequestProperty("User-Agent", "SaqoulaTV-Diagnostics")
  Updater.kt:210: connection.setRequestProperty("User-Agent", "SaqoulaTV/${BuildConfig.VERSION_NAME}")
  Updater.kt:246: connection.setRequestProperty("User-Agent", "SaqoulaTV/${BuildConfig.VERSION_NAME}")
  RemoteData.kt:365: setRequestProperty("User-Agent", "SaqoulaTV")
  PrayerScheduleApi.kt:46: setRequestProperty("User-Agent", "SaqoulaTV")
  GoalClips.kt:221: setRequestProperty("User-Agent", "SaqoulaTV")
  IptvRepository.kt:179: setRequestProperty("User-Agent", "SaqoulaTV/0.50")
  HomeFixtureDetails.kt:139: setRequestProperty("User-Agent", "SaqoulaTV")
  SettingsBackup.kt:154: json.put(KEY_APP, "Saqoula TV")
  IptvProbe.kt:43: private const val USER_AGENT = "SaqoulaTV/0.65"
  TeamProfiles.kt:125: setRequestProperty("User-Agent", "SaqoulaTV")
  SelfCheck.kt:859: setRequestProperty("User-Agent", "SaqoulaTV-SelfCheck")
  SelfCheck.kt:877: root.put("app", "Espi TV")
  LiveTicks.kt:236: setRequestProperty("User-Agent", "SaqoulaTV/1.0 (Android TV)")
  GameDetails.kt:425: setRequestProperty("User-Agent", "SaqoulaTV")
  ResultsDetails.kt:201: setRequestProperty("User-Agent", "SaqoulaTV")
  MatchExtras.kt:465: setRequestProperty("User-Agent", "SaqoulaTV")
  IptvXtream.kt:179: private const val USER_AGENT = "SaqoulaTV/0.50"
  ChannelsCatalog.kt:260: setRequestProperty("User-Agent", "SaqoulaTV")
  XtreamSeed.kt:32: private const val TAG = "SaqoulaSeed"
  IslandEngine.kt:224: setRequestProperty("User-Agent", "SaqoulaTV")
  ScorerStats.kt:205: setRequestProperty("User-Agent", "SaqoulaTV")
  TvHomeOverrideService.kt:7: * 0.84.0: خدمة دخول بسيطة بيطلبها شاشة «Espi TV شاشتك الرئيسية» —
  IptvQrImportScreen.kt:556: "<title>استيراد قنوات — Espi TV</title><style>" +
  IptvQrImportScreen.kt:569: "</style></head><body><h1>استيراد قنوات — Espi TV</h1>" +
  SelfCheckScreen.kt:104: val summary = "تقرير Espi TV — الجودة: ${current.filesOk}/${current.files.size} ملف تمام • " +
  SelfCheckScreen.kt:109: putExtra(Intent.EXTRA_SUBJECT, "Espi TV — تقرير الفحص الذاتي")
  SettingsScreen.kt:1195: SettingsCard(title = "Espi TV شاشتك الرئيسية") {
  SettingsScreen.kt:1197: text = "خلّي Espi TV لانشر التلفزيون: الشاشة الرئيسية، الرسم فوق التطبيقات، وخدمة الدخول.",
  SettingsScreen.kt:1219: text = "Espi TV • النسخة " + Updater.versionName,
  PlayerSubtitles.kt:131: setRequestProperty("User-Agent", "SaqoulaTV/0.58")
  TvPlayerScreen.kt:739: .setUserAgent("SaqoulaTV/0.63")
  AboutScreen.kt:100: text = "Espi TV • النسخة ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
  AboutScreen.kt:208: "0.84.0" to "اسم التطبيق Espi TV باللوجو الجديد + اللانشر الأساسي وشاشة التفعيل + شاشة قنوات المباراة",
  AboutScreen.kt:262: manager.setPrimaryClip(ClipData.newPlainText("Espi TV", link))
  HomeSetupScreen.kt:57: * 0.84.0: حالة «Espi TV لانشر التلفزيون» — بتتفحص على طول وبتتقرا من الإعدادات
  HomeSetupScreen.kt:62: /** true = Espi TV هو اللانشر الافتراضي دلوقتي. */
  HomeSetupScreen.kt:152: * 0.84.0: «Espi TV شاشتك الرئيسية» — 3 خطوات بحالة كل واحدة (✓ أخضر / زرار ذهبي)،
  HomeSetupScreen.kt:203: text = "Espi TV شاشتك الرئيسية",
  HomeSetupScreen.kt:230: hint = "اختار Espi TV من القايمة اللي هتفتح. بعد كده زر الهوم في الريموت بيفتح التطبيق على طول.",
  HomeSetupScreen.kt:250: hint = "فعّلها من «إمكانية الدخول» عشان زر الهوم يرجع لـEspi TV من أي مكان.",
  ArticleScreen.kt:439: setRequestProperty("User-Agent", "SaqoulaTV")
  HomeScreen.kt:1907: setRequestProperty("User-Agent", "SaqoulaTV")

## TvPlayer 1100-1210
1100:                     // 0.63.0: الضغط على الشاشة بيغيّر الواجهة بس: مفيش زرار متحدد ←
1101:                     // الشرايط تختفي، والتنفيذ بعد ما تحدد زرار بالأسهم.
1102:                     Key.DirectionCenter, Key.Enter -> {
1103:                         if (selectedBar in 0 until PLAYER_BAR_COUNT) {
1104:                             activate(selectedBar)
1105:                         } else {
1106:                             chromeVisible = false
1107:                         }
1108:                         true
1109:                     }
1110: 
1111:                     // زر التشغيل/الإيقاف في الريموت قصد صريح — بيوقف/يشغّل.
1112:                     Key.MediaPlayPause -> {
1113:                         togglePlay()
1114:                         chromeKey += 1
1115:                         true
1116:                     }
1117: 
1118:                     Key.DirectionUp, Key.DirectionDown -> {
1119:                         chromeKey += 1
1120:                         true
1121:                     }
1122: 
1123:                     else -> false
1124:                 }
1125:             },
1126:     ) {
1127:         AndroidView(
1128:             factory = { ctx ->
1129:                 PlayerView(ctx).apply {
1130:                     useController = false
1131:                     setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
1132:                     setKeepContentOnPlayerReset(true)
1133:                     resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
1134:                     player = exo
1135:                     surfaceRef[0] = this
1136:                 }
1137:             },
1138:             modifier = Modifier.fillMaxSize(),
1139:             update = {},
1140:         )
1141: 
1142:         // 0.88.4: الضغط باللمس على الشاشة يظهر/يخفي الشرايط بس — المشغل ما يتلمسش.
1143:         Box(
1144:             modifier = Modifier
1145:                 .fillMaxSize()
1146:                 .pointerInput(Unit) {
1147:                     detectTapGestures(
1148:                         onTap = {
1149:                             if (errorText == null && !timerMenuOpen && !seekMenuOpen && !subsOpen && resumeAskMs <= 0L) {
1150:                                 if (chromeVisible) {
1151:                                     chromeVisible = false
1152:                                     selectedBar = -1
1153:                                 } else {
1154:                                     chromeKey += 1
1155:                                 }
1156:                             }
1157:                         },
1158:                     )
1159:                 },
1160:         )
1161: 
1162:         // 0.81.0: ربط المشغل بالعرض مرة واحدة لكل مشغل — من غير update.
1163:         DisposableEffect(exo) {
1164:             surfaceRef[0]?.player = exo
1165:             onDispose { }
1166:         }
1167: 
1168:         val problem = errorText
1169:         if (problem != null) {
1170:             Column(
1171:                 modifier = Modifier
1172:                     .align(Alignment.Center)
1173:                     .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
1174:                     .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
1175:                     .padding(horizontal = 24.dp, vertical = 18.dp),
1176:                 horizontalAlignment = Alignment.CenterHorizontally,
1177:                 verticalArrangement = Arrangement.spacedBy(10.dp),
1178:             ) {
1179:                 Text(
1180:                     text = problem,
1181:                     color = AlertRedSoft,
1182:                     fontSize = 18.sp,
1183:                     fontWeight = FontWeight.Bold,
1184:                     textAlign = TextAlign.Center,
1185:                 )
1186:                 Text(
1187:                     text = errorHint,
1188:                     color = Muted,
1189:                     fontSize = 13.sp,
1190:                     textAlign = TextAlign.Center,
1191:                 )
1192:                 if (showCode) {
1193:                     Text(
1194:                         text = errorCode?.let { "كود الخطأ: $it" }.orEmpty(),
1195:                         color = Gold,
1196:                         fontSize = 12.sp,
1197:                         textAlign = TextAlign.Center,
1198:                     )
1199:                 }
1200:                 if (tried.isNotEmpty()) {
1201:                     Text(
1202:                         text = "المصادر اللي اتجربت:",
1203:                         color = SoftWhite,
1204:                         fontSize = 12.sp,
1205:                         fontWeight = FontWeight.Bold,
1206:                         textAlign = TextAlign.Center,
1207:                     )
1208:                     Column(
1209:                         horizontalAlignment = Alignment.CenterHorizontally,
1210:                         verticalArrangement = Arrangement.spacedBy(2.dp),

## TvPlayer 1700-1766
1700:                             if (focused) 2.dp else 1.dp,
1701:                             if (focused || index == selected) Gold else Line,
1702:                             shape,
1703:                         )
1704:                         .onFocusChanged { focused = it.isFocused }
1705:                         .clickable { onPick(index) }
1706:                         .padding(horizontal = 10.dp),
1707:                     verticalAlignment = Alignment.CenterVertically,
1708:                 ) {
1709:                     Text(
1710:                         text = option,
1711:                         color = if (focused || index == selected) Gold else SoftWhite,
1712:                         fontSize = 11.sp,
1713:                         fontWeight = if (focused || index == selected) FontWeight.Bold else FontWeight.Normal,
1714:                         maxLines = 1,
1715:                     )
1716:                 }
1717:             }
1718:         }
1719:     }
1720: }
1721: 
1722: private fun httpStatusOf(error: Throwable?): Int? {
1723:     var cause: Throwable? = error
1724:     var guard = 0
1725:     while (cause != null && guard < 6) {
1726:         if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
1727:         cause = cause.cause
1728:         guard += 1
1729:     }
1730:     return null
1731: }
1732: 
1733: /**
1734:  * 0.63.0: بيخلي نافذة المشغّل (نافذة الحوار اللي شايلاه) ملء الشاشة من الحافة للحافة.
1735:  *
1736:  * بيتنفذ مرة واحدة بس عند الفتح، وبيرجع على طول لو النافذة ملء الشاشة أصلًا — لأن
1737:  * updateViewLayout مع كل ضغطة أو رسمة بيوقف الصورة على أجهزة ضعيفة زي mt5862.
1738:  */
1739: @Suppress("DEPRECATION")
1740: /** 0.81.0: ملء الشاشة للمشغل — immersive sticky + cutout ALWAYS، مرة واحدة بعد أول فريم. */
1741: private fun applyPlayerFullscreen(context: Context) {
1742:     val activity = context.findPlayerActivity() ?: return
1743:     runCatching {
1744:         val window = activity.window
1745:         WindowCompat.setDecorFitsSystemWindows(window, false)
1746:         window.attributes = window.attributes.apply {
1747:             layoutInDisplayCutoutMode =
1748:                 WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
1749:         }
1750:         WindowInsetsControllerCompat(window, window.decorView).apply {
1751:             hide(WindowInsetsCompat.Type.systemBars())
1752:             systemBarsBehavior =
1753:                 WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
1754:         }
1755:     }
1756: }
1757: 
1758: /** المشغل ممكن يشتغل من الأكتيفيتي أو من Context ملفوف — بنطلع للأكتيفيتي. */
1759: private fun Context.findPlayerActivity(): Activity? {
1760:     var current: Context? = this
1761:     while (current is android.content.ContextWrapper) {
1762:         if (current is Activity) return current
1763:         current = current.baseContext
1764:     }
1765:     return null
1766: }

## AboutScreen version list
  39: import com.saqoula.tv.BuildConfig
  44: import com.saqoula.tv.ui.theme.SaqoulaRadius
  45: import com.saqoula.tv.ui.theme.SaqoulaSpace
  46: import com.saqoula.tv.ui.theme.SaqoulaType
  50: * شاشة «عن التطبيق» — 0.22.0
  52: * الاسم والنسخة الحالية (من BuildConfig يعني نفس اللي في build.gradle.kts)،
  58: * 0.30.0: سطر سجل النسخة الجديدة + دقة ارتفاع المحتوى، والكارت لسه جوه TvSafeScroll
  61: * 0.28.0: الارتفاع الثابت للشاشة 97dp (هوامش 24 + هيدر 61 + فاصل 12) والباقي
  71: val repo = "https://github.com/Abu3obida10/Saqoula-TV"
  78: verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
  87: .padding(horizontal = SaqoulaSpace.S8),
  89: horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
  96: fontSize = SaqoulaType.title,
  100: text = "Espi TV • النسخة ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
  102: fontSize = SaqoulaType.caption,
  110: fontSize = SaqoulaType.caption,
  118: // 0.28.0: سقف الارتفاع جاي من قاعدة الأبعاد المركزية مش من رقم في الفراغ.
  123: horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S12),
  132: horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
  137: fontSize = SaqoulaType.caption,
  144: fontSize = SaqoulaType.caption,
  159: horizontalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
  164: fontSize = SaqoulaType.caption,
  172: fontSize = SaqoulaType.caption,
  179: fontSize = SaqoulaType.caption,
  181: Spacer(Modifier.height(SaqoulaSpace.S4))
  185: fontSize = SaqoulaType.caption,
  207: "0.84.1" to "إزالة كل «لم يُعلن» و«—» من شاشات المباريات، وقنوات المباراة بقت زرار واحد في صفحة المباراة",
  208: "0.84.0" to "اسم التطبيق Espi TV باللوجو الجديد + اللانشر الأساسي وشاشة التفعيل + شاشة قنوات المباراة",
  209: "0.82.0" to "مراجعة شاملة: حالة فاضية وحالة تحميل وحالة خطأ في كل الشاشات، وهيدر 46dp ثابت، وهامش 8dp بس على كل حاجة",
  210: "0.60.0" to "شاشة «الابتهالات» المستقلة من صف التطبيقات، وتنظيف الكود الميت والفروع القديمة",
  211: "0.58.0" to "زرار الرجوع شغال في كل الشاشات: المشغّل بيخفي الشرائط الأول وبعدين يقفل ويرجع للقنوات، والدرج الجانبي بيتقفل بالرجوع، والرئيسية
  212: "0.57.0" to "تحديث لحظي للمباريات: النتيجة والدقيقة:الثانية وحالة الشوط بتتحدث كل 20 ثانية وقت وجود مباراة، وكل 10 دقايق بس لما مفيش مباراة،
  213: "0.56.0" to "كروت كل المباريات 150dp والجرس جوه الكارت، والمحتوى بيتقص تحت الهيدر، وكل الأوقات بتوقيت القاهرة، وأسماء اللاعبين بالعربي وعمود
  214: "0.55.0" to "هيدر ثابت 46dp في كل الشاشات، وكارت المباراة من الرئيسية بيفتح صفحة المباراة الكاملة بالأهداف والتشكيل والإحصائيات، وسرعة شريط 
  215: "0.30.0" to "ملخص مباشر للمباراة: الأحداث (أهداف وكروت وتبديلات) بتتحدث لوحدها كل 30 ثانية، وضغط جدول الترتيب وإصلاح إشارة الفارق",
  216: "0.29.0" to "القناة الناقلة وزرار «🔔 ذكّرني» في كل مباراة من «كل المباريات»، وصفحة تفاصيل لأي مباراة",
  238: .background(CardNavy, RoundedCornerShape(SaqoulaRadius.M))
  239: .border(1.dp, Line, RoundedCornerShape(SaqoulaRadius.M))
  240: .padding(SaqoulaSpace.S16),
  241: verticalArrangement = Arrangement.spacedBy(SaqoulaSpace.S8),
  246: fontSize = SaqoulaType.bodyLarge,
  249: // 0.28.0: المحتوى بيسكرول جوه الكارت بدل ما يتقص عند الحافة السفلية.
  262: manager.setPrimaryClip(ClipData.newPlainText("Espi TV", link))

## MainActivity routes snippet
  91: import com.saqoula.tv.ui.QuranScreen
  93: import com.saqoula.tv.ui.RecitersScreen
  128: data object Home : Screen()
  129: data object Matches : Screen()
  130: data class MatchDetails(val matchKey: String) : Screen()
  132: data class FixtureDetails(val fixtureKey: String) : Screen()
  133: data object Standings : Screen()
  134: data object TopScorers : Screen()
  136: data object GoalsAssists : Screen()
  137: data object Weather : Screen()
  138: data class TeamDetails(val name: String, val nameAr: String) : Screen()
  139: data object Favorites : Screen()
  140: data object News : Screen()
  141: data class Article(val title: String, val link: String) : Screen()
  142: data object Media : Screen()
  143: data object Quran : Screen()
  144: data object Radio : Screen()
  145: data object Athkar : Screen()
  147: data object Ibtihalat : Screen()
  149: data object Reciters : Screen()
  151: data object Waaz : Screen()
  152: data object AllApps : Screen()
  153: data object Iptv : Screen()
  154: data object Settings : Screen()
  157: data object HomeSetup : Screen()
  160: data class MatchChannels(val fixtureKey: String) : Screen()
  163: data object Diagnostics : Screen()
  164: data object About : Screen()
  166: data object Platforms : Screen()
  169: data class Channels(val matchChannel: String) : Screen()
  172: data object Player : Screen()
  175: data object AudioPlayer : Screen()
  199: val instant = runCatching { OffsetDateTime.parse(kickoff).toInstant() }.getOrNull()
  203: runCatching { OffsetDateTime.parse(fixtureKickoff).toInstant() }.getOrNull() == instant
  351: runCatching {
  384: runCatching { XtreamSeed.runIfNeeded(applicationContext) }
  730: is Screen.Home -> HomeScreen(
  738: is Screen.Matches -> MatchesScreen(
  764: MatchDetailsScreen(
  773: is Screen.FixtureDetails -> FixtureDetailsScreen(
  779: is Screen.Standings -> StandingsScreen(
  784: is Screen.TopScorers -> TopScorersScreen(
  788: is Screen.GoalsAssists -> GoalsAssistsScreen(
  792: is Screen.Weather -> WeatherDetailScreen(
  796: is Screen.TeamDetails -> TeamScreen(
  802: is Screen.Favorites -> FavoritesScreen(
  811: is Screen.News -> NewsScreen(
  819: is Screen.Article -> ArticleScreen(
  825: is Screen.Media -> MediaScreen(
  829: is Screen.Quran -> QuranScreen(
  834: is Screen.Radio -> RadioScreen(
  839: is Screen.Athkar -> AthkarScreen(
  843: is Screen.Ibtihalat -> IbtihalatScreen(
  849: is Screen.Reciters -> RecitersScreen(
  854: is Screen.Waaz -> WaazScreen(
  859: is Screen.AllApps -> AllAppsScreen(
  863: is Screen.Iptv -> IptvScreen(
  867: is Screen.About -> AboutScreen(
  871: is Screen.Platforms -> PlatformsScreen(
  875: is Screen.Channels -> ChannelsScreen(
  880: is Screen.AudioPlayer -> AudioPlayerScreen(
  891: TvPlayerScreen(
  908: is Screen.Settings -> SettingsScreen(
  916: is Screen.HomeSetup -> HomeSetupScreen(
  920: is Screen.MatchChannels -> MatchChannelsScreen(
  925: is Screen.Diagnostics -> DiagnosticsScreen(

## MainActivity 1-60
1: package com.saqoula.tv
2: 
3: import android.animation.ValueAnimator
4: import android.app.Activity
5: import android.view.KeyEvent
6: import android.widget.Toast
7: import android.view.WindowManager
8: import android.content.Intent
9: import android.os.Bundle
10: import androidx.activity.ComponentActivity
11: import androidx.activity.compose.BackHandler
12: import androidx.activity.compose.setContent
13: import androidx.compose.animation.AnimatedContent
14: import androidx.compose.animation.core.tween
15: import androidx.core.view.WindowCompat
16: import androidx.core.view.WindowInsetsCompat
17: import androidx.core.view.WindowInsetsControllerCompat
18: import androidx.compose.animation.fadeIn
19: import androidx.compose.animation.fadeOut
20: import androidx.compose.animation.slideInHorizontally
21: import androidx.compose.animation.slideOutHorizontally
22: import androidx.compose.animation.togetherWith
23: import androidx.compose.foundation.layout.Box
24: import androidx.compose.foundation.layout.fillMaxSize
25: import androidx.compose.runtime.Composable
26: import androidx.compose.runtime.CompositionLocalProvider
27: import androidx.compose.runtime.LaunchedEffect
28: import androidx.compose.runtime.getValue
29: import androidx.compose.runtime.mutableStateOf
30: import androidx.compose.runtime.remember
31: import androidx.compose.runtime.saveable.listSaver
32: import androidx.compose.runtime.saveable.rememberSaveable
33: import androidx.compose.runtime.saveable.rememberSaveableStateHolder
34: import androidx.compose.runtime.setValue
35: import androidx.compose.ui.Modifier
36: import androidx.compose.ui.zIndex
37: import androidx.compose.ui.graphics.graphicsLayer
38: import androidx.compose.ui.platform.LocalContext
39: import androidx.compose.ui.platform.LocalDensity
40: import androidx.compose.ui.platform.LocalLayoutDirection
41: import androidx.compose.ui.unit.Density
42: import androidx.compose.ui.unit.LayoutDirection
43: import com.saqoula.tv.alerts.MatchAlerts
44: import com.saqoula.tv.alerts.MorningBrief
45: import com.saqoula.tv.alerts.PrayerAdhan
46: import com.saqoula.tv.alerts.PrayerAlerts
47: import com.saqoula.tv.alerts.SaqoulaNotifications
48: import com.saqoula.tv.audio.SaqoulaAudio
49: import com.saqoula.tv.data.AppPrefs
50: import com.saqoula.tv.data.AudioPlayback
51: import com.saqoula.tv.data.ClubDirectory
52: import com.saqoula.tv.data.ClubMatch
53: import com.saqoula.tv.data.DataCache
54: import com.saqoula.tv.data.FavoritesRepository
55: import com.saqoula.tv.data.Fixture
56: import com.saqoula.tv.data.PrayerSettings
57: import com.saqoula.tv.data.RefreshBus
58: import com.saqoula.tv.data.SaqoulaSettings
59: import com.saqoula.tv.data.ScreenZoom
60: import com.saqoula.tv.data.SeedRepository
