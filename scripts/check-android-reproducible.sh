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

compare_build_files() {
  python3 -I - "$1/mobile" "$2/mobile" "$3" <<'PY'
import hashlib, json, os, sys

first, second, report = sys.argv[1:]


def hashes(root):
    found = {}
    for module in sorted(os.listdir(root)) if os.path.isdir(root) else []:
        for area in ("intermediates", "generated"):
            for directory, subdirs, files in os.walk(os.path.join(root, module, "build", area)):
                subdirs[:] = [d for d in subdirs if d not in ("compressed_assets", "tmp")]
                for name in files:
                    path = os.path.join(directory, name)
                    if os.path.islink(path) or not os.path.isfile(path):
                        continue
                    digest = hashlib.sha256()
                    with open(path, "rb") as file:
                        for chunk in iter(lambda: file.read(1 << 20), b""):
                            digest.update(chunk)
                    found[os.path.relpath(path, root)] = digest.hexdigest()
    return found


a, b = hashes(first), hashes(second)
lines, paths = [], []
for path in sorted(a.keys() | b.keys()):
    if path not in b:
        kind, digests = "only-first", a[path]
    elif path not in a:
        kind, digests = "only-second", b[path]
    elif a[path] != b[path]:
        kind, digests = "differs", f"{a[path]} {b[path]}"
    else:
        continue
    lines.append(f"{kind} {digests} {json.dumps(path)}")
    paths.append(f"{kind} {json.dumps(path)}")
with open(os.path.join(report, "build-files.diff"), "w") as out:
    out.writelines(line + "\n" for line in lines)
if paths:
    count = "1 file differs" if len(paths) == 1 else f"{len(paths)} files differ"
    summary = [f"{count} under build/intermediates or build/generated between the builds."]
    summary += paths[:50]
    summary.append("Compare the mapping files and the build-file diff to find the first step that differs.")
else:
    summary = ["No build files differ before packaging."]
with open(os.path.join(report, "build-files-summary.txt"), "w") as out:
    out.writelines(line + "\n" for line in summary)
print("\n".join(summary))
PY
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
  compare_build_files "$repo_root" "$rebuild" "$report" || true
fi

exit "$status"
