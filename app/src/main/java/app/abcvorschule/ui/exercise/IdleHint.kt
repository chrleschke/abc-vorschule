package app.abcvorschule.ui.exercise

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import app.abcvorschule.ui.theme.AbcMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Hinweis bei Untätigkeit (PRODUCT_PRINCIPLES §7): wer die Ansage verpasst hat, sieht
 * nach einer Weile ohne Berührung den Lautsprecher sanft aufleuchten — „hier kannst du
 * es noch einmal hören". Kein Klang und keine Stimme: eine App, die von selbst wieder
 * losredet, drängt.
 */
object IdleHint {
    /** So lange ohne Berührung, gezählt ab dem Ende der Ansage … */
    const val FirstMs = 8_000L

    /** … und danach deutlich seltener. */
    const val RepeatMs = 20_000L

    /** Einmal auf und wieder ab, im Atem-Tempo der übrigen Ruhe-Bewegungen. */
    const val GlowMs = 2L * AbcMotion.BreathMs

    /** Pause, wenn eben noch eine andere Ruhe-Bewegung dran war. */
    const val GapMs = 600L

    /** Darf die Zeit gerade laufen? Jeder Wechsel auf „nein" setzt sie zurück. */
    fun counts(
        ttsAvailable: Boolean,
        speaking: Boolean,
        interactionLocked: Boolean,
        roundOpen: Boolean,
        touching: Boolean,
    ): Boolean = ttsAvailable && !speaking && !interactionLocked && roundOpen && !touching

    /** Läuft, bis sie abgebrochen wird. [turn] siehe [LocalIdleTurn]. */
    suspend fun run(turn: Mutex, onHint: () -> Unit) {
        var wait = FirstMs
        while (true) {
            delay(wait)
            wait = RepeatMs
            val waited = turn.isLocked
            turn.withLock {
                if (waited) delay(GapMs)
                onHint()
                delay(GlowMs)
            }
        }
    }
}

/**
 * Wer gerade mit einer Ruhe-Bewegung dran ist: Lautsprecher, lugende Muschel, atmende
 * Silben-Kacheln. Immer nur einer — zwei Hinweise gleichzeitig wären keiner.
 */
val LocalIdleTurn = staticCompositionLocalOf { Mutex() }

/** Liegt ein Finger auf der Übung, und wie oft hat sich das geändert? */
class IdleTouch {
    var touching by mutableStateOf(false)
        private set

    /** Zählt mit, weil ein kurzer Tipp zwischen zwei Frames an [touching] allein
     * spurlos vorbeiginge und die Zeit dann nicht zurücksetzte. */
    var changes by mutableIntStateOf(0)
        private set

    fun update(down: Boolean) {
        if (down == touching) return
        touching = down
        changes++
    }
}

/** Beobachtet jede Berührung, auch verbrauchte, ohne selbst etwas zu verbrauchen. */
fun Modifier.watchIdleTouch(touch: IdleTouch): Modifier = pointerInput(touch) {
    awaitPointerEventScope {
        while (true) {
            touch.update(awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed })
        }
    }
}

/**
 * Die Uhr hinter [IdleHint], ohne eigene Oberfläche. Eigenes Composable, damit eine
 * Berührung nur sie neu komponiert und nicht die ganze Übung.
 */
@Composable
fun IdleHintClock(
    roundKey: Any?,
    touch: IdleTouch,
    ttsAvailable: Boolean,
    speaking: Boolean,
    interactionLocked: Boolean,
    roundOpen: Boolean,
    onHint: () -> Unit,
) {
    val turn = LocalIdleTurn.current
    val currentOnHint by rememberUpdatedState(onHint)
    val counts = IdleHint.counts(ttsAvailable, speaking, interactionLocked, roundOpen, touch.touching)
    LaunchedEffect(roundKey, counts, touch.changes, turn) {
        if (counts) IdleHint.run(turn) { currentOnHint() }
    }
}
