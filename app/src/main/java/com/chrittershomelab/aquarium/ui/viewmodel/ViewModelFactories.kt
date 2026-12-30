package com.chrittershomelab.aquarium.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chrittershomelab.aquarium.AppContainer

object AquaTrackViewModelFactories {

    fun mainFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            MainViewModel(
                appContext = container.appContext,
                database = container.database,
                repository = container.repository,
                preferences = container.preferences,
                backupManager = container.backupManager,
                photoRepository = container.speciesPhotoRepository,
                selectedTankIdFlow = container.selectedTankId,
                hasCompletedOnboardingFlow = container.hasCompletedOnboarding,
                volumeUnitFlow = container.volumeUnit,
                temperatureUnitFlow = container.temperatureUnit,
                hardnessUnitFlow = container.hardnessUnit,
                waterChangeMethodFlow = container.waterChangeMethod,
                isExperiencedKeeperFlow = container.isExperiencedKeeper,
                localAlertsEnabledFlow = container.localAlertsEnabled,
                tankBannerStatesFlow = container.tankBannerStates,
                dismissedConflictsByTankFlow = container.dismissedConflictsByTank
            )
        }
    }

    fun dashboardFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                repository = container.repository,
                preferences = container.preferences,
                selectedTankIdFlow = container.selectedTankId,
                isExperiencedKeeperFlow = container.isExperiencedKeeper,
                tankBannerStatesFlow = container.tankBannerStates,
                dismissedConflictsByTankFlow = container.dismissedConflictsByTank
            )
        }
    }

    fun bioloadFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            BioloadViewModel(
                repository = container.repository,
                filterCatalogRepository = container.filterCatalogRepository,
                selectedTankIdFlow = container.selectedTankId,
                isExperiencedKeeperFlow = container.isExperiencedKeeper,
                tankBannerStatesFlow = container.tankBannerStates
            )
        }
    }

    fun speciesCatalogFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            SpeciesCatalogViewModel(
                appContext = container.appContext,
                repository = container.repository,
                photoRepository = container.speciesPhotoRepository,
                fishBaseRepository = container.fishBaseRepository,
                hobbyVariantRepository = container.hobbyVariantRepository,
                aquaristAtlasSpeciesRepository = container.aquaristAtlasSpeciesRepository,
                plantRepository = container.plantRepository,
                selectedTankIdFlow = container.selectedTankId,
                plantCareCatalogRepository = container.plantCareCatalogRepository,
                externalSpeciesImporter = container.externalSpeciesImporter
            )
        }
    }

    fun waterLogsFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            WaterLogsViewModel(
                repository = container.repository,
                selectedTankIdFlow = container.selectedTankId,
                preferences = container.preferences
            )
        }
    }

    fun remindersFactory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
        initializer {
            RemindersViewModel(
                repository = container.repository,
                selectedTankIdFlow = container.selectedTankId,
                isExperiencedKeeperFlow = container.isExperiencedKeeper,
                calendarSyncManager = container.calendarSyncManager,
                preferences = container.preferences
            )
        }
    }
}
