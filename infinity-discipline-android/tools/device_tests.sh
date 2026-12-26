#!/usr/bin/env bash
# Runs each device test class on a freshly cleared app and collects its screenshots.
set -u
DIR="$1"
PKG=com.infinitygroup.discipline
adb install -r "$DIR/Infinity-Discipline-v1.0.0-debug.apk"
adb install -r "$DIR/tests.apk"
mkdir -p "$DIR/screenshots"
failed=0
for class in StorageTest FirstLaunchTest TourTest; do
  adb shell pm clear "$PKG" > /dev/null
  adb logcat -c
  adb shell am instrument -w -r -e class "$PKG.$class" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$DIR/$class.log" 2>&1
  grep -vE "^INSTRUMENTATION_STATUS: (id|test|class|numtests|current|stream=$)" "$DIR/$class.log" | head -80
  grep -q "^OK (" "$DIR/$class.log" || { failed=1; adb logcat -d -s AndroidRuntime:E | tail -60; }
  adb pull "/sdcard/Android/data/$PKG/files/shots/." "$DIR/screenshots/" > /dev/null 2>&1 || true
done
exit $failed
