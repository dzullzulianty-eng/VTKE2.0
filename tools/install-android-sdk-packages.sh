#!/usr/bin/env bash
set -euo pipefail
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$SDK_ROOT" ]]; then
  echo "ERROR: Set ANDROID_SDK_ROOT to the Android SDK directory first." >&2
  exit 2
fi
SDKMANAGER="$SDK_ROOT/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$SDKMANAGER" ]]; then
  echo "ERROR: sdkmanager not found at $SDKMANAGER" >&2
  echo "Install Android SDK Command-line Tools or use Android Studio > SDK Manager." >&2
  exit 2
fi
export ANDROID_SDK_ROOT="$SDK_ROOT"
export ANDROID_HOME="$SDK_ROOT"
"$SDKMANAGER" --sdk_root="$SDK_ROOT" --install \
  "platform-tools" \
  "platforms;android-34" \
  "build-tools;34.0.0" \
  "ndk;26.3.11579264" \
  "cmake;3.22.1"
"$SDKMANAGER" --sdk_root="$SDK_ROOT" --licenses
