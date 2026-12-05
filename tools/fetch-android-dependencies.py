#!/usr/bin/env python3
"""Fetch the exact Android frontend dependency revisions recorded in the lock file.

This works from the supplied source ZIP (which has no parent .git directory) and
never substitutes a moving branch for a pinned commit.
"""
from __future__ import annotations

import configparser
import csv
import subprocess
import sys
import shutil
from pathlib import Path

OPTIONAL_ANDROID_SUBMODULES = {
    "external/boost",  # supplied by the Android vcpkg triplet when available
    "external/dirent",  # Windows-only compatibility shim
    "external/googletest",  # tests disabled in Android builds
    "external/sdl2-cmake-scripts",  # Android uses the SDL Android archive
    "external/nativefiledialog-extended",  # Android uses ACTION_OPEN_DOCUMENT instead of desktop NFD
    "external/tracy",  # profiling disabled for phone builds
    "external/unicorn",  # USE_UNICORN is disabled in this revision
}


def run(command: list[str], cwd: Path | None = None) -> subprocess.CompletedProcess[str]:
    return subprocess.run(command, cwd=cwd, text=True, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, check=False)


def git_head(path: Path) -> str | None:
    result = run(["git", "-C", str(path), "rev-parse", "HEAD"])
    return result.stdout.strip() if result.returncode == 0 else None


def git_origin(path: Path) -> str | None:
    result = run(["git", "-C", str(path), "remote", "get-url", "origin"])
    return result.stdout.strip() if result.returncode == 0 else None


def git_dirty(path: Path) -> bool:
    result = run(["git", "-C", str(path), "status", "--porcelain"])
    return result.returncode != 0 or bool(result.stdout.strip())


def is_ar_archive(path: Path) -> bool:
    try:
        with path.open("rb") as stream:
            return stream.read(8) == b"!<arch>\n"
    except OSError:
        return False


def main() -> int:
    root = Path(__file__).resolve().parents[1]
    lock_file = root / "PHASE5_SUBMODULE_LOCK.tsv"
    modules_file = root / ".gitmodules"
    if not lock_file.is_file() or not modules_file.is_file():
        print("ERROR: missing PHASE5_SUBMODULE_LOCK.tsv or .gitmodules")
        return 2

    config = configparser.ConfigParser()
    config.read(modules_file, encoding="utf-8")
    urls: dict[str, str] = {}
    for section in config.sections():
        path = config[section].get("path", "").strip()
        url = config[section].get("url", "").strip()
        if path and url:
            urls[path] = url

    with lock_file.open(encoding="utf-8", newline="") as stream:
        rows = list(csv.DictReader(stream, delimiter="\t"))

    errors: list[str] = []
    required_rows = [row for row in rows if row["path"] not in OPTIONAL_ANDROID_SUBMODULES]
    print(f"Android frontend needs {len(required_rows)} pinned source submodules.")
    print(f"Skipping {len(OPTIONAL_ANDROID_SUBMODULES)} optional/disabled submodules.")

    if required_rows:
        probe = run(["git", "ls-remote", required_rows[0]["url"], "HEAD"])
        if probe.returncode != 0 or not probe.stdout.strip():
            print("ERROR: GitHub/source host is unreachable or the first dependency remote cannot be read.")
            print(probe.stdout[-1000:])
            print("No dependency directories were modified. Check network/DNS and rerun this script.")
            return 1

    for row in required_rows:
        relative = row["path"]
        expected = row["commit"].lower()
        url = urls.get(relative)
        if not url or url != row["url"]:
            errors.append(f"{relative}: .gitmodules URL does not match lock manifest")
            continue

        target = root / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        head = git_head(target) if target.exists() else None
        if head:
            origin = git_origin(target)
            if origin != url:
                errors.append(f"{relative}: origin URL mismatch (found {origin!r}, expected {url!r}); move the directory aside before retrying")
                continue
            if head.lower() == expected:
                if git_dirty(target):
                    errors.append(f"{relative}: checkout is at the locked commit but has local modifications; restore it before building")
                    continue
                nested = run(["git", "-C", str(target), "submodule", "update", "--init", "--recursive"])
                if nested.returncode != 0:
                    errors.append(f"{relative}: nested submodule setup failed: {nested.stdout[-900:]}")
                else:
                    print(f"[OK] {relative} @ {expected[:12]}")
                continue
            if git_dirty(target):
                errors.append(f"{relative}: existing checkout is modified and is not at {expected}; preserve or move it aside before fetching")
                continue
            fetch = run(["git", "-C", str(target), "fetch", "--depth=1", "origin", expected])
            if fetch.returncode != 0:
                fetch = run(["git", "-C", str(target), "fetch", "origin", expected])
            if fetch.returncode != 0:
                errors.append(f"{relative}: could not fetch pinned commit {expected}: {fetch.stdout[-900:]}")
                continue
            checkout = run(["git", "-C", str(target), "checkout", "--detach", "FETCH_HEAD"])
            if checkout.returncode != 0 or git_head(target) != expected:
                errors.append(f"{relative}: checkout failed to reach pinned commit {expected}: {checkout.stdout[-900:]}")
            else:
                nested = run(["git", "-C", str(target), "submodule", "update", "--init", "--recursive"])
                if nested.returncode != 0:
                    errors.append(f"{relative}: nested submodule setup failed: {nested.stdout[-900:]}")
                else:
                    print(f"[FETCHED] {relative} @ {expected[:12]}")
            continue

        if target.exists() and any(target.iterdir()):
            errors.append(f"{relative}: directory is populated but is not a verifiable Git checkout; move it aside before fetching")
            continue
        if target.exists():
            target.rmdir()

        print(f"[FETCH] {relative} @ {expected[:12]}")
        init = run(["git", "init", str(target)])
        if init.returncode != 0:
            shutil.rmtree(target, ignore_errors=True)
            errors.append(f"{relative}: git init failed: {init.stdout[-700:]}")
            continue
        remote = run(["git", "-C", str(target), "remote", "add", "origin", url])
        if remote.returncode != 0:
            shutil.rmtree(target, ignore_errors=True)
            errors.append(f"{relative}: cannot set origin: {remote.stdout[-700:]}")
            continue
        fetch = run(["git", "-C", str(target), "fetch", "--depth=1", "origin", expected])
        if fetch.returncode != 0:
            # Some Git servers do not permit a depth-limited fetch by raw SHA.
            fetch = run(["git", "-C", str(target), "fetch", "origin", expected])
        if fetch.returncode != 0:
            shutil.rmtree(target, ignore_errors=True)
            errors.append(f"{relative}: fetch failed for {expected}: {fetch.stdout[-900:]}")
            continue
        checkout = run(["git", "-C", str(target), "checkout", "--detach", "FETCH_HEAD"])
        if checkout.returncode != 0 or git_head(target) != expected:
            shutil.rmtree(target, ignore_errors=True)
            errors.append(f"{relative}: failed to check out exact revision {expected}: {checkout.stdout[-900:]}")
            continue
        nested = run(["git", "-C", str(target), "submodule", "update", "--init", "--recursive"])
        if nested.returncode != 0:
            shutil.rmtree(target, ignore_errors=True)
            errors.append(f"{relative}: nested submodule setup failed: {nested.stdout[-900:]}")
            continue
        print(f"[DONE] {relative} @ {expected[:12]}")

    sdl = root / "external/sdl/android/lib/arm64-v8a"
    for filename in ("libSDL2.a", "libcpufeatures.a"):
        archive = sdl / filename
        if not archive.is_file():
            errors.append(f"external/sdl/android/lib/arm64-v8a/{filename}: required prebuilt is missing")
        elif not is_ar_archive(archive):
            errors.append(f"external/sdl/android/lib/arm64-v8a/{filename}: file exists but is not a valid Unix ar static archive")

    if errors:
        print("\nDependency fetch did not complete:")
        for error in errors:
            print(f" - {error}")
        print("\nNo placeholder libraries were generated. Resolve the listed Git/network errors and rerun this script.")
        return 1

    print("\nAll required Android frontend source dependencies match their pinned commits.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
