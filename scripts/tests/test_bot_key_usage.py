"""Tests for the guard that keeps the bot App's key in the checksum regeneration's commit job."""

from __future__ import annotations

import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "check-bot-key-usage.py"
SPEC = importlib.util.spec_from_file_location("check_bot_key_usage", SCRIPT)
if SPEC is None or SPEC.loader is None:
    raise RuntimeError(f"cannot load {SCRIPT}")
GUARD = importlib.util.module_from_spec(SPEC)
sys.modules["check_bot_key_usage"] = GUARD
SPEC.loader.exec_module(GUARD)

ALLOWED = """name: regen
on: pull_request
jobs:
  target:
    runs-on: ubuntu-latest
    steps:
      - run: echo hi
  commit:
    environment: tandem-bot
    steps:
      - uses: actions/create-github-app-token@0000000000000000000000000000000000000000
        with:
          client-id: ${{ vars.TANDEM_BOT_CLIENT_ID || secrets.TANDEM_BOT_CLIENT_ID }}
          private-key: ${{ secrets.TANDEM_BOT_KEY }}
  relabel:
    steps:
      - run: echo done
"""


def check(files):
    with tempfile.TemporaryDirectory() as root:
        for name, text in files.items():
            path = Path(root) / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(text, encoding="utf-8")
        return GUARD.violations(root)


class BotKeyUsageTest(unittest.TestCase):
    def test_the_commit_job_may_use_the_key(self):
        self.assertEqual(check({GUARD.ALLOWED_FILE: ALLOWED}), [])

    def test_another_job_in_the_same_file_fails(self):
        text = ALLOWED.replace("      - run: echo done", "      - run: echo ${{ secrets.TANDEM_BOT_KEY }}")
        self.assertEqual(check({GUARD.ALLOWED_FILE: text}), [f"{GUARD.ALLOWED_FILE}:17"])

    def test_outside_the_jobs_fails(self):
        text = "env:\n  KEY: ${{ secrets.TANDEM_BOT_KEY }}\n" + ALLOWED
        self.assertEqual(check({GUARD.ALLOWED_FILE: text}), [f"{GUARD.ALLOWED_FILE}:2"])

    def test_other_files_and_any_mention_fail(self):
        found = check(
            {
                ".github/workflows/ci.yml": "jobs:\n  commit:\n    env:\n      ID: ${{ vars.TANDEM_BOT_CLIENT_ID }}\n",
                ".github/actions/x/action.yml": "# reads TANDEM_BOT_KEY\n",
                ".github/workflows/other.yml": "jobs:\n  a:\n    environment: Tandem-Bot\n",
            }
        )
        self.assertEqual(
            found, [".github/actions/x/action.yml:1", ".github/workflows/ci.yml:4", ".github/workflows/other.yml:3"]
        )

    def test_dumping_every_secret_fails_even_in_the_commit_job(self):
        text = ALLOWED.replace("      - run: echo hi", "      - run: echo '${{ toJSON(secrets) }}'")
        self.assertEqual(check({GUARD.ALLOWED_FILE: text}), [f"{GUARD.ALLOWED_FILE}:7"])

    def test_main_exits_with_the_locations(self):
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / ".github/workflows/x.yml"
            path.parent.mkdir(parents=True)
            path.write_text("env:\n  K: ${{ secrets.TANDEM_BOT_KEY }}\n", encoding="utf-8")
            with self.assertRaises(SystemExit) as raised:
                GUARD.main([root])
            self.assertIn(".github/workflows/x.yml:2", str(raised.exception.code))

    def test_the_repository_passes(self):
        self.assertEqual(GUARD.violations(ROOT), [])


if __name__ == "__main__":
    unittest.main()
