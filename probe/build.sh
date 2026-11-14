#!/bin/bash
# Machbarkeitsprobe (Phase A): Scid-Kern aus Scid vs PC ohne Tcl bauen und eine .si4 lesen.
# Aufruf: ./build.sh && ./probe /pfad/zur/basis-ohne-endung [partienummer ab 0]
set -e
cd "$(dirname "$0")"
S=${SCID_SRC:-/home/pg/Projekte/scid-bench/svn-head/src}
CORE="misc index date namebase position game gfile matsig bytebuf textbuf myassert stralloc mfile dstring pgnparse stored movelist charsetdetector charsetconverter"
rm -rf core && mkdir core
for f in $CORE; do ln -s "$S/$f.cpp" core/; done
for h in "$S"/*.h; do [ "$(basename "$h")" != tkscid.h ] && ln -s "$h" core/; done
ln -s "$S/universalchardet" core/universalchardet
# stored.cpp bindet tkscid.h ein, braucht daraus aber nichts -> leere Ersatzdatei
echo '// empty shim' > core/tkscid.h
g++ -std=c++11 -O1 -w -Ishim -Icore main.cpp tclshim.cpp core/*.cpp "$S"/universalchardet/*.cpp -lz -o probe
echo "ok: ./probe gebaut"
