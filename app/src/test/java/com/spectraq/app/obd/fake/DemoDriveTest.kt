package com.spectraq.app.obd.fake

import org.junit.Assert.*
import org.junit.Test

class DemoDriveTest {

    @Test
    fun sameStepSameSample() {
        val s1 = DemoDrive.sample(123)
        val s2 = DemoDrive.sample(123)
        assertEquals(s1, s2)
    }

    @Test
    fun startsAtIdle() {
        val s = DemoDrive.sample(0)
        assertEquals(0.0, s.speedKmh, 0.01)
        assertTrue(s.rpm in 700.0..900.0)
    }

    @Test
    fun valuesStayInRange() {
        for (step in 0 until 600) {
            val s = DemoDrive.sample(step)
            assertTrue("rpm out of range at step $step", s.rpm in 600.0..4000.0)
            assertTrue("speed out of range at step $step", s.speedKmh in 0.0..65.0)
            assertTrue("throttle out of range at step $step", s.throttlePct in 0.0..100.0)
        }
    }

    @Test
    fun hasGearChangeDips() {
        var count = 0
        for (i in 40 until 115) {
            val s1 = DemoDrive.sample(i)
            val s2 = DemoDrive.sample(i + 5)
            if (s1.rpm - s2.rpm > 400.0 && s1.speedKmh < s2.speedKmh) {
                count++
            }
        }
        assertTrue("Expected at least 2 gear change dips, found $count", count >= 2)
    }

    @Test
    fun reachesCruise() {
        var sum = 0.0
        var count = 0
        for (step in 125 until 210) {
            sum += DemoDrive.sample(step).speedKmh
            count++
        }
        val avg = sum / count
        assertTrue("Cruise average speed $avg not in 50..60", avg in 50.0..60.0)
    }

    @Test
    fun loopsEvery60s() {
        val s1 = DemoDrive.sample(10)
        val s2 = DemoDrive.sample(10 + DemoDrive.CYCLE_STEPS)
        assertEquals(s1.gear, s2.gear)
        assertTrue("Speed drift too large", Math.abs(s1.speedKmh - s2.speedKmh) < 2.0)
    }
}
