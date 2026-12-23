plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.eternal.studystreak"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.eternal.studystreak"
        minSdk = 26
        targetSdk = 35
        // every CI build gets a higher number so Android accepts it as an update
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt() + 10
        versionName = "1.${System.getenv("GITHUB_RUN_NUMBER") ?: "0"}"
    }

    // One fixed key for every build. Without it each CI run signs with a new random key and Android
    // refuses to install a build over the previous one.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "studystreak"
            keyAlias = "studystreak"
            keyPassword = "studystreak"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // On-device OCR (bundled model, works offline). Reads Hindi (Devanagari) and Latin text.
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    // On-device face detection for the optional focus attention check.
    implementation("com.google.mlkit:face-detection:16.1.7")
}
