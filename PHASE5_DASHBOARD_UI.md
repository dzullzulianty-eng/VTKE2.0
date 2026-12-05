# Phase 5 — Android Dashboard UI

## What changed

- Added `MainActivity` as the Android launcher dashboard.
- Reused the supplied blue abstract wallpaper as the full-screen dashboard background.
- Added a circular three-dot settings control at the upper-right corner.
- Added a right-side settings drawer with grouped Audio, Graphics, Controls, and System sections.
- Added responsive portrait/landscape dashboard layout. The default orientation follows the device sensor; optional portrait and landscape locks are available in Settings.
- Kept the existing `Emulator` Activity as the SDL host. Its SDL surface and Vulkan surface lifecycle remain owned by SDL.

## Settings connected to Vita3K config

Dashboard settings are persisted with Android `SharedPreferences`. Before starting `Emulator`, `VitaConfigBridge` mirrors the supported global values into the existing `config.yml`:

- `audio-volume`, `ngs-enable`
- `backend-renderer`, `resolution-multiplier`, `v-sync`, `anisotropic-filtering`, `async-pipeline-compilation`
- `cpu-backend`, `cpu-opt`
- `enable-gamepad-overlay`, `overlay-scale`, `overlay-opacity`, `overlay-show-touch-switch`

Only these top-level keys are replaced or appended. Other configuration entries are retained. Existing values are imported into dashboard preferences on return from the native emulator when there are no unlaunched dashboard edits.

Audio and graphics changes are read by the emulator on its next startup. The Android orientation selection is applied immediately by the Activity.

## Build status and known limitation

The dashboard source and Android manifest were updated, but an APK build was not completed in this workspace. The Gradle wrapper attempted to download Gradle 8.6 and failed because `services.gradle.org` could not be reached. The source archive also retains the Phase 5 dependency/submodule limitation documented in `PHASE5_VALIDATION.md`; no native ARM64 library or APK is claimed as built or device-tested here.
