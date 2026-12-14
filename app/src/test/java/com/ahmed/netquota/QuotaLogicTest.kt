package com.ahmed.netquota

import com.ahmed.netquota.data.QuotaLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuotaLogicTest {

    @Test
    fun periodStart_beforeResetDay_goesToPreviousMonth() {
        assertEquals(
            LocalDate.of(2026, 11, 15),
            QuotaLogic.periodStart(LocalDate.of(2026, 12, 14), 15)
        )
    }

    @Test
    fun periodStart_onResetDay_startsToday() {
        assertEquals(
            LocalDate.of(2026, 12, 15),
            QuotaLogic.periodStart(LocalDate.of(2026, 12, 15), 15)
        )
    }

    @Test
    fun periodStart_resetDayClampedTo28() {
        assertEquals(
            LocalDate.of(2026, 2, 28),
            QuotaLogic.periodStart(LocalDate.of(2026, 2, 28), 31)
        )
    }

    @Test
    fun delta_onlyCountsOnHomeNetwork() {
        assertEquals(500L, QuotaLogic.attributableDelta(1000L, 1500L, onHomeNetwork = true))
        assertEquals(0L, QuotaLogic.attributableDelta(1000L, 1500L, onHomeNetwork = false))
    }

    @Test
    fun delta_firstSampleAndCounterResetAddNothing() {
        assertEquals(0L, QuotaLogic.attributableDelta(-1L, 1500L, onHomeNetwork = true))
        assertEquals(0L, QuotaLogic.attributableDelta(1500L, 1000L, onHomeNetwork = true))
    }

    @Test
    fun exhaustedAndRemaining() {
        assertFalse(QuotaLogic.isExhausted(999L, 1000L))
        assertTrue(QuotaLogic.isExhausted(1000L, 1000L))
        assertFalse(QuotaLogic.isExhausted(5000L, 0L)) // quota not set = unlimited
        assertEquals(250L, QuotaLogic.remaining(750L, 1000L))
        assertEquals(0L, QuotaLogic.remaining(1250L, 1000L))
    }

    @Test
    fun roomCodeValidation() {
        assertTrue(QuotaLogic.isValidRoomCode("123456"))
        assertFalse(QuotaLogic.isValidRoomCode("12345"))
        assertFalse(QuotaLogic.isValidRoomCode("12345a"))
    }
}
