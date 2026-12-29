package com.jeffrwatts.astroplanner.ios

import com.jeffrwatts.astroplanner.addsite.AddSiteViewModel
import com.jeffrwatts.astroplanner.backup.BackupViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel
import com.jeffrwatts.astroplanner.feedback.FeedbackTopic
import com.jeffrwatts.astroplanner.feedback.FeedbackViewModel
import com.jeffrwatts.astroplanner.photometry.AddPhotometryTargetsViewModel
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jeffrwatts.astroplanner.addobject.AddObjectViewModel
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentViewModel
import com.jeffrwatts.astroplanner.fieldofview.FieldOfViewViewModel
import com.jeffrwatts.astroplanner.jupiter.JupiterViewModel
import com.jeffrwatts.astroplanner.mylist.MyListViewModel
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsViewModel
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import com.jeffrwatts.astroplanner.tools.EquipmentViewModel
import com.jeffrwatts.astroplanner.tools.SitesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.parameter.parametersOf
import kotlin.time.Instant

/**
 * The shared ViewModels of one SwiftUI screen. Swift keeps one per screen for as long as the
 * screen is shown and calls [clear] when it goes away; that cancels the ViewModels' coroutines,
 * as Android does when a screen leaves the back stack. Asking twice for the same ViewModel
 * returns the same instance.
 *
 * One function per ViewModel, rather than a generic one, because Swift can't pass a Kotlin
 * class reference; screen arguments (object id, time) are plain values.
 */
class ScreenViewModels : KoinComponent {
    private val owner = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    fun skyTonight(): SkyTonightViewModel = provide { get() }

    fun sites(): SitesViewModel = provide { get() }
    fun siteChoice(): SiteChoiceViewModel = provide { get() }
    fun backup(): BackupViewModel = provide { get() }
    fun equipment(): EquipmentViewModel = provide { get() }

    fun addSite(): AddSiteViewModel = provide { get() }

    fun polarAlignment(): PolarAlignmentViewModel = provide { get() }

    fun myList(): MyListViewModel = provide { get() }

    fun photometry(): PhotometryViewModel = provide { get() }

    /** The variable-star search, or the list of standard fields, to add to the Photometry tab. */
    fun addPhotometryTargets(kind: PhotometryKind): AddPhotometryTargetsViewModel = provide { get { parametersOf(kind) } }

    fun campaigns(): CampaignsViewModel = provide { get() }

    /** Tools › Send feedback. */
    fun feedback(): FeedbackViewModel = provide { get { parametersOf(FeedbackTopic()) } }

    /** Report a problem from a photometry target's details; [openedAtEpochMillis]: the time that screen showed. */
    fun starFeedback(objectId: String, openedAtEpochMillis: Long): FeedbackViewModel =
        provide { get { parametersOf(FeedbackTopic(objectId, openedAtEpochMillis)) } }

    fun campaign(campaignId: Int): CampaignViewModel = provide { get { parametersOf(campaignId) } }

    fun fieldOfView(objectId: String): FieldOfViewViewModel = provide { get { parametersOf(objectId) } }

    /** [openedAtEpochMillis]: the time the screen was opened for (now, or the time being planned). */
    fun objectDetails(objectId: String, openedAtEpochMillis: Long): ObjectDetailsViewModel =
        provide { get { parametersOf(objectId, Instant.fromEpochMilliseconds(openedAtEpochMillis)) } }

    /** [openedAtEpochMillis]: the time the details screen was showing. */
    fun jupiter(openedAtEpochMillis: Long): JupiterViewModel =
        provide { get { parametersOf(Instant.fromEpochMilliseconds(openedAtEpochMillis)) } }

    /** [query]: what was typed in the Sky Tonight search. */
    fun addObject(query: String): AddObjectViewModel = provide { get { parametersOf(query) } }

    /**
     * Clears the ViewModels on the main thread, where they run. Swift calls this from `deinit`,
     * which SwiftUI doesn't promise to run on the main thread, and `ViewModelStore` is not
     * thread-safe.
     */
    fun clear() {
        MainScope().launch(Dispatchers.Main.immediate) { owner.viewModelStore.clear() }
    }

    private inline fun <reified T : ViewModel> provide(crossinline create: () -> T): T =
        ViewModelProvider.create(owner, viewModelFactory { initializer { create() } })[T::class]
}
