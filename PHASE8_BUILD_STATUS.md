# Phase 8 build status

## Source validation

`tools/validate-phase8-wizard.sh` completed successfully. It checks the onboarding resources and four stages, first-run routing, persisted completion, firmware picker/native argument/callback linkage, settings preference wiring, Java delimiter balance, AndroidManifest XML parsing, and background asset dimensions.

## Android compile attempt

Command attempted:

```bash
./gradlew --offline :android:compileDebugJavaWithJavac
```

The build did not reach Gradle tasks. The wrapper first needed the Gradle 8.6 distribution, then failed to resolve `services.gradle.org` (`UnknownHostException`). This is an environment/download blocker, not evidence that Java compilation passed or failed.

## Still required before APK/device testing

- Download and initialize the pinned dependencies listed in `PHASE7_MISSING_DEPENDENCIES.txt`.
- Provide the two SDL Android ARM64 prebuilt libraries listed by the Phase 7 dependency preparation script.
- Install the Android SDK/NDK/CMake toolchain described in `README_PHASE7_ANDROID.md`.
- Run `:android:assembleDebug`, install the resulting APK, and verify firmware installation and an actual game boot on an Android device.

No APK is included in this archive. The project is source-only at this stage.


## Phase 9 dependency correction

The Android CMake gate and dependency scripts now exclude `external/nativefiledialog-extended` on Android. Android requires 26 pinned submodules plus the two SDL ARM64 archives. `Gradle 8.6` remains the correct wrapper version for Android Gradle Plugin 8.4.1; retry and SHA-256 verification settings have been added.
