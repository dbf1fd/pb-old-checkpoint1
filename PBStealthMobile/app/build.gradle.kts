plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.yurur.pbstealth"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yurur.pbstealth"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // test device is x86_64; omni still carries every ABI, so for release drop this
        // filter and ship an AAB — splits give each device its own libxul.
        // shortcut: single-ABI debug for fast boot test, remove filter for all-ABI release
        ndk { abiFilters += listOf("x86_64") }
    }

    buildFeatures { buildConfig = true }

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

// geckoview-omni = ONE artifact, all ABIs (arm64-v8a/armeabi-v7a/x86/x86_64) bundled.
// The per-ABI AARs share a capability and can't coexist; omni is the multi-ABI answer.
val gv = "140.0.20250616215311"   // newest omni that compiles on SDK35/AGP8.7; 162 wants SDK37

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation("org.mozilla.geckoview:geckoview-omni:$gv")
}
