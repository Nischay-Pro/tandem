#!/usr/bin/env python3
"""Keep translations free of keys English no longer has."""

from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
RESOURCES = ROOT / "mobile/composeApp/src/commonMain/composeResources"
RESOURCE_ELEMENT = re.compile(
    r"\n?[ \t]*<(string|plurals)\b[^>]*\bname=\"(?P<name>[^\"]+)\"[^>]*?(?:/>|>.*?</\1>)",
    re.DOTALL,
)


def resource_names(text: str) -> list[str]:
    return [element.get("name") for element in ET.fromstring(text) if element.tag in ("string", "plurals")]


def orphans(source: set[str], locale: list[str]) -> list[str]:
    return [name for name in locale if name not in source]


def without(text: str, names: set[str]) -> str:
    return RESOURCE_ELEMENT.sub(lambda match: "" if match.group("name") in names else match.group(0), text)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fix", action="store_true", help="remove orphaned keys")
    args = parser.parse_args()

    source = set(resource_names((RESOURCES / "values/strings.xml").read_text(encoding="utf-8")))
    failures = []
    files = sorted(RESOURCES.glob("values-*/strings.xml"))
    for file in files:
        text = file.read_text(encoding="utf-8")
        names = resource_names(text)
        stale = orphans(source, names)
        if stale and args.fix:
            file.write_text(without(text, set(stale)), encoding="utf-8")
        elif stale:
            failures.append(f"{file.relative_to(ROOT)}: keys English no longer has: {', '.join(stale)}")

    if failures:
        for failure in failures:
            print(failure, file=sys.stderr)
        print("Run python3 scripts/check-translation-coverage.py --fix", file=sys.stderr)
        return 1
    print(f"translation-coverage: passed ({len(files)} translations)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
