import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// Release signing + AdMob ids live in keystore.properties (gitignored). Without it, release builds are
// unsigned and ads stay off. See docs/STORE_LISTING.md.
val secrets = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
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
        versionCode = 8
        versionName = "0.8.0"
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
            buildConfigField("boolean", "ADS_ENABLED", "true")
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
            buildConfigField("boolean", "ADS_ENABLED", (app != null && rewarded != null).toString())
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"${rewarded ?: testRewarded}\"")
            manifestPlaceholders["admobAppId"] = app ?: testAdMobApp
        }
    }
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

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
