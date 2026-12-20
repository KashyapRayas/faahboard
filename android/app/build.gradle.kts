plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.upiaudio"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.upiaudio"
        minSdk = 26
        targetSdk = 35
        // Each build's versionCode is the minutes since 2026-01-01 UTC, so a newer build, stable or test, always
        // installs over an older one (Android refuses to install a lower versionCode). scripts/release.sh names
        // stable builds ("1.0.0"); scripts/test-apk.sh names test builds ("test-<commit>").
        versionCode = (System.currentTimeMillis() / 60_000L - 29_453_760L).toInt()
        versionName = (project.findProperty("appVersionName") as String?) ?: "dev"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the debug key so the APK can be sideloaded without extra setup.
            signingConfig = signingConfigs.getByName("debug")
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

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
}
