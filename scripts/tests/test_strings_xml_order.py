"""Regression tests for natural ordering of mobile string resources."""

from __future__ import annotations

import importlib.util
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-strings-xml-order.py"
SPEC = importlib.util.spec_from_file_location("check_strings_xml_order", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
CHECKER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CHECKER)


class StringsXmlOrderTest(unittest.TestCase):
    def test_digit_runs_sort_numerically(self) -> None:
        names = [f"resource_{number}" for number in (1, 10, 2, 3, 4, 5, 6, 7, 8, 9, 11, 12)]

        self.assertEqual(
            sorted(names, key=CHECKER.resource_sort_key),
            [f"resource_{number}" for number in range(1, 13)],
        )


if __name__ == "__main__":
    unittest.main()
