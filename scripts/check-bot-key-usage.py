#!/usr/bin/env python3
"""Keeps the bot App's key confined to the checksum regeneration's commit job.

Only jobs.commit of .github/workflows/gradle-verification.yml may mention TANDEM_BOT_ (secrets.TANDEM_BOT_KEY,
vars.TANDEM_BOT_CLIENT_ID or any other form) or the tandem-bot environment. Every other key and string value in every
workflow and action file is checked, as is the raw text of any other file under .github/. Anywhere, it also refuses
reading secrets by a computed name or all at once (secrets[, secrets.*, toJSON(secrets, join(secrets), an environment
built with format(, and secrets: inherit to anything but a local workflow, which is checked itself. A YAML file that
doesn't parse fails.

This stops such code from merging. It can't stop someone with write access from running a workflow on a push.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

import yaml

ALLOWED_FILE = ".github/workflows/gradle-verification.yml"
ALLOWED_JOB = "commit"
MENTION = re.compile(r"TANDEM_BOT_|tandem-bot", re.IGNORECASE)
COMPUTED = re.compile(r"secrets\s*\[|secrets\s*\.\s*\*|(toJSON|join)\s*\(\s*secrets\b", re.IGNORECASE)
FORMAT = re.compile(r"format\s*\(", re.IGNORECASE)
LOCAL_WORKFLOW = "./.github/workflows/"


def strings(node, where):
    """Every key and string value with its location, aliases included wherever they are used."""
    if isinstance(node, dict):
        for key, value in node.items():
            here = f"{where}.{key}" if where else str(key)
            yield here, str(key)
            yield from strings(value, here)
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from strings(value, f"{where}[{index}]")
    elif isinstance(node, str):
        yield where, node


def environments(node, where):
    if isinstance(node, dict):
        for key, value in node.items():
            here = f"{where}.{key}" if where else str(key)
            if key == "environment":
                yield from strings(value, here)
            else:
                yield from environments(value, here)
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from environments(value, f"{where}[{index}]")


def inherited(node, where):
    if isinstance(node, dict):
        uses = node.get("uses")
        if node.get("secrets") == "inherit" and not (isinstance(uses, str) and uses.startswith(LOCAL_WORKFLOW)):
            yield f"{where}.secrets" if where else "secrets"
        for key, value in node.items():
            yield from inherited(value, f"{where}.{key}" if where else str(key))
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from inherited(value, f"{where}[{index}]")


def allowed_job(relative, document):
    if relative != ALLOWED_FILE or not isinstance(document, dict) or not isinstance(document.get("jobs"), dict):
        return None
    return f"jobs.{ALLOWED_JOB}" if ALLOWED_JOB in document["jobs"] else None


def yaml_violations(relative, text):
    try:
        document = yaml.safe_load(text)
    except yaml.YAMLError as error:
        return [f"{relative}: does not parse as YAML ({error.__class__.__name__})"]
    allowed = allowed_job(relative, document)
    found = []
    for where, value in strings(document, ""):
        inside = allowed is not None and (where == allowed or where.startswith(f"{allowed}.") or where.startswith(f"{allowed}["))
        if MENTION.search(value) and not inside:
            found.append(f"{relative}: {where} mentions the bot App")
        if COMPUTED.search(value):
            found.append(f"{relative}: {where} reads secrets by a computed name or all at once")
    found += [f"{relative}: {where} builds the environment name" for where, value in environments(document, "") if FORMAT.search(value)]
    found += [f"{relative}: {where} passes every secret to a workflow outside this repository" for where in inherited(document, "")]
    return list(dict.fromkeys(found))


def violations(root):
    found = []
    for path in sorted(p for p in (Path(root) / ".github").rglob("*") if p.is_file()):
        relative = path.relative_to(root).as_posix()
        text = path.read_text(encoding="utf-8", errors="replace")
        if path.suffix in (".yml", ".yaml"):
            found += yaml_violations(relative, text)
        elif MENTION.search(text) or COMPUTED.search(text):
            found.append(f"{relative}: mentions the bot App or reads secrets by a computed name")
    return found


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    found = violations(args[0] if args else ".")
    if found:
        sys.exit(
            f"::error::Only jobs.{ALLOWED_JOB} of {ALLOWED_FILE} may use the bot App's key, client ID or the tandem-bot "
            "environment, and no workflow may read secrets by a computed name or all at once.\n" + "\n".join(found)
        )
    print(f"Only jobs.{ALLOWED_JOB} of {ALLOWED_FILE} can reach the bot App's key.")


if __name__ == "__main__":
    main()
