#!/usr/bin/env python3
"""Decide whether a change needs regenerated Gradle dependency checksums, and whether a commit has them.

changed  reads changed paths on stdin and prints true when any of them can change what Gradle resolves.
needed   prints true when they did and the commit has no successful "Gradle dependency checksums" status yet.
check    fails when they did, unless the commit has a successful "Gradle dependency checksums" status
         posted by the regeneration workflow's GitHub App.
"""

from __future__ import annotations

import argparse
import fnmatch
import json
import subprocess
import sys

CONTEXT = "Gradle dependency checksums"
# Only the regeneration workflow holds this GitHub App's key; any workflow token can post as github-actions[bot].
POSTER = "in-tandem-we-trust[bot]"
PATTERNS = (
    "*.gradle.kts",
    "*/gradle.properties",
    "gradle.properties",
    "mobile/gradle/libs.versions.toml",
    "mobile/gradle/wrapper/*",
    "mobile/gradle/verification-metadata.xml",
    "mobile/gradle/verification-keyring.keys",
    "*/buildSrc/*",
    "buildSrc/*",
    "*/build-logic/*",
    "build-logic/*",
)


def dependency_files(paths):
    return [path for path in paths if any(fnmatch.fnmatchcase(path, pattern) for pattern in PATTERNS)]


def latest_status(statuses):
    """The newest status for the context; the API lists a commit's statuses newest first."""
    return next((status for status in statuses if status.get("context") == CONTEXT), None)


def proven(statuses):
    status = latest_status(statuses)
    return status is not None and status.get("state") == "success" and (status.get("creator") or {}).get("login") == POSTER


def commit_statuses(repo, sha):
    output = subprocess.run(
        ["gh", "api", "--paginate", "--slurp", f"repos/{repo}/commits/{sha}/statuses?per_page=100"],
        check=True,
        capture_output=True,
        text=True,
    ).stdout
    return [status for page in json.loads(output) for status in page]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("changed")
    for name in ("needed", "check"):
        command = commands.add_parser(name)
        command.add_argument("--repo", required=True)
        command.add_argument("--sha", required=True)
    args = parser.parse_args(argv)
    changed = dependency_files(line.strip() for line in sys.stdin if line.strip())
    if args.command == "changed":
        print("true" if changed else "false")
        return
    if args.command == "needed":
        print("true" if changed and not proven(commit_statuses(args.repo, args.sha)) else "false")
        return
    if not changed:
        print("No dependency files changed, so no checksum regeneration is needed.")
        return
    print("Dependency files changed:", ", ".join(changed))
    if proven(commit_statuses(args.repo, args.sha)):
        print(f"{args.sha} has a successful {CONTEXT} status.")
        return
    sys.exit(
        f"::error::{args.sha} has no successful {CONTEXT} status. The Gradle dependency verification workflow "
        "regenerates the checksums for every push that changes dependency files; wait for it, or add the "
        "regenerate-gradle-verification label to run it again."
    )


if __name__ == "__main__":
    main()
