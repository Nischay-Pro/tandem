"""Regression tests for the npm licence check."""

from __future__ import annotations

import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-licenses.py"
SPEC = importlib.util.spec_from_file_location("check_licenses", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
CHECKER = importlib.util.module_from_spec(SPEC)
sys.modules["check_licenses"] = CHECKER
SPEC.loader.exec_module(CHECKER)


class LicensesTest(unittest.TestCase):
    def test_spdx_expressions(self) -> None:
        for expression in ("MIT", "(MIT OR CC0-1.0)", "EPL-2.0 OR GPL-3.0-or-later", "Apache-2.0 AND MIT", "GPL-3.0+"):
            self.assertTrue(CHECKER.allowed(expression), expression)
        for expression in ("MPL-1.1", "Apache-2.0 AND MPL-1.1", "GPL-2.0-only", "SSPL-1.0", "(MIT", "Unknown", ""):
            self.assertFalse(CHECKER.allowed(expression), expression)

    def test_reports_incompatible_packages(self) -> None:
        report = {
            "MIT": [{"name": "fine", "versions": ["1.0.0"], "paths": []}],
            "SSPL-1.0": [{"name": "server", "versions": ["2.0.0"], "paths": []}],
        }
        self.assertEqual(CHECKER.violations(report), ["server 2.0.0: SSPL-1.0"])

    def test_reads_an_mit_licence_file_when_the_field_is_missing(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            package = Path(directory)
            (package / "LICENSE").write_text(
                "The MIT License\n\nPermission is hereby granted, free of charge, to any person ...\n"
                'THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND.\n',
                encoding="utf-8",
            )
            report = {"Unknown": [{"name": "old", "versions": ["0.1.0"], "paths": [str(package)]}]}
            self.assertEqual(CHECKER.violations(report), [])
            (package / "LICENSE").write_text("All rights reserved.\n", encoding="utf-8")
            self.assertEqual(CHECKER.violations(report), ["old 0.1.0: Unknown"])


if __name__ == "__main__":
    unittest.main()
