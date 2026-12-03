package app.abcvorschule.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.abcvorschule.content.ContentPack
import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.CountAddRound
import app.abcvorschule.content.LessonSign
import app.abcvorschule.content.LessonSigns
import app.abcvorschule.content.Lesson
import app.abcvorschule.content.MathPromptSpeech
import app.abcvorschule.content.PromptUnlock
import app.abcvorschule.content.SentenceOrderRound
import app.abcvorschule.content.SentencePictureRound
import app.abcvorschule.content.SentencePictureSpec
import app.abcvorschule.content.SentencePictureSpeech
import app.abcvorschule.content.SoundFeederRound
import app.abcvorschule.content.SymbolHuntRound
import app.abcvorschule.content.SymbolHuntSpeech
import app.abcvorschule.content.SymbolInWordRound
import app.abcvorschule.content.SymbolInWordSpeech
import app.abcvorschule.content.TaskSpec
import app.abcvorschule.content.rounds
import app.abcvorschule.content.scoredAtomIds
import app.abcvorschule.progress.AttemptOutcome
import app.abcvorschule.progress.LearnerProgress
import app.abcvorschule.progress.LessonGating
import app.abcvorschule.progress.LessonState
import app.abcvorschule.progress.ParentMode
import app.abcvorschule.progress.ProgressRepository
import app.abcvorschule.progress.ProgressionEngine
import app.abcvorschule.progress.ScaffoldLevel
import app.abcvorschule.progress.SessionSnapshot
import app.abcvorschule.ui.exercise.MathHinting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.abcvorschule.ui.exercise.MathAttempt

class SessionViewModel(
    private val contentRepository: ContentRepository,
    private val progressRepository: ProgressRepository,
) : ViewModel() {

    private lateinit var pack: ContentPack

    // Declared before _ui because the initial state mirrors it.
    private var progress: LearnerProgress = LearnerProgress()

    private val _ui = MutableStateFlow(
        SessionUiState(
            parentMode = progress.parentMode,
            unlockAllLessons = progress.unlockAllLessons,
        ),
    )
    val ui: StateFlow<SessionUiState> = _ui.asStateFlow()

    /** Backs [lessonSigns] — computed once when [pack] loads, not on every call. */
    private var lessonSignsByLessonId: Map<String, LessonSign> = emptyMap()

    init {
        viewModelScope.launch { bootstrap() }
    }

    private suspend fun bootstrap() {
        runCatching {
            pack = withContext(Dispatchers.IO) { contentRepository.load() }
            lessonSignsByLessonId = pack.lessons.associate { it.id to LessonSigns.forLesson(pack, it) }
            progress = progressRepository.current()
            val snapshot = progress.unfinishedSession
            val resumable = snapshot != null &&
                snapshot.packId == pack.manifest.packId &&
                pack.lessons.any { it.id == snapshot.lessonId } &&
                LessonGating.isPlayable(
                    LessonGating.stateOf(pack, progress, snapshot.lessonId),
                    progress.unlockAllLessons,
                )
            if (resumable) {
                openLesson(
                    snapshot!!.lessonId,
                    snapshot.trainerIndex,
                    snapshot.roundIndex,
                    expectedTrainerCount = snapshot.trainerCount,
                )
            } else {
                // A stale snapshot (e.g. a content edit changed the lesson's taskIds
                // without bumping packId) must not strand the app on the loading
                // screen forever — clear it and fall through to the Path.
                if (snapshot != null) progressRepository.saveSession(null)
                _ui.value = SessionUiState(
                    screen = AppScreen.Path,
                    points = progress.points,
                    parentMode = progress.parentMode,
                    unlockAllLessons = progress.unlockAllLessons,
                    ready = true,
                )
            }
        }.onFailure { error ->
            _ui.update {
                it.copy(error = error.message ?: "Inhalt konnte nicht geladen werden", ready = false)
            }
        }
    }

    fun contentPack(): ContentPack? = if (this::pack.isInitialized) pack else null

    fun pathLessons(): List<Lesson> = if (this::pack.isInitialized) pack.lessons else emptyList()

    fun lessonStates(): Map<String, LessonState> =
        if (this::pack.isInitialized) LessonGating.states(pack, progress) else emptyMap()

    fun highlightedLessonId(): String? =
        if (this::pack.isInitialized) LessonGating.nextPlayable(pack, progress)?.id else null

    /** Alles geschafft — der Pfad blendet Pfeil und Ring dann aus ([LessonGating.allFinished]). */
    fun pathAllFinished(): Boolean =
        this::pack.isInitialized && LessonGating.allFinished(pack, progress)

    /**
     * Path sign content (blocks, pictures, review badge) per lesson id. Computed once in [bootstrap] when the pack
     * loads and cached from then on — not rebuilt on every call — so every call
     * after the pack has loaded returns the same Map instance. That is all this
     * accessor guarantees: whether a Compose caller actually skips also depends on
     * the other arguments it passes alongside this one.
     */
    fun lessonSigns(): Map<String, LessonSign> =
        if (this::pack.isInitialized) lessonSignsByLessonId else emptyMap()

    /** Spoken cue for a locked/planned node — a tap must always produce feedback. */
    fun lockedLessonCue(): String = "Das üben wir später."

    /**
     * The path has picked up [SessionUiState.pathAdvanceFromLessonId] and its marker
     * stands on that sign; from here the hop runs on the path's own animation. Clears
     * the flag so it plays once and not again on the next recomposition.
     */
    fun onPathAdvanceAnimated() {
        _ui.update {
            if (it.pathAdvanceFromLessonId == null) {
                it
            } else {
                it.copy(pathAdvanceFromLessonId = null, pathAdvanceFinished = false)
            }
        }
    }

    fun openLesson(
        lessonId: String,
        trainerIndex: Int = 0,
        roundIndex: Int = 0,
        expectedTrainerCount: Int? = null,
    ) {
        viewModelScope.launch {
            runCatching {
                progress = progressRepository.current()
                val lesson = pack.lessons.firstOrNull { it.id == lessonId }
                val playable = lesson != null &&
                    LessonGating.isPlayable(
                        LessonGating.stateOf(pack, progress, lessonId),
                        progress.unlockAllLessons,
                    )
                if (lesson == null || !playable) {
                    // Never leave the UI hanging on the loading screen: a lesson that
                    // turned out not to be playable (e.g. a stale resume snapshot)
                    // must fall back to the Path, not a silent no-op.
                    progressRepository.saveSession(null)
                    _ui.value = SessionUiState(
                        screen = AppScreen.Path,
                        points = progress.points,
                        parentMode = progress.parentMode,
                        unlockAllLessons = progress.unlockAllLessons,
                        ready = true,
                    )
                    return@runCatching
                }
                val trainers = SessionTrainers.assemble(pack, lesson, ::schedule)
                val step = SessionProgression.resumeSafe(expectedTrainerCount, trainers.size, trainerIndex, roundIndex)
                val counts = trainers.map { it.spec.rounds.size }
                val safeRound = step.roundIndex.coerceIn(0, (counts.getOrElse(step.trainerIndex) { 1 } - 1).coerceAtLeast(0))
                _ui.value = SessionUiState(
                    screen = AppScreen.Practice,
                    lessonId = lessonId,
                    trainers = trainers,
                    trainerIndex = step.trainerIndex,
                    roundIndex = safeRound,
                    points = progress.points,
                    parentMode = progress.parentMode,
                    unlockAllLessons = progress.unlockAllLessons,
                    ready = true,
                )
                persistSnapshot()
            }.onFailure { error ->
                _ui.update {
                    it.copy(error = error.message ?: "Inhalt konnte nicht geladen werden", ready = false)
                }
            }
        }
    }

    /**
     * @param clearSnapshot Whether to discard the resume snapshot. An unfinished
     * lesson resumes where the child left off, so a hardware-back exit keeps it;
     * only a genuine finish (already cleared in [advance]) or an explicit
     * [continueAfterSummary] ends the session for good.
     */
    fun backToPath(clearSnapshot: Boolean) {
        // Schon auf dem Pfad (Doppeltipp auf „Weiter" oder den Zurück-Pfeil): nichts tun.
        if (_ui.value.screen == AppScreen.Path) return
        viewModelScope.launch {
            _ui.update { it.returnedToPath(points = progress.points) }
            // Nach dem Screenwechsel, nicht davor: advance() hat den Snapshot beim
            // Abschluss schon gelöscht, das hier ist nur noch ein Sicherheitsnetz —
            // und auf einen DataStore-Schreibvorgang (50–200 ms) soll der Tipp auf
            // „Weiter" nicht warten.
            if (clearSnapshot) progressRepository.saveSession(null)
        }
    }

    private fun schedule(spec: TaskSpec): ScheduledTrainer {
        val atomIds = spec.rounds.flatMap { round ->
            round.scoredAtomIds() + sentenceAtomIds(round)
        }.distinct()
        return ScheduledTrainer(
            spec = spec,
            scaffolds = atomIds.associateWith { ProgressionEngine.scaffoldForAtom(progress, it) },
            mathInputs = spec.rounds.filterIsInstance<CountAddRound>().associate { round ->
                val key = ProgressionEngine.mathKey(round)
                key to MathHinting.inputFor(
                    scaffold = ProgressionEngine.scaffoldForMath(progress, key),
                    parentMode = progress.parentMode,
                    answer = round.answer,
                )
            },
        )
    }

    private fun sentenceAtomIds(round: app.abcvorschule.content.TrainerRound): List<String> =
        if (round is SentenceOrderRound) pack.sentence(round.sentenceId).atomIds else emptyList()

    fun goPreviousRound() {
        _ui.update { state ->
            val step = SessionProgression.previous(
                state.trainerIndex,
                state.roundIndex,
                state.trainers.map { it.spec.rounds.size },
            )
            if (step == null || state.successPhase != SuccessPhase.Idle) {
                state
            } else {
                state.copy(
                    trainerIndex = step.trainerIndex,
                    roundIndex = step.roundIndex,
                    speakCue = null,
                    successPhase = SuccessPhase.Idle,
                    successSpeakParts = emptyList(),
                    // Der Punkt der eben beantworteten Runde ist schon gebucht und
                    // persistiert; nur gespiegelt wurde er noch nicht, wenn das Kind
                    // im Schreibfenster weiterblättert (`stillAt` bricht dann vor
                    // `afterAttempt` ab). Ohne das zeigte die Kopfzeile den alten
                    // Sternstand bis zur nächsten richtigen Antwort.
                    points = progress.points,
                )
            }
        }
        persistNavigation()
    }

    fun goNextRound() {
        _ui.update { state ->
            val step = SessionProgression.next(
                state.trainerIndex,
                state.roundIndex,
                state.trainers.map { it.spec.rounds.size },
            )
            if (step == null || state.successPhase != SuccessPhase.Idle) {
                state
            } else {
                state.copy(
                    trainerIndex = step.trainerIndex,
                    roundIndex = step.roundIndex,
                    speakCue = null,
                    successPhase = SuccessPhase.Idle,
                    successSpeakParts = emptyList(),
                    // Der Punkt der eben beantworteten Runde ist schon gebucht und
                    // persistiert; nur gespiegelt wurde er noch nicht, wenn das Kind
                    // im Schreibfenster weiterblättert (`stillAt` bricht dann vor
                    // `afterAttempt` ab). Ohne das zeigte die Kopfzeile den alten
                    // Sternstand bis zur nächsten richtigen Antwort.
                    points = progress.points,
                )
            }
        }
        persistNavigation()
    }

    /**
     * Chevron-Navigation soll ein Resume genauso überleben wie eine Antwort —
     * sonst kehrt das Kind nach Prozess-Tod an der letzten *beantworteten*
     * Position zurück statt dort, wo es tatsächlich stand.
     */
    private fun persistNavigation() {
        viewModelScope.launch { persistSnapshot() }
    }

    fun clearSpeakCue() {
        _ui.update { it.copy(speakCue = null) }
    }

    /** Ordered speech for the current round — hunt uses prompt clip + grapheme lemma. */
    fun currentPromptParts(): List<String> {
        val round = _ui.value.currentRound ?: return emptyList()
        return when (round) {
            is SymbolHuntRound -> SymbolHuntSpeech.promptParts(
                round,
                pack.atoms[round.targetAtomId],
            )
            is SymbolInWordRound -> SymbolInWordSpeech.promptParts(
                round,
                pack.atoms[round.targetAtomId],
                pack.atoms[round.wordAtomId],
            )
            is SentencePictureRound -> SentencePictureSpeech.promptParts(
                _ui.value.current?.spec as? SentencePictureSpec,
                round,
                _ui.value.roundIndex,
            )
            is CountAddRound -> MathPromptSpeech.promptParts(round)
            // Der Trainer spricht Ansage und Vorstellung selbst, synchron zu seinen
            // Figuren (design doc §5) — die Bühne darf hier nichts sprechen.
            is SoundFeederRound -> emptyList()
            else -> listOfNotNull(round.promptTts.takeIf { it.isNotBlank() })
        }
    }

    /** Freigabe-Index für die aktuelle Runde — siehe [PromptUnlock]. */
    fun currentPromptUnlockIndex(): Int {
        val round = _ui.value.currentRound ?: return 0
        return PromptUnlock.unlockIndex(round, currentPromptParts())
    }

    /**
     * @param praise Whether to append a random praise phrase after the answer.
     * Only Rechnen gets praise, and only when the child found the answer — not on resolve.
     */
    fun successSpeakPartsForCurrent(praise: Boolean): List<String> =
        SuccessSpeech.partsForRound(_ui.value.currentRound, pack, praise)

    fun onSuccessSpeechFinished() {
        _ui.update {
            if (it.successPhase != SuccessPhase.SpeakAnswer) {
                it
            } else {
                it.copy(successPhase = SuccessPhase.ShowBurst, successSpeakParts = emptyList())
            }
        }
    }

    fun onSuccessBurstFinished() {
        viewModelScope.launch {
            // Phase-Guard wie bei onRevealFinished: der Burst-Callback kann noch im
            // selben Frame feuern, in dem Close/Back bereits zum Pfad gewechselt hat —
            // ein ungeschütztes advance() liefe dann auf dem Path-State, löschte den
            // Resume-Snapshot und zeigte einen leeren RewardSummary.
            if (_ui.value.successPhase != SuccessPhase.ShowBurst) return@launch
            _ui.update { it.copy(successPhase = SuccessPhase.Idle, successSpeakParts = emptyList()) }
            advance()
        }
    }

    fun onRevealFinished() {
        viewModelScope.launch {
            if (_ui.value.successPhase != SuccessPhase.RevealAnswer) return@launch
            _ui.update { it.copy(successPhase = SuccessPhase.Idle, successSpeakParts = emptyList()) }
            advance()
        }
    }

    fun openDifficultySheet() {
        _ui.update { it.copy(showDifficultySheet = true) }
    }

    fun dismissDifficultySheet() {
        _ui.update { it.copy(showDifficultySheet = false) }
    }

    // Both setters leave the sheet open: a parent usually comes for one setting and
    // discovers the other, and closing on the first tap hides that there is a second.
    fun setParentMode(mode: ParentMode) {
        viewModelScope.launch {
            progress = progressRepository.setParentMode(mode)
            _ui.update { state ->
                // F7: a mid-round change applies from the next round on.
                val updated = state.trainers.mapIndexed { i, trainer ->
                    if (i <= state.trainerIndex) trainer else schedule(trainer.spec)
                }
                state.copy(parentMode = progress.parentMode, trainers = updated)
            }
        }
    }

    fun setUnlockAllLessons(enabled: Boolean) {
        viewModelScope.launch {
            progress = progressRepository.setUnlockAllLessons(enabled)
            _ui.update { it.copy(unlockAllLessons = progress.unlockAllLessons) }
        }
    }

    /**
     * Exits a lesson in progress directly, without showing the end screen — used by
     * both the close button and the back handler so the two behave identically.
     */
    fun exitLesson() = backToPath(clearSnapshot = false)

    /** @return true when the Activity should finish. */
    fun onBackPressed(): Boolean = when (_ui.value.screen) {
        AppScreen.Path -> true
        AppScreen.Practice -> {
            exitLesson()
            false
        }
        AppScreen.RewardSummary -> {
            // Der Summary ist nur über den echten Abschluss erreichbar, und advance()
            // hat den Snapshot dort bereits gelöscht — clearSnapshot=false ist also
            // ein No-Op-Schutz, kein zweiter Abbruchpfad.
            backToPath(clearSnapshot = false)
            false
        }
    }

    fun continueAfterSummary() {
        backToPath(clearSnapshot = true)
    }

    fun submitRoundResult(correct: Boolean, resolved: Boolean, atomIds: List<String>) {
        viewModelScope.launch {
            if (_ui.value.successPhase != SuccessPhase.Idle) return@launch
            val taskId = _ui.value.current?.spec?.id ?: return@launch
            val position = attemptPosition()
            val outcome = outcomeFor(correct, resolved)
            progress = progressRepository.update { current ->
                var next = current
                atomIds.distinct().forEach { next = ProgressionEngine.recordAtomAttempt(next, it, outcome) }
                next = ProgressionEngine.recordTaskAttempt(next, taskId, outcome)
                if (correct && !resolved) next = ProgressionEngine.awardPoints(next, POINTS_PER_CORRECT)
                next
            }
            if (!stillAt(position)) {
                // Der Punkt ist gebucht, die Zeremonie entfällt — den Stand trotzdem
                // spiegeln: wer im Schreibfenster weitergeblättert oder die Lektion
                // verlassen hat, bekam dort noch den alten Stand in die Kopfzeile.
                _ui.update { it.copy(points = progress.points) }
                return@launch
            }
            afterAttempt(correct && !resolved, resolved, !correct && !resolved)
        }
    }

    fun submitMathResult(attempt: MathAttempt) {
        viewModelScope.launch {
            if (_ui.value.successPhase != SuccessPhase.Idle) return@launch
            val trainer = _ui.value.current ?: return@launch
            val round = _ui.value.currentRound as? CountAddRound ?: return@launch
            val position = attemptPosition()
            val key = ProgressionEngine.mathKey(round)
            val resolved = attempt.resolved
            val correct = attempt.correct
            val outcome = outcomeFor(correct, resolved)
            progress = progressRepository.update { current ->
                var next = ProgressionEngine.recordMathAttempt(current, key, outcome)
                next = ProgressionEngine.recordTaskAttempt(next, trainer.spec.id, outcome)
                if (correct && !resolved) next = ProgressionEngine.awardPoints(next, POINTS_PER_CORRECT)
                next
            }
            if (!stillAt(position)) {
                // Der Punkt ist gebucht, die Zeremonie entfällt — den Stand trotzdem
                // spiegeln: wer im Schreibfenster weitergeblättert oder die Lektion
                // verlassen hat, bekam dort noch den alten Stand in die Kopfzeile.
                _ui.update { it.copy(points = progress.points) }
                return@launch
            }
            afterAttempt(
                correct = correct && !resolved,
                resolved = resolved,
                missHint = !correct && !resolved,
                praise = MathHinting.praises(attempt),
            )
        }
    }

    private fun outcomeFor(correct: Boolean, resolved: Boolean): AttemptOutcome = when {
        resolved -> AttemptOutcome.Resolve
        correct -> AttemptOutcome.Correct
        else -> AttemptOutcome.Miss
    }

    private fun attemptPosition(): Pair<Int, Int> =
        _ui.value.trainerIndex to _ui.value.roundIndex

    /**
     * Der DataStore-Write in den submit-Methoden suspendiert 50–200 ms; in diesem
     * Fenster ist die Phase noch Idle und Chevrons/Exit bleiben bedienbar. Läuft die
     * Erfolgs-/Miss-Zeremonie danach ungeprüft weiter, spricht sie die Antwort der
     * *verschobenen* Runde vor und advance() überspringt sie. Statistik und Punkte
     * sind zu diesem Zeitpunkt bereits korrekt gebucht (Task-ID vor der Suspension
     * gefangen) — nur die Zeremonie entfällt, wenn das Kind aktiv weiternavigiert hat.
     */
    private fun stillAt(position: Pair<Int, Int>): Boolean {
        val state = _ui.value
        return state.screen == AppScreen.Practice &&
            state.trainerIndex to state.roundIndex == position
    }

    private suspend fun afterAttempt(
        correct: Boolean,
        resolved: Boolean,
        missHint: Boolean,
        /** False, wenn die Antwort mit Hilfe zustande kam — dann bestätigt die
         * Zeremonie sie, lobt sie aber nicht. */
        praise: Boolean = true,
    ) {
        if (correct) {
            val parts = successSpeakPartsForCurrent(praise = praise)
            _ui.update {
                it.copy(
                    points = progress.points,
                    speakCue = null,
                    successSpeakParts = parts,
                    successPhase = SuccessPhase.SpeakAnswer,
                )
            }
            return
        }
        if (resolved) {
            // Briefly reveal the answer instead of jumping straight to the next round —
            // the one moment a stuck child asks for help must actually teach something.
            // No points are awarded for a resolve.
            _ui.update {
                it.copy(
                    successPhase = SuccessPhase.RevealAnswer,
                    successSpeakParts = successSpeakPartsForCurrent(praise = false),
                )
            }
            return
        }
        if (missHint) {
            // SymbolHuntRound speaks the tapped item synchronously on the Primary
            // channel in its Composable before onResult arrives here. Setting speakCue
            // would queue the generic miss phrase right behind it, and a Primary-channel
            // speak() flushes any still-playing Primary utterance — so the item name
            // would get cut off before the child heard it. SymbolInWordRound's tap echo
            // now runs on the Feedback channel (which does not flush Primary), so this
            // reason no longer applies to it; it stays lumped in with SymbolHuntRound
            // here as a harmless, defensive suppression rather than a required one.
            // Every other round type has no such synchronous speech.
            // Rechnen quittiert einen Fehlversuch nur mit einem Klang (Sfx.Blocked,
            // gespielt in MathExercise) — ohne Sprache, auch ohne den generischen
            // Hinweis unten (PRODUCT_PRINCIPLES §8).
            val answersMissItself = _ui.value.currentRound.let {
                it is SymbolHuntRound || it is SymbolInWordRound || it is SoundFeederRound ||
                    it is CountAddRound
            }
            _ui.update {
                it.copy(
                    speakCue = if (answersMissItself) it.speakCue else missCueForCurrent(),
                    points = progress.points,
                )
            }
        }
    }

    /** Miss feedback is spoken; content authors supply the didactic re-reading. */
    private fun missCueForCurrent(): String = when (val round = _ui.value.currentRound) {
        is SentencePictureRound -> round.promptTts
        else -> "Probiere eine andere Antwort"
    }

    private suspend fun advance() {
        val state = _ui.value
        // Defensiv: advance() darf nur aus einer laufenden Übung heraus wirken —
        // auf dem Path-State würde es den Resume-Snapshot löschen und einen leeren
        // RewardSummary zeigen.
        if (state.screen != AppScreen.Practice) return
        val step = SessionProgression.next(
            state.trainerIndex,
            state.roundIndex,
            state.trainers.map { it.spec.rounds.size },
        )
        if (step == null) {
            val finaleId = state.lessonId?.let { pack.finaleIdOf(it) }
            // Zustandswechsel VOR dem Speichern und im Update noch einmal geprüft:
            // `saveSession` suspendiert, und in genau diesem Fenster ist die Übung
            // wieder bedienbar (`successPhase` steht bereits auf Idle, der
            // Schließen-Pfeil hat ohnehin keinen Guard). Wer dort die Lektion
            // verlässt, bekam den Pfad hin und den RewardSummary gleich wieder
            // darüber gelegt; wer stattdessen zurückblätterte, schrieb hinter dem
            // `saveSession(null)` einen neuen Snapshot — eine Leiche, in die der
            // nächste App-Start zurücksprang.
            var entered = false
            _ui.update {
                if (it.screen != AppScreen.Practice || it.lessonId != state.lessonId) {
                    it
                } else {
                    entered = true
                    it.copy(
                        screen = AppScreen.RewardSummary,
                        completedFinaleId = finaleId,
                        speakCue = null,
                        successPhase = SuccessPhase.Idle,
                        successSpeakParts = emptyList(),
                        points = progress.points,
                    )
                }
            }
            if (entered) {
                // Ein Schreibvorgang für beides: ohne Snapshot und mit der beendeten
                // Lektion als Ausgangspunkt für das nächste Ziel auf dem Pfad.
                progress = progressRepository.update {
                    it.copy(unfinishedSession = null, lastFinishedLessonId = state.lessonId)
                }
            }
            return
        }
        _ui.update {
            it.copy(
                trainerIndex = step.trainerIndex,
                roundIndex = step.roundIndex,
                speakCue = null,
                successPhase = SuccessPhase.Idle,
                successSpeakParts = emptyList(),
                points = progress.points,
                trainers = it.trainers.mapIndexed { i, trainer ->
                    if (i < step.trainerIndex) trainer else schedule(trainer.spec)
                },
            )
        }
        persistSnapshot()
    }

    private suspend fun persistSnapshot() {
        val state = _ui.value
        // Nur eine laufende Übung hat einen Wiedereinstiegspunkt. Die Prüfung
        // gehört hierher und nicht an die Aufrufer: `persistNavigation` läuft
        // nebenläufig, und der Zustand kann zwischen Auslösen und Schreiben auf
        // den RewardSummary gewechselt sein — dann schriebe der Chevron-Tipp
        // hinter dem `saveSession(null)` von advance() einen Snapshot für eine
        // bereits beendete Lektion zurück, in die der nächste Start zurücksprang.
        if (state.screen != AppScreen.Practice) return
        val lessonId = state.lessonId ?: return
        progressRepository.saveSession(
            SessionSnapshot(
                lessonId = lessonId,
                trainerIndex = state.trainerIndex,
                roundIndex = state.roundIndex,
                packId = pack.manifest.packId,
                trainerCount = state.trainers.size,
            ),
        )
    }

    fun scaffoldFor(atomId: String): ScaffoldLevel =
        _ui.value.current?.scaffolds?.get(atomId) ?: ScaffoldLevel.Beginner

    companion object {
        const val POINTS_PER_CORRECT = 1

        fun factory(
            contentRepository: ContentRepository,
            progressRepository: ProgressRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SessionViewModel(contentRepository, progressRepository) as T
        }
    }
}

/**
 * Der Zustand nach der Rückkehr auf den Pfad. Idempotent: wer schon auf dem Pfad steht,
 * bleibt unverändert — ein zweiter Aufruf (Doppeltipp) überschriebe sonst
 * [SessionUiState.pathAdvanceFromLessonId] mit null und
 * [SessionUiState.pathAdvanceFinished] mit false, und Feier und Hüpfer entfielen.
 */
internal fun SessionUiState.returnedToPath(points: Int): SessionUiState =
    if (screen == AppScreen.Path) {
        this
    } else {
        copy(
            screen = AppScreen.Path,
            // Set on every return, not only on a finished lesson: the path
            // itself decides whether that is a move at all — the marker only
            // hops if the highlight has actually left this lesson.
            pathAdvanceFromLessonId = lessonId,
            // Nur über den End-Screen kommt man von einer zu Ende gespielten
            // Lektion zurück; ein Abbruch mitten drin feiert nichts.
            pathAdvanceFinished = screen == AppScreen.RewardSummary,
            lessonId = null,
            trainers = emptyList(),
            trainerIndex = 0,
            roundIndex = 0,
            completedFinaleId = null,
            speakCue = null,
            successPhase = SuccessPhase.Idle,
            successSpeakParts = emptyList(),
            points = points,
        )
    }
