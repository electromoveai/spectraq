package com.spectraq.app.obd.fake

import java.util.Random

object DemoDrive {
    const val HZ = 5                     // samples per second
    const val CYCLE_STEPS = 300          // 60 s loop, then repeats

    data class Sample(
        val rpm: Double,
        val speedKmh: Double,
        val throttlePct: Double,
        val loadPct: Double,
        val mapKpa: Double,
        val mafGs: Double,
        val coolantC: Double,
        val timingDeg: Double,
        val voltage: Double,
        val gear: Int
    )

    fun sample(step: Int): Sample {
        val t = (step % CYCLE_STEPS) / HZ.toDouble()
        val rand = Random(step.toLong() * 7919L)

        // --- Phase Logic ---
        var speed: Double
        var gear: Int
        var throttle: Double

        if (t < 8.0) {
            // 0..8 s idle
            speed = 0.0
            gear = 0
            throttle = 0.5
        } else if (t < 24.0) {
            // 8..24 s pull away
            val localT = t - 8.0
            val progress = localT / 16.0 // 0..1
            speed = 55.0 * progress

            // Gear shifts at 18, 32, 44 km/h
            gear = when {
                speed < 18.0 -> 1
                speed < 32.0 -> 2
                speed < 44.0 -> 3
                else -> 4
            }

            // Check for upshift dip (0.6s window after shift)
            val shiftTimes = listOf(18.0, 32.0, 44.0)
            var isDip = false
            for (shiftSpeed in shiftTimes) {
                // Calculate time when speed crosses shiftSpeed
                // speed = 55 * progress => progress = speed/55 => t = 8 + 16*(speed/55)
                val shiftTime = 8.0 + 16.0 * (shiftSpeed / 55.0)
                if (t >= shiftTime && t < shiftTime + 0.6) {
                    isDip = true
                    break
                }
            }

            if (isDip) {
                throttle = 5.0
            } else {
                throttle = 37.0 + 5.0 * Math.sin(2.0 * Math.PI * t / 5.0) // a steady foot, slowly varying
            }
        } else if (t < 42.0) {
            // 24..42 s cruise in 4th
            gear = 4
            // Slow smooth wander: sum of two sines
            val wander = 3.0 * Math.sin(2.0 * Math.PI * t / 12.0) +
                         1.5 * Math.sin(2.0 * Math.PI * t / 7.0)
            speed = 55.0 + wander
            throttle = 15.0 + 2.5 * Math.sin(2.0 * Math.PI * t / 9.0) // light cruise
        } else if (t < 52.0) {
            // 42..52 s braking
            val localT = t - 42.0
            val progress = localT / 10.0 // 0..1
            speed = 55.0 * (1.0 - progress)

            // Downshifts at 40, 26, 12 km/h
            gear = when {
                speed > 40.0 -> 4
                speed > 26.0 -> 3
                speed > 12.0 -> 2
                speed > 5.0 -> 1
                else -> 0
            }
            throttle = 0.0
        } else {
            // 52..60 s idle
            speed = 0.0
            gear = 0
            throttle = 0.5
        }

        // --- Jitter ---
        val rpmJitter = (rand.nextGaussian() * 30.0)
        val speedJitter = rand.nextGaussian() * 0.4
        val throttleJitter = rand.nextGaussian() * 0.6

        // --- RPM Calculation ---
        var rpm: Double
        if (gear == 0) {
            rpm = 800.0 + rpmJitter
        } else {
            val ratios = listOf(110.0, 62.0, 43.0, 33.0)
            val ratio = ratios[gear - 1]
            rpm = (speed * ratio) + rpmJitter
            if (gear == 1) rpm = maxOf(900.0, rpm)
            else rpm = maxOf(850.0, rpm)
        }

        // --- Clamping ---
        rpm = maxOf(0.0, minOf(7000.0, rpm))
        // A stopped car reads exactly 0 km/h; jitter only while moving.
        speed = if (speed <= 0.0) 0.0 else maxOf(0.0, speed + speedJitter)
        throttle = maxOf(0.0, minOf(100.0, throttle + throttleJitter))

        // --- Derived Values ---
        val loadPct = minOf(100.0, maxOf(0.0, 15.0 + throttle * 0.9))
        val mapKpa = 30.0 + throttle * 1.2
        val mafGs = (rpm / 1000.0) * 4.0 + throttle * 0.3
        val coolantC = 94.0 + 2.0 * Math.sin(2.0 * Math.PI * step / 3000.0)
        val timingDeg = 10.0 + (1.0 - loadPct / 100.0) * 15.0
        val voltage = 14.1 + rand.nextGaussian() * 0.1

        return Sample(
            rpm = rpm,
            speedKmh = speed,
            throttlePct = throttle,
            loadPct = loadPct,
            mapKpa = mapKpa,
            mafGs = mafGs,
            coolantC = coolantC,
            timingDeg = timingDeg,
            voltage = voltage,
            gear = gear
        )
    }
}
