import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Release signing + AdMob ids live in keystore.properties (gitignored). Without it, release builds are
// unsigned and ads stay off. See docs/RELEASE.md.
val secrets = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
// The first public version is free: no ESF Pro, no paid packs. Set selling=true once the Play account can sell.
// -PfreeEdition shows a debug build the way that release looks.
val sellInRelease = secrets.getProperty("selling") == "true"
// Unlock codes for plans sold outside Google Play: the public half of the seller's key, made by tools/unlock on 31 December 2026.
// The secret half is with the owner and in a secret of Supabase, never here.
// store=code: nothing is sold inside the app at all, plans come only from codes (Google Play doesn't pay sellers in Morocco).
val unlockKey: String = secrets.getProperty("unlockKey") ?: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEyGvgxO6t9GmTzOOfg-1fenLvV7971e3rUslBzaM0aZ6A-KGMsBEu4wiaW8EK5JicrOKj_3U_wLEc_t642Uu-Xw"
val codeOnly = secrets.getProperty("store") == "code"
val adsInRelease = secrets.getProperty("admobAppId") != null && secrets.getProperty("admobRewardedId") != null
// The worldwide board (server/supabase). Its address and key are public. Off in the version for Google Play until the privacy policy
// and the "Data safety" answers name it: worldBoard=true in keystore.properties turns it on there.
val worldUrl = "https://muoahdyuianulfnvbzvy.supabase.co"
val codesUrl = "$worldUrl/functions/v1/smooth-responder"
val worldKey = "sb_publishable_7_zHX9UPbMR0DZibCv3UnQ_PB-KtTQ6"
val worldInRelease = secrets.getProperty("worldBoard") == "true"
val freeDebug = providers.gradleProperty("freeEdition").isPresent
// Google's public test ids (safe to commit; they only ever show test ads).
val testAdMobApp = "ca-app-pub-3940256099942544~3347511713"
val testRewarded = "ca-app-pub-3940256099942544/5224354917"

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.esf.calisthenics"
    compileSdk = 36
    // MediaPipe reads the pose model in place from the APK.
    androidResources { noCompress += "task" }

    defaultConfig {
        applicationId = "com.esf.calisthenics"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "0.9.2"
        // Public address of docs/PRIVACY_POLICY.md. It opens only while the repository is public. The Settings link is hidden while it is empty.
        buildConfigField("String", "PRIVACY_URL", "\"https://github.com/azaza145/esf-calisthenics/blob/main/docs/PRIVACY_POLICY.md\"")
        // The public address of the privacy policy, for what users write to us.
        buildConfigField("String", "CONTACT_MAIL", "\"poukay57@gmail.com\"")
        // Leads to the form for feedback. The form itself is named in site/build.py, so it can change without a new version.
        buildConfigField("String", "FEEDBACK_URL", "\"https://azaza145.github.io/feedback.html\"")
        buildConfigField("boolean", "OPEN_EDITION", "false")
        buildConfigField("String", "WORLD_URL", if (worldInRelease) "\"$worldUrl\"" else "\"\"")
        buildConfigField("String", "WORLD_KEY", "\"$worldKey\"")
        // Where the app asks for the next code of a subscription (server/supabase/functions/code). Empty while plans don't come as codes.
        buildConfigField("String", "CODES_URL", if (codeOnly) "\"$codesUrl\"" else "\"\"")
        // Native code (3D engine, MediaPipe) only for real phones and 64-bit emulators: 32-bit x86 is
        // only used by old emulators and would add ~22 MB.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    signingConfigs {
        if (secrets.getProperty("storeFile") != null) create("upload") {
            storeFile = rootProject.file(secrets.getProperty("storeFile"))
            storePassword = secrets.getProperty("storePassword")
            keyAlias = secrets.getProperty("keyAlias")
            keyPassword = secrets.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug {
            buildConfigField("boolean", "FAKE_STORE", "true")
            buildConfigField("String", "WORLD_URL", "\"$worldUrl\"")
            // A key for the tests only: its codes open nothing in a release.
            buildConfigField("String", "UNLOCK_KEY", "\"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEGsAGrjLfTVYEpmoO05XjwCQKdniy6LBEuLcQwQeAIpWSF9jtErgVInsjg1lMEZJl1INC660ji5PKZzTaTZbYlg\"")
            buildConfigField("boolean", "CODE_ONLY", "false")
            buildConfigField("boolean", "SELLING", (!freeDebug).toString())
            buildConfigField("boolean", "ADS_ENABLED", (!freeDebug).toString())
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"$testRewarded\"")
            manifestPlaceholders["admobAppId"] = testAdMobApp
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("upload")?.let { signingConfig = it }
            val app = secrets.getProperty("admobAppId")
            val rewarded = secrets.getProperty("admobRewardedId")
            buildConfigField("boolean", "FAKE_STORE", "false")
            // Ads only once real ids are configured; otherwise the "watch a video" option is hidden.
            buildConfigField("boolean", "SELLING", sellInRelease.toString())
            buildConfigField("String", "UNLOCK_KEY", "\"$unlockKey\"")
            buildConfigField("boolean", "CODE_ONLY", codeOnly.toString())
            buildConfigField("boolean", "ADS_ENABLED", adsInRelease.toString())
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"${rewarded ?: testRewarded}\"")
            manifestPlaceholders["admobAppId"] = app ?: testAdMobApp
        }
        // "ESF Open", the owner's personal copy with nothing locked (see OpenEdition). It installs next to the normal
        // app, is signed with the local debug key and never goes to Google Play. Build: ./gradlew :app:assembleOpen
        create("open") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".open"
            versionNameSuffix = "-open"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "OPEN_EDITION", "true")
            buildConfigField("String", "WORLD_URL", "\"$worldUrl\"")
            buildConfigField("boolean", "SELLING", "false")
            buildConfigField("boolean", "ADS_ENABLED", "false")
        }
        // "ESF Codes", to try the unlock codes of the website on a phone before they are sold: like the release with selling=true and
        // store=code, next to the normal app, signed with the local debug key. Never on Google Play. Build: ./gradlew :app:assembleCodes
        create("codes") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".codes"
            versionNameSuffix = "-codes"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "CODES_URL", "\"$codesUrl\"")
            buildConfigField("boolean", "SELLING", "true")
            buildConfigField("boolean", "CODE_ONLY", "true")
            buildConfigField("boolean", "ADS_ENABLED", "false")
        }
    }
    // With store=code nothing is bought in the app either, so it asks for no billing permission.
    if ((!sellInRelease || codeOnly) && !adsInRelease) sourceSets.getByName("release").manifest.srcFile("src/free/AndroidManifest.xml")
    sourceSets.getByName("open").manifest.srcFile("src/free/AndroidManifest.xml")
    sourceSets.getByName("codes").manifest.srcFile("src/free/AndroidManifest.xml")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:assessment"))
    implementation(project(":feature:home"))
    implementation(project(":feature:training"))
    implementation(project(":feature:ranking"))
    implementation(project(":feature:skills"))
    implementation(project(":feature:events"))
    implementation(project(":feature:records"))
    implementation(project(":core:avatar3d"))
    implementation(libs.androidx.core.splashscreen)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.compose.material.icons.extended)
    // v8: ESF Pro + cosmetic packs, optional rewarded video with consent, 9:16 share clips.
    implementation(libs.billing.ktx)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.media3.transformer)
    implementation(libs.media3.effect)
    implementation(libs.media3.common)
    // The world map: free OpenFreeMap tiles, no key.
    implementation(libs.maplibre.android)

    implementation(libs.androidx.core.ktx)
    implementation(libs.zxing.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
