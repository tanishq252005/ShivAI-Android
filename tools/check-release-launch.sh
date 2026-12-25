#!/usr/bin/env bash
# Installs the release build the way Google Play does (split APKs, on-demand packs
# served by bundletool local testing) and checks a first run, the screens and
# downloading the English and Hindi packs.
set -u
APKS="$1"; PKG=com.shivai.memory; out=build/release-qa; mkdir -p "$out"
BT="$(dirname "$APKS")/bundletool.jar"
adb wait-for-device
java -jar "$BT" install-apks --apks="$APKS" > "$out/install.txt" 2>&1 || { cat "$out/install.txt"; echo "::error::Release build did not install"; exit 1; }
for p in RECORD_AUDIO POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p 2>/dev/null; done
dump(){ adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui.xml" > /dev/null 2>&1; }
# Taps the first element whose text contains $1. Returns 1 if none.
tap(){ dump; local b; b=$(python3 - "$out/ui.xml" "$1" <<'P'
import re,sys,html
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0);t=re.search(r' text="([^"]*)"',n)
    want=sys.argv[2].lower();have=html.unescape(t.group(1)).lower() if t else None
    if t and (have==want[1:] if want.startswith('=') else want in have):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
); [ -n "$b" ] || return 1; adb shell input tap $b; sleep 2; }
# Bottom tabs by their id, since the same words can appear in page text.
tab(){ dump; local b; b=$(python3 - "$out/ui.xml" "$1" <<'P'
import re,sys
x=open(sys.argv[1],encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    if 'resource-id="com.shivai.memory:id/nav_%s"'%sys.argv[2] in n:
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]+)"',n).group(1))));print((a[0]+a[2])//2,(a[1]+a[3])//2);break
P
); [ -n "$b" ] || { echo "::warning::No $1 tab"; return 1; }; adb shell input tap $b; sleep 2; }
texts(){ dump; grep -o ' text="[^"]*"' "$out/ui.xml" | sed 's/ text=//' | grep -v '""' | tr '\n' '|' | cut -c1-900; echo; }
shows(){ dump; grep -q "$1" "$out/ui.xml"; }
scrolldown(){ local wh w h; wh=$(adb shell wm size | tr -d '\r' | awk '{print $NF}' | tail -1); w=${wh%x*}; h=${wh#*x}; adb shell input swipe $((w/2)) $((h*7/10)) $((w/2)) $((h*3/10)) 400; sleep 1; }
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
sleep 15
fail=0
[ -n "$(adb shell pidof $PKG | tr -d '\r')" ] || { echo "::error::App is not running after launch"; fail=1; }
# Screens for design review: small JPEGs printed into the log (artifacts are not readable from the review machine).
shot(){ adb exec-out screencap -p > "$out/$1.png"; convert "$out/$1.png" -resize 360x -quality 60 "$out/$1.jpg" 2>/dev/null && echo "SHOT_$1 $(base64 -w0 "$out/$1.jpg")"; }
# Release builds open on the sign-in screen first (the app needs an account).
if shows "Continue with Google" || shows "Sign in with email"; then
  echo "Sign-in screen shown first"; shot welcome
  if tap "Use email instead"; then sleep 2; shot welcome_email; fi
  inner=0
else
  echo "::error::The release build did not open on the sign-in screen"; fail=1; shot first_screen; inner=0
fi
# The screens behind sign-in, and the pack downloads, are checked in the test build (android-qa).
for pack in $([ "$inner" = 1 ] && echo English Hindi); do
  tab settings; found=0
  for i in 1 2 3 4 5 6; do if tap "$pack accuracy pack"; then found=1; break; fi; scrolldown; done
  if [ $found = 0 ]; then echo "::error::No '$pack accuracy pack' button in Settings. Screen: $(texts)"; fail=1; continue; fi
  tap "=Download" || { echo "::error::No Download button for the $pack pack"; fail=1; continue; }
  ok=0; for i in $(seq 1 45); do sleep 2; dump; if ! grep -qiE ' text="download"' "$out/ui.xml"; then ok=1; break; fi; done
  adb exec-out screencap -p > "$out/pack-$pack.png"
  if [ $ok = 1 ]; then echo "$pack pack: downloaded and installed"; else dump; echo "::error::$pack pack did not finish: $(grep -o 'text="[^"]*"' "$out/ui.xml" | tr '\n' ' ' | cut -c1-400)"; fail=1; adb shell input keyevent BACK; fi
  tab record; tab settings
  for i in 1 2 3 4 5 6; do if shows "$pack accuracy pack"; then echo "::error::$pack pack still shows as missing"; fail=1; break; fi; scrolldown; done
done
adb logcat -d > "$out/logcat.txt"
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" "$out/logcat.txt" > "$out/crash.txt"; then echo "::error::Release build crashed"; cat "$out/crash.txt"; grep -A20 "FATAL EXCEPTION" "$out/logcat.txt" | head -40; fail=1; fi
[ -n "$(adb shell pidof $PKG | tr -d '\r')" ] || { echo "::error::App stopped during the checks"; fail=1; }
adb shell dumpsys package $PKG | grep -E "versionName" | head -1
[ $fail = 0 ] && echo "RELEASE_LAUNCH_PASS"
exit $fail
