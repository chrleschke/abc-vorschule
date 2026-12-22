package app.abcvorschule.ui.shell

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PromptEchoTest {
    private val spoken = mutableListOf<String>()

    private fun echoTest(holds: Boolean = true, body: suspend kotlinx.coroutines.test.TestScope.(PromptEcho) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val echo = PromptEcho(holds) { spoken += it }
            backgroundScope.launch { echo.releaseHeld() }
            body(echo)
        }

    @Test
    fun withoutAPromptEverythingIsSpokenAtOnce() = echoTest { echo ->
        echo.speak("Ma")
        assertEquals(listOf("Ma"), spoken)
    }

    @Test
    fun duringThePromptOnlyTheLastEchoIsKeptAndSpokenAfterwards() = echoTest { echo ->
        echo.promptStarted()
        echo.speak("Ha")
        echo.speak("se")
        assertEquals(emptyList<String>(), spoken)
        echo.promptEnded()
        assertEquals(listOf("se"), spoken)
    }

    @Test
    fun successWaitsForThePromptAndDropsTheEcho() = echoTest { echo ->
        echo.promptStarted()
        echo.speak("se")
        backgroundScope.launch {
            echo.awaitPrompt()
            spoken += "der Hase"
        }
        echo.speak("Tipp in der Wartezeit")
        assertEquals(emptyList<String>(), spoken)
        echo.promptEnded()
        assertEquals(listOf("der Hase"), spoken)
        echo.speak("danach")
        assertEquals(listOf("der Hase", "danach"), spoken)
    }

    @Test
    fun aLockingRoundNeverHoldsAnythingBack() = echoTest(holds = false) { echo ->
        echo.promptStarted()
        echo.speak("M")
        echo.awaitPrompt()
        assertEquals(listOf("M"), spoken)
    }
}
