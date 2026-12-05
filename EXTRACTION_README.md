# Vita3K Core Extraction — Phase 3

This archive continues the conservative extraction and Phase 2 dependency cleanup. Phase 3 introduces explicit Core-facing dependency boundaries:

- guest dialog/IME localization state and parsing are moved into `guest_lang`;
- compatibility database data and update logic no longer use ImGui presentation state;
- PlayStation SFO parsing is split into the standalone `sfo` target, keeping PKG/PUP installation code outside the guest-module link closure;
- `emuenv` no longer links the app bootstrap, frontend localization, or package installer;
- `vita3k_core` is added as a CMake `INTERFACE` aggregation target.

Read `PHASE3_CORE_SEPARATION.md` first, followed by `PHASE3_AUDIT_REPORT.md` and `PHASE3_VALIDATION.md`. See `PHASE3_MISSING_SUBMODULES.txt` for the 33 empty dependency directories.

**Scope limitation:** this is a Core dependency-boundary milestone, not a finished standalone/headless Android emulator. `vita3k_core` is not a single `.a`/`.so`; the upstream top-level build still configures frontend subdirectories, `app_init.cpp` remains frontend-coupled, and full CMake configuration is blocked because the supplied ZIP contains 33 empty Git submodule directories. No Android APK or real-game runtime test has been completed.

## Phase 4 update

Phase 4 adds an opt-in CMake Core-only configuration through
`VITA3K_BUILD_FRONTEND=OFF`, plus explicit test/tool switches and a
`vita3k_core_build` target. The original frontend remains the default. See
`README_PHASE4.md`, `PHASE4_CORE_BUILD_MODE.md`, and `PHASE4_VALIDATION.md`.

This does not create a bootable headless Android host or an APK. The supplied
ZIP still needs the exact upstream Git submodule contents and Android SDK/NDK
and vcpkg environment before an Android build can be attempted.
