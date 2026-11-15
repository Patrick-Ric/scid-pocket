#!/bin/bash
# Abnahme Eroeffnungsbaum: Zugzahlen unserer Baumsuche (hosttest tree) gegen Scid vs PC (tcscid, sc_tree search).
# Aufruf: tools/compare-tree.sh <basis ohne Endung> [tcscid]
set -e
cd "$(dirname "$0")/.."
BASE="$1"; TCSCID="${2:-/home/pg/Projekte/scid-bench/pgnsemi/orig/tcscid}"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
tools/hosttest.sh > /dev/null
H=scidcore/build/host/hosttest
cat > "$T/lines.txt" <<'L'

e4
e4 e5 Nf3 Nc6 Bb5
d4 Nf6 c4 e6 Nc3 Bb4
e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6
d4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5 e3 e6 Bxc4 Bb4 O-O
e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4 exd4 cxd4 Bb4+ Nc3 Nxe4 O-O Bxc3 d5
c4 e5 Nc3 Nf6 Nf3 Nc6 g3 d5 cxd5 Nxd5 Bg2 Nb6 O-O Be7 d3 O-O
e4 e6 d4 d5 Nc3 Bb4 e5 c5 a3 Bxc3+ bxc3 Ne7 Qg4 Qc7 Qxg7 Rg8 Qxh7 cxd4 Ne2
d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5 O-O Nc6 d5 Ne7 Ne1 Nd7 Nd3 f5 Bd2
L
cat > "$T/tree.tcl" <<'TCL'
lassign $argv base linefile
sc_base open -readonly $base
set f [open $linefile]
foreach line [split [read -nonewline $f] "\n"] {
  sc_game new
  foreach m $line { sc_move addSan $m }
  puts "FEN [sc_pos fen]"
  set t0 [clock milliseconds]
  set res [sc_tree search -base 1 -list 1 -time 0 -epd 0]
  puts stderr "tcscid: [expr {[clock milliseconds] - $t0}] ms  ($line)"
  foreach row $res {
    if {[regexp {^\s*\d+\s+(\S+)\s+(\d+)} $row -> san n]} { puts "$san $n" }
  }
}
TCL
"$TCSCID" "$T/tree.tcl" "$BASE" "$T/lines.txt" > "$T/scid.txt"
grep '^FEN ' "$T/scid.txt" | cut -c5- | while read -r FEN; do
  echo "FEN $FEN"
  $H tree "$BASE" "$FEN" 2>>"$T/time.txt" | awk '$1=="M"{print $2, $3}'
done > "$T/ours.txt"
# Zuege mit gleicher Haeufigkeit stehen bei beiden in unterschiedlicher Reihenfolge: je Stellung sortieren.
norm() { python3 -c "
import sys
block=[]
def flush():
    for l in sorted(block): print(l)
    block.clear()
for l in sys.stdin.read().splitlines():
    if l.startswith('FEN '): flush(); print(l)
    else: block.append(l)
flush()" < "$1" > "$1.n"; mv "$1.n" "$1"; }
norm "$T/ours.txt"; norm "$T/scid.txt"
echo "unsere Zeiten: $(tr '\n' ' ' < "$T/time.txt")"
if cmp -s "$T/ours.txt" "$T/scid.txt"; then
  echo "BAUM GLEICH: $(grep -c '^FEN' "$T/ours.txt") Stellungen, $(grep -vc '^FEN' "$T/ours.txt") Zugzeilen aus $BASE"
else
  echo "BAUM: UNTERSCHIEDE"; diff "$T/ours.txt" "$T/scid.txt" | head -30; exit 1
fi
