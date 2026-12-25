import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePath: String? = System.getenv("ZAPPER_KEYSTORE_FILE")

android {
    namespace = "be.zapper.tv"
    compileSdk = 36

    defaultConfig {
        // The emulator check also needs an app that passes for one of the broadcasters.
        applicationId = System.getenv("ZAPPER_TEST_ID") ?: "be.zapper.tv"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("ZAPPER_VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.6.$versionCode"

        // The emulator check points an old copy of the app at a local server instead.
        val testUpdates: String? = System.getenv("ZAPPER_TEST_UPDATES")
        val updates = testUpdates ?: "https://github.com/XMS-Marketing-Sales/zapper/releases/latest/download"
        buildConfigField("String", "UPDATES", "\"$updates\"")
        buildConfigField("String", "TRIAL", "\"${testUpdates ?: "https://github.com/XMS-Marketing-Sales/zapper/releases/download/proef"}\"")
        manifestPlaceholders["cleartext"] = (testUpdates != null).toString()
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("ZAPPER_KEYSTORE_PASSWORD")
                keyAlias = "zapper"
                keyPassword = System.getenv("ZAPPER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.tv:tv-material:1.0.1")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.coil-kt:coil-compose:2.7.0")
}
