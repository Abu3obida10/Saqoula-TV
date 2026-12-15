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
        versionCode = 41
        versionName = "0.41.0"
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

    // 0.17.0: BuildConfig Ù„Ø§Ø²Ù… ÙŠØ¨Ù‚Ù‰ Ù…ÙØ¹Ù‘Ù„ Ø¹Ø´Ø§Ù† Updater ÙŠÙ‚Ø±Ø£ VERSION_NAME / VERSION_CODE.
    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// -----------------------------------------------------------------------------
// 0.17.0: ØºØ·ÙˆØ· Ø¹Ø±Ø¨ÙŠØ© Ù…ÙØªÙˆØ­Ø© Ø§Ù„Ù…Ø­Ø¯Ø± (OFL) Ø¨ØªØªØ­Ù…Ù‘Ù„ Ù…Ø±Ø© ÙˆØ§Ø­Ø¯Ø© ÙˆÙ‚Øª Ø§Ù„Ø¨Ù†Ø§Ø¡ Ù„Ù€\™\ËÙ›Û‚‹ËÈ6av`vb¶-6(öbˆ6*¶+vavb¶a6avaˆ6)öa6a¶*ˆ6.va6bH6)öa6*¶a6`v,¶b¶b6a¶#6b6a6b6)öa6*¶+vavb¶a6`v-6a6)öa6*6a¶)ö(H6*6b¶`öava6b6)öa6*¶-ö*6b¶`ˆ6*6b¶,v+6.B‹ËÈ6a6+¶-È6)öa6a¶.6)öaH6av.H6)vaˆ6+¶b¶)ö,v)ö*ˆ6)öa6+¶-öb6-È6*¶*6`¶bH6av.v-ödva6*H
6-6b6`HØÜËÑ“Ó•Ë›Y
K‚‹ËÈKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKKB‚˜[›Û\ˆH^[İ]œ›Ú™Xİ\™XİÜK™\ŠœÜ˜ËÛXZ[‹Ü™\ËÙ›ÛŠB‚˜[›ÛÛİ\˜Ù\ÎˆX\İš[™Ëİš[™ÏˆH[šÙYX\ÙŠˆ˜ØZ\›×Ü™Yİ[\‹ˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›ØØZ\›ËĞØZ\›ÉMPœÛ	LİÙÚ	MQˆ‹ˆ˜ØZ\›×Ø›ÛˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›ØØZ\›ËĞØZ\›ÉMPœÛ	LİÙÚ	MQˆ‹ˆœ^Ü™Yİ[\‹ˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›ÚX›\^Ø[œØ\˜XšXËÒP“T^Ø[œĞ\˜XšXËT™Yİ[\‹ˆ‹ˆœ^Ø›ÛˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›ÚX›\^Ø[œØ\˜XšXËÒP“T^Ø[œĞ\˜XšXËP›Ûˆ‹ˆ˜[Z\šWÜ™Yİ[\‹ˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›Ø[Z\šKĞ[Z\šKT™Yİ[\‹ˆ‹ˆ˜[Z\šWØ›ÛˆˆÈšÎ‹ËÙÚ]X‹˜ÛÛKÙÛÛÙÛKÙ›ÛËÜ˜]ËÛXZ[‹ÛÙ›Ø[Z\šKĞ[Z\šKP›Ûˆ‹ŠB‚˜[İÛ›ØY›ÛÈH\ÚÜËœ™YÚ\İ\Š™İÛ›ØY›ÛÈŠHÂˆ\ØÜš\[ÛˆH¶*6b¶a¶,¶dva6+¶-öb6-ÈØZ\›È6b6b¶*6at(^Ø[œÈ\˜XšXÈ6b[Z\šH6a6a6`\ÜÜ˜ËÛXZ[‹Ü™\ËÙ›Û‚ˆÓ\İÂˆ˜[\ˆH›Û\‹˜\Ñš[Bˆ\‹›ZÙ\œÊ
Bˆ›ÛÛİ\˜Ù\Ë™›Ü‘XXÚÈ
˜[YK\›
HO‚ˆ˜[\™Ù]H\‹œ™\ÛÛ™J˜[YJBˆYˆ
\™Ù]š\Ñš[H	‰ˆ\™Ù]›[™İ

HˆLÌ
HÂˆÙÙÙ\‹›Y™XŞXÛJ™›ÛÎˆ	˜[YH6avb6+6b6+È6*6)öa6`v.va6*6,ö)ö*6`ˆŠBˆ™]\››Ü‘XXÚˆBˆHÂˆ˜[ÛÛ›™Xİ[ÛˆHT’J\›
KÕT“

K›Ü[ÛÛ›™Xİ[ÛŠ
BˆÛÛ›™Xİ[Û‹™Ù][œ]İ™X[J
K\ÙHÈ[œ]O‚ˆ\™Ù]›İ]]İ™X[J
K\ÙHÈİ]]Oˆ[œ]˜ÛÜUÊİ]]
HBˆBˆÙÙÙ\‹›Y™XŞXÛJ™›ÛÎˆ	˜[YH
	İ\™Ù]›[™İ

_H]\ÊHŠBˆHØ]Ú
\œ›Üˆ^Ù\[ÛŠHÂˆÙÙÙ\‹Ø\›Š™›ÛÎˆ	˜[YH6av-6)ö*¶+vavdva8 %	Ù\œ›Ü‹›Y\ÜØYÙ_HŠBˆYˆ
\™Ù]™^\İÊ
JH\™Ù]™[]J
BˆBˆBˆBŸB‚\ÚÜË›X]Ú[™ÈÈ]›˜[YHOHœ™PZ[ˆ]›˜[YHOH›Y\™ÙQXYÔ™\Ûİ\˜Ù\Èˆ]›˜[YHOH›Y\™ÙT™[X\ÙT™\Ûİ\˜Ù\ÈˆBˆ˜ÛÛ™šYİ\™QXXÚÈ\[™ÓÛŠİÛ›ØY›ÛÊHB‚™\[™[˜ÚY\ÈÂˆ[\[Y[][ÛŠ˜[™›ÚY˜ÛÜ™N˜ÛÜ™KZİŒKŒLËŒHŠBˆ[\[Y[][ÛŠ˜[™›ÚY˜Xİ]š]N˜Xİ]š]KXÛÛ\ÜÙNŒKKŒˆŠBˆ[\[Y[][ÛŠ˜[™›ÚY›Y™XŞXÛN›Y™XŞXÛK\[[YKXÛÛ\ÜÙNŒ‹ˆŠB‚ˆ[\[Y[][ÛŠ]›Ü›J˜[™›ÚY˜ÛÛ\ÜÙN˜ÛÛ\ÜÙKX›ÛNŒŒŒKŒŠJBˆ[\[Y[][ÛŠ˜[™›ÚY˜ÛÛ\ÜÙKZNZHŠBˆ[\[Y[][ÛŠ˜[™›ÚY˜ÛÛ\ÜÙK™›İ[™][Û™›İ[™][ÛˆŠBˆ[\[Y[][ÛŠ˜[™›ÚY˜ÛÛ\ÜÙK˜[š[X][Û˜[š[X][ÛˆŠBˆ[\[Y[][ÛŠ˜[™›ÚY‹[X]\šX[ŒKŒŒŠB‚ˆ[\[Y[][ÛŠ›Ü™Ëš™]œ˜Z[œËšÛİ[šÛİ[XÛÜ›İ][™\ËX[™›ÚYŒKŒHŠB‚ˆËÈŒÍ‹Œˆ6)ö,ö*¶*öa¶)ö(H6av`¶-vb6+È6avaˆ6`¶)ö.v+ö*H0ªöav`vb¶-6av`ö*¶*6)ö*°®È8 %6av-6.¶aYYXLÈ^Ô^Y\ˆ6av`ö)öa‚ˆËÈšY[ÕšY]È6.v-6)öaˆ6)öa6+6b6+ö*Köav,ö)ö,H6)öa6-vb6*‹ö)öa6*¶,v+6av*Kö)öa6,ö,v.v*H
6-6b6`HØÜËÔVQT‹›Y
K‚ˆ[\[Y[][ÛŠ˜[™›ÚY›YYXLÎ›YYXLËY^Ü^Y\ŒKŒHŠBˆ[\[Y[][ÛŠ˜[™›ÚY›YYXLÎ›YYXLËY^Ü^Y\‹ZÎŒKŒHŠBˆ[\[Y[][ÛŠ˜[™›ÚY›YYXLÎ›YYXLË]ZNŒKŒHŠBŸB