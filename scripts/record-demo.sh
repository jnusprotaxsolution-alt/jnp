#!/usr/bin/env bash
# Menjalankan DemoFlowTest di emulator sambil merekam layar. Dipakai oleh workflow demo-emulator.
set -x
OUT=demo-out
mkdir -p $OUT/screens
adb shell wm density 240
adb shell mkdir -p /sdcard/Download/demo
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/demo.mp4 &
REC=$!
sleep 3
adb shell am instrument -w -e class com.jnuspro.kasir.DemoFlowTest com.jnuspro.kasir.debug.test/androidx.test.runner.AndroidJUnitRunner | tee $OUT/instrument.txt
sleep 2
adb shell pkill -INT screenrecord || true
wait $REC || true
sleep 4
adb pull /sdcard/demo.mp4 $OUT/demo.mp4 || true
adb pull /sdcard/Download/demo/. $OUT/screens/ || true
adb logcat -d > $OUT/logcat.txt || true
grep -E "DemoFlow|AndroidRuntime|FATAL" -A3 $OUT/logcat.txt | head -300 || true
ls -la $OUT $OUT/screens || true

# Uji asap build gaya rilis (R8/obfuscation): harus terbuka tanpa crash
STG=app/build/outputs/apk/staging/app-staging.apk
if [ -f $STG ]; then
  adb logcat -c
  adb install -r $STG
  adb shell am start -W -n com.jnuspro.kasir.uji/com.jnuspro.kasir.MainActivity
  sleep 10
  adb shell screencap -p /sdcard/Download/staging.png && adb pull /sdcard/Download/staging.png $OUT/screens/99-build-rilis-terbuka.png || true
  PID=$(adb shell pidof com.jnuspro.kasir.uji | tr -d '\r')
  adb logcat -d | grep -E "FATAL|AndroidRuntime: " -A8 > $OUT/staging-crash.txt || true
  echo "pid=$PID" | tee $OUT/staging.txt
  [ -n "$PID" ] || { echo "BUILD RILIS CRASH"; cat $OUT/staging-crash.txt; exit 1; }
fi
grep -q "OK (1 test)" $OUT/instrument.txt
