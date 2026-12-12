#!/usr/bin/env bash
# Tandem's CalVer: releases are YYYY.M.N, where N counts that month's releases from 0.
# Usage: version.sh next | local | nightly [run] | code release|nightly [commit] | xcconfig [version build]
set -euo pipefail
repo="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

next() {
  local month last
  month="$(date -u +%Y).$((10#$(date -u +%m)))"
  last="$(git -C "$repo" tag --list "$month.*" 2>/dev/null | sed -nE "s/^${month//./\\.}\.([0-9]+)$/\1/p" | sort -n | tail -n 1 || true)"
  if [[ -n "$last" ]]; then
    echo "$month.$((last + 1))"
  else
    echo "$month.0"
  fi
}

code() {
  local count
  count="$(git -C "$repo" rev-list --count "${2:-HEAD}")"
  case "$1" in
    release) echo $((400000000 + count * 10 + 9)) ;;
    nightly) echo $((400000000 + count * 10)) ;;
    *) echo "Unknown build kind: $1" >&2; exit 2 ;;
  esac
}

xcconfig() {
  local file="$repo/mobile/iosApp/Configuration/Version.xcconfig"
  if [[ $# -eq 0 ]]; then
    if [[ -f "$file" ]] && grep -q '^// pinned' <<<"$(head -n 1 "$file")"; then
      return
    fi
    set -- "$(next)-local" 1
    printf '// local\n' > "$file"
  else
    printf '// pinned\n' > "$file"
  fi
  printf 'MARKETING_VERSION = %s\nCURRENT_PROJECT_VERSION = %s\nTANDEM_VERSION = %s\n' "${1%%-*}" "$2" "$1" >> "$file"
}

case "${1:-}" in
  next) next ;;
  local) echo "$(next)-local" ;;
  nightly) echo "$(next)-nightly.${2:-${GITHUB_RUN_NUMBER:?Pass the run number}}" ;;
  code) shift; code "$@" ;;
  xcconfig) shift; xcconfig "$@" ;;
  *) sed -n 3p "$0" >&2; exit 2 ;;
esac
