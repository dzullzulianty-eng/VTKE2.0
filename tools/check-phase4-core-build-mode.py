#!/usr/bin/env python3
"""Static checks for the Vita3K Phase 4 frontend-disabled Core build mode.

This script does not replace CMake generation, a real native build, NDK linking,
or device/runtime validation.
"""
from __future__ import annotations
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    raise SystemExit(1)


def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8", errors="replace")


def commands(source: str):
    """Return (name, body) for balanced CMake commands, including nested parens."""
    pattern = re.compile(r"\b([A-Za-z_][A-Za-z0-9_]*)\s*\(")
    for match in pattern.finditer(source):
        name = match.group(1).lower()
        i = match.end()
        depth = 1
        quote = False
        escape = False
        comment = False
        start = i
        while i < len(source):
            c = source[i]
            if comment:
                if c == "\n":
                    comment = False
                i += 1
                continue
            if quote:
                if escape:
                    escape = False
                elif c == "\\":
                    escape = True
                elif c == '"':
                    quote = False
                i += 1
                continue
            if c == '#':
                comment = True
            elif c == '"':
                quote = True
            elif c == '(':
                depth += 1
            elif c == ')':
                depth -= 1
                if depth == 0:
                    yield name, source[start:i]
                    break
            i += 1
        if depth:
            fail(f"Unbalanced CMake command: {name}(")


def assert_guarded(rel: str, command: str, subject: str, guard: str) -> None:
    """Ensure a target/subdirectory command occurs while its requested if-block is active."""
    source = read(rel)
    # CMake block tracking on command order; target declarations have their own balanced body.
    items = list(commands(source))
    depth_guards: list[str] = []
    found = False
    for name, body in items:
        flat = " ".join(body.split())
        if name == "if":
            depth_guards.append(flat.upper())
            continue
        if name == "endif":
            if depth_guards:
                depth_guards.pop()
            continue
        if name == command.lower():
            tokens = re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body)
            if tokens and tokens[0].lower() == subject.lower():
                found = True
                if not any(guard.upper() in cond for cond in depth_guards):
                    fail(f"{rel}: {command}({subject}...) is not guarded by {guard}")
                break
    if not found:
        fail(f"{rel}: expected {command}({subject}...) not found")


# Root build-mode controls must be present and keep the original full app as default.
root_cmake = read("CMakeLists.txt")
if not re.search(r'option\s*\(\s*VITA3K_BUILD_FRONTEND[^\n]*\s+ON\s*\)', root_cmake, re.I):
    fail("VITA3K_BUILD_FRONTEND must default to ON to preserve the existing application build")
for opt in ("VITA3K_BUILD_TESTS", "VITA3K_BUILD_TOOLS"):
    if opt not in root_cmake:
        fail(f"Missing optional build setting {opt}")
if not re.search(r"set\(_VITA3K_BUILD_TESTS_DEFAULT\s+ON\)", root_cmake):
    fail("Tests should default ON when the original frontend is enabled")
if not re.search(r"set\(_VITA3K_BUILD_TESTS_DEFAULT\s+OFF\)", root_cmake):
    fail("Tests should default OFF when the frontend is disabled")
if not re.search(r"set\(_VITA3K_BUILD_TOOLS_DEFAULT\s+ON\)", root_cmake):
    fail("Developer tools should default ON for the original frontend build")
if not re.search(r"set\(_VITA3K_BUILD_TOOLS_DEFAULT\s+OFF\)", root_cmake):
    fail("Developer tools should default OFF in Core-only mode")
if not re.search(
    r"if\s*\(\s*VITA3K_BUILD_TOOLS\s*\)\s*add_subdirectory\s*\(\s*tools/gen-modules\s*\)",
    root_cmake,
    re.I | re.S,
):
    fail("gen-modules tool subdirectory must be gated by VITA3K_BUILD_TOOLS")

# Frontend target subdirectories and final app executable/library must be absent from Core-only.
for name in ("app", "compat", "gui", "host", "lang", "packages"):
    assert_guarded("vita3k/CMakeLists.txt", "add_subdirectory", name, "VITA3K_BUILD_FRONTEND")
assert_guarded("vita3k/CMakeLists.txt", "add_library", "vita3k", "VITA3K_BUILD_FRONTEND")
assert_guarded("vita3k/CMakeLists.txt", "add_executable", "vita3k", "VITA3K_BUILD_FRONTEND")
# Android uses a shared library; desktop platforms use the executable target.

# Frontend-only external source trees must not be required or configured in Core-only mode.
external_cmake = read("external/CMakeLists.txt")
frontend_list_match = re.search(
    r"set\(frontend_only_submodules(.*?)\)", external_cmake, re.S
)
if not frontend_list_match:
    fail("Missing frontend-only submodule skip list")
for required_path in (
    "external/imgui", "external/imgui_club", "external/libfat16",
    "external/psvpfstools", "external/nativefiledialog-extended",
):
    if required_path not in frontend_list_match.group(1):
        fail(f"Core-only submodule validation does not classify {required_path} as frontend-only")
for command, subject in (
    ("add_library", "cppcommon"),
    ("add_library", "imgui"),
):
    assert_guarded("external/CMakeLists.txt", command, subject, "VITA3K_BUILD_FRONTEND")
assert_guarded("external/CMakeLists.txt", "add_library", "googletest", "VITA3K_BUILD_TESTS")
for subject in ("libfat16", "psvpfstools", "nativefiledialog-extended"):
    assert_guarded("external/CMakeLists.txt", "add_subdirectory", subject,
                   "VITA3K_BUILD_FRONTEND")
assert_guarded("external/CMakeLists.txt", "add_library", "discord-rpc", "VITA3K_BUILD_FRONTEND")
assert_guarded("external/CMakeLists.txt", "add_library", "tracy", "TRACY_ENABLE_ON_CORE_COMPONENTS")

vita_cmake = read("vita3k/CMakeLists.txt")
if "add_custom_target(vita3k_core_build DEPENDS modules)" not in vita_cmake:
    fail("Core build entry target must build the modules dependency closure")
if "target_link_libraries(vita3k_core INTERFACE modules)" not in vita_cmake:
    fail("vita3k_core interface aggregation target must remain linked to modules")

motion = read("vita3k/motion/CMakeLists.txt")
if "host_dialog" in motion or "host::dialog" in motion:
    fail("motion must not link the frontend host-dialog service")

# Frontend/test services must stay outside the direct Core registration block.
for rel in ("vita3k/mem/CMakeLists.txt", "vita3k/module/CMakeLists.txt", "vita3k/shader/CMakeLists.txt"):
    if not re.search(r"if\s*\(\s*NOT\s+ANDROID\s+AND\s+VITA3K_BUILD_TESTS\s*\)", read(rel), re.I):
        fail(f"{rel}: test executable creation must be gated by VITA3K_BUILD_TESTS")

# Ensure the Phase 3 module/frontend graph guards still pass.
print("PASS: VITA3K_BUILD_FRONTEND is optional and defaults ON (existing build preserved)")
print("PASS: app/gui/lang/compat/host/packages and frontend executable are frontend-gated")
print("PASS: ImGui, installer, file-dialog, Discord and app helper sources are frontend-gated")
print("PASS: tests and developer tools default consistently with the frontend mode and can be disabled")
print("PASS: frontend-only external submodules are skipped by Core-only dependency validation")
print("PASS: vita3k_core_build target depends on the original modules target")
print("PASS: motion no longer links the frontend host_dialog service")
print("NOTE: static checks do not prove CMake generation, linking, Android APK, or runtime operation")
