#!/usr/bin/env bash
# Дымовой тест: APK ставится на эмулятор, запускается, через 10 с процесс должен быть жив, FATAL EXCEPTION нет.
set -u
APK="$1"; OUT="$2"; mkdir -p "$OUT"
PKG=org.ivanivorontsov.stroka
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
echo "SDK $(adb shell getprop ro.build.version.sdk)" | tee "$OUT/smoke.txt"
adb install -r -t "$APK" | tee -a "$OUT/smoke.txt"
fail=0
check() {
  local name="$1"
  adb logcat -c || true
  adb shell am force-stop "$PKG"
  adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  sleep 10
  local pid; pid="$(adb shell pidof "$PKG" | tr -d '\r')"
  adb logcat -d > "$OUT/logcat-$name.txt" || true
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui-$name.xml" >/dev/null 2>&1 || true
  if [ -z "$pid" ] || grep -q "FATAL EXCEPTION" "$OUT/logcat-$name.txt"; then
    echo "FAIL $name: процесс жив=[${pid:-нет}]" | tee -a "$OUT/smoke.txt"
    grep -A12 "FATAL EXCEPTION" "$OUT/logcat-$name.txt" | head -40 | tee -a "$OUT/smoke.txt"
    fail=1
  else
    echo "OK $name: pid $pid" | tee -a "$OUT/smoke.txt"
  fi
}
check first-run
# Обновление со старой версии: в памяти приложения лежит общий ключ 1.12.
adb shell run-as "$PKG" sh -c 'mkdir -p files/toolchain && echo x > files/toolchain/user-apps.p12' || true
check after-update
exit $fail
