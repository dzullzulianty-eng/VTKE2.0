# Phase 6 Validation

## Source integration audit

Command:

```sh
python3 tools/check-phase6-android-execution.py
```

Result in the supplied ZIP: **16/16 source-integration checks passed**. The audit confirms the Dashboard -> Emulator Activity -> SDLActivity -> `Vita3K` library -> native `main()` -> Vita3K environment -> firmware/package services -> `load_app()`/`run_app()` route is present in source.

## Dependency preflight

The same command reports **28 missing required files/directories** in this supplied ZIP: 26 required Android frontend submodule directories plus the two ARM64 SDL static libraries (`libSDL2.a` and `libcpufeatures.a`). Seven other submodules are optional for this Android profile. The archive has no `.git` metadata, so exact root/submodule gitlink verification cannot be performed from this ZIP.

The required dependencies cannot be reconstructed by creating empty directories. They must be fetched at the pinned upstream Git commit. `PHASE5_SUBMODULE_LOCK.tsv` records the expected commits.

## Full guarded build

From a real Git checkout at the exact upstream revision, apply the Phase 5/6 overlay and run:

```sh
./tools/build-phase6-android.sh :android:assembleDebug
```

This initializes pinned submodules, checks their exact revisions, verifies the Android native execution path, and invokes Gradle. The debug APK task is the default. For release, configure the signing variables/keystore referenced by `android/build.gradle` and pass `:android:assembleRelease`.

## Other checks run in this workspace

- `python3 -m py_compile` on the Phase 6 checker and existing Python validation scripts: PASS.
- `bash -n` on the build/dependency preparation scripts: PASS.
- Existing SDL/Vulkan surface ownership checks: **9/9 PASS**.
- Existing dashboard and settings checks: **17/17 PASS**.
- Existing Phase 2/3/4 core-boundary and build-mode static checks: PASS.
- Submodule URL-to-lock metadata check: **33/33 PASS**; exact checked-out gitlink SHA verification is unavailable in this ZIP.

## Not completed / not claimed

- Required submodule content and SDL ARM64 prebuilt archives have not been downloaded in this offline workspace.
- Android CMake/NDK configure and native linking were not completed.
- Gradle Java compilation and APK packaging were not completed.
- Firmware installation, game boot, OpenGL/Vulkan rendering, audio/input runtime, and device lifecycle tests were not performed.

A passing source audit is not a successful native build or a working APK. The ZIP is a source update with build-preflight tooling, not an APK.
