<h1>
  <img src="docs/assets/app_icon.png" alt="AquaTrack icon" width="48" height="48" align="absmiddle" />
  AquaTrack 🐠
</h1>

An ad-free, subscription-free Android aquarium stocking, bioload, and maintenance tracker built with **Kotlin** and **Jetpack Compose** (`com.chrittershomelab.aquarium`).

AquaTrack helps fish keepers plan tank setups, track inhabitants and plants separately, calculate real-world filtration and bioload needs, and stay on top of recurring tank maintenance—all offline-first without ads, paywalls, or cloud lock-in.

[![Watch AquaTrack Demo](https://img.youtube.com/vi/pzTDgJt0KXg/0.jpg)](https://youtube.com/shorts/pzTDgJt0KXg)

## 📊 Development Status: ~45% Complete (Early Alpha)

| Tank Type | Status |
| :--- | :--- |
| **Freshwater & Planted** | Core stocking, v2 bioload/offset math, Walstad support, water-log editing, offline species catalog, filtration checks, and maintenance reminders are functional. |
| **Marine & Brackish** | Early planning — salinity/parameter handling, marine species workflows, and dedicated filtration/bioload rules still need significant work. |

*(Looking for experienced marine/saltwater hobbyists to help test and guide marine features as development ramps up.)*

## ✨ Current Features

- **Offline Species Catalog:** Bundled 18,606-species FishBase freshwater dataset (built via DuckDB) so common and niche species load instantly offline, with support for species renaming.
- **Resident Organization:** Separate tracking for fish, plants, and invertebrates within each tank, paired with auto-fetched species photos.
- **Bioload, Filtration & Walstad Math (v2):** Computes gross stocking load alongside multiplicative/capped filtration and plant offsets, chemical media bonuses, geometric tank-profile checks, Walstad method support, and under-filtration warnings.
- **Water Logs & Chemistry Evaluation:** Add and edit water tests in a bottom-sheet form, track trends and swings, view card status summaries, and read beginner-friendly labels (e.g., Ammonia (NH₃), Nitrate (NO₃)) with GH/KH in ppm.
- **Maintenance & Reminders:** Time-of-day maintenance reminders with calendar sync and per-tank overstocking/water-change banner controls.
- **Ad-Free & Privacy-First:** No ads, no subscriptions, no required accounts—just direct APK installs and local persistence (Room DB v12 with migrations).

## 🛠 Tech Stack

- **Platform:** Android (Native)
- **Language & UI:** Kotlin, Jetpack Compose
- **Persistence & Data:** Room (v12), offline FishBase freshwater catalog (DuckDB-processed)

## 📦 Installation

This app is distributed via direct APK builds attached to GitHub Releases rather than the Play Store. Download the latest APK from the Releases tab once available and install it on your Android device (API 30+).

## 🤝 Credits & Acknowledgments

- **Author & Lead Developer:** Christopher Odom (`chrittershomelab`)
- **UI/UX Feedback:** Mel
- **AI Development Helpers:**
  - **Google Gemini** — Architecture brainstorming, bioload/filtration math design, documentation, and troubleshooting.
  - **Google Antigravity** — Agentic coding assistance, refactoring, and build/repo automation inside Android Studio.

*All code, design decisions, and repository ownership remain human-led; AI tools were used as collaborative assistants.*
