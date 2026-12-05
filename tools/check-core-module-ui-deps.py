#!/usr/bin/env python3
"""Guard direct GUI/ImGui dependencies in guest system-module sources and target."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
SCAN_DIRS = [ROOT / "vita3k" / "modules"]
PATTERNS = {
    "GUI include": re.compile(r"^\s*#\s*include\s*[<\"](?:gui/|imgui\.h)", re.MULTILINE),
    "GUI symbol": re.compile(r"\b(?:GuiState|ImGui::|gui::)"),
}
violations = []
for directory in SCAN_DIRS:
    for path in sorted(directory.rglob("*")):
        if path.suffix not in {".h", ".hpp", ".c", ".cc", ".cpp", ".cxx"}:
            continue
        try:
            content = path.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            content = path.read_text(encoding="utf-8-sig", errors="replace")
        for label, pattern in PATTERNS.items():
            for match in pattern.finditer(content):
                line = content.count("\n", 0, match.start()) + 1
                violations.append(f"{path.relative_to(ROOT)}:{line}: {label}")

cmake = (ROOT / "vita3k" / "modules" / "CMakeLists.txt").read_text(encoding="utf-8")
if re.search(r"target_link_libraries\(modules[^\n]*\bgui\b", cmake):
    violations.append("vita3k/modules/CMakeLists.txt: modules target still links gui")

if violations:
    print("FAIL: GUI dependency detected in guest modules:")
    print("\n".join(violations))
    sys.exit(1)
print("PASS: no direct GUI/ImGui source references or direct gui target link in modules.")
print("NOTE: this guard does not resolve transitive CMake target dependencies.")
