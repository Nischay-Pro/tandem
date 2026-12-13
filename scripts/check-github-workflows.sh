#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

go run github.com/rhysd/actionlint/cmd/actionlint@v1.7.12 -shellcheck "$repo_root/scripts/shellcheck.sh" .github/workflows/*.yml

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
