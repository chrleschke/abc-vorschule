package app.abcvorschule.ui.exercise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissLockoutTest {
    /** Fünf schnelle Tipps auf dieselbe falsche Kachel sind ein Fehlversuch, nicht fünf. */
    @Test
    fun drummingCountsOnce() {
        val lockout = MissLockout()
        val counted = listOf(0L, 60L, 120L, 180L, 240L).count { lockout.registerMiss(1_000L + it) }
        assertEquals(1, counted)
    }

    @Test
    fun aMissAfterTheWindowCountsAgain() {
        val lockout = MissLockout(windowMs = 300L)
        assertTrue(lockout.registerMiss(1_000L))
        assertFalse(lockout.registerMiss(1_299L))
        assertTrue(lockout.registerMiss(1_300L))
    }

    /** Verschluckte Tipps verlängern die Sperre nicht: Dauertrommeln klingt einmal je Fenster. */
    @Test
    fun swallowedTapsDoNotExtendTheWindow() {
        val lockout = MissLockout(windowMs = 300L)
        val counted = (0L..1_200L step 100L).count { lockout.registerMiss(it) }
        assertEquals(5, counted)
    }

    @Test
    fun theVeryFirstMissAlwaysCounts() {
        assertTrue(MissLockout().registerMiss(0L))
        assertTrue(MissLockout().registerMiss(-5L))
        assertEquals(300L, MissLockout.DefaultWindowMs)
    }
}
