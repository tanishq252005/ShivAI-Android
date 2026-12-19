#!/usr/bin/env bash
set -eu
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
adb shell dumpsys package "$pkg" > /tmp/preview-package
grep -q android.permission.RECORD_AUDIO /tmp/preview-package
if grep -q android.permission.INTERNET /tmp/preview-package; then exit 1; fi
