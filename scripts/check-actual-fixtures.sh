#!/usr/bin/env bash
# Re-records the parity fixtures with the pinned @actual-app/api and fails when the results differ from the committed ones.
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repo_root"

fixtures=mobile/data/src/jvmTest/resources/actual
export TZ=UTC

node scripts/actual-fixtures/generate-crdt.mjs "$fixtures/crdt-fixtures.json"
node scripts/actual-fixtures/generate-schedules.mjs "$fixtures/schedule-dates.json"
node scripts/actual-fixtures/generate-budget-maths.mjs
node scripts/actual-fixtures/generate-goal-templates.mjs
node node_modules/prettier/bin/prettier.cjs --log-level warn --write "$fixtures"/*.json "$fixtures"/budget-maths/*.json "$fixtures"/goal-templates/*/*.json

changed="$(git status --porcelain --untracked-files=all -- ":(glob)$fixtures/**/*.json")"
if [[ -n "$changed" ]]; then
  echo "::error::Actual's results differ from the committed parity fixtures. Commit the re-recorded fixtures and update Tandem to match."
  echo "$changed"
  git --no-pager diff --stat -- "$fixtures"
  exit 1
fi
git checkout -- "$fixtures"
git clean -fdq -- "$fixtures"
echo "The parity fixtures match the pinned @actual-app/api."
