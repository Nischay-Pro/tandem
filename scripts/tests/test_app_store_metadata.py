#!/usr/bin/env python3
"""Exercise the App Store listing guard on copies of the real listing."""

from __future__ import annotations

import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CHECKER = ROOT / "scripts" / "check-app-store-metadata.py"
LISTING = ROOT / "fastlane" / "metadata" / "ios"


class AppStoreMetadataTests(unittest.TestCase):
    def setUp(self) -> None:
        self.directory = tempfile.TemporaryDirectory()
        self.metadata = Path(self.directory.name) / "ios"
        shutil.copytree(LISTING, self.metadata)

    def tearDown(self) -> None:
        self.directory.cleanup()

    def write(self, name: str, text: str) -> None:
        (self.metadata / name).write_text(text + "\n", encoding="utf-8")

    def run_checker(self) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            [sys.executable, str(CHECKER), str(self.metadata)], capture_output=True, text=True, check=False
        )

    def assert_fails(self, message: str) -> None:
        result = self.run_checker()
        self.assertEqual(result.returncode, 1, result.stdout)
        self.assertIn(message, result.stderr)

    def test_the_committed_listing_passes(self) -> None:
        result = self.run_checker()
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_counts_characters_not_bytes(self) -> None:
        self.write("en-US/subtitle.txt", "’" * 30)
        self.assertEqual(self.run_checker().returncode, 0)
        self.write("en-US/subtitle.txt", "’" * 31)
        self.assert_fails("subtitle.txt has 31 characters; App Store Connect allows 30.")

    def test_rejects_apple_in_any_case(self) -> None:
        self.write("en-US/promotional_text.txt", "Works on your APPLE Watch.")
        self.assert_fails('promotional_text.txt contains "apple"')

    def test_rejects_long_keywords_and_name_words(self) -> None:
        self.write("en-US/keywords.txt", "envelope," + "x" * 92)
        self.assert_fails("keywords.txt has 101 characters")
        self.write("en-US/keywords.txt", "envelope,budget planner")
        self.assert_fails("repeats words from the name: budget")
        self.write("en-US/keywords.txt", "envelope, money")
        self.assert_fails("without spaces around commas")

    def test_rejects_other_platforms_and_prices(self) -> None:
        self.write("en-US/description.txt", "Also on Android.")
        self.assert_fails('names another platform ("Android")')
        self.write("en-US/description.txt", "Only $4.99 a year.")
        self.assert_fails('mentions a price ("$4")')

    def test_rejects_committed_reviewer_credentials(self) -> None:
        self.write("review_information/demo_password.txt", "secret")
        self.assert_fails("demo_password.txt must not be committed")

    def test_rejects_unknown_categories_and_plain_http(self) -> None:
        self.write("secondary_category.txt", "MONEY")
        self.write("en-US/support_url.txt", "http://example.com")
        result = self.run_checker()
        self.assertIn("secondary_category.txt isn't an App Store category id", result.stderr)
        self.assertIn("support_url.txt must be an https:// URL", result.stderr)


if __name__ == "__main__":
    unittest.main()
