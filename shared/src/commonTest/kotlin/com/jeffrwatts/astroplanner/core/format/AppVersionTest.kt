package com.jeffrwatts.astroplanner.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class AppVersionTest {
    @Test
    fun ciBuildShowsTheBuildNumber() {
        assertEquals("2.0.0 (143)", versionLabel("2.0.0", 143))
    }

    @Test
    fun localBuildShowsDev() {
        assertEquals("2.0.1 (dev)", versionLabel("2.0.1", LOCAL_BUILD_NUMBER))
    }
}
