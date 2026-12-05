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

# Vita3K/Dynarmic include several header-only Boost modules directly.
# These modules are split into separate vcpkg ports, so installing only
# Boost.Filesystem/System does not provide every required header.
"$VCPKG_ROOT/vcpkg" install \
    boost-algorithm \
    boost-filesystem \
    boost-icl \
    boost-system \
    boost-variant \
    openssl \
    curl \
    --triplet "$TRIPLET"

BOOST_INCLUDE="$VCPKG_ROOT/installed/$TRIPLET/include"
for required_header in \
    boost/algorithm/string.hpp \
    boost/icl/interval_map.hpp \
    boost/variant.hpp; do
    if [[ ! -f "$BOOST_INCLUDE/$required_header" ]]; then
        echo "ERROR: Required Boost header was not installed: $BOOST_INCLUDE/$required_header" >&2
        exit 3
    fi
done

echo "vcpkg Android dependencies and required Boost headers are ready for $TRIPLET."
