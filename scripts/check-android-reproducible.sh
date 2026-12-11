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

r8_input_paths="^\\./(androidApp|wearApp)/build/intermediates/(\
(built_in_kotlinc|javac|compile_and_runtime_r_class_jar|aapt_proguard_file|generated_proguard_file|\
merged_startup_profile|linked_resources_proto_format|merged-not-compiled-resources|packaged_manifests)/release/|\
merged_java_res/release/merge[A-Za-z]*JavaResource/base\\.jar$|r8_art_profile/release/expand[A-Za-z]*ArtProfileWildcards/|default_proguard_files/global/)\
|^\\./(androidApp|wearApp)/build/generated/updated_navigation_xml/release/\
|^\\./[^/]+/build/intermediates/(runtime_library_classes_jar|consumer_proguard_dir)/(androidMain|release)/"

list_build_files() {
  (
    cd "$1/mobile" || exit 0
    find . -path '*/build/outputs' -prune -o -path '*/intermediates/compressed_assets' -prune \
      -o -type d \( -name 'minify*WithR8' -o -name 'l8*' \) -prune -o -path '*/build/*' -type f \( \
      -name '*.class' -o -name '*.jar' -o -path '*/intermediates/*proguard*/*' \
      -o -path '*/intermediates/r8_art_profile/*' -o -path '*/intermediates/merged_art_profile/*' \
      -o -path '*/intermediates/merged_startup_profile/*' -o -path '*/intermediates/linked_resources_proto_format/*' \
      -o -path '*/intermediates/merged-not-compiled-resources/*' -o -path '*/generated/updated_navigation_xml/*' \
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
  list_build_files "$repo_root" > "$report/build-files-first.txt" || true
  list_build_files "$rebuild" > "$report/build-files-second.txt" || true
  diff "$report/build-files-first.txt" "$report/build-files-second.txt" > "$report/build-files.diff" || true
  sed -n 's/^[<>] \\\{0,1\}[0-9a-f]\{64\}  //p' "$report/build-files.diff" | sort -u > "$report/build-files-differing.txt"
  compared=()
  for module in "${modules[@]}"; do
    module_paths="^\\./$module/build/"
    for list in first second; do
      found="$(sed -n 's/^\\\{0,1\}[0-9a-f]\{64\}  //p' "$report/build-files-$list.txt" | grep -E "$r8_input_paths" | grep -cE "$module_paths" || true)"
      [[ "$found" -ne 0 ]] || break
    done
    if [[ "$found" -eq 0 ]]; then
      echo "$module: no R8 inputs found in one of the build trees, so they couldn't be compared."
      grep -vE "$module_paths" "$report/build-files-differing.txt" > "$report/build-files-kept.txt" || true
      mv "$report/build-files-kept.txt" "$report/build-files-differing.txt"
    else
      compared+=("$module")
    fi
  done
  differing="$(grep -cE "$r8_input_paths" "$report/build-files-differing.txt" || true)"
  other_differing="$(grep -cvE "$r8_input_paths" "$report/build-files-differing.txt" || true)"
  if [[ "${#compared[@]}" -ne 0 && "$differing" -eq 0 ]]; then
    echo "R8 inputs (classes, keep rules, profiles and resources) for ${compared[*]} matched across both builds. Library jars, AAR consumer keep rules and the desugaring config from the shared ~/.gradle cache, and filtered library keep rules under <lib>/build/.transforms, weren't compared, so this doesn't prove R8 is at fault."
  elif [[ "${#compared[@]}" -ne 0 ]]; then
    echo "$differing R8 input files differ between the builds; see build-files-differing.txt."
  fi
  if [[ "$other_differing" -ne 0 ]]; then
    echo "$other_differing other build intermediates that R8 doesn't read also differ; see build-files-differing.txt."
  fi
fi

exit "$status"
