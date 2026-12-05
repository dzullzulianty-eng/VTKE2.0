Vita3K Android Phase 9 — Dependency Repair Report
Date: 2026-12-06

STATUS
This report corrects the Phase 7 dependency count and CMake's Android submodule gate.
Android frontend requires 26 pinned source submodules plus two SDL ARM64 static archives.
The prior list incorrectly counted nativefiledialog-extended as required even though
CMake only adds it for desktop builds and Android uses its native document picker.

A. 26 REQUIRED PINNED SOURCE SUBMODULES
 1. external/better-enums @ c35576bed0295689540b39873126129adfa0b4c8
 2. external/capstone @ 097c04d9413c59a58b00d4d1c8d5dc0ac158ffaa
 3. external/concurrentqueue @ 6dd38b8a1dbaa7863aa907045f32308a56a6ff5d
 4. external/cubeb @ f9c118ddc050d15ffb3ac2babff06a833d0ac740
 5. external/dlmalloc @ e98f4ee160380d7c39dc1f04e7488bcf0770d391
 6. external/dynarmic @ d8b33e4311fbb41aac376cc8b644c47df03c1549
 7. external/ffmpeg @ e1ff6caa9129e349cb59b43c0e19af3757c0fbee
 8. external/fmt @ 640e0c02d48e19076e976b395d919c815a27ae5d
 9. external/glslang @ 76b52ebf77833908dc4c0dd6c70a9c357ac720bd
10. external/imgui @ c6e0284ac58b3f205c95365478888f7b53b077e2
11. external/imgui_club @ ea49dd3c6803088d50b496e3fe981501543b7cbc
12. external/libadrenotools @ f4ce3c9618e7ecfcdd238b17dad9a0b888f5de90
13. external/LibAtrac9 @ 82767fe38823c32536726ea798f392b0b49e66b9
14. external/libfat16 @ 14ec3073358544c70b77702ff6394f09ce349c59
15. external/printf @ c75def6db38f9978c55e8d27227858df911cd727
16. external/psvpfstools @ ab1aa9b36388843f6a9f8dc86b1746f1f2a7e557
17. external/pugixml @ a0e064336317c9347a91224112af9933598714e9
18. external/sdl @ 6dc7ea96e70a4cb4f3aa7dbc079af9c4616a8987
19. external/spdlog @ 7e635fca68d014934b4af8a1cf874f63989352b7
20. external/SPIRV-Cross @ bccaa94db814af33d8ef05c153e7c34d8bd4d685
21. external/stb @ 5736b15f7ea0ffb08dd38af21067c314d6a3aae9
22. external/vita-toolchain @ bbb2c95d41cd4037df86529217387979745426b6
23. external/Vulkan-Headers @ 450ead13e1064584da027d91192bd7bfb724640f
24. external/VulkanMemoryAllocator-Hpp @ f2bf7d00fe8e23eb1ce11b4a7d2c4869432a85df
25. external/xxHash @ bbb27a5efb85b92a0486cf361a8635715a53f6ba
26. external/yaml-cpp @ f7320141120f720aecc4c32be25586e7da9eb978

B. 2 REQUIRED SDL ARM64 STATIC ARCHIVES
  - external/sdl/android/lib/arm64-v8a/libSDL2.a
  - external/sdl/android/lib/arm64-v8a/libcpufeatures.a

These must be real Unix ar archives (header !<arch>\n), not empty placeholders.
The dependency checker now validates the archive header.

C. 7 SUBMODULES NOT REQUIRED BY THIS ANDROID FRONTEND PROFILE
  - external/boost — conditional: use Android vcpkg/system Boost if found; otherwise upstream custom Boost source may be required
  - external/dirent — optional: not required on Android
  - external/googletest — optional: tests disabled
  - external/nativefiledialog-extended — excluded: desktop file dialogs disabled
  - external/sdl2-cmake-scripts — excluded: Android uses Android SDL submodule
  - external/tracy — optional: profiling disabled
  - external/unicorn — optional: USE_UNICORN disabled

D. HOST TOOLCHAIN REQUIRED (not bundled in the source ZIP)
  - JDK 17+
  - Android SDK Platform 34
  - Android Build Tools 34.0.0
  - Android NDK 26.3.11579264
  - Android SDK CMake 3.22.1
  - Git, Python 3, and vcpkg
  - vcpkg packages for triplet arm64-android: boost-filesystem, boost-system, openssl, curl
  - Internet/DNS access to GitHub, services.gradle.org, dl.google.com, Google Maven, and Maven Central on first build

E. RUN FROM PROJECT ROOT ON A CONNECTED LINUX BUILDER
  export ANDROID_SDK_ROOT="$HOME/Android/Sdk"
  export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/26.3.11579264"
  export VCPKG_ROOT="$HOME/vcpkg"
  ./tools/install-android-sdk-packages.sh
  ./tools/prepare-phase5-android-deps.sh
  ./tools/diagnose-phase9-build.sh
  ./tools/build-phase7-android.sh

The prep script fetches only locked commits, validates origin URLs and clean checkouts,
and verifies both SDL archive headers. No dummy binaries are created.

F. GRADLE 8.6
The wrapper remains pinned to Gradle 8.6 because Android Gradle Plugin 8.4.1 requires
Gradle 8.6. The wrapper now retries transient failures and checks the official SHA-256.
The first run still requires access to services.gradle.org unless that distribution is
already cached under GRADLE_USER_HOME/wrapper/dists/gradle-8.6-bin.

G. LIMITATIONS
This environment cannot resolve github.com, services.gradle.org, or dl.google.com (DNS failure).
Therefore I could not fetch these source trees or the Gradle distribution here, and could
not compile an APK. Run the scripts on a connected Linux host or with the included CI workflow.
A successful dependency preflight is not itself proof of a successful native link or game boot.
