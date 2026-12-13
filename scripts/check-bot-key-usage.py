#!/usr/bin/env python3
"""Fails when anything under .github/ other than the checksum regeneration's commit job can reach the bot App's key.

That means a mention of TANDEM_BOT_ (secrets.TANDEM_BOT_KEY, vars.TANDEM_BOT_CLIENT_ID or any other form) or of the
tandem-bot environment, whose secrets a job could read without naming them. Dumping every secret with toJSON(secrets)
is refused everywhere.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

NAME = "TANDEM_BOT_"
MENTION = re.compile(r"TANDEM_BOT_|tandem-bot", re.IGNORECASE)
ALL_SECRETS = re.compile(r"toJSON\(\s*secrets\s*\)", re.IGNORECASE)
ALLOWED_FILE = ".github/workflows/gradle-verification.yml"
ALLOWED_JOB = "commit"
JOB = re.compile(r"^  ([A-Za-z0-9_-]+):\s*(#.*)?$")
TOP_LEVEL = re.compile(r"^[^\s#]")


def job_of_lines(text):
    """The job each line of a workflow belongs to, or None outside the jobs mapping."""
    jobs = []
    in_jobs = False
    current = None
    for line in text.splitlines():
        if TOP_LEVEL.match(line):
            in_jobs = line.rstrip() == "jobs:" or line.startswith("jobs:")
            current = None
        elif in_jobs and (match := JOB.match(line)):
            current = match.group(1)
        jobs.append(current if in_jobs else None)
    return jobs


def violations(root):
    found = []
    github = Path(root) / ".github"
    for path in sorted(p for p in github.rglob("*") if p.is_file()):
        relative = path.relative_to(root).as_posix()
        text = path.read_text(encoding="utf-8", errors="replace")
        if not MENTION.search(text) and not ALL_SECRETS.search(text):
            continue
        jobs = job_of_lines(text) if relative == ALLOWED_FILE else None
        for number, line in enumerate(text.splitlines(), start=1):
            outside = jobs is None or jobs[number - 1] != ALLOWED_JOB
            if ALL_SECRETS.search(line) or (MENTION.search(line) and outside):
                found.append(f"{relative}:{number}")
    return found


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    root = args[0] if args else "."
    found = violations(root)
    if found:
        sys.exit(
            f"::error::Only the {ALLOWED_JOB} job of {ALLOWED_FILE} may use the bot App's {NAME}* key and client ID "
            "or the tandem-bot environment, and no workflow may read toJSON(secrets). "
            f"Found at: {', '.join(found)}"
        )
    print(f"Only the {ALLOWED_JOB} job of {ALLOWED_FILE} mentions {NAME}* or the tandem-bot environment.")


if __name__ == "__main__":
    main()
