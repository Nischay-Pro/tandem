#!/usr/bin/env python3
"""Require every user-facing surface of the app to map to its docs in docs/features.yml."""

from __future__ import annotations

import argparse
import fnmatch
import importlib.util
import re
import sys
from dataclasses import dataclass
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
MANIFEST = "docs/features.yml"
SPEC = importlib.util.spec_from_file_location("feature_surfaces", Path(__file__).with_name("feature-surfaces.py"))
assert SPEC is not None and SPEC.loader is not None
SURFACES = importlib.util.module_from_spec(SPEC)
sys.modules["feature_surfaces"] = SURFACES
SPEC.loader.exec_module(SURFACES)

ENTRY_KEYS = {"docs", "internal", "label"}


@dataclass
class Entry:
    key: str
    line: int
    values: dict[str, str]

    @property
    def is_glob(self) -> bool:
        return any(c in self.key for c in "*?[")


def scalar(raw: str, where: str, errors: list[str]) -> str:
    raw = raw.strip()
    if raw and raw[0] in "\"'":
        if len(raw) < 2 or raw[-1] != raw[0]:
            errors.append(f"{where}: unterminated quoted value")
            return raw.strip("\"'")
        inner = raw[1:-1]
        return inner.replace("''", "'") if raw[0] == "'" else inner.replace('\\"', '"').replace("\\\\", "\\")
    return re.sub(r"\s+#.*$", "", raw)


def parse_manifest(text: str, errors: list[str]) -> list[Entry]:
    """Reads the small YAML subset docs/features.yml uses: `surfaces:` with one mapping per surface id."""
    entries: list[Entry] = []
    in_surfaces = False
    for number, line in enumerate(text.splitlines(), 1):
        where = f"{MANIFEST}:{number}"
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        indent = len(line) - len(line.lstrip(" "))
        content = line.strip()
        if indent == 0:
            in_surfaces = content == "surfaces:"
            if not in_surfaces and not re.fullmatch(r"version:\s*1", content):
                errors.append(f"{where}: expected 'version: 1' or 'surfaces:'")
        elif not in_surfaces:
            errors.append(f"{where}: unexpected indented line")
        elif indent == 2 and content.endswith(":"):
            key = scalar(content[:-1], where, errors)
            if any(entry.key == key for entry in entries):
                errors.append(f"{where}: duplicate entry {key}")
            entries.append(Entry(key, number, {}))
        elif indent == 4 and entries and ":" in content:
            name, value = content.split(":", 1)
            if name not in ENTRY_KEYS:
                errors.append(f"{where}: unknown key '{name}' (use docs, internal or label)")
            elif name in entries[-1].values:
                errors.append(f"{where}: '{name}' given twice")
            else:
                entries[-1].values[name] = scalar(value, where, errors)
        else:
            errors.append(f"{where}: can't read this line")
    return entries


def without_fences(text: str) -> str:
    text = re.sub(r"^ {0,3}(`{3,}|~{3,})[^\n]*\n[\s\S]*?^ {0,3}\1[ \t]*$", "", text, flags=re.M)
    return re.sub(r"<!--[\s\S]*?(?:-->|$)", "", text)


def heading_text(heading: str) -> str:
    parts = re.split(r"(`+[^`]*`+)", heading)
    for index, part in enumerate(parts):
        if index % 2:
            parts[index] = part.strip("`")
        else:
            part = re.sub(r"<[^>]*>", "", part)
            part = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", part)
            part = re.sub(r"[*~]", "", part)
            parts[index] = re.sub(r"(^|[\W_])_+|_+(?=[\W_]|$)", r"\1", part)
    return "".join(parts)


def heading_ids(text: str) -> set[str]:
    """Heading anchors as the docs site (github-slugger) and scripts/check-docs.mjs make them."""
    ids: set[str] = set()
    counts: dict[str, int] = {}
    stripped = without_fences(text)
    for match in re.finditer(r"^ {0,3}#{1,6}\s+(.+?)\s*#*\s*$", stripped, re.M):
        slug = re.sub(r"[^\w -]", "", heading_text(match.group(1)).lower()).strip().replace(" ", "-")
        count = counts.get(slug, 0)
        counts[slug] = count + 1
        ids.add(f"{slug}-{count}" if count else slug)
    ids.update(re.findall(r"\bid=[\"']([^\"']+)[\"']", re.sub(r"(`+)[^`\n]*\1", "", stripped)))
    return ids


def normalized(text: str) -> str:
    text = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", text)
    text = re.sub(r"<[^>]*>", " ", text)
    text = text.replace("’", "'").replace("‘", "'").replace("“", '"').replace("”", '"')
    text = re.sub(r"[`*_\\]", "", text)
    return " ".join(text.lower().split())


def check(root: Path = ROOT) -> list[str]:
    surfaces, problems = SURFACES.extract(root)
    errors = [f"surface extractor: {problem}" for problem in problems]
    manifest = root / MANIFEST
    try:
        entries = parse_manifest(manifest.read_text(encoding="utf-8"), errors)
    except OSError:
        return errors + [f"{MANIFEST} is missing."]

    exact = {entry.key: entry for entry in entries if not entry.is_glob}
    globs = [entry for entry in entries if entry.is_glob]
    used: set[str] = set()
    pages: dict[str, tuple[str, set[str]] | None] = {}

    for entry in entries:
        where = f"{MANIFEST}:{entry.line} {entry.key}"
        has_docs, has_internal = "docs" in entry.values, "internal" in entry.values
        if has_docs == has_internal:
            errors.append(f"{where}: give exactly one of 'docs' or 'internal'")
        if has_internal and not entry.values["internal"].strip():
            errors.append(f"{where}: 'internal' needs a reason")
        if "label" in entry.values and (has_internal or entry.is_glob):
            errors.append(f"{where}: 'label' only fits a single surface with 'docs'")

    for surface in surfaces:
        entry = exact.get(surface.id)
        if entry is None:
            matches = [glob for glob in globs if fnmatch.fnmatchcase(surface.id, glob.key)]
            if len(matches) > 1:
                errors.append(f"{surface.id} matches several entries: {', '.join(m.key for m in matches)}")
            entry = matches[0] if matches else None
        if entry is None:
            errors.append(
                f"{surface.source}: new surface {surface.id} ({surface.label or 'no label'}): "
                f"add 'docs: <page>.md#<anchor>' or 'internal: <reason>' to {MANIFEST}"
            )
            continue
        used.add(entry.key)
        target = entry.values.get("docs")
        if not target:
            continue
        where = f"{MANIFEST}:{entry.line} {surface.id}"
        page, _, anchor = target.partition("#")
        if page not in pages:
            path = root / "docs" / page
            text = path.read_text(encoding="utf-8") if page.endswith(".md") and path.is_file() else None
            pages[page] = (normalized(text), heading_ids(text)) if text is not None else None
        loaded = pages[page]
        if loaded is None:
            errors.append(f"{where}: docs/{page} doesn't exist")
            continue
        page_text, anchors = loaded
        if anchor and anchor not in anchors:
            errors.append(f"{where}: docs/{page} has no heading #{anchor}")
        label = entry.values.get("label") or surface.label or surface.name
        if normalized(label) not in page_text:
            errors.append(
                f"{where}: docs/{page} doesn't mention '{label}'; document it or set 'label' to the words the page uses"
            )

    for entry in entries:
        if entry.key not in used:
            errors.append(f"{MANIFEST}:{entry.line}: {entry.key} matches no surface; remove or rename it")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT)
    options = parser.parse_args()
    errors = check(options.root)
    if errors:
        for error in errors:
            print(f"- {error}", file=sys.stderr)
        print("See docs/develop/feature-docs.md.", file=sys.stderr)
        return 1
    print(f"Every app surface maps to its docs ({MANIFEST}).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
