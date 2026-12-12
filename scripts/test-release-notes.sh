#!/usr/bin/env bash
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/release-notes.sh"
repo="$(mktemp -d)"
trap 'rm -rf "$repo"' EXIT
cd "$repo"
git init -q -b main

commit() {
  git -c user.name=ci -c user.email=ci@example.invalid commit -q --allow-empty -m "$1"
}

commit "feat: an older feature"
git tag 2026.11.0
commit "feat(mobile): add budget privacy mode (#10)"
commit "fix: keep the sync banner visible (#11)"
commit "perf(data): load the month in one query"
commit "fix(security): reject unsigned backups"
commit "security: rotate the signing key (#12)"
commit "ci: add PR test APKs"
commit "refactor(mobile): split the screen"
commit "chore!: drop old files"

expected="• Rotate the signing key
• Reject unsigned backups
• Load the month in one query
• Keep the sync banner visible
• Add budget privacy mode"
actual="$(bash "$script" HEAD)"
if [[ "$actual" != "$expected" ]]; then
  printf 'expected:\n%s\ngot:\n%s\n' "$expected" "$actual" >&2
  exit 1
fi
echo "release-notes: all cases pass"
