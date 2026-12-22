# Changelog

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
