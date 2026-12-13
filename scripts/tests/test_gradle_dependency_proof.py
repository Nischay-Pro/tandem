"""Tests for the Gradle dependency checksum proof."""

from __future__ import annotations

import contextlib
import importlib.util
import io
import sys
import unittest
from pathlib import Path
from unittest import mock

SCRIPT = Path(__file__).resolve().parents[1] / "gradle-dependency-proof.py"
SPEC = importlib.util.spec_from_file_location("gradle_dependency_proof", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
PROOF = importlib.util.module_from_spec(SPEC)
sys.modules["gradle_dependency_proof"] = PROOF
SPEC.loader.exec_module(PROOF)


def status(state, login="in-tandem-we-trust[bot]", context=PROOF.CONTEXT):
    return {"context": context, "state": state, "creator": {"login": login}}


def run(argv, paths, statuses=()):
    out = io.StringIO()
    with (
        mock.patch.object(sys, "stdin", io.StringIO("".join(f"{path}\n" for path in paths))),
        mock.patch.object(PROOF, "commit_statuses", return_value=list(statuses)),
        contextlib.redirect_stdout(out),
    ):
        PROOF.main(argv)
    return out.getvalue()


class DependencyFilesTest(unittest.TestCase):
    def test_dependency_declaring_files_match(self):
        paths = [
            "mobile/gradle/libs.versions.toml",
            "mobile/settings.gradle.kts",
            "mobile/wearApp/build.gradle.kts",
            "mobile/gradle.properties",
            "mobile/gradle/wrapper/gradle-wrapper.properties",
            "mobile/gradle/verification-metadata.xml",
            "mobile/gradle/verification-keyring.keys",
            "mobile/buildSrc/src/main/kotlin/Plugin.kt",
            "mobile/build-logic/settings.gradle.kts",
        ]
        self.assertEqual(PROOF.dependency_files(paths), paths)

    def test_other_files_do_not_match(self):
        paths = ["mobile/composeApp/src/commonMain/kotlin/App.kt", "docs/develop/testing.md", ".github/workflows/ci.yml"]
        self.assertEqual(PROOF.dependency_files(paths), [])


class ProofTest(unittest.TestCase):
    def test_the_newest_status_decides(self):
        self.assertTrue(PROOF.proven([status("success"), status("failure")]))
        self.assertFalse(PROOF.proven([status("pending"), status("success")]))
        self.assertFalse(PROOF.proven([status("success", context="other")]))

    def test_only_the_workflow_can_post_the_proof(self):
        self.assertFalse(PROOF.proven([status("success", login="someone")]))
        self.assertFalse(PROOF.proven([status("success", login="github-actions[bot]")]))
        self.assertFalse(PROOF.proven([status("success", login="github-actions[bot]"), status("success")]))

    def test_changed_prints_whether_dependency_files_changed(self):
        self.assertEqual(run(["changed"], ["mobile/gradle/libs.versions.toml"]), "true\n")
        self.assertEqual(run(["changed"], ["README.md"]), "false\n")

    def test_needed_is_true_only_for_unproven_dependency_changes(self):
        argv = ["needed", "--repo", "o/r", "--sha", "abc"]
        self.assertEqual(run(argv, ["mobile/build.gradle.kts"]), "true\n")
        self.assertEqual(run(argv, ["mobile/build.gradle.kts"], [status("success")]), "false\n")
        self.assertEqual(run(argv, ["README.md"]), "false\n")

    def test_check_passes_without_dependency_changes(self):
        self.assertIn("no checksum regeneration", run(["check", "--repo", "o/r", "--sha", "abc"], ["README.md"]))

    def test_check_needs_the_status_when_dependencies_changed(self):
        argv = ["check", "--repo", "o/r", "--sha", "abc"]
        self.assertIn("has a successful", run(argv, ["mobile/build.gradle.kts"], [status("success")]))
        with self.assertRaises(SystemExit) as raised:
            run(argv, ["mobile/build.gradle.kts"], [status("pending")])
        self.assertIn("regenerates the checksums", str(raised.exception.code))


if __name__ == "__main__":
    unittest.main()
