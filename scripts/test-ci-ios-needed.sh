#!/usr/bin/env bash
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/ci-ios-needed.sh"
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
  local actual
  actual="$(bash "$script" "$1" "$2")"
  if [[ "$actual" != "$3" ]]; then
    echo "expected $3 for $4, got $actual" >&2
    exit 1
  fi
}

services="$(change services/api/src/main.ts)"
expect "$base" "$services" false "a service-only change"
deploy="$(change deploy/tandem-setup.sh)"
expect "$base" "$deploy" false "service and deploy changes"
mobile="$(change mobile/data/src/A.kt)"
expect "$deploy" "$mobile" true "a mobile change"
workflow="$(change .github/workflows/ci.yml)"
expect "$mobile" "$workflow" true "a CI workflow change"
action="$(change .github/actions/setup-mobile-build/action.yml)"
expect "$workflow" "$action" true "a build action change"
previous="$action"
for path in \
  mobile/androidApp/build.gradle.kts \
  mobile/androidApp/src/main/kotlin/A.kt \
  mobile/wearApp/src/main/kotlin/A.kt \
  mobile/wearable-play/src/main/kotlin/A.kt \
  mobile/baselineprofile/src/main/kotlin/A.kt \
  mobile/composeApp/src/androidMain/kotlin/A.kt \
  mobile/composeApp/src/androidMain/res/values/strings.xml \
  mobile/composeApp/src/androidHostTest/kotlin/A.kt \
  mobile/data/src/androidDeviceTest/kotlin/A.kt \
  mobile/data/src/androidUnitTest/kotlin/A.kt \
  mobile/api-client/src/jvmMain/kotlin/A.kt \
  mobile/data/src/jvmTest/kotlin/A.kt; do
  current="$(change "$path")"
  expect "$previous" "$current" false "Android-only $path"
  previous="$current"
done
for path in \
  mobile/build.gradle.kts \
  mobile/gradle/libs.versions.toml \
  mobile/composeApp/build.gradle.kts \
  mobile/composeApp/src/commonMain/kotlin/A.kt \
  mobile/composeApp/src/commonMain/composeResources/values/strings.xml \
  mobile/composeApp/src/commonTest/kotlin/A.kt \
  mobile/composeApp/src/iosMain/kotlin/A.kt \
  mobile/data/src/iosSimulatorArm64Test/kotlin/A.kt \
  mobile/watch-protocol/src/commonMain/kotlin/A.kt \
  mobile/branding/tandem-mark.svg \
  mobile/iosApp/TandemForActual/A.swift; do
  current="$(change "$path")"
  expect "$previous" "$current" true "iOS-relevant $path"
  previous="$current"
done
android_app="$(change mobile/androidApp/src/main/kotlin/B.kt)"
mixed="$(change mobile/data/src/commonMain/kotlin/B.kt)"
expect "$previous" "$mixed" true "Android-only and shared changes together"
expect "$previous" "$android_app" false "only an Android app change"
expect 0000000000000000000000000000000000000000 "$action" true "an unknown base"
echo "ci-ios-needed: all cases pass"
