# Building / Using the Phase 3 Core Target

## Current target

`vita3k_core` is a CMake `INTERFACE` aggregation target. A downstream host can link it as follows after adding the Vita3K project and its dependencies:

```cmake
target_link_libraries(my_android_host PRIVATE vita3k_core)
```

It supplies the existing static component libraries and their transitive runtime dependencies. It does not create one `libvita3k_core.a` file and does not supply a finished Android Activity/JNI host or the frontend game-launch workflow.

## Dependency checkout

The provided ZIP has empty Git submodule directories. When working from the corresponding Git checkout with its `.gitmodules` metadata, initialize the required source dependencies before configuring:

```sh
git submodule update --init --recursive
```

Then use the project's normal Android/NDK build configuration. Do not treat a successful static dependency check as a completed build.

## Current limitation

The existing top-level CMake still declares the original full Vita3K application and frontend subdirectories. The Core target's link closure excludes frontend libraries, but the project has not yet gained a dedicated `VITA3K_BUILD_FRONTEND=OFF` configuration that avoids configuring the frontend at all. That is a required follow-up before claiming a fully standalone Core-only Android build.
