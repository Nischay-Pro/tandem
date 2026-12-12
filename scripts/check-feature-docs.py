#!/usr/bin/env python3
"""Require every user-facing surface of the app to map to its docs, and every docs page to show
its screens, in docs/features.yml."""

from __future__ import annotations

import argparse
import fnmatch
import importlib.util
import json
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
PAGE_KEYS = {"screens", "images", "exempt"}
PAGES_DIR = "using"
SCREENSHOTS = "docs/images/screenshots"
SITE_IMAGES = "scripts/screenshots/site-images.json"
SCRIPT_SOURCE = "mobile/composeApp/src/commonMain/kotlin/app/tandemforactual/ui/app/shell/ScreenshotScriptEffect.kt"
ROUTE_SOURCE = "mobile/composeApp/src/commonMain/kotlin/app/tandemforactual/ui/core/state/AppRoute.kt"
SINGLE_LOOK_LAYOUTS = {"apple-watch", "wear-os"}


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


def parse_manifest(text: str, errors: list[str]) -> dict[str, list[Entry]]:
    """Reads the small YAML subset docs/features.yml uses: `surfaces:` and `pages:`, one mapping per id."""
    sections: dict[str, list[Entry]] = {"surfaces": [], "pages": []}
    section: str | None = None
    for number, line in enumerate(text.splitlines(), 1):
        where = f"{MANIFEST}:{number}"
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        indent = len(line) - len(line.lstrip(" "))
        content = line.strip()
        entries = sections[section] if section else []
        if indent == 0:
            section = content[:-1] if content in ("surfaces:", "pages:") else None
            if section is None and not re.fullmatch(r"version:\s*1", content):
                errors.append(f"{where}: expected 'version: 1', 'surfaces:' or 'pages:'")
        elif section is None:
            errors.append(f"{where}: unexpected indented line")
        elif indent == 2 and content.endswith(":"):
            key = scalar(content[:-1], where, errors)
            if any(entry.key == key for entry in entries):
                errors.append(f"{where}: duplicate entry {key}")
            entries.append(Entry(key, number, {}))
        elif indent == 4 and entries and ":" in content:
            name, value = content.split(":", 1)
            keys = ENTRY_KEYS if section == "surfaces" else PAGE_KEYS
            if name not in keys:
                errors.append(f"{where}: unknown key '{name}' (use {', '.join(sorted(keys)[:-1])} or {sorted(keys)[-1]})")
            elif name in entries[-1].values:
                errors.append(f"{where}: '{name}' given twice")
            else:
                entries[-1].values[name] = scalar(value, where, errors)
        else:
            errors.append(f"{where}: can't read this line")
    return sections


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
        sections = parse_manifest(manifest.read_text(encoding="utf-8"), errors)
    except OSError:
        return errors + [f"{MANIFEST} is missing."]
    check_surfaces(root, surfaces, sections["surfaces"], errors)
    check_pages(root, sections["pages"], errors)
    return errors


def check_surfaces(root: Path, surfaces: list, entries: list[Entry], errors: list[str]) -> None:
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


def split_list(value: str) -> list[str]:
    return [item.strip() for item in value.split(",") if item.strip()]


def slug(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def parse_spec(spec: str) -> tuple[str, str, str]:
    """`screen[:select][@end]` as its screen, the name it selects and where it scrolls to."""
    rest, _, scroll = spec.partition("@")
    screen, _, select = rest.partition(":")
    return screen.strip(), select.strip(), scroll.strip()


def capture_id(spec: str) -> str:
    """The name of a spec's capture and page image, such as `account-detail-car-loan-end`."""
    screen, select, scroll = parse_spec(spec)
    return "-".join(part for part in (screen, slug(select), scroll) if part)


def page_image(spec: str) -> str:
    return f"pages/page-{capture_id(spec)}-{{mode}}"


def scripted_screens(root: Path, errors: list[str]) -> set[str]:
    """Screen names the debug build's screenshot script can open: its own names plus every route."""
    try:
        script = (root / SCRIPT_SOURCE).read_text(encoding="utf-8")
        routes = (root / ROUTE_SOURCE).read_text(encoding="utf-8")
    except OSError as error:
        errors.append(f"can't read the screenshot script's screens: {error.filename}")
        return set()
    names = set(re.findall(r'^\s*"([a-z0-9-]+)"\s*(?:->|to AppRoute\.)', script, re.M))
    body = routes[routes.find("enum class AppRoute") :]
    names.update(name.lower().replace("_", "-") for name in re.findall(r"^\s{4}([A-Z][A-Z0-9_]*)\b", body, re.M))
    return names


def site_layouts(root: Path, errors: list[str]) -> dict[str, str]:
    try:
        images = json.loads((root / SITE_IMAGES).read_text(encoding="utf-8"))["images"]
    except (OSError, ValueError, KeyError):
        errors.append(f"{SITE_IMAGES} is missing or unreadable")
        return {}
    return {name: image.get("layout", "") for name, image in images.items()}


def image_files(name: str) -> list[str]:
    modes = ["light", "dark"] if "{mode}" in name else [None]
    return [f"{name.replace('{mode}', mode) if mode else name}.webp" for mode in modes]


def embedded_images(page: Path, text: str) -> dict[Path, str]:
    found: dict[Path, str] = {}
    for alt, href in re.findall(r"!\[([^\]]*)\]\(\s*<?([^)\s>]+)>?", without_fences(text)):
        found[(page.parent / href).resolve()] = alt.strip()
    return found


def check_pages(root: Path, entries: list[Entry], errors: list[str]) -> None:
    """Every docs page under docs/using shows its screens in light and dark, or says why it has none."""
    declared = {entry.key: entry for entry in entries}
    for path in sorted((root / "docs" / PAGES_DIR).rglob("*.md")):
        page = path.relative_to(root / "docs").as_posix()
        if page not in declared:
            errors.append(f"docs/{page}: add its screenshots under 'pages:' in {MANIFEST}, or 'exempt: <reason>'")
    screens = scripted_screens(root, errors) if any("screens" in entry.values for entry in entries) else set()
    layouts = site_layouts(root, errors) if any("images" in entry.values for entry in entries) else {}
    for entry in entries:
        where = f"{MANIFEST}:{entry.line} {entry.key}"
        path = root / "docs" / entry.key
        if not entry.key.startswith(f"{PAGES_DIR}/") or not entry.key.endswith(".md") or not path.is_file():
            errors.append(f"{where}: not a page under docs/{PAGES_DIR}")
            continue
        shows = [split_list(entry.values.get(key, "")) for key in ("screens", "images")]
        if "exempt" in entry.values:
            if any(shows):
                errors.append(f"{where}: an exempt page declares no screenshots")
            elif not entry.values["exempt"].strip():
                errors.append(f"{where}: 'exempt' needs a reason")
            continue
        if not any(shows):
            errors.append(f"{where}: declare 'screens' or 'images', or 'exempt: <reason>'")
            continue
        names: list[str] = []
        for spec in shows[0]:
            screen, _, scroll = parse_spec(spec)
            if screen not in screens:
                errors.append(f"{where}: the screenshot script can't open screen '{screen}'; see {SCRIPT_SOURCE}")
            if scroll not in ("", "end"):
                errors.append(f"{where}: '{spec}' can only scroll to '@end'")
            names.append(page_image(spec))
        for image in shows[1]:
            if image not in layouts:
                errors.append(f"{where}: image '{image}' isn't in {SITE_IMAGES}")
            elif "{mode}" not in image and layouts[image] not in SINGLE_LOOK_LAYOUTS:
                errors.append(f"{where}: image '{image}' needs light and dark versions ('{{mode}}' in its name)")
            names.append(image)
        text = path.read_text(encoding="utf-8")
        embeds = embedded_images(path, text)
        for name in names:
            files = image_files(name)
            for file in files:
                if not (root / SCREENSHOTS / file).is_file():
                    errors.append(
                        f"{where}: {SCREENSHOTS}/{file} is missing; run the 'CI: app screenshots' workflow to capture it"
                    )
            target = (root / SCREENSHOTS / files[0]).resolve()
            if target not in embeds:
                errors.append(f"{where}: docs/{entry.key} doesn't show {SCREENSHOTS}/{files[0]}")
            elif not embeds[target]:
                errors.append(f"{where}: docs/{entry.key} shows {files[0]} without alt text")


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
    print(f"Every app surface maps to its docs, and every docs page shows its screens ({MANIFEST}).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
