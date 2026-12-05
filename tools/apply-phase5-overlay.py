#!/usr/bin/env python3
"""Overlay this source-only Phase 5 package onto the exact upstream Git checkout."""
from __future__ import annotations
import argparse, shutil, subprocess, sys
from pathlib import Path

EXPECTED_ROOT = "a62e232024d21ca4a74d16a5d5cacedf66bd39ea"
SOURCE = Path(__file__).resolve().parents[1]
EXCLUDED = {".git", "__pycache__"}

def git(root: Path, *args: str) -> str:
    return subprocess.check_output(["git", "-C", str(root), *args], text=True, stderr=subprocess.STDOUT).strip()

def overlay(src: Path, dst: Path) -> int:
    count = 0
    for item in src.iterdir():
        if item.name in EXCLUDED or item.name.endswith(".pyc"):
            continue
        target = dst / item.name
        if item.is_dir():
            target.mkdir(parents=True, exist_ok=True)
            count += overlay(item, target)
        elif item.is_file():
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(item, target)
            count += 1
    return count

def main() -> int:
    ap=argparse.ArgumentParser()
    ap.add_argument("--checkout", required=True, help="Existing Vita3K-Android Git checkout")
    args=ap.parse_args()
    checkout=Path(args.checkout).resolve()
    if not checkout.is_dir():
        print(f"ERROR: checkout directory not found: {checkout}",file=sys.stderr); return 2
    try: head=git(checkout,"rev-parse","HEAD")
    except subprocess.CalledProcessError as e:
        print("ERROR: destination is not a Git checkout:\n"+e.output,file=sys.stderr); return 2
    if head != EXPECTED_ROOT:
        print(f"ERROR: destination HEAD {head} does not match required {EXPECTED_ROOT}",file=sys.stderr); return 1
    if not (checkout/".gitmodules").is_file():
        print("ERROR: destination .gitmodules missing",file=sys.stderr); return 2
    count=overlay(SOURCE,checkout)
    print(f"PASS: overlaid {count} files onto upstream commit {head}")
    print("Next: run tools/prepare-phase5-android-deps.sh from the destination checkout.")
    print("Review with: git -C <checkout> status --short")
    return 0

if __name__ == "__main__": raise SystemExit(main())
