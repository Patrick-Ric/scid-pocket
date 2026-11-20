#!/bin/bash
# Baut Stockfish 19 lite und Rodent IV: fuer das Handy (arm64, als libstockfish.so in engines/src/main/jniLibs)
# und fuer den PC (engines/build/host/stockfish, fuer die Tests des uci-Moduls).
# Vorher: tools/fetch-engines.sh. Aufruf: tools/build-engines.sh [host|android|all|rodent]  (rodent = nur Rodent, PC und Handy)
set -e
cd "$(dirname "$0")/.."
ROOT=$PWD
WHAT="${1:-all}"
SRC=engines/src/stockfish/src
NDK=${ANDROID_NDK_HOME:-/home/pg/Android/Sdk/ndk/30.0.16248370}
J=$(nproc)
if [ "$WHAT" = host ] || [ "$WHAT" = all ]; then
  make -C $SRC clean > /dev/null
  make -C $SRC -j$J build ARCH=x86-64-sse41-popcnt > engines/build-host.log 2>&1 || { tail -30 engines/build-host.log; exit 1; }
  mkdir -p engines/build/host && cp $SRC/stockfish engines/build/host/stockfish
  echo "PC: engines/build/host/stockfish ($(stat -c %s engines/build/host/stockfish) Bytes)"
fi
if [ "$WHAT" = android ] || [ "$WHAT" = all ]; then
  make -C $SRC clean > /dev/null
  # armv8 ohne dotprod: das Moto G30 hat kein dotprod (STAND.md Abschnitt 6).
  PATH="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH" \
    make -C $SRC -j$J build ARCH=armv8 COMP=ndk > engines/build-android.log 2>&1 || { tail -30 engines/build-android.log; exit 1; }
  PATH="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH" llvm-strip $SRC/stockfish
  mkdir -p engines/src/main/jniLibs/arm64-v8a
  cp $SRC/stockfish engines/src/main/jniLibs/arm64-v8a/libstockfish.so
  echo "Handy: engines/src/main/jniLibs/arm64-v8a/libstockfish.so ($(stat -c %s $SRC/stockfish) Bytes)"
  make -C $SRC clean > /dev/null
fi

# Rodent IV: ein Aufruf des Compilers (die Makefile ist fuer den Mac); Persoenlichkeiten als Assets.
RSRC=engines/src/rodent/sources/src
# Buecher (Patrick 20.11.): je Stellung nur Zuege mit mindestens 25 % Anteil (der meistgespielte bleibt immer)
# und nur bis 24 Halbzuege (BookPrune im chess-Modul); nur die Buecher der Persoenlichkeiten und die beiden
# Standardbuecher: 57 MB -> 4,7 MB (in der APK gepackt 3,0 MB).
rodent_books() {
  local ALL=$ROOT/engines/build/rodent-books-all
  rm -rf "$ALL" && ./gradlew -q :chess:pruneBooks --args="25% 24 $ROOT/engines/src/rodent/books $ALL" > /dev/null
  rm -rf "$1" && mkdir -p "$1"
  (grep -h "BookFile" engines/src/rodent/personalities/*.txt | awk '{print $5}'; echo guide.bin; echo rodent.bin) | sort -u |
    while read -r b; do [ -f "$ALL/$b" ] && mkdir -p "$1/$(dirname "$b")" && cp "$ALL/$b" "$1/$b"; done
  echo "Rodent-Buecher: $(du -sb "$1" | cut -f1) Bytes in $1"
}
RFLAGS="-O3 -DNDEBUG -w -std=c++14 -fno-rtti -fno-exceptions"
if [ "$WHAT" = host ] || [ "$WHAT" = all ] || [ "$WHAT" = rodent ]; then
  mkdir -p engines/build/host
  g++ $RFLAGS -pthread $RSRC/*.cpp -o engines/build/host/rodent -lm
  rm -rf engines/build/host/rodent-home && mkdir -p engines/build/host/rodent-home
  cp -r engines/src/rodent/personalities engines/build/host/rodent-home/
  rodent_books engines/build/host/rodent-home/books
  echo "PC: engines/build/host/rodent ($(stat -c %s engines/build/host/rodent) Bytes)"
fi
if [ "$WHAT" = android ] || [ "$WHAT" = all ] || [ "$WHAT" = rodent ]; then
  T=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
  # ANDROID: Ordner aus RODENT4HOME (Patch), kein wordexp; Mindest-API wie die App (24)
  $T/aarch64-linux-android24-clang++ $RFLAGS -DANDROID -static-libstdc++ $RSRC/*.cpp -o engines/src/main/jniLibs/arm64-v8a/librodent.so -lm
  $T/llvm-strip engines/src/main/jniLibs/arm64-v8a/librodent.so
  rm -rf engines/src/main/assets/rodent && mkdir -p engines/src/main/assets/rodent
  cp -r engines/src/rodent/personalities engines/src/main/assets/rodent/
  rodent_books engines/src/main/assets/rodent/books
  echo "Handy: engines/src/main/jniLibs/arm64-v8a/librodent.so ($(stat -c %s engines/src/main/jniLibs/arm64-v8a/librodent.so) Bytes)"
fi
