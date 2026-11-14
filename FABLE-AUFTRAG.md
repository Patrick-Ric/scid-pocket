# Auftrag: Neue Android-Schach-App – Analyse, Funktionsauswahl, Architektur

## Hintergrund
Ich (Patrick) schicke seit Monaten Patches an Steve (stevenaaus), den Maintainer von
Scid vs PC. Scid vs PC steht kurz vor Version 5.0. Viele Neuerungen für 5.0 stammen von mir.
Jetzt soll eine NEUE Android-App entstehen, die die besten Funktionen aus drei Projekten vereint:

1. **Scid vs PC** (Tcl/Tk + C++), aktueller Quellstand: `/home/pg/Projekte/scid-bench/svn-head`
   Meine Patches und Notizen liegen in Unterordnern von `/home/pg/Projekte/scid-bench/`,
   z. B. accuracy, accstats, movequality, timegraph, elobands, tactics, clouddb, pgnquote,
   pgnsemi, pgntext. In vielen gibt es eine `STAND.md`, die zuerst gelesen werden sollte.
   Prüfe, welche dieser Patches schon in svn-head enthalten sind.
2. **Scid on the go** (Android, nutzt den Scid-C++-Kern über JNI): https://github.com/gkalab/scidonthego
3. **DroidFish** (Android): https://github.com/peterosterlund2/droidfish

## Feste Vorgaben (nicht neu diskutieren)
- Es wird eine **neue App**, KEIN Fork von DroidFish. DroidFish wird seit Jahren nicht mehr
  weiterentwickelt. Einzelne Teile daraus dürfen übernommen werden, wenn sie sauber passen.
- **Lizenzen sind kein Thema.** Alles ist frei. Nur die Lizenz der neuen App in einem Satz
  festlegen, dann nicht weiter prüfen.
- **.si4 muss unterstützt werden** (lesen, und schreiben, wenn sinnvoll machbar).
- **.si5 nur, wenn Scid on the go es bereits kann**, damit es leicht übernommen werden kann.
  Bitte im Code von Scid on the go nachprüfen und das Ergebnis mit Belegstelle
  (Datei/Funktion) angeben.
- Ich teste auf einem **Motorola Moto G30** (per adb angeschlossen; Android-Version selbst prüfen).
- Kommunikation mit mir auf **Deutsch**.

## Gewünschte Kernfunktionen (Beispiele, die Liste ist nicht vollständig)
- Optionale **Ampelfarben für Engine-Pfeile** (wie in Scid vs PC)
- Die eingebauten **ca. 60.000 Puzzles** aus Scid vs PC (Herkunft und Format im Quellcode finden)
- **Automatische Partieanalyse mit Bewertungsgraph** (Scid vs PC: Annotate, Score-Graph,
  Genauigkeit/Zugqualität, siehe meine Patches)
- **Integrierte Engines**, vor allem die aktuelle Stockfish-Version, dazu externe UCI-Engines
- **Fehlerfreies Lesen von Lichess-analysierten Partien**: `[%eval]`, `[%clk]`,
  `[%cal]`/`[%csl]`, NAGs, Kommentare, Varianten
- Alles Weitere, was in den drei Projekten auf Android sinnvoll ist. Das sollst du
  heraussuchen und bewerten.

## Deine Aufgaben, Phase A (nur Analyse und Dokumente, noch kein App-Code)
Lege das Projekt unter `/home/pg/Projekte/schach-android/` an (Namensvorschlag für die App
erwünscht) und erstelle dort:

1. **ANALYSE.md**: für jedes der drei Projekte: Aufbau, Build-System, Alter der
   Abhängigkeiten, Zustand, welche Teile wiederverwendbar sind (Code direkt, Code als Vorlage,
   nur Idee). Besonders wichtig: Wie gut lässt sich der si4-Code aus Scid on the go
   übernehmen, und ist es besser, den C++-Kern direkt aus svn-head (Scid vs PC) zu nehmen?
2. **FUNKTIONSKATALOG.md**: Tabelle mit Funktion, Herkunft, Priorität (V1 / V2 / später),
   geschätztem Aufwand und Art der Übernahme. Halte V1 bewusst klein.
3. **ARCHITEKTUR.md**: Sprache und UI-Technik, Modulaufbau, JNI-Schicht für den
   Scid-Kern, Engine-Anbindung (NDK-Build, UCI-Prozess, Umgang mit der Größe des NNUE-Netzes
   und der APK-Größe), Speicherung der Puzzles, PGN-Parser, Analyse-Ablauf, minimale
   Android-Version, Offline-Fähigkeit.
4. **ENTSCHEIDUNGEN.md**: jede wichtige Entscheidung mit Begründung und den verworfenen
   Alternativen.
5. **PLAN.md**: Meilensteine. Meilenstein 1 ist eine App, die sich baut, auf dem Moto G30
   startet, ein Brett zeigt und eine .si4-Datei öffnet.
6. **STAND.md**: Übergabedatei. Sie muss so geschrieben sein, dass ein anderes Modell
   (Claude Opus) ohne diesen Chatverlauf nahtlos weiterarbeiten kann. **Halte sie während der
   ganzen Arbeit aktuell**, nicht erst am Ende. Mein Guthaben für dich kann jederzeit enden.

Prüfe außerdem, was auf meinem Rechner (Manjaro Linux) für den Android-Build schon da ist
(SDK, NDK, Gradle, Java) und was fehlt. Installiere nichts ohne Rückfrage.

**Danach kurz anhalten** und mir die Basisentscheidungen, den V1-Umfang und offene Fragen
zusammenfassen. Das dient nur meiner Kontrolle der Richtung. Phase B machst du danach selbst.

## Phase B (nach meinem OK, von dir selbst umgesetzt)
Baue das Grundgerüst nach ARCHITEKTUR.md bis Meilenstein 1, auf dem Moto G30 getestet.
Gerade die schwierigen Teile (JNI/si4, Engine-Anbindung, Modulaufbau) sollst du selbst
umsetzen. Halte STAND.md dabei laufend aktuell, damit Opus übernehmen kann, falls mein
Guthaben endet.

## Arbeitsregeln
- Nur Belegtes behaupten: Aussagen über fremden Code mit Datei/Funktion belegen.
  Unsicheres als unsicher kennzeichnen.
- Dein Aufwand soll in Analyse, Architektur und schwierige Teile fließen (JNI, Engine,
  si4). Routinearbeit kann später Opus übernehmen. Schreib in STAND.md, was sich gut
  abgeben lässt.
- Keine Mails, keine Commits auf fremde Repos, keine Veröffentlichung ohne Rückfrage.
