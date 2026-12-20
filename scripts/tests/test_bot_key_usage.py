"""Tests for the guard that keeps the bot App's key in its allowed jobs."""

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

REGEN = ".github/workflows/gradle-verification.yml"
REFRESH = ".github/workflows/baseline-profile.yml"
NODE_SYNC = ".github/workflows/dependabot-node-sync.yml"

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


VERBS = (" mentions", " reads", " has", " builds", " passes", " does", " spells")


def locations(found):
    result = []
    for item in found:
        rest = item.split(": ", 1)[1]
        result.append(rest[: min(rest.find(verb) for verb in VERBS if verb in rest)] if any(v in rest for v in VERBS) else rest)
    return result


def workflow(body):
    return {".github/workflows/x.yml": body}


class BotKeyUsageTest(unittest.TestCase):
    def test_the_baseline_refresh_job_may_use_the_key(self):
        refresh = ALLOWED.replace("  commit:\n", "  refresh:\n")
        self.assertEqual(check({REFRESH: refresh}), [])

    def test_the_dependabot_node_sync_job_may_use_the_key(self):
        sync = ALLOWED.replace("  commit:\n", "  sync:\n")
        self.assertEqual(check({NODE_SYNC: sync}), [])

    def test_only_the_named_job_of_each_allowed_file_may_use_the_key(self):
        self.assertIn("jobs > commit > environment", locations(check({REFRESH: ALLOWED})))
        refresh = ALLOWED.replace("  commit:\n", "  refresh:\n")
        self.assertIn("jobs > refresh > environment", locations(check({REGEN: refresh})))
        self.assertIn("jobs > refresh > environment", locations(check({".github/workflows/ci.yml": refresh})))

    def test_the_commit_job_may_use_the_key(self):
        self.assertEqual(check({REGEN: ALLOWED}), [])

    def test_another_job_in_the_same_file_fails(self):
        text = ALLOWED.replace("      - run: echo done", "      - run: echo ${{ secrets.TANDEM_BOT_KEY }}")
        self.assertEqual(locations(check({REGEN: text})), ["jobs > relabel > steps > 0 > run"])

    def test_outside_the_jobs_fails(self):
        text = "env:\n  KEY: ${{ secrets.TANDEM_BOT_KEY }}\n" + ALLOWED
        self.assertEqual(locations(check({REGEN: text})), ["env > KEY"])

    def test_flow_style_quoted_and_anchored_jobs_are_not_the_commit_job(self):
        flow = "  evil: {runs-on: ubuntu-latest, environment: tandem-bot, steps: [{run: echo}]}\n"
        quoted = '  "evil":\n    environment: tandem-bot\n    steps:\n      - run: echo "${{ secrets.TANDEM_BOT_KEY }}"\n'
        anchored = "  evil: &x\n    environment: tandem-bot\n    steps:\n      - run: echo\n"
        for job in (flow, quoted, anchored):
            text = ALLOWED.replace("  relabel:\n", job + "  relabel:\n")
            self.assertIn("jobs > evil > environment", locations(check({REGEN: text})), job)

    def test_an_alias_of_the_commit_job_elsewhere_fails(self):
        text = ALLOWED.replace("  commit:\n", "  commit: &c\n") + "  copy: *c\n"
        self.assertIn("jobs > copy > environment", locations(check({REGEN: text})))

    def test_a_key_with_a_dot_cannot_pose_as_the_commit_job(self):
        text = ALLOWED.replace("  relabel:\n", '  "commit.x":\n    environment: tandem-bot\n  relabel:\n')
        self.assertIn("jobs > commit.x > environment", locations(check({REGEN: text})))
        top = '"jobs.commit":\n  environment: tandem-bot\n' + ALLOWED
        self.assertIn("jobs.commit > environment", locations(check({REGEN: top})))

    def test_repeated_keys_fail_at_any_level(self):
        for body in (
            "jobs:\n  a:\n    environment: tandem-bot\n    environment: x\n",
            "jobs:\n  a:\n    runs-on: x\njobs:\n  b:\n    runs-on: y\n",
            "jobs:\n  a: {}\n  a: {}\n",
        ):
            self.assertIn("repeated key", check(workflow(body))[0], body)

    def test_merge_keys_still_work(self):
        body = "defaults: &d\n  runs-on: x\njobs:\n  a:\n    <<: *d\n    steps: []\n"
        self.assertEqual(check(workflow(body)), [])

    def test_only_core_tags_are_accepted(self):
        for body in (
            "jobs:\n  a:\n    environment: !!binary dGFuZGVtLWJvdA==\n",
            "jobs:\n  a: !!set {x: null}\n",
            "jobs:\n  a: !custom x\n",
        ):
            self.assertIn("does not parse as strict YAML", check(workflow(body))[0], body)
        self.assertEqual(check(workflow("on:\n  schedule:\n    - cron: 2026-01-01\n")), [])

    def test_an_environment_that_isnt_a_string_fails(self):
        self.assertEqual(locations(check(workflow("jobs:\n  a:\n    environment: 42\n"))), ["jobs > a > environment"])
        mapped = "jobs:\n  a:\n    environment:\n      name: [x]\n"
        self.assertEqual(locations(check(workflow(mapped))), ["jobs > a > environment"])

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
                ".github/actions/x/action.yml: runs > env > TANDEM_BOT_KEY mentions the bot App",
                ".github/notes.txt: mentions the bot App, reads secrets or vars other than by name, or never ends an expression",
                ".github/workflows/ci.yml: jobs > commit > env > ID mentions the bot App",
                ".github/workflows/other.yml: jobs > a > environment mentions the bot App",
            ],
        )

    def test_secrets_are_read_only_by_name_even_in_the_commit_job(self):
        for expression in (
            "${{ toJSON(secrets) }}",
            "${{ toJSON((secrets)) }}",
            "${{ toJSON(github && secrets) }}",
            "${{ toJSON(secrets.*) }}",
            "${{ join(secrets.*, ',') }}",
            "${{ secrets[format('{0}{1}', 'A', 'B')] }}",
            "${{ format('}}{0}', toJSON(secrets)) }}",
            "${{ format('it''s }}{0}', toJSON(secrets)) }}",
            "${{ secrets.A }} ${{ format('}}', toJSON(secrets)) }}",
            "${{ format('}}{0}', secrets.A",
            "${{ toJSON(vars) }}",
            "${{ vars[format('{0}', 'A')] }}",
            "${{ join(vars.*, ',') }}",
        ):
            text = ALLOWED.replace("          private-key: ${{ secrets.TANDEM_BOT_KEY }}", f"          private-key: {expression}")
            self.assertEqual(
                locations(check({REGEN: text})), ["jobs > commit > steps > 0 > with > private-key"], expression
            )

    def test_a_secrets_key_outside_an_expression_is_fine(self):
        body = "jobs:\n  a:\n    uses: ./.github/workflows/b.yml\n    secrets:\n      TOKEN: ${{ secrets.TOKEN }}\n"
        self.assertEqual(check(workflow(body)), [])

    def test_environment_names_come_only_from_literals_and_allowed_context(self):
        good = "jobs:\n  a:\n    environment: ${{ github.ref == 'refs/heads/main' && 'gradle-cache' || '' }}\n"
        self.assertEqual(check(workflow(good)), [])
        for expression in (
            "${{ format('tandem-{0}', 'bot') }}",
            "${{ join(fromJSON('[\"a\",\"b\"]'), '-') }}",
            "${{ github.head_ref }}",
            "${{ github.actor }}",
            "${{ github.ref && 'x' || github.event_name }}",
            "${{ github.ref_name == 'x' && 'a' || '' }}",
            "${{ github.ref == 'x' && 'a' || '' ",
        ):
            body = f"jobs:\n  a:\n    environment: {expression}\n"
            self.assertEqual(set(locations(check(workflow(body)))), {"jobs > a > environment"}, expression)
        mapped = "jobs:\n  a:\n    environment:\n      name: ${{ github.head_ref }}\n      url: ${{ steps.x.outputs.url }}\n"
        self.assertEqual(locations(check(workflow(mapped))), ["jobs > a > environment"])

    def test_inherited_secrets_only_reach_local_workflows(self):
        local = "jobs:\n  a:\n    uses: ./.github/workflows/b.yml\n    secrets: inherit\n"
        self.assertEqual(check(workflow(local)), [])
        for uses in ("someone/repo/.github/workflows/b.yml@v1", "./.github/workflows/../../x.yml", "./x/../.github/workflows/b.yml"):
            body = f"jobs:\n  a:\n    uses: {uses}\n    secrets: inherit\n"
            self.assertEqual(locations(check(workflow(body))), ["jobs > a > secrets"], uses)

    def test_environment_names_cannot_be_pieced_together(self):
        for name in (
            "tandem-${{ 'bot' }}",
            "${{ 'tandem-' }}${{ 'bot' }}",
            "Tandem-${{ github.ref == 'x' && 'Bot' || 'Bot' }}",
        ):
            body = f"jobs:\n  a:\n    environment: {name}\n"
            self.assertIn("jobs > a > environment", locations(check(workflow(body))), name)
        mapped = "jobs:\n  a:\n    environment: {name: \"tandem${{ '-bot' }}\"}\n"
        self.assertIn("jobs > a > environment", locations(check(workflow(mapped))))

    def test_an_environment_expression_cannot_choose_the_bot_environment_outside_the_commit_job(self):
        body = "jobs:\n  a:\n    environment: ${{ github.ref == 'x' && 'TANDEM-BOT' || 'other' }}\n"
        found = check(workflow(body))
        self.assertIn("jobs > a > environment can choose the bot App's environment", " ".join(found))
        self.assertEqual(check({REGEN: ALLOWED}), [])

    def test_vars_are_read_only_by_name(self):
        self.assertEqual(check(workflow("jobs:\n  a:\n    env:\n      X: ${{ vars.X }}\n")), [])
        found = check(workflow("jobs:\n  a:\n    env:\n      X: ${{ toJSON(vars) }}\n"))
        self.assertEqual(locations(found), ["jobs > a > env > X"])

    def test_expressions_end_where_the_runner_ends_them(self):
        bodies = list(GUARD.expressions("a ${{ 'x}}y' == 'it''s }}' }} b ${{ c }}"))
        self.assertEqual(bodies, [" 'x}}y' == 'it''s }}' ", " c "])
        self.assertIs(list(GUARD.expressions("${{ 'x }}"))[-1], GUARD.UNENDED)

    def test_raw_files_use_the_same_expression_ends(self):
        found = check({".github/notes.txt": "${{ format('}}{0}', toJSON(secrets)) }}\n"})
        self.assertEqual(len(found), 1)

    def test_upper_case_yaml_suffixes_are_parsed(self):
        found = check({".github/workflows/x.YML": "jobs:\n  a:\n    environment: ${{ github.head_ref }}\n"})
        self.assertEqual(locations(found), ["jobs > a > environment"])

    def test_keys_that_are_not_scalars_are_reported(self):
        for body in ("? [a, b]\n: x\n", "? {a: b}\n: x\n"):
            self.assertIn("does not parse as strict YAML", check(workflow(body))[0], body)

    def test_other_cases_of_environment_secrets_and_inherit_fail(self):
        for body, location in (
            ("jobs:\n  a:\n    Environment: x\n", "jobs > a"),
            ("jobs:\n  a:\n    uses: o/r/.github/workflows/b.yml@v1\n    Secrets: inherit\n", "jobs > a"),
            ("jobs:\n  a:\n    uses: o/r/.github/workflows/b.yml@v1\n    secrets: INHERIT\n", "jobs > a"),
        ):
            found = check(workflow(body))
            self.assertTrue(found, body)
            self.assertIn(location, locations(found), body)

    def test_yaml_that_does_not_parse_fails(self):
        self.assertIn("does not parse", check(workflow("jobs: [\n"))[0])

    def test_main_exits_with_the_locations(self):
        with tempfile.TemporaryDirectory() as root:
            path = Path(root) / ".github/workflows/x.yml"
            path.parent.mkdir(parents=True)
            path.write_text("env:\n  K: ${{ secrets.TANDEM_BOT_KEY }}\n", encoding="utf-8")
            with self.assertRaises(SystemExit) as raised:
                GUARD.main([root])
            self.assertIn(".github/workflows/x.yml: env > K", str(raised.exception.code))

    def test_the_repository_passes(self):
        self.assertEqual(GUARD.violations(ROOT), [])


if __name__ == "__main__":
    unittest.main()
