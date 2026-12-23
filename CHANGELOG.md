# Changelog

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
