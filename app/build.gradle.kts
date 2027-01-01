import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.daz.pianotrainer"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.daz.pianotrainer"
        minSdk = 29
        targetSdk = 35
        versionCode = 24
        versionName = "0.12.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            val envPath = System.getenv("ANDROID_DEBUG_KEYSTORE_PATH")
            if (!envPath.isNullOrBlank()) {
                val ks = file(envPath)
                if (ks.exists()) {
                    storeFile = ks
                    storePassword = "android"
                    keyAlias = "androiddebugkey"
                    keyPassword = "android"
                }
            }
        }
        create("release") {
            val envPath = System.getenv("ANDROID_RELEASE_KEYSTORE_PATH")
            val envStorePw = System.getenv("ANDROID_RELEASE_STORE_PASSWORD")
            val envAlias = System.getenv("ANDROID_RELEASE_KEY_ALIAS")
            val envKeyPw = System.getenv("ANDROID_RELEASE_KEY_PASSWORD")
            if (!envPath.isNullOrBlank() &&
                !envStorePw.isNullOrBlank() &&
                !envAlias.isNullOrBlank() &&
                !envKeyPw.isNullOrBlank()
            ) {
                val ks = file(envPath)
                if (ks.exists()) {
                    storeFile = ks
                    storePassword = envStorePw
                    keyAlias = envAlias
                    keyPassword = envKeyPw
                }
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Use dedicated release signingConfig when configured (CI secrets); fall back to debug for local builds.
            val releaseConfig = signingConfigs.getByName("release")
            signingConfig = if (releaseConfig.storeFile != null) {
                releaseConfig
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    dependenciesInfo {
        // Required by F-Droid: strip Google's encrypted dependency metadata block from APKs/AABs.
        includeInApk = false
        includeInBundle = false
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
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("dev.atsushieno:ktmidi:0.12.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Material 3 Expressive (M3E) stable in 1.5.0
    implementation("androidx.compose.material3:material3:1.5.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
