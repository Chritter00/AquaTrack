<h1>
  <img src="docs/assets/app_icon.png" alt="AquaTrack icon" width="48" height="48" align="absmiddle" />
  AquaTrack 🐠
</h1>

An ad-free, subscription-free Android aquarium stocking, bioload, and maintenance tracker built with **Kotlin** and **Jetpack Compose** (`com.chrittershomelab.aquarium`).

AquaTrack helps fish keepers plan tank setups, track inhabitants and plants separately, calculate real-world filtration and bioload needs, and stay on top of recurring tank maintenance—all offline-first without ads, paywalls, or cloud lock-in.



## 📊 Development Status: v0.15-alpha (~35% Complete — Early Alpha)

| Tank Type | Status |
| :--- | :--- |
| **Freshwater & Planted** | Core stocking, v2 bioload/offset math, Walstad support, water-log editing, offline species catalog, filtration checks, onboarding tour, unit preferences, optional self-hosted sync, and maintenance reminders are functional. |
| **Marine & Brackish** | Early planning — salinity/parameter handling, marine species workflows, and dedicated filtration/bioload rules still need significant work. |

*(Looking for experienced marine/saltwater hobbyists to help test and guide marine features as development ramps up.)*

## ✨ Current Features

- **Offline Species Catalog:** Bundled 18,606-species FishBase freshwater dataset (built via DuckDB) so common and niche species load instantly offline, with support for species renaming and cached care profiles.
- **Resident Organization:** Separate tracking for fish, plants, and invertebrates within each tank, paired with auto-fetched species photos and custom tank banner photos.
- **Bioload, Filtration & Walstad Math (v2):** Computes gross stocking load alongside multiplicative/capped filtration and plant offsets, chemical media bonuses, geometric tank-profile checks, Walstad method support, and under-filtration warnings.
- **Water Logs & Chemistry Evaluation:** Add and edit water tests in a bottom-sheet form, track trends and swings, view card status summaries, and read beginner-friendly labels (e.g., Ammonia (NH₃), Nitrate (NO₃)) with configurable volume (`gal`/`L`), temperature (`°F`/`°C`), and hardness (`dGH`/`dKH` or `ppm`) units.
- **Onboarding & App Tour:** Guided first-run setup wizard and interactive spotlight tour that can be replayed from Settings.
- **Maintenance & Reminders:** Flexible repeating or one-time maintenance reminders with guided water-change walkthroughs, water-change history logging, custom notification sounds and styles, quick actions, calendar sync, and overstocking banner controls.
- **Self-Hosted Sync (Optional):** Back up and sync your data with a self-hosted AquaTrack Docker server with multi-user accounts, a web UI, automatic two-way sync with deletion tombstones, optional public tank showcase on the login screen, and automatic local Home Wi-Fi vs. remote URL routing using last-write-wins resolution.
- **In-App Updates & Changelog:** Built-in GitHub Release update checker and offline-capable release history / "What's New" viewer.
- **Ad-Free & Privacy-First:** No ads, no subscriptions, no required accounts—just direct APK installs and local persistence (Room DB v25 with migrations).

## 🐳 Self-Hosted Docker Server (Optional)

You can run the optional AquaTrack backup & sync backend locally using the published GitHub Container Registry (GHCR) image:

```bash
# Pull the versioned release or latest image
docker pull ghcr.io/chritter00/aquatrack:v0.15-alpha
# or:
docker pull ghcr.io/chritter00/aquatrack:latest

# Run the container (adjust volume path, port, and credentials as needed)
docker run -d \
  --name aquatrack \
  --restart unless-stopped \
  -p 8112:8080 \
  -e API_SECRET=change-me \
  -e ADMIN_USER=admin \
  -e ADMIN_PASSWORD=change-me \
  -e ALLOW_REGISTRATION=true \
  -v /path/to/aquatrack-data:/app/data \
  ghcr.io/chritter00/aquatrack:v0.15-alpha
```

Optional environment variables `LOCAL_URL` and `REMOTE_URL` can also be set to pre-fill the "Connect Your Phone App" setup guide in the web UI.

## 🛠 Tech Stack

- **Platform:** Android (Native, API 29+)
- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Persistence & Data:** Room (v25), offline FishBase freshwater catalog (DuckDB-processed)

## 📦 Installation

This app is distributed via direct APK builds attached to GitHub Releases rather than the Play Store. Download the latest APK (`v0.15-alpha`) from the Releases tab and install it on your Android device (Android 10 / API 29+).

## 🤝 Credits & Acknowledgments

- **Author & Lead Developer:** Christopher Odom (`chrittershomelab`)
- **UI/UX Feedback:** Mel
- **AI Development Helpers:**
  - **Google Gemini** — Architecture brainstorming, bioload/filtration math design, documentation, and troubleshooting.
  - **Google Antigravity** — Agentic coding assistance, refactoring, and build/repo automation inside Android Studio.

*All code, design decisions, and repository ownership remain human-led; AI tools were used as collaborative assistants.*
