#!/usr/bin/env python3
"""Fail when App Intents metadata shows the word "apple", which App Store Connect rejects with ITMS-90626.

Usage: check-app-intents-metadata.py <.app, .appex, .xcarchive or .ipa>
"""

from __future__ import annotations

import json
import plistlib
import re
import sys
import zipfile
from pathlib import Path


METADATA_DIR = "Metadata.appintents"
IDENTIFIER_KEY = re.compile(
    r"identifier|mangled|typename|^name$|systemimagename|systemprotocol|typespecificmetadata|tablename|bundleurl"
    r"|version|introduced|deprecated|obsoleted",
    re.IGNORECASE,
)
REVERSE_DNS = re.compile(r"^[A-Za-z0-9_-]+(\.[A-Za-z0-9_-]+){2,}$")
APPLE = re.compile("apple", re.IGNORECASE)


def parse(name: str, data: bytes) -> object | None:
    try:
        return json.loads(data)
    except ValueError:
        pass
    try:
        return plistlib.loads(data)
    except Exception:
        if name.endswith(".actionsdata"):
            raise SystemExit(f"{name} is neither JSON nor a property list, so its intents can't be checked.")
        print(f"Skipped {name}: neither JSON nor a property list.", file=sys.stderr)
        return None


def readable_strings(node: object, path: str, identifier: bool = False):
    if isinstance(node, dict):
        for key, value in node.items():
            yield from readable_strings(value, f"{path}.{key}", identifier or bool(IDENTIFIER_KEY.search(str(key))))
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from readable_strings(value, f"{path}[{index}]", identifier)
    elif isinstance(node, str) and not identifier and not REVERSE_DNS.match(node):
        yield path, node


def metadata_files(bundle: Path):
    if bundle.is_file() and zipfile.is_zipfile(bundle):
        with zipfile.ZipFile(bundle) as archive:
            for info in archive.infolist():
                if f"/{METADATA_DIR}/" in f"/{info.filename}" and not info.is_dir():
                    yield info.filename, archive.read(info)
    elif bundle.is_dir():
        for directory in sorted(bundle.rglob(METADATA_DIR)):
            for file in sorted(directory.rglob("*")):
                if file.is_file():
                    yield str(file), file.read_bytes()
    else:
        raise SystemExit(f"{bundle} is not an app bundle, archive or IPA.")


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        raise SystemExit(__doc__.strip().splitlines()[-1])
    bundle = Path(argv[1])
    actions_files = 0
    problems = []
    for name, data in metadata_files(bundle):
        if name.endswith(".actionsdata"):
            actions_files += 1
        document = parse(name, data)
        for path, value in readable_strings(document, ""):
            if APPLE.search(value):
                problems.append(f"{name}: {path or '<root>'} = {value!r}")
    if actions_files == 0:
        raise SystemExit(f"No {METADATA_DIR}/extract.actionsdata under {bundle}; the intents metadata path is wrong.")
    if problems:
        print(
            'App Intents metadata contains "apple", which App Store Connect rejects (ITMS-90626):',
            *problems,
            sep="\n  ",
            file=sys.stderr,
        )
        return 1
    print(f"Checked {actions_files} App Intents metadata file(s) in {bundle}: no \"apple\".")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
