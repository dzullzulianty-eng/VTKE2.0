#!/usr/bin/env python3
"""Static guard for the Phase 3 guest-system / host-frontend boundary.

This resolves local CMake target_link_libraries reachability from source
CMakeLists.txt. It is intentionally not a substitute for CMake configure,
link, Android NDK build, or runtime validation.
"""
from __future__ import annotations
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VITA = ROOT / "vita3k"


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    sys.exit(1)


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8", errors="replace")


def expect_absent(path: Path, pattern: str, label: str) -> None:
    files = [path] if path.is_file() else sorted(p for p in path.rglob("*") if p.is_file())
    for file_path in files:
        if re.search(pattern, read_text(file_path), re.IGNORECASE):
            fail(f"{label}: forbidden reference found in {file_path.relative_to(ROOT)}")


def cmake_commands(source: str, command_name: str):
    """Yield balanced CMake command bodies, respecting strings and comments."""
    pattern = re.compile(r"\b" + re.escape(command_name) + r"\s*\(", re.IGNORECASE)
    for match in pattern.finditer(source):
        index = match.end()
        depth = 1
        in_quote = False
        escaped = False
        in_comment = False
        start = index
        while index < len(source):
            char = source[index]
            if in_comment:
                if char == "\n":
                    in_comment = False
                index += 1
                continue
            if in_quote:
                if escaped:
                    escaped = False
                elif char == "\\":
                    escaped = True
                elif char == '"':
                    in_quote = False
                index += 1
                continue
            if char == '#':
                in_comment = True
            elif char == '"':
                in_quote = True
            elif char == '(':
                depth += 1
            elif char == ')':
                depth -= 1
                if depth == 0:
                    yield source[start:index]
                    break
            index += 1
        if depth != 0:
            fail(f"unbalanced {command_name}(...) command in CMake source")


# Guest state must not expose frontend translation or ImGui presentation types.
expect_absent(VITA / "dialog/include/dialog/state.h", r"#\s*include\s*[<\"]lang/state\.h[>\"]", "dialog state must not include frontend lang")
expect_absent(VITA / "ime/include/ime/state.h", r"#\s*include\s*[<\"]lang/state\.h[>\"]", "IME state must not include frontend lang")
expect_absent(VITA / "dialog/include/dialog/state.h", r"ImTextureID|imgui\.h", "dialog state must not expose ImGui texture types")
expect_absent(VITA / "compat/include/compat", r"ImTextureID|ImVec4|imgui\.h|gui/state\.h|GuiState", "compatibility backend must not expose GUI types")
expect_absent(VITA / "guest_lang", r"#\s*include\s*[<\"]gui/|imgui|GuiState|struct\s+LangState", "guest_lang must not depend on frontend types")
expect_absent(VITA / "lang", r"#\s*include\s*[<\"]gui/|imgui|GuiState", "language data service must not include GUI types")
if '#include <ime/language.h>' not in read_text(VITA / "guest_lang/include/guest_lang/state.h"):
    fail("guest language state must use the lightweight IME language identifier header")
expect_absent(VITA / "guest_lang/include/guest_lang/state.h", r"#\s*include\s*[<\"](?:ime/types|mem/)", "guest language state must not pull full IME/memory ABI headers")
if '../ime/include' not in read_text(VITA / "guest_lang/CMakeLists.txt"):
    fail("guest_lang target must publish the lightweight IME language header include path")
if '#include <ime/language.h>' not in read_text(VITA / "ime/include/ime/types.h"):
    fail("IME ABI types must retain the extracted SceImeLanguage definition")

# Parse local CMake target declarations and link edges from complete command bodies.
local_targets: set[str] = set()
link_edges: dict[str, set[str]] = {}
for cmake_file in VITA.rglob("CMakeLists.txt"):
    source = read_text(cmake_file)
    for command in ("add_library", "add_executable"):
        for body in cmake_commands(source, command):
            tokens = re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body)
            if tokens and "::" not in tokens[0]:
                local_targets.add(tokens[0])
    for body in cmake_commands(source, "target_link_libraries"):
        tokens = re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body)
        if not tokens:
            continue
        owner, *dependencies = tokens
        ignored = {"PUBLIC", "PRIVATE", "INTERFACE", "debug", "optimized", "general"}
        link_edges.setdefault(owner, set()).update(
            dependency for dependency in dependencies
            if dependency not in ignored and "::" not in dependency
        )


def closure(start: str, blocked: set[str]) -> set[str]:
    if start not in local_targets:
        fail(f"expected local CMake target '{start}' was not declared")
    seen: set[str] = set()
    stack = [start]
    while stack:
        node = stack.pop()
        if node in seen:
            continue
        seen.add(node)
        if node in blocked:
            fail(f"target '{start}' reaches forbidden frontend target '{node}' through local CMake link closure")
        for dependency in link_edges.get(node, ()):
            if dependency in local_targets and dependency not in seen:
                stack.append(dependency)
    return seen


# Guest system modules must not link the desktop/Android frontend orchestration.
module_closure = closure("modules", {"gui", "app", "lang", "host_dialog", "packages"})
required_core_targets = {
    "cpu", "kernel", "mem", "renderer", "gxm", "glutil", "vkutil", "shader",
    "audio", "codec", "ngs", "module", "modules", "emuenv", "guest_lang", "sfo",
    "ctrl", "display", "io", "util", "config", "threads", "touch", "motion",
    "net", "np", "regmgr", "nids", "rtc", "http", "gdbstub", "features", "dialog", "ime",
}
missing_core = sorted(required_core_targets - module_closure)
if missing_core:
    fail("guest module link closure lost expected runtime targets: " + ", ".join(missing_core))

# The host-neutral aggregate and reusable runtime services must stay independent.
core_closure = closure("vita3k_core", {"gui", "app", "lang", "compat", "host_dialog", "packages"})
missing_from_core = sorted(required_core_targets - core_closure)
if missing_from_core:
    fail("vita3k_core aggregate is missing expected runtime targets: " + ", ".join(missing_from_core))
for target in ("compat", "emuenv", "dialog", "ime", "guest_lang"):
    closure(target, {"gui", "app", "lang"})
# 'lang' is frontend-oriented localization, but it must not depend back on gui/app.
closure("lang", {"gui", "app"})

# Contract checks guard against accidental reintroduction of dependency edges.
for file_name in ("dialog/CMakeLists.txt", "ime/CMakeLists.txt", "emuenv/CMakeLists.txt", "compat/CMakeLists.txt", "lang/CMakeLists.txt"):
    path = VITA / file_name
    for body in cmake_commands(read_text(path), "target_link_libraries"):
        tokens = set(re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body))
        if tokens & {"gui", "app"}:
            fail(f"{file_name} still directly links gui/app")
for body in cmake_commands(read_text(VITA / "dialog/CMakeLists.txt"), "target_link_libraries"):
    if "lang" in re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body):
        fail("dialog target still directly links frontend lang")
for body in cmake_commands(read_text(VITA / "emuenv/CMakeLists.txt"), "target_link_libraries"):
    if "lang" in re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body):
        fail("emuenv target still directly links frontend lang")

if "packages" in module_closure or "host_dialog" in module_closure:
    fail("guest modules still pull package installer or host file-dialog services")
expect_absent(VITA / "modules", r"#\s*include\s*[<\"]packages/functions\.h[>\"]", "guest modules must not include package installer API")
sfo_cmake = read_text(VITA / "sfo/CMakeLists.txt")
if "../packages/src/sfo.cpp" not in sfo_cmake:
    fail("SFO runtime target must compile the existing parser source")
for body in cmake_commands(sfo_cmake, "target_link_libraries"):
    tokens = set(re.findall(r"[A-Za-z_][A-Za-z0-9_.:+-]*", body))
    if tokens & {"packages", "host_dialog"}:
        fail("SFO runtime target must not link package-installer or host-dialog services")

print(f"PASS: modules link closure retains {len(module_closure)} local targets, including CPU/GPU/OpenGL/Vulkan/shader/audio/kernel/memory")
print(f"PASS: vita3k_core aggregate retains {len(core_closure)} local targets and excludes gui/app/lang/compat/packages/host_dialog")
print("PASS: modules link closure does not reach gui/app/lang/packages/host_dialog")
print("PASS: compat, emuenv, dialog, ime, guest_lang, and SFO runtime targets remain frontend-independent")
print("PASS: frontend localization lang does not link back into gui/app")
print("PASS: guest dialog/IME state headers and guest_lang expose no ImGui or full IME/memory ABI types")
print("PASS: compatibility state/service contains no GuiState or ImGui presentation types")
print("NOTE: static checks do not replace full configure/build/Android runtime validation")
