#!/usr/bin/env bash
# Creates or updates the area and type labels the labels workflow sets on pull requests. Safe to run again.
# Usage: GH_TOKEN=... github-labels.sh [owner/repo]
set -euo pipefail

repo="${1:-${GITHUB_REPOSITORY:?Pass owner/repo}}"

while IFS='|' read -r name color description; do
  gh label create "$name" --repo "$repo" --color "$color" --description "$description" --force
done <<'LABELS'
android|3ddc84|Android phone app or Android-specific code
ios|147efb|iOS app, iOS-specific code or Swift
wear|1b5e20|Wear OS watch app
watch|5856d6|Apple Watch app and the watch data shared with it
widgets|f9a825|Home screen widgets on Android or iOS
mobile-core|7e57c2|Shared mobile code: UI, data layer and API client
api|0e8a16|Tandem Extension Sync service and its API
docs|0075ca|Documentation and the docs site
ci|000000|GitHub Actions workflows and repository automation
dependencies|0366d6|Dependency versions and lockfiles
translations|c5def5|Translated app strings
enhancement|a2eeef|New feature, from a feat PR title
bug|d73a4a|Fix, from a fix PR title
performance|fbca04|Speed or resource use, from a perf PR title
security|b60205|Security fix or hardening, from a security PR title or scope
internal|ededed|Refactors, tests, CI, build and docs; left out of release notes
api-breaking-reviewed|0e8a16|A person checked that the breaking API change in this PR is intended
LABELS
