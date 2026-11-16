#!/bin/bash
# Builds the extra assets of the app (not in git): the puzzle package: the first 150000 puzzles of lichess-plus (E24).
# lichess-plus.s?4 comes from scid-bench/tactics/pack (mkpack.py); its first 60161 games are the
# puzzles shipped with Scid vs PC, the rest is sorted by a hash of the puzzle id, so the first
# 150000 are a fair sample (all 73 themes, ratings 400-3200; checked 15.11.2026).
# Output: build/extra-assets/puzzles/puzzles.s?4 (packed into the app as assets, see app/build.gradle.kts).
# Takes about 10 minutes.
set -e
cd "$(dirname "$0")/.."
SRC=${1:-/home/pg/Projekte/scid-bench/tactics/pack/out/lichess-plus}
OUT=build/extra-assets/puzzles
mkdir -p $OUT
rm -f $OUT/puzzles.s?4
tools/hosttest.sh copy "$SRC" $OUT/puzzles 1 150000
ls -l $OUT

# The four Polyglot opening books of Scid vs PC (books/ of its distribution, GPL): gm2600, Elo2400,
# Performance, varied (readme there: Performance and varied from chessbazaar, for Fruit).
BOOKS=${BOOKS:-/home/pg/Projekte/scid-bench/svn-head/books}
mkdir -p build/extra-assets/books
# only gm2600 comes with the app (Patrick 16.11.); other books are imported by the user
rm -f build/extra-assets/books/Elo2400.bin build/extra-assets/books/Performance.bin build/extra-assets/books/varied.bin
cp "$BOOKS"/gm2600.bin build/extra-assets/books/
# the chessdb.cn positions that come with Scid vs PC (offline part of the cloud panel)
cp "$BOOKS"/cloud.dat build/extra-assets/books/
ls -l build/extra-assets/books

# the base of the world championships (also in build/extra-assets)
tools/make-wcc.sh
