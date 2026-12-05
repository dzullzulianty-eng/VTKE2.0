#!/usr/bin/env python3
"""Verify Phase 5 upstream submodule URL/pin metadata and checkout state."""
from __future__ import annotations
import argparse, configparser, csv, subprocess, sys
from pathlib import Path

EXPECTED_ROOT = "a62e232024d21ca4a74d16a5d5cacedf66bd39ea"

def run_git(root: Path, *args: str) -> str:
    return subprocess.check_output(["git", "-C", str(root), *args], text=True, stderr=subprocess.STDOUT).strip()

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".", help="Vita3K source root")
    ap.add_argument("--require-checkout", action="store_true", help="fail unless every submodule is initialized at its exact pinned commit")
    args = ap.parse_args()
    root = Path(args.root).resolve()
    lock = root / "PHASE5_SUBMODULE_LOCK.tsv"
    modules_file = root / ".gitmodules"
    if not lock.is_file() or not modules_file.is_file():
        print("FAIL: lock manifest or .gitmodules missing", file=sys.stderr); return 2
    with lock.open(newline="") as f:
        rows = list(csv.DictReader(f, delimiter="\t"))
    cfg = configparser.ConfigParser()
    cfg.read(modules_file)
    actual = {}
    for section in cfg.sections():
        path, url = cfg[section].get("path"), cfg[section].get("url")
        if path and url: actual[path] = url
    errors=[]
    locked={r["path"]:r for r in rows}
    for path, url in actual.items():
        row=locked.get(path)
        if row is None: errors.append(f"UNLOCKED submodule: {path}")
        elif row["url"] != url: errors.append(f"URL mismatch: {path}: {url} != {row['url']}")
    for path in locked.keys()-actual.keys(): errors.append(f"LOCK ENTRY WITHOUT .gitmodules: {path}")
    print(f"Metadata: {len(actual)} .gitmodules entries / {len(rows)} locked commits")
    if errors:
        for e in errors: print("FAIL:",e)
        return 1
    print("PASS: all submodule URLs match the pinned manifest")
    git_dir = (root / ".git").exists()
    if not git_dir:
        message = "BLOCKED: this is a source ZIP, not a Git checkout; root gitlink SHAs cannot be independently checked here."
        print(message)
        if args.require_checkout: return 2
        return 0
    try:
        head = run_git(root, "rev-parse", "HEAD")
    except subprocess.CalledProcessError as e:
        print("FAIL: cannot read root Git HEAD:",e.output); return 2
    if head != EXPECTED_ROOT:
        print(f"FAIL: expected root commit {EXPECTED_ROOT}, found {head}")
        return 1
    print(f"PASS: root source revision {head}")
    for row in rows:
        path, expected = row["path"], row["commit"]
        try:
            gitlink = run_git(root, "ls-tree", "HEAD", path)
        except subprocess.CalledProcessError as e:
            errors.append(f"CANNOT READ ROOT GITLINK: {path}: {e.output}")
            continue
        fields = gitlink.split()
        if len(fields) < 3 or fields[1] != "commit" or fields[2] != expected:
            errors.append(f"ROOT GITLINK MISMATCH: {path}: {gitlink} (expected commit {expected})")
            continue
        p=root/path
        if not p.exists():
            errors.append(f"MISSING submodule directory: {path}"); continue
        try:
            actual_head=run_git(p,"rev-parse","HEAD")
        except (subprocess.CalledProcessError, FileNotFoundError):
            errors.append(f"UNINITIALIZED submodule: {path}"); continue
        if actual_head != expected: errors.append(f"PIN MISMATCH: {path}: {actual_head} != {expected}")
    if errors:
        for e in errors: print("FAIL:",e)
        return 2 if any(x.startswith(("MISSING","UNINITIALIZED")) for x in errors) else 1
    print(f"PASS: all {len(rows)} submodules match their root gitlink commits")
    return 0

if __name__ == "__main__": raise SystemExit(main())
