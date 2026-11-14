# FUNKTIONSKATALOG – Zielumfang von Scid Pocket

Stand: 2026-11-14, zweite Fassung. Patricks Vorgabe vom 14.11.: **Es wird direkt die
Endversion geplant**, nicht eine kleine V1. Die Funktionen werden danach einzeln fertig
gemacht. Dieser Katalog ist deshalb EINE Zielliste mit Baustufen (Reihenfolge), keine
Einteilung in V1/V2. Belegstellen zur Herkunft stehen in ANALYSE.md.

**Herkunft:** SVP = Scid vs PC, SOTG = Scid on the go, DF = DroidFish, neu = eigene Entwicklung
**Eignung:** wie gut die Funktion auf ein Handy passt (kleiner Bildschirm, Finger, Akku,
unterwegs). +++ = Kern der App, ++ = klarer Gewinn, + = nützlich
**Aufwand:** S = klein (bis etwa 300 Zeilen), M = mittel (300 bis 1500), L = groß oder heikel
**Art:** direkt = Code unverändert, Vorlage = Code lesen und in Kotlin neu schreiben,
Idee = nur das Verhalten nachbauen
**Stufe:** Baustufe aus PLAN.md (1 = zuerst)

## A. Brett und Partie

| # | Funktion | Herkunft | Eignung | Aufwand | Art | Stufe |
|---|---|---|---|---|---|---|
| A1 | Brett: Tippen und Ziehen, drehen, letzter Zug markiert, Koordinaten | DF (`ChessBoard.java`) | +++ | M | Idee (neu in Compose) | 1 |
| A2 | Regeln, Zuggenerator, FEN, SAN | DF (`gamelogic/Position, MoveGen, TextIO`) | +++ | S | direkt (Java) | 1 |
| A3 | Partiebaum: Varianten, Kommentare, NAGs; Zugliste zum Antippen | DF (`GameTree.java`) | +++ | M | Vorlage | 2 |
| A4 | PGN lesen/schreiben mit `[%eval] [%clk] [%emt] [%cal] [%csl]`; Pfeile und Feldmarkierungen aus Kommentaren anzeigen | neu; Anzeige wie SVP (`board.tcl:1710`) | +++ | M | neu | 2 |
| A5 | Bearbeiten: Kommentar, NAG, Variante hochstufen/löschen, Kopfdaten | SVP (`comment.tcl`), DF | ++ | M | Vorlage | 6 |
| A6 | Pfeile und Feldmarkierungen selbst zeichnen (langes Drücken) | SVP (`board.tcl`), Lichess | ++ | S | Idee | 6 |
| A7 | Stellung aufbauen, FEN einfügen | DF (`EditBoard.java`) | ++ | M | Vorlage | 6 |
| A8 | Eröffnungsname (ECO) unter dem Brett | SVP (`scid.eco`) | ++ | S | Daten direkt | 7 |
| A9 | Figurensätze, Brettfarben, helle/dunkle Darstellung | DF (`assets/pieces/*.zip`) | + | S | Dateien direkt | 9 |
| A10 | Zugtöne (Zug, Schlagen, Schach) | SVP (`sounds/`) | + | S | Idee | 9 |

## B. Datenbank (si4)

| # | Funktion | Herkunft | Eignung | Aufwand | Art | Stufe |
|---|---|---|---|---|---|---|
| B1 | **.si4 lesen**: Partieliste, Partie laden; mehrere Basen offen | SVP-Kern, SOTG (`jniscid.cpp`) | +++ | L | Kern direkt, JNI nach Vorlage | 1 |
| B2 | **Zugriff auf alle Dateien** mit eigenem Dateibrowser; Basen an jedem Ort direkt öffnen | neu | +++ | S | neu | 1 |
| B3 | **.si4 schreiben**: Partie speichern/ersetzen, neue Basis anlegen, Markierungen (Favorit, gelöscht) | SVP-Kern, SOTG (`saveGame`, `create`, `setFavorite`) | +++ | L | Vorlage | 2 |
| B4 | PGN-Datei öffnen (Umwandlung in si4), PGN aus Zwischenablage/Teilen, Filter als PGN ausgeben | SOTG (`importPgn`, `exportFilter`) | +++ | M | Vorlage | 2 |
| B5 | Kopfsuche: Spieler, Turnier, Jahr, Elo, Ergebnis, ECO; Namensvorschläge | SOTG (`searchHeader`, `getMatchingNames`) | +++ | M | Vorlage | 7 |
| B6 | Stellungssuche (aktuelle Stellung in der Basis) | SOTG (`searchBoard`) | ++ | M | Vorlage | 7 |
| B7 | **Eröffnungsbaum**: Züge mit Häufigkeit, Erfolg, Elo-Schnitt aus der offenen Basis | SVP (`tree.cpp`, `filter.cpp` sind Tcl-frei; Suchschleife aus `tkscid.cpp` neu) | +++ | L | Vorlage | 7 |
| B8 | Basis aufräumen (gelöschte Partien entfernen = Kompaktieren) | SVP-Kern | + | M | Vorlage | 9 |

## C. Engine und Analyse

| # | Funktion | Herkunft | Eignung | Aufwand | Art | Stufe |
|---|---|---|---|---|---|---|
| C1 | **Stockfish 19 lite eingebaut**, Dauer-Analyse, 1 bis 5 Varianten | DF (`UCIEngineBase`), SOTG (`nativeLibraryDir`) | +++ | L | Vorlage | 3 |
| C2 | **Engine-Pfeile mit Ampelfarben** (fest / relativ / absolut), abschaltbar; Beschriftung Rang/Differenz/Bewertung | SVP (`analysis.tcl:3749-3795`, `board.tcl:3441`) | +++ | S | Vorlage | 3 |
| C3 | **Zugqualität**: farbige Ringe auf den Zielfeldern der angetippten Figur | dein Patch `movequality` | +++ | S | Vorlage | 3 |
| C4 | Engine-Variante antippen: auf dem Brett durchspielen, als Variante einfügen | deine Patches `pvclick`, `pvplay` | ++ | S | Idee | 3 |
| C5 | **Automatische Partieanalyse**: `[%eval]` je Zug, NAGs, bessere Variante bei Fehlern; läuft im Hintergrund weiter | SVP (`analysis.tcl` Annotate) | +++ | L | Vorlage | 4 |
| C6 | **Bewertungsgraph**, antippen springt zum Zug | SVP (`graphs.tcl`, `utils/graph.tcl`) | +++ | M | Vorlage | 4 |
| C7 | **Genauigkeit** wie Lichess, Tags `WhiteAccuracy`/`BlackAccuracy` | SVP (`gameAccuracy`, dein Patch `accuracy`) | +++ | S | Vorlage | 4 |
| C8 | Partiestatistik: Ungenauigkeiten/Fehler/Patzer, mittlerer Bauernverlust, nach Phasen | dein Patch `accstats/scid-gamestats-r3716.patch` | ++ | S | Vorlage | 4 |
| C9 | Zeitgraph aus `[%clk]`/`[%emt]`, auch zusammen mit dem Bewertungsgraph | SVP (`graphs.tcl:568-624`), dein Patch `timegraph` | ++ | S | Vorlage | 4 |
| C10 | Stapelanalyse: alle Partien eines Filters nacheinander | SVP (Batch-Annotate) | ++ | M | Idee | 4 |
| C11 | Engine-Einstellungen: Threads, Hash, alle UCI-Optionen | DF (`UCIOptions.java`, `EditOptions.java`) | ++ | M | Vorlage | 6 |
| C12 | Weitere Engines: Texel (nativ), CuckooChess (Java) | Texel-Repository, DF (`CuckooChessEngine`) | ++ | M | direkt | 6 |
| C13 | Gegen die Engine spielen: Spielstärke einstellbar, Uhr, Zugrücknahme | DF (`DroidChessController`, `TimeControl`) | ++ | M | Vorlage | 6 |
| C14 | Stockfish 19 mit vollem Netz als zweite Bauvariante | Stockfish | + | S | direkt | 9 |
| C15 | Eröffnungsbuch (Polyglot .bin) für das Spiel gegen die Engine | DF (`PolyglotBook.java`), SVP (`books/`) | + | S | direkt | 9 |

## D. Taktikaufgaben

| # | Funktion | Herkunft | Eignung | Aufwand | Art | Stufe |
|---|---|---|---|---|---|---|
| D1 | **60.161 Lichess-Aufgaben** eingebaut: 73 Themen (Mehrfachwahl), Schwierigkeit Leichter/Normal/Schwerer nach eigener Wertung | SVP (`tactics.tcl`), Basis `lichess.s?4` | +++ | M | Daten direkt, Ablauf als Vorlage | 5 |
| D2 | Fortschritt, eigene Wertung, Verlauf (antippen = Aufgabe erneut) | SVP (`tactics.tcl`), deine Notizen | +++ | S | Vorlage | 5 |
| D3 | Hinweis-Knopf, Lösung zeigen, Fehlversuche gezielt wiederholen | deine Ideenliste `tactics/STAND.md` | ++ | S | Idee | 5 |
| D4 | Zusatzpaket (549.481 Aufgaben) und volle Lichess-Datei als Datei laden | deine Pakete `lichess-plus`, `lichess-all` | ++ | S | Daten direkt | 5 |
| D5 | Aufgabe mit der Engine nachprüfen ("warum geht mein Zug nicht?") | neu | ++ | S | neu | 5 |

## E. Online (jede Funktion nur auf Knopfdruck, die App bleibt ohne Netz voll nutzbar)

| # | Funktion | Herkunft | Eignung | Aufwand | Art | Stufe |
|---|---|---|---|---|---|---|
| E1 | **Eigene Lichess-Partien laden** (Benutzername, mit Analyse und Uhr) und in eine Basis speichern | neu (öffentliche Lichess-Schnittstelle) | +++ | M | neu | 8 |
| E2 | **Cloud-Eröffnungen**: Lichess-Explorer (Meister / Lichess) und chessdb.cn zur aktuellen Stellung | SVP (`cloud.tcl`), dein Patch `clouddb` | +++ | M | Vorlage | 8 |
| E3 | Endspieldatenbank online (bis 7 Steine) | neu (Lichess-Tablebase) | ++ | S | neu | 8 |
| E4 | TWIC-Download (wöchentliche Partien) | SOTG (`twic/`) | + | M | Vorlage | 8 |

## Zurückgestellt (nicht geplant, aber die Architektur verbaut nichts)

| Funktion | Herkunft | Warum nicht jetzt |
|---|---|---|
| Elo-Bänder im Baum | dein Patch `elobands` | erst nach B7, dann kleine Ergänzung |
| Spielerinfo, Kreuztabelle, Wertungsverlauf | SVP (`pinfo.tcl`, `crosstab.cpp`) | viel Tabelle für kleinen Bildschirm |
| Material- und Mustersuche | SVP | Eingabemaske auf dem Handy mühsam |
| Repertoire-/Eröffnungstrainer, Variantenberechnung üben | SVP (`reper.tcl`, `calvar.tcl`) | eigene große Baustelle |
| Lichess-Konto mit Anmeldung (Aufgaben online, Studien) | deine Notizen "Patch 2" | Anmeldung und Token-Verwaltung |
| Sprachausgabe der Züge | SVP (`sounds/`), DF (`Speech.java`) | |
| Lokale Syzygy-Dateien | DF (`cpp/rtb`) | Dateien zu groß, E3 deckt es ab |
| armeabi-v7a (32 Bit) | – | kein Testgerät |

## Nicht übernehmen
.si5 (nach Vorgabe), FICS, Fernschach, E-Mail, CQL, Engine-Turniere, Novag-/Eingabegeräte,
Rechtschreibprüfung der Namen, LaTeX-Ausgabe, CTG-/ABK-Bücher, Netzwerk-Engine, Engines
anderer Apps (unter heutigem Android unsicher), Blindmodus, Linkshändermodus.

## Was die App von den drei Vorbildern unterscheidet
- gegenüber DroidFish: echte Datenbank (si4 lesen und schreiben, Suche, Baum),
  Partieanalyse mit Graph und Genauigkeit, Aufgaben, Lichess-Kommentarbefehle
- gegenüber Scid on the go: aktueller Kern, aktuelle Engine, Analyse, Aufgaben, heutige
  Android-Technik
- gegenüber Scid vs PC: läuft auf dem Handy, Bedienung für Finger; die Funktionen aus
  deinen Patches (Ampelpfeile, Zugqualität, Genauigkeit, Statistik, Zeitgraph, Aufgaben,
  Cloud) sind von Anfang an dabei
