#!/usr/bin/env bash
# Renders Tandem's iOS widgets with demo data, light and dark, from the widget extension's own SwiftUI views.
# Usage: capture-ios-widgets.sh <output dir>
# The views build into a throwaway Swift package with the test in ios-widgets/, which runs on an iPhone simulator.
set -euo pipefail
mkdir -p "$1"
out="$(cd "$1" && pwd)"
here="$(cd "$(dirname "$0")" && pwd)"
ios="$here/../../mobile/iosApp"
work="$(mktemp -d)"

mkdir -p "$work/Sources/TandemWidgetViews" "$work/Tests/WidgetPreviewTests"
cp "$here/ios-widgets/Package.swift" "$work/"
cp "$here/ios-widgets/WidgetPreviewTests.swift" "$work/Tests/WidgetPreviewTests/"
cp "$ios/WidgetSnapshotStore.swift" "$ios"/Widgets/*.swift "$work/Sources/TandemWidgetViews/"
cp "$here/ios-widgets/PreviewWidgetFamily.swift" "$work/Sources/TandemWidgetViews/"
perl -0pi -e 's/^\@main\n//m' "$work/Sources/TandemWidgetViews/TandemWidgets.swift"
perl -pi -e 's/^private struct (\w+View): View/struct $1: View/; s/\@Environment\(\\\.widgetFamily\)/\@Environment(\\.previewWidgetFamily)/' "$work"/Sources/TandemWidgetViews/*.swift
if grep -n '\\\.widgetFamily)' "$work"/Sources/TandemWidgetViews/*.swift; then
  echo "A widget view still reads the WidgetKit family; the preview cannot set it" >&2
  exit 1
fi

udid="$(xcrun simctl list devices available -j | python3 -c '
import json, re, sys
version = lambda text: [int(n) for n in re.findall(r"\d+", text)]
sdk = version(sys.argv[1])
runtimes = {k: v for k, v in json.load(sys.stdin)["devices"].items() if ".iOS-" in k and version(k.split(".iOS-")[1]) <= sdk}
for runtime in sorted(runtimes, key=lambda k: version(k.split(".iOS-")[1]), reverse=True):
    for device in runtimes[runtime]:
        if re.search(r"^iPhone (?!Duo)", device["name"]):
            print(device["udid"])
            sys.exit()
' "$(xcrun --sdk iphonesimulator --show-sdk-version)")"
test -n "$udid"
xcrun simctl boot "$udid" || true
xcrun simctl bootstatus "$udid" -b

cd "$work"
scheme="$(xcodebuild -list -json | python3 -c 'import json,sys; s=json.load(sys.stdin)["workspace"]["schemes"]; print(next((x for x in s if x.endswith("-Package")), s[0]))')"
TEST_RUNNER_TANDEM_WIDGET_PREVIEWS="$out" xcodebuild test \
  -scheme "$scheme" \
  -destination "platform=iOS Simulator,id=$udid" \
  -derivedDataPath "$work/derived" \
  CODE_SIGNING_ALLOWED=NO
xcrun simctl shutdown "$udid" || true
ls -la "$out"
