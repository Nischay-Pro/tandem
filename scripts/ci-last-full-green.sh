#!/usr/bin/env bash
set -euo pipefail

head_sha="$1"
gate="Android, iOS, and generated client gate"

candidates="$(gh run list --repo "$GITHUB_REPOSITORY" --workflow ci.yml --branch main --status success --limit 100 \
  --json databaseId,headSha,event \
  --jq '.[] | select(.event == "push" or .event == "workflow_dispatch") | "\(.databaseId) \(.headSha)"')"

while read -r run_id sha; do
  [[ -n "$run_id" ]] || continue
  git merge-base --is-ancestor "$sha" "$head_sha" 2>/dev/null || continue
  conclusion="$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$run_id/jobs?per_page=100" \
    --jq ".jobs[] | select(.name == \"$gate\") | .conclusion")"
  if [[ "$conclusion" == success ]]; then
    echo "$sha"
    exit 0
  fi
done <<<"$candidates"
