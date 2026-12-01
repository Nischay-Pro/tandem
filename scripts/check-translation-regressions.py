#!/usr/bin/env python3
"""Fail when a change drops a translation or turns it back into the English text."""

from __future__ import annotations

import argparse
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
RESOURCES = "mobile/composeApp/src/commonMain/composeResources"

Strings = dict[str, object]


def parse(text: str | None) -> Strings:
    if not text:
        return {}
    strings: Strings = {}
    for element in ET.fromstring(text):
        name = element.get("name")
        if element.tag == "string":
            strings[name] = "".join(element.itertext())
        elif element.tag == "plurals":
            strings[name] = tuple((item.get("quantity"), "".join(item.itertext())) for item in element)
    return strings


def regressions(base_source: Strings, base_locale: Strings, head_source: Strings, head_locale: Strings) -> list[str]:
    """Translated strings whose English is unchanged but whose translation was dropped or became English."""
    found = []
    for name, translated in base_locale.items():
        english = base_source.get(name)
        if translated == english or name not in head_source or head_source[name] != english:
            continue
        if name not in head_locale:
            found.append(f"{name}: translation dropped")
        elif head_locale[name] == english:
            found.append(f"{name}: translation replaced by the English text")
    return found


def base_file(ref: str, path: str) -> str | None:
    result = subprocess.run(["git", "show", f"{ref}:{path}"], cwd=ROOT, capture_output=True, text=True)
    return result.stdout if result.returncode == 0 else None


def head_file(path: str) -> str | None:
    file = ROOT / path
    return file.read_text(encoding="utf-8") if file.exists() else None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="origin/main", help="git ref to compare against")
    args = parser.parse_args()

    source_path = f"{RESOURCES}/values/strings.xml"
    base_source = parse(base_file(args.base, source_path))
    head_source = parse(head_file(source_path))
    failures = []
    for locale in sorted((ROOT / RESOURCES).glob("values-*/strings.xml")):
        path = locale.relative_to(ROOT).as_posix()
        for problem in regressions(base_source, parse(base_file(args.base, path)), head_source, parse(head_file(path))):
            failures.append(f"{path}: {problem}")
    if failures:
        print("Translations lost compared with " + args.base + ":", file=sys.stderr)
        for failure in failures:
            print(f"  {failure}", file=sys.stderr)
        return 1
    print(f"translation-regressions: passed (compared with {args.base})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
