# Vita3K Android Emulator Host — Phase 5

## Scope

This update adds a native Android dashboard shell and a right-side settings drawer before the existing SDL host. It is not a game browser and does not create a new emulator session/bootstrap. Reusing the existing SDL Activity for the actual emulator window avoids creating a second owner for the Android native window or duplicating EGL/Vulkan surface management.

## Host path verified in this source revision

```text
Android launcher: org.vita3k.emulator.MainActivity
  -> right-side settings drawer / config.yml bridge
  -> org.vita3k.emulator.Emulator when the user starts the emulator
  -> SDLActivity lifecycle/thread management
  -> EmuSurface extends SDLSurface
  -> SDL surface callbacks / native SDL window
  -> renderer::init(SDL_Window*)
       -> OpenGL renderer OR Vulkan renderer
```

The renderer API consumes `SDL_Window*`. Do not pass an independently acquired `ANativeWindow*` into a second EGL/Vulkan path while SDL owns the window. Keep one surface owner.

### Graphics

- OpenGL: retain SDL's Android GL context and the existing renderer's SDL window integration.
- Vulkan: retain SDL's Vulkan surface integration and the existing Vulkan swapchain code.
- `EmuSurface` now publishes surface readiness after `SDLSurface.surfaceChanged()` has completed its SDL size/native-surface notification. It publishes `false` before calling SDL teardown in `surfaceDestroyed()`.
- The JNI-fed Vulkan surface-availability flag is now atomic, with release-store/acquire-load ordering. This removes the unsynchronized Java/UI-thread to Vulkan-render-thread boolean access. The desktop declaration also remains atomic, avoiding a platform-only type mismatch.

## Audio path already in source

```text
Guest audio / NGS / codec
  -> Vita3K audio state and SDL audio adapter
  -> SDL_OpenAudioDevice / Android SDL audio backend
  -> Android audio output
```

The existing Android SDL driver hint and SDL audio manager remain the device layer. Do not introduce an unrelated AudioTrack mixer until there is a measured reason; that would create two competing audio owners and duplicate format/latency conversion.

## Input path already in source

- Touch and on-screen controls: `InputOverlay` -> JNI functions in the existing `ctrl` / `touch` components.
- Physical game controllers: SDL GameController / Android SDL controller manager.
- Motion input: SDL sensor integration and the existing Vita3K motion subsystem.

The dashboard settings drawer mirrors supported global options to `config.yml` before SDL starts. Existing in-emulator ImGui configuration remains available; the dashboard is an additional Android entry screen, not a replacement for the native game/library UI.

## Lifecycle policy

1. Android Activity pause/resume continues through `SDLActivity`'s native thread state transitions.
2. Surface readiness is not equivalent to Activity resume. The renderer must not acquire/present a Vulkan swapchain image while the surface is unavailable.
3. The Java callback is invoked after SDL has processed `surfaceChanged`, and is cleared before SDL handles `surfaceDestroyed`.
4. The renderer reads the flag atomically. No Java/UI thread should directly destroy Vulkan objects owned by the render thread.
5. Device/swapchain recreation and renderer teardown must remain serialized on the renderer thread; this Phase 5 patch only fixes the cross-thread readiness signal and does not claim to have completed a full renderer shutdown redesign.

## Bootstrap boundary and build modes

There are two separate build modes and they must not be confused:

- **Full Android frontend (`VITA3K_BUILD_FRONTEND=ON`)** builds the original Android `Vita3K` shared library from `main.cpp`, `interface.cpp`, and the frontend/runtime targets. The normal Android path is `Emulator` -> SDLActivity -> `libVita3K.so` -> `main()` -> Vita3K initialization -> game/library UI -> `load_app()` / `run_app()`. Firmware/package installation services are part of this original frontend path.
- **Core-only (`VITA3K_BUILD_FRONTEND=OFF`)** builds reusable component targets. `vita3k_core` is an INTERFACE aggregation target, not a linked `.a` or `.so`; this mode intentionally excludes `main.cpp`, `interface.cpp`, `app_init.cpp`, GUI, packages, and the original Android `Vita3K` shared-library target.

The dashboard uses the **full Android frontend** path, not a headless Core-only session. A separate UI-free `EmulatorSession` JNI API is still not implemented; it is unnecessary for the current full-frontend route. Do not add dummy JNI methods or an empty `.so`. A headless host would require a deliberate extraction of initialization, title metadata lookup, package/firmware services, frame pumping, renderer ownership, and ordered teardown from the existing application lifecycle.

Phase 6 explicitly sets `VITA3K_BUILD_FRONTEND=ON` in the Android Gradle CMake arguments and adds a dependency preflight so the dashboard cannot silently be mistaken for a Core-only native build.

## Android build target facts

The existing Android Gradle project targets `arm64-v8a` and sets its own NDK/SDK configuration. The CMake Android toolchain also relies on the source repository's exact submodule gitlinks and the documented vcpkg packages. Use the full source revision and all pinned submodule SHAs in `PHASE5_SUBMODULE_LOCK.tsv`; do not substitute moving branches or arbitrary latest releases.
