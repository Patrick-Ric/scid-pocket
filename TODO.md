# TODO – Scid Pocket (kurz; Einzelheiten und Belege in STAND.md, Abschnitt 0a)

Stand: 2026-11-20 18:40. Alles committet auf `main` (kein Remote vorhanden, daher kein Push),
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

## Offen
- Broadcast: Verhalten ohne Netz prüfen (braucht gnirehtet aus – mit Patrick abstimmen)
- Texel als dritte Engine (7,6 MB) – Patrick entscheidet
- Mitgelieferte Datenbank mit Uhrzeiten – Patrick entscheidet
- App-Symbol, README, weitere Sprachen (KI-Übersetzung, „# ====== AI translated ======“)
- Aufgaben: Statistik, Serie, Sturm
- Stellung aufbauen: Zugnummer/50-Züge-Zähler
- Kleinigkeiten: „2969 Partien“ ohne Tausenderpunkt; Taste „Suchen“ im Feld Ereignis prüfen; Text-Knöpfe -> Symbole
- GitHub/Push: nur auf Patricks ausdrücklichen Wunsch (kein Remote eingerichtet)

## Nächster Schritt
PLAN.md Punkt 4 (App-Symbol, README) oder was Patrick als Nächstes wählt; Broadcast ohne Netz,
wenn gnirehtet aus sein darf.
