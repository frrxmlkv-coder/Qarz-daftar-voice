#!/usr/bin/env bash
# Emulyatorda reliz APK'ni sinash: ishga tushadimi, 3000 ta tasodifiy bosishda yiqilmaydimi.
# R8 (minify) dan keyingi xatolar faqat shunday – haqiqiy qurilmada ishga tushirib – ko'rinadi.
set -u
PKG=uz.qarzdaftar.pro
APK=$(ls apk/release/*.apk | head -1)
echo "APK: $APK"
adb install -r -g "$APK" || { echo "::error::APK o'rnatilmadi"; exit 1; }
adb logcat -c
fail=0

alive() {
  if ! adb shell pidof "$PKG" >/dev/null 2>&1; then echo "::error::Ilova ishlamay qoldi ($1)"; fail=1; fi
}
screen() {
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  adb shell cat /sdcard/u.xml 2>/dev/null | grep -oE 'text="[^"]+"' | sed 's/^text=//' | tr '\n' ' '
  echo
}

adb shell am start -W -n "$PKG/.MainActivity"
sleep 15
alive "ishga tushish"
echo "=== Birinchi ekran:"; screen

for seed in 11 42 77; do
  adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 2
  adb shell monkey -p "$PKG" -s "$seed" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 --throttle 120 -v 1000 > "monkey-$seed.txt" 2>&1
  grep -E "CRASH|ANR|Events injected|Monkey aborted" "monkey-$seed.txt" | head -5
  if grep -qE "// CRASH|// NOT RESPONDING" "monkey-$seed.txt"; then
    echo "::error::Monkey (seed $seed) xato topdi"; grep -A30 "// CRASH\|// NOT RESPONDING" "monkey-$seed.txt" | head -60; fail=1
  fi
done

adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1; sleep 3
alive "tasodifiy sinovdan keyin"
echo "=== Oxirgi ekran:"; screen

adb logcat -d -b crash > crash.txt 2>/dev/null
if grep -q "$PKG" crash.txt; then echo "::error::Ilova xatosi (logcat):"; head -150 crash.txt; fail=1; else echo "Xato yozuvlari yo'q ✅"; fi
exit $fail
