#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
pkg=io.github.nianxiaohh.hhx
image='system-images;android-35;google_apis;x86_64'
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then sudo setfacl -m "u:$(id -un):rw" /dev/kvm; fi
sdkmanager 'platform-tools' 'emulator' "$image" > "$RUNNER_TEMP/sdk-install.log"
export ANDROID_USER_HOME="$RUNNER_TEMP/hhx-android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -f -n HHXTest -k "$image" -d pixel_6 -p "$ANDROID_AVD_HOME/HHXTest.avd"
test -s "$ANDROID_AVD_HOME/HHXTest.avd/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/HHXTest.ini" ]]; then
    printf 'avd.ini.encoding=UTF-8\npath=%s/HHXTest.avd\ntarget=android-35\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/HHXTest.ini"
fi
emulator -list-avds | tee "$RUNNER_TEMP/devices"
grep -Fxq 'HHXTest' "$RUNNER_TEMP/devices"
adb start-server
emulator -avd HHXTest -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect -no-metrics -memory 2048 > "$RUNNER_TEMP/emu.log" 2>&1 &
emu_pid=$!
trap 'adb emu kill >/dev/null 2>&1 || true' EXIT
sleep 6
kill -0 "$emu_pid" || { tail -30 "$RUNNER_TEMP/emu.log"; exit 1; }
timeout 160 adb wait-for-device || { tail -30 "$RUNNER_TEMP/emu.log"; exit 1; }
for i in {1..80}; do
  if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
adb shell svc power stayon true
adb shell input keyevent 224
adb shell wm dismiss-keyguard
adb install -r out/HHX_Android_v1.0.0.apk
adb install -r -t build/verification.apk
adb shell am start -W -n "$pkg/.MainActivity" | tee "$RUNNER_TEMP/start.txt"
grep -q 'Status: ok' "$RUNNER_TEMP/start.txt"
sleep 6
adb shell pidof "$pkg"
adb shell am force-stop "$pkg"
adb shell am instrument -w "$pkg.test/.Smoke" | tee "$RUNNER_TEMP/report.txt"
if ! grep -q 'HHX_OK' "$RUNNER_TEMP/report.txt"; then
  adb shell dumpsys webviewupdate | sed -n '1,8p'
  adb logcat -d -b crash -t 30
  adb logcat -d | grep -oE 'net::ERR_[A-Z_]+' | sort | uniq -c || true
  exit 1
fi
echo 'Android 15 online startup, example session, update and back tests passed'
