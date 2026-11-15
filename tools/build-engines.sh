#!/bin/bash
# Baut Stockfish 19 lite: fuer das Handy (arm64, als libstockfish.so in engines/src/main/jniLibs)
# und fuer den PC (engines/build/host/stockfish, fuer die Tests des uci-Moduls).
# Vorher: tools/fetch-engines.sh. Aufruf: tools/build-engines.sh [host|android|all]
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
