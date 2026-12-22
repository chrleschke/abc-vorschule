# Agent Guide — Silbo (ABC Vorschule)

Dieses Repo wird mit Compound-Engineering-Workflows und Cursor-Agents bearbeitet.
Lies zuerst `[docs/PRODUCT_PRINCIPLES.md](docs/PRODUCT_PRINCIPLES.md)`.

## Verbindliche Produktquelle

1. **Produktprinzipien** — `docs/PRODUCT_PRINCIPLES.md`
2. **Aktueller Plan** — `docs/plans/*-plan.md` (wenn `implementation-ready`)
3. **Code & Content-Pack** — `app/src/main/...` und `app/src/main/assets/content/`

Bei Widerspruch: Prinzipien und ausdrückliche Nutzerentscheidungen in der Session gewinnen;
Plan-Artefakte nicht stillschweigend umbiegen — Abweichungen dokumentieren.

## Standard-Arbeitsablauf

Für Feature- oder größere Änderungsarbeit diese Reihenfolge einhalten
(entsprechende CE-/Cursor-Skills nutzen, wenn verfügbar):


| Schritt | Skill / Aktion    | Zweck                                                 |
| ------- | ----------------- | ----------------------------------------------------- |
| 1       | **brainstorm**    | Problem, Alternativen, Entscheidung mit Nutzer klären |
| 2       | **plan**          | Unified Plan / Contract schreiben oder aktualisieren  |
| 3       | **doc-review**    | Plan/Doku gegen Prinzipien und Lücken prüfen          |
| 4       | **work**          | Implementieren (Tests + Build grün)                   |
| 5       | **code-review**   | Multi-Agent-Review vor Merge/Übergabe                 |
| 6       | **simplify-code** | Verhaltenstreue Vereinfachung der Branch-Diffs        |
| 7       | **doc update**    | Doku und Regeln an den Ist-Stand anpassen             |


Kleine, klar begrenzte Fixes dürfen Schritte 1–3 überspringen, **müssen aber Schritt 7 erfüllen**,
wenn sich UX-, Content- oder Prozessregeln ändern.

Nutze /superpowers:subagent-driven-development o.ä. um große Tasks sinvoll zu splitten.

## Dokumentation selbstständig aktualisieren

Der Agent **aktualisiert die Projektdokumentation von sich aus**, ohne extra Aufforderung, wenn:

- Produktprinzipien oder UX-Regeln sich ändern
- Content-Progression / Fibel-Regeln sich ändern
- der empfohlene Agent-Workflow sich ändert
- README-Build-/Smoke-Schritte veralten
- neue Konventionen entstehen, die künftige Sessions wissen müssen

Mindestens prüfen/aktualisieren:

- `docs/PRODUCT_PRINCIPLES.md`
- `AGENTS.md`
- `README.md`
- `.cursor/rules/*` (wenn Regeln für den Agenten gelten sollen)
- ggf. kurze Notiz in `docs/residual-review-findings/` bei bewussten offenen Resten

**Nicht** den Plan-Body als Fortschrittslog missbrauchen (Fortschritt lebt in Git).
Plan nur anfassen, wenn der Contract selbst falsch oder unvollständig ist.

## Kind-UI-Regeln & Trainer-Typen

**Vollständige, verbindliche Details:** [`docs/PRODUCT_PRINCIPLES.md` → Abschnitte 2–10](docs/PRODUCT_PRINCIPLES.md)

Kernpunkte (Kurzfassung):

- **Sechs autorierte Trainer-Typen** pro Lektion in fester Rangfolge (Visueller Spurensucher → … → Satz-Versteher → Rechnen). Reihenfolge fällt nicht zurück; `ContentValidator` erzwingt Struktur. Zur Laufzeit können sich abgeleitete Zusatz-Trainer (Jagd, Wort-Detektiv, Laut-Fresser, siehe unten) dazwischenschieben — sie sind keine siebten/achten autorierten Typen.
- **Buchstaben-/Silben-Jagd**: Optional bis zu 2× pro Lektion, keine separaten Autorierungen — wird zur Laufzeit aus letter_trace/syllable_merge abgeleitet (`SymbolHuntInsertion`). Herzmuschel voll → kurze Feier ohne erneutes Vorsprechen des Symbols (jeder Treffer hat es beim Antippen schon gesagt), dann automatisch weiter (jeder Treffer fliegt als Perle hinein, Tiefsee-Welt) — kein „Weiter"-Button, das Kind kann ihn nicht lesen. Kacheln sind weiche Kugeln: Drücken bläht sie verzögert bis +10 % auf, Loslassen kollabiert und ploppt, ein Treffer ploppt aus dem Feld (`HuntTileMorph`, PRODUCT_PRINCIPLES §10).
- **Wort-Detektiv**: „Finde den Buchstaben / den Laut / die Silbe im Wort", ebenfalls abgeleitet (`SymbolInWordInsertion`), eine Runde pro eingeführtem `word_build`-Wort, direkt nach dem letzten Wort-Bauer. Mehrzeichen-Grapheme (`Sch`, `ei`, …) heißen „Laut", nicht „Buchstabe". Grapheme kommen aus `WordGraphemes` — pack-abgeleitet und auf bereits eingeführte Lektionen beschränkt, sonst würde „Nest" in L07 zu `N·e·st` verschmelzen und das gesuchte `S` unantippbar machen. Seit Oktober 2026 unter dem Sternenhimmel: das Wort steht als *ein* Wort (Tipp-Flächen wachsen in die Höhe, Layout in `WordDetectiveLayout`), getrennt wird nur an verlässlichen Fugen (`SymbolInWordRound.breakBefore`), Treffer werden golden und füllen Stern-Silhouetten unter dem Wort; kein „Zeig mir".
- **Laut-Fresser**: „Füttere die Laut-Fresser" — dritter abgeleiteter Trainer (`SoundFeederInsertion`), direkt nach der Buchstaben-Jagd, ab L03. Zwei Monster mit je einem Laut, Bildkarten per Drag zum richtigen; Paar-Tabelle in `SoundPairs` (Kontrast/Aufwärmen/Vokal), Zuordnung und Karten in `SoundFeederDerivation` (deterministisch, Snapshot-Test). Fragt „welcher Laut", nie „wo". Monster-Stimme = Tonhöhe (`VoiceStyle`), Reaktionen im TTS-Profil `monster`; Laute sind das Lemma in der Index-Variante `monster` (Mikrofon-Aufnahmen, kein `soundTts`).
- **Distraktoren**: Im autorierten Content (Tray ≤ 5), oder verstreut im Hunt-Feld (bis 6, mit Wiederholungen).
- **Session-Modell**: Startseite (Karussell aus Bildkarten in Fibel-Reihenfolge, `PathScreen`; Anlauttabelle `LetterIndex` zum Wiederfinden) → jede Karte startet ihre Trainer-Sequenz, **nichts ist gesperrt** → wer das Ende erreicht (auch mit übersprungenen Trainern), dessen Karussell wandert zur nächsten Lektion → jede angefangene Lektion behält ihre Lesestelle, eine beendete beginnt von vorn. Vor/Zurück immer möglich.
- **Audio-First**: Kinder lesen nicht. Bilder, Icons, Layout, Sprache. Lesbare Labels nur wo nötig (Atom-Namen sind Aufgabe selbst).
- **Drag & Drop**: Committet bei echtem Treffer, sonst Snap-back. Keine Strafen.
- **Ansage und Anfassen**: Wort-Bauer, Satz-Architekt und Silben-Verschmelzer sind auch während der Ansage bedienbar; das gesprochene Echo wartet ihr Ende ab (`PromptEcho`). Gesperrt wird nur, wo das Gesuchte allein in der Stimme steckt (`PromptUnlock.locksDuringPrompt`, PRODUCT_PRINCIPLES §7).
- **Rechnen**: Zahlentürme (`NumberTowers`), keine Wörter, keine Bilder. 3 Zahlkacheln **oder** Kinder-Ziffernblock (`NumberPad`, keine System-Tastatur) — getippt wird ab Ergebnis 11, außer im ausdrücklichen Eltern-Modus „Mit Hilfe“ (`MathHinting.inputFor`). Kein Auflösen, keine Zähl-Hilfe: die Türme antippen ist die Hilfe. Ansage: Einleitung „Wie viel ist“ + ganze Aufgabe als ein Clip (`MathPromptSpeech.taskText`, Profil `math`, einzeln im TTS-UI kuratiert) — zusammengesetzte Zahl-Clips klangen in Betonung und Stimme zu uneinheitlich. Erfolg: Lob + Zahlwort vorgesprochen (kein sichtbarer Text). Fehlversuch: nur `Sfx.Blocked` + Nudge, **keine** Sprache. Progression Plus → Wegnehmen → Malnehmen.
- **Artikel im Erfolgs-Vorsprechen**: Substantiv-Lösungswörter werden mit Artikel
  vorgesprochen („das Haus"), Aufgabenstellungen nicht. Genus und Nomenklasse stehen am
  Atom, Regel in `AtomArticleSpeech`, Details in PRODUCT_PRINCIPLES §4/§7.



## Technik-Kurzüberblick

- Kotlin + Jetpack Compose, heller Papiergrund aus dem Babbel GDS (`paper green`, radialer
  Verlauf statt Fläche — Farbrollen, Kontrastgrenzen und Haptik-Vokabular siehe
  PRODUCT_PRINCIPLES §10; verworfene Alternativen als Kommentar in `Color.kt`)
- **Motion-Tokens** in `ui/theme/Motion.kt` (`AbcMotion`): Dauern, Easings, Federn aus einer
  Palette; eine Feder am Aufrufort bricht `AbcMotionTest` (PRODUCT_PRINCIPLES §10).
- **Ruhe-Bewegungen wechseln sich ab** (`LocalIdleTurn`, `ui/exercise/IdleHint.kt`): leuchtender
  Lautsprecher, lugende Muschel, atmende Silben-Kacheln. Wer eine neue baut, legt sie in
  `idleTurn.withLock { … }` (PRODUCT_PRINCIPLES §7).
- **Schriften** gebündelt unter `res/font/`: Lernschrift *Silbo Fibel* (Andika-Ableitung),
  UI-Schrift *Baloo 2*, Bildschrift *SilboEmoji* (Noto Color Emoji, auf den Pack gekürzt).
  Neubau mit `tools/fonts/build_fonts.py` — Pflicht, sobald ein neues Emoji in den Content
  kommt (`EmojiFontCoverageTest`). Keine Systemschrift, kein EmojiCompat.
- **Nachtwelten** unter `ui/world/`: `TrainerWorld` ordnet jedem Trainer seine Welt zu. Gemalt sind nur
  Dschungel (Spurensucher, `world_jungle.webp`) und Pilzhöhle (Laut-Fresser, `world_cave.webp`), alle
  anderen sind gezeichnet (`WorldBackground`, `WorldScenes`, `WorldScenesLanguage`). `ChromeColors`
  schaltet die Kopfzeile auf hell. Lerninhalt steht immer auf einer hellen Fläche (PRODUCT_PRINCIPLES §10) —
  einzige benannte Ausnahme: das große Wort des Wort-Detektivs als warme Leuchtschrift auf ruhigem Dunkel.
  Standbilder in der Welt: `NightWorldShotTest`, für den Wort-Detektiv `WordDetectiveShotTest`; auf dem eigenen Gerät per `adb shell am instrument`
  starten statt `connectedAndroidTest`, weil Gradle danach die App samt Spielstand deinstalliert.
- **Geräusche** unter `assets/sfx/`, synthetisiert von `tools/sfx/generate_sfx.py`, gespielt
  über `AbcSfx` (SoundPool). Eine Tat, ein Klang; keine Musik (PRODUCT_PRINCIPLES §7).
- Content: versioniertes JSON unter `app/src/main/assets/content/`
- Progress: DataStore
- Content-Schema v2: ein polymorpher `TaskSpec` pro Trainer (`trainer`-Diskriminator), Lektionen in `lessons.json`
- Pfad-Zustand in `progress/LessonGating.kt`: Abzeichen aus `taskStats`, Markierung aus `finishedLessonIds`/`lastFinishedLessonId`, Lesestellen in `pausedSessions`. `finishedLessonIds == null` heißt Spielstand von vor Dezember 2026 (Ableitung aus `taskStats`) — diesen Zweig nicht wegräumen
- Tests: `./gradlew :app:testDebugUnitTest`. Die Unit-Tests laden das **ausgelieferte**
  Content-Pack: `src/main/assets` ist als Test-Resource-Root eingetragen, es gibt **keine**
  zweite Kopie unter `src/test/resources/content/` mehr (die war unbemerkt veraltet, u. a.
  ohne die gesamte Rechnen-Progression — `ContentValidatorTest` war grün auf altem Content).
  Content-Fixtures also nie duplizieren, sondern den Pack im Test mutieren (`pack.copy(...)`).
- Sprachaufnahmen: `tools/tts/` erzeugt mit lokalem Qwen3-TTS ein Audio-Paket aus dem
  Content-Pack (`tools/tts/README.md`). Läuft mit `~/qwen-tts-test/.venv/bin/python`,
  nicht mit dem System-Python. `tools/tts/profiles.json` und `tools/tts/locks.json`
  enthalten kuratierte Entscheidungen — nie automatisiert überschreiben.
- Build: `./gradlew :app:assembleDebug`



## Geteilter Emulator

An diesem Repo laufen regelmäßig **mehrere Claude-Sessions parallel**, jede in einem
eigenen Worktree unter `.claude/worktrees/`, und alle teilen sich den einen
`uxreview`-Emulator. Ein `installDebug` oder `connectedDebugAndroidTest` aus einer
fremden Session ersetzt das Paket mitten im eigenen Lauf; Android killt den laufenden
Testprozess dann mit `killDueToPackageUpdate`, und der eigene Lauf endet ohne eine
einzige Assertion als **„Process crashed"**. Das ist kein eigener Bug — wer das für
einen hält, debuggt stundenlang fremde Installationen.

**Vor** `connectedDebugAndroidTest`, `installDebug` oder einer Sichtprüfung am
Emulator also erst nachsehen, wer sonst noch dran ist:

```bash
git worktree list && ps ax -o pid,command | grep "[c]onnectedDebugAndroidTest"
```

```bash
adb -s emulator-5554 logcat -d | grep "TestRunner: started" | tail -5
```

Testklassen, die es im eigenen Worktree nicht gibt, oder ein `lastUpdateTime`
(`adb -s emulator-5554 shell dumpsys package app.silbo.abcvorschule | grep lastUpdateTime`;
Builds von Branches vor dem 2026-09-11 heißen auf dem Gerät noch `app.abcvorschule` und liegen
als zweite App daneben),
das ohne eigenes Zutun weiterspringt, heißen: da arbeitet jemand anders.

**Maßnahmen, in dieser Reihenfolge:**

1. **Lock nehmen**, damit die Sessions sich nicht gegenseitig aus dem Lauf werfen —
   `mkdir` ist atomar, `flock(1)` gibt es auf macOS nicht:

   ```bash
   LOCK=/tmp/abc-emulator.lock; mkdir "$LOCK" 2>/dev/null && basename "$PWD" > "$LOCK/owner" && echo frei || echo "belegt von $(cat $LOCK/owner)"
   ```

   Nach dem Lauf **immer** `rm -rf /tmp/abc-emulator.lock`. Steht ein Lock, dessen
   Besitzer-Worktree gar nichts mehr laufen hat (`ps`-Prüfung oben), ist er abgestanden
   und darf weg.
2. **Gerät festnageln:** `ANDROID_SERIAL=emulator-5554` vor den Gradle-Aufruf. Ohne das
   fächert `connectedDebugAndroidTest` über *alle* angeschlossenen Geräte auf — und ein
   Telefon, das gleichzeitig per USB und per WLAN hängt, blockiert sich mit
   `INSTALL_FAILED_DUPLICATE_PACKAGE` selbst.
3. **Nur die eigene Klasse laufen lassen**, nicht das ganze Paket — kürzeres Fenster,
   kleinere Kollisionsfläche:
   `-Pandroid.testInstrumentationRunnerArguments.class=<voll.qualifizierte.Klasse>`.
4. **Bei „Process crashed" ohne Assertion:** Logcat auf `killDueToPackageUpdate` prüfen,
   und wenn es das war, den Lauf schlicht wiederholen, statt am eigenen Test zu suchen.

Details zum SDK-Setup in den Worktrees: siehe `README.md`.

**Der Emulator ersetzt das Gerät nicht.** Er läuft auf Android 17, das Testgerät (Motorola
edge 60 pro) auf Android 16 — bei Fenster-Insets und Tastatur weichen die beiden auseinander.
Der Pan-Bug der Kopfzeile (`windowSoftInputMode`, PRODUCT_PRINCIPLES §10) war auf dem Emulator
mit **keiner** Einstellung zu sehen, auf dem Gerät sofort. Wer einen Bug beim Aufklappen der
Tastatur, an Display-Ausschnitten oder an den Systemleisten sucht, prüft am Gerät:
`ANDROID_SERIAL=<phone-serial> ./gradlew :app:installDebug` und danach Screenshots plus
`adb -s <serial> exec-out uiautomator dump /dev/tty` — die Bounds aus dem Dump beweisen eine
Verschiebung, die auf einem Screenshot noch nach Absicht aussehen kann. Das Gerät gehört dem
Nutzer: vorher fragen, wenn er es nicht selbst angeboten hat.

## Definition of Done (Agent)

- Verhalten entspricht den Produktprinzipien
- Relevante Unit-Tests grün
- Doku/Rules bei Regeländerungen mitgezogen
- Keine Secrets committen; keine Force-Pushes ohne explizite Nutzeranweisung
