#!/usr/bin/env bash
# Captures Tandem feature-gallery screenshots on the running Android phone emulator.
# Usage: capture-android-features.sh <apk> <output dir> <batch-1|batch-2> [server url]
set -euo pipefail
apk="$1"
out="$2"
batch="$3"
server="${4:-http://10.0.2.2:19753}"
package=app.tandemforactual.android.localtest
mkdir -p "$out"

adb install -r "$apk" >/dev/null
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

case "$batch" in
  batch-1)
    screens=(
      home
      home-layout
      rules
      schedules
      payees
      spending-trends
      spending-forecast
      monthly-review
      custom-reports
      dashboards
      subscriptions
      bill-calendar
      cash-flow
      budget-checkup
      change-history
    )
    ;;
  batch-2)
    screens=(
      what-if
      extra-money
      goal-timeline
      debt-payoff
      retirement
      reimbursements
      shared-bills
      residence
      household
      currencies
      automation
      bank-connections
      security
      export
      appearance
    )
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
  for screen in "${screens[@]}"; do
    adb shell am force-stop "$package"
    adb shell input keyevent KEYCODE_WAKEUP
    adb shell wm dismiss-keyguard
    adb shell am start -n "$package/app.tandemforactual.android.MainActivity" \
      --es TANDEM_SCREENSHOT_SERVER "$server" \
      --es TANDEM_SCREENSHOT_PASSWORD demo-password \
      --es TANDEM_SCREENSHOT_BUDGET "'Demo household'" \
      --es TANDEM_SCREENSHOT_SCREEN "$screen" >/dev/null
    sleep "$wait"
    wait=14
    clean_status_bar
    sleep 2
    adb exec-out screencap -p > "$out/feature-$mode-$screen.png"
    echo "captured feature-$mode-$screen"
  done
done
adb shell cmd uimode night no >/dev/null
