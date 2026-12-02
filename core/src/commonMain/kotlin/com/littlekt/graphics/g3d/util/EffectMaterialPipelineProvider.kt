package com.littlekt.graphics.g3d.util

import com.littlekt.graphics.VertexBufferLayout
import com.littlekt.graphics.g3d.Environment
import com.littlekt.graphics.g3d.material.EffectBlendMode
import com.littlekt.graphics.g3d.material.EffectMaterial
import com.littlekt.graphics.g3d.shader.blocks.Standard
import com.littlekt.graphics.shader.Shader
import com.littlekt.graphics.shader.builder.shader
import com.littlekt.graphics.webgpu.*
import kotlin.reflect.KClass

/**
 * Creates the pipelines for an [EffectMaterial]. Its shader only reads the camera, so render with
 * an environment such as [com.littlekt.graphics.g3d.UnlitEnvironment].
 *
 * @author Colton Daily
 * @date 12/2/2026
 */
class EffectMaterialPipelineProvider : BaseMaterialPipelineProvider<EffectMaterial>() {
    override val type: KClass<EffectMaterial> = EffectMaterial::class

    override fun createMaterialPipeline(
        device: Device,
        environment: Environment,
        layout: VertexBufferLayout,
        topology: PrimitiveTopology,
        material: EffectMaterial,
        colorFormat: TextureFormat,
        depthFormat: TextureFormat,
        sampleCount: Int,
    ): MaterialPipeline {
        val vertexShaderCode =
            if (material.skinned) Standard.SkinnedVertexShader(layout.attributes)
            else Standard.VertexShader(layout.attributes)
        val fragmentShaderCode =
            Standard.Effect.FragmentShader(
                layout.attributes,
                gammaCorrect = !colorFormat.srgb && !colorFormat.hdr,
            )
        val shaderCode = shader {
            vertex(vertexShaderCode.vertex)
            fragment(fragmentShaderCode.fragment)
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
                                        when (material.blendMode) {
                                            EffectBlendMode.ADDITIVE -> BlendState.Add
                                            EffectBlendMode.ALPHA -> BlendState.NonPreMultiplied
                                        },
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
            renderOrder = RenderOrder.TRANSPARENT,
            layout = layout,
            renderPipeline = renderPipeline,
        )
    }
}
