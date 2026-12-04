# פארם-רדאר (PharmRadar) — Android

Native Android application (Kotlin + Jetpack Compose + Material 3 + osmdroid) for live multi-medication stock lookup and split-order routing across **Super-Pharm** and **Maccabi Pharm** branches in Israel.

## Features
- **Saved Medication Cabinet:** Define strict medication specs once (Hebrew or English, form & strength) and persist matched Super-Pharm (`superposID`) and Maccabi (`largo_code`) IDs locally in `SharedPreferences`.
- **Live On-Device Stock Checks:** Direct HTTPS calls via `OkHttp` (zero intermediate backend) to Super-Pharm, Maccabi Pharm, Israeli CBS city codes (`data.gov.il`), and OpenStreetMap Nominatim.
- **Automatic Split-Order Routing:** Finds single-stop full matches first, or computes an optimal 2–3 stop split route when no nearby branch carries the full basket.
- **Orienteering Map & Legend RTL UI:** Forced Hebrew RTL layout, bundled `Heebo` typography, numbered ISOM control badges paired with `osmdroid` OpenStreetMap markers, and native intents for Waze, Google Maps, and phone dialer.
- **Optional Google Places Opening Hours:** Enriches Maccabi Pharm branches with exact weekly opening hours when `GOOGLE_MAPS_API_KEY` is provided (cached 7 days on-device).

## Build & Run
1. Ensure Android SDK (platform 36) and JDK 17+ are configured in `local.properties`:
   ```properties
   sdk.dir=C\:\\Users\\<user>\\AppData\\Local\\Android\\Sdk
   # Optional:
   GOOGLE_MAPS_API_KEY=your_key_here
   ```
2. Run unit tests:
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
3. Run Android Lint:
   ```powershell
   .\gradlew.bat lintDebug
   ```
4. Build debug / release APKs:
   ```powershell
   .\gradlew.bat assembleDebug
   .\gradlew.bat assembleRelease
   ```
