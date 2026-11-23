#!/usr/bin/env bash
set -euo pipefail

# Run against the dedicated screenshot AVD. The script resets only its fixture state.
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-emulator-5554}"
destination="${1:-docs/screenshots}"
if [[ -n "${ANDROID_HOME:-}" ]]; then
  adb_bin="$ANDROID_HOME/platform-tools/adb"
elif [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
  adb_bin="$ANDROID_SDK_ROOT/platform-tools/adb"
else
  adb_bin=adb
fi
adb=("$adb_bin" -s "$serial")
if [[ "$serial" != emulator-* ]] || ! "${adb[@]}" emu avd name | awk 'NR==1 && $1 ~ /^FumihaApi36[[:space:]]*$/ {found=1} END {exit !found}'; then
  echo 'Start the dedicated Android 16 AVD named FumihaApi36 before running this script.' >&2
  exit 1
fi

work=$(mktemp -d)
restore() {
  "${adb[@]}" shell wm size reset >/dev/null || true
  "${adb[@]}" shell wm density reset >/dev/null || true
  rm -rf "$work"
}
trap restore EXIT
"${adb[@]}" shell wm size reset
"${adb[@]}" shell wm density reset
mode=$("${adb[@]}" shell wm size)
density=$("${adb[@]}" shell wm density)
if [[ "$mode" != *"1860x2480"* || "$density" != *"320"* ]]; then
  echo 'Configure the AVD with a physical 1860x2480 screen and 320 dpi.' >&2
  exit 1
fi

python3 scripts/make-fixtures.py "$work"
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
"${adb[@]}" install -r app/build/outputs/apk/debug/app-debug.apk
"${adb[@]}" install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
package=io.github.zaryob.fumiha
"${adb[@]}" shell pm clear "$package"
"${adb[@]}" shell pm clear com.google.android.documentsui
"${adb[@]}" shell mkdir -p /sdcard/Documents
"${adb[@]}" push "$work/FumihaFixtures" /sdcard/Documents/
"${adb[@]}" push "$work/FumihaLarge" /sdcard/Documents/
"${adb[@]}" shell settings put system accelerometer_rotation 0
"${adb[@]}" shell settings put system user_rotation 0

run_test() {
  "${adb[@]}" shell am instrument -w -r -e capture true -e class "$package.LibraryFlowTest#$1" \
    "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$work/test.log"
  awk '/^OK \(1 test\)/ {found=1} END {exit !found}' "$work/test.log"
}

run_test libraryWorkflow
"${adb[@]}" shell wm size 780x1640
"${adb[@]}" shell wm density 320
run_test compactPortrait
mkdir -p "$destination"
"${adb[@]}" pull "/sdcard/Android/data/$package/files/screenshots/." "$destination/"
