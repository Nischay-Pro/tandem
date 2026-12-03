#!/usr/bin/env python3
"""Exercise the guard against English literals written straight into mobile UI code."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


CHECKER = Path(__file__).resolve().parents[1] / "check-mobile-ui-literals.py"
SPEC = importlib.util.spec_from_file_location("check_mobile_ui_literals", CHECKER)
assert SPEC is not None and SPEC.loader is not None
LITERALS = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(LITERALS)


def flagged(source: str) -> list[str]:
    return [literal for _, literal in LITERALS.user_text_literals(source)]


class UserTextLiteralTests(unittest.TestCase):
    def test_flags_text_and_display_parameters(self) -> None:
        source = "\n".join(
            [
                'Text("Add transaction", color = palette.text)',
                "Text(",
                '    "Synced ${count} times",',
                ")",
                'Icon(Lucide.X, contentDescription = "Close")',
                'TextFieldCard(label, value, onChange, TextFieldOptions(placeholder = "Bank name"))',
                'Modifier.clickable(onClickLabel = "Choose month") {}',
                'DestructiveConfirmationDialog(title = "Delete group?", confirmLabel = "Delete")',
            ]
        )
        self.assertEqual(
            flagged(source),
            ["Add transaction", "Synced ${count} times", "Close", "Bank name", "Choose month", "Delete group?", "Delete"],
        )

    def test_allows_resources_animation_labels_and_format_only_text(self) -> None:
        source = "\n".join(
            [
                "Text(stringResource(Res.string.menu_pinned))",
                'animateFloatAsState(target, label = "toggle-thumb-position")',
                'rememberInfiniteTransition(label = "$colorLabel-scale")',
                'Text("•••")',
                'Text("${amount} · ${date}")',
                'Text("$count%")',
                'TextFieldOptions(placeholder = "budget.example.com")',
                'TextFieldOptions(placeholder = "CF-Access-Client-Id: …")',
                'Modifier.testTag("amount-keypad")',
                'AnimatedContent(step, label = "bank-link-step")',
            ]
        )
        self.assertEqual(flagged(source), [])

    def test_a_capitalised_label_is_user_text(self) -> None:
        self.assertEqual(flagged('FloatingAction(label = "Sync")'), ["Sync"])

    def test_only_composable_files_are_checked(self) -> None:
        self.assertTrue(LITERALS.COMPOSABLE in "@Composable\nfun Row() {}")


if __name__ == "__main__":
    unittest.main()
