package com.littlekt.graphics.util

import com.littlekt.file.ByteBuffer
import com.littlekt.graphics.Pixmap
import com.littlekt.graphics.PixmapTexture
import com.littlekt.graphics.Texture
import com.littlekt.graphics.webgpu.AddressMode
import com.littlekt.graphics.webgpu.Device
import com.littlekt.graphics.webgpu.FilterMode
import com.littlekt.graphics.webgpu.SamplerDescriptor
import com.littlekt.graphics.webgpu.TextureFormat
import kotlin.math.floor

/**
 * Generates seamlessly tiling value & fbm noise, such as for the noise of an
 * [com.littlekt.graphics.g3d.material.EffectMaterial]. The same arguments always give the same
 * noise.
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
object TileableNoise {

    /**
     * Value noise in `[0, 1]` on a lattice of [period] cells that repeats every [period] units on
     * both axes.
     *
     * @param x the x position in lattice cells
     * @param y the y position in lattice cells
     * @param period how many cells before the noise repeats. Must be >= 1.
     * @param seed changes the noise
     */
    fun value(x: Float, y: Float, period: Int, seed: Int = 0): Float {
        val fx = floor(x)
        val fy = floor(y)
        val ix = fx.toInt()
        val iy = fy.toInt()
        val x0 = wrap(ix, period)
        val y0 = wrap(iy, period)
        val x1 = wrap(ix + 1, period)
        val y1 = wrap(iy + 1, period)
        val tx = fade(x - fx)
        val ty = fade(y - fy)
        val top = lerp(hash(x0, y0, seed), hash(x1, y0, seed), tx)
        val bottom = lerp(hash(x0, y1, seed), hash(x1, y1, seed), tx)
        return lerp(top, bottom, ty)
    }

    /**
     * Fractal noise in `[0, 1]` summing [octaves] of [value] noise, each at twice the frequency of
     * the one before. Repeats every `1` unit on both axes.
     *
     * @param x the x position, where `[0, 1)` covers one tile
     * @param y the y position, where `[0, 1)` covers one tile
     * @param frequency how many cells the first octave has across one tile. Must be >= 1.
     * @param octaves how many octaves are summed. Must be >= 1.
     * @param persistence how much each octave is scaled by compared to the one before
     * @param seed changes the noise
     */
    fun fbm(
        x: Float,
        y: Float,
        frequency: Int = 4,
        octaves: Int = 4,
        persistence: Float = 0.5f,
        seed: Int = 0,
    ): Float {
        var total = 0f
        var weight = 0f
        var amplitude = 1f
        var period = frequency
        for (octave in 0 until octaves) {
            total += value(x * period, y * period, period, seed + octave * OCTAVE_SEED) * amplitude
            weight += amplitude
            amplitude *= persistence
            period *= 2
        }
        return if (weight > 0f) total / weight else 0f
    }

    /**
     * Fills [out] with a [size] by [size] tile of [fbm] noise, row by row.
     *
     * @param size the width & height of the tile in pixels. Must be >= 1.
     * @param frequency how many cells the first octave has across the tile
     * @param octaves how many octaves are summed
     * @param persistence how much each octave is scaled by compared to the one before
     * @param seed changes the noise
     * @param stretch if `true`, the values are stretched to fill `[0, 1]`, so erosion thresholds
     *   spread evenly over the noise
     * @param out the array to fill. Must hold at least `size * size` values.
     * @return [out]
     */
    fun fbm(
        size: Int,
        frequency: Int = 4,
        octaves: Int = 4,
        persistence: Float = 0.5f,
        seed: Int = 0,
        stretch: Boolean = true,
        out: FloatArray = FloatArray(size * size),
    ): FloatArray {
        require(size >= 1) { "Size must be >= 1!" }
        require(frequency >= 1) { "Frequency must be >= 1!" }
        require(octaves >= 1) { "Octaves must be >= 1!" }
        require(out.size >= size * size) { "Out must hold at least size * size values!" }
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (y in 0 until size) {
            for (x in 0 until size) {
                val value =
                    fbm(x / size.toFloat(), y / size.toFloat(), frequency, octaves, persistence, seed)
                out[y * size + x] = value
                if (value < min) min = value
                if (value > max) max = value
            }
        }
        if (stretch && max > min) {
            val scale = 1f / (max - min)
            for (i in 0 until size * size) {
                out[i] = (out[i] - min) * scale
            }
        }
        return out
    }

    /**
     * Creates a [size] by [size] texture of [fbm] noise in each color channel, with an opaque
     * alpha, that repeats and filters linearly.
     *
     * @param device the device to create the texture with
     * @param size the width & height of the texture in pixels
     * @param frequency how many cells the first octave has across the texture
     * @param octaves how many octaves are summed
     * @param persistence how much each octave is scaled by compared to the one before
     * @param seed changes the noise
     * @param stretch if `true`, the values are stretched to fill `[0, 1]`
     * @param mips number of mip levels to generate. `1` generates none.
     */
    fun createTexture(
        device: Device,
        size: Int = 128,
        frequency: Int = 4,
        octaves: Int = 4,
        persistence: Float = 0.5f,
        seed: Int = 0,
        stretch: Boolean = true,
        mips: Int = Texture.calculateNumMips(size, size),
    ): Texture {
        val values = fbm(size, frequency, octaves, persistence, seed, stretch)
        val bytes = ByteArray(size * size * 4)
        for (i in values.indices) {
            val value = (values[i].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
            bytes[i * 4] = value
            bytes[i * 4 + 1] = value
            bytes[i * 4 + 2] = value
            bytes[i * 4 + 3] = 255.toByte()
        }
        return PixmapTexture(
            device,
            TextureFormat.RGBA8_UNORM,
            Pixmap(size, size, ByteBuffer(bytes)),
            mips,
            SamplerDescriptor(
                addressModeU = AddressMode.REPEAT,
                addressModeV = AddressMode.REPEAT,
                magFilter = FilterMode.LINEAR,
                minFilter = FilterMode.LINEAR,
                mipmapFilter = FilterMode.LINEAR,
            ),
        )
    }

    private fun wrap(value: Int, period: Int): Int {
        val wrapped = value % period
        return if (wrapped < 0) wrapped + period else wrapped
    }

    private fun fade(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1103515245
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    private const val OCTAVE_SEED = 1013
}
