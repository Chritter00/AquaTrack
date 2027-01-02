# Changelog

## v0.15-alpha (2027-01-01)

### New Features
- **Water Change History Backups:** Local JSON backups now export and restore logged water changes.
- **Sync Setup Banner:** Added a dismissible Dashboard card guiding users to configure self-hosted sync.

### Improvements
- **Cleaner Species Editing:** Unified the species card action into a single Edit button and photo sheet.
- **Blank Sync Defaults:** Removed hardcoded local server URL and API key defaults for safer setup.
- **Sync Server & Web UI:** Updated the self-hosted sync backend and web interface.

### Bug Fixes
- **Legacy Backup Compatibility:** Restoring older backups without water change records now works smoothly.
- **App Tour Tab Switching:** Advancing the interactive tour automatically switches to the relevant tab.

<details><summary>Technical Details</summary>

- **Backup & Restore:** Added `waterChanges` export/import to `AquaTrackBackupManager` with `tankId`/`reminderId` remapping, `syncId` collision handling on merge, `waterChangesImported` summary count, and backwards-compatible parsing covered by `BackupJsonAndSummaryTest`.
- **Sync Defaults & Security:** Cleared `DEFAULT_LOCAL_SERVER_URL` and `DEFAULT_API_KEY` in `SyncPreferences`, removed fallback key injection in `DevSyncManager` and `SyncApiClient`, removed hardcoded `192.168.1.50` from `network_security_config.xml`, and added `SyncSetupGuideBanner` gated by `isApiKeyConfigured` and dismissal preference.
- **Species Catalog & Navigation:** Renamed card button to `Edit` (`PhotoVerifyPickerSheet` updated to "Edit Species" / "Change / Upload Photo") and wired automatic tab switching for tour stops in `AquaTrackNavigation`.
- **Docker / Self-Hosted Sync:** Updated `X:\Docker\aquatrack\server.js` and `X:\Docker\aquatrack\public\index.html`.
- **Release Build:** Version bumped to `0.15-alpha` (`versionCode = 14`). R8 minification and resource shrinking remain intentionally disabled.

</details>

## v0.14-alpha (2026-12-31)

### New Features
- **Tank Photo Aspect Ratio:** Choose portrait or landscape framing when adjusting tank photos.
- **Admin Explorer Filtering:** Sort and filter tanks by All, Public, or Private visibility.
- **Admin Water Trends:** View mini trend charts and color-coded status pills in tank details.

### Improvements
- **Portrait Tank Banners:** Show full portrait tank photos over a soft dimmed backdrop.
- **Admin Explorer Details:** Added tank thumbnails, species filters, freshness badges, and request retries.
- **Sync Server & Web UI:** Updated the self-hosted sync backend and web interface.

<details><summary>Technical Details</summary>

- **Admin Tank Explorer:** Added sorting, visibility filter chips, `LastTestedBadge`, `AdminTrendsMiniChartRow`, `StatusParamPill`, species filter chips, and thumbnails in `AdminTankExplorerScreen`, plus expanded fields in `AdminTankModels` and single-retry `Connection: close` GET handling in `AdminTankApiClient`.
- **Tank Photo Framing:** Added portrait/landscape aspect selection in `TankPhotoAdjustDialog` backed by `TankPhotoTransformMath` helpers and `TankPhotoStorage.readImageAspectRatio`, with portrait-aware banner rendering in `AquaTrackComponents`, `TankFormFields`, `TankEditorDialog`, and `OnboardingWizard`.
- **Sync Client Header:** Added `X-AquaTrack-Client: android` request header interceptor in `SyncApiClient`.
- **Docker / Self-Hosted Sync:** Updated `X:\Docker\aquatrack\server.js` and `X:\Docker\aquatrack\public\index.html`.
- **Release Build:** Version bumped to `0.14-alpha` (`versionCode = 13`). R8 minification and resource shrinking remain intentionally disabled.

</details>

## v0.13-alpha (2026-12-31)

### New Features
- **Admin Tank Explorer:** Admins can browse a read-only directory of user tanks, species, and water logs.

### Improvements
- **Plant Search Aliases:** Added common names for Dwarf Aquarium Lily without creating duplicate catalog entries.
- **Docker Server & Web UI:** Updated the self-hosted sync backend and web interface with admin tank browsing endpoints.

<details><summary>Technical Details</summary>

- **Admin Tank Explorer (Read-Only):** Added `AdminTankApiClient`, `AdminTankModels`, and `AdminTankExplorerScreen` wired through `BackupAndSettingsSheet` and `AquaTrackNavigation`, using read-only `GET /api/admin/tanks` and `GET /api/admin/tanks/:id` endpoints authenticated via `x-api-key`.
- **Plant Catalog Aliases:** Added `nymphaea-nouchali-sri-lanka` aliases (`dwarf aquarium lily`, `dwarf lily`, `dwarf water lily`, `nymphaea stellata`) to `app/src/main/assets/plant_aliases.json` with unit test coverage in `PlantRepositoryTest`.
- **Docker / Self-Hosted Sync:** Updated `X:\Docker\aquatrack\server.js` (including `requireAdminReadOnly` routes for `/api/admin/tanks` and `/api/admin/tanks/:id`) and `X:\Docker\aquatrack\public\index.html`.
- **Release Build:** Version bumped to `0.13-alpha` (`versionCode = 12`). R8 minification and resource shrinking remain intentionally disabled.

</details>

## v0.12-alpha (2026-12-30)

### New Features
- **Additive Dosage Calculator:** Pick conditioners, fertilizers, minerals, and bacteria with auto-calculated water-change doses.
- **Water Change Method Preference:** Switch between Buckets and Python/Direct Fill for accurate conditioner dosing.
- **Returning User Restore:** Restore from a backup file or self-hosted server right during onboarding.
- **Tank Stage Tracking:** Track maturity stage and cycling start date directly on tank profiles.
- **Richer Maintenance Notifications:** Expanded metric strips and summaries for dosing, feeding, filter, and plant trims.
- **Two-Way Photo Sync:** Sync automatically downloads missing custom tank and species photos from your server.

### Improvements
- **Scroll Indicators & Scrims:** Added subtle bottom scroll indicators across scrollable sheets, dialogs, and onboarding.
- **Unified Server Setup:** Reused sync server configuration and one-tap restore across onboarding and Settings.
- **Docker Server Updates:** Updated the self-hosted sync server backend, web interface, and container configuration.

### Bug Fixes
- **Species Photo Freshness:** Refreshed image caches atomically and tracked species photo timestamps during sync.
- **Legacy Stage Notes Migration:** Automatically moved legacy stage text from tank notes into the structured field.

<details><summary>Technical Details</summary>

- **Room Database v25:**
  - `MIGRATION_24_25`: Adds `tankStage` (`NOT NULL DEFAULT 'ESTABLISHED'`) and nullable `cyclingStartedAt` columns to `tanks`, and parses legacy `"Stage: ..."` lines out of `notes` via `TankStage.parseLegacyStageFromNotes`.
  - Exported Room schema snapshot `25.json`.
- **Additive Dosing & Preferences:** Added `AdditiveDosageCalculator`, `WaterChangeMethod` (`BUCKETS` / `PYTHON_DIRECT_FILL`), `KEY_WATER_CHANGE_METHOD`, `KEY_SPECIES_PHOTO_UPDATED_AT_PREFIX`, and expanded unit tests (`AdditiveDosageCalculatorTest`, `ReminderNotificationHelperTest`, `StarterCatalogSeedTest`).
- **Two-Way Media Sync & Restore:** Added `SyncApiClient.downloadTankPhoto` (`GET /api/media/tanks/{tankId}`) and `downloadSpeciesPhoto` (`GET /media/species/{filename}` with legacy fallback to `/api/media/species/{speciesId}`), `DevSyncManager.downloadMissingPhotos` with atomic file writes and image cache refresh, and `restoreFromExport()`.
- **UI & Onboarding:** Extracted reusable `DevSyncServerSettingsFields`, added `OnboardingStep` returning-user restore flow, and added `AquaBottomScrollScrim` / `AquaScrollDownIndicator` modifiers.
- **Notifications:** Added `MetricItem`, `buildDosingMetrics`, `buildFeedingBigText`, `buildFilterCleanBigText`, and `buildPlantTrimBigText` in `ReminderNotificationHelper`.
- **Docker / Self-Hosted Sync:** Updated `X:\Docker\aquatrack\server.js`, `public/index.html`, `Dockerfile`, `docker-compose.yaml`, `package.json`, and `package-lock.json`.
- **Release Build:** Version bumped to `0.12-alpha` (`versionCode = 11`). R8 minification and resource shrinking remain intentionally disabled.

</details>

## v0.11-alpha (2026-12-29)

### New Features
- **Guided Water Change Walkthrough:** Step-by-step drain, refill, and dosing guide with nitrate-scaled recommendations.
- **Water Change History:** Log water changes with percentage, volume, additives, and notes from the app.
- **Flexible Reminder Scheduling:** Configure repeating intervals in days or weeks, weekdays, and one-time reminders.
- **Rich Notification Styles:** Choose segmented progress bars or metric strips with live previews in Settings.
- **Custom Notification Sounds:** Added distinct audio alerts for water changes, testing, feeding, dosing, and maintenance.
- **Quick Notification Actions:** Mark tasks complete or snooze directly from incoming maintenance notifications.
- **Release History Viewer:** Browse past updates offline with formatted notes and unread release highlights.

### Improvements
- **Redesigned Settings & Sync Controls:** Reorganized settings layout with clearer sync status, media upload details, and controls.
- **Refreshed Reminders & Water Logs:** Streamlined water log cards, reminder management, and onboarding customization options.
- **Docker Server & Web UI Updates:** Updated the self-hosted sync backend and web interface to match new app features.

### Bug Fixes
- **Sync Media & Reminder Consistency:** Improved photo upload sync responses and reminder schedule tracking across devices.
- **Updated Login Showcase Preview:** Removed the redundant preview badge from the web login showcase screen.

<details><summary>Technical Details</summary>

- **Room Database v24:**
  - `MIGRATION_20_21`: Adds the `water_changes` table with `tankId`, `timestamp`, and unique `syncId` indices.
  - `MIGRATION_21_22`: Adds `startDateMillis` and `updatedAtMillis` columns to `maintenance_reminders` and backfills start dates.
  - `MIGRATION_22_23`: Adds nullable `reminderId` column to `water_changes`.
  - `MIGRATION_23_24`: Adds `isRepeating`, `repeatInterval`, `repeatUnit`, and `repeatDayOfWeek` columns to `maintenance_reminders` with backfill from `intervalDays`.
  - Exported Room schema snapshots `21.json`, `22.json`, `23.json`, and `24.json`.
- **Notifications & Manifest:** Added internal `NotificationActionReceiver` (`exported="false"`), custom drawable icons, and raw sound resources (`fertz.mp3`, `filter_cleaning.mp3`, `fish_food_shaking.mp3`, `scissor_snip_clean.mp3`, `waterchange.mp3`, `water_test.mp3`) with `res/raw/keep.xml`.
- **Notification Styles:** `ConfigurableNotificationStyle` supports `ProgressStyle` (API 36+ status chip / standard bar fallback) and `MetricStyle` (API 37+ 3-metric strip / `BigTextStyle` fallback on API 29–36).
- **Updater & Changelog:** Added cached `ReleaseHistoryEntry` list, `ChangelogDialogMode` (`POST_UPDATE` / `SETTINGS`), bold-segment parsing in `ChangelogSanitizer`, and expanded unit tests (`GuidedMaintenanceCalculatorTest`, `ReminderNotificationHelperTest`, `AppUpdateParserTest`, `ChangelogSanitizerTest`, `ReminderScheduleCalculatorTest`).
- **Docker / Self-Hosted Sync:** Updated `X:\Docker\aquatrack\server.js` and `X:\Docker\aquatrack\public\index.html`; `SyncMediaUploadResponse` extended with `apiUrl`, `mediaUrl`, `tankId`, `photoFileName`, and `photoUpdatedAt`.
- **Release Build:** Version bumped to `0.11-alpha` (`versionCode = 10`). R8 minification and resource shrinking remain intentionally disabled.

</details>

## v0.10-alpha (2026-12-28)

### New Features & Improvements
- **Unified Two-Way Auto-Sync & Deletion Tombstones**: Consolidated separate Push/Pull buttons in Backup & Sync into a single **Sync Now** action (`syncNow`), added automatic background sync on launch and foreground polling driven by Room invalidation tracking (`hasUnsyncedChanges`), added concise sync-direction toast feedback, and implemented tombstone tracking (`sync_tombstones`) so deletions propagate across devices instead of resurrecting.
- **Public Tank Showcase**: Added an `isPublicShowcase` toggle in the tank editor ("Display this tank on the web login page without signing in") and a corresponding read-only public showcase endpoint (`GET /api/public/showcase`) on the self-hosted server and Web UI login screen.
- **Full Temperature & Volume Unit Support**: Added `LocalTemperatureUnit` and `LocalVolumeUnit` CompositionLocals along with conversion/formatting helpers so `°F`/`°C` and `gal`/`L` preferences apply consistently across Water Logs, Water Parameter cards, Recommended Parameters, Dashboard, Tank Banner Photos, Bioload, and Species Catalog.
- **Bioload Track Scaling & Species Aliases**: Refined over-100% bioload progress track scaling to round dynamically instead of rounding up to the next 10%, and added the "Albino Cory" (`osteogaster-aenea-albino-bronze-cory`) hobby variant entry with search aliases to `hobby_variants.json`.
- **Self-Hosted Server & Web UI Updates**: Added `is_public_showcase` database migration, public showcase API endpoint, tombstone filtering, and updated login showcase UI in `X:\Docker\aquatrack` (`server.js` and `public/index.html`). Added `Connection: close` on `/api/health` pings in `SyncApiClient` for cleaner endpoint checks.

### Database & Reliability
- **Room Database v20**:
  - `MIGRATION_18_19`: Creates the `sync_tombstones` table with `type` and `updatedAt` indices for reliable cross-device delete propagation.
  - `MIGRATION_19_20`: Adds the `isPublicShowcase` column (default `0`) to `tanks`.
  - Exported Room schema snapshots `19.json` and `20.json`.

## v0.9-alpha (2026-12-28)

### New Features & Improvements
- **Smart Local & Remote Sync Routing**: Added automatic Home Wi-Fi vs. remote server URL switching with `NetworkResolver`, optional Wi-Fi SSID detection (`ACCESS_WIFI_STATE` and optional location permission for Android 10+), and a "Use current Wi-Fi" helper in Backup & Sync settings.
- **Self-Hosted Multi-User Server & Web UI**: Upgraded the AquaTrack Docker server (`server.js` and `public/index.html`) with user accounts, login/logout/registration, admin user management, profile avatars, API key regeneration/customization, server connection info (`LOCAL_URL` / `REMOTE_URL`), and a direct tank parameter logging endpoint.
- **Clearer Bioload & Water Parameter Explanations**: Added a step-by-step multiplicative offset breakdown (`Net = Gross × (1 − Plant%) × (1 − Filter%)`) in the Bioload screen, improved `FlowRow` wrapping on the filtration simulator card, and widened single-point pH/GH/KH target ranges for readability.
- **Species Search Aliases & Catalog Cleanup**: Added alias-based species search (e.g., searching "Albino Bronze Cory" / "Osteogaster aenea" finds "Albino Cory") and updated starter catalog seed data and unit tests.
- **UI & Inset Polish**: Refined window inset handling, scrollbars, and layout spacing across Reminders, Water Logs, Species Catalog, Dashboard, and Settings screens.

### Database & Reliability
- **Room Database v18**:
  - `MIGRATION_16_17`: Deduplicates "Albino Bronze Cory" (`Osteogaster aenea`) into canonical "Albino Cory" (`Corydoras aeneus`) while preserving and merging `tank_stock` rows.
  - `MIGRATION_17_18`: Adds a unique `syncId` (UUID) column and index to `water_logs` for reliable cross-device sync.
  - Exported Room schema snapshots `17.json` and `18.json`.
- **Update Checker State Fix**: Ensured `isChecking` is properly reset on completion, cancellation, or background check failure in `AppUpdateManager`.

## v0.8-alpha (2026-12-26)

### New Features & Improvements
- **Self-Hosted Docker Backup & Sync**: Connect to a self-hosted AquaTrack Docker server over your local network to test connectivity, push local data, pull updates with last-write-wins timestamp resolution, and restore from server exports. Includes Android 17+ local-network permission support and a network security configuration for user-configured local sync servers.
- **First-Run Onboarding Wizard & Interactive Spotlight Tour**: Added a guided setup wizard for new users and an interactive spotlight tour highlighting key controls across the app. You can replay the app tour anytime from Settings.
- **Volume & Temperature Unit Preferences**: Choose between Gallons (`gal`) or Liters (`L`) and Fahrenheit (`°F`) or Celsius (`°C`) alongside existing hardness unit preferences (`dGH`/`dKH` or `ppm`).
- **Full-Screen Settings & On-Demand Changelog**: Upgraded Settings, Photos & Backup from a bottom sheet to a dedicated full-screen page with back navigation, and added a control to view the current release's changelog on demand (fetched from GitHub Releases with offline/cached fallback).
- **Refreshed Screens, Forms & Filter Picker**: Reorganized tank form fields and water parameter cards for clearer reading, streamlined the Dashboard, Bioload, and Water Logs screens, and enhanced the Filter Picker dialog.
- **Auto-Hiding Scrollbars**: Added subtle vertical scrollbars across scrollable screens, settings, and dialogs (including the What's New dialog) so long content is easier to navigate.
- **Local Alerts Preference**: Added a toggle to control local alerts in app preferences.

### Bug Fixes & Improvements
- Prevented overlapping update checks and kept background checks from overwriting user-initiated status or error messages.
- Removed the legacy periodic background update worker to simplify update scheduling.

## v0.7-alpha (2026-12-23)

### New Features & Improvements
- **In-App "What's New" Dialog**: After updating to a new release, AquaTrack now shows a clean summary of what changed right inside the app.
- **Expanded Species & Hobby Variant Search**: Added a curated hobby variant overlay and improved common and scientific name matching (including plant aliases) so popular morphs, strains, and aquarium plants are much easier to find.
- **Species Care Data Caching**: Added local caching for richer species care profiles (length, temperature, pH, diet, breeding summary, tank size, group size, and conservation status) for faster, more reliable browsing.
- **Dedicated Planted Tank Toggle**: Simplified tank water types by separating "Planted" into its own setting alongside Freshwater, Brackish, and Saltwater, with CO₂ injection options shown specifically for planted tanks.
- **Improved Tank Editor Validation**: Refreshed the tank creation and editing dialog with clearer required-field indicators, inline validation messages, and a streamlined layout.
- **Dismissible Parameter Conflicts**: You can now dismiss specific water parameter conflict alerts per tank while still being notified if new conflicts arise.
- **Smoother Photo Verification & Editing Flow**: Jumping from the Home screen to verify or change a species photo now returns you directly to your residents list after saving.
- **Upgraded Species Photo Lookup**: Significantly improved photo discovery, candidate scoring, and the photo verification picker sheet.

### Bug Fixes
- Fixed bioload calculations to only apply CO₂ injection modifiers when a tank is marked as planted.
- Improved tank summaries to clearly report whether a tank is planted and whether CO₂ injection is enabled.
- Ensured parameter conflict dismissal states are properly cleaned up when a tank is deleted.

### Database & Compatibility
- Lowered minimum supported Android version to Android 10 (API 29).
- Automatically migrates existing planted freshwater tanks to Freshwater with the Planted toggle enabled, and adds local storage for cached species care data.

## v0.6-alpha (2026-12-23)

### Bug Fixes
- Fixed immediate crash on launch in signed release builds by disabling R8 code shrinking/minification.

## v0.5-alpha (2026-12-23)

### New Features & Improvements
- **In-App GitHub Release Updater**: Added built-in update checking against GitHub Releases with an optional background periodic check (via WorkManager), update notification channel, dismissible top update banner, release download & install flow using `FileProvider`, and update preferences (auto-check and pre-release toggle) in Backup & Settings.
- **Custom Tank Photos & Banner Display**: You can now attach a custom photo to each tank, adjust its crop framing with pan, zoom, and rotation controls, display it as a banner header on the Dashboard (with the latest temperature shown alongside), and automatically clean up stored photos when a tank is deleted.
- **Daily Lighting / Photoperiod Tracking**: Added a configurable daily lighting duration (`lightHoursPerDay`, defaulting to 8 hours) to tank profiles in the tank editor and included it in backups.
- **Backup & Restore Support**: Extended backup/restore serialization to preserve tank photo metadata, framing settings, and daily lighting hours.

### Database & Testing
- **Room Database v13 Migration**: Added `MIGRATION_12_13` to extend the `tanks` table with tank photo metadata/framing columns and `lightHoursPerDay`, along with the exported Room schema snapshot (`13.json`).
- **Update Parser Unit Tests**: Added unit tests verifying GitHub Release update parsing and version comparison logic.

### Release Maintenance
- Bumped app version to `0.5-alpha` (`versionCode = 4`).
- Configured release signing in `app/build.gradle.kts` to read credentials from an untracked `keystore.properties` file or environment variables.
- Added `REQUEST_INSTALL_PACKAGES` permission and `FileProvider` configuration for user-initiated APK updates, and enabled `buildConfig` generation.

## v0.4-alpha (2026-12-21)

### Bug Fixes
- **Fixed a major crash in the Care tab**: Opening the Care/Reminders screen could crash the app due to duplicate list keys when a maintenance reminder and a completed maintenance log shared the same numeric ID. Keys are now uniquely namespaced (`reminder_<id>` and `log_<id>`) to prevent crashes.

### New Features & Improvements
- **Bioload & Filtration Math Engine (v2)**: Added a pure-Kotlin bioload calculation engine supporting external canister/sump volume accounting, loaded vs. unloaded turnover estimates, chemical media bonuses, low-tech/high-tech/Walstad plant offset curves, and unified visual state resolution across the app.
- **Beginner-Friendly Water Chemistry Labels**: Added shared display labels that pair plain-English names with chemical formulas (e.g., `Ammonia (NH₃)`, `Nitrite (NO₂)`, `Nitrate (NO₃)`, `Phosphate (PO₄)`) and consistent ppm formatting without altering stored data.

### Database & Testing
- **Room Schema Exports**: Added exported Room database schema snapshots for versions 11 and 12 to track migration history.
- **Expanded Unit Test Coverage**: Added unit tests covering the Bioload Math v2 engine, bioload visual states, tank profile classification, water chemistry label formatting, and water log editing/validation.

### Release Maintenance
- Bumped app version to `0.4-alpha` (`versionCode = 3`).
