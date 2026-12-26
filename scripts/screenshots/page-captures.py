#!/usr/bin/env python3
"""List the Android feature captures the docs need, from docs/features.yml and site-images.json.

  page-captures.py list [--shard K --of N]   one `id|screen|select|scroll` line per capture
  page-captures.py site-images               JSON site images for the docs pages' screens
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("check_feature_docs", ROOT / "scripts/check-feature-docs.py")
assert SPEC is not None and SPEC.loader is not None
CHECK = importlib.util.module_from_spec(SPEC)
sys.modules["check_feature_docs"] = CHECK
SPEC.loader.exec_module(CHECK)

PAGE_LAYOUT = "page"


def page_specs(root: Path) -> list[str]:
    errors: list[str] = []
    sections = CHECK.parse_manifest((root / CHECK.MANIFEST).read_text(encoding="utf-8"), errors)
    if errors:
        raise SystemExit("\n".join(errors))
    specs: list[str] = []
    for entry in sections["pages"]:
        specs += CHECK.split_list(entry.values.get("screens", ""))
    return specs


def captures(root: Path) -> list[tuple[str, str, str, str]]:
    """Gallery screens the site images use, then the docs pages' screens, each once."""
    images = json.loads((root / CHECK.SITE_IMAGES).read_text(encoding="utf-8"))["images"]
    specs = [
        match.group(1)
        for image in images.values()
        for shot in image["shots"]
        if (match := re.fullmatch(r"feature-\{mode\}-([a-z0-9-]+)", shot))
    ]
    seen: dict[str, tuple[str, str, str, str]] = {}
    for spec in specs + page_specs(root):
        seen.setdefault(CHECK.capture_id(spec), (CHECK.capture_id(spec), *CHECK.parse_spec(spec)))
    return list(seen.values())


def site_images(root: Path) -> dict[str, dict]:
    return {
        CHECK.page_image(spec): {"layout": PAGE_LAYOUT, "shots": [f"feature-{{mode}}-{CHECK.capture_id(spec)}"]}
        for spec in page_specs(root)
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["list", "site-images"])
    parser.add_argument("--shard", type=int, default=1)
    parser.add_argument("--of", type=int, default=1)
    parser.add_argument("--screen", help="only list captures for this screen")
    parser.add_argument("--root", type=Path, default=ROOT)
    options = parser.parse_args()
    if options.command == "site-images":
        print(json.dumps(site_images(options.root), indent=2))
        return 0
    if not 1 <= options.shard <= options.of:
        parser.error("--shard must be between 1 and --of")
    listed = captures(options.root)
    if options.screen:
        listed = [capture for capture in listed if capture[1] == options.screen]
    for capture in listed[options.shard - 1 :: options.of]:
        print("|".join(capture))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
