#!/usr/bin/env bash
# Archives and exports a store-signed Release .ipa; upload it with upload-ios-testflight.sh.
# Needs ASC_KEY_P8_BASE64, ASC_KEY_ID, ASC_ISSUER_ID and APPLE_TEAM_ID in the environment.
# Usage: build-ios-appstore.sh <version, such as 2026.12.3> <build number> <output.ipa>
set -euo pipefail
version="$1"
build_number="$2"
output="$(cd "$(dirname "$3")" && pwd)/$(basename "$3")"
: "${ASC_KEY_P8_BASE64:?}" "${ASC_KEY_ID:?}" "${ASC_ISSUER_ID:?}" "${APPLE_TEAM_ID:?}"

work="$(mktemp -d "${RUNNER_TEMP:-/tmp}/tandem-appstore.XXXXXX")"
trap 'rm -rf "$work"' EXIT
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
  -project mobile/iosApp/TandemForActual.xcodeproj \
  -scheme TandemForActual \
  -configuration Release \
  -destination "generic/platform=iOS" \
  -derivedDataPath "${RUNNER_TEMP:-/tmp}/tandem-ios-appstore-derived" \
  -archivePath "$archive" \
  "${auth[@]}" \
  DEVELOPMENT_TEAM="$APPLE_TEAM_ID" \
  MARKETING_VERSION="$version" \
  CURRENT_PROJECT_VERSION="$build_number" \
  TANDEM_VERSION="$version" \
  archive

app="$archive/Products/Applications/TandemForActual.app"
test -d "$app/PlugIns/TandemShare.appex"
test -d "$app/PlugIns/TandemWidgets.appex"
test -d "$app/Watch/TandemWatch.app"
python3 scripts/check-app-intents-metadata.py "$archive"

cat > "$work/ExportOptions.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>method</key>
  <string>app-store-connect</string>
  <key>destination</key>
  <string>export</string>
  <key>signingStyle</key>
  <string>automatic</string>
  <key>teamID</key>
  <string>$APPLE_TEAM_ID</string>
  <key>uploadSymbols</key>
  <true/>
  <key>manageAppVersionAndBuildNumber</key>
  <false/>
</dict>
</plist>
EOF

xcodebuild \
  -exportArchive \
  -archivePath "$archive" \
  -exportOptionsPlist "$work/ExportOptions.plist" \
  -exportPath "$work/export" \
  "${auth[@]}"

cp "$work"/export/*.ipa "$output"
echo "Exported Tandem $version ($build_number) to $output"
