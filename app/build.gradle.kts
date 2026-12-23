plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

android {
    namespace = "app.tune"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.tune"
        minSdk = 26
        targetSdk = 36
        // Bumped by scripts/release.sh.
        versionCode = providers.gradleProperty("tune.versionCode").get().toInt()
        versionName = providers.gradleProperty("tune.versionName").get()

        buildConfigField("String", "GITHUB_REPO", "\"UmarTuranov/tune\"")
    }

    // One APK per CPU type: yt-dlp ships Python and FFmpeg for each, a universal APK is twice as big.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    signingConfigs {
        create("release") {
            // Kept in ~/.gradle/gradle.properties, never in the repo.
            val storePath = providers.gradleProperty("TUNE_STORE_FILE").orNull
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = providers.gradleProperty("TUNE_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("TUNE_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("TUNE_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val release = signingConfigs.getByName("release")
            signingConfig = if (release.storeFile != null) release else signingConfigs.getByName("debug")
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

    packaging {
        // yt-dlp ships Python as .so files that must be extracted on install.
        jniLibs.useLegacyPackaging = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    // Firebase pulls in an old Fragment; the permission request needs 1.3+.
    implementation(libs.androidx.fragment)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kyant.shapes)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.palette)
    implementation(libs.work.runtime)
    implementation(libs.glance.appwidget)

    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)

    testImplementation(libs.junit)
}
