#!/usr/bin/env bash
# Runs the pinned ShellCheck, so CI, actionlint and the tests always get the same answers.
# Usage: shellcheck.sh [OPTION]... FILE...   (FILE may be - for standard input)
set -euo pipefail

image=koalaman/shellcheck:v0.12.0@sha256:58f379f5dc85dd049c9795f66706745f7cf9c8638f5149f4a5b87c0d42de4149
mounts=(-v "$PWD:$PWD:ro")
declare -A seen=(["$PWD"]=1 ["$(pwd -P)"]=1)
format=(-f gcc)
for arg in "$@"; do
  case "$arg" in
    -f* | --format*)
      format=()
      ;;
    -*) ;;
    *)
      if [[ -f "$arg" ]]; then
        dir="$(cd "$(dirname "$arg")" && pwd -P)"
        if [[ -z "${seen[$dir]:-}" ]]; then
          seen[$dir]=1
          mounts+=(-v "$dir:$dir:ro")
        fi
      fi
      ;;
  esac
done
docker run --rm -i "${mounts[@]}" -w "$PWD" "$image" "${format[@]}" "$@"
