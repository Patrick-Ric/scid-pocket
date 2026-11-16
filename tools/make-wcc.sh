#!/bin/bash
# Builds the two small bases that come with the app (Patrick 16.11.2026), in the order of the years:
#  WorldChampionships: the 59 files of the section "World Championships" of pgnmentor.com/files.html
#    (matches 1886-2024, FIDE knock-out 1993-2005, PCA 1993/1995) from /home/pg/Downloads/Schach/pgn/WCC/
#    (the two correspondence files "World Championship .. Final" are left out);
#  Candidates: the candidates tournaments and matches 1950-2024, PCA 1994 and the "WccQual" files (candidates
#    events 1998 Kramnik-Shirov, 2002 Dortmund, 2007 Elista, 2009 Topalov-Kamsky) from .../pgn/candidates/
#    (Interzonals and World Cups in that folder are left out).
# Output: build/extra-assets/bases/<name>.s?4 (packed into the app as assets).
set -e
cd "$(dirname "$0")/.."
PGN=${1:-/home/pg/Downloads/Schach/pgn}
OUT=build/extra-assets/bases
mkdir -p $OUT
build() {   # build <name> <folder> <pattern of the file names>
    local TMP; TMP=$(mktemp -d)
    rm -f $OUT/$1.s?4
    # order: year from the file name, then the name (WorldChamp1910a before 1910b)
    ls "$2" | grep -E "$3" | sed -E 's/^([A-Za-z]+)([0-9]{4})(.*)$/\2 \1\2\3/' | sort | cut -d' ' -f2 > $TMP/list
    echo "$1: $(wc -l < $TMP/list) files"
    while read -r f; do tr -d '\r' < "$2/$f"; echo; done < $TMP/list > $TMP/all.pgn
    tools/hosttest.sh import $OUT/$1 $TMP/all.pgn
    rm -rf $TMP
}
build WorldChampionships "$PGN/WCC" '^(WorldChamp|FideChamp|PCAChamp)[0-9]{4}[a-z]?\.pgn$'
build Candidates "$PGN/candidates" '^(Candidates|PCACand|WccQual)[0-9]{4}[a-z]?\.pgn$'
ls -l $OUT
