# Vita3K Core — Phase 5 Android Host Preparation + Dashboard UI

This package continues Phase 4. It pins all upstream submodules for the exact Vita3K Android Release 12 source revision, makes the Android SDL surface-ready signal safe to share with the Vulkan render thread, and adds a native Android dashboard/settings shell in front of the existing SDL host. The dashboard settings drawer writes supported global settings into Vita3K's `config.yml`; it does not implement a new game browser or a standalone native session bootstrap.

Start with:

1. `PHASE5_ANDROID_HOST.md`
2. `PHASE5_DASHBOARD_UI.md`
3. `PHASE5_SESSION_EXTRACTION_MAP.md`
4. `PHASE5_SUBMODULE_LOCK.tsv`
5. `PHASE5_VALIDATION.md`

The ZIP itself is not a valid Git checkout. To apply the complete Phase 4/5 source snapshot without losing Git metadata:

```sh
git clone https://github.com/Vita3K/Vita3K-Android.git Vita3K-Android
cd Vita3K-Android
git checkout a62e232024d21ca4a74d16a5d5cacedf66bd39ea
python3 /path/to/Vita3K-Core-Phase5/tools/apply-phase5-overlay.py --checkout .
./tools/prepare-phase5-android-deps.sh
```

The overlay script refuses any destination that is not the exact upstream root commit. It merges source files without deleting the checkout's `.git` folder or submodule contents.

**Important:** the dashboard source is included, but this is not a completed Android emulator binary. No standalone `.so`, JNI engine bootstrap, firmware install, game boot, or APK is claimed as built or tested. See `PHASE5_DASHBOARD_UI.md` and `PHASE5_VALIDATION.md` for the build limitation.


## Phase 6 execution-path clarification

The Android dashboard continues to launch the original full Vita3K frontend through SDL and `libVita3K.so`. The native firmware/package services and guest title loader are present in the original source; they were not recreated in Java. Phase 6 makes the full frontend build mode explicit and adds a locked-submodule/build preflight. See `PHASE6_ANDROID_EXECUTION_AUDIT.md` and `PHASE6_VALIDATION.md`.
