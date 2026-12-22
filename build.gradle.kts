plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.sentry.kmp) apply false
    alias(libs.plugins.sentry.android.gradle) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.skie) apply false
}
