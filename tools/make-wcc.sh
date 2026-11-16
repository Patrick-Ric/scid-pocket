#!/bin/bash
# Builds the small base of all world championships that comes with the app (Patrick 16.11.2026):
# the 59 files of the section "World Championships" of pgnmentor.com/files.html (matches 1886-2024,
# FIDE knock-out championships 1993-2005, PCA 1993/1995), in the order of the years.
# Source: /home/pg/Downloads/Schach/pgn/WCC/ (the two correspondence files "World Championship .. Final" are left out).
# Output: build/extra-assets/bases/WorldChampionships.s?4 (packed into the app as assets).
set -e
cd "$(dirname "$0")/.."
SRC=${1:-/home/pg/Downloads/Schach/pgn/WCC}
OUT=build/extra-assets/bases
TMP=$(mktemp -d)
mkdir -p $OUT
rm -f $OUT/WorldChampionships.s?4
# order: year from the file name, then the name (WorldChamp1910a before 1910b)
ls "$SRC" | grep -E '^(WorldChamp|FideChamp|PCAChamp)[0-9]{4}[a-z]?\.pgn$' \
  | sed -E 's/^([A-Za-z]+)([0-9]{4})(.*)$/\2 \1\2\3/' | sort | cut -d' ' -f2 > $TMP/list
wc -l < $TMP/list
while read -r f; do tr -d '\r' < "$SRC/$f"; echo; done < $TMP/list > $TMP/all.pgn
tools/hosttest.sh import $OUT/WorldChampionships $TMP/all.pgn
rm -rf $TMP
ls -l $OUT
