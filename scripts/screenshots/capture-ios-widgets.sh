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

runtime="$(xcrun simctl list runtimes -j | python3 -c 'import json,sys; r=[x for x in json.load(sys.stdin)["runtimes"] if x["platform"]=="iOS" and x["isAvailable"]]; print(r[-1]["identifier"])')"
type="$(xcrun simctl list devicetypes -j | python3 -c 'import json,re,sys; t=[d for d in json.load(sys.stdin)["devicetypes"] if re.match(r"iPhone \d+( Pro)?$", d["name"])]; print(t[-1]["identifier"])')"
udid="$(xcrun simctl create widget-previews "$type" "$runtime")"
xcrun simctl boot "$udid"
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
