# Peek A5 - drawer
MainActivity.kt:124: * و0.64.0 زوّدت «القرّاء» و«الإنشاء والابتهالات» كشاشتين مستقلتين من الدرج.
MainActivity.kt:146: /** 0.60.0: شاشة «الابتهالات» المستقلة (assets/ibtihalat.json). */
MainActivity.kt:150: /** 0.64.0: «الإنشاء والابتهالات» — مدخل الدرج «الإنشاء والابتهالات» بقى بيفتح شاشة (كان بيرجع على الرئيسية). */
MainActivity.kt:174: /** 0.88.0: المشغل الصوتي الموحّد (قرآن / ابتهالات / إذاعات). */
MainActivity.kt:586: // 0.88.0: المشغل الصوتي الموحّد — أي شاشة تطلب فتحه من AudioPlayback.requestOpenPlayer.
MainActivity.kt:625: // 0.88.7: مدخل «المشغل الصوتي» من الدرج — شاشة المشغل الموحّد مباشرة.
net/RemoteData.kt:57: * 0.58.0: waaz() — تواشيح وإنشاد (كشك/الحويني/حسان) من waaz.json لشاشة «الإنشاء والابتهالات».
net/RemoteData.kt:228: /** الإذاعات القرآنية المتأكدة من radios.json (بس اللي بيرجع 200). */
net/RemoteData.kt:231: /** 0.58.0: تواشيح وإنشاد من waaz.json — لشاشة «الإنشاء والابتهالات». */
ui/IbtihalatScreen.kt:48: * 0.60.0 — شاشة «الابتهالات» المستقلة.
ui/IbtihalatScreen.kt:79: text = "الابتهالات",
ui/IbtihalatScreen.kt:129: title = "الابتهالات مش متاحة",
ui/IbtihalatScreen.kt:130: message = "ملف الابتهالات مش موجود في النسخة دي — جرّب تحديث التطبيق.",
ui/Controls.kt:38: * عناصر مشتركة بين شاشات القرآن والإذاعات والأذكار:
ui/FaithShell.kt:52: * 0.67.0 — إعادة بناء هيكل شاشات الدين (الإذاعات / الابتهالات / القرّاء / الوعظ)
ui/FaithShell.kt:514: "radio" to "الإذاعات",
ui/FaithShell.kt:515: "ebtihalat" to "الابتهالات",
ui/FaithShell.kt:517: "waaz" to "الإنشاء والابتهالات",
ui/SatelliteLabels.kt:10: * اسم القمر بالعربي لو معروف، والدرجة من غير كسر صفري، والتردد على الترميز
ui/SatelliteLabels.kt:27: /** آخر جزء في اسم القمر: الدرجة والاتجاه («7.0W»، «26.0E»). */
ui/SatelliteLabels.kt:55: /** اسم القمر بالعربي + الدرجة؛ اللي مش في القايمة بيتكتب زي ما هو. */
ui/ScreenStates.kt:47: * الإذاعات، الابتهالات، الأذكار، المفضلة، الإعدادات، فحص النظام.
ui/RadioScreen.kt:36: * 0.60.0 — شاشة «الإذاعات» بالتصميم الموحّد (رندر radio-v1).
ui/RadioScreen.kt:116: title = "الإذاعات",
ui/RadioScreen.kt:132: label = "بنجيب الإذاعات…",
ui/RadioScreen.kt:138: title = "قايمة الإذاعات مش واصلة",
ui/AudioBar.kt:43: * (القرّاء / الابتهالات / الإذاعات / الوعظ / القرآن) وبيكمل شغل وهو بيتنقل.
ui/AboutScreen.kt:210: "0.60.0" to "شاشة «الابتهالات» المستقلة من صف التطبيقات، وتنظيف الكود الميت والفروع القديمة",
ui/AboutScreen.kt:211: "0.58.0" to "زرار الرجوع شغال في كل الشاشات: المشغّل بيخفي الشرائط الأول وبعدين يقفل ويرجع للقنوات، والدرج الجانبي بيتقفل بالرجوع، والرئيسية مابتخرجش 
ui/AboutScreen.kt:221: "أرشيف الإنترنت" to "الابتهالات",
ui/AboutScreen.kt:224: "mp3quran" to "القرّاء والسور والإذاعات القرآنية",
ui/WaazScreen.kt:36: * 0.60.0 — شاشة «الإنشاء والابتهالات» بقت شاشة مستقلة بالتصميم الموحّد (رندر waaz-v1).
ui/WaazScreen.kt:99: title = "الإنشاء والابتهالات",
ui/MushafScreen.kt:627: LightChip(label = "الإذاعات", selected = false, ink = ink, gold = gold, border = border, card = card, onAction = onOpenRadios)
ui/QuranScreen.kt:66: *   • تبويب «التلاوة» لقايمة القرّاء والاستماع، وتبويب «الإذاعات».
ui/QuranScreen.kt:197: ChipButton(label = "الإذاعات", selected = false, onAction = onOpenRadios)
ui/EbtihalatScreen.kt:32: * 0.60.0 — شاشة «الابتهالات» بنفس الهيكل الموحّد.
ui/EbtihalatScreen.kt:79: title = "الابتهالات",
ui/EbtihalatScreen.kt:96: hint = "ملف الابتهالات مش مقروء في النسخة دي — حاول تاني، ولو فضل فاضي حمّل النسخة من جديد.",
ui/AudioPlayerScreen.kt:102: label = "الابتهالات",
ui/AudioPlayerScreen.kt:110: label = "الإنشاء والابتهالات",
ui/AudioPlayerScreen.kt:118: label = "الإذاعات",
ui/AudioPlayerScreen.kt:126: label = "المشغل الصوتي",
ui/AudioPlayerScreen.kt:176: FaithChip(label = "الابتهالات", selected = false, onAction = { onOpenRoute("ibtihalat") })
ui/AudioPlayerScreen.kt:177: FaithChip(label = "الإذاعات", selected = false, onAction = { onOpenRoute("radio") })
ui/HomeScreen.kt:221: /** الدرج الجانبي. */
ui/HomeScreen.kt:373: // 0.79.0: الدرج قصير وواضح — 13 مدخل بس. الترتيب والهدافين والأهداف والاسيست
ui/HomeScreen.kt:375: // والأذكار ليها مداخل جوه شاشاتها. «الرئيسية» من غير مسار: بتقفل الدرج وبترجع للرئيسية.
ui/HomeScreen.kt:384: MenuItem("الابتهالات", ready = true, route = "ibtihalat"),
ui/HomeScreen.kt:385: MenuItem("الإذاعات", ready = true, route = "radio"),
ui/HomeScreen.kt:386: MenuItem("الإنشاء والابتهالات", ready = true, route = "waaz"),
ui/HomeScreen.kt:387: MenuItem("المشغل الصوتي", ready = true, route = "audioplayer"),
ui/HomeScreen.kt:457: // 0.58.0: الرجوع الأول بيقفل الدرج الجانبي لو مفتوح، وبعد كده بيتعامل
ui/HomeScreen.kt:1008: /** الدرج: عرض 240dp، صف 32dp، خط 13sp (0.38.0). */
data/WeatherRepository.kt:59: /** اتجاهات الريح بالعربي، بترتيب الدرجات من الشمال مع عقارب الساعة. */
data/WeatherRepository.kt:161: /** «شمال شرق» من الدرجات. */
data/MatchExtras.kt:17: * - `waaz.json`: منشدين وتواشيحهم لشاشة «الإنشاء والابتهالات».
data/MatchExtras.kt:95: /** منشد وتواشيحه لشاشة «الإنشاء والابتهالات». */
data/MatchExtras.kt:342: // الإنشاء والابتهالات — waaz.json
data/AudioPlayback.kt:21: EBTH("الابتهالات"),
data/AudioPlayback.kt:22: WAAZ("الإنشاء والابتهالات"),
data/AudioPlayback.kt:23: RADIO("الإذاعات"),
data/AudioPlayback.kt:24: OTHER("المشغل الصوتي"),
data/AudioPlayback.kt:38: * positionMs/durationMs بتتحدّث كل 400ms والقيمة بتاعت الإذاعات المباشرة
data/Ibtihalat.kt:8: * 0.60.0 — «الابتهالات»: قايمة ابتهالات صوتية محفوظة في assets/ibtihalat.json.
data/EbtihalatRepository.kt:8: * 0.60.0 — ابتهال واحد في شاشة «الابتهالات».
diagnostics/Diagnostics.kt:39: * بيتشغّل من شاشة «فحص النظام» (الدرج + الإعدادات)، وبيبلّغ عن كل عنصر لوحده
diagnostics/Diagnostics.kt:112: Probe("d_radios", "الإذاعات (radios)", "radios.json"),
diagnostics/Diagnostics.kt:116: Probe("d_waaz", "الإنشاء والابتهالات (waaz)", "waaz.json"),
total hits: 69