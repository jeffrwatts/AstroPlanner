package com.jeffrwatts.astroplanner.android.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.jeffrwatts.astroplanner.android.addobject.AddObjectRoute
import com.jeffrwatts.astroplanner.android.alignment.PolarAlignmentRoute
import com.jeffrwatts.astroplanner.android.fieldofview.FieldOfViewRoute
import com.jeffrwatts.astroplanner.android.jupiter.JupiterRoute
import com.jeffrwatts.astroplanner.android.objectdetails.ObjectDetailsRoute
import com.jeffrwatts.astroplanner.android.settings.SettingsRoute
import com.jeffrwatts.astroplanner.android.skytonight.SkyTonightRoute
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** The app's destinations. Each key is one screen; arguments, when needed, are its fields. */
@Serializable
data object SkyTonightKey : NavKey

@Serializable
data object SettingsKey : NavKey

/** Rough polar alignment with the phone's orientation sensors. */
@Serializable
data object PolarAlignmentKey : NavKey

/** One object's details for the night containing [timeEpochMillis] (the time Sky Tonight showed). */
@Serializable
data class ObjectDetailsKey(val objectId: String, val timeEpochMillis: Long) : NavKey

/** Look up an object outside the catalog, starting from [query]; opens results for the night of [timeEpochMillis]. */
@Serializable
data class AddObjectKey(val query: String, val timeEpochMillis: Long) : NavKey

/** A deep-sky object's survey image under the active equipment's camera frame. */
@Serializable
data class FieldOfViewKey(val objectId: String) : NavKey

/** Jupiter, its moons and the Great Red Spot, opening at [timeEpochMillis] (the time details showed). */
@Serializable
data class JupiterKey(val timeEpochMillis: Long) : NavKey

/**
 * The app's navigation (ADR 0014). The back stack is a list the app owns: navigating adds or
 * removes keys, and [NavDisplay] shows the last one. It is saved across configuration changes
 * and process death.
 *
 * Decorators give each entry its own saved UI state and its own `ViewModelStore`, so a screen's
 * ViewModel lives while the screen is on the stack and is cleared when it is popped.
 */
@Composable
fun AstroPlannerNavigation() {
    val backStack = rememberNavBackStack(SkyTonightKey)
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<SkyTonightKey> {
                SkyTonightRoute(
                    onOpenSettings = { backStack.add(SettingsKey) },
                    onOpenAlignment = { backStack.add(PolarAlignmentKey) },
                    onOpenObject = { id, time -> backStack.add(ObjectDetailsKey(id, time.toEpochMilliseconds())) },
                    onLookUpOnline = { query, time -> backStack.add(AddObjectKey(query, time.toEpochMilliseconds())) },
                )
            }
            entry<AddObjectKey> { key ->
                AddObjectRoute(
                    initialQuery = key.query,
                    onBack = { backStack.removeLastOrNull() },
                    onOpenObject = { id, replace ->
                        // Once saved, Back from the details returns to Sky Tonight, not to the lookup.
                        if (replace) backStack.removeLastOrNull()
                        backStack.add(ObjectDetailsKey(id, key.timeEpochMillis))
                    },
                )
            }
            entry<ObjectDetailsKey> { key ->
                ObjectDetailsRoute(
                    objectId = key.objectId,
                    time = Instant.fromEpochMilliseconds(key.timeEpochMillis),
                    onBack = { backStack.removeLastOrNull() },
                    onOpenFieldOfView = { backStack.add(FieldOfViewKey(key.objectId)) },
                    onOpenJupiter = { time -> backStack.add(JupiterKey(time.toEpochMilliseconds())) },
                )
            }
            entry<JupiterKey> { key ->
                JupiterRoute(
                    time = Instant.fromEpochMilliseconds(key.timeEpochMillis),
                    onBack = { backStack.removeLastOrNull() },
                )
            }
            entry<FieldOfViewKey> { key ->
                FieldOfViewRoute(objectId = key.objectId, onBack = { backStack.removeLastOrNull() })
            }
            entry<PolarAlignmentKey> {
                PolarAlignmentRoute(
                    onBack = { backStack.removeLastOrNull() },
                    onOpenSettings = { backStack.add(SettingsKey) },
                )
            }
            entry<SettingsKey> {
                SettingsRoute(onBack = { backStack.removeLastOrNull() })
            }
        },
    )
}
