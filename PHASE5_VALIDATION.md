# Phase 5 Validation Report

## Revision and dependency identity

- Upstream repository: `https://github.com/Vita3K/Vita3K-Android`
- Source tag/revision: Android Release 12 / `v12`
- Root commit: `a62e232024d21ca4a74d16a5d5cacedf66bd39ea`
- Git tree at that revision contains **33 submodule gitlinks**. The lock file records each path, URL, and exact commit SHA.
- `tools/check-phase5-submodule-lock.py` confirms that all 33 manifest URLs match the 33 entries in `.gitmodules`.
- Because this delivered package is a ZIP without `.git`, the checker explicitly reports that it cannot validate root Git objects or submodule checkout HEADs from this extracted archive. The pin SHAs themselves were read from the upstream Git tree at the locked root revision.

## Code changes in this phase

1. `EmuSurface.java`
   - Removed the early/optimistic surface-ready signal from `surfaceCreated()`.
   - Publishes surface readiness after `SDLSurface.surfaceChanged()` completes SDL's native surface and resolution notification.
   - Publishes `false` before calling SDL teardown in `surfaceDestroyed()`.
2. `screen_renderer.cpp`
   - Changed the JNI-fed Android surface flag to `std::atomic_bool`.
   - Uses release-store in JNI and acquire-load before swapchain image acquisition.
   - Keeps an atomic declaration on desktop too, so the shared `.load()` call has the same type on all platforms.
3. Added the exact 33-entry submodule lock, overlay/preparation/checking scripts, Android host map, session extraction map, and this validation report.

## Checks actually run

- `python3 -m py_compile` for the Phase 5 Python helper scripts: PASS.
- `python3 tools/check-phase5-submodule-lock.py --root .`: PASS for 33/33 `.gitmodules` path/URL entries; expected limitation reported because this package has no `.git` metadata.
- `python3 tools/check-phase5-android-host.py`: PASS, 9/9 checks (atomic declarations/store/load, SDL surface callback ordering, SDL ownership retained).
- Existing Phase 2 direct UI-dependency check: PASS.
- Existing Phase 3 core-boundary/dependency closure checks: PASS (34 local targets from `modules`, 35 from `vita3k_core`; frontend targets excluded).
- Existing Phase 3 language resource parser: reports the same 10 malformed XML files inherited from earlier phases; files were not edited in Phase 5.
- Existing Phase 4 build-mode static check: PASS.

## Real CMake configure attempt

Command executed from this Phase 5 source folder:

```sh
cmake -S . -B /mnt/data/Vita3K-Core-Phase5-cmake-check \
  -DVITA3K_BUILD_FRONTEND=OFF \
  -DVITA3K_BUILD_TESTS=OFF \
  -DVITA3K_BUILD_TOOLS=OFF \
  -DTRACY_ENABLE_ON_CORE_COMPONENTS=OFF \
  -DUSE_LTO=NEVER
```

Result: configure exited with code 1 at `external/CMakeLists.txt:check_submodules_present()`. CMake reached the Core-only mode, skipped frontend/optional dependencies, then stopped at 21 empty source submodule paths. No build files were generated. This is a desktop/Linux configure attempt, not an Android NDK attempt.

Android-specific build environment facts: `ANDROID_NDK_HOME` and `VCPKG_ROOT` were unset in this workspace. Therefore no ARM64 Android CMake generation, native linking, Gradle build, APK, or device execution could be performed.

## Not completed / not claimed

- Dependency submodule sources were not downloaded or compiled here. The delivered ZIP contains `.gitmodules` but no Git object database and no populated external submodule trees.
- No `libvita3k_core.so` was built. `vita3k_core` remains an INTERFACE aggregation target; `vita3k_core_build` is a build entry target for the component graph, not a linkable shared library.
- No standalone JNI session bootstrap was added. `Emulator`/SDL host classes already exist, but Phase 4 Core-only mode excludes `main.cpp`, `interface.cpp`, `app_init.cpp`, and the original `Vita3K` shared-library target.
- The current application initialization is not headless-ready: `app::init()` unconditionally creates an ImGui context, `main.cpp` calls GUI configuration/setup and the app-selector path, and firmware/package setup is coupled to application startup. A true no-menu host requires factoring those responsibilities into a session API rather than linking GUI code back into Core-only mode.
- No firmware installation, game loading, OpenGL/Vulkan runtime, Android audio/input runtime, or Activity pause/resume device test was performed.

## Next required engineering task

Extract an explicit non-UI `EmulatorSession` API around the existing filesystem/configuration, firmware validation, SDL window/renderer attachment, core initialization, title metadata resolution, guest app loading, run/stop, and ordered destruction. Then add the JNI bootstrap and an Android shared-library target that links that real session. Keep firmware installation as a core service/API, not a dialog workflow. Only after this exists can an Android ARM64 `.so` and firmware/game-boot tests be honestly completed without a menu.


## Android dashboard UI extension

A later UI pass on this Phase 5 source package adds:

- `MainActivity` as the launcher dashboard, using the supplied blue wallpaper.
- A right-side settings drawer grouped into Audio, Graphics, Controls, and System.
- A `VitaConfigBridge` that changes only the matching top-level keys in the existing `config.yml`, preserving unrelated entries.
- Sensor-following orientation by default, with portrait and landscape lock options.
- The existing `Emulator` Activity remains the SDL host; the dashboard does not create a second EGL/Vulkan surface owner or claim to implement the missing native session bootstrap.

Dashboard static validation: `python3 tools/check-dashboard-ui.py` passes 17/17 checks (launcher routing, supplied wallpaper, right-side settings control, orientation handling, settings groups, SDL host/surface ownership, supported YAML keys, image integrity, config merge behavior, and Android XML parsing). The existing Android host check also passes 9/9 checks. A Gradle Java compile was attempted with `:android:compileDebugJavaWithJavac --offline`; the wrapper attempted to download Gradle 8.6 and failed because `services.gradle.org` was unreachable. Therefore Java compilation, Android native linking, APK packaging, and device testing remain unverified.
