#!/usr/bin/env bash
# Fails when anything tells ShellCheck to skip checks: disable directives (in scripts and in workflow run blocks),
# settings in a shellcheckrc, or SHELLCHECK_OPTS.
# Usage: check-shellcheck-directives.sh [REPO]   (defaults to this repository)
set -euo pipefail

scripts_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${1:-$scripts_dir/..}"
found=0

directive='^[[:space:]]*#[[:space:]]*shellcheck[[:space:]].*(disable|extended-analysis=false)'
while IFS= read -r -d '' file; do
  if grep -nHE "$directive" "$file"; then
    found=1
  fi
done < <(bash "$scripts_dir/shell-scripts.sh" "$PWD")

while IFS= read -r -d '' file; do
  case "${file##*/}" in
    .shellcheckrc | shellcheckrc)
      if grep -nHE '^[[:space:]]*(disable|extended-analysis[[:space:]]*=[[:space:]]*false)' "$file"; then
        found=1
      fi
      ;;
  esac
  case "$file" in
    scripts/check-shellcheck-directives.sh | scripts/test-check-shellcheck-directives.sh) continue ;;
    .github/workflows/*.yml | .github/workflows/*.yaml | .github/actions/*/action.yml | .github/actions/*/action.yaml)
      if grep -nHE "$directive" "$file"; then
        found=1
      fi
      ;;
  esac
  if [[ "$file" == .github/* || "$file" == *.sh ]] && grep -nH 'SHELLCHECK_OPTS' "$file"; then
    found=1
  fi
done < <(git ls-files -z)

if ((found)); then
  echo "Fix the ShellCheck finding instead of disabling it." >&2
  echo "After 'gradle wrapper', run scripts/strip-gradlew-shellcheck-disables.sh to drop the comments it adds." >&2
  exit 1
fi
