#!/usr/bin/env bash
# Captures the Wear OS app on the running watch emulator from the debug build's screenshot activity.
# Usage: capture-wear.sh <apk> <output dir> <set name>
set -euo pipefail
apk="$1"
out="$2"
set_name="$3"
package=app.tandemforactual.android.localtest
activity="$package/app.tandemforactual.wear.screenshots.ScreenshotActivity"
mkdir -p "$out"

adb install -r "$apk" >/dev/null
adb shell settings put system screen_off_timeout 600000 || true
adb shell svc power stayon true || true

focused() { adb shell dumpsys window | awk '/mCurrentFocus/ {print; exit}' | tr -d '\r'; }

# A fresh Wear OS emulator sits on its setup screen; test mode skips pairing with a phone.
adb shell am broadcast -a com.google.android.clockwork.action.TEST_MODE >/dev/null || true
adb shell settings put secure user_setup_complete 1 || true
adb shell settings put global device_provisioned 1 || true
for _ in $(seq 1 60); do
  current="$(focused)"
  if [ -n "$current" ] && ! grep -qiE 'setup|oobe|starting' <<<"$current"; then break; fi
  sleep 5
done
echo "Focused before capture: $(focused)"

size="$(adb shell wm size | awk -F': ' '/Physical size/ {print $2}' | tr -d '\r')"
width="${size%x*}"
height="${size#*x}"

screen_hash() { adb exec-out screencap -p | sha1sum | cut -d' ' -f1; }

app_in_front() { grep -q ScreenshotActivity <<<"$(focused)"; }

app_resumed() { adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | grep -q ScreenshotActivity; }

wait_stable() {
  local previous="" current
  for _ in $(seq 1 10); do
    current="$(screen_hash)"
    if [ "$current" = "$previous" ] && [ "$current" != "$1" ]; then return 0; fi
    previous="$current"
    sleep 1
  done
  return 1
}

launch() {
  adb shell am force-stop "$package"
  adb shell input keyevent KEYCODE_HOME || true
  sleep 2
  local home
  home="$(screen_hash)"
  for _ in $(seq 1 12); do
    adb shell am start -W -n "$activity" "$@" >/dev/null
    sleep 3
    if app_in_front && app_resumed; then
      sleep 2
      if wait_stable "$home"; then return; fi
    fi
  done
  echo "ScreenshotActivity never drew over the watch face: $(focused)" >&2
  exit 1
}

snap_app() {
  if ! app_in_front; then
    echo "Refusing to capture $1: ScreenshotActivity is not focused ($(focused))" >&2
    exit 1
  fi
  adb exec-out screencap -p > "$out/wear-$set_name-$1.png"
}

launch
snap_app glance

glance="$(screen_hash)"
moved=false
for _ in 1 2 3; do
  adb shell input swipe $((width * 4 / 5)) $((height / 2)) $((width / 5)) $((height / 2)) 250
  sleep 2
  if wait_stable "$glance"; then moved=true; break; fi
done
if [ "$moved" != true ]; then
  echo "Swipe to the bills page never moved the pager" >&2
  exit 1
fi
snap_app bills

launch --es screen add
snap_app add

show_tile() {
  adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation add-tile \
    --ecn component "$package/app.tandemforactual.wear.tiles.LeftToSpendTileService" >/dev/null || true
  adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SYSUI --es operation show-tile --ei index 0 >/dev/null || true
  sleep 6
}

adb shell am force-stop "$package"
adb shell input keyevent KEYCODE_HOME || true
sleep 2
face="$(screen_hash)"
show_tile
if ! wait_stable "$face"; then
  echo "Tile not showing yet, retrying" >&2
  show_tile
  if ! wait_stable "$face"; then
    echo "Tile never replaced the watch face: $(focused)" >&2
    exit 1
  fi
fi
adb exec-out screencap -p > "$out/wear-$set_name-tile.png"

adb shell am force-stop "$package"
ls -la "$out"
