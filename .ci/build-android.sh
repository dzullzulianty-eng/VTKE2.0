#!/usr/bin/env bash
set -euo pipefail

source "$(dirname "$0")/common.sh"

OUTPUT_DIR="${1:-}"
if [[ -z "$OUTPUT_DIR" ]]; then
    echo "Usage: $0 <output-dir>" >&2
    exit 1
fi

mkdir -p android/app/assets
rm -rf android/app/assets/data android/app/assets/shaders-builtin
cp -r data android/app/assets/data
cp -r vita3k/shaders-builtin android/app/assets/shaders-builtin

download_android_strings android/app/src/main/res

chmod +x android/gradlew

# Release is the distribution default, including CI builds without a private
# signing key (the Gradle release variant falls back to the local debug key).
# Developers can explicitly request Reldebug or Debug with ANDROID_BUILD_TYPE.
BUILD_TYPE="${ANDROID_BUILD_TYPE:-Release}"
case "$BUILD_TYPE" in
    Release|Reldebug|Debug) ;;
    *)
        echo "Unsupported ANDROID_BUILD_TYPE: $BUILD_TYPE (use Release, Reldebug, or Debug)" >&2
        exit 1
        ;;
esac

pushd android > /dev/null
./gradlew --stacktrace ":app:assemble${BUILD_TYPE}"
popd > /dev/null

APK_DIR="android/app/build/outputs/apk/${BUILD_TYPE,,}"
if [[ ! -d "$APK_DIR" ]]; then
    echo "Android APK output directory not found: $APK_DIR" >&2
    exit 1
fi

# Gradle's ABI split output names may capitalize the ABI token. Match case
# insensitively and tolerate either hyphens or underscores in that token.
ARM64_APK="$(find "$APK_DIR" -maxdepth 1 -type f -iname "app*arm64*v8a*${BUILD_TYPE,,}.apk" -print -quit)"
X86_64_APK="$(find "$APK_DIR" -maxdepth 1 -type f -iname "app*x86*64*${BUILD_TYPE,,}.apk" -print -quit)"

if [[ -z "$ARM64_APK" || -z "$X86_64_APK" ]]; then
    echo "Expected ARM64 and x86_64 split APKs in $APK_DIR." >&2
    find "$APK_DIR" -maxdepth 1 -type f -name '*.apk' -print >&2
    exit 1
fi

mkdir -p "$OUTPUT_DIR"
rm -f "$OUTPUT_DIR/app.apk" "$OUTPUT_DIR/app-x86_64.apk"
cp "$ARM64_APK" "$OUTPUT_DIR/app.apk"
cp "$X86_64_APK" "$OUTPUT_DIR/app-x86_64.apk"

# Fail the build if a universal APK, unshrunk DEX payload, or wrong ABI slips
# back into the distribution package. Keep the x86_64 split for CI emulator
# smoke testing; the workflow removes it before publishing the phone artifact.
python3 - "$OUTPUT_DIR/app.apk" "$OUTPUT_DIR/app-x86_64.apk" <<'PY'
import os
import sys
import zipfile
from pathlib import PurePosixPath

MAX_APK_BYTES = 60 * 1024 * 1024
MAX_DEX_BYTES = 32 * 1024 * 1024

def inspect_apk(path, expected_abi):
    size = os.path.getsize(path)
    with zipfile.ZipFile(path) as apk:
        names = apk.namelist()
        native_abis = {
            PurePosixPath(name).parts[1]
            for name in names
            if name.startswith("lib/") and name.endswith(".so")
            and len(PurePosixPath(name).parts) >= 3
        }
        core_library = f"lib/{expected_abi}/libVita3K.so"
        if core_library not in names:
            raise SystemExit(f"{path}: missing {core_library}")
        if native_abis != {expected_abi}:
            raise SystemExit(
                f"{path}: expected only {expected_abi}, found {sorted(native_abis)}"
            )
        dex_bytes = sum(
            item.file_size for item in apk.infolist()
            if item.filename.endswith(".dex")
        )

    print(
        f"{os.path.basename(path)}: {size:,} bytes; "
        f"ABI={expected_abi}; DEX={dex_bytes:,} bytes"
    )
    if size > MAX_APK_BYTES:
        raise SystemExit(
            f"{path}: APK is larger than {MAX_APK_BYTES:,} bytes; "
            "check Release shrinking and ABI packaging."
        )
    if dex_bytes > MAX_DEX_BYTES:
        raise SystemExit(
            f"{path}: DEX payload is larger than {MAX_DEX_BYTES:,} bytes; "
            "R8/resource shrinking may not be active."
        )

inspect_apk(sys.argv[1], "arm64-v8a")
inspect_apk(sys.argv[2], "x86_64")
PY
