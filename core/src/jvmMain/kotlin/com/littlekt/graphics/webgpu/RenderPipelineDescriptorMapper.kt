package com.littlekt.graphics.webgpu

import com.littlekt.wgpu.MemoryAllocator
import com.littlekt.wgpu.WGPUBlendComponent
import com.littlekt.wgpu.WGPUBlendState
import com.littlekt.wgpu.WGPUColorTargetState
import com.littlekt.wgpu.WGPUDepthStencilState
import com.littlekt.wgpu.WGPUFragmentState
import com.littlekt.wgpu.WGPUMultisampleState
import com.littlekt.wgpu.WGPUOptionalBool_False
import com.littlekt.wgpu.WGPUOptionalBool_True
import com.littlekt.wgpu.WGPUPrimitiveState
import com.littlekt.wgpu.WGPURenderPipelineDescriptor
import com.littlekt.wgpu.WGPUStencilFaceState
import com.littlekt.wgpu.WGPUStringView
import com.littlekt.wgpu.WGPUVertexAttribute
import com.littlekt.wgpu.WGPUVertexBufferLayout
import com.littlekt.wgpu.WGPUVertexState
import com.littlekt.wgpu.set

internal fun MemoryAllocator.map(input: RenderPipelineDescriptor) =
    WGPURenderPipelineDescriptor.allocate(this).also { output ->
        map(input.vertex, output.vertex)
        if (input.label != null) map(input.label, output.label)
        output.layout = input.layout.segment
        map(input.primitive, output.primitive)
        if (input.depthStencil != null) output.depthStencil = map(input.depthStencil)
        if (input.fragment != null) output.fragment = map(input.fragment)
        map(input.multisample, output.multisample)
    }

fun MemoryAllocator.map(input: ColorTargetState, output: WGPUColorTargetState) {
    output.format = input.format.nativeVal
    output.writeMask = input.writeMask.usageFlag.toULong()
    if (input.blendState != null) output.blend = map(input.blendState)
}

fun MemoryAllocator.map(input: BlendState): WGPUBlendState =
    WGPUBlendState
        .allocate(this).also { output ->
            map(input.color, output.color)
            map(input.alpha, output.alpha)

        }

fun map(
    input: BlendComponent,
    output: WGPUBlendComponent
) {
    output.operation = input.operation.nativeVal
    output.srcFactor = input.srcFactor.nativeVal
    output.dstFactor = input.dstFactor.nativeVal
}

private fun MemoryAllocator.map(input: FragmentState): WGPUFragmentState =
    WGPUFragmentState.allocate(this)
        .also { fragmentState ->
            fragmentState.module = input.module.segment
            map(input.entryPoint, fragmentState.entryPoint)
            if (input.targets.isNotEmpty()) {
                fragmentState.targetCount = input.targets.size.toULong()
                val colorTargets =
                    WGPUColorTargetState.allocateArray(this, input.targets.size.toUInt(), { index, value ->
                        val colorTargetState = input.targets[index.toInt()]
                        map(colorTargetState, value)

                    })
                fragmentState.targets = colorTargets
            }
        }

private fun MemoryAllocator.map(input: DepthStencilState): WGPUDepthStencilState =
    WGPUDepthStencilState.allocate(this)
        .also { output ->
            output.format = input.format.nativeVal
            output.depthWriteEnabled = if (input.depthWriteEnabled) WGPUOptionalBool_True else WGPUOptionalBool_False
            output.depthCompare = input.depthCompare.nativeVal
            map(input.stencil.front, output.stencilFront)
            map(input.stencil.back, output.stencilBack)
            output.stencilReadMask = input.stencil.readMask.toUInt()
            output.stencilWriteMask = input.stencil.writeMask.toUInt()
            output.depthBias = input.bias.constant
            output.depthBiasSlopeScale = input.bias.slopeScale
            output.depthBiasClamp = input.bias.clamp
        }

fun map(input: StencilFaceState, output: WGPUStencilFaceState) {
    output.compare = input.compare.nativeVal
    output.failOp = input.failOp.nativeVal
    output.depthFailOp = input.depthFailOp.nativeVal
    output.passOp = input.passOp.nativeVal
}

private fun map(input: MultisampleState, output: WGPUMultisampleState) {
    output.count = input.count.toUInt()
    output.mask = input.mask.toUInt()
    output.alphaToCoverageEnabled = input.alphaToCoverageEnabled
}

private fun map(input: PrimitiveState, output: WGPUPrimitiveState) {
    output.topology = input.topology.nativeVal
    if (input.stripIndexFormat != null) output.stripIndexFormat = input.stripIndexFormat.nativeVal
    output.frontFace = input.frontFace.nativeVal
    output.cullMode = input.cullMode.nativeVal
    //TODO check how to map unclippedDepth https://docs.rs/wgpu/latest/wgpu/struct.PrimitiveState.html
}

private fun MemoryAllocator.map(input: VertexState, output: WGPUVertexState) {
    output.module = input.module.segment
    map(input.entryPoint, output.entryPoint)
    // TODO learn how to map this
    output.constantCount = 0uL
    if (input.buffers.isNotEmpty()) {
        output.buffers = WGPUVertexBufferLayout.allocateArray(this, input.buffers.size.toUInt(), { index, value ->
            val vertexBufferLayout = input.buffers[index.toInt()]
            map(vertexBufferLayout, value)

        })
        output.bufferCount = input.buffers.size.toULong()
    }
}

private fun map(
    input: WebGPUVertexAttribute,
    output: WGPUVertexAttribute
) {
    output.format = input.format.nativeVal
    output.offset = input.offset.toULong()
    output.shaderLocation = input.shaderLocation.toUInt()
}

private fun MemoryAllocator.map(
    input: WebGPUVertexBufferLayout,
    output: WGPUVertexBufferLayout
) {
    output.arrayStride = input.arrayStride.toULong()
    if (input.attributes.isNotEmpty()) {
        output.attributes = WGPUVertexAttribute.allocateArray(this, input.attributes.size.toUInt(), { index, value ->
            val vertexAttribute = input.attributes[index.toInt()]
            map(vertexAttribute, value)
        })
        output.attributeCount = input.attributes.size.toULong()
    }
    output.stepMode = input.stepMode.nativeVal
}

internal fun MemoryAllocator.map(input: String, output: WGPUStringView) {
    output.set(this, input)
}