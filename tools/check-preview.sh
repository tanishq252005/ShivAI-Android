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
# Let System UI settle after a cold emulator boot before the app launch.
sleep 8
adb shell am start -W -n "$pkg/com.shivai.memory.MainActivity" --ez shivai_test_skip_login true | tee "$qa/launch.txt"
# Startup / system overlays may take time in a loaded CI emulator.
# Explicitly require the actual recorder CTA, not just that the process exists.
visible=0
recoveries=0
for try in $(seq 1 10); do
  sleep 2
  adb shell pidof "$pkg" || { echo "Recorder process not running"; exit 1; }
  adb shell uiautomator dump /sdcard/preview.xml || continue
  adb pull /sdcard/preview.xml "$qa/ui.xml" || continue
  screen=$(python3 tools/ui_gate.py "$qa/ui.xml") || continue
  if [ "$screen" = RECORDER_READY ]; then
    visible=1; break
  fi
  if [[ "$screen" == SYSTEM_UI_WAIT* ]] && [ "$recoveries" -lt 3 ]; then
    recoveries=$((recoveries+1))
    cp "$qa/ui.xml" "$qa/system-ui-anr-$recoveries.xml"
    adb exec-out screencap -p > "$qa/system-ui-anr-$recoveries.png" || true
    read -r _ x y <<< "$screen"
    echo "::warning::Android System UI ANR blocked recorder; choosing Wait ($recoveries/3)."
    adb shell input tap "$x" "$y"
    sleep 6
  elif [ "$screen" = APP_OR_OTHER_ANR ]; then
    echo "::error::An app or other process ANR blocked recorder; not dismissing it."
    exit 1
  else
    echo "Recorder CTA not visible on attempt $try ($screen)"
  fi
done
capture_evidence
if [ "$visible" != 1 ]; then
  echo "::error::Recorder start control did not appear on the initial screen. See QA UI hierarchy, screenshot and logcat."
  exit 1
fi
adb shell dumpsys package "$pkg" > "$qa/package.txt"
grep -Fq android.permission.RECORD_AUDIO "$qa/package.txt" || { echo "::error::Missing microphone permission"; exit 1; }
# Internet is used only by the optional ShivAi server (Server.java).
adb shell am force-stop "$pkg"
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant "$pkg" android.permission.RECORD_AUDIO
adb shell am instrument -w "$pkg.test/com.shivai.memory.PreviewSmoke" | tee "$qa/android-smoke.log"
adb logcat -d -s ShivAiSmoke:I ShivAi:W > "$qa/speech-results.log"
echo "== App results"; grep -E "BACKGROUND_RECORDING|REAL SPEECH|MEETING|Checked |WER=|names=|similarity|ShivAi  *:" "$qa/speech-results.log" | tail -140 || true
if grep -Fq 'SHIVAI_QUALITY_FAIL' "$qa/android-smoke.log"; then
  # Reported by its own job, "accuracy-targets", so a working app is not shown as broken.
  grep -F 'SHIVAI_QUALITY_FAIL' "$qa/android-smoke.log" | head -1 > "$qa/accuracy-below-target.txt"
  echo "::warning::Speech accuracy is still below the release targets. See accuracy-below-target.txt"
fi
grep -Eq 'SHIVAI_FUNCTIONAL_PASS|SHIVAI_SMOKE_PASS' "$qa/android-smoke.log" || { echo "::error::Runtime smoke failed; see android-smoke.log"; exit 1; }
if grep -Fq 'SHIVAI_SMOKE_FAIL' "$qa/android-smoke.log"; then exit 1; fi
# Screens for design review, with the conversations the smoke test saved: small JPEGs in the log.
adb shell am start -W -n "$pkg/com.shivai.memory.MainActivity" --ez shivai_test_skip_login true > /dev/null; sleep 4
navtap(){ adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$qa/ui.xml" > /dev/null 2>&1
  b=$(python3 - "$qa/ui.xml" "$1" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    if 'id/nav_%s"'%sys.argv[2] in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
); [ -n "$b" ] && adb shell input tap $b && sleep 2; }
dshot(){ adb exec-out screencap -p > "$qa/d-$1.png"; convert "$qa/d-$1.png" -resize 360x -quality 60 "$qa/d-$1.jpg" 2>/dev/null && echo "SHOT_$1 $(base64 -w0 "$qa/d-$1.jpg")"; }
dshot record
for page in people memories events settings; do navtap $page; dshot $page; done
navtap memories
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$qa/ui.xml" > /dev/null 2>&1
open=$(python3 - "$qa/ui.xml" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    if 'content-desc="Open conversation' in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
)
if [ -n "$open" ]; then adb shell input tap $open; sleep 3; dshot conversation; fi
exit 0
