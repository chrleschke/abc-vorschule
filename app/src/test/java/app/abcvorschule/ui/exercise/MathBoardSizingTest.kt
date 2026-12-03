package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MathBoardSizingTest {
    /** Drei volle Kacheln passen auf jede unterstützte Bühne in eine Reihe. */
    @Test
    fun threeTilesAlwaysFitOneRow() {
        listOf(280f, 296f, 320f, 348f, 396f, 420f).forEach { stage ->
            val gap = MathBoardSizing.tileGapDp(stage)
            assertTrue("$stage", 3 * MathBoardSizing.MinTileDp + 2 * gap <= MathBoardSizing.availableWidthDp(stage))
        }
    }

    @Test
    fun theGapGivesWayBeforeTheTiles() {
        assertEquals(MathBoardSizing.TileGapDp, MathBoardSizing.tileGapDp(396f), 0.001f)
        assertEquals(MathBoardSizing.MinTileGapDp, MathBoardSizing.tileGapDp(280f), 0.001f)
    }

    /** displaySmall (M3-Standard) — der Stil der Zahl auf einer Kachel. */
    private val tileSp = 36f

    /**
     * Drei zweistellige Kacheln passen bei jeder Systemschrift in die Reihe. Ungedeckelt
     * (36 sp × 2.0) sprengten sie sie.
     */
    @Test
    fun threeTwoDigitTilesFitAtEveryFontScale() {
        listOf(280f, 296f, 320f, 360f, 420f).forEach { stage ->
            listOf(1f, 1.3f, 1.7f, 2f).forEach { scale ->
                val sp = MathBoardSizing.tileTextSp(tileSp, stage, scale, digits = 2)
                val row = 3 * MathBoardSizing.tileWidthDp(2, sp, scale) + 2 * MathBoardSizing.tileGapDp(stage)
                assertTrue("$stage dp bei $scale: $row", row <= MathBoardSizing.availableWidthDp(stage) + 0.01f)
                assertTrue("$stage dp bei $scale: Zahl nur $sp sp", sp * scale >= 24f)
            }
        }
        val uncapped = 3 * MathBoardSizing.tileWidthDp(2, tileSp, 2f) + 2 * MathBoardSizing.tileGapDp(360f)
        assertTrue("Der Befund: $uncapped", uncapped > MathBoardSizing.availableWidthDp(360f))
    }

    /** Bis zum Testgerät (1.3) bleibt die Zahl, wie sie war; darüber wächst sie nicht mehr. */
    @Test
    fun theNumberGrowsWithTheSystemFontOnlyUpToTheCap() {
        assertEquals(tileSp, MathBoardSizing.cappedSp(tileSp, 1f), 0f)
        assertEquals(tileSp, MathBoardSizing.cappedSp(tileSp, 1.3f), 0f)
        assertEquals(tileSp * 1.3f, MathBoardSizing.cappedSp(tileSp, 1.7f) * 1.7f, 0.01f)
        assertEquals(tileSp * 1.3f, MathBoardSizing.cappedSp(tileSp, 2f) * 2f, 0.01f)
        assertEquals(tileSp, MathBoardSizing.tileTextSp(tileSp, 360f, 1f, digits = 1), 0f)
        assertEquals(tileSp, MathBoardSizing.tileTextSp(tileSp, 360f, 1.3f, digits = 2), 0f)
    }
}
