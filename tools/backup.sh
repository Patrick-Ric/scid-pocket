#!/bin/bash
# Sicherung: Git-Buendel (ganze Geschichte) + Arbeitsstand ohne Bauordner nach ../schach-android-backup/
set -e
cd "$(dirname "$0")/.."
D=../schach-android-backup; mkdir -p $D
STAMP=$(date +%Y%m%d-%H%M)
git bundle create $D/scidpocket-$STAMP.bundle --all > /dev/null 2>&1
tar --exclude=build --exclude=.gradle --exclude=.cxx --exclude=ref --exclude=.kotlin --exclude=engines/src/stockfish/.git \
    -czf $D/scidpocket-$STAMP.tar.gz -C .. schach-android
ls -t $D/*.bundle | tail -n +4 | xargs -r rm; ls -t $D/*.tar.gz | tail -n +4 | xargs -r rm
ls -la $D | tail -n +2 | awk '{print $5, $9}'
