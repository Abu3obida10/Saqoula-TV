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
        versionCode = 37
        versionName = "0.37.0"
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

    // 0.17.0: BuildConfig لازم يبقى مفعّل عشان Updater يقرأ VERSION_NAME / VERSION_CODE.
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// ---------------------------------------------------------------------------
// 0.17.0: خطوط عربية مفتوحة المصدر (OFL) بتتحمّل مرة واحدة وقت البناء لـres/font.
// مفيش أي تحميل من النت على التلفزيون، ولو التحميل فشل البناء بيكمل والتطبيق بيرجع
// لخط النظام مع إن خيارات الخطوط تبقى معطّلة (شوف docs/FONTS.md).
// ---------------------------------------------------------------------------

val fontDir = layout.projectDirectory.dir("src/main/res/font")

val fontSources: Map<String, String> = linkedMapOf(
    "cairo_regular.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt%2Cwght%5D.ttf",
    "cairo_bold.ttf" to "https://raw.githubusercontent.com/google/fonts/main/ofl/cairo/Cairo%5Bslnt%2Cwght%5D.ttf",
    "plex_regular.ttf" to "https://raw.githubusercontent.com/IBM/plex/master/packages/plex-sans-arabic/fonts/complete/ttf/IBMPlexSansArabic-Regular.ttf",
    "plex_bold.ttf" to "https://raw.githubusercontent.com/IBM/plex/master/packages/plex-sans-arabic/fonts/complete/ttf/IBMPlexSansArabic-Bold.ttf",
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
                logger.warn("fonts: $name مش اتحمّل — ${error.message}")
                if (target.exists()) target.delete()
            }
        }
    }
}

tasks.matching { it.name == "preBuild" || it.name == "mergeDebugResources" || it.name == "mergeReleaseResources" }
    .configureEach { dependsOn(downloadFonts) }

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

    // 0.36.0: استثناء مقصود من قاعدة «مفيش مكتبات» — مشغل Media3 ExoPlayer مكان
    // VideoView عشان الجودة/مسار الصوت/الترجمة/السرعة (شوف docs/PLAYER.md).
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
}
