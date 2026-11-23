#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
output="${1:-$root/app/build/reports/phase0/android}"
adb="${ADB:-${ANDROID_HOME:+$ANDROID_HOME/platform-tools/adb}}"
adb="${adb:-adb}"
package=io.github.zaryob.fumiha
activity="$package/.PrototypeActivity"
mkdir -p "$output"

"$adb" shell wm size | grep -q '1860x2480'
"$adb" shell wm density | grep -q '320'
for n in $(seq 1 38); do
  "$adb" shell am start -W --activity-single-top -n "$activity" --ei tour "$n" >/dev/null
  sleep 0.35
  "$adb" exec-out screencap -p > "$output/$(printf '%02d' "$n").png"
done
