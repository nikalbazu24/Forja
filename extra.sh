campo() { ver; python3 - "$1" >> $L <<'PY'
import re,sys
s=open('u.xml',errors='ignore').read()
f=[n for n in re.findall(r'<node [^>]*>',s) if 'focused="true"' in n and 'EditText' in n]
print(f'   {sys.argv[1]} con foco:', re.search(r'bounds="[^"]*"',f[0]).group(0) if f else 'ninguno')
PY
}
ultimo() { ver; python3 - <<'PY' > xy
import re
s=open('u.xml',errors='ignore').read()
f=[n for n in re.findall(r'<node [^>]*>',s) if 'EditText' in n]
if f:
    a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',f[-1]).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2)
PY
[ -s xy ] && adb shell input tap $(cat xy); sleep 4; }
if [ "$A" = 1 ]; then
  adb shell input keyevent 67 67 67 67; adb shell input keyevent 4; sleep 2; caja; foto cerrado
  tocar Entrenar 3; tocar "Generar mi rutina" 12; foto entrenar; tocar Coach 4; foto volver
  tocar Preguntar 3; tocar "Escribe tu pregunta" 4
  adb shell input text "quiero%suna%srutina%sparalela%sen%svez%sdel%sgym%shacer%scalistenia"; sleep 2; caja; foto escribe; tocar Enviar 9; foto arma; adb shell input swipe 540 1700 540 700 400; sleep 2; foto arma_abajo; tocar "Escribe tu pregunta" 3; adb shell input text "mas%scorta"; tocar Enviar 7; foto arma_corta
  for r in profile log; do
    adb shell am start -n $P/$P.ForjaActivity --es forja_route $r >/dev/null; sleep 6
    [ $r = measures ] && { ver; grep -oE 'text="[^"]+"' u.xml | head -20 | tr '\n' ' ' >> $L; tocar "Registrar medidas" 4; }
    adb shell input swipe 540 1800 540 900 300; sleep 2; ultimo; campo $r; echo "   $(adb shell dumpsys window | grep -m1 -oE 'mImeShowing=[a-z]+|type=ime[^}]*')" >> $L; foto otra_$r; adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2
  done
fi
