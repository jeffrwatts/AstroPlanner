package com.jeffrwatts.astroplanner.android.journeys

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jeffrwatts.astroplanner.android.skytonight.LocationNeeded
import com.jeffrwatts.astroplanner.android.theme.AstroPlannerTheme
import com.jeffrwatts.astroplanner.tools.LocationStatus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Objects tab before the app knows where the user is. Shown on its own: in the full app it
 * depends on the device's location and permission, which a test device can't be relied on for.
 */
@RunWith(AndroidJUnit4::class)
class EmptyScreensTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun objectsAsksWhereTheUserObservesFrom() {
        var usedLocation = 0
        var choosePlace = 0
        compose.setContent {
            AstroPlannerTheme { LocationNeeded(LocationStatus.Idle, blocked = false, onUseMyLocation = { usedLocation++ }, onChoosePlace = { choosePlace++ }) }
        }

        compose.onNode(hasText("Where are you observing from?")).assertIsDisplayed()
        compose.onNode(hasText("Choose \"Precise\"", substring = true)).assertIsDisplayed()
        compose.onNode(hasText("Use my location") and hasClickAction()).performClick()
        compose.onNode(hasText("Choose a place") and hasClickAction()).performClick()
        assertEquals(1, usedLocation)
        assertEquals(1, choosePlace)
    }

    @Test
    fun onceThePromptIsDeclinedTheButtonOpensSettings() {
        compose.setContent {
            AstroPlannerTheme { LocationNeeded(LocationStatus.PermissionNeeded, blocked = true, onUseMyLocation = {}, onChoosePlace = {}) }
        }

        compose.onNode(hasText("Turn on location in Settings") and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText("Location is off for AstroPlanner", substring = true)).assertIsDisplayed()
    }
}
