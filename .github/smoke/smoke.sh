#!/bin/bash
# Emülatörde Fatura Takibi'ni her görünümde (koyu, düz siyah, açık, düz beyaz) açar,
# ana ekran ve ayarlar ekranının görüntüsünü alır, çökme kaydı toplar.
set -u
OUT=smoke-out; mkdir -p $OUT
P=com.dragony.faturatakibi
adb wait-for-device
adb install -r -g app/build/outputs/apk/debug/app-debug.apk 2>&1 | tee $OUT/install.txt
adb logcat -c
: > $OUT/checks.txt

dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml $OUT/ui.xml >/dev/null 2>&1
}

tap() {
  dump
  local b
  b=$(python3 - "$1" <<'PY'
import re,sys
t=open('smoke-out/ui.xml',encoding='utf-8').read()
q=sys.argv[1]
nodes=[m.group(0) for m in re.finditer(r'<node [^>]*>',t)]
def ok(n):
    if q.startswith('id:'): return f'resource-id="com.dragony.faturatakibi:id/{q[3:]}"' in n
    return f'text="{q}"' in n or f'content-desc="{q}"' in n
hits=[n for n in nodes if ok(n)]
hits.sort(key=lambda n: 0 if 'clickable="true"' in n else 1)
if hits:
    b=re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',hits[0])
    x1,y1,x2,y2=map(int,b.groups()); print((x1+x2)//2,(y1+y2)//2)
PY
)
  echo "tap '$1' -> ${b:-YOK}" | tee -a $OUT/steps.txt
  [ -n "$b" ] && adb shell input tap $b
  sleep 2
}

shot() { sleep 1.5; adb exec-out screencap -p > $OUT/$1.png; }

set_mode() {
  adb shell am force-stop $P
  adb shell "echo '<?xml version=\"1.0\" encoding=\"utf-8\" standalone=\"yes\" ?><map><string name=\"theme_mode\">$1</string><boolean name=\"notif_asked\" value=\"true\" /></map>' | run-as $P sh -c 'mkdir -p shared_prefs && cat > shared_prefs/settings.xml'"
  adb shell cmd uimode night $2
  sleep 1
}

for m in "DARK yes" "BLACK yes" "LIGHT no" "WHITE no" "SYSTEM yes"; do
  set -- $m
  name=$(echo $1 | tr A-Z a-z)
  set_mode $1 $2
  adb shell am start -W -n $P/.ui.MainActivity >/dev/null
  sleep 3
  shot ${name}_1_ana
  tap "Settings"
  shot ${name}_2_ayarlar
  adb shell input swipe 540 1800 540 700 400; sleep 1
  shot ${name}_3_ayarlar_asagi
  adb shell input swipe 540 1800 540 700 400; sleep 1
  shot ${name}_4_ayarlar_son
  if adb shell pidof $P >/dev/null; then echo "GECTI  $name açık" | tee -a $OUT/checks.txt; else echo "KALDI  $name kapandı" | tee -a $OUT/checks.txt; fi
done

adb logcat -d -b crash > $OUT/crash.txt
adb logcat -d > $OUT/full.txt
grep -c "FATAL EXCEPTION" $OUT/full.txt | sed 's/^/FATAL sayısı: /' | tee -a $OUT/checks.txt
