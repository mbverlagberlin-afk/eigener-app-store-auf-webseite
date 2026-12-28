set -x
A=$1; P=de.oneberlinmedia.holdirdaten; D=holdirdaten/test/bilder; mkdir -p $D
shot() { sleep 6; adb exec-out screencap -p > $D/$A-$1.png; }
adb logcat -c
adb install holdirdaten/test/HolDirDaten.apk && adb shell am start -W -n $P/.Main && shot release
adb uninstall $P
adb install holdirdaten/test/test.apk
adb shell am start -W -n $P/.Main; shot anmelden
adb shell am force-stop $P
printf '<?xml version="1.0" encoding="utf-8"?><map><string name="email">max@example.de</string><string name="key">%064d</string></map>' 0 > app.xml
adb push app.xml /data/local/tmp/app.xml
adb shell "run-as $P sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/app.xml shared_prefs/app.xml'"
adb shell appops set $P MANAGE_EXTERNAL_STORAGE allow
adb shell am start -W -n $P/.Main; shot start
adb logcat -d -b crash > $D/$A-absturz.txt
