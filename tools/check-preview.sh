#!/usr/bin/env bash
set -euo pipefail
apk="${SHIVAI_QA_APK:-app/build/outputs/apk/debug/app-debug.apk}"
pkg=com.shivai.memory.preview
qa=build/qa
mkdir -p "$qa"
# Preserve diagnostics even when an early UI assertion fails.
capture_evidence(){
  if [ ! -s "$qa/recorder-home.png" ]; then adb exec-out screencap -p > "$qa/recorder-home.png" 2>/dev/null || true; fi
  adb logcat -d -t 1000 > "$qa/device-logcat.txt" 2>/dev/null || true
  adb shell dumpsys activity activities > "$qa/activities.txt" 2>/dev/null || true
}
trap capture_evidence EXIT
adb install -r "$apk"
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
adb shell am start -W -n "$pkg/com.shivai.memory.MainActivity" | tee "$qa/launch.txt"
# Startup / system overlays may take time in a loaded CI emulator.
# Explicitly require the actual recorder CTA, not just that the process exists.
visible=0
for try in $(seq 1 8); do
  sleep 2
  adb shell pidof "$pkg" || { echo "Recorder process not running"; exit 1; }
  adb shell uiautomator dump /sdcard/preview.xml || continue
  adb pull /sdcard/preview.xml "$qa/ui.xml" || continue
  if grep -Fq 'text="Start recording"' "$qa/ui.xml" && grep -Fq '/recorder_start"' "$qa/ui.xml"; then
    visible=1; break
  fi
  echo "Recorder CTA not visible on attempt $try"
done
capture_evidence
if [ "$visible" != 1 ]; then
  echo "::error::Recorder start control did not appear on the initial screen. See QA UI hierarchy, screenshot and logcat."
  exit 1
fi
adb shell dumpsys package "$pkg" > "$qa/package.txt"
grep -Fq android.permission.RECORD_AUDIO "$qa/package.txt" || { echo "::error::Missing microphone permission"; exit 1; }
if grep -Fq android.permission.INTERNET "$qa/package.txt"; then echo "::error::Offline preview requests Internet permission"; exit 1; fi
adb shell am force-stop "$pkg"
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w "$pkg.test/com.shivai.memory.PreviewSmoke" | tee "$qa/android-smoke.log"
adb logcat -d -s ShivAiSmoke:I > "$qa/speech-results.log"
grep -Fq 'SHIVAI_SMOKE_PASS' "$qa/android-smoke.log" || { echo "::error::Runtime smoke failed; see android-smoke.log"; exit 1; }
if grep -Fq 'SHIVAI_SMOKE_FAIL' "$qa/android-smoke.log"; then exit 1; fi
