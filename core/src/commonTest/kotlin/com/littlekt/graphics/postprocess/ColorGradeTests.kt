package com.littlekt.graphics.postprocess

import com.littlekt.math.MutableVec3f
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ColorGradeTests {

    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-3f) {
        assertTrue(abs(expected - actual) <= eps, "expected $expected but was $actual")
    }

    private fun channel(pixels: ByteArray, size: Int, r: Int, g: Int, b: Int, offset: Int): Int =
        pixels[(g * size * size + b * size + r) * 4 + offset].toInt() and 0xFF

    @Test
    fun test_neutral_grade_keeps_colors() {
        val grade = ColorGrade()
        val result = MutableVec3f()
        for (value in listOf(0f, 0.1f, 0.25f, 0.5f, 0.8f, 1f)) {
            grade.apply(value, 1f - value, value * 0.5f, result)
            assertNear(value, result.x)
            assertNear(1f - value, result.y)
            assertNear(value * 0.5f, result.z)
        }
    }

    @Test
    fun test_neutral_lut_layout() {
        val size = 16
        val pixels = ColorGrade.neutral(size)
        assertEquals(size * size * size * 4, pixels.size)
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    assertEquals((r * 255f / (size - 1) + 0.5f).toInt(), channel(pixels, size, r, g, b, 0))
                    assertEquals((g * 255f / (size - 1) + 0.5f).toInt(), channel(pixels, size, r, g, b, 1))
                    assertEquals((b * 255f / (size - 1) + 0.5f).toInt(), channel(pixels, size, r, g, b, 2))
                    assertEquals(255, channel(pixels, size, r, g, b, 3))
                }
            }
        }
    }

    @Test
    fun test_zero_saturation_is_gray() {
        val grade = ColorGrade().apply { saturation = 0f }
        val result = grade.apply(0.9f, 0.2f, 0.4f, MutableVec3f())
        assertNear(result.x, result.y)
        assertNear(result.y, result.z)
    }

    @Test
    fun test_temperature_warms_and_cools() {
        val result = MutableVec3f()
        ColorGrade().apply { temperature = 1f }.apply(0.5f, 0.5f, 0.5f, result)
        assertTrue(result.x > result.z, "warm should make red above blue but was $result")
        ColorGrade().apply { temperature = -1f }.apply(0.5f, 0.5f, 0.5f, result)
        assertTrue(result.z > result.x, "cool should make blue above red but was $result")
    }

    @Test
    fun test_tint_shifts_green() {
        val result = MutableVec3f()
        ColorGrade().apply { tint = 1f }.apply(0.5f, 0.5f, 0.5f, result)
        assertTrue(result.y < result.x && result.y < result.z, "magenta tint should lower green but was $result")
    }

    @Test
    fun test_lift_gamma_gain() {
        val result = MutableVec3f()
        ColorGrade().apply { lift.set(0.2f, 0f, 0f) }.apply(0f, 0f, 0f, result)
        assertNear(0.2f, result.x)
        assertNear(0f, result.y)

        ColorGrade().apply { gain.set(0.5f, 0.5f, 0.5f) }.apply(1f, 1f, 1f, result)
        assertNear(0.5f, result.x)

        ColorGrade().apply { gamma.set(2f, 2f, 2f) }.apply(0.25f, 0f, 1f, result)
        assertNear(0.5f, result.x)
        assertNear(0f, result.y)
        assertNear(1f, result.z)
    }

    @Test
    fun test_contrast_pivots_on_middle() {
        val grade = ColorGrade().apply { contrast = 2f }
        val result = grade.apply(0.5f, 0.25f, 0.75f, MutableVec3f())
        assertNear(0.5f, result.x)
        assertNear(0f, result.y)
        assertNear(1f, result.z)
    }

    @Test
    fun test_reset_returns_to_neutral() {
        val grade =
            ColorGrade().apply {
                contrast = 1.5f
                saturation = 0.2f
                temperature = 0.5f
                lift.set(0.1f, 0.1f, 0.1f)
            }
        grade.reset()
        assertTrue(grade.bake(8).contentEquals(ColorGrade.neutral(8)))
    }

    @Test
    fun test_bake_checks_size() {
        assertFailsWith<IllegalArgumentException> { ColorGrade().bake(1) }
        assertFailsWith<IllegalArgumentException> { ColorGrade().bake(8, ByteArray(10)) }
    }
}
