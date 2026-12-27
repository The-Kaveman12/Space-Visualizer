#!/usr/bin/env bash
# Installs the APK on an emulator, starts direct listening and fails on any crash or page error.
set -Eeuo pipefail
adb() { echo "+ $*" | cut -c1-90 >> smoke/steps.txt; timeout 100 "$(type -P adb)" "$@"; }      # never hang on a dead emulator
mkdir -p smoke; exec 3>&1
gone() { [ -n "${EMU:-}" ] && ! kill -0 "$EMU" 2>/dev/null; }
check() { if gone; then stopped "${BASH_LINENO[0]}" "the emulator is gone"; fi; }      # start over at once instead of waiting for a dead emulator
stopped() {
  [ "$BASH_SUBSHELL" = 0 ] || exit 1               # inside $(...): let the script itself deal with it, once
  exec >&3 2>&1                                    # the failing command may have been writing to a file
  echo "::error::Stopped at line $1: $2"; trap - ERR; set +e; sleep 25          # a crashing emulator takes a while to be gone
  if gone && [ "${CRASHES:-0}" -lt 3 ]; then       # its software graphics crash now and then. The app must still pass one whole run.
    export CRASHES=$((${CRASHES:-0} + 1)); echo "::warning::The emulator itself crashed ($CRASHES so far). Starting over."
    "$(type -P adb)" kill-server; sleep 5; exec bash "$0" "$APK"
  fi
  echo "--- last steps"; tail -4 smoke/steps.txt; echo "--- phone log"; timeout 20 "$(type -P adb)" logcat -d 2>/dev/null | grep -E "SpaceVisualizer|ANR|Watchdog|FATAL|audioserver" | tail -25 | cut -c1-240
  pgrep -fa 'qemu|emulator' | cut -c1-120; free -m | head -2; sudo dmesg | grep -i -E 'killed|oom|segfault|qemu' | tail -5; echo "--- emulator log"; grep -v -i 'unknown opcode' smoke/emulator.txt | tail -25 | cut -c1-240
  exit 1
}
trap 'stopped "$LINENO" "$BASH_COMMAND"' ERR
APK=$1; PKG=io.github.thekaveman12.spacevisualizer; IMG='system-images;android-34;default;x86_64'      # plain Android: Google Play services swamp a fresh emulator, and the app does not use them
BIN="$ANDROID_HOME/cmdline-tools/latest/bin"; export PATH="$BIN:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p smoke "$ANDROID_AVD_HOME"

sudo chmod 666 /dev/kvm
yes | sdkmanager --install "$IMG" emulator platform-tools > /dev/null || true
echo no | avdmanager create avd -n phone -k "$IMG" --force
# swangle, not swiftshader_indirect: under heavy drawing that one crashed inside the emulator on 6 of 6 starts, swangle on 1 of 12. A crash starts over, see stopped().
emulator -avd phone -no-window -no-snapshot -no-boot-anim -gpu swangle_indirect -memory 3072 > smoke/emulator.txt 2>&1 &
EMU=$!
timeout 420 "$(type -P adb)" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb shell wm size 1080x2400; adb shell wm density 420; sleep 10
# A phone that has just started is busy with itself. Let it settle, or taps go nowhere.
for _ in $(seq 24); do BUSY=$(adb shell cat /proc/loadavg | cut -d. -f1); [ "${BUSY:-99}" -lt 4 ] && break; sleep 5; done; echo "Load when starting: ${BUSY:-unknown}"

adb install "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell settings put secure immersive_mode_confirmations confirmed   # skip the one-time full-screen tip
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
app_log() { adb logcat -d -s SpaceVisualizer:V AndroidRuntime:E chromium:I; }
open_app() {   # starts the app afresh and waits until its graphics run
  local before; adb shell am force-stop $PKG; sleep 3; before=$(app_log | grep -c "note: ready" || true); adb shell am start -W -n $PKG/.MainActivity
  for _ in $(seq 60); do check; [ "$(app_log | grep -c "note: ready" || true)" -gt "$before" ] && break; sleep 3; done; sleep 15
}
stalled() { adb shell dumpsys window | grep mCurrentFocus | grep -q "Not Responding" || ! adb shell pidof $PKG > /dev/null; }
wait_for() { for _ in $(seq "$2"); do check; app_log | grep -q "$1" && return 0; sleep 3; done; return 1; }

wait_for "page ready" 30 || echo "The page did not finish loading"
wait_for "note: ready" 60 || echo "The graphics were not ready in time"
sleep 20
adb exec-out screencap -p > smoke/1-start.png
# Software rendering is slow, so give each tap on "Listen to my music" time to land.
# The button sits a fixed distance above the bottom edge.
H=$(adb shell dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+' | sed -n '1s/.*x//p')
Y=$((H - 643)); echo "Screen height $H, tapping at $Y"
adb shell dumpsys window windows | grep -E '^ *Window #' | head -12 || true
adb shell uiautomator dump /sdcard/ui.xml || true
BOUNDS=$(adb shell cat /sdcard/ui.xml 2>/dev/null | grep -oE 'text="Listen to my music"[^>]*bounds="[^"]*"' | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ' || true)
echo "Button found at: ${BOUNDS:-unknown}"
if [ -n "$BOUNDS" ]; then read -r _ T _ B <<< "$BOUNDS"; Y=$(((T + B) / 2)); fi
# An overloaded emulator can stall the app or close it. Give it one fresh start. A real freeze happens again and fails the test.
for TRY in 1 2; do
  check
  if stalled; then echo "::warning::The app was stalled or closed. Opening it again."; open_app; fi
  for _ in 1 2 3 4; do adb shell input tap 540 $Y; wait_for "direct listening started" 7 && break 2; stalled && break; done
  [ $TRY = 1 ] && { echo "::warning::Listening did not start. Opening the app again."; open_app; }
done
# Play a ringtone from outside the app, to check that another program's sound is heard.
SONG=$(adb shell 'ls /product/media/audio/ringtones/*.ogg /system/media/audio/ringtones/*.ogg 2>/dev/null' | tr -d '\r' | head -1 || true)
echo "Playing: $SONG"
adb shell "timeout 12 stagefright -a -o '$SONG'; echo player exit \$?" 2>&1 | tail -5 || true
check; if ! app_log | grep -q "hearing audio"; then echo "Nothing heard yet, playing it again"; adb shell "timeout 14 stagefright -a -o '$SONG'; echo player exit \$?" 2>&1 | tail -3 || true; fi
check; if app_log | grep -q "hearing audio"; then echo "Direct listening heard another program."; else echo "::warning::Direct listening heard nothing"; fi
adb exec-out screencap -p > smoke/2-listening.png
# Setting up a device with clicks: open Sync, choose clicks, and check that listening hears them.
button() {   # text, then a fallback height in pixels
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
  local b; b=$(adb shell cat /sdcard/ui.xml 2>/dev/null | grep -oE "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | grep -oE '[0-9]+' | tail -4 | tr '\n' ' ' || true)
  if [ -n "$b" ]; then read -r l t r m <<< "$b"; echo "$1 at $b"; adb shell input tap $(((l + r) / 2)) $(((t + m) / 2)); else echo "$1 guessed at $2"; adb shell input tap 540 "$2"; fi
}
for _ in 1 2 3; do
  check
  sleep 12                                         # let the controls hide themselves, so the next tap shows them
  adb shell input tap 540 500; sleep 2; adb shell input tap 540 $((H - 244)); sleep 3      # Sync, in the row above Check my phone
  adb shell input tap 540 $((H - 96)); sleep 3; adb shell input tap 540 $((H / 2 + 94))      # Set up with clicks, Play the clicks
  wait_for "clicks started" 6 && break
  button "Close" 500                               # a tap landed late and opened the check page
done
wait_for "clicks heard" 8 || true
adb exec-out screencap -p > smoke/3-setup.png
# Turn it on its side and back: the page must survive, with the sound still running.
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 8
adb shell dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+' | head -1; adb exec-out screencap -p > smoke/4-sideways.png
adb shell pidof $PKG > /dev/null && echo "Still running on its side."
adb shell settings put system user_rotation 0; sleep 4
adb shell input keyevent KEYCODE_HOME; sleep 3   # the clicks must stop when the app is left
if app_log | grep -q "clicks heard"; then echo "Setup clicks were heard."; else echo "::warning::Setup clicks were not heard on the emulator"; fi
adb logcat -d > smoke/logcat.txt
# Backup listening: allow the capture prompt in advance, restart, and tap its button (lower left of the main one).
adb shell appops set $PKG PROJECT_MEDIA allow
adb shell input keyevent KEYCODE_HOME; sleep 3; open_app; if stalled; then open_app; fi
for _ in 1 2 3 4; do adb shell input tap 270 $((Y + 160)); wait_for "playback capture" 7 && break; done
adb shell "timeout 12 stagefright -a -o '$SONG'" > /dev/null 2>&1 || true
adb logcat -d > smoke/logcat.txt
echo "--- app log"; app_log | grep "SpaceVisualizer\|$PKG" | cut -c1-300 | tail -60
app_log | grep -q "output delay" || echo "::warning::Output delay was not measured"
echo "--- front window"; adb shell dumpsys window | grep -E 'mCurrentFocus|cur=' | head -5 || true

adb shell pidof $PKG > /dev/null || { echo "::error::The app is not running"; exit 1; }
if adb logcat -d -s AndroidRuntime:E SpaceVisualizer:E | grep -E "Process: $PKG|page:|page missing"; then echo "::error::The app reported an error"; exit 1; fi
app_log | grep -q "direct listening started" || { echo "::error::Direct listening did not start"; exit 1; }
if app_log | grep -q "playback capture started"; then echo "Backup listening started."; else echo "::warning::Backup listening did not start"; fi
if app_log | grep -q "hearing audio"; then echo "Heard another program's sound."; else echo "::warning::No outside sound was heard on the emulator"; fi
