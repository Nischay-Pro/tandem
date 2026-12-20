import importlib.util
from pathlib import Path
import tempfile
import unittest

SCRIPT_PATH = Path(__file__).resolve().parent.parent / "sync-node-version.py"
SPEC = importlib.util.spec_from_file_location("sync_node_version", SCRIPT_PATH)
assert SPEC is not None and SPEC.loader is not None
SYNC = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(SYNC)

OLD_IMAGE = "node:26.14.0-trixie-slim@sha256:0266f6c9d930c7e62881a56f737231ea23fc02b0e96703da0784a09032f71389"
NEW_IMAGE = "node:26.15.0-trixie-slim@sha256:d1bc497dd8ceb2b022365a924f667bca16d1cfe64079911ede70f426a8346818"


def write_fixture(root: Path, *, build_image: str = NEW_IMAGE, runtime_image: str = NEW_IMAGE, dev_image: str = NEW_IMAGE) -> None:
    files = {
        "services/api/Dockerfile": f"FROM {build_image} AS build\nRUN echo ok\nFROM {runtime_image} AS runtime\n",
        "services/api/Dockerfile.dev": f"FROM {dev_image}\nWORKDIR /workspace\n",
        ".node-version": "26.14.0\n",
        "mise.toml": '[tools]\nnode = "26.14.0"\npnpm = "12.16.1"\n',
        "docs/develop/toolchain.md": "## Pinned toolchain\n\n- Node.js 26.14.0\n- pnpm 12.16.1\n",
        "scripts/test-actual-compatibility.sh": f'actual_image="foo"\nnode_image="{OLD_IMAGE}"\n',
        "scripts/test-dockerignore-secrets.sh": f"cat > Dockerfile <<'EOF'\nFROM {OLD_IMAGE}\nWORKDIR /payload\nEOF\n",
    }
    for rel_path, content in files.items():
        path = root / rel_path
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")


class SyncNodeVersionTests(unittest.TestCase):
    def test_updates_all_targets_and_is_idempotent(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write_fixture(root)

            changed = SYNC.sync_repo(root)
            self.assertEqual(
                changed,
                [
                    ".node-version",
                    "mise.toml",
                    "docs/develop/toolchain.md",
                    "scripts/test-actual-compatibility.sh",
                    "scripts/test-dockerignore-secrets.sh",
                ],
            )
            self.assertEqual((root / ".node-version").read_text(encoding="utf-8"), "26.15.0\n")
            self.assertIn('node = "26.15.0"', (root / "mise.toml").read_text(encoding="utf-8"))
            self.assertIn("- Node.js 26.15.0", (root / "docs/develop/toolchain.md").read_text(encoding="utf-8"))
            self.assertIn(f'node_image="{NEW_IMAGE}"', (root / "scripts/test-actual-compatibility.sh").read_text(encoding="utf-8"))
            self.assertIn(f"FROM {NEW_IMAGE}\n", (root / "scripts/test-dockerignore-secrets.sh").read_text(encoding="utf-8"))

            self.assertEqual(SYNC.sync_repo(root), [])

    def test_check_mode_does_not_write(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write_fixture(root)

            changed = SYNC.sync_repo(root, check_only=True)
            self.assertEqual(len(changed), 5)
            self.assertEqual((root / ".node-version").read_text(encoding="utf-8"), "26.14.0\n")

    def test_rejects_mismatched_dockerfile_stages(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write_fixture(root, build_image=OLD_IMAGE, runtime_image=NEW_IMAGE)

            with self.assertRaisesRegex(ValueError, "inconsistent node images"):
                SYNC.sync_repo(root)

    def test_rejects_mismatched_dockerfile_dev(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write_fixture(root, dev_image=OLD_IMAGE)

            with self.assertRaisesRegex(ValueError, "Dockerfile.dev image"):
                SYNC.sync_repo(root)

    def test_rejects_missing_target_entry(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            write_fixture(root)
            (root / "mise.toml").write_text('[tools]\npnpm = "12.16.1"\n', encoding="utf-8")

            with self.assertRaisesRegex(ValueError, "mise.toml: expected 1"):
                SYNC.sync_repo(root)


if __name__ == "__main__":
    unittest.main()
