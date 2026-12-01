"""Regression tests for the guard against lost translations."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-translation-regressions.py"
SPEC = importlib.util.spec_from_file_location("check_translation_regressions", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
CHECKER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECKER)

SOURCE = CHECKER.parse(
    """<resources>
    <string name="budget">Budget</string>
    <string name="green">Clarity green</string>
    <plurals name="days"><item quantity="one">%d day</item><item quantity="other">%d days</item></plurals>
</resources>"""
)
CZECH = CHECKER.parse(
    """<resources>
    <string name="budget">Budget</string>
    <string name="green">Svěží zelená</string>
    <plurals name="days"><item quantity="one">%d den</item><item quantity="other">%d dní</item></plurals>
</resources>"""
)


class TranslationRegressionsTest(unittest.TestCase):
    def test_unchanged_translations_pass(self) -> None:
        self.assertEqual(CHECKER.regressions(SOURCE, CZECH, SOURCE, CZECH), [])

    def test_translation_replaced_by_english_fails(self) -> None:
        english = {**CZECH, "green": "Clarity green", "days": SOURCE["days"]}
        self.assertEqual(
            CHECKER.regressions(SOURCE, CZECH, SOURCE, english),
            ["green: translation replaced by the English text", "days: translation replaced by the English text"],
        )

    def test_dropped_translation_fails(self) -> None:
        dropped = {key: value for key, value in CZECH.items() if key != "green"}
        self.assertEqual(CHECKER.regressions(SOURCE, CZECH, SOURCE, dropped), ["green: translation dropped"])

    def test_entries_identical_to_english_may_be_dropped(self) -> None:
        dropped = {key: value for key, value in CZECH.items() if key != "budget"}
        self.assertEqual(CHECKER.regressions(SOURCE, CZECH, SOURCE, dropped), [])

    def test_changed_or_removed_english_strings_are_not_flagged(self) -> None:
        reworded = {**SOURCE, "green": "Fresh green"}
        removed = {key: value for key, value in SOURCE.items() if key != "green"}
        without_green = {key: value for key, value in CZECH.items() if key != "green"}
        self.assertEqual(CHECKER.regressions(SOURCE, CZECH, reworded, without_green), [])
        self.assertEqual(CHECKER.regressions(SOURCE, CZECH, removed, without_green), [])

    def test_new_locale_has_nothing_to_lose(self) -> None:
        self.assertEqual(CHECKER.regressions(SOURCE, {}, SOURCE, {}), [])


if __name__ == "__main__":
    unittest.main()
