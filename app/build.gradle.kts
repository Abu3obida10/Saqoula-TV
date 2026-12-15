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
        // 0.67.0: مسح شامل لكل الشاشات — مساحة كاملة (هامش 8dp أفقي وصفر فوق/تحت)،
        // سطر تبويبات واحد، صفوف 44dp وخطوط أكبر.
        versionCode = 82
        versionName = "0.67.0"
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
            isMinifyEnabled = false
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
    "cairo_regular.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt%2Cwght%5D.ttf",
    "cairo_bold.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt%2Cwght%5D.ttf",
    "plex_regular.ttf" to "https://raw.githubusercontent.com/IBM/plex/master/IBM-Plex-Sans-Arabic/fonts/complete/ttf/IBMPlexSansArabic-Regular.ttf",
    "plex_bold.ttf" to "https://raw.githubusercontent.com/IBM/plex/master/IBM-Plex-Sans-Arabic/fonts/complete/ttf/IBMPlexSansArabic-Bold.ttf",
    "amiri_regular.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Regular.ttf",
    "amiri_bold.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/amiri/Amiri-Bold.ttf",
)

val downloadFonts = tasks.register("downloadFonts") {
    description = "بينزّل خطوط Cairo و IBM Plex Sans Arabic و Amiri لـapp/src/main/res/font"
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
val adanDir = layout.projectDirectory.dir("src/main/res/raw")

val adanSources: Map<String, List<String>> = linkedMapOf(
    "adan_makkah" to listOf(
        "https://archive.org/download/AdhanMakkah/AdhanMakkah.mp3",
        "https://archive.org/download/AdhanMakkahAlHaram/AdhanMakkah.mp3",
        "https://archive.org/download/adhan-makkah/adhan.mp3",
    ),
    "adan_madinah" to listOf(
        "https://archive.org/download/AdhanMadinah/AdhanMadinah.mp3",
        "https://archive.org/download/AdhanAlMadinah/Adhan.mp3",
        "https://archive.org/download/adhan-madinah/adhan.mp3",
    ),
    "adan_misr" to listOf(
        "https://archive.org/download/AdhanMisr/AdhanMisr.mp3",
        "https://archive.org/download/adhan-misr/adhan.mp3",
        "https://archive.org/download/AdhanEgypt/adhan.mp3",
    ),
    "adan_archive" to listOf(
        "https://archive.org/download/adhan-collection/adhan.mp3",
        "https://archive.org/download/AdhanCollection/adhan.mp3",
    ),
)

val downloadAdan = tasks.register("downloadAdan") {
    description = "بينزّل أصوات الأذان لـapp/src/main/res/raw (لو الشبكة متاحة)"
    doLast {
        val dir = adanDir.asFile
        dir.mkdirs()
        adanSources.forEach { (name, urls) ->
            val target = dir.resolve("$name.mp3")
            if (target.isFile && target.length() > 50_000L) {
                logger.lifecycle("adan: $name موجود بالفعل")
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
                    if (target.length() > 50_000L) {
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
}
