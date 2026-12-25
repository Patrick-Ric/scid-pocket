# TODO – Scid Pocket (kurz; Einzelheiten und Belege in STAND.md, Abschnitt 0a)

Stand: 2026-12-25. Alles committet auf `main` (Remote origin = github.com/Patrick-Ric/scid-pocket),
Backup mit `tools/backup.sh` nach jedem Schritt. Weitergabe-APK: `/home/pg/Projekte/ScidPocket.apk`.

## Code-Durchsicht 25.12. (Zweig review-2026-12-25, Einzelheiten in REVIEW-2026-12-25.md)
- Erledigt: F1–F14 (Speichern, mitgelieferte Basen, gehärteter Scid-Kern, Syzygy-Absturz, Lichess-Zähler, fremde PGN …)
- Vorschläge (Verhaltensänderung, nur nach Freigabe):
  - Ungespeicherte Partie bei Prozessende als Entwurf sichern und beim Start anbieten (H1)
  - Engine im Hintergrund starten statt im Hauptthread bis 10 s auf "uciok" zu warten (H4)
  - Live-Verfolgung einer Übertragung im Hintergrund pausieren; Rundenwahl gegen Turnierwechsel absichern (H3)
- Noch nicht Zeile für Zeile gelesen: ui/*.kt (nur Absturzsuche), einige kleine Dateien (Liste in REVIEW)

## Erledigt (20.11.)
- Rodent IV als zweite Engine (Wahl im Engine-Kopf, Einstellungen, Spiel-Dialog; 37 Persönlichkeiten)
- Rodent-Bücher gekürzt (je Stellung ≥ 25 %, bis Zug 12), 3 MB gepackt; Buchtiefe 0–30 (0 = aus)
- Rodent standardmäßig 1 Thread; unwirksame Optionen ausgeblendet; (?)-Erklärungen
- Buch-Bereich: Eintrag „Rodent (Persönlichkeit)“
- PGN-Bereich: Varianten farbig; Figurenbuchstaben je Sprache (de: K D T L S) überall in der Anzeige
- UciEngine: Zustellsperre, wackelnder Test korrigiert
- Lichess Broadcast in main: Liste, Runde, Rundenwahl, live am Brett, Runde/ganzes Turnier speichern,
  ältere Turniere nachladen, Basisname mit Leerzeichen – auf dem G30 geprüft
  (drei Test-Basen liegen dadurch auf dem Handy)
- Lichess Masters als Basis im Baum (ohne Konto; Züge, beste Partien laden an der Stellung, Cache 5000)
- Partienzahlen mit Tausenderpunkt (Baum, Datenbank, Import)
- Mitgelieferte ~215 Stellungen auch für Masters (Datei) und Lichess Games (App lädt sie mit dem Schlüssel selbst)
- Lichess Masters/Games auch als Quellen im Cloud-Bereich (wie Scid vs PC)
- Lichess Games als Basis im Baum: Schlüssel-Dialog (wie Scid vs PC), Filter Bedenkzeit/Elo (⚙ und Einstellungen);
  ohne Schlüssel Hinweis zum Antippen; MIT Patricks Schlüssel geprüft (692 Mio. Partien, Filter 2500+ = 15 Mio.);
  Elo als Doppel-Schieberegler wie Scid vs PC (Grenzen 0…2500, ∞); Schlüssel beim Eintippen lesbar

## Erledigt (25.12., Kern – Einzelheiten STAND.md)
- Scid-Kern mit den Korrekturen aus Scid vs Qt, Suche bei beschädigten Basen, Zugliste/PGN schnell bei hunderten Varianten
- Offen: Zugliste mit TalkBack prüfen (Bericht 46 in Scid vs Qt betrifft die App nicht)

## Erledigt (24.12., Bildschirmfotos 1 – Einzelheiten STAND.md)
- Königssymbole auf dunklem Grund, Basis als Baum öffnen (🌳), Training ohne Verwerfen-Frage, „Training“ + Symbole,
  ⋮-Menü entdoppelt, Schalter Zugbewertung, Zuganimation, Suche in den Einstellungen, Lichess-Kopfzeilen ausgeblendet,
  Stockfish nicht mit Persönlichkeitsbuch, alle Rodent-Bücher, eigene Syzygy-Dateien laden, Pfeile schwarz/grau,
  Zugausschnitt (aktueller Zug fett) unter dem Brett bei Engine aus
- NICHT auf dem G30 geprüft (ZT3226NHSC nicht angeschlossen) – beim nächsten Mal nachholen

## Erledigt (25.12.)
- Bereich „Übertragung“ direkt unter Cloud (▾): Liste, Suche bei Lichess, Turnierteile, Runde, Partien live am Brett,
  Spieler/Rangliste und Partien eines Spielers (aus Scid vs Qt); Seitenmenü „Übertragungen“ bleibt – auf dem G30 geprüft
- Übertragung: Reiter Aktuell/Vergangen (einzeln schaltbar, beide an = alles, einer bleibt immer an), Suche über das Programmfenster mit Treffern beim Tippen – auf dem G30 geprüft
- Zugklang „Tick-Tack (Scid vs Qt)“ als Vorgabe, bisheriger Klick wählbar (Einstellungen > Züge > Zugklang) –
  Patrick hört und entscheidet, ob der alte Klick bleiben soll

## Erledigt (25.12., Pfeil-Vorschau)
- Halten einer Zeile in Baum/Buch/Cloud zeigt violetten Pfeil, Wischen wandert mit, Loslassen spielt nichts;
  Schalter „Pfeil beim Halten zeigen“ (▾-Menüs + Einstellungen) – auf dem Moto g(10) geprüft, Cloud-Zeilen von
  Stockfish/ChessDB ohne Netz nicht am Gerät gesehen (gleicher Code wie Buch)
- Offen: Endspiel-Bereich ebenso? (Patrick entscheidet)

## Offen
- Wertungsänderung in den ✓-Kästchen des Trainings (Foto 20261119-0003) – nur wenn Patrick es noch will
- Broadcast: Verhalten ohne Netz prüfen (braucht gnirehtet aus – mit Patrick abstimmen)
- Texel als dritte Engine (7,6 MB) – Patrick entscheidet
- Mitgelieferte Datenbank mit Uhrzeiten – Patrick entscheidet
- App-Symbol, README, weitere Sprachen (KI-Übersetzung, „# ====== AI translated ======“)
- Aufgaben: Statistik, Serie, Sturm
- Stellung aufbauen: Zugnummer/50-Züge-Zähler
- Kleinigkeiten: Taste „Suchen“ im Feld Ereignis prüfen; Text-Knöpfe -> Symbole
- GitHub/Push: nur auf Patricks ausdrücklichen Wunsch (kein Remote eingerichtet)

- Lichess Games liefert keine Spitzenpartien (topGames leer, auch mit Schlüssel) – nur Masters zeigt welche
- Mehrere Bereiche gleichzeitig auf großen Geräten/Tablets (3-4 frei wählbar) – nach Lichess Games

- Patrick: Turnier-Basis (Vorschlag 1.400 Partien, STAND.md) bestätigen; Masters/Games im Baum behalten oder entfernen?

- Partienzahlen „1,234M“ auf dem G30 ansehen (nur am PC getestet)

## Nächster Schritt
Mehrere Bereiche gleichzeitig auf großen Geräten/Tablets (frei wählbar, z. B. Brett, Engine, Graph, Baum).

- **20.11. spät Basis „Spitzenturniere 2025/26“** (TopTournaments.s?4, tools/make-lichess-top.sh, 1.400 Partien mit [%clk]/[%eval]): gebaut, volle Testreihe grün, in der APK (17,3 MB), installiert; Geräteprüfung macht Patrick selbst.
