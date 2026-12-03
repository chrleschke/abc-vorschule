package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberTowerGeometryTest {
    @Test
    fun blocksStackInColumnsOfFive() {
        assertEquals(1, NumberTowerGeometry.columns(1))
        assertEquals(1, NumberTowerGeometry.columns(5))
        assertEquals(2, NumberTowerGeometry.columns(6))
        assertEquals(2, NumberTowerGeometry.columns(10))
        assertEquals(6, NumberTowerGeometry.columns(30))
        // Block 6 (Index 5) beginnt die zweite Säule unten.
        val sixth = NumberTowerGeometry.slot(5, 10f, 2f)
        assertEquals(12f, sixth.x, 0.001f)
        assertEquals(0f, sixth.y, 0.001f)
        assertEquals(-40f, NumberTowerGeometry.slot(4, 10f, 2f).y, 0.001f)
    }

    /** Das große Gesicht sitzt nie über leerer Fläche: das Rechteck ist ganz gefüllt. */
    @Test
    fun theBigFaceSitsOnAFilledRectangle() {
        for (n in 1..30) {
            val (cols, rows) = NumberTowerGeometry.faceRect(n)
            assertTrue("$n: $cols Säulen", cols in 1..NumberTowerGeometry.columns(n))
            for (c in 0 until cols) {
                val height = minOf(5, n - c * 5)
                assertTrue("$n: Säule $c hat nur $height, Gesicht braucht $rows", height >= rows)
            }
            if (NumberTowerGeometry.columns(n) > 1) assertTrue("$n: mindestens zwei Säulen", cols >= 2)
        }
        assertEquals(2 to 2, NumberTowerGeometry.faceRect(7))
        assertEquals(1 to 3, NumberTowerGeometry.faceRect(3))
        assertEquals(3 to 5, NumberTowerGeometry.faceRect(17))
    }

    /** Jede Aufgabe bis 30 passt in die schmalste Bühne, und die Blöcke bleiben erkennbar. */
    @Test
    fun everyTaskFitsTheNarrowStage() {
        val width = 256f
        val towerHeight = 150f - 54f
        val cases = buildList {
            for (l in 1..30) for (r in 1..30) {
                if (l + r <= 30) add(Triple(MathOperation.Add, l, r))
                if (r < l) add(Triple(MathOperation.Subtract, l, r))
            }
            for (l in 1..5) for (r in 1..6) add(Triple(MathOperation.Multiply, l, r))
        }
        cases.forEach { (op, l, r) ->
            val b = NumberTowerGeometry.blockSize(op, l, r, width, towerHeight, 34f)
            assertTrue("$l $op $r: Block $b", b > 0f && b <= 34f)
            assertTrue("$l $op $r: zu breit", NumberTowerGeometry.spanInBlocks(op, l, r) * b <= width)
            assertTrue("$l $op $r: zu hoch", 5 * b <= towerHeight)
        }
    }

    @Test
    fun aTappedLeftTowerSaysWhatItIsNow() {
        assertEquals(4, TowerTiming.leftNumber(MathOperation.Add, 4, 3, jumped = false, merged = false))
        assertEquals(7, TowerTiming.leftNumber(MathOperation.Add, 4, 3, jumped = true, merged = false))
        assertEquals(3, TowerTiming.leftNumber(MathOperation.Subtract, 9, 6, jumped = true, merged = false))
        assertEquals(4, TowerTiming.leftNumber(MathOperation.Multiply, 3, 4, jumped = false, merged = false))
        assertEquals(12, TowerTiming.leftNumber(MathOperation.Multiply, 3, 4, jumped = false, merged = true))
    }

    // --- Trefferzonen -----------------------------------------------------------

    private fun layout(op: MathOperation, left: Int, right: Int): TowerLayout =
        TowerLayout.of(op, left, right, b = 20f, width = 400f, towerHeight = 120f)

    /**
     * „12 + 9": die Summe (21, fünf Säulen) ist breiter als der linke Turm plus Lücke und
     * ragt über die erste blaue Säule. Vor dem Sprung gehört die dem rechten Turm — ein
     * Tipp darauf sagte sonst „zwölf".
     */
    @Test
    fun beforeTheJumpTheFirstBlueColumnBelongsToTheRightTower() {
        val lay = layout(MathOperation.Add, 12, 9)
        val firstBlueColumn = lay.rightX + lay.block / 2f
        assertTrue("Die Summe muss hier überlappen", lay.leftX + lay.sumWidth > firstBlueColumn)
        assertEquals(TowerHit.Right, lay.hit(firstBlueColumn, jumped = false))
        assertEquals(TowerHit.Left, lay.hit(lay.leftX + lay.block / 2f, jumped = false))
        assertEquals(TowerHit.Left, lay.hit(lay.leftX + lay.leftWidth - 1f, jumped = false))
    }

    /** Nach dem Sprung steht dort die Summe; der leere rechte Platz sagt nichts mehr. */
    @Test
    fun afterTheJumpTheSumOwnsItsWholeWidthAndTheEmptyRightPlaceIsSilent() {
        val lay = layout(MathOperation.Add, 12, 9)
        assertEquals(TowerHit.Left, lay.hit(lay.rightX + lay.block / 2f, jumped = true))
        assertEquals(TowerHit.Left, lay.hit(lay.leftX + lay.sumWidth - 1f, jumped = true))
        assertEquals(TowerHit.None, lay.hit(lay.rightX + lay.rightWidth, jumped = true))
        // Auch wenn die Summe nicht breiter ist als der linke Turm (2 + 1).
        val small = layout(MathOperation.Add, 2, 1)
        assertEquals(TowerHit.Right, small.hit(small.rightX + 1f, jumped = false))
        assertEquals(TowerHit.None, small.hit(small.rightX + small.block / 2f, jumped = true))
    }

    /** Bei keiner Plus-Aufgabe überdeckt die linke Zone vor dem Sprung den rechten Turm. */
    @Test
    fun noAdditionLetsTheLeftZoneCoverTheRightTowerBeforeTheJump() {
        for (l in 1..29) for (r in 1..(30 - l)) {
            val lay = layout(MathOperation.Add, l, r)
            for (col in 0 until NumberTowerGeometry.columns(r)) {
                val x = lay.rightX + col * lay.block * (1f + NumberTowerGeometry.ColumnGapFraction) + lay.block / 2f
                assertEquals("$l + $r, Säule $col", TowerHit.Right, lay.hit(x, jumped = false))
            }
        }
    }

    /** Minus: beide Türme bleiben stehen und antippbar, auch nach dem Sprung. */
    @Test
    fun subtractionKeepsBothTowersTappable() {
        val lay = layout(MathOperation.Subtract, 9, 6)
        listOf(false, true).forEach { jumped ->
            assertEquals(TowerHit.Left, lay.hit(lay.leftX + 1f, jumped))
            assertEquals(TowerHit.Right, lay.hit(lay.rightX + 1f, jumped))
        }
        assertEquals(TowerHit.None, lay.hit(0f, jumped = false))
    }

    // --- Takt -------------------------------------------------------------------

    private val shippedRounds = app.abcvorschule.content.ContentRepository.fromClasspath().load()
        .tasks.values.filterIsInstance<app.abcvorschule.content.CountAddSpec>().flatMap { it.rounds }

    /**
     * Antwortet das Kind ohne vorherigen Tipp, laufen Sprung und Verschmelzen
     * hintereinander — und müssen in die Erfolgszeremonie passen, die nicht wartet.
     * Im gemächlichen Takt wären es bei „30 − 15" 7,4 s.
     */
    @Test
    fun theSolvedSequenceOfEveryShippedRoundStaysUnderTheCap() {
        val rounds = shippedRounds.mapNotNull { round ->
            MathOperation.fromWireName(round.operation)?.takeIf { it != MathOperation.Multiply }?.let { it to round }
        }
        assertTrue("Der Pack muss Plus- und Minus-Runden haben", rounds.size > 10)
        rounds.forEach { (op, round) ->
            val name = "${round.left} ${op.symbol} ${round.right}"
            val jump = TowerTiming.jumpTotal(op, round.right, TowerTiming.solvedStep(op, round.right))
            assertTrue("$name: Sprung $jump s", jump <= TowerTiming.SolvedJumpCapS + 0.001f)
            val sequence = TowerTiming.solvedSequenceS(op, round.right)
            assertTrue("$name: $sequence s", sequence < TowerTiming.SolvedSequenceCapS)
            // Gestaucht heißt nie langsamer als auf Tipp.
            assertTrue(name, jump <= TowerTiming.jumpTotal(op, round.right) + 0.001f)
        }
        // Der Befund selbst: ungestaucht läge die längste Runde weit über dem Deckel.
        val slowest = rounds.maxOf { (op, round) -> TowerTiming.jumpTotal(op, round.right) + TowerTiming.MergeTotalS }
        assertTrue("längste ungestauchte Sequenz: $slowest s", slowest > TowerTiming.SolvedSequenceCapS)
    }

    /** Der Sprung auf Tipp vor der Antwort behält sein Tempo. */
    @Test
    fun theTappedJumpKeepsItsPace() {
        assertEquals(0.1f + 15 * 0.34f + 0.6f, TowerTiming.jumpTotal(MathOperation.Subtract, 15), 0.001f)
        assertEquals(0.1f + 9 * 0.32f + 0.55f, TowerTiming.jumpTotal(MathOperation.Add, 9), 0.001f)
        // Kurze Sprünge werden auch gelöst nicht gestaucht.
        assertEquals(TowerTiming.AddStepS, TowerTiming.solvedStep(MathOperation.Add, 1), 0f)
    }

    /** Mitten im Sprung gelöst: der Rest läuft höchstens bis zum Deckel. */
    @Test
    fun aRunningJumpIsOnlyHurriedOnceSolved() {
        assertEquals(4f, TowerTiming.restOfJumpS(4f, capped = false), 0f)
        assertEquals(TowerTiming.SolvedJumpCapS, TowerTiming.restOfJumpS(4f, capped = true), 0f)
        assertEquals(0.5f, TowerTiming.restOfJumpS(0.5f, capped = true), 0f)
    }
}
