# Peek A2
## ChannelsScreen.kt
  99: private val ChannelsHeaderHeight = 46.dp
## FavoritesScreen.kt
## SettingsScreen.kt
## MatchDetailsScreen.kt
## MatchesScreen.kt
  82: private val MatchHeaderHeight = 40.dp
  83: private val HeaderBackSize = 28.dp
  84: private val HeaderDateSize = 10.sp
  85: private val HeaderCountSize = 10.sp
  637: private fun HeaderBackButton(onBack: () -> Unit) {
  662: private fun DayHeader(title: String, count: Int) {
  690: private fun GroupHeader(title: String, count: Int) {
## TopScorersScreen.kt
  88: private val HeaderHeight = 46.dp
  89: private val ColumnHeaderHeight = 22.dp
  97: private val TopInset = HeaderHeight + BandGap + TabsBandHeight + TabsGap + ColumnHeaderHeight + BandGap
  257: private fun ScorersHeader(
  295: private fun ScorersHeaderRow() {
  419: private fun HeaderCell(text: String, width: Dp) {
## GoalsAssistsScreen.kt
  243: private fun ScreenHeader(onBack: () -> Unit, onRefresh: () -> Unit) {
  271: private fun HeaderButton(label: String, onAction: () -> Unit) {
  354: private fun TableHeader(columns: List<StatColumn>) {
## TeamScreen.kt
## IptvScreen.kt
## IptvPlaylistsScreen.kt
## PlatformsScreen.kt

## placeholder lines
  MatchUiHelpers.kt:32: * ولو الاتنين فاضيين بيرجع نص فاضي (مفيش «لم يُعلن» في الشاشة).
  MatchDetailsScreen.kt:234: // اللي في matches.json (استاد/حكم/أهداف)، وبيظهر «لم يُعلن» لو لسه مش موجودة.
  MatchDetailsScreen.kt:256: * - الاستاد والحكم بيقرأوا من الحقول الجديدة، ولو الحقل null بيتكتب «لم يُعلن»
  MatchDetailsScreen.kt:318: /** سطر حقل واحد: «الاستاد: …» — و«لم يُعلن» لو الحقل null. */
  MatchRefCard.kt:65: * أي حقل ناقص بيتشال سطره بالكامل — مفيش «لم يُعلن» ولا «مفيش أهداف» ولا «—».
  AboutScreen.kt:207: "0.84.1" to "إزالة كل «لم يُعلن» و«—» من شاشات المباريات، وقنوات المباراة بقت زرار واحد في صفحة المباراة",

## IptvQr refs
  IptvQrImportScreen.kt:79: internal fun IptvQrImportPanel(
  IptvQrImportScreen.kt:86: val server = remember(code) { IptvQrServer(context.applicationContext, code) }
  IptvQrImportScreen.kt:252: internal class IptvQrServer(
  IptvScreen.kt:754: IptvMode.Qr -> IptvQrImportPanel(

## TvPlayerScreen markers
  23: import androidx.compose.foundation.clickable
  63: import androidx.compose.ui.input.pointer.pointerInput
  287: val fullscreenApplied = remember { booleanArrayOf(false) }
  844: if (!fullscreenApplied[0]) {
  845: fullscreenApplied[0] = true
  1146: .pointerInput(Unit) {
  1627: .clickable { onAction() }
  1705: .clickable { onPick(index) }
  1745: WindowCompat.setDecorFitsSystemWindows(window, false)
  1746: window.attributes = window.attributes.apply {
  1750: WindowInsetsControllerCompat(window, window.decorView).apply {

## data reports
-- docs/data/gaps_report.json
{
  "updated_at": "2026-12-18T01:25:06+02:00",
  "job": "G-1 — كمّل الفجوات المتبقية في Espi TV (scripts/ و docs/data/ فقط)",
  "before_after": {
    "channels": {
      "before": {
        "fixtures": "85/99",
        "fixtures_upcoming": "61/74"
      },
      "after": {
        "fixtures": "98/99",
        "fixtures_upcoming": "74/74"
      },
      "added_matches_unique": 13,
      "rows_updated_across_both_files": 26,
      "sources": [
        "youm7.com + misrnews.com + kooora.com (17 ديسمبر 2026): شبكة أون سبورت الناقل التلفزيوني للدوري المصري الممتاز",
        "365scores.com + almashhad.com (12–17 ديسمبر 2026): الأردن الرياضية الناقل الحصري للدوري الأردني للمحترفين"
      ],
      "note": "13 مباراة (10 دوري مصري 22–24 ديسمبر + 3 دوري أردني 23–24 ديسمبر) اتكتبت بالقناة العربية + القمر/التردد من docs/data/channels.json. المتبقي في fixtures.json: مباراة واحدة (4828842) حالة halftime بدون قناة معلنة."
    },
    "commentators": {
      "before": {
        "fixtures": "27/99",
        "fixtures_upcoming": "5/74"
      },
      "after": {
        "fixtures": "29/99",
        "fixtures_upcoming": "7/74"
      },
      "added_matches_unique": 2,
      "rows_updated_across_both_files": 4,
      "sources": [
        "worker match_center.json: 4732586 ليتشي×إنتر → عيسى الحربي؛ 4904316 شباب بلوزداد×مانيما → حفيظ دراجي"
      ],
      "note": "جداول kooora/Goal ليوم 18 ديسمبر ما فيهاش معلقين جدد للمباريات الناقصة (ليتشي×إنتر ورد «-»، شباب بلوزداد «-»)، ومعلقو 19–24 ديسمبر لسه مش معلنين."
    },
    "referees": {
      "before": {
        "fixtures": "43/99 (referee_ar 17)",
        "fixtures_upcoming": "18/74 (referee_ar 6)"
      },
      "after": {
        "fixtures": "43/99 (referee_ar 44)",
        "fixtures_upcoming": "18/74 (referee_ar 19)"
      },
      "added_referee_ar_unique": 27,
      "rows_updated_across_both_files": 40,
      "note": "26 اسم حكم إنجليزي موجود في referee اتكتب عربي (ترجمة صوتية قياسية) + 4904316 من worker match_center (أنتسينو توانيانيوكوا). المباريات اللي مالها حكم أصلاً (19–24 ديسمبر) لسه بدون حكم لأن الحكام مش معلنين."
    },
    "summaries": {
      "before": "summary_url 0 / summary_video_id 0",
      "after": "summary_url 0 / summary_video_id 0",
      "note": "مفيش مصدر ملخصات متاح: قنوات تيليجرام العامة (Koortk_Goals/OffsideOffside1) بتنشر أهداف فقط، وفولدر Gool السحب منه أهداف، وx_summaries.json فاضي. nitter.net بقى صفحة إغلاق وxcancel.com رفض الطلب — مفيش بديل حقيقي بدون تسجيل دخول. محتاج سحب «ملخص» في userbot (scripts/tg_userbot_goals.py) أو مصدر فيديو خارجي."
    },
    "x": {
      "accounts": 27,
      "tweets_new": 0,
      "status": "لسه بيرجع صفر",
      "note": "Nitter اتقفل قانونيًا (صفحة إغلاق على nitter.net) وxcancel رفض الطلب — مفيش بديل بدون تسجيل دخول. نفس نتيجة آخر تشغيل (حساب واحد بس رجع 4 أخبار من embed بتاع BBCSport)."
    },
    "match_center": {
      "before": "غير موجود في الريبو",
      "after": "docs/data/match_center.json (نسخة الوركر slim — 880 مباراة، قراءة فقط)",
      "source": "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_center.json"
    }
  },
  "files_changed": [
    "docs/data/fixtures.json",
    "docs/data/fixtures_upcoming.json",
    "docs/data/match_center.json",
    "docs/data/gaps_report.json",
    "scripts/fill_gaps.py"
  ],
  "notes": [
    "مفيش أي تعديل في app/",
    "الوركر ومشاريع تانية اتقرأوا فقط (GET) بدون أي تعديل"
  ]
}

-- docs/data/match_enrich_report.json
{
 "updated_at": "2026-12-18T08:33:47+02:00",
 "rule": "القناة بتتربط بتردداتها وأقمارها من docs/data/channels.json بس. الحقول العربية بتتعبّى من مصدر حقيقي بس (officials / live-feed / match_previews / worker match_center+match_channels / قيمة عربية موجودة أصلاً في نفس الصف أو لنفس الاستاد). مفيش تأليف ولا تخمين.",
 "sources": {
  "channels.json": "docs/data/channels.json",
  "officials.json": "docs/data/officials.json (kooora/yallakora/telegram)",
  "live-feed.net/tv-guide": "docs/data/commentators.json",
  "match_previews.json": "docs/data/match_previews.json",
  "worker:match_center": "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_center.json",
  "worker:match_channels": "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_channels.json"
 },
 "fetch": [
  "match_center: fetched",
  "match_channels: fetched"
 ],
 "channels_catalog": {
  "channels": 945,
  "channels_with_frequency": 754
 },
 "duplicate_center_keys_skipped": 0,
 "channels_added": 0,
 "channel_objects_filled": 0,
 "satellites_added": 0,
 "fields_filled": {},
 "filled_by_source": {
  "worker:match_center": 3
 },
 "before": {
  "fixtures.json": {
   "matches": 75,
   "channels": {
    "count": 32,
    "pct": 42.7
   },
   "with_satellites": {
    "count": 24,
    "pct": 32.0
   },
   "commentator_ar": {
    "count": 7,
    "pct": 9.3
   },
   "referee_ar": {
    "count": 26,
    "pct": 34.7
   },
   "venue_ar": {
    "count": 69,
    "pct": 92.0
   }
  },
  "fixtures_upcoming.json": {
   "matches": 67,
   "channels": {
    "count": 24,
    "pct": 35.8
   },
   "with_satellites": {
    "count": 19,
    "pct": 28.4
   },
   "commentator_ar": {
    "count": 1,
    "pct": 1.5
   },
   "referee_ar": {
    "count": 5,
    "pct": 7.5
   },
   "venue_ar": {
    "count": 61,
    "pct": 91.0
   }
  },
  "results_recent.json": {
   "matches": 61,
   "channels": {
    "count": 49,
    "pct": 80.3
   },
   "with_satellites": {
    "count": 29,
    "pct": 47.5
   },
   "commentator_ar": {
    "count": 44,
    "pct": 72.1
   },
   "referee_ar": {
    "count": 61,
    "pct": 100.0
   },
   "venue_ar": {
    "count": 61,
    "pct": 100.0
   }
  }
 },
 "after": {
  "fixtures.json": {
   "matches": 75,
   "channels": {
    "count": 32,
    "pct": 42.7
   },
   "with_satellites": {
    "count": 24,
    "pct": 32.0
   },
   "commentator_ar": {
    "count": 7,
    "pct": 9.3
   },
   "referee_ar": {
    "count": 26,
    "pct": 34.7
   },
   "venue_ar": {
    "count": 69,
    "pct": 92.0
   }
  },
  "fixtures_upcoming.json": {
   "matches": 67,
   "channels": {
    "count": 24,
    "pct": 35.8
   },
   "with_satellites": {
    "count": 19,
    "pct": 28.4
   },
   "commentator_ar": {
    "count": 1,
    "pct": 1.5
   },
   "referee_ar": {
    "count": 5,
    "pct": 7.5
   },
   "venue_ar": {
    "count": 61,
    "pct": 91.0
   }
  },
  "results_recent.json": {
   "matches": 61,
   "channels": {
    "count": 49,
    "pct": 80.3
   },
   "with_satellites": {
    "count": 29,
    "pct": 47.5
   },
   "commentator_ar": {
    "count": 44,
    "pct": 72.1
   },
   "referee_ar": {
    "count": 61,
    "pct": 100.0
   },
   "venue_ar": {
    "count": 61,
    "pct": 100.0
   }
  }
 }
}
-- docs/data/commentators_report.json
{
 "updated_at": "2026-12-18T08:33:46+02:00",
 "rule": "المعلق بيتكتب بس لو موجود في مصدر حقيقي (worker match_channels أو live-feed). مفيش تأليف، ومفيش كتابة فوق قيمة موجودة مخالفة — التضارب بيتسجل هنا وبس.",
 "sources": {
  "worker:match_channels": "https://madrid-live.mostafahassan1582000.workers.dev/v1/file/match_channels.json",
  "live-feed.net/tv-guide": "https://live-feed.net/tv-guide"
 },
 "fetch": [
  "worker: fetched"
 ],
 "cache_entries": 593,
 "cache": {
  "worker_entries": 550,
  "livefeed_entries": 43
 },
 "fixtures_rows": 75,
 "upcoming_rows": 67,
 "coverage_week": {
  "before": {
   "window_from": "2026-12-18",
   "window_to": "2026-12-25",
   "matches": 75,
   "with_commentator": 7,
   "percent": 9.3,
   "by_day": {
    "2026-12-18": {
     "matches": 8,
     "with": 6
    },
    "2026-12-19": {
     "matches": 26,
     "with": 0
    },
    "2026-12-20": {
     "matches": 23,
     "with": 1
    },
    "2026-12-21": {
     "matches": 4,
     "with": 0
    },
    "2026-12-22": {
     "matches": 4,
     "with": 0
    },
    "2026-12-23": {
     "matches": 5,
     "with": 0
    },
    "2026-12-24": {
     "matches": 4,
     "with": 0
    },
    "2026-12-25": {
     "matches": 1,
     "with": 0
    }
   }
  },
  "after": {
   "window_from": "2026-12-18",
   "window_to": "2026-12-25",
   "matches": 75,
   "with_commentator": 7,
   "percent": 9.3,
   "by_day": {
    "2026-12-18": {
     "matches": 8,
     "with": 6
    },
    "2026-12-19": {
     "matches": 26,
     "with": 0
    },
    "2026-12-20": {
     "matches": 23,
     "with": 1
    },
    "2026-12-21": {
     "matches": 4,
     "with": 0
    },
    "2026-12-22": {
     "matches": 4,
     "with": 0
    },
    "2026-12-23": {
     "matches": 5,
     "with": 0
    },
    "2026-12-24": {
     "matches": 4,
     "with": 0
    },
    "2026-12-25": {
     "matches": 1,
     "with": 0
    }
   }
  }
 },
 "added": 0,
 "already_had": 2,
 "matched_rows": 10,
 "conflicts": [],
 "added_by_source": {},
 "per_file": {
  "fixtures": {
   "added": 0,
   "already": 2,
   "matched": 7,
   "unmatched": 68,
   "added_by_source": {}
  },
  "upcoming": {
   "added": 0,
   "already": 0,
   "matched": 3,
   "unmatched": 64,
   "added_by_source": {}
  }
 }
}

fixtures commentator: 5/75
fixtures commentator_ar: 7/75
fixtures referee: 29/75
fixtures referee_ar: 26/75
fixtures venue: 62/75
fixtures venue_ar: 69/75
fixtures channel: 75/75
sample fixture: {"home_ar": "الخليج", "away_ar": "الدرعية", "commentator": null, "referee": null, "venue_ar": "استاد الأمير محمد بن فهد", "channel_ar": "ثمانية 2"}

commentators keys: ['updated_at', 'note', 'source', 'entries']
  updated_at -> 2026-12-18T06:05:44.142470+02:00
  note -> قنوات ومنصات ومعلقي live-feed.net لكل مباراة اتطابقت — الكاش بيفضل بعد ما fixtures.json يتبني من جديد
  source -> https://live-feed.net/tv-guide
  entries -> {'4789398': {'channel_en': 'Thmanyah 2', 'channel_ar': 'ثمانية 2', 'platform': None, 'platform_ar': None, 'commentator': None, 'satellites': [{'sat': 'Badrsat 26.0E', 'tp': '11919 H 27500'}], 'league'

match_center.matches list 880
sample keys: match_key, legacy_keys, status, kickoff_utc, score, status_as_of, updated_at, score_verified, score_note_ar, home_ar, away_ar, team_name_provenance, minute, home_team_id, away_team_id, score_home, score_away, scorers, competition_ar, channel_ar, channel_alt, channel_others, commentator_ar, stadium_ar, referee_ar, round_ar, goals_state, channel_state, channel_app
sample: {"match_key": "2026-11-29|16:00|ys:101745|ys:101667", "legacy_keys": ["2026-11-29|16:00|ys:101605|ys:101667", "2026-11-29|16:00|ys:101667|ys:101745", "2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto"], "status": "finished", "kickoff_utc": "2026-11-29T16:00:00Z", "score": {"home": 4, "away": 0, "as_of": "2026-12-05T23:06:52Z"}, "status_as_of": "2026-12-17T23:10:06Z", "updated_at": null, "score_verified": true, "score_note_ar": null, "home_ar": "الأهلي المصري", "away_ar": "بريميرو دي اوجوستو", "team_name_provenance": {"source": "mixed", "source_label": "data/team_names.json + match_channels.js

goal_clips count=87 items=87
sample: {"id": "71231085c9a8", "merge_base": "نوردشيللان|كوبيون بالوسورا|76", "match_id": "tg-e26c6eea65", "match_in_fixtures": false, "team": "نوردشيللان", "opponent": "كوبيون بالوسورا", "home_ar": "نوردشيللان", "away_ar": "كوبيون بالوسورا", "score_home": 5, "score_away": 0, "goal_no": 5, "player_ar": "إبراهيم عادل", "assist_ar": null, "minute": 76, "minute_label": "76", "penalty": true, "own_goal": fals
