# ENTSCHEIDUNGEN

Stand: 2026-11-14, nach Patricks Antworten ergänzt (E7, E8, E14 fest; E20 bis E23 neu).
Jede Entscheidung mit Begründung und verworfenen Alternativen.
Status: **fest** = Vorgabe von Patrick oder eindeutig; **Vorschlag** = wartet auf Patricks OK;
**offen** = wird durch eine Messung in Phase B entschieden.

---

## E1 – Neue App, kein Fork (fest, Vorgabe)
DroidFish und Scid on the go werden nicht geforkt. Teile werden einzeln übernommen.

## E2 – Kotlin und Jetpack Compose (Vorschlag)
**Begründung:** Gleiche Werkzeuge wie bei Akku Health Alarm (Gradle 9.8.1, AGP 9.4.1,
Kotlin 2.4.21, Compose), die auf diesem Rechner eingerichtet und erprobt sind. Brett,
Pfeile und Graph sind eigene Zeichenflächen; das geht in Compose mit wenig Code.
**Verworfen:**
- Java mit klassischen Views wie DroidFish: man könnte mehr Code direkt übernehmen
  (`ChessBoard.java`, Activities), bekäme aber den 3853-Zeilen-Aufbau von `DroidFish.java`
  und veraltete Technik mit.
- Flutter, React Native, Qt: zusätzliche Laufzeit, schwierigere JNI-Anbindung, kein Nutzen.

## E3 – Scid-Kern aus Scid vs PC, unverändert, mit Zusatzdateien (Vorschlag)
**Begründung:** Belegt in ANALYSE.md 1.3, 1.4 und 2.3. Der Kern aus Scid vs PC ist aktuell
und enthält deine Korrekturen; er baut ohne Tcl mit 50 Zeilen Ersatzcode. Weil die
Scid-Dateien nicht angefasst werden, bleibt das Aktualisieren ein einziger Befehl.
**Verworfen:**
- Kern aus Scid on the go: Stand 2011, 1806 geänderte Zeilen allein in game.cpp fehlen.
- Kern aus Scid 5 (upstream, mit si5 und Codecs): andere Codebasis, nicht deine, und si5
  ist nach Vorgabe nur bei Scid on the go relevant.
- si4 in Kotlin neu schreiben: Das Format ist heikel (Zugkodierung je Figur, Namensdatei
  mit Präfix-Kompression). Hohe Fehlergefahr ohne Gewinn.

## E4 – .si5 wird nicht unterstützt (fest, folgt aus Vorgabe)
Scid on the go kann kein si5 (ANALYSE.md 0.1, Belege `common.h:40-44`, `index.h:33`,
`Android.mk`).

## E5 – Alles Native mit CMake (Vorschlag)
**Begründung:** CMake ist der heutige Standardweg im Android-Gradle-Plugin; Texel bringt
schon ein CMake-Projekt mit; derselbe CMake-Bau läuft auch auf dem PC für Tests.
**Verworfen:** ndk-build (`Android.mk`) wie in beiden alten Projekten: funktioniert noch,
ist aber der alte Weg und läuft nicht auf dem PC. Stockfishs eigenes Makefile aus Gradle
aufrufen: möglich, aber schwer in den Android-Build einzubinden (Pfade, ABI-Schleife).

## E6 – Engine als eigener Prozess aus dem Bibliotheksordner (Vorschlag)
**Begründung:** Robust (Absturz der Engine beendet nicht die App, Prozess kann jederzeit
beendet werden), Stockfish bleibt unverändert, Weg ist in Scid on the go erprobt
(`EngineManager.java:91`).
**Verworfen:**
- DroidFish-Weg (Datei nach `filesDir` kopieren und starten, `ExternalEngine.java:73-78`):
  mit Ziel-API ab 29 von Android gesperrt.
- Engine als Bibliothek im App-Prozess (JNI, Ein-/Ausgabe umgeleitet): spart das
  Auspacken (rund 80 MB bei vollem Netz), braucht aber Änderungen an Stockfish, und ein
  Fehler in der Engine reißt die App mit. Bleibt als Möglichkeit, falls der Speicherplatz
  doch stört.

## E7 – Welche Stockfish-Größe? (fest seit 14.11.2026: **lite**; Patrick: "lite reicht erst einmal")
Die volle Variante bleibt als spätere zweite Bauvariante möglich (Katalog C14). Eine
Messung lite gegen voll ist damit keine Voraussetzung mehr, nur noch eine Kür.
**Geprüfte Fakten (14.11.2026):**
| Variante | Netz | Bemerkung |
|---|---|---|
| Stockfish 19 | 78,9 MB (`nn-1a298aa575a0.nnue`) | stärkste; rund 160 MB auf dem Gerät (APK + ausgepackt) |
| Stockfish 19 lite | 1,0 MB (`nn-61e7af4bb97d.nnue`) | Zweig `sf19-1mb` von sscg13: gleicher Suchcode, kleineres Netz, 19 Dateien geändert. Laut stockfish.js "quite a bit weaker", aber "far stronger than any human". |
| Stockfish 16 | 34,1 MB | Stand Juni 2023 |
| Stockfish 15.1 | 26,7 MB | Stand Dezember 2022 |
| Stockfish 12 | 11,9 MB | Stand September 2020 |
| Texel | 6,5 MB | eigene Engine, gepflegt (September 2026) |

**Einschätzung:**
- Eine **ältere** Stockfish-Version ist KEIN guter Weg: spart nur die Hälfte bis
  zwei Drittel und bringt alten Code ohne spätere Korrekturen. Dazu kommt: Versionen vor
  15.1 skalieren ihre Bewertungen anders (das weiß ich aus dem Gedächtnis, es ist NICHT
  nachgeprüft); die Genauigkeitsformel wie bei Lichess passt zu den normierten
  Bewertungen neuerer Versionen.
- **Stockfish 19 lite ist die sinnvolle kleine Variante:** aktueller Code, APK rund 15 MB
  statt 90 MB, schnelleres Laden, und auf einem schwachen Prozessor wie im Moto G30
  (kein dotprod) rechnet ein kleines Netz deutlich mehr Stellungen je Sekunde. Für das
  Finden menschlicher Fehler reicht die Stärke sicher.
- Für das volle Netz spricht: höchste Qualität in ruhigen Stellungen und Endspielen, und
  dieselben Bewertungen wie am PC.
- Unbekannt ist, WIE groß der Unterschied auf dem Handy wirklich ist. Deshalb messen.

**Ergebnis:** `lite` wird eingebaut. Der Bau ist so angelegt, dass `full` später ohne Umbau
als zweite APK dazukommen kann.
**Risiko der lite-Variante:** Sie hängt an einem einzelnen Entwickler (sscg13). Kommt für
Stockfish 20 kein lite-Netz, bleibt lite bei 19 oder die App wechselt auf `full`.
**Verworfen:** Netz beim ersten Start aus dem Internet laden (widerspricht "offline").
Engine nachträglich herunterladen (technisch gesperrt, siehe E6).

## E8 – Dateizugriff: "Zugriff auf alle Dateien" von Anfang an (fest seit 14.11.2026, Patrick)
**Begründung:** Der Scid-Kern braucht echte Pfade und drei zusammengehörige Dateien. Der
Android-Dateidialog liefert keine Pfade. Mit der Berechtigung "Zugriff auf alle Dateien"
(`MANAGE_EXTERNAL_STORAGE`) öffnet und schreibt die App Basen an jedem Ort direkt, ohne
Kopie. Die App bringt dafür einen eigenen Dateibrowser mit.
Der eigene App-Ordner (`/sdcard/Android/data/<paket>/files/`) bleibt als Rückfall, wenn
jemand die Berechtigung nicht erteilt, und als Ort für mitgelieferte Daten.
**Folge:** Für Google Play wäre diese Berechtigung praktisch ein Ausschlussgrund. Für
F-Droid und GitHub ist sie kein Problem.
**Verworfen:**
- Nur der Android-Dateidialog: Kern kann damit nicht arbeiten.
- Kern auf Dateideskriptoren umbauen: bräuchte Änderungen in `mfile.cpp`, `index.cpp`,
  `gfile.cpp`, `namebase.cpp` und bricht E3 (Kern unverändert).
- Nur App-Ordner + Importieren (mein erster Vorschlag): jede Basis läge doppelt auf dem
  Gerät, und Änderungen müssten zurückkopiert werden.

## E9 – PGN als Austauschformat zwischen Kern und App, eigener PGN-Leser in Kotlin (Vorschlag)
**Begründung:** Schmale, stabile JNI-Grenze (ein Text statt hunderter Einzelaufrufe);
erprobt in Scid on the go (`jniscid.cpp:283`, `:1055`). Der Kotlin-Leser ist ohnehin
nötig, weil keines der drei Projekte `[%eval]`, `[%clk]`, `[%cal]` auswertet.
**Verworfen:**
- Partiebaum Knoten für Knoten über JNI holen: viele Aufrufe, enge Kopplung an `game.h`.
- Nur der C++-Parser, Baum in C++ halten: dann müsste jede Bedienhandlung (Zug, Variante,
  Kommentar) über JNI laufen, und der Baum wäre auf dem PC nicht testbar.
- `GameTree.java` aus DroidFish unverändert nehmen: kennt die Lichess-Befehle nicht und
  ist eng mit DroidFishs `PGNOptions` und Uhrenlogik verwoben. Dient als Vorlage.

## E10 – Regeln und Zuggenerator aus DroidFish als Java-Code direkt (Vorschlag)
**Begründung:** `Position`, `MoveGen`, `TextIO` sind reines Java ohne Android, seit Jahren
erprobt, zusammen rund 1500 Zeilen. Kotlin kann Java-Klassen direkt nutzen.
**Verworfen:** Scids `position.cpp` über JNI (ein Aufruf je Zug, nicht auf dem PC testbar);
eine fremde Bibliothek (neue Abhängigkeit); neu schreiben (unnötig).

## E11 – minSdk 24, targetSdk 36 (Vorschlag)
**Begründung:** Wie Akku Health Alarm. minSdk 24 schließt dein zweites Testgerät (Honor 6X,
Android 7.0) ein. Nichts in der Architektur braucht mehr.
**Verworfen:** minSdk 26 oder höher (kein Nutzen); minSdk 21 (Compose und heutige
Bibliotheken setzen 23 oder mehr voraus, **unsicher**, nicht nachgeprüft).

## E12 – Zuerst nur arm64-v8a (Vorschlag)
**Begründung:** Beide Testgeräte sind arm64. Jede weitere Architektur vergrößert die APK
um eine weitere Engine samt Netz und kann hier nicht getestet werden.
**Verworfen:** "alle ABIs" wie DroidFish (`APP_ABI := all`). armeabi-v7a kann später als
eigene APK dazukommen.

## E13 – Puzzles bleiben im si4-Format (Vorschlag)
**Begründung:** Die Basis ist fertig (60.161 Aufgaben, 7,7 MB), der Lesecode ist derselbe
wie für Partien, und dein Zusatzpaket (549.481) passt ohne Umwandlung. Fortschritt liegt
getrennt in SQLite, die Basis bleibt schreibgeschützt.
**Verworfen:** Umwandlung in SQLite oder eine eigene Binärdatei (zweiter Datenweg, kein
Gewinn); die Original-CSV von Lichess (viel größer); die alten Scid-Mattbasen als
Hauptquelle (meist ohne gespeicherte Lösung, brauchen die Engine zum Prüfen).

## E14 – Name der App: **Scid Pocket** (fest seit 14.11.2026, Patrick)
Paketname `io.github.patrickric.scidpocket`.
**Verworfen:** Kibitz, Zugfolge.
Ob "Scid Pocket" als App-Name schon vergeben ist, habe ich NICHT geprüft (**unsicher**);
vor einer Veröffentlichung nachsehen.

## E15 – Lizenz (fest)
Die App steht unter GPL-3.0-or-later.

## E16 – Stockfish- und Netzquellen nicht ins Git, sondern per Skript mit Prüfsumme (Vorschlag)
**Begründung:** Das volle Netz hat 79 MB; Git-Hosting warnt ab 50 MB. (Das lite-Netz mit
1 MB dürfte ins Git; der Weg bleibt trotzdem derselbe, damit `full` später ohne Umbau geht.) Ein Skript mit festem
Stand und SHA-256-Prüfung ist nachvollziehbar und wiederholbar.
**Verworfen:** Netz ins Repository legen wie DroidFish (bläht jede Kopie auf);
Git-Submodule schon jetzt (erst für F-Droid nötig, dann umstellen).

## E17 – Keine Zusatz-Frameworks (Vorschlag)
Kein Hilt/Koin, kein Room, keine Navigations-Bibliothek über das Nötige hinaus. Zustand in
ViewModels, Einstellungen in DataStore, Aufgaben-Fortschritt in einfachem SQLite.
**Begründung:** Wenige Abhängigkeiten halten den Build schnell, erleichtern F-Droid
(nachvollziehbarer Build) und die Übergabe an ein anderes Modell.
**Verworfen:** Room (braucht KSP und Codeerzeugung für eine einzige Tabelle).

## E18 – Graph zeigt Gewinnprozent, nicht Bauern (Vorschlag)
**Begründung:** So zeigt es Lichess; Mattbewertungen sprengen die Achse nicht, und der
Graph passt zur Genauigkeitsrechnung, die dieselben Werte nutzt.
**Verworfen:** Bauern mit Kappung bei ±5 wie in Scid. Kann später als Einstellung kommen.

## E20 – Zielumfang statt kleiner V1 (fest seit 14.11.2026, Patrick)
**Entscheidung:** Geplant wird direkt die Endversion (FUNKTIONSKATALOG.md, Gruppen A bis E).
si4-Schreiben ist von Anfang an dabei. Gebaut wird in Baustufen (PLAN.md).
**So wird es umgesetzt, damit es nicht unklug wird:**
- Architektur und Datenmodell sind von der ersten Zeile an für den vollen Umfang ausgelegt
  (vollständiger Partiebaum, JNI-Schicht mit Schreibzugriff, mehrere Basen, Engine-Sitzung
  für mehrere Engines). Das war schon in der ersten Fassung so.
- Die App bekommt in Baustufe 1 das Gerüst mit ALLEN Bereichen (Brett, Datenbank, Analyse,
  Aufgaben, Einstellungen). Bereiche, die noch nicht fertig sind, sind sichtbar, aber als
  "kommt noch" gekennzeichnet.
- Fertig gemacht wird trotzdem eine Funktion nach der anderen, und nach jeder Baustufe
  läuft die App auf dem Moto G30. Grund: Hier gibt es keinen Emulator. Fünf halbfertige
  Funktionen gleichzeitig lassen sich auf einem einzelnen Handy kaum sauber prüfen, und
  bei einem Wechsel zu Opus wäre unklar, was schon trägt.
**Verworfen:** kleine V1 mit 13 Punkten (stand so im ersten Auftrag: "Halte V1 bewusst
klein"); alles gleichzeitig anfangen.

## E21 – NDK wird installiert, CMake des Rechners wird benutzt (Vorschlag, wartet auf OK)
**Begründung:** Das vorhandene Android-SDK kann nur Kotlin und Java übersetzen. Der
Scid-Kern (si4) und Stockfish sind C++. Für C++ auf dem ARM-Prozessor des Handys braucht
man den Compiler aus dem NDK; ohne NDK gibt es weder si4 noch eine eingebaute Engine.
CMake ist nur das Steuerprogramm für diesen Compiler; auf dem Rechner ist CMake 4.4.4 mit
ninja schon vorhanden und wird zuerst probiert. Neu zu installieren ist dann nur das NDK
(aus dem Gedächtnis: rund 0,7 GB Download, rund 2 GB entpackt; **nicht nachgemessen**).
**Verworfen:**
- si4 in Kotlin neu schreiben und eine fertige Stockfish-Datei beilegen: Für Stockfish 19
  lite gibt es keine fertige Android-Datei, und das si4-Format neu zu schreiben ist die
  fehleranfälligste aller Möglichkeiten (siehe E3).

## E22 – si4 schreiben: eigene Reihenfolge der Plattenzugriffe, UTF-8-Schutz (fest, 14.11.2026)
**Entscheidung 1:** Der Ablauf folgt `sc_savegame` aus Scid vs PC, die Reihenfolge der
Plattenzugriffe ist aber: Partiedatei, Namensdatei, Indexeintrag, Indexkopf. Die Namensdatei
wird erst unter anderem Namen geschrieben und dann umbenannt.
**Begründung:** Scid vs PC schreibt den Indexeintrag vor der Namensdatei und überschreibt die
Namensdatei an Ort und Stelle. Ein Absturz dazwischen kann einen Index hinterlassen, der auf
Namen zeigt, die es in der Datei nicht gibt, oder eine halbe Namensdatei. Auf dem Handy werden
Apps häufiger hart beendet als Programme am PC. Der Abbruchtest (12-mal `kill -9`) hat jedes
Mal eine lesbare Basis hinterlassen. Der Scid-Kern bleibt dabei unverändert.
**Verworfen:** Reihenfolge von Scid vs PC übernehmen; Kern ändern.

**Entscheidung 2:** Ist ein PGN-Text gültiges UTF-8, wird die Zeichensatz-Erkennung des
PGN-Parsers abgeschaltet.
**Begründung:** Die Erkennung rät je Partie und verfälscht gültiges UTF-8, wenn sie falsch rät
(mit tcscid r3772 nachgewiesen, siehe STAND.md). Die App liefert immer UTF-8. Der Parser hat
dafür keinen Schalter; `scid_api.cpp` macht deshalb für genau diese eine Klasse die privaten
Zeiger sichtbar (`#define private public` um `#include "pgnparse.h"`) und setzt sie auf NULL,
was der Parser selbst so vorsieht (er prüft überall auf NULL). Unschön, aber der Kern bleibt
Byte für Byte der von Scid vs PC.
**Verworfen:** Kern ändern (bricht E3); Text über eine Speicher-`MFile` mit BOM einlesen (deren
Dateiende-Erkennung liest bis zur Puffergröße statt bis zum Textende, `mfile.h:118` und `:158`);
Fehler hinnehmen.

## E23 – Katalog: Scid vs PC vollständig durchgehen, Lichess Mobile als weitere Quelle (fest, 14.11.2026, Patrick)
**Entscheidung:** Der Funktionskatalog wird nicht von Patricks Patches aus gedacht, sondern von
allen 215 Menüeinträgen von Scid vs PC; jede Funktion wird nach Nutzen auf dem Handy und
Machbarkeit bewertet. Je mehr sinnvoll machbar ist, desto besser. Dazu kommen Lichess Mobile
(https://github.com/lichess-org/mobile, GPL-3.0) und für das Brett Maia Chess Android.
**Was von Lichess Mobile übernommen werden kann:** Es ist in Flutter/Dart geschrieben. Code dient
nur als Vorlage (Bedienung, Abläufe); Grafiken, Töne und Datendateien (Bretter, Figurensätze,
`lichess_openings.tsv`) können direkt genutzt werden.
**Folge für die Architektur:** `scid_api.cpp` wächst zur vollständigen Datenbankschicht
(Filter, Suchen, Baum, Statistiken); die Tcl-freien Kerndateien `crosstab.cpp`, `optable.cpp`,
`filter.cpp`, `tree.cpp`, `spellchk.cpp`, `pbook.cpp`, `engine.cpp` werden bei Bedarf in
`tools/update-scid-core.sh` und `CMakeLists.txt` aufgenommen.
**Verworfen:** Katalog der zweiten Fassung (42 Funktionen, Schwerpunkt auf den Patches).

## E19 – Partieanalyse von hinten nach vorn, als Vordergrunddienst (Vorschlag)
**Begründung:** Rückwärts nutzt die Hashtabelle die schon gerechneten Folgestellungen.
Ohne Vordergrunddienst beendet Android lange Rechnungen, sobald der Bildschirm aus ist.
**Verworfen:** Analyse nur bei offenem Bildschirm (für eine ganze Partie zu unbequem).

## E24 – Schwerpunkt Betrachten; Wichtig-/Unwichtig-Liste (fest, 15.11.2026, Patrick)
**Entscheidung (Patrick, sinngemäß im Wortlaut):** Die App soll vor allem zum Betrachten sein;
einfache wichtige Funktionen wie „Partie speichern“ gehören natürlich dazu.
**Gestrichen:** Pflege der Datenbank (Kompaktieren, Doppelte finden usw.); „Finde den besten Zug“
(es gibt den Taktik-Trainer); Eröffnungsbericht, ECO-Browser, Neuerung finden; Material- und
Zugfolgensuche; Filter mit Statistik.
**Wichtig:**
1. Open Base as Tree (Eröffnungsbaum einer Basis).
2. Cloud: Chess.db und Lichess Eval mit je 5.000 Cache-Stellungen, dazu die rund 210 in
   Scid vs PC vorgespeicherten Chess.db-Stellungen.
3. Lichess Broadcast wie in der Lichess-App, aber mit den Speichermöglichkeiten für
   Partien/Turniere von Scid vs PC.
4. Gamelist-Fenster.
5. Engine-Fenster: UCI-Einstellungen, MultiPV, Quick Annotate im Sinn der Annotate-Funktion der
   Lichess-App, lokal mit Stockfish.
6. Training: „Spiele von dieser Stellung aus“ mit Zeiteinstellung wie in Scid vs PC.
7. Engine-Pfeile in Ampelfarben (relativ oder absolut) mit Pfeil-Label wie in Scid vs PC.
8. Zugeingabe durch Wischen.
9. Partien nachspielen mit Zeit pro Zug.
10. PGN-Fenster.
11. Partie spielen wie in DroidFish oder der Lichess-App.
12. Eröffnungsbuch wie in DroidFish und/oder Scid vs PC.
13. Schnelle Zugeingabe wie in DroidFish.
14. Zuganimation wie in DroidFish, Lichess oder Maia.
15. Sprache der Oberfläche wie in Scid vs PC.
16. Score-Graph, eventuell nach der Lichess-App.
17. Weiteres, was für ein vollständiges Programm sinnvoll ist.
18. Fensteraufteilung: die beste Lösung für kleine Handy-Bildschirme finden und umsetzen;
    Umschalten zwischen den Fenstern ohne Platzverlust („Tabs nehmen auch Platz weg, es geht
    sicher noch besser“).
**Taktik:** Oberfläche nach dem Taktik-Code der Lichess-App, Aufgaben offline aus Scid vs PC
(60.161), aufzustocken auf 150.000 aus `/home/pg/Projekte/scid-bench/tactics/pack/out/lichess-plus.si4`
(rund 600.000 Aufgaben).
**Arbeitsweise:** selbstständig, ohne Rückfragen; eigene Verbesserungen dort, wo sie sinnvoll sind;
das Beste der Apps (auch optisch) kombinieren.
**Folge:** PLAN.md vierte Fassung (Baustufen neu geordnet), Baustufe 8 „Pflege“ entfällt.

## E25 – Fensteraufteilung: Brett fest, darunter wischbare Bereiche, Hauptmenü als Schublade (15.11.2026)
**Entscheidung:** Keine untere Navigationsleiste und keine Tab-Zeile. Das Brett steht immer oben.
Darunter eine einzige Bedienzeile (vier Schritt-Knöpfe, Engine-Schalter, rechts der Name des
aktuellen Bereichs als Knopf mit Auswahlliste). Der Bereich darunter (Züge, Engine, Partien,
Graph, PGN, später Baum) wechselt durch seitliches Wischen oder über die Auswahlliste. Die
Hauptbereiche (Brett, Datenbank, Aufgaben, Einstellungen) liegen in einer Schublade hinter ☰.
**Begründung:** Auf 720x1600 nimmt das Brett die volle Breite. Eine untere Leiste kostet rund
80 dp, eine Tab-Zeile rund 48 dp. Der Bereichsname in der ohnehin nötigen Bedienzeile kostet
nichts, und Wischen ist die schnellste Geste. Die Schublade öffnet sich nur über den Knopf,
nicht durch Wischen vom Rand: Wischen gehört dem Brett (Figuren ziehen) und den Bereichen.
**Verworfen:** untere Leiste (Platz), Tab-Zeile (Platz, Patrick: „Tabs nehmen auch Platz weg“),
Schublade mit Randwischen (stört das Ziehen von Figuren auf der a-Linie).
