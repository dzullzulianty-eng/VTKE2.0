# Phase 4 Validation

## Changes directly inspected

- Added `VITA3K_BUILD_FRONTEND`, default `ON`, so the original application remains the default build mode.
- Added `VITA3K_BUILD_TESTS` and `VITA3K_BUILD_TOOLS`; their defaults follow the frontend setting.
- Guarded the original app/frontend registration (`app`, `compat`, `gui`, `host`, `lang`, `packages`) behind `VITA3K_BUILD_FRONTEND`.
- Guarded creation of the original desktop executable / Android shared library, its frontend links, and its platform packaging commands behind `VITA3K_BUILD_FRONTEND`.
- Added `vita3k_core_build`, a build entry target depending on the existing `modules` target.
- Kept `vita3k_core` as an `INTERFACE` aggregation target. It is not a merged static archive or shared library.
- Guarded frontend-owned external dependencies (`imgui`, ImGui Club, FAT16/package installer helpers, PSV package tools, native desktop file dialog, Discord SDK integration, and `cppcommon`).
- Guarded GoogleTest and native test executables behind `VITA3K_BUILD_TESTS`.
- Guarded `tools/gen-modules` behind `VITA3K_BUILD_TOOLS`.
- Made Tracy opt-in for Core-only development builds; default is OFF when frontend is OFF.
- Removed a stray Android `motion -> host_dialog` link. The frontend host-dialog target owns its SDL linkage and is not part of the Core-only graph.
- No CPU, GPU, renderer, shader, audio, codec, kernel, memory, guest module, or runtime implementation was deleted in Phase 4.

## Static checks executed

Commands run from the repository root:

```sh
python3 tools/check-core-module-ui-deps.py
python3 tools/check-phase3-core-boundary.py
python3 tools/check-phase3-language-resources.py
python3 tools/check-phase4-core-build-mode.py
```

Results:

- Phase 2 direct guest-module UI guard: PASS.
- Phase 3 CMake dependency closure: PASS; 34 local targets reachable from `modules`, 35 from `vita3k_core`; excludes `gui`, `app`, `lang`, `compat`, `packages`, and `host_dialog`.
- Phase 3 language/header boundary checks: PASS, with inherited resource-file issues described below.
- Phase 4 build-mode checks: PASS; verifies the frontend option/default, frontend gating, optional dependency guards, test/tool options, Core build target, and removed motion/host-dialog link.

These are source/static checks; they do not compile C++ or resolve the complete CMake target graph from real submodule source.

## Real CMake configure attempt

Environment: CMake 3.31.6, GNU C/C++ 14.2.0, Linux host.

Command:

```sh
cmake -S . -B build-core-check \
  -DVITA3K_BUILD_FRONTEND=OFF \
  -DVITA3K_BUILD_TESTS=OFF \
  -DVITA3K_BUILD_TOOLS=OFF \
  -DTRACY_ENABLE_ON_CORE_COMPONENTS=OFF \
  -DUSE_LTO=NEVER
```

Result: configure exited with code 1 at `external/CMakeLists.txt:check_submodules_present()`. The new Core-only option selection was reached and CMake printed the optional submodules being skipped. Configure then stopped because 21 required Core source submodule directories were empty. See `PHASE4_REQUIRED_CORE_SUBMODULES.txt` for the exact observed list and Android-specific delta.

Important precision: CMake stopped inside `external/` before processing `vita3k/CMakeLists.txt`, generating build files, or creating the `vita3k_core_build` target in a generated build tree. Therefore this attempt does not prove full CMake generation succeeds.

## Inherited source-data issue

The Phase 3 language-resource audit found 23 XML resource files: 13 parse successfully and 10 are malformed XML (invalid-token errors). Those files were not changed in Phase 4. Details and paths remain documented in the inherited Phase 3 audit. This is separate from the Core-only CMake changes and should be addressed in a dedicated resource-cleanup task after checking the intended original strings/encoding.

## Not tested / not claimed

- Full CMake generation with all exact upstream submodules initialized.
- Compilation of `vita3k_core_build`.
- Static/shared linking of the Core component libraries.
- Android ARM64 NDK configuration or link.
- Android `libvita3k.so`, JNI host, Gradle APK, or installation.
- Booting a Vita firmware/game, graphics correctness, OpenGL/Vulkan runtime, audio, input, save data, compatibility, or performance on a phone.

Phase 4 adds a build-mode boundary and a component build entry target. It does not yet provide a standalone Android emulator host or APK.
