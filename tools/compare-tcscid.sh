#!/bin/bash
# Abnahmepruefung: PGN-Ausgabe unserer Schicht (hosttest) gegen Scid vs PC (tcscid) vergleichen.
# Aufruf: tools/compare-tcscid.sh <basis ohne Endung> [anzahl=1000] [tcscid]
# Die Basis wird nur gelesen (tcscid arbeitet auf einer Kopie der Index-/Namensdatei nicht noetig: -readonly).
set -e
cd "$(dirname "$0")/.."
BASE="$1"; N="${2:-1000}"
TCSCID="${3:-/home/pg/Projekte/scid-bench/pgnsemi/orig/tcscid}"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
tools/hosttest.sh > /dev/null
H=scidcore/build/host/hosttest
TOTAL=$($H info "$BASE" | awk '/^games:/{print $2}')
python3 -c "
import random,sys
random.seed(1); n=int(sys.argv[1]); k=min(n,int(sys.argv[2]))
print('\n'.join(str(x) for x in sorted(random.sample(range(n),k))))" "$TOTAL" "$N" > "$T/list"
cat > "$T/dump.tcl" <<'TCL'
lassign $argv base listfile
if {[catch {sc_base open -readonly $base} err]} { puts stderr "open: $err"; exit 1 }
set f [open $listfile]
fconfigure stdout -encoding utf-8
foreach n [split [read $f]] {
  if {$n eq ""} continue
  sc_game load [expr {$n + 1}]
  puts -nonewline [sc_game pgn -width 99999]
  puts "\n====="
}
TCL
# tcscid gibt ueber Tcl aus: gueltiges UTF-8 bleibt, einzelne Latin-1-Bytes werden zu UTF-8.
# Dasselbe macht die App beim Dekodieren (ScidDatabase.decodeText); hier zeilenweise nachgebildet.
$H pgns "$BASE" "$T/list" | python3 -c "
import sys
for line in sys.stdin.buffer:
    try: line.decode('utf-8')
    except UnicodeDecodeError: line = line.decode('latin-1').encode('utf-8')
    sys.stdout.buffer.write(line)" > "$T/ours.txt"
"$TCSCID" "$T/dump.tcl" "$BASE" "$T/list" > "$T/scid.txt"
if cmp -s "$T/ours.txt" "$T/scid.txt"; then
  echo "GLEICH: $(wc -l < "$T/list") Partien aus $BASE ($TOTAL gesamt), $(wc -c < "$T/ours.txt") Bytes"
else
  echo "UNTERSCHIEDE in $BASE:"; diff "$T/ours.txt" "$T/scid.txt" | head -${DIFFLINES:-20}
  cp "$T/ours.txt" /tmp/claude-1000/ours.txt 2>/dev/null; cp "$T/scid.txt" /tmp/claude-1000/scid.txt 2>/dev/null
  exit 1
fi
