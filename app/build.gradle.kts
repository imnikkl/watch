plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.footballwatch"
    // Watch 8 runs Wear OS 6. compileSdk 35 covers the APIs we use; bump if you target newer.
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.footballwatch"
        minSdk = 33            // Wear OS 4+; required for current Health Services / Health Connect on watch
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
}

dependencies {
    // --- Wear Compose UI ---
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.wear.compose:compose-material:1.4.0")
    implementation("androidx.wear.compose:compose-foundation:1.4.0")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // --- Health Services (live exercise tracking on the watch) ---
    implementation("androidx.health:health-services-client:1.1.0-alpha05")
    // Lets us .await() the ListenableFuture results from Health Services
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")

    // --- Health Connect (persist the session; Samsung Health reads from here) ---
    implementation("androidx.health.connect:connect-client:1.1.0-rc02")

    implementation("androidx.core:core-ktx:1.13.1")
}
