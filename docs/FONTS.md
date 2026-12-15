# الخطوط في Saqoula TV

التطبيق بيجي معه تلات خطوط عربية، وكلها مفتوحة المصدر بترخيص SIL Open Font License 1.1 (OFL).
الملفات بتتحمّل مرة واحدة وقت البناء (مش من النت على التلفزيون) عن طريق task اسمه `downloadFonts`
في `app/build.gradle.kts`، وبتتخزن في `app/src/main/res/font/` وبعدها بتتحوّل موارد عادية في الـAPK.

| الخيار في الإعدادات | الملفات في `res/font` | المصدر | الترخيص |
| --- | --- | --- | --- |
| Cairo | `cairo_regular.ttf` / `cairo_bold.ttf` | https://github.com/google/fonts/tree/main/ofl/cairo | OFL 1.1 — https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/OFL.txt |
| IBM Plex Sans Arabic | `plex_regular.ttf` / `plex_bold.ttf` | https://github.com/google/fonts/tree/main/ofl/ibmplexsansarabic | OFL 1.1 — https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsansarabic/OFL.txt |
| Amiri | `amiri_regular.ttf` / `amiri_bold.ttf` | https://github.com/google/fonts/tree/main/ofl/amiri | OFL 1.1 — https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/OFL.txt |

روابط التحميل المباشرة اللي بيستخدمها البناء:

- Cairo (ملف variable بيغطي كل الأوزان): https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt%2Cwght%5D.ttf
- IBM Plex Sans Arabic Regular: https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Regular.ttf
- IBM Plex Sans Arabic Bold: https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Bold.ttf
- Amiri Regular: https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Regular.ttf
- Amiri Bold: https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Bold.ttf

## لو التحميل فشل

الـtask بيكمّل من غير ما يوقف البناء. في الحالة دي ملفات `res/font` مش هتتولد، والتطبيق:

- بيشتغل عادي بخط النظام.
- بيعرض خيارات الخطوط في الإعدادات معطّلة (مكتوب جانبها «مش متاح»)، لأن التطبيق بيدوّر على المورد
  بالاسم (`cairo_regular` … إلخ) ولو مش موجود بيرجع لخط النظام بدل ما يعمل كراش.

عشان تتأكد إن الخطوط دخلت الـAPK: شوف سطر `fonts:` في لوج خطوة `Build APKs` في GitHub Actions.
