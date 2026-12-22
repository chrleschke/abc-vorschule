package app.abcvorschule.ui.exercise

import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.CountAddSpec
import app.abcvorschule.progress.ParentMode
import app.abcvorschule.progress.ScaffoldLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MathHintingTest {
    @Test
    fun advancedScaffoldTypesRegardlessOfHowSmallTheAnswerIs() {
        assertEquals(
            MathInputMode.Typed,
            MathHinting.inputFor(ScaffoldLevel.Advanced, ParentMode.Auto, answer = 2),
        )
    }

    @Test
    fun answersOverTenTypeEvenWhenTheDerivedScaffoldIsStillBeginner() {
        // Der Default ist ParentMode.Auto, und dort startet ein frisches Kind auf
        // ScaffoldLevel.Beginner. Griffe die Regel gegen das Scaffold statt gegen den
        // Eltern-Modus, liefe sie beim Normalnutzer ins Leere — das ist der Kern.
        assertEquals(
            MathInputMode.Tiles,
            MathHinting.inputFor(ScaffoldLevel.Beginner, ParentMode.Auto, answer = 10),
        )
        assertEquals(
            MathInputMode.Typed,
            MathHinting.inputFor(ScaffoldLevel.Beginner, ParentMode.Auto, answer = 11),
        )
    }

    @Test
    fun explicitBeginnerParentModeKeepsTilesEvenForTheHardestAnswer() {
        assertEquals(
            MathInputMode.Tiles,
            MathHinting.inputFor(ScaffoldLevel.Beginner, ParentMode.Beginner, answer = 30),
        )
        // Ein ausdrücklich fortgeschrittenes Scaffold bleibt davon unberührt:
        // die Ausnahme gilt der Schwere-Regel, nicht dem Scaffold.
        assertEquals(
            MathInputMode.Typed,
            MathHinting.inputFor(ScaffoldLevel.Advanced, ParentMode.Beginner, answer = 30),
        )
    }

    @Test
    fun onlyAnAnswerFoundByTheChildIsPraised() {
        assertTrue(MathHinting.praises(attempt(correct = true)))
        assertFalse(MathHinting.praises(attempt(correct = true, resolved = true)))
        assertFalse(MathHinting.praises(attempt(correct = false)))
    }

    private fun attempt(
        resolved: Boolean = false,
        correct: Boolean = false,
    ) = MathAttempt(resolved, correct)

    @Test
    fun threeChoicesAreDistinctNearbyNumbersIncludingTheAnswer() {
        for (answer in 1..30) for (seed in 0 until 50) {
            val choices = MathHinting.threeChoices(answer, Random(seed))
            assertEquals(3, choices.toSet().size)
            assertTrue(answer in choices)
            assertTrue("$answer: $choices", choices.all { it in 1..30 && abs(it - answer) <= 3 })
        }
    }

    @Test
    fun theAnswerIsNotGivenAwayByItsRankAmongTheChoices() {
        val ranks = (0 until 3000).groupingBy { seed ->
            MathHinting.threeChoices(7, Random(seed)).sorted().indexOf(7)
        }.eachCount()
        assertEquals(setOf(0, 1, 2), ranks.keys)
        assertTrue("$ranks", ranks.values.all { it in 850..1150 })
    }

    @Test
    fun theShippedTileRoundsSpreadTheAnswerOverAllRanksAndPlaces() {
        // Gleicher Seed wie in MathExercise: geprüft wird, was das Kind wirklich sieht.
        val pack = ContentRepository.fromClasspath().load()
        val seen = pack.tasks.values.filterIsInstance<CountAddSpec>().flatMap { spec ->
            spec.rounds.mapIndexedNotNull { index, round ->
                if (round.answer >= MathHinting.TypedAnswerFrom) return@mapIndexedNotNull null
                val key = "${spec.id}#$index-${round.operation}-${round.left}-${round.right}"
                val choices = MathHinting.threeChoices(round.answer, Random(key.hashCode()))
                choices.sorted().indexOf(round.answer) to choices.indexOf(round.answer)
            }
        }
        listOf(seen.map { it.first }, seen.map { it.second }).forEach { slots ->
            val counts = slots.groupingBy { it }.eachCount()
            assertEquals(setOf(0, 1, 2), counts.keys)
            assertTrue("$counts of ${seen.size}", counts.values.all { it <= seen.size / 2 })
        }
    }
}
