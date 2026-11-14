# ARCHITEKTUR

Stand: 2026-11-14, zweite Fassung nach Patricks Antworten (vor dem ersten App-Code).
Geplant wird der volle Zielumfang (E20), gebaut in Baustufen (PLAN.md). Begründungen und verworfene
Alternativen stehen in ENTSCHEIDUNGEN.md (Verweise als E1, E2, ...).

## 1. Grunddaten

| Punkt | Festlegung |
|---|---|
| Name | **Scid Pocket** (E14). Ordner bleibt `schach-android`. |
| Paketname | `io.github.patrickric.scidpocket` |
| Lizenz | Die App steht unter GPL-3.0-or-later. |
| Sprache | Kotlin 2.4.21; übernommene Java-Dateien bleiben Java |
| Oberfläche | Jetpack Compose, eine Activity (E2) |
| Build | Gradle-Wrapper 9.8.1, Android-Gradle-Plugin 9.4.1, Java 21, CMake für alles Native (E5) |
| Android | minSdk 24 (Android 7.0), targetSdk 36, compileSdk 37 (E11) |
| CPU | zuerst nur `arm64-v8a`; `armeabi-v7a` bei Bedarf später (E12) |
| Netz | Die App ist ohne Netz voll nutzbar. Die Internet-Berechtigung kommt erst mit Baustufe 8 (Online-Funktionen, jede nur auf Knopfdruck). |
| Dateien | Berechtigung "Zugriff auf alle Dateien" von Anfang an (E8) |

## 2. Module

```
schach-android/
├── app/            Android-App: Compose-Oberfläche, ViewModels, Dienste, Einstellungen
├── chess/          reine JVM-Bibliothek (kein Android): Regeln, Partiebaum, PGN, Auswertung
├── uci/            reine JVM-Bibliothek: UCI-Protokoll und Engine-Sitzung
├── scidcore/       Android-Bibliothek mit C++: Scid-Kern + JNI + Kotlin-Klasse ScidDatabase
├── engines/        Android-Bibliothek mit C++: Stockfish (und später Texel) als ausführbare Dateien
├── tools/          Skripte: Quellen holen, Kern aktualisieren, Tests auf dem PC, Gerätetest
├── probe/          Machbarkeitsprobe aus Phase A (bleibt als Referenz)
└── ref/            Klone von Scid on the go und DroidFish (nur zum Nachlesen, nicht Teil des Builds)
```

Abhängigkeiten (Pfeil = "benutzt"):

```
app ──> chess
app ──> uci ──> chess
app ──> scidcore        (liefert PGN-Text, den chess liest)
app ──> engines         (liefert nur Dateien, keinen Kotlin-Code)
```

**Leitgedanke:** So viel wie möglich liegt in `chess` und `uci`, weil diese Module ohne
Android auf dem PC getestet werden können (`./gradlew test`). Auf diesem Rechner gibt es
keinen Emulator; alles, was nur auf dem Gerät testbar ist, kostet viel Zeit.

### 2.1 `chess` (reine JVM)
| Paket | Inhalt | Herkunft |
|---|---|---|
| `chess.rules` | `Position`, `Move`, `MoveGen`, `Piece`, `TextIO` (FEN, SAN), `UndoInfo` | DroidFish, Java, unverändert bis auf den Paketnamen |
| `chess.game` | `GameTree`, `Node` (Zug, NAGs, Kommentar davor/danach, Varianten), `GameHeaders` | neu in Kotlin, Vorlage DroidFish `GameTree.java` |
| `chess.pgn` | `PgnReader` (Tokenizer + Parser), `PgnWriter`, `Annotations` (siehe 5) | neu |
| `chess.analysis` | `WinPercent`, `Accuracy`, `Judgement`, `ArrowColor` (reine Rechenfunktionen) | Vorlage Scid vs PC (`gameAccuracy`, `drop2tl`, `eval2tlcolor`) |

### 2.2 `uci` (reine JVM)
- `UciParser`: Zeilen `info ...`, `bestmove`, `option`, `id` → Datenklassen.
- `EngineTransport`: Schnittstelle "Zeile senden / Zeilen empfangen". Umsetzungen:
  `ProcessTransport` (startet eine Datei mit `ProcessBuilder`), später `InProcessTransport`
  für CuckooChess.
- `EngineSession`: Zustandsautomat (aus → startet → bereit → rechnet → hält an). Regel:
  eine neue Suchanfrage ersetzt die laufende; `stop` wird gesendet und `bestmove`
  abgewartet, bevor die nächste `position` geht. Ergebnisse als Kotlin-`Flow`.
- Bewertungen werden an EINER Stelle auf die Sicht von Weiß umgerechnet.

### 2.3 `scidcore` (C++ + Kotlin)
```
scidcore/src/main/cpp/
├── scid/            Kerndateien aus Scid vs PC, UNVERÄNDERT (per tools/update-scid-core.sh)
│   └── universalchardet/
├── shim/            tcl.h, tclshim.cpp, leere tkscid.h   (aus probe/ übernommen)
├── jni/scid_jni.cpp eigene JNI-Schicht
├── hosttest/        kleines Testprogramm für den PC (liest Basen, vergleicht Ausgaben)
└── CMakeLists.txt
scidcore/src/main/java/.../ScidDatabase.kt
scidcore/SCID-VERSION  (SVN-Revision des Kerns)
```
Details in Abschnitt 3.

### 2.4 `engines` (C++)
```
engines/
├── src/             (nicht im Git) Stockfish-Quellen und Netz, geholt von tools/fetch-engines.sh
├── CMakeLists.txt   baut die Engine als ausführbare Datei mit dem Namen libstockfish.so
└── build.gradle.kts
```
Details in Abschnitt 4.

### 2.5 `app`
| Paket | Inhalt |
|---|---|
| `ui.board` | Brett als Compose-`Canvas`: Felder, Figuren (Vektorgrafik), Pfeile, Ringe, Ziehen |
| `ui.game` | Partieansicht: Brett, Zugliste, Engine-Zeilen, Graph |
| `ui.db` | Dateiwahl, Partieliste (lädt seitenweise), Suche |
| `ui.puzzle` | Aufgaben lösen, Themenwahl |
| `ui.settings` | Einstellungen |
| `online` | (Baustufe 8) Lichess-Partien, Cloud-Eröffnungen, Endspieldatenbank; nur `HttpURLConnection`, keine Zusatzbibliothek |
| `engine` | `EngineRepository` (eine Sitzung für die ganze App), `AnalysisService` (Vordergrunddienst für die Partieanalyse) |
| `data` | `FileRepository` (Ordner, Import/Export), `PuzzleRepository`, `SettingsStore` (DataStore), `PuzzleProgressDb` (SQLite) |

Die Navigation enthält von Baustufe 1 an alle Bereiche (Brett, Datenbank, Analyse,
Aufgaben, Einstellungen); unfertige Bereiche sind als "kommt noch" gekennzeichnet (E20).

Zustand liegt in ViewModels (ein `StateFlow` je Bildschirm). Kein Dependency-Injection-
Framework; eine kleine Klasse `AppContainer` in der `Application` reicht.

## 3. Scid-Kern und JNI-Schicht

### 3.1 Bau
- CMake-Bibliothek `scidcore` (statisch: Kerndateien + universalchardet + Shim) und
  `scidjni` (gemeinsam genutzte Bibliothek, wird mit `System.loadLibrary` geladen).
- zlib kommt aus dem NDK (`find_library(z)`).
- Die leere `tkscid.h` liegt im Ordner `shim/`. Damit `stored.cpp` sie statt der echten
  findet, liegt die echte `tkscid.h` NICHT im Ordner `scid/` (das Aktualisierungsskript
  kopiert sie nicht mit).
- `tools/update-scid-core.sh <svn-revision>`: `svn export` der benötigten Dateien nach
  `scidcore/src/main/cpp/scid/`, schreibt `SCID-VERSION`. Keine Handänderungen im Ordner.

### 3.2 Schnittstelle (Kotlin)
```kotlin
class ScidDatabase private constructor(private val handle: Long) : Closeable {
    companion object { fun open(basePath: String, readOnly: Boolean = true): ScidDatabase }
    val gameCount: Int
    fun headers(first: Int, count: Int): List<GameHeader>     // eine JNI-Fahrt je Seite
    fun gamePgn(index: Int): String                           // ganze Partie als PGN
    fun search(query: HeaderQuery, within: IntArray? = null): IntArray
    fun names(type: NameType, prefix: String, limit: Int): List<String>
    fun puzzleIndex(): PuzzleIndex      // je Partie: Ereignis-Nummer und WhiteElo (für die Aufgaben)
    fun saveGame(index: Int, pgn: String): Int   // index -1 = anhängen; liefert die Partienummer
    fun setFlag(index: Int, flag: GameFlag, on: Boolean)
    // dazu statisch: create(basePath), importPgn(pgnPath, basePath, progress)
    override fun close()
}
```
Regeln der Schicht:
1. **Kein globaler Zustand.** Jede geöffnete Basis ist ein C++-Objekt
   (`struct Db { Index; NameBase; GFile; ByteBuffer; std::mutex; }`), Kotlin hält nur die
   Adresse. Mehrere Basen gleichzeitig sind möglich (z. B. Aufgaben + Partien).
2. **PGN ist das Austauschformat** für ganze Partien (wie bei Scid on the go,
   `jniscid.cpp:283`). Der Kern erzeugt PGN (`Game::WriteToPGN`), das Modul `chess` liest
   es. Beim Speichern geht PGN zurück, der Kern liest es mit seinem eigenen Parser
   (Vorlage `jniscid.cpp:1055`).
3. **Listen gehen gebündelt über die Grenze.** `headers()` liefert eine Seite (z. B. 200
   Partien) als ein Byte-Paket, das Kotlin auspackt. Keine JNI-Aufrufe je Feld.
4. **Zeichensätze:** Namen kommen als Bytes. Kotlin prüft: gültiges UTF-8 → so nehmen,
   sonst als Windows-1252 lesen.
5. Jeder Aufruf sperrt das `mutex` der Basis. Aufrufe kommen aus `Dispatchers.IO`.
6. Lange Läufe (Import, Suche über Millionen Partien) melden Fortschritt über ein
   Rückruf-Objekt und sind abbrechbar (Idee aus `jniscid.cpp:62-86`).
7. Fehler werden als Kotlin-Ausnahme mit dem Scid-Fehlercode gemeldet, nie als stiller
   Rückgabewert 0.

### 3.3 Suche
`sc_search` steckt in tkscid.cpp und ist nicht nutzbar. Die Kopfsuche wird in
`scid_jni.cpp` als einfache Schleife über alle `IndexEntry` geschrieben (Vorlage
`jniscid.cpp:702`). Bei 60.000 Aufgaben ist das unmessbar schnell; bei 6 Mio. Partien
dauert ein Durchlauf laut deinen Messungen mit Scid rund 0,25 s auf dem PC, auf dem Handy
schätzungsweise 1 bis 2 s (**unsicher**, wird in Meilenstein 2 gemessen).

### 3.4 Dateizugriff
Der Kern öffnet Dateien über Pfadnamen (`.si4`, `.sg4`, `.sn4` nebeneinander). Der
Android-Dateiauswahldialog liefert aber keine Pfade. Deshalb (E8):

- **Zugriff auf alle Dateien** (`MANAGE_EXTERNAL_STORAGE`) von Anfang an. Beim ersten
  Start erklärt die App kurz, wozu, und öffnet die passende Seite der
  Systemeinstellungen. Danach arbeitet der Kern direkt auf den Dateien, lesend und
  schreibend, an jedem Ort des Gerätespeichers.
- **Eigener Dateibrowser** in der App (Ordner, `.si4`, `.pgn`; zuletzt geöffnete Basen).
- **Rückfall ohne Berechtigung:** eigener Ordner der App
  `/sdcard/Android/data/<paket>/files/`. Dort funktioniert alles genauso.
- Vor dem ersten Schreiben in eine Basis fragt die App einmal nach (Schreibschutz je
  Basis einstellbar). Geschrieben wird in der Reihenfolge Partiedatei, Namen, Index
  (wie in `jniscid.cpp:1055` `saveGame`). Ob nach einem Abbruch mittendrin die alte Partie
  gültig bleibt, ist **unsicher** und wird in Baustufe 2 mit einem Abbruchtest geprüft.

PGN-Dateien werden beim Öffnen im Hintergrund in eine si4 im Cache-Ordner umgewandelt
(`PgnParser` des Kerns) und dann wie jede Datenbank behandelt. So gibt es nur EINEN Weg
für Partielisten und Suche, und auch 100-MB-PGN-Dateien bleiben bedienbar.

## 4. Engines

### 4.1 Start als eigener Prozess
- Jede native Engine wird als ausführbare Datei gebaut, heißt aber `lib<name>.so` und
  liegt im Bibliotheksordner der App (`applicationInfo.nativeLibraryDir`). Nur von dort
  darf eine App mit heutiger Ziel-API Programme starten.
- Dafür nötig: `android:extractNativeLibs="true"` (in Gradle:
  `packaging.jniLibs.useLegacyPackaging = true`), damit die Datei beim Installieren
  ausgepackt wird.
- CMake: `add_executable(stockfish ...)` mit Ausgabename `libstockfish.so`. Ob das
  Android-Gradle-Plugin die Datei dann von selbst einpackt, ist **unsicher**; Ausweichweg
  ist ein Gradle-Task, der sie nach `src/main/jniLibs/arm64-v8a/` kopiert. Wird in
  Meilenstein 3 geklärt.
- Eigener Prozess statt Bibliothek im App-Prozess (E6): Ein Absturz oder Hänger der Engine
  reißt die App nicht mit, und der Prozess lässt sich jederzeit beenden.

### 4.2 Stockfish 19 lite (E7)
Eingebaut wird **Stockfish 19 lite**: der Suchcode von Stockfish 19 mit einem Netz von
975 KB (Zweig `sf19-1mb` von sscg13, Commit `f5e5c633`, Netz `nn-61e7af4bb97d.nnue`).
Die APK bleibt dadurch klein (geschätzt 15 MB).

- Das Netz wird einkompiliert (wie im Original). Kein Kopieren beim ersten Start, kein
  Nachladen aus dem Internet.
- Bauziel `armv8` ohne dotprod (das Moto G30 hat kein dotprod). `arm64-universal` (erkennt
  dotprod zur Laufzeit) ist eine spätere Verbesserung für neuere Handys.
- `engines/CMakeLists.txt` baut aus einem Quellordner und einer Netzdatei eine Engine. Die
  volle Variante (Stockfish 19, Netz 78,9 MB, rund 160 MB auf dem Gerät) ist damit später
  nur eine zweite Gradle-Bauvariante (Katalog C14).
- Engines nachträglich herunterladen geht NICHT (heruntergeladene Programme darf die App
  nicht starten). Was eingebaut sein soll, muss in der APK liegen.

Quellen: `tools/fetch-engines.sh` holt den festen Stand und das Netz von
data.stockfishchess.org und prüft die SHA-256-Summe (der Dateiname enthält die ersten 12
Stellen, Regel aus `src/evaluate.h:32`). Für F-Droid wird das später auf Git-Submodule
umgestellt (erst bei der Veröffentlichung nötig).

### 4.3 Voreinstellungen
Threads = Hälfte der Kerne, höchstens 4. Hash 64 MB. Das Moto G30 hat 3,8 GB RAM und 8
Kerne (4 schnelle). Werte sind in den Einstellungen änderbar (Katalog C11: alle UCI-Optionen).

### 4.4 Weitere Engines (Baustufe 6)
- Texel: eigenes CMake-Projekt, wird als Unterprojekt eingebunden, Ausgabe `libtexel.so`.
- CuckooChess: Java-Code läuft im App-Prozess; `InProcessTransport` verbindet ihn über
  zwei Warteschlangen mit derselben `EngineSession`.

## 5. PGN und Lichess-Partien

Eigener Leser in `chess.pgn`, weil keines der drei Projekte die Lichess-Befehle auswertet
(ANALYSE.md 1.6 und 3.4). Aufbau:

1. **Tokenizer:** Tags, Züge, Zugnummern, NAGs (`$n` und `!`, `?`, `!!`, `??`, `!?`, `?!`),
   Kommentare `{...}` (auch mehrzeilig), Zeilenkommentare `;`, Varianten `( )`, Ergebnis,
   Escape-Zeilen `%`. Tag-Werte mit `\"` und `\\`.
2. **Parser:** baut den `GameTree`. Unbekannte oder unmögliche Züge beenden die Linie mit
   einer Warnung, der Rest der Partie bleibt erhalten (kein Abbruch der ganzen Datei).
3. **Kommentar-Befehle:** Jeder Kommentar wird zerlegt in freien Text und Befehle
   `[%name wert]`. Bekannte Befehle werden zu Feldern des Knotens:

| Befehl | Feld | Beispiel |
|---|---|---|
| `%eval` | Bewertung aus Sicht von Weiß in Bauern, oder Matt in n; optional Tiefe | `[%eval 0.17]`, `[%eval #-3]`, `[%eval 0.3,18]` |
| `%clk` | Restzeit | `[%clk 0:03:00]`, `[%clk 0:00:05.3]` |
| `%emt` | verbrauchte Zeit | `[%emt 0:00:12]` |
| `%cal` | Pfeile mit Farbe | `[%cal Gd2d4,Rb1c3]` |
| `%csl` | Feldmarkierungen mit Farbe | `[%csl Ye5]` |

   Unbekannte Befehle bleiben wörtlich erhalten und werden beim Schreiben wieder
   ausgegeben. **Grundsatz: Lesen und wieder Schreiben verändert nichts**, außer
   Leerzeichen und Zeilenumbrüchen.
4. **Schreiber:** gibt Befehle in der Reihenfolge `%eval`, `%clk`, `%emt`, `%cal`, `%csl`,
   dann unbekannte, dann den freien Text aus.

Tests: eine Sammlung echter Lichess-Exporte (mit und ohne Analyse, mit Varianten, mit
Uhr, Chess960 wird erkannt und abgelehnt) als Dateien im Testordner; Prüfung "lesen →
schreiben → lesen ergibt denselben Baum". Diese Sammlung lege ich in Meilenstein 2 an.

## 6. Analyse

### 6.1 Dauer-Analyse (Brett mit Pfeilen)
`EngineSession` bekommt bei jedem Stellungswechsel `position fen ... moves ...` und
`go infinite` mit MultiPV n. Die `info`-Zeilen werden höchstens 5-mal je Sekunde an die
Oberfläche gegeben. Pfeilfarbe:
- **fest:** eine Farbe (wie bisher in Scid).
- **relativ (Ampel):** Abstand zur besten Zeile in Bauern → `drop2tl` → Farbe; bester Zug
  sattgrün, Ungenauigkeit gelb, Fehler rot, "man wird mattgesetzt" magenta.
- **absolut:** Bewertung der Zeile selbst → `eval2tlcolor`.
Die Formeln werden 1:1 aus `analysis.tcl:3749-3776` und `board.tcl:3441-3457` übertragen
und mit Tabellenwerten getestet, die ich aus dem Tcl-Code erzeuge.

### 6.2 Partieanalyse
Läuft in `AnalysisService` (Vordergrunddienst mit Benachrichtigung und Fortschritt, sonst
beendet Android den Vorgang im Hintergrund).

1. Hauptlinie einsammeln: Stellungen 0 bis N.
2. `ucinewgame`, dann **von hinten nach vorn** jede Stellung: `position ...`,
   `go movetime T` (Vorgabe 1 s) oder `go nodes K` (reproduzierbar, für Tests).
   Rückwärts, weil die Hashtabelle dann die schon gerechneten Folgestellungen kennt.
3. Je Stellung merken: Bewertung (Sicht Weiß; Bauern oder Matt in n), bester Zug,
   Hauptvariante, Tiefe.
4. Auswertung in `chess.analysis` (reine Funktionen, auf dem PC getestet):
   - Gewinnprozent je Stellung (Formel aus `gameAccuracy`, identisch mit Lichess)
   - Genauigkeit je Seite (`gameAccuracy`)
   - Einstufung jedes Zuges: Ungenauigkeit / Fehler / Patzer nach den Lichess-Schwellen
     (aus deinem Patch `accstats/scid-gamestats-r3716.patch` übernehmen)
   - mittlerer Bauernverlust
5. Eintragen in den Partiebaum: `[%eval]` an jedem Zug; NAG `?!`, `?`, `??`; bei Fehlern
   und Patzern eine Variante mit der besten Fortsetzung; Tags `WhiteAccuracy`,
   `BlackAccuracy`, `Annotator`.
6. Abbrechbar. Schon gerechnete Bewertungen bleiben erhalten.

Partien, die schon `[%eval]` haben (Lichess), zeigen Graph und Genauigkeit sofort, ohne
Engine.

### 6.3 Bewertungsgraph
Compose-`Canvas`. Senkrechte Achse = Gewinnprozent (wie Lichess; Bauernwerte würden bei
Matt ausreißen), Fläche über/unter der Mitte gefüllt, Punkte für Fehler und Patzer,
senkrechte Linie am aktuellen Zug, Antippen springt zum Zug. Der Zeitgraph nutzt
dieselbe Komponente.

## 7. Taktikaufgaben
- Daten: `lichess.si4/.sg4/.sn4` (7,7 MB) liegen als Assets in der APK und werden beim
  ersten Start nach `filesDir/puzzles/` kopiert (der Kern braucht echte Dateien). Eine
  Versionsnummer sorgt dafür, dass ein neueres Paket die Kopie ersetzt.
- Öffnen mit `ScidDatabase` (nur lesen). `puzzleIndex()` liefert für alle 60.161 Aufgaben
  Ereignis-Nummer und Wertung in einem Stück; Kotlin bildet daraus Themenlisten im
  Speicher (unter 1 MB).
- Auswahl: zufällig aus den ungelösten Aufgaben der gewählten Themen nahe der eigenen
  Wertung (Fenster ±100, wird erweitert, wenn leer), Stufen Leichter/Normal/Schwerer
  = -300/0/+300 (wie in deinem Patch).
- Ablauf: erster Zug wird vorgespielt (Gegnerzug), dann prüft die App jeden Zug gegen die
  gespeicherte Lösung; jedes Matt im letzten Zug zählt als richtig.
- Fortschritt: SQLite-Tabelle `puzzle(id TEXT PRIMARY KEY, solved, tries, last_ms,
  last_date)` und eigene Wertung (Elo, K = 40, später 20, nur erster Versuch zählt).
- Ladbar: das Paket mit 549.481 Aufgaben und die volle Lichess-Basis (gleiches Format,
  als Datei wählen; die größte vorhandene Basis gilt, wie in deinem Patch).

## 8. Tests ohne Emulator
| Ebene | Wo | Was |
|---|---|---|
| JVM-Tests | PC, `./gradlew test` | Regeln (Perft), PGN-Rundlauf, Genauigkeit gegen Lichess-Werte, Pfeilfarben, UCI-Parser |
| Kern-Test | PC, `tools/hosttest.sh` | Scid-Kern mit g++ bauen, Basen lesen, PGN-Ausgabe mit Scid vs PC (`tcscid`) vergleichen |
| Gerätetest | Moto G30, `./gradlew connectedDebugAndroidTest` | JNI: Basis öffnen, Kopfdaten, PGN; Engine starten, `uci` → `uciok`, kurze Suche |
| Oberfläche | Moto G30, `tools/smoke.sh` | installieren, starten, `uiautomator dump`, Bildschirmfoto |

## 9. Offene technische Punkte (werden in Phase B geklärt)
1. NDK installieren (`sdkmanager "ndk;<version>"`); CMake 4.4.4 des Rechners zuerst
   probieren (`cmake.dir` in `local.properties` oder Version in Gradle angeben), nur bei
   Problemen das CMake aus dem SDK nachinstallieren (E21).
2. Baut der Scid-Kern mit NDK-clang ohne Änderung? (Auf dem PC mit g++: ja.)
3. Packt das Android-Gradle-Plugin eine CMake-`add_executable`-Datei namens `lib*.so` ein?
4. Tritt das Namensdatei-Problem aus Scid on the go (`strtree.h:484`) mit dem heutigen
   Kern noch auf?
5. Baut der Zweig `sf19-1mb` mit NDK-clang für `armv8` ohne Änderung?
6. Suchschleife für den Eröffnungsbaum: `tree.cpp` und `filter.cpp` sind Tcl-frei
   (geprüft: kein `Tcl_`, kein `tkscid.h`), die Schleife selbst steckt in `tkscid.cpp`.
