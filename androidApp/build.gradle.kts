import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    // Navigation keys are @Serializable so the back stack survives process death.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sentry.android.gradle)
}

// Firebase config for App Check (ADR 0025). google-services.json is not committed: the release
// workflow writes it from the play-internal environment, and developers copy it from the Firebase
// console. Without it the app still builds; it just sends lookups without an App Check token.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

// Release signing and the version code come from the environment. CI sets them from secrets in
// the protected "play-internal" GitHub Environment (docs/adr/0009); locally they are usually
// unset, so release builds are unsigned and debug builds are unaffected.
fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

// The Maps SDK key (ADR 0035), restricted in Google Cloud to this app's package names and signing
// certificates. Never committed: developers keep it in local.properties as MAPS_API_KEY, and the
// release workflow sets the MAPS_API_KEY environment variable. Without it the app builds, and the
// add-site map shows no tiles.
val mapsApiKey: String = env("MAPS_API_KEY")
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { file ->
        Properties().apply { file.inputStream().use { load(it) } }.getProperty("MAPS_API_KEY")
    }
    ?: ""

android {
    namespace = "com.jeffrwatts.astroplanner.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // Ships on the existing Play listing of the previous implementation.
        applicationId = "com.islandskiesastro.astroplanner"
        minSdk = libs.versions.android.minSdk.get().toInt()
        // Device tests (src/androidTest): journeys through the real app, on an emulator or Test Lab.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // 1 marks a local build; CI uploads use 100 + the release run number (docs/release.md).
        versionCode = env("ASTROPLANNER_VERSION_CODE")?.toInt() ?: 1
        versionName = providers.gradleProperty("astroplanner.versionName").get()
        // Not a secret: the DSN only says where to send reports and ships inside the app.
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
        buildConfigField("String", "SENTRY_DSN", "\"https://f63f155923eb3039ad4888a3817ef8f6@o4512619805605888.ingest.us.sentry.io/4512619822907392\"")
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
            // Development crashes stay local.
            buildConfigField("String", "SENTRY_DSN", "\"\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testOptions {
        // Robolectric needs Android resources to run Android classes in host tests.
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// The Sentry Android Gradle Plugin is used only to upload R8 mapping files, so release stack
// traces are readable. The SDK itself comes from the Sentry KMP SDK in :shared (docs/adr/0010).
sentry {
    org.set("island-skies-astro")
    projectName.set("astroplanner")
    authToken.set(env("SENTRY_AUTH_TOKEN"))
    includeProguardMapping.set(true)
    // Upload only where a token exists (CI releases); elsewhere the mapping UUID is still embedded.
    autoUploadProguardMapping.set(env("SENTRY_AUTH_TOKEN") != null)
    ignoredBuildTypes.set(setOf("debug"))
    autoInstallation { enabled.set(false) }
    tracingInstrumentation { enabled.set(false) }
    includeSourceContext.set(false)
    telemetry.set(false)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(projects.shared)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    // The tab bar, which becomes a side rail on wide windows (ADR 0028).
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.kotlinx.serialization.json)

    // Object photos: loading, memory and disk caching (ADR 0016).
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // The add-site map (ADR 0035); brings the Play services Maps SDK.
    implementation(libs.maps.compose)

    // Camera preview behind the polar alignment guide (ADR 0019).
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)

    // App Check: Play Integrity proves a Play-installed copy; debug builds use debug tokens (ADR 0025).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.appcheck)
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)

    // Device tests: Compose UI tests driving the real app (docs/testing.md).
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // Compose's test library brings Espresso 3.5, which fails on Android 15 and later.
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.kotlin.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
