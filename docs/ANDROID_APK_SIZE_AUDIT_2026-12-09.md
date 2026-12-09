# Android APK Size Audit and Build Fix — 2026-12-09

## Measured baseline

The Android artifact from workflow run `48331819747` (commit `ca900586f7`) was downloaded and inspected as a ZIP and as an APK.

- GitHub Actions artifact ZIP: 54,497,525 bytes.
- APK inside that ZIP: 104,673,162 bytes (about 99.8 MiB). The ZIP size is not the APK size.
- 18 DEX files: 66,221,820 uncompressed bytes (about 63.2 MiB).
- ARM64 native libraries: 51,976,176 uncompressed bytes.
- x86_64 native libraries: 54,650,592 uncompressed bytes.
- The APK contains both `lib/arm64-v8a/` and `lib/x86_64/` native libraries.

The tracked Android drawable and other source assets are comparatively small. The dominant contributors are the unshrunk DEX payload and two native CPU architectures in one universal APK.

## Root causes found in source

1. `.ci/build-android.sh` selected `Reldebug` whenever the CI keystore was absent.
2. The `Reldebug` variant explicitly disables R8 and resource shrinking and compiles native code with `RelWithDebInfo`.
3. `android/app/build.gradle` packaged `arm64-v8a` and `x86_64` together into one APK.
4. The Tracy CMake option was configured only for non-Release builds. A stale CMake cache value could leave the profiler option enabled when reconfiguring a build directory as Release.

## Changes in this branch

- Build separate ARM64 and x86_64 APKs using Gradle ABI splits; do not generate a universal APK.
- Make Release the default CI/distribution build, independent of whether a private CI signing key is configured. The existing Gradle release signing fallback remains in place.
- Keep the x86_64 APK temporarily in the CI artifact directory so the existing x86_64 Android emulator smoke test can install it. Remove it before uploading the phone artifact, leaving the ARM64 APK as `app.apk`.
- Explicitly turn off Tracy core integration for Release builds without modifying the persistent CMake cache value.
- Add build-time checks that each split contains only its expected native ABI, that the Vita3K core library exists, that the APK is under 60 MiB, and that the DEX payload is under 32 MiB.

## Validation boundary

The baseline APK was inspected directly. The final reduced size and installation smoke test must be taken from the GitHub Actions run for this branch. No post-fix APK size is claimed in this report until that run completes successfully.
