package com.jeffrwatts.astroplanner.android.navigation

import com.jeffrwatts.astroplanner.android.photometry.AddFrom
import com.jeffrwatts.astroplanner.android.photometry.AddPhotometryTargetsRoute
import com.jeffrwatts.astroplanner.android.photometry.CampaignRoute
import com.jeffrwatts.astroplanner.android.photometry.CampaignsRoute
import com.jeffrwatts.astroplanner.android.photometry.PhotometryRoute
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import kotlin.time.Clock
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.jeffrwatts.astroplanner.android.R
import com.jeffrwatts.astroplanner.android.addobject.AddObjectRoute
import com.jeffrwatts.astroplanner.android.addsite.AddSiteRoute
import com.jeffrwatts.astroplanner.android.alignment.PolarAlignmentRoute
import com.jeffrwatts.astroplanner.android.feedback.FeedbackRoute
import com.jeffrwatts.astroplanner.android.fieldofview.FieldOfViewRoute
import com.jeffrwatts.astroplanner.android.jupiter.JupiterRoute
import com.jeffrwatts.astroplanner.android.mylist.MyListRoute
import com.jeffrwatts.astroplanner.android.objectdetails.ObjectDetailsRoute
import com.jeffrwatts.astroplanner.android.skytonight.SkyTonightRoute
import com.jeffrwatts.astroplanner.android.tools.BackupRoute
import com.jeffrwatts.astroplanner.android.tools.CreditsScreen
import com.jeffrwatts.astroplanner.android.tools.EquipmentRoute
import com.jeffrwatts.astroplanner.android.tools.SitesRoute
import com.jeffrwatts.astroplanner.android.tools.ToolsActions
import com.jeffrwatts.astroplanner.android.tools.ToolsIcon
import com.jeffrwatts.astroplanner.android.tools.ToolsRoute
import com.jeffrwatts.astroplanner.core.crashreporting.recordScreen
import com.jeffrwatts.astroplanner.feedback.FeedbackTopic
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** The app's destinations. Each key is one screen; arguments, when needed, are its fields. */
@Serializable
data object SkyTonightKey : NavKey

/** The user's saved objects and framings. */
@Serializable
data object MyListKey : NavKey

/** Variable stars to time and standard fields to calibrate with. */
@Serializable
data object PhotometryKey : NavKey

/** The variable-star search, to add to Photometry. */
@Serializable
data object VariableSearchKey : NavKey

/** The standard fields, to add to Photometry. */
@Serializable
data object StandardFieldsKey : NavKey

/** AAVSO's current campaigns, to add their stars to Photometry. */
@Serializable
data object CampaignsKey : NavKey

/** One AAVSO campaign, by its number. */
@Serializable
data class CampaignKey(val campaignId: Int) : NavKey

/** Polar alignment, sites, equipment and About, as tiles and rows. */
@Serializable
data object ToolsKey : NavKey

/** The device location and saved sites, and the minimum altitude. */
@Serializable
data object SitesKey : NavKey

/**
 * The equipment setups. [addNew] opens the add form straight away and returns when it closes:
 * Field of view's Add equipment button.
 */
@Serializable
data class EquipmentKey(val addNew: Boolean = false) : NavKey

/** Where the app's data and pictures come from. */
@Serializable
data object CreditsKey : NavKey

/** Back up and restore the user's data (#163). */
@Serializable
data object BackupKey : NavKey

/** Tools › Send feedback, or Report a problem from [objectId]'s details at the time they showed. */
@Serializable
data class FeedbackKey(val objectId: String? = null, val timeEpochMillis: Long? = null) : NavKey

/** Add an observing site by moving a map under a pin (ADR 0035). */
@Serializable
data object AddSiteKey : NavKey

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
 * The tabs, in bar order (ADR 0028): the two places to find targets, Sky and Photometry, then the
 * Plan they go into, then Tools. Each has its own back stack, starting at [root]. Sites also opens
 * on another tab's stack when a screen there needs it (the date header's site sheet, for one).
 */
enum class TopLevel(val root: NavKey, @StringRes val label: Int) {
    SKY(SkyTonightKey, R.string.tab_objects),
    PHOTOMETRY(PhotometryKey, R.string.tab_photometry),
    PLAN(MyListKey, R.string.tab_plan),
    TOOLS(ToolsKey, R.string.tab_tools),
}

/**
 * The app's navigation (ADRs 0014 and 0028). Each tab's back stack is a list the app owns:
 * navigating adds or removes keys on the selected tab's stack. All stacks are saved across
 * configuration changes and process death, so a tab keeps its place while another is shown.
 *
 * [NavDisplay] shows Sky's entries, followed by the selected tab's when that is another tab.
 * So Back pops within the tab, then returns to Sky from another tab's first screen, then
 * leaves the app. Selecting the tab already shown returns it to its first screen.
 *
 * Decorators, one set per tab, give each entry its own saved UI state and its own
 * `ViewModelStore`, so a screen's ViewModel lives while the screen is on its tab's stack, also
 * while that tab is hidden, and is cleared when it is popped.
 */
@Composable
fun AstroPlannerNavigation() {
    var selected by rememberSaveable { mutableStateOf(TopLevel.SKY) }
    val stacks: Map<TopLevel, NavBackStack<NavKey>> = mapOf(
        TopLevel.SKY to rememberNavBackStack(SkyTonightKey),
        TopLevel.PHOTOMETRY to rememberNavBackStack(PhotometryKey),
        TopLevel.PLAN to rememberNavBackStack(MyListKey),
        TopLevel.TOOLS to rememberNavBackStack(ToolsKey),
    )
    // State saved while a stack was empty must not reach NavDisplay: reseed it with its root.
    TopLevel.entries.forEach { tab -> stacks.getValue(tab).ensureRoot(tab.root) }
    val entries: Map<TopLevel, List<NavEntry<NavKey>>> = TopLevel.entries.associateWith { tab ->
        val stack = stacks.getValue(tab)
        rememberDecoratedNavEntries(
            stack,
            listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            destinations(stack, selectTab = { selected = it }),
        )
    }
    val shown = entries.getValue(TopLevel.SKY) +
        if (selected == TopLevel.SKY) emptyList() else entries.getValue(selected)

    // The screen on top, for the trail of screens that crash and failure reports carry.
    val top = stacks.getValue(selected).lastOrNull()
    LaunchedEffect(top) { top?.let { recordScreen(screenName(it)) } }

    // A side rail once the window is wide, as in a phone's landscape, where a bottom bar would take a
    // quarter of the height; the bar otherwise.
    val wide = LocalConfiguration.current.screenWidthDp >= RAIL_MIN_WIDTH_DP
    NavigationSuiteScaffold(
        layoutType = if (wide) NavigationSuiteType.NavigationRail else NavigationSuiteType.NavigationBar,
        navigationSuiteItems = {
            TopLevel.entries.forEach { tab ->
                item(
                    selected = tab == selected,
                    onClick = {
                        if (tab == selected) stacks.getValue(tab).popToRoot() else selected = tab
                    },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { Text(stringResource(tab.label)) },
                )
            }
        },
    ) {
        NavDisplay(
            entries = shown,
            onBack = {
                val stack = stacks.getValue(selected)
                if (!stack.popOrKeepRoot()) selected = TopLevel.SKY
            },
        )
    }
}

private const val RAIL_MIN_WIDTH_DP = 600

/**
 * A stable name for each screen in reports. Spelled out, since release builds shorten class names.
 * Catalog ids are kept (they name no one); times and search text are not.
 */
internal fun screenName(key: NavKey): String = when (key) {
    SkyTonightKey -> "Sky"
    MyListKey -> "Plan"
    PhotometryKey -> "Photometry"
    VariableSearchKey -> "Photometry/AddVariable"
    StandardFieldsKey -> "Photometry/AddField"
    CampaignsKey -> "Photometry/Campaigns"
    is CampaignKey -> "Photometry/Campaign ${key.campaignId}"
    ToolsKey -> "Tools"
    SitesKey -> "Tools/Sites"
    is EquipmentKey -> "Tools/Equipment"
    CreditsKey -> "Tools/Credits"
    BackupKey -> "Tools/Backup"
    is FeedbackKey -> if (key.objectId == null) "Tools/Feedback" else "Feedback ${key.objectId}"
    AddSiteKey -> "AddSite"
    PolarAlignmentKey -> "Tools/PolarAlignment"
    is ObjectDetailsKey -> "ObjectDetails ${key.objectId}"
    is AddObjectKey -> "AddObject"
    is FieldOfViewKey -> "FieldOfView ${key.objectId}"
    is JupiterKey -> "Jupiter"
    else -> "Other"
}

private val TopLevel.icon: ImageVector
    get() = when (this) {
        TopLevel.SKY -> NightIcon
        TopLevel.PHOTOMETRY -> LightCurveIcon
        TopLevel.PLAN -> Icons.AutoMirrored.Filled.List
        TopLevel.TOOLS -> ToolsIcon
    }

/** Every screen, as it opens on [stack]: the tab it was reached from. [selectTab] shows another tab. */
private fun destinations(stack: NavBackStack<NavKey>, selectTab: (TopLevel) -> Unit) = entryProvider<NavKey> {
    val openSites: () -> Unit = { stack.add(SitesKey) }
    val back: () -> Unit = { stack.popOrKeepRoot() }
    entry<SkyTonightKey> {
        SkyTonightRoute(
            onOpenSites = openSites,
            onChoosePlace = { stack.add(AddSiteKey) },
            onOpenObject = { id, time -> stack.add(ObjectDetailsKey(id, time.toEpochMilliseconds())) },
            onLookUpOnline = { query, time -> stack.add(AddObjectKey(query, time.toEpochMilliseconds())) },
        )
    }
    entry<MyListKey> {
        MyListRoute(
            onOpenObject = { id, time -> stack.add(ObjectDetailsKey(id, time.toEpochMilliseconds())) },
            onOpenSites = openSites,
            onBrowseObjects = { selectTab(TopLevel.SKY) },
            onGoToPhotometry = { selectTab(TopLevel.PHOTOMETRY) },
        )
    }
    entry<PhotometryKey> {
        PhotometryRoute(
            onOpenObject = { id, time -> stack.add(ObjectDetailsKey(id, time.toEpochMilliseconds())) },
            onAdd = { from ->
                stack.add(
                    when (from) {
                        AddFrom.VARIABLES -> VariableSearchKey
                        AddFrom.FIELDS -> StandardFieldsKey
                        AddFrom.CAMPAIGNS -> CampaignsKey
                    },
                )
            },
            onOpenSites = openSites,
        )
    }
    entry<VariableSearchKey> {
        AddPhotometryTargetsRoute(PhotometryKind.VARIABLE, onBack = back, onOpenObject = { id -> stack.add(ObjectDetailsKey(id, Clock.System.now().toEpochMilliseconds())) })
    }
    entry<StandardFieldsKey> {
        AddPhotometryTargetsRoute(PhotometryKind.STANDARD_FIELD, onBack = back, onOpenObject = { id -> stack.add(ObjectDetailsKey(id, Clock.System.now().toEpochMilliseconds())) })
    }
    entry<CampaignsKey> {
        CampaignsRoute(onBack = back, onOpenCampaign = { stack.add(CampaignKey(it)) })
    }
    entry<CampaignKey> { key ->
        CampaignRoute(
            campaignId = key.campaignId,
            onBack = back,
            onOpenObject = { id -> stack.add(ObjectDetailsKey(id, Clock.System.now().toEpochMilliseconds())) },
        )
    }
    entry<AddSiteKey> {
        AddSiteRoute(onBack = back)
    }
    entry<PolarAlignmentKey> {
        PolarAlignmentRoute(onBack = back, onOpenSites = openSites)
    }
    entry<AddObjectKey> { key ->
        AddObjectRoute(
            initialQuery = key.query,
            onBack = back,
            onOpenObject = { id, replace ->
                // Once saved, Back from the details returns to where the lookup started, not to it.
                if (replace) stack.popOrKeepRoot()
                stack.add(ObjectDetailsKey(id, key.timeEpochMillis))
            },
        )
    }
    entry<ObjectDetailsKey> { key ->
        ObjectDetailsRoute(
            objectId = key.objectId,
            time = Instant.fromEpochMilliseconds(key.timeEpochMillis),
            onBack = back,
            onOpenFieldOfView = { stack.add(FieldOfViewKey(key.objectId)) },
            onOpenJupiter = { time -> stack.add(JupiterKey(time.toEpochMilliseconds())) },
            onOpenCampaign = { stack.add(CampaignKey(it)) },
            onReportProblem = { stack.add(FeedbackKey(key.objectId, key.timeEpochMillis)) },
        )
    }
    entry<JupiterKey> { key ->
        JupiterRoute(time = Instant.fromEpochMilliseconds(key.timeEpochMillis), onBack = back)
    }
    entry<FieldOfViewKey> { key ->
        FieldOfViewRoute(objectId = key.objectId, onBack = back, onAddEquipment = { stack.add(EquipmentKey(addNew = true)) })
    }
    entry<ToolsKey> {
        ToolsRoute(
            ToolsActions(
                onOpenAlignment = { stack.add(PolarAlignmentKey) },
                onOpenSites = openSites,
                onOpenEquipment = { stack.add(EquipmentKey()) },
                onOpenCredits = { stack.add(CreditsKey) },
                onOpenBackup = { stack.add(BackupKey) },
                onSendFeedback = { stack.add(FeedbackKey()) },
            ),
        )
    }
    entry<FeedbackKey> { key ->
        FeedbackRoute(FeedbackTopic(key.objectId, key.timeEpochMillis), onBack = back)
    }
    entry<SitesKey> {
        SitesRoute(onBack = back, onAddSite = { stack.add(AddSiteKey) })
    }
    entry<EquipmentKey> { key ->
        EquipmentRoute(onBack = back, addNew = key.addNew)
    }
    entry<CreditsKey> {
        CreditsScreen(onBack = back)
    }
    entry<BackupKey> {
        BackupRoute(onBack = back)
    }
}
