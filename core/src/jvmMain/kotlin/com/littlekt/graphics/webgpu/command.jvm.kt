package com.littlekt.graphics.webgpu

import com.littlekt.EngineStats
import com.littlekt.Releasable
import com.littlekt.wgpu.MemoryAllocator
import com.littlekt.wgpu.globalMemory
import com.littlekt.wgpu.memoryScope
import com.littlekt.wgpu.WGPUCommandBuffer
import com.littlekt.wgpu.WGPUCommandEncoder
import com.littlekt.wgpu.WGPUComputePassDescriptor
import com.littlekt.wgpu.WGPUComputePassEncoder
import com.littlekt.wgpu.WGPUComputePipeline
import com.littlekt.wgpu.WGPUComputePipelineDescriptor
import com.littlekt.wgpu.WGPUOrigin3D
import com.littlekt.wgpu.WGPURenderPassEncoder
import com.littlekt.wgpu.WGPURenderPipeline
import com.littlekt.wgpu.WGPUTexelCopyBufferLayout
import com.littlekt.wgpu.WGPUTexelCopyTextureInfo
import com.littlekt.wgpu.wgpuCommandBufferRelease
import com.littlekt.wgpu.wgpuCommandEncoderCopyBufferToTexture
import com.littlekt.wgpu.wgpuCommandEncoderCopyTextureToBuffer
import com.littlekt.wgpu.wgpuCommandEncoderFinish
import com.littlekt.wgpu.wgpuCommandEncoderRelease
import com.littlekt.wgpu.wgpuComputePassEncoderDispatchWorkgroups
import com.littlekt.wgpu.wgpuComputePassEncoderEnd
import com.littlekt.wgpu.wgpuComputePassEncoderRelease
import com.littlekt.wgpu.wgpuComputePassEncoderSetBindGroup
import com.littlekt.wgpu.wgpuComputePassEncoderSetPipeline
import com.littlekt.wgpu.wgpuComputePipelineRelease
import com.littlekt.wgpu.wgpuRenderPassEncoderDraw
import com.littlekt.wgpu.wgpuRenderPassEncoderDrawIndexed
import com.littlekt.wgpu.wgpuRenderPassEncoderEnd
import com.littlekt.wgpu.wgpuRenderPassEncoderRelease
import com.littlekt.wgpu.wgpuRenderPassEncoderSetBindGroup
import com.littlekt.wgpu.wgpuRenderPassEncoderSetIndexBuffer
import com.littlekt.wgpu.wgpuRenderPassEncoderSetPipeline
import com.littlekt.wgpu.wgpuRenderPassEncoderSetScissorRect
import com.littlekt.wgpu.wgpuRenderPassEncoderSetVertexBuffer
import com.littlekt.wgpu.wgpuRenderPassEncoderSetViewport
import com.littlekt.wgpu.wgpuRenderPipelineRelease
import com.littlekt.wgpu.WGPUTexelCopyBufferInfo
import com.littlekt.wgpu.wgpuCommandEncoderBeginRenderPass
import com.littlekt.wgpu.wgpuCommandEncoderCopyBufferToBuffer
import com.littlekt.wgpu.wgpuCommandEncoderBeginComputePass
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.JAVA_INT

actual class RenderPipeline(val segment: WGPURenderPipeline) : Releasable {

    actual override fun release() {
        wgpuRenderPipelineRelease(segment)
    }

    override fun toString(): String {
        return "RenderPipeline"
    }
}

actual class CommandBuffer(val segment: WGPUCommandBuffer) : Releasable {
    actual override fun release() {
        wgpuCommandBufferRelease(segment)
    }
}

fun TextureCopyView.toNative(scope: MemoryAllocator): WGPUTexelCopyTextureInfo {
    return scope.map(this)
}

fun TextureDataLayout.toNative(scope: MemoryAllocator): WGPUTexelCopyBufferLayout {
    return WGPUTexelCopyBufferLayout.allocate(scope).also { dataLayout ->
        dataLayout.offset = offset.toULong()
        dataLayout.bytesPerRow = bytesPerRow.toUInt()
        dataLayout.rowsPerImage = rowsPerImage.toUInt()
    }
}

fun BufferCopyView.toNative(scope: MemoryAllocator): WGPUTexelCopyBufferInfo {
    return scope.map(this)
}

internal fun MemoryAllocator.map(input: BufferCopyView) = WGPUTexelCopyBufferInfo.allocate(this).also { output ->
    output.buffer = input.buffer.segment
    map(input.layout, output.layout)
}

private fun map(input: TextureDataLayout, output: WGPUTexelCopyBufferLayout) {
    output.offset = input.offset.toULong()
    output.bytesPerRow = input.bytesPerRow.toUInt()
    output.rowsPerImage = input.rowsPerImage.toUInt()
}



actual class CommandEncoder(val segment: WGPUCommandEncoder) : Releasable {

    actual fun beginRenderPass(desc: RenderPassDescriptor): RenderPassEncoder {
        val native = ReusableRenderPassDescriptor.get().write(desc)
        return RenderPassEncoder(
            wgpuCommandEncoderBeginRenderPass(segment, native) ?: error("Failed to begin render pass."),
            desc.label,
        )
    }

    actual fun finish(): CommandBuffer {
        return CommandBuffer(wgpuCommandEncoderFinish(segment, null) ?: error("Failed to finish command encoder."))
    }

    actual fun copyBufferToTexture(
        source: BufferCopyView,
        destination: TextureCopyView,
        copySize: Extent3D,
    ) {
        memoryScope { scope ->
            wgpuCommandEncoderCopyBufferToTexture(
                segment,
                source.toNative(scope),
                destination.toNative(scope),
                copySize.toNative(scope),
            )
        }
    }

    actual fun beginComputePass(label: String?): ComputePassEncoder {
        return memoryScope { scope ->
            val desc = WGPUComputePassDescriptor.allocate(scope)
            if(label != null) scope.map(label, desc.label)
            ComputePassEncoder(wgpuCommandEncoderBeginComputePass(segment, desc) ?: error("Failed to begin compute pass."))
        }
    }

    actual fun copyBufferToBuffer(
        source: GPUBuffer,
        destination: GPUBuffer,
        sourceOffset: Int,
        destinationOffset: Int,
        size: Long,
    ) {
        wgpuCommandEncoderCopyBufferToBuffer(
            segment,
            source.segment,
            sourceOffset.toULong(),
            destination.segment,
            destinationOffset.toULong(),
            size.toULong(),
        )
    }

    actual fun copyTextureToBuffer(source: TextureCopyView, dest: BufferCopyView, size: Extent3D) {
        memoryScope { scope ->
            wgpuCommandEncoderCopyTextureToBuffer(
                segment,
                source.toNative(scope),
                dest.toNative(scope),
                size.toNative(scope),
            )
        }
    }

    actual override fun release() {
        wgpuCommandEncoderRelease(segment)
    }
}

actual class RenderPassEncoder(val segment: WGPURenderPassEncoder, actual val label: String? = null) :
    Releasable {

    actual fun setPipeline(pipeline: RenderPipeline) {
        wgpuRenderPassEncoderSetPipeline(segment, pipeline.segment)
        EngineStats.setPipelineCalls += 1
    }

    actual fun draw(vertexCount: Int, instanceCount: Int, firstVertex: Int, firstInstance: Int) {
        EngineStats.drawCalls += 1
        EngineStats.triangles += (vertexCount / 3) * instanceCount
        wgpuRenderPassEncoderDraw(segment, vertexCount.toUInt(), instanceCount.toUInt(), firstVertex.toUInt(), firstInstance.toUInt())
    }

    actual fun end() {
        wgpuRenderPassEncoderEnd(segment)
    }

    actual fun setVertexBuffer(slot: Int, buffer: GPUBuffer, offset: Long, size: Long) {
        wgpuRenderPassEncoderSetVertexBuffer(segment, slot.toUInt(), buffer.segment, offset.toULong(), size.toULong())
        EngineStats.setBufferCalls += 1
    }

    actual fun drawIndexed(
        indexCount: Int,
        instanceCount: Int,
        firstIndex: Int,
        baseVertex: Int,
        firstInstance: Int,
    ) {
        EngineStats.drawCalls += 1
        EngineStats.triangles += (indexCount / 3) * instanceCount
        wgpuRenderPassEncoderDrawIndexed(
            segment,
            indexCount.toUInt(),
            instanceCount.toUInt(),
            firstIndex.toUInt(),
            baseVertex,
            firstInstance.toUInt(),
        )
    }

    actual fun setIndexBuffer(
        buffer: GPUBuffer,
        indexFormat: IndexFormat,
        offset: Long,
        size: Long,
    ) {
        wgpuRenderPassEncoderSetIndexBuffer(
            segment,
            buffer.segment,
            indexFormat.nativeVal,
            offset.toULong(),
            size.toULong(),
        )
        EngineStats.setBufferCalls += 1
    }

    actual fun setBindGroup(index: Int, bindGroup: BindGroup, dynamicOffset: Int) {
        val offsets = dynamicOffsetBuffers.get()
        offsets.set(JAVA_INT, 0L, dynamicOffset)
        wgpuRenderPassEncoderSetBindGroup(
            segment,
            index.toUInt(),
            bindGroup.segment,
            1uL,
            offsets,
        )
        EngineStats.setBindGroupCalls += 1
    }

    actual fun setBindGroup(index: Int, bindGroup: BindGroup, dynamicOffsets: List<Long>) {
        if (dynamicOffsets.isNotEmpty() && dynamicOffsets.size <= MAX_DYNAMIC_OFFSETS) {
            val offsets = dynamicOffsetBuffers.get()
            for (i in dynamicOffsets.indices) {
                offsets.setAtIndex(JAVA_INT, i.toLong(), dynamicOffsets[i].toInt())
            }
            wgpuRenderPassEncoderSetBindGroup(
                segment,
                index.toUInt(),
                bindGroup.segment,
                dynamicOffsets.size.toULong(),
                offsets,
            )
        } else if (dynamicOffsets.isNotEmpty()) {
            memoryScope { scope ->
                val offsets = scope.allocateFrom(IntArray(dynamicOffsets.size) { dynamicOffsets[it].toInt() })
                wgpuRenderPassEncoderSetBindGroup(
                    segment,
                    index.toUInt(),
                    bindGroup.segment,
                    dynamicOffsets.size.toULong(),
                    offsets,
                )
            }
        } else {
            wgpuRenderPassEncoderSetBindGroup(segment, index.toUInt(), bindGroup.segment, 0uL, null)
        }
        EngineStats.setBindGroupCalls += 1
    }

    actual override fun release() {
        wgpuRenderPassEncoderRelease(segment)
    }

    actual fun setViewport(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        minDepth: Float,
        maxDepth: Float,
    ) {
        wgpuRenderPassEncoderSetViewport(
            segment,
            x.toFloat(),
            y.toFloat(),
            width.toFloat(),
            height.toFloat(),
            minDepth,
            maxDepth,
        )
    }

    actual fun setScissorRect(x: Int, y: Int, width: Int, height: Int) {
        wgpuRenderPassEncoderSetScissorRect(segment, x.toUInt(), y.toUInt(), width.toUInt(), height.toUInt())
    }

    override fun toString(): String {
        return "RenderPassEncoder(label=$label)"
    }

}

private const val MAX_DYNAMIC_OFFSETS = 16
private val dynamicOffsetBuffers: ThreadLocal<MemorySegment> =
    ThreadLocal.withInitial { globalMemory.allocate(MAX_DYNAMIC_OFFSETS * JAVA_INT.byteSize()) }

actual class ComputePipeline(val segment: WGPUComputePipeline) : Releasable {
    actual override fun release() {
        wgpuComputePipelineRelease(segment)
    }

    override fun toString(): String {
        return "ComputePipeline"
    }
}

actual class ComputePassEncoder(val segment: WGPUComputePassEncoder) : Releasable {
    actual fun setPipeline(pipeline: ComputePipeline) {
        wgpuComputePassEncoderSetPipeline(segment, pipeline.segment)
        EngineStats.setPipelineCalls += 1
    }

    actual fun setBindGroup(index: Int, bindGroup: BindGroup) {
        wgpuComputePassEncoderSetBindGroup(segment, index.toUInt(), bindGroup.segment, 0uL, null)
        EngineStats.setBindGroupCalls += 1
    }

    actual fun setBindGroup(index: Int, bindGroup: BindGroup, dynamicOffset: Int) {
        val offsets = dynamicOffsetBuffers.get()
        offsets.set(JAVA_INT, 0L, dynamicOffset)
        wgpuComputePassEncoderSetBindGroup(segment, index.toUInt(), bindGroup.segment, 1uL, offsets)
        EngineStats.setBindGroupCalls += 1
    }

    actual fun setBindGroup(index: Int, bindGroup: BindGroup, dynamicOffsets: List<Long>) {
        if (dynamicOffsets.isEmpty()) {
            setBindGroup(index, bindGroup)
            return
        }
        require(dynamicOffsets.size <= MAX_DYNAMIC_OFFSETS) {
            "A bind group can have at most $MAX_DYNAMIC_OFFSETS dynamic offsets!"
        }
        val offsets = dynamicOffsetBuffers.get()
        for (i in dynamicOffsets.indices) {
            offsets.setAtIndex(JAVA_INT, i.toLong(), dynamicOffsets[i].toInt())
        }
        wgpuComputePassEncoderSetBindGroup(
            segment,
            index.toUInt(),
            bindGroup.segment,
            dynamicOffsets.size.toULong(),
            offsets,
        )
        EngineStats.setBindGroupCalls += 1
    }

    actual fun dispatchWorkgroups(
        workgroupCountX: Int,
        workgroupCountY: Int,
        workgroupCountZ: Int,
    ) {
        wgpuComputePassEncoderDispatchWorkgroups(
            segment,
            workgroupCountX.toUInt(),
            workgroupCountY.toUInt(),
            workgroupCountZ.toUInt(),
        )
    }

    actual fun end() {
        wgpuComputePassEncoderEnd(segment)
    }

    actual override fun release() {
        wgpuComputePassEncoderRelease(segment)
    }
}

internal fun MemoryAllocator.map(input: TextureCopyView) =
    WGPUTexelCopyTextureInfo.allocate(this).also { output ->
        output.texture = input.texture.segment
        output.mipLevel = input.mipLevel.toUInt()
        map(input.origin, output.origin)
    }


internal fun map(input: Origin3D, output: WGPUOrigin3D) {
    output.x = input.x.toUInt()
    output.y = input.y.toUInt()
    output.z = input.z.toUInt()
}