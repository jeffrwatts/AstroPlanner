package com.jeffrwatts.astroplanner.android.journeys

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jeffrwatts.astroplanner.android.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Journeys through the real app, network included: the catalog and the photometry index come
 * from the public bucket, as on a user's phone. Nothing here calls the lookup service, so no
 * App Check token is needed. Waits are generous for a first launch on a slow connection.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AppJourneysTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(TestSiteRule()).around(compose)

    @Test
    fun skyShowsTheNightAtTheChosenSite() {
        // The date header (with its arrows to other nights) appears once the catalog is loaded,
        // with the site on its first line.
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText(TEST_SITE_NAME), TIMEOUT)
    }

    @Test
    fun theSiteLineOpensTheSiteSheet() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.onNode(hasContentDescription("Change observing site", substring = true)).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Observing site"), TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText("Add or edit sites"), TIMEOUT)
    }

    @Test
    fun searchingSkyOpensAnObjectsDetails() {
        compose.waitUntilAtLeastOneExists(hasContentDescription("Next night"), CATALOG_TIMEOUT)
        compose.onNode(hasContentDescription("Search")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Andromeda")
        compose.waitUntilAtLeastOneExists(hasText("Andromeda Galaxy"), TIMEOUT)
        compose.onNode(hasText("Andromeda Galaxy")).performClick()
        // Object Details: its Field of view button, and the night's dark hours at the test site.
        compose.waitUntilAtLeastOneExists(hasText("Field of view"), TIMEOUT)
        compose.waitUntilAtLeastOneExists(hasText("Dark ", substring = true), TIMEOUT)
    }

    @Test
    fun photometrySearchFindsAVariableStar() {
        compose.onNode(hasText("Photometry") and hasClickAction()).performClick()
        openAddScreen(emptyTabButton = "Find a variable star", choice = "Variable star")
        compose.onNode(hasSetTextAction()).performTextInput("MP UMa")
        // The first launch downloads the index (about 0.7 MB) before it can search.
        compose.waitUntilAtLeastOneExists(hasText("MP UMa") and !hasSetTextAction(), INDEX_TIMEOUT)
    }

    @Test
    fun photometryAddOffersCampaigns() {
        compose.onNode(hasText("Photometry") and hasClickAction()).performClick()
        openAddScreen(emptyTabButton = "AAVSO campaigns", choice = "AAVSO campaign")
        // The list, or why there is none yet.
        compose.waitUntilAtLeastOneExists(
            hasText("AAVSO campaigns: researchers", substring = true) or hasText("Downloading the current campaigns", substring = true) or
                hasText("download the next time", substring = true) or hasText("No campaign is asking", substring = true),
            TIMEOUT,
        )
    }

    /** One of the ways to add: the empty tab's own button, or the Add target button's choice once targets are added. */
    private fun openAddScreen(emptyTabButton: String, choice: String) {
        val onEmptyTab = hasText(emptyTabButton) and hasClickAction()
        val addButton = hasText("Add target") and hasClickAction()
        compose.waitUntilAtLeastOneExists(onEmptyTab or addButton, TIMEOUT)
        if (compose.onAllNodes(onEmptyTab).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(onEmptyTab).performClick()
        } else {
            compose.onNode(addButton).performClick()
            compose.waitUntilAtLeastOneExists(hasText(choice), TIMEOUT)
            compose.onNode(hasText(choice)).performClick()
        }
    }

    @Test
    fun toolsOpensBackUpAndRestore() {
        compose.onNode(hasText("Tools") and hasClickAction()).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Back up and restore"))
        compose.onNode(hasText("Back up and restore") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Save a backup"), TIMEOUT)
        compose.onNode(hasText("Restore from a backup") and hasClickAction()).assertExists()
    }

    @Test
    fun feedbackIsTypedAndSent() {
        compose.onNode(hasText("Tools") and hasClickAction()).performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Send feedback"))
        compose.onNode(hasText("Send feedback") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Sent with it"), TIMEOUT)
        compose.onNode(hasSetTextAction()).performTextInput("A test from the device tests.")
        compose.onNode(hasText("Send") and hasClickAction()).performClick()
        // Debug builds have no crash-reporting DSN, so nothing leaves the phone.
        compose.waitUntilAtLeastOneExists(hasText("Development builds don't send feedback."), TIMEOUT)
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Credits"), TIMEOUT)
    }

    @Test
    fun addSiteOpensTheMapAndCancels() {
        compose.onNode(hasText("Tools") and hasClickAction()).performClick()
        compose.onNode(hasText("Sites") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Add site"), TIMEOUT)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Add site"))
        compose.onNode(hasText("Add site") and hasClickAction()).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Search for a place"), TIMEOUT)
        compose.onNode(hasContentDescription("Cancel")).performClick()
        compose.waitUntilAtLeastOneExists(hasText("Add site"), TIMEOUT)
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val CATALOG_TIMEOUT = 60_000L
        const val INDEX_TIMEOUT = 120_000L
    }
}
