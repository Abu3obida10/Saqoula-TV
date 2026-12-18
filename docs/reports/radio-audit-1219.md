# جولة الإذاعة والشاشات — 19 ديسمبر 2026

النسخة: 0.90.52 (176).

## روابط الإذاعات (HTTP حقيقي من عدّاء GitHub — GET Range bytes=0-4095)

| الإذاعة | الرابط | قبل | بعد |
|---|---|---|---|
| القرآن الكريم من القاهرة | https://stream.radiojar.com/8s5u5tpdtwzuv | 200 audio/mpeg (fffb MP3) → n02.radiojar.com، 968ms | نفس الرابط + 4 بدائل n12/n10/n02/n01 (كلهم 200 audio/mpeg) |
| القرآن الكريم من السعودية | https://stream.radiojar.com/0tpy1h0kxtzuv | 200 audio/mpeg (fffb)، 1007ms | زي ما هو |
| القرآن الكريم من الشارقة | https://live.kwikmotion.com/smcquranlive/quranradiolive/playlist.m3u8 | 200 application/x-mpegurl (m3u8)، 288ms | زي ما هو |
| القرآن الكريم من الكويت | https://radio.mp3islam.com/listen/quran_radio/radio.mp3 | 200 audio/aacp (fff1)، 966ms | زي ما هو |
| القرآن الكريم من عُمان | https://partwota.cdn.mgmlcdn.com/quranrdoorg/quranrdo.stream_aac/chunklist.m3u8 | 206 application/vnd.apple.mpegurl، 593ms | زي ما هو |

- كل روابط docs/data/radios.json: **163/163 ok** (200 + صوت حقيقي) — مفيش رابط ميت اتغيّر.
- اتضاف source لكل إذاعة في assets/quran_live_radios.json + fallbacks للقاهرة.
- المشكلة العملية: المحطة المختارة محفوظة في SharedPreferences برابط قديم كانت بتفضل الرابط القديم وتتجاهل قائمة الأصول؛ دلوقتي بتتحدّث بالاسم، والرابط البديل يشتغل تلقائيًا لو الأول فشل.

## المشغل الصوتي
- AudioPlayback.retry() جديد + togglePlay/▶ يعمل retry عند الخطأ + رسالة «الرابط مش شغال دلوقتي. اضغط إعادة المحاولة».
- fallbacks تلقائية في onPlayerError قبل إعلان الخطأ.
- AudioPlaybackService.startForeground في onCreate قبل أي شغل (إصلاح 0.90.37) لسه موجود.

## الشاشات (فحص ثابت — فوكس/سكرول/رجوع/Modal/قص/قيم ناقصة)

| الشاشة | الحالة |
|---|---|
| الرئيسية | سليمة — 2 LazyColumn مسجلين TvScrollBus وSideMenu/Search/RadioChooser بـ TvModal |
| المفضلة | سليمة — LazyColumn مسجّل |
| كل المباريات | سليمة — LazyColumn مسجّل |
| صفحة المباراة | سليمة — LazyColumn مسجّل |
| القنوات | سليمة — 3 قوايم |
| قنوات المباراة | سليمة |
| الأخبار | سليمة |
| القرآن | سليمة |
| المصحف | سليمة |
| القرّاء | سليمة |
| الابتهالات | سليمة |
| الإذاعات | سليمة — 163/163 رابط صوت OK |
| الوسائط | سليمة |
| التطبيقات | سليمة |
| الإعدادات | سليمة — 7 LazyColumn مسجلين |
| عن التطبيق | سليمة |
| المشغل | اتصلح: retry + fallbacks + رسالة خطأ |
| مشغل التلفزيون | سليمة |
| الأهداف | سليمة |
| الجزيرة | اتصلح: مفيش «-» لما النتيجة ناقصة |
| HDMI | سليمة |
| الصلاة | سليمة |
| التشكيل | سليمة |
| الترتيب/الهدافين/الفريق/الطقس | سليمة |
| فحص النظام/الفحص الذاتي | سليمة |
| الوعظ/IPTV/الأذكار/المقال/المنصات | سليمة |

## اتصلح كمان
- RadioChooserOverlay: الخلفية واللوحة `canFocus = false` + TvModal + LazyColumn مسجل في TvScrollBus (كانت فاضلة من جولة 0.90.51).
- IslandCore: FULL_TIME من غير نتيجة بقت «انتهت · فريق × فريق» بدل «-» + اختبار JVM.
