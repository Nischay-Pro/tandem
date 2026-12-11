#!/usr/bin/env bash
set -euo pipefail

repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
work="${RUNNER_TEMP:-$(mktemp -d)}/tandem-reproducible"
rebuild="$work/source"
report="$work/report"
modules=(androidApp wearApp)

rm -rf "$work"
mkdir -p "$report"
git -C "$repo_root" worktree add --detach "$rebuild" HEAD

(cd "$rebuild" && pnpm install --frozen-lockfile --prefer-offline)
(
  cd "$rebuild/mobile"
  export TZ=Pacific/Kiritimati LANG=C.UTF-8 LC_ALL=C.UTF-8
  umask 0077
  ./gradlew --no-build-cache "${modules[@]/%/:assembleRelease}"
)

list_entries() {
  python3 -I - "$1" <<'PY'
import hashlib, sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as apk:
    for info in apk.infolist():
        digest = hashlib.sha256(apk.read(info)).hexdigest()
        print(info.filename, digest, info.compress_type, info.date_time, oct(info.external_attr), len(info.extra))
PY
}

list_r8_inputs() {
  (
    cd "$1/mobile" || exit 0
    find . -path '*/build/outputs' -prune -o -path '*/intermediates/compressed_assets' -prune \
      -o -type d \( -name 'minify*WithR8' -o -name 'l8*' \) -prune -o -path '*/build/*' -type f \( \
      -name '*.class' -o -name '*.jar' -o -path '*/intermediates/*proguard*/*' \
      -o -path '*/intermediates/r8_art_profile/*' -o -path '*/intermediates/merged_art_profile/*' \
      -o -path '*/intermediates/merged_startup_profile/*' -o -path '*/intermediates/linked_resources_proto_format/*' \
      -o -path '*/intermediates/merged-not-compiled-resources/*' -o -path '*/intermediates/updated_navigation_xml/*' \
      -o -path '*/intermediates/packaged_manifests/*' \) -print0 | sort -z | xargs -0r sha256sum
  )
}

status=0
for module in "${modules[@]}"; do
  first="$(ls "$repo_root/mobile/$module/build/outputs/apk/release/"*.apk)"
  second="$(ls "$rebuild/mobile/$module/build/outputs/apk/release/"*.apk)"
  if cmp -s "$first" "$second"; then
    echo "$module: $(sha256sum "$first" | cut -d' ' -f1) matches across both builds."
    continue
  fi
  status=1
  echo "::error::The $module release APK differs between two builds of the same commit."
  cp "$first" "$report/$module-first.apk"
  cp "$second" "$report/$module-second.apk"
  diff <(list_entries "$first") <(list_entries "$second") | tee "$report/$module.diff" || true
  for build in first:"$repo_root" second:"$rebuild"; do
    saved="$report/$module-${build%%:*}-mapping"
    mkdir -p "$saved"
    find "${build#*:}/mobile/$module/build/outputs/mapping/release" -maxdepth 1 -type f \( -name mapping.txt \
      -o -name configuration.txt -o -name seeds.txt -o -name usage.txt -o -name resources.txt -o -size -5120k \) \
      -exec cp {} "$saved" \; || true
  done
done

if [[ "$status" -ne 0 ]]; then
  list_r8_inputs "$repo_root" > "$report/r8-inputs-first.txt" || true
  list_r8_inputs "$rebuild" > "$report/r8-inputs-second.txt" || true
  diff "$report/r8-inputs-first.txt" "$report/r8-inputs-second.txt" > "$report/r8-inputs.diff" || true
  sed -n 's/^[<>] \\\{0,1\}[0-9a-f]\{64\}  //p' "$report/r8-inputs.diff" | sort -u > "$report/r8-inputs-differing.txt"
  pre_r8='/(compile_library_classes_jar|full_jar|aar_main_jar|java_res_compressed_jar|merged_art_profile)/|/build/libs/'
  differing="$(grep -cvE "$pre_r8" "$report/r8-inputs-differing.txt" || true)"
  pre_r8_differing="$(grep -cE "$pre_r8" "$report/r8-inputs-differing.txt" || true)"
  if [[ ! -s "$report/r8-inputs-first.txt" || ! -s "$report/r8-inputs-second.txt" ]]; then
    echo "No R8 inputs found in one of the build trees, so they couldn't be compared."
  elif [[ "$differing" -eq 0 ]]; then
    echo "Compiled classes, keep rules, profiles and resources matched across both builds. Library jars, AAR consumer keep rules and the desugaring config come from the shared ~/.gradle cache, so they weren't compared and this doesn't prove R8 is at fault."
  else
    echo "$differing R8 input files differ between the builds; see r8-inputs-differing.txt."
  fi
  if [[ "$pre_r8_differing" -ne 0 ]]; then
    echo "$pre_r8_differing pre-R8 build intermediates that R8 doesn't read also differ; see r8-inputs-differing.txt."
  fi
fi

exit "$status"
