package com.viktoriastoycheva.manicurear.ar

import kotlin.math.PI
import kotlin.math.abs

/**
 * One Euro Filter — an adaptive low-pass filter designed for real-time
 * noisy signal smoothing (Casiez et al., CHI 2012).
 *
 * Tuning guide (only two knobs matter in practice):
 *   minCutoff  — lower = smoother when still, but more lag on slow drift.
 *                Start at 1.0f and decrease if you still see jitter at rest.
 *   beta       — higher = faster response to quick movements, but more jitter.
 *                Start at 0.007f and increase if nails lag behind fast swipes.
 *
 * @param minCutoff Minimum cutoff frequency in Hz (default 1.0).
 * @param beta      Speed coefficient — scales cutoff with velocity (default 0.007).
 * @param dCutoff   Cutoff for the internal derivative filter (default 1.0, rarely changed).
 */


class OneEuroFilterAlg(
    private val minCutoff: Float = 1.0f,
    private val beta: Float = 0.007f,
    private val dCutoff: Float = 1.0f
) {
    private var initialized = false
    private var xPrev: Float = 0f
    private var dxPrev: Float = 0f
    private var tPrevNs: Long = 0L


    /**
     * Feed the next raw sample and receive the filtered value.
     *
     * @param x         Raw coordinate value.
     * @param timestampNs System.nanoTime() timestamp for this sample.
     * @return Filtered (de-jittered) coordinate.
     */
    fun filter(x: Float, timestampNs: Long): Float {
        if(!initialized) {
            xPrev = x
            tPrevNs = timestampNs
            initialized = true
            return x
        }

        // Elapsed time in seconds. Clamp to avoid division-by-zero on duplicate timestamps.
        val dt = ((timestampNs - tPrevNs)/1_000_000_000.0f).coerceAtLeast(0.001f)
        tPrevNs = timestampNs

        // Derivative speed estimate
        val dx = (x - xPrev) / dt
        val aDeriv = computeAlpha(dt, dCutoff)
        val dxHat = aDeriv * dx + (1f - aDeriv) * dxPrev
        dxPrev = dxHat

        val cutoff = minCutoff + beta * abs(dxHat)

        val aSignal = computeAlpha(dt, cutoff)
        val xHat = aSignal * x + (1f - aSignal) * xPrev
        xPrev = xHat

        return xHat
    }

    fun reset() {
        initialized = false
    }

    private fun computeAlpha(dt: Float, cutoff: Float): Float {
        val tau = (1.0f / (2.0f * PI.toFloat() * cutoff))
        return 1.0f / (1.0f + tau / dt)
    }

}