# Phase 3 Validation Log

## Passed checks

### Static CMake dependency graph

Command:

```sh
python3 tools/check-phase3-core-boundary.py
```

Result: **PASS**

- `modules`: 34 local CMake targets reachable.
- `vita3k_core`: 35 local CMake targets reachable.
- The Core closure excludes `gui`, `app`, frontend `lang`, compatibility presentation, `packages`, and `host_dialog`.
- CPU, kernel, memory, renderer, GXM, OpenGL/Vulkan utility targets, shader, audio, codec, NGS, module loader, input/display/network/system services, `emuenv`, `guest_lang`, and `sfo` remain reachable.
- `compat`, `emuenv`, `dialog`, `ime`, and `guest_lang` pass frontend-independence checks.
- The checker parses balanced CMake command bodies and walks local target link edges. It is still a static source-level audit, not CMake's generated build graph.

The Phase 2 direct-source guard also passes:

```sh
python3 tools/check-core-module-ui-deps.py
```

### C++ syntax smoke checks

Passed with the available compiler:

- C++20 compile-only check of the guest language state and full IME ABI headers together, using the real project headers. The new lightweight `ime/language.h` keeps the guest-language state free from `ime/types.h` and memory ABI includes.
- C++20 compile-only check of dialog, IME, guest-language, and compatibility state headers with temporary stubs for missing host/dependency headers.
- C++20 syntax check of `guest_lang/src/guest_lang.cpp` with a minimal temporary PugiXML API stub.
- C++20 syntax check of `compat/src/compat.cpp` with temporary stubs for external API surfaces.
- C++20 syntax check of the extracted original SFO parser source with temporary external dependency stubs.
- Pointer/integer opaque texture-handle conversion template check.
- Python bytecode compilation of both Phase 3 audit scripts.

These smoke checks validate syntax and selected type boundaries only. Temporary stubs are not the real dependency implementations and do not prove ABI compatibility, final linking, or runtime behavior.

### Language XML inventory

- XML files inspected: 23.
- Well-formed: 13.
- Parse errors: 10.
- The malformed files were inherited from the supplied source tree and were not modified by Phase 3.
- All 13 well-formed files include the `common`, `dialog/trophy`, `dialog/save_data`, and IME language-list sections checked by the audit.
- None of those 13 valid files includes the top-level `message` section; the guest message strings therefore retain the English defaults unless a valid language asset supplies that section.

Run:

```sh
python3 tools/check-phase3-language-resources.py
```

This reports malformed assets without failing the source-boundary test. Add `--strict` to return a failing exit code when malformed XML exists.

## Blocked checks

### Full CMake configure

Attempted with:

```sh
cmake -S . -B build-phase3-audit \
  -DUSE_DISCORD_RICH_PRESENCE=OFF \
  -DUSE_VITA3K_UPDATE=OFF \
  -DBUILD_APPIMAGE=OFF
```

Result: **BLOCKED** before Vita3K subdirectory configuration.

The supplied ZIP has 33 declared Git submodule paths whose directories are all empty. See `PHASE3_MISSING_SUBMODULES.txt` for the complete list. CMake stops at the first one:

```text
Submodule external/better-enums is empty.
Please run: git submodule update --init --recursive
```

Because the archive is not a Git checkout with submodule contents, those external dependency sources are not available for a complete configure/build in this environment.

## Not tested

- Full CMake generation after obtaining all exact upstream submodule revisions.
- Link of all Core component libraries against their real dependencies.
- A separate headless/Android host executable.
- Android ARM64 NDK build.
- APK packaging or installation.
- Booting a PlayStation Vita title on an Android device.

Do not interpret the static graph or syntax smoke checks as a successful emulator build.
