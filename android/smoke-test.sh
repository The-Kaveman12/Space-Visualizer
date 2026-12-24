#!/usr/bin/env bash
# Installs the APK on an emulator, starts direct listening and fails on any crash or page error.
set -euo pipefail
APK=$1; PKG=io.github.thekaveman12.spacevisualizer; IMG='system-images;android-34;google_apis;x86_64'
BIN="$ANDROID_HOME/cmdline-tools/latest/bin"; export PATH="$BIN:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p smoke "$ANDROID_AVD_HOME"

sudo chmod 666 /dev/kvm
yes | sdkmanager --install "$IMG" emulator platform-tools > /dev/null || true
echo no | avdmanager create avd -n phone -k "$IMG" --force
emulator -avd phone -no-window -no-snapshot -no-boot-anim -gpu swiftshader_indirect -memory 3072 > smoke/emulator.txt 2>&1 &
timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb shell wm size 1080x2400; adb shell wm density 420; sleep 10

adb install "$APK"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 25
adb exec-out screencap -p > smoke/1-start.png
adb shell input tap 540 1796          # "Listen to my music"
sleep 4
# Play a ringtone from outside the app, to check that another program's sound is heard.
SONG=$(adb shell 'ls /product/media/audio/ringtones/*.ogg /system/media/audio/ringtones/*.ogg 2>/dev/null | head -1' | tr -d '\r')
adb shell "timeout 12 stagefright -a -o '$SONG'" > smoke/player.txt 2>&1 || true
adb exec-out screencap -p > smoke/2-listening.png
adb logcat -d > smoke/logcat.txt
grep -E 'SpaceVisualizer|AndroidRuntime' smoke/logcat.txt | tail -40 || true

adb shell pidof $PKG
! grep -E "FATAL EXCEPTION|SpaceVisualizer: page:|page missing" smoke/logcat.txt
grep -q "direct listening started" smoke/logcat.txt
grep -q "hearing audio" smoke/logcat.txt && echo "Heard another program's sound." || echo "::warning::No outside sound was heard on the emulator"
