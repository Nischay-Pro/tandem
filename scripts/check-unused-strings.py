#!/usr/bin/env python3
"""Fail when a mobile string resource is never referenced from code or another resource."""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
KINDS = {"string": "string", "plurals": "plurals", "string-array": "array"}
COMPOSE_REFERENCE = re.compile(r"\bRes\.(string|plurals|array)\.(\w+)")
ANDROID_REFERENCE = re.compile(r"\bR\.(string|plurals|array)\.(\w+)|@(string|plurals|array)/(\w+)")
SOURCE_SUFFIXES = (".kt", ".kts", ".xml", ".swift")
RESOURCE_ELEMENT = re.compile(
    r"\n?[ \t]*<(string|plurals|string-array)\b[^>]*\bname=\"(?P<name>[^\"]+)\"[^>]*?(?:/>|>.*?</\1>)",
    re.DOTALL,
)


@dataclass(frozen=True)
class Catalog:
    """English strings, where code that can use them lives, and how that code names them."""

    directory: str
    scope: str
    reference: re.Pattern[str]

    @property
    def base(self) -> str:
        return f"{self.directory}/values/strings.xml"

    def files(self, root: Path) -> list[Path]:
        return [root / self.base, *sorted(root.glob(f"{self.directory}/values-*/strings.xml"))]


CATALOGS = (
    Catalog("mobile/composeApp/src/commonMain/composeResources", "mobile", COMPOSE_REFERENCE),
    Catalog("mobile/androidApp/src/main/res", "mobile/androidApp", ANDROID_REFERENCE),
    Catalog("mobile/wearApp/src/main/res", "mobile/wearApp", ANDROID_REFERENCE),
)


def resources(text: str) -> list[tuple[str, str]]:
    return [(KINDS[element.tag], element.get("name")) for element in ET.fromstring(text) if element.tag in KINDS]


def references(text: str, pattern: re.Pattern[str]) -> set[tuple[str, str]]:
    found = set()
    for match in pattern.finditer(text):
        groups = [group for group in match.groups() if group]
        found.add((groups[0], groups[1]))
    return found


def tracked_sources(root: Path, scope: str) -> list[Path]:
    listing = subprocess.run(["git", "ls-files", "-z", "--", scope], cwd=root, capture_output=True, text=True, check=True)
    return [root / name for name in listing.stdout.split("\0") if name.endswith(SOURCE_SUFFIXES)]


def unused(root: Path = ROOT, catalogs: tuple[Catalog, ...] = CATALOGS) -> dict[Catalog, list[str]]:
    found = {}
    for catalog in catalogs:
        base = root / catalog.base
        if not base.exists():
            continue
        catalog_files = {path.resolve() for path in catalog.files(root)}
        used: set[tuple[str, str]] = set()
        for path in tracked_sources(root, catalog.scope):
            if path.resolve() not in catalog_files and path.is_file():
                used |= references(path.read_text(encoding="utf-8", errors="replace"), catalog.reference)
        names = [name for kind, name in resources(base.read_text(encoding="utf-8")) if (kind, name) not in used]
        if names:
            found[catalog] = names
    return found


def without(text: str, names: set[str]) -> str:
    return RESOURCE_ELEMENT.sub(lambda match: "" if match.group("name") in names else match.group(0), text)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fix", action="store_true", help="remove unused strings from English and every translation")
    args = parser.parse_args()

    found = unused()
    if found and args.fix:
        for catalog, names in found.items():
            for path in catalog.files(ROOT):
                path.write_text(without(path.read_text(encoding="utf-8"), set(names)), encoding="utf-8")
        return 0
    if found:
        for catalog, names in found.items():
            print(f"{catalog.base}: strings nothing uses: {', '.join(names)}", file=sys.stderr)
        print("Remove them, or run python3 scripts/check-unused-strings.py --fix", file=sys.stderr)
        return 1
    print("unused-strings: passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
