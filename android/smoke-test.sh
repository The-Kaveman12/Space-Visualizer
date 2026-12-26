#!/usr/bin/env bash
# Installs the APK on an emulator, starts direct listening and fails on any crash or page error.
set -Eeuo pipefail
adb() { echo "+ $*" | cut -c1-90 >> smoke/steps.txt; timeout 100 "$(type -P adb)" "$@"; }      # never hang on a dead emulator
mkdir -p smoke; exec 3>&1
stopped() {
  exec >&3 2>&1                                    # the failing command may have been writing to a file
  echo "::error::Stopped at line $1: $2"; trap - ERR; set +e
  if [ -n "${EMU:-}" ] && ! kill -0 "$EMU" 2>/dev/null && [ -z "${RETRIED:-}" ]; then
    echo "::warning::The emulator itself crashed, which is not the app's doing. Starting over once."
    "$(type -P adb)" kill-server; sleep 5; echo EMULATOR-DIED; exit 1
  fi
  echo "--- last steps"; tail -4 smoke/steps.txt; echo "--- phone log"; timeout 20 "$(type -P adb)" logcat -d 2>/dev/null | grep -E "SpaceVisualizer|ANR|Watchdog|FATAL|audioserver" | tail -25 | cut -c1-240
  pgrep -fa 'qemu|emulator' | cut -c1-120; free -m | head -2; sudo dmesg | grep -i -E 'killed|oom|segfault|qemu' | tail -5; echo "--- emulator log"; grep -v -i 'unknown opcode' smoke/emulator.txt | tail -25 | cut -c1-240
  exit 1
}
trap 'stopped "$LINENO" "$BASH_COMMAND"' ERR
APK=$1; PKG=io.github.thekaveman12.spacevisualizer; IMG='system-images;android-34;google_apis;x86_64'
BIN="$ANDROID_HOME/cmdline-tools/latest/bin"; export PATH="$BIN:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p smoke "$ANDROID_AVD_HOME"

sudo chmod 666 /dev/kvm
yes | sdkmanager --install "$IMG" emulator platform-tools > /dev/null || true
echo no | avdmanager create avd -n phone -k "$IMG" --force
emulator -avd phone -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3072 > smoke/emulator.txt 2>&1 &
EMU=$!
timeout 420 "$(type -P adb)" wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb shell wm size 1080x2400; adb shell wm density 420; sleep 10

adb install "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell settings put secure immersive_mode_confirmations confirmed   # skip the one-time full-screen tip
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
app_log() { adb logcat -d -s SpaceVisualizer:V AndroidRuntime:E chromium:I; }
wait_for() { for _ in $(seq "$2"); do app_log | grep -q "$1" && return 0; sleep 3; done; return 1; }

wait_for "page ready" 30 || echo "The page did not finish loading"
wait_for "note: ready" 60 || echo "The graphics were not ready in time"
sleep 20
V=$2; adb root > /dev/null 2>&1 || true; sleep 5; adb wait-for-device
H=$(adb shell dumpsys window displays | grep -oE 'cur=[0-9]+x[0-9]+' | sed -n '1s/.*x//p'); Y=$((H - 643))
for n in 1 2 3; do
  case $V in *k) adb shell am force-stop com.google.android.gms; sleep 3;; *) adb shell am force-stop $PKG; sleep 2;; esac
  echo "ROUND $n app after: $(adb shell pidof $PKG || echo gone) load $(adb shell cat /proc/loadavg)"
  READY=$(app_log | grep -c "note: ready" || true); T0=$(date +%s); adb shell am start -W -n $PKG/.MainActivity > /dev/null
  for _ in $(seq 60); do [ "$(app_log | grep -c "note: ready" || true)" -gt "$READY" ] && break; sleep 2; done; echo "ROUND $n ready after $(( $(date +%s) - T0 )) s"
  L=$(app_log | grep -c "direct listening started" || true); T0=$(date +%s); for _ in 1 2 3 4; do adb shell input tap 540 $Y; for _ in 1 2 3 4 5; do sleep 3; [ "$(app_log | grep -c "direct listening started" || true)" -gt "$L" ] && break 2; done; done
  echo "ROUND $n listening $([ "$(app_log | grep -c "direct listening started" || true)" -gt "$L" ] && echo yes || echo NO) after $(( $(date +%s) - T0 )) s, focus $(adb shell dumpsys window | grep mCurrentFocus | head -1 | cut -c1-120)"
done
echo "ANRS $(adb logcat -d | grep -c "ANR in" || true)"; adb logcat -d | grep -A 14 "ANR in" | cut -c1-200 | head -70
for f in $(adb shell ls -t /data/anr 2>/dev/null | tr -d '\r' | head -3); do echo "TRACE $f"; adb shell cat /data/anr/$f | grep -A 40 "Cmd line: $PKG" | head -3; adb shell cat /data/anr/$f | grep -A 34 '^"main"' | head -36 | cut -c1-170; done
echo FINISHED
