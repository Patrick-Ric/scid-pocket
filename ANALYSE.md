# ANALYSE – die drei Ausgangsprojekte

Stand: 2026-11-14. Alle Aussagen über fremden Code sind mit Datei/Funktion belegt.
Was nicht am Code geprüft wurde, ist als **unsicher** markiert.

Pfade:
- `SVP` = `/home/pg/Projekte/scid-bench/svn-head` (Scid vs PC)
- `R71` = `/home/pg/Projekte/scid-bench/pkg-r3771/src-r3771-orig` (Scid vs PC r3771, unverändert)
- `SOTG` = `ref/scidonthego` (Klon, Commit ca19e06 vom 2020-03-15)
- `DF` = `ref/droidfish` (Klon, Commit 06948d5 vom 2024-02-25, Version 1.90)

---

## 0. Die wichtigsten Ergebnisse vorab

1. **.si5: Scid on the go kann es NICHT.** Im ganzen Repository kommt "si5" nicht vor
   (`grep -rni si5` über alle .java/.cpp/.h/.xml/.mk: kein Treffer). Der Kern ist Scid 4.3 vom
   Februar 2011 (`SOTG/scidOnTheGo/src/main/jni/scid/common.h:40-44`: `SCID_VERSION = 400`,
   `SCID_VERSION_STRING "4.3"`), die einzige Index-Endung ist `.si4`
   (`.../jni/scid/index.h:33`). Die Quelldateiliste in `.../jni/scid/Android.mk` enthält keine
   Codec-Dateien. **Folge nach deiner Vorgabe: .si5 wird nicht unterstützt.**
2. **Der C++-Kern sollte direkt aus Scid vs PC kommen, nicht aus Scid on the go.**
   Beide sind derselbe si4-Kern, aber der in Scid vs PC ist 15 Jahre weiter gepflegt (deine
   Korrekturen eingeschlossen). Er lässt sich **ohne Tcl** bauen. Das ist durch eine Probe
   belegt (`probe/`, siehe Abschnitt 1.4): 19 Kerndateien + Zeichensatz-Erkennung + 50 Zeilen
   Tcl-Ersatz, Ergebnis 437 KB, liest `lichess.si4` und `matein2.si4` fehlerfrei.
3. **Von Scid on the go wird die JNI-Schicht als Vorlage genommen**, nicht als Code
   (`jniscid.cpp`, 1181 Zeilen: laden, Kopfdaten, PGN holen, suchen, speichern). Die Idee
   "PGN als Austauschformat zwischen C++ und App" ist dort erprobt und wird übernommen.
4. **Die "ca. 60.000 Puzzles" sind die Lichess-Basis `bases/lichess/lichess.s?4`** mit genau
   60.161 Aufgaben (aus deinem Taktik-Patch, seit r3767 im SVN). Sie liegt NICHT in `SVP`
   (das ist Stand r3759), aber in `R71/bases/lichess/` (7,7 MB, als ZIP 3 MB).
5. **`svn-head` ist nicht der neueste Stand.** `SVP/src` ist identisch mit `R71/src`
   (`diff -rq` zeigt nur .o-Dateien). r3772 (dein PGN-Anführungszeichen-Patch, Funktion
   `printTag` in game.cpp) fehlt in beiden. Das SVN steht bei r3775 (`svn info`, 14.11.2026).
   Für Phase B wird deshalb ein frischer `svn export` der Kerndateien genommen.
6. **DroidFish startet Stockfish so, wie es heute nicht mehr erlaubt ist** (Datei nach
   `filesDir` kopieren, chmod, ausführen: `DF/.../engine/ExternalEngine.java:73-78`). Das
   geht nur, weil DroidFish bei `targetSdkVersion 28` stehen geblieben ist
   (`DF/DroidFishApp/build.gradle`). Ab Ziel-API 29 verbietet Android das Ausführen von
   Dateien aus dem App-Datenordner. Die neue App legt Engines als `lib*.so` in den
   Bibliotheksordner (so macht es Scid on the go bereits:
   `SOTG/.../engine/EngineManager.java:91`, `nativeLibraryDir`).

---

## 1. Scid vs PC

### 1.1 Aufbau
| Teil | Ort | Umfang |
|---|---|---|
| C++-Kern (Datenbank, Partie, Stellung, PGN) | `src/*.cpp` | siehe 1.3 |
| Tcl-Anbindung (alle `sc_*`-Befehle) | `src/tkscid.cpp` | sehr groß, nur mit Tcl/Tk nutzbar |
| Oberfläche | `tcl/**/*.tcl` | z. B. `tools/analysis.tcl` 5455 Zeilen, `tools/graphs.tcl` 1342, `tools/tactics.tcl` 2110, `board.tcl` 3505 (Stand R71) |
| Daten | `bases/` (Puzzles), `books/` (Polyglot .bin), `scid.eco`, `sounds/`, `bitmaps*/` | |
| Mitgelieferte Engines | `engines/phalanx`, `engines/toga` | alt, für Android uninteressant |

Build: `configure` + `Makefile.conf`, C++11 (`Makefile.conf:75`). Kein CMake.
Version: 4.27 (`src/common.h:56`), Dateiformat 4.0 (`src/common.h:53`), also si4.

### 1.2 Zustand
Aktiv gepflegt (r3775 am 14.11.2026). Der Kern ist alter C-artiger C++-Code (eigene
Puffer- und Zeichenkettenklassen, globale Zustände nur in tkscid.cpp). Er ist stabil,
schnell und klein.

### 1.3 Wiederverwendbarkeit des Kerns (das ist die zentrale Frage)

Die Kerndateien (`Makefile.conf:103-106`, Variable `SCIDOBJS`, ohne polyglot):
`misc index date namebase position game gfile matsig bytebuf textbuf myassert stralloc
mfile dstring pgnparse stored movelist`

Abhängigkeiten, die auf Android stören könnten, und wie sie gelöst werden:

| Problem | Beleg | Lösung |
|---|---|---|
| `pgnparse.cpp` braucht Zeichensatz-Erkennung und -Umwandlung | `src/pgnparse.cpp:17-18, 92-102, 1290-1356` | `charsetdetector.cpp` + `universalchardet/` haben kein Tcl und werden mitgebaut |
| `charsetconverter.cpp` ruft Tcl auf (8 Funktionen: `Tcl_GetEncoding`, `Tcl_ExternalToUtf`, `Tcl_UtfToExternal`, `Tcl_FreeEncoding`, `Tcl_DString*`, `Tcl_GetEncodingNameFromEnvironment`) | `src/charsetconverter.cpp:20, 508-543, 1048, 1152` | eigene Mini-Datei `tcl.h` + `tclshim.cpp` (Latin-1, CP1252, UTF-8). In der Probe 50 Zeilen. |
| `stored.cpp` bindet `tkscid.h` ein, braucht daraus aber nichts | `src/stored.cpp:320` | leere Ersatzdatei `tkscid.h` im Build-Ordner (Kerndateien werden in einen eigenen Ordner gelegt) oder eine Zeile entfernen |
| zlib | `src/common.h:34-38`, `src/mfile.h:38` | Android-NDK bringt `libz` mit. (`-DNO_ZLIB` baut NICHT: Fehler in `mfile.cpp:365`.) |
| Suche, Filter, Baum sind in tkscid.cpp verwoben | `sc_search`, `sc_tree` in `src/tkscid.cpp` | in der JNI-Schicht neu schreiben, auf Basis von `Index`/`IndexEntry` (so macht es Scid on the go, `jniscid.cpp:577-939`). `filter.cpp` und `tree.cpp` später prüfen (**unsicher**, ob ohne tkscid.cpp nutzbar). |

**Die Scid-Quelldateien bleiben unverändert.** Alle Anpassungen liegen in Zusatzdateien.
Dadurch kann der Kern später mit einem Befehl auf einen neueren SVN-Stand gehoben werden.

### 1.4 Die Probe (Beleg für 1.3)
Ordner `probe/`: `build.sh`, `main.cpp`, `tclshim.cpp`, `shim/tcl.h`.
`./build.sh` baut mit g++ in rund 8 Sekunden, dann:

```
./probe /home/pg/Projekte/scid-bench/pkg-r3771/src-r3771-orig/bases/lichess/lichess 0
games: 60161
[Event " mate mateIn2 middlegame short "]
[Site "lichess.org"]
[WhiteElo "1375"]
[PuzzleId "jJqOA"]
[FEN "1rbr2k1/p4ppB/1pp1p3/8/8/5Q2/q1P1N1PP/3RK3 b - - 0 21"]
21...Kxh7 22.Qh5+ Kg8 23.Rxd8# *
```
Geprüft nur auf dem PC (x86-64, g++). Der Bau mit dem Android-NDK (clang, arm64) ist
**noch nicht geprüft**; der Code enthält nichts Plattformspezifisches, ein Risiko sehe ich
nur bei Compiler-Warnungen, die clang als Fehler wertet.

### 1.5 Puzzles: Herkunft und Format
- Quelle: Lichess-Aufgaben-Datenbank (CC0), Auswahl durch dein Skript
  `scid-bench/tactics/pack/mkpack.py` (Paket A, 60.161 Aufgaben; `tactics/STAND.md`,
  Abschnitt "NEUES MODELL").
- Dateien: `R71/bases/lichess/lichess.si4` (2,8 MB), `.sg4` (4,7 MB), `.sn4` (0,2 MB).
- Format je Aufgabe (belegt durch die Probe und `R71/tcl/tools/tactics.tcl`):
  - `Event` = Themenliste, durch Leerzeichen getrennt, mit Leerzeichen am Anfang und Ende
    (`tactics.tcl:647`; Suche nach Thema: `tactics.tcl:239`, Muster `"* thema *"`)
  - `WhiteElo` = Schwierigkeit der Aufgabe (`tactics.tcl:716-718`)
  - Zusatz-Tag `PuzzleId` (`tactics.tcl:627`)
  - `FEN` = Stellung VOR dem Gegnerzug. Erster Zug der Partie = Zug des Gegners, danach
    abwechselnd Lösung und erzwungene Antwort.
  - 73 Themen (`tactics.tcl:53`, Liste `lichessThemes`)
- Die alten Scid-Basen (`SVP/bases`: matein1 1212, matein2 15623, matein3 7862,
  matein4andmore 3417, tactics 928, endings 67 = 29.109 Stück) haben meist KEINE
  gespeicherte Lösung (`tactics/STAND.md`: matein2 nur 310 von 15623) und brauchen eine
  Engine zum Prüfen. Sie sind nicht die "60.000".
- Größeres Paket vorhanden: `~/.scidvspc/data/puzzles/lichess-plus.s?4` (549.481 Aufgaben,
  69 MB) und `lichess-all` (6,2 Mio., 770 MB). Gleiches Format, später als Zusatz ladbar.

### 1.6 Funktionen in Tcl, die als Vorlage dienen (Code wird nach Kotlin übertragen)
| Funktion | Beleg (Stand R71) |
|---|---|
| Ampelfarben der Engine-Pfeile, Modus fest / relativ / absolut | `tcl/start.tcl:464` (`engineArrowMode`), `tcl/tools/analysis.tcl:3749-3776` (`drop2tl`, `drop2color`), `tcl/board.tcl:3441-3457` (`eval2tlcolor`), Zeichnen `analysis.tcl:4490-4556` |
| Pfeilbeschriftung (Rang, Differenz, Bewertung) | `analysis.tcl:3783-3795` (`engineArrowTenth`, `engineArrowDiffLabels`) |
| Genauigkeit wie Lichess | `analysis.tcl:1494-1537` (`gameAccuracy`), `1542` (`mainLineAccuracy`), `1577` (`addAccuracyTags`) |
| Partiestatistik (Ungenauigkeiten/Fehler/Patzer, mittlerer Bauernverlust, Phasen) | NICHT im SVN; dein Patch `scid-bench/accstats/scid-gamestats-r3716.patch` |
| Annotate (automatische Analyse) | `analysis.tcl:908` (`initAnnotation`), `1199` (`annotateQuickPasses`), `1596` (`addScore`), `1645` (`addAnnotation`, Patzer-Erkennung ab Zeile 1716) |
| Bewertungsgraph, Zeitgraph | `tcl/tools/graphs.tcl:406-456` (Score), `568-624` (Zeit aus `%clk`/`%emt`), `tcl/utils/graph.tcl` |
| Zugqualität: Ringe auf Zielfeldern | dein Patch `scid-bench/movequality/scid-move-quality-r3726.patch` |
| Taktiktrainer mit Themen, Wertung, Verlauf | `tcl/tools/tactics.tcl` (ganze Datei) |
| Pfeile/Markierungen aus Kommentaren (`%cal`, `%csl`, `%draw`) | `tcl/board.tcl:1710-1774` |
| Cloud-Datenbank (Lichess / chessdb.cn Eröffnungen) | `tcl/tools/cloud.tcl` (482 Zeilen) |

Wichtig für "Lichess-Partien fehlerfrei lesen": Der C++-Kern speichert Kommentare als
reinen Text. `[%eval]`, `[%clk]`, `[%cal]` werden in Scid erst in Tcl ausgewertet (Belege
oben). Die App braucht dafür also eigenen Code; aus dem Kern kommt er nicht.

---

## 2. Scid on the go

### 2.1 Aufbau
| Teil | Ort | Umfang |
|---|---|---|
| Scid-Kern (Kopie von Scid 4.3) | `scidOnTheGo/src/main/jni/scid/` | 17 .cpp, 21.214 Zeilen mit Headern |
| JNI-Schicht | `scidOnTheGo/src/main/jni/jniscid.cpp` | 1181 Zeilen |
| Java-Seite der Datenbank | `.../java/org/scid/database/` (`DataBase`, `ScidCursor`, `ScidProvider`, `GameFilter`, ...) | 9 Dateien |
| App (Activities) | `.../java/org/scid/android/` | 42 Dateien, davon `ScidAndroidActivity.java` 66 KB |
| Spiellogik | `.../android/gamelogic/` (`GameTree`, `Position`, `MoveGen`, `TextIO`) | aus DroidFish übernommen (gleiche Dateinamen und Aufbau) |
| Engine | `.../android/engine/` (`EngineManager`, `PipedProcess`, `UciReadTask`) | 6 Dateien |
| TWIC-Download | `.../android/twic/` | 4 Dateien |
| Engines anderer Apps | Modul `chessEngineSupportLibrary` | 3 Dateien |

### 2.2 Build-System und Alter
- Android-Gradle-Plugin 3.6.1, Gradle 5.6.4, `jcenter()` (abgeschaltet), `compileSdk 28`,
  `minSdk 14`, alte Support-Bibliotheken 28.0.0 (kein AndroidX)
  (`build.gradle`, `scidOnTheGo/build.gradle`, `gradle/wrapper/gradle-wrapper.properties`).
- Nativer Teil: ndk-build von Hand, `APP_STL := stlport_static`
  (`scidOnTheGo/src/main/jni/Application.mk`). STLport gibt es im NDK seit Jahren nicht mehr.
- Letzter Commit 15.03.2020 ("Add Stockfish 11"), 327 Commits.
- **Baut mit heutigem Werkzeug nicht ohne Umbau.** (Nicht ausprobiert, aber jcenter und
  STLport fehlen heute sicher.)

### 2.3 Wie gut lässt sich der si4-Code übernehmen?
Vergleich Datei für Datei gegen `SVP/src` (geänderte Zeilen laut `diff`):

| Datei | Unterschied | Datei | Unterschied |
|---|---|---|---|
| game.cpp | 1806 | index.cpp | 340 |
| pgnparse.cpp | 327 | position.cpp | 305 |
| misc.cpp | 276 | game.h | 117 |
| mfile.cpp | 114 | index.h | 93 |
| 12 kleine Dateien | 0 | restliche | je unter 60 |

Der Kern von Scid on the go ist also der alte Stand von 2011 mit einer einzigen
Android-Anpassung (`jni/scid/strtree.h:484`: eine Prüfung abgeschaltet, "otherwise valid
namebases sometimes will not open on Android"). Alle Verbesserungen aus 15 Jahren
Scid vs PC fehlen.

**Urteil:** Den Kern NICHT aus Scid on the go nehmen. Übernehmen als Vorlage:

| Was | Beleg | Art |
|---|---|---|
| Datei öffnen (Index, Namen, Partien) | `jniscid.cpp:182` `loadFile` | Vorlage |
| Partie laden, als PGN liefern | `jniscid.cpp:258` `loadGame`, `283` `getPGN` | Vorlage |
| Kopfdaten für die Partieliste | `jniscid.cpp:319-360` | Vorlage |
| Namenssuche | `jniscid.cpp:231` `getMatchingNames` | Vorlage |
| Kopf- und Stellungssuche | `jniscid.cpp:577` `searchBoard`, `702` `searchHeader` | Vorlage |
| PGN-Datei in si4 umwandeln | `jniscid.cpp:398` `importPgn` | Vorlage |
| Filter als PGN ausgeben | `jniscid.cpp:966` `exportFilter` | Vorlage |
| **Partie speichern (si4 schreiben)** | `jniscid.cpp:1055` `saveGame`, `157/168` `reopen...ForWriting` | Vorlage |
| Markierungen Favorit/Gelöscht | `jniscid.cpp:1034`, `1044` | Vorlage |
| Fortschritt und Abbruch aus Java | `jniscid.cpp:62-86` (Makros `PREPARE_PROGRESS`, `DO_PROGRESS`) | Idee |

Schwächen der Vorlage, die NICHT übernommen werden:
- Ein einziger globaler Zustand (`static Index sourceIndex ... static Game game`,
  `jniscid.cpp:129-138`): nur eine Datenbank und eine Partie zugleich, nicht thread-sicher.
- Die Prüfung in `strtree.h` wurde abgeschaltet, statt die Ursache zu finden. Ob das
  Problem mit dem heutigen Kern noch besteht, ist **unsicher** und muss auf dem Gerät mit
  echten Datenbanken geprüft werden.

### 2.4 Sonst brauchbar
- TWIC-Download (Idee), Favoriten, "Studienmodus" (Idee).
- Engines anderer Apps über `chessEngineSupportLibrary` (Idee; **unsicher**, ob das unter
  heutigem Android noch funktioniert).

---

## 3. DroidFish

### 3.1 Aufbau
| Teil | Ort | Umfang |
|---|---|---|
| App | `DroidFishApp/src/main/java/org/petero/droidfish/` | 27.751 Zeilen Java, davon `DroidFish.java` 3853 |
| Spiellogik | `.../gamelogic/` (`GameTree` 1715, `DroidChessController` 1244, `TextIO` 789, `Game` 618, `Position` 435, `MoveGen` 313) | |
| Engines | `.../engine/` (`DroidComputerPlayer` 1123, `ExternalEngine`, `InternalStockFish`, `UCIEngineBase`, `UCIOptions`, `NetworkEngine`, `OpenExchangeEngine`) | |
| Bücher | `.../book/` (`PolyglotBook`, `CtgBook`, `AbkBook`, `EcoDb`) | |
| Endspieldatenbanken | `.../tb/Probe.java`, nativ `cpp/gtb`, `cpp/rtb` | |
| Brett | `.../view/ChessBoard.java` (721), `MoveListView.java` | |
| Stockfish (Quelltext-Kopie mit Änderungen) | `DroidFishApp/src/main/cpp/stockfish/` | Stand Februar 2024 |
| CuckooChess (Java-Engine) | Modul `CuckooChessEngine/src/main/java/chess/` | 21 Dateien |
| Figurensätze | `DroidFishApp/src/main/assets/pieces/*.zip` (17 Sätze, SVG) | 0,6 MB |

### 3.2 Build-System und Alter
- Android-Gradle-Plugin 7.1.1, Gradle 7.2, `compileSdk 28`, `targetSdk 28`, `minSdk 16`
  (`build.gradle`, `DroidFishApp/build.gradle`).
- Nativ: ndk-build (`DroidFishApp/src/main/cpp/Android.mk`), Stockfish wird als
  ausführbare Datei gebaut und per Gradle-Task in `assets` kopiert
  (`DroidFishApp/build.gradle`, Task `copyToAssets`).
- Netze liegen im Repository: `nn-b1a57edbea57.nnue` (65 MB) und `nn-baff1ede1f90.nnue`
  (3,5 MB) in `DroidFishApp/src/main/assets/`.
- Letzter Commit 25.02.2024. Java 8, klassische Views, keine Kotlin-Datei.

### 3.3 Zustand
Sauberer, gut lesbarer Java-Code, aber technisch auf dem Stand von Android 9.
Zwei Dinge funktionieren mit heutiger Ziel-API nicht mehr und müssten ohnehin neu gebaut
werden: Engine-Start aus `filesDir` (siehe 0.6) und freier Dateizugriff über
`WRITE_EXTERNAL_STORAGE` (`AndroidManifest.xml:7`).

### 3.4 Wiederverwendbarkeit
| Was | Beleg | Art |
|---|---|---|
| Regeln, Zuggenerator, SAN/FEN | `gamelogic/Position.java`, `MoveGen.java`, `TextIO.java` | **Code direkt** (reines Java ohne Android, in Kotlin-Projekt nutzbar) |
| Partiebaum mit Varianten, PGN lesen/schreiben | `gamelogic/GameTree.java:336` (`PgnScanner`), `:488` (`readPGN`) | Vorlage. Kennt KEINE `[%eval]`/`[%clk]`/`[%cal]` (kein Treffer bei `grep '%eval\|%clk\|%cal'` im ganzen Repository). |
| UCI-Protokoll, Optionen | `engine/UCIEngineBase.java`, `UCIOptions.java`, `DroidComputerPlayer.java` | Vorlage (Zustandsautomat für go/stop/ponder) |
| Stockfish-Start, Netz kopieren | `engine/InternalStockFish.java`, `ExternalEngine.java:73-78` | nur Idee (Weg ist veraltet) |
| CuckooChess | Modul `CuckooChessEngine` | **Code direkt** als dritte Engine (reines Java) |
| Pfeile für Engine-Züge | `view/ChessBoard.java:483` `drawMoveHints`, feste Farben je Rang (`res/values/strings.xml:366-371`) | Idee. Ampelfarben gibt es dort nicht. |
| Polyglot-Buch | `book/PolyglotBook.java` (413 Zeilen) | Code direkt (später) |
| ECO | `book/EcoDb.java` + `buildSrc/.../eco.pgn` | Vorlage; alternativ `scid.eco` aus Scid |
| Endspieldatenbanken Syzygy/Gaviota | `tb/Probe.java`, `cpp/rtb`, `cpp/gtb` | später; Dateien sind auf dem Handy zu groß, Online-Abfrage ist sinnvoller |
| Figurensätze (SVG) | `assets/pieces/*.zip` | Dateien direkt |
| Sprachausgabe | `Speech.java` | Idee (später) |
| Scid-Anbindung | `activities/LoadScid.java:98` (liest über den ContentProvider von Scid on the go) | nicht brauchbar |

---

## 4. Engines für Android (geprüft am 14.11.2026)

| Engine | Stand | Android | Größe | Beleg |
|---|---|---|---|---|
| **Stockfish 19** | Tag `sf_19` vom 05.09.2026 | offizielles Makefile hat `COMP=ndk`, Ziele `armv8`, `armv8-dotprod`, `arm64-universal`, `armv7-neon` | ein Netz `nn-1a298aa575a0.nnue`, 78,9 MB; fertiges Paket 80 MB | GitHub-Releases, `src/evaluate.h:36`, `src/Makefile:159-163, 613-632` (Tag sf_19) |
| **Texel** | letzter Push 26.09.2026 | CMake; fertige Varianten `texel-arm64` und `texel-arm64-dot` | Netz `nndata.tbin.compr` 6,5 MB | `readme.txt:42-48`, Repository peterosterlund2/texel |
| **CuckooChess** | Teil von DroidFish | reines Java | < 1 MB | `DF/CuckooChessEngine` |

Das Moto G30 hat **kein** `asimddp` (dotprod) in `/proc/cpuinfo`. Stockfish muss also als
`armv8` (ohne dotprod) oder als `arm64-universal` gebaut werden.

---

## 5. Testgerät und Rechner (geprüft am 14.11.2026)

Moto G30, adb-Seriennummer `ZT3226NHSC`:
- Android 12 (API 31), Sicherheitsstand 2024-02-01
- `arm64-v8a` (auch armeabi-v7a), Plattform `bengal`, 8 Kerne, 3,8 GB RAM
- Bildschirm 720 x 1600, Dichte 280
- 76 GB frei

Rechner:
- Android-SDK vorhanden, aber **kein NDK und kein CMake** (`/home/pg/Android/Sdk/ndk` und
  `/cmake` fehlen). `sdkmanager` ist da. Beides muss vor Phase B installiert werden
  (zusammen rund 2 GB).
