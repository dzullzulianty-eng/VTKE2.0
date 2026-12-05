#!/usr/bin/env bash
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
fail=0
ok(){ printf '[OK] %s\n' "$1"; }
miss(){ printf '[MISSING] %s\n' "$1"; fail=1; }
echo '=== Host tools ==='
command -v git >/dev/null 2>&1 && ok 'git' || miss 'git'
command -v python3 >/dev/null 2>&1 && ok 'python3' || miss 'python3'
command -v java >/dev/null 2>&1 && ok 'java' || miss 'JDK 17+'
if command -v java >/dev/null 2>&1; then
  JV="$(java -version 2>&1 | sed -n '1s/.*version "\([0-9]*\).*/\1/p')"
  [[ -n "$JV" && "$JV" -ge 17 ]] && ok "Java $JV" || miss 'Java 17 or newer'
fi
echo '
=== Android SDK/NDK ==='
if [[ -z "$SDK_ROOT" ]]; then miss 'ANDROID_SDK_ROOT / ANDROID_HOME'; else
  ok "SDK root: $SDK_ROOT"
  [[ -d "$SDK_ROOT/platforms/android-34" ]] && ok 'Android Platform 34' || miss 'platforms/android-34'
  [[ -d "$SDK_ROOT/ndk/26.3.11579264" ]] && ok 'NDK 26.3.11579264' || miss 'ndk/26.3.11579264'
  [[ -d "$SDK_ROOT/cmake/3.22.1" ]] && ok 'CMake 3.22.1' || miss 'cmake/3.22.1'
fi
[[ -n "${ANDROID_NDK_HOME:-}" && -f "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" ]] && ok 'ANDROID_NDK_HOME points to an NDK' || miss 'ANDROID_NDK_HOME (set it to the pinned NDK folder)'
[[ -n "${VCPKG_ROOT:-}" && -f "$VCPKG_ROOT/scripts/buildsystems/vcpkg.cmake" ]] && ok 'VCPKG_ROOT' || miss 'VCPKG_ROOT with scripts/buildsystems/vcpkg.cmake'
echo '
=== Gradle 8.6 ==='
if [[ -d "${GRADLE_USER_HOME:-$HOME/.gradle}/wrapper/dists/gradle-8.6-bin" ]]; then ok 'Gradle 8.6 wrapper cache directory exists'; else miss 'Gradle 8.6 wrapper distribution not cached yet (requires network on first run)'; fi
echo '
=== Source dependency check ==='
python3 "$ROOT/tools/check-phase6-android-execution.py" --require-submodules || fail=1
echo '
=== Network DNS probes ==='
for host in github.com services.gradle.org dl.google.com; do
  if python3 - "$host" <<'PYDNS' >/dev/null 2>&1
import socket, sys
socket.getaddrinfo(sys.argv[1], 443)
PYDNS
  then ok "$host resolves"; else miss "$host does not resolve (check internet/DNS/proxy)"; fi
done
if [[ "$fail" -eq 0 ]]; then
  echo '
Environment preflight: READY TO ATTEMPT BUILD (not proof that native build will pass).'
else
  echo '
Environment preflight: BLOCKED. Fix each [MISSING] item above and rerun.'
fi
exit "$fail"
