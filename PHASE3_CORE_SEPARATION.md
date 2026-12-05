# Vita3K Core Separation — Phase 3

## Purpose

Phase 3 continues from `Vita3K-Core-Phase2`. The goal is to separate guest-system and reusable emulator services from the original desktop/Android frontend without deleting CPU, GPU, audio, kernel, memory, or PlayStation Vita system-module implementation.

This phase changes dependency boundaries. It does **not** claim that the whole Vita3K project is already a standalone, bootable headless emulator.

## Main changes

### 1. Guest language state separated

A new `vita3k/guest_lang` target owns `DialogLangState`, `ImeLangState`, and the XML loader that fills those guest-facing states. The `SceImeLanguage` identifier enum is also isolated in the lightweight `ime/language.h` header, so guest localization does not need to include the full IME/memory ABI header. `lang::init_lang` still parses frontend translations, but the guest dialog/IME state is populated through `guest_lang::load` rather than making guest state depend on `lang/state.h`.

- `dialog` now links `guest_lang` and `io`, not frontend `lang`.
- `ime` now links `guest_lang`.
- `dialog/state.h` and `ime/state.h` include guest language state definitions.

The loader resets to existing English defaults before parsing. An absent or malformed XML leaves safe defaults in place.

### 2. Compatibility service separated from ImGui

Compatibility types were moved into `compat/types.h`. The compatibility database state no longer stores `ImVec4` colors or includes ImGui. The `compat` library now accepts `CompatState` and `EmuEnvState`, and returns an `UpdateResult` describing an update outcome.

The GUI layer now owns:
- compatibility colors;
- localized notification text;
- updating each displayed app's status from the compatibility database.

The `compat` target no longer links `gui`.

### 3. SFO parser separated from package installer

A new `sfo` static target compiles the existing SFO parser source from `packages/src/sfo.cpp` while retaining its public header path `packages/sfo.h`.

The guest modules and `emuenv` need SFO metadata parsing and data structures, but they do not need the frontend package-installation flow. Therefore:

- `modules` now links `sfo`, not `packages`;
- `emuenv` now links `sfo`, not `packages`;
- unused `packages/functions.h` includes were removed from guest module source files;
- the `packages` target still exists for the original application and still links `sfo` for package metadata parsing.

This removes `host_dialog` and the package-installer target from the guest-module link closure. Package and firmware installation source was not deleted.

### 4. Runtime target boundaries tightened

- `emuenv` no longer links `app` or `lang`.
- `lang` no longer links `gui`; it links the host-neutral `compat_types` and `guest_lang` interfaces it uses.
- `dialog` no longer links `lang`.
- `compat` no longer links `gui`.

### 5. Core aggregation target added

`vita3k_core` is a CMake `INTERFACE` target that aggregates `modules` and its transitive runtime dependencies. The static dependency graph contains 35 local targets and excludes:

- `gui`
- `app`
- `lang`
- `compat`
- `packages`
- `host_dialog`

The guest `modules` target's own closure contains 34 local targets and retains the runtime subsystems needed by those modules, including CPU, kernel, memory, renderer, GXM, audio, codec, NGS, SFO, and related system services.

**Important:** `vita3k_core` is an integration target, not a single archive. CMake does not emit `libvita3k_core.a` from an `INTERFACE` target; downstream hosts link the existing component libraries through this aggregate.

## Important retained components

No CPU interpreter/recompiler, GPU renderer, GXM implementation, shader system, Vulkan/OpenGL backend, audio engine, codec, kernel, memory manager, guest module, or Android-facing subsystem was intentionally deleted in Phase 3.

The existing guest module source list remains intact. The SFO parser remains intact; it was moved to its own CMake target, not rewritten as a substitute.

## What remains coupled / not completed

The upstream host bootstrap is still outside `vita3k_core`:

- `app/app_init.cpp` still initializes parts of the application and ImGui together;
- `main.cpp` and `interface.cpp` are frontend/application entry points;
- the root CMake file still declares the original full application and configures frontend subdirectories;
- there is not yet a separate headless Android host or a single combined Core archive.

Therefore this is a meaningful Core dependency boundary, but not yet a complete standalone Android emulator runtime. The next phase should split application lifecycle/game boot orchestration from the frontend and add a frontend-disabled CMake configuration.
