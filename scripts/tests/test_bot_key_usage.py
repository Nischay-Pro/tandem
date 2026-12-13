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


def locations(found):
    return [item.split(" ", 2)[1] if ": " in item else item for item in found]


class BotKeyUsageTest(unittest.TestCase):
    def test_the_commit_job_may_use_the_key(self):
        self.assertEqual(check({GUARD.ALLOWED_FILE: ALLOWED}), [])

    def test_another_job_in_the_same_file_fails(self):
        text = ALLOWED.replace("      - run: echo done", "      - run: echo ${{ secrets.TANDEM_BOT_KEY }}")
        self.assertEqual(locations(check({GUARD.ALLOWED_FILE: text})), ["jobs.relabel.steps[0].run"])

    def test_outside_the_jobs_fails(self):
        text = "env:\n  KEY: ${{ secrets.TANDEM_BOT_KEY }}\n" + ALLOWED
        self.assertEqual(locations(check({GUARD.ALLOWED_FILE: text})), ["env.KEY"])

    def test_flow_style_quoted_and_anchored_jobs_are_not_the_commit_job(self):
        flow = "  evil: {runs-on: ubuntu-latest, environment: tandem-bot, steps: [{run: echo}]}\n"
        quoted = '  "evil":\n    environment: tandem-bot\n    steps:\n      - run: echo "${{ secrets.TANDEM_BOT_KEY }}"\n'
        anchored = "  evil: &x\n    environment: tandem-bot\n    steps:\n      - run: echo\n"
        for job in (flow, quoted, anchored):
            text = ALLOWED.replace("  relabel:\n", job + "  relabel:\n")
            self.assertIn("jobs.evil.environment", locations(check({GUARD.ALLOWED_FILE: text})), job)

    def test_an_alias_of_the_commit_job_elsewhere_fails(self):
        text = ALLOWED.replace("  commit:\n", "  commit: &c\n") + "  copy: *c\n"
        self.assertIn("jobs.copy.environment", locations(check({GUARD.ALLOWED_FILE: text})))

    def test_other_files_and_any_mention_fail(self):
        found = check(
            {
                ".github/workflows/ci.yml": "jobs:\n  commit:\n    env:\n      ID: ${{ vars.TANDEM_BOT_CLIENT_ID }}\n",
                ".github/actions/x/action.yml": "runs:\n  env:\n    TANDEM_BOT_KEY: x\n",
                ".github/workflows/other.yml": "jobs:\n  a:\n    environment: Tandem-Bot\n",
                ".github/notes.txt": "uses TANDEM_BOT_KEY\n",
            }
        )
        self.assertEqual(
            found,
            [
                ".github/actions/x/action.yml: runs.env.TANDEM_BOT_KEY mentions the bot App",
                ".github/notes.txt: mentions the bot App or reads secrets by a computed name",
                ".github/workflows/ci.yml: jobs.commit.env.ID mentions the bot App",
                ".github/workflows/other.yml: jobs.a.environment mentions the bot App",
            ],
        )

    def test_computed_or_whole_secret_reads_fail_even_in_the_commit_job(self):
        for expression in (
            "${{ toJSON(secrets) }}",
            "${{ toJSON(secrets.*) }}",
            "${{ join(secrets.*, ',') }}",
            "${{ secrets[format('{0}{1}', 'A', 'B')] }}",
        ):
            text = ALLOWED.replace("          private-key: ${{ secrets.TANDEM_BOT_KEY }}", f"          private-key: {expression}")
            self.assertEqual(locations(check({GUARD.ALLOWED_FILE: text})), ["jobs.commit.steps[0].with.private-key"], expression)

    def test_a_built_environment_name_fails(self):
        text = "jobs:\n  a:\n    environment: ${{ format('tandem-{0}', 'bot') }}\n"
        self.assertEqual(locations(check({".github/workflows/x.yml": text})), ["jobs.a.environment"])
        mapped = "jobs:\n  a:\n    environment:\n      name: ${{ format('{0}', 'x') }}\n"
        self.assertEqual(locations(check({".github/workflows/x.yml": mapped})), ["jobs.a.environment.name"])

    def test_inherited_secrets_only_reach_local_workflows(self):
        local = "jobs:\n  a:\n    uses: ./.github/workflows/b.yml\n    secrets: inherit\n"
        self.assertEqual(check({".github/workflows/x.yml": local}), [])
        remote = "jobs:\n  a:\n    uses: someone/repo/.github/workflows/b.yml@v1\n    secrets: inherit\n"
        self.assertEqual(locations(check({".github/workflows/x.yml": remote})), ["jobs.a.secrets"])

    def test_yaml_that_does_not_parse_fails(self):
        self.assertEqual(locations(check({".github/workflows/x.yml": "jobs: [\n"})), ["does"])

    def test_main_exits_with_the_locations(self):
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / ".github/workflows/x.yml"
            path.parent.mkdir(parents=True)
            path.write_text("env:\n  K: ${{ secrets.TANDEM_BOT_KEY }}\n", encoding="utf-8")
            with self.assertRaises(SystemExit) as raised:
                GUARD.main([root])
            self.assertIn(".github/workflows/x.yml: env.K", str(raised.exception.code))

    def test_the_repository_passes(self):
        self.assertEqual(GUARD.violations(ROOT), [])


if __name__ == "__main__":
    unittest.main()
