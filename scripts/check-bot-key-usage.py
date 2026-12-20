#!/usr/bin/env python3
"""Keeps the bot App's key confined to its allowed maintenance jobs.

Every workflow and action file is parsed as YAML; one that doesn't parse, repeats a key or uses a tag outside the YAML
core schema fails. The raw text of any other file under .github/ is scanned too. These fail:

- TANDEM_BOT_ (secrets.TANDEM_BOT_KEY, vars.TANDEM_BOT_CLIENT_ID or any other form) or tandem-bot, in any case, in a
  key or string anywhere but an allowed job (ALLOWED_JOBS);
- inside ${{ }}, any use of secrets or vars other than secrets.NAME or vars.NAME, even in that job;
- a ${{ that never ends, found the way the runner finds it: a }} inside a quoted string doesn't end it;
- an environment name that isn't a string, or that isn't either plain text or one ${{ }} making up the whole name;
- an environment expression that does more than choose between string literals by comparing github.actor,
  github.event_name or github.ref with a string literal, or any of whose literals mentions the bot App outside an
  allowed job;
- secrets: inherit, unless the called workflow is a local ./.github/workflows/ file, which is scanned itself;
- environment or secrets keys, or an inherit value, in any other case.

This stops such code from merging. It can't stop someone with write access from running a workflow on a push.
"""

from __future__ import annotations

import posixpath
import re
import sys
from collections.abc import Hashable
from pathlib import Path

import yaml

ALLOWED_JOBS = {
    ".github/workflows/gradle-verification.yml": ("jobs", "commit"),
    ".github/workflows/baseline-profile.yml": ("jobs", "refresh"),
    ".github/workflows/dependabot-node-sync.yml": ("jobs", "sync"),
}
MENTION = re.compile(r"TANDEM_BOT_|tandem-bot", re.IGNORECASE)
SECRETS_BY_NAME = re.compile(r"\b(?:secrets|vars)\b(?!\s*\.\s*[A-Za-z_][A-Za-z0-9_-]*)", re.IGNORECASE)
LITERAL = re.compile(r"'((?:[^']|'')*)'")
ENVIRONMENT_TOKEN = re.compile(r"\s+|'(?:[^']|'')*'|github\.(?:actor|event_name|ref)(?![\w.-])|==|!=|&&|\|\||!|\(|\)")
COMPARISON = ("==", "!=")
UNENDED = object()
LOCAL_WORKFLOWS = ".github/workflows/"


class StrictLoader(yaml.SafeLoader):
    """The core schema only, failing on a repeated key; dates stay strings, as GitHub reads them."""

    def construct_mapping(self, node, deep=False):
        seen = set()
        for key_node, _ in node.value:
            if key_node.tag == "tag:yaml.org,2002:merge":
                continue
            key = self.construct_object(key_node, deep=True)
            if not isinstance(key, Hashable):
                raise yaml.constructor.ConstructorError(None, None, "a key that isn't a scalar", key_node.start_mark)
            if key in seen:
                raise yaml.constructor.ConstructorError(None, None, f"repeated key {key!r}", key_node.start_mark)
            seen.add(key)
        return super().construct_mapping(node, deep)


StrictLoader.yaml_constructors = dict(yaml.SafeLoader.yaml_constructors)
for tag in ("binary", "set", "omap", "pairs"):
    del StrictLoader.yaml_constructors[f"tag:yaml.org,2002:{tag}"]
StrictLoader.yaml_constructors["tag:yaml.org,2002:timestamp"] = yaml.SafeLoader.construct_yaml_str


def expressions(text):
    """The body of every ${{ }}, ended as the runner ends it; UNENDED when one never ends."""
    start = text.find("${{")
    while start != -1:
        index, quoted = start + 3, False
        while index < len(text):
            if text[index] == "'":
                quoted = not quoted
            elif not quoted and text.startswith("}}", index):
                break
            index += 1
        else:
            yield UNENDED
            return
        yield text[start + 3 : index]
        start = text.find("${{", index + 2)


def reads_secrets_by_more_than_name(text):
    return any(body is UNENDED or SECRETS_BY_NAME.search(body) for body in expressions(text))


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


def environment_problem(value, inside):
    name = value.get("name") if isinstance(value, dict) else value
    if isinstance(value, dict) and not all(isinstance(item, str) for item in value.values()):
        return "has a value that isn't a string"
    if not isinstance(name, str):
        return "has a name that isn't a string"
    if "${{" not in name:
        return None
    bodies = list(expressions(name))
    if len(bodies) != 1 or bodies[0] is UNENDED or name != "${{" + bodies[0] + "}}":
        return "builds its name from more than one whole ${{ }}"
    if not literal_choice(bodies[0]):
        return "does more than choose a literal by comparing github.actor, github.event_name or github.ref"
    literals = [literal.replace("''", "'") for literal in LITERAL.findall(bodies[0])]
    if not inside and any(MENTION.search(literal) for literal in literals):
        return "can choose the bot App's environment"
    return None


def literal_choice(body):
    if ENVIRONMENT_TOKEN.sub("", body):
        return False
    tokens = [token for token in ENVIRONMENT_TOKEN.findall(body) if not token.isspace()]
    for index, token in enumerate(tokens):
        if token.startswith("github."):
            after = tokens[index + 1 : index + 3]
            before = tokens[max(index - 2, 0) : index]
            literal_after = len(after) == 2 and after[0] in COMPARISON and after[1].startswith("'")
            literal_before = len(before) == 2 and before[1] in COMPARISON and before[0].startswith("'")
            if not (literal_after or literal_before):
                return False
    return True


def odd_case(node):
    found = []
    for key, value in node.items():
        if isinstance(key, str) and key.lower() in ("environment", "secrets") and key != key.lower():
            found.append(f"spells the {key.lower()} key as {key!r}")
        if isinstance(key, str) and key.lower() == "secrets" and isinstance(value, str):
            if value.lower() == "inherit" and value != "inherit":
                found.append(f"spells inherit as {value!r}")
    return found


def local_workflow(uses):
    if not isinstance(uses, str) or not uses.startswith("./") or ".." in uses.split("/"):
        return False
    return posixpath.normpath(uses).startswith(LOCAL_WORKFLOWS)


def show(path):
    return " > ".join(str(part) for part in path) or "(document)"


def yaml_violations(relative, text):
    try:
        document = yaml.load(text, Loader=StrictLoader)  # noqa: S506 - a SafeLoader subclass
    except (yaml.YAMLError, TypeError, ValueError, RecursionError) as error:
        return [f"{relative}: does not parse as strict YAML ({error.__class__.__name__}: {error})"]
    allowed_job = ALLOWED_JOBS.get(relative)
    allowed = allowed_job is not None and isinstance(document, dict) and isinstance(document.get("jobs"), dict)
    found = []
    for path, value in strings(document):
        inside = allowed and tuple(path[:2]) == allowed_job
        if MENTION.search(value) and not inside:
            found.append(f"{relative}: {show(path)} mentions the bot App")
        if reads_secrets_by_more_than_name(value):
            found.append(f"{relative}: {show(path)} reads secrets or vars other than by name, or never ends an expression")
    for path, node in walk(document):
        if isinstance(node, dict):
            found += [f"{relative}: {show(path)} {problem}" for problem in odd_case(node)]
        inside = allowed and tuple(path[:2]) == allowed_job
        if path and path[-1] == "environment" and (problem := environment_problem(node, inside)):
            found.append(f"{relative}: {show(path)} {problem}")
        if isinstance(node, dict) and node.get("secrets") == "inherit" and not local_workflow(node.get("uses")):
            found.append(f"{relative}: {show((*path, 'secrets'))} passes every secret to a workflow outside this repository")
    return list(dict.fromkeys(found))


def allowed_jobs():
    return " and ".join(f"{show(job)} of {name}" for name, job in ALLOWED_JOBS.items())


def violations(root):
    found = []
    for path in sorted(p for p in (Path(root) / ".github").rglob("*") if p.is_file()):
        relative = path.relative_to(root).as_posix()
        text = path.read_text(encoding="utf-8", errors="replace")
        if path.suffix.lower() in (".yml", ".yaml"):
            found += yaml_violations(relative, text)
        elif MENTION.search(text) or reads_secrets_by_more_than_name(text):
            found.append(f"{relative}: mentions the bot App, reads secrets or vars other than by name, or never ends an expression")
    return found


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    found = violations(args[0] if args else ".")
    if found:
        sys.exit(
            f"::error::Only {allowed_jobs()} may use the bot App's key, client ID or the tandem-bot "
            "environment; secrets and vars are read only by name, and an environment name is plain text or one whole "
            "expression choosing a literal by comparing github.actor, github.event_name or github.ref with one.\n" + "\n".join(found)
        )
    print(f"Only {allowed_jobs()} can reach the bot App's key.")


if __name__ == "__main__":
    main()
