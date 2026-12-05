# Phase 4 Core Scope Matrix

| Area | Core-only mode | Notes |
|---|---|---|
| Guest CPU and Dynarmic | Kept | Original CPU source and target preserved |
| Kernel / thread / process | Kept | Original kernel and module loader targets preserved |
| Memory / allocator | Kept | Original memory manager target preserved |
| GXM / renderer | Kept | Original renderer source and OpenGL/Vulkan utilities preserved |
| Shader translation / SPIR-V | Kept | Original shader source and external compiler dependencies preserved |
| Audio / codec / NGS | Kept | Original audio and decoding target graph preserved |
| Guest modules / NIDs / HLE | Kept | `modules` remains the primary guest system library |
| IO / filesystem / SFO | Kept | Guest-facing IO and standalone SFO parser remain in the graph |
| Controller / touch / motion | Kept | Core input services remain; no GUI overlay is compiled |
| Network / HTTP / NP | Kept | Original runtime service targets remain |
| `emuenv` | Kept | Runtime state target remains |
| ImGui / launcher / dashboard | Excluded | Original `gui` target is not configured |
| `main.cpp` / `interface.cpp` | Excluded | Original frontend entry point is not built |
| `app_init.cpp` / `app` | Excluded | Coupled startup implementation remains source-only, not replaced |
| Package/firmware installer | Excluded | SFO metadata parser remains; installer workflow is frontend-only |
| Desktop/Android host file dialog | Excluded | Not reachable from the Core target graph |
| Android native host / JNI startup | Not implemented | Future phase; no APK is produced in this mode |

No CPU, GPU, shader, audio, kernel, memory, guest-module or runtime implementation was intentionally deleted by Phase 4. Phase 4 changes build registration and optional dependency activation only, plus removal of the accidental `motion -> host_dialog` link edge.
