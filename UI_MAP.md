# AquaTrack UI Map

Generated from a full scan of Jetpack Compose screens, cards, dialogs, bottom sheets, onboarding, and navigation files under `app/src/main/java/com/chrittershomelab/aquarium/ui/`.

---

## Navigation & Root Shell

- **Composable:** `AquaTrackRoot`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/navigation/AquaTrackNavigation.kt`
- **Destinations (`AquaTrackDestination` enum):**

| Index | Enum | Route | Bottom Bar Label | Icon | Screen Composable |
|---:|---|---|---|---|---|
| 0 | `DASHBOARD` | `dashboard` | `Home` | `Icons.Rounded.Dashboard` | `DashboardScreen` |
| 1 | `BIOLOAD` | `bioload` | `Bioload` | `Icons.Rounded.Balance` | `BioloadScreen` |
| 2 | `SPECIES` | `species` | `Species` | `Icons.Rounded.Eco` | `SpeciesCatalogScreen` |
| 3 | `WATER_LOGS` | `water_logs` | `Water` | `Icons.Rounded.WaterDrop` | `WaterLogsScreen` |
| 4 | `REMINDERS` | `reminders` | `Care` | `Icons.Rounded.NotificationsActive` | `RemindersScreen` |

### Top-Level Layout Order (Root Shell)
1. **Onboarding gate** (when `!hasCompletedOnboarding && tanks.isEmpty()`): renders `OnboardingWizard` full-screen (or blank background `Box` while `!tanksLoaded`).
2. **Main `Scaffold`** wrapped in `CompositionLocalProvider(LocalSpotlightTargetRegistry)`:
   - **`AppUpdateBanner`** (top of `Column`, `statusBarsPadding()`, visible when `updateState.shouldShowBanner`).
   - **`HorizontalPager`** (`beyondViewportPageCount = 1`, swipeable between all 5 tabs).
   - **Bottom `NavigationBar`** with 5 `NavigationBarItem`s (each tagged with `Modifier.spotlightTarget(...)`).
3. **`SpotlightTourOverlay`** (full-screen coach-mark overlay when `showSpotlightTour == true`).
4. **Root-level modals/dialogs** hosted by `AquaTrackRoot`:
   - `TankEditorDialog` (`showCreateTankDialog` for New Aquarium; `tankBeingEdited` for Edit Aquarium).
   - `BackupAndSettingsSheet` (`showSettingsSheet`).
   - `WhatsNewDialog` (`whatsNewDialog != null`, release builds only on launch).

### Cross-Tab Navigation & State Triggers
- Tapping any bottom `NavigationBarItem` calls `navigateToTab(index)` → `pagerState.animateScrollToPage(target)` (cancels pending Home→Species edit flow if navigating away from `SPECIES`).
- Deep-link / notification launch: `initialTankId` selects tank via `mainViewModel.selectTank`; `initialTabKey == TAB_REMINDERS` animates to `REMINDERS`.
- `openUpdateSettingsOnLaunch` opens `BackupAndSettingsSheet`.
- `speciesViewModel.photoPickerSavedEvent`: if `returnToHomeAfterEdit`, closes photo picker, clears flag, and navigates back to `DASHBOARD`.
- `Replay App Tour` in Settings closes sheet, navigates to `DASHBOARD`, and sets `showSpotlightTour = true`.
- `SpotlightTourOverlay` step changes automatically call `navigateToTab(...)` matching the current `SpotlightTargetId`.

---

## Screen 1: Home / Dashboard (`DASHBOARD`)

- **Composable:** `DashboardScreen`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/screens/DashboardScreen.kt`
- **Sub-composables in file:** `DashboardTopHeader`, `BioloadSnapshotCard`, `BioloadStatPill`, `UpcomingMaintenanceCard`, `ResidentFilterChipRow`, `ResidentsCarouselSection`, `ResidentRowCard`, `ResidentQuickEditDialog`

### Top-Level Layout Sections (Top to Bottom)
1. **Pinned opaque header (`Surface`):** `DashboardTopHeader` + `HorizontalDivider`
2. **Scrollable `LazyColumn`** (with `aquaVerticalScrollbar`, bottom fade scrim gradient when `canScrollForward`, and floating `AquaScrollDownIndicator`):
   - `tank_selector`: `TankSelectorBar` (with `showWaterTypeInSubtitle = true`, `showInlineChevron = true`, `showTankBanner = true`)
   - *(If `tank == null && !isLoading`)* `empty_tank`: `EmptyTankPlaceholder` (stops list here)
   - `bioload_card`: `BioloadSnapshotCard` (shown when `uiState.bioload != null`)
   - `water_parameters_card`: `HomeWaterParametersCard` (from `WaterParametersCards.kt`)
   - `maintenance_card`: `UpcomingMaintenanceCard`
   - `residents_carousel`: `ResidentsCarouselSection`
3. **`SnackbarHost`** (aligned bottom-center)
4. **`ResidentQuickEditDialog`** (modal `AlertDialog` when `selectedResidentForEdit != null`, kept synced to live `uiState.stockItems`)

### Key Components, Cards & Interactive Controls
- **`DashboardTopHeader`:**
  - Title text (`"AquaTrack"`).
  - Notifications `IconButton` (bell icon switches to `NotificationsActive` with red dot badge when `overdueCount > 0`).
  - Settings `IconButton` (`SpotlightTargetId.SETTINGS_ICON`).
- **`TankSelectorBar`** (shared; banner mode enabled):
  - Tank switcher trigger + `DropdownMenu` listing all tanks.
  - Edit tank `IconButton`, Add tank `IconButton`.
  - Optional 16:9 tank photo banner (`AsyncImage` with bottom gradient scrim).
  - Metadata strip below banner (`CO₂: ... • Light: ... • Temp: ...` or `Temp: ...`).
- **`BioloadSnapshotCard`:** (clickable card)
  - Copy summary `IconButton` (copies formatted summary to clipboard + shows snackbar).
  - `StatusBadge` showing visual state label.
  - Dynamic alert banner: Walstad balance banner (when `tank.isWalstadMethod`) OR under-filtration / no-filter warning banner.
  - `OverstockingCoverageBanner` (dismissible tip text with `X` button).
  - `BioloadSegmentedBar` (legend hidden on Home).
  - 2×2 grid of `BioloadStatPill`s: `Net Bioload`, `Plant Offset`, `Filtration`, `Gross Stocking`.
- **`HomeWaterParametersCard`** (see Shared Cards section below):
  - Info `IconButton` → `StabilityGuidanceBottomSheet`.
  - 3 `HomeSafetyPill`s (`Ammonia / NH₃`, `Nitrite / NO₂`, `Nitrate / NO₃`).
  - 4 `HomeEnvironmentParameterRow`s (`Temp`, `pH`, `GH`, `KH`) with `+ Log` chip when missing, conflict click, or tip dialog click when non-ideal.
  - Dismissible `CompatibilityConflictsBanner` (tapping highlights conflicting species and scrolls Home to residents list).
  - Footer: `Log New Test` `FilledTonalButton` + `View Logs & Trends` `TextButton`.
- **`UpcomingMaintenanceCard`:** (clickable card)
  - `StatusBadge` (`"$overdueCount Overdue"` or `"On Schedule"`).
  - `Manage Reminders & History` `FilledTonalButton`.
- **`ResidentsCarouselSection`:**
  - Clickable section title + `Add Species` `TextButton`.
  - `ResidentFilterChipRow` (`LazyRow` of `FilterChip`s: `All`, `Fish`, `Plants`, and `Invertebrates` only when present).
  - Animated dismissible conflict highlight pill (`"Highlighting <params> conflict species"`).
  - Empty state card (`"Tap to add your first fish or plant"`), filtered-empty card (`Show All` button), or list of `ResidentRowCard`s (thumbnail, common name, conflict icon if highlighted, `"x<qty>"` badge).
- **`ResidentQuickEditDialog`:**
  - Header with `SpeciesThumbnail`, common/scientific name, Edit species `IconButton`.
  - Quantity stepper (`-` / `count` / `+`).
  - `Remove` `TextButton` (dismiss slot) and `Done` `TextButton` (confirm slot).

### Text Labels / Headings & Data Sources
| Label / Heading | Data Source |
|---|---|
| `"AquaTrack"` | Static |
| Tank name, volume, water type, photo | `uiState.tank` (`TankEntity`) |
| `CO₂` / `Light` / `Temp` metadata strip | `uiState.tank.isPlanted`, `hasCo2`, `lightHoursPerDay`, `uiState.latestWaterLog?.tempF` |
| `"Tank Bioload"`, status badge | `uiState.bioload.toVisualState(uiState.isExperiencedKeeper)` |
| `"<vol> gal"` | `BioloadCalculator.formatVolumeGal(tank.gallons)` |
| Walstad / filtration warning banner | `uiState.bioload.walstadBalanceMessage`, `filtrationStatus`, `filtrationWarningSummary` |
| Overstocking coverage tip | `uiState.overstockingCoverage` + `uiState.isExperiencedKeeper` |
| `Net Bioload`, `Plant Offset`, `Filtration`, `Gross Stocking` | `uiState.bioload` (`netBioloadPercent`, `plantOffsetPercent`, `filtrationOffsetPercent`, `fishLoadPercent`) |
| `"Water Parameters"`, `"Logged <date>"`, `"x/y species"` | `uiState.latestWaterLog`, `uiState.recommendations` |
| `"Maintenance Queue"`, overdue/upcoming counts | `uiState.upcomingReminders`, `uiState.overdueCount` |
| `"Tank Residents & Flora (<total>)"` | `carouselState.totalCount` (sum of `uiState.stockItems` quantities) |
| Resident filter chip counts | `carouselState.countFor(filter)` |
| Resident row name, qty, thumbnail | `TankStockWithSpecies` (`species.commonName`, `stock.quantity`, `species`) |

### Navigation / State Triggers
- Bell icon / `UpcomingMaintenanceCard` / `Manage Reminders & History` → `REMINDERS` tab.
- Settings icon → `showSettingsSheet = true` (`BackupAndSettingsSheet`).
- `TankSelectorBar` Add → `showCreateTankDialog = true`; Edit → `tankBeingEdited = tank`; Dropdown → `mainViewModel.selectTank(id)`.
- `BioloadSnapshotCard` click → `BIOLOAD` tab (`onNavigateToTab(1)`).
- `HomeWaterParametersCard` card click / `View Logs & Trends` → `WATER_LOGS` tab (`onNavigateToTab(3)`).
- `Log New Test` / row `+ Log` chip → `mainViewModel.requestOpenWaterLogForm(focusParam)` + navigate to `WATER_LOGS` tab.
- `CompatibilityConflictsBanner` tap → sets `highlightedConflictNames`, switches resident filter to `ALL`, scrolls `LazyColumn` to residents section.
- `ResidentsCarouselSection` title / `Add Species` / empty card → `SPECIES` tab.
- `ResidentRowCard` tap → opens `ResidentQuickEditDialog`.
- `ResidentQuickEditDialog` Edit icon → `mainViewModel.requestEditSpeciesFromHome(speciesId)` + navigate to `SPECIES` tab (opens `PhotoVerifyPickerSheet`).
- Copy icon → clipboard + snackbar.

---

## Screen 2: Bioload Calculator (`BIOLOAD`)

- **Composable:** `BioloadScreen`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/screens/BioloadScreen.kt`
- **Sub-composables in file:** `BioloadBreakdownCard`, `StatColumn`, `TankFiltrationSimulatorCard`, `CompactStageTogglePill`, `SimulateAddSpeciesDialog`

### Top-Level Layout Sections (Top to Bottom)
1. **Pinned opaque header (`Surface`):** Title `"Bioload Calculator"`, subtitle `"Footprint surface exchange + displaced volume + plants + real filter specs"`, `HorizontalDivider`.
2. **Scrollable `LazyColumn`** (with `imePadding()`, `aquaVerticalScrollbar`, `AquaScrollDownIndicator`):
   - `TankSelectorBar` (compact mode, no photo banner)
   - *(If `workingTank == null || breakdown == null`)* `EmptyTankPlaceholder` (stops list here)
   - `BioloadBreakdownCard`
   - `TankFiltrationSimulatorCard`
   - **Stocking Simulator header + filter chips** (`ResidentFilterChipRow`)
   - **Stocking list:** empty-tank card, filtered-empty card, or simulator resident rows (`Card` per `TankStockWithSpecies`)
3. **`SnackbarHost`**
4. **Dialogs:**
   - `SimulateAddSpeciesDialog` (`showAddSpeciesDialog`)
   - `FilterPickerDialog` (`showAddFilterDialog` for adding, `filterBeingReplaced` for replacing)

### Key Components, Cards & Interactive Controls
- **`BioloadBreakdownCard`:**
  - Copy summary `IconButton` + `StatusBadge`.
  - Large net bioload percentage + headline label + subtitle + optional secondary clarity text.
  - Walstad balance banner or under-filtration/no-filter warning banner.
  - `OverstockingCoverageBanner` (dismissible).
  - `BioloadSegmentedBar` (with legend enabled).
  - Advisories list (warning icon + text).
  - Collapsible `"How this is calculated"` `Surface` accordion (`ExpandLess`/`ExpandMore`).
- **`TankFiltrationSimulatorCard`:**
  - Summary box: `Real Turnover` (`StatColumn`), `Target` (`StatColumn`), adequacy badge pill, loaded GPH ÷ gallons formula note.
  - Per-filter card (`TankFiltrationEntity`): swap/change model `IconButton`, enabled `Switch`, delete `IconButton`, 3 `CompactStageTogglePill`s (`Mechanical`, `Biological`, `Chemical`), offset impact caption, legacy/custom note.
  - `Add Filter (<N> models + Custom)` `OutlinedButton`.
- **Stocking Simulator section:**
  - Conditional `"Modified — Reset"` clickable `Surface` pill (shown when `uiState.isStockModified`).
  - `Add Species` `OutlinedButton` → `SimulateAddSpeciesDialog`.
  - `ResidentFilterChipRow` (`All`, `Fish`, `Plants`, optional `Invertebrates`).
  - Simulator stock rows: `SpeciesThumbnail`, common name, computed impact label, `-` / quantity / `+` stepper `IconButton`s.
- **`SimulateAddSpeciesDialog` (`AlertDialog`):**
  - Search `OutlinedTextField` (with clear icon).
  - Scrollable list of selectable species cards (`filteredSpecies`).
  - Quantity stepper (`-` / `qty` / `+`).
  - Life Stage `FlowRow` of `FilterChip`s (`SizeStage.entries`, hidden for plants).
  - `Add to Tank` / `Cancel` `TextButton`s.

### Text Labels / Headings & Data Sources
| Label / Heading | Data Source |
|---|---|
| `"Bioload Calculator"`, subtitle | Static |
| `"Net Tank Bioload"`, `"<pct>%"`, headline/subtitle/clarity | `uiState.breakdown.toVisualState(uiState.isExperiencedKeeper)` |
| Footprint & effective volume subtitle | `breakdown.footprintAreaSqIn`, `formatEffectiveVolumeLabel(breakdown)` |
| Advisories | `breakdown.advisories` |
| `"Filtration Equipment & Media"`, turnover & target | `uiState.breakdown` (`turnoverRate`, `targetTurnoverRate`, `totalLoadedGph`, `filtrationStatus`) |
| Filter card title, specs line, offset caption | `uiState.workingFiltrations`, `computeFilterOffsetPercent(...)` |
| `"Stocking Simulator"`, `"Modified — Reset"` | `uiState.isStockModified` |
| Stock item impact label | `computeItemImpactLabel(workingTank, item)` |

### Navigation / State Triggers
- `TankSelectorBar`: select/add/edit tank.
- Copy summary button → clipboard + snackbar.
- `OverstockingCoverageBanner` dismiss → `mainViewModel.dismissWaterChangeBannerForTank`.
- `Add Filter` / swap icon → `FilterPickerDialog` (updates sandbox working state only via `onAddFilter`/`onReplaceFilter`).
- Filter switch / stage pills / remove → sandbox filtration mutations (`bioloadViewModel`).
- `Add Species` → `SimulateAddSpeciesDialog` → `onAddSandboxSpecies`.
- Empty stocking card → navigates to `SPECIES` tab (`onOpenSpeciesTab`).
- `"Modified — Reset"` → `onResetSimulatedStock`.

---

## Screen 3: Species Catalog (`SPECIES`)

- **Composable:** `SpeciesCatalogScreen`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/screens/SpeciesCatalogScreen.kt`
- **Sub-composables in file:** `SpeciesEmptyStateCard`, `ImportSpeciesUrlDialog`, `SpeciesSelectionTopBar`, `ConfirmDeleteSpeciesDialog`, `SpeciesCatalogCard`, `AddSpeciesToTankDialog`, `HobbyVariantResultCard`, `FishBaseResultCard`, `PlantResultCard`, `AddCustomSpeciesDialog`, `ImportedDraftPreviewCard`, `ExtractedCareMetadataCard`, `PlantDraftDetailsSection`, `PlantNutrientsCard`, `PlantSpecChip`, `DraftPhotoPreviewCard`, `PhotoZoomLightboxDialog`, `AquaristAtlasCareCard`

### Top-Level Layout Sections (Top to Bottom)
1. **Conditional `SpeciesSelectionTopBar`** (`AnimatedVisibility` when `isSelectionMode == true`): Exit `X`, `"<count> selected"`, `Select All` / `Clear`, `Delete`.
2. **Scrollable `LazyColumn`** (with `imePadding()`, index-based `aquaVerticalScrollbar`, `AquaScrollDownIndicator`):
   - **Header Row:** `"Species Catalog"`, offline photo cache count subtitle, Settings `IconButton`, `Add` `TextButton` with `DropdownMenu` (`Add Custom Species`, `Import from URL`).
   - **Conditional `photo_prefetch_banner` `Card`** (shown when missing photos > 0, running, or status message present).
   - **Search bar** (`OutlinedTextField` with clear button).
   - **Category filter chips** (`LazyRow` of `FilterChip`s: `All` + `SpeciesCategory.entries`).
   - **Results:**
     - `CircularProgressIndicator` when `uiState.isLoading`.
     - **Local Catalog section** (`SpeciesCatalogCard` items; `"Local Catalog (<N>)"` header when external DB sections are also visible).
     - **Empty state** (`SpeciesEmptyStateCard`) or `"No local catalog matches"` note.
     - **Aquarist Atlas section** (when query non-empty & category compatible): header + match count/spinner, optional error card, `HobbyVariantResultCard` items, `FishBaseResultCard` items (or `HobbyVariantResultCard` if `fbSpecies.isVariant`).
     - **AquariumPlantDB section** (when query non-empty & category compatible): header + match count/spinner, optional error card, `PlantResultCard` items.
3. **`SnackbarHost`**
4. **Dialogs & Bottom Sheets:**
   - `AddSpeciesToTankDialog` (`speciesForAddDialog`)
   - `AddCustomSpeciesDialog` (reused for: blank custom entry, `uiState.fishBaseDraft`, `uiState.plantDraft`, `uiState.externalImportDraft`)
   - `ImportSpeciesUrlDialog` (`uiState.externalImportDialog.isOpen`)
   - `PhotoVerifyPickerSheet` (`uiState.photoPickerState != null`)
   - `ConfirmDeleteSpeciesDialog` (`speciesPendingDelete.isNotEmpty()`)
   - `PhotoZoomLightboxDialog` (opened from `DraftPhotoPreviewCard` hero image tap)

### Key Components, Cards & Interactive Controls
- **Photo Prefetch Banner:** status title/subtitle, `LinearProgressIndicator` (while running), `Stop Prefetch` `OutlinedButton` or `Prefetch Missing Photos` `FilledTonalButton`.
- **`SpeciesCatalogCard`:** (tap to expand/collapse care profile or toggle selection; long-press enters multi-select mode)
  - Optional selection `Checkbox`.
  - `SpeciesThumbnail` (`showPhotoStatusBadge = true`, clickable → `PhotoVerifyPickerSheet`).
  - Common name, category `StatusBadge`, scientific name (italic), score line, optional `SpeciesCompatibilityBadge`.
  - Expandable `SpeciesCareProfileSection` (or `"Tap card for ..."` hint).
  - Action buttons: `Verify / Photo` (or `Pick another photo` for cached plants) `OutlinedButton` + `Add to Tank` `FilledTonalButton`.
- **`SpeciesEmptyStateCard`:** `SearchOff` icon, contextual empty text, `Clear filters`, `Import from URL`, `Custom` buttons.
- **`HobbyVariantResultCard`:** display name, parent scientific name, optional trade code `StatusBadge`, add `+` icon, optional notes.
- **`FishBaseResultCard`:** common/scientific names, optional `Brackish` & `In Catalog` badges, size line, alt names & synonyms.
- **`PlantResultCard`:** common/scientific names, optional `Not Aquatic` / difficulty / `In Catalog` badges, quick specs, nutrient summary, alt names & synonyms.
- **`AddCustomSpeciesDialog`:** (polymorphic dialog)
  - Optional `DraftPhotoPreviewCard` (swipeable `HorizontalPager` of photo candidates, source badge, retry button, fallback badge, zoom icon, 64dp thumbnail strip; tapping hero opens `PhotoZoomLightboxDialog`).
  - Optional `AquaristAtlasCareCard` (max size, temp, pH, tank, diet, breeding, IUCN, variant note, clickable source link).
  - Optional `PlantDraftDetailsSection` (spec chips, `PlantNutrientsCard` macros/micros/fertilization, care tips).
  - Optional `ImportedDraftPreviewCard`, missing-field warning card, and `ExtractedCareMetadataCard`.
  - Form inputs: `Common Name`, `Scientific Name`, `Category` chips, `Adult Size (in)`, `Bioload Score` / `Offset Score`, `Growth Rate` chips (plants), optional water parameter min/max fields (URL imports).
  - Optional `"Also add to <tankName>"` `Checkbox` + quantity stepper (Atlas/Plant drafts).
- **`ImportSpeciesUrlDialog`:** URL `OutlinedTextField` with clear & clipboard paste icons, error text, `Import` / `Cancel` buttons.
- **`AddSpeciesToTankDialog`:** Target aquarium `FilterChip`s, quantity stepper, `Size Stage` chips (non-plants).
- **`ConfirmDeleteSpeciesDialog`:** Warning icon, dynamic singular/plural title, in-use tank warning box (up to 5 listed), `Remove & Delete` / `Delete` and `Cancel`.
- **`PhotoZoomLightboxDialog`:** Full-screen black overlay, pinch-to-zoom/pan `SubcomposeAsyncImage` (1×–5×), top name/close bar, bottom source/license/attribution bar.

### Text Labels / Headings & Data Sources
| Label / Heading | Data Source |
|---|---|
| `"Species Catalog"`, `"<cached>/<total> photos cached offline..."` | `uiState.totalCatalogCount`, `uiState.missingPhotoCount` |
| Prefetch banner title/subtitle | `uiState.prefetchProgress` |
| Search placeholder | Changes based on `uiState.selectedCategory` |
| `"Local Catalog (<N>)"` | `uiState.speciesList.size` |
| Local card fields & compatibility | `SpeciesEntity`, `uiState.speciesCompatibility[species.id]` |
| `"Add from Aquarist Atlas"`, match count | `uiState.hobbyVariantResults`, `uiState.fishBaseResults`, `uiState.isSearchingFishBase`, `uiState.fishBaseSearchError` |
| `"Add from AquariumPlantDB"`, match count | `uiState.plantResults`, `uiState.isSearchingPlants`, `uiState.plantSearchError` |
| Dialog titles in `AddCustomSpeciesDialog` | Derived from which draft object is non-null |

### Navigation / State Triggers
- Settings icon → `showSettingsSheet = true`.
- `Add` dropdown → `showCustomSpeciesDialog = true` OR `onOpenImportUrlDialog(prefill)`.
- `Prefetch Missing Photos` / `Stop Prefetch` → `speciesViewModel`.
- Typing in search / tapping category chip → `onSearchQueryChange` / `onCategorySelected`.
- Long-press on local card → enters `isSelectionMode`; Back button (`BackHandler`) exits selection mode.
- Delete in selection top bar or `PhotoVerifyPickerSheet` → `ConfirmDeleteSpeciesDialog`.
- Clicking FishBase / Hobby Variant / Plant result card → fetches details/photos and opens `AddCustomSpeciesDialog` draft.
- `pendingEditSpeciesId` (from Home `ResidentQuickEditDialog`) → scrolls to species and opens `PhotoVerifyPickerSheet`.

---

## Screen 4: Water Logs (`WATER_LOGS`)

- **Composable:** `WaterLogsScreen`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/screens/WaterLogsScreen.kt`
- **Sub-composables in file:** `WaterTrendSparklineCard`, `WaterLogCard`, `WaterLogFormBottomSheet`

### Top-Level Layout Sections (Top to Bottom)
1. **Scrollable `LazyColumn`** (with `aquaVerticalScrollbar`, `AquaScrollDownIndicator`):
   - **Header Row:** `"Water Logs"`, subtitle `"Track pH, temperature, ammonia, nitrite, and nitrate trends"`, `Log Test` `Button` (when `uiState.tank != null`).
   - **`TankSelectorBar`** (compact mode).
   - *(If `uiState.tank == null`)* `EmptyTankPlaceholder` (stops list here).
   - **`WaterChemistryTargetsCard`** (from `WaterParametersCards.kt`).
   - **`WaterTrendSparklineCard`**.
   - **Section header:** `"Test History (<N>)"`.
   - **Log list:** empty prompt `Card` OR `WaterLogCard` items (keyed by `log.id`).
2. **`SnackbarHost`**
3. **Modals & Dialogs:**
   - `WaterLogFormBottomSheet` (`showAddSheet` for create, `editingLog != null` for edit).
   - Delete confirmation `AlertDialog` (`logPendingDelete != null`).
   - Nested inside `WaterLogFormBottomSheet`: `DatePickerDialog`, time-picker `AlertDialog` (`TimePicker`), discard-changes `AlertDialog`.

### Key Components, Cards & Interactive Controls
- **`WaterChemistryTargetsCard`** (see Shared Cards section):
  - Header with `Science` icon, info button (`StabilityGuidanceBottomSheet`), subtitle, `StatusBadge` (`healthStatus.label`), optional conflicts count `StatusBadge`.
  - Parameter rows (`Temp`, `pH`, `NH₃`, `NO₂`, `NO₃`, `GH`, `KH`) showing Current, Targets, and `+ Log` chip / status pill.
  - `CompatibilityConflictsBanner` (non-dismissible here).
  - Embedded `TankPlantNutrientSummarySection` (collapsible `Care Notes`).
- **`WaterTrendSparklineCard`:**
  - Header with `ShowChart` icon, `"Trends"`, `"Latest: <value>"`.
  - Horizontally scrollable `FilterChip`s (`pH`, `Temp`, `NO₃` via `TrendParameter`).
  - `Canvas` line/area sparkline chart (empty state for 0 logs, single dot for 1 log, full gradient-filled path with guide lines & dots for ≥2 logs).
  - Footer row: start date, `"Min <v> • Max <v>"`, end date.
- **`WaterLogCard`:**
  - Timestamp, optional `"Edited"` pill (if `updatedAtMillis != null`), Edit & Delete `IconButton`s.
  - `FlowRow` of core readings (`pH`, `°F`, `NH₃`, `NO₂`, `NO₃` — colored red/amber on spikes).
  - Optional `FlowRow` of advanced badges (`GH`, `KH`, `TDS`, `PO₄`).
  - Optional `notes` text.
- **`WaterLogFormBottomSheet` (`ModalBottomSheet`):**
  - Title (`"Log Water Test"` / `"Edit Water Test"`).
  - Date & Time picker `OutlinedButton`s (`CalendarToday`, `Schedule`).
  - Core inputs: `pH`, `Temp (°F)`, `NH₃` (ppm), `NO₂` (ppm), `NO₃` (ppm) with inline validation.
  - Expandable `"Planted & Advanced Parameters"` section: `GH`, `KH` (with ppm conversion note when `HardnessUnit.PPM`), `TDS (ppm)`, `PO₄` (ppm).
  - `Notes (optional)` multi-line `OutlinedTextField`.
  - Footer: `Cancel`, `Reset` (edit mode only), `Save Log` / `Save Changes` `Button`.

### Text Labels / Headings & Data Sources
| Label / Heading | Data Source |
|---|---|
| `"Water Logs"`, subtitle | Static |
| `"Water Chemistry & Targets"`, subtitle, badges | `uiState.healthStatus`, `uiState.latestLog`, `uiState.recommendations` |
| `"Trends"`, `"Latest: ..."`, min/max/dates | `uiState.logs` filtered by `selectedParam` |
| `"Test History (<N>)"` | `uiState.logs.size` |
| Log card readings & badges | `WaterLogEntity`, `hardnessUnit` |
| Form prefill values | `editingLog` (edit) or `latestLog` / defaults (create) |

### Navigation / State Triggers
- `pendingLogRequest` (from Home tab) → opens `WaterLogFormBottomSheet`, expands advanced section if `GH`/`KH`/`TDS`, focuses target field after 180ms delay.
- `Log Test` button or row `+ Log` chip → opens `WaterLogFormBottomSheet`.
- `WaterLogCard` Edit → opens `WaterLogFormBottomSheet` in edit mode.
- `WaterLogCard` Delete → opens delete confirmation `AlertDialog`.
- Dismissing `WaterLogFormBottomSheet` with unsaved changes → opens `"Discard unsaved changes?"` `AlertDialog`.

---

## Screen 5: Care / Maintenance Reminders (`REMINDERS`)

- **Composable:** `RemindersScreen`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/screens/RemindersScreen.kt`
- **Sub-composables in file:** `NotificationPermissionCard`, `CalendarSyncCard`, `CalendarOptionRow`, `ReminderItemCard`, `MaintenanceHistoryCard`, `ReminderEditorDialog`, `ReminderTimePickerDialog`, `CompleteWithNoteDialog`

### Top-Level Layout Sections (Top to Bottom)
1. **Scrollable `LazyColumn`** (with `aquaVerticalScrollbar`, `AquaScrollDownIndicator`):
   - **Header Row:** `"Maintenance Reminders"`, subtitle, `New` `Button` (when `uiState.selectedTank != null`).
   - **Conditional `NotificationPermissionCard`** (Android 13+ when `!hasNotifPermission`).
   - **`CalendarSyncCard`** (toggle switch, permission warning or target calendar dropdown).
   - **`TankSelectorBar`** (compact mode).
   - *(If `uiState.tanks.isEmpty()`)* `EmptyTankPlaceholder` (stops list here).
   - **Scope `FilterChip`s:** `<Selected Tank Name>` / `All Tanks`.
   - **Reminders list:** empty card OR `ReminderItemCard` items.
   - **History section header:** `History` icon + `"Completed Maintenance Log"`.
   - **History list:** empty text OR `MaintenanceHistoryCard` items.
2. **`SnackbarHost`** (supports `"Undo"` action button when `current.undoAction != null`).
3. **Dialogs:**
   - `ReminderEditorDialog` (`showCreateDialog` or `showEditorForReminder != null`)
   - Nested `ReminderTimePickerDialog` (`showTimePicker` inside editor)
   - `CompleteWithNoteDialog` (`completeTarget != null`)

### Key Components, Cards & Interactive Controls
- **`NotificationPermissionCard`:** `Allow Notifications` `Button` (hidden if permanently denied likely) + `Notification Settings` `OutlinedButton`.
- **`CalendarSyncCard`:**
  - `Switch` to enable/disable Calendar Sync (requests `READ_CALENDAR`/`WRITE_CALENDAR` if needed).
  - Permission warning box: `Grant Access` `Button` + `App Settings` `OutlinedButton`.
  - When enabled with permission: loading spinner, empty state with `Refresh` `TextButton`, OR `ExposedDropdownMenuBox` listing writable device calendars (`CalendarOptionRow` with color dot, name, account).
- **`ReminderItemCard`:**
  - Title, tank/type/interval subtitle (includes water-change % range & `NO₃-scaled` tag for `WATER_CHANGE` type).
  - Enable/pause `Switch`.
  - Relative due `StatusBadge` (`"Overdue"`, `"Due in ..."`, `"Paused"`) + `"Next: <date>"`.
  - Actions row: `Complete` `FilledTonalButton`, `+1d` snooze `OutlinedButton`, `+ Note` `TextButton`, Edit `IconButton`, Delete `IconButton`.
- **`MaintenanceHistoryCard`:** title, completion timestamp, tank/type subtitle, optional notes.
- **`ReminderEditorDialog` (`AlertDialog`):**
  - `Task Title` `OutlinedTextField`.
  - `Tank` `FlowRow` of `FilterChip`s.
  - `Type` `FlowRow` of `FilterChip`s (`ReminderType.entries`).
  - `Repeat (days)` & `Due in (days)` numeric fields.
  - Clickable `Reminder Time` row → `ReminderTimePickerDialog`.
  - *(When `WATER_CHANGE`)* `Target Water Change %` field + `"Adjust volume based on nitrates"` `Switch`.
  - Validation warning text (including passed-today notice).
- **`CompleteWithNoteDialog`:** optional completion note `OutlinedTextField`, `Log & Advance` / `Cancel`.

### Text Labels / Headings & Data Sources
| Label / Heading | Data Source |
|---|---|
| `"Maintenance Reminders"`, subtitle | Static |
| Scope chip label | `uiState.selectedTank?.name ?: "Selected Tank"`, `"All Tanks"` |
| Calendar dropdown items | `uiState.calendarSync.availableCalendars` |
| Reminder card title, type, interval, WC range | `MaintenanceReminderEntity`, `uiState.tankNamesById` |
| Due badge & next timestamp | `formatRelativeDue(nextDueMillis)`, `formatShortDateTime(nextDueMillis)` |
| `"Completed Maintenance Log"` items | `uiState.completionLogs` (`MaintenanceLogEntity`) |

### Navigation / State Triggers
- `Allow Notifications` → Android runtime `POST_NOTIFICATIONS` prompt; `Notification Settings` → system notification settings intent.
- `CalendarSyncCard` toggle / `Grant Access` → calendar runtime permissions prompt; `App Settings` → app details intent.
- Lifecycle `ON_RESUME` re-checks notification & calendar permissions and refreshes calendars if granted.
- `Complete` → immediate completion + snackbar with `Undo`; `+ Note` → `CompleteWithNoteDialog`.
- `New` / Edit icon → `ReminderEditorDialog`.

---

## Onboarding & Tour Overlays

### `OnboardingWizard`
- **Composable:** `OnboardingWizard`
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/onboarding/OnboardingWizard.kt`
- **Sub-composables:** `StepWelcomeAndPreferences`, `ExperienceChoiceCard`, `UnitChipGroup`, `StepFirstTank`, `StepHardwareBoost`, `StepNotificationsAndReady`
- **Layout Order:**
  1. Top bar (`"AquaTrack Setup"`, `"Step X of 4"`, `LinearProgressIndicator`) + `HorizontalDivider`.
  2. `AnimatedContent` step body:
     - **Step 1 (`StepWelcomeAndPreferences`):** 2 `ExperienceChoiceCard`s (`New to fishkeeping` / `Experienced fish keeper`) + `Preferred Units` card (`Volume`, `Temperature`, `Water Hardness` `UnitChipGroup`s).
     - **Step 2 (`StepFirstTank`):** shared `TankFormFields` (photo picker, name, size presets, dimensions, water type) + `Current Stage` radio cards (`Planning / Setting up`, `Currently cycling`, `Established`).
     - **Step 3 (`StepHardwareBoost`):** `Skip for now` button, `Filtration` card (type `FilterChip`s opening `FilterPickerDialog` + `FilterSummaryCard`), `Lighting & CO₂` card (`Co2ChoiceOption` chips for freshwater + `Daily photoperiod` `Slider` 4–14 hrs).
     - **Step 4 (`StepNotificationsAndReady`):** `Enable local maintenance alerts` `Switch`, `Calendar Sync` `Switch`, `"You're all set!"` summary card, `Skip Notifications & Finish` `OutlinedButton`.
  3. Footer bar: `Back` / `Next` (Steps 1–3, plus `Skip for now` on Step 3) OR `Back` / `Finish & Take Tour` / `Skip Tour` (Step 4).
- **Modals launched:** `TankPhotoAdjustDialog`, `FilterPickerDialog`.
- **Triggers:** `onFinish(OnboardingResult)` saves tank/filtrations/photo and optionally sets `showSpotlightTour = true` on `DASHBOARD`.

### `SpotlightTourOverlay`
- **Composable:** `SpotlightTourOverlay` (and `Modifier.spotlightTarget`)
- **File:** `app/src/main/java/com/chrittershomelab/aquarium/ui/onboarding/SpotlightTourOverlay.kt`
- **Stops (`AquaTrackTourStops`):** `Home Dashboard`, `Bioload Tab`, `Species Tab`, `Water Tab`, `Care Tab`, `Settings` (circular cutout).
- **Layout:** Full-screen dimmed `Canvas` with animated pulsing cutout around registered target bounds + auto-positioned tooltip `Card` (`title`, `"X of 6"`, `description`, `Skip Tour`, `Back`, `Next` / `Done`).

---

## Shared Cards, Dialogs, Bottom Sheets & Utility Modals

| Composable | File | Purpose & Key Controls |
|---|---|---|
| `TankEditorDialog` | `ui/components/TankEditorDialog.kt` | Add/Edit Aquarium `AlertDialog`. Hosts `TankFormFields`, freshwater `Planted Tank` toggle + `Light Photoperiod` stepper/chips + `CO₂ Injection` switch + `Walstad Method` switch (with info & confirm dialog), `Filtration Setup` cards (swap/toggle/remove/`Add Filter`), `Equipment / Notes`, and `Delete Tank`. Launches `TankPhotoAdjustDialog`, `FilterPickerDialog`, `WalstadMethodConfirmationDialog`. |
| `WalstadMethodConfirmationDialog` | `ui/components/TankEditorDialog.kt` | Educational/safety `AlertDialog` (read-only info mode or confirmation mode with acknowledgment `Checkbox`). |
| `TankFormFields` | `ui/components/TankFormFields.kt` | Reusable form body shared by `TankEditorDialog` and `OnboardingWizard`: 16:9 tank photo preview (`Pick Photo`/`Change`/`Adjust`/delete), `Tank Name *`, `Tank Size Preset` chips, collapsible `L/W/H` & `Gallons / Override` editor + `Calc Vol`, `Water Type` chips. |
| `TankPhotoAdjustDialog` | `ui/components/TankPhotoAdjustDialog.kt` | Full-screen 16:9 photo crop/pan/zoom/rotate `Dialog` with rule-of-thirds overlay grid, `Straighten` `Slider`, `-90°`, `+90°`, `Reset`, `Save`, and close `X`. |
| `FilterPickerDialog` | `ui/components/FilterPickerDialog.kt` | `AlertDialog` with `Catalog (N)` / `Custom Filter` tabs, search field, type `FilterChip`s, catalog result cards, and custom filter form (`Name`, `Type`, `Loaded GPH *`, `Empty GPH`, `Max Rated Gal`, `Watts`, `External Water Vol`, `Media Baskets` stepper, `Mech`/`Bio`/`Chem` chips). Also exports `FilterSummaryCard` and `MediaStageBadge`. |
| `PhotoVerifyPickerSheet` | `ui/components/PhotoVerifyPickerSheet.kt` | `ModalBottomSheet` for species photo verification: thumbnail, rename `IconButton` (opens Rename `AlertDialog`), status badge, delete species `IconButton`, verified `Switch` + clear photo icon, `Fetch API Photos`, `Local Photo` picker, `Paste URL` (opens URL preview `AlertDialog`), and 2-column `CandidatePhotoCard` grid. |
| `BackupAndSettingsSheet` | `ui/components/BackupAndSettingsSheet.kt` | `ModalBottomSheet` titled `"Settings, Photos & Backup"`: `Units & Display` chips (`Volume`, `Temperature`, `Water Hardness`), `I'm an experienced fish keeper` `Switch` (+ `ExperiencedKeeperConfirmDialog`), `App Tour` (`Replay App Tour`), `Offline Species Photo Cache` (auto-fetch switch + prefetch progress/buttons), `App Updates` (auto-check & pre-release switches, download/verify/permission states, `Check for Updates`, `Releases`, `View Changelog`), `Tank Summary & Share` (`Copy Text`, `Share`), `JSON Backup & Restore` (`Export File`, `Import File`, `Copy JSON`, `Paste JSON` dialog, Restore Replace/Merge dialog), debug-only `DevBackupSyncCard`, and `Backup & Persistence Audit` checklist. |
| `DevBackupSyncCard` | `ui/components/DevBackupSyncCard.kt` | Debug-only (`BuildConfig.DEBUG`) self-hosted Docker sync card: `Server URL`, `API Key` (visibility toggle), `Test Connection`, `Push Local Data`, `Pull From Server`, `Restore Full Export (/api/export)`, last sync timestamp, and status/error messages. |
| `AppUpdateBanner` | `ui/components/AppUpdateBanner.kt` | Collapsible top banner shown in `AquaTrackRoot` for available updates, download progress, checksum verification, unknown-sources install permission, or errors. Dismiss / cancel download `IconButton`. |
| `WhatsNewDialog` | `ui/components/WhatsNewDialog.kt` | Release-notes `AlertDialog` (`"What's New in AquaTrack v<version>"`) rendering structured `Heading`, `Bullet`, and `Paragraph` blocks with scroll gradient/pill and `Got It` button. |
| `HomeWaterParametersCard` | `ui/components/WaterParametersCards.kt` | Unified Home water card (`HomeSafetyPill`, `HomeEnvironmentParameterRow`, `CompatibilityConflictsBanner`, `LogParameterChip`, `CompactStatusPill`). Opens `StabilityGuidanceBottomSheet` and `ParameterTipDialog`. |
| `WaterChemistryTargetsCard` | `ui/components/WaterParametersCards.kt` | Unified Water Logs chemistry & target overlap card (`ChemistryTargetRow`, `CompatibilityConflictsBanner`, `TankPlantNutrientSummarySection`). Opens `StabilityGuidanceBottomSheet` and `ParameterTipDialog`. |
| `SpeciesCareProfileSection` & `SpeciesCompatibilityBadge` | `ui/components/RecommendedParametersCard.kt` | Expandable species care/nutrient tags and tank compatibility pill used in `SpeciesCatalogCard`. Also contains `TankPlantNutrientSummarySection` used in `WaterChemistryTargetsCard`. |
| Core Shared Primitives | `ui/components/AquaTrackComponents.kt` | `StatusBadge`, `TankSelectorBar`, `BioloadSegmentedBar`, `SpeciesThumbnail`, `EmptyTankPlaceholder`, `ExperiencedKeeperConfirmDialog`, `OverstockingCoverageBanner`, plus palette/formatter helpers. |
| Scroll Indicators | `ui/components/ScrollbarModifiers.kt` | `Modifier.aquaVerticalScrollbar` and floating `AquaScrollDownIndicator`. |
