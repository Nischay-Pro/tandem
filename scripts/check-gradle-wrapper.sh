#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
wrapper_dir="$root/mobile/gradle/wrapper"
version="$(sed -n 's|^distributionUrl=.*/gradle-\([0-9][0-9.]*\)-.*\.zip$|\1|p' "$wrapper_dir/gradle-wrapper.properties")"
if [[ -z "$version" ]]; then
  echo "Could not read the Gradle version from gradle-wrapper.properties." >&2
  exit 1
fi

expected="$(curl --fail --silent --show-error --location --retry 3 \
  "https://services.gradle.org/distributions/gradle-$version-wrapper.jar.sha256")"
actual="$(sha256sum "$wrapper_dir/gradle-wrapper.jar" | cut -d' ' -f1)"

if [[ "$expected" != "$actual" ]]; then
  echo "gradle-wrapper.jar does not match the official Gradle $version wrapper." >&2
  echo "Expected $expected, found $actual." >&2
  exit 1
fi
echo "gradle-wrapper.jar matches the official Gradle $version wrapper."
