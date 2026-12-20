package com.jeffrwatts.astroplanner.android.settings

import org.junit.Test
import kotlin.test.assertEquals

class VersionLabelTest {
    @Test
    fun playBuildShowsTheBuildNumber() {
        assertEquals("2.0.0 (143)", versionLabel("2.0.0", 143))
    }

    @Test
    fun localBuildShowsDev() {
        assertEquals("2.0.1 (dev)", versionLabel("2.0.1", 1))
    }
}
