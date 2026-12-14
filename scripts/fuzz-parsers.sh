#!/usr/bin/env bash
# Fuzzes each parser target with Jazzer for a share of SECONDS, starting from its committed seeds.
# Usage: fuzz-parsers.sh SECONDS [TARGET...]   (run the fuzzBundle Gradle tasks first; crashes go to fuzz-crashes/)
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

targets="
link_frame watch-protocol jvmTest app.tandemforactual.watch.link.LinkFrameFuzzer
link_envelope watch-protocol jvmTest app.tandemforactual.watch.link.LinkEnvelopeFuzzer
watch_codec watch-protocol jvmTest app.tandemforactual.watch.WatchCodecFuzzer
order_file data jvmTest app.tandemforactual.data.orders.OrderFileFuzzer
server_url api-client jvmTest app.tandemforactual.api.client.ServerUrlFuzzer
statement_import composeApp androidHostTest app.tandemforactual.ui.core.importing.StatementImportFuzzer
recovery_key_qr composeApp androidHostTest app.tandemforactual.ui.core.session.RecoveryKeyQrFuzzer
"

total="${1:?Usage: fuzz-parsers.sh SECONDS [TARGET...]}"
shift
selected=("$@")
if [[ ${#selected[@]} -eq 0 ]]; then
  while read -r name _; do
    [[ -n "$name" ]] && selected+=("$name")
  done <<< "$targets"
fi
seconds=$((total / ${#selected[@]}))
if [[ "$seconds" -lt 1 ]]; then
  echo "$total seconds gives less than 1 second to each of ${#selected[@]} targets." >&2
  exit 2
fi
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
crashes="$PWD/fuzz-crashes"
mkdir -p "$crashes"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

status=0
for target in "${selected[@]}"; do
  line="$(grep -E "^$target " <<< "$targets")" || {
    echo "Unknown fuzz target: $target" >&2
    exit 2
  }
  read -r name module tests class <<< "$line"
  bundle="mobile/$module/build/fuzz-bundle"
  corpus="$work/$name"
  mkdir -p "$corpus"
  cp "mobile/$module/src/$tests/resources/fuzz/$name/"* "$corpus/"
  echo "::group::Fuzz $name for ${seconds}s"
  if ! "$java" -Xmx1536m -Xss1024k -XX:+EnableDynamicAgentLoading \
    -cp "$bundle/lib/*:$bundle/classes" com.code_intelligence.jazzer.Jazzer \
    --target_class="$class" --reproducer_path="$crashes" \
    -max_total_time="$seconds" -timeout=25 -rss_limit_mb=3072 \
    -artifact_prefix="$crashes/$name-" "$corpus"; then
    status=1
    echo "::error::Fuzz target $name failed; its input is in fuzz-crashes/."
  fi
  echo "::endgroup::"
done
exit "$status"
