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

cache_dir=${XDG_CACHE_HOME:-$HOME/.cache}/tandem/ktlint-$version
mkdir -p "$cache_dir"
gnupg=$(mktemp -d)
trap 'rm -rf "$gnupg"' EXIT

byte() {
  value=$(od -An -tu1 -j "$2" -N 1 "$1" | tr -d ' ')
  [ -n "$value" ] || fail "Couldn't read byte $2 of $1."
  printf '%s' "$value"
}

keys=mobile/gradle/verification-keyring.keys
expected_keys=$(awk '$1 == "pub" { print $2 }' "$keys" | sort)
[ -n "$expected_keys" ] || fail "$keys lists no keys."

imports() {
  mkdir -m 700 "$1"
  import_output=$(gpg --homedir "$1" --batch --allow-non-selfsigned-uid --import "$2" 2>&1) || return 1
  [ "$(gpg --homedir "$1" --batch --with-colons --list-keys | awk -F: '$1 == "pub" { print $5 }' | sort)" = \
    "$expected_keys" ]
}

# Gradle exports keys without user IDs, which gpg won't import; give each an unsigned placeholder one.
keyring="$cache_dir/keyring-$(sha256sum "$keys" | cut -c1-64).gpg"
home="$gnupg/cached"
if [ ! -f "$keyring" ] || ! imports "$home" "$keyring"; then
  rm -f "$cache_dir"/keyring-*.gpg
  build="$gnupg/build"
  mkdir -p "$build"
  awk -v dir="$build" '
    /-----BEGIN PGP PUBLIC KEY BLOCK-----/ { n++; file = dir "/" n ".asc" }
    file { print > file }
    /-----END PGP PUBLIC KEY BLOCK-----/ { close(file); file = "" }
  ' "$keys"
  for armored in "$build"/*.asc; do
    key=${armored%.asc}.key
    gpg --batch --dearmor <"$armored" >"$key" || fail "Couldn't read a key in $keys."
    tag=$(byte "$key" 0)
    if [ $((tag & 64)) -ne 0 ]; then
      length=$(byte "$key" 1)
      if [ "$length" -lt 192 ]; then
        end=$((2 + length))
      elif [ "$length" -lt 224 ]; then
        end=$((3 + ((length - 192) << 8) + $(byte "$key" 2) + 192))
      else
        end=$((6 + ($(byte "$key" 2) << 24) + ($(byte "$key" 3) << 16) + ($(byte "$key" 4) << 8) + $(byte "$key" 5)))
      fi
    else
      case $((tag & 3)) in
        0) end=$((2 + $(byte "$key" 1))) ;;
        1) end=$((3 + ($(byte "$key" 1) << 8) + $(byte "$key" 2))) ;;
        *) end=$((5 + ($(byte "$key" 1) << 24) + ($(byte "$key" 2) << 16) + ($(byte "$key" 3) << 8) + $(byte "$key" 4))) ;;
      esac
    fi
    {
      head -c "$end" "$key"
      printf '\315\001x'
      tail -c +$((end + 1)) "$key"
    } >>"$build/keyring.gpg"
  done
  home="$gnupg/fresh"
  imports "$home" "$build/keyring.gpg" || fail "$(printf '%s\n' "$import_output" | tail -n 5)
gpg couldn't import every key in $keys."
  mv "$build/keyring.gpg" "$keyring.partial"
  mv "$keyring.partial" "$keyring"
fi

listed_sha256() {
  awk -v group="$1" -v name="$2" -v version="$3" -v file="$2-$3.jar" '
    index($0, "<component group=\"" group "\" name=\"" name "\" version=\"" version "\">") { inside = 1 }
    inside && /<\/component>/ { inside = 0 }
    inside && index($0, "<artifact name=\"" file "\">") { artifact = 1; next }
    artifact && match($0, /<sha256 value="[0-9a-f]+"/) { print substr($0, RSTART + 15, RLENGTH - 16); exit }
    artifact { artifact = 0 }
  ' "$metadata"
}

trusted() {
  awk -v key="$1" -v group="$2" -v name="$3" -v version="$4" -v file="$3-$4.jar" '
    function attr(a) {
      return match($0, " " a "=\"[^\"]*\"") ? substr($0, RSTART + length(a) + 3, RLENGTH - length(a) - 4) : ""
    }
    function matches(value, pattern, regex) {
      if (pattern == "") return 1
      return regex ? value ~ ("^(" pattern ")$") : value == pattern
    }
    /<\/trusted-keys>/ { exit }
    /<trusted-key / { current = attr("id") }
    (/<trusted-key / || /<trusting /) && current == key && attr("group") != "" {
      regex = attr("regex") == "true"
      if (!matches(group, attr("group"), regex)) next
      if (!matches(name, attr("name"), regex)) next
      if (!matches(version, attr("version"), regex)) next
      if (!matches(file, attr("file"), regex)) next
      found = 1
      exit
    }
    END { exit !found }
  ' "$metadata"
}

verify() {
  expected=$(listed_sha256 "$1" "$2" "$3")
  if [ -n "$expected" ]; then
    printf '%s  %s\n' "$expected" "$4" | sha256sum -c --status
    return
  fi
  [ -f "$4.asc" ] || return 1
  signers=$(gpg --homedir "$home" --batch --allow-non-selfsigned-uid --status-fd 1 --verify "$4.asc" "$4" 2>/dev/null |
    awk '$2 == "VALIDSIG" { print $3; print $NF }')
  for signer in $signers; do
    trusted "$signer" "$1" "$2" "$3" && return 0
  done
  return 1
}

classpath=
for coordinate in $jars; do
  group=${coordinate%%:*}
  rest=${coordinate#*:}
  name=${rest%%:*}
  jar_version=${rest#*:}
  jar="$cache_dir/$name-$jar_version.jar"
  if [ ! -f "$jar" ] || ! verify "$group" "$name" "$jar_version" "$jar"; then
    url="https://repo1.maven.org/maven2/$(printf '%s' "$group" | tr . /)/$name/$jar_version/$name-$jar_version.jar"
    partial="$jar.partial"
    rm -f "$jar" "$jar.asc" "$partial" "$partial.asc"
    curl -fsSL --retry 5 --retry-delay 15 --retry-all-errors -o "$partial" "$url"
    if [ -z "$(listed_sha256 "$group" "$name" "$jar_version")" ]; then
      curl -fsSL --retry 5 --retry-delay 15 --retry-all-errors -o "$partial.asc" "$url.asc"
    fi
    if ! verify "$group" "$name" "$jar_version" "$partial"; then
      rm -f "$partial" "$partial.asc"
      fail "$coordinate matches no sha256 or trusted signature in $metadata."
    fi
    [ ! -f "$partial.asc" ] || mv "$partial.asc" "$jar.asc"
    mv "$partial" "$jar"
  fi
  classpath="$classpath${classpath:+:}$jar"
done
rm -rf "$gnupg"

has_files=false
for argument in "$@"; do
  case $argument in -*) ;; *) has_files=true ;; esac
done
if [ "$has_files" = false ]; then
  set -- "$@" 'mobile/**/src/**/*.kt' 'mobile/**/*.kts' '!**/build/**' '!mobile/settings.gradle.kts'
fi
exec java --sun-misc-unsafe-memory-access=allow -cp "$classpath" com.pinterest.ktlint.Main --relative "$@"
