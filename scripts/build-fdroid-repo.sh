#!/usr/bin/env bash
# Usage: build-fdroid-repo.sh APK_CACHE_DIR OUTPUT_DIR
set -euo pipefail

apk_cache="$1"
output="$2"
: "${FDROID_REPO_KEYSTORE:?}" "${FDROID_REPO_KEYSTORE_PASSWORD:?}"
repo_root="$(cd "$(dirname "$0")/.." && pwd)"
repository="${GITHUB_REPOSITORY:-Nischay-Pro/tandem}"
app=app.tandemforactual.android
image=registry.gitlab.com/fdroid/docker-executable-fdroidserver@sha256:bfafb88b9df30051d960d82a84707122cb94685b1bbcf10169c531bc3d43e84d
keep="${FDROID_KEEP_RELEASES:-6}"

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
trap 'rm -rf "$work"' EXIT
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
    stable_code="$(git -C "$repo_root" rev-list --count "refs/tags/$tag")"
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
cp "$listing/images/icon.png" "$work/repo/icons/icon.png"

docker run --rm -e FDROID_REPO_KEYSTORE_PASSWORD -e OWNER="$(id -u):$(id -g)" \
  -e GIT_CONFIG_COUNT=1 -e GIT_CONFIG_KEY_0=safe.directory -e GIT_CONFIG_VALUE_0="*" \
  -v "$work:/repo" -w /repo --entrypoint sh "$image" \
  -c '. /etc/profile.d/bsenv.sh && "$fdroidserver/fdroid" update --pretty; status=$?; chown -R "$OWNER" /repo; exit $status'

rm -f "$work"/repo/*.apk
mkdir -p "$output"
rm -rf "$output/repo"
rm -rf "$work/repo/status"
cp -r "$work/repo" "$output/repo"
