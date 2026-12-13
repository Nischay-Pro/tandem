#!/usr/bin/env python3
"""Exercise the PR type labels and the release notes cleanup."""

from __future__ import annotations

import importlib.util
import subprocess
import sys
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "conventional-title.py"
spec = importlib.util.spec_from_file_location("conventional_title_under_test", SCRIPT)
assert spec is not None and spec.loader is not None
TITLE = importlib.util.module_from_spec(spec)
sys.modules["conventional_title_under_test"] = TITLE
spec.loader.exec_module(TITLE)


class TypeLabelTests(unittest.TestCase):
    def test_maps_types_to_labels(self) -> None:
        for title, label in (
            ("feat(mobile): add budget privacy mode", "enhancement"),
            ("fix: keep the sync banner visible", "bug"),
            ("perf(data): load the month in one query", "performance"),
            ("fix(security): reject unsigned backups", "security"),
            ("security: rotate the signing key", "security"),
            ("feat!: drop the old sign-in", "enhancement"),
            ("ci: add PR test APKs", "internal"),
            ("build(deps): bump kotlin", "internal"),
            ("chore: tidy", "internal"),
            ("refactor(mobile): split the screen", "internal"),
            ("test: cover sync", "internal"),
            ("docs: explain backups", "internal"),
        ):
            with self.subTest(title=title):
                self.assertEqual(TITLE.type_label(title), label)

    def test_ignores_titles_without_a_type(self) -> None:
        self.assertIsNone(TITLE.type_label("Add budget privacy mode"))

    def test_lists_every_type_label(self) -> None:
        self.assertEqual(set(TITLE.LABELS), {*TITLE.TYPE_LABELS.values(), TITLE.INTERNAL})


class ReleaseNotesTests(unittest.TestCase):
    def test_rewrites_pull_request_lines(self) -> None:
        notes = (
            "## What's Changed\n"
            "### New\n"
            "* feat(mobile): offer to turn on extension sync by @someone in https://github.com/o/r/pull/983\n"
            "### Fixes\n"
            "* fix: wrap widget text by @someone in https://github.com/o/r/pull/971\n"
            "* Keep plain titles by @someone in https://github.com/o/r/pull/970\n"
            "\n**Full Changelog**: https://github.com/o/r/compare/a...b\n"
        )
        self.assertEqual(
            TITLE.rewrite_notes(notes),
            "## What's Changed\n"
            "### New\n"
            "* Offer to turn on extension sync by @someone in https://github.com/o/r/pull/983\n"
            "### Fixes\n"
            "* Wrap widget text by @someone in https://github.com/o/r/pull/971\n"
            "* Keep plain titles by @someone in https://github.com/o/r/pull/970\n"
            "\n**Full Changelog**: https://github.com/o/r/compare/a...b\n",
        )

    def test_command_line(self) -> None:
        def run(*args: str, text: str = "") -> subprocess.CompletedProcess[str]:
            return subprocess.run([sys.executable, str(SCRIPT), *args], input=text, capture_output=True, text=True, check=False)

        self.assertEqual(run("label", "fix: a thing").stdout, "bug\n")
        self.assertEqual(run("label", "no type").stdout, "")
        self.assertIn("security", run("labels").stdout.split())
        self.assertEqual(run("notes", text="* perf: faster by @a in https://x/1\n").stdout, "* Faster by @a in https://x/1\n")
        self.assertEqual(run().returncode, 2)


if __name__ == "__main__":
    unittest.main()
