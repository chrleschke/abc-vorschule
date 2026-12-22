# Silbo – ABC Vorschule

**Name.** Die App heißt **Silbo** (Kunstname nach der Silbe, dem Kern der Lese-Mechanik).
Unter dem Icon und in den Systemeinstellungen steht nur „Silbo" (`app_name`); der Store-Titel
lautet „Silbo – ABC Vorschule" (Gedankenstrich, 21 Zeichen) und wird in der Play Console gepflegt.
Package-ID (`applicationId`) ist `app.silbo.abcvorschule` — die Store-Identität, nach dem ersten
Upload unveränderlich; bewusst ohne Personen- oder Kontonamen. Der Kotlin-Namespace
`app.abcvorschule`, Repo-Slug `abc-vorschul-app` und Gradle-Projektname bleiben davon unberührt.
Für `adb` heißt das: `run-as`/`dumpsys package` mit `app.silbo.abcvorschule`, Klassennamen weiter
`app.abcvorschule.…`, Test-Paket `app.silbo.abcvorschule.test`.

Kostenlose, werbefreie Android-Vorschul-App (ca. 4–7 Jahre) für Lesen und Rechnen auf Deutsch.
Helles, warmes Cream-UI, offline nach Installation. Ein Fibel-Pfad aus 34 Lektionen; jede Lektion
läuft sechs autorierte Trainer-Typen in fester didaktischer Reihenfolge über einen gemeinsamen
Content-Graphen — ein Typ darf sich wiederholen oder fehlen, zurück geht die Reihenfolge nie.
Zur Laufzeit abgeleitet, nie autoriert: Buchstaben-/Silben-Jagd und Wort-Detektiv als
Übungselemente zwischen den Trainern.

## Dokumentation

| Dokument | Inhalt |
|----------|--------|
| [`docs/PRODUCT_PRINCIPLES.md`](docs/PRODUCT_PRINCIPLES.md) | Produkt- und UX-Grundprinzipien (verbindlich) |
| [`AGENTS.md`](AGENTS.md) | Wie Agents arbeiten sollen (brainstorm → … → doc update) |
| [`docs/plans/`](docs/plans/) | Unified Plans / Product Contracts |
| `.cursor/rules/` | Immer aktive Cursor-Regeln |

## Requirements

- JDK 17+
- Android SDK (compileSdk 36)
- Emulator oder Gerät (deutsche TTS-Stimme empfohlen)

## Build

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Die Agent-Worktrees unter `.claude/worktrees/` tragen **keine** `local.properties`,
Gradle findet das SDK dort also nicht. Dort jedem Aufruf das SDK voranstellen, statt
eine `local.properties` anzulegen (die gehört nicht ins Repo, und die Worktrees werden
neu erzeugt):

```bash
ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew :app:testDebugUnitTest
```

Install:

```bash
./gradlew :app:installDebug
```

### Instrumentierte Tests und Layout-Screenshots

> **Erst prüfen, wer sonst auf dem Emulator ist.** Mehrere Claude-Sessions arbeiten
> parallel in eigenen Worktrees und teilen sich den einen `uxreview`-Emulator; eine
> fremde Installation killt den eigenen Testprozess mitten im Lauf
> (`killDueToPackageUpdate` → „Process crashed" ohne Assertion). Prüfschritte, Lock und
> die restlichen Gegenmaßnahmen stehen in
> [`AGENTS.md` → Geteilter Emulator](AGENTS.md#geteilter-emulator).

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

`SentenceOrderPegBoundsTest` misst die gerenderten Pegs des Satz-Architekten gegen
die Bühnenkante — die Rechnung dahinter prüft `SentencePegSizingTest` in den
Unit-Tests. `SymbolHuntTileBoundsTest` tut dasselbe für die Streukacheln der
Buchstabenjagd, gegen `SymbolHuntLayoutTest` als Geometrie-Gegenstück.
`TraceRewardBoundsTest` prüft die Belohnungskarte des Spurensuchers (Wortzeile ganz
sichtbar, kein Umbruch im Wort) und legt dabei je Fall ein Standbild ab.
Die Shot-Tests behaupten nichts, sie **rendern**: Layout in mehreren Breiten und
Systemschriftgrößen, und Filmstreifen der Morphs bei angehaltener Testuhr. Sie
legen ihre PNGs an **zwei verschiedenen Orten** ab — welchen Weg man zum Abholen
braucht, hängt also am Test:

| Test | Zielordner | Abholweg |
|------|-----------|----------|
| `SentenceOrderPegShotTest` | `filesDir/pegshots` | `run-as` (A) |
| `SentenceOrderMorphShotTest` | `filesDir/morphshots` | `run-as` (A) |
| `WordBuildMorphShotTest` | `filesDir/wordbuildmorphshots` | `run-as` (A) |
| `SoundFeederShotTest` | `filesDir/feedershots` | `run-as` (A) |
| `TraceRewardBoundsTest` | `filesDir/rewardshots` | `run-as` (A) |
| `NightWorldShotTest` | `filesDir/worldshots` | `run-as` (A) |
| `WordDetectiveShotTest` | `filesDir/detectiveshots` | `run-as` (A) |
| `PathAdvanceShotTest` | `filesDir/pathshots` | `run-as` (A) |
| `SymbolHuntMorphShotTest` | `additionalTestOutputDir/huntmorphshots` | Gradle (B) |
| `MathBoardShotTest` | `additionalTestOutputDir/mathboardshots` | Gradle (B) |

**Weg A — `filesDir` + `run-as`.** `filesDir` statt `externalCacheDir`, weil das auf
einem frischen Emulator null ist. Gradle deinstalliert die APK nach dem Lauf, also
erst von Hand installieren und dann direkt instrumentieren:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

```bash
adb shell am instrument -w -e class app.abcvorschule.ui.exercise.SentenceOrderPegShotTest app.silbo.abcvorschule.test/androidx.test.runner.AndroidJUnitRunner
```

```bash
for f in $(adb shell run-as app.silbo.abcvorschule ls files/pegshots | tr -d '\r'); do adb exec-out run-as app.silbo.abcvorschule cat "files/pegshots/$f" > "$f"; done
```

`run-as` funktioniert nur auf debuggable Builds und **nicht auf einem nicht gerooteten
Gerät** — dort ist es gesperrt. Deshalb Weg B für die Jagd- und Rechen-Shots.

**Weg B — `additionalTestOutputDir`, von Gradle abgeholt.** Diese Tests lesen den
Ordner aus den Instrumentation-Argumenten; AGP setzt ihn selbst und zieht die Dateien
nach dem Lauf herunter. Kein `run-as`, kein manuelles Installieren:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.abcvorschule.ui.exercise.SymbolHuntMorphShotTest
```

Die PNGs liegen danach lokal unter
`app/build/outputs/connected_android_test_additional_output/…/huntmorphshots/` — AGP legt
darunter noch je einen Ordner pro Variante und Gerät an.
Kommt der Lauf ohne das AGP-Argument (etwa per `adb shell am instrument`), fallen beide
Tests auf `getExternalFilesDir(null)` zurück — den sieht die adb-Shell wegen Scoped
Storage aber nicht zuverlässig, also besser über Gradle laufen lassen.

## Release-Signierung und Play-Store-Upload

Der Store bekommt ein **Android App Bundle** (`.aab`), signiert mit einem **Upload-Schlüssel**.
Den eigentlichen App-Signaturschlüssel erzeugt und verwahrt Google (Play App Signing); der
Upload-Schlüssel ist nur die Eintrittskarte in die Play Console und lässt sich bei Verlust dort
zurücksetzen. Der Schlüssel liegt **nie im Repo** (`.gitignore`: `keystore.properties`, `*.jks`).

1. **Upload-Schlüssel einmalig erzeugen** — außerhalb des Repos, mit eigenem Passwort
   (die Abfragen beantwortet man selbst, nichts davon gehört in eine Datei im Projekt):

   ```bash
   keytool -genkeypair -v -keystore ~/silbo-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```

   Die `.jks` und das Passwort sichern (Passwort-Manager, zweiter Ort). Ohne beides kann man
   den Upload-Schlüssel nur noch über den Play-Support zurücksetzen lassen.

2. **`keystore.properties` im Projektstamm anlegen** (wird von `app/build.gradle.kts` gelesen,
   ist per `.gitignore` ausgeschlossen):

   ```
   storeFile=/Users/<name>/silbo-upload.jks
   storePassword=<Passwort>
   keyAlias=upload
   keyPassword=<Passwort>
   ```

3. **Bundle bauen** — landet in `app/build/outputs/bundle/release/app-release.aab`:

   ```bash
   ./gradlew :app:bundleRelease
   ```

   (in einem Worktree mit `ANDROID_HOME=~/Library/Android/sdk` davor.) Ohne
   `keystore.properties` bricht der Build **nicht** ab, sondern signiert das Bundle
   mit dem Debug-Schlüssel — die Play Console lehnt es dann beim Upload ab. Vor dem
   Hochladen also nachsehen, wer signiert hat:

   ```bash
   unzip -p app/build/outputs/bundle/release/app-release.aab 'META-INF/*.RSA' | keytool -printcert | head -2
   ```

   `CN=Android Debug` heißt: nicht hochladen, erst Schritt 2 nachholen.

   Und: aus einem **sauberen** Baum bauen. `app/src/main/assets/audio/` gehört zum
   Bundle; ein Checkout mit laufender TTS-Kuratierung lädt halbfertige Clips in den
   Store hoch.

4. **Release vor dem Upload durchspielen**: `./gradlew :app:assembleRelease` baut zusätzlich eine
   installierbare Release-APK; ohne `keystore.properties` wird sie mit dem Debug-Schlüssel
   signiert, mit dem Upload-Schlüssel sonst. R8 läuft in diesem Buildtyp — Serialisierung
   bricht unter ihm still, deshalb ist das Durchspielen kein Nice-to-have: Pfad lädt mit
   Lektionsschildern, eine Lektion läuft durch, Fortschritt bleibt nach Neustart, Sprachausgabe
   kommt aus den Clips. `app/proguard-rules.pro` führt die drei Prüfungen einzeln auf.

5. **Bei jedem weiteren Upload** `versionCode` in `app/build.gradle.kts` um eins erhöhen
   (die Play Console lehnt gleiche oder kleinere Werte ab) und `versionName` sichtbar
   anpassen (`1.0.1`, `1.1.0`, …).

Die Texte für den Store-Eintrag, die Datenschutzerklärung (Pflicht-URL, auch ohne Datenerhebung)
und die Schritt-für-Schritt-Liste für die Play Console liegen unter `docs/release/`, die
Grafik-Quellen (Icon 512×512, Feature-Grafik 1024×500) unter `docs/release/store/`. Was tatsächlich im Store steht — Texte, Icon, Feature-Grafik, Screenshots — liegt unter `app/src/main/play/` und geht per `./gradlew :app:publishReleaseListing` in die Play Console (Service-Konto, siehe `play { }` in `app/build.gradle.kts`).

## Content-Pack (Schema v2)

`app/src/main/assets/content/`

| Datei | Inhalt |
|-------|--------|
| `pack.manifest.json` | `schemaVersion`, `packId`, Titel, Locale |
| `atoms.json` | Buchstaben (mit Strichdaten für den Spurensucher), Silben, Wörter, Bildwörter |
| `sentences.json` | Sätze als Atom-Folgen |
| `tasks.json` | Ein Eintrag pro Trainer, `trainer`-Feld als Typ-Diskriminator, 1..n Runden |
| `lessons.json` | 34 Lektionen in Fibel-Reihenfolge; `authored` = spielbar, `planned` = ohne Inhalt, nicht auf dem Pfad |
| `finales.json` | Ein kurzer Satz plus Bildreihe (`pictureAtomIds`) je Lektions-Ende |

Autoriert: alle 34 Lektionen (Phase 1–8) — 18 Basis-Lektionen mit dem Buchstabenpfad, 8
Wiederholungen und 8 Lektionen der Phase 8 für zusammengesetzte Wörter. Derzeit steht keine
Lektion auf `planned`; der Status bleibt im Schema erhalten, damit künftige Lektionen
angelegt werden können, ohne Code zu ändern; auf dem Pfad erscheinen sie erst als `authored`.

Die sechs autorierten Trainer-Typen in Rangfolge (`ContentValidator.TrainerOrder`):
`letter_trace` · `syllable_merge` · `word_build` · `sentence_order` ·
`sentence_picture` · `count_add`. `symbol_hunt` und `symbol_in_word` stehen nie im Content —
sie entstehen erst zur Laufzeit (`SessionTrainers`).

Der Validator prüft die Reihenfolge über den **Rang**, nicht über Vollständigkeit: eine autorierte
Lektion muss mit `letter_trace` beginnen, mit `count_add` enden und dazwischen nicht-fallend
bleiben. Wiederholte Typen (l01 hat zwei `letter_trace`, zwei `count_add`)
und ausgelassene Typen sind erlaubt, ein Rücksprung nicht. Abgelehnt wird ein Pack außerdem, wenn
eine autorierte Lektion einen abgeleiteten Trainer enthält, Kachelfolgen das Zielwort nicht
buchstabieren, eine Summe nicht stimmt, Strichdaten fehlen oder Referenzen ins Leere zeigen.

## Schriften, Geräusche und Buchstabenpfade

All das wird aus Werkzeugen im Repo erzeugt und als fertige Datei eingecheckt — die
Quellen liegen nicht im Repo:

- `tools/fonts/build_fonts.py` baut `res/font/silbo_fibel_*.ttf`, `baloo2.ttf` und
  `silbo_emoji.ttf` (Quell-URLs und Aufruf im Skriptkopf, braucht `fonttools`). Neu
  bauen, sobald ein neues Emoji in den Content kommt — `EmojiFontCoverageTest` meldet es.
  Lizenztexte (SIL OFL) liegen unter `assets/licenses/`.
- `tools/sfx/generate_sfx.py` erzeugt die zwölf Geräusche unter `assets/sfx/` (nur
  Python-Standardbibliothek plus `ffmpeg` mit libopus).
- `tools/glyph_curves.py` erzeugt die **runden** Nachzeichen-Pfade in `atoms.json`
  (O, C, G, S, J, U, B, P, R, D, ß und ihre Mehrzeichen-Formen) aus Ellipsen und
  Bézierkurven, dicht abgetastet. Runde Pfade nicht von Hand in `atoms.json` ändern,
  sondern im Skript; gerade Striche bleiben handautoriert. Danach
  `tools/render_glyphs.py` zur Sichtprüfung. `GlyphLetterformTest` lässt pro Punkt nur
  einen sanften Knick (≤ 12°) oder eine klare Ecke (≥ 30°) zu.

## Offline-Smoke-Skript (manuell)

1. `./gradlew :app:installDebug`, Gerät in den Flugmodus.
2. App öffnen → die **Startseite** erscheint: ein Karussell aus Bildkarten, Lektion 1 (Mond, Ampel)
   steht in der Mitte und leuchtet. Nach gut einer Sekunde zupft es einmal zur Seite. Wischen geht
   auch vom Bildschirmrand aus, ohne die App zu schließen; senkrecht scrollt nichts.
3. Kachel-Knopf oben rechts → Anlauttabelle von A bis Z; „Ä" antippen → Karte 12 steht in der
   Mitte. Antippen öffnet sie. Zwei Runden weiterblättern, zurück: ihre Karte steht vorn und trägt
   die halbe Scheibe, der Schein liegt weiter um Lektion 1. Erneut
   öffnen → dieselbe Stelle.
4. Lektion 1 öffnen und die Trainer der Reihenfolge nach durchspielen:
   Visueller Spurensucher (Buchstaben nachspuren, zweimal) ·
   optional Buchstaben-Jagd in der Tiefsee (jeder Treffer fliegt als Perle in die Herzmuschel; voll → Feier, automatisch weiter, kein Weiter-Button) ·
   Silben-Verschmelzer · optional Silben-Jagd ·
   Wort-Bauer (Mama bauen) · Wort-Detektiv (Buchstabe im Wort antippen) ·
   Satz-Architekt (Wortschild aufhängen) · Satz-Versteher (Satz hören, Bildkarte tippen) ·
   zwei Rechenaufgaben.
   Bei Wort-Bauer und Satz-Architekt beide Bedienwege prüfen: eine Kachel per Ziehen platzieren
   (die gezogene Kachel liegt sichtbar über den Zielfeldern, nie darunter) und eine per Tippen
   (Tap-Alternative: Kachel antippen, dann Zielfeld antippen).
5. Bei jeder richtigen Antwort: Antwort wird vorgesprochen → Stern oben → dann nächste Runde.
6. Eine Rechenaufgabe falsch beantworten → nur ein weicher Klang und ein Stups, keine Sprache,
   kein Rot; schnelles Trommeln auf dieselbe Kachel gibt höchstens einen Klang je 300 ms. Türme
   antippen → die Blöcke springen (das ist die Hilfe, ein „Auflösen" gibt es beim Rechnen nicht),
   ein Tipp auf einen Turm sagt seine Zahl.
7. Langer Druck auf ⋯ → Hilfestufe **Ohne Hilfe** erzwingen → nächste Rechenrunde zeigt den
   Kinder-Ziffernblock (zwei Fünferreihen, Löschen, Absenden; getippte Zahl wird vorgesprochen);
   **Mit Hilfe** → überall drei Zahlkacheln (nur die Zahl, keine Bilder).
8. Mitten in der Lektion App killen und neu öffnen → dieselbe Lektion, dieselbe Runde.
9. Lektion beenden → Belohnungszusammenfassung → Weiter → zurück auf dem Pfad, Lektion 1
   mit Stern (alles allein gelöst) oder halber Scheibe (mit Hilfe oder übersprungen). Ihre
   Karte springt und wirft Sterne, dann wandert das Karussell zu Lektion 2.
10. Lektion 2 mit den Vor-Pfeilen bis zur letzten Runde überspringen und diese lösen → Feier, das
    Karussell wandert zu Lektion 3. Lektion 2 erneut öffnen → sie beginnt von vorn. Langer Druck auf
    ⋯ → der Lernstand zählt beide Lektionen.
11. Back auf dem Pfad verlässt die App; erneutes Öffnen zeigt den Fortschritt unverändert.

## Product notes

- Keine Werbung, keine Netz-Permission für die Kernpraxis.
- Eltern-Hilfestufe: Auto / Mit Hilfe / Ohne Hilfe hinter Long-Press-Gate.

