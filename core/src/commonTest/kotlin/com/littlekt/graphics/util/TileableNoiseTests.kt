package com.littlekt.graphics.util

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TileableNoiseTests {

    @Test
    fun test_same_seed_is_deterministic() {
        val a = TileableNoise.fbm(32, seed = 3)
        val b = TileableNoise.fbm(32, seed = 3)
        assertContentEquals(a, b)
    }

    @Test
    fun test_different_seeds_differ() {
        val a = TileableNoise.fbm(32, seed = 1)
        val b = TileableNoise.fbm(32, seed = 2)
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun test_stretched_values_fill_unit_range() {
        val values = TileableNoise.fbm(64, seed = 5)
        assertEquals(0f, values.min(), 0.0001f)
        assertEquals(1f, values.max(), 0.0001f)
    }

    @Test
    fun test_unstretched_values_stay_in_unit_range() {
        val values = TileableNoise.fbm(64, octaves = 5, seed = 9, stretch = false)
        assertTrue(values.all { it in 0f..1f })
    }

    @Test
    fun test_value_noise_repeats_every_period() {
        for (i in 0 until 20) {
            val x = i * 0.37f
            val y = i * 0.53f
            assertEquals(
                TileableNoise.value(x, y, 5, 11),
                TileableNoise.value(x + 5f, y - 10f, 5, 11),
                0.0001f,
            )
        }
    }

    @Test
    fun test_value_noise_is_continuous_across_the_tile_edge() {
        val before = TileableNoise.value(3.9999f, 1.5f, 4)
        val after = TileableNoise.value(0.0001f, 1.5f, 4)
        assertTrue(abs(before - after) < 0.001f)
    }

    @Test
    fun test_fbm_repeats_every_unit() {
        for (i in 0 until 20) {
            val x = i * 0.049f
            val y = i * 0.031f
            assertEquals(
                TileableNoise.fbm(x, y, seed = 4),
                TileableNoise.fbm(x + 1f, y + 1f, seed = 4),
                0.0001f,
            )
        }
    }

    @Test
    fun test_fills_given_array() {
        val out = FloatArray(16 * 16 + 4)
        val result = TileableNoise.fbm(16, out = out)
        assertTrue(result === out)
    }

    @Test
    fun test_rejects_small_array() {
        assertFailsWith<IllegalArgumentException> { TileableNoise.fbm(16, out = FloatArray(10)) }
    }
}
