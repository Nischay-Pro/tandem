#!/usr/bin/env python3
"""Fail when a production npm package's licence isn't compatible with Tandem's AGPL-3.0-or-later.

Reads `pnpm licenses list --prod --json --recursive` from standard input or the file given.
"""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path


# SPDX identifiers whose terms allow the code to be combined with and distributed under the AGPL-3.0-or-later.
COMPATIBLE = frozenset({
    "0BSD",
    "AGPL-3.0-only",
    "AGPL-3.0-or-later",
    "Apache-2.0",
    "Artistic-2.0",
    "BlueOak-1.0.0",
    "BSD-2-Clause",
    "BSD-3-Clause",
    "BSL-1.0",
    "CC-BY-3.0",
    "CC-BY-4.0",
    "CC0-1.0",
    "GPL-3.0-only",
    "GPL-3.0-or-later",
    "ISC",
    "LGPL-2.1-or-later",
    "LGPL-3.0-only",
    "LGPL-3.0-or-later",
    "MIT",
    "MIT-0",
    "MPL-2.0",
    "Python-2.0",
    "Unicode-3.0",
    "Unicode-DFS-2016",
    "Unlicense",
    "WTFPL",
    "X11",
    "Zlib",
})
LICENSE_FILE = re.compile(r"(?i)^(licen[cs]e|copying)(\.(md|txt))?$")
TOKEN = re.compile(r"\(|\)|[^\s()]+")


def allowed(expression: str) -> bool:
    """Evaluates an SPDX expression: OR needs one compatible side, AND and WITH need every licence compatible."""
    tokens = TOKEN.findall(expression)
    position = 0

    def parse_or() -> bool:
        nonlocal position
        result = parse_and()
        while position < len(tokens) and tokens[position].upper() == "OR":
            position += 1
            result = parse_and() or result
        return result

    def parse_and() -> bool:
        nonlocal position
        result = parse_term()
        while position < len(tokens) and tokens[position].upper() == "AND":
            position += 1
            result = parse_term() and result
        return result

    def parse_term() -> bool:
        nonlocal position
        if position >= len(tokens):
            raise ValueError(expression)
        token = tokens[position]
        position += 1
        if token == "(":
            result = parse_or()
            if position >= len(tokens) or tokens[position] != ")":
                raise ValueError(expression)
            position += 1
            return result
        if position < len(tokens) and tokens[position].upper() == "WITH":
            position += 2
        return token.removesuffix("+") in COMPATIBLE or (token.endswith("+") and f"{token[:-1]}-or-later" in COMPATIBLE)

    try:
        result = parse_or()
    except ValueError:
        return False
    return result and position == len(tokens)


def license_from_file(paths: list[str]) -> str | None:
    """Names the licence of a package without a licence field from its licence file, when the text is unambiguous."""
    for path in paths:
        directory = Path(path)
        if not directory.is_dir():
            continue
        for file in directory.iterdir():
            if LICENSE_FILE.match(file.name):
                text = " ".join(file.read_text(encoding="utf-8", errors="replace").split())
                if "Permission is hereby granted, free of charge" in text and "WITHOUT WARRANTY OF ANY KIND" in text:
                    return "MIT"
    return None


def violations(report: dict[str, list[dict[str, object]]]) -> list[str]:
    found = []
    for license_name, packages in sorted(report.items()):
        for package in packages:
            expression = license_name
            if not allowed(expression):
                expression = license_from_file([str(path) for path in package.get("paths", [])]) or license_name
            if not allowed(expression):
                versions = ", ".join(str(version) for version in package.get("versions", []))
                found.append(f"{package.get('name')} {versions}: {license_name}")
    return found


def main() -> int:
    source = open(sys.argv[1], encoding="utf-8") if len(sys.argv) > 1 else sys.stdin
    with source:
        report = json.load(source)
    found = violations(report)
    if found:
        print("These packages use a licence that isn't compatible with the AGPL-3.0-or-later:", file=sys.stderr)
        for line in found:
            print(f"  {line}", file=sys.stderr)
        return 1
    print(f"licenses: passed ({sum(len(packages) for packages in report.values())} packages)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
