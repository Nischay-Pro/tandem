#!/usr/bin/env python3
"""Prints file:line for every line a Kover XML report counts as not covered."""

import sys
import xml.etree.ElementTree as ElementTree


def main(path: str) -> int:
    root = ElementTree.parse(path).getroot()
    found = 0
    for package in root.iter("package"):
        for source in package.iter("sourcefile"):
            for line in source.iter("line"):
                if int(line.get("ci", "0")) == 0 and int(line.get("mi", "0")) > 0:
                    name = f"{package.get('name')}/{source.get('name')}"
                    print(f"{name}:{line.get('nr')}")
                    found += 1
    print(f"{found} uncovered lines")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
