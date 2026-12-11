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
  (cd "$1/mobile" && find . -path '*/build/*' \( -name '*.class' -o -name '*.jar' \) -not -path '*/build/outputs/*' -print0 | sort -z | xargs -0r sha256sum)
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
    cp "${build#*:}/mobile/$module/build/outputs/mapping/release/mapping.txt" "$report/$module-${build%%:*}-mapping.txt" || true
  done
done

if [[ "$status" -ne 0 ]]; then
  diff <(list_r8_inputs "$repo_root") <(list_r8_inputs "$rebuild") > "$report/r8-inputs.diff" || true
  echo "$(grep -c '^<' "$report/r8-inputs.diff" || true) compiled class or jar files differ before R8; see r8-inputs.diff."
fi

exit "$status"
