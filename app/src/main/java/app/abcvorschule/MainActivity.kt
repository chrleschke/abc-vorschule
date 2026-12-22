package app.abcvorschule

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.abcvorschule.speech.observeBackgroundSpeechStop
import androidx.lifecycle.viewmodel.compose.viewModel
import app.abcvorschule.session.hasShowableContent
import app.abcvorschule.session.SessionViewModel
import app.abcvorschule.speech.ClipIndex
import app.abcvorschule.speech.SpeechChannel
import app.abcvorschule.speech.SpeechController
import app.abcvorschule.speech.SpokenPart
import app.abcvorschule.ui.rewards.LocalAbcHaptics
import app.abcvorschule.ui.rewards.rememberAbcHaptics
import app.abcvorschule.ui.shell.TaskShell
import app.abcvorschule.ui.theme.AbcTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    /**
     * Vom Compose-Baum gesetzt, sobald etwas Zeigbares steht — bis dahin bleibt
     * der Splash über der App. Ein einfaches `var` genügt: gelesen wird es im
     * Pre-Draw-Listener des Main-Threads, geschrieben aus der Composition, die
     * ebenfalls dort läuft.
     */
    private var contentReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        // Nicht „bis geladen", sondern „bis es etwas zu zeigen gibt": bei einem
        // Ladefehler bleibt `ready` dauerhaft false, und ein reiner ready-Test
        // ließe den Splash für immer stehen. hasShowableContent nimmt den
        // Fehlerzweig deshalb mit.
        splashScreen.setKeepOnScreenCondition { !contentReady }
        // Auf alpha(0f) fährt die ganze Splash-View samt den ABC-Klötzen: sie lösen
        // sich im Abendhimmel des Pfads auf (oder in der Welt der fortgesetzten
        // Lektion), statt hart wegzuspringen.
        splashScreen.setOnExitAnimationListener { splashProvider ->
            splashProvider.view.animate()
                .alpha(0f)
                .setDuration(SPLASH_FADE_MILLIS)
                // Nicht withEndAction: das läuft nur bei normalem Ende der
                // Animation, nach einem cancel() nicht. Seit wir einen
                // Exit-Listener setzen, räumt das System den Splash aber nicht
                // mehr selbst weg — bliebe remove() aus, läge die Splash-View mit
                // eingefrorenem, womöglich halb sichtbarem Alpha dauerhaft über
                // der App und wäre geleakt.
                // onAnimationEnd feuert auch nach Abbruch.
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        splashProvider.remove()
                    }
                })
                .start()
        }
        super.onCreate(savedInstanceState)
        // Alles, was die App hörbar macht — Sprachclips, TTS und die synthetisierten
        // Blips — liegt auf der Medienspur. Ohne das regeln die Lautstärketasten die
        // Klingeltonspur, und der Erwachsene dreht am falschen Regler.
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            // Helle Symbole auf durchsichtigen Leisten: jeder Screen ist oben und unten
            // dunkel (Pfad, End-Screen, alle Trainer-Welten). Sichtbar sind die Leisten
            // nur kurz, beim Start und nach einem Randwisch. `dark` heißt „dunkler
            // Grund" und hängt nicht am Systemmodus.
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        hideSystemBars()
        setContent {
            AbcTheme {
                CompositionLocalProvider(LocalAbcHaptics provides rememberAbcHaptics()) {
                    AbcApp(
                        onFinish = { finish() },
                        onContentReady = { contentReady = true },
                    )
                }
            }
        }
    }

    // Zurück in den Vollbildmodus, sobald das Fenster den Fokus zurückbekommt —
    // etwa nachdem die System-Zahlentastatur zu war oder das Eltern-Sheet den
    // Fokus hatte. Ohne das blieben die Leisten nach solchen Zwischenspielen
    // stehen, und mit ihnen die Rutschbahn für eine versehentliche Zurück-Geste.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /**
     * Kinder-App im Vollbild: Status- und Navigationsleiste sind versteckt, ein
     * Randwisch holt sie nur kurz zurück (BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE)
     * statt sofort Zurück oder Home auszulösen.
     *
     * Das ist außerdem die Voraussetzung für den Gesten-Ausschluss über die ganze
     * Übungsfläche: Android deckelt `systemGestureExclusion` sonst bei 200 dp je
     * Bildschirmkante — der Deckel entfällt nur, solange die Navigationsleiste
     * dauerhaft versteckt ist.
     */
    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

/**
 * Dauer des Übergangs vom Splash in die App. Lang genug, dass das Verschwinden der
 * Klötze als Blende gelesen wird und nicht als Umschalten; kurz genug, dass niemand
 * darauf wartet.
 */
private const val SPLASH_FADE_MILLIS = 300L

@Composable
fun AbcApp(onFinish: () -> Unit = {}, onContentReady: () -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as AbcApplication
    val speech = remember { SpeechController(context) }
    // Clip-Index (~110 KB JSON) abseits des Main-Threads laden: synchron im ersten
    // Frame geparst hat er den App-Start blockiert. SpeechController startet leer
    // und zieht Verfügbarkeit reaktiv nach, sobald der Index da ist.
    LaunchedEffect(speech) {
        val index = withContext(Dispatchers.IO) {
            ClipIndex.load { path -> context.assets.open(path) }
        }
        speech.updateClipIndex(index)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, speech) {
        val observer = lifecycleOwner.observeBackgroundSpeechStop(speech)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            speech.shutdown()
        }
    }

    val viewModel: SessionViewModel = viewModel(
        factory = SessionViewModel.factory(app.contentRepository, app.progressRepository),
    )
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val ttsAvailable by speech.available.collectAsStateWithLifecycle()
    val speaking by speech.speaking.collectAsStateWithLifecycle()

    BackHandler {
        if (viewModel.onBackPressed()) {
            onFinish()
        }
    }
    val pack = viewModel.contentPack()
    // Freigabe für den Splash, sobald TaskShell etwas anderes als den leeren
    // Grund zeichnen würde. Die Bedingung spiegelt dessen Verzweigung — sie
    // liegt in SessionModels.kt, damit sie ohne Gerät prüfbar ist.
    val showable = state.hasShowableContent(packLoaded = pack != null)
    LaunchedEffect(showable) {
        if (showable) onContentReady()
    }
    TaskShell(
        state = state,
        pack = pack,
        viewModel = viewModel,
        ttsAvailable = ttsAvailable,
        speaking = speaking,
        onSpeak = speech::speak,
        onSpeakFeedback = { text -> speech.speak(text, channel = SpeechChannel.Feedback) },
        onSpeakCounting = { text -> speech.speak(text, channel = SpeechChannel.Counting) },
        onSpeakAndAwait = speech::speakAndAwait,
        onSpeakPromptSequence = { texts -> speech.speakAndAwaitSequence(texts) },
        onSpeakIntroSequence = { texts, onPartComplete ->
            speech.speakAndAwaitSequence(texts, onPartComplete = onPartComplete)
        },
        onSpeakParts = { parts -> speech.speakAndAwaitSequence(parts) },
        onSpeakPartsSequenced = { parts, onPartComplete ->
            speech.speakAndAwaitSequence(parts, onPartComplete = onPartComplete)
        },
        onSpeakFeedbackVoiced = { part -> speech.speak(part.text, channel = SpeechChannel.Feedback, voice = part.voice) },
        onStopSpeak = speech::stop,
    )
}
