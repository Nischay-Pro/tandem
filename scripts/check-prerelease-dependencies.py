#!/usr/bin/env python3
"""Fail when a declared dependency (version catalog, Gradle scripts, npm or pip) is a snapshot, alpha, beta, release candidate, dev or milestone version."""

from __future__ import annotations

import json
import re
import sys
import tomllib
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
VERSION_CATALOG = "mobile/gradle/libs.versions.toml"
GRADLE_WRAPPER = "mobile/gradle/wrapper/gradle-wrapper.properties"
PACKAGE_JSONS = ("package.json", "services/api/package.json", "website/package.json")
REQUIREMENTS = (".github/tools/apksigcopier/requirements.txt", "fdroid/tools/requirements.txt")
PACKAGE_SECTIONS = ("dependencies", "devDependencies", "optionalDependencies", "peerDependencies", "overrides")

# Pre-release versions Tandem needs for now, as "file: name version". Say why next to each entry and drop it once a
# stable release ships.
ALLOWED: frozenset[str] = frozenset({
    # No stable detekt supports Kotlin 2.4; remove once detekt 2.0.0 stable ships.
    "mobile/gradle/libs.versions.toml: detekt 2.0.0-alpha.8",
})

PRERELEASE_TOKEN = re.compile(
    r"(?i)^(?:snapshot|alpha\d*|beta\d*|rc\d*|cr\d*|dev\d*|m\d+|milestone\d*|eap\d*|preview\d*|pre\d*|canary\d*|nightly\d*)$"
)
PEP440_PRERELEASE = re.compile(r"(?i)\d(?:a|b|rc|c|\.?dev)\d*$")


def is_prerelease(version: str) -> bool:
    tokens = [token for token in re.split(r"[.\-+_~]", version.strip()) if token]
    return any(PRERELEASE_TOKEN.match(token) for token in tokens) or any(
        PEP440_PRERELEASE.search(token) for token in tokens
    )


def catalog_versions(text: str) -> list[tuple[str, str]]:
    catalog = tomllib.loads(text)
    found = [(name, value) for name, value in catalog.get("versions", {}).items() if isinstance(value, str)]
    for section in ("libraries", "plugins"):
        for name, entry in catalog.get(section, {}).items():
            if isinstance(entry, str):
                found.append((name, entry.rsplit(":", 1)[-1]))
            elif isinstance(entry.get("version"), str):
                found.append((name, entry["version"]))
    return found


def package_versions(text: str) -> list[tuple[str, str]]:
    package = json.loads(text)
    found = []
    for section in PACKAGE_SECTIONS:
        for name, version in package.get(section, {}).items():
            if isinstance(version, str):
                found.append((name, version))
    manager = package.get("packageManager")
    if isinstance(manager, str) and "@" in manager:
        name, version = manager.split("+", 1)[0].rsplit("@", 1)
        found.append((name, version))
    return found


def requirement_versions(text: str) -> list[tuple[str, str]]:
    return re.findall(r"(?m)^([A-Za-z0-9_.\-\[\]]+)==([^\s\\;]+)", text)


def gradle_script_versions(text: str) -> list[tuple[str, str]]:
    found = re.findall(r'"([A-Za-z0-9_.\-]+:[A-Za-z0-9_.\-]+):([^":@\s]+)(?:@\w+)?"', text)
    found += re.findall(r'id\(\s*"([^"]+)"\s*\)\s*version\s*\(?\s*"([^"]+)"', text)
    return found


def wrapper_versions(text: str) -> list[tuple[str, str]]:
    return re.findall(r"distributionUrl=.*/(gradle)-(.+)-(?:bin|all)\.zip", text)


def violations(root: Path = ROOT) -> list[str]:
    readers = [(VERSION_CATALOG, catalog_versions), (GRADLE_WRAPPER, wrapper_versions)]
    readers += [(str(path.relative_to(root)), gradle_script_versions) for path in sorted(root.glob("mobile/**/*.gradle.kts"))
                if "build" not in path.relative_to(root).parts[:-1]]
    readers += [(path, package_versions) for path in PACKAGE_JSONS]
    readers += [(path, requirement_versions) for path in REQUIREMENTS]
    found = []
    for path, read in readers:
        file = root / path
        if not file.exists():
            continue
        for name, version in read(file.read_text(encoding="utf-8")):
            entry = f"{path}: {name} {version}"
            if is_prerelease(version) and entry not in ALLOWED:
                found.append(entry)
    return found


def main() -> int:
    found = violations()
    if found:
        print("These dependencies use pre-release versions; pin a stable release instead:", file=sys.stderr)
        for line in found:
            print(f"  {line}", file=sys.stderr)
        return 1
    print("Every declared dependency uses a stable release.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
