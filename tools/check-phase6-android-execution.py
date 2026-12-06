#!/usr/bin/env python3
"""Audit the Android dashboard -> SDL -> Vita3K native execution path.

This is a source/dependency preflight, not a substitute for an NDK build or
running a game on a device.
"""
from __future__ import annotations

import argparse
import configparser
import csv
import subprocess
import sys
from pathlib import Path

EXPECTED_ROOT = "a62e232024d21ca4a74d16a5d5cacedf66bd39ea"
OPTIONAL_ANDROID_SUBMODULES = {
    "external/boost",  # conditional: CMake may use the Android vcpkg Boost
    "external/dirent",  # not used on Android
    "external/googletest",  # Android build disables tests
    "external/sdl2-cmake-scripts",  # Android uses the SDL Android submodule
    "external/nativefiledialog-extended",  # Android uses the document picker
    "external/tracy",  # disabled explicitly by the Android Gradle config
    "external/unicorn",  # USE_UNICORN is false in this source revision
}


def read_text(root: Path, rel: str) -> str:
    return (root / rel).read_text(encoding="utf-8", errors="replace")


def check(results: list[tuple[str, bool, str]], name: str, ok: bool, detail: str) -> None:
    results.append((name, ok, detail))


def parse_lock(root: Path) -> list[dict[str, str]]:
    lock = root / "PHASE5_SUBMODULE_LOCK.tsv"
    with lock.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def run_git(root: Path, *args: str) -> subprocess.CompletedProcess[str] | None:
    try:
        return subprocess.run(
            ["git", "-C", str(root), *args],
            text=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            check=False,
        )
    except FileNotFoundError:
        return None


def source_audit(root: Path) -> tuple[list[tuple[str, bool, str]], list[dict[str, str]]]:
    results: list[tuple[str, bool, str]] = []

    manifest = read_text(root, "android/src/main/AndroidManifest.xml")
    main_activity = read_text(root, "android/src/main/java/org/vita3k/emulator/MainActivity.java")
    emulator_java = read_text(root, "android/src/main/java/org/vita3k/emulator/Emulator.java")
    gradle = read_text(root, "android/build.gradle")
    cmake = read_text(root, "vita3k/CMakeLists.txt")
    root_cmake = read_text(root, "CMakeLists.txt")
    main_cpp = read_text(root, "vita3k/main.cpp")
    interface_cpp = read_text(root, "vita3k/interface.cpp")
    app_init = read_text(root, "vita3k/app/src/app_init.cpp")
    package_functions = read_text(root, "vita3k/packages/include/packages/functions.h")
    package_dialog = read_text(root, "vita3k/gui/src/firmware_install_dialog.cpp")
    pup_cpp = read_text(root, "vita3k/packages/src/pup.cpp")
    pkg_cpp = read_text(root, "vita3k/packages/src/pkg.cpp")
    build_script = read_text(root, "tools/build-phase7-android.sh")
    settings_dialog = read_text(root, "android/src/main/java/org/vita3k/emulator/SettingsDialog.java")
    config_bridge = read_text(root, "android/src/main/java/org/vita3k/emulator/VitaConfigBridge.java")

    checks = [
        ("Dashboard launcher registered", ".MainActivity" in manifest and "android.intent.action.MAIN" in manifest and "android.intent.category.LAUNCHER" in manifest),
        ("Dashboard starts SDL emulator Activity", "new Intent(this, Emulator.class)" in main_activity),
        ("Emulator Activity extends SDLActivity", "extends SDLActivity" in emulator_java),
        ("Emulator loads native Vita3K library", '"Vita3K"' in emulator_java and "getLibraries()" in emulator_java),
        ("Gradle explicitly enables the full frontend", '"-DVITA3K_BUILD_FRONTEND=ON"' in gradle),
        ("Gradle disables Android tests and auxiliary tools", '"-DVITA3K_BUILD_TESTS=OFF"' in gradle and '"-DVITA3K_BUILD_TOOLS=OFF"' in gradle),
        ("Gradle disables optional Tracy for Android", '"-DTRACY_ENABLE_ON_CORE_COMPONENTS=OFF"' in gradle),
        ("CMake builds Vita3K shared library for Android", "if(ANDROID)" in cmake and "add_library(vita3k SHARED main.cpp interface.cpp performance.cpp)" in cmake and 'OUTPUT_NAME Vita3K' in cmake),
        ("Vita3K native target links app, GUI, packages and renderer", "target_link_libraries(vita3k PRIVATE app config" in cmake and "gui" in cmake and "packages" in cmake and "renderer" in cmake),
        ("CMake keeps native application behind frontend option", "if(VITA3K_BUILD_FRONTEND)" in root_cmake and "add_subdirectory(app)" in cmake),
        ("Native main initializes SDL and Vita3K environment", "int main(int argc, char *argv[])" in main_cpp and "SDL_Init(" in main_cpp and "app::init(emuenv, root_paths)" in main_cpp),
        ("Native startup initializes Vita libraries and home UI", "init_libraries(emuenv)" in main_cpp and "gui::init_home(gui, emuenv)" in main_cpp),
        ("Native game loader and guest-thread start are present", "load_app(main_module_id, emuenv)" in main_cpp and "run_app(emuenv, main_module_id)" in main_cpp and "ExitCode run_app(" in interface_cpp),
        ("Firmware and package installation services are present", "install_pup(" in main_cpp and "install_pkg(" in main_cpp and "bool install_pup(" in package_functions and "install_pup(" in package_dialog),
        ("SDL surface and Android input/audio Java components exist", (root / "android/src/main/java/org/vita3k/emulator/EmuSurface.java").is_file() and (root / "android/src/main/java/org/vita3k/emulator/overlay/InputOverlay.java").is_file() and (root / "android/src/main/java/org/libsdl/app/SDLAudioManager.java").is_file()),
        ("App initialization includes renderer, memory, audio and NGS", "renderer::init(" in app_init and "bool late_init(" in app_init and "state.audio.init(" in app_init and "ngs::init(" in app_init),
        ("Dashboard requests firmware setup when firmware folders are absent", "showFirmwareRequiredDialog()" in main_activity and "isFirmwareInstalled()" in main_activity and "os0" in main_activity and "vs0" in main_activity),
        ("Android document picker copies PUP and PKG into app storage", "ACTION_OPEN_DOCUMENT" in main_activity and "copyIntoPrivateImportDirectory" in main_activity and "firmware.pup" in main_activity and "game.pkg" in main_activity),
        ("Dashboard sends firmware and package install arguments to SDL", "--firmware" in main_activity and "--pkg" in main_activity and "--zrif" in main_activity and "EXTRA_ARGUMENTS" in emulator_java),
        ("Native installer reports success or failure to the SDL Activity", "notify_android_installer_result" in main_cpp and "onNativeInstallerFinished" in main_cpp and "onNativeInstallerFinished" in emulator_java),
        ("Installer result is persisted for dashboard resume", '"dashboard.installer.result.pending"' in emulator_java and '"dashboard.installer.result.pending"' in main_activity),
        ("PUP installer supports main, font and pre-installed partitions", 'has_image("os0")' in pup_cpp and 'has_image("vs0")' in pup_cpp and 'has_image("sa0")' in pup_cpp and 'has_image("pd0")' in pup_cpp and "extract_pup_pd0_exfat" in pup_cpp and 'std::array<std::string, 4> partitions{"os0", "vs0", "sa0", "pd0"}' in pup_cpp and "installer_success = install_pkg" in main_cpp),
        ("Dashboard accepts successful add-on PUPs without requiring os0/vs0 in every package", "isAnyPupPartitionInstalled()" in main_activity and '"sa0".equals(partition)' in main_activity and '"pd0".equals(partition)' in main_activity),
        ("PUP reader follows upstream SCEUF header and validates entry/package bounds", 'memcmp(header, "SCEUF", 5) != 0' in pup_cpp and "read_le32(header + 0x08)" in pup_cpp and "read_le32(header + 0x10)" in pup_cpp and "read_le32(header + 0x14)" in pup_cpp and "read_le32(header + 0x18)" in pup_cpp and "SCEUF_FILEREC_SIZE = 0x20" in pup_cpp and "read_le64(record)" in pup_cpp and "read_le64(record + 8)" in pup_cpp and "read_le64(record + 16)" in pup_cpp and "read_le64(record + 24)" in pup_cpp and "length > file_size - offset" in pup_cpp and "metadata_header_offset + 4" in pup_cpp and "version == 3 && flags == 0x30040" in pup_cpp and "type_counts[type]++" in pup_cpp),
        ("PKG reader checks the opened file handle", "if (!raw_file)" in pkg_cpp and "unique_ptr<FILE" in pkg_cpp),
        ("Large firmware/package imports are copied off the UI thread", '"Vita3K-FileImport"' in main_activity and "runOnUiThread" in main_activity),
        ("Build script validates NDK, SDK, vcpkg and source dependencies", "ANDROID_NDK_HOME" in build_script and "VCPKG_ROOT" in build_script and "prepare-phase5-android-deps.sh" in build_script),
        ("Build script accepts a ZIP-derived fork only when its source marker matches", 'MARKER="$(tr -d' in build_script and 'ZIP-derived/fork source detected' in build_script and '"$MARKER" != "$EXPECTED"' in build_script),
        ("Dashboard does not expose the disabled Unicorn CPU backend", 'new String[]{"Dynarmic"}' in settings_dialog and 'values.put("cpu-backend", "Dynarmic")' in config_bridge),
        ("Renderer selection falls back to OpenGL when Vulkan is not reported", 'android.hardware.vulkan.version' in settings_dialog and 'hasSystemFeature(' in settings_dialog and 'supportsVulkan(context)' in config_bridge),
        ("CMake skips desktop nativefiledialog on Android", 'if(ANDROID AND module STREQUAL "external/nativefiledialog-extended")' in read_text(root, "external/CMakeLists.txt") and 'if(VITA3K_BUILD_FRONTEND AND NOT ANDROID)' in read_text(root, "external/CMakeLists.txt")),
        ("Dependency tooling agrees on 26 required and 7 optional submodules", 'external/nativefiledialog-extended' in read_text(root, "tools/fetch-android-dependencies.py") and 'external/nativefiledialog-extended' in read_text(root, "tools/check-phase6-android-execution.py") and len([e for e in parse_lock(root) if e["path"] not in OPTIONAL_ANDROID_SUBMODULES]) == 26),
        ("Gradle wrapper uses the pinned 8.6 distribution with SHA-256 and retry settings", 'gradle-8.6-bin.zip' in read_text(root, "gradle/wrapper/gradle-wrapper.properties") and 'distributionSha256Sum=9631d53cf3e74bfa726893aee1f8994fee4e060c401335946dba2156f440f24c' in read_text(root, "gradle/wrapper/gradle-wrapper.properties") and 'retries=3' in read_text(root, "gradle/wrapper/gradle-wrapper.properties")),
        ("Phase 9 environment diagnosis and CI workflow are included", (root / "tools/diagnose-phase9-build.sh").is_file() and (root / ".github/workflows/android-debug.yml").is_file()),
    ]
    for name, ok in checks:
        check(results, name, ok, "PASS" if ok else "Required source connection was not found")

    return results, parse_lock(root)


def dependency_audit(root: Path, entries: list[dict[str, str]], strict: bool) -> tuple[list[str], list[str], list[str]]:
    required_missing: list[str] = []
    optional_missing: list[str] = []
    required = [e for e in entries if e["path"] not in OPTIONAL_ANDROID_SUBMODULES]

    for entry in required:
        rel = entry["path"]
        folder = root / rel
        populated = folder.is_dir() and any(folder.iterdir())
        if not populated:
            required_missing.append(rel)
            continue
        # A populated dependency folder is not enough: enforce its locked commit
        # whenever it is a Git checkout, including archives without a parent .git.
        actual = run_git(folder, "rev-parse", "HEAD")
        if actual is None or actual.returncode != 0:
            required_missing.append(f"{rel} (pinned Git revision cannot be verified)")
        elif actual.stdout.strip().lower() != entry["commit"].lower():
            required_missing.append(f"{rel} at locked commit {entry['commit']} (found {actual.stdout.strip()})")

    for rel in sorted(OPTIONAL_ANDROID_SUBMODULES):
        folder = root / rel
        if not folder.is_dir() or not any(folder.iterdir()):
            optional_missing.append(rel)

    # The Android SDL submodule contains two ARM64 static archives used by external/CMakeLists.txt.
    sdl_binary = root / "external/sdl/android/lib/arm64-v8a/libSDL2.a"
    cpu_binary = root / "external/sdl/android/lib/arm64-v8a/libcpufeatures.a"
    for archive, label in (
        (sdl_binary, "external/sdl/android/lib/arm64-v8a/libSDL2.a"),
        (cpu_binary, "external/sdl/android/lib/arm64-v8a/libcpufeatures.a"),
    ):
        if not archive.is_file():
            required_missing.append(label)
        else:
            try:
                with archive.open("rb") as stream:
                    valid_ar = stream.read(8) == b"!<arch>\n"
            except OSError:
                valid_ar = False
            if not valid_ar:
                required_missing.append(f"{label} (invalid static archive header)")

    if strict:
        git_status = run_git(root, "rev-parse", "--is-inside-work-tree")
        actual_root = run_git(root, "rev-parse", "HEAD") if git_status and git_status.returncode == 0 else None
        marker = root / "UPSTREAM_REVISION.txt"
        marker_value = marker.read_text(encoding="utf-8").strip() if marker.is_file() else ""

        if actual_root and actual_root.returncode == 0 and actual_root.stdout.strip() == EXPECTED_ROOT:
            # Original upstream checkout: verify real parent-repository gitlinks.
            sub_status = run_git(root, "submodule", "status", "--recursive")
            if not sub_status or sub_status.returncode != 0:
                required_missing.append("recursive Git submodule status")
            else:
                by_path: dict[str, tuple[str, str]] = {}
                for line in sub_status.stdout.splitlines():
                    line = line.rstrip()
                    if len(line) < 42:
                        continue
                    flag = line[0]
                    sha = line[1:41]
                    path = line[42:].split(" ", 1)[0]
                    by_path[path] = (flag, sha)
                for entry in required:
                    path = entry["path"]
                    expected_sha = entry["commit"]
                    state = by_path.get(path)
                    if state is None or state[0] != " " or state[1].lower() != expected_sha.lower():
                        required_missing.append(f"{path} at locked gitlink {expected_sha}")
        else:
            # A source ZIP or a user's fork has a different/no root commit. The
            # UPSTREAM_REVISION marker pins the source snapshot; each dependency
            # folder is independently verified against the lockfile above.
            if marker_value != EXPECTED_ROOT:
                required_missing.append(f"source snapshot marker {EXPECTED_ROOT}")
            elif actual_root and actual_root.returncode == 0:
                # If the fork actually tracks a gitlink, it must still match the lock.
                for entry in required:
                    path = entry["path"]
                    index_entry = run_git(root, "ls-files", "-s", path)
                    if index_entry and index_entry.returncode == 0 and index_entry.stdout.strip():
                        first = index_entry.stdout.strip().splitlines()[0].split()
                        if len(first) >= 3 and first[0] == "160000" and first[1].lower() != entry["commit"].lower():
                            required_missing.append(f"{path} gitlink differs from locked commit {entry['commit']}")

    return sorted(set(required_missing)), optional_missing, [e["path"] for e in required]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--require-submodules", action="store_true", help="require exact source revision metadata and every required submodule at its locked commit")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]

    results, entries = source_audit(root)
    missing, optional, required = dependency_audit(root, entries, args.require_submodules)

    print("=== Android native execution source audit ===")
    for name, ok, detail in results:
        print(f"[{ 'PASS' if ok else 'FAIL' }] {name}")
        if not ok:
            print(f"       {detail}")
    passed = sum(1 for _, ok, _ in results if ok)
    print(f"Source integration: {passed}/{len(results)} checks passed")

    print("\n=== Android dependency preflight ===")
    print(f"Locked submodules: {len(entries)} total; {len(required)} required for this Android frontend profile")
    if missing:
        print(f"[BLOCKED] {len(missing)} required files/directories or revision checks are missing:")
        for item in missing:
            print(f"  - {item}")
    else:
        print("[PASS] All required Android frontend submodules and SDL ARM64 libraries are present")
    if optional:
        print(f"Optional submodules not present (not required by this Android profile): {len(optional)}")

    if not all(ok for _, ok, _ in results) or missing:
        print("\nResult: NOT BUILD-READY. Source checks and dependency checks are separate from a successful NDK/Gradle build.")
        return 1
    print("\nResult: source and dependency preflight passed. A real NDK/Gradle build and device boot test are still required.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
