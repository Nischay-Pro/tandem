"""Regression tests for the translation coverage guard."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-translation-coverage.py"
SPEC = importlib.util.spec_from_file_location("check_translation_coverage", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
CHECKER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECKER)

LOCALE = """<resources>
    <string name="budget">Rozpočet</string>
    <string name="gone">Pryč</string>
    <plurals name="days">
        <item quantity="one">%d den</item>
        <item quantity="other">%d dní</item>
    </plurals>
    <plurals name="old_days"><item quantity="other">%d</item></plurals>
</resources>
"""


class TranslationCoverageTest(unittest.TestCase):
    def test_orphans_are_the_keys_english_dropped(self) -> None:
        names = CHECKER.resource_names(LOCALE)
        self.assertEqual(CHECKER.orphans({"budget", "days"}, names), ["gone", "old_days"])

    def test_removing_orphans_keeps_the_rest_intact(self) -> None:
        pruned = CHECKER.without(LOCALE, {"gone", "old_days"})
        self.assertEqual(CHECKER.resource_names(pruned), ["budget", "days"])
        self.assertIn('<item quantity="other">%d dní</item>', pruned)
        self.assertNotIn("Pryč", pruned)

    def test_coverage_rounds_down(self) -> None:
        source = {f"key_{index}" for index in range(300)}
        self.assertEqual(CHECKER.coverage_percent(source, ["key_1", "key_2", "key_3", "gone"]), 1)
        self.assertEqual(CHECKER.coverage_percent(source, sorted(source)), 100)

    def test_locale_tags_follow_the_picker(self) -> None:
        self.assertEqual(CHECKER.locale_tag("values-pt-rBR"), "pt-BR")
        self.assertEqual(CHECKER.locale_tag("values-te"), "te")


if __name__ == "__main__":
    unittest.main()
