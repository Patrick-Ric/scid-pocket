#!/bin/bash
# Builds the puzzle package of the app: the first 150000 puzzles of lichess-plus (E24).
# lichess-plus.s?4 comes from scid-bench/tactics/pack (mkpack.py); its first 60161 games are the
# puzzles shipped with Scid vs PC, the rest is sorted by a hash of the puzzle id, so the first
# 150000 are a fair sample (all 73 themes, ratings 400-3200; checked 15.11.2026).
# Output: build/puzzle-assets/puzzles/puzzles.s?4 (packed into the app as assets, see app/build.gradle.kts).
# Takes about 10 minutes.
set -e
cd "$(dirname "$0")/.."
SRC=${1:-/home/pg/Projekte/scid-bench/tactics/pack/out/lichess-plus}
OUT=build/puzzle-assets/puzzles
mkdir -p $OUT
rm -f $OUT/puzzles.s?4
tools/hosttest.sh copy "$SRC" $OUT/puzzles 1 150000
ls -l $OUT
