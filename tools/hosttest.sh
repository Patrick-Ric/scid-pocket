#!/bin/bash
# Baut den Scid-Kern samt eigener Schicht auf dem PC und ruft das Testprogramm auf.
# Aufruf: tools/hosttest.sh info|list|pgn|all <basis> ...
set -e
cd "$(dirname "$0")/.."
B=scidcore/build/host
cmake -S scidcore/src/main/cpp -B $B -G Ninja -DCMAKE_BUILD_TYPE=Release > $B.log 2>&1 || { cat $B.log; exit 1; }
cmake --build $B >> $B.log 2>&1 || { tail -40 $B.log; exit 1; }
[ $# -eq 0 ] && { echo "gebaut: $B/hosttest"; exit 0; }
exec $B/hosttest "$@"
