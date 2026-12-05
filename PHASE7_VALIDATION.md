# Phase 7 Validation Record

Date: 2026-12-06

## Source checks

Run:

```bash
python3 tools/check-phase6-android-execution.py
python3 -m py_compile tools/check-phase6-android-execution.py tools/fetch-android-dependencies.py
bash -n tools/build-phase7-android.sh tools/prepare-phase5-android-deps.sh tools/prepare-android-vcpkg.sh
```

Final source audit: **28/28 checks passed**. The checker verifies the dashboard-to-SDL-to-native entry path, startup firmware prompt, PUP/PKG document picker flow, SDL Activity installer callback, native file validation, config bridge, and build prerequisites. XML parsing of `AndroidManifest.xml`, Python syntax checks, and Bash syntax checks also passed. Dependency preflight remains blocked until the pinned source submodules and SDL ARM64 archives are present.

## Build attempt

A Gradle compile attempt was made using the repository wrapper (`Gradle 8.6`). It stopped before project configuration because the environment could not resolve `services.gradle.org` (`UnknownHostException`; DNS/network unavailable). No APK was produced or claimed.

## Known blockers

- 26 pinned source submodules required by this Android frontend profile were not populated in the packaging environment.
- Two SDL ARM64 static archives were not present because the SDL submodule was not populated.
- Android SDK 34 / NDK 26.3.11579264 / CMake 3.22.1 and vcpkg libraries were not available for an NDK build in the packaging environment.
- Device runtime testing has not been performed.

The project includes scripts to fetch exact dependency commits and prepare vcpkg packages on a connected Linux build host. It does not manufacture placeholder archives.

## Phase 9 dependency correction

The Android CMake preflight and both dependency scripts now exclude `external/nativefiledialog-extended` because the target is only added for desktop frontend builds. Correct Android profile: **26 required source submodules + 2 SDL ARM64 static archives** (28 missing filesystem items when none are present), with 7 optional submodules. Phase 9 static source audit: **33/33 checks passed**. The actual dependency preflight remains blocked in the packaging environment because the source directories and SDL archives could not be downloaded; DNS resolution to GitHub, Gradle services, and Android download hosts failed. No APK compile or device boot is claimed.
