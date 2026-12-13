"""Regression tests for the unused strings guard."""

from __future__ import annotations

import importlib.util
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-unused-strings.py"
SPEC = importlib.util.spec_from_file_location("check_unused_strings", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
CHECKER = importlib.util.module_from_spec(SPEC)
sys.modules["check_unused_strings"] = CHECKER
SPEC.loader.exec_module(CHECKER)

COMPOSE = """<resources>
    <string name="budget">Budget</string>
    <string name="unused">Unused</string>
    <plurals name="days"><item quantity="other">%d days</item></plurals>
    <plurals name="old_days"><item quantity="other">%d</item></plurals>
</resources>
"""
LOCALE = """<resources>
    <string name="budget">Rozpočet</string>
    <string name="unused">Nepoužito</string>
    <plurals name="old_days"><item quantity="other">%d</item></plurals>
</resources>
"""
ANDROID = """<resources>
    <string name="app_name">Tandem</string>
    <string name="channel">Channel</string>
    <plurals name="conflicts"><item quantity="other">%d</item></plurals>
    <string name="leftover">Leftover</string>
</resources>
"""
FILES = {
    "mobile/composeApp/src/commonMain/composeResources/values/strings.xml": COMPOSE,
    "mobile/composeApp/src/commonMain/composeResources/values-cs/strings.xml": LOCALE,
    "mobile/composeApp/src/commonMain/kotlin/Screen.kt": (
        "val a = Res.string.budget\nval b = Res.plurals.days\nval c = Res.string.old_days\n"
    ),
    "mobile/androidApp/src/main/res/values/strings.xml": ANDROID,
    "mobile/androidApp/src/main/AndroidManifest.xml": '<application android:label="@string/app_name" />\n',
    "mobile/androidApp/src/main/kotlin/Notify.kt": "val a = R.string.channel\nval b = R.plurals.conflicts\n",
    "mobile/wearApp/src/main/kotlin/Watch.kt": "val a = R.string.leftover\n",
}


class UnusedStringsTest(unittest.TestCase):
    def repository(self) -> Path:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        root = Path(directory.name)
        for name, text in FILES.items():
            (root / name).parent.mkdir(parents=True, exist_ok=True)
            (root / name).write_text(text, encoding="utf-8")
        subprocess.run(["git", "init", "-q"], cwd=root, check=True)
        subprocess.run(["git", "add", "-A"], cwd=root, check=True)
        return root

    def test_reports_strings_and_plurals_nothing_references(self) -> None:
        found = CHECKER.unused(self.repository())
        self.assertEqual({catalog.scope: names for catalog, names in found.items()},
                         {"mobile": ["unused", "old_days"], "mobile/androidApp": ["leftover"]})

    def test_a_string_reference_does_not_count_for_a_plural_of_that_name(self) -> None:
        self.assertEqual(CHECKER.references("Res.string.old_days", CHECKER.COMPOSE_REFERENCE), {("string", "old_days")})

    def test_resource_and_code_references_both_count(self) -> None:
        self.assertEqual(
            CHECKER.references('R.plurals.a @string/b R.array.c', CHECKER.ANDROID_REFERENCE),
            {("plurals", "a"), ("string", "b"), ("array", "c")},
        )

    def test_removal_drops_the_string_from_english_and_translations(self) -> None:
        pruned = CHECKER.without(LOCALE, {"unused", "old_days"})
        self.assertEqual(CHECKER.resources(pruned), [("string", "budget")])
        self.assertNotIn("Nepoužito", pruned)


if __name__ == "__main__":
    unittest.main()
