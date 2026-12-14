#!/usr/bin/env sh
# Runs the pinned ktlint on Kotlin files without Gradle, on the same jars as the Gradle :ktlint task. Without file
# arguments it checks all mobile Kotlin, as the Gradle ktlintCheck tasks do. Each jar is verified against
# mobile/gradle/verification-metadata.xml: its sha256 when listed, otherwise a signature from a key trusted there.
set -eu

version=1.8.0
logback=1.5.38
jars="
com.pinterest.ktlint:ktlint-cli:$version
com.pinterest.ktlint:ktlint-cli-reporter-baseline:$version
com.pinterest.ktlint:ktlint-cli-reporter-checkstyle:$version
com.pinterest.ktlint:ktlint-cli-reporter-core:$version
com.pinterest.ktlint:ktlint-cli-reporter-format:$version
com.pinterest.ktlint:ktlint-cli-reporter-html:$version
com.pinterest.ktlint:ktlint-cli-reporter-json:$version
com.pinterest.ktlint:ktlint-cli-reporter-plain:$version
com.pinterest.ktlint:ktlint-cli-reporter-plain-summary:$version
com.pinterest.ktlint:ktlint-cli-reporter-sarif:$version
com.pinterest.ktlint:ktlint-cli-ruleset-core:$version
com.pinterest.ktlint:ktlint-logger:$version
com.pinterest.ktlint:ktlint-rule-engine:$version
com.pinterest.ktlint:ktlint-rule-engine-core:$version
com.pinterest.ktlint:ktlint-ruleset-standard:$version
ch.qos.logback:logback-classic:$logback
ch.qos.logback:logback-core:$logback
com.github.ajalt.clikt:clikt-core-jvm:5.0.3
com.github.ajalt.clikt:clikt-jvm:5.0.3
com.github.ajalt.colormath:colormath-jvm:3.6.0
com.github.ajalt.mordant:mordant-core-jvm:3.0.1
com.github.ajalt.mordant:mordant-jvm:3.0.1
com.github.ajalt.mordant:mordant-jvm-ffm-jvm:3.0.1
com.github.ajalt.mordant:mordant-jvm-graal-ffi-jvm:3.0.1
com.github.ajalt.mordant:mordant-jvm-jna-jvm:3.0.1
dev.drewhamilton.poko:poko-annotations-jvm:0.20.1
io.github.detekt.sarif4k:sarif4k-jvm:0.6.0
io.github.oshai:kotlin-logging-jvm:7.0.13
net.java.dev.jna:jna:5.14.0
org.ec4j.core:ec4j-core:1.1.1
org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.21
org.jetbrains.kotlin:kotlin-daemon-embeddable:2.2.21
org.jetbrains.kotlin:kotlin-reflect:1.6.10
org.jetbrains.kotlin:kotlin-script-runtime:2.2.21
org.jetbrains.kotlin:kotlin-stdlib:2.2.21
org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.0
org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.0
org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.8.0
org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.4.1
org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.4.1
org.jetbrains:annotations:23.0.0
org.slf4j:slf4j-api:2.0.17
"

fail() {
  printf '%s\n' "$1" >&2
  exit 1
}

cd "$(git rev-parse --show-toplevel)"
catalog=mobile/gradle/libs.versions.toml
metadata=mobile/gradle/verification-metadata.xml
grep -qx "ktlint = \"$version\"" "$catalog" ||
  fail "$catalog doesn't use ktlint $version; update it and this script together."
grep -qx "logback = \"$logback\"" "$catalog" ||
  fail "$catalog doesn't use logback $logback; update it and this script together."
command -v gpg >/dev/null 2>&1 || fail "scripts/ktlint.sh needs gpg to verify the ktlint jars."
command -v python3 >/dev/null 2>&1 || fail "scripts/ktlint.sh needs python3 to verify the ktlint jars."

cache_dir=${XDG_CACHE_HOME:-$HOME/.cache}/tandem/ktlint-$version
mkdir -p "$cache_dir"

requests() {
  for coordinate in $2; do
    group=${coordinate%%:*}
    rest=${coordinate#*:}
    name=${rest%%:*}
    jar_version=${rest#*:}
    file="$name-$jar_version.jar"
    case $1 in
      cached) [ ! -f "$cache_dir/$file" ] || printf '%s %s %s %s %s\n' "$group" "$name" "$jar_version" "$file" "$cache_dir/$file" ;;
      *) printf '%s %s %s %s %s\n' "$group" "$name" "$jar_version" "$file" "$cache_dir/$file.partial" ;;
    esac
  done
}

verify() {
  python3 -I scripts/gradle-verification-metadata.py verify "$metadata" mobile/gradle/verification-keyring.keys
}

cached=$(requests cached "$jars")
status=0
failed=$(printf '%s\n' "$cached" | verify) || status=$?
[ "$status" -eq 0 ] || [ "$status" -eq 3 ] || fail "Couldn't verify the ktlint jars against $metadata."

downloads=
for coordinate in $jars; do
  group=${coordinate%%:*}
  rest=${coordinate#*:}
  name=${rest%%:*}
  jar_version=${rest#*:}
  jar="$cache_dir/$name-$jar_version.jar"
  if printf '%s\n' "$cached" | awk '{ print $5 }' | grep -qxF "$jar" &&
    ! printf '%s\n' "$failed" | grep -qxF "$jar"; then
    continue
  fi
  url="https://repo1.maven.org/maven2/$(printf '%s' "$group" | tr . /)/$name/$jar_version/$name-$jar_version.jar"
  rm -f "$jar" "$jar.asc" "$jar.partial" "$jar.partial.asc"
  curl -fsSL --retry 5 --retry-delay 15 --retry-all-errors -o "$jar.partial" "$url"
  curl -fsSL --retry 5 --retry-delay 15 --retry-all-errors -o "$jar.partial.asc" "$url.asc"
  downloads="$downloads $coordinate"
done

if [ -n "$downloads" ]; then
  failed=$(requests partial "$downloads" | verify) ||
    fail "$(printf '%s\n' "$failed" | sed 's/[.]partial$//') matched no sha256 or trusted signature in $metadata."
  for coordinate in $downloads; do
    rest=${coordinate#*:}
    jar="$cache_dir/${rest%%:*}-${rest#*:}.jar"
    mv "$jar.partial.asc" "$jar.asc"
    mv "$jar.partial" "$jar"
  done
fi

classpath=
for coordinate in $jars; do
  rest=${coordinate#*:}
  classpath="$classpath${classpath:+:}$cache_dir/${rest%%:*}-${rest#*:}.jar"
done

has_files=false
for argument in "$@"; do
  case $argument in -*) ;; *) has_files=true ;; esac
done
if [ "$has_files" = false ]; then
  set -- "$@" 'mobile/**/src/**/*.kt' 'mobile/**/*.kts' '!**/build/**' '!mobile/settings.gradle.kts'
fi
exec java --sun-misc-unsafe-memory-access=allow -cp "$classpath" com.pinterest.ktlint.Main --relative "$@"
