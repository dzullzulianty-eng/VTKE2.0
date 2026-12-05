#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
EXPECTED="a62e232024d21ca4a74d16a5d5cacedf66bd39ea"
MARKER="$(tr -d '\r\n ' < "$ROOT/UPSTREAM_REVISION.txt" 2>/dev/null || true)"

if [[ "$MARKER" != "$EXPECTED" ]]; then
    echo "ERROR: source snapshot marker is missing or incorrect." >&2
    echo "Expected upstream snapshot: $EXPECTED" >&2
    exit 2
fi

if git -C "$ROOT" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    ACTUAL="$(git -C "$ROOT" rev-parse HEAD)"
    if [[ "$ACTUAL" == "$EXPECTED" ]]; then
        echo "Original pinned upstream checkout detected; initializing recursive submodules..."
        git -C "$ROOT" submodule sync --recursive
        git -C "$ROOT" submodule update --init --recursive
    else
        echo "ZIP-derived/fork checkout detected (root commit $ACTUAL)."
        echo "Fetching each dependency at the exact commit in PHASE5_SUBMODULE_LOCK.tsv..."
        python3 "$ROOT/tools/fetch-android-dependencies.py"
    fi
else
    echo "Source ZIP detected; fetching exact dependency commits..."
    python3 "$ROOT/tools/fetch-android-dependencies.py"
fi

python3 "$ROOT/tools/check-phase6-android-execution.py" --require-submodules
