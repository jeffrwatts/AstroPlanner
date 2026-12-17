package com.jeffrwatts.astroplanner

import kotlin.test.Test
import kotlin.test.assertEquals

class AppTitleTest {
    @Test
    fun titleIncludesPlatformName() {
        val platform = object : Platform {
            override val name = "TestOS 1"
        }
        assertEquals("AstroPlanner on TestOS 1", appTitle(platform))
    }
}
