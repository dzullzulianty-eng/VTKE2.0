# Headless Emulator Session Extraction Map

This map records the concrete code boundaries that prevent the Phase 4 Core-only target graph from booting firmware or a Vita title without the original application UI. It is an implementation map, not a claim that those refactors are already complete.

## Observed startup sequence

| Current path | Observed responsibility | Headless-session treatment |
|---|---|---|
| `vita3k/main.cpp` — `main` | Parses command-line config, selects app/content path, initializes SDL, loops frames, performs UI drawing | Replace the monolithic function with session construction, launch, frame-pump, and stop calls. Keep command parsing outside the session API. |
| `config::init_config` | Initializes user configuration and parses command arguments | Expose a validated config object to session creation; remove dependence on `argc/argv` for JNI callers. |
| `gui::set_config` | Initializes config state through GUI/frontend service | Extract the non-UI config normalization required by `EmuEnvState`; do not call `gui::set_config` in headless mode. |
| `app::init` in `vita3k/app/src/app_init.cpp` | Sets paths, creates ImGui context, selects renderer, creates SDL window, initializes filesystem and motion | Split path/filesystem, SDL window/renderer, and optional ImGui initialization. The ImGui context creation must not execute in headless mode. |
| `init_libraries(emuenv)` in `vita3k/modules/module_parent.cpp` | Registers/initializes Vita system libraries | Retain in the session initialization pipeline. |
| `gui::get_app_index` in `main.cpp` | Resolves installed title metadata through GUI app-list representation | Replace with a Core-owned title metadata lookup using Vita filesystem/param.sfo and installed content metadata, without GUI state. |
| `app::late_init` | Initializes renderer late state, guest memory, audio and NGS | Retain as a session stage, but audit any implicit GUI/ImGui dependencies before moving it to a Core target. |
| `load_app` / `run_app` in `vita3k/interface.cpp` | Loads guest title modules and starts the main guest thread | Separate guest loading/execution from `interface.cpp` if that file remains frontend-linked; preserve actual module loader and kernel operations. |
| Main render loop in `main.cpp` | Processes GXM batches, renders guest frame, draws ImGui UI and swaps SDL window | Keep `process_batches`, `render_frame`, and swap/present; remove dashboard and frontend draw calls. Keep required in-game system dialogs as a separately scoped overlay service if needed. |
| `app::destroy` | Calls ImGui SDL shutdown and optional frontend services | Split core/session teardown from frontend-only ImGui shutdown. |

## JNI/Java integration boundary

Existing Android Java already provides `Emulator extends SDLActivity`, `EmuSurface extends SDLSurface`, audio/controller support, and gamepad/touch JNI paths. SDL owns the Android Surface and presents through the `SDL_Window*` expected by the Vita3K renderer.

The future JNI API should be thin and stateful, for example:

- `nativeCreateSession(configPath, dataPath, cachePath)` — create a session object and validate paths/config.
- `nativeAttachOrStart(surface/session parameters)` — initialize SDL/renderer on the SDL-owned window and create the Core session.
- `nativeInstallFirmware(uri/path)` — call the existing firmware installation service after Android storage URI handling has produced a readable file/path.
- `nativeLaunchTitle(titleId)` — locate installed title metadata and start guest modules.
- `nativePauseSession()` / `nativeResumeSession()` — coordinate guest kernel/audio with SDL Activity lifecycle.
- `nativeStopSession()` / `nativeDestroySession()` — stop guest threads, audio, renderer, and SDL resources in a defined order.

These are API design names only; no empty JNI stubs have been added. Each call must be wired to a real implementation before it is exposed to Java.

## Required shutdown order

A safe session should serialize shutdown against frame presentation. The exact order must be confirmed against the real ownership graph, but at minimum it must stop accepting new frame work, pause/stop guest threads, stop audio callbacks, drain renderer work, release swapchain/window-bound resources on the renderer owner thread, destroy the SDL window, and then release the remaining Core state. Android Activity callbacks must not directly free objects still used by CPU/GPU threads.

## Acceptance criteria for the next implementation phase

1. `VITA3K_BUILD_FRONTEND=OFF` can configure and build a real Android `libvita3k_core_host.so` from pinned sources.
2. The new JNI interface has a real session lifecycle, not placeholder methods.
3. Booting the Android Activity creates no dashboard/game-browser UI.
4. An existing installed title can be launched directly by title ID.
5. Firmware install/validation runs through a callable service without a file-dialog dependency.
6. OpenGL and Vulkan both attach to the SDL-owned Android surface without duplicate surface ownership.
7. Activity pause/resume and surface recreation do not race renderer or guest thread destruction.
8. Audio output and touch/physical-controller input are verified on device.
9. Shutdown while a title is running completes without use-after-free, deadlock, or native crash.

Firmware/game boot and ARM64 linking are acceptance tests, not milestones to mark complete based on static inspection alone.
