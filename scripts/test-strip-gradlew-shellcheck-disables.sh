#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
script="$root/scripts/strip-gradlew-shellcheck-disables.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# The parts of an upstream gradlew that carry ShellCheck disable comments.
sed 's/@DISABLE@/# shellcheck disable/' > "$work/gradlew" <<'GRADLEW'
#!/bin/sh

# This is normally unused
@DISABLE@=SC2034
APP_BASE_NAME=${0##*/}
warn () {
    echo "$*"
} >&2
MAX_FD=maximum
case $MAX_FD in #(
  max*)
    # In POSIX sh, ulimit -H is undefined. That's why the result is checked to see if it worked.
    @DISABLE@=SC2039,SC3045
    MAX_FD=$( ulimit -H -n ) ||
        warn "Could not query maximum file descriptor limit"
esac
case $MAX_FD in  #(
  '' | soft) :;; #(
  *)
    # In POSIX sh, ulimit -n is undefined. That's why the result is checked to see if it worked.
    @DISABLE@=SC2039,SC3045
    ulimit -n "$MAX_FD" ||
        warn "Could not set maximum file descriptor limit to $MAX_FD"
esac
echo "$APP_BASE_NAME"
GRADLEW
chmod +x "$work/gradlew"
test "$(grep -c '^ *# shellcheck disable=' "$work/gradlew")" -eq 3
grep -v 'shellcheck disable=' "$work/gradlew" > "$work/expected"

bash "$script" "$work/gradlew" > /dev/null
cmp "$work/gradlew" "$work/expected"
test -x "$work/gradlew"

bash "$script" "$work/gradlew" > /dev/null
cmp "$work/gradlew" "$work/expected"

if command -v shellcheck > /dev/null; then
  shellcheck "$work/gradlew"
fi

if grep -n 'shellcheck disable=' "$root/mobile/gradlew"; then
  echo "mobile/gradlew still has ShellCheck disable comments; run scripts/strip-gradlew-shellcheck-disables.sh." >&2
  exit 1
fi
echo "strip-gradlew-shellcheck-disables: all cases pass"
