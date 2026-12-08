#!/usr/bin/env bash
# Uploads a store-signed .ipa to App Store Connect, where it reaches TestFlight.
# With --validate, runs App Store Connect's own checks on the .ipa without uploading it.
# Needs ASC_KEY_P8_BASE64, ASC_KEY_ID and ASC_ISSUER_ID in the environment.
# Usage: upload-ios-testflight.sh [--validate] <app.ipa>
set -euo pipefail
action=--upload-app
if [[ "${1:-}" == --validate ]]; then
  action=--validate-app
  shift
fi
ipa="$1"
: "${ASC_KEY_P8_BASE64:?}" "${ASC_KEY_ID:?}" "${ASC_ISSUER_ID:?}"

keys="$(mktemp -d "${RUNNER_TEMP:-/tmp}/tandem-asc-keys.XXXXXX")"
trap 'rm -rf "$keys"' EXIT
(umask 077 && printf '%s' "$ASC_KEY_P8_BASE64" | base64 --decode > "$keys/AuthKey_$ASC_KEY_ID.p8")

API_PRIVATE_KEYS_DIR="$keys" xcrun altool "$action" --type ios --file "$ipa" \
  --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID"
if [[ "$action" == --validate-app ]]; then
  echo "App Store Connect accepted $(basename "$ipa")"
else
  echo "Uploaded $(basename "$ipa") to App Store Connect"
fi
