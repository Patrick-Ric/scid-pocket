# PLAN – Baustufen

Stand: 2026-11-14, dritte Fassung (zehn Baustufen, passend zur dritten Fassung des Katalogs). Geplant ist der volle Zielumfang (FUNKTIONSKATALOG.md,
Nummern in Klammern). Gebaut wird in Baustufen: Nach jeder Stufe läuft die App auf dem
Moto G30 (adb `ZT3226NHSC`) und die Stufe ist geprüft. "Fertig, wenn" ist die Abnahme.

## Baustufe 0 – Werkzeug
- NDK installieren (`sdkmanager`), CMake des Rechners verwenden (E21).
- Git-Repository in `schach-android/` anlegen (lokal, kein Push). `ref/` und
  `engines/src/` in `.gitignore`.
- Frischer `svn export` der Kerndateien von Scid vs PC (r3775 oder neuer).

## Baustufe 1 – Gerüst, Brett, .si4 lesen (= Meilenstein 1 aus dem Auftrag)  – FERTIG, auf dem Moto G30 geprüft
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

## Baustufe 2 – Partien vollständig, .si4 schreiben, PGN  (Katalog-Gruppen 1 und 2)
Stand: Datenbankschicht fürs Schreiben ist fertig und am PC geprüft (siehe STAND.md).
- Brett: Figuren ziehen, Animation, Umwandlungsauswahl, Materialunterschied, Autoplay.
- Zugliste: Varianten ein-/ausklappen, Figurensymbole; Züge eingeben, Varianten anlegen.
- PGN-Leser/-Schreiber mit `[%eval] [%clk] [%emt] [%cal] [%csl]`; Pfeile/Markierungen aus Kommentaren.
- Speichern (ersetzen / neu), neue Basis, Schreibschutz, Markierungen, Warnung bei Änderungen.
- PGN-Datei öffnen (Umwandlung in si4), Zwischenablage, „Teilen" annehmen und abgeben.
- Zuletzt geöffnet, Lesezeichen, Sprung zu Partie-/Zugnummer, zufällige Partie.

**Fertig, wenn:** 50 echte Lichess-Partien den Rundlauf „lesen → schreiben → lesen" bestehen;
eine auf dem Handy gespeicherte und eine ersetzte Partie sich in Scid vs PC fehlerfrei öffnen;
ein Abbruch mitten im Speichern die Basis nicht zerstört (am PC schon bestanden).

## Baustufe 3 – Engine  (Gruppe 6, erster Teil)
Stockfish 19 lite als `libstockfish.so`; Dauer-Analyse mit 1–5 Varianten; Bewertungsbalken;
Ampelpfeile mit Beschriftung; Zugqualität-Ringe; Variante antippen; Engine sperren; Drohung.
**Fertig, wenn:** die Analyse beim schnellen Blättern nie hängt oder veraltete Pfeile zeigt, die
Engine mit der App endet, und die Farben für Testwerte mit Scid vs PC übereinstimmen.

## Baustufe 4 – Partieanalyse und Graphen  (Gruppe 6, zweiter Teil)
`AnalysisService`; Bewertungen, NAGs, Varianten eintragen (Optionen wie in Scids Annotate);
Bewertungsgraph, Zeitgraph, Genauigkeit, Statistik nach Phasen; Stapelanalyse.
**Fertig, wenn:** Genauigkeit und Fehlerzahlen für eine Lichess-Partie mit Lichess
übereinstimmen, 60 Züge bei ausgeschaltetem Bildschirm durchlaufen, und die gespeicherte
Partie sich in Scid vs PC und bei Lichess öffnen lässt.

## Baustufe 5 – Aufgaben und Training  (Gruppe 7, erster Teil)
Lichess-Aufgaben mit Themen, Wertung, Verlauf, Übersicht; Serie und Sturm; Zusatzpakete;
alte Mattaufgaben; „Finde den besten Zug"; „Lerne aus deinen Fehlern"; Koordinaten-Training.
**Fertig, wenn:** ein Test am PC alle 60.161 Lösungen durchspielt, 100 Aufgaben auf dem Gerät
von Hand stimmen, und Fortschritt/Wertung Neustart und App-Update überstehen.

## Baustufe 6 – Bearbeiten und Spielen  (Gruppen 2 und 7, Rest von 6)
Varianten bearbeiten, Rückgängig, Kommentar-/NAG-Editor, Pfeile zeichnen, Entfernen (Strip),
Stellung aufbauen, Kopfdaten; Engine-Verwaltung, Texel, CuckooChess, zweite Engine;
gegen die Engine spielen, zu zweit am Gerät, Schachuhr.

## Baustufe 7 – Suchen, Filter, Baum  (Gruppen 3 und 4, erster Teil)
Filter (`filter.cpp`), Kopfsuche, Stellungssuche, Sortieren, Schnellsuche; Eröffnungsbaum mit
besten Partien, Elo-Bändern und Zwischenspeicher; ECO; Neuerung; Datenbank-Umschalter,
Zwischenablage-Basis, Filter als PGN.
**Fertig, wenn:** Suchergebnisse (Anzahl) für 20 Suchen und Baumzahlen für 20 Stellungen in
einer Basis mit über 1 Mio. Partien mit Scid vs PC übereinstimmen und der Baum auf dem
Moto G30 in unter 3 Sekunden erscheint.

## Baustufe 8 – Auswertungen und Pflege  (Gruppen 4 Rest, 5, 8)
Spielersuche, Spielerinfo, Wertungsgraph, Turniersuche, Kreuztabelle (`crosstab.cpp`),
Eröffnungsbericht (`optable.cpp`), Filter-Statistik, ECO-Browser und -Klassifizierung, Buch,
Eröffnungstrainer, Material- und Zugfolgensuche; Kompaktieren, Doppelte, Sortieren,
Namen bearbeiten, Beschreibung/Typ, Markierungen im Stapel.
**Fertig, wenn:** Kreuztabellen von 10 Turnieren und Spielerinfos von 10 Spielern mit
Scid vs PC übereinstimmen; eine auf dem Handy kompaktierte Basis sich am PC öffnet.

## Baustufe 9 – Online  (Gruppe 9, Cloud aus 4)
Partien von Lichess und chess.com, Übertragungen, Studien, TWIC, Cloud-Eröffnungen,
Cloud-Bewertung, Endspieltabellen. Ab hier hat die App die Internet-Berechtigung.

## Baustufe 10 – Feinschliff  (Gruppe 10 und Reste)
Brett- und Figurensätze, Töne, Vibration, Zugansage, Querformat/Tablet, Bild-/GIF-/HTML-/EPD-
Ausgabe, Spielerfotos, Rechtschreibprüfung, Reparieren, Filter-Grafiken, Figurenverfolgung,
Variantenberechnung, Spielerbericht, volle Stockfish-Variante. Deutsch/Englisch vollständig,
Symbol, README, Bildschirmfotos.
Erst auf deinen ausdrücklichen Wunsch: GitHub-Repository, signierte APK, F-Droid.

## Was sich gut an Opus abgeben lässt
Schwierig und deshalb bei Fable: JNI-Schicht und CMake für den Scid-Kern (Stufe 1),
si4 schreiben (Stufe 2, erledigt), Engine-Bau, Prozessstart und `EngineSession` (Stufe 3),
Filter/Suchen/Eröffnungsbaum in `scid_api.cpp` (Stufe 7), Einbau von `crosstab.cpp`/`optable.cpp` (Stufe 8).

Gut abzugeben (klare Vorlage, auf dem PC testbar):
- PGN-Tokenizer und -Schreiber nach ARCHITEKTUR.md 5 (Stufe 2)
- Übertragung von `gameAccuracy`, `drop2tl`, `eval2tlcolor`, Statistik nach Kotlin samt
  Tests (Stufe 3/4)
- Compose-Bildschirme: Dateibrowser, Partieliste, Suche, Einstellungen, Themenwahl
- Bewertungs- und Zeitgraph als Compose-Canvas (Stufe 4)
- Aufgaben-Ablauf nach `tactics.tcl` (Stufe 5)
- Editoren, Stellung aufbauen, Spiel gegen die Engine (Stufe 6)
- Online-Abfragen (Stufe 8), Texte Deutsch/Englisch, Symbol, README (Stufe 9)
