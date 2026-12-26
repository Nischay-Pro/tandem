#!/usr/bin/env bash
set -euo pipefail

dest="$1"
run_id="" status="" conclusion=""
ci_event=push
if [[ "${GITHUB_EVENT_NAME:-}" == pull_request ]]; then
  ci_event=pull_request
fi
for _ in $(seq 1 50); do
  read -r run_id status conclusion < <(gh run list --repo "$GITHUB_REPOSITORY" --workflow ci.yml --commit "$GITHUB_SHA" \
    --event "$ci_event" --limit 1 --json databaseId,status,conclusion --jq '.[0] | "\(.databaseId) \(.status) \(.conclusion)"') || true
  if [[ "$status" == completed ]]; then break; fi
  sleep 60
done
if [[ "$conclusion" != success ]]; then
  echo "::error::The matching $ci_event CI run for $GITHUB_SHA did not pass (${conclusion:-no run}); capture from a commit whose CI passed."
  exit 1
fi

has_app() {
  gh api "repos/$GITHUB_REPOSITORY/actions/runs/$1/artifacts?name=ios-simulator-app" \
    --jq '[.artifacts[] | select(.expired | not)] | length'
}

if [[ "$(has_app "$run_id")" == 0 ]]; then
  run_id=""
  while read -r candidate sha; do
    [[ -n "$candidate" ]] || continue
    git merge-base --is-ancestor "$sha" "$GITHUB_SHA" 2>/dev/null || continue
    [[ "$(bash scripts/ci-ios-needed.sh "$sha" "$GITHUB_SHA")" == false ]] || break
    if [[ "$(has_app "$candidate")" != 0 ]]; then
      run_id="$candidate"
      break
    fi
  done < <(gh run list --repo "$GITHUB_REPOSITORY" --workflow ci.yml --branch main --status success --limit 100 \
    --json databaseId,headSha,event \
    --jq '.[] | select(.event == "push" or .event == "workflow_dispatch") | "\(.databaseId) \(.headSha)"')
  if [[ -z "$run_id" ]]; then
    echo "::error::No passing main CI run kept a simulator app built from the same iOS sources as $GITHUB_SHA."
    exit 1
  fi
fi

gh run download "$run_id" --repo "$GITHUB_REPOSITORY" --name ios-simulator-app --dir "$dest"
(cd "$dest" && unzip -q TandemForActual-simulator.zip)
test -d "$dest/TandemForActual.app"
