#!/bin/bash
# Massentest des PGN-Lesers: schreibt Partien aus Scid-Basen als PGN nach chess/build/masstest/
# und laesst MassPgnTest darueber laufen.
# Aufruf: tools/masstest.sh <basis>[:schritt] [<basis>[:schritt] ...]     (schritt 10 = jede 10. Partie)
set -e
cd "$(dirname "$0")/.."
tools/hosttest.sh > /dev/null
D=chess/build/masstest; rm -rf $D; mkdir -p $D
i=0
for arg in "$@"; do
  base="${arg%%:*}"; step=1; [[ "$arg" == *:* ]] && step="${arg##*:}"
  i=$((i+1))
  scidcore/build/host/hosttest dump "$base" "$step" > "$D/$i-$(basename "$base").txt"
done
ls -la $D | tail -n +2 | awk '{print $5, $9}'
JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk} ./gradlew --offline :chess:test --tests '*MassPgnTest*' --rerun -i 2>&1 | grep -E 'MassPgnTest:|^  |FAILED|BUILD|problems' | head -40
