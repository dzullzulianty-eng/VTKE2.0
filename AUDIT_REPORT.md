# Vita3K Core Extraction — Audit Report

## Status

**SAFE FIRST-PASS EXTRACTION — NOT YET A FULL HEADLESS / UI-FREE CORE SPLIT.**

This package removes only repository materials that are clearly unrelated to emulator runtime or Android native execution. The original source layout and CMake target graph are retained to avoid breaking source dependencies.

## Input inspected

- Archive: `Vita3K-Android-12.zip`
- Source root: `Vita3K-Android-12/`
- Archive metadata comment / revision marker: `a62e232024d21ca4a74d16a5d5cacedf66bd39ea`
- Extracted source inventory before pruning: 880 files, 407 directories, approximately 19 MB.

## Kept — emulator and runtime source

The following source areas remain in their original locations:

- `vita3k/cpu/` — CPU execution and disassembly.
- `vita3k/kernel/`, `vita3k/threads/`, `vita3k/mem/`, `vita3k/emuenv/` — process, thread, kernel, memory, and execution environment.
- `vita3k/renderer/`, `vita3k/gxm/`, `vita3k/shader/`, `vita3k/glutil/`, `vita3k/vkutil/`, `vita3k/shaders-builtin/` — GXM/GPU translation, OpenGL/Vulkan rendering, shader and graphics support.
- `vita3k/audio/`, `vita3k/codec/`, `vita3k/ngs/` — audio processing and codec support.
- `vita3k/modules/`, `vita3k/module/`, `vita3k/nids/`, `vita3k/compat/`, `vita3k/io/`, `vita3k/packages/`, `vita3k/regmgr/`, `vita3k/rtc/`, `vita3k/net/`, `vita3k/http/`, `vita3k/np/`, `vita3k/ctrl/`, `vita3k/touch/`, `vita3k/motion/`, `vita3k/display/`, `vita3k/ime/`, `vita3k/dialog/`, `vita3k/util/`, `vita3k/config/`, `vita3k/features/`, `vita3k/gdbstub/` — system modules and supporting services.
- `android/` — Android Gradle/manifest/JNI-facing Java and SDL runtime bridge.
- `external/`, `.gitmodules`, `cmake/`, `CMakeLists.txt`, `vita3k/**/CMakeLists.txt`, `tools/gen-modules/` — build graph and dependency declarations.
- `lang/`, `data/`, and built-in shaders — retained because current code/build paths may load them.

## UI/frontend coupling — deliberately retained

A true UI-free extraction is **not safe as a folder deletion** in this revision. The CMake graph and source references show direct coupling:

- `vita3k/CMakeLists.txt` unconditionally adds `gui` and links it into the `vita3k` executable/shared library.
- `vita3k/app/src/app_init.cpp` includes GUI and ImGui headers, creates/destroys ImGui state, and calls GUI overlay functions.
- `vita3k/compat/` includes GUI state and links `gui`.
- `vita3k/modules/SceCommonDialog/` includes GUI state; `SceIme` calls GUI IME initialization.
- `vita3k/lang/` links `gui`.
- `vita3k/emuenv/CMakeLists.txt` includes a broad system dependency set; the current application is not exposed as an independent, clean `vita3k_core` target.
- `vita3k/app/CMakeLists.txt` links `gui` as part of the application bootstrap path.
- Android `Emulator.java` extends SDLActivity and currently adds `InputOverlay`; `EmuSurface.java` forwards touch events to that overlay. The overlay is also an input path, not just decorative artwork.

For these reasons, `vita3k/gui/`, `vita3k/app/`, the Android SDL activity/surface code, and the touch overlay have been preserved. Removing them without replacing their interfaces would leave unresolved types/functions or disable required input/dialog paths.

## Removed from this package

Only clearly non-runtime repository collateral was removed:

- `.github/` — issue templates, CI workflows, funding and repository automation.
- `_readme/` — screenshots used for project README presentation.
- `_building/` — build-instruction screenshot.
- `docs/` — Doxygen documentation configuration only.
- `appimage/` — Linux desktop AppImage packaging scripts and desktop entry.
- `format.bat`, `format.sh` — source formatting helper scripts.
- `gen-linux.sh`, `gen-windows.bat` — convenience scripts for non-Android desktop builds.

No emulator source module, CMake target, external dependency declaration, Android native bridge, runtime shader, input overlay, or audio/graphics code was deleted.

## Dependency audit — blocking issue

The uploaded ZIP includes **33 empty Git submodule directories**. `external/CMakeLists.txt` explicitly checks each submodule and stops configuration if a submodule directory has no files.

The first configure test was run with:

```sh
cmake -S . -B build-audit \
  -DUSE_DISCORD_RICH_PRESENCE=OFF \
  -DUSE_VITA3K_UPDATE=OFF \
  -DBUILD_APPIMAGE=OFF
```

Observed result:

```text
CMake Error at external/CMakeLists.txt:23 (message):
  Submodule external/better-enums is empty.
  Please run: git submodule update --init --recursive
```

The configure therefore did not complete, and no compile/link or Android runtime test can honestly be reported as successful. The missing submodule sources include (not limited to) Boost, Capstone, Dynarmic, FFmpeg, SDL, ImGui, glslang, SPIRV-Cross, Vulkan headers, Vulkan Memory Allocator, Cubeb, LibAtrac9, yaml-cpp, fmt, spdlog, and libadrenotools.

Exact empty submodule directories found in this ZIP:

- `external/LibAtrac9/`
- `external/SPIRV-Cross/`
- `external/Vulkan-Headers/`
- `external/VulkanMemoryAllocator-Hpp/`
- `external/better-enums/`
- `external/boost/`
- `external/capstone/`
- `external/concurrentqueue/`
- `external/cubeb/`
- `external/dirent/`
- `external/dlmalloc/`
- `external/dynarmic/`
- `external/ffmpeg/`
- `external/fmt/`
- `external/glslang/`
- `external/googletest/`
- `external/imgui/`
- `external/imgui_club/`
- `external/libadrenotools/`
- `external/libfat16/`
- `external/nativefiledialog-extended/`
- `external/printf/`
- `external/psvpfstools/`
- `external/pugixml/`
- `external/sdl/`
- `external/sdl2-cmake-scripts/`
- `external/spdlog/`
- `external/stb/`
- `external/tracy/`
- `external/unicorn/`
- `external/vita-toolchain/`
- `external/xxHash/`
- `external/yaml-cpp/`

After obtaining the original upstream submodule contents, initialize them with:

```sh
git submodule update --init --recursive
```

This command requires a valid Git checkout with the recorded submodule metadata; a ZIP-only copy may not contain the Git metadata needed for that operation. If so, clone the matching repository revision and copy/overlay this extracted source change onto that checkout rather than fabricating dependency contents.

## Build validation status

| Check | Result |
|---|---|
| Archive extraction | PASS |
| Source/module inventory | PASS |
| CMake target and link-reference inspection | PASS (static source audit) |
| Safe collateral pruning | PASS |
| GUI-free core separation | NOT DONE — architecture is tightly coupled |
| CMake configure | BLOCKED — empty submodules |
| Android ARM64 compile | NOT RUN — configure blocked and NDK/toolchain not validated here |
| JNI link test | NOT RUN |
| Renderer/audio runtime test | NOT RUN |

## Recommended next engineering phase for a real Core-only library

1. Introduce a small frontend service/interface layer for dialogs, IME, overlay state, and progress reporting.
2. Replace direct `GuiState`, ImGui, and `gui::` dependencies in `app`, `compat`, `SceCommonDialog`, `SceIme`, and `lang` with those service interfaces.
3. Separate Android host services (surface, audio output, input forwarding, filesystem access) from the current `Emulator` activity and on-screen overlay implementation.
4. Create an explicit `vita3k_core` CMake target containing CPU, kernel, memory, modules, GXM, renderer, shader, audio, codec, and system services.
5. Keep frontend implementation as an optional host target, not a required dependency of the core target.
6. Build and test both the core target and Android host target before deleting the old GUI path.

This next phase requires source changes and tests; it must not be represented as completed by this extraction.


## Phase 2 addendum — guest system-module GUI decoupling

A follow-up source change removed direct GUI/ImGui source references from the guest `modules` target and removed its direct `gui` link dependency:

- `SceCommonDialog.cpp`: removed an unused `gui/state.h` include.
- `SceIme.cpp`: removed the GUI keyboard-layout initialization call and its GUI-facing header include.
- `gui/src/ime.cpp`: moved keyboard-layout initialization to the GUI layer and initializes it when the keyboard is actually drawn or the language changes.
- `gui/functions.h`: now owns the GUI-only IME language-index helper declaration. The keyboard-layout initializer is private to the GUI source, and the incorrectly located `ime/functions.h` header was removed.
- `modules/CMakeLists.txt`: no longer links the `gui` target.
- `gui/src/settings.cpp`: now consumes the helper declaration from `gui/functions.h`.

Static direct-dependency validation: `tools/check-core-module-ui-deps.py` passes and finds no direct GUI/ImGui includes or symbols below `vita3k/modules/`, and no direct `gui` link in `modules/CMakeLists.txt`. The full transitive CMake closure is **still GUI-coupled** through `modules -> dialog -> lang -> gui` and `modules -> module -> emuenv -> lang -> gui`. A full configure remains blocked by the empty external submodules noted above. This is a boundary improvement only; it does not yet produce a fully independent `vita3k_core` library. See `PHASE2_CORE_SEPARATION.md`.
