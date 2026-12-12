#!/usr/bin/env python3
"""Read Conventional Commit PR titles: pick a PR's type label, or turn titles into plain sentences in release notes.

usage: conventional-title.py label TITLE   prints the type label for a PR title
       conventional-title.py labels        prints every type label, one per line
       conventional-title.py notes         rewrites GitHub's generated release notes from stdin to stdout
"""

from __future__ import annotations

import re
import sys


TITLE = re.compile(r"^(?P<type>[a-z][a-z0-9-]*)(?:\((?P<scope>[^)]*)\))?!?: (?P<subject>\S.*)$")
NOTE_LINE = re.compile(r"^(?P<bullet>\* )(?P<title>.+?)(?P<tail> by @\S+ in https://\S+)$")
TYPE_LABELS = {"feat": "enhancement", "fix": "bug", "perf": "performance", "security": "security"}
INTERNAL = "internal"
LABELS = ("enhancement", "bug", "performance", "security", INTERNAL)


def type_label(title: str) -> str | None:
    match = TITLE.match(title.strip())
    if not match:
        return None
    if "security" in (match["scope"] or "").split("/") or match["type"] == "security":
        return "security"
    return TYPE_LABELS.get(match["type"], INTERNAL)


def sentence(title: str) -> str:
    match = TITLE.match(title.strip())
    subject = match["subject"] if match else title.strip()
    return subject[:1].upper() + subject[1:]


def rewrite_notes(text: str) -> str:
    lines = []
    for line in text.splitlines():
        match = NOTE_LINE.match(line)
        lines.append(f"{match['bullet']}{sentence(match['title'])}{match['tail']}" if match else line)
    return "\n".join(lines) + ("\n" if text.endswith("\n") else "")


def main(argv: list[str]) -> int:
    if len(argv) == 3 and argv[1] == "label":
        label = type_label(argv[2])
        if label:
            print(label)
        return 0
    if len(argv) == 2 and argv[1] == "labels":
        print("\n".join(LABELS))
        return 0
    if len(argv) == 2 and argv[1] == "notes":
        sys.stdout.write(rewrite_notes(sys.stdin.read()))
        return 0
    print(__doc__.strip(), file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
