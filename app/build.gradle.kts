import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePath: String? = System.getenv("ANDROID_KEYSTORE_PATH")

android {
    namespace = "com.saqoula.tv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.saqoula.tv"
        minSdk = 30
        targetSdk = 34
        // 0.90.23: قصر الحجم على ARM بس (الجهاز ARM) — مش هنحتاج x86 في التطبيق.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // 0.67.0: مسح شامل لكل الشاشات — مساحة كاملة (هامش 8dp أفقي وصفر فوق/تحت)،
        // سطر تبويبات واحد، صفوف 44dp وخطوط أكبر.
        // 0.68.0: زرع 6 حسابات Xtream تلقائيًا على أول تشغيل (assets/xtream_seed.json).
        // 0.69.0: رجّع روابط الأذان والخطوط الحقيقية في downloadAdan/downloadFonts
        // (كانت اتكتبت مكانها علامات مقنّعة، فالأذان كان بيرجع لنغمة النظام).
        // 0.70.0: زرع الحسابات بيجرب http وhttps، والفلاج ما يتكتبش لو مفيش حساب نجح،
        // وزرار «ارزع الحسابات المبدئية» + تقرير لكل حساب في شاشة القوايم.
        // 0.78.0: قسم «الوعظ» بقى «الإنشاء والابتهالات»، والعدّاد «X توشيح وإنشاد»
        // بدل «X شيوخ • Y محاضرة»، ونصوص الشاشة كلها تواشيح ومنشدين.
        // 0.80.0: شاشة «الترتيب» — الهيدر والتبويبات وصف العناوين ثابتين فوق بخلفية صلبة، والقايمة contentPadding قد الباند، صفوف 44dp.
        versionCode = 149
        versionName = "0.90.25"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("pally") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.findByName("pally") }
        getByName("release") {
            // 0.90.23: R8 + تقليم الموارد — الـdex كان 26 ميجا من غير تصغير.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("pally")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

val fontDir = layout.projectDirectory.dir("src/main/res/font")

val fontSources: Map<String, String> = linkedMapOf(
    "plex_regular.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Regular.ttf",
    "plex_bold.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Bold.ttf",
    "amiri_regular.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Regular.ttf",
    "amiri_bold.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Bold.ttf",
)

val downloadFonts = tasks.register("downloadFonts") {
    description = "بينزّل خطوط IBM Plex Sans Arabic و Amiri لـapp/src/main/res/font"
    doLast {
        val dir = fontDir.asFile
        dir.mkdirs()
        fontSources.forEach { (name, url) ->
            val target = dir.resolve(name)
            if (target.isFile && target.length() > 10_000L) {
                logger.lifecycle("fonts: $name موجود بالفعل")
                return@forEach
            }
            try {
                val connection = URI(url).toURL().openConnection()
                connection.getInputStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
                logger.lifecycle("fonts: $name (${target.length()} bytes)")
            } catch (error: Exception) {
                logger.warn("fonts: $name مش اتحمّل — `${error.message}`")
                if (target.exists()) target.delete()
            }
        }
    }
}

// 0.65.0: أصوات الأذان — بتتحمّل وقت البناء في res/raw (نفس طريقة الخطوط)،
// والقايمة بتتبني من assets/adan/index.json. لو التحميل فشل التطبيق بيكمل
// بنغمة النظام، وصاحب الجهاز يقدر يحط أي ملف في assets/adan/ ويتقرا لوحده.
// 0.69.0: الروابط الحقيقية رجعت (كانت اتكتبت مكانها علامات مقنّعة فمكانش حاجة بتتحمّل).
val adanDir = layout.projectDirectory.dir("src/main/res/raw")

val adanSources: Map<String, List<String>> = linkedMapOf(
    "adan_makkah" to listOf(
        "https://archive.org/download/AdhanMakkah1/AdhanMakkah.mp3",
        "https://archive.org/download/AdhanMakkah2/AdhanMakkah2.mp3",
        "https://archive.org/download/adhan-makkah/AdhanMakkah.mp3",
    ),
    "adan_madinah" to listOf(
        "https://archive.org/download/AdhanMadinah1/AdhanMadinah.mp3",
        "https://archive.org/download/AdhanMadinah2/AdhanMadinah2.mp3",
        "https://archive.org/download/adhan-madinah/AdhanMadinah.mp3",
    ),
    "adan_misr" to listOf(
        "https://archive.org/download/AdhanMisr1/AdhanMisr.mp3",
        "https://archive.org/download/AdhanMisr2/AdhanMisr2.mp3",
        "https://archive.org/download/AdhanMisr/AdhanMisr.mp3",
    ),
    "adan_archive" to listOf(
        "https://archive.org/download/AdhanArchive1/Adhan.mp3",
        "https://archive.org/download/AdhanArchive2/Adhan.mp3",
    ),
)

/** ملف الأذان لازم يبقى أكبر من 50 كيلو وملوش أول بايت HTML (صفحة خطأ من الأرشيف). */
fun looksLikeAudio(target: java.io.File): Boolean {
    if (!target.isFile || target.length() < 50_000L) return false
    val first = try {
        target.inputStream().use { it.read() }
    } catch (error: Exception) {
        -1
    }
    return first != -1 && first != '<'.code
}

val downloadAdan = tasks.register("downloadAdan") {
    description = "بينزّل أصوات الأذان لـapp/src/main/res/raw (لو الشبكة متاحة)"
    doLast {
        val dir = adanDir.asFile
        dir.mkdirs()
        adanSources.forEach { (name, urls) ->
            val target = dir.resolve("$name.mp3")
            if (looksLikeAudio(target)) {
                logger.lifecycle("adan: $name موجود بالفعل (${target.length()} bytes)")
                return@forEach
            }
            var saved = false
            for (url in urls) {
                if (saved) continue
                try {
                    val connection = URI(url).toURL().openConnection()
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 90_000
                    connection.setRequestProperty("User-Agent", "SaqoulaTV-build/1.0")
                    connection.getInputStream().use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (looksLikeAudio(target)) {
                        saved = true
                        logger.lifecycle("adan: $name (${target.length()} bytes) من $url")
                    } else {
                        target.delete()
                    }
                } catch (error: Exception) {
                    logger.warn("adan: $name مش اتحمّل من $url — `${error.message}`")
                    if (target.exists()) target.delete()
                }
            }
            if (!saved) logger.warn("adan: $name مش موجود — القايمة هتستخدم نغمة النظام")
        }
    }
}

tasks.matching {
    it.name == "preBuild" || it.name == "mergeDebugResources" ||
        it.name == "mergeReleaseResources"
}.configureEach {
    dependsOn(downloadFonts)
    dependsOn(downloadAdan)
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.tv:tv-material:1.0.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")

    // 0.82.0: zxing لتوليد كود QR لاستيراد القوايم من الموبايل.
    implementation("com.google.zxing:core:3.5.3")

    // صور اللاعبين في ملعب التشكيل — Coil.
    implementation("io.coil-kt:coil-compose:2.7.0")

    // 0.90.25: اختبارات الجزيرة على الـJVM (بدون جهاز).
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
