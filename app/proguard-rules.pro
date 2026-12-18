# Saqoula TV release rules (R8)

# احتفظ بكود التطبيق كله — الـreceivers والـservices اللي في الـmanifest
# والاستدعاءات بالاسم (خطوط/أذان بالـgetIdentifier) ما تتلمسش.
-keep class com.saqoula.tv.** { *; }

# zxing (توليد QR) — مفيش ضرر نسيبه كامل، صغير.
-keep class com.google.zxing.** { *; }

# Media3 / ExoPlayer و Compose و Coil و Coroutines عندهم قواعد جاهزة جوه الـAAR.
# دي بس تحذيرات مكتبات اختيارية مش موجودة عندنا.
-dontwarn androidx.media3.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.jetbrains.annotations.**
-dontwarn javax.annotation.**

# سيب الأسماء والـsignatures عشان أي ريفلكشن جوه المكتبات يفضل شغال.
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
