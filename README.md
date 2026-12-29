# Silver Eagle Magic (BarTricks)

Native Android (Kotlin) bar-magic app for Samsung Galaxy devices.

## Trick 1 — Silver Eagle Into Phone
- **Seamless Transparent Wallpaper Stage**: Uses `FLAG_SHOW_WALLPAPER` + edge-to-edge immersive mode so the app displays your phone's real home-screen wallpaper with zero visible UI.
- **Exact Physical Size Match**: Defaults to the exact **40.6 mm** American Silver Eagle diameter via hardware DPI, with a hidden calibration overlay so you can lay your real coin on the screen and dial in a sub-millimeter match.
- **Photorealistic Type 2 Artwork**: 2025 Walking Liberty obverse (with AW artist monogram) and Type 2 Landing Eagle reverse, complete with dynamic tilt-reactive silver sheen and directional drop shadow.
- **120Hz Physics, Synthesized .999 Silver Audio & Samsung Haptics**: Tilt to roll/slide, poke/drag/flick with fingers, double-tap for a 3D coin flip, and pour off the bottom edge (or swipe out) back into reality.
- **Stealth Controls**:
  - **Open Magician Calibration & Settings**: 3-finger touch anywhere *or* 4 rapid taps in the top-left corner.
  - **Volume Down Stealth Trigger**: Silently drop the coin into (or release it from) the screen without touching the glass.

## Building an Installable Samsung APK
Push to `main` on GitHub — the included [GitHub Actions workflow](.github/workflows/build-apk.yml) automatically runs unit tests and builds `SilverEagleMagic-debug-apk` (`app-debug.apk`) ready to download directly onto your Samsung phone.

To build locally with Android Studio or Gradle:
```bash
gradle assembleDebug
```
The APK will be generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Roadmap (15-Trick Slot Architecture)
`TrickRegistry` already scaffolds all 15 programmable trick slots and voice-cue hooks for:
- Shake-to-wake launcher
- Speech recognition routing (e.g., naming a card triggers Slot 7)
- Companion effects: Magnetic/Telekinetic Coin, X-Ray Metal Detector, Digital Coin Melt, Coin-to-Photo Reveal.
