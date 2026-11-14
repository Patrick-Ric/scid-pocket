# STAND – Übergabedatei (immer zuerst lesen)

Letzte Änderung: 2026-11-14, ca. 14:00 (Sicherung, weil Patricks 5-Stunden-Limit fast erreicht war).
**Phase B läuft (Patricks OK: "Ja, Phase B starten"). Baustufe 1 ist ANGEFANGEN, NICHT fertig.**
Genauer Zwischenstand: Abschnitt 0 direkt hier drunter.

## 0. ZWISCHENSTAND BAUSTUFE 1 (hier weitermachen)

### Fertig und geprüft
- NDK 30.0.16248370 installiert (`/home/pg/Android/Sdk/ndk/`, 2,3 GB). CMake: `/usr/bin/cmake` 4.4.4.
- Lokales Git in diesem Ordner (Branch `main`, kein Remote, nichts gepusht).
- `tools/update-scid-core.sh`: Kern r3775 liegt unverändert in `scidcore/src/main/cpp/scid/`
  (meldet sich als "Scid vs PC 5.0").
- `scidcore/src/main/cpp/`: `CMakeLists.txt`, `shim/` (tcl.h, tclshim.cpp, leere tkscid.h),
  `jni/scid_api.h/.cpp` (reines C++, Klasse `scidapi::Db`: open, gameCount, description,
  headers (gepackt), gamePgn), `hosttest/hosttest.cpp`.
  **Auf dem PC gebaut und getestet** mit `tools/hosttest.sh info|list|pgn|all <basis>`:
  lichess (60.161 Partien, alle dekodiert in 0,4 s), matein2, tactics, lichess-plus: ohne Fehler.
- `tools/gen-pieces.py` erzeugt `app/src/main/java/io/github/patrickric/scidpocket/ui/PieceGraphics.kt`
  (Figurensatz cburnett aus DroidFish als Pfaddaten, 79 Pfade).

### Nachtrag 14:10 (letzter Stand vor dem Limit)
- `./gradlew :chess:test` läuft: 8 Tests grün (Perft, PGN-Leser).
- `./gradlew :scidcore:assembleDebug` läuft: Scid-Kern + JNI bauen mit NDK-clang für arm64
  OHNE Änderung (`libscidjni.so`, 0,8 MB gestrippt). CMake 4.4.4 des Rechners wird akzeptiert.
- `engines/build.gradle.kts` existiert (leer). `:app` ist in `settings.gradle.kts` noch
  auskommentiert, weil `app/build.gradle.kts` fehlt.
- Noch NICHT geprüft: JNI auf dem Gerät (dafür fehlt die App). Nächster Schritt: Punkt 2 unten.

### Geschrieben (Stand vor dem Nachtrag)
- Wurzel: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, Wrapper (Kopie aus akku-health-alarm).
- `chess/`: DroidFish-Java-Dateien unverändert in `org.petero.droidfish.gamelogic` + Ersatzklasse
  `org.petero.droidfish.R`; Kotlin `GameTree.kt`, `PgnReader.kt`; Tests `RulesTest.kt` (Perft),
  `PgnReaderTest.kt`. Erwartung: kleine Übersetzungsfehler möglich, Tests noch nicht gelaufen.
- `uci/build.gradle.kts` (Modul noch leer).
- `scidcore/build.gradle.kts`, `jni/scid_jni.cpp` (JNI, Klasse `ScidNative`),
  `ScidDatabase.kt` (Kotlin: open, gameCount, headers, gamePgn, close; Text-Dekodierung UTF-8/CP1252).
  Bau mit NDK-clang für arm64 noch NICHT versucht.

### Fehlt noch für Baustufe 1
1. `engines/build.gradle.kts` (leere Android-Bibliothek, Namespace `...scidpocket.engines`),
   sonst schlägt schon das Einlesen von `settings.gradle.kts` fehl.
2. `app/`: `build.gradle.kts` (Vorlage `/home/pg/Projekte/akku-health-alarm/app/build.gradle.kts`,
   ohne KSP/Room; Abhängigkeiten `:chess`, `:scidcore`; `packaging.jniLibs.useLegacyPackaging = true`),
   `AndroidManifest.xml` (MANAGE_EXTERNAL_STORAGE; READ/WRITE_EXTERNAL_STORAGE bis API 29),
   `MainActivity`, `AppViewModel`, Navigation mit 5 Bereichen (Brett, Datenbank, Analyse,
   Aufgaben, Einstellungen), `BoardView` (Canvas; Figuren aus `PIECE_PATHS` mit
   `androidx.compose.ui.graphics.vector.PathParser`, Matrix anwenden, Maßstab Feldgröße/45),
   Dateibrowser, Partieliste (LazyColumn, Seiten zu 200 über `ScidDatabase.headers`),
   Partieansicht (Zugliste als AnnotatedString, vor/zurück), Texte Deutsch/Englisch.
3. `./gradlew assembleDebug testDebugUnitTest` (mit `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`),
   Fehler beheben.
4. Auf dem Moto G30 installieren, `lichess.si4` nach `/sdcard/` schieben und öffnen, Bildschirmfoto.
5. Vergleich `hosttest pgn` gegen `tcscid` für 1000 Partien (Abnahme aus PLAN.md).

## 1. Worum es geht
Neue Android-Schach-App aus Scid vs PC + Scid on the go + DroidFish. Auftrag im Wortlaut:
`FABLE-AUFTRAG.md`. Regeln daraus, die immer gelten:
- Mit Patrick Deutsch sprechen. Nur Belegtes behaupten (Datei/Funktion), Unsicheres kennzeichnen.
- Keine Mails, keine Commits auf fremde Repos, keine Veröffentlichung ohne Rückfrage.
- Neue App, kein Fork. Lizenzen nicht diskutieren (App: GPL-3.0-or-later). .si4 Pflicht, .si5 gestrichen.
- Diese Datei laufend aktuell halten.

## 2. Dokumente (alle in diesem Ordner)
| Datei | Inhalt |
|---|---|
| ANALYSE.md | die drei Projekte mit Belegstellen, Engines, Testgerät |
| FUNKTIONSKATALOG.md | Zielumfang in Gruppen A bis E mit Baustufe, Zurückgestelltes |
| ARCHITEKTUR.md | Module, JNI, Engine, PGN, Analyse, Tests |
| ENTSCHEIDUNGEN.md | E1 bis E21 mit Begründung und Alternativen |
| PLAN.md | Baustufen 0 bis 9 mit Abnahmeprüfung, Abgabeliste für Opus |
| probe/ | Machbarkeitsprobe: Scid-Kern ohne Tcl auf dem PC (`./build.sh`, dann `./probe <basis> [nr]`) |
| ref/ | Klone: `scidonthego` (ca19e06, 2020-03-15), `droidfish` (06948d5, 2024-02-25). Nur lesen. |

## 3. Die Basisentscheidungen in Kürze
Von Patrick am 14.11.2026 ausdrücklich festgelegt:
- Name **Scid Pocket**, Paket `io.github.patrickric.scidpocket`.
- **Endversion direkt planen**, keine kleine V1 (E20). si4 lesen UND schreiben von Anfang an.
- **Stockfish 19 lite** reicht zunächst (E7): Zweig `sf19-1mb` von sscg13, Commit f5e5c633,
  Netz `nn-61e7af4bb97d.nnue` (975 KB).
- **"Zugriff auf alle Dateien"** von Anfang an (E8), eigener Dateibrowser.

Von mir vorgeschlagen, von Patrick gelesen und nicht beanstandet:
1. Kotlin + Jetpack Compose, Gradle 9.8.1 / AGP 9.4.1 / Kotlin 2.4.21 / Java 21, minSdk 24, targetSdk 36, nur arm64-v8a.
2. Scid-Kern UNVERÄNDERT aus Scid vs PC (frischer `svn export`, r3775+), dazu Shim
   (`tcl.h`, `tclshim.cpp`, leere `tkscid.h`) und eigene JNI-Schicht mit Handle je Basis.
   Vorlage: `ref/scidonthego/scidOnTheGo/src/main/jni/jniscid.cpp`.
3. PGN ist das Austauschformat zwischen C++ und Kotlin. Eigener PGN-Leser in Kotlin mit
   `[%eval] [%clk] [%emt] [%cal] [%csl]`.
4. Regeln/Zuggenerator: Java-Dateien aus DroidFish (`gamelogic/Position, MoveGen, TextIO`) direkt.
5. Engine als eigener Prozess: `libstockfish.so` im Bibliotheksordner, `extractNativeLibs=true`.
6. Puzzles: `lichess.si4/.sg4/.sn4` (60.161 Aufgaben) aus
   `/home/pg/Projekte/scid-bench/pkg-r3771/src-r3771-orig/bases/lichess/`. Format in ANALYSE.md 1.5.
7. Vorgehen (E20): Gerüst mit allen Bereichen in Baustufe 1, danach eine Funktion nach der
   anderen fertig machen; nach jeder Baustufe läuft die App auf dem Gerät.

## 4. Offene Fragen an Patrick
(Beide am 14.11. mit "Ja, Phase B starten" erledigt; NDK ist installiert.)
1. OK für die Installation des NDK (rund 0,7 GB Download, rund 2 GB entpackt, Zahlen aus
   dem Gedächtnis) und für ein lokales Git im Projektordner? Erklärung dazu in E21.
   Ohne dieses OK Phase B NICHT beginnen.
2. Ist das Vorgehen aus E20 (Endversion planen, aber Funktion für Funktion fertig machen)
   so in Ordnung?

## 5. Nächste Schritte (Phase B, erst nach Patricks OK)
Baustufe 0, dann 1 aus PLAN.md. Reihenfolge:
1. `sdkmanager --list | grep 'ndk;'` (mit `JAVA_HOME=/usr/lib/jvm/java-21-openjdk`; am
   14.11. lieferte der Aufruf nichts zurück, Ursache nicht untersucht), neueste stabile
   NDK installieren. sdkmanager liegt in `/home/pg/Android/Sdk/cmdline-tools/*/bin/`.
   CMake: zuerst `/usr/bin/cmake` (4.4.4) und `/usr/bin/ninja` (1.13.2) verwenden.
2. Gradle-Gerüst: am einfachsten Wrapper und Versionskatalog von
   `/home/pg/Projekte/akku-health-alarm/` übernehmen (gleiche Werkzeugversionen).
3. `scidcore`: Dateiliste und Shim aus `probe/build.sh` in ein `CMakeLists.txt` übertragen.
   Achtung: Die echte `tkscid.h` darf nicht im Kernordner liegen (ANALYSE.md 1.3).
4. `scid_jni.cpp` nach ARCHITEKTUR.md 3.2 (Handle statt globalem Zustand, Schreiben vorbereitet).
5. Navigation mit allen Bereichen, Brett in Compose, Berechtigung + Dateibrowser,
   Partieliste, Test auf dem Gerät.

## 6. Fakten zum Nachschlagen
- Moto G30: adb `ZT3226NHSC`, Android 12 (API 31), arm64-v8a, 8 Kerne, 3,8 GB RAM,
  720x1600, KEIN dotprod (Stockfish-Ziel `armv8`, nicht `armv8-dotprod`).
- Rechner: SDK `/home/pg/Android/Sdk` (Plattform android-37.0, Build-Tools 36.0.0),
  **NDK und CMake fehlen**. Kein Emulator möglich. `cmake` und `ninja` für den PC sind da.
  Kein `stockfish` im PATH des PCs.
- `/home/pg/Projekte/scid-bench/svn-head` ist Stand r3759-r3771 (src identisch mit r3771),
  r3772 (PGN-Anführungszeichen) fehlt dort. SVN-Stand am 14.11.2026: r3775
  (`svn info https://svn.code.sf.net/p/scidvspc/code/`).
- Scid-Kern baut NICHT mit `-DNO_ZLIB` (Fehler in mfile.cpp:365) → zlib verwenden.
- Stockfish 19: `src/evaluate.h:36` `nn-1a298aa575a0.nnue`; Makefile kennt `COMP=ndk`.
  Netze: `https://data.stockfishchess.org/nn/<name>`.
- Texel: github.com/peterosterlund2/texel, CMake, Netz `nndata.tbin.compr` 6,5 MB.
- tcscid zum Vergleichen von PGN-Ausgaben: z. B. `/home/pg/Projekte/scid-bench/pgnquote/work/tcscid`
  (laut `pgnquote/STAND.md`; vor Gebrauch prüfen, ob die Datei noch da ist).

## 7. Unsicheres (noch nicht geprüft)
- Bau des Scid-Kerns mit NDK-clang für arm64 (auf dem PC mit g++ geprüft).
- Ob AGP eine `add_executable`-Datei namens `lib*.so` von selbst einpackt.
- Ob das Namensdatei-Problem aus Scid on the go (`jni/scid/strtree.h:484`) noch besteht.
- Eröffnungsbaum: `tree.cpp`/`filter.cpp` sind Tcl-frei (geprüft), die Suchschleife steckt in `tkscid.cpp` und muss neu geschrieben werden; Aufwand ungeprüft.
- Ob nach einem Abbruch mitten im Speichern die si4 gültig bleibt.
- Ob der Zweig `sf19-1mb` mit NDK-clang für `armv8` ohne Änderung baut.
- Stärkeunterschied Stockfish 19 lite gegen voll auf dem Handy (keine Voraussetzung mehr).
- Ob der Name "Scid Pocket" frei ist.

## 8. Verlauf
- 2026-11-14: Repos geklont, Analyse, Probe gebaut, Gerät geprüft, alle sechs Dokumente
  geschrieben. Patricks Zwischenfrage "kleineres Stockfish?" beantwortet in E7.
- 2026-11-14 abends: Patricks Antworten eingearbeitet: Zielumfang statt V1 (Katalog und
  Plan neu), si4 schreiben in Baustufe 2, Stockfish lite, Scid Pocket, alle Dateien.
  Seine Frage "Wozu NDK und CMake?" beantwortet (E21).
- 2026-11-14 mittags: Phase B begonnen, Stand siehe Abschnitt 0. Erster Git-Commit.
