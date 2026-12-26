package com.jeffrwatts.astroplanner.android.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackStackOpsTest {
    @Test
    fun doubleBackOnRootKeepsTheRoot() {
        val stack = mutableListOf<NavKey>(SkyTonightKey)
        assertFalse(stack.popOrKeepRoot())
        assertFalse(stack.popOrKeepRoot())
        assertEquals(listOf<NavKey>(SkyTonightKey), stack)
    }

    @Test
    fun doubleBackFromOneScreenStopsAtRoot() {
        val stack = mutableListOf<NavKey>(SkyTonightKey, SettingsKey)
        assertTrue(stack.popOrKeepRoot())
        assertFalse(stack.popOrKeepRoot())
        assertEquals(listOf<NavKey>(SkyTonightKey), stack)
    }

    @Test
    fun popToRootLeavesOnlyTheRoot() {
        val stack = mutableListOf<NavKey>(SkyTonightKey, SettingsKey, JupiterKey(1L))
        stack.popToRoot()
        assertEquals(listOf<NavKey>(SkyTonightKey), stack)
    }

    @Test
    fun emptyRestoredStackIsReseeded() {
        val stack = mutableListOf<NavKey>()
        stack.ensureRoot(SkyTonightKey)
        assertEquals(listOf<NavKey>(SkyTonightKey), stack)
        stack.ensureRoot(SkyTonightKey)
        assertEquals(1, stack.size)
    }
}
