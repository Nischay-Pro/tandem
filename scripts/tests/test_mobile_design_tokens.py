#!/usr/bin/env python3
"""Exercise the raw icon size rule of the mobile design token guard."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


CHECKER = Path(__file__).resolve().parents[1] / "check-mobile-design-tokens.py"
SPEC = importlib.util.spec_from_file_location("check_mobile_design_tokens", CHECKER)
assert SPEC is not None and SPEC.loader is not None
TOKENS = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(TOKENS)


def flagged_lines(source: str) -> list[int]:
    return [source.count("\n", 0, offset) + 1 for offset in TOKENS.raw_icon_sizes(source)]


class RawIconSizeTests(unittest.TestCase):
    def test_flags_numeric_sizes_on_one_line_and_across_lines(self) -> None:
        source = "\n".join(
            [
                "Icon(Lucide.X, null, Modifier.size(18.dp), tint = palette.muted)",
                "Icon(",
                "    Lucide.Check,",
                "    contentDescription = null,",
                "    modifier = Modifier.padding(start = 4.dp).size(22.dp),",
                ")",
            ]
        )
        self.assertEqual(flagged_lines(source), [1, 5])

    def test_allows_tokens_artwork_sizes_and_other_calls(self) -> None:
        source = "\n".join(
            [
                "Icon(Lucide.X, null, Modifier.size(TandemIconSize.medium))",
                "Icon(Lucide.Cloud, null, Modifier.size(42.dp))",
                "Box(Modifier.size(18.dp))",
                "RowLeading.Icon(Lucide.Pin, tint)",
                "TandemIcon(Modifier.size(18.dp))",
            ]
        )
        self.assertEqual(flagged_lines(source), [])

    def test_raw_text_spacing_is_flagged(self) -> None:
        rule = TOKENS.RULES["numeric text size; use TandemTypography"]
        self.assertTrue(rule.search("letterSpacing = 1.sp,"))
        self.assertTrue(rule.search("lineHeight = 20.sp,"))
        self.assertFalse(rule.search("letterSpacing = TandemTypography.eyebrowLetterSpacing,"))

    def test_raw_padding_and_spacing_are_flagged(self) -> None:
        self.assertTrue(TOKENS.RAW_SPACING.search("Modifier.padding(horizontal = 16.dp)"))
        self.assertTrue(TOKENS.RAW_SPACING.search("Arrangement.spacedBy(\n    6.dp,\n)"))
        self.assertFalse(TOKENS.RAW_SPACING.search("Modifier.padding(TandemSpacing.small + TandemSpacing.xxSmall)"))
        self.assertFalse(TOKENS.RAW_SPACING.search("Modifier.size(48.dp).padding(TandemSpacing.large)"))


if __name__ == "__main__":
    unittest.main()
