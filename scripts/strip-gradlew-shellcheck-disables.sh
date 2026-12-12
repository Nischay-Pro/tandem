#!/usr/bin/env bash
# Removes the `# shellcheck disable=...` comment lines that `gradle wrapper` writes into gradlew; nothing else changes.
# Run it after regenerating the wrapper. Safe to run again.
# Usage: strip-gradlew-shellcheck-disables.sh [path/to/gradlew]
set -euo pipefail

gradlew="${1:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/mobile/gradlew}"
stripped="$(mktemp)"
trap 'rm -f "$stripped"' EXIT

sed '/^[[:space:]]*# shellcheck disable=/d' "$gradlew" > "$stripped"
if cmp -s "$stripped" "$gradlew"; then
  echo "$gradlew has no ShellCheck disable comments."
else
  cat "$stripped" > "$gradlew"
  echo "Removed the ShellCheck disable comments from $gradlew."
fi
