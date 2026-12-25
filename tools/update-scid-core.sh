#!/bin/bash
# Holt die Kerndateien von Scid vs PC unveraendert nach scidcore/src/main/cpp/scid/.
# Aufruf: tools/update-scid-core.sh [REVISION]      (ohne Angabe: HEAD)
#     oder: SCID_SRC=/pfad/zu/src tools/update-scid-core.sh   (lokaler Ordner statt SVN)
# Im Zielordner wird NICHTS von Hand geaendert. Anpassungen liegen in ../shim/.
# ACHTUNG (Review 25.12.2026): 16 Dateien stammen seither aus dem gehaerteten Kern von Scid vs Qt
# (siehe scidcore/SCID-VERSION). Ein Lauf aus dem SVN nimmt diese Haertung zurueck; danach die Dateien
# aus scid-qt6/third_party/scidvspc/scid erneut kopieren (oder SCID_SRC auf diesen Ordner setzen).
set -e
cd "$(dirname "$0")/.."
URL=https://svn.code.sf.net/p/scidvspc/code
DEST=scidcore/src/main/cpp/scid
CORE="misc index date namebase position game gfile matsig bytebuf textbuf myassert stralloc mfile dstring pgnparse stored movelist charsetdetector charsetconverter"
if [ -n "$SCID_SRC" ]; then
  SRC="$SCID_SRC"; REV="lokal: $SCID_SRC"
else
  REV=${1:-HEAD}
  TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
  REVNUM=$(svn info -r "$REV" "$URL" | awk '/^Revision:/{print $2}')
  svn export -q -r "$REVNUM" "$URL/src" "$TMP/src"
  SRC="$TMP/src"; REV="r$REVNUM"
fi
rm -rf "$DEST"; mkdir -p "$DEST"
for f in $CORE; do cp "$SRC/$f.cpp" "$DEST/"; done
# Alle Header ausser tkscid.h (Tcl/Tk); stored.cpp bekommt die leere Ersatzdatei aus shim/.
for h in "$SRC"/*.h; do [ "$(basename "$h")" != tkscid.h ] && cp "$h" "$DEST/"; done
cp -r "$SRC/universalchardet" "$DEST/"
echo "$REV" > scidcore/SCID-VERSION
echo "Scid-Kern: $REV -> $DEST ($(ls "$DEST" | wc -l) Eintraege)"
