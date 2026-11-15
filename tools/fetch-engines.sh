#!/bin/bash
# Holt die Engine-Quellen in engines/src/ (nicht im Git): Stockfish 19 lite (E7).
# Fester Stand: Zweig sf19-1mb von sscg13, Commit f5e5c633, Netz nn-61e7af4bb97d.nnue.
set -e
cd "$(dirname "$0")/../engines/src"
COMMIT=f5e5c633
NET=nn-61e7af4bb97d.nnue
if [ ! -d stockfish/.git ]; then
  git clone --branch sf19-1mb https://github.com/sscg13/Stockfish.git stockfish
fi
git -C stockfish fetch -q origin sf19-1mb
git -C stockfish checkout -q $COMMIT
if [ ! -f stockfish/src/$NET ]; then
  curl -fL -o stockfish/src/$NET.part "https://data.stockfishchess.org/nn/$NET" || \
  curl -fL -o stockfish/src/$NET.part "https://github.com/official-stockfish/networks/raw/master/$NET"
  mv stockfish/src/$NET.part stockfish/src/$NET
fi
# Der Dateiname enthaelt die ersten 12 Stellen der SHA-256-Summe.
SUM=$(sha256sum stockfish/src/$NET | cut -c1-12)
[ "nn-$SUM.nnue" = "$NET" ] || { echo "FEHLER: Netz hat Summe $SUM, erwartet $NET"; exit 1; }
echo "Stockfish: $(git -C stockfish log -1 --format='%h %s' | cut -c1-70)"
echo "Netz: $NET ($(stat -c %s stockfish/src/$NET) Bytes), Summe stimmt"
