#!/usr/bin/env python3
"""Exercise the check that macOS app builds use the Linux-generated icon pack."""

from __future__ import annotations

import importlib.util
import sys
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "check-macos-icon-pack.py"
spec = importlib.util.spec_from_file_location("macos_icon_pack_under_test", SCRIPT)
assert spec is not None and spec.loader is not None
CHECK = importlib.util.module_from_spec(spec)
sys.modules["macos_icon_pack_under_test"] = CHECK
spec.loader.exec_module(CHECK)

DOWNLOAD = """      - name: Download merchant icon resources
        uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8.0.2
        with:
          name: icons
          path: mobile/composeApp/build/generated/thesvg-icon-pack/composeResources
"""
ENV = """    env:
      TANDEM_PREGENERATED_ICON_PACK: "true"
"""
GRADLE = "./gradlew :composeApp:linkDebugFrameworkIosArm64"


def workflow(runner: str, env: str, download: str, run: str = GRADLE) -> str:
    return f"""name: Test
on: push
jobs:
  build:
    runs-on: {runner}
{env}    steps:
{download}      - run: {run}
"""


class MacosIconPackTests(unittest.TestCase):
    def check(self, text: str) -> list[str]:
        return CHECK.problems(Path("test.yml"), text)

    def test_accepts_a_macos_build_with_the_pregenerated_pack(self) -> None:
        self.assertEqual(self.check(workflow("xcode-27", ENV, DOWNLOAD)), [])

    def test_rejects_a_macos_build_without_the_variable(self) -> None:
        errors = self.check(workflow("xcode-27", "", DOWNLOAD))
        self.assertEqual(len(errors), 1)
        self.assertIn("TANDEM_PREGENERATED_ICON_PACK", errors[0])

    def test_rejects_a_macos_build_without_the_download(self) -> None:
        errors = self.check(workflow("macos-26", ENV, ""))
        self.assertEqual(len(errors), 1)
        self.assertIn("downloading the icon pack", errors[0])

    def test_rejects_a_download_into_another_path(self) -> None:
        download = DOWNLOAD.replace("thesvg-icon-pack/composeResources", "elsewhere")
        self.assertEqual(len(self.check(workflow("xcode-27", ENV, download))), 1)

    def test_checks_every_way_of_building_the_app(self) -> None:
        for run in ("xcodebuild build", "bash scripts/build-ios-ipa.sh out.ipa 1", "cd mobile && ./gradlew help"):
            with self.subTest(run=run):
                self.assertEqual(len(self.check(workflow("xcode-27", "", "", run))), 2)

    def test_ignores_linux_jobs_and_macos_jobs_that_do_not_build(self) -> None:
        self.assertEqual(self.check(workflow("ubuntu-26.04", "", "")), [])
        self.assertEqual(self.check(workflow("xcode-27", "", "", "bash scripts/upload-ios-testflight.sh app.ipa")), [])

    def test_ignores_commented_lines(self) -> None:
        text = workflow("xcode-27", "", "", "echo hi").replace("      - run: echo hi", "      # ./gradlew\n      - run: echo hi")
        self.assertEqual(self.check(text), [])

    def test_accepts_the_repository_workflows(self) -> None:
        self.assertEqual(CHECK.main([]), 0)


if __name__ == "__main__":
    unittest.main()
