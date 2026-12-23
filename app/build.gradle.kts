plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.suna.speaker"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.suna.speaker" // cannot change after the first Play Store upload
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        versionName = "1.8"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // Stored as they are, so the voice can be read straight from the app file.
    androidResources { noCompress += listOf("pack", "woff2") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies { testImplementation("junit:junit:4.13.2") }
