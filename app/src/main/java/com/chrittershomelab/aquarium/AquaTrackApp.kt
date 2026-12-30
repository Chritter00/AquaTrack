package com.chrittershomelab.aquarium

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.chrittershomelab.aquarium.data.backup.AquaTrackBackupManager
import com.chrittershomelab.aquarium.data.local.AppPreferences
import com.chrittershomelab.aquarium.data.local.AquaTrackDatabase
import com.chrittershomelab.aquarium.data.remote.ExternalSpeciesImporter
import com.chrittershomelab.aquarium.data.remote.SpeciesPhotoRepository
import com.chrittershomelab.aquarium.data.repository.AquaTrackRepository
import com.chrittershomelab.aquarium.data.repository.AquaristAtlasSpeciesRepository
import com.chrittershomelab.aquarium.data.repository.FilterCatalogRepository
import com.chrittershomelab.aquarium.data.repository.FishBaseRepository
import com.chrittershomelab.aquarium.data.repository.HobbyVariantRepository
import com.chrittershomelab.aquarium.data.repository.PlantCareCatalogRepository
import com.chrittershomelab.aquarium.data.repository.PlantRepository
import com.chrittershomelab.aquarium.data.sync.DevSyncManager
import com.chrittershomelab.aquarium.data.sync.NetworkResolver
import com.chrittershomelab.aquarium.data.sync.SyncApiClient
import com.chrittershomelab.aquarium.data.sync.SyncPreferences
import com.chrittershomelab.aquarium.domain.HardnessUnit
import com.chrittershomelab.aquarium.domain.TankBioloadBannerState
import com.chrittershomelab.aquarium.domain.TemperatureUnit
import com.chrittershomelab.aquarium.domain.VolumeUnit
import com.chrittershomelab.aquarium.domain.WaterChangeMethod
import com.chrittershomelab.aquarium.reminders.CalendarSyncManager
import com.chrittershomelab.aquarium.reminders.ReminderNotificationHelper
import com.chrittershomelab.aquarium.reminders.ReminderScheduler
import com.chrittershomelab.aquarium.updater.AppUpdateManager
import com.chrittershomelab.aquarium.updater.AppUpdateNotificationHelper
import com.chrittershomelab.aquarium.updater.AppUpdatePreferences
import com.chrittershomelab.aquarium.updater.AppUpdateScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val preferences: AppPreferences = AppPreferences(appContext)
    val database: AquaTrackDatabase = AquaTrackDatabase.getInstance(appContext)
    val okHttpClient: OkHttpClient = SpeciesPhotoRepository.createSharedOkHttpClient()
    val reminderScheduler: ReminderScheduler = ReminderScheduler(appContext)
    val calendarSyncManager: CalendarSyncManager = CalendarSyncManager(appContext, preferences)
    val plantCareCatalogRepository: PlantCareCatalogRepository = PlantCareCatalogRepository(appContext)
    val repository: AquaTrackRepository = AquaTrackRepository(
        database = database,
        reminderScheduler = reminderScheduler,
        preferences = preferences,
        plantCareCatalogRepository = plantCareCatalogRepository,
        calendarSyncManager = calendarSyncManager
    )
    val hobbyVariantRepository: HobbyVariantRepository = HobbyVariantRepository(appContext)
    val fishBaseRepository: FishBaseRepository = FishBaseRepository(
        context = appContext,
        hobbyVariantRepository = hobbyVariantRepository
    )
    val aquaristAtlasSpeciesRepository: AquaristAtlasSpeciesRepository =
        AquaristAtlasSpeciesRepository(
            careCacheDao = database.speciesCareCacheDao(),
            okHttpClient = okHttpClient
        )
    val plantRepository: PlantRepository = PlantRepository(appContext)
    val filterCatalogRepository: FilterCatalogRepository = FilterCatalogRepository(appContext)
    val speciesPhotoRepository: SpeciesPhotoRepository = SpeciesPhotoRepository(
        context = appContext,
        speciesDao = database.speciesDao(),
        okHttpClient = okHttpClient,
        appPreferences = preferences
    )
    val externalSpeciesImporter: ExternalSpeciesImporter = ExternalSpeciesImporter(
        baseOkHttpClient = okHttpClient
    )
    val backupManager: AquaTrackBackupManager = AquaTrackBackupManager(
        context = appContext,
        database = database,
        reminderScheduler = reminderScheduler,
        preferences = preferences
    )
    val updatePreferences: AppUpdatePreferences = AppUpdatePreferences(appContext)
    val appUpdateScheduler: AppUpdateScheduler = AppUpdateScheduler(appContext)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(
        context = appContext,
        baseOkHttpClient = okHttpClient,
        preferences = updatePreferences
    )
    val networkResolver: NetworkResolver = NetworkResolver(appContext)
    val devSyncManager: DevSyncManager = DevSyncManager(
        context = appContext,
        database = database,
        preferences = SyncPreferences(appContext),
        apiClient = SyncApiClient(context = appContext),
        networkResolver = networkResolver,
        appPreferences = preferences
    )
    val selectedTankId: MutableStateFlow<Long?> = MutableStateFlow(preferences.getSelectedTankId())
    val hasCompletedOnboarding: MutableStateFlow<Boolean> = MutableStateFlow(preferences.hasCompletedOnboarding())
    val volumeUnit: MutableStateFlow<VolumeUnit> = MutableStateFlow(preferences.getVolumeUnit())
    val temperatureUnit: MutableStateFlow<TemperatureUnit> = MutableStateFlow(preferences.getTemperatureUnit())
    val hardnessUnit: MutableStateFlow<HardnessUnit> = MutableStateFlow(preferences.getHardnessUnit())
    val waterChangeMethod: MutableStateFlow<WaterChangeMethod> = MutableStateFlow(preferences.getWaterChangeMethod())
    val isExperiencedKeeper: MutableStateFlow<Boolean> = MutableStateFlow(preferences.isExperiencedKeeper())
    val localAlertsEnabled: MutableStateFlow<Boolean> = MutableStateFlow(preferences.isLocalAlertsEnabled())
    val tankBannerStates: MutableStateFlow<Map<Long, TankBioloadBannerState>> =
        MutableStateFlow(preferences.loadAllTankBannerStates())
    val dismissedConflictsByTank: MutableStateFlow<Map<Long, Set<String>>> =
        MutableStateFlow(preferences.loadAllDismissedConflictSignatures())
}

class AquaTrackApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var startedActivityCount: Int = 0

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReminderNotificationHelper.ensureChannel(this)
        AppUpdateNotificationHelper.ensureChannel(this)
        container.appUpdateScheduler.cancelPeriodicCheck()
        container.devSyncManager.startNetworkMonitoring()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivityCount == 0) {
                    container.devSyncManager.startAutoSyncLoop()
                }
                startedActivityCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    container.devSyncManager.stopAutoSyncLoop()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        appScope.launch {
            container.repository.ensureSeededAndScheduled()
            container.devSyncManager.startLocalChangeTracking()
            runCatching { container.fishBaseRepository.preloadAndLogSummary() }
            container.speciesPhotoRepository.reconcileStoredPhotoUris()
            if (container.preferences.isPostRestoreSyncNeeded()) {
                container.preferences.clearPostRestoreSyncNeeded()
            }
            if (container.preferences.isAutoPrefetchPhotosEnabled()) {
                container.speciesPhotoRepository.launchPrefetchMissingPhotos(
                    scope = appScope,
                    userInitiated = false
                )
            }
            // Trigger automatic background sync on app launch without blocking UI.
            // Fails silently if neither Local nor Remote endpoint returns HTTP 200.
            val syncResult = runCatching {
                container.devSyncManager.syncNow(silent = true)
            }.getOrNull()
            val toastMessage = syncResult?.takeIf { it.success }?.toastMessage
            if (toastMessage != null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@AquaTrackApp,
                        toastMessage,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(container.okHttpClient)
            .crossfade(true)
            .build()
    }
}
