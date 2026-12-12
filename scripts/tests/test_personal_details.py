#!/usr/bin/env python3
"""Exercise the personal details check on small text samples."""

from __future__ import annotations

import importlib.util
import sys
import unittest
from pathlib import Path


SCRIPTS = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("check_personal_details_under_test", SCRIPTS / "check-personal-details.py")
assert spec is not None and spec.loader is not None
CHECK = importlib.util.module_from_spec(spec)
sys.modules[spec.name] = CHECK
spec.loader.exec_module(CHECK)

PERSONAL_DOMAIN = "nischay" + ".pro"
AT = "@"
PLUS = "+"


def kinds(text: str) -> list[str]:
    return [kind for _, kind in CHECK.scan_text(text)]


class HostnameTest(unittest.TestCase):
    def test_flags_private_subdomains_and_the_apex(self) -> None:
        self.assertEqual(kinds(f"server_name budget.{PERSONAL_DOMAIN};"), ["personal hostname"])
        self.assertEqual(kinds(f"https://Demo.{PERSONAL_DOMAIN.upper()}/x"), ["personal hostname"])
        self.assertEqual(kinds(f"see {PERSONAL_DOMAIN} now"), ["personal hostname"])

    def test_allows_the_public_site(self) -> None:
        self.assertEqual(kinds(f"https://tandem.{PERSONAL_DOMAIN}/docs"), [])

    def test_reports_the_line_number(self) -> None:
        self.assertEqual(CHECK.scan_text(f"a\nb\nhost: api.{PERSONAL_DOMAIN}\n"), [(3, "personal hostname")])


class EmailTest(unittest.TestCase):
    def test_flags_real_looking_addresses(self) -> None:
        self.assertEqual(kinds(f"contact: someone{AT}gmail.com"), ["email address"])
        self.assertEqual(kinds(f"mailto:someone{AT}company.io"), ["email address"])

    def test_allows_reserved_domains_and_noreply(self) -> None:
        for address in (
            f"alex{AT}example.com",
            f"a{AT}mail.example.org",
            f"b{AT}example.net",
            f"ci{AT}example.invalid",
            f"p{AT}budget.example",
            f"noreply{AT}anthropic.com",
            f"1+bot{AT}users.noreply.github.com",
        ):
            self.assertEqual(kinds(address), [], address)

    def test_allows_explicit_allowlist(self) -> None:
        self.assertEqual(kinds(f"From: <orders{AT}lakesidebooks.co.uk>"), [])

    def test_ignores_kotlin_labels_package_versions_and_url_userinfo(self) -> None:
        self.assertEqual(kinds(f"this{AT}MainActivity.window"), [])
        self.assertEqual(kinds(f"typescript{AT}6.0.3"), [])
        self.assertEqual(kinds(f"https://user{AT}bank.com/i.png"), [])
        self.assertEqual(kinds(f"https://user:pass{AT}rates.host.com/v2"), [])

    def test_exempts_emails_only_in_the_gradle_keyring(self) -> None:
        uid = f"uid    Some Maintainer <maintainer{AT}gmail.com>"
        keyring = "mobile/gradle/verification-keyring.keys"
        self.assertEqual(CHECK.scan_text(uid, keyring), [])
        self.assertEqual(CHECK.scan_text(uid, "mobile/gradle/other.keys"), [(1, "email address")])
        self.assertEqual(CHECK.scan_text(uid, "app/" + keyring), [(1, "email address")])
        self.assertEqual(CHECK.scan_text(uid), [(1, "email address")])
        self.assertEqual(CHECK.scan_text(f"host api.{PERSONAL_DOMAIN}", keyring), [(1, "personal hostname")])


class PhoneTest(unittest.TestCase):
    def test_flags_international_numbers(self) -> None:
        self.assertEqual(kinds(f"call {PLUS}44 20 7946 0958"), ["phone number"])
        self.assertEqual(kinds(f"tel: {PLUS}1-555-010-9999"), ["phone number"])
        self.assertEqual(kinds(f'"{PLUS}919876543210"'), ["phone number"])

    def test_ignores_versions_hashes_amounts_and_arithmetic(self) -> None:
        for text in (
            "version 1.2.3+20261209",
            "sha512-abc+12345678901/xyz==",
            "balance +1,234,567.89",
            "+12.5% growth",
            "x = y+123456789",
            "+1234567",
            "+1234567890123456789",
        ):
            self.assertEqual(kinds(text), [], text)


class SkipTest(unittest.TestCase):
    def test_skips_lockfiles_and_generated_dirs(self) -> None:
        self.assertTrue(CHECK.is_skipped("pnpm-lock.yaml"))
        self.assertTrue(CHECK.is_skipped("mobile/gradle/libs.lockfile"))
        self.assertTrue(CHECK.is_skipped("website/build/index.html"))
        self.assertTrue(CHECK.is_skipped("node_modules/x/README.md"))
        self.assertFalse(CHECK.is_skipped("docs/README.md"))

    def test_skips_binary_and_non_utf8_content(self) -> None:
        self.assertIsNone(CHECK.decode_text(b"\x89PNG\0\0"))
        self.assertIsNone(CHECK.decode_text(b"\xff\xfe"))
        self.assertEqual(CHECK.decode_text(b"plain"), "plain")


if __name__ == "__main__":
    unittest.main()
