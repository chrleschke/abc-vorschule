package app.abcvorschule.ui.path

import app.abcvorschule.content.ContentRepository
import app.abcvorschule.content.LessonSigns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselTest {
    private val pack = ContentRepository.fromClasspath().load()
    private val lessons = pack.authoredLessons
    private val signs = lessons.associate { it.id to LessonSigns.forLesson(pack, it) }

    @Test
    fun opensOnTheLessonTheChildComesFromElseOnTheMarkedOne() {
        assertEquals(4, CarouselFocus.startPage(lessons, "l05", "l12"))
        assertEquals(11, CarouselFocus.startPage(lessons, null, "l12"))
        assertEquals(11, CarouselFocus.startPage(lessons, "gibt-es-nicht", "l12"))
        assertEquals(0, CarouselFocus.startPage(lessons, null, null))
    }

    @Test
    fun onlyAFinishedLessonMovesTheCarouselOn() {
        assertEquals(1, CarouselFocus.advanceTarget(0, 1, finished = true, allFinished = false))
        assertNull(CarouselFocus.advanceTarget(4, 1, finished = false, allFinished = false))
        assertNull(CarouselFocus.advanceTarget(2, 33, finished = true, allFinished = true))
        assertNull(CarouselFocus.advanceTarget(1, 1, finished = true, allFinished = false))
        assertNull(CarouselFocus.advanceTarget(1, null, finished = true, allFinished = false))
    }

    @Test
    fun theCentreCardIsLargestAndUnshaded() {
        assertEquals(1f, CarouselFocus.scale(0f), 0f)
        assertEquals(0f, CarouselFocus.shade(0f), 0f)
        assertEquals(CarouselFocus.scale(1f), CarouselFocus.scale(-5f), 0f)
        assertTrue(CarouselFocus.scale(1f) < 1f && CarouselFocus.shade(1f) > 0f)
    }

    @Test
    fun cardsLeaveRoomForTheirNeighboursAndFitTheHeight() {
        listOf(320f to 420f, 360f to 520f, 411f to 700f, 480f to 640f, 800f to 1000f, 850f to 260f).forEach { (w, h) ->
            val card = LessonCardLayout.card(w, h)
            assertTrue("$w x $h: ${card.width} breit", card.width <= w * 0.7f)
            assertTrue("$w x $h: ${card.height} hoch", card.height <= h && card.height > card.width)
        }
    }

    @Test
    fun everyShippedSoundFitsItsCell() {
        listOf(LessonCardLayout.card(320f, 420f), LessonCardLayout.card(411f, 700f)).forEach { card ->
            signs.forEach { (id, sign) ->
                val glyphs = sign.blocks.map { it.glyph }
                val rows = LessonCardLayout.rows(glyphs)
                assertEquals(glyphs, rows.flatten())
                val size = LessonCardLayout.glyphDp(card, glyphs)
                glyphs.forEach {
                    val cell = LessonCardLayout.cellWidth(card, rows.maxOf { row -> row.size })
                    assertTrue("$id $it", LessonCardLayout.glyphEm(it) * size <= cell + 0.01f)
                }
                assertTrue("$id: $size dp", size >= 24f)
            }
        }
    }

    @Test
    fun theIndexListsEverySoundOnceFromAToZ() {
        val entries = LetterIndex.entries(lessons, signs)
        assertEquals(lessons.flatMap { it.focusAtomIds }.toSet(), entries.map { it.block.atomId }.toSet())
        assertEquals(entries.size, entries.map { it.block.atomId }.distinct().size)
        val glyphs = entries.map { it.block.glyph }
        assertEquals("A", glyphs.first())
        // Umlaute stehen bei ihrem Grundbuchstaben, nicht hinter dem Z.
        assertTrue(glyphs.indexOf("Ä") < glyphs.indexOf("B"))
        assertEquals("Z", glyphs.last())
    }

    @Test
    fun theIndexLeadsToTheCardThatIntroducesTheSound() {
        val entries = LetterIndex.entries(lessons, signs).associateBy { it.block.glyph }
        assertEquals("l05", lessons[entries.getValue("F").page].id)
        // M kommt in l01, l19 und l31 vor.
        assertEquals("l01", lessons[entries.getValue("M").page].id)
    }

    @Test
    fun indexTilesStayLargeEnoughForAChildsFinger() {
        val count = LetterIndex.entries(lessons, signs).size
        listOf(332f to 540f, 383f to 720f, 452f to 740f, 800f to 280f).forEach { (w, h) ->
            val columns = LetterIndex.columns(count, w, h)
            val rows = (count + columns - 1) / columns
            assertTrue("$w x $h: $columns Spalten", w / columns >= 48f)
            assertTrue("$w x $h: $rows Zeilen", h / rows >= 48f)
        }
    }

    @Test
    fun theChainRunsFromLeftToRightWithAGapBetweenSections() {
        val f = LessonChainLayout.fractions(listOf(0, 0, 1, 1))
        assertEquals(0f, f.first(), 0f)
        assertEquals(1f, f.last(), 0f)
        assertTrue(f.zipWithNext().all { (a, b) -> b > a })
        assertTrue(f[2] - f[1] > f[1] - f[0])
        assertEquals((f[1] + f[2]) / 2f, LessonChainLayout.at(f, 1.5f), 0.0001f)
        assertEquals(1f, LessonChainLayout.at(f, 9f), 0f)
        assertEquals(0f, LessonChainLayout.at(f, -0.2f), 0f)
    }

    @Test
    fun aLonelyOrMissingLightIsNoProblem() {
        assertEquals(listOf(0f), LessonChainLayout.fractions(listOf(0)))
        assertEquals(0f, LessonChainLayout.at(emptyList(), 3f), 0f)
    }
}
