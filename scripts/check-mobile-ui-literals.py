#!/usr/bin/env python3
"""Reject English literals passed straight to user-visible text in mobile composables; use values/strings.xml."""

from __future__ import annotations

import re
import sys
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE_ROOT = ROOT / "mobile" / "composeApp" / "src" / "commonMain" / "kotlin"
TEXT_PARAMETERS = (
    "accessibilityLabel",
    "actionLabel",
    "confirmLabel",
    "contentDescription",
    "description",
    "detail",
    "dismissLabel",
    "label",
    "message",
    "onClickLabel",
    "onLongClickLabel",
    "placeholder",
    "stateDescription",
    "subtitle",
    "supportingText",
    "text",
    "title",
)
USER_TEXT = re.compile(
    r'(?:(?<![\w.])Text\(\s*|\b(' + "|".join(TEXT_PARAMETERS) + r')\s*=\s*)"((?:\\.|[^"\\])*)"'
)
TEMPLATE = re.compile(r"\$\{[^{}]*(?:\{[^{}]*\}[^{}]*)*\}|\$\w+")
WORD = re.compile(r"[A-Za-z]{2,}")
COMPOSABLE = "@Composable"
# Literals that read the same in every language: example addresses and header names shown as placeholders.
ALLOWED_LITERALS = frozenset(
    {
        "CF-Access-Client-Id: …",
        "budget.example.com",
        "http://192.168.1.10:19753",
        "https://cloud.example/remote.php/dav/files/sam/Tandem",
    }
)


def is_user_text(parameter: str | None, literal: str) -> bool:
    """Whether a literal reads as words someone sees; animation labels and format-only text don't."""
    if literal in ALLOWED_LITERALS:
        return False
    text = TEMPLATE.sub("", literal)
    if parameter == "label" and not any(character.isupper() for character in text):
        return False
    return WORD.search(text) is not None


def user_text_literals(content: str):
    """Yield (offset, literal) for each literal passed as user-visible text."""
    for match in USER_TEXT.finditer(content):
        if is_user_text(match.group(1), match.group(2)):
            yield match.start(), match.group(2)


def main() -> int:
    failures: list[str] = []
    for path in sorted(SOURCE_ROOT.rglob("*.kt")):
        content = path.read_text(encoding="utf-8")
        if COMPOSABLE not in content:
            continue
        for offset, literal in user_text_literals(content):
            line = content.count("\n", 0, offset) + 1
            failures.append(f"{path.relative_to(ROOT)}:{line}: move “{literal}” into values/strings.xml")

    if failures:
        print("English text written straight into mobile UI code:", file=sys.stderr)
        print("\n".join(failures), file=sys.stderr)
        return 1

    print("mobile-ui-literals: passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
