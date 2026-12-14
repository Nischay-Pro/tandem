#!/usr/bin/env python3
"""Exercise the pre-release dependency check on small fixture trees."""

from __future__ import annotations

import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPTS = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("check_prerelease_under_test", SCRIPTS / "check-prerelease-dependencies.py")
assert spec is not None and spec.loader is not None
CHECK = importlib.util.module_from_spec(spec)
sys.modules["check_prerelease_under_test"] = CHECK
spec.loader.exec_module(CHECK)


class PrereleaseVersionTests(unittest.TestCase):
    def test_flags_prerelease_markers(self) -> None:
        for version in (
            "1.0.0-SNAPSHOT",
            "1.8.0-alpha01",
            "2.0.0-beta.3",
            "1.12.0-rc02",
            "3.0.0-RC",
            "2.4.0-dev-123",
            "5.0.0-M1",
            "1.0.0-milestone2",
            "2024.1-eap",
            "1.0.0-preview.1",
            "19.0.0-canary-abc",
            "26.0.0-nightly",
            "1.2.0b1",
            "2.0rc1",
            "1.0.dev3",
            "9.0-rc-1",
        ):
            with self.subTest(version=version):
                self.assertTrue(CHECK.is_prerelease(version))

    def test_accepts_stable_versions(self) -> None:
        for version in (
            "2.4.21",
            "^3.10.2",
            "17-robolectric-16653203-i7",
            "15-robolectric-14663667-2-i7",
            "1.0.0",
            "8.23.1",
            "20.0.1",
            "0.1.2",
            "2026.12.0",
            "1.87",
        ):
            with self.subTest(version=version):
                self.assertFalse(CHECK.is_prerelease(version))


class PrereleaseFileTests(unittest.TestCase):
    def tree(self, files: dict[str, str]) -> Path:
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        root = Path(directory.name)
        for path, text in files.items():
            (root / path).parent.mkdir(parents=True, exist_ok=True)
            (root / path).write_text(text, encoding="utf-8")
        return root

    def test_reads_every_declaration_kind(self) -> None:
        root = self.tree(
            {
                CHECK.VERSION_CATALOG: (
                    '[versions]\nkotlin = "2.4.21"\nwork = "2.13.0-alpha01"\n'
                    '[libraries]\nstable = { module = "a:b", version.ref = "kotlin" }\n'
                    'inline = { module = "a:c", version = "1.0.0-beta02" }\nshort = "a:d:3.0.0-rc1"\n'
                    '[plugins]\nplugin = { id = "p", version = "1.0-SNAPSHOT" }\n'
                ),
                CHECK.GRADLE_WRAPPER: "distributionUrl=https\\://services.gradle.org/distributions/gradle-10.0-rc-1-bin.zip\n",
                "package.json": '{"packageManager": "pnpm@12.0.0-beta.1", "devDependencies": {"eslint": "10.16.0"}}',
                "website/package.json": '{"dependencies": {"react": "^19.3.1"}, "overrides": {"glob": "^14.0.0-rc.1"}}',
                "fdroid/tools/requirements.txt": "fdroidserver==2.4.0a1 \\\n    --hash=sha256:00\nclick==8.5.1\n",
            }
        )
        self.assertEqual(
            CHECK.violations(root),
            [
                "mobile/gradle/libs.versions.toml: work 2.13.0-alpha01",
                "mobile/gradle/libs.versions.toml: inline 1.0.0-beta02",
                "mobile/gradle/libs.versions.toml: short 3.0.0-rc1",
                "mobile/gradle/libs.versions.toml: plugin 1.0-SNAPSHOT",
                "mobile/gradle/wrapper/gradle-wrapper.properties: gradle 10.0-rc-1",
                "package.json: pnpm 12.0.0-beta.1",
                "website/package.json: glob ^14.0.0-rc.1",
                "fdroid/tools/requirements.txt: fdroidserver 2.4.0a1",
            ],
        )

    def test_ignores_the_package_manager_hash(self) -> None:
        root = self.tree({"package.json": '{"packageManager": "pnpm@12.16.1+sha512.091d1dee3a"}'})
        self.assertEqual(CHECK.violations(root), [])

    def test_reads_versions_written_in_gradle_scripts(self) -> None:
        root = self.tree(
            {
                "mobile/composeApp/build.gradle.kts": (
                    'implementation("org.jetbrains.compose.ui:ui:1.13.0-beta01")\n'
                    'implementation("org.jetbrains.compose.runtime:runtime:1.12.2")\n'
                    'implementation(project(":data"))\n'
                    'implementation(libs.composeAnimation)\n'
                ),
                "mobile/settings.gradle.kts": 'plugins { id("org.example.resolver") version "2.0-rc1" }\n',
                "mobile/data/build/generated/build.gradle.kts": 'implementation("a:b:1.0-SNAPSHOT")\n',
            }
        )
        self.assertEqual(
            CHECK.violations(root),
            [
                "mobile/composeApp/build.gradle.kts: org.jetbrains.compose.ui:ui 1.13.0-beta01",
                "mobile/settings.gradle.kts: org.example.resolver 2.0-rc1",
            ],
        )

    def test_allowlist_skips_listed_entries(self) -> None:
        root = self.tree({"package.json": '{"dependencies": {"next-thing": "1.0.0-rc.1"}}'})
        original = CHECK.ALLOWED
        CHECK.ALLOWED = frozenset({"package.json: next-thing 1.0.0-rc.1"})
        self.addCleanup(setattr, CHECK, "ALLOWED", original)
        self.assertEqual(CHECK.violations(root), [])

    def test_allowlist_pins_the_listed_version(self) -> None:
        root = self.tree({"package.json": '{"dependencies": {"next-thing": "1.0.0-rc.2"}}'})
        original = CHECK.ALLOWED
        CHECK.ALLOWED = frozenset({"package.json: next-thing 1.0.0-rc.1"})
        self.addCleanup(setattr, CHECK, "ALLOWED", original)
        self.assertEqual(CHECK.violations(root), ["package.json: next-thing 1.0.0-rc.2"])

    def test_repository_is_clean(self) -> None:
        self.assertEqual(CHECK.violations(), [])


if __name__ == "__main__":
    unittest.main()
