#!/usr/bin/env bash
# Runs the online flow test (OnlineFlow) on the Android emulator against the
# Firebase Auth and Firestore emulators already running on this machine.
set -u
pkg=com.shivai.memory.preview; out=build/online-qa; mkdir -p "$out"
adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk > /dev/null
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk > /dev/null
adb logcat -c
adb shell am instrument -w -e shivai_mode online "$pkg.test/com.shivai.memory.PreviewSmoke" | tee "$out/instrument.txt"
adb logcat -d -s ShivAiOnline:V > "$out/online.log"
cat "$out/online.log" | sed 's/^.*ShivAiOnline: //' | grep -E "^(OK|FAIL|ONLINE)" | tee "$out/summary.txt"
adb logcat -d > "$out/logcat.txt"
if grep -q "ONLINE_PASS" "$out/summary.txt"; then exit 0; fi
grep -E "FATAL EXCEPTION" -A20 "$out/logcat.txt" | head -40
echo "::error::Online flow test failed. See summary above."
exit 1
