# PLAN – vierte Fassung (nach E24)

Stand: 2026-11-15 abends. Ersetzt die dritte Fassung (zehn Baustufen). Grundlage ist Patricks
Wichtig-Liste in ENTSCHEIDUNGEN.md E24 (Nummern in Klammern) und die Fensteraufteilung E25.
Schwerpunkt: Partien **betrachten**; einfache wichtige Funktionen wie Speichern gehören dazu.
Jede Funktion gilt erst als fertig, wenn sie auf dem Moto G30 (adb `ZT3226NHSC`) ausgelöst wurde.
Der genaue Stand mit Belegen steht in STAND.md, Abschnitt 0a.

## Erledigt
| Bereich | Punkte E24 | Gerät geprüft |
|---|---|---|
| Gerüst, Brett (Lichess-Aussehen), si4 lesen, Dateibrowser, Partieliste | 4 | ja |
| si4 schreiben, PGN lesen/schreiben/importieren, Teilen, Lesezeichen, Zuletzt geöffnet | – | ja |
| Ziehen, Umwandlung, Animation, Pfeile/Markierungen aus Kommentaren | 14 | ja |
| Engine: Analyse, MultiPV 1-10 (Zahl antippen), UCI-Optionen, Ampelpfeile mit Zahlen | 5, 7 | ja |
| Spielen gegen die Engine (Uhr / feste Zeit, Elo, Buch) | 6, 11 | ja (Buch: nur PC) |
| Partie analysieren (Quick Annotate), Bewertungsgraph mit Genauigkeit | 5, 16 | ja |
| PGN-Bereich, Abspielen mit Zeit je Zug (⏸ während des Abspielens) | 9, 10 | ja |
| Fensteraufteilung: Brett oben, wischbare Bereiche, Schublade | 18 | ja |
| Eröffnungsbaum mit Referenzbasis und Ladehinweis | 1 | ja |
| Schnelle Zugeingabe, Sprache System/Deutsch/English, Einstellungen | 13, 15 | ja |
| Taktik-Trainer: 150.000 Aufgaben, Ablauf und Oberfläche nach der Lichess-App | Taktik | ja |
| Eröffnungsbuch (Polyglot, Bücher von Scid vs PC) | 12 | nur PC |
| Cloud: Chessdb.cn und Lichess Eval mit Zwischenspeicher | 2 | offline ja, online nur PC |
| Suche (abgespeckte „General search“, immer UND) | Patrick 15.11. | ja |
| Schnelltasten in der Engine-Zeile, getrennte Bedenkzeit | Patrick 15.11. | Schnelltasten ja, Bedenkzeit nur PC |

## Offen, in dieser Reihenfolge
1. Schnelltasten und getrennte Bedenkzeit auf dem Gerät prüfen; Cloud online auf dem Gerät (WLAN).
   Offen bei Patrick: häufigste Cloud-Stellungen fest einbauen (je 1.000 oder 5.000)?
2. **Lichess Broadcast (3)** wie in der Lichess-App (Turniere, Runden, Partien live), mit Speichern
   von Partien/Turnieren in eine si4-Basis wie in Scid vs PC.
3. **Partieanalyse als Vordergrunddienst:** läuft weiter bei ausgeschaltetem Bildschirm.
   **Fertig, wenn:** 60 Züge bei ausgeschaltetem Bildschirm durchlaufen.
4. **Weiteres für ein vollständiges Programm (17):**
   Kommentar-/NAG-Editor, Varianten löschen/hochstufen, Stellung aufbauen, einfache Suche in der
   Partieliste (Spieler, Ereignis), Zeitgraph aus [%clk], Querformat, Töne, Symbol, README,
   weitere Sprachen wie in Scid vs PC (KI-Übersetzung, Kennzeichnung „AI translated“).
5. Aufgaben: Übersicht/Statistik, Serie und Sturm (wie Lichess).
6. **Endspieldatenbanken: nur Syzygy** (Patrick 15.11.). Erledigt: Ordner für die Engine
   (`SyzygyPath`, wie DroidFish `ExternalEngine.java:205`), TB-Treffer in der Infozeile. Offen:
   Anzeige am Brett wie DroidFish (`tb/Probe.java` + eigene C++-Abfrage per JNI) und Gerätetest mit
   echten .rtbw/.rtbz-Dateien (keine auf dem Handy).

## Gestrichen (E24)
Pflege der Datenbank (Kompaktieren, Doppelte, Namen bearbeiten, Sortieren der Basis),
„Finde den besten Zug“ (es gibt den Taktik-Trainer), Eröffnungsbericht, ECO-Browser, Neuerung,
Material- und Zugfolgensuche, Filter mit Statistik. Die frühere Baustufe 8 „Auswertungen und
Pflege“ entfällt damit.

## Erst auf Patricks ausdrücklichen Wunsch
GitHub-Repository, signierte APK, F-Droid.
