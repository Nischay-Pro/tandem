#!/usr/bin/env bash
# Archives a Release build signed for development, so it installs only on registered devices and can be
# driven by the accessibility inspector, then encrypts the .ipa to the certificate in IOS_DEVICE_BUILD_RECIPIENT.
# Needs ASC_KEY_P8_BASE64, ASC_KEY_ID, ASC_ISSUER_ID, APPLE_TEAM_ID and IOS_DEVICE_BUILD_RECIPIENT in the environment.
# Usage: build-ios-device.sh <version> <build number> <output.ipa.p7m>
set -euo pipefail
version="$1"
build_number="$2"
output="$(cd "$(dirname "$3")" && pwd)/$(basename "$3")"
: "${ASC_KEY_P8_BASE64:?}" "${ASC_KEY_ID:?}" "${ASC_ISSUER_ID:?}" "${APPLE_TEAM_ID:?}" "${IOS_DEVICE_BUILD_RECIPIENT:?}"

work="$(mktemp -d "${RUNNER_TEMP:-/tmp}/tandem-device.XXXXXX")"
trap 'rm -rf "$work"' EXIT
recipient="$work/recipient.crt"
printf '%s\n' "$IOS_DEVICE_BUILD_RECIPIENT" > "$recipient"
key="$work/AuthKey_$ASC_KEY_ID.p8"
(umask 077 && printf '%s' "$ASC_KEY_P8_BASE64" | base64 --decode > "$key")

auth=(
  -allowProvisioningUpdates
  -authenticationKeyPath "$key"
  -authenticationKeyID "$ASC_KEY_ID"
  -authenticationKeyIssuerID "$ASC_ISSUER_ID"
)
archive="$work/TandemForActual.xcarchive"

xcodebuild \
  -quiet \
  -project mobile/iosApp/TandemForActual.xcodeproj \
  -scheme TandemForActual \
  -configuration Release \
  -destination "generic/platform=iOS" \
  -derivedDataPath "${RUNNER_TEMP:-/tmp}/tandem-ios-device-derived" \
  -archivePath "$archive" \
  "${auth[@]}" \
  DEVELOPMENT_TEAM="$APPLE_TEAM_ID" \
  MARKETING_VERSION="$version" \
  CURRENT_PROJECT_VERSION="$build_number" \
  TANDEM_VERSION="$version" \
  archive

cat > "$work/ExportOptions.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key>
  <string>debugging</string>
  <key>signingStyle</key>
  <string>automatic</string>
  <key>teamID</key>
  <string>$APPLE_TEAM_ID</string>
  <key>compileBitcode</key>
  <false/>
  <key>thinning</key>
  <string>&lt;none&gt;</string>
</dict>
</plist>
EOF

xcodebuild \
  -quiet \
  -exportArchive \
  -archivePath "$archive" \
  -exportOptionsPlist "$work/ExportOptions.plist" \
  -exportPath "$work/export" \
  "${auth[@]}"

ipa="$(ls "$work"/export/*.ipa)"
openssl smime -encrypt -binary -aes256 -outform DER -in "$ipa" -out "$output" "$recipient"
rm -f "$ipa"
echo "Exported and encrypted Tandem $version ($build_number)."
