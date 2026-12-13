#!/usr/bin/env python3
"""Require macOS jobs that build the app to use the merchant icon pack generated on Linux."""

from __future__ import annotations

import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
ICON_PACK_PATH = "mobile/composeApp/build/generated/thesvg-icon-pack/composeResources"
MACOS_RUNNER = re.compile(r"^\s*runs-on:\s*['\"]?(?:xcode|macos)-", re.MULTILINE)
BUILDS_APP = re.compile(r"gradlew|scripts/build-ios-[\w-]*\.sh|\bxcodebuild\b")
PREGENERATED = re.compile(r"^\s*TANDEM_PREGENERATED_ICON_PACK:\s*['\"]true['\"]\s*$", re.MULTILINE)
STEP = re.compile(r"^\s*- (?=\S)", re.MULTILINE)
DOWNLOAD = re.compile(r"\buses:\s*actions/download-artifact@")
DOWNLOAD_PATH = re.compile(rf"^\s*path:\s*['\"]?{re.escape(ICON_PACK_PATH)}/?['\"]?\s*$", re.MULTILINE)


def jobs(text: str) -> dict[str, str]:
    lines = [line for line in text.splitlines() if not line.lstrip().startswith("#")]
    found: dict[str, list[str]] = {}
    inside = False
    current = None
    for line in lines:
        if re.match(r"^\S", line):
            inside = line.rstrip() == "jobs:"
            current = None
            continue
        if not inside:
            continue
        name = re.match(r"^  ([\w-]+):\s*$", line)
        if name:
            current = name.group(1)
            found[current] = []
        elif current is not None:
            found[current].append(line)
    return {name: "\n".join(body) for name, body in found.items()}


def problems(path: Path, text: str) -> list[str]:
    errors = []
    for name, body in jobs(text).items():
        if not MACOS_RUNNER.search(body) or not BUILDS_APP.search(body):
            continue
        if not PREGENERATED.search(body):
            errors.append(f'{path}: job {name} builds the app on macOS without TANDEM_PREGENERATED_ICON_PACK: "true"')
        steps = STEP.split(body)
        if not any(DOWNLOAD.search(step) and DOWNLOAD_PATH.search(step) for step in steps):
            errors.append(f"{path}: job {name} builds the app on macOS without downloading the icon pack into {ICON_PACK_PATH}")
    return errors


def main(argv: list[str]) -> int:
    paths = [Path(arg) for arg in argv] or sorted((ROOT / ".github" / "workflows").glob("*.yml"))
    errors = [error for path in paths for error in problems(path, path.read_text(encoding="utf-8"))]
    for error in errors:
        print(f"::error::{error}. Generate it on Linux as ci.yml's merchant_icon_pack job does.")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
