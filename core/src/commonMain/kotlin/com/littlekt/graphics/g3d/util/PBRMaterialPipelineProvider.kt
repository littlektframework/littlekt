package com.littlekt.graphics.g3d.util

import com.littlekt.graphics.VertexBufferLayout
import com.littlekt.graphics.g3d.Environment
import com.littlekt.graphics.g3d.PBREnvironment
import com.littlekt.graphics.g3d.material.Material
import com.littlekt.graphics.g3d.material.PBRMaterial
import com.littlekt.graphics.g3d.shader.blocks.Standard
import com.littlekt.graphics.shader.Shader
import com.littlekt.graphics.shader.builder.FragmentShaderBlock
import com.littlekt.graphics.shader.builder.shader
import com.littlekt.graphics.webgpu.*
import kotlin.reflect.KClass

/**
 * @author Colton Daily
 * @date 12/12/2024
 */
class PBRMaterialPipelineProvider : BaseMaterialPipelineProvider<PBRMaterial>() {
    override val type: KClass<PBRMaterial> = PBRMaterial::class

    override fun createMaterialPipeline(
        device: Device,
        environment: Environment,
        layout: VertexBufferLayout,
        topology: PrimitiveTopology,
        material: PBRMaterial,
        colorFormat: TextureFormat,
        depthFormat: TextureFormat,
        sampleCount: Int,
    ): MaterialPipeline {
        val pbrFragmentShaderCode =
            Standard.PBR.FragmentShader(
                layout.attributes,
                false, // TODO handle bloom
                (environment as? PBREnvironment)?.shadowMap != null,
                material.isFullyRough,
                gammaCorrect = !colorFormat.srgb && !colorFormat.hdr,
                iblEnabled = (environment as? PBREnvironment)?.environmentMap != null,
                spotShadowCount = (environment as? PBREnvironment)?.spotShadowMap?.count ?: 0,
                occlusionCutout = material.occlusionCutout,
            )
        return createLitMaterialPipeline(
            device,
            environment,
            layout,
            topology,
            material,
            pbrFragmentShaderCode.fragment,
            colorFormat,
            depthFormat,
            sampleCount,
        )
    }
}

internal fun createLitMaterialPipeline(
    device: Device,
    environment: Environment,
    layout: VertexBufferLayout,
    topology: PrimitiveTopology,
    material: Material,
    fragment: FragmentShaderBlock?,
    colorFormat: TextureFormat,
    depthFormat: TextureFormat,
    sampleCount: Int,
): MaterialPipeline {
    val vertexShaderCode =
        if (material.skinned) Standard.SkinnedVertexShader(layout.attributes)
        else Standard.VertexShader(layout.attributes)
    val shaderCode = shader {
        vertex(vertexShaderCode.vertex)
        fragment(fragment)
    }
    val shader = Shader(device, shaderCode)

    val renderPipeline =
        device.createRenderPipeline(
            RenderPipelineDescriptor(
                layout = shader.getOrCreatePipelineLayout(),
                vertex =
                    VertexState(
                        module = shader.shaderModule,
                        entryPoint = shader.vertexEntryPoint,
                        layout.gpuVertexBufferLayout,
                    ),
                fragment =
                    FragmentState(
                        module = shader.shaderModule,
                        entryPoint = shader.fragmentEntryPoint,
                        target =
                            ColorTargetState(
                                format = colorFormat,
                                blendState =
                                    if (material.transparent) BlendState.NonPreMultiplied
                                    else BlendState.Opaque,
                                writeMask = ColorWriteMask.ALL,
                            ),
                    ),
                primitive =
                    PrimitiveState(
                        topology = topology,
                        cullMode = if (material.doubleSided) CullMode.NONE else CullMode.BACK,
                    ),
                depthStencil =
                    DepthStencilState(
                        depthFormat,
                        material.depthWrite,
                        material.depthCompareFunction,
                    ),
                multisample =
                    MultisampleState(
                        count = sampleCount,
                        mask = 0xFFFFFFF,
                        alphaToCoverageEnabled = false,
                    ),
            )
        )

    return MaterialPipeline(
        shader = shader,
        environment = environment,
        renderOrder = if (material.transparent) RenderOrder.TRANSPARENT else RenderOrder.DEFAULT,
        layout = layout,
        renderPipeline = renderPipeline,
    )
}
