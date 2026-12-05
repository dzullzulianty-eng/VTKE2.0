# Vita3K Core — Phase 3

This tree is the Phase 3 continuation of the Core extraction. It separates guest-language state, compatibility data, and SFO metadata parsing from GUI/package-installer dependencies, and adds the `vita3k_core` CMake link-aggregation target.

Start with:

- `PHASE3_CORE_SEPARATION.md` — what changed and what remains coupled.
- `PHASE3_AUDIT_REPORT.md` — dependency audit and scope.
- `PHASE3_VALIDATION.md` — passed, blocked, and untested checks.
- `PHASE3_MISSING_SUBMODULES.txt` — exact list of unavailable source dependencies in the supplied ZIP.
- `PHASE3_BUILDING.md` — Core target use and build limitations.
- `PHASE3_REMOVED_DEPENDENCIES.txt` — removed dependency edges.
- `PHASE3_CHANGED_PATHS.txt` — files added or changed relative to Phase 2.
- `SOURCE_MANIFEST.tsv` — file sizes and SHA-256 checksums.

Important: `vita3k_core` is an `INTERFACE` target, not a single static archive. The full Core-only Android build and app boot host are not complete yet. Full CMake configuration is currently blocked by empty Git submodules in the supplied ZIP.
