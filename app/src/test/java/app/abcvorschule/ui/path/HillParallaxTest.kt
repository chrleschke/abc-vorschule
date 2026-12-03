package app.abcvorschule.ui.path

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HillParallaxTest {
    // dp-als-px (Dichte 1): ein Telefon-Viewport und der Scrollweg von 34 Lektionen.
    private val height = 800f
    private val longPath = 5900
    private val bands = listOf(0.72f to 0.05f, 0.82f to 0.10f, 0.92f to 0.15f)

    @Test
    fun nothingMovesBeforeTheFirstScroll() {
        assertEquals(0f, HillParallax.offset(0, longPath, height, 0.15f), 0f)
        assertEquals(0f, HillParallax.offset(-20, longPath, height, 0.15f), 0f)
    }

    @Test
    fun atThePathEndEachBandHasRisenByItsCapAndNoFurther() {
        bands.forEach { (_, parallax) ->
            val cap = height * parallax * HillParallax.CapPerParallax
            assertEquals(cap, HillParallax.offset(longPath, longPath, height, parallax), 0.01f)
            // Überscrollen (Layout im Umbruch) schiebt nichts weiter.
            assertEquals(cap, HillParallax.offset(longPath * 2, longPath, height, parallax), 0.01f)
        }
    }

    @Test
    fun theSkyKeepsMostOfThePictureAtThePathEnd() {
        // Der Fehler: der vordere Hügel stand am Ende ~885 dp höher als am Anfang.
        val crests = bands.map { (base, parallax) ->
            height * base - HillParallax.offset(longPath, longPath, height, parallax)
        }
        assertTrue("fernster Kamm bei ${crests.min()}", crests.min() > height * 0.6f)
    }

    @Test
    fun theOffsetGrowsMonotonicallyAlongThePath() {
        var last = 0f
        for (scroll in 0..longPath step 50) {
            val now = HillParallax.offset(scroll, longPath, height, 0.15f)
            assertTrue(now >= last)
            last = now
        }
        // Und es bewegt sich bis zuletzt etwas: kein früher Anschlag am Deckel.
        assertTrue(HillParallax.offset(longPath, longPath, height, 0.15f) > HillParallax.offset(longPath - 500, longPath, height, 0.15f))
    }

    @Test
    fun aShortPathKeepsThePlainParallax() {
        // 300 dp Scrollweg: 300 × 0,15 = 45 liegt unter dem Deckel (72) — wie bisher.
        assertEquals(45f, HillParallax.offset(300, 300, height, 0.15f), 0.01f)
        assertEquals(15f, HillParallax.offset(100, 300, height, 0.15f), 0.01f)
    }

    @Test
    fun withoutAKnownScrollRangeOnlyTheCapApplies() {
        assertEquals(15f, HillParallax.offset(100, 0, height, 0.15f), 0.01f)
        assertEquals(72f, HillParallax.offset(5000, 0, height, 0.15f), 0.01f)
    }
}
