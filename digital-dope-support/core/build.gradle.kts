import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.digitaldope.support.core"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Shared by both apps: the UI kit, Firebase, WebRTC and the Google sign-in helpers.
    api(platform("androidx.compose:compose-bom:2026.09.00"))
    api("androidx.compose.material3:material3")
    api("androidx.compose.ui:ui")
    api("androidx.compose.ui:ui-tooling-preview")
    api("androidx.activity:activity-compose:1.13.0")
    api("androidx.core:core-ktx:1.19.1")

    api(platform("com.google.firebase:firebase-bom:35.1.0"))
    api("com.google.firebase:firebase-auth")
    api("com.google.firebase:firebase-firestore")
    api("com.google.firebase:firebase-storage")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    api("com.google.android.gms:play-services-auth:21.6.0")
    api("io.getstream:stream-webrtc-android:1.3.10")

    api("com.journeyapps:zxing-android-embedded:4.3.0")
    testImplementation("junit:junit:4.13.2")
}
