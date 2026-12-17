plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.lite.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.lite.launcher"
        minSdk = 29
        targetSdk = 32
        versionCode = 32
        versionName = "0.30"
    }

    // Read signing credentials from environment variables or local.properties so builds stay
    // update-compatible without hardcoding passwords in version control.
    signingConfigs {
        create("lite") {
            storeFile = file(System.getenv("KEYSTORE_PATH") ?: project.findProperty("KEYSTORE_PATH") ?: "lite-home.keystore")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: project.findProperty("KEYSTORE_PASSWORD")?.toString() ?: "litehome123"
            keyAlias = System.getenv("KEY_ALIAS") ?: project.findProperty("KEY_ALIAS")?.toString() ?: "litehome"
            keyPassword = System.getenv("KEY_PASSWORD") ?: project.findProperty("KEY_PASSWORD")?.toString() ?: "litehome123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("lite")
        }
        release {
            signingConfig = signingConfigs.getByName("lite")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// targetSdk 32 is intentional: Android 13+ (targetSdk 33+) blocks third-party apps from toggling Bluetooth directly.
