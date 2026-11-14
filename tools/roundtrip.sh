#!/bin/bash
# Pruefung fuer das Schreiben von si4: Partien aus <basis> als PGN lesen, in eine NEUE Basis
# speichern, wieder lesen und vergleichen. Danach die neue Basis mit tcscid (Scid vs PC) pruefen.
# Aufruf: tools/roundtrip.sh <basis ohne Endung> [schritt=1]
set -e
cd "$(dirname "$0")/.."
SRC="$1"; STEP="${2:-1}"
tools/hosttest.sh > /dev/null
H=scidcore/build/host/hosttest
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
$H copy "$SRC" "$T/copy" "$STEP"
# Der PGN-Parser des Kerns macht aus leeren Standard-Tags "?" (wie Scid vs PC beim PGN-Import).
# und wandelt Latin-1-Texte nach UTF-8 um (hier zeilenweise nachgebildet).
$H dump "$SRC" "$STEP" | python3 -c "
import sys
for line in sys.stdin.buffer:
    try: line.decode('utf-8')
    except UnicodeDecodeError: line = line.decode('latin-1').encode('utf-8')
    sys.stdout.buffer.write(line)" | sed -E 's/^#[0-9]* /# /; s/^\[(Event|Site|Round|White|Black) ""\]$/[\1 "?"]/' > "$T/a.txt"
$H dump "$T/copy" 1    | sed 's/^#[0-9]* /# /' > "$T/b.txt"
if cmp -s "$T/a.txt" "$T/b.txt"; then
  echo "RUNDLAUF GLEICH: $(grep -c '^=====$' "$T/a.txt") Partien, $(wc -c < "$T/a.txt") Bytes"
else
  echo "RUNDLAUF: UNTERSCHIEDE"; diff "$T/a.txt" "$T/b.txt" | head -${DIFFLINES:-30}; exit 1
fi
ls -la "$T"/copy.s?4 | awk '{print "  " $5, $9}' | sed "s|$T/||"
tools/compare-tcscid.sh "$T/copy" 1000 | sed 's|/tmp[^ ]*copy|<neue Basis>|'
