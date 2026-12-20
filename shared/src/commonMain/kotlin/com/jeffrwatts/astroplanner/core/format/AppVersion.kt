package com.jeffrwatts.astroplanner.core.format

/**
 * The build number of builds made outside CI: Android's versionCode in androidApp/build.gradle.kts
 * (and iOS's CFBundleVersion, which also defaults to 1). CI builds count up from 101.
 */
const val LOCAL_BUILD_NUMBER = 1

/**
 * "2.0.0 (143)": the version name, then the build number that tells uploads apart and matches the
 * store console, Sentry and the pipeline's "Released" step. Local builds show "2.0.0 (dev)".
 */
fun versionLabel(versionName: String, buildNumber: Int): String =
    "$versionName (${if (buildNumber == LOCAL_BUILD_NUMBER) "dev" else buildNumber})"
