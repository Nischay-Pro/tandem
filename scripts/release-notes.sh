#!/usr/bin/env bash
set -euo pipefail

ref="${1:?Usage: release-notes.sh <release tag or commit>}"
previous="$(git describe --tags --abbrev=0 --match '[0-9][0-9][0-9][0-9].*' "$ref^" 2>/dev/null || true)"
git log --format=%s "${previous:+$previous..}$ref" \
  | sed -nE 's/^(feat|fix|perf|security)(\([^)]*\))?!?: (.*)$/\3/p' \
  | sed -E 's/ \(#[0-9]+\)$//; s/^(.)/\U\1/; s/^/• /'
