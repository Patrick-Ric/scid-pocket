#!/bin/bash
# Holt die Kerndateien unveraendert nach scidcore/src/main/cpp/scid/.
# Seit 25.12.2026 aus Scid vs Qt: dessen Kern ist der von Scid vs PC mit vielen Korrekturen.
#     tools/update-scid-core.sh qt [COMMIT]     (Normalfall; nur Eingechecktes aus ../scid-qt6)
# Danach pruefen: tools/hosttest.sh selftest <leerer Ordner>, tools/compare-tcscid.sh, tools/roundtrip.sh
# Die Wege unten holen das Original von Scid vs PC OHNE die Korrekturen:
# Aufruf: tools/update-scid-core.sh [REVISION]      (ohne Angabe: HEAD)
#     oder: SCID_SRC=/pfad/zu/src tools/update-scid-core.sh   (lokaler Ordner statt SVN)
# Im Zielordner wird NICHTS von Hand geaendert. Anpassungen liegen in ../shim/.
set -e
cd "$(dirname "$0")/.."
URL=https://svn.code.sf.net/p/scidvspc/code
DEST=scidcore/src/main/cpp/scid
CORE="misc index date namebase position game gfile matsig bytebuf textbuf myassert stralloc mfile dstring pgnparse stored movelist charsetdetector charsetconverter"
if [ "$1" = qt ]; then
  QT=${SCID_QT:-../scid-qt6}; C=$(git -C "$QT" rev-parse --short "${2:-HEAD}")
  TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
  git -C "$QT" archive "$C" third_party/scidvspc/scid | tar x -C "$TMP"
  SRC="$TMP/third_party/scidvspc/scid"; REV="Scid vs Qt $C (Scid vs PC r3775 with corrections)"
elif [ -n "$SCID_SRC" ]; then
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
