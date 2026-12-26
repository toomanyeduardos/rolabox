package com.eduardoflores.rolabox.device.playback.ui.impl

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrubStepTest {
    @Test
    fun aSlowTurn_isFine_whateverTheLength() {
        assertEquals(1.seconds, scrubDistance(1, 4.minutes))
        assertEquals(2.seconds, scrubDistance(1, 1.hours))
        assertEquals(2.seconds, scrubDistance(1, 3.hours))
    }

    @Test
    fun aSlowTurn_isOneSecondUpToTenMinutes_andTwoAbove() {
        assertEquals(1.seconds, scrubDistance(1, 10.minutes))
        assertEquals(2.seconds, scrubDistance(1, 10.minutes + 1.seconds))
    }

    @Test
    fun aRotation_isAShareOfALongItem_thatGrowsWithTheSpeed() {
        assertEquals(6.minutes, rotation(stepsPerTurn = 2, 1.hours))
        assertEquals(12.minutes, rotation(stepsPerTurn = 3, 1.hours))
        assertEquals(24.minutes, rotation(stepsPerTurn = 6, 1.hours))
        assertEquals(18.minutes, rotation(stepsPerTurn = 2, 3.hours))
    }

    @Test
    fun aTurnBackward_movesAsFarAsOneForward() {
        listOf(1, 2, 3, 6).forEach { steps ->
            assertEquals(-scrubDistance(steps, 1.hours), scrubDistance(-steps, 1.hours))
        }
    }

    @Test
    fun aShortSong_movesOneSecondPerStep_atEverySpeed() {
        listOf(1, 2, 3, 6).forEach { steps ->
            assertEquals(steps.seconds, scrubDistance(steps, 4.minutes))
        }
    }

    @Test
    fun aFasterTurn_isNeverFinerThanASlowOne() {
        // A share of an item just over ten minutes is less than the two seconds of its slow turn.
        assertEquals(4.seconds, scrubDistance(2, 10.minutes + 1.seconds))
    }

    @Test
    fun anItemWithNoLength_movesByTheFineStep() {
        assertEquals(6.seconds, scrubDistance(6, Duration.ZERO))
    }

    private fun rotation(stepsPerTurn: Int, duration: Duration) =
        scrubDistance(stepsPerTurn, duration) * WHEEL_STEPS_PER_ROTATION

    private companion object {
        const val WHEEL_STEPS_PER_ROTATION = 16
    }
}
