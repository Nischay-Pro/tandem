#!/usr/bin/env python3
"""Exercise tandem-data.py backup and restore edge cases without Docker."""

from __future__ import annotations

import contextlib
import importlib.util
import io
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("tandem_data", ROOT / "deploy" / "tandem-data.py")
assert SPEC is not None and SPEC.loader is not None
tandem_data = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(tandem_data)
REAL_RUN_PIPE_TO_FILE = tandem_data.run_pipe_to_file


def fake_dump(_producer, output: Path, _key_file) -> None:
    output.write_bytes(b"dump")


class TandemDataTest(unittest.TestCase):
    def setUp(self) -> None:
        self.directory = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.directory)
        environment = mock.patch.dict(os.environ, {}, clear=False)
        environment.start()
        self.addCleanup(environment.stop)
        os.environ.pop("TANDEM_BACKUP_GPG_PASSPHRASE_FILE", None)
        for name, value in (("compose", lambda: ["compose"]), ("run_pipe_to_file", fake_dump)):
            patcher = mock.patch.object(tandem_data, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def test_safety_backup_keeps_the_last_success_marker(self) -> None:
        marker = self.directory / "tandem-backup.last-success"
        with contextlib.redirect_stdout(io.StringIO()):
            tandem_data.backup(self.directory / "daily", update_marker=True)
            before = marker.read_text(encoding="utf-8")
            tandem_data.backup(self.directory / "daily.before-restore", update_marker=False)
        self.assertEqual(before, marker.read_text(encoding="utf-8"))
        self.assertTrue((self.directory / "daily.before-restore.postgres.dump").is_file())

    def test_recovery_hint_names_the_passphrase_when_restoring_a_plaintext_backup(self) -> None:
        (self.directory / "plain.postgres.dump").write_bytes(b"dump")
        key = self.directory / "passphrase"
        key.write_text("secret", encoding="utf-8")
        os.environ["TANDEM_BACKUP_GPG_PASSPHRASE_FILE"] = str(key)
        safety_markers: list[bool] = []

        def fake_command(*args, **_kwargs):
            if "--exit-on-error" in " ".join(args):
                raise subprocess.CalledProcessError(1, args)

        errors = io.StringIO()
        with mock.patch.object(tandem_data.shutil, "which", return_value="/usr/bin/gpg"), \
                mock.patch.object(tandem_data, "command", fake_command), \
                mock.patch.object(tandem_data, "backup", lambda _prefix, update_marker: safety_markers.append(update_marker)), \
                contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(errors), \
                self.assertRaises(subprocess.CalledProcessError):
            tandem_data.restore(self.directory / "plain")
        self.assertEqual([False], safety_markers)
        self.assertIn(f"TANDEM_BACKUP_GPG_PASSPHRASE_FILE={key}", errors.getvalue())

    def test_encryption_failure_stops_the_dump_process(self) -> None:
        started: list[subprocess.Popen] = []
        real_popen = subprocess.Popen

        def recording_popen(*args, **kwargs):
            process = real_popen(*args, **kwargs)
            started.append(process)
            return process

        with mock.patch.object(tandem_data.subprocess, "Popen", recording_popen), \
                mock.patch.object(tandem_data.subprocess, "run", side_effect=OSError("gpg missing")), \
                self.assertRaises(OSError):
            REAL_RUN_PIPE_TO_FILE(
                [sys.executable, "-c", "import time; time.sleep(30)"],
                self.directory / "out.gpg",
                self.directory / "passphrase",
            )
        self.assertEqual(1, len(started))
        self.assertIsNotNone(started[0].poll())

    def test_scheduled_backups_keep_only_the_newest(self) -> None:
        names = [f"tandem-2020120{day}T030000Z-1{day}.postgres.dump" for day in range(1, 6)]
        for name in names:
            (self.directory / name).write_bytes(b"dump")
        (self.directory / "manual.postgres.dump").write_bytes(b"dump")
        (self.directory / "x.before-restore-20261201T000000Z-1.postgres.dump").write_bytes(b"dump")
        os.environ["TANDEM_BACKUP_DIRECTORY"] = str(self.directory)
        os.environ["TANDEM_BACKUP_KEEP"] = "2"
        with contextlib.redirect_stdout(io.StringIO()):
            tandem_data.scheduled_backup()
        remaining = sorted(path.name for path in self.directory.glob("tandem-*.postgres.dump"))
        self.assertEqual(2, len(remaining))
        self.assertNotIn(names[-2], remaining)
        self.assertTrue((self.directory / "manual.postgres.dump").exists())
        self.assertTrue((self.directory / "x.before-restore-20261201T000000Z-1.postgres.dump").exists())
        marker = (self.directory / "tandem-backup.last-success").read_text(encoding="utf-8").splitlines()
        self.assertIn(f"{marker[1]}.postgres.dump", remaining)

    def test_zero_keeps_every_scheduled_backup(self) -> None:
        old = self.directory / "tandem-20260101T030000Z-1.postgres.dump"
        old.write_bytes(b"dump")
        os.environ["TANDEM_BACKUP_DIRECTORY"] = str(self.directory)
        os.environ["TANDEM_BACKUP_KEEP"] = "0"
        with contextlib.redirect_stdout(io.StringIO()):
            tandem_data.scheduled_backup()
        self.assertTrue(old.exists())

    def test_negative_retention_is_rejected(self) -> None:
        os.environ["TANDEM_BACKUP_KEEP"] = "-1"
        with self.assertRaises(RuntimeError):
            tandem_data.scheduled_backup()


if __name__ == "__main__":
    unittest.main()
