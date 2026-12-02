package com.littlekt.graphics.postprocess

import com.littlekt.math.MutableVec3f
import kotlin.math.pow

/**
 * Simple color grading controls that bake into a lookup table for a [ColorGradeEffect], to grade
 * without an external tool. They work on display colors in `[0, 1]`, after a
 * [com.littlekt.graphics.Tonemapper], in this order: [temperature] & [tint], [lift], [gamma] &
 * [gain], [contrast], then [saturation]. A new grade keeps colors as they are.
 *
 * ```
 * val grade = ColorGrade().apply {
 *     temperature = 0.3f
 *     saturation = 0.8f
 *     lift.set(0.02f, 0.01f, 0.04f)
 * }
 * colorGradeEffect.bake(grade)
 * ```
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class ColorGrade {
    /** Raises the darks of each channel toward white. `0` keeps them as they are. */
    val lift: MutableVec3f = MutableVec3f(0f)

    /** Brightens the midtones of each channel above `1` and darkens them below. */
    val gamma: MutableVec3f = MutableVec3f(1f)

    /** Multiplies each channel, mostly the brights. `1` keeps them as they are. */
    val gain: MutableVec3f = MutableVec3f(1f)

    /** Pushes colors away from the middle. `1` keeps them as they are. */
    var contrast: Float = 1f

    /** `0` is grayscale, `1` keeps colors as they are, and above `1` makes them more vivid. */
    var saturation: Float = 1f

    /** Warms colors toward orange above `0` and cools them toward blue below, from `-1` to `1`. */
    var temperature: Float = 0f

    /** Shifts colors toward magenta above `0` and green below, from `-1` to `1`. */
    var tint: Float = 0f

    private val temp = MutableVec3f()

    /** Sets every control back to keeping colors as they are. */
    fun reset(): ColorGrade {
        lift.set(0f, 0f, 0f)
        gamma.set(1f, 1f, 1f)
        gain.set(1f, 1f, 1f)
        contrast = 1f
        saturation = 1f
        temperature = 0f
        tint = 0f
        return this
    }

    /**
     * Grades a display color.
     *
     * @param r the red channel, from `0` to `1`
     * @param g the green channel, from `0` to `1`
     * @param b the blue channel, from `0` to `1`
     * @param result the graded color, from `0` to `1`
     * @return [result]
     */
    fun apply(r: Float, g: Float, b: Float, result: MutableVec3f): MutableVec3f {
        val wr = 1f + WARM * temperature + MAGENTA * 0.5f * tint
        val wg = 1f - MAGENTA * tint
        val wb = 1f - WARM * temperature + MAGENTA * 0.5f * tint
        val balance = 1f / (LUMA_R * wr + LUMA_G * wg + LUMA_B * wb).coerceAtLeast(EPSILON)
        var cr = toSrgb(toLinear(r) * wr * balance)
        var cg = toSrgb(toLinear(g) * wg * balance)
        var cb = toSrgb(toLinear(b) * wb * balance)
        cr = liftGammaGain(cr, lift.x, gamma.x, gain.x)
        cg = liftGammaGain(cg, lift.y, gamma.y, gain.y)
        cb = liftGammaGain(cb, lift.z, gamma.z, gain.z)
        cr = (cr - 0.5f) * contrast + 0.5f
        cg = (cg - 0.5f) * contrast + 0.5f
        cb = (cb - 0.5f) * contrast + 0.5f
        val luma = LUMA_R * cr + LUMA_G * cg + LUMA_B * cb
        cr = luma + (cr - luma) * saturation
        cg = luma + (cg - luma) * saturation
        cb = luma + (cb - luma) * saturation
        return result.set(cr.coerceIn(0f, 1f), cg.coerceIn(0f, 1f), cb.coerceIn(0f, 1f))
    }

    /**
     * Bakes this grade into a lookup table strip for a [ColorGradeEffect]: [size] slices of [size]
     * by [size] side by side, an image of `size * size` by [size] RGBA8 pixels.
     *
     * @param size the number of steps of each channel
     * @param pixels the RGBA8 pixels to write to, of at least `size * size * size * 4` bytes
     * @return [pixels]
     */
    fun bake(size: Int = DEFAULT_LUT_SIZE, pixels: ByteArray = ByteArray(lutBytes(size))): ByteArray {
        require(size >= 2) { "size must be at least 2!" }
        require(pixels.size >= lutBytes(size)) { "pixels must have at least ${lutBytes(size)} bytes!" }
        val color = temp
        val step = 1f / (size - 1)
        val width = size * size
        for (b in 0 until size) {
            for (g in 0 until size) {
                for (r in 0 until size) {
                    apply(r * step, g * step, b * step, color)
                    val i = (g * width + b * size + r) * 4
                    pixels[i] = toByte(color.x)
                    pixels[i + 1] = toByte(color.y)
                    pixels[i + 2] = toByte(color.z)
                    pixels[i + 3] = -1
                }
            }
        }
        return pixels
    }

    private fun liftGammaGain(value: Float, lift: Float, gamma: Float, gain: Float): Float {
        val lifted = (value + lift * (1f - value)) * gain
        return lifted.coerceAtLeast(0f).pow(1f / gamma.coerceAtLeast(EPSILON))
    }

    companion object {
        /** The default number of steps of each channel of a lookup table. */
        const val DEFAULT_LUT_SIZE = 32

        private const val WARM = 0.2f
        private const val MAGENTA = 0.15f
        private const val LUMA_R = 0.2126f
        private const val LUMA_G = 0.7152f
        private const val LUMA_B = 0.0722f
        private const val EPSILON = 0.0001f

        /** @return the number of bytes of an RGBA8 lookup table strip with [size] steps */
        fun lutBytes(size: Int): Int = size * size * size * 4

        /**
         * Writes a lookup table strip that keeps colors as they are, laid out like [bake].
         *
         * @param size the number of steps of each channel
         * @param pixels the RGBA8 pixels to write to, of at least `size * size * size * 4` bytes
         * @return [pixels]
         */
        fun neutral(size: Int = DEFAULT_LUT_SIZE, pixels: ByteArray = ByteArray(lutBytes(size))): ByteArray =
            ColorGrade().bake(size, pixels)

        internal fun toByte(value: Float): Byte = (value.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()

        internal fun toLinear(value: Float): Float =
            if (value <= 0.04045f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)

        internal fun toSrgb(value: Float): Float {
            val c = value.coerceIn(0f, 1f)
            return if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f
        }
    }
}
