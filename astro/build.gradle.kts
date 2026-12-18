plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

// Astronomy calculations: a vendored copy of Astronomy Engine (io.github.cosinekitty.astronomy,
// see its UPSTREAM.md) plus AstroPlanner's API on top. No app, network or database dependencies.
kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.jeffrwatts.astroplanner.astro"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        withHostTest {}
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            // Replaces the JVM-only `synchronized` in the vendored engine (see UPSTREAM.md).
            implementation(libs.atomicfu)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
