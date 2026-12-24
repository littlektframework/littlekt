package com.littlekt.graphics.webgpu

import com.littlekt.wgpu.MemoryAllocator
import com.littlekt.wgpu.WGPUComputePipelineDescriptor
import com.littlekt.wgpu.WGPUComputeState

fun MemoryAllocator.map(input: ComputePipelineDescriptor): WGPUComputePipelineDescriptor =
    WGPUComputePipelineDescriptor.allocate(this).also { output ->
        output.layout = input.layout.segment
        if (input.label != null) map(input.label, output.label)
        map(input.compute, output.compute)
    }

fun MemoryAllocator.map(input: ProgrammableStage, output: WGPUComputeState) {
    output.module = input.module.segment
    map(input.entryPoint, output.entryPoint)
}
