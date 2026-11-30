#!/usr/bin/env python3
"""Check that named resources in mobile strings.xml files are sorted by name."""

from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MOBILE_ROOT = ROOT / "mobile"
NAME_ATTRIBUTE = re.compile(r"\bname\s*=\s*([\"'])(.*?)\1", re.DOTALL)


def markup_end(text: str, start: int) -> int:
    """Return the offset just after the XML markup that starts at ``start``."""
    if text.startswith("<!--", start):
        end = text.find("-->", start + 4)
        if end < 0:
            raise ValueError("unterminated XML comment")
        return end + 3
    if text.startswith("<![CDATA[", start):
        end = text.find("]]>", start + 9)
        if end < 0:
            raise ValueError("unterminated CDATA section")
        return end + 3
    if text.startswith("<?", start):
        end = text.find("?>", start + 2)
        if end < 0:
            raise ValueError("unterminated XML processing instruction")
        return end + 2

    quote: str | None = None
    for offset in range(start + 1, len(text)):
        character = text[offset]
        if quote:
            if character == quote:
                quote = None
        elif character in "\"'":
            quote = character
        elif character == ">":
            return offset + 1
    raise ValueError("unterminated XML tag")


def element_end(text: str, start: int) -> int:
    """Return the offset after a complete element, including nested elements."""
    first_end = markup_end(text, start)
    if text[start:first_end].rstrip().endswith("/>"):
        return first_end

    depth = 1
    cursor = first_end
    while depth:
        token_start = text.find("<", cursor)
        if token_start < 0:
            raise ValueError("unterminated XML element")
        token_end = markup_end(text, token_start)
        token = text[token_start:token_end]
        if token.startswith("<!--") or token.startswith("<![CDATA[") or token.startswith("<?"):
            cursor = token_end
            continue
        if token.startswith("</"):
            depth -= 1
        elif not token.startswith("<!") and not token.rstrip().endswith("/>"):
            depth += 1
        cursor = token_end
    return cursor


def resource_name(tag: str) -> str:
    match = NAME_ATTRIBUTE.search(tag)
    if match is None:
        raise ValueError(f"resource element has no name attribute: {tag[:100]}")
    return match.group(2)


def resource_sort_key(name: str) -> tuple[tuple[int, str | int], ...]:
    """Sort digit runs numerically, so resource2 comes before resource10."""
    return tuple(
        (0, int(part)) if part.isdigit() else (1, part.casefold())
        for part in re.split(r"(\d+)", name)
    )


def sort_resource_blocks(content: str) -> str:
    """Sort direct resources while keeping comments and formatting with each resource."""
    root_start = content.find("<resources")
    if root_start < 0:
        raise ValueError("missing <resources> root element")
    root_open_end = markup_end(content, root_start)
    root_close_start = content.rfind("</resources")
    if root_close_start < root_open_end:
        raise ValueError("missing </resources> closing tag")

    inner = content[root_open_end:root_close_start]
    blocks: list[tuple[str, str]] = []
    pending_start = 0
    cursor = 0
    while True:
        tag_start = inner.find("<", cursor)
        if tag_start < 0:
            break
        tag_end = markup_end(inner, tag_start)
        tag = inner[tag_start:tag_end]
        if tag.startswith("<!--") or tag.startswith("<?"):
            cursor = tag_end
            continue
        if tag.startswith("<!"):
            raise ValueError("unexpected declaration inside <resources>")
        if tag.startswith("</"):
            raise ValueError("unexpected closing tag inside <resources>")

        block_end = element_end(inner, tag_start)
        blocks.append((resource_name(tag), inner[pending_start:block_end]))
        pending_start = block_end
        cursor = block_end

    if not blocks:
        raise ValueError("no named resources found")
    sorted_blocks = sorted(blocks, key=lambda block: resource_sort_key(block[0]))
    sorted_inner = "".join(block for _, block in sorted_blocks) + inner[pending_start:]
    return content[:root_open_end] + sorted_inner + content[root_close_start:]


def resource_files() -> list[Path]:
    return sorted(path for path in MOBILE_ROOT.rglob("strings.xml") if "build" not in path.parts)


def check_file(path: Path, fix: bool) -> str | None:
    try:
        tree = ET.parse(path)
        resources = tree.getroot()
        names = [child.get("name") for child in resources if child.get("name") is not None]
        if not names:
            return f"{path.relative_to(ROOT)}: no named resources found"

        if fix:
            original = path.read_text(encoding="utf-8")
            sorted_content = sort_resource_blocks(original)
            if sorted_content != original:
                ET.fromstring(sorted_content)
                path.write_text(sorted_content, encoding="utf-8")
            names = [child.get("name") for child in ET.parse(path).getroot() if child.get("name") is not None]

        expected = sorted(names, key=resource_sort_key)
        if names != expected:
            mismatch = next(index for index, (actual, wanted) in enumerate(zip(names, expected), start=1) if actual != wanted)
            return (
                f"{path.relative_to(ROOT)}: resource {mismatch} is {names[mismatch - 1]!r}; "
                f"alphabetical order expects {expected[mismatch - 1]!r}"
            )
    except (ET.ParseError, OSError, ValueError) as error:
        return f"{path.relative_to(ROOT)}: {error}"
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fix", action="store_true", help="sort named resources in place")
    arguments = parser.parse_args()

    paths = resource_files()
    if not paths:
        print("no mobile strings.xml files found", file=sys.stderr)
        return 2

    failures = [failure for path in paths if (failure := check_file(path, arguments.fix)) is not None]
    if failures:
        print("\n".join(failures), file=sys.stderr)
        return 1

    action = "sorted" if arguments.fix else "naturally sorted"
    print(f"strings-xml-order: passed ({len(paths)} files {action})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
