#!/bin/bash
# Apre le schermate principali e si collega al server SSH del computer (10.0.2.2 visto dall'emulatore).
set -e
P=com.marcosbox.boxshell
mkdir -p schermate
foto() { sleep 3; adb exec-out screencap -p > "schermate/$1.png"; }
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
adb shell am start -W -n $P/.ui.MainActivity; foto 1-elenco
adb shell am start -W -a android.intent.action.VIEW -d "ssh://prova@10.0.2.2"; foto 2-collegamento
adb shell input keyevent 66; foto 3-chiave-server
adb logcat -d > schermate/logcat.txt
if grep -q "FATAL EXCEPTION" schermate/logcat.txt; then grep -A 30 "FATAL EXCEPTION" schermate/logcat.txt; exit 1; fi
