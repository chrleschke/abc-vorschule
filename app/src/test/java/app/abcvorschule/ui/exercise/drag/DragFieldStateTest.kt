package app.abcvorschule.ui.exercise.drag

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DragFieldStateTest {
    private val zoneA = Rect(0f, 0f, 100f, 100f)
    private val zoneB = Rect(100f, 0f, 200f, 100f)

    @Test
    fun endDragReturnsHitZoneWhenDraggedFarEnoughOntoIt() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))

        assertEquals("zoneA", state.endDrag("card"))
    }

    @Test
    fun endDragReturnsNullWhenItOverlapsNoZone() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneB", zoneB)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))

        assertNull(state.endDrag("card"))
    }

    @Test
    fun endDragReturnsNullWhenTravelIsAtOrBelowMinCommitPxEvenOnAZone() {
        val state = DragFieldState()
        // The card already sits squarely on zoneA without moving.
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(DragHitTest.MinCommitPx, 0f))

        assertNull(state.endDrag("card"))
    }

    @Test
    fun endDragResetsDraggingKeyAndOffsetOnHitPath() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))
        state.endDrag("card")

        assertNull(state.draggingKey)
        assertEquals(Offset.Zero, state.dragOffset)
    }

    @Test
    fun endDragResetsDraggingKeyAndOffsetOnNoHitPath() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneB", zoneB)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))
        state.endDrag("card")

        assertNull(state.draggingKey)
        assertEquals(Offset.Zero, state.dragOffset)
    }

    @Test
    fun endDragResetsDraggingKeyAndOffsetBelowThreshold() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(1f, 0f))
        state.endDrag("card")

        assertNull(state.draggingKey)
        assertEquals(Offset.Zero, state.dragOffset)
    }

    @Test
    fun snappedBackCardCannotAccumulateOffsetIntoNextGesture() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneB", zoneB)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))
        state.endDrag("card") // misses, snaps back

        // A fresh gesture on the same card must start from a clean offset.
        state.startDrag("card")
        assertEquals(Offset.Zero, state.dragOffset)
    }

    @Test
    fun startDragSetsDraggingAndSelectedKeyAndZeroesOffsetEvenWhenPreviouslyNonZero() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.startDrag("card")
        state.drag("card", Offset(15f, 15f))
        assertTrue(state.dragOffset != Offset.Zero)

        state.startDrag("card")

        assertEquals("card", state.draggingKey)
        assertEquals("card", state.selectedKey)
        assertEquals(Offset.Zero, state.dragOffset)
    }

    @Test
    fun selectNullClearsSelection() {
        val state = DragFieldState()
        state.select("tile")
        assertEquals("tile", state.selectedKey)

        state.select(null)

        assertNull(state.selectedKey)
    }

    @Test
    fun resetClearsSelectionDragStateAndBothBoundsMaps() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.select("card")
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))

        state.reset()

        assertNull(state.selectedKey)
        assertNull(state.draggingKey)
        assertEquals(Offset.Zero, state.dragOffset)

        // Bounds maps were cleared too: even a drag that would otherwise hit
        // zoneA now resolves to nothing because the zone is gone.
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))
        assertNull(state.endDrag("card"))
    }

    @Test
    fun removeZoneMakesAPreviouslyRegisteredZoneUnreachable() {
        val state = DragFieldState()
        // Straddles both zones but overlaps zoneB more, so it resolves to "zoneB" first.
        val straddling = Rect(70f, 10f, 170f, 90f)
        state.putCard("card", straddling)
        state.putZone("zoneA", zoneA)
        state.putZone("zoneB", zoneB)
        state.startDrag("card")
        state.drag("card", Offset(100f, 0f))
        assertEquals("zoneB", state.endDrag("card"))

        state.removeZone("zoneB")

        state.startDrag("card")
        state.drag("card", Offset(100f, 0f))
        // Same bounds, but zoneB is gone: the drop must now resolve to zoneA, never zoneB.
        assertEquals("zoneA", state.endDrag("card"))
    }

    @Test
    fun removeCardMakesEndDragReturnNullForThatKey() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))

        state.removeCard("card")

        assertNull(state.endDrag("card"))
    }

    /** Greift das Kind eine Karte im Rückflug, startet der Zug dort, wo sie gerade ist. */
    @Test
    fun aDragCanStartFromWhereTheCardIsFlying() {
        val state = DragFieldState()
        state.startDrag("card", from = Offset(30f, -12f))
        state.drag("card", Offset(5f, 2f))

        assertEquals(Offset(35f, -10f), state.dragOffset)
    }

    @Test
    fun theFingerOwnsThePositionWhileDraggingAndTheFlightAfterwards() {
        val state = DragFieldState()
        val flight = Offset(80f, 40f)
        state.startDrag("card")
        state.drag("card", Offset(12f, 0f))

        assertEquals(Offset(12f, 0f), state.renderOffset("card", flight))
        assertEquals("eine andere Karte fliegt, nicht die gezogene", flight, state.renderOffset("other", flight))

        state.endDrag("card")
        assertEquals(flight, state.renderOffset("card", flight))
    }

    /** Zieht die Karte um [delta] und meldet — wie onGloballyPositioned — ihre neuen Bounds. */
    private fun DragFieldState.dragTo(key: String, rest: Rect, delta: Offset) {
        drag(key, delta)
        putCard(key, rest.translate(dragOffset))
    }

    /**
     * Der Laut-Fresser-Fall: die Karte liegt links der Mitte, die Zonen unten. Gerade
     * nach unten gezogen überlappt sie die linke Zone — die alte Schätzung über das
     * Vorzeichen von dragOffset.x hätte bei x >= 0 die rechte gemeldet.
     */
    @Test
    fun hoverZoneFollowsOverlapNotTheDirectionOfTheDrag() {
        val state = DragFieldState()
        val rest = Rect(60f, 0f, 110f, 50f)
        state.putCard("card", rest)
        state.putZone("left", Rect(0f, 200f, 100f, 300f))
        state.putZone("right", Rect(100f, 200f, 200f, 300f))
        state.startDrag("card")

        state.dragTo("card", rest, Offset(0f, 200f))

        assertEquals("left", state.hoverZone)
    }

    @Test
    fun hoverZoneIsExactlyTheZoneTheDropResolvesTo() {
        val state = DragFieldState()
        val rest = Rect(0f, 0f, 50f, 50f)
        state.putCard("card", rest)
        state.putZone("zoneA", zoneA)
        state.putZone("zoneB", zoneB)
        state.startDrag("card")

        // Über der Naht, aber mehr auf B.
        state.dragTo("card", rest, Offset(80f, 0f))
        val hovered = state.hoverZone

        assertEquals("zoneB", hovered)
        assertEquals(hovered, state.endDrag("card"))
    }

    @Test
    fun hoverZoneChangesWhenTheCardCrossesIntoAnotherZoneAndClearsOutsideAll() {
        val state = DragFieldState()
        val rest = Rect(0f, 0f, 50f, 50f)
        state.putCard("card", rest)
        state.putZone("zoneA", zoneA)
        state.putZone("zoneB", zoneB)
        state.startDrag("card")

        state.dragTo("card", rest, Offset(30f, 0f))
        assertEquals("zoneA", state.hoverZone)
        state.dragTo("card", rest, Offset(100f, 0f))
        assertEquals("zoneB", state.hoverZone)
        state.dragTo("card", rest, Offset(0f, 300f))
        assertNull(state.hoverZone)
    }

    /** Unter der Tipp-Schwelle würde der Drop nicht werten — also öffnet auch kein Maul. */
    @Test
    fun hoverZoneStaysEmptyBelowTheCommitDistance() {
        val state = DragFieldState()
        val rest = Rect(0f, 0f, 50f, 50f)
        state.putCard("card", rest)
        state.putZone("zoneA", zoneA)
        state.startDrag("card")

        state.dragTo("card", rest, Offset(DragHitTest.MinCommitPx, 0f))

        assertNull(state.hoverZone)
    }

    @Test
    fun hoverZoneIgnoresBoundsOfCardsThatAreNotBeingDragged() {
        val state = DragFieldState()
        state.putZone("zoneA", zoneA)
        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))

        state.putCard("other", Rect(0f, 0f, 50f, 50f))

        assertNull(state.hoverZone)
    }

    @Test
    fun hoverZoneClearsWhenTheDragEndsIsCancelledOrRestarts() {
        val rest = Rect(0f, 0f, 50f, 50f)
        fun hovering() = DragFieldState().apply {
            putCard("card", rest)
            putZone("zoneA", zoneA)
            startDrag("card")
            dragTo("card", rest, Offset(40f, 0f))
            assertEquals("zoneA", hoverZone)
        }

        assertNull(hovering().apply { endDrag("card") }.hoverZone)
        assertNull(hovering().apply { cancelDrag("card") }.hoverZone)
        assertNull(hovering().apply { reset() }.hoverZone)
        assertNull(hovering().apply { forgetCard("card") }.hoverZone)
    }

    /**
     * Wort-Bauer: Finger 1 zieht Baustein A, Finger 2 tippt einen Rahmen, A wird gesetzt
     * und verlässt die Komposition. Danach muss jede andere Karte wieder ziehbar sein.
     */
    @Test
    fun forgettingTheDraggedCardFreesTheDragForOtherCards() {
        val state = DragFieldState()
        state.putCard("a", Rect(0f, 0f, 50f, 50f))
        state.startDrag("a")
        state.drag("a", Offset(40f, 0f))

        state.forgetCard("a")

        assertNull(state.draggingKey)
        assertNull(state.selectedKey)
        assertEquals(Offset.Zero, state.dragOffset)
        assertTrue(state.startDrag("b"))
    }

    @Test
    fun forgettingACardLeavesAnotherCardsDragAndSelectionAlone() {
        val state = DragFieldState()
        state.startDrag("a")
        state.drag("a", Offset(40f, 0f))

        state.forgetCard("b")

        assertEquals("a", state.draggingKey)
        assertEquals("a", state.selectedKey)
        assertEquals(Offset(40f, 0f), state.dragOffset)
    }

    @Test
    fun forgettingTheSelectedCardClearsTheSelection() {
        val state = DragFieldState()
        state.select("a")

        state.forgetCard("a")

        assertNull(state.selectedKey)
    }

    @Test
    fun forgettingACardDropsItsBounds() {
        val state = DragFieldState()
        state.putCard("card", Rect(0f, 0f, 50f, 50f))
        state.putZone("zoneA", zoneA)

        state.forgetCard("card")

        state.startDrag("card")
        state.drag("card", Offset(40f, 0f))
        assertNull(state.endDrag("card"))
    }

    /** Ein abgewiesener zweiter Finger darf den laufenden Zug nicht anfassen. */
    @Test
    fun aSecondCardCannotTakeOverARunningDrag() {
        val state = DragFieldState()
        state.startDrag("a")

        assertTrue(!state.startDrag("b"))
        assertEquals("a", state.draggingKey)
    }
}
