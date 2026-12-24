package com.littlekt.graphics.webgpu

import com.littlekt.log.Logger
import com.littlekt.wgpu.MemoryAllocator
import com.littlekt.wgpu.WGPUCallbackMode_AllowSpontaneous
import com.littlekt.wgpu.WGPUCompilationInfoCallback
import com.littlekt.wgpu.WGPUCompilationInfoCallbackInfo
import com.littlekt.wgpu.WGPUCompilationMessage
import com.littlekt.wgpu.WGPUCompilationMessageType_Error
import com.littlekt.wgpu.WGPUShaderModule
import com.littlekt.wgpu.WGPUUncapturedErrorCallback
import com.littlekt.wgpu.globalMemory
import com.littlekt.wgpu.text
import com.littlekt.wgpu.wgpuShaderModuleGetCompilationInfo
import java.lang.foreign.MemorySegment

/**
 * Logs the errors of every [Device], such as invalid shaders. wgpu ignores them otherwise.
 *
 * @author Colton Daily
 * @date 12/24/2026
 */
internal object DeviceErrors {
    private val logger = Logger<Device>()

    val callback: MemorySegment =
        WGPUUncapturedErrorCallback.allocate(globalMemory) { _, _, message, _, _ ->
            logger.error { message.text() }
        }

    /** Logs what is wrong with the source of a [shader], since [callback] only gets that it's invalid. */
    fun logCompilationErrors(scope: MemoryAllocator, shader: WGPUShaderModule) {
        val info = WGPUCompilationInfoCallbackInfo.allocate(scope)
        info.mode = WGPUCallbackMode_AllowSpontaneous
        info.callback =
            WGPUCompilationInfoCallback.allocate(scope) { _, compilationInfo, _, _ ->
                val count = compilationInfo?.messageCount?.toLong() ?: 0L
                val messages =
                    compilationInfo?.messages?.handler?.reinterpret(count * WGPUCompilationMessage.SIZE)
                        ?: return@allocate
                for (i in 0 until count) {
                    val message =
                        WGPUCompilationMessage(
                            messages.asSlice(i * WGPUCompilationMessage.SIZE, WGPUCompilationMessage.SIZE)
                        )
                    if (message.type == WGPUCompilationMessageType_Error) {
                        logger.error { message.message.text().trim() }
                    }
                }
            }
        wgpuShaderModuleGetCompilationInfo(shader, info)
    }
}
