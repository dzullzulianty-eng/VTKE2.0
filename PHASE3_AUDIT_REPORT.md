# Vita3K Phase 3 Audit Report

## Source basis

This audit was performed against the supplied Vita3K Android source archive and the Phase 2 extraction tree. The Phase 3 tree preserves the emulator source and introduces targeted CMake/source changes. No game-system implementation was removed as part of this stage.

## Dependency audit result

| Entry target | Local CMake targets reachable | Frontend / installer targets excluded |
|---|---:|---|
| `modules` | 34 | `gui`, `app`, `lang`, `packages`, `host_dialog` |
| `vita3k_core` | 35 | `gui`, `app`, `lang`, `compat`, `packages`, `host_dialog` |

Required runtime target checks passed for CPU, kernel, memory, renderer, GXM, OpenGL utility (`glutil`), Vulkan utility (`vkutil`), shader, audio, codec, NGS, module loading, controller/display/input, networking/system services, `emuenv`, `guest_lang`, and `sfo`.

### Component classification

- **Core/runtime:** CPU, kernel, memory, renderer, GXM, shader, audio, codec, NGS, I/O, controller, touch, motion, network and system modules remain in the runtime graph.
- **Android/host runtime:** runtime/SDL and platform integration reached through the original runtime targets remain available where those targets require them.
- **Frontend-only / host services:** `gui`, `app`, UI `lang`, compatibility presentation, package installer, and host file-dialog services are not linked by `vita3k_core`.
- **Shared data service:** `guest_lang` and `sfo` are kept in the Core graph because guest dialog/IME and application metadata code require them.

## Source-level changes

1. Guest dialog and IME language structures moved from frontend `lang/state.h` into `guest_lang/state.h`; `SceImeLanguage` was isolated into `ime/language.h` to avoid including the full IME/memory ABI from guest localization.
2. A `guest_lang` XML loader now populates those structures.
3. Compatibility enum and database state no longer expose ImGui types; update outcomes are returned as data for the GUI to present.
4. SFO metadata parsing is built as a separate `sfo` library; guest modules no longer link the `.pkg/.pup` installer target.
5. CMake edges from `dialog` to `lang`, from `lang` to `gui`, and from `emuenv` to `app/lang/packages` were removed.
6. A `vita3k_core` interface target was added as a downstream link aggregation point.

## Files intentionally retained

The original CPU/GPU/audio/kernel/memory/module source files and built-in shader assets were retained. Package installer sources are also retained for the full Vita3K application; they are simply outside the Core link closure.

## Remaining risks / unknowns

- A full CMake configure did not reach the Vita3K subdirectories because all 33 Git submodule directories declared in the provided ZIP are empty. The exact list is in `PHASE3_MISSING_SUBMODULES.txt`; the first reported blocker is `external/better-enums`.
- The Phase 3 aggregate is an `INTERFACE` target, not a standalone `.a` or `.so` binary.
- The full app bootstrap in `app_init.cpp` remains GUI-coupled and is intentionally not claimed to be part of the Core yet.
- The source-level C++ syntax checks that used temporary dependency API stubs validate the changed code's syntax only; they do not replace compiling against the actual upstream dependency revisions.
- No Android APK build or device runtime test was completed.

## Conclusion

Phase 3 establishes a cleaner boundary: the guest module/runtime link graph no longer reaches the UI, application bootstrap, compatibility presentation, package installer, or host file-dialog targets. It is a Core integration foundation, not yet the final standalone emulator package.
