#!/usr/bin/env bash
# Usage: ci-paths-changed.sh BASE HEAD PATHSPEC... prints true when HEAD changes any matching path, or the base is unknown.
set -euo pipefail

base="$1"
head="$2"
shift 2

status=0
git diff --quiet --no-renames "$base" "$head" -- "$@" 2>/dev/null || status=$?
if [[ "$status" == 0 ]]; then
  echo false
else
  echo true
fi
