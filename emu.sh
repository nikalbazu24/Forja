mkdir -p out; P=com.forja.app; L=out/log.txt
foto() { adb exec-out screencap -p > out/$1.png; }
ver() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb exec-out cat /sdcard/u.xml > u.xml; }
tocar() { ver; python3 - "$1" <<'PY' > xy
import re,sys
s=open('u.xml',errors='ignore').read()
for m in re.finditer(r'<node [^>]*>',s):
    n=m.group(0)
    if f'text="{sys.argv[1]}"' in n or f'content-desc="{sys.argv[1]}"' in n:
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
if [ -s xy ]; then adb shell input tap $(cat xy); else echo "no encontré: $1" >> $L; fi; sleep ${2:-2}; }
caja() { ver; python3 - >> $L <<'PY'
import re
s=open('u.xml',errors='ignore').read()
m=re.search(r'<node [^>]*content-desc="Escribe tu pregunta[^>]*>',s); print('   cuadro:', re.search(r'bounds="[^"]*"',m.group(0)).group(0) if m else 'no está a la vista')
PY
echo "   teclado: $(adb shell dumpsys window | grep -m1 -oE 'mImeShowing=[a-z]+|type=ime[^}]*' ) $(adb shell dumpsys input_method | grep -m1 -oE 'mInputShown=[a-z]+')" >> $L; }
adb install -r nueva.apk; adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell settings put secure show_ime_with_hard_keyboard 1
python3 ds.py s.pb; adb push s.pb /data/local/tmp/s.pb >/dev/null; adb shell run-as $P mkdir -p files/datastore; adb shell "cat /data/local/tmp/s.pb | run-as $P sh -c 'cat > files/datastore/forja_settings.preferences_pb'"
for A in 1 0; do
  for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k $A; done
  adb shell am force-stop $P; adb shell am start -W -n $P/$P.ForjaActivity >/dev/null; sleep 12
  tocar Coach 4; tocar Preguntar 3; tocar "Escribe tu pregunta" 5
  adb shell input text "hola"; sleep 3
  echo "animaciones=$A" >> $L; caja; foto teclado_anim$A
  [ -f extra.sh ] && . ./extra.sh
done
echo "caídas: $(adb logcat -d | grep -c 'FATAL EXCEPTION')" >> $L; adb logcat -d | grep -A12 "FATAL EXCEPTION" | head -60 >> $L
cat $L
