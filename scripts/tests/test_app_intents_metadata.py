#!/usr/bin/env python3
"""Exercise the App Intents metadata guard with Xcode-shaped extract.actionsdata files."""

from __future__ import annotations

import json
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CHECKER = ROOT / "scripts" / "check-app-intents-metadata.py"


def actions(description: str) -> dict:
    return {
        "actions": {
            "AskTandemIntent": {
                "identifier": "AskTandemIntent",
                "mangledTypeName": "12TandemAppleKit15AskTandemIntentV",
                "fullyQualifiedTypeName": "TandemAppleKit.AskTandemIntent",
                "mangledTypeNameByBundleIdentifier": {"app.tandemforactual.ios": "12TandemAppleKit15AskTandemIntentV"},
                "systemProtocols": ["com.apple.link.systemProtocol.SessionStarting"],
                "title": {"key": "Ask Tandem"},
                "descriptionMetadata": {"descriptionText": {"key": description}},
                "parameters": [{"name": "appleQuestion", "title": {"key": "Question"}}],
            }
        },
        "autoShortcuts": [
            {
                "actionIdentifier": "AskTandemIntent",
                "phraseTemplates": [{"key": "Ask ${applicationName}"}],
                "shortTitle": {"key": "Ask Tandem"},
                "systemImageName": "apple.logo",
            }
        ],
        "generator": {"name": "xcode-tools", "version": "17F113"},
    }


class AppIntentsMetadataTests(unittest.TestCase):
    def run_checker(self, target: Path) -> subprocess.CompletedProcess[str]:
        return subprocess.run(
            [sys.executable, str(CHECKER), str(target)], capture_output=True, text=True, check=False
        )

    def make_app(self, root: Path, description: str) -> Path:
        app = root / "TandemForActual.app"
        for bundle in (app, app / "PlugIns" / "TandemWidgets.appex"):
            metadata = bundle / "Metadata.appintents"
            metadata.mkdir(parents=True)
            (metadata / "extract.actionsdata").write_text(json.dumps(actions("Answers a budget question.")))
            (metadata / "version.json").write_text(json.dumps({"version": "1.0"}))
        (app / "PlugIns/TandemWidgets.appex/Metadata.appintents/extract.actionsdata").write_text(
            json.dumps(actions(description))
        )
        return app

    def test_passes_when_only_identifiers_mention_apple(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            result = self.run_checker(self.make_app(Path(directory), "Uses on-device intelligence."))
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("Checked 2", result.stdout)

    def test_fails_on_a_readable_string_with_apple(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            result = self.run_checker(self.make_app(Path(directory), "Needs Apple Intelligence."))
        self.assertEqual(result.returncode, 1)
        self.assertIn("TandemWidgets.appex/Metadata.appintents/extract.actionsdata", result.stderr)
        self.assertIn("descriptionMetadata.descriptionText.key = 'Needs Apple Intelligence.'", result.stderr)
        self.assertNotIn("apple.logo", result.stderr)

    def test_reads_an_ipa(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            ipa = Path(directory) / "Tandem.ipa"
            with zipfile.ZipFile(ipa, "w") as archive:
                archive.writestr(
                    "Payload/TandemForActual.app/Metadata.appintents/extract.actionsdata",
                    json.dumps(actions("Shows what's APPLEcart left.")),
                )
            result = self.run_checker(ipa)
        self.assertEqual(result.returncode, 1)
        self.assertIn("Payload/TandemForActual.app/Metadata.appintents/extract.actionsdata", result.stderr)

    def test_fails_without_metadata(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            app = Path(directory) / "TandemForActual.app"
            app.mkdir()
            result = self.run_checker(app)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("No Metadata.appintents/extract.actionsdata", result.stderr)


if __name__ == "__main__":
    unittest.main()
