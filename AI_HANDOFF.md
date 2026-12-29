# AI Handoff — BarTricks (Silver Eagle Magic)

> **Purpose:** Fast orientation guide for any AI agent or developer continuing work on this repository.

---

## 1. Project Overview
- **Owner / Repo:** `JpWon/BarTricks` (`https://github.com/JpWon/BarTricks.git`)
- **Local Directory:** `C:\JP\BarTricks`
- **Target Device:** Samsung Galaxy (Android 8.0+ / API 26–35, tuned for Samsung One UI & linear haptic actuators)
- **Distribution Strategy:** Direct-download installable APK (via GitHub Actions cloud builds) during rapid solo-dev prototyping, architected cleanly (Kotlin, AndroidX, Material 3, R8 ProGuard rules, unit tests) for potential future Google Play Store release.
- **Ecosystem Context:** Part of JP's broader project suite alongside **Overlord** and **Overlord AI** (`info@overlordai.co`).

---

## 2. Current Implementation — Trick #1: Silver Eagle Into Phone
Performs a close-up bar magic routine with a real **40.6 mm Type 2 American Silver Eagle** (2025 Walking Liberty obverse with the Adolph Weinman `AW` monogram beneath *IN GOD WE TRUST*, and Emily Damstra Type 2 Landing Eagle reverse):
1. **Live Transparent Wallpaper Stage (`FLAG_SHOW_WALLPAPER`)**: The app opens completely transparent over the user's real Samsung home-screen wallpaper with system bars hidden (immersive edge-to-edge). When armed or after exit, the phone is visually indistinguishable from a blank home-screen page.
2. **Vanish → Entry**: Magician places the real Silver Eagle on the glass, vanishes it with sleight of hand, and triggers the digital coin to appear directly under the glass with a ripple animation, synthesized glass-tap + `.999` silver ring audio, and haptic thud.
3. **Interactive Play**: 120Hz accelerometer/gravity physics roll and slide the coin across the glass with velocity-scaled metallic edge clinks, haptics, dynamic tilt-reactive silver sheen, directional drop shadow, touch drag/flick momentum, and double-tap 3D flip between heads and tails.
4. **Exit to Reality**: Tilt steeply downward to "pour" the coin off the bottom edge into the waiting hand holding the real palmed coin (or swipe/flick off edge), resetting cleanly back to pure wallpaper.

### Stealth Magician Controls
- **Open Calibration & Settings Sheet:** 3-finger touch anywhere on screen **or** 4 rapid taps in the top-left corner.
  - Displays a glowing calibration ring over the coin so the user can lay their physical 40.6 mm Silver Eagle on the glass and dial in exact physical scale.
  - Configures Entry Trigger Mode (`Tap/Slap`, `Hand-Lift Reveal`, `Volume Stealth`), Exit Mode (`Pour + Flick`, `Pour Only`, `Flick Only`), Starting Face, Sound, Haptics, and Tilt Sensitivity.
- **Volume Down Button:** Silently triggers coin entry (when armed) or exit (when active) without touching the glass.

---

## 3. Repository & Asset Map

| Path | Description |
|---|---|
| `app/src/main/AndroidManifest.xml` | App manifest, `VIBRATE` permission, portrait transparent wallpaper activity |
| `app/src/main/res/values/themes.xml` | `Theme.SilverEagle.TransparentWallpaper` (`windowShowWallpaper=true`, transparent window) |
| `app/src/main/res/drawable-nodpi/coin_obverse.png` | 1024×1024 RGBA transparent 2025 Walking Liberty Silver Eagle (with `AW` monogram) |
| `app/src/main/res/drawable-nodpi/coin_reverse.png` | 1024×1024 RGBA transparent Type 2 Landing Eagle reverse |
| `app/src/main/res/mipmap-*/ic_launcher*.png` | Launcher icons (`mdpi` through `xxxhdpi`) |
| `app/src/main/java/com/silvereagle/magic/MainActivity.kt` | Immersive wallpaper host, gravity/linear-acceleration sensor pipeline, slap detector, volume key stealth hook |
| `app/src/main/java/com/silvereagle/magic/ui/SilverEagleCanvasView.kt` | Custom 120Hz canvas: entry/exit animations, dynamic silver sheen, contact shadow, 3D flip, touch drag/flick, secret menu gestures |
| `app/src/main/java/com/silvereagle/magic/ui/CalibrationOverlayDialog.kt` | Bottom-sheet calibration slider (mm) + trigger/realism settings + 15-trick roster view |
| `app/src/main/java/com/silvereagle/magic/physics/CoinPhysicsEngine.kt` | Pure Kotlin 2D rigid-body coin physics, edge bounce impacts, steep-tilt bottom pour-out detection |
| `app/src/main/java/com/silvereagle/magic/audio/SilverSoundEngine.kt` | Procedural PCM synthesizer generating `.999` silver bell harmonics (~4.3 / 6.5 / 9.2 / 11.9 kHz) + glass tap transients (no external audio files needed) |
| `app/src/main/java/com/silvereagle/magic/haptics/HapticEngine.kt` | Android O+ `VibrationEffect` waveforms tuned for Samsung actuators |
| `app/src/main/java/com/silvereagle/magic/config/AppSettings.kt` | `SharedPreferences` persistence for calibration, triggers, audio/haptics, active trick slot, and custom labels |
| `app/src/main/java/com/silvereagle/magic/tricks/TrickRegistry.kt` | 15-slot programmable trick registry + voice-cue routing scaffold |
| `app/src/test/java/com/silvereagle/magic/` | JUnit tests for `CoinPhysicsEngine` and `TrickRegistry` |
| `.github/workflows/build-apk.yml` | GitHub Actions CI: runs unit tests and builds downloadable `SilverEagleMagic-Samsung-APK` (`app-debug.apk`) |

---

## 4. Build & Deployment
- **Cloud APK Build (Zero Local SDK Needed):** Every push to `main` runs `.github/workflows/build-apk.yml` on GitHub Actions (`ubuntu-latest`, JDK 17, Gradle 8.11.1, Android compileSdk 35) and uploads `SilverEagleMagic-Samsung-APK` (`app-debug.apk`) as a downloadable artifact.
- **Local Build (if JDK 17 + Android SDK installed):**
  ```bash
  gradle testDebugUnitTest
  gradle assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **Installing on Samsung:** Download `app-debug.apk` onto the phone → tap to open → allow "Install unknown apps" for the browser/Files app → launch **Silver Eagle**.

---

## 5. Planned Roadmap (Not Yet Implemented — Design in Progress)
1. **Shake-to-Wake App Flow:** Start with the physical Silver Eagle resting on top of the phone; a deliberate shake wakes/arms the app into Program 1 (`Silver Eagle Into Phone`) with subtle haptic confirmation.
2. **15 Programmable Trick Slots with Custom Labels:** Expand `TrickRegistry` so each slot (1–15) has a customizable label and triggers its own routine.
3. **Speech Recognition Trick Router:** Listen for subtle spoken cues (e.g., naming a thought-of card routes directly to Trick 7).
4. **Companion Coin + Phone Tricks (Slots 2–5):**
   - Slot 2: Magnetic / Telekinetic Coin
   - Slot 3: X-Ray / Metal Detector Mode (magnetometer or hidden touch zones)
   - Slot 4: Digital Coin Melt / Morph
   - Slot 5: Coin-to-Photo Reveal
