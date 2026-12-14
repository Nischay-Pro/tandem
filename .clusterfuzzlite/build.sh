#!/bin/bash -eu
# Packages fuzz targets that CI already compiled: fuzz-bundle/ holds each module's test classpath (from its Gradle
# fuzzBundle task) and the Java runtime they were built for. See docs/develop/testing.md.

repo="$SRC/tandem"
bundle="$repo/fuzz-bundle"
if [[ ! -d "$bundle/jdk" ]]; then
  echo "Run the fuzzBundle Gradle tasks and stage fuzz-bundle/ first." >&2
  exit 1
fi
cp -a "$bundle/." "$OUT/"

while read -r name module tests class; do
  cat > "$OUT/$name" <<WRAPPER
#!/bin/bash
# LLVMFuzzerTestOneInput: a Jazzer fuzz target.
this_dir=\$(dirname "\$0")
args=()
for arg in "\$@"; do
  [[ "\$arg" == "--" ]] || args+=("\$arg")
done
exec "\$this_dir/jdk/bin/java" -Xmx2048m -Xss1024k -XX:+EnableDynamicAgentLoading \\
  -cp "\$this_dir/$module/lib/*:\$this_dir/$module/classes" \\
  com.code_intelligence.jazzer.Jazzer --target_class=$class "\${args[@]}"
WRAPPER
  chmod +x "$OUT/$name"
  (cd "$repo/mobile/$module/src/$tests/resources/fuzz/$name" && zip -q -r "$OUT/${name}_seed_corpus.zip" .)
done <<'TARGETS'
link_frame watch-protocol jvmTest app.tandemforactual.watch.link.LinkFrameFuzzer
link_envelope watch-protocol jvmTest app.tandemforactual.watch.link.LinkEnvelopeFuzzer
watch_codec watch-protocol jvmTest app.tandemforactual.watch.WatchCodecFuzzer
order_file data jvmTest app.tandemforactual.data.orders.OrderFileFuzzer
server_url api-client jvmTest app.tandemforactual.api.client.ServerUrlFuzzer
statement_import composeApp androidHostTest app.tandemforactual.ui.core.importing.StatementImportFuzzer
recovery_key_qr composeApp androidHostTest app.tandemforactual.ui.core.session.RecoveryKeyQrFuzzer
TARGETS
