# تدقيق كل شاشات Espi TV — 18 ديسمبر 2026

النسخة: 0.90.28 (152).

## اللي اتصلح في الدفعة دي
1. الرجوع من الإعدادات بقى خطوة خطوة (إعدادات الصلاة → الإعدادات، أي قسم → القسم اللي قبله، أول قسم → الرئيسية) وزر «رجوع» في الهيدر بنفس السلوك.
2. كل قوايم LazyColumn بقت مسجّلة في TvScrollBus (rememberTvListFocus): فوق/تحت/PageUp/PageDown بيسكرولوا بالريموت لحد آخر القايمة.
3. TvSafeScroll (عن التطبيق) بقى focusable وبيستقبل أسهم الريموت، وTvNavigation بيسيب الحدث يوصله لو مفيش قايمة مسجّلة اتحركت.
4. مسارات ميتة: تبويب «الابتهالات» (ebtihalat → ibtihalat)، وتنبيهات الجزيرة fixture/KEY وmatch/KEY وweather بقت تفتح شاشاتها.
5. «قناة ميتة»: الفلتر موجود في MatchChannelsScreen (0.90.26) وبيتشال من كروت القنوات.

## جدول الشاشات (الشاشة → تم إصلاح إيه)
| الشاشة | اللي اتصلح |
|---|---|
| الرئيسية | فوكس أول عنصر + أسهم TvNavigation + مسار الطقس من التنبيه |
| المفضلة | فوكس + سكرول القايمة مسجّل |
| كل المباريات | فوكس + سكرول |
| تفاصيل المباراة | فوكس + أزرار الفريق/المفضلة/التذكير + رجوع pop |
| قنوات المباراة | فوكس + سكرول + فلتر «قناة ميتة» |
| الترتيب | فوكس + سكرول مسجّل |
| الهدافين | فوكس + سكرول مسجّل |
| الأهداف والاسيست | فوكس + صفوف focusable + سكرول |
| الأخبار | فوكس + سكرول مسجّل |
| المقال | سكرول بالريموت للفقرات |
| القنوات | فوكس + بحث + سكرول |
| القرآن | سكرول قايمة السور مسجّل |
| القرّاء | سكرول مسجّل + تبويبات |
| الابتهالات | مسار ebtihalat بقى يفتحها + سكرول |
| الإذاعات | فوكس + سكرول مسجّل |
| المصحف | بيدير فوكسه |
| حصن المسلم | سكرول مسجّل |
| الوسائط | فوكس + سكرول الملفات |
| التطبيقات | فوكس + سكرول الشبكة |
| IPTV | فوكس + سكرول |
| قوايم IPTV | فوكس + سكرول |
| الإعدادات | الرجوع خطوة خطوة بين الأقسام + زر رجوع بنفس السلوك + سكرول |
| إعدادات الصلاة | رجوع للإعدادات مش للرئيسية + سكرول |
| الطقس | فوكس + أزرار + مسار weather |
| عن التطبيق | TvSafeScroll بقى يتسكرول بالريموت |
| فحص النظام | فوكس + سكرول مسجّل |
| الفحص الذاتي | فوكس + سكرول مسجّل |
| الفريق | سكرول بالريموت للقايمة |
| الوعظ / الإنشاء | فوكس + سكرول + تبويب الابتهالات |
| المشغل الصوتي | بيدير فوكسه |
| مشغل التلفزيون | بيدير فوكسه |
| مشغل الأهداف | بيدير فوكسه |

## تطبيق الدفعة
- applied: 29 — route, settings, scroll:AllAppsScreen.kt, scroll:ArticleScreen.kt, scroll:AthkarScreen.kt, scroll:AudioPlayerScreen.kt, scroll:ChannelsScreen.kt, scroll:DiagnosticsScreen.kt, scroll:EbtihalatScreen.kt, scroll:FavoritesScreen.kt, scroll:GoalsAssistsScreen.kt, scroll:HomeSetupScreen.kt, scroll:IbtihalatScreen.kt, scroll:MediaScreen.kt, scroll:NewsScreen.kt, scroll:PlatformsScreen.kt, scroll:PrayerSettingsScreen.kt, scroll:QuranScreen.kt, scroll:RadioScreen.kt, scroll:RecitersScreen.kt, scroll:SelfCheckScreen.kt, scroll:StandingsScreen.kt, scroll:TeamScreen.kt, scroll:TopScorersScreen.kt, scroll:WaazScreen.kt, nav, tvsafe, faith, version 0.90.28 (152)
- skipped: 0 — none

## لسه محتاج شغل (بصراحة)
- الفراغات الكبيرة في صفحة المباراة وIPTV: شغل وكيل تاني على نفس الملفات ومحتاج مراجعة على الشاشة.
- النصوص المقطوعة (Ellipsis): ~300 مكان لسه فيهم «...» في شاشات قديمة، محتاجة تحويل تدريجي لـAutoSize.
