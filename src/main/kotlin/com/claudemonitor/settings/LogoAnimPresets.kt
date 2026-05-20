package com.claudemonitor.settings

import kotlin.math.abs

/** Discrete preset values for logo animation tuning (shown in settings combos). */
object LogoAnimPresets {

    val ROT_SPEED = floatArrayOf(0.01f, 0.03f, 0.06f, 0.10f, 0.15f, 0.20f, 0.30f)
    val BREATHE_AMP = floatArrayOf(0f, 0.10f, 0.20f, 0.26f, 0.35f, 0.50f)
    val BREATHE_SPEED = floatArrayOf(0.10f, 0.50f, 0.80f, 1.15f, 1.50f, 2.00f, 3.00f)
    val GLITCH_FREQ = floatArrayOf(0f, 0.05f, 0.12f, 0.25f, 0.50f, 0.75f, 1.00f)
    val NOISE_COUNT = intArrayOf(0, 5, 10, 14, 20, 30, 50)
    val PARTICLE_COUNT = intArrayOf(0, 3, 5, 8, 12, 16, 20)
    val TRAIL_LEN = intArrayOf(0, 3, 5, 8, 12, 16, 20)
    val ORBIT_SPEED = floatArrayOf(0.50f, 1.0f, 2.0f, 2.6f, 4.0f, 6.0f, 10.0f)
    val MARBLE_COUNT = intArrayOf(0, 1, 2, 3, 5, 8, 10)

    fun nearest(values: FloatArray, current: Float): Float =
        values.minBy { abs(it - current) }

    fun nearest(values: IntArray, current: Int): Int =
        values.minBy { abs(it - current) }

    fun formatFloat(v: Float): String {
        val rounded = (v * 100).toInt() / 100f
        return if (rounded == rounded.toInt().toFloat()) {
            rounded.toInt().toString()
        } else {
            String.format("%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }
}
