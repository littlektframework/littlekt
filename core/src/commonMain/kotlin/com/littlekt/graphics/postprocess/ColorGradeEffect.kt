package com.littlekt.graphics.postprocess

import com.littlekt.graphics.EmptyTexture
import com.littlekt.graphics.Texture
import com.littlekt.graphics.webgpu.*

/**
 * Grades the colors of the image through a lookup table [lut]: a strip of `size` slices of `size`
 * by `size` side by side, an image of `size * size` by `size` pixels, such as 1024x32 or 256x16.
 * Red goes left to right within a slice, green top to bottom, and blue from slice to slice. The
 * table maps display (sRGB encoded) colors to display colors, so one made in an image editor from a
 * screenshot with a neutral table works as is. Run it after colors are in a `[0, 1]` range, such as
 * after a [com.littlekt.graphics.Tonemapper].
 *
 * Bake a [ColorGrade] into [bakedLut] with [bake] to grade without an external tool, or set [lut]
 * to a loaded table. Load tables with a format that isn't sRGB, such as
 * [TextureFormat.RGBA8_UNORM], so their values are read as they are.
 *
 * ```
 * val grade = ColorGradeEffect(device)
 * grade.bake(ColorGrade().apply { temperature = -0.3f; contrast = 1.1f })
 * postProcessor.effects += listOf(tonemapper, grade)
 * ```
 *
 * @param lutSize the number of steps of each channel of [bakedLut]
 * @author Colton Daily
 * @date 12/2/2026
 */
class ColorGradeEffect(device: Device, val lutSize: Int = ColorGrade.DEFAULT_LUT_SIZE) :
    ShaderPostEffect(
        device,
        """
        fn grade_to_linear(c: vec3f) -> vec3f {
            let low = c / 12.92;
            let high = pow((c + 0.055) / 1.055, vec3f(2.4));
            return select(high, low, c <= vec3f(0.04045));
        }

        fn effect(uv: vec2f) -> vec4f {
            let color = textureSampleLevel(source, source_sampler, uv, 0.0);
            let size = f32(textureDimensions(post_texture_0).y);
            let c = post_linear_to_srgb(color.rgb) * (size - 1.0);
            let slice = floor(c.b);
            let next = min(slice + 1.0, size - 1.0);
            let width = size * size;
            let y = (c.g + 0.5) / size;
            let a = textureSampleLevel(post_texture_0, source_sampler, vec2f((c.r + 0.5 + slice * size) / width, y), 0.0).rgb;
            let b = textureSampleLevel(post_texture_0, source_sampler, vec2f((c.r + 0.5 + next * size) / width, y), 0.0).rgb;
            let graded = grade_to_linear(mix(a, b, c.b - slice));
            return vec4f(mix(color.rgb, graded, post.params[0].x), color.a);
        }
        """,
        paramCount = 1,
        label = "color grade effect",
        textureCount = 1,
    ) {

    init {
        require(lutSize >= 2) { "lutSize must be at least 2!" }
    }

    private val pixels = ByteArray(ColorGrade.lutBytes(lutSize))

    /** The lookup table [bake] writes to, neutral until then. Released with this effect. */
    val bakedLut: EmptyTexture = createLut(device, lutSize)

    /** The lookup table the image is graded through. Starts as [bakedLut]. */
    var lut: Texture = bakedLut
        set(value) {
            field = value
            setTexture(0, value.view)
        }

    /** How much of the grade is shown, from `0` keeping colors as they are to `1`. */
    var strength: Float
        get() = getParam(0)
        set(value) = setParam(0, value)

    init {
        strength = 1f
        setTexture(0, bakedLut.view)
    }

    /** Bakes [grade] into [bakedLut] and sets [lut] to it. */
    fun bake(grade: ColorGrade) {
        grade.bake(lutSize, pixels)
        writeLut(device, bakedLut, lutSize, pixels)
        lut = bakedLut
    }

    override fun release() {
        super.release()
        bakedLut.release()
    }

    companion object {
        /**
         * Creates a lookup table texture for a [ColorGradeEffect], neutral or baked from [grade].
         *
         * @param size the number of steps of each channel
         * @param grade the grade to bake, or `null` for a table that keeps colors as they are
         */
        fun createLut(device: Device, size: Int = ColorGrade.DEFAULT_LUT_SIZE, grade: ColorGrade? = null): EmptyTexture {
            val pixels = (grade ?: ColorGrade()).bake(size)
            val texture =
                EmptyTexture(
                    device,
                    TextureFormat.RGBA8_UNORM,
                    size * size,
                    size,
                    SamplerDescriptor(magFilter = FilterMode.LINEAR, minFilter = FilterMode.LINEAR),
                    usage = TextureUsage.TEXTURE or TextureUsage.COPY_DST,
                )
            writeLut(device, texture, size, pixels)
            return texture
        }

        private fun writeLut(device: Device, texture: EmptyTexture, size: Int, pixels: ByteArray) {
            device.queue.writeTexture(
                pixels,
                TextureCopyView(texture.gpuTexture),
                TextureDataLayout(size * size * 4, size),
                Extent3D(size * size, size, 1),
            )
        }
    }
}
