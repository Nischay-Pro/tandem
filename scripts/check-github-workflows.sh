#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

actionlint=(go run github.com/rhysd/actionlint/cmd/actionlint@v1.7.12 -shellcheck "$repo_root/scripts/shellcheck.sh")
"${actionlint[@]}" .github/workflows/*.yml

# actionlint skips ShellCheck silently when it can't run it, so require it to catch a known finding in a run block.
canary="$(mktemp -d)"
trap 'rm -rf "$canary"' EXIT
printf 'on: push\njobs:\n  canary:\n    runs-on: ubuntu-latest\n    steps:\n      - run: echo %s\n' "\$1" > "$canary/canary.yml"
if "${actionlint[@]}" "$canary/canary.yml" > "$canary/out" 2>&1 || ! grep -q SC2086 "$canary/out"; then
  cat "$canary/out" >&2
  echo "actionlint did not run ShellCheck on workflow run blocks." >&2
  exit 1
fi

zizmor_version=1.33.1
zizmor_args=(--format plain)
if [[ -z "${GH_TOKEN:-}" ]]; then
  zizmor_args+=(--offline)
fi
if command -v uvx >/dev/null; then
  uvx "zizmor@$zizmor_version" "${zizmor_args[@]}" .github/
else
  pipx run "zizmor==$zizmor_version" "${zizmor_args[@]}" .github/
fi

python3 -m unittest discover -s scripts/tests -p 'test_macos_icon_pack.py'
python3 scripts/check-macos-icon-pack.py
