package app.abcvorschule.ui.exercise

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceBookSizingTest {

    private fun frameDp(heightDp: Float, rows: Int): Float {
        val sizing = SentenceBookSizing.fit(heightDp)
        val bars = rows * SentenceBarSizing.BarHeightDp + (rows - 1) * sizing.barRowGapDp
        return heightDp - sizing.chromeDp - bars
    }

    @Test
    fun aTallBookKeepsItsGenerousMargins() {
        val sizing = SentenceBookSizing.fit(400f)
        assertEquals(0f, sizing.squeeze, 0f)
        // Die freigegebenen Proportionen aus PRODUCT_PRINCIPLES §9.
        assertEquals(14f, sizing.topGapDp, 0f)
        assertEquals(8f, sizing.coverDp, 0f)
        assertEquals(26f, sizing.pagePadVerticalDp, 0f)
        assertEquals(28f, sizing.frameToBarsDp, 0f)
        assertEquals(24f, sizing.barRowGapDp, 0f)
        assertEquals(22f, sizing.bottomGapDp, 0f)
        assertEquals(14f, sizing.pictureInsetDp, 0f)
    }

    @Test
    fun theFrameKeepsItsMinimumWhileTheMarginsGiveWay() {
        var height = 400f
        while (height >= BookOnShortPhoneDp) {
            (1..SentenceBookSizing.ReferenceRows).forEach { rows ->
                val frame = frameDp(height, rows)
                assertTrue(
                    "Buch $height dp, $rows Zeilen: Rahmen $frame dp",
                    frame >= SentenceBookSizing.MinFrameDp - 0.01f,
                )
            }
            height -= 1f
        }
    }

    @Test
    fun squeezeStaysInRangeForDegenerateHeights() {
        listOf(0f, 50f, 100f).forEach { height ->
            assertEquals(1f, SentenceBookSizing.fit(height).squeeze, 0f)
            assertEquals(1f, SentenceBookSizing.fit(height, sentenceDp = 120f).squeeze, 0f)
        }
    }

    @Test
    fun aLongSentenceAsTextSqueezesToo() {
        assertEquals(0f, SentenceBookSizing.fit(400f, sentenceDp = 96f).squeeze, 0f)
        assertTrue(SentenceBookSizing.fit(260f, sentenceDp = 125f).squeeze > SentenceBookSizing.fit(260f).squeeze)
    }

    @Test
    fun theStageOnlyGivesWayOnShortScreens() {
        val promptMin = SentenceBookSizing.StagePromptDp.dp
        // Übliche Telefone: Bühne ab rund 620 dp (360×800), der Antwortblock beginnt weiter bei 58 %.
        listOf(570.dp, 620.dp, 735.dp).forEach { stage ->
            assertEquals((stage * 0.42f).value, belowCenterAnswersMinHeight(stage, promptMin).value, 0.01f)
        }
        // 360×640 dp: rund 463 dp Bühne, die Karten (168 dp) bestimmen dann die Höhe.
        assertEquals(135f, belowCenterAnswersMinHeight(463.dp, promptMin).value, 0.01f)
        assertEquals(0f, belowCenterAnswersMinHeight(200.dp, promptMin).value, 0f)
        // Ohne Wunsch gilt allein der Anteil.
        assertEquals(463f * 0.42f, belowCenterAnswersMinHeight(463.dp, 0.dp).value, 0.01f)
    }

    private companion object {
        /** Buch samt Luft auf 360×640 dp: 463 dp Bühne minus Karten (168), Lautsprecher (64) und Polster (16). */
        const val BookOnShortPhoneDp = 215f
    }
}
