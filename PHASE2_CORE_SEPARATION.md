# Vita3K Core Separation — Phase 2

## Scope

This phase makes one verified boundary improvement: direct GUI/ImGui source references were removed from the guest PlayStation Vita system-module sources, and the `modules` target no longer names `gui` as a direct link dependency. This does **not** yet remove GUI from the full transitive CMake dependency closure.

## Changes applied

1. Removed an unused `gui/state.h` include from `SceCommonDialog.cpp`. The source had no `GuiState`, `gui::`, or ImGui usage.
2. Removed the GUI-only IME keyboard-layout initializer call from `SceIme.cpp`.
3. Moved the GUI-only IME language-index helper declaration into `gui/functions.h` and kept the keyboard-layout initializer private to the GUI implementation.
4. Initialize the UI keyboard layout lazily when `draw_ime` is first rendered or when the configured language changes. This makes keyboard layout setup a presentation responsibility, not a guest system-module dependency.
5. Removed the direct `gui` link from `modules` target link dependencies.
6. Added `tools/check-core-module-ui-deps.py` to detect new GUI/ImGui references in guest system-module source files.

## Why the change is safe by source inspection

- `SceCommonDialog.cpp` had only an unused GUI header include; no GUI state or GUI symbols were referenced.
- `SceIme.cpp` used the GUI API only to configure a UI keyboard layout. The guest-facing IME module continues to update its emulated state and events; the GUI initializes its own keyboard presentation data when it draws the keyboard.
- A repository scan after the change finds no GUI/ImGui include or symbol reference under `vita3k/modules/`.
- The `modules` CMake target no longer links `gui` directly.

### Known transitive dependency paths

The following CMake paths still lead from `modules` to `gui` and must be removed in a later phase:

- `modules -> dialog -> lang -> gui`
- `modules -> module -> emuenv -> lang -> gui`

Because `lang` is a static target with `gui` as a private dependency, CMake may still propagate that dependency as link-only metadata to downstream consumers. Therefore the current change removes direct coupling only; it does not make the complete module link closure GUI-free.

## Remaining frontend coupling (not removed in this phase)

A fully independent `vita3k_core` library is **not yet implemented**. The following dependencies still need dedicated extraction work:

- `app` mixes emulator startup/runtime setup with SDL, window, renderer, GUI, and Android-specific host services.
- `emuenv` currently links a broad set of targets, and its dependency graph overlaps application/bootstrap targets.
- `compat` is coupled to `GuiState`, GUI app-list records, and frontend notification messages.
- `lang` owns GUI translation state and currently depends on `gui` and `compat`, while also populating guest-facing dialog and IME strings.
- `SceCommonDialog` guest state is separate from dialog presentation; a host dialog service contract is still needed before all presentation paths can be made frontend-optional.
- `interface.cpp` and `main.cpp` are frontend/application orchestration, not an isolated core API.

## Validation

- Direct static scan of `vita3k/modules/`: PASS — no GUI/ImGui includes or symbols.
- Direct CMake target inspection: PASS — `modules` no longer names `gui` directly. Transitive paths remain as listed above.
- Automated guard (`python3 tools/check-core-module-ui-deps.py`): expected to PASS for direct source/target coupling only; it intentionally does not resolve transitive CMake target paths.
- Full CMake configure/build: BLOCKED by the 33 empty external submodule directories inherited from the input ZIP. No compile, link, JNI, or Android runtime success is claimed.

## Next phase

The next safe boundary should be `compat` and `lang`: move compatibility database state and guest-dialog/IME localization data out of `GuiState`, then remove the `compat -> gui` and `lang -> gui` links. After that, split application bootstrap/host services from the current `app` target and introduce a real public `vita3k_core` session API.
