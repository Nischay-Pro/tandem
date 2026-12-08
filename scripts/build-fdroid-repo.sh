#!/usr/bin/env bash
# Usage: build-fdroid-repo.sh APK_CACHE_DIR OUTPUT_DIR
set -euo pipefail

apk_cache="$1"
output="$2"
: "${FDROID_REPO_KEYSTORE:?}" "${FDROID_REPO_KEYSTORE_PASSWORD:?}" "${ANDROID_HOME:?}"
repo_root="$(cd "$(dirname "$0")/.." && pwd)"
repository="${GITHUB_REPOSITORY:-Nischay-Pro/tandem}"
app=app.tandemforactual.android
keep="${FDROID_KEEP_RELEASES:-4}"

mapfile -t releases < <(
  gh api --paginate "repos/$repository/releases" \
    --jq '.[] | select(.draft | not) | select(.tag_name | test("^[0-9]{4}\\.[0-9]+\\.[0-9]+$")) | "\(.tag_name) \(.prerelease)"' |
    sort -V -r | head -n "$keep"
)
if [[ ${#releases[@]} -eq 0 ]]; then
  echo "No releases to publish." >&2
  exit 1
fi

work="$(mktemp -d)"
venv="$(mktemp -d)"
trap 'rm -rf "$work" "$venv"' EXIT
python3 -m venv "$venv"
"$venv/bin/pip" install --quiet --disable-pip-version-check --require-hashes \
  -r "$repo_root/fdroid/tools/requirements.txt"
mkdir -p "$apk_cache" "$work/repo/icons" "$work/metadata/$app/en-US/images"
cp "$repo_root/fdroid/config.yml" "$work/config.yml"
chmod 600 "$work/config.yml"
cp "$FDROID_REPO_KEYSTORE" "$work/keystore.p12"

stable_code=""
wanted=()
for release in "${releases[@]}"; do
  tag="${release% *}"
  apk="Tandem-$tag.apk"
  wanted+=("$apk")
  [[ -f "$apk_cache/$apk" ]] || gh release download "$tag" --repo "$repository" --pattern "$apk" --dir "$apk_cache"
  cp "$apk_cache/$apk" "$work/repo/"
  if [[ -z "$stable_code" && "${release#* }" == false ]]; then
    stable_code="$("$venv/bin/python" -c 'import sys; from fdroidserver import common; print(common.get_apk_id(sys.argv[1])[1])' "$apk_cache/$apk")"
  fi
done
for cached in "$apk_cache"/*.apk; do
  [[ " ${wanted[*]} " == *" $(basename "$cached") "* ]] || rm -f "$cached"
done

metadata="$work/metadata/$app.yml"
cp "$repo_root/fdroid/metadata/$app.yml" "$metadata"
[[ -n "$stable_code" ]] && echo "CurrentVersionCode: $stable_code" >> "$metadata"
listing="$repo_root/fastlane/metadata/android/en-US"
cp "$listing"/*.txt "$work/metadata/$app/en-US/"
cp -r "$listing/images/icon.png" "$listing/images/featureGraphic.png" "$listing/images/phoneScreenshots" \
  "$listing/images/sevenInchScreenshots" "$listing/images/tenInchScreenshots" "$work/metadata/$app/en-US/images/"
cp "$listing/images/icon.png" "$work/icon.png"
cp "$listing/images/icon.png" "$work/repo/icons/icon.png"

(cd "$work" && "$venv/bin/fdroid" update --pretty)

mkdir -p "$output"
rm -rf "$output/repo"
rm -rf "$work/repo/status"
cp -r "$work/repo" "$output/repo"
