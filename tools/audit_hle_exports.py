#!/usr/bin/env python3
"""Inventory Vita3K HLE EXPORT definitions and obvious implementation markers.

This is a source-review aid, not a semantic correctness checker. An export with no
UNIMPLEMENTED/STUBBED marker is classified as unclassified, never as proven complete.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any


_COMMENT_OR_LITERAL = re.compile(
    r'//[^\n]*'
    r'|/\*.*?\*/'
    r'|R"([A-Za-z0-9_]{0,16})\(.*?\)\1"'
    r'|"(?:\\.|[^"\\])*"'
    r"|'(?:\\.|[^'\\])*'",
    re.DOTALL,
)


def _blank_non_newlines(match: re.Match[str]) -> str:
    return "".join("\n" if char == "\n" else " " for char in match.group(0))


def strip_comments_and_literals(source: str) -> str:
    """Keep offsets/line numbers while excluding markers in comments and strings."""
    return _COMMENT_OR_LITERAL.sub(_blank_non_newlines, source)


def _matching_delimiter(text: str, start: int, opening: str, closing: str) -> int | None:
    depth = 0
    for index in range(start, len(text)):
        if text[index] == opening:
            depth += 1
        elif text[index] == closing:
            depth -= 1
            if depth == 0:
                return index
    return None


def _classify(body: str) -> str:
    if re.search(r"\bUNIMPLEMENTED\s*\(", body):
        return "unimplemented"
    if re.search(r"\bSTUBBED(?:_IF)?\s*\(", body):
        return "stubbed"
    if re.search(r"\bCALL_EXPORT\s*\(", body):
        return "forwarded"
    return "unclassified"


def scan_source(source: str, path: str = "") -> list[dict[str, Any]]:
    clean = strip_comments_and_literals(source)
    results: list[dict[str, Any]] = []
    search_at = 0

    while True:
        match = re.search(r"\bEXPORT\s*\(", clean[search_at:])
        if not match:
            break
        macro_start = search_at + match.start()
        open_paren = clean.find("(", macro_start)
        close_paren = _matching_delimiter(clean, open_paren, "(", ")")
        if close_paren is None:
            break

        signature = clean[open_paren + 1 : close_paren]
        name_match = re.match(r"\s*[^,]+,\s*([A-Za-z_][A-Za-z0-9_]*)", signature, re.DOTALL)
        function_name = name_match.group(1) if name_match else "<unknown>"

        cursor = close_paren + 1
        while cursor < len(clean) and clean[cursor].isspace():
            cursor += 1
        # Skip declarations/prototypes and malformed macro uses.
        if cursor >= len(clean) or clean[cursor] != "{":
            search_at = close_paren + 1
            continue

        close_brace = _matching_delimiter(clean, cursor, "{", "}")
        if close_brace is None:
            break

        body = clean[cursor + 1 : close_brace]
        line = clean.count("\n", 0, macro_start) + 1
        results.append(
            {
                "path": path,
                "line": line,
                "name": function_name,
                "status": _classify(body),
            }
        )
        search_at = close_brace + 1

    return results


def scan_tree(root: Path) -> list[dict[str, Any]]:
    exports: list[dict[str, Any]] = []
    for file_path in sorted(root.rglob("*.cpp")):
        try:
            source = file_path.read_text(encoding="utf-8", errors="replace")
        except OSError as error:
            print(f"warning: cannot read {file_path}: {error}", file=sys.stderr)
            continue
        exports.extend(scan_source(source, file_path.as_posix()))
    return exports


def markdown_report(exports: list[dict[str, Any]], root: Path) -> str:
    counts = Counter(item["status"] for item in exports)
    modules: dict[str, Counter[str]] = defaultdict(Counter)
    for item in exports:
        parts = Path(item["path"]).parts
        try:
            module_index = parts.index("modules")
            module = parts[module_index + 1] if module_index + 1 < len(parts) else "(unknown)"
        except ValueError:
            module = "(outside modules)"
        modules[module][item["status"]] += 1

    lines = [
        "# HLE Export Coverage Inventory",
        "",
        f"Scanned source root: `{root.as_posix()}`",
        f"Export definitions found: **{len(exports)}**",
        "",
        "> This is a lexical inventory, not proof of behavior. `unclassified` means no "
        "`UNIMPLEMENTED`, `STUBBED`, or `CALL_EXPORT` marker was found in the export body; "
        "it does not mean the implementation is complete or correct.",
        "",
        "## Summary",
        "",
        "| Marker classification | Count |",
        "|---|---:|",
    ]
    for status in ("unimplemented", "stubbed", "forwarded", "unclassified"):
        lines.append(f"| {status} | {counts[status]} |")

    lines += [
        "",
        "## Per-module counts",
        "",
        "| Module | Unimplemented | Stubbed | Forwarded | Unclassified | Total |",
        "|---|---:|---:|---:|---:|---:|",
    ]
    for module in sorted(modules):
        group = modules[module]
        values = [group[s] for s in ("unimplemented", "stubbed", "forwarded", "unclassified")]
        lines.append(f"| `{module}` | " + " | ".join(str(value) for value in values) + f" | {sum(values)} |")

    lines += ["", "## Export details", ""]
    for status in ("unimplemented", "stubbed", "forwarded", "unclassified"):
        items = [item for item in exports if item["status"] == status]
        lines += [f"### {status} ({len(items)})", ""]
        for item in items:
            lines.append(f"- `{item['name']}` — `{item['path']}:{item['line']}`")
        if not items:
            lines.append("- None found.")
        lines.append("")

    return "\n".join(lines)


def self_test() -> None:
    sample = r'''
        // EXPORT(int, fakeComment) { return UNIMPLEMENTED(); }
        EXPORT(int, sceMissing) { return UNIMPLEMENTED(); }
        EXPORT(int, sceStub) { STUBBED("not implemented"); return 0; }
        EXPORT(int, sceForward) { return CALL_EXPORT(sceTarget); }
        EXPORT(int, sceMaybe) { return 0; }
        EXPORT(int, sceText) { log("UNIMPLEMENTED() is text"); return 0; }
    '''
    found = scan_source(sample, "vita3k/modules/SceTest/SceTest.cpp")
    actual = [(item["name"], item["status"]) for item in found]
    expected = [
        ("sceMissing", "unimplemented"),
        ("sceStub", "stubbed"),
        ("sceForward", "forwarded"),
        ("sceMaybe", "unclassified"),
        ("sceText", "unclassified"),
    ]
    if actual != expected:
        raise AssertionError(f"HLE scanner self-test failed: {actual!r}")
    print("HLE export scanner self-test: PASS")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("vita3k/modules"))
    parser.add_argument("--format", choices=("markdown", "json"), default="markdown")
    parser.add_argument("--output", type=Path, help="write report to this file instead of stdout")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()

    if args.self_test:
        self_test()
        return 0

    if not args.root.is_dir():
        parser.error(f"source root does not exist: {args.root}")

    exports = scan_tree(args.root)
    report = (
        markdown_report(exports, args.root)
        if args.format == "markdown"
        else json.dumps(exports, indent=2, sort_keys=True) + "\n"
    )

    if args.output:
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(report, encoding="utf-8")
    else:
        sys.stdout.write(report)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
