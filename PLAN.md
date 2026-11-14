# PLAN – Baustufen

Stand: 2026-11-14, zweite Fassung. Geplant ist der volle Zielumfang (FUNKTIONSKATALOG.md,
Nummern in Klammern). Gebaut wird in Baustufen: Nach jeder Stufe läuft die App auf dem
Moto G30 (adb `ZT3226NHSC`) und die Stufe ist geprüft. "Fertig, wenn" ist die Abnahme.

## Baustufe 0 – Werkzeug
- NDK installieren (`sdkmanager`), CMake des Rechners verwenden (E21).
- Git-Repository in `schach-android/` anlegen (lokal, kein Push). `ref/` und
  `engines/src/` in `.gitignore`.
- Frischer `svn export` der Kerndateien von Scid vs PC (r3775 oder neuer).

## Baustufe 1 – Gerüst, Brett, .si4 lesen (= Meilenstein 1 aus dem Auftrag, Ziel von Phase B)
(A1, A2, B1, B2)
1. Gradle-Projekt mit allen Modulen: `app`, `chess`, `uci`, `scidcore`, `engines`
   (`uci` und `engines` noch leer).
2. `scidcore`: Scid-Kern + Shim per CMake für arm64; JNI-Schicht mit Handle je Basis,
   von Anfang an so gebaut, dass Schreiben dazukommt (`open(readOnly)`, `gameCount`,
   `headers`, `gamePgn`, `close`); Kotlin-Klasse `ScidDatabase`.
3. `chess`: Regeln aus DroidFish; Partiebaum-Klassen schon in voller Form (Varianten,
   Kommentare, NAGs), PGN-Leser zunächst für Hauptlinie + Varianten + Kommentartext.
4. `app`: Navigation mit allen Bereichen (Brett, Datenbank, Analyse, Aufgaben,
   Einstellungen; Unfertiges als "kommt noch"); Brett in Compose; Berechtigung "Zugriff
   auf alle Dateien" mit Dateibrowser; Partieliste; Partie laden; vor/zurück.

**Fertig, wenn:**
- `./gradlew assembleDebug testDebugUnitTest` ohne Fehler durchläuft,
- die App auf dem Moto G30 startet und ein Brett zeigt,
- `lichess.si4` (60.161 Partien) und eine deiner eigenen si4-Basen sich über den
  Dateibrowser öffnen lassen, die Liste flüssig rollt und eine gewählte Partie Zug für
  Zug richtig erscheint,
- der Kern-Test auf dem PC (`tools/hosttest.sh`) für 1000 zufällige Partien dieselbe
  PGN-Ausgabe liefert wie `tcscid` aus Scid vs PC.

## Baustufe 2 – Partien vollständig, .si4 schreiben, PGN
(A3, A4, B3, B4)
- Zugliste mit Varianten und Kommentaren zum Antippen; Züge eingeben, Varianten anlegen.
- PGN-Leser/-Schreiber mit `[%eval] [%clk] [%emt] [%cal] [%csl]`; Pfeile und
  Markierungen aus Kommentaren auf dem Brett.
- si4 schreiben: Partie speichern/ersetzen, neue Basis, Markierungen Favorit/gelöscht.
- PGN-Datei öffnen (Umwandlung in si4), Zwischenablage, "Teilen", Filter als PGN ausgeben.

**Fertig, wenn:**
- eine Testsammlung echter Lichess-Partien (mindestens 50; mit Analyse, Uhr, Pfeilen,
  Varianten) den Rundlauf "lesen → schreiben → lesen" ohne Unterschied besteht,
- eine auf dem Handy gespeicherte und eine ersetzte Partie sich in Scid vs PC auf dem PC
  fehlerfrei öffnen lassen und die Basis dort die Prüfung besteht,
- 1000 Partien "aus Basis lesen → in neue Basis schreiben → wieder lesen" identisch sind
  (Test auf dem PC und auf dem Gerät),
- ein erzwungener Abbruch mitten im Speichern die Basis nicht zerstört.

## Baustufe 3 – Engine
(C1, C2, C3, C4)
- `uci`-Modul, `engines`-Modul, Stockfish 19 lite als `libstockfish.so`.
- Dauer-Analyse mit 1 bis 5 Varianten; Engine-Zeilen unter dem Brett.
- Ampelpfeile (fest / relativ / absolut) mit Beschriftung; Zugqualität-Ringe;
  Variante antippen = durchspielen oder einfügen.

**Fertig, wenn:** die Analyse beim schnellen Durchblättern nie hängt oder veraltete
Pfeile zeigt, die Engine beim Schließen der App endet, und die Farben für eine Tabelle
von Testwerten mit Scid vs PC übereinstimmen.

## Baustufe 4 – Partieanalyse und Graphen
(C5, C6, C7, C8, C9, C10)
- `AnalysisService`; `[%eval]`, NAGs, Varianten eintragen; Ergebnis in die Basis speichern.
- Bewertungsgraph, Zeitgraph, Genauigkeit, Statistik nach Phasen; Stapelanalyse.

**Fertig, wenn:** für eine Lichess-Partie mit vorhandenen `[%eval]` Genauigkeit und
Fehlerzahlen mit Lichess übereinstimmen, eine Analyse von 60 Zügen bei ausgeschaltetem
Bildschirm durchläuft, und die gespeicherte Partie sich in Scid vs PC und bei Lichess
fehlerfrei öffnen lässt (Graph in Scid vs PC sichtbar).

## Baustufe 5 – Taktikaufgaben
(D1 bis D5)
**Fertig, wenn:** ein automatischer Test alle 60.161 gespeicherten Lösungen auf dem PC
durchspielt (jede muss als "gelöst" enden), 100 Aufgaben quer durch die Themen auf dem
Gerät von Hand stimmen, und Fortschritt und Wertung einen Neustart und ein App-Update
überstehen.

## Baustufe 6 – Bearbeiten und Spielen
(A5, A6, A7, C11, C12, C13)
Kommentar-/NAG-Editor, Pfeile zeichnen, Stellung aufbauen; Engine-Einstellungen, Texel,
CuckooChess; gegen die Engine spielen.

## Baustufe 7 – Suchen und Eröffnungsbaum
(A8, B5, B6, B7)
Kopfsuche, Stellungssuche, Eröffnungsbaum, ECO.
**Fertig, wenn:** Baumzahlen für 20 Stellungen in einer Basis mit mindestens 1 Mio.
Partien mit Scid vs PC übereinstimmen und der Baum auf dem Moto G30 in unter 3 Sekunden
erscheint (zweiter Aufruf aus dem Cache sofort).

## Baustufe 8 – Online
(E1 bis E4)
Lichess-Partien laden, Cloud-Eröffnungen, Endspieldatenbank, TWIC. Ab hier hat die App
die Internet-Berechtigung.

## Baustufe 9 – Feinschliff
(A9, A10, B8, C14, C15)
Figurensätze, Töne, Basis aufräumen, volle Stockfish-Variante, Buch. Deutsch/Englisch
vollständig, Symbol, README, Bildschirmfotos.
Erst auf deinen ausdrücklichen Wunsch: GitHub-Repository, signierte APK, F-Droid.

## Was sich gut an Opus abgeben lässt
Schwierig und deshalb bei Fable: JNI-Schicht und CMake für den Scid-Kern (Stufe 1),
si4 schreiben (Stufe 2), Engine-Bau, Prozessstart und `EngineSession` (Stufe 3),
Suchschleife für den Eröffnungsbaum (Stufe 7).

Gut abzugeben (klare Vorlage, auf dem PC testbar):
- PGN-Tokenizer und -Schreiber nach ARCHITEKTUR.md 5 (Stufe 2)
- Übertragung von `gameAccuracy`, `drop2tl`, `eval2tlcolor`, Statistik nach Kotlin samt
  Tests (Stufe 3/4)
- Compose-Bildschirme: Dateibrowser, Partieliste, Suche, Einstellungen, Themenwahl
- Bewertungs- und Zeitgraph als Compose-Canvas (Stufe 4)
- Aufgaben-Ablauf nach `tactics.tcl` (Stufe 5)
- Editoren, Stellung aufbauen, Spiel gegen die Engine (Stufe 6)
- Online-Abfragen (Stufe 8), Texte Deutsch/Englisch, Symbol, README (Stufe 9)
