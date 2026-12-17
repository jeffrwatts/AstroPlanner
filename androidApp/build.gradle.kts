plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// Release signing and the version code come from the environment. CI sets them from secrets in
// the protected "play-internal" GitHub Environment (docs/adr/0009); locally they are usually
// unset, so release builds are unsigned and debug builds are unaffected.
fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.jeffrwatts.astroplanner.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // Ships on the existing Play listing of the previous implementation.
        applicationId = "com.islandskiesastro.astroplanner"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = env("ASTROPLANNER_VERSION_CODE")?.toInt() ?: 1
        versionName = "2.0.0"
    }

    signingConfigs {
        val keystorePath = env("ASTROPLANNER_KEYSTORE_PATH")
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = env("ASTROPLANNER_KEYSTORE_PASSWORD")
                keyAlias = env("ASTROPLANNER_KEY_ALIAS")
                keyPassword = env("ASTROPLANNER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Lets a debug build sit beside the Play build on the same device.
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(projects.shared)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
}
