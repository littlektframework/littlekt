package com.littlekt.graphics.g3d.material

import com.littlekt.file.FloatBuffer
import com.littlekt.graphics.Color
import com.littlekt.graphics.Texture
import com.littlekt.graphics.TextureState
import com.littlekt.graphics.shader.Shader
import com.littlekt.graphics.util.BindingUsage
import com.littlekt.graphics.webgpu.*
import com.littlekt.math.MutableVec2f
import com.littlekt.math.MutableVec4f
import com.littlekt.math.Vec4f
import com.littlekt.resources.Textures
import kotlin.math.max
import kotlin.math.min

/**
 * A PBR material that blends up to [MAX_LAYERS] [Layer]s, such as stone, dirt and moss, so floors,
 * walls and terrain don't look like a single repeating texture. It is lit exactly like a
 * [PBRMaterial] and is rendered with a
 * [com.littlekt.graphics.g3d.util.LayeredMaterialPipelineProvider].
 *
 * The layer weights come from the RGBA channels of [controlTexture] (red is the first layer) or
 * from the vertex colors, see [weightSource]. Each layer's height is used to blend the layers with
 * natural edges, see [Layer.heightSource] and [heightBlendSharpness].
 *
 * Only the textures that are set are bound. Each layer binds up to three textures plus the control
 * texture, and the [com.littlekt.graphics.g3d.PBREnvironment] binds up to five (shadows `1`, image
 * based lighting `3` and spot shadows `1`), which must fit the device's
 * [Limits.maxSampledTexturesPerShaderStage], `16` by default.
 *
 * Changing anything that is a `val`, such as the textures, [mapping] or [weightSource], requires a
 * new material, while every `var`, including those of each [Layer], may be changed at any time.
 *
 * @param device the device used to create the uniform buffer and sampler.
 * @param layers the layers to blend, from `1` to [MAX_LAYERS].
 * @param controlTexture the texture whose RGBA channels are the weights of each layer. Required
 *   when [weightSource] is [WeightSource.CONTROL_TEXTURE].
 * @param weightSource where the layer weights are read from.
 * @param controlMapping how [controlTexture] is mapped onto the mesh.
 * @param mapping how the layer textures are mapped onto the mesh.
 * @param layerSamplerDescriptor the [SamplerDescriptor] of the sampler shared by every layer
 *   texture.
 * @param occlusionCutout if `true`, the material is cut by the
 *   [com.littlekt.graphics.g3d.PBREnvironment.occlusionCutout] where it hides the cutout's target.
 * @property layers the layers to blend, from `1` to [MAX_LAYERS].
 * @property controlTexture the texture whose RGBA channels are the weights of each layer.
 * @property weightSource where the layer weights are read from.
 * @property controlMapping how [controlTexture] is mapped onto the mesh.
 * @property mapping how the layer textures are mapped onto the mesh.
 * @property controlSize the world size covered by [controlTexture] when [controlMapping] is
 *   [ControlMapping.WORLD_XZ].
 * @property controlOffset the world XZ position of the [controlTexture] origin when
 *   [controlMapping] is [ControlMapping.WORLD_XZ].
 * @property heightBlendSharpness how sharp the edges between layers are, from `0` for soft
 *   crossfades to `1` for hard edges that follow the layer heights.
 * @property triplanarSharpness the exponent applied to the surface normal when blending the three
 *   projections of [Mapping.TRIPLANAR]. Higher values give shorter transitions.
 * @property macroVariation the strength of the low frequency brightness variation applied over
 *   every layer to break up repetition. `0` disables it.
 * @property macroVariationScale the frequency, in world units, of the [macroVariation].
 * @author Colton Daily
 * @date 12/2/2026
 */
class LayeredMaterial(
    val device: Device,
    val layers: List<Layer>,
    val controlTexture: Texture? = null,
    val weightSource: WeightSource =
        if (controlTexture != null) WeightSource.CONTROL_TEXTURE else WeightSource.VERTEX_COLOR,
    val controlMapping: ControlMapping = ControlMapping.UV,
    val mapping: Mapping = Mapping.UV,
    var heightBlendSharpness: Float = 0.8f,
    var triplanarSharpness: Float = 4f,
    var macroVariation: Float = 0.15f,
    var macroVariationScale: Float = 0.08f,
    override val doubleSided: Boolean = false,
    override val castShadows: Boolean = true,
    override val depthWrite: Boolean = true,
    override val depthCompareFunction: CompareFunction = CompareFunction.LESS,
    layerSamplerDescriptor: SamplerDescriptor = DEFAULT_LAYER_SAMPLER,
    override val occlusionCutout: Boolean = false,
) : Material() {

    init {
        require(layers.isNotEmpty() && layers.size <= MAX_LAYERS) {
            "LayeredMaterial requires between 1 and $MAX_LAYERS layers but got ${layers.size}!"
        }
        require(weightSource != WeightSource.CONTROL_TEXTURE || controlTexture != null) {
            "LayeredMaterial requires a controlTexture when using WeightSource.CONTROL_TEXTURE!"
        }
    }

    val controlSize: MutableVec2f = MutableVec2f(1f, 1f)
    val controlOffset: MutableVec2f = MutableVec2f(0f, 0f)

    /** The pipeline affecting [Features] of this material. */
    val features: Features = Features.of(layers, weightSource, controlMapping, mapping)

    override val baseColorTexture: Texture =
        layers.firstNotNullOfOrNull { it.baseColorTexture } ?: Textures.textureWhite
    override val baseColorFactor: Color = Color.WHITE
    override val transparent: Boolean = false
    override val alphaCutoff: Float = 0f
    override val skinned: Boolean = false

    override val ready: Boolean
        get() {
            if (controlTexture != null && controlTexture.state != TextureState.LOADED) return false
            for (i in layers.indices) {
                if (!layers[i].ready) return false
            }
            return true
        }

    override val key: Int = 31 * super.key + features.key

    private val layerSampler = device.createSampler(layerSamplerDescriptor)
    private val materialFloatBuffer = FloatBuffer(UNIFORM_FLOATS)
    private var uploaded = false
    private val heightScratch = MutableVec4f()

    private val materialUniformBuffer =
        device.createGPUFloatBuffer(
            "layered material buffer",
            materialFloatBuffer,
            BufferUsage.UNIFORM or BufferUsage.COPY_DST,
        )

    private val materialUniformBufferBinding by lazy { BufferBinding(materialUniformBuffer) }

    override fun createBindGroup(shader: Shader): BindGroup {
        val entries = mutableListOf<BindGroupEntry>()
        entries += BindGroupEntry(0, materialUniformBufferBinding)
        entries += BindGroupEntry(1, layerSampler)
        if (features.usesControlTexture) {
            val control = checkNotNull(controlTexture)
            entries += BindGroupEntry(2, control.view)
            entries += BindGroupEntry(3, control.sampler)
        }
        layers.forEachIndexed { i, layer ->
            layer.baseColorTexture?.let { entries += BindGroupEntry(baseColorBinding(i), it.view) }
            layer.normalTexture?.let { entries += BindGroupEntry(normalBinding(i), it.view) }
            layer.occlusionRoughnessMetallicTexture?.let {
                entries += BindGroupEntry(ormBinding(i), it.view)
            }
        }
        return device.createBindGroup(
            BindGroupDescriptor(shader.getBindGroupLayoutByUsage(BindingUsage.MATERIAL), entries)
        )
    }

    override fun update() {
        val changed =
            writeUniforms(
                materialFloatBuffer,
                layers,
                controlSize,
                controlOffset,
                heightBlendSharpness,
                triplanarSharpness,
                macroVariation,
                macroVariationScale,
            )
        if (changed || !uploaded) {
            uploaded = true
            device.queue.writeBuffer(materialUniformBuffer, materialFloatBuffer)
        }
    }

    /**
     * Blends the given layer [weights] with the [heights] of each layer the same way the shader
     * does, such as to find the dominant layer under a character for footstep sounds.
     *
     * @param weights the raw layer weights, such as a control texture texel.
     * @param heights the height of each layer before [Layer.heightStrength] and [Layer.heightOffset]
     *   are applied.
     * @param result the vector the blended weights are written to.
     * @return the [result] with the normalized blended weights of each layer.
     */
    fun blendWeights(weights: Vec4f, heights: Vec4f, result: MutableVec4f): MutableVec4f {
        for (i in 0 until MAX_LAYERS) {
            val layer = layers.getOrNull(i)
            heightScratch[i] =
                if (layer != null) heights[i] * layer.heightStrength + layer.heightOffset else 0f
        }
        return blendWeights(weights, heightScratch, layers.size, heightBlendSharpness, result)
    }

    override fun release() {
        super.release()
        materialUniformBuffer.release()
        layerSampler.release()
    }

    /**
     * A single PBR layer of a [LayeredMaterial].
     *
     * @param baseColorTexture the base color texture. The base color is [tint] when `null`.
     * @param normalTexture the tangent space normal map. The surface normal is used when `null`.
     * @param occlusionRoughnessMetallicTexture the texture with occlusion in red, roughness in green
     *   and metallic in blue, like glTF. [roughness] and [metallic] are used as is when `null`.
     * @param antiTiling if `true`, the textures are sampled twice with random offsets that change
     *   across the surface to hide repetition, see [antiTilingStrength].
     * @property baseColorTexture the base color texture.
     * @property normalTexture the tangent space normal map.
     * @property occlusionRoughnessMetallicTexture the occlusion, roughness and metallic texture.
     * @property antiTiling if `true`, the textures are sampled with random offsets to hide
     *   repetition.
     * @property tint the color multiplied with the base color.
     * @property tiling the number of texture repeats per world unit, or per UV unit with
     *   [Mapping.UV].
     * @property roughness the roughness factor, multiplied with the green channel of
     *   [occlusionRoughnessMetallicTexture].
     * @property metallic the metallic factor, multiplied with the blue channel of
     *   [occlusionRoughnessMetallicTexture].
     * @property normalStrength the strength of the [normalTexture], `0` being flat.
     * @property occlusionStrength the strength of the occlusion in
     *   [occlusionRoughnessMetallicTexture], `0` being none.
     * @property heightSource where the height of this layer, used for blending, is read from.
     * @property heightStrength the multiplier applied to the height of this layer.
     * @property heightOffset the offset added to the height of this layer after [heightStrength].
     *   Higher layers cover lower layers when blending.
     * @property antiTilingStrength the strength of the random offsets when [antiTiling] is enabled,
     *   from `0` to `1`.
     */
    class Layer(
        val baseColorTexture: Texture? = null,
        val normalTexture: Texture? = null,
        val occlusionRoughnessMetallicTexture: Texture? = null,
        val antiTiling: Boolean = false,
        var tint: Color = Color.WHITE,
        var tiling: Float = 1f,
        var roughness: Float = 1f,
        var metallic: Float = 0f,
        var normalStrength: Float = 1f,
        var occlusionStrength: Float = 1f,
        var heightSource: HeightSource = HeightSource.NONE,
        var heightStrength: Float = 1f,
        var heightOffset: Float = 0f,
        var antiTilingStrength: Float = 1f,
    ) {
        internal val ready: Boolean
            get() =
                (baseColorTexture == null || baseColorTexture.state == TextureState.LOADED) &&
                    (normalTexture == null || normalTexture.state == TextureState.LOADED) &&
                    (occlusionRoughnessMetallicTexture == null ||
                        occlusionRoughnessMetallicTexture.state == TextureState.LOADED)
    }

    /** How the layer textures of a [LayeredMaterial] are mapped onto a mesh. */
    enum class Mapping {
        /** Uses the first UV set of the mesh, scaled by [Layer.tiling]. */
        UV,

        /** Projects the textures from above in world space, for floors that span many meshes. */
        WORLD_XZ,

        /**
         * Projects the textures along each world axis and blends them by the surface normal, so
         * walls and slopes don't stretch. Samples each texture up to three times.
         */
        TRIPLANAR,
    }

    /** Where the layer weights of a [LayeredMaterial] are read from. */
    enum class WeightSource {
        /** The RGBA channels of [LayeredMaterial.controlTexture]. */
        CONTROL_TEXTURE,

        /** The RGBA channels of the vertex colors. */
        VERTEX_COLOR,
    }

    /** How the [LayeredMaterial.controlTexture] is mapped onto a mesh. */
    enum class ControlMapping {
        /** Uses the first UV set of the mesh. */
        UV,

        /** Uses the second UV set of the mesh. */
        UV2,

        /**
         * Projects from above in world space using [LayeredMaterial.controlSize] and
         * [LayeredMaterial.controlOffset].
         */
        WORLD_XZ,
    }

    /** Where the height of a [Layer] is read from. */
    enum class HeightSource {
        /** The height is [Layer.heightOffset]. */
        NONE,

        /** The alpha channel of [Layer.baseColorTexture]. */
        BASE_COLOR_ALPHA,

        /** The luminance of [Layer.baseColorTexture]. */
        BASE_COLOR_LUMINANCE,

        /**
         * The alpha channel of [Layer.occlusionRoughnessMetallicTexture], `1` when the texture is
         * `null`.
         */
        ORM_ALPHA,
    }

    /**
     * The pipeline affecting features of a [LayeredMaterial], used to generate its shader.
     *
     * @property layerCount the number of layers.
     * @property baseColorMask the bit of each layer that has a base color texture.
     * @property normalMask the bit of each layer that has a normal texture.
     * @property ormMask the bit of each layer that has an occlusion, roughness & metallic texture.
     * @property antiTilingMask the bit of each layer that has anti tiling enabled.
     * @property weightSource where the layer weights are read from.
     * @property controlMapping how the control texture is mapped.
     * @property mapping how the layer textures are mapped.
     */
    data class Features(
        val layerCount: Int,
        val baseColorMask: Int,
        val normalMask: Int,
        val ormMask: Int,
        val antiTilingMask: Int,
        val weightSource: WeightSource,
        val controlMapping: ControlMapping,
        val mapping: Mapping,
    ) {
        /** `true` if the control texture is bound. */
        val usesControlTexture: Boolean
            get() = weightSource == WeightSource.CONTROL_TEXTURE

        /** The number of sampled textures bound by the material. */
        val sampledTextureCount: Int
            get() =
                (if (usesControlTexture) 1 else 0) +
                    baseColorMask.countOneBits() +
                    normalMask.countOneBits() +
                    ormMask.countOneBits()

        /** A key that is unique for each combination of features. */
        val key: Int
            get() {
                var result = layerCount
                result = 31 * result + baseColorMask
                result = 31 * result + normalMask
                result = 31 * result + ormMask
                result = 31 * result + antiTilingMask
                result = 31 * result + weightSource.ordinal
                result = 31 * result + controlMapping.ordinal
                result = 31 * result + mapping.ordinal
                return result
            }

        /** @return `true` if the layer at [index] has a base color texture. */
        fun hasBaseColor(index: Int): Boolean = baseColorMask and (1 shl index) != 0

        /** @return `true` if the layer at [index] has a normal texture. */
        fun hasNormal(index: Int): Boolean = normalMask and (1 shl index) != 0

        /** @return `true` if the layer at [index] has an occlusion, roughness, metallic texture. */
        fun hasOrm(index: Int): Boolean = ormMask and (1 shl index) != 0

        /** @return `true` if the layer at [index] has anti tiling enabled. */
        fun hasAntiTiling(index: Int): Boolean = antiTilingMask and (1 shl index) != 0

        companion object {
            /** @return the [Features] of the given layers and settings. */
            fun of(
                layers: List<Layer>,
                weightSource: WeightSource,
                controlMapping: ControlMapping,
                mapping: Mapping,
            ): Features {
                var baseColorMask = 0
                var normalMask = 0
                var ormMask = 0
                var antiTilingMask = 0
                layers.forEachIndexed { i, layer ->
                    val bit = 1 shl i
                    if (layer.baseColorTexture != null) baseColorMask = baseColorMask or bit
                    if (layer.normalTexture != null) normalMask = normalMask or bit
                    if (layer.occlusionRoughnessMetallicTexture != null) ormMask = ormMask or bit
                    if (layer.antiTiling) antiTilingMask = antiTilingMask or bit
                }
                return Features(
                    layers.size,
                    baseColorMask,
                    normalMask,
                    ormMask,
                    antiTilingMask,
                    weightSource,
                    controlMapping,
                    mapping,
                )
            }
        }
    }

    companion object {
        /** The maximum number of layers. */
        const val MAX_LAYERS = 4

        /** The number of floats in the material uniform buffer. */
        internal const val UNIFORM_FLOATS = MAX_LAYERS * 20 + 8

        internal const val TINT_OFFSET = 0
        internal const val PARAMS_OFFSET = MAX_LAYERS * 4
        internal const val PARAMS2_OFFSET = MAX_LAYERS * 8
        internal const val HEIGHT_BASE_OFFSET = MAX_LAYERS * 12
        internal const val HEIGHT_ORM_OFFSET = MAX_LAYERS * 16
        internal const val CONTROL_OFFSET = MAX_LAYERS * 20
        internal const val BLEND_OFFSET = CONTROL_OFFSET + 4

        /** The default [SamplerDescriptor] of the sampler shared by every layer texture. */
        val DEFAULT_LAYER_SAMPLER: SamplerDescriptor =
            SamplerDescriptor(
                addressModeU = AddressMode.REPEAT,
                addressModeV = AddressMode.REPEAT,
                addressModeW = AddressMode.REPEAT,
                magFilter = FilterMode.LINEAR,
                minFilter = FilterMode.LINEAR,
                mipmapFilter = FilterMode.LINEAR,
                maxAnisotropy = 8,
                label = "layered material sampler",
            )

        /** @return the binding index of the base color texture of the layer at [index]. */
        fun baseColorBinding(index: Int): Int = 4 + index * 3

        /** @return the binding index of the normal texture of the layer at [index]. */
        fun normalBinding(index: Int): Int = 5 + index * 3

        /**
         * @return the binding index of the occlusion, roughness & metallic texture of the layer at
         *   [index].
         */
        fun ormBinding(index: Int): Int = 6 + index * 3

        /**
         * Blends the layer [weights] with the final [heights] of each layer, the same way the
         * shader does. The weights are normalized first and fall back to the first layer when they
         * are all `0`.
         *
         * @param weights the raw layer weights.
         * @param heights the final height of each layer.
         * @param layerCount the number of layers in use, the remaining weights are ignored.
         * @param sharpness how sharp the edges between layers are, from `0` to `1`.
         * @param result the vector the blended weights are written to. May be [weights] or
         *   [heights].
         * @return the [result] with the normalized blended weights of each layer.
         */
        fun blendWeights(
            weights: Vec4f,
            heights: Vec4f,
            layerCount: Int,
            sharpness: Float,
            result: MutableVec4f,
        ): MutableVec4f {
            var total = 0f
            for (i in 0 until layerCount) {
                total += max(weights[i], 0f)
            }
            val normalize = total > WEIGHT_EPSILON
            var maxHeight = 0f
            for (i in 0 until MAX_LAYERS) {
                val weight = normalizedWeight(weights, i, layerCount, total, normalize)
                maxHeight = max(maxHeight, weight * max(heights[i] + 1f, 0f))
            }
            val threshold = maxHeight - max(1f - min(max(sharpness, 0f), 1f), MIN_TRANSITION)
            var sum = 0f
            for (i in 0 until MAX_LAYERS) {
                val weight = normalizedWeight(weights, i, layerCount, total, normalize)
                val blended = max(weight * max(heights[i] + 1f, 0f) - threshold, 0f) * weight
                result[i] = blended
                sum += blended
            }
            val inv = 1f / max(sum, 0.000001f)
            for (i in 0 until MAX_LAYERS) {
                result[i] = result[i] * inv
            }
            return result
        }

        private fun normalizedWeight(
            weights: Vec4f,
            index: Int,
            layerCount: Int,
            total: Float,
            normalize: Boolean,
        ): Float =
            when {
                index >= layerCount -> 0f
                normalize -> max(weights[index], 0f) / total
                index == 0 -> 1f
                else -> 0f
            }

        private const val WEIGHT_EPSILON = 0.0001f
        private const val MIN_TRANSITION = 0.001f

        private fun put(buffer: FloatBuffer, index: Int, value: Float): Int {
            val old = buffer[index]
            buffer[index] = value
            return if (buffer[index] == old) 0 else 1
        }

        internal fun writeUniforms(
            buffer: FloatBuffer,
            layers: List<Layer>,
            controlSize: MutableVec2f,
            controlOffset: MutableVec2f,
            heightBlendSharpness: Float,
            triplanarSharpness: Float,
            macroVariation: Float,
            macroVariationScale: Float,
        ): Boolean {
            var changes = 0
            for (i in 0 until MAX_LAYERS) {
                val layer = layers.getOrNull(i)
                val tint = TINT_OFFSET + i * 4
                val params = PARAMS_OFFSET + i * 4
                val params2 = PARAMS2_OFFSET + i * 4
                val heightBase = HEIGHT_BASE_OFFSET + i * 4
                val heightOrm = HEIGHT_ORM_OFFSET + i * 4
                if (layer == null) {
                    for (j in 0 until 4) {
                        changes += put(buffer, tint + j, 0f)
                        changes += put(buffer, params + j, 0f)
                        changes += put(buffer, params2 + j, 0f)
                        changes += put(buffer, heightBase + j, 0f)
                        changes += put(buffer, heightOrm + j, 0f)
                    }
                    continue
                }
                val source = layer.heightSource
                val luminance = source == HeightSource.BASE_COLOR_LUMINANCE
                changes += put(buffer, tint, layer.tint.r)
                changes += put(buffer, tint + 1, layer.tint.g)
                changes += put(buffer, tint + 2, layer.tint.b)
                changes += put(buffer, tint + 3, layer.tint.a)
                changes += put(buffer, params, layer.tiling)
                changes += put(buffer, params + 1, layer.normalStrength)
                changes += put(buffer, params + 2, layer.roughness)
                changes += put(buffer, params + 3, layer.metallic)
                changes += put(buffer, params2, layer.occlusionStrength)
                changes += put(buffer, params2 + 1, layer.heightStrength)
                changes += put(buffer, params2 + 2, layer.heightOffset)
                changes += put(buffer, params2 + 3, layer.antiTilingStrength)
                changes += put(buffer, heightBase, if (luminance) 0.2126f else 0f)
                changes += put(buffer, heightBase + 1, if (luminance) 0.7152f else 0f)
                changes += put(buffer, heightBase + 2, if (luminance) 0.0722f else 0f)
                val baseAlpha = source == HeightSource.BASE_COLOR_ALPHA
                changes += put(buffer, heightBase + 3, if (baseAlpha) 1f else 0f)
                changes += put(buffer, heightOrm, 0f)
                changes += put(buffer, heightOrm + 1, 0f)
                changes += put(buffer, heightOrm + 2, 0f)
                val ormAlpha = source == HeightSource.ORM_ALPHA
                changes += put(buffer, heightOrm + 3, if (ormAlpha) 1f else 0f)
            }
            changes +=
                put(buffer, CONTROL_OFFSET, if (controlSize.x != 0f) 1f / controlSize.x else 0f)
            changes +=
                put(buffer, CONTROL_OFFSET + 1, if (controlSize.y != 0f) 1f / controlSize.y else 0f)
            changes += put(buffer, CONTROL_OFFSET + 2, controlOffset.x)
            changes += put(buffer, CONTROL_OFFSET + 3, controlOffset.y)
            changes += put(buffer, BLEND_OFFSET, heightBlendSharpness)
            changes += put(buffer, BLEND_OFFSET + 1, triplanarSharpness)
            changes += put(buffer, BLEND_OFFSET + 2, macroVariation)
            changes += put(buffer, BLEND_OFFSET + 3, macroVariationScale)
            return changes > 0
        }
    }
}
