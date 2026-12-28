#!/bin/bash
# Installs the exact APK that goes on the phone, runs the device tests, then checks for crashes.
mkdir -p out
adb install -r apks/release/app-release.apk
adb install -r "$(find apks -name '*androidTest.apk')"
adb logcat -G 16M; adb logcat -c
adb shell am instrument -w dev.touchgrass.test/androidx.test.runner.AndroidJUnitRunner | tee out/tests.txt
adb logcat -d > out/logcat.txt
adb pull /data/local/tmp/shots out/ || true
status=0
grep -qE '^OK \(' out/tests.txt || { echo "DEVICE TESTS FAILED"; status=1; }
if grep -E 'FATAL EXCEPTION|ANR in dev.touchgrass|Fatal signal' -A 12 out/logcat.txt | grep -i touchgrass; then echo "CRASH FOUND"; status=1; fi
grep -i 'untrusted touch' out/logcat.txt && { echo "TOUCHES BLOCKED"; status=1; }
grep -q 'crack from tap' out/logcat.txt || { echo 'FAILED: taps never made cracks'; status=1; }
grep -o 'crack from tap.*' out/logcat.txt | sort | uniq -c | sed 's/^/cracks /'
exit $status
