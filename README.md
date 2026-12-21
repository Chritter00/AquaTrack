<h1>
  <img src="docs/assets/app_icon.png" alt="AquaTrack icon" width="48" height="48" align="absmiddle" />
  AquaTrack 🐠
</h1>

An ad-free, subscription-free Android aquarium stocking, bioload, and maintenance tracker built with **Kotlin** and **Jetpack Compose** (`com.chrittershomelab.aquarium`).

AquaTrack helps fish keepers plan tank setups, track inhabitants and plants separately, calculate real-world filtration and bioload needs, and stay on top of recurring tank maintenance—all offline-first without ads, paywalls, or cloud lock-in.

## 📊 Development Status: ~45% Complete (Early Alpha)

| Tank Type | Status |
| :--- | :--- |
| **Freshwater & Planted** | Nearly complete — core stocking, bioload math, offline species catalog, filtration checks, and maintenance reminders are functional. |
| **Marine & Brackish** | Needs significant work — salinity/parameter handling, marine species workflows, and dedicated filtration/bioload rules are still in early planning and need a lot of work. |

*(Looking for experienced marine/saltwater hobbyists to help test and guide marine features as development ramps up.)*

## ✨ Current Features

- **Offline Species Catalog:** Bundled 18,606-species FishBase freshwater dataset (built via DuckDB) so common and niche species load instantly offline, with support for species renaming.
- **Resident Organization:** Separate tracking for fish, plants, and invertebrates within each tank, paired with auto-fetched species photos.
- **Bioload & Filtration Math:** Calculates stocking load using tank size, species mass/surface-area bioload offset by live plants, canister-volume math, and under-filtration warnings (flagged when turnover is `< 3x`).
- **Maintenance & Reminders:** Time-of-day maintenance reminders with calendar sync, overstocking water-change overrides, and GH/KH tracking in ppm.
- **Ad-Free & Privacy-First:** No ads, no subscriptions, no required accounts—just direct APK installs and local persistence.

## 🛠 Tech Stack

- **Platform:** Android (Native)
- **Language & UI:** Kotlin, Jetpack Compose
- **Data:** Offline FishBase freshwater catalog (DuckDB-processed)

## 📦 Installation

This app is distributed via direct APK builds attached to GitHub Releases rather than the Play Store. Download the latest APK from the Releases tab once available and install it on your Android device (API 30+).

## 🤝 Credits & Acknowledgments

- **Author & Lead Developer:** Christopher Odom (`chrittershomelab`)
- **UI/UX Feedback:** Mel
- **AI Development Helpers:**
  - **Google Gemini** — Architecture brainstorming, bioload/filtration math design, documentation, and troubleshooting.
  - **Google Antigravity** — Agentic coding assistance, refactoring, and build/repo automation inside Android Studio.

*All code, design decisions, and repository ownership remain human-led; AI tools were used as collaborative assistants.*
