#!/usr/bin/env bash
# Uploads a store-signed .ipa to App Store Connect, where it reaches TestFlight.
# Needs ASC_KEY_P8_BASE64, ASC_KEY_ID and ASC_ISSUER_ID in the environment.
# Usage: upload-ios-testflight.sh <app.ipa>
set -euo pipefail
ipa="$1"
: "${ASC_KEY_P8_BASE64:?}" "${ASC_KEY_ID:?}" "${ASC_ISSUER_ID:?}"

keys="$(mktemp -d "${RUNNER_TEMP:-/tmp}/tandem-asc-keys.XXXXXX")"
trap 'rm -rf "$keys"' EXIT
(umask 077 && printf '%s' "$ASC_KEY_P8_BASE64" | base64 --decode > "$keys/AuthKey_$ASC_KEY_ID.p8")

API_PRIVATE_KEYS_DIR="$keys" xcrun altool --upload-app --type ios --file "$ipa" \
  --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID"
echo "Uploaded $(basename "$ipa") to App Store Connect"
