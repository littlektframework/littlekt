package com.littlekt.graphics.g3d.util

import com.littlekt.graphics.VertexBufferLayout
import com.littlekt.graphics.g3d.Environment
import com.littlekt.graphics.g3d.PBREnvironment
import com.littlekt.graphics.g3d.material.LayeredMaterial
import com.littlekt.graphics.g3d.shader.blocks.LayeredShaders
import com.littlekt.graphics.g3d.shader.blocks.Standard
import com.littlekt.graphics.webgpu.*
import kotlin.reflect.KClass

/**
 * A [BaseMaterialPipelineProvider] that creates the pipelines of a [LayeredMaterial], lit the same
 * way as a [com.littlekt.graphics.g3d.material.PBRMaterial].
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class LayeredMaterialPipelineProvider : BaseMaterialPipelineProvider<LayeredMaterial>() {
    override val type: KClass<LayeredMaterial> = LayeredMaterial::class

    override fun createMaterialPipeline(
        device: Device,
        environment: Environment,
        layout: VertexBufferLayout,
        topology: PrimitiveTopology,
        material: LayeredMaterial,
        colorFormat: TextureFormat,
        depthFormat: TextureFormat,
        sampleCount: Int,
    ): MaterialPipeline {
        val pbrEnvironment = environment as? PBREnvironment
        val shadowsEnabled = pbrEnvironment?.shadowMap != null
        val iblEnabled = pbrEnvironment?.environmentMap != null
        val spotShadowCount = pbrEnvironment?.spotShadowMap?.count ?: 0
        val environmentTextures =
            environmentTextureCount(shadowsEnabled, iblEnabled, spotShadowCount > 0)
        val features = material.features
        val limit = device.limits.maxSampledTexturesPerShaderStage
        check(features.sampledTextureCount + environmentTextures <= limit) {
            "LayeredMaterial binds ${features.sampledTextureCount} textures and the environment binds " +
                "$environmentTextures, which exceeds the device limit of $limit sampled textures " +
                "per shader stage! Remove some layer textures, such as the " +
                "occlusionRoughnessMetallicTexture, or request a higher limit."
        }
        val fragmentShaderCode =
            Standard.PBR.FragmentShader(
                layout.attributes,
                bloomEnabled = false,
                shadowsEnabled = shadowsEnabled,
                fullyRough = false,
                gammaCorrect = !colorFormat.srgb && !colorFormat.hdr,
                iblEnabled = iblEnabled,
                spotShadowCount = spotShadowCount,
                materialBlock = LayeredShaders.Material(2, features),
                surfaceInfoBlock = LayeredShaders.SurfaceInfo(layout.attributes, features),
                occlusionCutout = material.occlusionCutout,
            )
        return createLitMaterialPipeline(
            device,
            environment,
            layout,
            topology,
            material,
            fragmentShaderCode.fragment,
            colorFormat,
            depthFormat,
            sampleCount,
        )
    }

    companion object {
        /**
         * @return the number of sampled textures bound by a
         *   [com.littlekt.graphics.g3d.PBREnvironment] with the given features enabled.
         */
        fun environmentTextureCount(
            shadowsEnabled: Boolean,
            iblEnabled: Boolean,
            spotShadowsEnabled: Boolean,
        ): Int =
            (if (shadowsEnabled) 1 else 0) +
                (if (iblEnabled) 3 else 0) +
                (if (spotShadowsEnabled) 1 else 0)
    }
}
