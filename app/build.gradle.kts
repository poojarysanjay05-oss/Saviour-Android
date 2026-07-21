import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.gms.google-services")
}

// Release signing — credentials live in keystore.properties (git-ignored), so
// no secrets are committed. See keystore.properties.template for the format.
// If the file is absent (e.g. CI without secrets, or a debug-only checkout),
// the release signingConfig is simply left unconfigured.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        load(FileInputStream(keystorePropertiesFile))
    }
}
val hasReleaseKeystore = keystorePropertiesFile.exists()

android {
    namespace = "com.expensetracker.saviour"
    compileSdk = 35

    defaultConfig {
        // Permanent Play Store package name — locked in from the first AAB upload
        // and can never be changed afterwards. Must match the Firebase Android app.
        applicationId = "com.expensetracker.saviour"
        minSdk = 24                                  // Android 7.0 — covers ~98% of devices
        targetSdk = 35
        versionCode = 18
        versionName = "1.0.0"

        vectorDrawables { useSupportLibrary = true }
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            // Use the real release key when keystore.properties is present.
            // Without it, the build still completes but you must sign the AAB
            // before uploading to Play (or add the file and rebuild).
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "full"
            }
        }
        debug {
            isMinifyEnabled = false
            // No applicationIdSuffix — the debug package id stays
            // com.expensetracker.saviour so it matches the Firebase Android app.
            //
            // Sign debug builds with the upload keystore too. Its SHA-1 is already
            // registered in Firebase, so Google Sign-In works in debug without having
            // to register the machine-specific ~/.android/debug.keystore separately.
            // Falls back to the default debug keystore if keystore.properties is absent.
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            // Required for 16 KB page-size alignment (Play Store mandate, Nov 2025).
            // The modern packager lays each .so on a 16 KB boundary so the dynamic
            // linker can mmap them without falling back to compat mode.
            useLegacyPackaging = false
        }
    }
}

dependencies {
    // Compose BOM keeps versions aligned
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Core / lifecycle
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.activity:activity-compose:1.9.2")

    // Compose
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.ui:ui-text-google-fonts")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.0")

    // DataStore (replacement for UserDefaults).
    // 1.1.2+ ships a 16 KB-aligned libdatastore_shared_counter.so.
    implementation("androidx.datastore:datastore-preferences:1.1.3")

    // Security (Keychain equivalent — EncryptedSharedPreferences)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")

    // Firebase (BOM keeps versions aligned)
    implementation(platform("com.google.firebase:firebase-bom:33.3.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-functions-ktx")
    implementation("com.google.firebase:firebase-config-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")

    // Google Sign-In via Credential Manager (modern replacement for GoogleSignIn SDK)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // ML Kit Text Recognition (VisionKit equivalent for receipt OCR).
    //
    // Unbundled (Play Services) variant — the OCR model + native code are
    // delivered and updated through Google Play Services rather than packed
    // into the APK, so there is NO libmlkit_google_ocr_pipeline.so in our
    // bundle and the 16 KB page-size report comes back fully clean.
    //
    // Trade-off vs. the bundled "com.google.mlkit:text-recognition": the model
    // (~few MB) downloads on first use, so the very first receipt scan needs a
    // network connection. The public API is identical — same TextRecognition /
    // TextRecognizerOptions classes — so ReceiptOCR.kt needs no code change.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")

    // CameraX 1.4.x ships a 16 KB-aligned libimage_processing_util_jni.so.
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Pin androidx.graphics:graphics-path to a 16 KB-aligned release. Compose
    // ui-graphics drags in an older 1.0.0 transitively that ships an unaligned
    // libandroidx.graphics.path.so — this explicit dependency forces 1.0.1.
    implementation("androidx.graphics:graphics-path:1.0.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Networking
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Coil (image loading)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Lottie animations
    implementation("com.airbnb.android:lottie-compose:6.5.2")

    // Accompanist permissions
    implementation("com.google.accompanist:accompanist-permissions:0.36.0")

    // WorkManager (background scheduling for daily summaries + savings reminders)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Google Play Billing (subscriptions)
    implementation("com.android.billingclient:billing-ktx:7.1.1")

    // Google Play In-App Updates
    implementation("com.google.android.play:app-update-ktx:2.1.0")

    // Tests
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
