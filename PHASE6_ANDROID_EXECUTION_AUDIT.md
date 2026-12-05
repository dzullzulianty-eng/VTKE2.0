# Phase 6 — Android Native Execution Path Audit

## Important correction to the earlier gap list

The Phase 5 source does **not** lack all firmware/game-loading functionality. The original Vita3K Android application path is present in this tree:

```text
Dashboard MainActivity
  -> Emulator Activity
  -> SDLActivity.getLibraries() loads "Vita3K"
  -> Android CMake target: vita3k SHARED (output name: libVita3K.so)
  -> SDL invokes the native application entry point in vita3k/main.cpp
  -> SDL_Init / config / app::init / init_libraries
  -> Vita3K home/library UI
  -> selected installed title
  -> load_app() / run_app()
  -> guest threads + renderer/audio/input
```

Firmware and package installation services are also present in the original application path (`install_pup`, `install_pkg`, package code and the frontend's firmware/package dialogs). The installed-title launch path is present in `interface.cpp` and called from `main.cpp`.

Therefore, the current Android dashboard can launch the **existing full Vita3K frontend**, provided the native library and all exact build dependencies are restored and built. The game library/firmware setup UI is still the original Vita3K interface after tapping **BUKA EMULATOR**.

## What is actually not implemented

A separate, UI-free/headless `EmulatorSession` JNI API is not implemented. It is not needed for the existing full-frontend launch path described above. Creating a second bootstrap without extracting the initialization, title lookup, renderer ownership, event loop, and teardown from `main.cpp` would duplicate or conflict with the current SDL/GUI lifecycle. This phase deliberately does not add fake JNI stubs or an empty `.so`.

## Code changes in this phase

1. `android/build.gradle` explicitly enables `VITA3K_BUILD_FRONTEND=ON` for the Android native build. This prevents an accidental Core-only configuration from producing no `Vita3K` shared library.
2. Android Gradle builds explicitly disable unit-test and auxiliary-tool targets.
3. Android Gradle builds disable optional Tracy profiling, avoiding a profiling-only native dependency in normal phone builds.
4. `tools/check-phase6-android-execution.py` verifies the Java -> SDL -> native target -> app startup -> game loader and firmware-install source connections, then checks the locked Android dependency set.
5. `tools/build-phase6-android.sh` provides a guarded build path. It requires the exact upstream Git root revision, initializes its pinned submodules, runs the preflight, and invokes Gradle.

## Dependency status of the supplied ZIP

The supplied ZIP has no `.git` database and its `external/*` Git-submodule folders are empty. The source snapshot records the exact upstream root revision and 33 locked submodule SHAs. The full Android frontend build requires the frontend submodules as well as the Android SDL prebuilt libraries. These bytes cannot be reconstructed from empty directories; they must be checked out from the exact upstream gitlinks.

The checker deliberately reports those missing dependencies as a build blocker instead of treating directory names as source files.

## Build route

Use a real Git checkout of the exact upstream revision `a62e232024d21ca4a74d16a5d5cacedf66bd39ea`, then apply this Phase 6 source overlay and run:

```sh
./tools/build-phase6-android.sh :android:assembleDebug
```

The script refuses a different root revision and checks exact required submodule commits before Gradle starts. For a release build, use `:android:assembleRelease` after configuring the release signing variables/keystore used by `android/build.gradle`.

## Verification boundaries

- Source integration checks: performed by `tools/check-phase6-android-execution.py`.
- Exact dependency checkout: not possible in this offline workspace; the ZIP's submodule directories are empty and it has no `.git` metadata.
- Android NDK configuration/native link: not run.
- Gradle compilation/APK packaging: not run.
- Firmware installation and PS Vita game boot on a phone: not run.

No successful APK, firmware boot, game boot, Vulkan/OpenGL runtime, or device-performance result is claimed by this source-only update.
