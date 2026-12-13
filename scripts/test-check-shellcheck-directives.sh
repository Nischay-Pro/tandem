#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
check="$root/scripts/check-shellcheck-directives.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# Fixtures spell the directive as @SC@ and the variable as @OPTS@, so they never trip the check on this repository.
expand() {
  sed -e 's/@SC@/shellcheck/g' -e 's/@OPTS@/SHELLCHECK_OPTS/g'
}

new_repo() {
  rm -rf "$work/repo"
  mkdir -p "$work/repo/scripts" "$work/repo/.github/workflows"
  git -C "$work/repo" init -q
  printf '#!/bin/sh\necho "%s"\n' "\$1" > "$work/repo/scripts/ok.sh"
}

expect() {
  local want="$1" name="$2" status=0
  git -C "$work/repo" add -A
  bash "$check" "$work/repo" > /dev/null 2>&1 || status=$?
  if [[ "$want" == pass && "$status" -ne 0 ]] || [[ "$want" == fail && "$status" -eq 0 ]]; then
    echo "check-shellcheck-directives: expected $want for $name (exit $status)" >&2
    exit 1
  fi
}

new_repo
expect pass "a clean repository"

new_repo
printf '#!/bin/sh\n# @SC@ source=/dev/null\n. ./other\n' | expand > "$work/repo/scripts/source.sh"
expect pass "a directive without disable"

for line in '# @SC@ disable=SC2086' '  #@SC@ disable=SC2086' '# @SC@ shell=bash disable=SC2086' \
  '# @SC@ source=/dev/null disable=SC2086' '# @SC@ extended-analysis=false'; do
  new_repo
  printf '#!/bin/sh\n%s\necho %s\n' "$line" "\$1" | expand > "$work/repo/scripts/bad.sh"
  expect fail "the directive '$line'"
done

new_repo
printf '#!/usr/bin/env bash\n# @SC@ disable=SC2086\necho %s\n' "\$1" | expand > "$work/repo/hook"
expect fail "a disable directive in an extensionless script"

for rc in .shellcheckrc scripts/.shellcheckrc shellcheckrc; do
  new_repo
  printf 'disable=SC2086\n' > "$work/repo/$rc"
  expect fail "disable in $rc"
done

new_repo
printf 'extended-analysis = false\n' > "$work/repo/.shellcheckrc"
expect fail "extended-analysis off in .shellcheckrc"

new_repo
printf 'external-sources=true\n' > "$work/repo/.shellcheckrc"
expect pass "a .shellcheckrc that skips nothing"

new_repo
printf 'env:\n  @OPTS@: -e SC2086\n' | expand > "$work/repo/.github/workflows/ci.yml"
expect fail "@OPTS@ in a workflow"

new_repo
printf 'jobs:\n  a:\n    steps:\n      - run: |\n          # @SC@ disable=SC2086\n          echo %s\n' "\$1" | expand > "$work/repo/.github/workflows/ci.yml"
expect fail "a disable directive in a workflow run block"

new_repo
mkdir -p "$work/repo/.github/actions/setup"
printf 'runs:\n  steps:\n    - run: |\n        # @SC@ disable=SC2086\n        echo %s\n' "\$1" | expand > "$work/repo/.github/actions/setup/action.yml"
expect fail "a disable directive in a composite action run block"

new_repo
printf 'jobs:\n  a:\n    steps:\n      - run: |\n          # @SC@ source=/dev/null\n          . ./env\n' | expand > "$work/repo/.github/workflows/ci.yml"
expect pass "a workflow directive without disable"

new_repo
printf '#!/bin/sh\nexport @OPTS@="--exclude=SC2086"\n' | expand > "$work/repo/scripts/lint.sh"
expect fail "@OPTS@ in a script"

new_repo
printf 'Never set @OPTS@.\n' | expand > "$work/repo/notes.md"
expect pass "@OPTS@ outside workflows and scripts"

echo "check-shellcheck-directives: all cases pass"
