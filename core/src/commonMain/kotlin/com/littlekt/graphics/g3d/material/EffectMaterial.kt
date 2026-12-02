package com.littlekt.graphics.g3d.material

import com.littlekt.file.FloatBuffer
import com.littlekt.graphics.Color
import com.littlekt.graphics.MutableColor
import com.littlekt.graphics.Texture
import com.littlekt.graphics.TextureState
import com.littlekt.graphics.shader.Shader
import com.littlekt.graphics.util.BindingUsage
import com.littlekt.graphics.webgpu.*
import com.littlekt.math.MutableVec2f
import com.littlekt.resources.Textures
import kotlin.math.floor

/**
 * An unlit, transparent material for mesh based visual effects, such as sword swing crescents,
 * impact discs, shockwave rings, auras, glowing cracks & magic shells. It never writes depth nor
 * casts shadows and is drawn with the other transparent pipelines.
 *
 * The [maskTexture] shapes the effect: its red times alpha is the mask intensity, tiled by
 * [maskTiling] and scrolled by [maskScroll]. The red channel of the [noiseTexture], tiled by
 * [noiseTiling] and scrolled by [noiseScroll], bends the mask by [distortion] and erodes the effect
 * where the noise is below [erosion], drawing [edgeColor] along the dissolving edge. The
 * [rampTexture] is sampled left to right by the mask intensity and is multiplied by [color] times
 * [intensity], which may go over `1` for bloom. Vertex colors are multiplied in.
 *
 * Each instance's color tints the effect with its `rgb` while its alpha is the life left: an alpha
 * of `1` adds no erosion and `0` erodes it fully. Many instances may share one material and still
 * dissolve on their own, such as by lowering the alpha of a [MutableColor] and passing it to
 * [com.littlekt.graphics.g3d.Node3D.color] each frame.
 *
 * Advance [time] each frame to scroll the textures. Render it with a
 * [com.littlekt.graphics.g3d.util.EffectMaterialPipelineProvider].
 *
 * @param device the device to create the material uniform buffer with
 * @param maskTexture the texture shaping the effect. Use a [SamplerDescriptor] with
 *   [AddressMode.REPEAT] when tiling or scrolling it.
 * @param noiseTexture the texture whose red channel distorts & erodes the effect. Should repeat.
 *   Defaults to [Textures.textureNoise]. See [com.littlekt.graphics.util.TileableNoise].
 * @param rampTexture the color gradient sampled by the mask intensity from left to right. Should
 *   clamp to its edges. Defaults to white, coloring the effect by [color] alone.
 * @param color the starting value of [EffectMaterial.color]
 * @param blendMode how the effect is blended with what is behind it
 * @param doubleSided if `true`, back faces are drawn too
 * @param alphaCutoff fragments with an alpha at or under this are discarded
 * @param depthCompareFunction the depth test against what is already drawn
 * @param skinned if `true`, the mesh is drawn with its skin
 * @author Colton Daily
 * @date 12/2/2026
 */
class EffectMaterial(
    val device: Device,
    maskTexture: Texture = Textures.textureWhite,
    val noiseTexture: Texture = Textures.textureNoise,
    val rampTexture: Texture = Textures.textureWhite,
    color: Color = Color.WHITE,
    val blendMode: EffectBlendMode = EffectBlendMode.ADDITIVE,
    override val doubleSided: Boolean = true,
    override val alphaCutoff: Float = 0.001f,
    override val depthCompareFunction: CompareFunction = CompareFunction.LESS,
    override val skinned: Boolean = false,
) : Material() {

    override val baseColorTexture: Texture = maskTexture

    /** The texture shaping the effect. The same as [baseColorTexture]. */
    val maskTexture: Texture
        get() = baseColorTexture

    /** The tint of the effect, multiplied by [intensity]. Its alpha scales the opacity. */
    val color: MutableColor = MutableColor(color)

    override val baseColorFactor: Color
        get() = color

    override val transparent: Boolean
        get() = true

    override val castShadows: Boolean
        get() = false

    override val depthWrite: Boolean
        get() = false

    /** Multiplies the `rgb` of [color]. Values over `1` push the effect past the bloom threshold. */
    var intensity: Float = 1f

    /** The elapsed seconds the textures are scrolled by. Advance it each frame. */
    var time: Float = 0f

    /** How many times the [maskTexture] repeats across the mesh UVs. */
    val maskTiling: MutableVec2f = MutableVec2f(1f, 1f)

    /** How far the [maskTexture] scrolls each second, in UVs. */
    val maskScroll: MutableVec2f = MutableVec2f(0f, 0f)

    /** How many times the [noiseTexture] repeats across the mesh UVs. */
    val noiseTiling: MutableVec2f = MutableVec2f(1f, 1f)

    /** How far the [noiseTexture] scrolls each second, in UVs. */
    val noiseScroll: MutableVec2f = MutableVec2f(0f, 0f)

    /** How far, in UVs, the noise pushes the [maskTexture] lookup. `0` doesn't distort it. */
    var distortion: Float = 0f

    /**
     * How much of the effect is eroded, from `0`, none, to `1`, all. Each instance adds one minus
     * its color alpha to this.
     */
    var erosion: Float = 0f

    /** The width, in noise values, of the soft falloff where the effect erodes. */
    var erosionSoftness: Float = 0.05f

    /** The color drawn along the eroding edge. Its alpha scales how much it covers the effect. */
    val edgeColor: MutableColor = MutableColor(Color.WHITE)

    /** Multiplies the `rgb` of [edgeColor]. Values over `1` make the edge glow. */
    var edgeIntensity: Float = 2f

    /** The width, in noise values, of the [edgeColor] band along the eroding edge. `0` hides it. */
    var edgeWidth: Float = 0.05f

    /** How the effect fades by the angle between the surface and the view. */
    var fresnelMode: EffectFresnelMode = EffectFresnelMode.NONE

    /** The power the fresnel term is raised to. Higher values tighten the fade to the edges. */
    var fresnelPower: Float = 2f

    override val ready: Boolean
        get() =
            super.ready &&
                noiseTexture.state == TextureState.LOADED &&
                rampTexture.state == TextureState.LOADED

    override val key: Int = 31 * super.key + blendMode.ordinal

    private val materialFloatBuffer = FloatBuffer(UNIFORM_FLOATS)

    private val materialUniformBuffer =
        device.createGPUFloatBuffer(
            "effect material buffer",
            materialFloatBuffer,
            BufferUsage.UNIFORM or BufferUsage.COPY_DST,
        )

    private val materialUniformBufferBinding by lazy {
        BufferBinding(materialUniformBuffer, size = Float.SIZE_BYTES * UNIFORM_FLOATS.toLong())
    }

    override fun createBindGroup(shader: Shader): BindGroup? {
        val bindGroupLayout = shader.getBindGroupLayoutByUsageOrNull(BindingUsage.MATERIAL)
        return bindGroupLayout?.let {
            device.createBindGroup(
                BindGroupDescriptor(
                    bindGroupLayout,
                    listOf(
                        BindGroupEntry(0, materialUniformBufferBinding),
                        BindGroupEntry(1, baseColorTexture.view),
                        BindGroupEntry(2, baseColorTexture.sampler),
                        BindGroupEntry(3, noiseTexture.view),
                        BindGroupEntry(4, noiseTexture.sampler),
                        BindGroupEntry(5, rampTexture.view),
                        BindGroupEntry(6, rampTexture.sampler),
                    ),
                )
            )
        }
    }

    override fun update() {
        materialFloatBuffer.apply {
            set(0, color.r * intensity)
            set(1, color.g * intensity)
            set(2, color.b * intensity)
            set(3, color.a)
            set(4, edgeColor.r * edgeIntensity)
            set(5, edgeColor.g * edgeIntensity)
            set(6, edgeColor.b * edgeIntensity)
            set(7, edgeColor.a)
            set(8, maskTiling.x)
            set(9, maskTiling.y)
            set(10, scrollOffset(maskScroll.x, time))
            set(11, scrollOffset(maskScroll.y, time))
            set(12, noiseTiling.x)
            set(13, noiseTiling.y)
            set(14, scrollOffset(noiseScroll.x, time))
            set(15, scrollOffset(noiseScroll.y, time))
            set(16, erosion)
            set(17, erosionSoftness)
            set(18, edgeWidth)
            set(19, distortion)
            set(20, fresnelMode.ordinal.toFloat())
            set(21, fresnelPower)
            set(22, alphaCutoff)
            set(23, 0f)
        }
        device.queue.writeBuffer(materialUniformBuffer, materialFloatBuffer)
    }

    override fun release() {
        super.release()
        materialUniformBuffer.release()
    }

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = id

    internal companion object {
        const val UNIFORM_FLOATS = 24

        /** The UV offset in `[0, 1)` of a texture scrolling [speed] UVs each second at [time]. */
        fun scrollOffset(speed: Float, time: Float): Float {
            val offset = speed.toDouble() * time.toDouble()
            return (offset - floor(offset)).toFloat()
        }
    }
}
