import java.util.Properties
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Release signing lives in keystore.properties (gitignored) pointing at a keystore OUTSIDE the repo.
val ksProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasKeystore = ksProps.getProperty("storeFile") != null

android {
    namespace = "com.yurur.pbstealth"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yurur.pbstealth"
        minSdk = 24
        targetSdk = 35
        versionCode = 140
        versionName = "1.4.0"
        val wvAsset = file("src/main/assets/webview.bin")
        val wvHash = if (wvAsset.exists()) MessageDigest.getInstance("SHA-256")
            .digest(wvAsset.readBytes())
            .joinToString("") { "%02x".format(it) } else ""
        buildConfigField("String", "WEBVIEW_JS_SHA256", "\"$wvHash\"")
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        if (hasKeystore) create("release") {
            storeFile = file(ksProps.getProperty("storeFile"))
            storePassword = ksProps.getProperty("storePassword")
            keyAlias = ksProps.getProperty("keyAlias")
            keyPassword = ksProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            // install on both x86_64 (BlueStacks) and arm64 (real phones / ARM emulator instances)
            ndk { abiFilters += listOf("x86_64", "arm64-v8a") }
        }
        release {
            // customer build: all ABIs from geckoview-omni, R8 obfuscation to slow down cracking
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasKeystore) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// GeckoView drags androidx.media3 1.11 which needs compileSdk 36; we're pinned to 35/AGP8.7.3.
// media3 is only used for DRM/media we never enable, so pin the group to a 35-safe version.
configurations.all {
    resolutionStrategy.eachDependency {
        when (requested.group) {
            "androidx.media3" -> useVersion("1.4.1")          // 1.11 needs compileSdk36
            "androidx.core" -> useVersion("1.15.0")           // 1.19 needs AGP9/SDK37
            "androidx.appcompat" -> useVersion("1.7.0")
            "androidx.lifecycle" -> useVersion("2.8.7")
            "androidx.fragment" -> useVersion("1.8.5")
        }
    }
}

// WebView (Android System WebView / Chromium) variant: no embedded engine AAR - the
// system WebView is used, plus androidx.webkit for document-start JS + message listener.
dependencies {
    implementation(libs.androidx.core.ktx)
    implementation("androidx.webkit:webkit:1.12.1")
}
