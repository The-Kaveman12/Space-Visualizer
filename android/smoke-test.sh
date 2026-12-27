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
    "$(type -P adb)" kill-server; sleep 5; echo "GONE: $(tail -3 smoke/notes.txt)"; exit 1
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
emulator -avd phone -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3072 > smoke/emulator.txt 2>&1 &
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
  for _ in $(seq 60); do [ "$(app_log | grep -c "note: ready" || true)" -gt "$before" ] && break; sleep 3; done; sleep 15
}
stalled() { adb shell dumpsys window | grep mCurrentFocus | grep -q "Not Responding" || ! adb shell pidof $PKG > /dev/null; }
wait_for() { for _ in $(seq "$2"); do app_log | grep -q "$1" && return 0; sleep 3; done; return 1; }

wait_for "page ready" 30 || echo "The page did not finish loading"
wait_for "note: ready" 60 || echo "The graphics were not ready in time"
for n in 1 2 3; do
  for _ in $(seq 16); do sleep 5; kill -0 $EMU || { echo "GONE in round $n: $(tail -3 smoke/notes.txt | tr '\n' ' ')"; tail -5 smoke/emulator.txt | cut -c1-200; exit 1; }; timeout 20 "$(type -P adb)" logcat -d -s SpaceVisualizer:V 2>/dev/null | grep note: | cut -c1-120 | tail -4 > smoke/n.tmp && cp smoke/n.tmp smoke/notes.txt || true; done
  echo "ROUND $n ok: $(tr '\n' ' ' < smoke/notes.txt)"
  adb shell am force-stop $PKG; sleep 3; adb shell am start -W -n $PKG/.MainActivity > /dev/null
done
echo SURVIVED
