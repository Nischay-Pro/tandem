#!/usr/bin/env bash
# Usage: end-hanging-tests.sh <minutes> <command...>. Runs the command. Test JVMs still running after that many minutes
# print the stack of every thread and are ended, so a hanging test fails with its cause instead of the job's time limit.
set -euo pipefail

minutes=$1
shift

(
  sleep "$((minutes * 60))"
  for pid in $(pgrep -f 'Gradle Test Executor' || true); do
    echo "Tests are still running after $minutes minutes. Threads of test JVM $pid:"
    timeout 60 "${JAVA_HOME:+$JAVA_HOME/bin/}jcmd" "$pid" Thread.print || true
    kill -KILL "$pid" || true
  done
) &
watcher=$!

stop_watcher() {
  local sleeper
  sleeper=$(pgrep -P "$watcher" || true)
  kill "$watcher" 2>/dev/null || true
  if [[ -n "$sleeper" ]]; then
    kill "$sleeper" 2>/dev/null || true
  fi
}
trap stop_watcher EXIT

"$@"
