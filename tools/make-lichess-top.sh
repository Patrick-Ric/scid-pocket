#!/bin/bash
# Builds the base of recent top tournaments from Lichess Broadcast (Patrick 20.11.2026: "1.400 Partien aus
# neun Turnieren", with clock times and Lichess evaluations for every move, [%clk] and [%eval]):
#   FIDE Grand Swiss 2025 Open + Women, Tata Steel 2026 Masters + Challengers, FIDE Candidates 2026 Open +
#   Women, Norway Chess 2026 Open + Women, Sinquefield Cup 2026, Grand Chess Tour Finals 2026.
# The PGN comes from https://lichess.org/api/broadcast/<id>.pgn (no account needed), in the order of the dates.
# Output: build/extra-assets/bases/TopTournaments.s?4 (packed into the app as assets).
set -e
cd "$(dirname "$0")/.."
OUT=build/extra-assets/bases
TMP=$(mktemp -d)
mkdir -p $OUT
rm -f $OUT/TopTournaments.s?4
for id in vSyxclHS NPYDsod4 3COxSfdj Ee0xddnN BLA70Vds xj4qM8Nw kDQUxYbE NjcX8cBn 2sMqschv e5GlrSdz; do
    curl -sf -A ScidPocket "https://lichess.org/api/broadcast/$id.pgn" | tr -d '\r' > $TMP/$id.pgn
    echo "$id: $(grep -c '^\[Event ' $TMP/$id.pgn) Partien"
    cat $TMP/$id.pgn >> $TMP/all.pgn
    echo >> $TMP/all.pgn
    sleep 1
done
echo "zusammen $(grep -c '^\[Event ' $TMP/all.pgn) Partien, $(du -k $TMP/all.pgn | cut -f1) KB PGN"
tools/hosttest.sh import $OUT/TopTournaments $TMP/all.pgn
rm -rf $TMP
ls -l $OUT/TopTournaments.*
