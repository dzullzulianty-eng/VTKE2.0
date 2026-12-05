# Vita3K Core Extraction — Phase 4

Phase 4 adds the opt-in `VITA3K_BUILD_FRONTEND=OFF` CMake mode. It is intended to configure the existing emulator/runtime component libraries without configuring the original application frontend, GUI, package installer, or desktop host file-dialog services.

**This is a Core component build configuration, not a standalone emulator or Android APK.** It does not replace `app_init.cpp`, `main.cpp`, or `interface.cpp` with a new Android host.

Read:
- `PHASE4_CORE_BUILD_MODE.md` — options and build commands
- `PHASE4_CORE_SCOPE.md` — retained and excluded subsystem matrix
- `PHASE4_VALIDATION.md` — checks, real configure result, and limitations
- `PHASE4_REQUIRED_CORE_SUBMODULES.txt` — required source dependencies and platform differences
- `PHASE4_CHANGED_PATHS.txt` — Phase 4 file-change inventory
- `PHASE4_REMOVED_PATHS.txt` — paths removed relative to Phase 3 (none expected)
- `PHASE3_CORE_SEPARATION.md` — inherited Core separation design

After all exact upstream submodule sources and SDK dependencies are available, build the component dependency closure with:

```sh
cmake --build <build-dir> --target vita3k_core_build --parallel
```

The original full frontend remains the default because `VITA3K_BUILD_FRONTEND` defaults to `ON`.
