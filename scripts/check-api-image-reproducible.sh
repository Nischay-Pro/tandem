#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 4 ]]; then
  echo "Usage: $0 <build context> <version> <commit> <build date>" >&2
  exit 2
fi
context="$1"
version="$2"
commit="$3"
build_date="$4"

work="$(mktemp -d "${TMPDIR:-/tmp}/tandem-api-reproducible.XXXXXX")"
trap 'rm -rf -- "$work"' EXIT

SOURCE_DATE_EPOCH="$(date -u -d "$build_date" +%s)"
export SOURCE_DATE_EPOCH

for build in first second; do
  docker buildx build \
    --no-cache \
    --quiet \
    --platform linux/amd64 \
    --file services/api/Dockerfile \
    --build-arg "TANDEM_VERSION=$version" \
    --build-arg "TANDEM_COMMIT=$commit" \
    --build-arg "TANDEM_BUILD_DATE=$build_date" \
    --output "type=oci,dest=$work/$build.tar,rewrite-timestamp=true" \
    "$context" >/dev/null
  mkdir "$work/$build"
  tar -xf "$work/$build.tar" -C "$work/$build"
done

python3 -I - "$work/first" "$work/second" <<'PY'
import json, sys, tarfile
from pathlib import Path

def blob(root, digest):
    return Path(root, "blobs", *digest.split(":"))

def manifest(root):
    index = json.loads(Path(root, "index.json").read_text())
    return json.loads(blob(root, index["manifests"][0]["digest"]).read_text())

def files(root, layer):
    with tarfile.open(blob(root, layer["digest"])) as archive:
        return {
            member.name: (member.mode, member.uid, member.gid, member.mtime, member.size,
                          archive.extractfile(member).read() if member.isfile() else member.linkname)
            for member in archive.getmembers()
        }

first, second = sys.argv[1:]
first_manifest, second_manifest = manifest(first), manifest(second)
if first_manifest == second_manifest:
    print(first_manifest["config"]["digest"])
    sys.exit(0)

print("::error::Two builds of the same commit produced different API images.", file=sys.stderr)
for a, b in zip(first_manifest["layers"], second_manifest["layers"]):
    if a["digest"] == b["digest"]:
        continue
    left, right = files(first, a), files(second, b)
    for name in sorted(left.keys() | right.keys()):
        if left.get(name) != right.get(name):
            print(f"differs: {name}", file=sys.stderr)
sys.exit(1)
PY
