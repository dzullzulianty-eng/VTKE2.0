#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TRIPLET="arm64-android"

if [[ -z "${VCPKG_ROOT:-}" ]]; then
    echo "ERROR: VCPKG_ROOT is not set. Install/clone vcpkg and export VCPKG_ROOT=/path/to/vcpkg." >&2
    exit 2
fi
if [[ ! -d "$VCPKG_ROOT" ]]; then
    echo "ERROR: VCPKG_ROOT does not exist: $VCPKG_ROOT" >&2
    exit 2
fi
if [[ ! -x "$VCPKG_ROOT/vcpkg" ]]; then
    if [[ -f "$VCPKG_ROOT/bootstrap-vcpkg.sh" ]]; then
        echo "Bootstrapping vcpkg..."
        (cd "$VCPKG_ROOT" && bash ./bootstrap-vcpkg.sh -disableMetrics)
    else
        echo "ERROR: $VCPKG_ROOT/vcpkg and bootstrap-vcpkg.sh are both missing." >&2
        exit 2
    fi
fi

"$VCPKG_ROOT/vcpkg" install \
    boost-filesystem \
    boost-system \
    openssl \
    curl \
    --triplet "$TRIPLET"

echo "vcpkg Android dependencies ready for $TRIPLET."
