#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TASK="${1:-:android:assembleDebug}"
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
        echo "Original upstream revision detected: $ACTUAL"
    else
        echo "ZIP-derived/fork source detected: $ACTUAL (pinned source snapshot marker verified)."
        echo "Exact dependency commits will be verified by the dependency preflight."
    fi
else
    echo "Source ZIP detected: pinned upstream snapshot marker verified."
fi

# Android SDK/NDK environment checks. Gradle's ndkVersion is pinned in android/build.gradle.
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "${ANDROID_NDK_HOME:-}" && -n "$SDK_ROOT" && -d "$SDK_ROOT/ndk/26.3.11579264" ]]; then
    export ANDROID_NDK_HOME="$SDK_ROOT/ndk/26.3.11579264"
fi
if [[ -z "${ANDROID_NDK_HOME:-}" || ! -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ]]; then
    echo "ERROR: Android NDK 26.3.11579264 is required. Set ANDROID_NDK_HOME to its NDK folder." >&2
    exit 2
fi
if [[ -z "$SDK_ROOT" ]]; then
    SDK_ROOT="$(dirname "$(dirname "$ANDROID_NDK_HOME")")"
    export ANDROID_SDK_ROOT="$SDK_ROOT"
fi
if [[ ! -d "$SDK_ROOT/platforms/android-34" ]]; then
    echo "ERROR: Android SDK Platform 34 is missing from $SDK_ROOT." >&2
    exit 2
fi
if [[ ! -d "$SDK_ROOT/cmake/3.22.1" ]]; then
    echo "ERROR: Android SDK CMake 3.22.1 is missing. Install the SDK component cmake;3.22.1." >&2
    exit 2
fi

if [[ -z "${VCPKG_ROOT:-}" || ! -f "$VCPKG_ROOT/scripts/buildsystems/vcpkg.cmake" ]]; then
    echo "ERROR: Set VCPKG_ROOT to an installed vcpkg checkout; cmake/vcpkg_android.cmake requires it." >&2
    exit 2
fi

if ! command -v java >/dev/null 2>&1; then
    echo "ERROR: Java is not installed or not on PATH." >&2
    exit 2
fi
if ! command -v python3 >/dev/null 2>&1; then
    echo "ERROR: Python 3 is required for pinned dependency checks." >&2
    exit 2
fi
if ! command -v git >/dev/null 2>&1; then
    echo "ERROR: Git is required to fetch pinned source submodules." >&2
    exit 2
fi
JAVA_VERSION="$(java -version 2>&1 | sed -n '1s/.*version \"\([0-9]*\).*/\1/p')"
if [[ -n "$JAVA_VERSION" && "$JAVA_VERSION" -lt 17 ]]; then
    echo "ERROR: JDK 17 or newer is required by Android Gradle Plugin 8.4.1." >&2
    exit 2
fi

"$ROOT/tools/prepare-phase5-android-deps.sh"
"$ROOT/tools/prepare-android-vcpkg.sh"
python3 "$ROOT/tools/check-phase6-android-execution.py" --require-submodules

if [[ ! -x "$ROOT/gradlew" ]]; then chmod +x "$ROOT/gradlew"; fi
cd "$ROOT"
echo "Building Android task: $TASK"
./gradlew --no-daemon --stacktrace "$TASK"

echo "Build task completed. APK outputs:"
find "$ROOT/android/build/outputs/apk" -type f -name '*.apk' -print 2>/dev/null || true
