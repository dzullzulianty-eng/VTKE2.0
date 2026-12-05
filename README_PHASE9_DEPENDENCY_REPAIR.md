# Phase 9 — Android dependency repair and build instructions

## What was corrected

- Android now correctly skips `external/nativefiledialog-extended`; the Android frontend uses the Android document picker and CMake does not add the desktop NFD target on Android.
- The actual Android frontend dependency count is **26 pinned submodules + 2 SDL ARM64 static archives**, not 27 submodules.
- Fetch and preflight scripts use the same 7-entry optional list.
- Dependency fetch checks exact commit, expected Git origin, clean checkout, and the SDL archive magic header.
- The root-check logic supports the original upstream checkout and a ZIP/fork whose `UPSTREAM_REVISION.txt` still pins the same source snapshot.
- Gradle Wrapper 8.6 has retry settings and official SHA-256 verification.
- Added SDK installation and build-diagnosis scripts, plus a GitHub Actions workflow.

## Recommended route: GitHub Actions (best from an Android phone)

1. Create a private or public GitHub repository and upload/commit the contents of this ZIP (keep the root folder contents at the repository root, including `.github/`).
2. Open the repository on GitHub → **Actions**.
3. Select **Vita3K Android ARM64 Debug APK** → **Run workflow**.
4. Wait for the job to finish. If successful, open its run → **Artifacts** → download `Vita3K-Android-ARM64-Debug`.
5. Install the APK on an ARM64 Android device and test firmware install, package install, and game launch.

The workflow fetches the pinned commits and Gradle/Android build dependencies on GitHub-hosted Ubuntu. It does not promise the build will pass; errors will be visible in the job logs.

## Local Linux build

Requirements: JDK 17+, Git, Python 3, Android SDK, SDK Platform 34, Build Tools 34.0.0, NDK 26.3.11579264, CMake 3.22.1, and a vcpkg checkout.

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/26.3.11579264"
export VCPKG_ROOT="$HOME/vcpkg"

./tools/install-android-sdk-packages.sh
./tools/prepare-phase5-android-deps.sh
./tools/diagnose-phase9-build.sh
./tools/build-phase7-android.sh
```

`install-android-sdk-packages.sh` requires `cmdline-tools/latest/bin/sdkmanager`; alternatively install the same package versions from Android Studio → Tools → SDK Manager.

## Gradle 8.6

Do not replace 8.6 with an arbitrary latest Gradle: the Android Gradle Plugin is 8.4.1 and requires Gradle 8.6. The project wrapper downloads and verifies the pinned Gradle distribution on first run. First run requires network access to `services.gradle.org`; when DNS fails, retry from a network that can resolve the host, or use the included GitHub Actions workflow.

## What I could not do in this environment

The build container cannot resolve `github.com`, `services.gradle.org`, or `dl.google.com`. So I could repair and statically test the scripts and CMake logic, but cannot download the 26 dependency checkouts, SDL static libraries, Gradle runtime, Android SDK/NDK or vcpkg packages here. No APK build or device boot test is claimed.
