#!/usr/bin/env bash
# Installs the release APK built from the Play bundle and checks a clean first run.
set -u
APK="$1"; PKG=com.shivai.memory; out=build/release-qa; mkdir -p "$out"
adb wait-for-device
adb install -r -g "$APK" > "$out/install.txt" 2>&1 || { cat "$out/install.txt"; echo "::error::Release APK did not install"; exit 1; }
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
sleep 20
fail=0
pid=$(adb shell pidof $PKG | tr -d '\r')
[ -n "$pid" ] || { echo "::error::App is not running after launch"; fail=1; }
# Walk every main screen, as a first-time user would.
for page in People Memories Settings Record; do
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui-$page.xml" > /dev/null 2>&1
  b=$(python3 - "$out/ui-$page.xml" "$page" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    if re.search(r'(text|content-desc)="%s"'%sys.argv[2],n):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
)
  if [ -n "$b" ]; then adb shell input tap $b; sleep 3; else echo "::warning::Could not find the $page tab"; fi
done
adb exec-out screencap -p > "$out/release-first-run.png"
adb logcat -d > "$out/logcat.txt"
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" "$out/logcat.txt" > "$out/crash.txt"; then echo "::error::Release build crashed"; cat "$out/crash.txt"; fail=1; fi
pid=$(adb shell pidof $PKG | tr -d '\r'); [ -n "$pid" ] || { echo "::error::App stopped while moving between screens"; fail=1; }
grep -E "ShivAi" "$out/logcat.txt" | grep -iE "unavailable|failed|rejected" > "$out/app-warnings.txt" && { echo "App warnings:"; cat "$out/app-warnings.txt"; }
adb shell dumpsys package $PKG | grep -E "versionName|versionCode|flags=" | head -3
[ $fail = 0 ] && echo "RELEASE_LAUNCH_PASS"
exit $fail
