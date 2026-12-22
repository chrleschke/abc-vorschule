package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Test

class TaskPictureFitTest {
    private val diameter = TaskPictureFit.plateDiameter(width = 105f, height = 98f, extra = 14f)

    @Test fun thePlateSurroundsTheLongerSide() = assertEquals(133f, diameter, 0.01f)

    @Test fun aRoomyStageLeavesThePictureAlone() {
        assertEquals(1f, TaskPictureFit.scale(400f, diameter), 0f)
        assertEquals(1f, TaskPictureFit.scale(diameter, diameter), 0f)
    }

    @Test fun aShortStageShrinksThePlateToExactlyTheRoomLeft() {
        assertEquals(90f, diameter * TaskPictureFit.scale(90f, diameter), 0.01f)
        assertEquals(0f, TaskPictureFit.scale(-5f, diameter), 0f)
    }
}
