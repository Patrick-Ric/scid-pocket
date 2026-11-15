#!/bin/bash
# Abnahme Kopfsuche: Trefferzahlen unserer Suche (hosttest search) gegen Scid vs PC (tcscid, sc_search header).
# Aufruf: tools/compare-search.sh <basis ohne Endung> [tcscid]
# Jede Zeile von CASES: Parameter fuer uns | Parameter fuer sc_search header
cd "$(dirname "$0")/.."
BASE="$1"; TCSCID="${2:-/home/pg/Projekte/scid-bench/pgnsemi/orig/tcscid}"
tools/hosttest.sh >/dev/null
CASES=(
"white=Kasparov|-white Kasparov"
"white=Kasparov;ignoreColors=1|-white Kasparov -flip 1"
"black=Carlsen;results=0|-black Carlsen -results {0 0 1 0}"
"white=Carlsen;black=Anand;ignoreColors=1|-white Carlsen -black Anand -flip 1"
"wEloMin=2700;bEloMin=2700|-welo {2700 4000} -belo {2700 4000}"
"wEloMin=2500;wEloMax=2600;ignoreColors=1|-welo {2500 2600} -flip 1"
"dateMin=1990.01.01;dateMax=1995.12.31|-date {1990.01.01 1995.12.31}"
"hmMin=0;hmMax=40;results=1=0|-length {0 40} -results {1 1 1 0}"
"event=Olympiad|-event Olympiad"
"event=\"*Bundesliga*\";dateMin=2010|-event {\"*Bundesliga*\"} -date {2010 2047}"
"white=\"Sh*\";wEloMin=2600|-white {\"Sh*\"} -welo {2600 4000}"
"bEloMin=2500;bEloMax=2600|-belo {2500 2600}"
"white=Anand;wEloMin=2700;dateMin=2000;hmMin=60|-white Anand -welo {2700 4000} -date {2000 2047} -length {60 999}"
)
TCL=$(mktemp)
{ echo "sc_base open {$BASE}"
  for c in "${CASES[@]}"; do echo "sc_search header ${c#*|} -filter RESET; puts [sc_filter count]"; done
} > $TCL
mapfile -t THEIRS < <("$TCSCID" $TCL 2>&1)
rm -f $TCL
ok=0; bad=0
for i in "${!CASES[@]}"; do
  c="${CASES[$i]}"
  ours=$(scidcore/build/host/hosttest search "$BASE" "${c%%|*}" 2>/dev/null | cut -d' ' -f1)
  if [ "$ours" = "${THEIRS[$i]}" ]; then ok=$((ok+1)); s=gleich; else bad=$((bad+1)); s=VERSCHIEDEN; fi
  printf "%-50s uns %8s  scid %8s  %s\n" "${c%%|*}" "$ours" "${THEIRS[$i]}" "$s"
done
echo "gleich: $ok, verschieden: $bad"
