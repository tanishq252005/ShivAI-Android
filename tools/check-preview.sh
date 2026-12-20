#!/usr/bin/env bash
set -euo pipefail
apk=app/build/outputs/apk/debug/app-debug.apk
pkg=com.shivai.memory.preview
adb install -r "$apk"
adb shell am start -W -n "$pkg/com.shivai.memory.MainActivity"
sleep 3
adb shell pidof "$pkg"
adb shell uiautomator dump /sdcard/preview.xml
adb pull /sdcard/preview.xml /tmp/preview.xml
grep -q 'Be here.' /tmp/preview.xml
grep -q 'Start recording' /tmp/preview.xml
mkdir -p build/qa
adb exec-out screencap -p > build/qa/recorder-home.png
cp /tmp/preview.xml build/qa/ui.xml
adb shell dumpsys package "$pkg" > /tmp/preview-package
grep -q android.permission.RECORD_AUDIO /tmp/preview-package
if grep -q android.permission.INTERNET /tmp/preview-package; then exit 1; fi
adb shell am force-stop "$pkg"
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w "$pkg.test/com.shivai.memory.PreviewSmoke" | tee /tmp/shivai-smoke.log
cp /tmp/shivai-smoke.log build/qa/android-smoke.log
adb logcat -d -s ShivAiSmoke:I > build/qa/speech-results.log
grep -q 'SHIVAI_SMOKE_PASS' /tmp/shivai-smoke.log
