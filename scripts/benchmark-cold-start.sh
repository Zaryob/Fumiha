#!/usr/bin/env bash
set -euo pipefail

adb="${ADB:-${ANDROID_HOME:+$ANDROID_HOME/platform-tools/adb}}"
adb="${adb:-adb}"
serial="${ANDROID_SERIAL:?Set ANDROID_SERIAL to the test emulator}"
activity="io.github.zaryob.fumiha/.ReadingActivity"
repetitions="${1:-3}"

if [[ "$serial" != emulator-* || ! "$repetitions" =~ ^[1-9][0-9]*$ ]]; then
    printf 'Choose an emulator and a positive repetition count.\n' >&2
    exit 2
fi

logs() {
    "$adb" -s "$serial" logcat -d -s ActivityTaskManager:I |
        awk '/Fully drawn io.github.zaryob.fumiha\/.ReadingActivity:/ { print }'
}

for ((run = 1; run <= repetitions; run++)); do
    before="$(logs | wc -l | tr -d ' ')"
    "$adb" -s "$serial" shell am force-stop "${activity%/*}"
    launch="$("$adb" -s "$serial" shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$activity" | tr -d '\r')"
    if [[ "$launch" != *"LaunchState: COLD"* ]]; then
        printf '%s\nExpected a cold process launch.\n' "$launch" >&2
        exit 1
    fi
    first_frame="$(awk '/^TotalTime:/ { print $2 " ms" }' <<<"$launch")"
    fully_drawn=""
    for ((attempt = 0; attempt < 30; attempt++)); do
        fully_drawn="$(logs | awk -v previous="$before" 'NR > previous { sub(/^.*ReadingActivity: /, ""); print; exit }')"
        if [[ -n "$fully_drawn" ]]; then break; fi
        sleep 0.5
    done
    if [[ -z "$fully_drawn" ]]; then
        printf 'The activity did not report a fully drawn catalog.\n' >&2
        exit 1
    fi
    printf 'Run %s | first frame %s | catalog fully drawn %s\n' "$run" "$first_frame" "$fully_drawn"
done
