package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Test

class WordMergeMorphTest {
    private val frames = WordMergeMorph.frames(available = 400f, widths = listOf(100f, 60f, 60f), gap = 10f)
    private val letters = WordMergeMorph.letters(available = 400f, starts = listOf(0f, 50f, 70f), wordWidth = 100f)

    private fun plates(merge: Float) =
        frames.indices.map { WordMergeMorph.plate(frames, letters, it, padding = 18f, merge = merge) }

    @Test
    fun startsExactlyOnTheFrames() {
        assertEquals(frames, plates(0f))
        assertEquals(80f, frames.first().left, 0.01f)
        assertEquals(320f, frames.last().right, 0.01f)
    }

    @Test
    fun endsAsOneSeamlessPlateAroundTheCentredWord() {
        val end = plates(1f)
        end.zipWithNext { a, b -> assertEquals(a.right, b.left, 0.01f) }
        assertEquals(150f - 18f, end.first().left, 0.01f)
        assertEquals(250f + 18f, end.last().right, 0.01f)
    }

    @Test
    fun gapsOnlyEverClose() {
        val gaps = (0..10).map { step -> plates(step / 10f).zipWithNext { a, b -> b.left - a.right } }
        gaps.zipWithNext { before, after ->
            before.indices.forEach { assert(after[it] <= before[it] + 0.01f) }
        }
    }
}
