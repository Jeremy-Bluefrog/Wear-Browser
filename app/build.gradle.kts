plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.kuo.wearbrowser"
    // Compose 1.13.1 (BOM 2026.12.00) AAR metadata requires compileSdk 37.1+.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.kuo.wearbrowser"
        // Wear OS 6 is API 36. This intentionally excludes older watches.
        minSdk = 36
        // Pixel Watch is arm64; shipping one ABI keeps the bundled
        // GeckoView engine as small as possible.
        ndk {
            abiFilters += "arm64-v8a"
        }
        targetSdk = 36
        // Only ship the locales the UI actually uses (zh-TW + en fallback);
        // Gecko's own locales live in omni.ja and are unaffected.
        resourceConfigurations += listOf("zh-rTW", "en")
        versionCode = 16
        versionName = "3.3"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Compress the ~180 MB of Gecko native libraries in the APK
            // (~95 MB download) instead of storing them uncompressed.
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/**/LICENSE.txt"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)

    // Wear-specific Material 3. Do not add the phone Material 3 artifact.
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.input)

    // Bundled browser engine: Wear OS has no system WebView provider.
    implementation("org.mozilla.geckoview:geckoview-arm64-v8a:162.0.20261204170453")

    // Wear OS Tile (search / continue / bookmarks from the watch face).
    implementation("androidx.wear.tiles:tiles:1.6.2")

    // Phone link over the Wear Data Layer (shared URLs, bookmark sync).
    implementation("com.google.android.gms:play-services-wearable:19.0.0")

    testImplementation(libs.junit)
}
