#!/usr/bin/env python3
"""Keeps the bot App's key confined to the checksum regeneration's commit job.

Every workflow and action file is parsed as YAML; one that doesn't parse, repeats a key or uses a tag outside the YAML
core schema fails. The raw text of any other file under .github/ is scanned too. These fail:

- TANDEM_BOT_ (secrets.TANDEM_BOT_KEY, vars.TANDEM_BOT_CLIENT_ID or any other form) or tandem-bot, in any case, in a
  key or string anywhere but jobs.commit of .github/workflows/gradle-verification.yml;
- inside ${{ }}, any use of secrets other than secrets.NAME, even in that job;
- an environment name that isn't a string, or whose expression uses anything but string literals, github.actor,
  github.event_name, github.ref and the operators == != && || ! ( );
- secrets: inherit, unless the called workflow is a local ./.github/workflows/ file, which is scanned itself.

This stops such code from merging. It can't stop someone with write access from running a workflow on a push.
"""

from __future__ import annotations

import posixpath
import re
import sys
from pathlib import Path

import yaml

ALLOWED_FILE = ".github/workflows/gradle-verification.yml"
ALLOWED_JOB = ("jobs", "commit")
MENTION = re.compile(r"TANDEM_BOT_|tandem-bot", re.IGNORECASE)
EXPRESSION = re.compile(r"\$\{\{(.*?)\}\}", re.DOTALL)
SECRETS_BY_NAME = re.compile(r"\bsecrets\b(?!\s*\.\s*[A-Za-z_][A-Za-z0-9_-]*)", re.IGNORECASE)
ENVIRONMENT_TOKEN = re.compile(r"\s+|'(?:[^']|'')*'|github\.(?:actor|event_name|ref)\b|==|!=|&&|\|\||!|\(|\)")
LOCAL_WORKFLOWS = ".github/workflows/"


class StrictLoader(yaml.SafeLoader):
    """The core schema only, failing on a repeated key; dates stay strings, as GitHub reads them."""

    def construct_mapping(self, node, deep=False):
        seen = set()
        for key_node, _ in node.value:
            if key_node.tag == "tag:yaml.org,2002:merge":
                continue
            key = self.construct_object(key_node, deep=True)
            if key in seen:
                raise yaml.constructor.ConstructorError(None, None, f"repeated key {key!r}", key_node.start_mark)
            seen.add(key)
        return super().construct_mapping(node, deep)


StrictLoader.yaml_constructors = dict(yaml.SafeLoader.yaml_constructors)
for tag in ("binary", "set", "omap", "pairs"):
    del StrictLoader.yaml_constructors[f"tag:yaml.org,2002:{tag}"]
StrictLoader.yaml_constructors["tag:yaml.org,2002:timestamp"] = yaml.SafeLoader.construct_yaml_str


def strings(node, path=()):
    """Every key and string value with its path, aliases included wherever they are used."""
    if isinstance(node, dict):
        for key, value in node.items():
            yield (*path, key), str(key)
            yield from strings(value, (*path, key))
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from strings(value, (*path, index))
    elif isinstance(node, str):
        yield path, node


def walk(node, path=()):
    yield path, node
    if isinstance(node, dict):
        for key, value in node.items():
            yield from walk(value, (*path, key))
    elif isinstance(node, list):
        for index, value in enumerate(node):
            yield from walk(value, (*path, index))


def environment_problem(value):
    names = [value.get("name")] if isinstance(value, dict) else [value]
    if isinstance(value, dict) and not all(isinstance(item, str) for item in value.values()):
        return "has a value that isn't a string"
    for name in names:
        if not isinstance(name, str):
            return "has a name that isn't a string"
        for body in EXPRESSION.findall(name):
            if ENVIRONMENT_TOKEN.sub("", body):
                return "builds its name from more than literals, github.actor, github.event_name and github.ref"
    return None


def local_workflow(uses):
    if not isinstance(uses, str) or not uses.startswith("./") or ".." in uses.split("/"):
        return False
    return posixpath.normpath(uses).startswith(LOCAL_WORKFLOWS)


def show(path):
    return " > ".join(str(part) for part in path) or "(document)"


def yaml_violations(relative, text):
    try:
        document = yaml.load(text, Loader=StrictLoader)  # noqa: S506 - a SafeLoader subclass
    except yaml.YAMLError as error:
        return [f"{relative}: does not parse as strict YAML ({error.__class__.__name__}: {error})"]
    allowed = relative == ALLOWED_FILE and isinstance(document, dict) and isinstance(document.get("jobs"), dict)
    found = []
    for path, value in strings(document):
        inside = allowed and tuple(path[:2]) == ALLOWED_JOB
        if MENTION.search(value) and not inside:
            found.append(f"{relative}: {show(path)} mentions the bot App")
        if any(SECRETS_BY_NAME.search(body) for body in EXPRESSION.findall(value)):
            found.append(f"{relative}: {show(path)} reads secrets other than by name")
    for path, node in walk(document):
        if path and path[-1] == "environment" and (problem := environment_problem(node)):
            found.append(f"{relative}: {show(path)} {problem}")
        if isinstance(node, dict) and node.get("secrets") == "inherit" and not local_workflow(node.get("uses")):
            found.append(f"{relative}: {show((*path, 'secrets'))} passes every secret to a workflow outside this repository")
    return list(dict.fromkeys(found))


def violations(root):
    found = []
    for path in sorted(p for p in (Path(root) / ".github").rglob("*") if p.is_file()):
        relative = path.relative_to(root).as_posix()
        text = path.read_text(encoding="utf-8", errors="replace")
        if path.suffix in (".yml", ".yaml"):
            found += yaml_violations(relative, text)
        elif MENTION.search(text) or any(SECRETS_BY_NAME.search(body) for body in EXPRESSION.findall(text)):
            found.append(f"{relative}: mentions the bot App or reads secrets other than by name")
    return found


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    found = violations(args[0] if args else ".")
    if found:
        sys.exit(
            f"::error::Only jobs > commit of {ALLOWED_FILE} may use the bot App's key, client ID or the tandem-bot "
            "environment; secrets are read only by name, and environment names come only from literals and "
            "github.actor, github.event_name and github.ref.\n" + "\n".join(found)
        )
    print(f"Only jobs > commit of {ALLOWED_FILE} can reach the bot App's key.")


if __name__ == "__main__":
    main()
