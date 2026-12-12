#!/usr/bin/env bash
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/ci-paths-changed.sh"
repo="$(mktemp -d)"
trap 'rm -rf "$repo"' EXIT
cd "$repo"
git init -q -b main
git -c user.name=ci -c user.email=ci@example.invalid commit -q --allow-empty -m base
base="$(git rev-parse HEAD)"

change() {
  mkdir -p "$(dirname "$1")"
  echo "$RANDOM" >> "$1"
  git add -A
  git -c user.name=ci -c user.email=ci@example.invalid commit -q -m "change $1"
  git rev-parse HEAD
}

expect() {
  local expected="$1" description="$2" actual
  shift 2
  actual="$(bash "$script" "$@")"
  if [[ "$actual" != "$expected" ]]; then
    echo "expected $expected for $description, got $actual" >&2
    exit 1
  fi
}

services="$(change services/api/src/main.ts)"
expect false "a service change against mobile/" "$base" "$services" mobile/
expect true "a service change against services/" "$base" "$services" services/
mobile="$(change mobile/data/src/A.kt)"
expect true "a mobile change" "$services" "$mobile" mobile/ docs/api/openapi-v1.json
expect false "a mobile change against the API spec" "$services" "$mobile" docs/api/openapi-v1.json
swift="$(change mobile/iosApp/Widgets/A.swift)"
expect true "a Swift glob" "$mobile" "$swift" '*.swift'
expect true "an unknown base" 0000000000000000000000000000000000000000 "$swift" mobile/
echo "ci-paths-changed: all cases pass"
