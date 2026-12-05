# Vita3K Core-Only Build Mode — Phase 4

## Goal

Phase 4 adds a real CMake configuration switch for building the existing Vita3K emulator/runtime component graph without configuring the original application frontend. It continues from Phase 3 and does not remove or replace guest CPU/GPU/audio/kernel/memory/system-module source.

## Source archive prerequisite

The supplied Phase 3 ZIP contains `.gitmodules` metadata but does not contain a Git object database or the contents of several upstream submodules. A plain extracted ZIP cannot run `git submodule update` successfully. Use a Git checkout of the exact matching Vita3K Android revision and initialize its recursive submodules, or fetch each submodule at the matching recorded revision before configuring. Do not combine unrelated/latest third-party revisions.

The known missing source directories and Android-specific dependency delta are listed in `PHASE4_REQUIRED_CORE_SUBMODULES.txt`.

## New build options

| Option | Default | Purpose |
|---|---:|---|
| `VITA3K_BUILD_FRONTEND` | `ON` | Original application, GUI, app bootstrap, host file dialogs, package/firmware installation and desktop/Android `vita3k` target |
| `VITA3K_BUILD_TESTS` | follows frontend | Unit-test executables and GoogleTest dependency |
| `VITA3K_BUILD_TOOLS` | follows frontend | Auxiliary developer tools such as `gen-modules` |
| `TRACY_ENABLE_ON_CORE_COMPONENTS` | `OFF` when frontend is OFF (non-Release) | Optional core profiling; can be explicitly enabled if the Tracy submodule is present |

The default `VITA3K_BUILD_FRONTEND=ON` preserves the original project behavior. The reduced mode is opt-in.

## What is excluded when `VITA3K_BUILD_FRONTEND=OFF`

The top-level Vita3K component registration skips:

- `app` (including `app_init.cpp` and application bootstrap)
- `compat` presentation/service target used by the original frontend
- `gui` / ImGui
- `host` file-dialog integration
- frontend translation target `lang`
- package and firmware installer target `packages`
- original `vita3k` executable / Android shared-library target and its packaging post-build commands

External frontend dependencies are no longer configured in this mode: ImGui, ImGui Club, FAT16/package installer support, PSV package tools, native desktop file dialogs, Discord Rich Presence, and `cppcommon`. GoogleTest is optional with `VITA3K_BUILD_TESTS`.

The guest/runtime components remain registered, including CPU, Dynarmic path, kernel, memory, module loader, guest system modules, GXM, renderer, OpenGL/Vulkan utility, shader, audio, codec, NGS, IO, input, network, display, SFO, guest language, and `emuenv`.

## Build target semantics

- `vita3k_core` remains a CMake `INTERFACE` aggregation target. It is not a standalone `.a`/`.so` binary.
- `vita3k_core_build` is a real custom build-system target depending on `modules`. Building it builds the guest module library and its local CMake target dependencies.
- Individual component libraries remain separate static libraries. They are not merged into a synthetic monolithic archive.

Build command:

```sh
cmake --build build-core --target vita3k_core_build --parallel
```

## Desktop Core-only configure example

This mode still needs the normal Core dependencies and a system SDL2 development package on non-Android platforms:

```sh
cmake -S . -B build-core \
  -DVITA3K_BUILD_FRONTEND=OFF \
  -DVITA3K_BUILD_TESTS=OFF \
  -DVITA3K_BUILD_TOOLS=OFF \
  -DTRACY_ENABLE_ON_CORE_COMPONENTS=OFF \
  -DUSE_LTO=NEVER

cmake --build build-core --target vita3k_core_build --parallel
```

## Android ARM64 configure example

The repository's existing `cmake/vcpkg_android.cmake` requires both `ANDROID_NDK_HOME` and `VCPKG_ROOT` in the environment. The Android build guide also specifies the vcpkg packages needed for Android:

```sh
export ANDROID_NDK_HOME=/absolute/path/to/android-ndk
export VCPKG_ROOT=/absolute/path/to/vcpkg

vcpkg install \
  boost-system:arm64-android \
  boost-filesystem:arm64-android \
  boost-program-options:arm64-android \
  boost-icl:arm64-android \
  boost-variant:arm64-android \
  openssl:arm64-android \
  zlib:arm64-android

cmake -S . -B build-core-android \
  -DCMAKE_SYSTEM_NAME=Android \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-24 \
  -DCMAKE_BUILD_TYPE=Release \
  -DVITA3K_BUILD_FRONTEND=OFF \
  -DVITA3K_BUILD_TESTS=OFF \
  -DVITA3K_BUILD_TOOLS=OFF \
  -DUSE_LTO=NEVER

cmake --build build-core-android --target vita3k_core_build --parallel
```

Use the NDK and vcpkg versions appropriate to the Android toolchain in the original project. The Android example is a Core component build, not an APK build.

## Important boundary / not yet delivered

This phase does **not** create a bootable headless Android emulator host. In Core-only mode:

- `main.cpp` and `interface.cpp` are not compiled;
- `app_init.cpp` is not compiled;
- no `libvita3k.so` application host target is produced;
- Gradle/Android packaging is not connected to `vita3k_core_build`;
- no standalone `libvita3k_core.a` is produced;
- there is no replacement lifecycle, game-launch, storage-permission, asset-loading, surface, audio-device or JNI orchestration layer.

Those interfaces must be designed and implemented in a later phase. Do not add fake startup methods or placeholder Android JNI calls to make the package look runnable.

## Validation status for this archive

- Static Phase 2/3/4 dependency checks: expected to pass when run from repository root.
- CMake parser/configuration: root CMake and build-mode conditions were reached; configuration then stops at the explicit required-submodule check because this supplied ZIP has empty Core dependency submodules.
- Full compile/link: not completed.
- Android NDK link/APK/device test: not completed.

See `PHASE4_VALIDATION.md`, `PHASE4_REQUIRED_CORE_SUBMODULES.txt`, and `PHASE4_CHANGED_PATHS.txt` for exact evidence.
