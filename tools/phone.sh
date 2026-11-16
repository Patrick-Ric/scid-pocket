#!/bin/bash
# Hilfen fuer Tests auf dem Moto G30 ueber adb.
#   tools/phone.sh shot <name>        Bildschirmfoto nach shots/<name>.png
#   tools/phone.sh tap <text>         tippt auf das erste Element, dessen Text oder Beschreibung <text> enthaelt
#   tools/phone.sh long <text>        langes Druecken
#   tools/phone.sh texts              alle sichtbaren Texte
#   tools/phone.sh tapx <text>       wie tap, aber der Text muss genau stimmen
#   tools/phone.sh drag <von> <nach>  zieht eine Figur
#   tools/phone.sh sq <feld> [feld..] tippt Brettfelder (z. B. e2 e4), Hochformat; FLIP=1 bei gedrehtem Brett
A="adb -s ${ADB_SERIAL:-ZT3226NHSC}"
cd "$(dirname "$0")/.."
dump() { $A shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; $A shell cat /sdcard/ui.xml; }
find_xy() { dump | python3 -c "
import sys,re
want=sys.argv[1]; exact=len(sys.argv)>2
for m in re.finditer(r'<node[^>]*?text=\"([^\"]*)\"[^>]*?content-desc=\"([^\"]*)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.read()):
    t,d,x1,y1,x2,y2=m.groups()
    if (want==t or want==d) if exact else (want in t or want in d):
        print((int(x1)+int(x2))//2,(int(y1)+int(y2))//2); break
" "$@"; }
case "$1" in
  shot) $A exec-out screencap -p > shots/$2.png; echo shots/$2.png;;
  tap) XY=$(find_xy "$2"); [ -z "$XY" ] && { echo "nicht gefunden: $2"; exit 1; }; $A shell input tap $XY;;
  tapx) XY=$(find_xy "$2" exact); [ -z "$XY" ] && { echo "nicht gefunden: $2"; exit 1; }; $A shell input tap $XY;;
  long) XY=$(find_xy "$2"); [ -z "$XY" ] && { echo "nicht gefunden: $2"; exit 1; }; $A shell input swipe $XY $XY 700;;
  texts) dump | python3 -c "
import sys,re,html
for m in re.finditer(r'text=\"([^\"]*)\"[^>]*?content-desc=\"([^\"]*)\"',sys.stdin.read()):
    t=m.group(1) or ('['+m.group(2)+']' if m.group(2) else '')
    if t: print(html.unescape(t)[:110])";;
  sq|drag) CMD=$1; shift; B=$(dump | python3 -c "
import sys,re
m=re.search(r'content-desc=\"(?:Schachbrett|Chess board)\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.read())
x1,y1,x2,y2=map(int,m.groups()); print(y1,x2-x1)")
      set -- $B "$@"; TOP=$1; W=$2; shift 2; S=$((W/8))
      xy() { c=$(( $(printf '%d' "'${1:0:1}") - 97 )); r=${1:1:1}
             if [ -n "$FLIP" ]; then c=$((7-c)); r=$((9-r)); fi
             echo $((c*S+S/2)) $((TOP+(8-r)*S+S/2)); }
      if [ $CMD = drag ]; then $A shell input swipe $(xy $1) $(xy $2) 450
      else for f in "$@"; do $A shell input tap $(xy $f); sleep 0.25; done; fi;;
esac
