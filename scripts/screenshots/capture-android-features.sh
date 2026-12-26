#!/usr/bin/env bash
# Captures Tandem feature-gallery screenshots on the running Android phone emulator.
# Usage: capture-android-features.sh <apk> <output dir> <pages-K-of-N|pages-review|batch-accents|widgets> [server url] [device]
# The page batches capture screen specs from docs/features.yml; pages-review runs only the Year in review specs.
set -euo pipefail
apk="$1"
out="$2"
batch="$3"
server="${4:-http://10.0.2.2:19753}"
device="${5:-gallery}"
package=app.tandemforactual.android.localtest
mkdir -p "$out"

adb install -r "$apk" >/dev/null
if [[ "$device" == zflip-cover || "$device" == zflip-cover-large-text ]]; then
  # A 720 x 748 display at 320 dpi gives the review a short, 360 x 374 dp cover-sized viewport.
  adb shell wm size 720x748
  adb shell wm density 320
fi
if [[ "$device" == zflip-cover-large-text ]]; then
  adb shell settings put system font_scale 1.5
fi
if [[ "$server" == http://localhost:* ]]; then adb reverse "tcp:${server##*:}" "tcp:${server##*:}" >/dev/null; fi
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
clean_status_bar() {
  demo exit
  demo enter
  demo clock -e hhmm 0941
  demo battery -e level 100 -e plugged false
  demo network -e wifi show -e level 4 -e fully true
  demo network -e mobile hide
  demo notifications -e visible false
}

screens=()
case "$batch" in
  pages-*-of-*)
    shard="${batch#pages-}"
    mapfile -t screens < <(python3 "$(dirname "$0")/page-captures.py" list --shard "${shard%-of-*}" --of "${shard#*-of-}")
    [ "${#screens[@]}" -gt 0 ] || { echo "No screens for $batch" >&2; exit 2; }
    ;;
  pages-review)
    mapfile -t screens < <(python3 "$(dirname "$0")/page-captures.py" list --screen year-review)
    [ "${#screens[@]}" -gt 0 ] || { echo "No year review screens found" >&2; exit 2; }
    ;;
  batch-accents)
    accents=(
      ACTUAL_PURPLE
      CLARITY
      WARM
      TEAL
      BLUE
      VIOLET
      AMBER
      ROSE
    )
    wait=65
    sleep 5
    for mode in light dark; do
      if [ "$mode" = dark ]; then adb shell cmd uimode night yes >/dev/null; else adb shell cmd uimode night no >/dev/null; fi
      clean_status_bar
      for accent in "${accents[@]}"; do
        adb shell am force-stop "$package"
        adb shell input keyevent KEYCODE_WAKEUP
        adb shell wm dismiss-keyguard
        adb shell am start -n "$package/app.tandemforactual.android.MainActivity" \
          --es TANDEM_SCREENSHOT_SERVER "$server" \
          --es TANDEM_SCREENSHOT_PASSWORD demo-password \
          --es TANDEM_SCREENSHOT_BUDGET "'Demo household'" \
          --es TANDEM_SCREENSHOT_SCREEN budget \
          --es TANDEM_SCREENSHOT_ACCENT "$accent" >/dev/null
        sleep "$wait"
        wait=14
        clean_status_bar
        sleep 2
        adb exec-out screencap -p > "$out/accent-$mode-${accent,,}.png"
        echo "captured accent-$mode-${accent,,}"
      done
    done
    adb shell cmd uimode night no >/dev/null
    exit 0
    ;;
  widgets)
    sleep 5
    for mode in light dark; do
      if [ "$mode" = dark ]; then adb shell cmd uimode night yes >/dev/null; else adb shell cmd uimode night no >/dev/null; fi
      clean_status_bar
      for page in home more cover long; do
        adb shell am force-stop "$package"
        adb shell input keyevent KEYCODE_WAKEUP
        adb shell wm dismiss-keyguard
        adb shell am start -n "$package/app.tandemforactual.android.WidgetPreviewActivity" --es page "$page" >/dev/null
        sleep 8
        clean_status_bar
        sleep 2
        adb exec-out screencap -p > "$out/widgets-android-$mode-$page.png"
        echo "captured widgets-android-$mode-$page"
      done
    done
    adb shell cmd uimode night no >/dev/null
    exit 0
    ;;
  *)
    echo "Unknown feature batch: $batch" >&2
    exit 2
    ;;
esac

wait=65
sleep 5
for mode in light dark; do
  if [ "$mode" = dark ]; then adb shell cmd uimode night yes >/dev/null; else adb shell cmd uimode night no >/dev/null; fi
  clean_status_bar
  for line in "${screens[@]}"; do
    IFS='|' read -r id screen select scroll <<<"$line"
    adb shell am force-stop "$package"
    adb shell input keyevent KEYCODE_WAKEUP
    adb shell wm dismiss-keyguard
    adb shell am start -n "$package/app.tandemforactual.android.MainActivity" \
      --es TANDEM_SCREENSHOT_SERVER "$server" \
      --es TANDEM_SCREENSHOT_PASSWORD demo-password \
      --es TANDEM_SCREENSHOT_BUDGET "'Demo household'" \
      --es TANDEM_SCREENSHOT_SCREEN "$screen" \
      ${select:+--es TANDEM_SCREENSHOT_SELECT "'$select'"} >/dev/null
    sleep "$wait"
    wait=22
    if [ "$screen" = year-review ]; then
      size="$(adb shell wm size | awk -F': ' '/Override size:/ {size=$2} /Physical size:/ && !size {size=$2} END {print size}' | tr -d '\r')"
      width="${size%x*}"
      height="${size#*x}"
      if [ "$scroll" = end ]; then
        start_y=$((height * 8 / 10))
        end_y=$((height / 5))
      else
        start_y=$((height / 5))
        end_y=$((height * 8 / 10))
      fi
      for _ in 1 2 3 4 5 6 7 8; do
        adb shell input swipe "$((width / 2))" "$start_y" "$((width / 2))" "$end_y" 250
        sleep 0.5
      done
      if [ "$scroll" = end ]; then
        sleep 2
      fi
    fi
    clean_status_bar
    sleep 2
    adb exec-out screencap -p > "$out/feature-$mode-$id.png"
    echo "captured feature-$mode-$id"
  done
done
adb shell cmd uimode night no >/dev/null
