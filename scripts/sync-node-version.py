#!/usr/bin/env python3
"""Sync the pinned Node.js version and Docker image digest from services/api/Dockerfile to the rest of the repo."""

from __future__ import annotations

import argparse
from pathlib import Path
import re
import sys

DOCKERFILE_FROM_RE = re.compile(
    r"^FROM\s+(node:(\d+\.\d+\.\d+)-[^\s@]+@sha256:[0-9a-f]{64})(?:\s+AS\s+\S+)?\s*$",
    re.MULTILINE,
)

TARGETS: tuple[tuple[str, re.Pattern[str], str], ...] = (
    (".node-version", re.compile(r"^\d+\.\d+\.\d+$", re.MULTILINE), "version"),
    ("mise.toml", re.compile(r'^(node\s*=\s*")\d+\.\d+\.\d+(")$', re.MULTILINE), "wrapped_version"),
    ("docs/develop/toolchain.md", re.compile(r"^(- Node\.js )\d+\.\d+\.\d+$", re.MULTILINE), "prefixed_version"),
    (
        "scripts/test-actual-compatibility.sh",
        re.compile(r'^(node_image=")node:\d+\.\d+\.\d+-[^\s@"]+@sha256:[0-9a-f]{64}(")$', re.MULTILINE),
        "wrapped_image",
    ),
    (
        "scripts/test-dockerignore-secrets.sh",
        re.compile(r"^(FROM )node:\d+\.\d+\.\d+-[^\s@]+@sha256:[0-9a-f]{64}$", re.MULTILINE),
        "prefixed_image",
    ),
)


def extract_dockerfile_node(repo_root: Path) -> tuple[str, str]:
    dockerfile = (repo_root / "services/api/Dockerfile").read_text(encoding="utf-8")
    matches = DOCKERFILE_FROM_RE.findall(dockerfile)
    if not matches:
        raise ValueError("services/api/Dockerfile does not contain a digest-pinned node image.")
    images = {image for image, _ in matches}
    if len(images) != 1:
        raise ValueError(f"services/api/Dockerfile has inconsistent node images: {sorted(images)}")
    image, version = matches[0]

    dockerfile_dev = (repo_root / "services/api/Dockerfile.dev").read_text(encoding="utf-8")
    dev_matches = DOCKERFILE_FROM_RE.findall(dockerfile_dev)
    if not dev_matches:
        raise ValueError("services/api/Dockerfile.dev does not contain a digest-pinned node image.")
    dev_images = {dev_image for dev_image, _ in dev_matches}
    if dev_images != images:
        raise ValueError(
            f"services/api/Dockerfile.dev image {sorted(dev_images)} does not match "
            f"services/api/Dockerfile image {sorted(images)}."
        )

    return image, version


def render_replacement(kind: str, image: str, version: str):
    if kind == "version":
        return lambda _match: version
    if kind == "wrapped_version":
        return lambda match: f"{match.group(1)}{version}{match.group(2)}"
    if kind == "prefixed_version":
        return lambda match: f"{match.group(1)}{version}"
    if kind == "wrapped_image":
        return lambda match: f"{match.group(1)}{image}{match.group(2)}"
    if kind == "prefixed_image":
        return lambda match: f"{match.group(1)}{image}"
    raise ValueError(f"Unknown target kind: {kind}")


def sync_repo(repo_root: Path, check_only: bool = False) -> list[str]:
    image, version = extract_dockerfile_node(repo_root)
    planned: list[tuple[Path, str, str]] = []
    for rel_path, pattern, kind in TARGETS:
        path = repo_root / rel_path
        original = path.read_text(encoding="utf-8")
        updated, count = pattern.subn(render_replacement(kind, image, version), original)
        if count != 1:
            raise ValueError(f"{rel_path}: expected 1 pinned Node.js entry, found {count}.")
        if updated != original:
            planned.append((path, rel_path, updated))

    if not check_only:
        for path, _, updated in planned:
            path.write_text(updated, encoding="utf-8")

    return [rel_path for _, rel_path, _ in planned]


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."), help="Repository root directory.")
    parser.add_argument("--check", action="store_true", help="Exit non-zero if any file is out of sync.")
    args = parser.parse_args(argv)

    try:
        changed = sync_repo(args.root, check_only=args.check)
    except (OSError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1

    if args.check:
        if changed:
            print("Out of sync with services/api/Dockerfile:", file=sys.stderr)
            for rel_path in changed:
                print(f"- {rel_path}", file=sys.stderr)
            return 1
        print("Node.js version is in sync.")
        return 0

    if changed:
        print("Updated:")
        for rel_path in changed:
            print(f"- {rel_path}")
    else:
        print("Already in sync.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
