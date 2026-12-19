plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.kuo.wearbrowser.phone"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        // Data Layer requires the same package name (and signing key) as
        // the watch app.
        applicationId = "com.kuo.wearbrowser"
        minSdk = 26
        targetSdk = 36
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
}

dependencies {
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
}
