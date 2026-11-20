# TODO – Scid Pocket (kurz; Einzelheiten und Belege in STAND.md, Abschnitt 0a)

Stand: 2026-11-20 19:00. Alles committet auf `main` (kein Remote vorhanden, daher kein Push),
Backup mit `tools/backup.sh` nach jedem Schritt. Weitergabe-APK: `/home/pg/Projekte/ScidPocket.apk`.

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

## Offen
- Broadcast: Verhalten ohne Netz prüfen (braucht gnirehtet aus – mit Patrick abstimmen)
- Texel als dritte Engine (7,6 MB) – Patrick entscheidet
- Mitgelieferte Datenbank mit Uhrzeiten – Patrick entscheidet
- App-Symbol, README, weitere Sprachen (KI-Übersetzung, „# ====== AI translated ======“)
- Aufgaben: Statistik, Serie, Sturm
- Stellung aufbauen: Zugnummer/50-Züge-Zähler
- Kleinigkeiten: Taste „Suchen“ im Feld Ereignis prüfen; Text-Knöpfe -> Symbole
- GitHub/Push: nur auf Patricks ausdrücklichen Wunsch (kein Remote eingerichtet)

- Lichess Games (Baum): braucht Lichess-Zugangsschlüssel – Dialog wie Scid vs PC (clouddb/work/l/tcl/tools/cloud.tcl:
  tokenDialog, Filter speeds/ratings, game/export/<id>)
- Mehrere Bereiche gleichzeitig auf großen Geräten/Tablets (3-4 frei wählbar) – nach Lichess Games

## Nächster Schritt
Lichess Games im Baum mit Schlüssel-Dialog (Schlüssel trägt Patrick selbst ein) und Filter (Bedenkzeit, Elo).
