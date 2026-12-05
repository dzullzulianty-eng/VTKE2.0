#!/usr/bin/env python3
"""Audit bundled Vita3K language XML resources used by guest_lang."""
from __future__ import annotations
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
folders = [ROOT / "lang/system", ROOT / "lang/user"]
checked = 0
valid = 0
invalid: list[tuple[Path, str]] = []
coverage = {"common": 0, "dialog/trophy": 0, "dialog/save_data": 0, "message": 0, "IME language list": 0}

for folder in folders:
    for path in sorted(folder.glob("*.xml")):
        checked += 1
        try:
            document = ET.parse(path)
        except ET.ParseError as error:
            invalid.append((path.relative_to(ROOT), str(error)))
            continue
        valid += 1
        root = document.getroot()
        lang = root if root.tag == "lang" else root.find("lang")
        if lang is None:
            continue
        if lang.find("common") is not None:
            coverage["common"] += 1
        dialog = lang.find("dialog")
        if dialog is not None and dialog.find("trophy") is not None:
            coverage["dialog/trophy"] += 1
        if dialog is not None and dialog.find("save_data") is not None:
            coverage["dialog/save_data"] += 1
        if lang.find("message") is not None:
            coverage["message"] += 1
        ime_languages = lang.find("settings/language/input_language/keyboards/ime_languages")
        if ime_languages is not None:
            coverage["IME language list"] += 1

print(f"Language XML files: {checked}; well-formed: {valid}; parse errors: {len(invalid)}")
for label, count in coverage.items():
    print(f"{label}: present in {count}/{valid} well-formed files")
if invalid:
    print("Existing malformed language resources (not modified by Phase 3):")
    for path, error in invalid:
        print(f"- {path}: {error}")
# Existing invalid assets are surfaced but do not fail the source-boundary audit.
# A strict mode lets CI choose to enforce resource well-formedness later.
if "--strict" in sys.argv and invalid:
    sys.exit(1)
