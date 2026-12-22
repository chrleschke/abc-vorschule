# Kompletter Review 2026-12-03 — offene Befunde

**Datum:** 2026-12-03 · **Status:** offen · **Stand:** `main` nach v1.2.1 (versionCode 7)

Sieben Review-Läufe haben Session/Fortschritt, Content, Audio, alle Trainer,
Shell/Pfad/Welten und Build/Release/Tooling durchgesehen. Layout- und
Bedienfehler sowie toter Code sind am selben Tag behoben (siehe Git-Historie).
Hier steht, was **bewusst liegen bleibt** — jeweils mit dem Grund.

Nichts davon wurde am Gerät geprüft; Layout-Aussagen sind gerechnet, die
Ableitungen (Jagd, Wort-Detektiv, Laut-Fresser) in Python nachgebaut.

Dieses Dokument ersetzt die Punkte 1 und 2 aus
`2026-08-26-vollstaendiger-code-review.md` (41 fehlende Clips → 4;
`SoundPositionTrainer` ist entfernt). Die Punkte 4–7 dort gelten weiter.

## 1. Content — braucht Autorierung und Produktentscheidungen

### 1.1 Satzanfang klein im Satz-Architekten — behoben 2026-12-22
28 von 41 Sätzen stehen mit kleinem ersten Wort da („der Regen ist kalt"),
weil die Atome `der/das/die/mein/wir/hier` klein sind und kein
`displayOverride` tragen (nur `s-hol-den-ball`, `s-ruf-mama`,
`s-es-ist-kalt` haben eines). Verstößt gegen PRODUCT_PRINCIPLES §4.
**Fix:** Großschreibung beim Aufbau von `sentenceWords` oder `displayOverride`
am ersten Wort, dazu eine Validator-Regel.

### 1.2 Ein Emoji, zwei Wörter — behoben 2026-12-22
🏠 Dach/Haus · 🌳 Baum/Park · 🛣️ Straße/Weg · 🏖️ Sand/Strand · ☕ Tee/Tasse ·
🐱 Katze/Pepe · ⚽ Ball/Fußball · 🧥 Jacke/Regenjacke · 🚌 Bus/Schulbus ·
🪺 Nest/Vogelnest · 🦉 Uhu/Eule. Im Laut-Fresser ist 🌳 die P-Karte „Park"
(L03) und die B-Karte „Baum" (L11, L15) — im Kontrastpaar B/P.
**Fix:** eigene Glyphen (dann `tools/fonts/build_fonts.py` neu bauen) oder
Wörter aus dem Fresser-Vorrat nehmen; Validator: Emoji eindeutig je Bild-Atom.

### 1.3 Bilder, die nicht zum Wort passen
- *(behoben 2026-12-22, kein Kartenpaar hängt mehr am Tisch)* „Tisch" ist 🍽️ und entscheidet `l19-sp1`, `l23-sp1`, `l24-sp1` gegen 🪑.
- `l12-t3` „Ä wie Äpfel" zeigt einen 🍎 (Atom Äpfel ist 🍎🍎).
- `l12-t5` „Ü wie Überraschung" zeigt 🎁 („Geschenk").
- Offen seit 2026-12-22: „Müll" 🚮 (Hinweisschild) und „Schneeball" ⚪ (grauer Kreis)
  haben in Noto kein besseres Emoji; es bräuchte eigene Zeichnungen.

### 1.4 Satz-Versteher mit zwei vertretbaren Bildern — behoben 2026-12-22
- `l31-sp1` „kleines Haus": Distraktor „Baumhaus" 🛖 ist eine Hütte.
- *(behoben 2026-12-22: „schwarzen Hut")* `l31-sp1` „roter Hut": Distraktor „Helm" ⛑️ ist rot (🎩 nicht angesehen).
- `l15-sp1` „baden im Sand": 🏖️ zeigt Wasser, Distraktor ist 🌊.
- Anzahl und Objekt wechseln gleichzeitig in L11, L12, L16, L17; Doppeltausch
  in L04 und L28 — lösbar, ohne den Satz zu lesen.

### 1.5 Phase 8: Ganzwort-Kacheln vor dem Wortbau
14 Kacheln im Silben-Verschmelzer zeigen ein Teilwort, das erst danach gebaut
wird (`l27-m1` Hand, `l28-m1/m2` Kuchen/Brot, `l29-m1` Ball, `l30-m1` Bär,
`l31` Schnee/Mann, `l32-m2` Sonne/Blume, `l33` Tasche/Bus, `l34` Müll/Tonne/Lampe).

### 1.6 Wort-Detektiv übt den Fokus-Laut nicht
`SymbolInWordDerivation` wechselt Buchstabe/Silbe nach Rundenindex. Folge:
L02 O, L11 B, L19 A, L21 T, L26 X bekommen keine Runde mit dem neuen
Buchstaben, obwohl ein passendes Wort gebaut wird. Kein Wort mit dem
Fokus-Graphem in der eigenen Lektion: L06 N, L14 J, L18 C, L23 Ch.

### 1.7 `WordGraphemes`: Dehnungs-h und inneres „st"
„Hausschuh" (L27) wird zu H·au·s·sch·u·h: das stumme h am Ende zählt als
Treffer. `uh`/`ee`/`ie` fehlen als Einheit, obwohl der Validator sie beim
Schneiden so behandelt. „st" verschmilzt auch im Wortinneren (Vogelnest).

### 1.8 Laut-Fresser prüft nur die Schreibung
`SoundPairs`/`SoundFeederDerivation` nehmen „Clown" und „Pony" als O-Wörter
(L20, Paar I/O). Latent dasselbe für ck/x/qu bei K und z bei T/S. G hat nur
zwei Karten (Gabel, Gras).

### 1.9 Rechnen: Lösung immer in der Mitte, viele Wiederholungen
*2026-12-22: jede Aufgabe höchstens zweimal (62 von 68 verschieden). Offen bleibt die
Lösung in der Mitte.*

`MathHinting.threeChoices` liefert {n−1, n, n+1}; bei 30 wird 31 angeboten.
Von 68 Runden sind 48 verschieden (8−3 und 9−4 je sechsmal).
**Nicht nebenbei behoben**, weil Distraktor-Streuung und Aufgabenauswahl
didaktische Entscheidungen sind.

### 1.10 Distraktoren
Alle 105 `word_build`-Runden sind distraktorfrei, auch die Wiederholungen
L19–L26. `gut` (`l28-s1`, `l29-s1`) und `leer` (`l33-s1`) kommen nur als
Distraktor vor, nie als geübtes Wort. Einwort-Satzrunden ohne
Fehlermöglichkeit: `l01-t8`, `l02-t9`, `l03-t9b`, `l19-t9`, `l20-t9`.

### 1.11 Kacheln am falschen Atom
Schnitte, die weder Silbe noch Buchstabe sind (To+m, Ha+l+l+o, Qua+l+le,
Ta+x+i, Ha+n+d), und Kacheln am Buchstaben-Atom, obwohl ein Silben-Atom
existiert (`l07-t7` Ro, `l15-t6` Fu, `l15-t8` se, `l34-w3` pe, `l12-t8` Kü).

### 1.12 Validator- und Ladelücken
- Nicht geprüft: Emoji-Doppelgänger, Satzanfang groß, Fokus-Graphem kommt in
  einem gebauten Wort vor, Distraktor bereits geübt, Teilwort vor Kompositum.
- 80 Runden tragen den toten Schlüssel `"blocks": []`; `ignoreUnknownKeys`
  schluckt auch Tippfehler in Feldnamen. `operation` hat Default `add`,
  20 Runden verlassen sich darauf.
- Ein einziger Validator-Fehler sperrt die ganze App und zeigt dem Kind den
  rohen Validatortext (`SessionViewModel.bootstrap`).

## 2. Audio

### 2.1 Vier fehlende Clips
`Äu`, `das Auto`, `die Maus`, `die Sonne` stehen nicht in
`assets/audio/index.json`. Ohne deutsche TTS-Stimme bleibt das Ziel der Jagd
in L12 stumm. Die Clips sind gerendert, aber nicht gelockt — braucht einen
Durchgang im TTS-UI (kuratieren, locken, exportieren), deshalb nicht nebenbei.

### 2.2 Niemand bemerkt fehlende Clips
`audit_missing_audio.py` meldet „True gaps 0" und zählt die vier nur als
„rendered, not locked"; `PRAISE_PHRASES` dort hat 20 Einträge, die App 39.
Es fehlt ein Unit-Test „jeder zur Laufzeit gesprochene Text hat einen
Index-Eintrag" (Pack + Ableitungen + `SuccessSpeech` + Zahlwörter 0–30 + Lob).

### 2.3 Kleineres
- Kein Audio-Fokus: Hintergrundmusik auf dem Elternhandy übertönt Ansagen.
- Stimmwahl nimmt die erste beliebige `de-DE`-Stimme aus einem Set, ohne
  `KEY_FEATURE_NOT_INSTALLED` zu filtern.
- Tipp-Echos (Türme, Kacheln) sprechen in die Erfolgsphase hinein.
- 29 Wort-Clips (~110 KB) werden nie abgespielt (Affe, Ampel, Blatt, …, Äpfel).
- „Bäh!"/„Mmmmh!" bekommen über `variantPitch` nur eine Halbstufe Tonhöhe
  statt 0,75/1,3 — Absicht unklar, §7 sagt „Laufzeit-Tonhöhe der Seite".

## 3. Fortschritt und Session

### 3.1 Content-Update öffnet abgeschlossene Lektionen wieder
`LessonGating.isCompleted` leitet den Abschluss nur aus den **aktuellen**
`taskIds` ab. Mit 1.1.1 kamen `l07-t8a` und `l21-t8c` dazu: wer L07 auf 1.1.0
abgeschlossen hatte, sah sie wieder als „angefangen", L08 ggf. gesperrt.
**Fix:** Abschluss monoton persistieren (`completedLessonIds`), gesetzt beim
Übergang in den End-Screen. Eigene Entscheidung, weil sie das gespeicherte
Schema erweitert.

### 3.2 Finale ohne vollständige Lektion
Der End-Screen kommt, sobald die letzte Runde des letzten Trainers gelöst
ist — auch wenn per Chevron ein Trainer übersprungen wurde. Feier läuft, die
Folgelektion bleibt gesperrt, ohne Hinweis. Spannung zwischen §5
(„End-Screen nur beim echten Abschluss") und „Vor/Zurück immer möglich".

### 3.3 Unlesbarer Spielstand wird überschrieben
`ProgressRepository.decode` liefert bei jedem Fehler `LearnerProgress()`, das
nächste `update` schreibt darüber. Kein `schemaVersion`, kein Backup des
Rohstrings, kein `coerceInputValues`. Heute ohne Auslöser, aber eine
umbenannte Enum-Konstante genügt.

### 3.4 Wiedereinstieg nur nach Kaltstart
`exitLesson` behält den Snapshot, `openLesson` vom Pfad startet aber bei 0/0
und überschreibt ihn. Umgekehrt landet ein Neustart nach bewusstem Verlassen
mitten in der Lektion.

### 3.5 Kleineres
- `openLesson`-Fehler aus `bootstrap()` endet in einer Dauerschleife, weil
  der Snapshot nicht gelöscht wird.
- Schreibvorgänge hängen am `viewModelScope`; `runCatching` schluckt die
  `CancellationException` (vermutet, DataStore-Quellen nicht geprüft).
- `difficultyBand` ist weiter toter Vertrag (68 Runden, keine mit Band).
- `SessionViewModel` und `SpeechController` haben keinen Test;
  kein `rememberSaveable` in den Trainern.

## 4. Gestaltung — Entscheidung des Nutzers nötig

- **Splash/Fenstergrund** sind Papierweiß, die erste sichtbare Fläche ist seit
  September immer dunkel (weißer Blitz im hellen Systemmodus).
- **Elterntür:** 1,5 s Halten, ein Toast erklärt es bei jedem Tipp. Dahinter
  nichts Destruktives, aber „Reihenfolge frei" ist nicht rücksetzbar.
- **Spurensucher:** 32 von 109 Strichen haben nur einen Stern am Ende; ein
  Mini-Zug am Strichende genügt, die Schreibrichtung wird nicht verlangt.
  Bewusst nicht angefasst („Spurensucher bleibt wie er ist").
- **Zeichenlast:** Welten, Laternen, Käfer und Fresser legen pro Frame Paths
  und Brushes an und zeichnen in voller Bildrate. Nicht gemessen; Vorbild für
  die Lösung ist `FogRingPainter`.

## 5. Release und Betrieb

- **Tablets:** Bei `targetSdk 36` ignoriert Android 16 `screenOrientation`
  auf Displays ≥ 600 dp. Kurzfristig
  `PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY`, mittelfristig Inhalt als
  zentrierte Hochkant-Spalte.
- **Audio-Master ohne Backup:** `tools/tts/out/` (195 MB, 27 Mikrofon-
  Rohaufnahmen, 56 Sidecars) ist ignoriert, Time Machine nicht eingerichtet.
  `tools/tts/README.md` nennt den Ordner „jederzeit neu erzeugbar" — stimmt nicht.
- **App-Größe:** Audio 7,55 MB von 10,6 MB APK. `export.py` setzt keine
  Opus-Bitrate (Schnitt 40,8 kbps); 24 kbps brächten ~3 MB, brauchen aber
  einen Hörtest und die Master.
- **Kein CI, keine Tags, Lint rot:** `MissingClass` für
  `androidx.startup.InitializationProvider` ist ein Fehlalarm; sauberer Fix
  ist die ausdrückliche Abhängigkeit `androidx.startup:startup-runtime`.
- **Datenschutztext:** sagt TTS „ohne Netzwerk" zu; `SpeechController`
  schließt eine Netzwerk-Stimme als Fallback nicht aus.
- **`allowBackup="true"` ohne Regeln:** der Spielstand kommt nach einer
  Neuinstallation zurück; `full-description.txt` sagt „mit dem Deinstallieren
  gelöscht". Dieselbe Datei beschreibt noch das alte Rechnen mit Bildern.
- **Lizenzen:** OFL-Texte liegen im APK, sind aber in der App nicht
  erreichbar; Apache-Hinweise fehlen.
- **TTS-Web-UI:** FastAPI auf 127.0.0.1:8420 ohne Origin-/Host-Prüfung;
  `export.py` und `glyph_curves.py` schreiben nicht atomar.
- **Upload-Schlüssel:** `~/silbo-upload.jks` hat Modus 0644 und liegt nur auf
  diesem Rechner.
- **Versionen:** Kotlin 2.2.10 → 2.5.0, Compose-BOM 2025.12 → 2026.12,
  AGP 9.4.0 → 9.5.3, compileSdk 36 → 37; acht AGP-9-Opt-outs in
  `gradle.properties`.
- **Doku-Drift:** `docs/plans/*` stehen auf `implementation-ready`,
  `play-console-checkliste.md` auf versionCode 1.

## 6. Git-Stand nach dem Aufräumen

- Alle 15 Worktrees unter `.claude/worktrees/` sind entfernt, 48 gemergte
  lokale Branches gelöscht.
- `claude/lautfresser-qwen-tts-sibilants` ist gemergt (Doku + Experimente);
  `tools/tts/profiles.json` blieb auf dem Stand von `main`.
- **Nicht gemergt, Branch bleibt:** `claude/rechenscreen-addition-subtraktion-f15773`
  (24 Commits, Zehnerfeld-Rechnen, durch die Zahlentürme ersetzt).
- **Sicherung:** `claude/rechnen-audio-wip-2026-10-01` hält fünf uncommittete
  Phonem-Zuschnitte (H, K, la, pa) aus dem Worktree `rechnen-audio`; `main`
  hat dafür neuere Takes.
- Drei leere Ordner (`panda-helm`, `pfad-kloetze`, `store-shots`) liegen noch
  unter `.claude/worktrees/` und können von Hand gelöscht werden.

## 7. Am selben Tag behoben — am Gerät noch zu prüfen

Die Fixes sind per Unit-Test (877 grün) und Build geprüft, **nicht** am Gerät
oder Emulator; die instrumentierten Bounds- und Shot-Tests liefen nicht.

- **Wort-Bauer:** ungleich breite Rahmen (Qua·l·l·e), 48-dp-Rahmen auf 320 dp,
  Tray-Höhe bei Systemschrift 1,5–2,0; hinteres Doppel-„l" ziehen. Die
  Rechnung nimmt 0,72 em Glyphbreite an.
- **Rechnen:** gestauchter Sprung bei großen Zahlen („30 − 15") lesbar?
  52-dp-Tasten auf 320 dp; 300 ms Trommel-Sperre (auch Satz-Versteher).
- **Spurensucher:** Ein-Finger-Gefühl unverändert? Handballen im Kasten und
  neuer Strich; Glyph und Jagd-Feld stehen still, wenn „Zeig mir" erscheint
  (das Jagd-Feld ist dauerhaft um Knopfhöhe + 14 dp niedriger).
- **Drag:** Zwei-Finger-Fälle im Wort-Bauer und Laut-Fresser; Karten und
  Rahmen haben keinen Ripple mehr — reicht die Tipp-Rückmeldung?
- **Pfad:** Himmelsanteil bei Lektion 25–34 und ob die jetzt sehr dezente
  Parallaxe gefällt (`HillParallax`, `CapPerParallax`); „alles geschafft"
  ohne Pfeil und Ring; frühe Lektion wiederholen ohne Lauf über den Pfad.
- **Halten zum Verlassen** mit Animator-Dauer 0; Lautsprecher-Tipp während
  der Ansage.

Kleinere Reste aus den Fixes: das Lautsprecher-Replay im Laut-Fresser läuft
weiter in einem ungekeyten `scope.launch`; `SentencePegSizing.fitted` skaliert
das Polster mit (Glyph kann ~2 dp überstehen, im Pack heute kein Fall); der
`revealed`-Pfad in `NumberTowers` ist vermutlich nicht mehr erreichbar; eine
Handvoll ungenutzter Importe (`NumberTowers.kt`, `SentencePictureTrainer.kt`,
`VisualQuantityBoard.kt`, `MainActivity.kt`, `ParentSheet.kt`,
`AbcSegmentedProgress.kt`).
