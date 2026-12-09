package com.Consnow.features.steps.data.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

/** Logout stops step tracking. Steps walked while it is off belong to nobody. */
class TrackingPauseTest {

    private val day = "2026-12-08"

    /** "ann" has walked 100 steps (sensor 1000 -> 1100), then logs out. */
    private fun paused(): CounterState {
        var s = StepCounterLogic.onReading(CounterState(owner = "ann"), 1000f, day, boot = 1)
        s = StepCounterLogic.onReading(s, 1100f, day, boot = 1)
        return StepCounterLogic.pause(s)
    }

    @Test fun `another account gets none of the signed-out steps`() {
        var s = StepCounterLogic.claimFor(paused(), "bob")
        s = StepCounterLogic.onReading(s, 1600f, day, boot = 1)
        assertEquals(0, s.lastCount)
        s = StepCounterLogic.onReading(s, 1610f, day, boot = 1)
        assertEquals(10, s.lastCount)
    }

    @Test fun `same account keeps its count and continues from there`() {
        var s = StepCounterLogic.claimFor(paused(), "ann")
        s = StepCounterLogic.onReading(s, 1600f, day, boot = 1)
        assertEquals(100, s.lastCount)
        s = StepCounterLogic.onReading(s, 1610f, day, boot = 1)
        assertEquals(110, s.lastCount)
    }

    @Test fun `reboot while signed out does not lose or invent steps`() {
        val s = StepCounterLogic.onReading(paused(), 40f, day, boot = 2)
        assertEquals(100, s.lastCount)
    }

    @Test fun `next day starts from zero`() {
        val s = StepCounterLogic.onReading(paused(), 5000f, "2026-12-09", boot = 1)
        assertEquals(0, s.lastCount)
    }
}
