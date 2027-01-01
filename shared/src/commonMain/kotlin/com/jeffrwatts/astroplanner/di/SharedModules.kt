package com.jeffrwatts.astroplanner.di

import com.jeffrwatts.astroplanner.addsite.AddSiteViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignViewModel
import com.jeffrwatts.astroplanner.campaigns.CampaignsViewModel
import com.jeffrwatts.astroplanner.campaigns.data.CampaignRepository
import com.jeffrwatts.astroplanner.campaigns.data.OfflineFirstCampaignRepository
import com.jeffrwatts.astroplanner.campaigns.data.network.CampaignNetworkDataSource
import com.jeffrwatts.astroplanner.campaigns.data.network.KtorCampaignNetworkDataSource
import com.jeffrwatts.astroplanner.core.domain.ObserveObjectsUseCase
import com.jeffrwatts.astroplanner.core.sync.StartupSync
import com.jeffrwatts.astroplanner.photometry.AddPhotometryTargetsViewModel
import com.jeffrwatts.astroplanner.photometry.PhotometryViewModel
import com.jeffrwatts.astroplanner.photometry.data.OfflineFirstPhotometryRepository
import com.jeffrwatts.astroplanner.photometry.data.PhotometryRepository
import com.jeffrwatts.astroplanner.photometry.data.local.PhotometryDao
import com.jeffrwatts.astroplanner.photometry.data.network.KtorPhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.KtorPreparationNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PhotometryNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.data.network.PreparationNetworkDataSource
import com.jeffrwatts.astroplanner.photometry.model.PhotometryKind
import com.jeffrwatts.astroplanner.site.data.DefaultPlaceLookupRepository
import com.jeffrwatts.astroplanner.site.data.PlaceLookupRepository
import com.jeffrwatts.astroplanner.site.data.network.OpenMeteoPointDetailsNetworkDataSource
import com.jeffrwatts.astroplanner.site.data.network.PointDetailsNetworkDataSource
import androidx.room.RoomDatabase
import com.jeffrwatts.astroplanner.addobject.AddObjectViewModel
import com.jeffrwatts.astroplanner.alignment.PolarAlignmentViewModel
import com.jeffrwatts.astroplanner.alignment.data.DefaultPointingRepository
import com.jeffrwatts.astroplanner.alignment.data.PointingRepository
import com.jeffrwatts.astroplanner.backup.BackupViewModel
import com.jeffrwatts.astroplanner.backup.data.DefaultUserDataRepository
import com.jeffrwatts.astroplanner.backup.data.UserDataRepository
import com.jeffrwatts.astroplanner.core.coroutines.AppDispatchers
import com.jeffrwatts.astroplanner.core.crashreporting.ErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.SentryErrorReporter
import com.jeffrwatts.astroplanner.core.crashreporting.SentryFeedbackRepository
import com.jeffrwatts.astroplanner.core.database.AstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.database.buildAstroPlannerDatabase
import com.jeffrwatts.astroplanner.core.network.createHttpClient
import com.jeffrwatts.astroplanner.deepsky.data.DeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.OfflineFirstDeepSkyObjectRepository
import com.jeffrwatts.astroplanner.deepsky.data.network.DeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.deepsky.data.network.KtorDeepSkyObjectNetworkDataSource
import com.jeffrwatts.astroplanner.equipment.data.DefaultEquipmentCatalogRepository
import com.jeffrwatts.astroplanner.equipment.data.DefaultEquipmentRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentCatalogRepository
import com.jeffrwatts.astroplanner.equipment.data.EquipmentRepository
import com.jeffrwatts.astroplanner.equipment.data.network.EquipmentListNetworkDataSource
import com.jeffrwatts.astroplanner.equipment.data.network.KtorEquipmentListNetworkDataSource
import com.jeffrwatts.astroplanner.feedback.FeedbackTopic
import com.jeffrwatts.astroplanner.feedback.FeedbackViewModel
import com.jeffrwatts.astroplanner.feedback.data.FeedbackRepository
import com.jeffrwatts.astroplanner.fieldofview.FieldOfViewViewModel
import com.jeffrwatts.astroplanner.image.data.ObjectImageRepository
import com.jeffrwatts.astroplanner.image.data.OfflineFirstObjectImageRepository
import com.jeffrwatts.astroplanner.image.data.network.ImageManifestNetworkDataSource
import com.jeffrwatts.astroplanner.image.data.network.KtorImageManifestNetworkDataSource
import com.jeffrwatts.astroplanner.jupiter.ComputeJupiterNightUseCase
import com.jeffrwatts.astroplanner.jupiter.JupiterViewModel
import com.jeffrwatts.astroplanner.lookup.data.DefaultObjectLookupRepository
import com.jeffrwatts.astroplanner.lookup.data.ObjectLookupRepository
import com.jeffrwatts.astroplanner.lookup.data.network.KtorObjectLookupNetworkDataSource
import com.jeffrwatts.astroplanner.lookup.data.network.ObjectLookupNetworkDataSource
import com.jeffrwatts.astroplanner.mylist.MyListViewModel
import com.jeffrwatts.astroplanner.objectdetails.ComputeObjectNightUseCase
import com.jeffrwatts.astroplanner.objectdetails.ObjectDetailsViewModel
import com.jeffrwatts.astroplanner.planning.data.InMemoryPlanningTimeRepository
import com.jeffrwatts.astroplanner.planning.data.PlanningTimeRepository
import com.jeffrwatts.astroplanner.plans.data.DefaultObjectPlanRepository
import com.jeffrwatts.astroplanner.plans.data.ObjectPlanRepository
import com.jeffrwatts.astroplanner.preferences.data.DefaultObservingPreferencesRepository
import com.jeffrwatts.astroplanner.preferences.data.ObservingPreferencesRepository
import com.jeffrwatts.astroplanner.site.SiteChoiceViewModel
import com.jeffrwatts.astroplanner.site.data.DefaultSiteRepository
import com.jeffrwatts.astroplanner.site.data.SiteRepository
import com.jeffrwatts.astroplanner.skyimage.data.CdnSkyImageSource
import com.jeffrwatts.astroplanner.skyimage.data.SkyImageSource
import com.jeffrwatts.astroplanner.skytonight.ComputeSkyTonightUseCase
import com.jeffrwatts.astroplanner.skytonight.SkyTonightViewModel
import com.jeffrwatts.astroplanner.tools.EquipmentViewModel
import com.jeffrwatts.astroplanner.tools.SitesViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import kotlin.time.Instant

/**
 * Platform-specific bindings: an `HttpClientEngine`, a
 * `RoomDatabase.Builder<AstroPlannerDatabase>` and a `DeviceLocationDataSource`.
 */
internal expect val platformModule: Module

internal val coreModule = module {
    single { AppDispatchers.Platform }
    single { createHttpClient(engine = get()) }
    single<ErrorReporter> { SentryErrorReporter }
    single<FeedbackRepository> { SentryFeedbackRepository }
    single<AstroPlannerDatabase> { get<RoomDatabase.Builder<AstroPlannerDatabase>>().buildAstroPlannerDatabase() }
    // The application scope (ADR 0041): work that outlives every screen. A failed child doesn't cancel the others.
    single { StartupSync(images = get(), campaigns = get(), photometry = get(), scope = CoroutineScope(SupervisorJob() + get<AppDispatchers>().default)) }
}

internal val deepSkyModule = module {
    single<DeepSkyObjectNetworkDataSource> { KtorDeepSkyObjectNetworkDataSource(client = get(), dispatchers = get()) }
    single { get<AstroPlannerDatabase>().deepSkyObjectDao() }
    single { get<AstroPlannerDatabase>().customObjectDao() }
    single<DeepSkyObjectRepository> { OfflineFirstDeepSkyObjectRepository(network = get(), dao = get(), customDao = get(), dispatchers = get(), errors = get()) }
}

internal val lookupModule = module {
    single<ObjectLookupNetworkDataSource> { KtorObjectLookupNetworkDataSource(client = get(), dispatchers = get(), appCheck = get()) }
    single<ObjectLookupRepository> { DefaultObjectLookupRepository(network = get(), errors = get()) }
}

internal val imageModule = module {
    single<ImageManifestNetworkDataSource> { KtorImageManifestNetworkDataSource(client = get(), dispatchers = get()) }
    single { get<AstroPlannerDatabase>().objectImageDao() }
    single<ObjectImageRepository> { OfflineFirstObjectImageRepository(network = get(), dao = get(), dispatchers = get(), errors = get()) }
}

internal val jupiterModule = module {
    factory { ComputeJupiterNightUseCase() }
}

internal val siteModule = module {
    single { get<AstroPlannerDatabase>().siteDao() }
    single<SiteRepository> { DefaultSiteRepository(dao = get(), deviceLocation = get(), dispatchers = get(), errors = get()) }
    single<PointDetailsNetworkDataSource> { OpenMeteoPointDetailsNetworkDataSource(client = get(), dispatchers = get()) }
    single<PlaceLookupRepository> { DefaultPlaceLookupRepository(geocoder = get(), network = get(), errors = get()) }
}

internal val equipmentModule = module {
    single { get<AstroPlannerDatabase>().equipmentDao() }
    single<EquipmentRepository> { DefaultEquipmentRepository(dao = get(), dispatchers = get()) }
    single<EquipmentListNetworkDataSource> { KtorEquipmentListNetworkDataSource(client = get(), dispatchers = get()) }
    single<EquipmentCatalogRepository> { DefaultEquipmentCatalogRepository(network = get(), errors = get()) }
}

internal val preferencesModule = module {
    single { get<AstroPlannerDatabase>().observingPreferencesDao() }
    single<ObservingPreferencesRepository> { DefaultObservingPreferencesRepository(dao = get(), dispatchers = get()) }
}

internal val plansModule = module {
    single { get<AstroPlannerDatabase>().objectPlanDao() }
    single<ObjectPlanRepository> { DefaultObjectPlanRepository(dao = get(), dispatchers = get()) }
}

internal val backupModule = module {
    single { get<AstroPlannerDatabase>().userDataDao() }
    single<UserDataRepository> { DefaultUserDataRepository(dao = get(), errors = get()) }
}

internal val photometryModule = module {
    single<PhotometryNetworkDataSource> { KtorPhotometryNetworkDataSource(client = get(), dispatchers = get()) }
    single { get<AstroPlannerDatabase>().photometryDao() }
    single<PreparationNetworkDataSource> { KtorPreparationNetworkDataSource(client = get(), appCheck = get()) }
    single<PhotometryRepository> { OfflineFirstPhotometryRepository(network = get(), dao = get(), preparation = get(), dispatchers = get(), errors = get()) }
    single<CampaignNetworkDataSource> { KtorCampaignNetworkDataSource(client = get(), dispatchers = get()) }
    single { get<AstroPlannerDatabase>().campaignDao() }
    single<CampaignRepository> { OfflineFirstCampaignRepository(network = get(), dao = get(), dispatchers = get(), errors = get()) }
    factory { ObserveObjectsUseCase(deepSky = get(), photometry = get()) }
}

internal val alignmentModule = module {
    single<PointingRepository> { DefaultPointingRepository(orientation = get(), declination = get()) }
}

internal val skyImageModule = module {
    single<SkyImageSource> { CdnSkyImageSource() }
    // One planned time for every tab that shows the sky at a time.
    single<PlanningTimeRepository> { InMemoryPlanningTimeRepository() }
}

internal val skyTonightModule = module {
    factory { ComputeSkyTonightUseCase() }
    factory { ComputeObjectNightUseCase() }
}

internal val viewModelModule = module {
    viewModel { SkyTonightViewModel(deepSkyObjects = get(), images = get(), sites = get(), planning = get(), computeSkyTonight = get(), dispatchers = get()) }
    viewModel { SitesViewModel(sites = get(), preferences = get()) }
    viewModel { SiteChoiceViewModel(sites = get()) }
    viewModel { BackupViewModel(data = get(), afterRestore = get<StartupSync>()::afterRestore, errors = get()) }
    viewModel { EquipmentViewModel(equipment = get(), catalog = get()) }
    viewModel { AddSiteViewModel(sites = get(), places = get()) }
    viewModel { PolarAlignmentViewModel(sites = get(), pointing = get()) }
    viewModel { PhotometryViewModel(photometry = get(), campaigns = get(), sites = get(), planning = get(), computeSkyTonight = get(), dispatchers = get()) }
    viewModel { (kind: PhotometryKind) -> AddPhotometryTargetsViewModel(kind, photometry = get(), sites = get(), planning = get(), dispatchers = get()) }
    viewModel { (topic: FeedbackTopic) ->
        FeedbackViewModel(topic, feedback = get(), photometry = get(), sites = get(), equipment = get(), plans = get(), planning = get(), computeObjectNight = get(), dispatchers = get())
    }
    viewModel { CampaignsViewModel(campaigns = get(), sites = get(), planning = get(), dispatchers = get()) }
    viewModel { (campaignId: Int) -> CampaignViewModel(campaignId, campaigns = get(), photometry = get(), sites = get(), planning = get(), dispatchers = get()) }
    viewModel { MyListViewModel(plans = get(), objects = get(), images = get(), equipment = get(), sites = get(), planning = get(), computeSkyTonight = get(), dispatchers = get()) }
    // Created per object: the screen passes the object id.
    viewModel { (objectId: String) ->
        FieldOfViewViewModel(objectId, objects = get(), equipment = get(), skyImages = get(), plans = get(), photometry = get())
    }
    // Created per visit: the screen passes the time the details screen was showing.
    viewModel { (time: Instant) ->
        JupiterViewModel(time, sites = get(), preferences = get(), computeNight = get(), dispatchers = get())
    }
    viewModel { (objectId: String, time: Instant) ->
        ObjectDetailsViewModel(objectId, time, deepSkyObjects = get(), objects = get(), images = get(), sites = get(), preferences = get(), plans = get(), equipment = get(), computeObjectNight = get(), photometry = get(), campaigns = get(), dispatchers = get())
    }
    // Created per visit: the screen passes what was typed in the Sky Tonight search.
    viewModel { (query: String) -> AddObjectViewModel(query, lookup = get(), deepSkyObjects = get()) }
}

/** Every module the app needs. Each platform starts Koin with these at launch. */
fun sharedModules(): List<Module> = listOf(
    platformModule, coreModule, deepSkyModule, lookupModule, imageModule, jupiterModule, siteModule, equipmentModule, preferencesModule, plansModule, backupModule, photometryModule, alignmentModule,
    skyImageModule, skyTonightModule, viewModelModule,
)
