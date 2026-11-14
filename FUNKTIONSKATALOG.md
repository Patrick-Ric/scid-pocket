# FUNKTIONSKATALOG – Zielumfang von Scid Pocket

Stand: 2026-11-14, dritte Fassung. Anlass: Patricks Kritik, dass die zweite Fassung fast nur
seine eigenen Patches als Schwerpunkte hatte. Diese Fassung geht **Scid vs PC Menü für Menü
vollständig durch** (alle 215 Menüeinträge aus `tcl/lang/english.tcl`, Stand r3771) und nimmt
**Lichess Mobile** (`ref/lichess-mobile`, Stand 13.11.2026, GPL-3.0) und DroidFish als weitere
Quellen dazu. Ziel: das Beste aus allen Apps in einer, so viel wie gut und sinnvoll machbar.

## Wie bewertet wurde
- **Nutzen** auf dem Handy: ●●● = täglich gebraucht, ●● = klarer Gewinn, ● = nützlich für manche
- **Machbarkeit:** leicht / mittel / schwer, mit dem Grund. Entscheidend ist, wo der Code liegt:
  - *Kern direkt:* liegt in Tcl-freien C++-Dateien von Scid vs PC und kann unverändert
    mitgebaut werden. Geprüft (kein `Tcl_`, kein `tkscid.h`): `crosstab.cpp` (1394 Zeilen),
    `optable.cpp` (2335, Eröffnungsbericht), `spellchk.cpp` (1149), `pbook.cpp` (795, EPD),
    `filter.cpp` (536), `tree.cpp` (413), `engine.cpp` (2336, Scids eingebaute Engine),
    `recog.cpp` (1166), `probe.cpp` (364, Endspieltabellen).
  - *aus tkscid.cpp:* die Rechenschleife steckt in einer `sc_*`-Funktion von `tkscid.cpp`
    (18.759 Zeilen, an Tcl gebunden) und wird in `scid_api.cpp` nachgebaut. Zeilenzahl der
    Vorlage steht dabei.
  - *Tcl → Kotlin:* Logik liegt in einer Tcl-Datei und wird übertragen.
- **Stufe:** Baustufe aus PLAN.md. „–" = wird nicht gebaut (mit Grund).
- **Quelle:** SVP = Scid vs PC (Menüname in Klammern), LM = Lichess Mobile, DF = DroidFish,
  SOTG = Scid on the go, P = aus Patricks Patches (schon in SVP oder als Patch vorhanden).

Stand der Umsetzung: ✔ = fertig und auf dem Moto G30 geprüft, ◐ = Datenbankschicht fertig,
Oberfläche fehlt.

---

## 1. Datei und Datenbanken (SVP-Menü „File", Fenster „Databases", „Finder")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Datenbank öffnen (.si4), mehrere gleichzeitig | SVP (Open, Switch to Base) | ●●● | ✔ | 1 |
| Dateibrowser mit „Zugriff auf alle Dateien" | SVP (Finder) | ●●● | ✔ | 1 |
| Neue Datenbank anlegen | SVP (New) | ●●● | ◐ leicht | 2 |
| Schreibschutz je Basis | SVP (Read-Only) | ●● | leicht | 2 |
| Zuletzt geöffnete Basen, Lesezeichen auf Partien | SVP (Bookmarks, Recent) | ●●● | leicht | 2 |
| Datenbank-Umschalter (offene Basen als Karten, Partien zwischen Basen kopieren) | SVP (Databases-Fenster) | ●● | mittel | 7 |
| Zwischenablage-Basis (Partien sammeln, einfügen) | SVP (Clipbase) | ●● | mittel; im Kern als Speicher-Basis vorhanden | 7 |
| PGN-Datei öffnen/importieren | SVP (Import PGN File), SOTG | ●●● | mittel; Parser im Kern | 2 |
| PGN-Text einfügen, „Teilen" aus anderen Apps annehmen | SVP (Import PGN Text, Paste PGN), LM | ●●● | leicht | 2 |
| Partie als PGN speichern/teilen | SVP (Save PGN, Export Game to PGN), LM | ●●● | leicht | 2 |
| Filter als PGN ausgeben | SVP (Export Filter to PGN) | ●●● | leicht | 7 |
| Filter als EPD/FEN, Partieliste als Text | SVP (Export … EPD, Gamelist to Text) | ● | leicht | 10 |
| Partie als HTML ausgeben | SVP (Export … HTML) | ● | mittel | 10 |
| Partie als animiertes GIF / Brettbild teilen | LM (`game/gif_export`), SVP (Board Screenshot) | ●● | mittel | 10 |
| Basis als Baum-Referenz öffnen | SVP (Open Base as Tree) | ●● | leicht, sobald der Baum da ist | 7 |
| LaTeX-Ausgabe | SVP | – | auf dem Handy ohne Nutzen | – |

## 2. Partie ansehen und bearbeiten (Menüs „Edit", „Game", Fenster „PGN", „Comment Editor")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Brett: tippen, **ziehen**, Animation, drehen, Koordinaten, letzter Zug, Zugpunkte, Schach-Markierung | LM/Maia (chessground), SVP | ●●● | ✔ (ziehen und Animation fehlen noch) | 1–2 |
| Zugliste mit Varianten, Kommentaren, NAGs; antippen springt | SVP (PGN Window), LM (`analysis/tree_view`) | ●●● | ✔ (Grundform) | 1–2 |
| Varianten ein-/ausklappen, eingerückte Darstellung | LM (`tree_view`), SVP (PGN-Optionen) | ●● | mittel | 2 |
| Variante hinzufügen, löschen, hochstufen, zur Hauptvariante machen | SVP (Add/Delete/First/Promote Variation) | ●●● | leicht | 6 |
| Rückgängig / Wiederholen | SVP (Undo, Redo) | ●●● | leicht (Baum-Schnappschüsse) | 6 |
| Kommentar-Editor, NAG-Auswahl, Kommentar löschen | SVP (Comment Editor) | ●●● | mittel | 6 |
| Pfeile und Feldmarkierungen zeichnen (in Kommentar gespeichert) | SVP (Comment Editor), LM (Shapes) | ●● | leicht | 6 |
| Kommentare/Varianten/Züge ab Anfang/bis Ende entfernen | SVP (Strip) | ●● | leicht | 6 |
| Variante ausprobieren, ohne die Partie zu ändern | SVP (Try Variation) | ●● | leicht | 6 |
| Stellung aufbauen, FEN kopieren/einfügen | SVP (Setup Board, Copy/Paste FEN), LM (`board_editor`) | ●●● | mittel | 6 |
| Kopfdaten bearbeiten (Namen, Turnier, Elo, Datum, Zusatz-Tags) | SVP (Set Game Information) | ●●● | leicht | 6 |
| Partie speichern: ersetzen / als neue hinzufügen | SVP (Replace Game, Add Game) | ●●● | ◐ | 2 |
| Partie als gelöscht markieren, weitere Markierungen (Favorit, Taktik, …) | SVP (Delete Game, Flags) | ●●● | ◐ | 2 |
| Erste/vorige/nächste/letzte/zufällige Partie, Partienummer, Zugnummer anspringen | SVP (Load First … Goto Move Number) | ●●● | leicht (vor/zurück ✔) | 2 |
| Partie neu laden (Änderungen verwerfen), Warnung bei ungespeicherten Änderungen | SVP (Reload Game) | ●●● | leicht | 2 |
| Automatisches Abspielen | SVP (Autoplay) | ●● | leicht | 2 |
| Materialunterschied neben dem Brett | LM (`widgets/material_diff`), SVP (Game Info) | ●● | leicht | 2 |
| Spielerfotos, Flaggen im Partiekopf | SVP (Game Info, `flags.tcl`) | ● | mittel (Fotodateien groß) | 10 |
| Eröffnungsname (ECO) anzeigen, „Eröffnung bestimmen" | SVP (Identify Opening, `scid.eco`), LM (`lichess_openings.tsv`) | ●●● | leicht; `sc_eco_game` 41 Zeilen | 7 |
| Neuerung finden (erster Zug, der in der Basis nicht vorkam) | SVP (Find Novelty) | ●● | mittel; `sc_game_novelty` 181 Zeilen | 7 |
| Partie in kleinem Vorschau-Brett durchblättern (aus Listen heraus) | SVP (Browse Game), LM (`board_preview`) | ●● | leicht | 7 |
| Mehrere Bretter nebeneinander | SVP | – | zu klein auf dem Handy | – |

## 3. Suchen und Filter (Menü „Search", Fenster „Game List", „Statistics")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Partieliste über Millionen Partien, seitenweise | SVP (Game List) | ●●● | ✔ | 1 |
| Liste sortieren (Datum, Elo, Name, …), Spalten wählen | SVP (Game List) | ●●● | mittel; `sc_base_sort` 82 Zeilen + Kern | 7 |
| Schnellsuche in der Liste (Spielername tippen) | SVP (Game List Suchfeld) | ●●● | leicht | 7 |
| Kopfsuche: Spieler, Turnier, Ort, Datum, Elo, Ergebnis, ECO, Länge, Markierungen | SVP (General), SOTG | ●●● | mittel; `sc_search_header` 740 Zeilen | 7 |
| Stellungssuche (genau, Bauern, Linien, Material) | SVP (Current Board), SOTG | ●●● | mittel; `sc_search_board` 248 Zeilen | 7 |
| Material-/Mustersuche | SVP (Material/Pattern) | ●● | schwer (Eingabemaske), `sc_search_material` 386 Zeilen; mit Vorlagen („Turmendspiel", „Läuferpaar") machbar | 8 |
| Zugfolgen-Suche | SVP (Moves) | ● | mittel; 132 Zeilen | 8 |
| Filter: zurücksetzen, umkehren, UND/ODER mit vorigem Filter | SVP (Reset/Negate Filter) | ●●● | leicht (`filter.cpp` Kern direkt) | 7 |
| Filter-Statistik (Ergebnisse, nach Jahr und Elo) | SVP (Statistics Window) | ●● | leicht; `sc_filter_stats` 81 Zeilen | 8 |
| Filter-Grafiken (Häufigkeit über Zeit/Elo) | SVP (Rel./Abs. Filter Graph) | ● | mittel | 10 |
| Suche als Vorlage speichern | SVP (Load Search File) | ● | leicht | 10 |

## 4. Eröffnungsbaum, Bücher, Endspiele (Fenster „Tree", „Book", „Tablebase", „ECO Browser", „Cloud")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| **Eröffnungsbaum** aus der Basis: Züge mit Anzahl, Erfolg, Elo-Schnitt, Jahr | SVP (Tree Window) | ●●● | schwer; `sc_tree_search` 569 Zeilen, `tree.cpp`/`filter.cpp` Kern direkt | 7 |
| Baum: beste Partien zur Stellung | SVP (Best Games) | ●●● | mittel; `sc_tree_best` 173 Zeilen | 7 |
| Baum mit Elo-Bändern | P (`elobands`) | ●● | leicht nach dem Baum | 7 |
| Baum-Zwischenspeicher (zweiter Aufruf sofort) | SVP (Tree Cache) | ●● | Kern direkt | 7 |
| **Cloud-Eröffnungen** (Lichess Meister/Lichess-Spieler, chessdb.cn) | SVP (Cloud Database), P, LM (`explorer`) | ●●● | mittel | 9 |
| Eröffnungsbuch (Polyglot) ansehen | SVP (Book Window), DF | ●● | leicht | 8 |
| ECO-Browser (alle Codes mit Häufigkeit in der Basis) | SVP (ECO Browser) | ●● | mittel; `sc_eco_summary` 60 Zeilen | 8 |
| ECO-Klassifizierung der ganzen Basis | SVP (ECO-Classify Games) | ●● | mittel | 8 |
| Endspieltabellen online (bis 7 Steine) | LM (`explorer/tablebase_view`) | ●●● | leicht | 9 |
| Endspieltabellen lokal (Syzygy) | SVP (Tablebase Window), DF | ● | mittel (`probe.cpp` Kern direkt), aber Dateien riesig | – vorerst |
| Eröffnungsbericht (Statistik, Pläne, typische Partien zu einer Stellung) | SVP (Opening Report) | ●● | mittel; `optable.cpp` Kern direkt, Ausgabe neu gestalten | 8 |
| Figurenverfolgung (wo landet eine Figur?) | SVP (Piece Tracker) | ● | mittel; `sc_base_piecetrack` 190 Zeilen | 10 |
| Buch bearbeiten | SVP (Book tuning) | – | Nischenfunktion | – |

## 5. Spieler, Turniere, Auswertungen (Fenster „Player Finder", „Tournaments", „Crosstable"; „Player Information/Report/Ratings")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Spielersuche (Liste aller Spieler mit Partienzahl, Elo) | SVP (Player Finder) | ●●● | mittel; `sc_name_plist` 164 Zeilen | 8 |
| Spielerinfo: Bilanz, Eröffnungen mit Weiß/Schwarz, Gegner, Elo-Verlauf | SVP (Player Information) | ●●● | mittel; `sc_name_info` 638 Zeilen | 8 |
| Wertungsverlauf als Graph | SVP (Player Ratings) | ●● | leicht; `sc_name_ratings` 131 Zeilen, Graph-Komponente vorhanden | 8 |
| Turniersuche | SVP (Tournaments) | ●● | mittel; `sc_base_tournaments` 234 Zeilen | 8 |
| **Kreuztabelle** (Rundenturnier, Schweizer System, K.-o.) | SVP (Crosstable) | ●●● | mittel; `crosstab.cpp` Kern direkt | 8 |
| Spielerbericht | SVP (Player Report) | ● | mittel; baut auf `optable.cpp` | 10 |
| Eigene Spielernamen (Brett dreht sich automatisch) | SVP (My Player Names) | ●● | leicht | 6 |

## 6. Engine und Analyse (Menü „Tools → Analysis Engines", „Score Graph")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Stockfish 19 lite eingebaut, Dauer-Analyse, 1–5 Varianten | SVP (Analysis), DF, LM (`engine_lines`) | ●●● | schwer (Bau, Prozess), Vorlagen vorhanden | 3 |
| Bewertungsbalken neben dem Brett | LM (`engine/engine_gauge`), SVP (Score Bar) | ●●● | leicht | 3 |
| Engine-Pfeile mit Ampelfarben und Beschriftung | SVP, P | ●●● | leicht | 3 |
| Zugqualität: Ringe auf Zielfeldern | P (`movequality`) | ●● | leicht | 3 |
| Engine-Variante antippen: durchspielen, als Variante oder Zug einfügen | SVP (Add Move/Variation), P (`pvclick`), LM | ●●● | leicht | 3 |
| Engine sperren auf eine Stellung, Drohung zeigen (Nullzug) | SVP (Lock, Show Threat) | ●● | leicht | 3 |
| Zweite Engine parallel | SVP (Start engine 2) | ● | leicht nach der ersten | 6 |
| Engine-Verwaltung: Threads, Hash, alle UCI-Optionen | SVP (Configure), DF | ●● | mittel | 6 |
| Weitere Engines: Texel, CuckooChess, Scids eigene Engine (`engine.cpp`) | Texel, DF, SVP (Scidlet) | ●● | mittel | 6 |
| **Automatische Partieanalyse** (Bewertungen, NAGs, bessere Varianten; nur Weiß/Schwarz/beide; Schwelle wählbar) | SVP (Annotate) | ●●● | schwer; Tcl → Kotlin | 4 |
| Stapelanalyse über den Filter | SVP (Batch-Annotate) | ●● | mittel | 4 |
| Eröffnungszüge überspringen (Buch/ECO), Taktik markieren | SVP (Annotate-Optionen) | ●● | leicht | 4 |
| **Bewertungsgraph** | SVP (Score Graph), LM (`acpl_chart`) | ●●● | mittel | 4 |
| Zeitgraph | SVP, P | ●● | leicht | 4 |
| Genauigkeit, Fehlerzählung, mittlerer Bauernverlust, nach Phasen | SVP, P, LM (`game_summary_table`) | ●●● | leicht | 4 |
| „Lerne aus deinen Fehlern": Fehlerstellen der Partie als Aufgaben nachspielen | LM (`analysis/retro_screen`) | ●●● | mittel | 5 |
| Engine-Turnier | SVP (Computer Tournament) | – | Akku, Hitze; nicht fürs Handy | – |

## 7. Training und Spielen (Menü „Play", „Tools → Training")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| **Taktikaufgaben**: 60.161 Lichess-Aufgaben, 73 Themen, Wertung, Verlauf | SVP (Puzzles), P, LM (`puzzle_screen`, `puzzle_themes_screen`) | ●●● | mittel | 5 |
| Aufgaben nach Eröffnung | LM (`puzzle/opening_screen`) | ●● | mittel (Daten: Lichess-CSV hat Eröffnungs-Tags) | 5 |
| Aufgaben-Serie (immer schwerer bis zum ersten Fehler) | LM (`streak_screen`) | ●●● | leicht | 5 |
| Aufgaben-Sturm (möglichst viele in 3 Minuten) | LM (`storm_screen`) | ●● | leicht | 5 |
| Aufgaben-Übersicht: Stärken/Schwächen nach Thema | LM (`dashboard_screen`), SVP-Patch (Statistik) | ●● | leicht | 5 |
| Alte Scid-Mattaufgaben (29.109, Prüfung mit Engine) | SVP (`bases/matein*`) | ● | leicht nach Stufe 3; als Zusatzpaket | 5 |
| Zusatzpakete (549.481 / alle 6,2 Mio. Aufgaben) | P | ●● | leicht | 5 |
| „Finde den besten Zug" aus eigenen Basen (Markierung T) | SVP (Find Best Move) | ●● | leicht | 5 |
| Variantenberechnung üben (Stoyko) | SVP (Calculation of Variations) | ● | mittel | 10 |
| **Eröffnungstrainer** (Repertoire-Basis abfragen) | SVP (Opening Trainer) | ●●● | mittel; Tcl → Kotlin (Fundstelle in den Tcl-Dateien noch nicht gesucht) | 8 |
| Koordinaten-Training | LM (`coordinate_training`) | ●● | leicht | 5 |
| Gegen die Engine spielen: Stärke/Elo, Uhr, Eröffnung vorgeben, Zugrücknahme | SVP (Computer – UCI Engine), DF, LM (`offline_computer`) | ●●● | mittel | 6 |
| Zu zweit an einem Gerät, mit Uhr | LM (`over_the_board`) | ●● | leicht | 6 |
| Schachuhr (nur Uhr, für Partien am Brett) | LM (`clock/clock_tool_screen`) | ●● | leicht | 6 |
| Gespielte Partie automatisch in eine Basis speichern | SVP (Serious Game) | ●● | leicht | 6 |
| Spielen auf FICS | SVP | – | veralteter Dienst | – |
| Online spielen bei Lichess | LM | – | dafür gibt es Lichess Mobile; Anmeldung, Server-Regeln | – |
| Fernschach, E-Mail-Schach | SVP | – | Nische | – |

## 8. Datenbank-Pflege (Menü „Tools → Maintenance")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Kompaktieren (gelöschte Partien und unbenutzte Namen entfernen) | SVP (Compact Database) | ●● | mittel; `sc_compact_games` 167 Zeilen | 8 |
| Doppelte Partien finden | SVP (Delete Twin Games) | ●● | mittel; `sc_base_duplicates` 251 Zeilen | 8 |
| Basis sortieren | SVP (Sort Database) | ●● | mittel | 8 |
| Namen bearbeiten (alle Vorkommen umbenennen) | SVP (Name Editor) | ●● | mittel | 8 |
| Namen prüfen und Elo ergänzen mit Rechtschreibdatei | SVP (Spellcheck) | ● | mittel; `spellchk.cpp` Kern direkt, Datei `spelling.ssp` 30 MB | 10 |
| Basis reparieren | SVP (Repair base) | ● | mittel | 10 |
| Beschreibung, Basistyp (Symbol), Autoload-Partie | SVP (Maintenance Window) | ●● | leicht | 8 |
| Markierungen im Stapel setzen (alle Filterpartien) | SVP (Maintenance Window) | ●● | leicht | 8 |
| Zusatz-Tags entfernen | SVP (Extra Tags) | ● | leicht | 10 |

## 9. Online (jede Funktion nur auf Knopfdruck; die App bleibt ohne Netz voll nutzbar)

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Eigene Partien von Lichess laden (Benutzername), in Basis speichern | LM, Lichess-Schnittstelle | ●●● | mittel | 9 |
| Eigene Partien von chess.com laden | öffentliche Schnittstelle | ●●● | mittel | 9 |
| Live-Übertragungen (Turniere) ansehen und als PGN in eine Basis holen | LM (`broadcast`) | ●●● | mittel | 9 |
| Lichess-Studie als PGN laden | LM (`study`) | ●● | leicht | 9 |
| TWIC (wöchentliche Partien) | SOTG | ●● | mittel | 9 |
| Cloud-Bewertung der Stellung (ohne eigene Rechnung) | LM, SVP (Cloud) | ●● | leicht | 9 |
| Partie zur Analyse an Lichess schicken / dort öffnen | LM | ● | leicht | 9 |
| Aufgaben online mit Lichess-Konto | LM | – vorerst | Anmeldung nötig | – |

## 10. Einstellungen und Aussehen (Menü „Options")

| Funktion | Quelle | Nutzen | Machbarkeit | Stufe |
|---|---|---|---|---|
| Brettfarben und Figurensätze zur Wahl | LM (`board_choice_screen`, `piece_set_screen`), DF, SVP | ●●● | leicht (chessground bringt 24 Bretter und 16 Ordner mit Figurensätzen mit, `ref/maia-chess-android/third_party/chessground/assets/`) | 10 |
| Hell/Dunkel, Systemfarben | LM | ●● | ✔ | 1 |
| Zugtöne, Vibration | LM (`sound_settings`), SVP (Sounds) | ●● | leicht | 10 |
| Zugansage (Sprache) | SVP (Sounds), P | ● | mittel | 10 |
| Figurennamen übersetzt, Figurensymbole in der Notation | SVP (Translate Pieces), LM | ●● | leicht | 2 |
| Animationszeit, Autoplay-Zeit, Koordinaten an/aus, letzter Zug an/aus, Zugpunkte an/aus | SVP (Moves), LM (`board_settings_screen`) | ●● | leicht | 10 |
| Rückfrage vor dem Überschreiben von Zügen | SVP (Ask Before Replacing Moves) | ●● | leicht | 6 |
| Sprache: Deutsch, Englisch; weitere über Übersetzungsdateien | SVP (Language) | ●● | ✔ für D/E | 1 |
| Pfeilfarben, -breite | SVP (Arrows) | ● | leicht | 10 |
| Querformat und Tablets (Brett links, Listen rechts) | LM (`analysis_layout`) | ●● | mittel | 10 |
| Fenster andocken, Layouts, Schriftwahl, Werkzeugleiste | SVP | – | Desktop-Konzepte | – |
| Elektronische Bretter (DGT, Novag) | SVP | – vorerst | Bluetooth-Bretter wären möglich, eigener Aufwand | – |

---

## Zusammenfassung
- Aufgenommen: rund 125 Funktionen in 10 Gruppen. Davon stammen etwa 85 aus Scid vs PC, etwa
  25 aus Lichess Mobile, der Rest aus DroidFish/Scid on the go oder ist neu.
- Bewusst weggelassen (mit Grund in der Tabelle): LaTeX, mehrere Bretter, Engine-Turnier, FICS,
  Online-Spiel, Fernschach/E-Mail, Buch bearbeiten, Desktop-Fensterverwaltung, vorerst lokale
  Syzygy-Dateien und E-Bretter.
- Der größte Hebel für „viele Funktionen mit wenig Risiko": neun Tcl-freie Kerndateien
  (Kreuztabelle, Eröffnungsbericht, Baum, Filter, Rechtschreibprüfung, EPD, eingebaute Engine)
  lassen sich direkt mitbauen. Der Rest der Datenbank-Auswertungen sind 20 Schleifen aus
  `tkscid.cpp` mit zusammen etwa 4700 Zeilen, die nach `scid_api.cpp` übertragen werden.
- Von Lichess Mobile kommen vor allem Bedienung und Trainingsformen: Brett (chessground),
  Bewertungsbalken, Variantenbaum-Anzeige, „Lerne aus deinen Fehlern", Aufgaben-Serie/-Sturm,
  Koordinaten-Training, Schachuhr, zu zweit am Gerät, Brett- und Figurensätze, Übertragungen.
  Lichess Mobile ist in Flutter/Dart geschrieben: Code lässt sich nicht direkt übernehmen,
  nur als Vorlage; Grafiken, Töne und Datendateien dagegen direkt.
