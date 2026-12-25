# STAND – Übergabedatei (immer zuerst lesen)

Letzte Änderung: 2026-12-25 (Pfeil-Vorschau beim Halten in Baum, Buch, Cloud).

## TEXT FÜR EINEN NEUEN CHAT (kopieren und einfügen)
> Lies /home/pg/Projekte/schach-android/STAND.md (Abschnitt 0a: zuerst „Als Nächstes“, dann die
> Einträge ab „20.11.“), TODO.md, PLAN.md und ENTSCHEIDUNGEN.md E24/E25. Mach mit „Als Nächstes“
> weiter, selbstständig, ohne nach jedem Teilschritt zu fragen. Regeln: Einstellungen-Bildschirm zeigt
> ALLE Optionen (an Ort und Stelle zusätzlich, ein gespeicherter Wert); Symbole statt Wörter auf Knöpfen
> (Name per langem Druck, wegen 20 Sprachen); vor Behauptungen im Code nachsehen; jeden geänderten
> Bildschirm wie ein Nutzer prüfen und mit DroidFish, Lichess-App, Scid vs PC abgleichen; jede Funktion
> auf dem Moto G30 auslösen (adb ZT3226NHSC, tools/phone.sh, FLIP=1 bei gedrehtem Brett; NICHT fragen, ob das
> Handy frei ist, sondern selbst per adb nachsehen; den Bildschirm nie selbst ausschalten, er ist PIN-gesperrt); Internet am Handy
> über gnirehtet; `./gradlew assembleFast testDebugUnitTest :chess:test` muss grün sein; regelmäßig
> committen (nur bei grüner Testreihe) und tools/backup.sh; STAND.md und TODO.md aktuell halten.

Sicherung: `tools/backup.sh` schreibt Git-Bündel und Archiv nach `/home/pg/Projekte/schach-android-backup/`.
**Neuer Rechner / leeres build/:** zuerst `tools/make-puzzles.sh` (Aufgaben, Bücher, cloud.dat, ruft auch
`tools/make-wcc.sh` für die WM- und Kandidaten-Basis auf; rund 10 min), dann `tools/hosttest.sh`
(PC-Bibliothek für die Tests), dann `./gradlew assembleFast`.

## 0a. STAND 15./16.11.2026 (neuester Stand, gilt vor Abschnitt 0)
**Patricks neue Vorgaben vom 15.11. stehen in ENTSCHEIDUNGEN.md E24** (Schwerpunkt Betrachten, keine
Pflegefunktionen, Wichtig-Liste mit 18 Punkten, Taktik 150.000 Aufgaben, Fensteraufteilung).

### Fertig UND auf dem Moto G30 geprüft (15.11., alles committet)
- **Baustufe 2 abgenommen:** PGN-Datei umwandeln (Carlsen.pgn, 3905 Partien), Partie ändern und
  ersetzen, neue Partie mit Partiedaten speichern, Variante anlegen, Favorit/gelöscht, Ziehen,
  Umwandlungsauswahl (Unterverwandlung), geteilten PGN-Text annehmen, Zuletzt geöffnet. Die auf dem
  Handy geschriebene Basis: alle 3906 Partien in tcscid Byte für Byte gleich (`tools/compare-tcscid.sh`).
- **Engine (Wichtig-Liste 5, 7):** Stockfish 19 lite läuft als eigener Prozess (`libstockfish.so`
  aus dem Bibliotheksordner; AGP packt die Datei aus `engines/src/main/jniLibs` von selbst ein).
  1,3 Mio. Stellungen/s, Tiefe 18 nach wenigen Sekunden. Dauer-Analyse mit 1-5 Varianten,
  Ampelpfeile relativ/absolut mit Zahlen wie in Scid vs PC („+“, Zehntelbauern, „M7“/„-M2“),
  Zeile antippen spielt den Zug, UCI-Optionen-Dialog (alle Optionen der Engine).
- **Gegen die Engine spielen (6, 11):** von der Brettstellung aus, Farbe, Uhr (Minuten + Zuschlag)
  oder feste Zeit je Zug, volle Stärke oder Elo 1320-3190. Auf dem Gerät mit fester Zeit gespielt.
- **Fensteraufteilung (18), E25:** keine untere Leiste mehr. Brett oben; darunter EINE Zeile
  (⏮ ◀ ▶ ⏭, Engine-Schalter ⚙, rechts der Name des Bereichs mit Auswahlliste); darunter der
  Bereich, der sich seitlich WISCHEN lässt: Züge, Engine, Partien, Graph, PGN. Hauptbereiche
  (Brett, Datenbank, Aufgaben, Einstellungen) in einer Schublade hinter ☰ oben links.
  Dünner Bewertungsbalken direkt unter dem Brett.

- **Eröffnungsbaum (1) „Open Base as Tree“:** `Db::tree(fen)` in `scid_api.cpp` nach `sc_tree_search`
  (gleiche Abkürzungen: Stored Lines, Bauern- und Materialsignatur), bis 4 Threads, Ergebnis-Cache.
  **Abnahme `tools/compare-tree.sh <basis>`: Zugzahlen für 10 Stellungen gleich mit tcscid**
  (Caissabase 3,9 Mio. Partien: 171 Zugzeilen; Bundesliga_all: 68). Bereich „Baum“ unter dem Brett:
  Zug, Anzahl, Anteil, Ergebnisbalken, Erfolg der Seite am Zug, Elo, Jahr, beste Partien; Antippen
  spielt den Zug. Auf dem Moto G30 mit der Caissabase: 0,3-0,8 s je Stellung; das erste Mal nach
  dem Öffnen lädt der Kern den ganzen Index (einmalig rund 11 s, Speicher dann rund 320 MB).

- **Schnelle Zugeingabe wie DroidFish (13), Sprachwahl (15), Einstellungen-Bildschirm** (15.11. abends,
  Opus): Schalter „Schnelle Zugeingabe“ (ein Tipp genügt, wenn die Figur nur einen Zug hat oder nur
  eine Figur auf das Feld kann; geprüft: e4/e5/Ke2 mit einem Tipp, f3 mit drei Kandidaten tut nichts,
  Sc6 normal mit zwei Tipps). Sprache System/Deutsch/English (`attachBaseContext` in MainActivity;
  „English“ wird intern en-GB, weil reines „en“ auf dem Handy die Pseudo-Sprache en-XB der
  Bibliotheken mit unsichtbaren Richtungszeichen lieferte). Einstellungen: Sprache, Züge,
  Abspielzeit, Engine-Pfeile, Variantenzahl, UCI-Optionen, Versionen. Schalterzeilen ganz antippbar.

- **Gerätetest 15.11. abends (Opus) bestanden:** Partie analysieren (Caissabase 3800001, 0,3 s/Zug),
  Graph mit Genauigkeit und Sprung per Tippen, Spielen mit Uhr, Abspielen mit Zeit je Zug,
  Lesezeichen (Stellung pixelgleich wieder da), PGN kopieren/neue Partie/einfügen, Partien-Bereich.
  Dabei behoben:
  - **Spielen mit Uhr und Elo-Begrenzung:** Stockfish rechnet mit UCI_LimitStrength mehrere Varianten,
    teilt die Zeit aber wie bei voller Stärke ein: bei 5+3 42 s für den ersten Zug (PC gemessen;
    ohne Begrenzung 12 s). Auf dem Handy sah das aus wie „zieht nie“. Jetzt gibt die App bei
    begrenzter Stärke `movetime` = Restzeit/60 + Zuschlag/2 vor (5+3: 6,5 s). Test `playWithClockAsBlack`.
  - Genauigkeit „94,5 %“ brach auf dem Handy um (feste Breite 132 dp); PGN-Bereich schnitt die
    Zugzeilen ab (fest 60 Spalten + waagrechtes Rollen) -> jetzt Umbruch am Bildschirmrand.
  - Abspielen: ▶ wird während des Abspielens zu ⏸ (vorher nur über das Partie-Menü anzuhalten).
  - Lesezeichen/Zuletzt geöffnet waren nur nach „Datenbank schließen“ erreichbar -> Eintrag
    „Datenbanken und Lesezeichen“ im Datenbank-Menü, Zurück führt zur Partienliste.
  - Titel: Partien ohne Spielernamen (Lichess-Aufgaben) hießen „Neue Partie“ -> Ereignis bzw. „Partie N“.
  - Einstellungen ohne Doppelungen (Patrick): Variantenzahl, Pfeile, Abspielzeit, Figurensymbole
    bleiben an ihrem Platz; „3 Var.“ im Engine-Bereich antippen -> Zahl eingeben (1-10).

- **Taktik-Trainer (E24 Taktik), 15.11. abends (Opus), auf dem Moto G30 geprüft:**
  - Daten: die ersten 150.000 Aufgaben von `scid-bench/tactics/pack/out/lichess-plus.si4`
    (`tools/make-puzzles.sh`, rund 10 min; Ergebnis `build/extra-assets/puzzles/puzzles.s?4`, 18,9 MB,
    NICHT im Git, wird als Asset eingepackt; APK 10,6 MB). Alle 150.000 Partien Byte für Byte gleich mit
    der Quelle (md5 über `hosttest pgns`). Alle 73 Themen (seltenstes 137), Wertungen 200-3200.
    **Vor `assembleFast` auf einem neuen Rechner zuerst `tools/make-puzzles.sh` laufen lassen.**
  - Beim ersten Öffnen: Kopie nach `files/puzzles/` und Index (Wertung + Themen-Bits, `index-v1.bin`):
    Handy rund 9 s einmalig, danach 0,4 s. PC-Test: Index 0,9 s.
  - Ablauf nach lichess-mobile `puzzle_controller.dart`: Gegnerzug nach 0,5 s, jedes Matt gilt,
    falscher Zug wird gezeigt und zurückgenommen, Hinweis = ungewertet (wie Lichess), Lösung = verloren,
    gewertet wird am Ende. Glicko-2 (Start 1500/500/0,09, tau 0,75, Aufgaben-RD 80 angenommen;
    Test mit Glickmans Rechenbeispiel). Auswahl: Thema + Wertung ± 100..800 um eigene Wertung +
    Schwierigkeit (5 Stufen wie Lichess), noch nicht gespielte zuerst (`played.bin`).
  - Oberfläche (`ui/PuzzleScreen.kt`): Brett oben wie im Hauptbildschirm, Rückmeldung mit Symbol,
    nach der Aufgabe Kennung/Wertung/Themen, Verlauf als grüne/rote Kästchen (antippen = nochmal,
    ungewertet), untere Leiste wie Lichess (Hinweis, Lösung; danach ◀ ▶, Analysebrett, Weiter),
    Themenliste mit Lichess-Gruppen und Anzahl, Menü: Schwierigkeit, sofort weiter, Brett drehen.
  - Texte aus den Übersetzungen der Lichess-App (`tools/gen-puzzle-strings.py` ->
    `res/values*/puzzle_strings.xml`); Beschreibung „Umwandlung“ fehlt dort, eigener Text.
  - Test `ScreenshotTest.puzzles` spielt echte Aufgaben (falsch, richtig, Hinweis, Lösung).

- **Eröffnungsbuch (12), 15.11. abends (Opus), nur am PC geprüft:** Polyglot-Leser
  `chess/.../PolyglotBook.kt` (Hash + Zufallstabelle unverändert aus DroidFish als
  `org/petero/droidfish/book/PolyglotHash.java`); Test mit allen Schlüsseln der Polyglot-Spezifikation
  (auch En passant) und gm2600.bin. Die vier Bücher von Scid vs PC (gm2600, Elo2400, Performance,
  varied; 5,8 MB) als Assets (`tools/make-puzzles.sh` kopiert sie nach `build/extra-assets/books`),
  weitere .bin aus /sdcard/scid und dem Ordner der offenen Basis. Bereich „Buch“ unter dem Brett
  (einzeilig: Zug, Balken, Anteil, Gewicht; Antippen spielt), Auswahl im Kopf. Spielen gegen die
  Engine: „Engine spielt aus dem Eröffnungsbuch“ (Standard an), Buchzug nach 0,4 s. APK 14,2 MB.
  Gemerkter Bereich jetzt per Name (prefs „panelName“), nicht mehr per Nummer.
- **Baum einzeilig (Patrick 15.11.):** Zug, Anzahl, Anteil, schmaler Ergebnisbalken (44 dp), Erfolg, Elo;
  das Durchschnittsjahr entfällt dafür.

- **Cloud (2), 15.11. abends (Opus), nur am PC geprüft:** `CloudFeatures.kt` nach `cloud.tcl` von Scid vs PC
  (Patricks Code): Bereich „Cloud“, Quelle Chessdb.cn oder Lichess (Kopf antippen), Zwischenspeicher im
  Format von Scid vs PC (`files/cloud.dat`, 5.000 Stellungen je Quelle, 365 Tage), mitgelieferte
  Stellungen aus `books/cloud.dat` von Scid vs PC (offline, Test `cloudOffline`), 300 ms Wartezeit,
  „keine Daten“ 10 min, 429 -> 1 min Pause, Schalter Online, Cache leeren. **App hat jetzt die
  Internet-Berechtigung** (nur für diesen Bereich). Abfragen über https (Android sperrt http).
  - **Fund chessdb.cn (15.11., per curl):** `winrate` ist jetzt die reine Gewinnquote, dazu `drawrate`,
    `lossrate` (1.e4: winrate 1.73, drawrate 96.40). Früher erwartete Punktzahl (cloud.dat: 50.08).
    Die App speichert winrate + drawrate/2. Scid vs PC zeigt den Wert laut `cloud.tcl` ungerechnet an
    -> vermutlich falsche Gewinnraten in Scid vs PC; NICHT in der GUI nachgewiesen.
  - Lichess-Rochade „e1h1“ -> e1g1 (wie Scid vs PC). Tests `CloudFormatTest` mit echten Antworten.
  - Geprüft 15.11. 22:40: Handy OFFLINE (Flugmodus, WLAN aus): mitgelieferte Stellungen erscheinen,
    unbekannte -> „Keine Verbindung“. ONLINE nur am PC: `./gradlew :app:testDebugUnitTest --tests
    '*cloudOnline' -Dscidpocket.online=1` (1.h4 a5: chessdb 1,8 s, Lichess 0,6 s; erster Lauf: chessdb
    über 15 s, Stellung dort offenbar neu). Online auf dem Handy steht aus (braucht WLAN).
  - Patricks Frage 15.11.: mehr Stellungen fest einbauen. Liste dafür: `scid-bench/clouddb/prefill/counts.txt`
    (14.052 Stellungen mit Häufigkeit; Platz 5000 = 88 Partien), Abfrageskript `make.tcl` (1 je Sekunde).
- **Buch auf dem Handy geprüft (15.11. 22:38):** Bereich Buch, Buchwechsel, Spielen als Schwarz mit Buch
  (Engine: 1.d4 und 2.c4 je nach rund 1 s aus „Performance“).

- **Engine-Zeile, 15.11. spät (Patrick):** „Var.“ weg (− 3 +, Zahl antippen = eingeben). Zwei belegbare
  Schnelltasten: Taste 1 Pfeile an/aus (stellt die zuletzt benutzte Farbart wieder her), Taste 2 Pfeilzahlen
  Differenz → Rang → Absolut → Aus (neues `ArrowLabel`, unabhängig von der Pfeilfarbe). Langes Drücken:
  Liste aller Schnelleinstellungen (Pfeile, Pfeilzahlen, Pfeilfarben, Abspielen, Brett drehen,
  Figurensymbole, schnelle Zugeingabe, Partie analysieren, Spielen, Lesezeichen); Tippen = ausführen,
  📌 = auf diese Taste legen. Auf dem Moto G30 geprüft (Taste 2, Menü mit langem Druck).
- **Getrennte Bedenkzeit:** Spiel-Dialog „Andere Bedenkzeit für die Engine“ (z. B. Mensch 30 min,
  Engine 1 min); `PlayState.engineBaseMs/engineIncMs`. Test `playWithOwnEngineTime`. Gerät steht aus.
- **Suche (Patrick 15.11.), „General search“ von Scid vs PC abgespeckt, auf dem Moto G30 geprüft:**
  `Db::search` in `scid_api.cpp` nach `matchGameHeader` (tkscid.cpp): Weiß, Schwarz (enthalten, Groß/klein
  egal; in "..." Muster mit * ? und Groß/klein wie Tcl_StringMatch), Farben ignorieren (vertauscht
  Namen, Elo, Ergebnis), Elo-Bereiche (fehlende Elo = höchste Elo des Spielers in der Basis, wie Scid beim
  Öffnen rechnet), Ergebnis, Länge in Zügen, Datum („1990“ bis = 1990.12.31), Ereignis. Immer UND mit dem
  Filter; 0 Treffer lässt den Filter stehen. Namensvorschläge ab dem 1. Buchstaben (häufigste zuerst, mit
  Elo und Partienzahl, wie `sc_name match -freq -elo`, aber ohne Groß/klein-Unterschied).
  **Abnahme `tools/compare-search.sh <basis>`: 13 Suchen gleich mit tcscid** (Bundesliga_all, Caissabase).
  Handy, Caissabase: erste Suche 0,56 s, zweite im Filter 16 ms; Carlsen/Anand mit Farben ignorieren 115
  wie tcscid. Liste, ‹ ›, „Zufällige Partie“, „Gehe zu“ arbeiten im Filter; ✕ hebt ihn auf.
  Nicht geprüft: Weiter-Taste der Bildschirmtastatur zwischen den Feldern.
- **Korrektur:** Scid vs PC HAT einen Mehrkern-Baum (`tkscid.cpp` ab 15274, `::tree::multiCore`, Kerne−1,
  höchstens 1 Thread je 65.536 Partien). Die App: ab 60.000 Partien bis 4 Threads.

- **Runde 16.11. nachts (Patrick), auf dem Moto G30 geprüft, wo nicht anders gesagt:**
  - Engine-Zeile: ↗ und # nur noch Tippen (kein langes Drücken). Die belegbaren Schnelltasten (langes
    Drücken: Liste, 📌 belegen) sitzen jetzt neben ⏮ ◀ ▶ ⏭ ⚙: zwei ab 400 dp Breite, sonst eine
    (Standard: Brett drehen, Automatisch abspielen; prefs navQuick1/2).
  - Engine-Varianten einzeilig, am Rand abgeschnitten; langes Drücken auf eine Variante oder
    Engine-Menü „Engine-Varianten umbrechen“ schaltet um (prefs wrapLines). Nur PC-Bild.
  - Infozeile unten im Engine-Bereich wie Scid vs PC (analysis.tcl 3895 ff.): Tiefe x/seltiefe,
    Knoten k/M/G (kn/s), Hash %, TB-Treffer (UCI hashfull/tbhits jetzt gelesen). Nur PC-Bild.
  - PGN-Fenster: Züge antippbar (PgnWriter liefert MoveSpan), aktueller Zug markiert und sichtbar
    gehalten; Kopieren/Einfügen/Teilen als kleine Tasten ⧉ 📋 Teilen.
  - Aufgaben: „← Aufgaben“ in der Titelzeile nach „Analysebrett“ (auch Zurück-Taste); Taste „Themen“
    unten links (Themenliste war vorher nur über den kleinen Text „Gesunder Mix ▾“ erreichbar).
  - Schublade: „Neue Partie“, „Gegen die Engine spielen …“ oben; „Endspieldatenbanken (Syzygy): n Dateien“
    (Ordner-Dialog, Standard /sdcard/syzygy, geht als SyzygyPath an Stockfish, aus dem UCI-Dialog
    genommen); „Eröffnungsbuch: …“ zum Wählen. Spiel-Dialog merkt sich die letzten Werte.
  - Cloud: Lichess-Bewertungen für dieselben 215 Stellungen mitgeliefert
    (`tools/prefill-lichess.py` -> `app/src/main/assets/books/cloud-lichess.dat`, 80 KB, IM GIT;
    alle 215 hatten eine Bewertung, Grundstellung Tiefe 65). Symbol 🌐 online / 💾 Cache / ⚠;
    „Beim Server neu abfragen nach 1/30/365 Tagen“ (Standard 365 wie Scid vs PC). Mitgelieferte
    Einträge werden nicht in `files/cloud.dat` kopiert.
  - Tests: `@After` stoppt die Engines aller View-Models eines Tests (sonst rechneten alte Engines
    weiter und die Spieltests scheiterten in der vollen Reihe).

- **Runde 16.11. 01 Uhr (Patrick), auf dem Moto G30 geprüft, wo nicht anders gesagt:**
  - Aufgaben → „Analysebrett“: Titelzeile wird zur deutlichen Taste „← Zurück zu den Aufgaben“; Engine
    startet sofort mit 2 Varianten, beim Zurück kommt die vorherige Variantenzahl wieder.
  - Engine-Kopf ohne doppelte Tiefe/Geschwindigkeit; Infozeile unten: langes Drücken = zweizeilig.
  - **Ponder** im Spiel-Dialog („Engine rechnet in deiner Bedenkzeit mit“): `go ponder` auf den erwarteten
    Zug, `ponderhit` wenn er kommt (PC-Test `playWithPonder`: Antwort 0,2 s statt 1,5 s), sonst neu
    rechnen. Status „Du bist am Zug – die Engine rechnet mit“. Gerät steht aus.
  - **Syzygy:** sucht selbst in syzygy, Syzygy, scid/syzygy, DroidFish/rtb, Download/syzygy,
    Documents/syzygy; Schublade „Endspieldatenbanken: bis n Steine“; Dialog mit gefundenen Ordnern,
    Ordner durchklicken, Ausschalten, Hinweis syzygy-tables.info. TB-Gewinne (Stockfish 20000 cp − Züge)
    als „TB+“/„TB−“. Ohne echte Dateien getestet (keine auf Handy/PC). Offen: Anzeige je Zug am Brett
    wie DroidFish (tb/Probe.java, eigene C++-Abfrage).
  - Cloud „Cache leeren“ mit Sicherheitsabfrage.
  - **Mitgelieferte Basis „Weltmeisterschaften“:** 59 WM-Dateien von pgnmentor.com (Abschnitt World
    Championships; 9 fehlende am 16.11. nach `/home/pg/Downloads/Schach/pgn/WCC/` geladen), chronologisch,
    `tools/make-wcc.sh` -> `build/extra-assets/bases/WorldChampionships.s?4`: 2.969 Partien, 428 KB,
    alle Byte für Byte gleich mit tcscid. Datenbank-Ansicht: Abschnitt „Mitgeliefert“, Kopie nach
    `files/bases/`. Die beiden Fernschach-Dateien „World Championship 15/28 Final“ NICHT dabei.
    Zweite Basis „Kandidatenturniere“ (Patrick: zwei Basen): Candidates 1950-2024, PCA 1994 und die
    „WccQual“-Dateien (Kandidaten 1998 Kramnik-Shirov, 2002 Dortmund, 2007 Elista, 2009 Topalov-Kamsky) aus
    `/home/pg/Downloads/Schach/pgn/candidates/` (2018/2020/2022/2024/PCA1994 am 16.11. von pgnmentor
    ergänzt; Interzonen und World Cups NICHT dabei): 2.290 Partien, 356 KB, gleich mit tcscid.
    Kleiner als die WM-Basis, weil dort die FIDE-K.-o.-WMs 1997/98-2004 mit je 300-420 Partien stecken.

- **Nachtrag 16.11. ~02 Uhr (Patrick):**
  - Aufgaben → Analysebrett beginnt IMMER bei der Aufgabenstellung (nach dem Gegnerzug), Engine läuft
    sofort (vorher: bei Matt-Endstellung stand „startet“ für immer, weil ohne legalen Zug nicht gesucht
    wird). Engine-Bereich zeigt bei Matt/Patt „Matt – keine Züge möglich“. Gerät: Matt-in-1-Aufgabe geprüft.
  - Eröffnungsbücher: nur noch gm2600 mitgeliefert (APK 11,6 MB); „Buch importieren (.bin) …“ in
    Buch-Bereich und Schublade (Android-Dateiauswahl, Kopie nach files/books/imported, Prüfung
    Länge % 16). Import auf dem Gerät NICHT geprüft (Handy war gesperrt; Performance.bin liegt schon
    in /sdcard/Download zum Testen).
  - **Aufgabenverlauf** wie Scid vs PC ohne „#“: Thema, Wertung, Zeit, Datum (yy-MM-dd), Versuche;
    grün/rot; Tipp öffnet die Aufgabe ungewertet; Menü ⋮ „Aufgabenverlauf“; `files/puzzles/history.txt`
    (bis 5000). Zugang: Verlaufs-Symbol (Uhr mit Pfeil zurück, `ui/AppIcons.kt`, Hauptfarbe) in der Aufgaben-Kopfzeile neben der Wertung (Patrick: leicht
    zugänglich) und Menü ⋮. Auf dem Handy geprüft: Eintrag erscheint, Tipp lädt die Aufgabe erneut.
  - Analysebrett aus den Aufgaben: zwei Tasten „← Aufgaben“ und „Nächste →“ (direkt zur nächsten
    Aufgabe) statt einer großen. Auf dem Handy geprüft.
  - Engine-Tests warten jetzt „bis fertig“ (Rechner war mit Scid vs PC/Stockfish ausgelastet).

- **Runde 16.11. vormittags (Opus), auf dem Moto G30 geprüft, wo nicht anders gesagt:**
  - **Gerätetests nachgeholt (bestanden):** Cloud ONLINE über gnirehtet (USB-Rückwärts-Tethering, `gnirehtet
    autorun` am PC; Handy bleibt im Flugmodus): 1.h4 a5 2.b3 bei Lichess (Tiefe 23) und Chessdb.cn (🌐 Online),
    zurück/vor -> „💾 Cache 2026.11.16“. Buch importieren (Performance.bin aus Downloads über die
    Android-Dateiauswahl, danach „Eröffnungsbuch: Performance“). Getrennte Bedenkzeit (ich 5+3, Engine 1+0;
    Uhren laufen getrennt). Ponder: erwarteter Zug 3...Sc6 -> Antwort sofort (Engine-Uhr blieb 0:57),
    unerwarteter Zug -> Engine rechnet neu (2 s). Langes Drücken auf Engine-Variante -> umgebrochen.
    Infozeile: passt auf dem G30 in eine Zeile, langes Drücken ändert dort sichtbar nichts (nur bei Überlänge).
  - Dabei behoben: „1 Minuten“/„1 Sekunden“ im Spiel-Dialog (jetzt plurals); Status „Du bist am Zug – die
    Engine rechnet mit“ war im Engine-Kopf abgeschnitten (jetzt bis zwei Zeilen).
  - **Partieanalyse als Vordergrunddienst** (`AnalysisService.kt`, Typ specialUse, Benachrichtigung mit
    Fortschritt und „Abbrechen“, Wake-Lock höchstens 6 h; Android 13+: fragt beim Start nach der
    Benachrichtigungs-Erlaubnis). Gerät: WM-Partie 13 (86 Züge), 1 s/Zug: Bildschirm von 10:26:41 bis
    10:28:37 durchgehend aus, Analyse lief dabei von 33 % auf 100 % (rund 115 Halbzüge), danach Wake-Lock
    freigegeben, Dienst beendet. Achtung beim Testen: beim Ausschalten weckt die USB-Einstellungsseite
    das Handy manchmal nach ~4 s; danach ist es PIN-gesperrt (Patrick muss entsperren).
  - **Zug bearbeiten** (E24 Punkt 17): langes Drücken auf einen Zug im Züge-Bereich oder Partie-Menü
    „Zug kommentieren und bearbeiten …“: Zug bewerten (! ? !! ?? !? ?!), Stellung bewerten (= ∞ ⩲ ⩱ ± ∓ +− −+)
    mit Bedeutung als Text darunter, Kommentar (freier Text; [%eval] usw. bleiben), „Zur Hauptvariante
    machen“ (eine Stufe, wie Scid vs PC), „Ganz zur Hauptlinie machen“ (Lichess), „Variante löschen“,
    „Diesen und alle folgenden Züge löschen“ (nächste Variante rückt nach). Am Anfang der Partie: Kommentar
    vor dem ersten Zug. Baumfunktionen in `chess/GameTree.kt` (Node.promoteVariation/makeMainLine/
    deleteVariation/deleteFromHere, Nags.toggle) mit `GameEditTest`; `ScreenshotTest.editMove`.
    Langes Drücken wird vor dem Zug-Link abgefangen (PointerEventPass.Initial), Treffer über die Box des Zugs.
    Gerät: Sc6 mit !? ⩲ und Kommentar, Variante 2...Sf6 angelegt, hochgestuft, alte Linie gelöscht, ab hier gelöscht.
  - Namen der mitgelieferten Basen überall übersetzt (Listenkopf, Zuletzt geöffnet, Lesezeichen, Baum-Auswahl):
    `baseLabel(path)` in DatabaseScreen.kt. Gerät: Kopf „Weltmeisterschaften“.
  - Suche: letztes Feld (Ereignis) hat die Tastatur-Taste „Suchen“; die anderen „Weiter“ (Compose springt
    selbst ins nächste Feld). Auf dem Gerät NICHT geprüft.
  - Syzygy 3-4 Steine (70 Dateien, 4,4 MB, tablebase.lichess.ovh 3-4-5-wdl/-dtz) liegen in `build/syzygy`
    (nicht im Git) und auf dem Handy in `/sdcard/syzygy`. Damit noch nicht getestet.
  - `tools/phone.sh sq` kennt gedrehtes Brett: `FLIP=1 tools/phone.sh sq e7 e5`.

- **Syzygy, 16.11. gegen 11 Uhr (Opus), auf dem Moto G30 geprüft:**
  - Echte Dateien: 3-4 Steine (70 Dateien) in `/sdcard/syzygy` und `build/syzygy`. Schublade findet sie
    selbst („Endspieldatenbanken: bis 4 Steine“). Stockfish: KTK „TB-Treffer 15“, DTK „TB+“ (Gerät).
    Infozeile per langem Druck zweizeilig auf dem Gerät gesehen (dort war sie abgeschnitten).
  - **Anzeige am Brett wie DroidFish:** Abfrage = DroidFishs `cpp/rtb` (aus Texel, GPL 3) unverändert in
    `scidcore/src/main/cpp/rtb`, eigene Bibliothek `libsyzygy.so` (Scid hat auch eine Klasse `Position`;
    Symbole versteckt, nur die JNI-Funktionen sichtbar; `-include cstddef` für neue Compiler), JNI
    `jni/syzygy_jni.cpp`, Kotlin `scidcore/Syzygy.kt`, Auswertung `app/TablebaseFeatures.kt` (nach
    DroidFish `Probe.rtbProbe`/`movePieceProbe`; Matt/Patt selbst erkannt).
  - **Bereich „Endspiel“** (nach Cloud): Urteil der Stellung („Weiß gewinnt · DTZ 18“), alle Züge mit
    Gewinn/Remis/Verlust/Matt und DTZ, Reihenfolge wie die Lichess-App (kürzester Gewinn zuerst, längste
    Gegenwehr zuerst), Antippen spielt; Hinweise bei fehlenden Tabellen, zu vielen Steinen, Rochaderecht.
  - **Am Brett** (Schalter im Bereich, Standard an, prefs tbBoardHints): Figur antippen -> Zielfelder grün/
    grau/rot mit DTZ („#“ Matt, „=“ Remis), bei Schlagzügen als Abzeichen in der Ecke. Beim Spielen gegen
    die Engine aus. Gerät: DTK (Dxc2 DTZ 1 oben, Dd8+?? rot, Dd2/De2 Remis), danach Schwarz nur Verluste.
  - Test `ScreenshotTest.tablebase` (übersprungen, wenn `build/syzygy` leer ist).
  - Bedienzeile: Knopf des Bereichs mit weniger Innenabstand („Endspiel ▾“ passt neben zwei Schnelltasten).

- **Runde 16.11. mittags (Patricks Rückmeldungen), NUR AM PC geprüft (Handy war belegt):**
  - **Lichess Broadcast zurückgestellt** (Patrick: „braucht es nicht / kann warten, höchstens klein“).
    Ungetesteter Entwurf auf Zweig `broadcast-entwurf` (bacdc2f): BroadcastClient (öffentliche API ohne
    Token, per curl geprüft), Turnierliste, Runden, Partien mit Mini-Brett und Uhren, Partie live am Brett
    (10 s), Runde/Turnier in offene oder neue Basis. APK nur +26 KB; Netz nur, wenn der Bereich offen ist.
  - **Einstellungen wieder vollständig** (Patrick: Optionen „verschwunden“; neue Regel: ALLES dort, an Ort
    und Stelle zusätzlich, ein gespeicherter Wert): Züge (schnelle Eingabe, Figurensymbole), Abspielzeit,
    Schnelltasten 1/2 (Auswahlliste), Engine (Variantenzahl 1-10, Pfeile, Pfeilzahlen, Umbruch,
    Analysezeit, UCI-Optionen), Endspiel (Syzygy-Ordner, Am Brett), Eröffnungsbuch (+ Import), Cloud
    (Quelle, online, neu abfragen nach), Aufgaben (Schwierigkeit, sofort weiter).
  - **Partie analysieren:** Zeiten 0,01 / 0,1 / 0,5 / 1 / 2 / 5 s je Zug (letzte gemerkt, prefs
    annotateSeconds); Text sagt „rückwärts (vom letzten Zug zum ersten, wie Scid vs PC)“ – das war schon so.
  - **Darstellung der Fehler:** Zugliste zeigt !!, !, !?, ?!, ?, ?? als farbige Plaketten (Lichess-Farben).
    Graph-Bereich: Zähler „?! n · ? n · ?? n“ je Seite als farbige Tasten, Tipp springt zum nächsten
    solchen Zug dieser Seite; darunter zum aktuellen Zug „?? 8...De7 Patzer. Besser war 8...Df6.“
    (antippen = zur besseren Variante). Graph: Achsen beschriftet (+5 +2 0 −2 −5 links, Zugnummern
    unten), Tipp nahe einem farbigen Punkt trifft genau diesen Zug.
  - Gerätetest dieser Runde STEHT AUS.

- **Runde 16.11. 12 Uhr (Patricks Liste), auf dem Moto G30 geprüft:**
  - Mittagsrunde nachgeprüft: Einstellungen vollständig, nichts abgeschnitten; Analyse 0,01 s (172
    Halbzüge < 12 s); Zähler springen („?? 17.Td1 Patzer. Besser war 17.d5.“); Achsen; Plaketten.
  - Engine: Tiefe je Variante entfernt; Infozeile „Tiefe · Knoten · kn/s · Zeit“, langes Drücken zeigt
    zweite Zeile „Hash · TB-Treffer“ (bleibt beim Ziehen offen). Engine startet beim Wechsel in den
    Bereich Engine (auch per Wischen). Umgebrochene Varianten: „▶ Vorspielen“ (Züge kommen als Variante in
    die Partie und laufen im Abspieltempo ab, ⏸ hält an) und „＋ Als Variante übernehmen“ (Scid vs PC
    „Add variation“). Schriftgröße A−/A+ im Engine-Menü.
  - Baum: „Cache n/1000“ im Kopf (Scid vs PC „Cache used“); Kern-Cache jetzt 1000 Stellungen, die
    älteste fällt heraus (vorher: bei 300 alles gelöscht). `ScidDatabase.treeCacheSize`.
  - Lesezeichen in der Schublade („★ Lesezeichen (n)“ aufklappbar, Tipp öffnet die Partie).
  - Suche: Namensvorschläge „max. Elo 2851 · 2.639 Partien“. Weiter-Taste der Tastatur springt zum
    nächsten Feld (Gerät: Weiß -> Schwarz); im Feld Ereignis startet sie die Suche (nicht geprüft).
  - PGN-Bereich: Schalter (waagrecht rollbar) Kurzer Kopf (3 Zeilen wie Scid vs PC), Varianten,
    Kommentare, Bewertungen, Zeiten, Pfeile/Felder, „!? Symbole“; A−/A+. Nur Anzeige (`PgnStyle` in
    `PgnWriter`), Kopieren/Teilen/Speichern bleiben vollständig. Test `GameEditTest.displayStyle`.
  - Schriftgrößen Zugliste/PGN/Engine (8-28 sp) in den Einstellungen; dort auch die PGN-Schalter.
  - Neu aus den Vorbildern: Partie-Menü „Stellung kopieren (FEN)“ / „Stellung einfügen (FEN oder PGN)“
    (Scid vs PC); „Bildschirm anlassen“ während Engine, Abspielen, Spiel (DroidFish/Lichess, Standard an).

- **Runde 16.11. 13 Uhr (Patricks Rückmeldungen + Vorschläge 2,3,5,6,7,9), auf dem Moto G30 geprüft:**
  - **Vorspielen = reine Vorschau:** ▶ zeigt die Engine-Variante Zug für Zug am Brett (`vm.preview`,
    eigenes Brett-Bild), Partie unverändert, Engine rechnet die Ausgangsstellung weiter, am Ende zurück;
    ■ oder Tipp aufs Brett bricht ab. Gerät: Zeit lief 5 s -> 38 s durch, kein „nicht gespeichert“.
  - **＋ Als Variante:** erster Zug bekommt „[%eval 0.2,32] +0.20/32“ (Bewertung/Tiefe sichtbar im Text).
  - **Hash:** höchstens halber RAM (`EngineFeatures.maxHashMb`, auch Grenze im UCI-Dialog); zweite
    Infozeile „Hash 97% von 256 MB · Engine belegt 355 MB (VmRSS aus /proc) · TB-Treffer“. Android teilt
    nichts heimlich kleiner zu: Stockfish bekommt den Speicher oder bricht ab; daher der RSS-Wert.
  - **Lesezeichen-Fenster** (Schublade „★ Lesezeichen“, Tab.Bookmarks): Liste, Suchfeld ab 9 Einträgen,
    ✕ mit Abfrage „Lesezeichen löschen?“.
  - **Symbole statt Wörter** (Übersetzung in 20 Sprachen): PGN-Schalter [ ] ( ) { } ± ⏱ ↗ !?,
    Engine-Knöpfe ▶/■/＋, Zurücknehmen ↶; Name per langem Druck (Meldung) und für TalkBack.
  - **Einstellungen aufgeräumt:** Sprache als Auswahlliste; EINE Schriftgröße (Züge, PGN, Engine
    gemeinsam, in %); PGN-Schalter als eine Symbolzeile; Abschnitt „Zwischenspeicher“ (Baum n/1000,
    Cloud Chessdb/Lichess n/5000); Brett (5 Farben als kleine Bretter, Koordinaten an/aus); Ton beim Zug.
  - Cloud-Kopf zeigt „Cache 219/5000“, Baum-Kopf „Cache n/1000“.
  - **Engine festhalten** (Scid vs PC Lock, Engine-Menü und Schnelltaste 🔒): Engine bleibt bei der
    Stellung, Pfeile/Bewertung nur dort, Kopf „🔒 festgehalten bei 4...Nxe4“.
  - **Bedrohung (Nullzug)** (Menü, Schnelltaste ⚠): andere Seite am Zug, rote Pfeile; nicht im Schach.
  - **Zurücknehmen** beim Spielen (↶ neben „Spiel beenden“): eigener Zug + Antwort, nie vor den Spielstart.
  - **Zug-Ton** (`MoveSound.kt`, selbst erzeugte Klicks, Schlagzug kräftiger, USAGE_GAME). Gerät: beide
    AudioTracks „started“ (dumpsys audio); GEHÖRT HAT ES NIEMAND – Patrick fragen.
  - **Brettfarben** braun/blau/grün/grau/lila (`BoardTheme`, `LocalBoardStyle`), Koordinaten an/aus.
    Figurensätze fehlen (nur cburnett eingebaut).
  - **ECO-Name** der Stellung oben im Züge-Bereich („C67a Spanish: Open Berlin“) aus Scid vs PCs
    `scid.eco` (Asset, 1 MB; einmal umgerechnet nach files/eco-v1.txt). `chess/Eco.kt`, `EcoTest`.

- **Runde 16.11. 16 Uhr (Patricks Antworten auf die Vorschläge + Fehlerliste):**
  - Patricks Wahl: 1) abweichender Zug „Verhalten komplett von DroidFish“; 3) „Aus Fehlern lernen“ NEIN;
    4) Spieler-Info NEIN; 5) Pfeile selbst zeichnen NEIN; 6) Bild/GIF teilen NEIN; 7) Figurensätze + helles/
    dunkles Design JA; Zeitgraph JA plus Kombi Zeit+Bewertung. (2 Zugliste als Tabelle, 8 Blindspiel: nicht
    erwähnt, nicht gebaut.) Zug-Ton und Cloud-beim-Spielen: noch NICHT beantwortet.
  - **Graph beim 2. Analyselauf** (Fehler): wächst jetzt live mit (`EngineFeatures.annotateScores`, Teilkurve
    ohne Verlängerung zum Rand). PC: `LiveUiTest` (Compose-Regel, Oberfläche bleibt stehen wie am Handy).
    Gerät: 2. Lauf 0,2 s vorwärts mit Brett, Kurve wuchs sichtbar, danach 87,3/95,8 % statt 86,3/95,9 %.
  - **Vorschau statisch** (Fehler): die Zeile zeigte 12 Züge, die Vorschau nahm 20 -> Zeile wurde länger.
    Jetzt beide `EngineFeatures.LINE_MOVES` = 12, Bewertung der Zeile während der Vorschau eingefroren.
    Gerät: Bildfolge, Zeile und −7,09 fest, markierter Zug wandert, danach wieder live.
  - **Schriftgröße** der Engine wirkt jetzt auch auf Statuszeile (unter dem Engine-Namen) und Infozeile
    (Tiefe/Knoten/kn/s/Zeit, Hash-Zeile); Angaben brechen nicht mehr innen um („Zeit 1 s“). Gerät: A+ ×5
    geprüft (Umbruch-Korrektur danach nur am PC gebaut). Patrick fragen, ob mit „Statusleiste“ diese Zeilen
    gemeint waren (oder die Zeile unter dem Brett / die Titelzeile).
  - **Züge einfügen wie DroidFish** (Game.addToGameTree): Analyse = neuer Zug als letzte Variante, bekannter
    Zug wird nur verfolgt; beim Spielen gegen die Engine wird der Zug Hauptvariante; Option „Varianten
    verwerfen“ (Einstellungen > Züge, prefs discardVariations) = andere Züge an der Stelle löschen.
  - **Langes Drücken im PGN-Bereich** = DroidFishs Menü „Partie bearbeiten“ (moveListMenuDialog): Partiedaten,
    Kommentar und Bewertung, Eröffnungsname eintragen (ECO/Opening/Variation aus scid.eco), Partie ab hier
    abschneiden, Variante nach oben/unten (`Node.moveVariation`, nächste Verzweigung wie DroidFish), Nullzug.
    Gerät: alle Einträge ausgelöst (hoch/runter bei 24...Qg4 -> Verzweigung Zug 19, Nullzug „(25. --)“,
    abgeschnitten, Eröffnung „E20 Nimzo-Indian: 4.f3 c5 5.d5“). Züge-Bereich behält seinen Zug-Editor.
  - **Zeitgraph** (Graph-Bereich, Schalter ± / ⏱ / ⏱±, auch in Einstellungen > Graph; nur bei Partien mit
    Uhrzeiten): Zeit je Zug als Balken (Weiß hell, Schwarz dunkel), Summe und längster Zug je Seite (antippbar),
    aktueller Zug mit ⏱ Zugzeit, 🕐 Uhr, Bewertung; Kombi = Balken + Bewertungslinie mit Skala rechts (wie
    Patricks Scid-vs-PC-Ansicht „Zeit und Bewertung“). Rechnung `chess/analysis/MoveTimes.kt` = Patricks
    graphs.tcl (GuessIncrement, ClockTimes): `MoveTimesTest` gegen seine 2199 Broadcast-Partien
    (scid-bench/timegraph2/data) alle gleich. Abweichung mit Absicht: fehlende [%clk] lassen nur diesen und
    den nächsten Zug derselben Seite leer (Tcl bricht dort ab). Gerät: alle drei Ansichten, Sprünge geprüft.
  - **Figurensätze + Design** (abends auf dem G30 geprüft, siehe Runde abends): AndroidSVG 1.4 (wie DroidFish), 16 SVG-Sätze
    von DroidFish in `app/src/main/assets/pieces/` (596 KB), `ui/PieceSets.kt` (Bilder je Feldgröße, wie
    DroidFishs PieceSet), cburnett bleibt eingebaut (Vektor). Einstellungen > Brett: Figuren als Springer-
    Paare zum Antippen (Name per langem Druck), Design Wie das System / Hell / Dunkel (prefs themeMode,
    Statusleisten-Symbole passen sich an). Test `ScreenshotTest.pieceSetsAndDesign` (merida geprüft).

- **Runde 16.11. abends (Patricks Antworten: Zug-Ton hörbar; Cloud beim Spielen ausblenden; „Statusleiste“
  = Engine-Status/Infozeile, also so richtig gebaut), auf dem Moto G30 geprüft:**
  - Figurensätze: Auswahl in Einstellungen > Brett (Springer-Paare, Name per langem Druck), merida am Brett,
    großes Bild beim Ziehen scharf. Design Hell/Dunkel/Wie das System umgeschaltet, Statusleisten-Symbole
    passen sich an. Danach zurückgestellt (cburnett, System). APK jetzt 12,7 MB (+AndroidSVG, +596 KB Sätze).
  - Cloud- UND Endspiel-Bereich beim Spielen gegen die Engine ausgeblendet (Hinweistext, keine Cloud-Abfrage);
    nach „Spiel beenden“ wieder da. Gerät geprüft.
  - **Stellung aufbauen** (PLAN 4; Lichess-App board_editor + DroidFish EditBoard): `ui/SetupScreen.kt`,
    Tab.Setup, Zugang Schublade „Stellung aufbauen“ und Partiemenü. Figurenleiste über und unter dem Brett
    (Hand, K D T L S B, Papierkorb; Farbe unten = Farbe unten am Brett), Tippen setzt (gleiche Figur nochmal =
    weg), Ziehen verschiebt jede Figur (BoardView `dragAny`), vom Brett ziehen entfernt. Am Zug ♔/♚, Rochade
    je Farbe (nur wählbar, wenn König und Turm stehen), en passant nur wenn ein Schlag möglich ist. Prüfung
    `chess/BoardSetup.kt` (Könige, Bauern auf 1./8. Reihe, zu viele Figuren, Seite nicht am Zug im Schach) mit
    deutschen Meldungen, FEN darunter (markierbar). Menü: Grundstellung, Brett leeren, Stellung der Partie,
    Brett drehen, FEN kopieren, FEN einfügen. ✓ = neue Partie ab dieser Stellung (fragt bei Ungespeichertem),
    ✕ = zurück. Tests `BoardSetupTest`, `ScreenshotTest.setupPosition`. Gerät: geleert, Könige/Dame gesetzt,
    Dame gezogen (Meldung „steht im Schach“, ✓ verweigert), vom Brett gezogen, Turm h1 + O-O, Schwarz am
    Zug, ✓ -> Partie mit FEN `4k3/8/8/8/8/8/8/4K2R b K - 0 1`. Hinweis: Ziehen bis in die Navigationsleiste
    des Systems wird dort abgebrochen (Figur bleibt auf dem letzten Feld) – vom Brett in die Figurenleiste ziehen.

- **Querformat (16.11. nachts, auf dem G30 geprüft, gedreht von Patrick):** Brett-, Aufgaben- und
  Editor-Bildschirm: ab Breite > 1,3 × Höhe (`isLandscape` in GameScreen.kt) steht das Brett links in voller
  Höhe, rechts Kopfzeile, Infozeile, Bedienzeile und Bereiche; Editor mit Figurenleisten am Brett (Brett 8/10
  der Höhe, wie Lichess). Bilder `ScreenshotTest.landscape` (land-*.png). Andere Bildschirme (Datenbank,
  Einstellungen) sind Listen und bleiben, wie sie sind. `LiveUiTest.setupFollowsChanges`: Editor zeigt jede
  Änderung in der stehenden Oberfläche.

- **Querformat auf dem Gerät (16.11. 23:50):** Brett (Tippen und Ziehen, Engine mit Pfeilen und Varianten),
  Cloud, Editor, Aufgaben (Aufgabe und Zustand danach) im Querformat geprüft. Dabei behoben: Figurenleiste
  des Editors auf hellem Brettfarbton (schwarze Figuren waren im dunklen Design kaum zu sehen), Auswahl auf
  dunklem Brettfarbton mit Rahmen; Markierung der gewählten Figur blieb stehen (Leiste wurde nicht neu
  gezeichnet; `LiveUiTest.setupFollowsChanges` prüft es, Gegenprobe ohne Korrektur schlägt fehl); FEN bricht
  nur vor „w …“ um. ACHTUNG: beim Test „Lösung ansehen“ in den Aufgaben gedrückt -> Patricks Aufgabenwertung
  1204 -> 1181 (−23, zählt wie bei Lichess als nicht gelöst).

- **Ziehen aus der Figurenleiste (17.11., Patrick: „Figuren verschieben wäre interessant, wenn auch Figuren
  außerhalb des Brettes gezogen werden können“), auf dem G30 geprüft:** Figuren beider Leisten lassen sich
  in jedem Modus aufs Brett ziehen (groß über dem Finger wie beim Ziehen am Brett; `PieceDrag` in
  SetupScreen.kt, Feld aus der Lage des Bretts). Die Hand heißt jetzt „Nur ziehen (Tippen aufs Brett bewirkt
  nichts)“. `LiveUiTest.setupDragFromRow` mit echter Ziehgeste. Gerät: Springer aus der Leiste auf e5,
  Bauer auf d4.

- **17.11. 01 Uhr (Patrick), auf dem G30 geprüft:** „Engine belegt … MB“ aus der zweiten Infozeile entfernt
  (samt `engineMemoryMb`); sie lautet jetzt „Hash x % von n MB · TB-Treffer n“. Engine-Name im Engine-Kopf:
  langes Drücken zeigt den ganzen Namen („Stockfish dev-20260902-f5e5c633“).
  Patrick fragte nach weiteren kleinen Engines zum Mitliefern -> Vorschlag Maia-1 (lc0 + Netze), Rodent IV,
  Texel; Antwort/Entscheidung steht aus.

- **19.11. Zeitgraph an Patricks Scid-vs-PC-Stand angeglichen, auf dem G30 mit `Total Chess lichess.si4`
  (120 Partien, liegt auch in /sdcard/Download) geprüft:** Rechnung war schon gleich (Diff gegen Steves r3783:
  GuessIncrement, ClockTimes, Tag-Auswertung identisch). Neu: Bewertung in ⏱± als Treppe (eine Stufe je Zug
  über dem Balken, wie scid-time-graph-r3781.patch), an der Linie „Zeit  Bewertung“ (wie „493 s +0.09“),
  Skala nach der Linie gezeichnet („+10“ lesbar). Zeile über dem Graph („39...Nxd4 ⏱ 1:21 🕐 3:57 +4.79“) auf
  Patricks Wunsch entfernt (steht im Graph und unter dem Brett). Vorschlag mitgelieferte Zeit-Basis
  (1-2.000 Spitzenpartien nur mit [%clk], ~3-5 MB) gemacht, Antwort steht aus. Danach: Rodent IV (gewählt).

- **19.11. Graph-Kopf in EINER Zeile (Patrick: Platz sparen), auf dem G30 geprüft:** Ansicht als ein Knopf
  „⏱± ▾“ mit Auswahlliste (Name per langem Druck), Genauigkeit „♔ 97 %“ ohne Wort (Name per langem Druck),
  nur Fehlerzähler ≠ 0 (antippbar wie bisher), rechts ↻/■; Zeitansicht: „♔ 1:22:49 ⌛ 6:38 ♚ … ⌛ …“, ⌛ springt
  zum längsten Zug. Bricht bei sehr vielen Zählern um (FlowRow), schneidet nichts ab.

- **19.11. Graph-Kopf weiter verkleinert (Patrick):** Genauigkeit und Fehlerzähler ganz entfernt (Genauigkeit
  steht nur noch in den PGN-Tags WhiteAccuracy/BlackAccuracy nach „Partie analysieren“). Über dem Graph genau
  EINE Zeile: Ansichtsknopf (bei Partien mit Uhrzeiten), dann Zeiten (⏱) oder die Fehlerzeile des aktuellen
  Zugs („?? 39...Nxd4 Patzer. Besser war …“, Tipp = bessere Variante), rechts ↻/■. Auf dem G30 geprüft.

- **19.11. abends (Patrick), auf dem G30 geprüft:** Beschriftung an der Linie so groß wie die Bewertung unter dem
  Brett (bodyMedium), Zeit und Bewertung untereinander. Zeitansicht: statt längstem Zug je Spieler „♔Σ1:03:49
  🕐2:59“ = bis zum aktuellen Zug verbraucht / noch auf der Uhr (Name per langem Druck). Bewertungsansicht:
  Fehlerklassen je Seite wieder in der Zeile (nur ≠ 0, „–“ wenn keine), Fehlerzeile des Zugs darunter.
  Zeit+Bewertung: Zeile zeigt nur die Fehlerzeile des aktuellen Zugs – Patrick fragt, wie sie sinnvoll zu nutzen
  ist (Vorschlag: Zeiten wie in der Zeitansicht, Fehlerzeile darunter).

- **19.11. spät (Patrick), auf dem G30 geprüft:** Graph: genau EINE Zeile in allen Ansichten (± Fehlerklassen,
  ⏱ und ⏱± verbraucht/verbleibend je Spieler); die Fehlerzeile „?? … Patzer. Besser war …“ gibt es nicht mehr.
  Unter dem Brett: Uhr und Zugzeit entfernt (zeigte nur eine Seite), rechts nur Bewertung (PGN oder Engine);
  bei laufender Engine dazwischen „[Tiefe] beste Variante“ (prefs lineUnderBoard, Standard an; Einstellungen >
  Engine und Engine-Menü). PGN-Bereich lesbar „1.d4 d5 2.c4“ (PgnStyle.readable/figurines; Schwarz-Nummer nur
  nach gezeigtem Kommentar/Variante), Export bleibt normgerechtes PGN. Test `GameEditTest.readableMoves`.

- **20.11. Rodent IV als zweite Engine (Patrick gewählt), auf dem G30 geprüft:** Quelle nescitus/rodent-iv
  e8d84c8 + `tools/rodent-scidpocket.patch` (RODENT4HOME auch auf Android; 8 MB Stack für die Such-Threads –
  Android gibt std::thread nur ~1 MB, Rodent stürzte bei MultiPV 1 = jedem Spielzug mit SIGSEGV in Widen ab;
  Bosboom-Name in basic.ini). Bauen: `tools/fetch-engines.sh`, `tools/build-engines.sh rodent` (PC + Handy,
  Persönlichkeiten nach engines/src/main/assets/rodent/, App entpackt sie nach filesDir/rodent).
  Größe: librodent.so 0,8 MB (gepackt 0,28 MB), Persönlichkeiten 36 KB, APK 12,75 -> 13,07 MB. Rodents
  Bücher (57 MB, gepackt 36 MB) NICHT mitgeliefert; beim Spielen gilt das App-Buch. Bücher-Analyse: fast nur
  Einzelzüge (3,16 Mio. Stellungen / 3,56 Mio. Einträge), alle 47 Bücher zusammen 1,6 Mio. verschiedene
  Einträge (25,7 MB); Eintrag Gewicht >= 10: 11 MB. Kürzen nach Zugtiefe noch nicht gemessen.
  Oberfläche: Engine-Kopf zeigt „Stockfish ▾“/„Rodent IV ▾“ (Tippen = Wahl, langes Drücken = voller Name;
  der lange Name schnitt vorher das ▾ ab); Einstellungen > Engine: „Engine“ und (nur Rodent) „Persönlichkeit“;
  Spiel-Dialog: Engine-Chips, Persönlichkeit, Elo-Bereich der Engine (Rodent 800-2800, SF 1320-3190).
  Ein gespeicherter Wert je Einstellung („engine“, Optionen von Rodent unter „uci.rodent.*“, Stockfish wie
  bisher „uci.*“). Nebenbei behoben: nach einem Spiel mit Elo-Grenze blieb UCI_LimitStrength an (auch bei
  Stockfish), jetzt aus bei Spielende und Engine-Start. Rodent-Eigenheiten in der App: mit mehreren Threads
  liefert es nur 1-2 der MultiPV-Zeilen -> bei mehr als einer Zeile 1 Thread (`fitThreads`); derselbe Zug
  stand beim Umsortieren kurz doppelt -> ältere Kopie fällt weg (UciEngine, Test mit Skript-Engine,
  Gegenprobe schlägt fehl); Persönlichkeitswechsel leert die Hashtabelle (`UciEngine.clearHash`); einmal
  „bestmove 0000“ bei Elo 1220 -> App nimmt ersten Zug der letzten Variante bzw. rechnet einmal neu.
  Gerät: Wahl im Kopf und in den Einstellungen, Liste der 37 Persönlichkeiten, Analyse (3 Zeilen, ~330 kn/s
  mit 1 Thread, Tiefe 18 bei 4 Threads 1,3 Mn/s), Spiel Tal/Elo 1220/Ponder über 4 Züge, zurück zu Stockfish.
  Tests: `RodentTest` (Persönlichkeiten, Elo-Bereich, Tal bewertet anders, „---“ setzt zurück, 3 Zeilen mit
  1 Thread, kein Zug doppelt). Texel zum Vergleich gemessen: Texel 1.12 arm64 7,6 MB (mit NN-Netz 6,5 MB),
  APK würde ~7 MB größer.

- **20.11. abends Rodent-Bücher und Buchtiefe (Patrick: „nur Züge mit Gewicht ab 25, Begrenzung 12 Züge =
  24 Halbzüge, Buch abschaltbar, Tiefe einstellbar, 0 = aus“; Ziel unter ca. 2 MB), auf dem G30 geprüft:**
  `BookPrune` (chess-Modul, läuft am PC: `./gradlew :chess:pruneBooks --args="25 24 <ein> <aus>"`, von
  `tools/build-engines.sh rodent` aufgerufen) geht vom Anfang alle Buchzüge bis 24 Halbzüge ab (auch schwache,
  damit Abweichungen erreichbar bleiben) und behält nur Einträge mit Gewicht >= 25. Alle 47 Bücher 71,5 MB ->
  0,83 MB; mitgeliefert nur die der Persönlichkeiten + guide.bin/rodent.bin: 38 Bücher, 0,71 MB (guide/low.bin
  wird leer = Partisan ohne Leitbuch). Patch korrigiert Buchnamen in deborah/strangler/swapper/spassky.txt.
  APK 13,07 -> 13,53 MB, Rodent insgesamt +0,78 MB gegenüber 19.11. Einstellung „play.bookMoves“ (0-30,
  0 = aus; alte „play.book“=false wird 0, sonst 12) als Regler im Spiel-Dialog und in Einstellungen >
  Eröffnungsbuch, ein gespeicherter Wert; Text „Eröffnungsbuch (Tal) bis Zug 12“ bzw. „(gm2600)“ bei
  Stockfish. Stockfish nimmt das App-Buch, Rodent sein eigenes (UseBook vor jeder Spielsuche je nach
  Zugnummer, sonst aus; kein Pondern, solange die Stellung nach der erwarteten Antwort noch im Buch ist).
  Gerät: Antwort auf 1.e4 sofort (Buch, 1...c5), Gegenprobe Buch 0 -> 2,26 s; „bis Zug 1“: Zug 1 sofort,
  Zug 2 nach 2,6 s; Regler 0/3/12/30, ohne Rasterpunkte. Tests `BookPruneTest`, `RodentTest.bookOfThePersonality`.
  Einmal in der vollen Testreihe fehlgeschlagen, in 4 Wiederholungen nicht: `UciEngineTest.replacedSearchesStaySilent`
  („info of 3 while 4 is newest“, vermutlich Wettlauf im Test selbst: newest wird vor search() gesetzt,
  während der Reader noch eine Info von 3 ausliefert) – beobachten.

- **20.11. später: Bücher nach ANTEIL statt Gewicht (Patrick: „25 % als Grenze für jede Persönlichkeit“, Morphy
  mit 8 Einträgen war nicht gewollt; Buchgröße darf 2-4 MB sein), auf dem G30 geprüft:** `BookPrune` behält je
  Stellung die Züge mit mindestens 25 % der Gewichte der Stellung, der meistgespielte Zug (auch gleichauf)
  bleibt immer, Gewicht 0 nie; weiter bis 24 Halbzüge. Mitgeliefert 4,67 MB roh, 3,03 MB gepackt; APK 16,10 MB
  (Rodent insgesamt +3,35 MB gegenüber 19.11.). Einträge je Persönlichkeit (eigenes Buch / Hauptbuch): Tal
  5.514 / 22.666, Kasparov 12.646 / 48.395, Karpov 4.312 / 48.395, Morphy 18 / 6.815 (sein Originalbuch hat
  nur 90 Einträge), Partisan 14 / 67.630. Gerät: Tal spielte 1.e4 c5 2.Nf3 d6 3.d4 cxd4 4.Nxd4 Nf6 aus dem
  Buch (am PC mit VerboseBook bestätigt: d6 57 % / e6 42 %, nach 5.Nc3 a6). Der Eintrag davor (Gewicht >= 25)
  ist damit überholt.

- **20.11. abends (?)-Erklärungen und Rodent-Optionen (Patrick), auf dem G30 geprüft:** Rodent standardmäßig
  Threads = 1 („es geht mehr um die Persönlichkeit als um die Spielstärke“; `defaultFor`). Ausgeblendet, weil
  ohne Wirkung in der App: Verbose und Taunting (nur „info string“-Zeilen, die die App nicht zeigt; Taunting =
  Sticheleien laut Handbuch), PrintPv (aus = leerer Engine-Bereich), PersonalityB (nur Rodents Android-Fassung:
  zweite Persönlichkeit für Schwarz, für Engine-gegen-Engine). (?) als `HelpButton` (SettingsScreen.kt) mit
  Erklärung im Dialog: im UCI-Dialog bei Threads, Hash, Skill Level, Move Overhead, TimeBuffer, SyzygyProbeDepth,
  Syzygy50MoveRule, SyzygyProbeLimit, MobilityRebalancing, Personality (`optionHelp`); bei „Persönlichkeit“ in
  den Einstellungen und im Spiel-Dialog (`ChoiceRow(help = …)`). Persönlichkeitstext nach Rodent-Handbuch
  (engines/src/rodent/docs/FinalRodent.pdf): Amanda, Cloe, Deborah, Defender, Grumpy, Partisan, Pawnsacker,
  Pedrita, Preston, Simple, Spitfire, Strangler sind erfunden; Ampere und Dynamic dort nicht beschrieben.
  „---“ heißt auch im UCI-Dialog „keine (Rodent selbst)“. Neue Texte nur de/en (weitere Sprachen später mit
  der KI-Übersetzung).

- **20.11. abends Rodent-Buch im Buch-Bereich (Patrick: „Wenn ich auf den Buch-Tab klicke, sehe ich nichts von
  einem Rodent-Buch“), auf dem G30 geprüft:** Eintrag „Rodent (Persönlichkeit)“ (`OpeningBooks.RODENT` =
  "rodent:", `RodentBooks.of`) in der Buchwahl des Buch-Bereichs und in Einstellungen > Eröffnungsbuch. Zeigt,
  was Rodent nachschlägt: Leitbuch der Persönlichkeit (GuideBookFile), ohne Zug dort ihr Hauptbuch
  (MainBookFile); ohne Persönlichkeit guide.bin/rodent.bin. Folgt dem Persönlichkeitswechsel (`vm.updateBook()`
  in `setOption`). Wird dieser Eintrag beim Spiel mit Stockfish gewählt, spielt Stockfish aus Rodents Buch
  (`pick` über dieselbe Suche). Gerät: Liste zeigt „Rodent (Alekhine)“, Grundstellung d4 51 % / e4 49 %;
  nach Wechsel auf Tal und 1.e4: „Rodent (Tal)“ c5 100 %; Patricks Alekhine wieder eingestellt, Buchwahl
  bleibt „Rodent (Alekhine)“. Test `RodentBooksTest`.

- **20.11. abends PGN-Varianten farbig und Figurenbuchstaben je Sprache (Patrick), auf dem G30 geprüft:**
  PGN-Bereich: Varianten von „(“ bis „)“ in `colorScheme.primary` (blau, wie Scid vs PC), samt Zügen
  (`PgnWriter.write(..., variations)` liefert `VariationSpan`). Buchstaben aus Scid vs PC `tcl/language.tcl`
  (transPieces) in `chess/PieceLetters.kt`: de/no/sv KDTLS, fr RDTFC, es/it RDTAC, nl KDTLP, cs KDVSJ,
  hu KVBFH, tr SVKFA, pt RDTBC; Griechisch weggelassen (8-Bit-Kodierung in Scid vs PC). Gilt überall,
  wo Züge angezeigt werden (`vm.showSan`: Züge, PGN, Engine-Zeilen und -Vorschau, Zeile unter dem Brett,
  Baum, Buch, Cloud, Endspiel, Zugmenüs); Kopieren/Teilen/Speichern bleiben englisches PGN. Gerät:
  „1.e4 e5 2.Sf3 (2.Lc4 Sf6) 2...Sc6“ mit blauer Variante, Engine „3.Sf3 Sxe4 4.Sc3“. Der Schalter „( )“
  stand bei Patrick auf aus – eingeschaltet. Tests `PieceLettersTest`,
  `GameEditTest.lettersOfTheLanguageAndVariationRanges`.
  Dabei `UciEngineTest.replacedSearchesStaySilent` (wackelte): Test setzte „newest“ vor `search()` (Info der
  alten Suche in der Lücke war korrekt) -> jetzt danach, Prüfung „älter als newest“. Zusätzlich in
  `UciEngine` eine Zustellsperre (`deliveryLock`): `search()`/`cancel()` und das Ausliefern einer Info
  schließen sich aus, eine Info einer ersetzten Suche kann nicht mehr nach `search()` ankommen (Lücke
  nach Code; Gegenprobe ohne Sperre in 5 Läufen nicht reproduziert). 6 Läufe grün.

- **20.11. abends Lichess Broadcast wieder aufgenommen (Patrick), auf dem G30 über gnirehtet geprüft:** Zweig
  `broadcast-entwurf` (bacdc2f) nach main gebracht (Konflikte nur Tabs/Schublade/Texte, beide Seiten behalten).
  Schublade „Übertragungen“. Gerät (Total Chess WM-Tour Finale, Game 13 Rapid, live): Turnierliste „Live und
  aktuell“ mit Ort/Bedenkzeit/Spielern; Runde mit Mini-Brettern, Titeln, Wertungen, Uhren (Seite am Zug
  hinterlegt), „läuft“; Partie aufs Brett mit „● Live“ im Kopf, beim letzten Zug; Live-Verfolgung: Züge
  59.Tb4 … 63.De5 kamen von selbst (mit API verglichen); Speichern „Runde als neue Datenbank“ -> neue Basis
  mit 12 Partien (laufende mit *), danach bietet ⋮ auch „in die offene Datenbank übernehmen“.
  Behoben: Ergebnis klebte an der Wertung („2704“+„1“ = „27041“) -> Ergebnis/Uhr rechtsbündig.
  Test `BroadcastClientTest` mit echten Antworten vom 20.11. (src/test/resources/broadcast).
  Danach auf dem Gerät: Rundenwahl ▾ (13 Runden mit Datum, Wechsel auf Game 1 | Blitz), „Ganzes Turnier als
  neue Datenbank“ -> 169 Partien (API-Gegenprobe: 169), „Mehr laden“ hängt die nächste Seite älterer Turniere
  an (Reihenfolge wie die API: Seite 2 reicht bis 06/2024). Basisname jetzt mit Leerzeichen statt „_“ (Gerät:
  „German Chess Amateur Championship 2026 2027 DSAM Group A Round 2“, 8 Partien). Noch offen: Verhalten ohne Netz.
  Auf Patricks Handy liegen dadurch drei Test-Basen (Total Chess Runde 13, Total Chess ganz, DSAM Runde 2).

- **20.11. abends Lichess Masters im Baum (Patrick: Masters/Games oder Mehrfenster? Empfehlung Masters zuerst),
  auf dem G30 geprüft:** `MastersExplorer` (explorer.lichess.org/masters, ohne Konto – /lichess antwortet 401 ohne
  Schlüssel), kompakter Cache 5000 Stellungen (files/masters-cache.txt, Trenner 0x1D/1E/1F, weil Namen Kommas
  haben), folgt dem Cloud-Schalter „beim Server abfragen“. Im Baum als Basis „Lichess Masters“ (Basiswahl ▾,
  `TREE_MASTERS`; ohne offene Basis Knopf neben „Datenbank“), Zeilen wie der Scid-Baum, „Beste Partien“ (15)
  laden die PGN von Lichess und springen zur Baum-Stellung. Gerät: Grundstellung 2.997.412 Partien, e4/d4/Sf3,
  nach 1.e4 c5 627.286; Carlsen–Erigaisi geladen bei 1.e4. Behoben: nach App-Neustart blieb der Masters-Baum leer
  (nur DB-Öffnen/Zug stieß die Suche an) -> TreePanel stößt beim Anzeigen an. Partienzahlen mit Tausenderpunkt
  (tree_games, db_games, files_games, import_done). Vorbild für Lichess Games/Schlüssel: Scid-vs-PC-Fassung
  clouddb/work/l/tcl/tools/cloud.tcl (tokenDialog, Filter, game/export). Test `MastersExplorerTest`.

- **20.11. abends Lichess Games im Baum (Patrick: Technik und Token-Eingabe von der Scid-vs-PC-Fassung abschauen),
  auf dem G30 ohne Schlüssel geprüft:** `MastersExplorer` jetzt für beide Quellen (`ExplorerSource`), Schlüssel
  (prefs „lichessToken“) geht wie in Scid vs PC bei jeder Anfrage als Bearer mit; Games: explorer.lichess.org/lichess
  mit speeds/ratings (Vorgabe blitz,rapid,classical / 2000,2200,2500 wie Scid vs PC), topGames 4, Partie über
  lichess.org/game/export/<id>; Cache-Schlüssel „G:Filter:FEN“ (Filterwechsel verliert nichts). Ohne Schlüssel wird
  nicht gefragt -> Hinweis „… Hier tippen“ (Dialog), 401 -> „nicht angenommen“. Dialog (ui/ExplorerDialogs.kt):
  Erklärung, „Schlüssel anlegen …“ öffnet lichess.org/account/oauth/token/create?description=Scid+Pocket
  (Firefox, geprüft), Feld mit Punkten statt Zeichen. ⚙ im Baumkopf bei Games: Filter-Chips + Schlüssel; dieselben
  Werte in Einstellungen > Cloud. Zählerzeile „Lichess Masters/Games“ (nicht doppelt mit der Baumzeile).
  NICHT geprüft: Antworten MIT echtem Schlüssel (Patrick trägt ihn selbst ein). Test `MastersExplorerTest.gamesNeedAToken`.

- **20.11. abends Lichess Games MIT Patricks Schlüssel geprüft (G30):** Grundstellung 692.113.648 Partien (Kopf zeigt
  „692 Mio. Partien“, CompactDecimalFormat ab 10 Mio., sonst abgeschnitten), Filter Elo 2500+ -> 15.003.069.
  Lichess liefert bei /lichess `topGames` leer (Log: „20 moves, 0 top games“) -> nur Masters zeigt Spitzenpartien.
  Schlüsselfeld lesbar (Patrick: Tippfehler sehen). Elo-Filter als Doppel-Schieberegler wie in Scid vs PC
  (cloud.tcl ::cloud::sliderDraw: Regler = GRENZEN 0,1000,1200…2200,2500,∞, mind. eine Gruppe, Text „1800-2000“/
  „2000+“), Grenzzahlen in zwei versetzten Reihen (eine Reihe überlappte). Auf 2000+ zurückgestellt.

- **20.11. abends mitgelieferte Explorer-Stellungen (Patrick: dieselben ~210 Stellungen wie bei der Cloud-DB auch
  für die anderen Online-Datenbanken), auf dem G30 geprüft:** `tools/prefill-explorer.py` holt für die 215
  Stellungen aus cloud.dat Lichess Masters (ohne Schlüssel) und – nur mit `LICHESS_TOKEN` in der Umgebung –
  Lichess Games mit dem Standardfilter; schreibt app/src/main/assets/books/explorer.dat (Format wie
  `MastersExplorer.encode`, 215 Masters-Einträge, 243 KB). Lichess Eval hatte das schon (cloud-lichess.dat).
  App liest die Datei als Grundstock, eigener Cache hat Vorrang und zählt allein. Gerät mit ausgeschalteter
  Server-Abfrage: 1.c4 aus der Datei (206.316 Partien), 1.c4 a5 -> Hinweis „nicht im Zwischenspeicher“;
  Abfrage wieder an (wie vorher). Games-Teil fehlt noch: Patrick startet am PC
  `LICHESS_TOKEN=lip_… tools/prefill-explorer.py` (Patricks Schlüssel liegt nur im Handy, wird nicht ausgelesen).
  Nebenbei: ScreenshotTest.playWithOwnEngineTime wackelte (prüfte die Nutzeruhr vor ihrem ersten 100-ms-Takt) –
  wartet jetzt 400 ms; der Commit c8954f0 war versehentlich bei roter Testreihe erfolgt, c64f9ea behebt es.

- **20.11. abends Lichess-Games-Stellungen lädt die App selbst (Patrick: Schlüssel steht schon in der App):**
  `MastersExplorer.prefillGames`: beim Start und nach neuem Schlüssel/Filter einmal im Hintergrund die ~215
  mitgelieferten Stellungen für den aktuellen Filter in den eigenen Cache (Merker „explorerPrefill“ = Hash des
  Schlüssels + Filter, nicht der Schlüssel), nur mit eingeschalteter Server-Abfrage. Erste Fassung (1/s) bekam
  nach ~40 Anfragen HTTP 429 und hörte auf -> jetzt 2 s Abstand, bei 429 eine Minute Pause und weiter
  (`ExplorerProblem.TooMany`, im Baum Hinweis „Lichess bremst gerade“). Fortschritt in Einstellungen > Cloud
  („noch n“). Gerät: fertig ohne 429, Cache 272; mit ausgeschalteter Abfrage 1.c4 in Lichess Games (71 Mio.);
  Abfrage wieder an (1.g3 h5 online). tools/prefill-explorer.py bleibt für Masters (Games dort optional).

- **20.11. spät Lichess Masters/Games auch im Cloud-Bereich (Patrick: „wie bei Scid vs PC“), auf dem G30 geprüft:**
  Quellenwahl des Cloud-Bereichs (▾) und Einstellungen > Cloud haben jetzt vier Quellen: Chessdb.cn, Lichess,
  Lichess Masters, Lichess Games (`vm.cloudExplorer`, eigener Zustand – der Baum kann gleichzeitig eine andere Basis
  zeigen; im Baum bleiben Masters/Games ebenfalls wählbar – Patrick fragen, ob dort entfernen). Zeilen, Spitzenpartien
  und Hinweise gemeinsam mit dem Baum (`TreeMoveRows`, `ExplorerGames`, `ExplorerProblemText` in Panels.kt).
  Partienzahlen ab 1 Mio. kurz („3 Mio. Partien“, Kopf wurde neben dem Cache-Zähler abgeschnitten). Gerät: Masters
  (2.997.412 -> „3 Mio.“), Games, zurück zu Lichess Eval (Online). Lichess Games zeigte danach in der Grundstellung
  „2 Mrd.“ statt 692 Mio. – vermutlich ein breiterer Filter; nicht nachgeprüft, Patrick benutzte das Handy.
- **Vorschlag mitgelieferte Turnier-Basis (Patrick, noch nicht entschieden):** Candidates 2026 Open/Frauen (56+56),
  Tata Steel 2026 Masters/Challengers (91+91), Norway Chess 2026 Open/Frauen (45+50), Sinquefield Cup 2026 (48),
  GCT Finals 2026 (17), Grand Swiss 2025 Open/Frauen (638+308) = 1.400 Partien, ~6,5 MB PGN, alle mit [%clk] und
  [%eval] je Zug (bis auf 7). Lichess-IDs: BLA70Vds xj4qM8Nw 3COxSfdj Ee0xddnN kDQUxYbE NjcX8cBn 2sMqschv e5GlrSdz
  vSyxclHS NPYDsod4 (PGN: /api/broadcast/ID.pgn). WM Gukesh–Sindarov ab 24.11. evtl. später.

- **20.11. spät Partienzahlen ab 1 Mio. (Patrick: „die ersten 4 Ziffern und dann K, M oder G, z. B. 1,234M“):**
  `shortCount` in Panels.kt: unter 1 Mio. ausgeschrieben („997.412“), darüber 4 Ziffern abgeschnitten (nicht
  gerundet) + M/G („1,234M“, „692,1M“, „1,240G“), im Baumkopf, im Cloud-Kopf und in den Zeilen. Test
  `MastersExplorerTest.shortNumbers`. Auf dem Gerät NICHT geprüft (Patrick benutzte das Handy; Stand gesichert
  bei 90 % des Nutzungsvolumens).

- **20.11. spät mitgelieferte Basis „Spitzenturniere 2025/26“ (Patrick einverstanden):** `tools/make-lichess-top.sh`
  lädt /api/broadcast/<id>.pgn der 10 Lichess-Turniere (Grand Swiss 2025 Open/Frauen, Tata Steel 2026 Masters/
  Challengers, Candidates 2026 Open/Frauen, Norway Chess 2026 Open/Frauen, Sinquefield Cup 2026, GCT Finals 2026)
  und importiert sie mit tools/hosttest.sh nach build/extra-assets/bases/TopTournaments.s?4: 1.400 Partien,
  6,4 MB PGN -> sg4 4,9 MB; APK 17,3 MB. Name in der Datenbankliste „Spitzenturniere 2025/26“ (bundled_top).
  Volle Testreihe grün; auf dem Gerät prüft Patrick selbst (bat darum).

- **20.11. spät Zeitgraph-Farben (Patrick: schwarze Balken kaum zu erkennen; hell-/dunkelblau, Bewertungslinie
  muss sich unterscheiden):** Balken Weiß 0xFF90CAF9, Schwarz 0xFF1565C0 mit Rand 0xFF64B5F6, Bewertungslinie und
  ihre Skala grün 0xFF76FF03 (vorher hellblau). Am PC per Bildschirmfoto geprüft (graph-time-score.png), installiert;
  auf dem Gerät schaut Patrick selbst.

- **21.11. Bewertungsgraph wie „Zeit und Bewertung“ (Patrick: Linie soll gleich verlaufen, helle Fläche verdeckte
  die Punkte):** `ScoreGraph` zeichnet jetzt Bauerneinheiten als Treppe mit derselben Skala (`scoreScale`: mind.
  −1..+1, ganze Bauern, höchstens ±10), grün, Skala rechts, Wert am orangen Strich; statt der hellgrauen
  Gewinnchance-Fläche nur ein Schleier zwischen Treppe und 0. Antippen nahe eines Punktes trifft weiter genau ihn.
  Am PC per Bildschirmfoto (graph.png) geprüft, installiert; Gerät schaut Patrick selbst. Grün danach gedämpft
  (0xFF9CCC65 statt 0xFF76FF03, Patrick: „etwas zu grell“), in beiden Ansichten.

- **21.11. Zugbewertung als Abzeichen am Brett (Patrick, mit Lichess-Bildern):** `BoardView(moveGlyph)` zeichnet
  auf dem Zielfeld des aktuellen Zugs einen Kreis rechts oben mit weißem Rand und Zeichen: ?? rot, ? orange,
  ?! blau (wie die Graph-Punkte), ! grün, !! dunkelgrün, !? pink. Quelle (`moveGlyph` in GameScreen.kt): zuerst
  $1-$6 aus der PGN, sonst die Einstufung aus den Bewertungen vor/nach dem Zug wie im Graph (Lichess-Partien haben
  keine Zeichen, nur [%eval]). Nicht während einer Engine-Vorschau und nicht während der Gleitanimation. Am PC
  geprüft (board-glyph.png: „??“ auf Sb5), installiert; Gerät schaut Patrick.

- **21.11. Statistik im Graph (Patrick: Toggle neben den Fehler-Knöpfen, Genauigkeit und Ø Zentibauerverlust wie
  Lichess):** Schalter „Ø“ (PgnSwitch, Name per langem Druck) vor ↻, nur mit Bewertungen; Kästchen oben links im
  Graph (beide Ansichten mit Bewertung): „Genauigkeit ♔ x % ♚ y %“ / „Ø Zentibauerverlust ♔ a ♚ b“ mit
  `Analysis.gameAccuracy`/`averageCentipawnLoss`. Achtung: die Formeln brauchen die Bewertung AB DER
  AUSGANGSSTELLUNG – erste Fassung ohne sie ordnete die Züge der falschen Seite zu (99 %/99 %); jetzt 0,15 vorn.
  Testpartie Denby–Yim: 86 %/96 %, 58/26. Einstellung „Statistik im Graph“ (prefs graphStats) auch in
  Einstellungen > Graph. Bildschirmfoto graph-stats.png. Installiert; Gerät schaut Patrick.

- **24.12. Bildschirmfoto-Durchsicht (`/home/pg/Projekte/scid-pocket-screenshots/1/`, Fotos als „20261121-0357“
  benannt; Fotos älter als der Bau vom 21.11. 01:06 gelten als erledigt):** umgesetzt und am PC per
  Bildschirmfoto/Test geprüft, auf dem G30 NICHT (ZT3226NHSC war nicht angeschlossen; ein anderes Moto G30
  ZY32BPZBX8 ohne Scid Pocket hing am PC – nicht angefasst):
  - 20261130-2257 Genauigkeit „vertauscht“: Zahlen stimmten, aber auf dunklem Grund wirkt ♚ weiß. `sideKing()` in
    Panels.kt tauscht die Zeichen bei heller Schrift (Graph-Kasten immer); überall für Seiten-Könige benutzt.
  - 20261123-2151 Datenbank als Baum öffnen: 🌳 an jeder Basis der Datenbankliste (`vm.openAsTree`,
    `openBundledAsTree`), Baum-▾ zeigt die gewählte Basis auch, wenn sie nicht unter „zuletzt“ steht.
  - 20261123-2158 Training: Analysebrett fragt nicht mehr „Änderungen verwerfen?“; geänderte Partie wird beiseite
    gelegt (`puzzleStash`) und mit „Zurück zum Training“ wiederhergestellt (weiter als geändert markiert).
  - 20261123-1721 / 20261121-0400: „Aufgaben“ heißt „Training“; Seitenmenü 🧩 Training, 🔖 Lesezeichen.
  - 20261121-1659: ⋮-Menü ohne Neue Partie/Stellung aufbauen/Gegen die Engine spielen (stehen im Seitenmenü).
  - 20261123-1715: Schalter „Zugbewertung am Brett“ (prefs moveBadges) in Einstellungen > Brett.
  - 20261123-1732: Suchfeld oben in den Einstellungen (`vm.settingsQuery`, filtert nach Name/Erklärung/Wahl/
    Abschnitt); Einstellung „Zuganimation“ Aus/Schnell 80/Normal 150/Langsam 300 ms (prefs moveAnimationMs, BoardStyle.slideMs).
  - 20261121-0117: BroadcastName/BroadcastURL/GameURL/ChapterURL/StudyName/ChapterName im PGN-Bereich ausgeblendet
    (`PgnStyle.hiddenHeaders`), gespeichert und kopiert wird alles.
  - 20261121-0357/20261124-2044: Stockfish spielt nie aus dem Buch, das Rodents Persönlichkeit folgt (dann gm2600,
    `OpeningBooks.playBook`); Anzeige im Spiel-Dialog entsprechend.
  - 20261121-0403: Buchwahl bietet alle Rodent-Persönlichkeiten mit eigenen Büchern („Rodent (Tal)“, je Bücherpaar
    einmal); der Eintrag, der der Persönlichkeit folgt, heißt „Rodent (X) – folgt der Persönlichkeit“.
    Endspiel-Dialog: „Eigene Dateien laden … (.rtbw, .rtbz)“ (mehrere Dateien, `vm.importSyzygy`) – kopiert in den
    benutzten Ordner, wenn beschreibbar, sonst nach Android/data/…/files/syzygy und nimmt diesen.
  - 20261123-1720: Pfeilfarben „Bester Zug schwarz, andere grau“ (`ArrowMode.Mono`), auch im Engine-Menü und Schnellknopf.
  - 20261123-1723: Engine aus -> Zeile unter dem Brett zeigt den Ausschnitt der Zugliste um den aktuellen Zug
    (Patrick 24.12.: davor und danach je 2–4 Halbzüge, je nach Platz; aktueller Zug fett), `vm.moveWindow(k)`,
    GameScreen misst k = 4, 3, 2 mit TextMeasurer. Am PC: „10...Nb6 11.Bg5 h6 **12.Bd2** Ng8 13.g4 h5“.
  - Handytest 25.12. auf dem zweiten Moto G30 (ZY32BPZBX8, Patrick hatte es zum Prüfen angeschlossen): 🌳 öffnet
    Basis als Baum, Zugausschnitt „6...h6 7.Sbd2 Sd7 **8.Sb3** g5 9.a4 Lg7“, Lichess-Links weg, Könige im Graph-Kasten
    richtig, Pfeile schwarz/grau, Training → Analysebrett ohne Rückfrage und Partie zurück, ⋮-Menü ohne Doppelte,
    Suche (Anim, Buch, Zugbewert, Syzygy), alle Rodent-Bücher, Syzygy-Import (KQvK aus Download → files/syzygy, in Gebrauch).
    Dabei behoben: „Eigene Dateien laden …“ stand unter der langen Ordnerliste, jetzt gleich unter der Statuszeile.
  - Patrick 25.12.: Ist unten der Engine-Bereich offen, stünde die beste Engine-Zeile doppelt; dann zeigt die Zeile unter
    dem Brett ebenfalls den Zugausschnitt (InfoBar: `enginePanel`), Bewertung rechts bleibt. Bei anderen Bereichen wie bisher
    die Engine-Zeile „[Tiefe] …“ (abschaltbar), Engine aus → Zugausschnitt.
  - Patrick 25.12.: Darum steht die Tiefe nur noch in der Infozeile unten im Engine-Bereich; die war labelSmall (11 sp).
    Jetzt Engine-Schriftgröße − 1 sp (Standard 13 sp gegen 14 sp der Varianten), wächst mit A+/A− der Engine mit.
  - 20261123-1727 „neuer Zug überschreibt“: kommt vom Schalter „Varianten verwerfen“ (bei Patrick an) – nichts geändert.
  - Offen: 20261119-0003 Wertungsänderung in den ✓-Kästchen (älteres Foto, nur auf Wunsch).
  - Bau: System-CMake ist jetzt 4.5.1 (scidcore/build.gradle.kts angepasst).

- **25.12. Bereich „Übertragung“ (Broadcast) direkt unter „Cloud“ im ▾-Menü (Patrick: „wie in Scid vs Qt“),
  auf dem G30 ZY32BPZBX8 über gnirehtet geprüft:** `Panel.Broadcast` nach `Panel.Cloud` (Wahl per Name gemerkt, also
  ohne Verschiebung). `BroadcastPanel` in `ui/BroadcastScreen.kt` benutzt dieselben Teile wie das Seitenmenü
  „Übertragungen“ (bleibt, große Ansicht; gleicher Zustand `vm.broadcast`), nur enger (Mini-Bretter 56 dp). Aus Scid vs
  Qt (`scid-qt6/src/cloudbroadcast.cpp`) dazu: Suche bei Lichess (🔍, `/api/broadcast/search`, „Mehr laden“),
  Turnierteile der Gruppe („Open A/B“) im Runden-▾, ♟ Partien der Runde / 🏆 Spieler mit Rangliste
  (Pl., Elo, Pkt./gespielt, Leistung, +/-; `/broadcast/{id}/players`), Spieler antippen → Platz/Punkte/Leistung/Elo und
  seine Partien je Runde (Farbe, Ergebnis, Gegner, +/-; `/broadcast/{id}/players/{fideId|Name}`), Partie antippen →
  aufs Brett (läuft sie noch, wird sie live verfolgt). Monatsdateien (database.lichess.org, zstd, hunderte MB)
  NICHT übernommen – auf dem Handy unpassend. Bereichsname zu lang für die Zeile → `TextAutoSize` statt Abschneiden.
  „● Live“ im Kopf nur noch bei laufender Partie. Fehlen Leistung/+/- in der Spielerantwort (TCEC), gelten die der Liste.
  Gerät 25.12.: Liste live, TCEC Runde 21 → Renegade–Raphael live: 10...Dd7 und 11.O-O kamen von selbst, Uhren liefen;
  🏆 Cinder 14/20 Lstg. 3746 → Partie gegen Heimdall geladen (1-0, nicht mehr „Live“); Suche „Carlsen“ → London
  Classic, Total Chess; Seitenmenü zeigt denselben Stand, Zurück schließt die Suche. Bildtest
  `ScreenshotTest.broadcastPanel` (broadcast-panel-list/-round/-players/-player.png) mit echten Antworten vom 25.12.
  (src/test/resources/broadcast: search, tour, players, player).

- **25.12. Zugklang aus Scid vs Qt (Patrick: „ich glaube, er ist besser – erst ausprobieren und hören“):**
  `res/raw/qt_move.wav`/`qt_capture.wav` = `scid-qt6/resources/sounds/move.wav`/`capture.wav` (eigene Synthese von
  Dezember 2026, tools/gen_sounds/gen_move_sounds.py dort, GPL; 16 bit Stereo 44,1 kHz, 161/241 ms). `MoveSound` liest
  WAV selbst (`readWav`, Test `MoveSoundTest`) und spielt per AudioTrack (Medienlautstärke wie bisher). Einstellung
  „Zugklang“ (Einstellungen > Züge, unter „Ton beim Zug“, prefs soundStyle): „Tick-Tack (Scid vs Qt)“ = Vorgabe,
  „Kurzer Klick (bis 12/2026)“ = der bisherige; die Wahl spielt den Schlagklang einmal zum Vergleich. G30: Wahl und
  Züge (1.e4 d5 2.exd5) spielen beide Klänge ohne Fehler; das Hören selbst macht Patrick.

- **25.12. Scid-Kern jetzt aus Scid vs Qt (Patrick: „Ja, einbauen“), am PC und auf dem G30 ZY32BPZBX8 geprüft:**
  `scidcore/src/main/cpp/scid/` = Kern von `../scid-qt6` (Commit in `scidcore/SCID-VERSION`), also Scid vs PC r3775 mit allen
  Korrekturen der Durchsicht vom Dezember. Holen: `tools/update-scid-core.sh qt [COMMIT]` (nur Eingechecktes), dort weiter
  nichts von Hand ändern. Behoben in der App: `1.e4{gut}e5` ohne Leerzeichen, falscher Zug in einer Variante warf die Hauptpartie
  weg, `exd6e.p.`, mehrere Kopffelder je Zeile, Kommentare über 16.000 Zeichen, 256 Varianten an einem Zug, Name mit vielen
  Kommas (Speicherfehler), beschädigte Basen, Schreibfehler. Schon umgewandelte PGN-Dateien mit so etwas neu umwandeln.
  - `scid_api.cpp`: Suche prüft Namensnummern (Absturz bei beschädigtem Index), `}` im Kommentar beendet ihn nicht mehr,
    fehlgeschlagenes Anhängen zählt keine Partie, `FlushAll` meldet Fehler.
  - Prüfen: `tools/hosttest.sh selftest <leerer Ordner>` (9 Fälle). 9 eigene Basen und jede 10. Partie der Millionbase29: PGN-Ausgabe gleich wie mit
    r3775; compare-tcscid/-tree/-search, roundtrip gleich; 400 zufällig beschädigte Basen mit Speicherwächter ohne Absturz.
  - **Zugliste und PGN-Bereich ohne Links:** Compose legt je Link ein eigenes Element an; 256 Varianten = 31 s Stillstand
    (ANR) auf dem G30, jetzt rund 0,5 s. Tippen läuft über `MoveText.spanAt`; Links gibt es nur noch bei
    eingeschaltetem TalkBack (`touchExploration()`, mit TalkBack NICHT geprüft). Test `LiveUiTest.tapsInMoveListWithManyVariations`.
  - Nach jeder Änderung an C++ (auch nach einem Zusammenführen) zuerst `tools/hosttest.sh`: Die App-Tests benutzen die
    PC-Bibliotheken in scidcore/build/host; veraltet endet der Testlauf mit „exit value 139“ (truncatedSyzygyFile).
  - Bericht 46 (Bücher/Endspiel) in Scid vs Qt geprüft: KEINE Folgen für die App. Sie benutzt polyglot/, probe.cpp und
    recog.cpp nicht (nur ungenutzte Header), Buchschlüssel prüft das En-passant-Feld (`TextIO.fixupEPSquare`), Buchzüge
    werden nach genauen Gewichten gewählt, Bücher nicht bearbeitet, Syzygy-Abfrage nicht bei Rochaderecht.

- **25.12. Übertragung: Reiter und Suche über das Programmfenster (Patrick), auf dem G30 geprüft:** Reiter „Aktuell“ /
  „Vergangen“ (`vm.broadcast.listPast`) im Bereich neben „Übertragungen“, im Seitenmenü-Bildschirm in eigener Zeile
  darunter (neben ☰ kein Platz); „Vergangen“ zeigt nur vergangene + „Mehr laden“. 🔍 öffnet `BroadcastSearch` über das
  ganze Programmfenster (in AppRoot über dem Bildschirm, Scaffold-Abstände: Statusleiste mit Uhrzeit bleibt frei –
  Patrick; erste Fassung als Dialog überdeckte sie), Tastatur schiebt die Liste hoch (`imePadding`). Treffer beim
  Tippen: **Lichess findet nur ganze Wörter** (25.12. per curl: „Carlsen“ 24, „Carlse“ 0, „Gron“ 0, „Groningen“ 24),
  darum sofort Wortteile in den schon geladenen Turnieren (Name, Spieler, Ort; `searchResults`), Lichess nach 400 ms
  Tipppause dazu, ohne Doppelte. Hinweis dazu oben in der Liste (unten zog er die Liste beim Nachladen ans Ende).
  Gerät: „Gron“ → Groningen Open A sofort, „Groningen“ → 7+ Turniere; Treffer öffnet das Turnier im Bereich; Zurück
  schließt erst die Tastatur, dann die Suche. Bild broadcast-panel-past.png.

- **25.12. Reiter als Schalter (Patrick: aktuelle und vergangene zugleich; nie beide aus, „Anfänger wundern sich“):**
  `showCurrent`/`showPast`, beide an = alles mit Zwischenüberschriften (Start), einer aus = nur der andere Teil; der letzte
  angeschaltete bleibt an, Antippen zeigt „Aktuell oder Vergangen bleibt an – sonst wäre die Liste leer.“ Die Suche 🔍 sucht
  immer in beiden (Hinweis oben in der Suche sagt es). G30: beide → nur Vergangen → Vergangen abschalten verweigert mit
  Hinweis → Aktuell wieder an. Bild broadcast-panel-both.png. Dabei gefunden: nach dem Umschalten blieb die Liste an ihrer
  Stelle, der neu eingeblendete Teil stand oberhalb (wirkte wie „Tippen tut nichts“) → Liste springt nach jedem Umschalten
  an den Anfang (G30: nur Vergangen → beide → nur Aktuell → beide, oben jeweils der richtige Teil).

- **25.12. Pfeil-Vorschau beim Halten (Scid vs Qt `tree/hoverArrow`, Patrick):** In Baum, Buch und Cloud (auch Lichess
  Masters/Games) spielt kurzes Tippen den Zug wie bisher; Halten zeigt den Zug als violetten Pfeil (#b000b0 mit hellem Rand,
  über allen anderen Pfeilen), Wischen mit gehaltenem Finger lässt ihn mitwandern (kurzer Tick je Wechsel), Loslassen blendet
  ihn aus und spielt nichts; beim Halten rollt die Liste nicht. Code `ui/MovePreview.kt` (`MovePreviewList`, `movePreviewRow`;
  Geste im Initial-Durchgang, damit Klick und Rollen nichts bekommen), `vm.movePreview`, `BoardView(previewArrow)`.
  Schalter `holdArrow` „Pfeil beim Halten zeigen“ (Standard an) in den ▾-Menüs von Baum, Buch, Cloud und in Einstellungen →
  Cloud. Engine-Liste unverändert (Pfeile stehen dort schon; langes Drücken bricht weiter um). Endspiel-Bereich nicht
  einbezogen. Geprüft auf dem Moto g(10) ZY32CMVJL8 (das G30 ZY32BPZBX8 war nicht angeschlossen): Buch d4 → Sf3 → c4,
  Baum Masters e4 → f4 ohne Rollen, Loslassen spielt nichts, Tippen spielt e4, aus = alter Zustand, Schalter in Einstellungen.

### Werkzeuge (neu)
- **Bildschirmfotos am PC:** `./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*'` zeichnet
  alle Bildschirme (Robolectric + Roborazzi, Größe des Moto G30) nach `app/build/shots/*.png`, mit
  echter Datenbank (`libscidjni.so` für den PC aus `tools/hosttest.sh`) und echter PC-Engine.
  Vor jeder Arbeit an der Oberfläche benutzen und die Bilder ansehen.
- **Handy fernsteuern:** `tools/phone.sh shot|tap|tapx|long|texts|sq|drag` (siehe Kopf der Datei).
- `tools/fetch-engines.sh`, `tools/build-engines.sh [host|android|all]`, `tools/backup.sh`,
  `tools/gen-tl-table.tcl` (Vergleichswerte aus dem Tcl-Code von Scid vs PC).
- Module: `chess` (Regeln, PGN, `analysis/Analysis.kt`), `uci` (`UciEngine`), `scidcore`, `engines`, `app`
  (`AppViewModel`, `EngineFeatures`, `ui/GameScreen|Panels|BoardView|DatabaseScreen|Dialogs`).

### Funde
- Scid vs PC liest Tags nicht, deren Wert auf der nächsten Zeile steht (`[Opening\n"..."]`, so in
  `/home/pg/Downloads/Schach/pgn/lichess_broadcasts.pgn`): aus 52 Partien werden 57. Nur mit dem Kern
  (hosttest) gesehen, NICHT in der GUI nachgewiesen. Der eigene Kotlin-Leser liest sie richtig.

### Als Nächstes (Stand 20.11.2026 abends – Übergabe an neuen Chat)
Stand: alles committet auf `main` (kein Remote, kein Push), volle Testreihe grün, Backup 20.11. 20:59.
Kurzliste erledigt/offen auch in TODO.md (bei jedem Schritt mitpflegen, nach jedem Schritt committen + Backup).
Weitergabe-APK: `/home/pg/Projekte/ScidPocket.apk` (Kopie von app-fast.apk, ~16 MB, Debug-Schlüssel) –
nach jedem Stand, den Patrick verschicken will, neu kopieren.
1. **Mehrere Bereiche gleichzeitig auf großen Handys/Tablets** (Patrick 20.11., nächster Schritt): statt Brett +
   ein Bereich auch 3 oder 4 Bereiche auf dem Bildschirm, frei wählbar (z. B. Brett, Engine, Graph, Baum).
   E25 (Brett oben, wischbare Bereiche, Schublade) gilt für kleine Handys weiter; das Querformat ist schon da
   (Brett links, Rest rechts – GameScreen). Mit Patrick klären: ab welcher Breite automatisch, Wahl je Fenster,
   Einstellung „Bereiche nebeneinander“. Testen: Querformat des G30 und ein Tablet-Emulator (Robolectric-
   Bildschirmfotos mit Tablet-Größe).
2. Texel als dritte Engine (7,6 MB) – Patrick entscheidet. Danach evtl. Maia-1 (lc0 + Netze).
3. **Mitgelieferte Datenbank mit Uhrzeiten** (Vorschlag, Patrick hat noch nicht entschieden): 1-2.000 klassische
   Spitzenpartien aus Lichess-Übertragungen nur mit [%clk], ~3-5 MB. Testbasis: `/home/pg/Projekte/Total Chess lichess.si4`.
4. Weiter aus PLAN.md: App-Symbol, README, weitere Sprachen (KI-Übersetzung, „# ====== AI translated ======“;
   neue Texte gibt es nur de/en), Aufgaben-Statistik/Serie/Sturm.
5. Stellung aufbauen: Zugnummer/50-Züge-Zähler. Broadcast ohne Netz prüfen (gnirehtet aus – mit Patrick).
6. Kleinigkeiten: Tastatur-Taste „Suchen“ im Feld Ereignis prüfen; ältere Text-Knöpfe durch Symbole ersetzen.
Hinweise: Aufgaben am Gerät nur ohne „Lösung ansehen“ testen (senkt Patricks Wertung). Graph-Kopf und Zeile
unter dem Brett bewusst je EINE Zeile. Handy: nicht fragen, ob frei – per adb selbst nachsehen; Patrick benutzt
es zwischendurch (dann nichts antippen). Lichess-Schlüssel steht in der App (prefs „lichessToken“) – nie auslesen.
Auf dem Handy liegen drei Broadcast-Test-Basen (Total Chess Runde 13 / ganz, DSAM Runde 2).

## 0. ZWISCHENSTAND (hier weitermachen)

### Baustufe 1: fertig und auf dem PC geprüft
- `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ./gradlew assembleDebug testDebugUnitTest :chess:test`
  läuft durch. APK: `app/build/outputs/apk/debug/app-debug.apk` (12 MB, nur arm64-v8a).
- NDK 30.0.16248370 (`/home/pg/Android/Sdk/ndk/`), CMake 4.4.4 des Rechners. Kern + JNI bauen
  für arm64 ohne Änderung am Scid-Code.
- Scid-Kern r3775 unverändert in `scidcore/src/main/cpp/scid/` (`tools/update-scid-core.sh`).
- Eigene C++-Schicht `scidcore/src/main/cpp/jni/scid_api.*` (Klasse `scidapi::Db`), JNI
  `scid_jni.cpp`, Kotlin `ScidDatabase.kt`. PC-Testprogramm: `tools/hosttest.sh info|list|pgn|pgns|dump|all`.
- **Abnahme "gleiche PGN-Ausgabe wie Scid vs PC": bestanden.** `tools/compare-tcscid.sh <basis> [n]`
  (tcscid r3772 aus `scid-bench/pgnsemi/orig/`): lichess 1000, Bundesliga_all 1000,
  Millionbase29 2000, Caissabase 2000 Partien: Byte für Byte gleich.
- **Massentest PGN-Leser: bestanden.** `tools/masstest.sh <basis>[:schritt] ...`: 110.026 Partien
  (lichess komplett, Bundesliga_all, matein2, tactics, endings) und 96.563 Partien aus
  Millionbase/Caissabase: 0 Probleme (keine Warnung, Halbzugzahl = Index).
- `chess`: DroidFish-Regeln unverändert (+ Ersatzklasse `org.petero.droidfish.R`), `GameTree.kt`,
  `PgnReader.kt` (Varianten, Kommentare, NAGs); 9 Tests grün.
- `app`: `MainActivity` (Navigation mit 5 Bereichen; Analyse/Aufgaben/Einstellungen als
  "Kommt in Baustufe N"), `AppViewModel`, `ui/BoardView` (Lichess-Aussehen wie Maia Chess:
  Schema "brown", Figuren cburnett, Zugpunkte, Schach-Markierung; Vorlage
  `ref/maia-chess-android/third_party/chessground`), `ui/GameScreen` (Zugliste antippbar,
  vor/zurück, Brett drehen, Züge per Tippen eingeben), `ui/DatabaseScreen` (Dateibrowser mit
  "Zugriff auf alle Dateien", Partieliste seitenweise). Texte Deutsch/Englisch.
- Große echte Basen zum Testen: `/home/pg/Downloads/Schach/scid SI4/` (Millionbase29 2,9 Mio.,
  Caissabase 3,9 Mio., Bundesliga_all, ...). Pfad enthält ein Leerzeichen.

### Gerätetest Baustufe 1 auf dem Moto G30: BESTANDEN (14.11.2026, ca. 16:40-16:50)
- Start ohne Absturz, Brett/Figuren richtig (Bilder in `shots/`, nicht im Git).
- JNI läuft: `lichess.si4` (60.161) und Caissabase (3.855.166 Partien, 614 MB, liegt als
  `/sdcard/scid/Caissabase.s?4` auf dem Handy) öffnen sich; Start + Öffnen + Partie laden 0,64 s;
  Liste rollt flüssig (5 % verzögerte Bilder, 90. Perzentil 18 ms); Speicher 115 MB bei Caissabase.
- Dateibrowser, Knopf "Zugriff auf alle Dateien erlauben" (öffnet die richtige Systemseite),
  Fehlermeldung bei fehlender Datei, Zugeingabe per Tippen, Zugpunkte, Schach-Markierung: geprüft.
- **Wichtigster Fund:** Auf ARM ist `char` vorzeichenlos, Scid sortiert Namen aber mit
  vorzeichenbehaftetem `char`. Folge war Scid-Fehler 152 beim Öffnen von Basen mit Umlauten
  (genau das Problem, das Scid on the go in `strtree.h:484` nur abgeschaltet hat). Lösung:
  `add_compile_options(-fsigned-char)` in `scidcore/src/main/cpp/CMakeLists.txt`. NIE entfernen,
  sonst wären auf dem Handy geschriebene Namensdateien für den PC falsch sortiert.
- **Zum Testen immer die Bauart `fast` nehmen** (`./gradlew assembleFast`,
  `app/build/outputs/apk/fast/app-fast.apk`, 1,3 MB, optimiert, Debug-Schlüssel). Die Debug-Bauart
  ruckelt stark (60 % verzögerte Bilder) und sagt nichts über die echte Geschwindigkeit.
- Testaufruf: `adb -s ZT3226NHSC shell am start -n io.github.patrickric.scidpocket/.MainActivity --es open /sdcard/scid/lichess.si4 --ei game 5`;
  Berechtigung für Tests: `adb -s ZT3226NHSC shell appops set --uid io.github.patrickric.scidpocket MANAGE_EXTERNAL_STORAGE allow`.
- Bekannte Lücken der Oberfläche: kein Sprung zu einer Partienummer (in großen Basen nötig),
  Figuren nur tippen (nicht ziehen), Umwandlung immer Dame.

### Baustufe 2, schwieriger Teil: si4 SCHREIBEN ist fertig und auf dem PC geprüft
- `scid_api.cpp`: `Db::create`, `Db::saveGame(index|-1, pgn, &warnungen)`, `Db::setFlag`; JNI und
  Kotlin (`ScidDatabase.create/saveGame/setFlag`, `SaveResult`) sind ergänzt und bauen.
  Auf dem Gerät noch nicht gelaufen (wie alles).
- Ablauf nach `sc_savegame`/`sc_game_save` aus `tkscid.cpp`, aber mit sichererer Reihenfolge der
  Plattenzugriffe: Partiedatei (+Flush) -> Namensdatei (erst als `<basis>.tmp.sn4`, dann `rename`)
  -> Indexeintrag -> Indexkopf. Begründung in ENTSCHEIDUNGEN.md E22.
- **Prüfungen (alle bestanden):**
  - `tools/roundtrip.sh <basis> [schritt]`: lesen -> in NEUE Basis speichern -> lesen -> vergleichen,
    danach neue Basis mit tcscid vergleichen. Gleich für lichess (3009), Bundesliga_all (3325),
    Millionbase29 (4838), Caissabase (11648 und 4819), tactics (928).
  - Ersetzen, Anhängen, Löschmarkierung von Hand (`hosttest save|flag`), danach lädt tcscid alle
    Partien ohne Fehler; Umlaute, `\"` in Tags, `[%eval]`/`[%clk]`-Kommentare und Varianten bleiben erhalten.
  - Abbruchtest: Schreibprozess 12-mal mit `kill -9` beendet, Basis danach jedes Mal vollständig
    lesbar (hosttest und tcscid). Das ist KEIN Stromausfall-Test (kein fsync).
- **Fund im Scid-Kern (auch in Scid vs PC r3772 mit tcscid nachgewiesen, NICHT in der GUI):**
  Die Zeichensatz-Erkennung des PGN-Parsers rät je Partie. Bei Partien mit wenigen Sonderzeichen
  rät sie falsch und verfälscht gültiges UTF-8. Beispiel: Caissabase Partie 1184000 (von 0 gezählt),
  `[White "Kristinsson, Jón"]`: nach `sc_game import` oder `sc_base import file` steht in tcscid
  "Kristinsson, J" + zwei thailändische Zeichen. Die App umgeht das (E22). Für Patrick evtl. ein
  Thema für Steve; vorher in der GUI nachweisen.
- Normalisierungen beim Speichern, die der Kern macht (wie Scid vs PC beim PGN-Import): leere
  Standard-Tags werden "?", Latin-1-Texte werden UTF-8.

### Als Nächstes in Baustufe 2 (Patrick am 14.11. abends: "Ja, weiter machen"; Umfang siehe PLAN.md Baustufe 2)
Reihenfolge-Vorschlag: zuerst Punkt 2 (PgnWriter, reine JVM, am PC testbar), dann Punkt 1, 4, 3;
danach die übrigen Punkte aus PLAN.md (Zuletzt geöffnet, Lesezeichen, Sprung zu Partienummer,
Materialunterschied, Autoplay, Varianten einklappen). Immer mit `assembleFast` auf dem Gerät testen.
1. Oberfläche fürs Speichern: Basis schreibbar öffnen (einmalige Nachfrage), "Speichern" /
   "Als neue Partie speichern", neue Basis anlegen, Favorit/gelöscht in der Liste.
   Achtung: Zum Speichern braucht es den PGN-Schreiber (`chess.pgn.PgnWriter`, fehlt noch).
2. `PgnWriter` + Kommentarbefehle `[%eval] [%clk] [%emt] [%cal] [%csl]` als Felder (ARCHITEKTUR.md 5),
   Pfeile/Markierungen auf dem Brett. Gut an Opus abzugeben.
3. PGN-Datei öffnen = Import in si4 (`importPgn` in `scid_api.cpp` nach `jniscid.cpp:398` bzw.
   `sc_base_import`; dabei gilt derselbe UTF-8-Schutz: ist die ganze Datei gültiges UTF-8, Erkennung aus).
4. Figuren ziehen (nicht nur tippen), Umwandlungsauswahl.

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
| FUNKTIONSKATALOG.md | dritte Fassung: Scid vs PC Menü für Menü + Lichess Mobile, rund 125 Funktionen mit Nutzen, Machbarkeit, Baustufe |
| ARCHITEKTUR.md | Module, JNI, Engine, PGN, Analyse, Tests |
| ENTSCHEIDUNGEN.md | E1 bis E23 mit Begründung und Alternativen |
| PLAN.md | vierte Fassung nach E24: erledigt, offen (Reihenfolge), gestrichen |
| probe/ | Machbarkeitsprobe: Scid-Kern ohne Tcl auf dem PC (`./build.sh`, dann `./probe <basis> [nr]`) |
| ref/ | (dazu `maia-chess-android` für das Brett und `lichess-mobile`, Stand 44fbd5d vom 13.11.2026) Klone: `scidonthego` (ca19e06, 2020-03-15), `droidfish` (06948d5, 2024-02-25). Nur lesen. |

## 3. Die Basisentscheidungen in Kürze
Von Patrick am 14.11.2026 ausdrücklich festgelegt:
- Name **Scid Pocket**, Paket `io.github.patrickric.scidpocket`.
- **Endversion direkt planen**, keine kleine V1 (E20). si4 lesen UND schreiben von Anfang an.
- **Stockfish 19 lite** reicht zunächst (E7): Zweig `sf19-1mb` von sscg13, Commit f5e5c633,
  Netz `nn-61e7af4bb97d.nnue` (975 KB).
- **"Zugriff auf alle Dateien"** von Anfang an (E8), eigener Dateibrowser.
- **Funktionsumfang (E23):** NICHT auf Patricks Patches verengen. Alle Funktionen von Scid vs PC
  nach Nutzen und Machbarkeit abwägen, dazu Lichess Mobile und Maia Chess; Ziel ist eine
  funktionsreiche App ("das Beste aller Apps in einer"). Brett soll aussehen wie bei Maia Chess.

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
- 2026-11-14 nachmittags: Baustufe 1 gebaut, PC-Abnahmen bestanden; Brett nach Patricks Wunsch
  im Aussehen von Maia Chess (= Lichess-Brett). Gerätetest steht aus (Handy nicht verbunden).
- 2026-11-14 abends: Gerätetest bestanden. Patrick: Katalog zu sehr auf seine Patches verengt ->
  dritte Fassung von Katalog und Plan (E23).
- 2026-11-14 abends: si4 schreiben (C++/JNI/Kotlin) fertig, PC-Prüfungen bestanden; Fund zur
  Zeichensatz-Erkennung im Scid-Kern.
