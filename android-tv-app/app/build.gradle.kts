import java.io.File
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.diamondplus.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.diamondplus.player"
        minSdk = 24
        targetSdk = 35
        versionCode = 277
        versionName = "2.7.7"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        val permanentKeystore: File? = run {
            val repoDebugKeystore = rootProject.file("../debug.keystore")
            val b64Keystore = file("signing/diamondplus-debug.keystore.txt")
            when {
                repoDebugKeystore.exists() -> repoDebugKeystore
                b64Keystore.exists() -> {
                    val decodedOut = layout.buildDirectory.file("signing/diamondplus-debug.keystore").get().asFile
                    decodedOut.parentFile.mkdirs()
                    val cleanB64 = b64Keystore.readText(Charsets.UTF_8).replace(Regex("\\s+"), "")
                    decodedOut.writeBytes(Base64.getDecoder().decode(cleanB64))
                    decodedOut
                }
                else -> null
            }
        }
        getByName("debug") {
            if (permanentKeystore != null && permanentKeystore.exists()) {
                storeFile = permanentKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            val customPath = System.getenv("DIAMOND_KEYSTORE_PATH")
            if (!customPath.isNullOrBlank() && file(customPath).exists()) {
                storeFile = file(customPath)
                storePassword = System.getenv("DIAMOND_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("DIAMOND_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("DIAMOND_KEY_PASSWORD") ?: "android"
            } else if (permanentKeystore != null && permanentKeystore.exists()) {
                storeFile = permanentKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Jetpack Compose for TV
    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0")

    // AndroidX Media3 (ExoPlayer)
    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-exoplayer-rtsp:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")

    // Android Auto Car App Library (Full-Screen Surface Video + Browse Templates)
    val carAppVersion = "1.7.0"
    implementation("androidx.car.app:app:$carAppVersion")
    implementation("androidx.car.app:app-projected:$carAppVersion")

    // WorkManager for Background Offline Downloads (Pause / Resume / Progress)
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Room Database
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Retrofit2 + OkHttp3
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Firebase Firestore
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-firestore-ktx")

    // Coil & ZXing QR
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.google.zxing:core:3.5.3")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
}
