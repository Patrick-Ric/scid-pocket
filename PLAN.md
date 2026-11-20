# PLAN – vierte Fassung (nach E24)

Stand: 2026-11-16 vormittags. Ersetzt die dritte Fassung (zehn Baustufen). Grundlage ist Patricks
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
| Eröffnungsbuch (Polyglot, Bücher von Scid vs PC) | 12 | ja |
| Cloud: Chessdb.cn und Lichess Eval mit Zwischenspeicher | 2 | ja (offline und online) |
| Suche (abgespeckte „General search“, immer UND) | Patrick 15.11. | ja |
| Schnelltasten in der Engine-Zeile, getrennte Bedenkzeit, Ponder | Patrick 15.11./16.11. | ja |
| Buch importieren, Cloud online (über gnirehtet) | 12, 2 | ja |
| Partieanalyse als Vordergrunddienst (Bildschirm aus) | – | ja |
| Zug bearbeiten: Kommentar, Bewertung (NAG), Varianten hochstufen/löschen, ab hier löschen | 17 | ja |
| Syzygy: Engine, Bereich „Endspiel“, farbige Zielfelder am Brett (DroidFish) | Patrick 15./16.11. | ja (3-4 Steine) |
| Zeitgraph und Zeit+Bewertung (Rechnung wie Patricks Scid-vs-PC-Patch) | 16, Patrick 16.11. | ja |
| DroidFish: Züge einfügen, Menü „Partie bearbeiten“ (Langdruck PGN), Varianten verwerfen | Patrick 16.11. | ja |
| Figurensätze (DroidFish, AndroidSVG), Design hell/dunkel | Patrick 16.11. | ja |
| Stellung aufbauen (Lichess-Editor) | 17 | ja |

## Offen, in dieser Reihenfolge
1. (erledigt 16.11.: Syzygy mit echten Dateien, Anzeige am Brett)
2. (20.11. eingeführt und auf dem Gerät geprüft: Liste, Runde, live, Runde speichern) **Lichess Broadcast (3)** wie in der Lichess-App (Turniere, Runden, Partien live), mit Speichern
   von Partien/Turnieren in eine si4-Basis wie in Scid vs PC.
3. (erledigt 16.11.: Partieanalyse als Vordergrunddienst)
4. **Weiteres für ein vollständiges Programm (17):**
   (erledigt: Stellung aufbauen, Suche, Zeitgraph, Töne; Querformat) Symbol, README,
   weitere Sprachen wie in Scid vs PC (KI-Übersetzung, Kennzeichnung „AI translated“).
5. Aufgaben: Übersicht/Statistik, Serie und Sturm (wie Lichess).
6. (erledigt 16.11.: Endspieldatenbanken nur Syzygy – Engine, Bereich „Endspiel“, Anzeige am Brett)

## Gestrichen (E24)
Pflege der Datenbank (Kompaktieren, Doppelte, Namen bearbeiten, Sortieren der Basis),
„Finde den besten Zug“ (es gibt den Taktik-Trainer), Eröffnungsbericht, ECO-Browser, Neuerung,
Material- und Zugfolgensuche, Filter mit Statistik. Die frühere Baustufe 8 „Auswertungen und
Pflege“ entfällt damit.

## Erst auf Patricks ausdrücklichen Wunsch
GitHub-Repository, signierte APK, F-Droid.
